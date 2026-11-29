package com.iamwotjr.mlsoft_work.device.dto;

import com.iamwotjr.mlsoft_work.device.domain.DeviceInfo;
import org.springframework.data.domain.Page;

import java.util.List;

public record UnreportedDevicePageResponse(
        List<UnreportedDeviceResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext
) {
    public static UnreportedDevicePageResponse from(Page<DeviceInfo> devicePage) {
        List<UnreportedDeviceResponse> items = devicePage.getContent().stream()
                .map(UnreportedDeviceResponse::from)
                .toList();
        return new UnreportedDevicePageResponse(
                items,
                devicePage.getNumber(),
                devicePage.getSize(),
                devicePage.getTotalElements(),
                devicePage.getTotalPages(),
                devicePage.hasNext()
        );
    }
}
