package com.iamwotjr.mlsoft_work.device.dto;

import com.iamwotjr.mlsoft_work.device.domain.AuditAction;

import java.time.LocalDateTime;

public record DeviceBlockResponse(
        String deviceId,
        boolean blocked,
        AuditAction action,
        String reason,
        Long actorId,
        LocalDateTime processedAt
) {
}
