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
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class DeviceService {

    private static final long UNREPORTED_THRESHOLD_MINUTES = 5L;
    private static final int MAX_PAGE_SIZE = 1000;

    private final DeviceInfoRepository deviceInfoRepository;
    private final DeviceStateLogRepository deviceStateLogRepository;
    private final DeviceAuditLogRepository deviceAuditLogRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public Optional<String> findSecretKey(String deviceId) {
        if (deviceId == null || deviceId.isBlank()) {
            return Optional.empty();
        }
        return deviceInfoRepository.findById(deviceId)
                .map(DeviceInfo::getSecretKey);
    }

    @Transactional
    public DeviceStatusReportResponse reportStatus(DeviceStatusReportRequest request) {
        DeviceInfo deviceInfo = getDeviceOrThrow(request.deviceId());

        LocalDateTime receivedAt = LocalDateTime.now(clock);
        LocalDateTime reportedAtSeoul = request.reportedAt()
                .atZoneSameInstant(TimeConfig.SEOUL_ZONE)
                .toLocalDateTime();

        deviceInfo.recordStatus(
                request.ip(),
                request.mac(),
                request.os(),
                request.agentVersion(),
                request.antivirusRunning(),
                request.antivirusUpdatedAt(),
                receivedAt
        );

        DeviceStateLog stateLog = DeviceStateLog.of(
                deviceInfo.getDeviceId(),
                request.ip(),
                request.mac(),
                request.os(),
                request.agentVersion(),
                request.antivirusRunning(),
                request.antivirusUpdatedAt(),
                reportedAtSeoul,
                receivedAt
        );
        deviceStateLogRepository.save(stateLog);

        return new DeviceStatusReportResponse(
                deviceInfo.getDeviceId(),
                receivedAt,
                deviceInfo.isBlocked()
        );
    }

    @Transactional(readOnly = true)
    public UnreportedDevicePageResponse getUnreportedDevices(String department, int page, int size) {
        if (page < 0 || size <= 0 || size > MAX_PAGE_SIZE) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "유효하지 않은 페이지 요청입니다.");
        }

        LocalDateTime threshold = LocalDateTime.now(clock).minusMinutes(UNREPORTED_THRESHOLD_MINUTES);
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "lastReportedAt"));

        Page<DeviceInfo> result;
        if (department == null || department.isBlank()) {
            result = deviceInfoRepository.findByLastReportedAtBefore(threshold, pageable);
        } else {
            result = deviceInfoRepository.findByDepartmentAndLastReportedAtBefore(
                    department.trim(),
                    threshold,
                    pageable
            );
        }

        return UnreportedDevicePageResponse.from(result);
    }

    @Transactional
    public DeviceBlockResponse blockDevice(String deviceId, Long actorId, String reason) {
        DeviceInfo deviceInfo = getDeviceOrThrow(deviceId);
        LocalDateTime now = LocalDateTime.now(clock);

        deviceInfo.block(now);
        deviceAuditLogRepository.save(
                DeviceAuditLog.of(deviceId, actorId, AuditAction.BLOCK, reason, now)
        );

        return new DeviceBlockResponse(
                deviceInfo.getDeviceId(),
                deviceInfo.isBlocked(),
                AuditAction.BLOCK,
                reason,
                actorId,
                now
        );
    }

    @Transactional
    public DeviceBlockResponse unblockDevice(String deviceId, Long actorId, String reason) {
        DeviceInfo deviceInfo = getDeviceOrThrow(deviceId);
        LocalDateTime now = LocalDateTime.now(clock);

        deviceInfo.unblock(now);
        deviceAuditLogRepository.save(
                DeviceAuditLog.of(deviceId, actorId, AuditAction.UNBLOCK, reason, now)
        );

        return new DeviceBlockResponse(
                deviceInfo.getDeviceId(),
                deviceInfo.isBlocked(),
                AuditAction.UNBLOCK,
                reason,
                actorId,
                now
        );
    }

    private DeviceInfo getDeviceOrThrow(String deviceId) {
        return deviceInfoRepository.findById(deviceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DEVICE_NOT_FOUND));
    }
}
