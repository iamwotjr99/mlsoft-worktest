package com.iamwotjr.mlsoft_work.device.dto;

import com.iamwotjr.mlsoft_work.device.domain.DeviceInfo;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record UnreportedDeviceResponse(
        String deviceId,
        String department,
        String ip,
        String mac,
        String os,
        String agentVersion,
        Boolean antivirusRunning,
        LocalDate antivirusUpdatedAt,
        boolean blocked,
        LocalDateTime lastReportedAt
) {
    public static UnreportedDeviceResponse from(DeviceInfo deviceInfo) {
        return new UnreportedDeviceResponse(
                deviceInfo.getDeviceId(),
                deviceInfo.getDepartment(),
                deviceInfo.getIp(),
                deviceInfo.getMac(),
                deviceInfo.getOs(),
                deviceInfo.getAgentVersion(),
                deviceInfo.getAntivirusRunning(),
                deviceInfo.getAntivirusUpdatedAt(),
                deviceInfo.isBlocked(),
                deviceInfo.getLastReportedAt()
        );
    }
}
