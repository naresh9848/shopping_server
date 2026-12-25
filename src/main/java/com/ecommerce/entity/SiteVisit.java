package com.ecommerce.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** One storefront page view. `visitorId` is a long-lived per-browser identifier. */
@Entity
@Table(name = "site_visits")
public class SiteVisit extends BaseEntity {

    @Column(name = "visitor_id", nullable = false, length = 64)
    public String visitorId;

    @Column(name = "session_id", length = 64)
    public String sessionId;

    @Column(name = "user_id")
    public Long userId;

    @Column(name = "path", nullable = false, length = 512)
    public String path;

    @Column(name = "referrer", length = 1000)
    public String referrer;

    @Column(name = "user_agent", length = 500)
    public String userAgent;

    @Column(name = "ip_address", length = 64)
    public String ipAddress;
}
