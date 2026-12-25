package com.ecommerce.repository;

import com.ecommerce.entity.ShipmentTracking;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class ShipmentTrackingRepository implements PanacheRepository<ShipmentTracking> {

    public List<ShipmentTracking> findByShipmentId(Long shipmentId) {
        return find("shipment.id = ?1 order by eventTime desc, id desc", shipmentId).list();
    }

    public List<ShipmentTracking> findByShipmentIdAsc(Long shipmentId) {
        return find("shipment.id = ?1 order by eventTime asc, id asc", shipmentId).list();
    }
}
