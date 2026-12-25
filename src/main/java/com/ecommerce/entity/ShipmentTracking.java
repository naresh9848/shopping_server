package com.ecommerce.entity;

import com.ecommerce.enums.ShipmentStatus;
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
@Table(name = "shipment_tracking")
public class ShipmentTracking extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shipment_id", nullable = false)
    public Shipment shipment;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    public ShipmentStatus status;

    @Column(name = "location", length = 120)
    public String location;

    @Column(name = "remarks", length = 500)
    public String remarks;

    @Column(name = "event_time", nullable = false)
    public Instant eventTime = Instant.now();

    @Column(name = "created_by")
    public Long createdBy;
}
