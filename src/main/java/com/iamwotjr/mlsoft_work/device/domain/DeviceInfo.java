package com.iamwotjr.mlsoft_work.device.domain;

import com.iamwotjr.mlsoft_work.global.error.BusinessException;
import com.iamwotjr.mlsoft_work.global.error.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Entity
@Table(
        name = "device_info",
        indexes = {
                @Index(name = "idx_device_dept_reported", columnList = "department, last_reported_at"),
                @Index(name = "idx_device_last_reported", columnList = "last_reported_at")
        }
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeviceInfo {

    @Id
    @Column(name = "device_id", nullable = false, length = 64)
    private String deviceId;

    @Column(name = "secret_key", nullable = false, length = 128)
    private String secretKey;

    @Column(name = "department", nullable = false, length = 64)
    private String department;

    @Column(name = "ip", length = 45)
    private String ip;

    @Column(name = "mac", length = 32)
    private String mac;

    @Column(name = "os", length = 100)
    private String os;

    @Column(name = "agent_version", length = 32)
    private String agentVersion;

    @Column(name = "antivirus_running")
    private Boolean antivirusRunning;

    @Column(name = "antivirus_updated_at")
    private LocalDate antivirusUpdatedAt;

    @Column(name = "is_blocked", nullable = false)
    private boolean blocked;

    @Column(name = "last_reported_at", nullable = false)
    private LocalDateTime lastReportedAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    private DeviceInfo(
            String deviceId,
            String secretKey,
            String department,
            String ip,
            String mac,
            String os,
            String agentVersion,
            Boolean antivirusRunning,
            LocalDate antivirusUpdatedAt,
            boolean blocked,
            LocalDateTime lastReportedAt,
            LocalDateTime updatedAt
    ) {
        this.deviceId = deviceId;
        this.secretKey = secretKey;
        this.department = department;
        this.ip = ip;
        this.mac = mac;
        this.os = os;
        this.agentVersion = agentVersion;
        this.antivirusRunning = antivirusRunning;
        this.antivirusUpdatedAt = antivirusUpdatedAt;
        this.blocked = blocked;
        this.lastReportedAt = lastReportedAt;
        this.updatedAt = updatedAt;
    }

    public static DeviceInfo of(
            String deviceId,
            String secretKey,
            String department,
            String ip,
            String mac,
            String os,
            String agentVersion,
            Boolean antivirusRunning,
            LocalDate antivirusUpdatedAt,
            boolean blocked,
            LocalDateTime lastReportedAt
    ) {
        return new DeviceInfo(
                deviceId,
                secretKey,
                department,
                ip,
                mac,
                os,
                agentVersion,
                antivirusRunning,
                antivirusUpdatedAt,
                blocked,
                lastReportedAt,
                lastReportedAt
        );
    }

    public void recordStatus(
            String ip,
            String mac,
            String os,
            String agentVersion,
            Boolean antivirusRunning,
            LocalDate antivirusUpdatedAt,
            LocalDateTime receivedAt
    ) {
        this.ip = ip;
        this.mac = mac;
        this.os = os;
        this.agentVersion = agentVersion;
        this.antivirusRunning = antivirusRunning;
        this.antivirusUpdatedAt = antivirusUpdatedAt;
        this.lastReportedAt = receivedAt;
        this.updatedAt = receivedAt;
    }

    public void block(LocalDateTime now) {
        if (this.blocked) {
            throw new BusinessException(ErrorCode.DEVICE_ALREADY_BLOCKED);
        }
        this.blocked = true;
        this.updatedAt = now;
    }

    public void unblock(LocalDateTime now) {
        if (!this.blocked) {
            throw new BusinessException(ErrorCode.DEVICE_ALREADY_UNBLOCKED);
        }
        this.blocked = false;
        this.updatedAt = now;
    }
}
