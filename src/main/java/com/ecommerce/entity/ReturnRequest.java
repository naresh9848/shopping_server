package com.ecommerce.entity;

import com.ecommerce.enums.ReturnStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/** Customer return request. Mapped to the "returns" table ("returns" is reserved in SQL). */
@Entity
@Table(name = "returns")
public class ReturnRequest extends BaseEntity {

    @Column(name = "return_number", nullable = false, unique = true, length = 30)
    public String returnNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    public Order order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    public User user;

    @Column(name = "reason", nullable = false, length = 150)
    public String reason;

    @Column(name = "description", length = 1000)
    public String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    public ReturnStatus status = ReturnStatus.REQUESTED;

    @Column(name = "refund_amount", nullable = false, precision = 12, scale = 2)
    public BigDecimal refundAmount = BigDecimal.ZERO;

    @Column(name = "admin_notes", length = 1000)
    public String adminNotes;

    @Column(name = "requested_at", nullable = false)
    public Instant requestedAt = Instant.now();

    @Column(name = "processed_at")
    public Instant processedAt;
}
