package com.iamwotjr.mlsoft_work.global.auth;

import com.iamwotjr.mlsoft_work.device.service.DeviceService;
import com.iamwotjr.mlsoft_work.global.error.BusinessException;
import com.iamwotjr.mlsoft_work.global.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
@RequiredArgsConstructor
public class DeviceHmacInterceptor implements HandlerInterceptor {

    public static final String HEADER_DEVICE_ID = "X-Device-Id";
    public static final String HEADER_TIMESTAMP = "X-Timestamp";
    public static final String HEADER_SIGNATURE = "X-Signature";
    public static final String AUTHENTICATED_DEVICE_ID_ATTR = "authenticatedDeviceId";

    private final DeviceService deviceService;
    private final HmacVerifier hmacVerifier;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        String deviceId = request.getHeader(HEADER_DEVICE_ID);
        String timestamp = request.getHeader(HEADER_TIMESTAMP);
        String signature = request.getHeader(HEADER_SIGNATURE);

        if (deviceId == null || deviceId.isBlank()
                || timestamp == null || timestamp.isBlank()
                || signature == null || signature.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_DEVICE_SIGNATURE, "필수 단말 인증 헤더가 누락되었습니다.");
        }

        String secretKey = deviceService.findSecretKey(deviceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_DEVICE_SIGNATURE, "등록되지 않은 단말입니다."));

        String rawBody = extractRawBody(request);
        if (!hmacVerifier.verify(secretKey, timestamp, rawBody, signature)) {
            throw new BusinessException(ErrorCode.INVALID_DEVICE_SIGNATURE, "단말 서명 또는 타임스탬프가 유효하지 않습니다.");
        }

        request.setAttribute(AUTHENTICATED_DEVICE_ID_ATTR, deviceId);
        return true;
    }

    private String extractRawBody(HttpServletRequest request) throws IOException {
        if (request instanceof CachedBodyHttpServletRequest cachedRequest) {
            return cachedRequest.getRawBody();
        }
        return new String(request.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }
}
