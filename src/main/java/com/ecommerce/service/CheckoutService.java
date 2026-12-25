package com.ecommerce.service;

import com.ecommerce.config.AppProperties;
import com.ecommerce.dto.cart.CartDtos.CartItemResponse;
import com.ecommerce.dto.checkout.CheckoutDtos.CheckoutSummaryResponse;
import com.ecommerce.dto.checkout.CheckoutDtos.CheckoutValidateRequest;
import com.ecommerce.dto.checkout.CheckoutDtos.PlaceOrderRequest;
import com.ecommerce.dto.checkout.CheckoutDtos.PlaceOrderResponse;
import com.ecommerce.dto.checkout.CheckoutDtos.ShippingMethodOption;
import com.ecommerce.entity.Address;
import com.ecommerce.entity.Cart;
import com.ecommerce.entity.Inventory;
import com.ecommerce.entity.InventoryTransaction;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.Shipment;
import com.ecommerce.entity.ShippingMethod;
import com.ecommerce.entity.User;
import com.ecommerce.enums.GatewayType;
import com.ecommerce.enums.InventoryTransactionType;
import com.ecommerce.enums.NotificationType;
import com.ecommerce.enums.OrderStatus;
import com.ecommerce.enums.PaymentMethod;
import com.ecommerce.enums.PaymentStatus;
import com.ecommerce.enums.TransactionStatus;
import com.ecommerce.exception.ApiException;
import com.ecommerce.mapper.CartMapper;
import com.ecommerce.mapper.CartMapper.CartLine;
import com.ecommerce.repository.CartItemRepository;
import com.ecommerce.repository.CartRepository;
import com.ecommerce.repository.InventoryRepository;
import com.ecommerce.repository.InventoryTransactionRepository;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.PaymentRepository;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.service.CouponService.CouponEvaluation;
import com.ecommerce.service.PricingService.LineTax;
import com.ecommerce.service.PricingService.PricedLine;
import com.ecommerce.service.PricingService.PricingTotals;
import com.ecommerce.util.Money;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@ApplicationScoped
public class CheckoutService {

    @Inject
    AppProperties properties;

    @Inject
    CartService cartService;

    @Inject
    CartRepository cartRepository;

    @Inject
    CartItemRepository cartItemRepository;

    @Inject
    AddressService addressService;

    @Inject
    CouponService couponService;

    @Inject
    ShippingService shippingService;

    @Inject
    PricingService pricingService;

    @Inject
    InventoryRepository inventoryRepository;

    @Inject
    InventoryTransactionRepository inventoryTransactionRepository;

    @Inject
    ProductService productService;

    @Inject
    OrderRepository orderRepository;

    @Inject
    PaymentRepository paymentRepository;

    @Inject
    UserRepository userRepository;

    @Inject
    ShipmentService shipmentService;

    @Inject
    CartMapper cartMapper;

    @Inject
    NotificationService notificationService;

    @Inject
    EmailService emailService;

    @Inject
    AuditService auditService;

    @Transactional
    public CheckoutSummaryResponse summary(Long userId, CheckoutValidateRequest request) {
        List<PricedLine> lines = cartService.pricedLinesForUser(userId);
        List<String> warnings = new ArrayList<>();
        for (PricedLine line : lines) {
            if (line.availabilityMessage() != null) {
                warnings.add(line.productName() + ": " + line.availabilityMessage());
            }
        }

        Address address = null;
        if (request.addressId() != null) {
            address = addressService.requireOwned(userId, request.addressId());
        } else {
            address = addressService.list(userId).stream()
                    .filter(a -> a.defaultAddress())
                    .findFirst()
                    .map(a -> addressService.requireOwned(userId, a.id()))
                    .orElse(null);
        }

        ShippingMethod method = null;
        if (request.shippingMethodCode() != null && !request.shippingMethodCode().isBlank()) {
            try {
                method = shippingService.requireActiveByCode(request.shippingMethodCode());
            } catch (ApiException e) {
                warnings.add(e.getMessage() + ". Standard delivery has been selected instead.");
            }
        }
        if (method == null) {
            method = shippingService.defaultActive();
        }
        if (method == null) {
            throw ApiException.serviceUnavailable("NO_SHIPPING_METHOD", "No shipping methods are currently available");
        }

        CouponEvaluation couponEval = couponService.evaluate(userId, lines, request.couponCode());
        PricingTotals totals = pricingService.calculate(lines, couponEval.discount(), method);
        List<ShippingMethodOption> options = shippingService.activeOptions(totals.taxableAmount()).stream()
                .sorted((a, b) -> a.effectiveCharge().compareTo(b.effectiveCharge()))
                .toList();
        ShippingMethodOption selectedOption = shippingService.optionFor(method, totals.taxableAmount());

        List<CartItemResponse> items = lines.stream()
                .map(line -> cartMapper.toItemResponse(new CartLine(null, line)))
                .toList();
        String couponMessage = request.couponCode() == null || request.couponCode().isBlank() ? null : couponEval.message();
        if (request.couponCode() != null && !request.couponCode().isBlank() && !couponEval.applied()) {
            warnings.add(couponEval.message());
        }

        return new CheckoutSummaryResponse(
                items,
                totals.totalItems(),
                totals.productTotal(),
                totals.productDiscount(),
                totals.subtotal(),
                couponEval.applied() ? couponEval.code() : null,
                totals.couponDiscount(),
                couponEval.applied(),
                couponMessage,
                totals.taxableAmount(),
                totals.taxAmount(),
                totals.shippingAmount(),
                totals.grandTotal(),
                method.code,
                method.name,
                selectedOption.estimatedDeliveryDate(),
                address != null ? address.id : null,
                address != null,
                options,
                warnings);
    }

    @Transactional
    public PlaceOrderResponse placeOrder(Long userId, PlaceOrderRequest request) {
        User user = userRepository.findActiveById(userId).orElseThrow(() -> ApiException.unauthorized("Authentication is required"));
        Address address = addressService.requireOwned(userId, request.addressId());
        ShippingMethod method = shippingService.requireActiveByCode(request.shippingMethodCode());
        PaymentMethod paymentMethod = request.paymentMethod();
        boolean online = paymentMethod.isOnline();

        List<PricedLine> lines = cartService.pricedLinesForUser(userId);
        if (lines.isEmpty()) {
            throw ApiException.badRequest("CART_EMPTY", "Your cart is empty");
        }
        for (PricedLine line : lines) {
            if (!line.available()) {
                if (line.inStock()) {
                    throw ApiException.conflict("INSUFFICIENT_STOCK",
                            "Only " + line.availableStock() + " unit(s) of " + line.productName() + " left in stock. Please update your cart.");
                }
                throw ApiException.conflict(line.inStock() ? "INSUFFICIENT_STOCK" : "OUT_OF_STOCK",
                        line.productName() + " is " + (line.availabilityMessage() == null ? "unavailable" : line.availabilityMessage().toLowerCase()) + ".");
            }
        }

        CouponEvaluation couponEval = couponService.evaluate(userId, lines, request.couponCode());
        if (request.couponCode() != null && !request.couponCode().isBlank() && !couponEval.applied()) {
            throw ApiException.badRequest("COUPON_INVALID", couponEval.message());
        }
        BigDecimal couponDiscount = couponEval.applied() ? couponEval.discount() : Money.ZERO;
        PricingTotals totals = pricingService.calculate(lines, couponDiscount, method);

        // Aggregate quantities per product and mutate inventory atomically, in a stable id order to avoid deadlocks.
        Map<Long, Integer> qtyByProduct = new TreeMap<>();
        Map<Long, PricedLine> lineByProduct = new TreeMap<>();
        for (PricedLine line : lines) {
            qtyByProduct.merge(line.productId(), line.quantity(), Integer::sum);
            lineByProduct.putIfAbsent(line.productId(), line);
        }
        InventoryTransactionType stockTxnType = online ? InventoryTransactionType.RESERVE : InventoryTransactionType.SALE;
        for (Map.Entry<Long, Integer> entry : qtyByProduct.entrySet()) {
            Long productId = entry.getKey();
            int qty = entry.getValue();
            int updated = online ? inventoryRepository.reserve(productId, qty) : inventoryRepository.directSale(productId, qty);
            if (updated == 0) {
                throw ApiException.conflict("INSUFFICIENT_STOCK",
                        "Sorry, " + lineByProduct.get(productId).productName() + " does not have enough stock. Please review your cart.");
            }
        }

        Instant now = Instant.now();
        String currency = properties.razorpay().currency() == null ? "INR" : properties.razorpay().currency();
        ShippingMethodOption selected = shippingService.optionFor(method, totals.taxableAmount());

        Order order = new Order();
        order.orderNumber = uniqueOrderNumber();
        order.user = user;
        order.status = online ? OrderStatus.PENDING : OrderStatus.CONFIRMED;
        order.paymentStatus = PaymentStatus.PENDING;
        order.paymentMethod = paymentMethod;
        order.subtotal = totals.productTotal();
        order.productDiscount = totals.productDiscount();
        order.couponCode = couponEval.applied() ? couponEval.code() : null;
        order.couponDiscount = totals.couponDiscount();
        order.taxAmount = totals.taxAmount();
        order.shippingAmount = totals.shippingAmount();
        order.grandTotal = totals.grandTotal();
        order.currency = currency;
        order.shippingMethodCode = method.code;
        order.shippingMethodName = method.name;
        order.estimatedDeliveryDate = selected.estimatedDeliveryDate();
        order.shipFullName = address.fullName;
        order.shipPhone = address.phone;
        order.shipLine1 = address.line1;
        order.shipLine2 = address.line2;
        order.shipCity = address.city;
        order.shipState = address.state;
        order.shipPostalCode = address.postalCode;
        order.shipCountry = address.country;
        order.customerNote = request.customerNote() == null || request.customerNote().isBlank() ? null : request.customerNote().trim();
        order.placedAt = now;
        if (online) {
            order.paymentExpiresAt = now.plus(properties.order().paymentTimeoutMinutes(), ChronoUnit.MINUTES);
        } else {
            order.confirmedAt = now;
        }

        List<LineTax> lineTaxes = totals.lineTaxes();
        for (LineTax lineTax : lineTaxes) {
            PricedLine line = lineTax.line();
            OrderItem item = new OrderItem();
            item.order = order;
            item.product = line.product();
            item.productName = line.productName();
            item.sku = line.sku();
            item.imageUrl = line.imageUrl();
            item.size = line.size();
            item.color = line.color();
            item.mrp = line.mrp();
            item.unitPrice = line.unitPrice();
            item.quantity = line.quantity();
            item.taxPercentage = line.taxPercentage();
            item.taxAmount = lineTax.taxAmount();
            item.discountAmount = line.productDiscount();
            item.couponDiscount = lineTax.couponDiscount();
            item.lineTotal = line.lineTotal();
            order.items.add(item);
        }
        orderRepository.persist(order);
        orderRepository.flush();

        // Inventory audit trail with post-mutation snapshots.
        for (Map.Entry<Long, Integer> entry : qtyByProduct.entrySet()) {
            PricedLine line = lineByProduct.get(entry.getKey());
            Inventory fresh = inventoryRepository.reload(entry.getKey());
            InventoryTransaction txn = productService.newTransaction(line.product(), stockTxnType, entry.getValue(),
                    online ? "Stock reserved for order" : "Stock sold via COD order",
                    order.orderNumber, order.id, null);
            if (fresh != null) {
                txn.availableAfter = fresh.availableStock;
                txn.reservedAfter = fresh.reservedStock;
                txn.soldAfter = fresh.soldStock;
            }
            inventoryTransactionRepository.persist(txn);
        }

        if (couponEval.applied()) {
            couponService.recordUsage(couponEval.coupon(), user, order, totals.couponDiscount());
        }

        Payment payment = new Payment();
        payment.order = order;
        payment.user = user;
        payment.gateway = online ? GatewayType.RAZORPAY : GatewayType.COD;
        payment.amount = order.grandTotal;
        payment.currency = currency;
        payment.status = TransactionStatus.CREATED;
        payment.method = paymentMethod;
        payment.idempotencyKey = "ORDER-" + order.id + "-PAYMENT";
        paymentRepository.persist(payment);

        if (!online) {
            payment.status = TransactionStatus.PENDING;
            Shipment shipment = shipmentService.ensureShipment(order);
            order.status = OrderStatus.CONFIRMED;
            shipment.estimatedDeliveryDate = order.estimatedDeliveryDate;
        }

        // Cart is cleared once the order is successfully placed.
        Cart cart = cartRepository.findByUserId(userId).orElse(null);
        if (cart != null) {
            cartItemRepository.deleteByCartId(cart.id);
        }

        notificationService.notify(user, NotificationType.ORDER, "Order " + order.orderNumber + " placed",
                online ? "Complete your payment to confirm the order." : "Your order is confirmed. Pay on delivery.",
                "/orders/" + order.id);
        emailService.sendOrderConfirmation(order);
        auditService.log(user.id, "ORDER_PLACED", "Order", String.valueOf(order.id),
                "Order " + order.orderNumber + " placed via " + paymentMethod + " for " + order.grandTotal);

        return new PlaceOrderResponse(
                order.id,
                order.orderNumber,
                order.status.name(),
                order.paymentStatus.name(),
                order.paymentMethod.name(),
                Money.scale(order.grandTotal),
                online);
    }

    private String uniqueOrderNumber() {
        for (int i = 0; i < 10; i++) {
            String candidate = com.ecommerce.util.ReferenceGenerator.orderNumber();
            if (orderRepository.findByOrderNumber(candidate).isEmpty()) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate order number");
    }
}
