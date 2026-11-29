package com.iamwotjr.mlsoft_work.device.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public record DeviceStatusReportRequest(
        @NotBlank(message = "deviceId는 필수입니다.")
        String deviceId,
        String ip,
        String mac,
        String os,
        String agentVersion,
        Boolean antivirusRunning,
        LocalDate antivirusUpdatedAt,
        @NotNull(message = "reportedAt은 필수입니다.")
        OffsetDateTime reportedAt
) {
}
