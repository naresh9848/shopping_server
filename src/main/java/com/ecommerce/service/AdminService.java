package com.ecommerce.service;

import com.ecommerce.dto.address.AddressDtos.AddressResponse;
import com.ecommerce.dto.admin.AdminDtos.AdminCustomerResponse;
import com.ecommerce.dto.admin.AdminDtos.AuditLogResponse;
import com.ecommerce.dto.admin.AdminDtos.CustomerDetailResponse;
import com.ecommerce.dto.admin.AdminDtos.DailySalesPoint;
import com.ecommerce.dto.admin.AdminDtos.DashboardStatsResponse;
import com.ecommerce.dto.admin.AdminDtos.InventoryRowResponse;
import com.ecommerce.dto.admin.AdminDtos.MonthlyRevenuePoint;
import com.ecommerce.dto.admin.AdminDtos.RolesUpdateRequest;
import com.ecommerce.dto.admin.AdminDtos.SalesReportResponse;
import com.ecommerce.dto.admin.AdminDtos.SalesReportRow;
import com.ecommerce.dto.admin.AdminDtos.TopProduct;
import com.ecommerce.dto.order.OrderDtos.OrderSummaryResponse;
import com.ecommerce.entity.Inventory;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.ReturnRequest;
import com.ecommerce.entity.User;
import com.ecommerce.enums.OrderStatus;
import com.ecommerce.enums.RoleName;
import com.ecommerce.enums.UserStatus;
import com.ecommerce.exception.ApiException;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.mapper.UserMapper;
import com.ecommerce.repository.AddressRepository;
import com.ecommerce.repository.AuditLogRepository;
import com.ecommerce.repository.InventoryRepository;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.RefundRepository;
import com.ecommerce.repository.ReturnRequestRepository;
import com.ecommerce.repository.RefreshTokenRepository;
import com.ecommerce.repository.RoleRepository;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.util.Money;
import com.ecommerce.util.PageResponse;
import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class AdminService {

    @Inject
    OrderRepository orderRepository;

    @Inject
    RefundRepository refundRepository;

    @Inject
    UserRepository userRepository;

    @Inject
    InventoryRepository inventoryRepository;

    @Inject
    ProductRepository productRepository;

    @Inject
    AddressRepository addressRepository;

    @Inject
    RefreshTokenRepository refreshTokenRepository;

    @Inject
    RoleRepository roleRepository;

    @Inject
    ReturnRequestRepository returnRequestRepository;

    @Inject
    AuditLogRepository auditLogRepository;

    @Inject
    OrderMapper orderMapper;

    @Inject
    NotificationService notificationService;

    @Inject
    AuditService auditService;

    // ---- Dashboard -----------------------------------------------------------

    @Transactional
    public DashboardStatsResponse dashboard() {
        Instant now = Instant.now();
        Instant todayStart = LocalDate.now(ZoneOffset.UTC).atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant monthStart = YearMonth.now(ZoneOffset.UTC).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant thirtyDaysAgo = now.minus(Duration.ofDays(30));
        Instant fourteenDaysAgo = LocalDate.now(ZoneOffset.UTC).minusDays(13).atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant yearAgo = YearMonth.now(ZoneOffset.UTC).minusMonths(11).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);

        BigDecimal totalRevenue = Money.scale(orderRepository.sumPaidRevenue(Instant.EPOCH, now.plusSeconds(60)));
        BigDecimal totalRefunds = Money.scale(refundRepository.sumCompleted());
        BigDecimal todayRevenue = Money.scale(orderRepository.sumPaidRevenue(todayStart, todayStart.plus(Duration.ofDays(1))));
        BigDecimal monthRevenue = Money.scale(orderRepository.sumPaidRevenue(monthStart, monthStart.plus(Duration.ofDays(32))));

        List<DailySalesPoint> dailySales = new ArrayList<>();
        Map<LocalDate, Object[]> dailyMap = new HashMap<>();
        for (Object[] row : orderRepository.dailySales(fourteenDaysAgo, now.plusSeconds(60))) {
            LocalDate day = row[0] instanceof Date sqlDate ? sqlDate.toLocalDate()
                    : row[0] instanceof LocalDate ld ? ld : LocalDate.parse(row[0].toString());
            dailyMap.put(day, row);
        }
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        for (int i = 13; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            Object[] row = dailyMap.get(day);
            long orders = row == null ? 0L : ((Number) row[1]).longValue();
            BigDecimal revenue = row == null ? Money.ZERO : Money.scale((BigDecimal) row[2]);
            dailySales.add(new DailySalesPoint(day, orders, revenue));
        }

        List<MonthlyRevenuePoint> monthly = new ArrayList<>();
        Map<String, Object[]> monthlyMap = new HashMap<>();
        for (Object[] row : orderRepository.monthlySales(yearAgo, now.plusSeconds(60))) {
            monthlyMap.put(row[0].toString(), row);
        }
        YearMonth currentMonth = YearMonth.now(ZoneOffset.UTC);
        for (int i = 11; i >= 0; i--) {
            String key = currentMonth.minusMonths(i).format(DateTimeFormatter.ofPattern("yyyy-MM"));
            Object[] row = monthlyMap.get(key);
            long orders = row == null ? 0L : ((Number) row[1]).longValue();
            BigDecimal revenue = row == null ? Money.ZERO : Money.scale((BigDecimal) row[2]);
            monthly.add(new MonthlyRevenuePoint(key, orders, revenue));
        }

        Map<String, Long> ordersByStatus = new LinkedHashMap<>();
        for (OrderStatus status : OrderStatus.values()) {
            ordersByStatus.put(status.name(), orderRepository.countByStatus(status));
        }

        List<OrderSummaryResponse> recentOrders = orderRepository.findRecent(8).stream()
                .map(o -> orderMapper.toSummary(o, returnRequestRepository.findOpenByOrderId(o.id).isPresent()))
                .toList();

        return new DashboardStatsResponse(
                totalRevenue,
                totalRefunds,
                Money.subtract(totalRevenue, totalRefunds),
                todayRevenue,
                monthRevenue,
                orderRepository.countAll(),
                userRepository.countCustomers(),
                productRepository.countAll(),
                orderRepository.countByStatus(OrderStatus.PENDING),
                orderRepository.countByStatus(OrderStatus.DELIVERED),
                orderRepository.countByStatus(OrderStatus.CANCELLED),
                inventoryRepository.countLowStock(),
                inventoryRepository.totalAvailableUnits(),
                dailySales,
                monthly,
                topProducts(thirtyDaysAgo, now.plusSeconds(60), 5),
                recentOrders,
                ordersByStatus,
                now);
    }

    @Transactional
    public SalesReportResponse salesReport(Instant from, Instant to, String groupBy) {
        if (from == null || to == null) {
            to = Instant.now();
            from = to.minus(Duration.ofDays(30));
        }
        if (!to.isAfter(from)) {
            throw ApiException.badRequest("INVALID_DATE_RANGE", "The end date must be after the start date");
        }
        if (Duration.between(from, to).toDays() > 731) {
            throw ApiException.badRequest("DATE_RANGE_TOO_LARGE", "Reports can cover at most two years at a time");
        }
        String group = groupBy == null || groupBy.isBlank() ? "day" : groupBy.trim().toLowerCase();
        if (!group.equals("day") && !group.equals("month")) {
            throw ApiException.badRequest("INVALID_GROUP_BY", "groupBy must be either 'day' or 'month'");
        }
        List<SalesReportRow> rows = new ArrayList<>();
        if (group.equals("day")) {
            for (Object[] row : orderRepository.dailySales(from, to)) {
                String period = row[0] instanceof Date sqlDate ? sqlDate.toLocalDate().toString() : row[0].toString();
                rows.add(new SalesReportRow(period, ((Number) row[1]).longValue(), Money.scale((BigDecimal) row[2])));
            }
        } else {
            for (Object[] row : orderRepository.monthlySales(from, to)) {
                rows.add(new SalesReportRow(row[0].toString(), ((Number) row[1]).longValue(), Money.scale((BigDecimal) row[2])));
            }
        }
        BigDecimal gross = Money.scale(orderRepository.sumPaidRevenue(from, to));
        BigDecimal refunds = Money.scale(refundRepository.sumCompletedBetween(from, to));
        long orders = rows.stream().mapToLong(SalesReportRow::orders).sum();
        BigDecimal aov = orders == 0 ? Money.ZERO : gross.divide(BigDecimal.valueOf(orders), 2, RoundingMode.HALF_UP);
        return new SalesReportResponse(from, to, group, gross, refunds, Money.subtract(gross, refunds), orders, aov,
                rows, topProducts(from, to, 10));
    }

    private List<TopProduct> topProducts(Instant from, Instant to, int limit) {
        List<TopProduct> products = new ArrayList<>();
        for (Object[] row : orderRepository.topSellingProducts(from, to, limit)) {
            Long productId = row[0] == null ? null : ((Number) row[0]).longValue();
            products.add(new TopProduct(productId, row[1].toString(), ((Number) row[2]).longValue(), Money.scale((BigDecimal) row[3])));
        }
        return products;
    }

    // ---- Customers -----------------------------------------------------------

    @Transactional
    public PageResponse<AdminCustomerResponse> customers(String q, RoleName role, UserStatus status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        var query = userRepository.search(q, role, status);
        long total = query.count();
        List<AdminCustomerResponse> content = query.page(Page.of(safePage, safeSize)).list().stream()
                .map(this::toCustomer).toList();
        return PageResponse.of(content, safePage, safeSize, total);
    }

    @Transactional
    public CustomerDetailResponse customerDetail(Long userId) {
        User user = requireUser(userId);
        AdminCustomerResponse customer = toCustomer(user);
        List<AddressResponse> addresses = addressRepository.findByUser(userId).stream()
                .map(UserMapper::toAddressResponse).toList();
        List<OrderSummaryResponse> orders = orderRepository.findByUserRecent(userId, 10).stream()
                .map(o -> orderMapper.toSummary(o, returnRequestRepository.findOpenByOrderId(o.id).isPresent()))
                .toList();
        return new CustomerDetailResponse(customer, addresses, orders);
    }

    @Transactional
    public AdminCustomerResponse updateCustomerStatus(Long userId, UserStatus status, Long adminId) {
        if (adminId != null && adminId.equals(userId)) {
            throw ApiException.badRequest("CANNOT_CHANGE_OWN_STATUS", "You cannot change the status of your own account");
        }
        User user = requireUser(userId);
        UserStatus previous = user.status;
        user.status = status;
        if (status != UserStatus.ACTIVE) {
            user.tokenVersion = user.tokenVersion + 1;
            refreshTokenRepository.revokeAllForUser(user.id, Instant.now());
            if (status == UserStatus.BLOCKED) {
                notificationService.notify(user, com.ecommerce.enums.NotificationType.ACCOUNT, "Account blocked",
                        "Your account has been blocked. Please contact customer support for assistance.", null);
            }
        }
        auditService.log(adminId, "CUSTOMER_STATUS_UPDATED", "User", String.valueOf(user.id),
                "User " + user.email + " status changed from " + previous + " to " + status);
        return toCustomer(user);
    }

    @Transactional
    public AdminCustomerResponse updateCustomerRoles(Long userId, RolesUpdateRequest request, Long adminId) {
        User user = requireUser(userId);
        java.util.LinkedHashSet<RoleName> wanted = new java.util.LinkedHashSet<>(request.roles());
        List<Role> newRoles = new ArrayList<>();
        for (RoleName roleName : wanted) {
            Role role = roleRepository.findByName(roleName)
                    .orElseThrow(() -> ApiException.badRequest("INVALID_ROLE", "Unknown role: " + roleName));
            newRoles.add(role);
        }
        List<String> previous = user.roles.stream().map(r -> r.name.name()).sorted().toList();
        user.roles.clear();
        user.roles.addAll(newRoles);
        user.tokenVersion = user.tokenVersion + 1;
        refreshTokenRepository.revokeAllForUser(user.id, Instant.now());
        auditService.log(adminId, "CUSTOMER_ROLES_UPDATED", "User", String.valueOf(user.id),
                "Roles for " + user.email + " changed from " + previous + " to " + wanted);
        return toCustomer(user);
    }

    // ---- Inventory overview --------------------------------------------------

    @Transactional
    public PageResponse<InventoryRowResponse> inventory(String q, boolean lowStockOnly, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        var query = inventoryRepository.search(q, lowStockOnly);
        long total = query.count();
        List<InventoryRowResponse> content = query.page(Page.of(safePage, safeSize)).list().stream()
                .map(this::toInventoryRow).toList();
        return PageResponse.of(content, safePage, safeSize, total);
    }

    private InventoryRowResponse toInventoryRow(Inventory inv) {
        var product = inv.product;
        boolean low = inv.availableStock <= inv.lowStockThreshold;
        return new InventoryRowResponse(
                product.id,
                product.name,
                product.sku,
                product.status.name(),
                inv.availableStock,
                inv.reservedStock,
                inv.soldStock,
                inv.lowStockThreshold,
                low,
                inv.availableStock <= 0,
                inv.updatedAt);
    }

    // ---- Audit logs ----------------------------------------------------------

    @Transactional
    public PageResponse<AuditLogResponse> auditLogs(String action, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        var query = auditLogRepository.recent(action);
        long total = query.count();
        List<AuditLogResponse> content = query.page(Page.of(safePage, safeSize)).list().stream()
                .map(a -> new AuditLogResponse(a.id, a.userId, a.action, a.entityType, a.entityId, a.details, a.ipAddress, a.createdAt))
                .toList();
        return PageResponse.of(content, safePage, safeSize, total);
    }

    // ---- Helpers -------------------------------------------------------------

    private User requireUser(Long userId) {
        return userRepository.findActiveById(userId)
                .orElseThrow(() -> ApiException.notFound("CUSTOMER_NOT_FOUND", "Customer not found"));
    }

    private AdminCustomerResponse toCustomer(User user) {
        List<String> roles = user.roles.stream().map(r -> r.name.name()).sorted().toList();
        BigDecimal totalSpent = Money.scale(orderRepository.sumPaidByUser(user.id));
        return new AdminCustomerResponse(
                user.id,
                user.fullName,
                user.email,
                user.phone,
                user.status.name(),
                roles,
                user.emailVerified,
                orderRepository.countByUser(user.id),
                totalSpent,
                user.createdAt,
                user.lastLoginAt);
    }
}
