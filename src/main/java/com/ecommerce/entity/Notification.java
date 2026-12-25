package com.ecommerce.entity;

import com.ecommerce.enums.NotificationType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "notifications")
public class Notification extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    public User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 40)
    public NotificationType type;

    @Column(name = "title", nullable = false, length = 150)
    public String title;

    @Column(name = "message", nullable = false, length = 1000)
    public String message;

    @Column(name = "link", length = 255)
    public String link;

    @Column(name = "read_at")
    public Instant readAt;
}
