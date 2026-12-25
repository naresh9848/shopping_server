package com.ecommerce.repository;

import com.ecommerce.entity.Shipment;
import com.ecommerce.enums.ShipmentStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class ShipmentRepository implements PanacheRepository<Shipment> {

    public Optional<Shipment> findByOrderId(Long orderId) {
        return find("order.id = ?1 order by id desc", orderId).firstResultOptional();
    }

    public Optional<Shipment> findByIdForUpdate(Long id) {
        return find("id = ?1", id).withLock(LockModeType.PESSIMISTIC_WRITE).firstResultOptional();
    }

    public Optional<Shipment> findByTrackingNumber(String trackingNumber) {
        return find("trackingNumber = ?1", trackingNumber).firstResultOptional();
    }

    public boolean existsByTrackingNumber(String trackingNumber, Long excludeId) {
        if (excludeId == null) {
            return count("trackingNumber = ?1", trackingNumber) > 0;
        }
        return count("trackingNumber = ?1 and id <> ?2", trackingNumber, excludeId) > 0;
    }

    public PanacheQuery<Shipment> findByPartner(Long partnerId, ShipmentStatus status) {
        if (status != null) {
            return find("select s from Shipment s join fetch s.order o join fetch o.user left join fetch s.deliveryPartner "
                    + "where s.deliveryPartner.id = ?1 and s.status = ?2 order by s.id desc", partnerId, status);
        }
        return find("select s from Shipment s join fetch s.order o join fetch o.user left join fetch s.deliveryPartner "
                + "where s.deliveryPartner.id = ?1 order by s.id desc", partnerId);
    }

    public PanacheQuery<Shipment> search(ShipmentStatus status) {
        if (status != null) {
            return find("select s from Shipment s join fetch s.order o join fetch o.user left join fetch s.deliveryPartner "
                    + "where s.status = ?1 order by s.id desc", status);
        }
        return find("select s from Shipment s join fetch s.order o join fetch o.user left join fetch s.deliveryPartner order by s.id desc");
    }

    public List<Shipment> findByOrderIdList(Long orderId) {
        return find("order.id = ?1 order by id desc", orderId).list();
    }
}
