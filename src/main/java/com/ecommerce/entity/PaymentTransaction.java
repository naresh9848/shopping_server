package com.ecommerce.entity;

import com.ecommerce.enums.PaymentTransactionType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "payment_transactions")
public class PaymentTransaction extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false)
    public Payment payment;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 30)
    public PaymentTransactionType transactionType;

    @Column(name = "gateway_transaction_id", length = 120)
    public String gatewayTransactionId;

    @Column(name = "gateway_event_id", unique = true, length = 160)
    public String gatewayEventId;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    public BigDecimal amount;

    @Column(name = "status", nullable = false, length = 20)
    public String status;

    @Column(name = "raw_payload", columnDefinition = "text")
    public String rawPayload;
}
