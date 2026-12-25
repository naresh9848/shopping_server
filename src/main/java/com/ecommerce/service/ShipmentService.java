package com.ecommerce.service;

import com.ecommerce.entity.Order;
import com.ecommerce.entity.Shipment;
import com.ecommerce.entity.ShipmentTracking;
import com.ecommerce.enums.ShipmentStatus;
import com.ecommerce.exception.ApiException;
import com.ecommerce.repository.ShipmentRepository;
import com.ecommerce.repository.ShipmentTrackingRepository;
import com.ecommerce.util.Hashing;
import com.ecommerce.util.ReferenceGenerator;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;

@ApplicationScoped
public class ShipmentService {

    @Inject
    ShipmentRepository shipmentRepository;

    @Inject
    ShipmentTrackingRepository shipmentTrackingRepository;

    /** Creates the shipment record for an order if it does not exist yet (idempotent). */
    @Transactional
    public Shipment ensureShipment(Order order) {
        return shipmentRepository.findByOrderId(order.id).orElseGet(() -> {
            Shipment shipment = new Shipment();
            shipment.order = order;
            shipment.shipmentNumber = uniqueShipmentNumber();
            shipment.carrier = "VV Boutique Logistics";
            shipment.status = ShipmentStatus.PENDING;
            shipment.estimatedDeliveryDate = order.estimatedDeliveryDate != null ? order.estimatedDeliveryDate : LocalDate.now().plusDays(5);
            shipmentRepository.persist(shipment);
            shipmentRepository.flush();
            addEvent(shipment, ShipmentStatus.PENDING, "VV Boutique Fulfilment Centre", "Shipment created and awaiting dispatch", null, true);
            return shipment;
        });
    }

    @Transactional
    public ShipmentTracking addEvent(Shipment shipment, ShipmentStatus status, String location, String remarks, Long createdBy) {
        return addEvent(shipment, status, location, remarks, createdBy, false);
    }

    private ShipmentTracking addEvent(Shipment shipment, ShipmentStatus status, String location, String remarks, Long createdBy, boolean skipIfExists) {
        ShipmentTracking tracking = new ShipmentTracking();
        tracking.shipment = shipment;
        tracking.status = status;
        tracking.location = location;
        tracking.remarks = remarks;
        tracking.eventTime = Instant.now();
        tracking.createdBy = createdBy;
        shipmentTrackingRepository.persist(tracking);
        return tracking;
    }

    @Transactional
    public String uniqueTrackingNumber() {
        for (int i = 0; i < 10; i++) {
            String candidate = ReferenceGenerator.trackingNumber();
            if (!shipmentRepository.existsByTrackingNumber(candidate, null)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate tracking number");
    }

    private String uniqueShipmentNumber() {
        for (int i = 0; i < 10; i++) {
            String candidate = ReferenceGenerator.shipmentNumber();
            if (shipmentRepository.find("shipmentNumber", candidate).count() == 0) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate shipment number");
    }

    public Shipment requireByOrder(Long orderId) {
        return shipmentRepository.findByOrderId(orderId)
                .orElseThrow(() -> ApiException.notFound("SHIPMENT_NOT_FOUND", "Shipment not found for this order"));
    }
}
