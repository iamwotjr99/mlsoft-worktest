package com.iamwotjr.mlsoft_work.global.auth;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.HexFormat;
import java.util.Locale;

@Component
@RequiredArgsConstructor
public class HmacVerifier {

    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final Duration MAX_TIMESTAMP_DRIFT = Duration.ofMinutes(5);

    private final Clock clock;

    public boolean verify(String secretKey, String timestampHeader, String rawBody, String providedSignature) {
        if (secretKey == null || secretKey.isBlank()
                || timestampHeader == null || timestampHeader.isBlank()
                || rawBody == null
                || providedSignature == null || providedSignature.isBlank()) {
            return false;
        }

        Instant requestInstant = parseTimestamp(timestampHeader);
        if (requestInstant == null) {
            return false;
        }

        Duration drift = Duration.between(requestInstant, Instant.now(clock)).abs();
        if (drift.compareTo(MAX_TIMESTAMP_DRIFT) > 0) {
            return false;
        }

        String expectedSignature = sign(secretKey, timestampHeader, rawBody);
        return MessageDigest.isEqual(
                expectedSignature.getBytes(StandardCharsets.UTF_8),
                providedSignature.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)
        );
    }

    public String sign(String secretKey, String timestamp, String rawBody) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            SecretKeySpec keySpec = new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), HMAC_SHA256);
            mac.init(keySpec);
            String payload = timestamp + ":" + rawBody;
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 signature", e);
        }
    }

    private Instant parseTimestamp(String timestampHeader) {
        String trimmed = timestampHeader.trim();
        if (trimmed.matches("^-?\\d+$")) {
            try {
                return Instant.ofEpochSecond(Long.parseLong(trimmed));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        try {
            return OffsetDateTime.parse(trimmed).toInstant();
        } catch (DateTimeParseException ignored) {
            try {
                return Instant.parse(trimmed);
            } catch (DateTimeParseException e) {
                return null;
            }
        }
    }
}
