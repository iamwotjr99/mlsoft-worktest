package com.iamwotjr.mlsoft_work.device.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@Entity
@Table(
        name = "device_audit_logs",
        indexes = {
                @Index(name = "idx_audit_logs_device_created", columnList = "device_id, created_at")
        }
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeviceAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "device_id", nullable = false, length = 64)
    private String deviceId;

    @Column(name = "actor_id", nullable = false)
    private Long actorId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 16)
    private AuditAction action;

    @Column(name = "reason", nullable = false, length = 255)
    private String reason;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    private DeviceAuditLog(
            String deviceId,
            Long actorId,
            AuditAction action,
            String reason,
            LocalDateTime createdAt
    ) {
        this.deviceId = deviceId;
        this.actorId = actorId;
        this.action = action;
        this.reason = reason;
        this.createdAt = createdAt;
    }

    public static DeviceAuditLog of(
            String deviceId,
            Long actorId,
            AuditAction action,
            String reason,
            LocalDateTime createdAt
    ) {
        return new DeviceAuditLog(deviceId, actorId, action, reason, createdAt);
    }
}
