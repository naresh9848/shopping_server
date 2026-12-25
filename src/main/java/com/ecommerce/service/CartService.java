package com.ecommerce.service;

import com.ecommerce.dto.cart.CartDtos.AddToCartRequest;
import com.ecommerce.dto.cart.CartDtos.CartResponse;
import com.ecommerce.entity.Cart;
import com.ecommerce.entity.CartItem;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductVariant;
import com.ecommerce.entity.ShippingMethod;
import com.ecommerce.entity.User;
import com.ecommerce.enums.ProductStatus;
import com.ecommerce.enums.VariantType;
import com.ecommerce.exception.ApiException;
import com.ecommerce.mapper.CartMapper;
import com.ecommerce.mapper.CartMapper.CartLine;
import com.ecommerce.repository.CartItemRepository;
import com.ecommerce.repository.CartRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.ShippingMethodRepository;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.service.PricingService.PricedLine;
import com.ecommerce.util.Hashing;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@ApplicationScoped
public class CartService {

    private static final Logger LOG = Logger.getLogger(CartService.class);
    private static final Pattern GUEST_TOKEN_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{20,64}$");
    private static final int MAX_QTY = 99;

    @Inject
    CartRepository cartRepository;

    @Inject
    CartItemRepository cartItemRepository;

    @Inject
    ProductRepository productRepository;

    @Inject
    UserRepository userRepository;

    @Inject
    ShippingMethodRepository shippingMethodRepository;

    @Inject
    PricingService pricingService;

    @Inject
    CartMapper cartMapper;

    @Inject
    AnalyticsService analyticsService;

    @Transactional
    public CartResponse getCart(Long userId, String guestToken) {
        if (userId != null) {
            Cart cart = cartRepository.findByUserId(userId).orElse(null);
            return buildResponse(cart);
        }
        String token = validToken(guestToken) ? guestToken : Hashing.secureToken(24);
        Cart cart = cartRepository.findByGuestToken(token).orElse(null);
        return buildResponse(cart, token);
    }

    @Transactional
    public CartResponse addItem(Long userId, String guestToken, AddToCartRequest request) {
        return addItem(userId, guestToken, request, null);
    }

    @Transactional
    public CartResponse addItem(Long userId, String guestToken, AddToCartRequest request, String visitorId) {
        Cart cart = userId != null ? getOrCreateUserCart(userId) : getOrCreateGuestCart(guestToken);
        Product product = productRepository.findByIdNotDeleted(request.productId())
                .orElseThrow(() -> ApiException.notFound("PRODUCT_NOT_FOUND", "Product not found"));
        ensurePurchasable(product);
        int available = product.inventory == null ? 0 : product.inventory.availableStock;
        if (available <= 0) {
            throw ApiException.conflict("OUT_OF_STOCK", "This product is currently out of stock");
        }
        String size = canonicalVariant(product, VariantType.SIZE, request.size());
        String color = canonicalVariant(product, VariantType.COLOR, request.color());
        int quantity = request.quantity();
        if (quantity < 1 || quantity > MAX_QTY) {
            throw ApiException.badRequest("INVALID_QUANTITY", "Quantity must be between 1 and " + MAX_QTY);
        }
        CartItem existing = cartItemRepository.findByCartAndVariant(cart.id, product.id, size, color).orElse(null);
        int desired = (existing == null ? 0 : existing.quantity) + quantity;
        if (desired > available) {
            throw ApiException.conflict("INSUFFICIENT_STOCK", available == 1
                    ? "Only 1 unit is available" : "Only " + available + " units are available");
        }
        if (desired > MAX_QTY) {
            throw ApiException.conflict("QUANTITY_LIMIT", "You can order at most " + MAX_QTY + " units of a product");
        }
        if (existing == null) {
            CartItem item = new CartItem();
            item.cart = cart;
            item.product = product;
            item.size = size;
            item.color = color;
            item.quantity = quantity;
            cartItemRepository.persist(item);
        } else {
            existing.quantity = desired;
        }
        cartItemRepository.flush();
        try {
            analyticsService.recordCartAdd(userId, visitorId, cart.guestToken, product.id, product.name, quantity);
        } catch (RuntimeException e) {
            LOG.warn("Failed to record add-to-cart analytics", e);
        }
        return buildResponse(cart);
    }

    @Transactional
    public CartResponse updateItem(Long userId, String guestToken, Long itemId, int quantity) {
        if (quantity < 1 || quantity > MAX_QTY) {
            throw ApiException.badRequest("INVALID_QUANTITY", "Quantity must be between 1 and " + MAX_QTY);
        }
        Cart cart = findExistingCart(userId, guestToken);
        if (cart == null) {
            throw ApiException.notFound("CART_ITEM_NOT_FOUND", "Cart item not found");
        }
        CartItem item = cartItemRepository.findByIdAndCart(itemId, cart.id)
                .orElseThrow(() -> ApiException.notFound("CART_ITEM_NOT_FOUND", "Cart item not found"));
        Product product = item.product;
        int available = product.inventory == null ? 0 : product.inventory.availableStock;
        if (!isPurchasable(product)) {
            throw ApiException.conflict("PRODUCT_UNAVAILABLE", "This product is no longer available");
        }
        if (quantity > available) {
            throw ApiException.conflict("INSUFFICIENT_STOCK", available == 0
                    ? "This product is out of stock" : "Only " + available + " unit(s) available");
        }
        item.quantity = quantity;
        cartItemRepository.flush();
        return buildResponse(cart);
    }

    @Transactional
    public CartResponse removeItem(Long userId, String guestToken, Long itemId) {
        Cart cart = findExistingCart(userId, guestToken);
        if (cart != null) {
            CartItem item = cartItemRepository.findByIdAndCart(itemId, cart.id).orElse(null);
            if (item != null) {
                cartItemRepository.delete(item);
                cartItemRepository.flush();
            }
        }
        return getCart(userId, guestToken);
    }

    @Transactional
    public CartResponse clearCart(Long userId, String guestToken) {
        if (userId != null) {
            cartRepository.findByUserId(userId).ifPresent(cart -> {
                cartItemRepository.deleteByCartId(cart.id);
            });
        } else if (validToken(guestToken)) {
            cartRepository.findByGuestToken(guestToken).ifPresent(cart -> cartItemRepository.deleteByCartId(cart.id));
        }
        return getCart(userId, guestToken);
    }

    /** Merges the guest cart into the signed-in user's cart (called on login/register and explicitly). */
    @Transactional
    public CartResponse mergeGuestCart(Long userId, String guestToken) {
        if (userId == null || !validToken(guestToken)) {
            return getCart(userId, guestToken);
        }
        Cart guest = cartRepository.findByGuestTokenForUpdate(guestToken).orElse(null);
        if (guest == null) {
            return getCart(userId, null);
        }
        Long guestId = guest.id;
        record GuestLine(Long productId, String size, String color, int quantity) {
        }
        List<GuestLine> lines = cartItemRepository.findByCartId(guestId).stream()
                .map(ci -> new GuestLine(ci.product.id, ci.size, ci.color, ci.quantity))
                .toList();
        // Remove the guest cart first with bulk statements, then clear the persistence context so no
        // stale managed guest entities remain before the user's cart lines are created.
        cartItemRepository.deleteByCartId(guestId);
        cartRepository.delete("id = ?1", guestId);
        cartRepository.getEntityManager().clear();

        Cart userCart = getOrCreateUserCart(userId);
        for (GuestLine line : lines) {
            Product product = productRepository.findByIdNotDeleted(line.productId()).orElse(null);
            if (product == null || !isPurchasable(product)) {
                continue;
            }
            int available = product.inventory == null ? 0 : product.inventory.availableStock;
            if (available <= 0) {
                continue;
            }
            CartItem existing = cartItemRepository.findByCartAndVariant(userCart.id, product.id, line.size(), line.color()).orElse(null);
            if (existing != null) {
                int merged = Math.min(MAX_QTY, existing.quantity + line.quantity());
                existing.quantity = Math.min(merged, Math.max(available, existing.quantity));
            } else {
                CartItem item = new CartItem();
                item.cart = userCart;
                item.product = product;
                item.size = line.size();
                item.color = line.color();
                item.quantity = Math.min(Math.min(MAX_QTY, line.quantity()), available);
                cartItemRepository.persist(item);
            }
        }
        cartItemRepository.flush();
        return buildResponse(userCart);
    }

    /** Returns the priced lines of the user's cart, validating stock and availability (used at checkout). */
    @Transactional
    public List<PricedLine> pricedLinesForUser(Long userId) {
        Cart cart = cartRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> ApiException.badRequest("CART_EMPTY", "Your cart is empty"));
        List<CartItem> items = cartItemRepository.findByCartIdWithProduct(cart.id);
        if (items.isEmpty()) {
            throw ApiException.badRequest("CART_EMPTY", "Your cart is empty");
        }
        List<PricedLine> lines = new ArrayList<>();
        for (CartItem item : items) {
            if (!isPurchasable(item.product)) {
                throw ApiException.conflict("PRODUCT_UNAVAILABLE", item.product.name + " is no longer available. Please remove it from your cart.");
            }
            lines.add(pricingService.priceLine(item.product, item.size, item.color, item.quantity));
        }
        return lines;
    }

    public ShippingMethod defaultShippingMethod() {
        List<ShippingMethod> methods = shippingMethodRepository.findActive();
        return methods.stream()
                .sorted((a, b) -> {
                    int c = a.baseCharge.compareTo(b.baseCharge);
                    return c != 0 ? c : Integer.compare(a.sortOrder, b.sortOrder);
                })
                .findFirst().orElse(null);
    }

    private CartResponse buildResponse(Cart cart) {
        return buildResponse(cart, null);
    }

    private CartResponse buildResponse(Cart cart, String guestToken) {
        if (cart == null) {
            return cartMapper.toCartResponse(guestToken, List.of(), defaultShippingMethod());
        }
        List<CartLine> lines = cartItemRepository.findByCartIdWithProduct(cart.id).stream()
                .map(item -> new CartLine(item.id, pricingService.priceLine(item.product, item.size, item.color, item.quantity)))
                .toList();
        return cartMapper.toCartResponse(guestToken, lines, defaultShippingMethod());
    }

    private Cart findExistingCart(Long userId, String guestToken) {
        if (userId != null) {
            return cartRepository.findByUserId(userId).orElse(null);
        }
        if (!validToken(guestToken)) {
            return null;
        }
        return cartRepository.findByGuestToken(guestToken).orElse(null);
    }

    private Cart getOrCreateUserCart(Long userId) {
        Cart existing = cartRepository.findByUserIdForUpdate(userId).orElse(null);
        if (existing != null) {
            return existing;
        }
        User user = userRepository.findActiveById(userId).orElseThrow(() -> ApiException.unauthorized("Authentication is required"));
        Cart cart = new Cart();
        cart.user = user;
        cartRepository.persist(cart);
        cartRepository.flush();
        return cart;
    }

    private Cart getOrCreateGuestCart(String guestToken) {
        String token = validToken(guestToken) ? guestToken : Hashing.secureToken(24);
        Cart existing = cartRepository.findByGuestTokenForUpdate(token).orElse(null);
        if (existing != null) {
            return existing;
        }
        Cart cart = new Cart();
        cart.guestToken = token;
        cartRepository.persist(cart);
        cartRepository.flush();
        return cart;
    }

    private void ensurePurchasable(Product product) {
        if (!isPurchasable(product)) {
            throw ApiException.conflict("PRODUCT_UNAVAILABLE", "This product is not available for purchase");
        }
    }

    private boolean isPurchasable(Product product) {
        return product != null && product.deletedAt == null && product.status == ProductStatus.ACTIVE
                && product.category != null && product.category.deletedAt == null && product.category.enabled;
    }

    private String canonicalVariant(Product product, VariantType type, String requested) {
        if (requested == null || requested.isBlank()) {
            return null;
        }
        String normalized = requested.trim();
        List<ProductVariant> variants = product.variants == null ? List.of() : product.variants.stream()
                .filter(v -> v.variantType == type).toList();
        if (variants.isEmpty()) {
            return null;
        }
        return variants.stream().filter(v -> v.value.equalsIgnoreCase(normalized)).map(v -> v.value).findFirst()
                .orElseThrow(() -> ApiException.badRequest("INVALID_VARIANT",
                        "Selected " + type.name().toLowerCase(Locale.ROOT) + " is not available for this product"));
    }

    private boolean validToken(String token) {
        return token != null && GUEST_TOKEN_PATTERN.matcher(token).matches();
    }
}
