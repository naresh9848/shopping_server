package com.ecommerce.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "audit_logs")
public class AuditLog extends BaseEntity {

    @Column(name = "user_id")
    public Long userId;

    @Column(name = "action", nullable = false, length = 80)
    public String action;

    @Column(name = "entity_type", length = 60)
    public String entityType;

    @Column(name = "entity_id", length = 60)
    public String entityId;

    @Column(name = "details", columnDefinition = "text")
    public String details;

    @Column(name = "ip_address", length = 64)
    public String ipAddress;
}
