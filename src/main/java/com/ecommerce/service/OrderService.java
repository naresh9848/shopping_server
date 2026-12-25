package com.ecommerce.service;

import com.ecommerce.config.AppProperties;
import com.ecommerce.dto.admin.AdminDtos.AssignShipmentRequest;
import com.ecommerce.dto.admin.AdminDtos.DeliveryPartnerResponse;
import com.ecommerce.dto.admin.AdminDtos.OrderStatusUpdateRequest;
import com.ecommerce.dto.admin.AdminDtos.ShipOrderRequest;
import com.ecommerce.dto.admin.AdminDtos.ShipmentAdminResponse;
import com.ecommerce.dto.admin.AdminDtos.UpdateShipmentStatusRequest;
import com.ecommerce.dto.order.OrderDtos.CancelOrderRequest;
import com.ecommerce.dto.order.OrderDtos.OrderDetailResponse;
import com.ecommerce.dto.order.OrderDtos.OrderSummaryResponse;
import com.ecommerce.dto.order.OrderDtos.OrderTrackingResponse;
import com.ecommerce.dto.order.OrderDtos.ShipmentInfo;
import com.ecommerce.dto.order.OrderDtos.TrackingEventResponse;
import com.ecommerce.entity.Address;
import com.ecommerce.entity.Inventory;
import com.ecommerce.entity.InventoryTransaction;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentTransaction;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.Refund;
import com.ecommerce.entity.ReturnRequest;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.Shipment;
import com.ecommerce.entity.ShipmentTracking;
import com.ecommerce.entity.User;
import com.ecommerce.enums.InventoryTransactionType;
import com.ecommerce.enums.NotificationType;
import com.ecommerce.enums.OrderStatus;
import com.ecommerce.enums.PaymentMethod;
import com.ecommerce.enums.PaymentStatus;
import com.ecommerce.enums.PaymentTransactionType;
import com.ecommerce.enums.RoleName;
import com.ecommerce.enums.ShipmentStatus;
import com.ecommerce.enums.TransactionStatus;
import com.ecommerce.enums.UserStatus;
import com.ecommerce.exception.ApiException;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.repository.InventoryRepository;
import com.ecommerce.repository.InventoryTransactionRepository;
import com.ecommerce.repository.OrderItemRepository;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.OrderRepository.OrderQuery;
import com.ecommerce.repository.PaymentRepository;
import com.ecommerce.repository.PaymentTransactionRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.RefundRepository;
import com.ecommerce.repository.ReturnRequestRepository;
import com.ecommerce.repository.ShipmentRepository;
import com.ecommerce.repository.ShipmentTrackingRepository;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.util.Money;
import com.ecommerce.util.PageResponse;
import com.ecommerce.util.ReferenceGenerator;
import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

@ApplicationScoped
public class OrderService {

    @Inject
    OrderRepository orderRepository;

    @Inject
    OrderItemRepository orderItemRepository;

    @Inject
    PaymentRepository paymentRepository;

    @Inject
    PaymentTransactionRepository paymentTransactionRepository;

    @Inject
    ShipmentRepository shipmentRepository;

    @Inject
    ShipmentTrackingRepository shipmentTrackingRepository;

    @Inject
    ReturnRequestRepository returnRequestRepository;

    @Inject
    RefundRepository refundRepository;

    @Inject
    ProductRepository productRepository;

    @Inject
    InventoryRepository inventoryRepository;

    @Inject
    InventoryTransactionRepository inventoryTransactionRepository;

    @Inject
    UserRepository userRepository;

    @Inject
    ShipmentService shipmentService;

    @Inject
    RefundService refundService;

    @Inject
    CouponService couponService;

    @Inject
    NotificationService notificationService;

    @Inject
    EmailService emailService;

    @Inject
    AuditService auditService;

    @Inject
    OrderMapper orderMapper;

    @Inject
    AppProperties properties;

    @Inject
    InvoicePdfService invoicePdfService;

    // ---- Customer ------------------------------------------------------------

    @Transactional
    public PageResponse<OrderSummaryResponse> listMine(Long userId, OrderStatus status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 50);
        var query = orderRepository.findByUser(userId, status);
        long total = query.count();
        List<OrderSummaryResponse> content = query.page(Page.of(safePage, safeSize)).list().stream()
                .map(this::toSummary).toList();
        return PageResponse.of(content, safePage, safeSize, total);
    }

    @Transactional
    public OrderDetailResponse detailMine(Long userId, Long orderId) {
        Order order = requireOwned(userId, orderId);
        return buildDetail(order);
    }

    @Transactional
    public OrderTrackingResponse tracking(Long userId, Long orderId) {
        Order order = requireOwned(userId, orderId);
        Shipment shipment = shipmentRepository.findByOrderId(order.id).orElse(null);
        List<TrackingEventResponse> events = shipment == null ? List.of()
                : shipmentTrackingRepository.findByShipmentIdAsc(shipment.id).stream()
                .map(orderMapper::toTrackingEvent).toList();
        return new OrderTrackingResponse(
                order.id,
                order.orderNumber,
                order.status.name(),
                order.paymentStatus.name(),
                order.paymentMethod.name(),
                shipment != null ? shipment.status.name() : null,
                shipment != null ? shipment.shipmentNumber : null,
                shipment != null ? shipment.carrier : null,
                shipment != null ? shipment.trackingNumber : null,
                shipment != null && shipment.deliveryPartner != null ? shipment.deliveryPartner.fullName : null,
                shipment != null && shipment.deliveryPartner != null ? shipment.deliveryPartner.phone : null,
                shipment != null ? shipment.estimatedDeliveryDate : order.estimatedDeliveryDate,
                order.placedAt,
                shipment != null ? shipment.shippedAt : null,
                order.deliveredAt,
                orderMapper.addressSnapshot(order),
                order.items.stream().map(orderMapper::toItemResponse).toList(),
                events);
    }

    @Transactional
    public void cancelMine(Long userId, Long orderId, CancelOrderRequest request) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> ApiException.notFound("ORDER_NOT_FOUND", "Order not found"));
        if (!order.user.id.equals(userId)) {
            throw ApiException.notFound("ORDER_NOT_FOUND", "Order not found");
        }
        if (order.status == OrderStatus.CANCELLED) {
            throw ApiException.conflict("ORDER_NOT_CANCELLABLE", "This order has already been cancelled");
        }
        cancelInternal(order, request.reason(), userId, false);
    }

    // ---- Admin ---------------------------------------------------------------

    @Transactional
    public PageResponse<OrderSummaryResponse> adminSearch(String q, OrderStatus status, PaymentStatus paymentStatus,
                                                           Instant from, Instant to, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        var query = orderRepository.search(new OrderQuery(q, status, paymentStatus, from, to));
        long total = query.count();
        List<OrderSummaryResponse> content = query.page(Page.of(safePage, safeSize)).list().stream()
                .map(this::toSummary).toList();
        return PageResponse.of(content, safePage, safeSize, total);
    }

    @Transactional
    public OrderDetailResponse adminDetail(Long orderId) {
        Order order = requireOrder(orderId);
        return buildDetail(order);
    }

    @Transactional
    public OrderDetailResponse adminUpdateStatus(Long orderId, OrderStatusUpdateRequest request, Long adminId) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> ApiException.notFound("ORDER_NOT_FOUND", "Order not found"));
        OrderStatus current = order.status;
        OrderStatus target = request.status();
        if (current == target) {
            return buildDetail(order);
        }
        if (target == OrderStatus.CANCELLED) {
            if (current != OrderStatus.PENDING && current != OrderStatus.CONFIRMED && current != OrderStatus.PROCESSING) {
                throw ApiException.conflict("ORDER_NOT_CANCELLABLE", "This order can no longer be cancelled");
            }
            cancelInternal(order, request.note() == null || request.note().isBlank() ? "Cancelled by store team" : request.note(), adminId, false);
            return buildDetail(order);
        }
        if (target == OrderStatus.RETURN_REQUESTED || target == OrderStatus.RETURNED || target == OrderStatus.REFUNDED
                || target == OrderStatus.PENDING) {
            throw ApiException.badRequest("INVALID_STATUS_CHANGE",
                    "This status can only be reached through the payment, return or refund workflows");
        }
        if (current == OrderStatus.PENDING) {
            throw ApiException.conflict("ORDER_NOT_CONFIRMED", "Pending payment orders cannot be moved manually. Wait for payment or cancel the order.");
        }
        if (!OrderStatusPolicy.adminTransitions(current).contains(target)) {
            throw ApiException.conflict("INVALID_STATUS_TRANSITION", "Cannot move order from " + current + " to " + target);
        }
        switch (target) {
            case CONFIRMED -> order.confirmedAt = order.confirmedAt == null ? Instant.now() : order.confirmedAt;
            case PROCESSING, PACKED -> {
                shipmentService.ensureShipment(order);
                order.status = target;
            }
            case SHIPPED -> shipInternal(order, null, null, null, adminId, request.note());
            case OUT_FOR_DELIVERY -> updateShipmentInternal(order, ShipmentStatus.OUT_FOR_DELIVERY, null,
                    request.note() == null || request.note().isBlank() ? "Out for delivery" : request.note(), adminId, false);
            case DELIVERED -> updateShipmentInternal(order, ShipmentStatus.DELIVERED, null,
                    request.note() == null || request.note().isBlank() ? "Delivered to customer" : request.note(), adminId, false);
            default -> order.status = target;
        }
        auditService.log(adminId, "ORDER_STATUS_UPDATED", "Order", String.valueOf(order.id),
                "Order " + order.orderNumber + " moved from " + current + " to " + target
                        + (request.note() == null || request.note().isBlank() ? "" : " (" + request.note() + ")"));
        return buildDetail(order);
    }

    @Transactional
    public OrderDetailResponse shipOrder(Long orderId, ShipOrderRequest request, Long adminId) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> ApiException.notFound("ORDER_NOT_FOUND", "Order not found"));
        if (order.status != OrderStatus.PROCESSING && order.status != OrderStatus.PACKED) {
            throw ApiException.conflict("INVALID_STATUS_TRANSITION", "Only processing or packed orders can be shipped");
        }
        shipInternal(order, request.carrier(), request.trackingNumber(), request.deliveryPartnerId(), adminId, null);
        auditService.log(adminId, "ORDER_SHIPPED", "Order", String.valueOf(order.id), "Order " + order.orderNumber + " shipped");
        return buildDetail(order);
    }

    @Transactional
    public ShipmentAdminResponse assignShipment(Long shipmentId, AssignShipmentRequest request, Long adminId) {
        Shipment shipment = shipmentRepository.findByIdForUpdate(shipmentId)
                .orElseThrow(() -> ApiException.notFound("SHIPMENT_NOT_FOUND", "Shipment not found"));
        User partner = userRepository.findActiveById(request.deliveryPartnerId())
                .orElseThrow(() -> ApiException.badRequest("INVALID_DELIVERY_PARTNER", "Delivery partner not found"));
        if (partner.status != UserStatus.ACTIVE || partner.roles.stream().noneMatch(r -> r.name == RoleName.DELIVERY_PARTNER)) {
            throw ApiException.badRequest("INVALID_DELIVERY_PARTNER", "Selected user is not an active delivery partner");
        }
        if (shipment.status == ShipmentStatus.DELIVERED || shipment.status == ShipmentStatus.CANCELLED) {
            throw ApiException.conflict("INVALID_STATUS_TRANSITION", "This shipment can no longer be reassigned");
        }
        shipment.deliveryPartner = partner;
        if (shipment.status == ShipmentStatus.PENDING) {
            shipment.status = ShipmentStatus.ASSIGNED;
        }
        statusEvent(shipment, shipment.status, "Assigned to " + partner.fullName,
                "Delivery partner " + partner.fullName + " (" + partner.phone + ") assigned", adminId);
        auditService.log(adminId, "SHIPMENT_ASSIGNED", "Shipment", String.valueOf(shipment.id),
                "Shipment " + shipment.shipmentNumber + " assigned to " + partner.email);
        return toShipmentAdminResponse(shipment);
    }

    @Transactional
    public PageResponse<ShipmentAdminResponse> adminListShipments(ShipmentStatus status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        var query = shipmentRepository.search(status);
        long total = query.count();
        List<ShipmentAdminResponse> content = query.page(Page.of(safePage, safeSize)).list().stream()
                .map(this::toShipmentAdminResponse).toList();
        return PageResponse.of(content, safePage, safeSize, total);
    }

    @Transactional
    public List<DeliveryPartnerResponse> deliveryPartners() {
        return userRepository.findDeliveryPartners().stream()
                .map(u -> new DeliveryPartnerResponse(u.id, u.fullName, u.email, u.phone, u.status.name()))
                .toList();
    }

    // ---- Delivery partner & shipment status ----------------------------------

    @Transactional
    public PageResponse<ShipmentAdminResponse> partnerShipments(Long partnerId, ShipmentStatus status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        var query = shipmentRepository.findByPartner(partnerId, status);
        long total = query.count();
        List<ShipmentAdminResponse> content = query.page(Page.of(safePage, safeSize)).list().stream()
                .map(this::toShipmentAdminResponse).toList();
        return PageResponse.of(content, safePage, safeSize, total);
    }

    @Transactional
    public ShipmentAdminResponse updateShipmentStatusByOrder(Long orderId, UpdateShipmentStatusRequest request,
                                                              Long actorId, boolean partnerAction) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> ApiException.notFound("ORDER_NOT_FOUND", "Order not found"));
        return updateShipmentInternal(order, request.status(), request.location(), request.remarks(), actorId, partnerAction);
    }

    private ShipmentAdminResponse updateShipmentInternal(Order order, ShipmentStatus target, String location, String remarks,
                                                          Long actorId, boolean partnerAction) {
        Shipment shipment = shipmentRepository.findByOrderId(order.id)
                .orElseThrow(() -> ApiException.notFound("SHIPMENT_NOT_FOUND", "No shipment exists for this order yet"));
        if (partnerAction) {
            if (shipment.deliveryPartner == null || !shipment.deliveryPartner.id.equals(actorId)) {
                throw ApiException.forbidden("This shipment is not assigned to you");
            }
        }
        ShipmentStatus current = shipment.status;
        if (current == target) {
            return toShipmentAdminResponse(shipment);
        }
        if (!allowedShipmentTransitions(current).contains(target)) {
            throw ApiException.conflict("INVALID_STATUS_TRANSITION", "Cannot move shipment from " + current + " to " + target);
        }
        if (partnerAction && !EnumSet.of(ShipmentStatus.PICKED_UP, ShipmentStatus.IN_TRANSIT,
                ShipmentStatus.OUT_FOR_DELIVERY, ShipmentStatus.DELIVERED, ShipmentStatus.FAILED).contains(target)) {
            throw ApiException.forbidden("Delivery partners cannot set shipment status to " + target);
        }
        if (target == ShipmentStatus.CANCELLED) {
            return toShipmentAdminResponse(shipment);
        }
        Instant now = Instant.now();
        shipment.status = target;
        if (remarks != null && !remarks.isBlank()) {
            shipment.deliveryNotes = remarks.length() > 500 ? remarks.substring(0, 500) : remarks;
        }
        switch (target) {
            case IN_TRANSIT -> {
                if (order.status != OrderStatus.SHIPPED && order.status != OrderStatus.OUT_FOR_DELIVERY) {
                    order.status = OrderStatus.SHIPPED;
                }
                if (shipment.shippedAt == null) {
                    shipment.shippedAt = now;
                }
            }
            case PICKED_UP -> {
                if (shipment.shippedAt == null) {
                    shipment.shippedAt = now;
                }
                if (order.status == OrderStatus.PACKED || order.status == OrderStatus.PROCESSING) {
                    order.status = OrderStatus.SHIPPED;
                }
            }
            case OUT_FOR_DELIVERY -> {
                if (order.status != OrderStatus.DELIVERED) {
                    order.status = OrderStatus.OUT_FOR_DELIVERY;
                }
            }
            case DELIVERED -> completeDelivery(order, shipment, now);
            case FAILED -> {
                // Keep the order in SHIPPED; the delivery is retried or the order is cancelled manually.
            }
            default -> {
            }
        }
        String defaultRemark = switch (target) {
            case PICKED_UP -> "Shipment picked up by delivery partner";
            case IN_TRANSIT -> "Shipment is in transit";
            case OUT_FOR_DELIVERY -> "Shipment is out for delivery";
            case DELIVERED -> "Shipment delivered";
            case FAILED -> "Delivery attempt failed";
            case ASSIGNED -> "Shipment assigned";
            default -> "Shipment status updated to " + target;
        };
        String finalRemarks = remarks == null || remarks.isBlank() ? defaultRemark : remarks;
        statusEvent(shipment, target, location, finalRemarks, actorId);
        if (!EnumSet.of(ShipmentStatus.ASSIGNED, ShipmentStatus.PENDING).contains(target)) {
            String label = switch (target) {
                case PICKED_UP -> "Picked up";
                case IN_TRANSIT -> "Shipped";
                case OUT_FOR_DELIVERY -> "Out for delivery";
                case DELIVERED -> "Delivered";
                case FAILED -> "Delivery failed";
                default -> target.name();
            };
            notificationService.notify(order.user, NotificationType.SHIPMENT, "Order " + order.orderNumber + ": " + label,
                    finalRemarks, "/orders/" + order.id + "/tracking");
            if (target != ShipmentStatus.FAILED) {
                emailService.sendShipmentUpdate(order, shipment, label);
            }
        }
        auditService.log(actorId, "SHIPMENT_STATUS_UPDATED", "Shipment", String.valueOf(shipment.id),
                "Shipment " + shipment.shipmentNumber + " moved from " + current + " to " + target);
        return toShipmentAdminResponse(shipment);
    }

    private static Set<ShipmentStatus> allowedShipmentTransitions(ShipmentStatus current) {
        return switch (current) {
            case PENDING -> EnumSet.of(ShipmentStatus.ASSIGNED, ShipmentStatus.PICKED_UP, ShipmentStatus.IN_TRANSIT, ShipmentStatus.CANCELLED);
            case ASSIGNED -> EnumSet.of(ShipmentStatus.PICKED_UP, ShipmentStatus.IN_TRANSIT, ShipmentStatus.OUT_FOR_DELIVERY, ShipmentStatus.FAILED, ShipmentStatus.CANCELLED);
            case PICKED_UP -> EnumSet.of(ShipmentStatus.IN_TRANSIT, ShipmentStatus.OUT_FOR_DELIVERY, ShipmentStatus.FAILED);
            case IN_TRANSIT -> EnumSet.of(ShipmentStatus.OUT_FOR_DELIVERY, ShipmentStatus.DELIVERED, ShipmentStatus.FAILED);
            case OUT_FOR_DELIVERY -> EnumSet.of(ShipmentStatus.DELIVERED, ShipmentStatus.FAILED);
            case FAILED -> EnumSet.of(ShipmentStatus.OUT_FOR_DELIVERY, ShipmentStatus.IN_TRANSIT);
            default -> EnumSet.noneOf(ShipmentStatus.class);
        };
    }

    private void completeDelivery(Order order, Shipment shipment, Instant now) {
        order.status = OrderStatus.DELIVERED;
        order.deliveredAt = now;
        shipment.deliveredAt = now;
        shipment.status = ShipmentStatus.DELIVERED;
        if (order.paymentMethod == PaymentMethod.COD && order.paymentStatus == PaymentStatus.PENDING) {
            List<Payment> payments = paymentRepository.findByOrderId(order.id);
            Payment cod = payments.stream().filter(p -> p.gateway == com.ecommerce.enums.GatewayType.COD).findFirst().orElse(null);
            if (cod != null) {
                cod.status = TransactionStatus.SUCCESS;
                cod.paidAt = now;
                PaymentTransaction txn = new PaymentTransaction();
                txn.payment = cod;
                txn.transactionType = PaymentTransactionType.CAPTURE;
                txn.gatewayTransactionId = "COD-" + order.orderNumber;
                txn.amount = cod.amount;
                txn.status = "CAPTURED";
                paymentTransactionRepository.persist(txn);
            }
            order.paymentStatus = PaymentStatus.PAID;
            notificationService.notify(order.user, NotificationType.PAYMENT, "Cash on delivery collected",
                    "We collected " + order.currency + " " + order.grandTotal.toPlainString() + " for order " + order.orderNumber + ".",
                    "/orders/" + order.id);
        }
        notificationService.notify(order.user, NotificationType.ORDER, "Order " + order.orderNumber + " delivered",
                "Your order has been delivered. We hope you love it!", "/orders/" + order.id);
    }

    // ---- Cancellation & expiry -----------------------------------------------

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void expireOrderIfPending(Long orderId) {
        Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null) {
            return;
        }
        Instant now = Instant.now();
        if (order.status != OrderStatus.PENDING || order.paymentExpiresAt == null || order.paymentExpiresAt.isAfter(now)) {
            return;
        }
        boolean paid = paymentRepository.findByOrderId(order.id).stream()
                .anyMatch(p -> p.status == TransactionStatus.SUCCESS);
        if (paid) {
            return;
        }
        cancelInternal(order, "Payment window expired before payment was completed", null, true);
    }

    private void cancelInternal(Order order, String reason, Long actorId, boolean expired) {
        if (order.status == OrderStatus.CANCELLED) {
            return;
        }
        if (!OrderStatusPolicy.canCustomerCancel(order)) {
            throw ApiException.conflict("ORDER_NOT_CANCELLABLE",
                    "Orders can only be cancelled before they are shipped. Once delivered, please request a return.");
        }
        Instant now = Instant.now();
        List<Payment> payments = paymentRepository.findByOrderId(order.id);
        Payment paidPayment = payments.stream()
                .filter(p -> p.status == TransactionStatus.SUCCESS || p.status == TransactionStatus.PARTIALLY_REFUNDED)
                .findFirst().orElse(null);
        boolean reserved = order.paymentStatus == PaymentStatus.PENDING && paidPayment == null
                && order.paymentMethod != PaymentMethod.COD;

        // Restore stock: open reservations are released; paid or COD orders are restocked from sold.
        Map<Long, Integer> qtyByProduct = new TreeMap<>();
        for (OrderItem item : order.items) {
            if (item.product != null) {
                qtyByProduct.merge(item.product.id, item.quantity, Integer::sum);
            }
        }
        for (Map.Entry<Long, Integer> entry : qtyByProduct.entrySet()) {
            int updated = reserved ? inventoryRepository.releaseReservation(entry.getKey(), entry.getValue())
                    : inventoryRepository.restockSold(entry.getKey(), entry.getValue());
            if (updated == 0) {
                continue;
            }
            Inventory fresh = inventoryRepository.reload(entry.getKey());
            Product product = productRepository.findByIdOptional(entry.getKey()).orElse(null);
            InventoryTransaction txn = new InventoryTransaction();
            txn.product = product;
            txn.orderId = order.id;
            txn.type = reserved ? InventoryTransactionType.RELEASE : InventoryTransactionType.RETURN;
            txn.quantity = entry.getValue();
            txn.availableAfter = fresh != null ? fresh.availableStock : 0;
            txn.reservedAfter = fresh != null ? fresh.reservedStock : 0;
            txn.soldAfter = fresh != null ? fresh.soldStock : 0;
            txn.reason = expired ? "Order expired - stock released" : "Order cancelled - stock restored";
            txn.reference = order.orderNumber;
            inventoryTransactionRepository.persist(txn);
        }

        for (Payment payment : payments) {
            if (payment == paidPayment) {
                continue;
            }
            if (payment.status == TransactionStatus.CREATED || payment.status == TransactionStatus.PENDING
                    || payment.status == TransactionStatus.FAILED) {
                payment.status = TransactionStatus.CANCELLED;
                PaymentTransaction txn = new PaymentTransaction();
                txn.payment = payment;
                txn.transactionType = PaymentTransactionType.CANCELLATION;
                txn.amount = payment.amount;
                txn.status = "CANCELLED";
                paymentTransactionRepository.persist(txn);
            }
        }

        String cancelReason = reason == null || reason.isBlank() ? "Cancelled" : reason.trim();
        if (cancelReason.length() > 500) {
            cancelReason = cancelReason.substring(0, 500);
        }
        order.status = OrderStatus.CANCELLED;
        order.cancelledAt = now;
        order.cancelReason = cancelReason;
        couponService.releaseUsage(order.id);

        String finalCancelReason = cancelReason;
        shipmentRepository.findByOrderId(order.id).ifPresent(shipment -> {
            if (shipment.status != ShipmentStatus.DELIVERED) {
                shipment.status = ShipmentStatus.CANCELLED;
                statusEvent(shipment, ShipmentStatus.CANCELLED, null, "Order cancelled: " + finalCancelReason, actorId);
            }
        });

        if (paidPayment != null) {
            Refund existing = refundRepository.find("order.id = ?1 and returnRequest is null", order.id).firstResult();
            Refund refund = existing;
            if (refund == null) {
                refund = new Refund();
                refund.order = order;
                refund.payment = paidPayment;
                refund.amount = Money.scale(order.grandTotal);
                refund.reason = "Order cancelled: " + cancelReason;
                refund.status = com.ecommerce.enums.RefundStatus.PENDING;
                refund.idempotencyKey = "ORDER-" + order.id + "-CANCEL-REFUND";
                refund.processedBy = actorId;
                refundRepository.persist(refund);
                refundRepository.flush();
            }
            if (refund.status == com.ecommerce.enums.RefundStatus.PENDING || refund.status == com.ecommerce.enums.RefundStatus.FAILED) {
                refundService.process(refund, actorId);
            }
        }

        notificationService.notify(order.user, NotificationType.ORDER, "Order " + order.orderNumber + " cancelled",
                expired ? "Your order was cancelled because the payment window expired." : "Your order was cancelled. " + cancelReason,
                "/orders/" + order.id);
        emailService.sendOrderCancelled(order);
        auditService.log(actorId, expired ? "ORDER_EXPIRED" : "ORDER_CANCELLED", "Order", String.valueOf(order.id),
                "Order " + order.orderNumber + " cancelled: " + cancelReason);
    }

    // ---- Helpers -------------------------------------------------------------

    private void shipInternal(Order order, String carrier, String trackingNumber, Long deliveryPartnerId, Long adminId, String note) {
        Shipment shipment = shipmentService.ensureShipment(order);
        String normalizedTracking = trackingNumber == null || trackingNumber.isBlank() ? null : trackingNumber.trim();
        // Check uniqueness BEFORE mutating the managed entity: otherwise the query's auto-flush
        // would hit the database unique constraint and surface as a 500 instead of a clean 409.
        if (normalizedTracking != null && shipmentRepository.existsByTrackingNumber(normalizedTracking, shipment.id)) {
            throw ApiException.conflict("TRACKING_NUMBER_IN_USE", "This tracking number is already used by another shipment");
        }
        if (carrier != null && !carrier.isBlank()) {
            shipment.carrier = carrier.trim();
        }
        if (normalizedTracking != null) {
            shipment.trackingNumber = normalizedTracking;
        } else if (shipment.trackingNumber == null || shipment.trackingNumber.isBlank()) {
            shipment.trackingNumber = shipmentService.uniqueTrackingNumber();
        }
        if (deliveryPartnerId != null) {
            User partner = userRepository.findActiveById(deliveryPartnerId)
                    .orElseThrow(() -> ApiException.badRequest("INVALID_DELIVERY_PARTNER", "Delivery partner not found"));
            if (partner.status != UserStatus.ACTIVE || partner.roles.stream().noneMatch(r -> r.name == RoleName.DELIVERY_PARTNER)) {
                throw ApiException.badRequest("INVALID_DELIVERY_PARTNER", "Selected user is not an active delivery partner");
            }
            shipment.deliveryPartner = partner;
        }
        Instant now = Instant.now();
        if (order.status == OrderStatus.PROCESSING) {
            order.status = OrderStatus.PACKED;
        }
        order.status = OrderStatus.SHIPPED;
        shipment.shippedAt = now;
        shipment.status = shipment.deliveryPartner != null ? ShipmentStatus.ASSIGNED : ShipmentStatus.IN_TRANSIT;
        if (note != null && !note.isBlank()) {
            shipment.deliveryNotes = note.length() > 500 ? note.substring(0, 500) : note;
        }
        statusEvent(shipment, ShipmentStatus.IN_TRANSIT, "VV Boutique Fulfilment Centre",
                "Shipment dispatched" + (shipment.deliveryPartner != null ? " and assigned to " + shipment.deliveryPartner.fullName : ""),
                adminId);
        notificationService.notify(order.user, NotificationType.SHIPMENT, "Order " + order.orderNumber + " shipped",
                "Your order has been shipped" + (shipment.trackingNumber != null ? " (tracking " + shipment.trackingNumber + ")" : "") + ".",
                "/orders/" + order.id + "/tracking");
        emailService.sendShipmentUpdate(order, shipment, "Shipped");
    }

    private void statusEvent(Shipment shipment, ShipmentStatus status, String location, String remarks, Long actorId) {
        if (status == ShipmentStatus.CANCELLED) {
            ShipmentTracking tracking = new ShipmentTracking();
            tracking.shipment = shipment;
            tracking.status = status;
            tracking.location = location;
            tracking.remarks = remarks;
            tracking.eventTime = Instant.now();
            tracking.createdBy = actorId;
            shipmentTrackingRepository.persist(tracking);
            return;
        }
        shipmentService.addEvent(shipment, status, location, remarks, actorId);
    }

    private OrderSummaryResponse toSummary(Order order) {
        boolean returnRequested = returnRequestRepository.findOpenByOrderId(order.id).isPresent();
        return orderMapper.toSummary(order, returnRequested);
    }

    private OrderDetailResponse buildDetail(Order order) {
        List<Payment> payments = paymentRepository.findByOrderId(order.id);
        Shipment shipment = shipmentRepository.findByOrderId(order.id).orElse(null);
        ShipmentInfo shipmentInfo = shipment != null ? orderMapper.toShipmentInfo(shipment) : null;
        ReturnRequest open = returnRequestRepository.findOpenByOrderId(order.id).orElse(null);
        boolean returnRequested = returnRequestRepository.findByOrderId(order.id).stream().anyMatch(
                r -> r.status == com.ecommerce.enums.ReturnStatus.REQUESTED || r.status == com.ecommerce.enums.ReturnStatus.APPROVED
                        || r.status == com.ecommerce.enums.ReturnStatus.RECEIVED || r.status == com.ecommerce.enums.ReturnStatus.REFUND_INITIATED
                        || r.status == com.ecommerce.enums.ReturnStatus.COMPLETED);
        return orderMapper.toDetail(order, payments, shipmentInfo,
                open != null ? open.id : null, open != null ? open.status.name() : null, returnRequested);
    }

    /** Generates the invoice PDF for an order owned by the given customer. */
    @Transactional
    public InvoiceFile invoiceForUser(Long userId, Long orderId) {
        Order order = requireOwned(userId, orderId);
        return new InvoiceFile(order.orderNumber, invoicePdfService.generate(order));
    }

    /** Generates the invoice PDF for any order (admin/manager). */
    @Transactional
    public InvoiceFile invoiceForAdmin(Long orderId) {
        Order order = requireOrder(orderId);
        return new InvoiceFile(order.orderNumber, invoicePdfService.generate(order));
    }

    public record InvoiceFile(String orderNumber, byte[] content) {
    }

    private Order requireOwned(Long userId, Long orderId) {
        return orderRepository.findByIdAndUser(orderId, userId)
                .orElseThrow(() -> ApiException.notFound("ORDER_NOT_FOUND", "Order not found"));
    }

    @Transactional
    public Order requireOrder(Long orderId) {
        return orderRepository.findByIdOptional(orderId)
                .filter(o -> o.deletedAt == null)
                .orElseThrow(() -> ApiException.notFound("ORDER_NOT_FOUND", "Order not found"));
    }

    private ShipmentAdminResponse toShipmentAdminResponse(Shipment shipment) {
        Order order = shipment.order;
        return new ShipmentAdminResponse(
                shipment.id,
                shipment.shipmentNumber,
                order.id,
                order.orderNumber,
                order.status.name(),
                order.user != null ? order.user.fullName : null,
                order.user != null ? order.user.email : null,
                order.shipCity,
                order.shipState,
                order.shipPostalCode,
                shipment.carrier,
                shipment.trackingNumber,
                shipment.status.name(),
                shipment.deliveryPartner != null ? shipment.deliveryPartner.id : null,
                shipment.deliveryPartner != null ? shipment.deliveryPartner.fullName : null,
                shipment.deliveryPartner != null ? shipment.deliveryPartner.phone : null,
                shipment.estimatedDeliveryDate,
                shipment.shippedAt,
                shipment.deliveredAt,
                shipment.deliveryNotes,
                shipment.createdAt);
    }
}
