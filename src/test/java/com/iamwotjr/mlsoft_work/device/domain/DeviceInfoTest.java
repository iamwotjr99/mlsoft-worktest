package com.iamwotjr.mlsoft_work.device.domain;

import com.iamwotjr.mlsoft_work.global.error.BusinessException;
import com.iamwotjr.mlsoft_work.global.error.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeviceInfoTest {

    private static final LocalDateTime INITIAL_TIME = LocalDateTime.of(2026, 11, 29, 12, 0, 0);

    @Test
    @DisplayName("정상 상태 보고 시 lastReportedAt이 서버 수신 시각으로 갱신되고 최신 단말 상태가 함께 반영된다")
    void recordStatus_updatesLastReportedAtAndLatestState() {
        DeviceInfo device = createDevice(false);
        LocalDateTime receivedAt = LocalDateTime.of(2026, 11, 29, 12, 10, 30);
        LocalDate updatedAvDate = LocalDate.of(2026, 11, 29);

        device.recordStatus(
                "10.10.20.30",
                "AA:BB:CC:DD:EE:FF",
                "macOS 15.2",
                "2.0.0",
                false,
                updatedAvDate,
                receivedAt
        );

        assertThat(device.getLastReportedAt()).isEqualTo(receivedAt);
        assertThat(device.getUpdatedAt()).isEqualTo(receivedAt);
        assertThat(device.getIp()).isEqualTo("10.10.20.30");
        assertThat(device.getMac()).isEqualTo("AA:BB:CC:DD:EE:FF");
        assertThat(device.getOs()).isEqualTo("macOS 15.2");
        assertThat(device.getAgentVersion()).isEqualTo("2.0.0");
        assertThat(device.getAntivirusRunning()).isFalse();
        assertThat(device.getAntivirusUpdatedAt()).isEqualTo(updatedAvDate);
    }

    @Test
    @DisplayName("정상 단말을 차단하면 isBlocked가 true로 변경된다")
    void block_changesBlockedToTrue() {
        DeviceInfo device = createDevice(false);
        LocalDateTime now = LocalDateTime.of(2026, 11, 29, 12, 5, 0);

        device.block(now);

        assertThat(device.isBlocked()).isTrue();
        assertThat(device.getUpdatedAt()).isEqualTo(now);
    }

    @Test
    @DisplayName("차단된 단말을 해제하면 isBlocked가 false로 변경된다")
    void unblock_changesBlockedToFalse() {
        DeviceInfo device = createDevice(true);
        LocalDateTime now = LocalDateTime.of(2026, 11, 29, 12, 5, 0);

        device.unblock(now);

        assertThat(device.isBlocked()).isFalse();
        assertThat(device.getUpdatedAt()).isEqualTo(now);
    }

    @Test
    @DisplayName("이미 차단된 단말을 다시 차단하면 예외를 던진다")
    void block_alreadyBlocked_throwsException() {
        DeviceInfo device = createDevice(true);
        LocalDateTime now = LocalDateTime.of(2026, 11, 29, 12, 5, 0);

        assertThatThrownBy(() -> device.block(now))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.DEVICE_ALREADY_BLOCKED);
    }

    @Test
    @DisplayName("이미 해제된 단말을 다시 해제하면 예외를 던진다")
    void unblock_alreadyUnblocked_throwsException() {
        DeviceInfo device = createDevice(false);
        LocalDateTime now = LocalDateTime.of(2026, 11, 29, 12, 5, 0);

        assertThatThrownBy(() -> device.unblock(now))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.DEVICE_ALREADY_UNBLOCKED);
    }

    private DeviceInfo createDevice(boolean blocked) {
        return DeviceInfo.of(
                "DEV-00001",
                "secret-key-00001",
                "DEV",
                "10.1.0.1",
                "00:1A:2B:00:00:01",
                "Windows 11 Pro",
                "1.0.0",
                true,
                LocalDate.of(2026, 11, 20),
                blocked,
                INITIAL_TIME
        );
    }
}
