package com.ecommerce.service;

import com.ecommerce.dto.user.UserDtos.NotificationResponse;
import com.ecommerce.entity.Notification;
import com.ecommerce.entity.User;
import com.ecommerce.enums.NotificationType;
import com.ecommerce.exception.ApiException;
import com.ecommerce.mapper.UserMapper;
import com.ecommerce.repository.NotificationRepository;
import com.ecommerce.util.PageResponse;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;

@ApplicationScoped
public class NotificationService {

    @Inject
    NotificationRepository notificationRepository;

    /** Stores an in-app notification, honouring the user's notification category preferences. */
    @Transactional
    public void notify(User user, NotificationType type, String title, String message, String link) {
        if (user == null) {
            return;
        }
        if (type == NotificationType.PROMOTION && !user.notifyPromotions) {
            return;
        }
        if ((type == NotificationType.ORDER || type == NotificationType.SHIPMENT || type == NotificationType.PAYMENT) && !user.notifyOrderUpdates) {
            return;
        }
        Notification notification = new Notification();
        notification.user = user;
        notification.type = type;
        notification.title = title;
        notification.message = message;
        notification.link = link;
        notificationRepository.persist(notification);
    }

    @Transactional
    public PageResponse<NotificationResponse> list(Long userId, int page, int size, boolean unreadOnly) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 50);
        NotificationRepository repo = notificationRepository;
        var query = unreadOnly
                ? repo.find("user.id = ?1 and readAt is null order by createdAt desc, id desc", userId)
                : repo.find("user.id = ?1 order by createdAt desc, id desc", userId);
        long total = query.count();
        var items = query.page(Page.of(safePage, safeSize)).list().stream().map(UserMapper::toNotificationResponse).toList();
        return PageResponse.of(items, safePage, safeSize, total);
    }

    @Transactional
    public long unreadCount(Long userId) {
        return notificationRepository.countUnread(userId);
    }

    @Transactional
    public void markRead(Long userId, Long notificationId) {
        Notification notification = notificationRepository.findByIdAndUser(notificationId, userId)
                .orElseThrow(() -> ApiException.notFound("Notification not found"));
        if (notification.readAt == null) {
            notification.readAt = Instant.now();
        }
    }

    @Transactional
    public int markAllRead(Long userId) {
        return notificationRepository.markAllRead(userId, Instant.now());
    }

    @Transactional
    public void delete(Long userId, Long notificationId) {
        Notification notification = notificationRepository.findByIdAndUser(notificationId, userId)
                .orElseThrow(() -> ApiException.notFound("Notification not found"));
        notificationRepository.delete(notification);
    }
}
