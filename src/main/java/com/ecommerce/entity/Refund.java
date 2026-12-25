package com.ecommerce.entity;

import com.ecommerce.enums.RefundStatus;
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

@Entity
@Table(name = "refunds")
public class Refund extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "return_id")
    public ReturnRequest returnRequest;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    public Order order;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_id")
    public Payment payment;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    public BigDecimal amount;

    @Column(name = "reason", length = 255)
    public String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    public RefundStatus status = RefundStatus.PENDING;

    @Column(name = "gateway_refund_id", length = 100)
    public String gatewayRefundId;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 100)
    public String idempotencyKey;

    @Column(name = "failure_reason", length = 500)
    public String failureReason;

    @Column(name = "processed_by")
    public Long processedBy;

    @Column(name = "processed_at")
    public Instant processedAt;
}
