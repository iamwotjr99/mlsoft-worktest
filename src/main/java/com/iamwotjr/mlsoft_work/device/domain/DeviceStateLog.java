package com.iamwotjr.mlsoft_work.device.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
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
        name = "device_state_logs",
        indexes = {
                @Index(name = "idx_state_logs_device_received", columnList = "device_id, received_at")
        }
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeviceStateLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "device_id", nullable = false, length = 64)
    private String deviceId;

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

    @Column(name = "reported_at", nullable = false)
    private LocalDateTime reportedAt;

    @Column(name = "received_at", nullable = false)
    private LocalDateTime receivedAt;

    private DeviceStateLog(
            String deviceId,
            String ip,
            String mac,
            String os,
            String agentVersion,
            Boolean antivirusRunning,
            LocalDate antivirusUpdatedAt,
            LocalDateTime reportedAt,
            LocalDateTime receivedAt
    ) {
        this.deviceId = deviceId;
        this.ip = ip;
        this.mac = mac;
        this.os = os;
        this.agentVersion = agentVersion;
        this.antivirusRunning = antivirusRunning;
        this.antivirusUpdatedAt = antivirusUpdatedAt;
        this.reportedAt = reportedAt;
        this.receivedAt = receivedAt;
    }

    public static DeviceStateLog of(
            String deviceId,
            String ip,
            String mac,
            String os,
            String agentVersion,
            Boolean antivirusRunning,
            LocalDate antivirusUpdatedAt,
            LocalDateTime reportedAt,
            LocalDateTime receivedAt
    ) {
        return new DeviceStateLog(
                deviceId,
                ip,
                mac,
                os,
                agentVersion,
                antivirusRunning,
                antivirusUpdatedAt,
                reportedAt,
                receivedAt
        );
    }
}
