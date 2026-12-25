package com.ecommerce.service;

import com.ecommerce.entity.Order;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentTransaction;
import com.ecommerce.entity.Refund;
import com.ecommerce.entity.ReturnRequest;
import com.ecommerce.enums.GatewayType;
import com.ecommerce.enums.NotificationType;
import com.ecommerce.enums.OrderStatus;
import com.ecommerce.enums.PaymentMethod;
import com.ecommerce.enums.PaymentStatus;
import com.ecommerce.enums.PaymentTransactionType;
import com.ecommerce.enums.RefundStatus;
import com.ecommerce.enums.ReturnStatus;
import com.ecommerce.enums.TransactionStatus;
import com.ecommerce.exception.ApiException;
import com.ecommerce.repository.PaymentRepository;
import com.ecommerce.repository.PaymentTransactionRepository;
import com.ecommerce.repository.RefundRepository;
import com.ecommerce.repository.ReturnRequestRepository;
import com.ecommerce.service.RazorpayClient.GatewayRefund;
import com.ecommerce.util.Money;
import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class RefundService {

    private static final Logger LOG = Logger.getLogger(RefundService.class);

    @Inject
    RefundRepository refundRepository;

    @Inject
    PaymentRepository paymentRepository;

    @Inject
    PaymentTransactionRepository paymentTransactionRepository;

    @Inject
    ReturnRequestRepository returnRequestRepository;

    @Inject
    RazorpayClient razorpayClient;

    @Inject
    OrderMapper orderMapper;

    @Inject
    NotificationService notificationService;

    @Inject
    EmailService emailService;

    @Inject
    AuditService auditService;

    /**
     * Creates the refund for a return (idempotent per return) and attempts to process it.
     * Online prepaid refunds go through the gateway; COD refunds are recorded as manual refunds.
     */
    @Transactional
    public Refund initiateForReturn(ReturnRequest returnRequest, BigDecimal amount, Long adminId) {
        Optional<Refund> existing = refundRepository.findByReturnId(returnRequest.id);
        if (existing.isPresent()) {
            return existing.get();
        }
        Order order = returnRequest.order;
        Payment payment = null;
        if (order.paymentMethod != PaymentMethod.COD) {
            List<Payment> paid = paymentRepository.findPaidByOrderIdForUpdate(order.id);
            payment = paid.stream().findFirst().orElse(null);
        }
        Refund refund = new Refund();
        refund.returnRequest = returnRequest;
        refund.order = order;
        refund.payment = payment;
        refund.amount = Money.scale(amount);
        refund.reason = "Refund for return " + returnRequest.returnNumber;
        refund.status = RefundStatus.PENDING;
        refund.idempotencyKey = "RET-" + returnRequest.id + "-REFUND";
        refund.processedBy = adminId;
        refundRepository.persist(refund);
        refundRepository.flush();
        returnRequest.status = ReturnStatus.REFUND_INITIATED;
        process(refund, adminId);
        return refund;
    }

    /** Attempts to execute a pending/failed refund through the gateway (or completes it for COD/mock). */
    @Transactional
    public Refund process(Refund refund, Long adminId) {
        if (refund.status == RefundStatus.COMPLETED || refund.status == RefundStatus.PROCESSING) {
            return refund;
        }
        Payment payment = refund.payment;
        refund.processedBy = adminId;
        refund.failureReason = null;
        if (payment != null && payment.gateway == GatewayType.RAZORPAY && payment.gatewayPaymentId != null) {
            try {
                GatewayRefund gatewayRefund = razorpayClient.createRefund(payment.gatewayPaymentId, refund.amount, refund.reason);
                refund.gatewayRefundId = gatewayRefund.id();
                addTxn(payment, PaymentTransactionType.REFUND, gatewayRefund.id(), refund.amount,
                        "processed".equalsIgnoreCase(gatewayRefund.status()) || razorpayClient.isMock() ? "COMPLETED" : "PENDING");
                if ("processed".equalsIgnoreCase(gatewayRefund.status()) || razorpayClient.isMock()) {
                    completeRefund(refund, gatewayRefund.id(), adminId);
                } else {
                    refund.status = RefundStatus.PROCESSING;
                }
            } catch (ApiException e) {
                LOG.warnf("Refund gateway failure for order %s: %s", refund.order.orderNumber, e.getMessage());
                failRefund(refund, e.getMessage(), adminId);
            }
        } else {
            // COD / manual refunds have no gateway leg.
            addTxnOrNull(payment, PaymentTransactionType.REFUND, null, refund.amount, "COMPLETED");
            completeRefund(refund, null, adminId);
        }
        return refund;
    }

    @Transactional
    public Refund retry(Long refundId, Long adminId) {
        Refund refund = refundRepository.findByIdForUpdate(refundId)
                .orElseThrow(() -> ApiException.notFound("REFUND_NOT_FOUND", "Refund not found"));
        if (refund.status == RefundStatus.COMPLETED) {
            throw ApiException.conflict("REFUND_ALREADY_COMPLETED", "This refund has already been completed");
        }
        if (refund.status == RefundStatus.PROCESSING) {
            throw ApiException.conflict("REFUND_PROCESSING", "This refund is already being processed by the gateway");
        }
        refund.status = RefundStatus.PENDING;
        return process(refund, adminId);
    }

    /** Marks a refund as failed (gateway failure, webhook, or manual admin action). */
    @Transactional
    public Refund failRefund(Refund refund, String reason, Long adminId) {
        if (refund.status == RefundStatus.COMPLETED) {
            return refund;
        }
        refund.status = RefundStatus.FAILED;
        refund.failureReason = reason != null && reason.length() > 500 ? reason.substring(0, 500) : reason;
        refund.processedBy = adminId;
        addTxnOrNull(refund.payment, PaymentTransactionType.REFUND, refund.gatewayRefundId, refund.amount, "FAILED");
        ReturnRequest ret = refund.returnRequest;
        if (ret != null) {
            notificationService.notify(ret.user, NotificationType.REFUND, "Refund could not be processed",
                    "We could not process the refund for order " + refund.order.orderNumber
                            + ". Our support team will contact you within 24 hours.", "/orders/" + refund.order.id);
            emailService.sendReturnUpdate(ret, "REFUND FAILED",
                    "We could not process your refund automatically. Our team will reach out to you shortly.");
        }
        auditService.log(adminId, "REFUND_FAILED", "Refund", String.valueOf(refund.id),
                "Refund for order " + refund.order.orderNumber + " failed: " + reason);
        return refund;
    }

    /** Completes a refund: updates refund, payment, order and return statuses and notifies the customer. */
    @Transactional
    public Refund completeRefund(Refund refund, String gatewayRefundId, Long processedBy) {
        if (refund.status == RefundStatus.COMPLETED) {
            return refund;
        }
        Instant now = Instant.now();
        refund.status = RefundStatus.COMPLETED;
        if (gatewayRefundId != null && !gatewayRefundId.isBlank()) {
            refund.gatewayRefundId = gatewayRefundId;
        }
        refund.processedAt = now;
        refund.processedBy = processedBy;
        refund.failureReason = null;

        Order order = refund.order;
        Payment payment = refund.payment;
        if (payment != null) {
            payment.refundedAmount = Money.sum(payment.refundedAmount, refund.amount);
            boolean fullyRefunded = payment.refundedAmount.compareTo(payment.amount) >= 0;
            payment.status = fullyRefunded ? TransactionStatus.REFUNDED : TransactionStatus.PARTIALLY_REFUNDED;
            order.paymentStatus = fullyRefunded ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED;
        } else {
            BigDecimal refundedSoFar = sumCompletedRefunds(order.id);
            boolean fullyRefunded = refundedSoFar.compareTo(order.grandTotal) >= 0;
            order.paymentStatus = fullyRefunded ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED;
        }
        ReturnRequest ret = refund.returnRequest;
        if (ret != null || order.status != OrderStatus.CANCELLED) {
            order.status = OrderStatus.REFUNDED;
        }
        if (ret != null) {
            ret.status = ReturnStatus.COMPLETED;
            ret.processedAt = now;
            notificationService.notify(ret.user, NotificationType.REFUND, "Refund completed",
                    "A refund of " + order.currency + " " + refund.amount.toPlainString() + " for order "
                            + order.orderNumber + " has been processed.", "/orders/" + order.id);
            emailService.sendRefundConfirmation(order, refund.amount);
        }
        auditService.log(processedBy, "REFUND_COMPLETED", "Refund", String.valueOf(refund.id),
                "Refund of " + refund.amount + " completed for order " + order.orderNumber);
        return refund;
    }

    /** Processes refund status callbacks coming from Razorpay webhooks. */
    @Transactional
    public void handleGatewayRefundEvent(String gatewayRefundId, String gatewayPaymentId, String gatewayStatus, String failureReason) {
        Refund refund = null;
        if (gatewayRefundId != null) {
            refund = refundRepository.find("gatewayRefundId", gatewayRefundId).firstResult();
        }
        if (refund == null && gatewayPaymentId != null) {
            Payment payment = paymentRepository.find("gatewayPaymentId", gatewayPaymentId).firstResult();
            if (payment != null) {
                refund = refundRepository.find("payment.id = ?1 and status in ?2 order by id desc", payment.id,
                        List.of(RefundStatus.PENDING, RefundStatus.PROCESSING)).firstResult();
            }
        }
        if (refund == null) {
            LOG.warnf("Received refund webhook for unknown refund %s (payment %s)", gatewayRefundId, gatewayPaymentId);
            return;
        }
        String status = gatewayStatus == null ? "" : gatewayStatus.toLowerCase();
        if (status.equals("processed") || status.equals("completed")) {
            completeRefund(refund, gatewayRefundId != null ? gatewayRefundId : refund.gatewayRefundId, null);
        } else if (status.equals("failed")) {
            failRefund(refund, failureReason == null ? "Refund failed at payment gateway" : failureReason, null);
        } else if (gatewayRefundId != null && refund.gatewayRefundId == null) {
            refund.gatewayRefundId = gatewayRefundId;
            refund.status = RefundStatus.PROCESSING;
        }
    }

    @Transactional
    public Refund requireRefund(Long id) {
        return refundRepository.findByIdOptional(id).orElseThrow(() -> ApiException.notFound("REFUND_NOT_FOUND", "Refund not found"));
    }

    @Transactional
    public Refund requireRefundByGatewayId(String gatewayRefundId) {
        return refundRepository.find("gatewayRefundId", gatewayRefundId).firstResult();
    }

    @Transactional
    public Refund adminUpdateStatus(Long refundId, RefundStatus status, String notes, Long adminId) {
        Refund refund = refundRepository.findByIdForUpdate(refundId)
                .orElseThrow(() -> ApiException.notFound("REFUND_NOT_FOUND", "Refund not found"));
        if (status == RefundStatus.COMPLETED) {
            if (notes != null && !notes.isBlank()) {
                refund.failureReason = null;
            }
            return completeRefund(refund, refund.gatewayRefundId, adminId);
        }
        if (status == RefundStatus.FAILED) {
            return failRefund(refund, notes == null || notes.isBlank() ? "Marked failed by administrator" : notes, adminId);
        }
        if (status == RefundStatus.PROCESSING) {
            refund.status = RefundStatus.PROCESSING;
            return refund;
        }
        // PENDING -> re-attempt processing
        refund.status = RefundStatus.PENDING;
        return process(refund, adminId);
    }

    @Transactional
    public com.ecommerce.util.PageResponse<com.ecommerce.dto.order.OrderDtos.RefundResponse> adminList(RefundStatus status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        var query = refundRepository.search(status);
        long total = query.count();
        var content = query.page(Page.of(safePage, safeSize)).list().stream().map(orderMapper::toRefundResponse).toList();
        return com.ecommerce.util.PageResponse.of(content, safePage, safeSize, total);
    }

    private BigDecimal sumCompletedRefunds(Long orderId) {
        return refundRepository.findByOrderId(orderId).stream()
                .filter(r -> r.status == RefundStatus.COMPLETED)
                .map(r -> r.amount)
                .reduce(Money.ZERO, Money::sum);
    }

    private void addTxnOrNull(Payment payment, PaymentTransactionType type, String gatewayTxnId, BigDecimal amount, String status) {
        if (payment != null) {
            addTxn(payment, type, gatewayTxnId, amount, status);
        }
    }

    private void addTxn(Payment payment, PaymentTransactionType type, String gatewayTxnId, BigDecimal amount, String status) {
        PaymentTransaction txn = new PaymentTransaction();
        txn.payment = payment;
        txn.transactionType = type;
        txn.gatewayTransactionId = gatewayTxnId;
        txn.amount = Money.scale(amount);
        txn.status = status;
        paymentTransactionRepository.persist(txn);
    }
}
