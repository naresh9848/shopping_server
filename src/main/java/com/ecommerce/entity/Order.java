package com.ecommerce.entity;

import com.ecommerce.enums.OrderStatus;
import com.ecommerce.enums.PaymentMethod;
import com.ecommerce.enums.PaymentStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
public class Order extends SoftDeleteEntity {

    @Column(name = "order_number", nullable = false, unique = true, length = 30)
    public String orderNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    public User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    public OrderStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 20)
    public PaymentStatus paymentStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 20)
    public PaymentMethod paymentMethod;

    @Column(name = "subtotal", nullable = false, precision = 12, scale = 2)
    public BigDecimal subtotal = BigDecimal.ZERO;

    @Column(name = "product_discount", nullable = false, precision = 12, scale = 2)
    public BigDecimal productDiscount = BigDecimal.ZERO;

    @Column(name = "coupon_code", length = 40)
    public String couponCode;

    @Column(name = "coupon_discount", nullable = false, precision = 12, scale = 2)
    public BigDecimal couponDiscount = BigDecimal.ZERO;

    @Column(name = "tax_amount", nullable = false, precision = 12, scale = 2)
    public BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "shipping_amount", nullable = false, precision = 12, scale = 2)
    public BigDecimal shippingAmount = BigDecimal.ZERO;

    @Column(name = "grand_total", nullable = false, precision = 12, scale = 2)
    public BigDecimal grandTotal = BigDecimal.ZERO;

    @Column(name = "currency", nullable = false, length = 3)
    public String currency = "INR";

    @Column(name = "shipping_method_code", length = 40)
    public String shippingMethodCode;

    @Column(name = "shipping_method_name", length = 80)
    public String shippingMethodName;

    @Column(name = "estimated_delivery_date")
    public LocalDate estimatedDeliveryDate;

    @Column(name = "ship_full_name", nullable = false, length = 120)
    public String shipFullName;

    @Column(name = "ship_phone", nullable = false, length = 20)
    public String shipPhone;

    @Column(name = "ship_line1", nullable = false, length = 200)
    public String shipLine1;

    @Column(name = "ship_line2", length = 200)
    public String shipLine2;

    @Column(name = "ship_city", nullable = false, length = 80)
    public String shipCity;

    @Column(name = "ship_state", nullable = false, length = 80)
    public String shipState;

    @Column(name = "ship_postal_code", nullable = false, length = 10)
    public String shipPostalCode;

    @Column(name = "ship_country", nullable = false, length = 60)
    public String shipCountry = "India";

    @Column(name = "customer_note", length = 500)
    public String customerNote;

    @Column(name = "cancel_reason", length = 500)
    public String cancelReason;

    @Column(name = "placed_at", nullable = false)
    public Instant placedAt = Instant.now();

    @Column(name = "confirmed_at")
    public Instant confirmedAt;

    @Column(name = "delivered_at")
    public Instant deliveredAt;

    @Column(name = "cancelled_at")
    public Instant cancelledAt;

    @Column(name = "payment_expires_at")
    public Instant paymentExpiresAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @org.hibernate.annotations.BatchSize(size = 25)
    public List<OrderItem> items = new ArrayList<>();
}
