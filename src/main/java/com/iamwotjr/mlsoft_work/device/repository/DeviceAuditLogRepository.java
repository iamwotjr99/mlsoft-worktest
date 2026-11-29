package com.iamwotjr.mlsoft_work.device.repository;

import com.iamwotjr.mlsoft_work.device.domain.DeviceAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DeviceAuditLogRepository extends JpaRepository<DeviceAuditLog, Long> {

    List<DeviceAuditLog> findByDeviceIdOrderByCreatedAtDesc(String deviceId);
}
