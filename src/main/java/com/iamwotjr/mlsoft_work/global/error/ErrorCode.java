package com.iamwotjr.mlsoft_work.global.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    INVALID_INPUT_VALUE(HttpStatus.BAD_REQUEST, "잘못된 요청 값입니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "인증에 실패했습니다."),
    INVALID_DEVICE_SIGNATURE(HttpStatus.UNAUTHORIZED, "단말 인증에 실패했습니다."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),
    DEVICE_NOT_FOUND(HttpStatus.NOT_FOUND, "단말을 찾을 수 없습니다."),
    DEVICE_ALREADY_BLOCKED(HttpStatus.CONFLICT, "이미 차단된 단말입니다."),
    DEVICE_ALREADY_UNBLOCKED(HttpStatus.CONFLICT, "이미 차단 해제된 단말입니다."),
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 내부 오류가 발생했습니다.");

    private final HttpStatus status;
    private final String defaultMessage;
}
