package com.iamwotjr.mlsoft_work.device.repository;

import com.iamwotjr.mlsoft_work.device.domain.DeviceInfo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class DeviceInfoRepositoryTest {

    private static final LocalDateTime BASE_TIME = LocalDateTime.of(2026, 11, 29, 15, 0, 0);
    private static final LocalDateTime THRESHOLD = BASE_TIME.minusMinutes(5);

    @Autowired
    private DeviceInfoRepository deviceInfoRepository;

    @Test
    @DisplayName("5분 경계값 검증: 4분 59초 전과 딱 5분 00초 전 단말은 제외되고, 5분 01초 전 단말만 조회된다")
    void findByLastReportedAtBefore_fiveMinuteBoundary() {
        DeviceInfo reported4m59sAgo = createDevice("DEV-4M59S", "DEV", BASE_TIME.minusMinutes(4).minusSeconds(59));
        DeviceInfo reported5m00sAgo = createDevice("DEV-5M00S", "DEV", BASE_TIME.minusMinutes(5));
        DeviceInfo reported5m01sAgo = createDevice("DEV-5M01S", "DEV", BASE_TIME.minusMinutes(5).minusSeconds(1));

        deviceInfoRepository.saveAllAndFlush(List.of(reported4m59sAgo, reported5m00sAgo, reported5m01sAgo));

        Page<DeviceInfo> result = deviceInfoRepository.findByLastReportedAtBefore(
                THRESHOLD,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "lastReportedAt"))
        );

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent())
                .extracting(DeviceInfo::getDeviceId)
                .containsExactly("DEV-5M01S");
    }

    @Test
    @DisplayName("부서 필터링: 지정된 부서의 5분 초과 미보고 단말만 반환된다")
    void findByDepartmentAndLastReportedAtBefore_filtersByDepartmentAndThreshold() {
        DeviceInfo devUnreported = createDevice("DEV-UNREP-1", "DEV", BASE_TIME.minusMinutes(10));
        DeviceInfo devNormal = createDevice("DEV-NORM-1", "DEV", BASE_TIME.minusMinutes(2));
        DeviceInfo secUnreported = createDevice("SEC-UNREP-1", "SEC", BASE_TIME.minusMinutes(15));

        deviceInfoRepository.saveAllAndFlush(List.of(devUnreported, devNormal, secUnreported));

        Page<DeviceInfo> result = deviceInfoRepository.findByDepartmentAndLastReportedAtBefore(
                "DEV",
                THRESHOLD,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "lastReportedAt"))
        );

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent())
                .extracting(DeviceInfo::getDeviceId)
                .containsExactly("DEV-UNREP-1");
    }

    @Test
    @DisplayName("페이징 및 정렬: page, size에 맞게 정확한 건수와 totalElements가 반환되고 last_reported_at 오름차순이 유지된다")
    void findByLastReportedAtBefore_paginationAndAscendingSort() {
        DeviceInfo oldest = createDevice("DEV-1", "DEV", BASE_TIME.minusMinutes(30));
        DeviceInfo second = createDevice("DEV-2", "SEC", BASE_TIME.minusMinutes(20));
        DeviceInfo third = createDevice("DEV-3", "DEV", BASE_TIME.minusMinutes(15));
        DeviceInfo fourth = createDevice("DEV-4", "HR", BASE_TIME.minusMinutes(10));
        DeviceInfo fifth = createDevice("DEV-5", "FIN", BASE_TIME.minusMinutes(6));
        DeviceInfo normal = createDevice("DEV-NORM", "DEV", BASE_TIME.minusMinutes(1));

        deviceInfoRepository.saveAllAndFlush(List.of(third, normal, fifth, oldest, fourth, second));

        PageRequest firstPageReq = PageRequest.of(0, 2, Sort.by(Sort.Direction.ASC, "lastReportedAt"));
        PageRequest secondPageReq = PageRequest.of(1, 2, Sort.by(Sort.Direction.ASC, "lastReportedAt"));

        Page<DeviceInfo> page0 = deviceInfoRepository.findByLastReportedAtBefore(THRESHOLD, firstPageReq);
        Page<DeviceInfo> page1 = deviceInfoRepository.findByLastReportedAtBefore(THRESHOLD, secondPageReq);

        assertThat(page0.getTotalElements()).isEqualTo(5);
        assertThat(page0.getTotalPages()).isEqualTo(3);
        assertThat(page0.getContent())
                .extracting(DeviceInfo::getDeviceId)
                .containsExactly("DEV-1", "DEV-2");

        assertThat(page1.getTotalElements()).isEqualTo(5);
        assertThat(page1.getContent())
                .extracting(DeviceInfo::getDeviceId)
                .containsExactly("DEV-3", "DEV-4");
    }

    private DeviceInfo createDevice(String id, String department, LocalDateTime lastReportedAt) {
        return DeviceInfo.of(
                id,
                "secret-" + id,
                department,
                "10.1.0.1",
                "00:1A:2B:00:00:01",
                "Windows 11 Pro",
                "1.2.0",
                true,
                LocalDate.of(2026, 11, 25),
                false,
                lastReportedAt
        );
    }
}
