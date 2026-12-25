package com.ecommerce.web;

import com.ecommerce.dto.admin.AdminDtos.AdminCustomerResponse;
import com.ecommerce.dto.analytics.AnalyticsDtos.AnalyticsOverviewResponse;
import com.ecommerce.dto.admin.AdminDtos.AssignShipmentRequest;
import com.ecommerce.dto.admin.AdminDtos.AuditLogResponse;
import com.ecommerce.dto.admin.AdminDtos.BannerRequest;
import com.ecommerce.dto.admin.AdminDtos.BannerResponse;
import com.ecommerce.dto.admin.AdminDtos.CouponRequest;
import com.ecommerce.dto.admin.AdminDtos.CouponResponse;
import com.ecommerce.dto.admin.AdminDtos.CustomerDetailResponse;
import com.ecommerce.dto.admin.AdminDtos.DashboardStatsResponse;
import com.ecommerce.dto.admin.AdminDtos.DeliveryPartnerResponse;
import com.ecommerce.dto.admin.AdminDtos.InventoryRowResponse;
import com.ecommerce.dto.admin.AdminDtos.InventoryTransactionResponse;
import com.ecommerce.dto.admin.AdminDtos.OrderStatusUpdateRequest;
import com.ecommerce.dto.admin.AdminDtos.RolesUpdateRequest;
import com.ecommerce.dto.admin.AdminDtos.SalesReportResponse;
import com.ecommerce.dto.admin.AdminDtos.SettingResponse;
import com.ecommerce.dto.admin.AdminDtos.ShipOrderRequest;
import com.ecommerce.dto.admin.AdminDtos.ShipmentAdminResponse;
import com.ecommerce.dto.admin.AdminDtos.ShippingMethodRequest;
import com.ecommerce.dto.admin.AdminDtos.ShippingMethodResponse;
import com.ecommerce.dto.admin.AdminDtos.StockAdjustmentRequest;
import com.ecommerce.dto.admin.AdminDtos.UpdateCouponStatusRequest;
import com.ecommerce.dto.admin.AdminDtos.UpdateRefundStatusRequest;
import com.ecommerce.dto.admin.AdminDtos.UpdateReturnStatusRequest;
import com.ecommerce.dto.admin.AdminDtos.UpdateSettingsRequest;
import com.ecommerce.dto.admin.AdminDtos.UpdateShipmentStatusRequest;
import com.ecommerce.dto.admin.AdminDtos.UpdateUserStatusRequest;
import com.ecommerce.dto.catalog.CatalogDtos.AddProductImageRequest;
import com.ecommerce.dto.catalog.CatalogDtos.BrandRequest;
import com.ecommerce.dto.catalog.CatalogDtos.BrandResponse;
import com.ecommerce.dto.catalog.CatalogDtos.CategoryRequest;
import com.ecommerce.dto.catalog.CatalogDtos.CategoryResponse;
import com.ecommerce.dto.catalog.CatalogDtos.ProductDetailResponse;
import com.ecommerce.dto.catalog.CatalogDtos.ProductSummaryResponse;
import com.ecommerce.dto.order.OrderDtos.OrderDetailResponse;
import com.ecommerce.dto.order.OrderDtos.OrderSummaryResponse;
import com.ecommerce.dto.order.OrderDtos.RefundResponse;
import com.ecommerce.dto.order.OrderDtos.ReturnResponse;
import com.ecommerce.dto.review.ReviewDtos.ReviewResponse;
import com.ecommerce.entity.Refund;
import com.ecommerce.enums.OrderStatus;
import com.ecommerce.enums.PaymentStatus;
import com.ecommerce.enums.ProductStatus;
import com.ecommerce.enums.RefundStatus;
import com.ecommerce.enums.ReturnStatus;
import com.ecommerce.enums.ReviewStatus;
import com.ecommerce.enums.RoleName;
import com.ecommerce.enums.ShipmentStatus;
import com.ecommerce.enums.UserStatus;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.security.CurrentUser;
import com.ecommerce.security.SecurityRoles;
import com.ecommerce.service.AdminService;
import com.ecommerce.service.AnalyticsService;
import com.ecommerce.service.BannerService;
import com.ecommerce.service.BrandService;
import com.ecommerce.service.CategoryService;
import com.ecommerce.service.CouponService;
import com.ecommerce.service.OrderService;
import com.ecommerce.service.ProductService;
import com.ecommerce.service.RefundService;
import com.ecommerce.service.ReturnService;
import com.ecommerce.service.ReviewService;
import com.ecommerce.service.SettingsService;
import com.ecommerce.service.ShippingService;
import com.ecommerce.util.CsvUtils;
import com.ecommerce.util.PageResponse;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

@Path("/api/v1/admin")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({SecurityRoles.ADMIN, SecurityRoles.MANAGER})
public class AdminResource {

    @Inject
    AdminService adminService;

    @Inject
    AnalyticsService analyticsService;

    @Inject
    ProductService productService;

    @Inject
    CategoryService categoryService;

    @Inject
    BrandService brandService;

    @Inject
    CouponService couponService;

    @Inject
    BannerService bannerService;

    @Inject
    ShippingService shippingService;

    @Inject
    SettingsService settingsService;

    @Inject
    OrderService orderService;

    @Inject
    ReturnService returnService;

    @Inject
    RefundService refundService;

    @Inject
    ReviewService reviewService;

    @Inject
    OrderMapper orderMapper;

    @Inject
    CurrentUser currentUser;

    public record ReviewModerationRequest(@NotNull(message = "Status is required") ReviewStatus status) {
    }

    // ---- Dashboard & reports -------------------------------------------------

    @GET
    @Path("/dashboard")
    public DashboardStatsResponse dashboard() {
        return adminService.dashboard();
    }

    @GET
    @Path("/analytics")
    public AnalyticsOverviewResponse analytics(@QueryParam("days") @DefaultValue("30") int days) {
        return analyticsService.overview(days);
    }

    @GET
    @Path("/reports/sales")
    public SalesReportResponse salesReport(@QueryParam("from") String from, @QueryParam("to") String to,
                                           @QueryParam("groupBy") @DefaultValue("day") String groupBy) {
        return adminService.salesReport(parseInstant(from, false), parseInstant(to, true), groupBy);
    }

    @GET
    @Path("/reports/sales/export")
    @Produces("text/csv")
    public Response exportSalesReport(@QueryParam("from") String from, @QueryParam("to") String to,
                                      @QueryParam("groupBy") @DefaultValue("day") String groupBy) {
        SalesReportResponse report = adminService.salesReport(parseInstant(from, false), parseInstant(to, true), groupBy);
        List<List<Object>> rows = new ArrayList<>();
        for (var row : report.rows()) {
            rows.add(List.of(row.period(), row.orders(), row.revenue()));
        }
        String csv = CsvUtils.toCsv(List.of("period", "orders", "revenue"), rows);
        return Response.ok(csv)
                .type("text/csv")
                .header("Content-Disposition", "attachment; filename=\"sales-report.csv\"")
                .build();
    }

    // ---- Customers -----------------------------------------------------------

    @GET
    @Path("/customers")
    public PageResponse<AdminCustomerResponse> customers(@QueryParam("q") String q,
                                                         @QueryParam("role") RoleName role,
                                                         @QueryParam("status") UserStatus status,
                                                         @QueryParam("page") @DefaultValue("0") int page,
                                                         @QueryParam("size") @DefaultValue("20") int size) {
        return adminService.customers(q, role, status, page, size);
    }

    @GET
    @Path("/customers/{id}")
    public CustomerDetailResponse customerDetail(@PathParam("id") Long id) {
        return adminService.customerDetail(id);
    }

    @PUT
    @Path("/customers/{id}/status")
    @RolesAllowed(SecurityRoles.ADMIN)
    public AdminCustomerResponse updateCustomerStatus(@PathParam("id") Long id, @Valid UpdateUserStatusRequest request) {
        return adminService.updateCustomerStatus(id, request.status(), currentUser.requireUser().id);
    }

    @PUT
    @Path("/customers/{id}/roles")
    @RolesAllowed(SecurityRoles.ADMIN)
    public AdminCustomerResponse updateCustomerRoles(@PathParam("id") Long id, @Valid RolesUpdateRequest request) {
        return adminService.updateCustomerRoles(id, request, currentUser.requireUser().id);
    }

    // ---- Catalog: products ---------------------------------------------------

    @GET
    @Path("/products")
    public PageResponse<ProductSummaryResponse> products(@QueryParam("q") String q,
                                                         @QueryParam("categoryId") Long categoryId,
                                                         @QueryParam("brandId") Long brandId,
                                                         @QueryParam("status") ProductStatus status,
                                                         @QueryParam("lowStockOnly") @DefaultValue("false") boolean lowStockOnly,
                                                         @QueryParam("sort") String sort,
                                                         @QueryParam("page") @DefaultValue("0") int page,
                                                         @QueryParam("size") @DefaultValue("20") int size) {
        return productService.adminSearch(q, categoryId, brandId, status, lowStockOnly, page, size, sort);
    }

    @GET
    @Path("/products/{id}")
    public ProductDetailResponse productDetail(@PathParam("id") Long id) {
        return productService.adminDetail(id);
    }

    @POST
    @Path("/products")
    public Response createProduct(@Valid com.ecommerce.dto.catalog.CatalogDtos.ProductRequest request) {
        ProductDetailResponse response = productService.create(request);
        return Response.status(Response.Status.CREATED).entity(response).build();
    }

    @PUT
    @Path("/products/{id}")
    public ProductDetailResponse updateProduct(@PathParam("id") Long id,
                                               @Valid com.ecommerce.dto.catalog.CatalogDtos.ProductRequest request) {
        return productService.update(id, request);
    }

    @DELETE
    @Path("/products/{id}")
    public Response deleteProduct(@PathParam("id") Long id) {
        productService.delete(id);
        return Response.noContent().build();
    }

    @POST
    @Path("/products/{id}/images")
    public ProductDetailResponse addProductImage(@PathParam("id") Long id, @Valid AddProductImageRequest request) {
        return productService.addImage(id, request);
    }

    @DELETE
    @Path("/products/{id}/images/{imageId}")
    public ProductDetailResponse removeProductImage(@PathParam("id") Long id, @PathParam("imageId") Long imageId) {
        return productService.removeImage(id, imageId);
    }

    // ---- Catalog: categories & brands ---------------------------------------

    @GET
    @Path("/categories")
    public List<CategoryResponse> categories() {
        return categoryService.tree(true);
    }

    @POST
    @Path("/categories")
    public Response createCategory(@Valid CategoryRequest request) {
        return Response.status(Response.Status.CREATED).entity(categoryService.create(request)).build();
    }

    @PUT
    @Path("/categories/{id}")
    public CategoryResponse updateCategory(@PathParam("id") Long id, @Valid CategoryRequest request) {
        return categoryService.update(id, request);
    }

    @DELETE
    @Path("/categories/{id}")
    public Response deleteCategory(@PathParam("id") Long id) {
        categoryService.delete(id);
        return Response.noContent().build();
    }

    @GET
    @Path("/brands")
    public List<BrandResponse> brands() {
        return brandService.list(true);
    }

    @POST
    @Path("/brands")
    public Response createBrand(@Valid BrandRequest request) {
        return Response.status(Response.Status.CREATED).entity(brandService.create(request)).build();
    }

    @PUT
    @Path("/brands/{id}")
    public BrandResponse updateBrand(@PathParam("id") Long id, @Valid BrandRequest request) {
        return brandService.update(id, request);
    }

    @DELETE
    @Path("/brands/{id}")
    public Response deleteBrand(@PathParam("id") Long id) {
        brandService.delete(id);
        return Response.noContent().build();
    }

    // ---- Inventory -----------------------------------------------------------

    @GET
    @Path("/inventory")
    public PageResponse<InventoryRowResponse> inventory(@QueryParam("q") String q,
                                                        @QueryParam("lowStockOnly") @DefaultValue("false") boolean lowStockOnly,
                                                        @QueryParam("page") @DefaultValue("0") int page,
                                                        @QueryParam("size") @DefaultValue("20") int size) {
        return adminService.inventory(q, lowStockOnly, page, size);
    }

    @PUT
    @Path("/inventory/{productId}/adjust")
    public InventoryTransactionResponse adjustStock(@PathParam("productId") Long productId,
                                                    @Valid StockAdjustmentRequest request) {
        return productService.adjustStock(productId, request, currentUser.requireUser().id);
    }

    @GET
    @Path("/inventory/{productId}/transactions")
    public PageResponse<InventoryTransactionResponse> inventoryTransactions(@PathParam("productId") Long productId,
                                                                            @QueryParam("page") @DefaultValue("0") int page,
                                                                            @QueryParam("size") @DefaultValue("20") int size) {
        return productService.inventoryTransactions(productId, page, size);
    }

    // ---- Coupons -------------------------------------------------------------

    @GET
    @Path("/coupons")
    public PageResponse<CouponResponse> coupons(@QueryParam("q") String q,
                                                @QueryParam("active") Boolean active,
                                                @QueryParam("page") @DefaultValue("0") int page,
                                                @QueryParam("size") @DefaultValue("20") int size) {
        return couponService.adminList(q, active, page, size);
    }

    @GET
    @Path("/coupons/{id}")
    public CouponResponse coupon(@PathParam("id") Long id) {
        return couponService.adminGet(id);
    }

    @POST
    @Path("/coupons")
    public Response createCoupon(@Valid CouponRequest request) {
        return Response.status(Response.Status.CREATED)
                .entity(couponService.create(request, currentUser.requireUser().id)).build();
    }

    @PUT
    @Path("/coupons/{id}")
    public CouponResponse updateCoupon(@PathParam("id") Long id, @Valid CouponRequest request) {
        return couponService.update(id, request);
    }

    @PUT
    @Path("/coupons/{id}/status")
    public CouponResponse updateCouponStatus(@PathParam("id") Long id, @Valid UpdateCouponStatusRequest request) {
        return couponService.setActive(id, request.active());
    }

    @DELETE
    @Path("/coupons/{id}")
    public Response deleteCoupon(@PathParam("id") Long id) {
        couponService.delete(id);
        return Response.noContent().build();
    }

    // ---- Banners -------------------------------------------------------------

    @GET
    @Path("/banners")
    public List<BannerResponse> banners() {
        return bannerService.adminList();
    }

    @POST
    @Path("/banners")
    public Response createBanner(@Valid BannerRequest request) {
        return Response.status(Response.Status.CREATED).entity(bannerService.create(request, currentUser.requireUser().id)).build();
    }

    @PUT
    @Path("/banners/{id}")
    public BannerResponse updateBanner(@PathParam("id") Long id, @Valid BannerRequest request) {
        return bannerService.update(id, request, currentUser.requireUser().id);
    }

    @DELETE
    @Path("/banners/{id}")
    public Response deleteBanner(@PathParam("id") Long id) {
        bannerService.delete(id, currentUser.requireUser().id);
        return Response.noContent().build();
    }

    // ---- Shipping methods ----------------------------------------------------

    @GET
    @Path("/shipping-methods")
    public List<ShippingMethodResponse> shippingMethods() {
        return shippingService.adminList();
    }

    @POST
    @Path("/shipping-methods")
    public Response createShippingMethod(@Valid ShippingMethodRequest request) {
        return Response.status(Response.Status.CREATED).entity(shippingService.create(request)).build();
    }

    @PUT
    @Path("/shipping-methods/{id}")
    public ShippingMethodResponse updateShippingMethod(@PathParam("id") Long id, @Valid ShippingMethodRequest request) {
        return shippingService.update(id, request);
    }

    @DELETE
    @Path("/shipping-methods/{id}")
    public Response deleteShippingMethod(@PathParam("id") Long id) {
        shippingService.delete(id);
        return Response.noContent().build();
    }

    // ---- Settings & audit ----------------------------------------------------

    @GET
    @Path("/settings")
    @RolesAllowed(SecurityRoles.ADMIN)
    public List<SettingResponse> settings() {
        return settingsService.adminList();
    }

    @PUT
    @Path("/settings")
    @RolesAllowed(SecurityRoles.ADMIN)
    public List<SettingResponse> updateSettings(@Valid UpdateSettingsRequest request) {
        return settingsService.update(request, currentUser.requireUser().id);
    }

    @GET
    @Path("/audit-logs")
    @RolesAllowed(SecurityRoles.ADMIN)
    public PageResponse<AuditLogResponse> auditLogs(@QueryParam("action") String action,
                                                    @QueryParam("page") @DefaultValue("0") int page,
                                                    @QueryParam("size") @DefaultValue("30") int size) {
        return adminService.auditLogs(action, page, size);
    }

    // ---- Orders & shipments --------------------------------------------------

    @GET
    @Path("/orders")
    public PageResponse<OrderSummaryResponse> orders(@QueryParam("q") String q,
                                                     @QueryParam("status") OrderStatus status,
                                                     @QueryParam("paymentStatus") PaymentStatus paymentStatus,
                                                     @QueryParam("from") String from,
                                                     @QueryParam("to") String to,
                                                     @QueryParam("page") @DefaultValue("0") int page,
                                                     @QueryParam("size") @DefaultValue("20") int size) {
        return orderService.adminSearch(q, status, paymentStatus, parseInstant(from, false), parseInstant(to, true), page, size);
    }

    @GET
    @Path("/orders/{id}")
    public OrderDetailResponse orderDetail(@PathParam("id") Long id) {
        return orderService.adminDetail(id);
    }

    @PUT
    @Path("/orders/{id}/status")
    public OrderDetailResponse updateOrderStatus(@PathParam("id") Long id, @Valid OrderStatusUpdateRequest request) {
        return orderService.adminUpdateStatus(id, request, currentUser.requireUser().id);
    }

    @POST
    @Path("/orders/{id}/ship")
    public OrderDetailResponse shipOrder(@PathParam("id") Long id, @Valid ShipOrderRequest request) {
        return orderService.shipOrder(id, request == null ? new ShipOrderRequest(null, null, null) : request,
                currentUser.requireUser().id);
    }

    @GET
    @Path("/orders/{id}/invoice")
    @Produces("application/pdf")
    public Response orderInvoice(@PathParam("id") Long id) {
        OrderService.InvoiceFile file = orderService.invoiceForAdmin(id);
        return Response.ok(file.content())
                .header("Content-Disposition", "attachment; filename=\"invoice-" + file.orderNumber() + ".pdf\"")
                .type("application/pdf")
                .build();
    }

    @GET
    @Path("/shipments")
    public PageResponse<ShipmentAdminResponse> shipments(@QueryParam("status") ShipmentStatus status,
                                                         @QueryParam("page") @DefaultValue("0") int page,
                                                         @QueryParam("size") @DefaultValue("20") int size) {
        return orderService.adminListShipments(status, page, size);
    }

    @PUT
    @Path("/shipments/{id}/assign")
    public ShipmentAdminResponse assignShipment(@PathParam("id") Long id, @Valid AssignShipmentRequest request) {
        return orderService.assignShipment(id, request, currentUser.requireUser().id);
    }

    @PUT
    @Path("/shipments/order/{orderId}/status")
    public ShipmentAdminResponse updateShipmentStatus(@PathParam("orderId") Long orderId,
                                                      @Valid UpdateShipmentStatusRequest request) {
        return orderService.updateShipmentStatusByOrder(orderId, request, currentUser.requireUser().id, false);
    }

    @GET
    @Path("/delivery-partners")
    public List<DeliveryPartnerResponse> deliveryPartners() {
        return orderService.deliveryPartners();
    }

    // ---- Returns, refunds & reviews -----------------------------------------

    @GET
    @Path("/returns")
    public PageResponse<ReturnResponse> returns(@QueryParam("status") ReturnStatus status,
                                                @QueryParam("q") String q,
                                                @QueryParam("page") @DefaultValue("0") int page,
                                                @QueryParam("size") @DefaultValue("20") int size) {
        return returnService.adminList(status, q, page, size);
    }

    @GET
    @Path("/returns/{id}")
    public ReturnResponse returnDetail(@PathParam("id") Long id) {
        return returnService.adminGet(id);
    }

    @PUT
    @Path("/returns/{id}/status")
    public ReturnResponse updateReturnStatus(@PathParam("id") Long id, @Valid UpdateReturnStatusRequest request) {
        return returnService.adminUpdateStatus(id, request, currentUser.requireUser().id);
    }

    @GET
    @Path("/refunds")
    public PageResponse<RefundResponse> refunds(@QueryParam("status") RefundStatus status,
                                                @QueryParam("page") @DefaultValue("0") int page,
                                                @QueryParam("size") @DefaultValue("20") int size) {
        return refundService.adminList(status, page, size);
    }

    @PUT
    @Path("/refunds/{id}/status")
    public RefundResponse updateRefundStatus(@PathParam("id") Long id, @Valid UpdateRefundStatusRequest request) {
        Refund refund = refundService.adminUpdateStatus(id, request.status(), request.notes(), currentUser.requireUser().id);
        return orderMapper.toRefundResponse(refund);
    }

    @GET
    @Path("/reviews")
    public PageResponse<ReviewResponse> reviews(@QueryParam("q") String q,
                                                @QueryParam("status") ReviewStatus status,
                                                @QueryParam("page") @DefaultValue("0") int page,
                                                @QueryParam("size") @DefaultValue("20") int size) {
        return reviewService.adminList(q, status, page, size);
    }

    @PUT
    @Path("/reviews/{id}/status")
    public ReviewResponse moderateReview(@PathParam("id") Long id, @Valid ReviewModerationRequest request) {
        return reviewService.adminUpdateStatus(id, request.status(), currentUser.requireUser().id);
    }

    @DELETE
    @Path("/reviews/{id}")
    public Response deleteReview(@PathParam("id") Long id) {
        reviewService.adminDelete(id, currentUser.requireUser().id);
        return Response.noContent().build();
    }

    // ---- Helpers -------------------------------------------------------------

    private Instant parseInstant(String value, boolean endOfDay) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        try {
            if (trimmed.length() == 10) {
                LocalDate date = LocalDate.parse(trimmed);
                return endOfDay ? date.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)
                        : date.atStartOfDay().toInstant(ZoneOffset.UTC);
            }
            return Instant.parse(trimmed);
        } catch (DateTimeParseException e) {
            throw com.ecommerce.exception.ApiException.badRequest("INVALID_DATE",
                    "Invalid date '" + value + "'. Use ISO-8601 (yyyy-MM-dd or yyyy-MM-ddTHH:mm:ssZ).");
        }
    }
}
