package com.iamwotjr.mlsoft_work.device.dto;

import java.time.LocalDateTime;

public record DeviceStatusReportResponse(
        String deviceId,
        LocalDateTime receivedAt,
        boolean blocked
) {
}
