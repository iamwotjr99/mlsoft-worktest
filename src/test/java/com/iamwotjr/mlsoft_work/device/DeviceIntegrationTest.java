package com.iamwotjr.mlsoft_work.device;

import com.iamwotjr.mlsoft_work.device.domain.AuditAction;
import com.iamwotjr.mlsoft_work.device.domain.DeviceAuditLog;
import com.iamwotjr.mlsoft_work.device.domain.DeviceInfo;
import com.iamwotjr.mlsoft_work.device.domain.DeviceStateLog;
import com.iamwotjr.mlsoft_work.device.repository.DeviceAuditLogRepository;
import com.iamwotjr.mlsoft_work.device.repository.DeviceInfoRepository;
import com.iamwotjr.mlsoft_work.device.repository.DeviceStateLogRepository;
import com.iamwotjr.mlsoft_work.global.auth.DeviceHmacInterceptor;
import com.iamwotjr.mlsoft_work.global.auth.HmacVerifier;
import com.iamwotjr.mlsoft_work.global.config.TimeConfig;
import com.iamwotjr.mlsoft_work.global.error.ErrorCode;
import com.iamwotjr.mlsoft_work.member.domain.Member;
import com.iamwotjr.mlsoft_work.member.domain.Role;
import com.iamwotjr.mlsoft_work.member.repository.MemberRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(DeviceIntegrationTest.FixedClockConfig.class)
class DeviceIntegrationTest {

    private static final LocalDateTime BASE_TIME = LocalDateTime.of(2026, 11, 29, 15, 0, 0);
    private static final Instant BASE_INSTANT = BASE_TIME.atZone(TimeConfig.SEOUL_ZONE).toInstant();

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock fixedTestClock() {
            return Clock.fixed(BASE_INSTANT, TimeConfig.SEOUL_ZONE);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private HmacVerifier hmacVerifier;

    @Autowired
    private DeviceInfoRepository deviceInfoRepository;

    @Autowired
    private DeviceStateLogRepository deviceStateLogRepository;

    @MockitoSpyBean
    private DeviceAuditLogRepository deviceAuditLogRepository;

    @Autowired
    private MemberRepository memberRepository;

    private Member viewer;
    private Member admin;

    @BeforeEach
    void setUp() {
        reset(deviceAuditLogRepository);
        deviceAuditLogRepository.deleteAll();
        deviceStateLogRepository.deleteAll();
        deviceInfoRepository.deleteAll();
        memberRepository.deleteAll();

        viewer = memberRepository.save(Member.of("viewer1", Role.VIEWER, "viewer-token-001"));
        admin = memberRepository.save(Member.of("admin1", Role.ADMIN, "admin-token-001"));
    }

    @AfterEach
    void tearDown() {
        reset(deviceAuditLogRepository);
    }

    @Test
    @DisplayName("1. 단말 상태 보고 E2E: 유효한 HMAC 요청 후 device_info.last_reported_at 갱신 및 device_state_logs 1건 적재")
    void reportStatus_e2e_updatesDeviceInfoAndInsertsStateLog() throws Exception {
        deviceInfoRepository.save(createDevice("DEV-00001", "secret-key-00001", "DEV", false, BASE_TIME.minusMinutes(20)));

        String body = """
                {
                  "deviceId": "DEV-00001",
                  "ip": "10.9.9.99",
                  "mac": "AA:BB:CC:DD:EE:01",
                  "os": "macOS 15.2",
                  "agentVersion": "2.1.0",
                  "antivirusRunning": true,
                  "antivirusUpdatedAt": "2026-11-29",
                  "reportedAt": "2026-11-29T14:58:00+09:00"
                }
                """;
        String timestamp = String.valueOf(BASE_INSTANT.getEpochSecond());
        String signature = hmacVerifier.sign("secret-key-00001", timestamp, body);

        mockMvc.perform(post("/api/devices/status")
                        .header(DeviceHmacInterceptor.HEADER_DEVICE_ID, "DEV-00001")
                        .header(DeviceHmacInterceptor.HEADER_TIMESTAMP, timestamp)
                        .header(DeviceHmacInterceptor.HEADER_SIGNATURE, signature)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deviceId").value("DEV-00001"))
                .andExpect(jsonPath("$.blocked").value(false));

        DeviceInfo updated = deviceInfoRepository.findById("DEV-00001").orElseThrow();
        assertThat(updated.getLastReportedAt()).isEqualTo(BASE_TIME);
        assertThat(updated.getIp()).isEqualTo("10.9.9.99");
        assertThat(updated.getMac()).isEqualTo("AA:BB:CC:DD:EE:01");
        assertThat(updated.getOs()).isEqualTo("macOS 15.2");
        assertThat(updated.getAgentVersion()).isEqualTo("2.1.0");

        List<DeviceStateLog> logs = deviceStateLogRepository.findByDeviceIdOrderByReceivedAtDesc("DEV-00001");
        assertThat(logs).hasSize(1);
        assertThat(logs.get(0).getReportedAt()).isEqualTo(LocalDateTime.of(2026, 11, 29, 14, 58, 0));
        assertThat(logs.get(0).getReceivedAt()).isEqualTo(BASE_TIME);
    }

    @Test
    @DisplayName("2. 미보고 단말 조회 E2E: 정상 단말과 5분 초과 미보고 단말 혼재 시 VIEWER 토큰으로 미보고 단말만 정확히 필터링")
    void unreportedDevices_e2e_viewerFiltersOnlyOverFiveMinutes() throws Exception {
        deviceInfoRepository.saveAll(List.of(
                createDevice("DEV-NORM-1", "sec-1", "DEV", false, BASE_TIME.minusMinutes(4).minusSeconds(59)),
                createDevice("DEV-BOUND", "sec-2", "DEV", false, BASE_TIME.minusMinutes(5)),
                createDevice("DEV-UNREP-1", "sec-3", "DEV", false, BASE_TIME.minusMinutes(5).minusSeconds(1)),
                createDevice("DEV-UNREP-2", "sec-4", "DEV", false, BASE_TIME.minusMinutes(20)),
                createDevice("SEC-UNREP-1", "sec-5", "SEC", false, BASE_TIME.minusMinutes(30))
        ));

        // 전체 미보고 조회 -> 3건 (last_reported_at 오름차순)
        mockMvc.perform(get("/api/devices/unreported")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewer.getApiToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].deviceId").value("SEC-UNREP-1"))
                .andExpect(jsonPath("$.content[1].deviceId").value("DEV-UNREP-2"))
                .andExpect(jsonPath("$.content[2].deviceId").value("DEV-UNREP-1"));

        // 부서 필터(DEV) 미보고 조회 -> 2건
        mockMvc.perform(get("/api/devices/unreported")
                        .param("department", "DEV")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewer.getApiToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].deviceId").value("DEV-UNREP-2"))
                .andExpect(jsonPath("$.content[1].deviceId").value("DEV-UNREP-1"));
    }

    @Test
    @DisplayName("3. RBAC 차단 방어 E2E: VIEWER 토큰으로 차단 요청 시 403 반환 및 DB 상태·감사 로그 미변경")
    void blockDevice_e2e_viewerForbiddenAndNoDbMutation() throws Exception {
        deviceInfoRepository.save(createDevice("DEV-00001", "secret-key-00001", "DEV", false, BASE_TIME.minusMinutes(10)));

        mockMvc.perform(post("/api/devices/{id}/block", "DEV-00001")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewer.getApiToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"권한 없는 차단 시도\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(ErrorCode.FORBIDDEN.name()));

        DeviceInfo persisted = deviceInfoRepository.findById("DEV-00001").orElseThrow();
        assertThat(persisted.isBlocked()).isFalse();
        assertThat(deviceAuditLogRepository.findAll()).isEmpty();
    }

    @Test
    @DisplayName("4-1. 차단/해제 및 감사 로그 커밋 E2E: ADMIN 요청 시 device_info 상태 변경과 device_audit_logs가 함께 커밋된다")
    void blockAndUnblock_e2e_adminCommitsStateAndAuditLogs() throws Exception {
        deviceInfoRepository.save(createDevice("DEV-00001", "secret-key-00001", "DEV", false, BASE_TIME.minusMinutes(10)));

        // 차단
        mockMvc.perform(post("/api/devices/{id}/block", "DEV-00001")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.getApiToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"악성 행위 탐지\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blocked").value(true))
                .andExpect(jsonPath("$.action").value("BLOCK"))
                .andExpect(jsonPath("$.actorId").value(admin.getId()));

        DeviceInfo blockedDevice = deviceInfoRepository.findById("DEV-00001").orElseThrow();
        assertThat(blockedDevice.isBlocked()).isTrue();

        // 해제
        mockMvc.perform(post("/api/devices/{id}/unblock", "DEV-00001")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.getApiToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"보안 조치 완료\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blocked").value(false))
                .andExpect(jsonPath("$.action").value("UNBLOCK"))
                .andExpect(jsonPath("$.actorId").value(admin.getId()));

        DeviceInfo unblockedDevice = deviceInfoRepository.findById("DEV-00001").orElseThrow();
        assertThat(unblockedDevice.isBlocked()).isFalse();

        List<DeviceAuditLog> auditLogs = deviceAuditLogRepository.findByDeviceIdOrderByCreatedAtDesc("DEV-00001");
        assertThat(auditLogs).hasSize(2);
        assertThat(auditLogs)
                .extracting(DeviceAuditLog::getActorId, DeviceAuditLog::getAction, DeviceAuditLog::getReason)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(admin.getId(), AuditAction.BLOCK, "악성 행위 탐지"),
                        org.assertj.core.groups.Tuple.tuple(admin.getId(), AuditAction.UNBLOCK, "보안 조치 완료")
                );
    }

    @Test
    @DisplayName("4-2. 감사 로그 트랜잭션 롤백 원자성 E2E: 감사 로그 저장 실패 시 device_info.is_blocked 변경도 함께 롤백된다")
    void blockDevice_e2e_auditLogSaveFailureRollsBackDeviceBlockedState() throws Exception {
        deviceInfoRepository.save(createDevice("DEV-00001", "secret-key-00001", "DEV", false, BASE_TIME.minusMinutes(10)));

        doThrow(new RuntimeException("감사 로그 DB 저장 오류 시뮬레이션"))
                .when(deviceAuditLogRepository).save(any(DeviceAuditLog.class));

        mockMvc.perform(post("/api/devices/{id}/block", "DEV-00001")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.getApiToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"롤백 테스트\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.errorCode").value(ErrorCode.INTERNAL_SERVER_ERROR.name()));

        DeviceInfo persisted = deviceInfoRepository.findById("DEV-00001").orElseThrow();
        assertThat(persisted.isBlocked()).isFalse();
        assertThat(deviceAuditLogRepository.findAll()).isEmpty();
    }

    private DeviceInfo createDevice(
            String id,
            String secretKey,
            String department,
            boolean blocked,
            LocalDateTime lastReportedAt
    ) {
        return DeviceInfo.of(
                id,
                secretKey,
                department,
                "10.1.0.1",
                "00:1A:2B:00:00:01",
                "Windows 11 Pro",
                "1.2.0",
                true,
                LocalDate.of(2026, 11, 25),
                blocked,
                lastReportedAt
        );
    }
}
