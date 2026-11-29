package com.iamwotjr.mlsoft_work.device.dto;

import jakarta.validation.constraints.NotBlank;

public record DeviceBlockRequest(
        @NotBlank(message = "사유(reason)는 필수입니다.")
        String reason
) {
}
