package com.iamwotjr.mlsoft_work.device.controller;

import com.iamwotjr.mlsoft_work.device.dto.DeviceBlockRequest;
import com.iamwotjr.mlsoft_work.device.dto.DeviceBlockResponse;
import com.iamwotjr.mlsoft_work.device.dto.DeviceStatusReportRequest;
import com.iamwotjr.mlsoft_work.device.dto.DeviceStatusReportResponse;
import com.iamwotjr.mlsoft_work.device.dto.UnreportedDevicePageResponse;
import com.iamwotjr.mlsoft_work.device.service.DeviceService;
import com.iamwotjr.mlsoft_work.global.auth.CurrentMemberId;
import com.iamwotjr.mlsoft_work.global.auth.DeviceHmacInterceptor;
import com.iamwotjr.mlsoft_work.global.auth.RequireRole;
import com.iamwotjr.mlsoft_work.global.error.BusinessException;
import com.iamwotjr.mlsoft_work.global.error.ErrorCode;
import com.iamwotjr.mlsoft_work.member.domain.Role;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/devices")
public class DeviceController {

    private final DeviceService deviceService;

    @PostMapping("/status")
    public ResponseEntity<DeviceStatusReportResponse> reportStatus(
            @RequestAttribute(name = DeviceHmacInterceptor.AUTHENTICATED_DEVICE_ID_ATTR, required = false)
            String authenticatedDeviceId,
            @Valid @RequestBody DeviceStatusReportRequest request
    ) {
        if (authenticatedDeviceId != null && !authenticatedDeviceId.equals(request.deviceId())) {
            throw new BusinessException(ErrorCode.INVALID_DEVICE_SIGNATURE, "요청 헤더와 본문의 단말 ID가 일치하지 않습니다.");
        }
        return ResponseEntity.ok(deviceService.reportStatus(request));
    }

    @GetMapping("/unreported")
    public ResponseEntity<UnreportedDevicePageResponse> getUnreportedDevices(
            @RequestParam(required = false) String department,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(deviceService.getUnreportedDevices(department, page, size));
    }

    @RequireRole(Role.ADMIN)
    @PostMapping("/{deviceId}/block")
    public ResponseEntity<DeviceBlockResponse> blockDevice(
            @PathVariable String deviceId,
            @CurrentMemberId Long actorId,
            @Valid @RequestBody DeviceBlockRequest request
    ) {
        return ResponseEntity.ok(deviceService.blockDevice(deviceId, actorId, request.reason()));
    }

    @RequireRole(Role.ADMIN)
    @PostMapping("/{deviceId}/unblock")
    public ResponseEntity<DeviceBlockResponse> unblockDevice(
            @PathVariable String deviceId,
            @CurrentMemberId Long actorId,
            @Valid @RequestBody DeviceBlockRequest request
    ) {
        return ResponseEntity.ok(deviceService.unblockDevice(deviceId, actorId, request.reason()));
    }
}
