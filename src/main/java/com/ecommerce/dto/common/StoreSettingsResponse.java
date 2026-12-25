package com.ecommerce.dto.common;

public record StoreSettingsResponse(
        String storeName,
        String storeTagline,
        String announcement,
        String supportEmail,
        String supportPhone,
        String storeAddress,
        int returnWindowDays) {
}
