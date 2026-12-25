package com.ecommerce.dto.admin;

import com.ecommerce.dto.address.AddressDtos.AddressResponse;
import com.ecommerce.dto.order.OrderDtos.OrderSummaryResponse;
import com.ecommerce.enums.BannerPosition;
import com.ecommerce.enums.DiscountType;
import com.ecommerce.enums.OrderStatus;
import com.ecommerce.enums.PaymentStatus;
import com.ecommerce.enums.RefundStatus;
import com.ecommerce.enums.ReturnStatus;
import com.ecommerce.enums.RoleName;
import com.ecommerce.enums.ShipmentStatus;
import com.ecommerce.enums.UserStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public final class AdminDtos {

    private AdminDtos() {
    }

    // ---- Dashboard & reports ------------------------------------------------

    public record DailySalesPoint(LocalDate date, long orders, BigDecimal revenue) {
    }

    public record MonthlyRevenuePoint(String month, long orders, BigDecimal revenue) {
    }

    public record TopProduct(Long productId, String productName, long unitsSold, BigDecimal revenue) {
    }

    public record DashboardStatsResponse(
            BigDecimal totalRevenue,
            BigDecimal totalRefunds,
            BigDecimal netRevenue,
            BigDecimal todayRevenue,
            BigDecimal monthRevenue,
            long totalOrders,
            long totalCustomers,
            long totalProducts,
            long pendingOrders,
            long deliveredOrders,
            long cancelledOrders,
            long lowStockProducts,
            long totalAvailableUnits,
            List<DailySalesPoint> dailySales,
            List<MonthlyRevenuePoint> monthlyRevenue,
            List<TopProduct> topProducts,
            List<OrderSummaryResponse> recentOrders,
            Map<String, Long> ordersByStatus,
            Instant generatedAt) {
    }

    public record SalesReportRow(String period, long orders, BigDecimal revenue) {
    }

    public record SalesReportResponse(
            Instant from,
            Instant to,
            String groupBy,
            BigDecimal grossRevenue,
            BigDecimal totalRefunds,
            BigDecimal netRevenue,
            long totalOrders,
            BigDecimal averageOrderValue,
            List<SalesReportRow> rows,
            List<TopProduct> topProducts) {
    }

    // ---- Customers ----------------------------------------------------------

    public record AdminCustomerResponse(
            Long id,
            String fullName,
            String email,
            String phone,
            String status,
            List<String> roles,
            boolean emailVerified,
            long orderCount,
            BigDecimal totalSpent,
            Instant createdAt,
            Instant lastLoginAt) {
    }

    public record CustomerDetailResponse(
            AdminCustomerResponse customer,
            List<AddressResponse> addresses,
            List<OrderSummaryResponse> recentOrders) {
    }

    public record UpdateUserStatusRequest(
            @NotNull(message = "Status is required")
            UserStatus status) {
    }

    public record RolesUpdateRequest(
            @NotEmpty(message = "At least one role is required")
            List<@NotNull(message = "Role cannot be null") RoleName> roles) {
    }

    // ---- Inventory ----------------------------------------------------------

    public record InventoryRowResponse(
            Long productId,
            String productName,
            String sku,
            String status,
            int availableStock,
            int reservedStock,
            int soldStock,
            int lowStockThreshold,
            boolean lowStock,
            boolean outOfStock,
            Instant updatedAt) {
    }

    public record StockAdjustmentRequest(
            @NotNull(message = "Quantity delta is required")
            @Min(value = -1000000, message = "Adjustment is too large")
            @Max(value = 1000000, message = "Adjustment is too large")
            Integer quantityDelta,

            @Min(value = 0, message = "Low-stock threshold cannot be negative")
            Integer lowStockThreshold,

            @NotBlank(message = "Reason is required")
            @Size(max = 255, message = "Reason must be at most 255 characters")
            String reason) {
    }

    public record InventoryTransactionResponse(
            Long id,
            Long productId,
            String productName,
            String type,
            int quantity,
            int availableAfter,
            int reservedAfter,
            int soldAfter,
            String reason,
            String reference,
            Long orderId,
            Instant createdAt) {
    }

    // ---- Coupons ------------------------------------------------------------

    public record CouponRequest(
            @NotBlank(message = "Coupon code is required")
            @Pattern(regexp = "^[A-Za-z0-9_-]{3,30}$", message = "Coupon code must be 3-30 letters, digits, hyphens or underscores")
            String code,

            @Size(max = 500, message = "Description must be at most 500 characters")
            String description,

            @NotNull(message = "Discount type is required")
            DiscountType discountType,

            @NotNull(message = "Discount value is required")
            @DecimalMin(value = "0.01", message = "Discount value must be greater than zero")
            BigDecimal discountValue,

            @DecimalMin(value = "0.0", message = "Minimum order amount cannot be negative")
            BigDecimal minOrderAmount,

            @DecimalMin(value = "0.0", message = "Maximum discount cannot be negative")
            BigDecimal maxDiscountAmount,

            @NotNull(message = "Start date is required")
            Instant startDate,

            @NotNull(message = "End date is required")
            Instant endDate,

            @Min(value = 1, message = "Usage limit must be at least 1")
            Integer usageLimit,

            @Min(value = 1, message = "Per-customer limit must be at least 1")
            @Max(value = 100, message = "Per-customer limit is too large")
            Integer perCustomerLimit,

            Boolean firstOrderOnly,

            Boolean active,

            List<Long> productIds,

            List<Long> categoryIds) {
    }

    public record CouponResponse(
            Long id,
            String code,
            String description,
            String discountType,
            BigDecimal discountValue,
            BigDecimal minOrderAmount,
            BigDecimal maxDiscountAmount,
            Instant startDate,
            Instant endDate,
            Integer usageLimit,
            int perCustomerLimit,
            boolean firstOrderOnly,
            boolean active,
            long usageCount,
            List<Long> productIds,
            List<Long> categoryIds,
            boolean currentlyValid,
            Instant createdAt) {
    }

    public record UpdateCouponStatusRequest(
            @NotNull(message = "Active flag is required")
            Boolean active) {
    }

    // ---- Banners ------------------------------------------------------------

    public record BannerRequest(
            @NotBlank(message = "Title is required")
            @Size(max = 150, message = "Title must be at most 150 characters")
            String title,

            @Size(max = 500, message = "Subtitle must be at most 500 characters")
            String subtitle,

            @Size(max = 1000, message = "Image URL is too long")
            String imageUrl,

            @Size(max = 500, message = "Link URL is too long")
            String linkUrl,

            @Size(max = 60, message = "CTA label must be at most 60 characters")
            String ctaLabel,

            @NotNull(message = "Position is required")
            BannerPosition position,

            Integer sortOrder,

            Boolean active,

            Instant startDate,

            Instant endDate) {
    }

    public record BannerResponse(
            Long id,
            String title,
            String subtitle,
            String imageUrl,
            String linkUrl,
            String ctaLabel,
            String position,
            int sortOrder,
            boolean active,
            Instant startDate,
            Instant endDate,
            Instant createdAt) {
    }

    // ---- Shipping & settings ------------------------------------------------

    public record ShippingMethodRequest(
            @NotBlank(message = "Name is required")
            @Size(max = 80, message = "Name must be at most 80 characters")
            String name,

            @NotBlank(message = "Code is required")
            @Pattern(regexp = "^[A-Za-z0-9_]{2,40}$", message = "Code must be 2-40 letters, digits or underscores")
            String code,

            @Size(max = 255, message = "Description must be at most 255 characters")
            String description,

            @NotNull(message = "Base charge is required")
            @DecimalMin(value = "0.0", message = "Base charge cannot be negative")
            BigDecimal baseCharge,

            @DecimalMin(value = "0.0", message = "Free shipping threshold cannot be negative")
            BigDecimal freeShippingThreshold,

            @NotNull(message = "Minimum delivery days is required")
            @Min(value = 0, message = "Minimum delivery days cannot be negative")
            Integer estimatedDaysMin,

            @NotNull(message = "Maximum delivery days is required")
            @Min(value = 0, message = "Maximum delivery days cannot be negative")
            Integer estimatedDaysMax,

            Boolean active,

            Integer sortOrder) {
    }

    public record ShippingMethodResponse(
            Long id,
            String name,
            String code,
            String description,
            BigDecimal baseCharge,
            BigDecimal freeShippingThreshold,
            int estimatedDaysMin,
            int estimatedDaysMax,
            boolean active,
            int sortOrder,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record SettingResponse(String key, String value, String description) {
    }

    public record UpdateSettingsRequest(
            @NotNull(message = "Settings map is required")
            Map<@NotBlank String, String> settings) {
    }

    // ---- Shipments & delivery ----------------------------------------------

    public record ShipmentAdminResponse(
            Long id,
            String shipmentNumber,
            Long orderId,
            String orderNumber,
            String orderStatus,
            String customerName,
            String customerEmail,
            String shipCity,
            String shipState,
            String shipPostalCode,
            String carrier,
            String trackingNumber,
            String status,
            Long deliveryPartnerId,
            String deliveryPartnerName,
            String deliveryPartnerPhone,
            LocalDate estimatedDeliveryDate,
            Instant shippedAt,
            Instant deliveredAt,
            String deliveryNotes,
            Instant createdAt) {
    }

    public record OrderStatusUpdateRequest(
            @NotNull(message = "Status is required")
            OrderStatus status,

            @Size(max = 500, message = "Note must be at most 500 characters")
            String note) {
    }

    public record ShipOrderRequest(
            @Size(max = 80, message = "Carrier must be at most 80 characters")
            String carrier,

            @Size(max = 80, message = "Tracking number must be at most 80 characters")
            String trackingNumber,

            Long deliveryPartnerId) {
    }

    public record AssignShipmentRequest(
            @NotNull(message = "Delivery partner is required")
            Long deliveryPartnerId) {
    }

    public record UpdateShipmentStatusRequest(
            @NotNull(message = "Status is required")
            ShipmentStatus status,

            @Size(max = 120, message = "Location must be at most 120 characters")
            String location,

            @Size(max = 500, message = "Remarks must be at most 500 characters")
            String remarks) {
    }

    public record DeliveryPartnerResponse(Long id, String fullName, String email, String phone, String status) {
    }

    // ---- Returns & refunds --------------------------------------------------

    public record UpdateReturnStatusRequest(
            @NotNull(message = "Status is required")
            ReturnStatus status,

            @Size(max = 1000, message = "Admin notes must be at most 1000 characters")
            String adminNotes,

            @DecimalMin(value = "0.01", message = "Refund amount must be greater than zero")
            BigDecimal refundAmount) {
    }

    public record UpdateRefundStatusRequest(
            @NotNull(message = "Status is required")
            RefundStatus status,

            @Size(max = 500, message = "Notes must be at most 500 characters")
            String notes) {
    }

    // ---- Audit logs ---------------------------------------------------------

    public record AuditLogResponse(
            Long id,
            Long userId,
            String action,
            String entityType,
            String entityId,
            String details,
            String ipAddress,
            Instant createdAt) {
    }

    public record OrderFilterMeta(
            List<String> statuses,
            List<String> paymentStatuses,
            List<String> paymentMethods) {
    }

    public record CustomerStats(long totalCustomers, long activeCustomers, long blockedCustomers, long newThisMonth) {
    }

    public record OrderCounts(long total, long pending, long confirmed, long processing, long packed, long shipped,
                              long outForDelivery, long delivered, long cancelled, long returnRequested,
                              long returned, long refunded) {
    }

    public record RevenueSnapshot(BigDecimal totalRevenue, BigDecimal totalRefunds, BigDecimal netRevenue,
                                  BigDecimal todayRevenue, BigDecimal monthRevenue) {
    }

    public record PaymentStatusFilter(PaymentStatus status) {
    }

    public record LocalDateRange(LocalDate from, LocalDate to) {
    }
}
