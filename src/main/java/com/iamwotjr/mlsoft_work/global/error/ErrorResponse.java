package com.iamwotjr.mlsoft_work.global.error;

import java.time.LocalDateTime;

public record ErrorResponse(
        String errorCode,
        String message,
        LocalDateTime timestamp
) {
    public static ErrorResponse of(ErrorCode errorCode, LocalDateTime timestamp) {
        return new ErrorResponse(errorCode.name(), errorCode.getDefaultMessage(), timestamp);
    }

    public static ErrorResponse of(ErrorCode errorCode, String message, LocalDateTime timestamp) {
        return new ErrorResponse(errorCode.name(), message, timestamp);
    }
}
