package com.ecommerce.mapper;

import com.ecommerce.dto.address.AddressDtos.AddressResponse;
import com.ecommerce.dto.user.UserDtos.NotificationResponse;
import com.ecommerce.dto.user.UserDtos.UserResponse;
import com.ecommerce.entity.Address;
import com.ecommerce.entity.Notification;
import com.ecommerce.entity.User;

import java.util.List;

public final class UserMapper {

    private UserMapper() {
    }

    public static UserResponse toUserResponse(User user) {
        List<String> roles = user.roles == null ? List.of() : user.roles.stream().map(r -> r.name.name()).sorted().toList();
        return new UserResponse(
                user.id,
                user.fullName,
                user.email,
                user.phone,
                user.profileImageUrl,
                user.emailVerified,
                user.phoneVerified,
                user.status.name(),
                roles,
                user.notifyOrderUpdates,
                user.notifyPromotions,
                user.notifyEmail,
                user.createdAt);
    }

    public static AddressResponse toAddressResponse(Address address) {
        return new AddressResponse(
                address.id,
                address.label,
                address.fullName,
                address.phone,
                address.line1,
                address.line2,
                address.city,
                address.state,
                address.postalCode,
                address.country,
                address.isDefault,
                address.createdAt);
    }

    public static NotificationResponse toNotificationResponse(Notification notification) {
        return new NotificationResponse(
                notification.id,
                notification.type.name(),
                notification.title,
                notification.message,
                notification.link,
                notification.readAt,
                notification.createdAt);
    }
}
