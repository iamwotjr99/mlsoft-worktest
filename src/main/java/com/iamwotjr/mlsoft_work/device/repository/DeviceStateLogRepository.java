package com.iamwotjr.mlsoft_work.device.repository;

import com.iamwotjr.mlsoft_work.device.domain.DeviceStateLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DeviceStateLogRepository extends JpaRepository<DeviceStateLog, Long> {

    List<DeviceStateLog> findByDeviceIdOrderByReceivedAtDesc(String deviceId);
}
