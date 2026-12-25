package com.ecommerce.service;

import com.ecommerce.config.AppProperties;
import com.ecommerce.dto.admin.AdminDtos.UpdateReturnStatusRequest;
import com.ecommerce.dto.order.OrderDtos.CreateReturnRequest;
import com.ecommerce.dto.order.OrderDtos.ReturnResponse;
import com.ecommerce.entity.Inventory;
import com.ecommerce.entity.InventoryTransaction;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.Refund;
import com.ecommerce.entity.ReturnRequest;
import com.ecommerce.enums.InventoryTransactionType;
import com.ecommerce.enums.NotificationType;
import com.ecommerce.enums.OrderStatus;
import com.ecommerce.enums.PaymentStatus;
import com.ecommerce.enums.RefundStatus;
import com.ecommerce.enums.ReturnStatus;
import com.ecommerce.exception.ApiException;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.repository.InventoryRepository;
import com.ecommerce.repository.InventoryTransactionRepository;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.RefundRepository;
import com.ecommerce.repository.ReturnRequestRepository;
import com.ecommerce.util.Money;
import com.ecommerce.util.PageResponse;
import com.ecommerce.util.ReferenceGenerator;
import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@ApplicationScoped
public class ReturnService {

    @Inject
    ReturnRequestRepository returnRequestRepository;

    @Inject
    OrderRepository orderRepository;

    @Inject
    RefundRepository refundRepository;

    @Inject
    RefundService refundService;

    @Inject
    InventoryRepository inventoryRepository;

    @Inject
    InventoryTransactionRepository inventoryTransactionRepository;

    @Inject
    ProductRepository productRepository;

    @Inject
    OrderMapper orderMapper;

    @Inject
    AppProperties properties;

    @Inject
    SettingsService settingsService;

    @Inject
    NotificationService notificationService;

    @Inject
    EmailService emailService;

    @Inject
    AuditService auditService;

    // ---- Customer ------------------------------------------------------------

    @Transactional
    public ReturnResponse create(Long userId, Long orderId, CreateReturnRequest request) {
        Order order = orderRepository.findByIdAndUser(orderId, userId)
                .orElseThrow(() -> ApiException.notFound("ORDER_NOT_FOUND", "Order not found"));
        Instant now = Instant.now();
        if (order.status != OrderStatus.DELIVERED) {
            if (order.status == OrderStatus.RETURN_REQUESTED || order.status == OrderStatus.RETURNED || order.status == OrderStatus.REFUNDED) {
                throw ApiException.conflict("RETURN_ALREADY_EXISTS", "A return has already been requested for this order");
            }
            throw ApiException.conflict("ORDER_NOT_DELIVERED", "Only delivered orders can be returned");
        }
        if (!OrderStatusPolicy.canCustomerReturn(order, settingsService.returnWindowDays(), now)) {
            throw ApiException.conflict("RETURN_WINDOW_EXPIRED",
                    "The " + settingsService.returnWindowDays() + "-day return window for this order has expired");
        }
        if (returnRequestRepository.findOpenByOrderId(order.id).isPresent()) {
            throw ApiException.conflict("RETURN_ALREADY_EXISTS", "A return request is already open for this order");
        }
        ReturnRequest ret = new ReturnRequest();
        ret.returnNumber = uniqueReturnNumber();
        ret.order = order;
        ret.user = order.user;
        ret.reason = request.reason().trim();
        ret.description = request.description() == null || request.description().isBlank() ? null : request.description().trim();
        ret.status = ReturnStatus.REQUESTED;
        ret.refundAmount = Money.scale(order.grandTotal);
        ret.requestedAt = now;
        returnRequestRepository.persist(ret);
        returnRequestRepository.flush();

        order.status = OrderStatus.RETURN_REQUESTED;
        notificationService.notify(order.user, NotificationType.RETURN, "Return request submitted",
                "We received your return request " + ret.returnNumber + " for order " + order.orderNumber + ".",
                "/orders/" + order.id);
        auditService.log(userId, "RETURN_REQUESTED", "Return", String.valueOf(ret.id),
                "Return " + ret.returnNumber + " requested for order " + order.orderNumber);
        return toResponse(ret);
    }

    @Transactional
    public PageResponse<ReturnResponse> listMine(Long userId, ReturnStatus status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 50);
        var query = returnRequestRepository.findByUser(userId, status);
        long total = query.count();
        List<ReturnResponse> content = query.page(Page.of(safePage, safeSize)).list().stream().map(this::toResponse).toList();
        return PageResponse.of(content, safePage, safeSize, total);
    }

    @Transactional
    public ReturnResponse getMine(Long userId, Long returnId) {
        ReturnRequest ret = returnRequestRepository.findByIdOptional(returnId)
                .filter(r -> r.user.id.equals(userId))
                .orElseThrow(() -> ApiException.notFound("RETURN_NOT_FOUND", "Return request not found"));
        return toResponse(ret);
    }

    @Transactional
    public ReturnResponse cancelMine(Long userId, Long returnId) {
        ReturnRequest ret = returnRequestRepository.findByIdForUpdate(returnId)
                .filter(r -> r.user.id.equals(userId))
                .orElseThrow(() -> ApiException.notFound("RETURN_NOT_FOUND", "Return request not found"));
        if (ret.status != ReturnStatus.REQUESTED) {
            throw ApiException.conflict("RETURN_NOT_CANCELLABLE", "This return request can no longer be cancelled");
        }
        ret.status = ReturnStatus.CANCELLED;
        ret.processedAt = Instant.now();
        Order order = ret.order;
        if (order.status == OrderStatus.RETURN_REQUESTED) {
            order.status = OrderStatus.DELIVERED;
        }
        notificationService.notify(ret.user, NotificationType.RETURN, "Return request cancelled",
                "Your return request " + ret.returnNumber + " has been cancelled.", "/orders/" + order.id);
        auditService.log(userId, "RETURN_CANCELLED", "Return", String.valueOf(ret.id), "Return " + ret.returnNumber + " cancelled by customer");
        return toResponse(ret);
    }

    // ---- Admin ---------------------------------------------------------------

    @Transactional
    public PageResponse<ReturnResponse> adminList(ReturnStatus status, String q, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        var query = returnRequestRepository.search(status, q);
        long total = query.count();
        List<ReturnResponse> content = query.page(Page.of(safePage, safeSize)).list().stream().map(this::toResponse).toList();
        return PageResponse.of(content, safePage, safeSize, total);
    }

    @Transactional
    public ReturnResponse adminGet(Long returnId) {
        return toResponse(require(returnId));
    }

    @Transactional
    public ReturnResponse adminUpdateStatus(Long returnId, UpdateReturnStatusRequest request, Long adminId) {
        ReturnRequest ret = returnRequestRepository.findByIdForUpdate(returnId)
                .orElseThrow(() -> ApiException.notFound("RETURN_NOT_FOUND", "Return request not found"));
        ReturnStatus current = ret.status;
        ReturnStatus target = request.status();
        if (current == target) {
            return toResponse(ret);
        }
        if (current == ReturnStatus.COMPLETED || current == ReturnStatus.REJECTED || current == ReturnStatus.CANCELLED) {
            throw ApiException.conflict("RETURN_CLOSED", "This return request is already closed");
        }
        Order order = ret.order;
        Instant now = Instant.now();
        switch (target) {
            case APPROVED -> {
                requireCurrent(current, ReturnStatus.REQUESTED, target);
                ret.status = ReturnStatus.APPROVED;
                ret.processedAt = now;
                applyNotes(ret, request.adminNotes());
                if (request.refundAmount() != null) {
                    if (request.refundAmount().compareTo(order.grandTotal) > 0) {
                        throw ApiException.badRequest("INVALID_REFUND_AMOUNT", "Refund amount cannot exceed the order total");
                    }
                    ret.refundAmount = Money.scale(request.refundAmount());
                }
                notifyCustomer(ret, "Return approved", "Your return request " + ret.returnNumber + " has been approved. Please pack the items securely.", adminId, "RETURN_APPROVED");
            }
            case REJECTED -> {
                if (current != ReturnStatus.REQUESTED && current != ReturnStatus.APPROVED) {
                    throw ApiException.conflict("INVALID_RETURN_TRANSITION", "Only requested or approved returns can be rejected");
                }
                ret.status = ReturnStatus.REJECTED;
                ret.processedAt = now;
                applyNotes(ret, request.adminNotes());
                if (order.status == OrderStatus.RETURN_REQUESTED) {
                    order.status = OrderStatus.DELIVERED;
                }
                notifyCustomer(ret, "Return rejected",
                        "Your return request " + ret.returnNumber + " was not approved."
                                + (ret.adminNotes != null ? " Reason: " + ret.adminNotes : ""), adminId, "RETURN_REJECTED");
            }
            case RECEIVED -> {
                requireCurrent(current, ReturnStatus.APPROVED, target);
                ret.status = ReturnStatus.RECEIVED;
                ret.processedAt = now;
                applyNotes(ret, request.adminNotes());
                if (request.refundAmount() != null) {
                    if (request.refundAmount().compareTo(order.grandTotal) > 0) {
                        throw ApiException.badRequest("INVALID_REFUND_AMOUNT", "Refund amount cannot exceed the order total");
                    }
                    ret.refundAmount = Money.scale(request.refundAmount());
                }
                restockReturnedItems(ret, adminId);
                order.status = OrderStatus.RETURNED;
                if (ret.refundAmount.signum() <= 0) {
                    throw ApiException.badRequest("INVALID_REFUND_AMOUNT", "Refund amount must be greater than zero");
                }
                refundService.initiateForReturn(ret, ret.refundAmount, adminId);
                notifyCustomer(ret, "Return received",
                        "We received the returned items for " + ret.returnNumber + ". Your refund is being processed.", adminId, "RETURN_RECEIVED");
            }
            case REFUND_INITIATED -> {
                if (current != ReturnStatus.RECEIVED && current != ReturnStatus.APPROVED && current != ReturnStatus.REFUND_INITIATED) {
                    throw ApiException.conflict("INVALID_RETURN_TRANSITION", "Return must be approved and received before refunding");
                }
                if (current == ReturnStatus.REFUND_INITIATED) {
                    Retry_outcome outcome = retryRefund(ret, request, adminId);
                    if (outcome == Retry_outcome.NOTHING_TO_DO) {
                        return toResponse(ret);
                    }
                } else {
                    if (current == ReturnStatus.APPROVED) {
                        restockReturnedItems(ret, adminId);
                        order.status = OrderStatus.RETURNED;
                    }
                    ret.status = ReturnStatus.RECEIVED;
                    applyNotes(ret, request.adminNotes());
                    if (request.refundAmount() != null) {
                        if (request.refundAmount().compareTo(order.grandTotal) > 0) {
                            throw ApiException.badRequest("INVALID_REFUND_AMOUNT", "Refund amount cannot exceed the order total");
                        }
                        ret.refundAmount = Money.scale(request.refundAmount());
                    }
                    Refund refund = refundRepository.findByReturnId(ret.id).orElse(null);
                    if (refund == null) {
                        refundService.initiateForReturn(ret, ret.refundAmount, adminId);
                    } else {
                        refundService.retry(refund.id, adminId);
                    }
                }
            }
            case COMPLETED -> {
                if (current != ReturnStatus.RECEIVED && current != ReturnStatus.REFUND_INITIATED && current != ReturnStatus.APPROVED) {
                    throw ApiException.conflict("INVALID_RETURN_TRANSITION", "Return must be approved/received before completing the refund");
                }
                if (current == ReturnStatus.APPROVED) {
                    restockReturnedItems(ret, adminId);
                    order.status = OrderStatus.RETURNED;
                    ret.status = ReturnStatus.RECEIVED;
                }
                applyNotes(ret, request.adminNotes());
                Refund refund = refundRepository.findByReturnId(ret.id).orElse(null);
                if (refund == null) {
                    refund = refundService.initiateForReturn(ret, ret.refundAmount, adminId);
                }
                if (refund.status == RefundStatus.COMPLETED) {
                    ret.status = ReturnStatus.COMPLETED;
                } else if (refund.status == RefundStatus.FAILED || refund.status == RefundStatus.PENDING) {
                    refundService.retry(refund.id, adminId);
                } else {
                    // PROCESSING: mark completed manually (admin confirmed the refund settled).
                    refundService.completeRefund(refund, refund.gatewayRefundId, adminId);
                }
            }
            case CANCELLED -> {
                ret.status = ReturnStatus.CANCELLED;
                ret.processedAt = now;
                applyNotes(ret, request.adminNotes());
                if (order.status == OrderStatus.RETURN_REQUESTED) {
                    order.status = OrderStatus.DELIVERED;
                }
                notifyCustomer(ret, "Return cancelled", "Return request " + ret.returnNumber + " has been cancelled.", adminId, "RETURN_CANCELLED");
            }
            default -> throw ApiException.badRequest("INVALID_RETURN_STATUS", "Unsupported return status");
        }
        auditService.log(adminId, "RETURN_STATUS_UPDATED", "Return", String.valueOf(ret.id),
                "Return " + ret.returnNumber + " moved from " + current + " to " + ret.status);
        return toResponse(ret);
    }

    private enum Retry_outcome { NOTHING_TO_DO, PROCESSED }

    private Retry_outcome retryRefund(ReturnRequest ret, UpdateReturnStatusRequest request, Long adminId) {
        Refund refund = refundRepository.findByReturnId(ret.id).orElse(null);
        if (refund == null) {
            refundService.initiateForReturn(ret, ret.refundAmount, adminId);
            return Retry_outcome.PROCESSED;
        }
        if (request.adminNotes() != null && !request.adminNotes().isBlank()) {
            applyNotes(ret, request.adminNotes());
        }
        if (refund.status == RefundStatus.FAILED || refund.status == RefundStatus.PENDING) {
            refundService.retry(refund.id, adminId);
            return Retry_outcome.PROCESSED;
        }
        return Retry_outcome.NOTHING_TO_DO;
    }

    private void requireCurrent(ReturnStatus current, ReturnStatus expected, ReturnStatus target) {
        if (current != expected) {
            throw ApiException.conflict("INVALID_RETURN_TRANSITION",
                    "Cannot move return from " + current + " to " + target);
        }
    }

    private void applyNotes(ReturnRequest ret, String notes) {
        if (notes != null && !notes.isBlank()) {
            ret.adminNotes = notes.trim();
        }
    }

    private void notifyCustomer(ReturnRequest ret, String title, String message, Long adminId, String action) {
        notificationService.notify(ret.user, NotificationType.RETURN, title, message, "/orders/" + ret.order.id);
        emailService.sendReturnUpdate(ret, ret.status.name(), message);
        auditService.log(adminId, action, "Return", String.valueOf(ret.id), message);
    }

    private void restockReturnedItems(ReturnRequest ret, Long adminId) {
        Order order = ret.order;
        Map<Long, Integer> qtyByProduct = new TreeMap<>();
        for (OrderItem item : order.items) {
            if (item.product != null) {
                qtyByProduct.merge(item.product.id, item.quantity, Integer::sum);
            }
        }
        for (Map.Entry<Long, Integer> entry : qtyByProduct.entrySet()) {
            inventoryRepository.restockSold(entry.getKey(), entry.getValue());
            Inventory fresh = inventoryRepository.reload(entry.getKey());
            Product product = productRepository.findByIdOptional(entry.getKey()).orElse(null);
            InventoryTransaction txn = new InventoryTransaction();
            txn.product = product;
            txn.orderId = order.id;
            txn.type = InventoryTransactionType.RETURN;
            txn.quantity = entry.getValue();
            txn.availableAfter = fresh != null ? fresh.availableStock : 0;
            txn.reservedAfter = fresh != null ? fresh.reservedStock : 0;
            txn.soldAfter = fresh != null ? fresh.soldStock : 0;
            txn.reason = "Returned items received for " + ret.returnNumber;
            txn.reference = ret.returnNumber;
            txn.createdBy = adminId;
            inventoryTransactionRepository.persist(txn);
        }
    }

    @Transactional
    public ReturnRequest require(Long returnId) {
        return returnRequestRepository.findByIdOptional(returnId)
                .orElseThrow(() -> ApiException.notFound("RETURN_NOT_FOUND", "Return request not found"));
    }

    private ReturnResponse toResponse(ReturnRequest ret) {
        Refund refund = refundRepository.findByReturnId(ret.id).orElse(null);
        return orderMapper.toReturnResponse(ret, refund);
    }

    private String uniqueReturnNumber() {
        for (int i = 0; i < 10; i++) {
            String candidate = ReferenceGenerator.returnNumber();
            if (returnRequestRepository.find("returnNumber", candidate).count() == 0) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate return number");
    }
}
