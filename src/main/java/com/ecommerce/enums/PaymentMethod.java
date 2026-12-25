package com.ecommerce.enums;

/** Payment methods offered to customers at checkout. */
public enum PaymentMethod {
    UPI, CREDIT_CARD, DEBIT_CARD, NET_BANKING, WALLET, COD;

    public boolean isOnline() {
        return this != COD;
    }
}
