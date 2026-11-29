package com.iamwotjr.mlsoft_work.device.repository;

import com.iamwotjr.mlsoft_work.device.domain.DeviceInfo;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;

public interface DeviceInfoRepository extends JpaRepository<DeviceInfo, String> {

    Page<DeviceInfo> findByLastReportedAtBefore(LocalDateTime threshold, Pageable pageable);

    Page<DeviceInfo> findByDepartmentAndLastReportedAtBefore(
            String department,
            LocalDateTime threshold,
            Pageable pageable
    );
}
