package com.ecommerce.entity;

import com.ecommerce.enums.GatewayType;
import com.ecommerce.enums.PaymentMethod;
import com.ecommerce.enums.TransactionStatus;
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
@Table(name = "payments")
public class Payment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    public Order order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    public User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "gateway", nullable = false, length = 20)
    public GatewayType gateway;

    @Column(name = "gateway_order_id", length = 100)
    public String gatewayOrderId;

    @Column(name = "gateway_payment_id", length = 100)
    public String gatewayPaymentId;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    public BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    public String currency = "INR";

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    public TransactionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", length = 20)
    public PaymentMethod method;

    @Column(name = "idempotency_key", unique = true, length = 100)
    public String idempotencyKey;

    @Column(name = "failure_reason", length = 500)
    public String failureReason;

    @Column(name = "refunded_amount", nullable = false, precision = 12, scale = 2)
    public BigDecimal refundedAmount = BigDecimal.ZERO;

    @Column(name = "paid_at")
    public Instant paidAt;
}
