package com.iamwotjr.mlsoft_work.device.controller;

import com.iamwotjr.mlsoft_work.device.domain.AuditAction;
import com.iamwotjr.mlsoft_work.device.dto.DeviceBlockResponse;
import com.iamwotjr.mlsoft_work.device.dto.DeviceStatusReportRequest;
import com.iamwotjr.mlsoft_work.device.dto.DeviceStatusReportResponse;
import com.iamwotjr.mlsoft_work.device.dto.UnreportedDevicePageResponse;
import com.iamwotjr.mlsoft_work.device.service.DeviceService;
import com.iamwotjr.mlsoft_work.global.auth.AdminAuthInterceptor;
import com.iamwotjr.mlsoft_work.global.auth.CachedBodyRequestFilter;
import com.iamwotjr.mlsoft_work.global.auth.CurrentMemberIdArgumentResolver;
import com.iamwotjr.mlsoft_work.global.auth.DeviceHmacInterceptor;
import com.iamwotjr.mlsoft_work.global.auth.HmacVerifier;
import com.iamwotjr.mlsoft_work.global.config.TimeConfig;
import com.iamwotjr.mlsoft_work.global.config.WebMvcConfig;
import com.iamwotjr.mlsoft_work.global.error.BusinessException;
import com.iamwotjr.mlsoft_work.global.error.ErrorCode;
import com.iamwotjr.mlsoft_work.global.error.GlobalExceptionHandler;
import com.iamwotjr.mlsoft_work.member.domain.Member;
import com.iamwotjr.mlsoft_work.member.domain.Role;
import com.iamwotjr.mlsoft_work.member.service.MemberService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DeviceController.class)
@Import({
        WebMvcConfig.class,
        AdminAuthInterceptor.class,
        DeviceHmacInterceptor.class,
        CurrentMemberIdArgumentResolver.class,
        CachedBodyRequestFilter.class,
        HmacVerifier.class,
        GlobalExceptionHandler.class,
        DeviceControllerTest.FixedClockConfig.class
})
class DeviceControllerTest {

    private static final LocalDateTime BASE_TIME = LocalDateTime.of(2026, 11, 29, 15, 0, 0);
    private static final Instant BASE_INSTANT = BASE_TIME.atZone(TimeConfig.SEOUL_ZONE).toInstant();
    private static final String DEVICE_ID = "DEV-00001";
    private static final String SECRET_KEY = "secret-key-00001";

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        Clock clock() {
            return Clock.fixed(BASE_INSTANT, TimeConfig.SEOUL_ZONE);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private HmacVerifier hmacVerifier;

    @MockitoBean
    private DeviceService deviceService;

    @MockitoBean
    private MemberService memberService;

    @Test
    @DisplayName("Authorization 헤더 누락 시 401 Unauthorized와 일관된 에러 JSON을 반환한다")
    void unreported_missingAuthHeader_returns401() throws Exception {
        mockMvc.perform(get("/api/devices/unreported"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value(ErrorCode.UNAUTHORIZED.name()))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    @DisplayName("미등록 토큰 요청 시 401 Unauthorized와 일관된 에러 JSON을 반환한다")
    void unreported_unknownToken_returns401() throws Exception {
        given(memberService.authenticate("invalid-token"))
                .willThrow(new BusinessException(ErrorCode.UNAUTHORIZED, "등록되지 않은 인증 토큰입니다."));

        mockMvc.perform(get("/api/devices/unreported")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value(ErrorCode.UNAUTHORIZED.name()))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    @DisplayName("VIEWER 토큰으로 미보고 단말 조회 시 200 OK를 반환한다")
    void unreported_viewerToken_returns200() throws Exception {
        Member viewer = Member.withId(1L, "viewer1", Role.VIEWER, "viewer-token-001");
        given(memberService.authenticate("viewer-token-001")).willReturn(viewer);
        given(deviceService.getUnreportedDevices("DEV", 0, 20))
                .willReturn(new UnreportedDevicePageResponse(List.of(), 0, 20, 0, 0, false));

        mockMvc.perform(get("/api/devices/unreported")
                        .param("department", "DEV")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer viewer-token-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20));
    }

    @Test
    @DisplayName("VIEWER 토큰으로 단말 차단 요청 시 403 Forbidden을 반환한다")
    void blockDevice_viewerToken_returns403() throws Exception {
        Member viewer = Member.withId(1L, "viewer1", Role.VIEWER, "viewer-token-001");
        given(memberService.authenticate("viewer-token-001")).willReturn(viewer);

        mockMvc.perform(post("/api/devices/{id}/block", DEVICE_ID)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer viewer-token-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"보안 위반\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(ErrorCode.FORBIDDEN.name()))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        verify(deviceService, never()).blockDevice(any(), any(), any());
    }

    @Test
    @DisplayName("VIEWER 토큰으로 단말 해제 요청 시 403 Forbidden을 반환한다")
    void unblockDevice_viewerToken_returns403() throws Exception {
        Member viewer = Member.withId(1L, "viewer1", Role.VIEWER, "viewer-token-001");
        given(memberService.authenticate("viewer-token-001")).willReturn(viewer);

        mockMvc.perform(post("/api/devices/{id}/unblock", DEVICE_ID)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer viewer-token-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"조치 완료\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(ErrorCode.FORBIDDEN.name()))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        verify(deviceService, never()).unblockDevice(any(), any(), any());
    }

    @Test
    @DisplayName("ADMIN 토큰으로 단말 차단 요청 시 200 OK를 반환한다")
    void blockDevice_adminToken_returns200() throws Exception {
        Member admin = Member.withId(2L, "admin1", Role.ADMIN, "admin-token-001");
        given(memberService.authenticate("admin-token-001")).willReturn(admin);
        given(deviceService.blockDevice(eq(DEVICE_ID), eq(2L), eq("악성코드 탐지")))
                .willReturn(new DeviceBlockResponse(DEVICE_ID, true, AuditAction.BLOCK, "악성코드 탐지", 2L, BASE_TIME));

        mockMvc.perform(post("/api/devices/{id}/block", DEVICE_ID)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"악성코드 탐지\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deviceId").value(DEVICE_ID))
                .andExpect(jsonPath("$.blocked").value(true))
                .andExpect(jsonPath("$.action").value("BLOCK"));
    }

    @Test
    @DisplayName("ADMIN 토큰으로 단말 해제 요청 시 200 OK를 반환한다")
    void unblockDevice_adminToken_returns200() throws Exception {
        Member admin = Member.withId(2L, "admin1", Role.ADMIN, "admin-token-001");
        given(memberService.authenticate("admin-token-001")).willReturn(admin);
        given(deviceService.unblockDevice(eq(DEVICE_ID), eq(2L), eq("조치 완료")))
                .willReturn(new DeviceBlockResponse(DEVICE_ID, false, AuditAction.UNBLOCK, "조치 완료", 2L, BASE_TIME));

        mockMvc.perform(post("/api/devices/{id}/unblock", DEVICE_ID)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"조치 완료\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deviceId").value(DEVICE_ID))
                .andExpect(jsonPath("$.blocked").value(false))
                .andExpect(jsonPath("$.action").value("UNBLOCK"));
    }

    @Test
    @DisplayName("유효한 단말 HMAC 서명 요청 시 본문 캐싱 필터와 @RequestBody가 충돌 없이 200 OK를 반환한다")
    void reportStatus_validHmac_returns200() throws Exception {
        String body = """
                {
                  "deviceId": "DEV-00001",
                  "ip": "10.1.0.10",
                  "mac": "00:1A:2B:00:00:01",
                  "os": "macOS 15.2",
                  "agentVersion": "1.3.0",
                  "antivirusRunning": true,
                  "antivirusUpdatedAt": "2026-11-29",
                  "reportedAt": "2026-11-29T14:59:30+09:00"
                }
                """;
        String timestamp = String.valueOf(BASE_INSTANT.getEpochSecond());
        String signature = hmacVerifier.sign(SECRET_KEY, timestamp, body);

        given(deviceService.findSecretKey(DEVICE_ID)).willReturn(Optional.of(SECRET_KEY));
        given(deviceService.reportStatus(any(DeviceStatusReportRequest.class)))
                .willReturn(new DeviceStatusReportResponse(DEVICE_ID, BASE_TIME, false));

        mockMvc.perform(post("/api/devices/status")
                        .header(DeviceHmacInterceptor.HEADER_DEVICE_ID, DEVICE_ID)
                        .header(DeviceHmacInterceptor.HEADER_TIMESTAMP, timestamp)
                        .header(DeviceHmacInterceptor.HEADER_SIGNATURE, signature)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deviceId").value(DEVICE_ID))
                .andExpect(jsonPath("$.blocked").value(false));
    }

    @Test
    @DisplayName("위조된 HMAC 서명 요청 시 401 Unauthorized를 반환한다")
    void reportStatus_forgedSignature_returns401() throws Exception {
        String body = """
                {"deviceId":"DEV-00001","reportedAt":"2026-11-29T14:59:30+09:00"}
                """;
        String timestamp = String.valueOf(BASE_INSTANT.getEpochSecond());

        given(deviceService.findSecretKey(DEVICE_ID)).willReturn(Optional.of(SECRET_KEY));

        mockMvc.perform(post("/api/devices/status")
                        .header(DeviceHmacInterceptor.HEADER_DEVICE_ID, DEVICE_ID)
                        .header(DeviceHmacInterceptor.HEADER_TIMESTAMP, timestamp)
                        .header(DeviceHmacInterceptor.HEADER_SIGNATURE, "forged-invalid-signature")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value(ErrorCode.INVALID_DEVICE_SIGNATURE.name()))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        verify(deviceService, never()).reportStatus(any());
    }

    @Test
    @DisplayName("만료된 타임스탬프(5분 1초 초과) 요청 시 서명이 일치해도 401 Unauthorized를 반환한다")
    void reportStatus_expiredTimestamp_returns401() throws Exception {
        String body = """
                {"deviceId":"DEV-00001","reportedAt":"2026-11-29T14:54:00+09:00"}
                """;
        String expiredTimestamp = String.valueOf(BASE_INSTANT.minusSeconds(301).getEpochSecond());
        String signature = hmacVerifier.sign(SECRET_KEY, expiredTimestamp, body);

        given(deviceService.findSecretKey(DEVICE_ID)).willReturn(Optional.of(SECRET_KEY));

        mockMvc.perform(post("/api/devices/status")
                        .header(DeviceHmacInterceptor.HEADER_DEVICE_ID, DEVICE_ID)
                        .header(DeviceHmacInterceptor.HEADER_TIMESTAMP, expiredTimestamp)
                        .header(DeviceHmacInterceptor.HEADER_SIGNATURE, signature)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value(ErrorCode.INVALID_DEVICE_SIGNATURE.name()))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        verify(deviceService, never()).reportStatus(any());
    }

    @Test
    @DisplayName("미래로 5분 1초 초과된 타임스탬프 요청 시 401 Unauthorized를 반환한다")
    void reportStatus_futureTimestampExceeded_returns401() throws Exception {
        String body = """
                {"deviceId":"DEV-00001","reportedAt":"2026-11-29T15:06:00+09:00"}
                """;
        String futureTimestamp = String.valueOf(BASE_INSTANT.plusSeconds(301).getEpochSecond());
        String signature = hmacVerifier.sign(SECRET_KEY, futureTimestamp, body);

        given(deviceService.findSecretKey(DEVICE_ID)).willReturn(Optional.of(SECRET_KEY));

        mockMvc.perform(post("/api/devices/status")
                        .header(DeviceHmacInterceptor.HEADER_DEVICE_ID, DEVICE_ID)
                        .header(DeviceHmacInterceptor.HEADER_TIMESTAMP, futureTimestamp)
                        .header(DeviceHmacInterceptor.HEADER_SIGNATURE, signature)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value(ErrorCode.INVALID_DEVICE_SIGNATURE.name()));
    }

    @Test
    @DisplayName("상태 보고 시 필수 필드(deviceId, reportedAt) 누락 시 400 Bad Request와 일관된 에러 JSON을 반환한다")
    void reportStatus_missingRequiredFields_returns400() throws Exception {
        String body = """
                {"ip":"10.1.0.10"}
                """;
        String timestamp = String.valueOf(BASE_INSTANT.getEpochSecond());
        String signature = hmacVerifier.sign(SECRET_KEY, timestamp, body);

        given(deviceService.findSecretKey(DEVICE_ID)).willReturn(Optional.of(SECRET_KEY));

        mockMvc.perform(post("/api/devices/status")
                        .header(DeviceHmacInterceptor.HEADER_DEVICE_ID, DEVICE_ID)
                        .header(DeviceHmacInterceptor.HEADER_TIMESTAMP, timestamp)
                        .header(DeviceHmacInterceptor.HEADER_SIGNATURE, signature)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value(ErrorCode.INVALID_INPUT_VALUE.name()))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        verify(deviceService, never()).reportStatus(any());
    }

    @Test
    @DisplayName("차단 요청 시 reason이 빈 문자열이면 400 Bad Request와 일관된 에러 JSON을 반환한다")
    void blockDevice_emptyReason_returns400() throws Exception {
        Member admin = Member.withId(2L, "admin1", Role.ADMIN, "admin-token-001");
        given(memberService.authenticate("admin-token-001")).willReturn(admin);

        mockMvc.perform(post("/api/devices/{id}/block", DEVICE_ID)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value(ErrorCode.INVALID_INPUT_VALUE.name()))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        verify(deviceService, never()).blockDevice(any(), any(), any());
    }

    @Test
    @DisplayName("해제 요청 시 reason이 공백이면 400 Bad Request와 일관된 에러 JSON을 반환한다")
    void unblockDevice_blankReason_returns400() throws Exception {
        Member admin = Member.withId(2L, "admin1", Role.ADMIN, "admin-token-001");
        given(memberService.authenticate("admin-token-001")).willReturn(admin);

        mockMvc.perform(post("/api/devices/{id}/unblock", DEVICE_ID)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value(ErrorCode.INVALID_INPUT_VALUE.name()))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        verify(deviceService, never()).unblockDevice(any(), any(), any());
    }
}
