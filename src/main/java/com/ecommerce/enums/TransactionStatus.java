package com.ecommerce.enums;

/** Lifecycle status of an individual payment attempt (payments table). */
public enum TransactionStatus {
    CREATED, PENDING, SUCCESS, FAILED, CANCELLED, REFUNDED, PARTIALLY_REFUNDED
}
