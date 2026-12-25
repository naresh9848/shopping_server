package com.ecommerce.service;

import com.ecommerce.entity.Order;
import com.ecommerce.enums.OrderStatus;
import com.ecommerce.enums.PaymentMethod;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;

/** Central place for order-status rules (valid transitions and customer-facing eligibility). */
public final class OrderStatusPolicy {

    private OrderStatusPolicy() {
    }

    /** Statuses from which an admin/manager or the system may move an order forward. */
    public static final Set<OrderStatus> CUSTOMER_CANCELLABLE = EnumSet.of(OrderStatus.PENDING, OrderStatus.CONFIRMED, OrderStatus.PROCESSING);
    public static final Set<OrderStatus> TERMINAL = EnumSet.of(OrderStatus.CANCELLED, OrderStatus.REFUNDED);

    /** Allowed admin transitions of the main order lifecycle. */
    public static Set<OrderStatus> adminTransitions(OrderStatus current) {
        return switch (current) {
            case PENDING -> EnumSet.of(OrderStatus.CONFIRMED, OrderStatus.CANCELLED);
            case CONFIRMED -> EnumSet.of(OrderStatus.PROCESSING, OrderStatus.CANCELLED);
            case PROCESSING -> EnumSet.of(OrderStatus.PACKED, OrderStatus.CANCELLED);
            case PACKED -> EnumSet.of(OrderStatus.SHIPPED, OrderStatus.CANCELLED);
            case SHIPPED -> EnumSet.of(OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED);
            case OUT_FOR_DELIVERY -> EnumSet.of(OrderStatus.DELIVERED);
            case DELIVERED -> EnumSet.of(OrderStatus.RETURN_REQUESTED);
            case RETURN_REQUESTED -> EnumSet.of(OrderStatus.RETURNED, OrderStatus.DELIVERED);
            case RETURNED -> EnumSet.of(OrderStatus.REFUNDED);
            default -> EnumSet.noneOf(OrderStatus.class);
        };
    }

    public static boolean canCustomerCancel(Order order) {
        return order != null && CUSTOMER_CANCELLABLE.contains(order.status);
    }

    public static boolean canCustomerReturn(Order order, int returnWindowDays, Instant now) {
        if (order == null || order.status != OrderStatus.DELIVERED || order.deliveredAt == null) {
            return false;
        }
        return order.deliveredAt.plusSeconds(returnWindowDays * 86400L).isAfter(now);
    }

    public static boolean canPayNow(Order order, Instant now) {
        return order != null
                && order.status == OrderStatus.PENDING
                && order.paymentMethod != null
                && order.paymentMethod.isOnline()
                && order.paymentExpiresAt != null
                && order.paymentExpiresAt.isAfter(now);
    }

    public static boolean isPaid(Order order) {
        return order.paymentStatus == com.ecommerce.enums.PaymentStatus.PAID
                || order.paymentStatus == com.ecommerce.enums.PaymentStatus.PARTIALLY_REFUNDED;
    }

    public static boolean isOnlinePrepaid(Order order) {
        return order.paymentMethod != null && order.paymentMethod != PaymentMethod.COD;
    }
}
