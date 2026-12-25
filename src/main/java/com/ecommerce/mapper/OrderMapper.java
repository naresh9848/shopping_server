package com.ecommerce.mapper;

import com.ecommerce.config.AppProperties;
import com.ecommerce.dto.order.OrderDtos.AddressSnapshot;
import com.ecommerce.dto.order.OrderDtos.OrderDetailResponse;
import com.ecommerce.dto.order.OrderDtos.OrderItemResponse;
import com.ecommerce.dto.order.OrderDtos.OrderSummaryResponse;
import com.ecommerce.dto.order.OrderDtos.RefundResponse;
import com.ecommerce.dto.order.OrderDtos.ReturnResponse;
import com.ecommerce.dto.order.OrderDtos.ShipmentInfo;
import com.ecommerce.dto.order.OrderDtos.TrackingEventResponse;
import com.ecommerce.dto.payment.PaymentDtos.PaymentResponse;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.Refund;
import com.ecommerce.entity.ReturnRequest;
import com.ecommerce.entity.Shipment;
import com.ecommerce.entity.ShipmentTracking;
import com.ecommerce.service.OrderStatusPolicy;
import com.ecommerce.service.SettingsService;
import com.ecommerce.util.Money;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@ApplicationScoped
public class OrderMapper {

    @Inject
    AppProperties properties;

    @Inject
    SettingsService settingsService;

    public OrderItemResponse toItemResponse(OrderItem item) {
        BigDecimal finalLineTotal = Money.sum(Money.subtract(item.lineTotal, item.couponDiscount), item.taxAmount);
        return new OrderItemResponse(
                item.id,
                item.product != null ? item.product.id : null,
                item.productName,
                item.sku,
                item.imageUrl,
                item.size,
                item.color,
                Money.scale(item.mrp),
                Money.scale(item.unitPrice),
                item.quantity,
                Money.scale(item.taxPercentage),
                Money.scale(item.taxAmount),
                Money.scale(item.discountAmount),
                Money.scale(item.couponDiscount),
                Money.scale(item.lineTotal),
                finalLineTotal);
    }

    public OrderSummaryResponse toSummary(Order order, boolean returnRequested) {
        List<OrderItem> items = order.items == null ? List.of() : order.items;
        int totalItems = items.stream().mapToInt(i -> i.quantity).sum();
        OrderItem first = items.isEmpty() ? null : items.get(0);
        Instant now = Instant.now();
        boolean returnable = OrderStatusPolicy.canCustomerReturn(order, settingsService.returnWindowDays(), now)
                && !returnRequested;
        return new OrderSummaryResponse(
                order.id,
                order.orderNumber,
                order.status.name(),
                order.paymentStatus.name(),
                order.paymentMethod.name(),
                Money.scale(order.grandTotal),
                totalItems,
                first != null ? first.imageUrl : null,
                first != null ? first.productName : null,
                first != null ? first.sku : null,
                order.placedAt,
                order.estimatedDeliveryDate,
                OrderStatusPolicy.canCustomerCancel(order),
                returnable,
                returnRequested);
    }

    public OrderDetailResponse toDetail(Order order, List<Payment> payments, ShipmentInfo shipment,
                                        Long activeReturnId, String activeReturnStatus, boolean returnRequested) {
        Instant now = Instant.now();
        BigDecimal productTotal = Money.scale(order.subtotal);
        BigDecimal productDiscount = Money.scale(order.productDiscount);
        BigDecimal subtotal = Money.subtract(productTotal, productDiscount);
        BigDecimal couponDiscount = Money.scale(order.couponDiscount);
        BigDecimal taxableAmount = Money.subtract(subtotal, couponDiscount);
        List<OrderItem> items = order.items == null ? List.of() : order.items;
        boolean returnable = OrderStatusPolicy.canCustomerReturn(order, settingsService.returnWindowDays(), now)
                && activeReturnId == null;
        return new OrderDetailResponse(
                order.id,
                order.orderNumber,
                order.user != null ? order.user.id : null,
                order.user != null ? order.user.fullName : null,
                order.user != null ? order.user.email : null,
                order.user != null ? order.user.phone : null,
                order.status.name(),
                order.paymentStatus.name(),
                order.paymentMethod.name(),
                productTotal,
                productDiscount,
                subtotal,
                order.couponCode,
                couponDiscount,
                taxableAmount,
                Money.scale(order.taxAmount),
                Money.scale(order.shippingAmount),
                Money.scale(order.grandTotal),
                order.currency,
                order.shippingMethodCode,
                order.shippingMethodName,
                order.estimatedDeliveryDate,
                addressSnapshot(order),
                order.customerNote,
                order.cancelReason,
                order.placedAt,
                order.confirmedAt,
                order.deliveredAt,
                order.cancelledAt,
                order.paymentExpiresAt,
                items.stream().map(this::toItemResponse).toList(),
                payments == null ? List.of() : payments.stream().map(this::toPaymentResponse).toList(),
                shipment,
                activeReturnId,
                activeReturnStatus,
                OrderStatusPolicy.canCustomerCancel(order),
                returnable,
                OrderStatusPolicy.canPayNow(order, now),
                order.createdAt);
    }

    public AddressSnapshot addressSnapshot(Order order) {
        return new AddressSnapshot(order.shipFullName, order.shipPhone, order.shipLine1, order.shipLine2,
                order.shipCity, order.shipState, order.shipPostalCode, order.shipCountry);
    }

    public ShipmentInfo toShipmentInfo(Shipment shipment) {
        if (shipment == null) {
            return null;
        }
        return new ShipmentInfo(
                shipment.id,
                shipment.shipmentNumber,
                shipment.carrier,
                shipment.trackingNumber,
                shipment.status.name(),
                shipment.deliveryPartner != null ? shipment.deliveryPartner.id : null,
                shipment.deliveryPartner != null ? shipment.deliveryPartner.fullName : null,
                shipment.deliveryPartner != null ? shipment.deliveryPartner.phone : null,
                shipment.estimatedDeliveryDate,
                shipment.shippedAt,
                shipment.deliveredAt,
                shipment.deliveryNotes);
    }

    public TrackingEventResponse toTrackingEvent(ShipmentTracking tracking) {
        return new TrackingEventResponse(tracking.status.name(), tracking.location, tracking.remarks, tracking.eventTime);
    }

    public PaymentResponse toPaymentResponse(Payment payment) {
        return new PaymentResponse(
                payment.id,
                payment.order != null ? payment.order.id : null,
                payment.order != null ? payment.order.orderNumber : null,
                payment.gateway.name(),
                payment.gatewayOrderId,
                payment.gatewayPaymentId,
                Money.scale(payment.amount),
                payment.currency,
                payment.status.name(),
                payment.method != null ? payment.method.name() : null,
                Money.scale(payment.refundedAmount),
                payment.failureReason,
                payment.paidAt,
                payment.createdAt);
    }

    public RefundResponse toRefundResponse(Refund refund) {
        if (refund == null) {
            return null;
        }
        return new RefundResponse(
                refund.id,
                refund.returnRequest != null ? refund.returnRequest.id : null,
                refund.order.id,
                refund.order.orderNumber,
                refund.payment != null ? refund.payment.id : null,
                Money.scale(refund.amount),
                refund.reason,
                refund.status.name(),
                refund.gatewayRefundId,
                refund.failureReason,
                refund.processedAt,
                refund.createdAt);
    }

    public ReturnResponse toReturnResponse(ReturnRequest request, Refund refund) {
        return new ReturnResponse(
                request.id,
                request.returnNumber,
                request.order.id,
                request.order.orderNumber,
                request.user.id,
                request.user.fullName,
                request.user.email,
                request.reason,
                request.description,
                request.status.name(),
                Money.scale(request.refundAmount),
                request.adminNotes,
                request.requestedAt,
                request.processedAt,
                request.createdAt,
                toRefundResponse(refund));
    }
}
