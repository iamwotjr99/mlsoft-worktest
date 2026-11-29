package com.iamwotjr.mlsoft_work.device.service;

import com.iamwotjr.mlsoft_work.device.domain.AuditAction;
import com.iamwotjr.mlsoft_work.device.domain.DeviceAuditLog;
import com.iamwotjr.mlsoft_work.device.domain.DeviceInfo;
import com.iamwotjr.mlsoft_work.device.domain.DeviceStateLog;
import com.iamwotjr.mlsoft_work.device.dto.DeviceBlockResponse;
import com.iamwotjr.mlsoft_work.device.dto.DeviceStatusReportRequest;
import com.iamwotjr.mlsoft_work.device.dto.DeviceStatusReportResponse;
import com.iamwotjr.mlsoft_work.device.dto.UnreportedDevicePageResponse;
import com.iamwotjr.mlsoft_work.device.repository.DeviceAuditLogRepository;
import com.iamwotjr.mlsoft_work.device.repository.DeviceInfoRepository;
import com.iamwotjr.mlsoft_work.device.repository.DeviceStateLogRepository;
import com.iamwotjr.mlsoft_work.global.config.TimeConfig;
import com.iamwotjr.mlsoft_work.global.error.BusinessException;
import com.iamwotjr.mlsoft_work.global.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class DeviceServiceTest {

    private static final LocalDateTime BASE_TIME = LocalDateTime.of(2026, 11, 29, 15, 0, 0);
    private static final Clock FIXED_CLOCK = Clock.fixed(
            BASE_TIME.atZone(TimeConfig.SEOUL_ZONE).toInstant(),
            TimeConfig.SEOUL_ZONE
    );

    @Mock
    private DeviceInfoRepository deviceInfoRepository;

    @Mock
    private DeviceStateLogRepository deviceStateLogRepository;

    @Mock
    private DeviceAuditLogRepository deviceAuditLogRepository;

    private DeviceService deviceService;

    @BeforeEach
    void setUp() {
        deviceService = new DeviceService(
                deviceInfoRepository,
                deviceStateLogRepository,
                deviceAuditLogRepository,
                FIXED_CLOCK
        );
    }

    @Test
    @DisplayName("존재하는 deviceId로 상태 보고 시 device_info가 서버 수신 시각으로 갱신되고 device_state_logs 저장이 호출된다")
    void reportStatus_existingDevice_updatesDeviceAndSavesStateLog() {
        DeviceInfo device = createDevice("DEV-00001", "DEV", false, BASE_TIME.minusMinutes(10));
        given(deviceInfoRepository.findById("DEV-00001")).willReturn(Optional.of(device));

        // UTC 시각(+00:00)을 보내도 Asia/Seoul(+09:00)로 변환되어 device_state_logs에 저장되는지 함께 검증
        OffsetDateTime reportedAtUtc = OffsetDateTime.of(2026, 11, 29, 5, 58, 0, 0, ZoneOffset.UTC);
        DeviceStatusReportRequest request = new DeviceStatusReportRequest(
                "DEV-00001",
                "10.1.1.50",
                "AA:BB:CC:00:00:01",
                "macOS 15.2",
                "1.3.0",
                true,
                LocalDate.of(2026, 11, 29),
                reportedAtUtc
        );

        DeviceStatusReportResponse response = deviceService.reportStatus(request);

        assertThat(response.deviceId()).isEqualTo("DEV-00001");
        assertThat(response.receivedAt()).isEqualTo(BASE_TIME);
        assertThat(device.getLastReportedAt()).isEqualTo(BASE_TIME);
        assertThat(device.getIp()).isEqualTo("10.1.1.50");

        ArgumentCaptor<DeviceStateLog> logCaptor = ArgumentCaptor.forClass(DeviceStateLog.class);
        verify(deviceStateLogRepository).save(logCaptor.capture());
        DeviceStateLog savedLog = logCaptor.getValue();
        assertThat(savedLog.getDeviceId()).isEqualTo("DEV-00001");
        assertThat(savedLog.getReportedAt()).isEqualTo(LocalDateTime.of(2026, 11, 29, 14, 58, 0));
        assertThat(savedLog.getReceivedAt()).isEqualTo(BASE_TIME);
    }

    @Test
    @DisplayName("존재하지 않는 deviceId로 상태 보고 시 404 예외가 발생하고 로그 저장이 호출되지 않는다")
    void reportStatus_unknownDevice_throws404AndDoesNotSaveLog() {
        given(deviceInfoRepository.findById("UNKNOWN")).willReturn(Optional.empty());

        DeviceStatusReportRequest request = new DeviceStatusReportRequest(
                "UNKNOWN",
                "10.1.1.50",
                "AA:BB:CC:00:00:01",
                "macOS 15.2",
                "1.3.0",
                true,
                LocalDate.of(2026, 11, 29),
                OffsetDateTime.of(2026, 11, 29, 14, 59, 0, 0, ZoneOffset.ofHours(9))
        );

        assertThatThrownBy(() -> deviceService.reportStatus(request))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException businessEx = (BusinessException) ex;
                    assertThat(businessEx.getErrorCode()).isEqualTo(ErrorCode.DEVICE_NOT_FOUND);
                    assertThat(businessEx.getErrorCode().getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                });

        verify(deviceStateLogRepository, never()).save(any());
    }

    @Test
    @DisplayName("미보고 단말 조회 시 department 파라미터가 없으면 전체 미보고 조회 메서드를 호출한다")
    void getUnreportedDevices_withoutDepartment_callsFindAllUnreported() {
        LocalDateTime expectedThreshold = BASE_TIME.minusMinutes(5);
        DeviceInfo unreported = createDevice("DEV-00001", "DEV", false, BASE_TIME.minusMinutes(10));
        Page<DeviceInfo> pageResult = new PageImpl<>(List.of(unreported));

        given(deviceInfoRepository.findByLastReportedAtBefore(eq(expectedThreshold), any(Pageable.class)))
                .willReturn(pageResult);

        UnreportedDevicePageResponse response = deviceService.getUnreportedDevices(null, 0, 20);

        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).deviceId()).isEqualTo("DEV-00001");
        verify(deviceInfoRepository).findByLastReportedAtBefore(eq(expectedThreshold), any(Pageable.class));
        verify(deviceInfoRepository, never()).findByDepartmentAndLastReportedAtBefore(any(), any(), any());
    }

    @Test
    @DisplayName("미보고 단말 조회 시 department 파라미터가 있으면 부서 필터 미보고 조회 메서드를 호출한다")
    void getUnreportedDevices_withDepartment_callsFindByDepartmentUnreported() {
        LocalDateTime expectedThreshold = BASE_TIME.minusMinutes(5);
        DeviceInfo unreported = createDevice("DEV-00002", "SEC", false, BASE_TIME.minusMinutes(12));
        Page<DeviceInfo> pageResult = new PageImpl<>(List.of(unreported));

        given(deviceInfoRepository.findByDepartmentAndLastReportedAtBefore(
                eq("SEC"), eq(expectedThreshold), any(Pageable.class)))
                .willReturn(pageResult);

        UnreportedDevicePageResponse response = deviceService.getUnreportedDevices("SEC", 0, 20);

        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).department()).isEqualTo("SEC");
        verify(deviceInfoRepository).findByDepartmentAndLastReportedAtBefore(
                eq("SEC"), eq(expectedThreshold), any(Pageable.class));
        verify(deviceInfoRepository, never()).findByLastReportedAtBefore(any(), any());
    }

    @Test
    @DisplayName("단말 차단 시 isBlocked가 true로 변경되고 BLOCK 감사 로그 저장이 호출된다")
    void blockDevice_updatesStatusAndSavesBlockAuditLog() {
        DeviceInfo device = createDevice("DEV-00001", "DEV", false, BASE_TIME.minusMinutes(1));
        given(deviceInfoRepository.findById("DEV-00001")).willReturn(Optional.of(device));

        DeviceBlockResponse response = deviceService.blockDevice("DEV-00001", 2L, "악성코드 의심");

        assertThat(device.isBlocked()).isTrue();
        assertThat(response.blocked()).isTrue();
        assertThat(response.action()).isEqualTo(AuditAction.BLOCK);

        ArgumentCaptor<DeviceAuditLog> auditCaptor = ArgumentCaptor.forClass(DeviceAuditLog.class);
        verify(deviceAuditLogRepository).save(auditCaptor.capture());
        DeviceAuditLog savedAudit = auditCaptor.getValue();
        assertThat(savedAudit.getDeviceId()).isEqualTo("DEV-00001");
        assertThat(savedAudit.getActorId()).isEqualTo(2L);
        assertThat(savedAudit.getAction()).isEqualTo(AuditAction.BLOCK);
        assertThat(savedAudit.getReason()).isEqualTo("악성코드 의심");
        assertThat(savedAudit.getCreatedAt()).isEqualTo(BASE_TIME);
    }

    @Test
    @DisplayName("단말 해제 시 isBlocked가 false로 변경되고 UNBLOCK 감사 로그 저장이 호출된다")
    void unblockDevice_updatesStatusAndSavesUnblockAuditLog() {
        DeviceInfo device = createDevice("DEV-00001", "DEV", true, BASE_TIME.minusMinutes(1));
        given(deviceInfoRepository.findById("DEV-00001")).willReturn(Optional.of(device));

        DeviceBlockResponse response = deviceService.unblockDevice("DEV-00001", 2L, "백신 조치 완료");

        assertThat(device.isBlocked()).isFalse();
        assertThat(response.blocked()).isFalse();
        assertThat(response.action()).isEqualTo(AuditAction.UNBLOCK);

        ArgumentCaptor<DeviceAuditLog> auditCaptor = ArgumentCaptor.forClass(DeviceAuditLog.class);
        verify(deviceAuditLogRepository).save(auditCaptor.capture());
        DeviceAuditLog savedAudit = auditCaptor.getValue();
        assertThat(savedAudit.getDeviceId()).isEqualTo("DEV-00001");
        assertThat(savedAudit.getActorId()).isEqualTo(2L);
        assertThat(savedAudit.getAction()).isEqualTo(AuditAction.UNBLOCK);
        assertThat(savedAudit.getReason()).isEqualTo("백신 조치 완료");
        assertThat(savedAudit.getCreatedAt()).isEqualTo(BASE_TIME);
    }

    @Test
    @DisplayName("존재하지 않는 deviceId 차단 시 404 예외가 발생하고 감사 로그가 저장되지 않는다")
    void blockDevice_unknownDevice_throws404AndDoesNotSaveAuditLog() {
        given(deviceInfoRepository.findById("UNKNOWN")).willReturn(Optional.empty());

        assertThatThrownBy(() -> deviceService.blockDevice("UNKNOWN", 2L, "차단 사유"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException businessEx = (BusinessException) ex;
                    assertThat(businessEx.getErrorCode()).isEqualTo(ErrorCode.DEVICE_NOT_FOUND);
                    assertThat(businessEx.getErrorCode().getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                });

        verify(deviceAuditLogRepository, never()).save(any());
    }

    @Test
    @DisplayName("존재하지 않는 deviceId 해제 시 404 예외가 발생하고 감사 로그가 저장되지 않는다")
    void unblockDevice_unknownDevice_throws404AndDoesNotSaveAuditLog() {
        given(deviceInfoRepository.findById("UNKNOWN")).willReturn(Optional.empty());

        assertThatThrownBy(() -> deviceService.unblockDevice("UNKNOWN", 2L, "해제 사유"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException businessEx = (BusinessException) ex;
                    assertThat(businessEx.getErrorCode()).isEqualTo(ErrorCode.DEVICE_NOT_FOUND);
                    assertThat(businessEx.getErrorCode().getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                });

        verify(deviceAuditLogRepository, never()).save(any());
    }

    private DeviceInfo createDevice(String id, String department, boolean blocked, LocalDateTime lastReportedAt) {
        return DeviceInfo.of(
                id,
                "secret-" + id,
                department,
                "10.0.0.1",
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
