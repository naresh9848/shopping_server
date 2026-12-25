package com.ecommerce.service;

import com.ecommerce.config.AppProperties;
import com.ecommerce.entity.Banner;
import com.ecommerce.entity.Brand;
import com.ecommerce.entity.Category;
import com.ecommerce.entity.Coupon;
import com.ecommerce.entity.Inventory;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductAttribute;
import com.ecommerce.entity.ProductImage;
import com.ecommerce.entity.ProductVariant;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import com.ecommerce.enums.BannerPosition;
import com.ecommerce.enums.DiscountType;
import com.ecommerce.enums.ProductStatus;
import com.ecommerce.enums.RoleName;
import com.ecommerce.enums.UserStatus;
import com.ecommerce.enums.VariantType;
import com.ecommerce.repository.BannerRepository;
import com.ecommerce.repository.BrandRepository;
import com.ecommerce.repository.CategoryRepository;
import com.ecommerce.repository.CouponRepository;
import com.ecommerce.repository.InventoryRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.RoleRepository;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.util.SlugUtils;
import io.quarkus.elytron.security.common.BcryptUtil;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Seeds starter accounts, catalog, coupons and banners for development/demo environments.
 * Disabled in tests and production by default via {@code app.seed-demo-data}.
 */
@ApplicationScoped
public class DemoDataSeeder {

    private static final Logger LOG = Logger.getLogger(DemoDataSeeder.class);

    /** Display hex values used for seeded colour variants and their demo artwork. */
    private static final Map<String, String> COLOR_HEX = Map.ofEntries(
            Map.entry("Black", "#22242A"),
            Map.entry("Rose", "#C65B7C"),
            Map.entry("Teal", "#14807E"),
            Map.entry("Ivory", "#F3EAD8"),
            Map.entry("Sage", "#8FA88B"),
            Map.entry("Mid Blue", "#3F6EA8"),
            Map.entry("Rose Gold", "#C98F84"),
            Map.entry("Sky Blue", "#7DB6E8"),
            Map.entry("Terracotta", "#BF6345"),
            Map.entry("Navy", "#1F2F5C"),
            Map.entry("Olive", "#6B7A3A"),
            Map.entry("Peacock Green", "#0E7C7B"),
            Map.entry("Royal Blue", "#2547A8"),
            Map.entry("Indigo", "#3B4A8C"),
            Map.entry("Mustard", "#D9A62E"),
            Map.entry("Wine", "#7A1F3D"),
            Map.entry("Emerald", "#1E7A52"),
            Map.entry("Lavender", "#B79CE0"),
            Map.entry("Maroon", "#7B1E2B"),
            Map.entry("Blush Pink", "#E8A0A8"),
            Map.entry("Rust", "#B85C38"),
            Map.entry("Plum", "#6D3B6E"),
            Map.entry("Powder Blue", "#A7C7E7"),
            Map.entry("Rani Pink", "#D81B7A"),
            Map.entry("Gold", "#C9A227")
    );

    @Inject
    AppProperties properties;

    @Inject
    UserRepository userRepository;

    @Inject
    RoleRepository roleRepository;

    @Inject
    CategoryRepository categoryRepository;

    @Inject
    BrandRepository brandRepository;

    @Inject
    ProductRepository productRepository;

    @Inject
    CouponRepository couponRepository;

    @Inject
    BannerRepository bannerRepository;

    @Inject
    InventoryRepository inventoryRepository;

    @Transactional
    void onStart(@Observes StartupEvent event) {
        if (!properties.seedDemoData()) {
            return;
        }
        if (productRepository.count() > 0) {
            backfillColorImages();
            return;
        }
        LOG.info("Seeding VV Boutique demo catalog, accounts, coupons and banners...");

        seedUser("Manager", "manager@vvboutique.local", "9000000001", "Manager@12345", RoleName.MANAGER);
        seedUser("Ravi Delivery", "delivery@vvboutique.local", "9000000002", "Delivery@12345", RoleName.DELIVERY_PARTNER);
        seedUser("Priya Sharma", "customer@vvboutique.local", "9000000003", "Customer@12345", RoleName.CUSTOMER);

        Map<String, Category> categories = seedCategories();
        Map<String, Brand> brands = seedBrands();
        seedProducts(categories, brands);
        seedCoupons();
        seedBanners();

        LOG.info("VV Boutique demo data seeded");
    }

    private void seedUser(String fullName, String email, String phone, String password, RoleName roleName) {
        if (userRepository.existsByEmail(email)) {
            return;
        }
        Role role = roleRepository.findByName(roleName)
                .orElseThrow(() -> new IllegalStateException("Missing role " + roleName));
        User user = new User();
        user.fullName = fullName;
        user.email = email;
        user.phone = phone;
        user.passwordHash = BcryptUtil.bcryptHash(password);
        user.emailVerified = true;
        user.status = UserStatus.ACTIVE;
        user.roles = new ArrayList<>();
        user.roles.add(role);
        userRepository.persist(user);
    }

    private Map<String, Category> seedCategories() {
        Map<String, Category> map = new LinkedHashMap<>();
        String[][] defs = {
                {"Sarees", "sarees", "Handpicked silk, cotton and georgette sarees for every occasion.", "6d1a36 8e1f4f b45309 c2410c"},
                {"Chudidars", "chudidars", "Elegant chudidar and salwar suit sets in breathable fabrics.", "1e6b5c 0f766e 0e7490 4338ca"},
                {"Lehengas", "lehengas", "Festive and wedding lehengas with intricate hand-embroidered detail.", "7b1e3b 9d174d 6d28d9 be185d"},
                {"Kurtis", "kurtis", "Everyday and office-ready kurtis in fresh prints and weaves.", "b45309 9a3412 0f766e 7c2d12"},
                {"Western Wear", "western-wear", "Dresses, tops and denim for the modern woman.", "9d174d 7e22ce 1d4ed8 0f766e"},
                {"Jewellery & Accessories", "accessories", "Statement jewellery, dupattas and bags to finish every look.", "b8860b 9d174d 7c2d12 6d28d9"},
        };
        int order = 0;
        for (String[] d : defs) {
            Category category = new Category();
            category.name = d[0];
            category.slug = d[1];
            category.description = d[2];
            category.imageUrl = "/images/demo/" + d[1] + ".svg";
            category.enabled = true;
            category.sortOrder = order++;
            categoryRepository.persist(category);
            map.put(d[1], category);
        }
        return map;
    }

    private Map<String, Brand> seedBrands() {
        Map<String, Brand> map = new LinkedHashMap<>();
        String[][] defs = {
                {"VV Signature", "vv-signature", "Our in-house label of handpicked ethnic and contemporary edits."},
                {"Mayuri Weaves", "mayuri-weaves", "Handloom sarees and woven classics from Indian looms."},
                {"Kashi Silk", "kashi-silk", "Banarasi silks and festive heirlooms crafted by master weavers."},
                {"Aadhya Ethnics", "aadhya-ethnics", "Chudidars, kurtis and salwar sets made for everyday elegance."},
                {"Noor Couture", "noor-couture", "Bridal and occasion lehengas with hand-embroidered detail."},
                {"Tara Studio", "tara-studio", "Contemporary dresses, tops and denim for the modern muse."},
                {"Meenakshi Jewels", "meenakshi-jewels", "Traditional and fusion jewellery with an artisanal touch."},
        };
        for (String[] d : defs) {
            Brand brand = new Brand();
            brand.name = d[0];
            brand.slug = d[1];
            brand.description = d[2];
            brand.logoUrl = "/images/demo/brand-" + d[1] + ".svg";
            brand.enabled = true;
            brandRepository.persist(brand);
            map.put(d[1], brand);
        }
        return map;
    }

    private record SeedProduct(
            String name, String category, String brand, String price, String discountPrice, String tax,
            boolean featured, int stock, String shortDesc, String description,
            List<String> sizes, List<String> colors, Map<String, String> attrs) {
    }

    private void seedProducts(Map<String, Category> categories, Map<String, Brand> brands) {
        List<SeedProduct> seeds = List.of(
                new SeedProduct("Kanjeevaram Silk Saree", "sarees", "kashi-silk", "4999", "3999", "18", true, 60,
                        "Handwoven Kanjeevaram silk with a rich contrast zari border.",
                        "Woven in pure mulberry silk by master weavers, this Kanjeevaram saree features a temple-inspired zari border and a traditional pallu. Comes with an unstitched blouse piece.",
                        List.of("Free Size"), List.of("Peacock Green", "Royal Blue"),
                        Map.of("Fabric", "Pure Kanjeevaram Silk", "Saree Length", "5.5 m", "Blouse Piece", "0.8 m unstitched", "Care", "Dry clean only")),
                new SeedProduct("Handloom Cotton Saree", "sarees", "mayuri-weaves", "1699", "1199", "5", false, 95,
                        "Breathable handloom cotton saree with a soft, easy drape.",
                        "A lightweight handloom cotton saree woven with fine stripes and a contrast selvedge. Soft against the skin and effortless to drape for long working days.",
                        List.of("Free Size"), List.of("Indigo", "Mustard"),
                        Map.of("Fabric", "Handloom Cotton", "Saree Length", "5.5 m", "Blouse Piece", "0.8 m unstitched", "Care", "Gentle hand wash")),
                new SeedProduct("Georgette Sequin Saree", "sarees", "vv-signature", "2499", "1899", "5", true, 70,
                        "Flowy georgette saree with shimmering sequin work.",
                        "An occasion-ready georgette saree scattered with tonal sequin embroidery. The fluid drape falls beautifully and is finished with a satin border.",
                        List.of("Free Size"), List.of("Wine", "Teal"),
                        Map.of("Fabric", "Georgette", "Work", "Sequin embroidery", "Saree Length", "5.5 m", "Blouse Piece", "0.8 m unstitched")),
                new SeedProduct("Embroidered Chudidar Set", "chudidars", "aadhya-ethnics", "1799", "1299", "5", true, 110,
                        "Three-piece chudidar suit with delicate thread embroidery.",
                        "This three-piece chudidar set pairs a soft cotton-silk kurta with matching chudidar pants and a printed dupatta. Subtle thread work lifts the neckline and sleeves.",
                        List.of("XS", "S", "M", "L", "XL"), List.of("Rose", "Emerald"),
                        Map.of("Fabric", "Cotton Silk", "Set Includes", "Kurta, Chudidar & Dupatta", "Work", "Thread embroidery", "Care", "Dry clean recommended")),
                new SeedProduct("Printed Cotton Chudidar Suit", "chudidars", "aadhya-ethnics", "1299", "899", "5", false, 130,
                        "Everyday cotton chudidar suit with a fresh ethnic print.",
                        "Cut from breathable pure cotton, this salwar suit set features an all-over floral print, a comfortable straight kurta and a matching dupatta.",
                        List.of("S", "M", "L", "XL", "XXL"), List.of("Sky Blue", "Lavender"),
                        Map.of("Fabric", "Pure Cotton", "Set Includes", "Kurta, Salwar & Dupatta", "Print", "Floral ethnic", "Care", "Machine wash cold")),
                new SeedProduct("Rayon Palazzo Suit Set", "chudidars", "vv-signature", "2199", "1599", "5", true, 80,
                        "Soft rayon kurta paired with a flared palazzo and dupatta.",
                        "A relaxed rayon kurta with a mandarin neckline, teamed with flowy palazzo pants and a lightweight dupatta. Made for festive days and easy evenings.",
                        List.of("XS", "S", "M", "L", "XL"), List.of("Sage", "Terracotta"),
                        Map.of("Fabric", "Rayon", "Set Includes", "Kurta, Palazzo & Dupatta", "Fit", "Relaxed", "Care", "Gentle machine wash")),
                new SeedProduct("Banarasi Silk Lehenga", "lehengas", "kashi-silk", "4999", "3499", "18", true, 45,
                        "Festive Banarasi silk lehenga with zari woven detailing.",
                        "A celebration-ready lehenga in rich Banarasi silk with traditional zari motifs across the flared skirt and blouse, finished with a matching net dupatta.",
                        List.of("XS", "S", "M", "L", "XL"), List.of("Maroon", "Royal Blue"),
                        Map.of("Fabric", "Banarasi Silk", "Set Includes", "Lehenga, Blouse & Dupatta", "Work", "Zari weave", "Care", "Dry clean only")),
                new SeedProduct("Georgette Sequin Lehenga", "lehengas", "noor-couture", "6999", "4999", "18", true, 40,
                        "Shimmering sequin lehenga for sangeet and cocktail nights.",
                        "A statement georgette lehenga covered in hand-embroidered sequins, paired with a fitted blouse and an organza dupatta. Twirls beautifully with every step.",
                        List.of("S", "M", "L", "XL"), List.of("Blush Pink", "Navy"),
                        Map.of("Fabric", "Georgette", "Work", "Hand sequin embroidery", "Set Includes", "Lehenga, Blouse & Dupatta", "Care", "Dry clean only")),
                new SeedProduct("Embroidered Lehenga Choli", "lehengas", "noor-couture", "3499", "2499", "5", false, 50,
                        "Lightweight embroidered lehenga choli for festive gatherings.",
                        "A light cotton-silk lehenga choli with resham embroidery on the bodice and a flared skirt. Easy to carry through long festive functions.",
                        List.of("S", "M", "L", "XL"), List.of("Rust", "Plum"),
                        Map.of("Fabric", "Cotton Silk", "Work", "Resham embroidery", "Set Includes", "Lehenga, Choli & Dupatta", "Care", "Dry clean recommended")),
                new SeedProduct("Printed Cotton Kurti", "kurtis", "aadhya-ethnics", "799", "549", "5", true, 120,
                        "Soft cotton straight kurti with a block-printed motif.",
                        "Cut from breathable 100% cotton, this straight-fit kurti features a hand-block inspired print, side slits and three-quarter sleeves. An everyday wardrobe staple.",
                        List.of("XS", "S", "M", "L", "XL"), List.of("Mustard", "Teal", "Rose"),
                        Map.of("Material", "100% Cotton", "Fit", "Straight Fit", "Length", "Calf Length", "Care", "Machine wash cold")),
                new SeedProduct("Chikankari Cotton Kurti", "kurtis", "vv-signature", "1499", "999", "5", true, 90,
                        "Hand-embroidered Lucknowi chikankari kurti in breathable cotton.",
                        "Featuring delicate tone-on-tone chikankari embroidery across the front, this airy cotton kurti is finished with an embroidered neckline and soft mul lining.",
                        List.of("XS", "S", "M", "L", "XL"), List.of("Ivory", "Powder Blue"),
                        Map.of("Material", "Cotton", "Embroidery", "Chikankari", "Length", "Calf Length", "Care", "Hand wash separately")),
                new SeedProduct("A-Line Rayon Kurti", "kurtis", "aadhya-ethnics", "1099", "749", "5", false, 105,
                        "Flowy A-line rayon kurti with a mandarin neckline.",
                        "A flattering A-line silhouette in soft rayon with a mandarin collar and gentle gathers below the waist. Pair it with palazzos or leggings.",
                        List.of("S", "M", "L", "XL", "XXL"), List.of("Olive", "Wine"),
                        Map.of("Material", "Rayon", "Fit", "A-Line", "Neckline", "Mandarin Collar", "Care", "Gentle machine wash")),
                new SeedProduct("Floral Wrap Midi Dress", "western-wear", "tara-studio", "2999", "2249", "5", true, 55,
                        "Flowy wrap dress with a flattering tie waist.",
                        "A breezy midi dress in a soft viscose crepe, featuring a true wrap silhouette, flutter sleeves and a self-tie belt. Lined at the bodice for comfort.",
                        List.of("XS", "S", "M", "L", "XL"), List.of("Rose", "Teal"),
                        Map.of("Material", "Viscose Crepe", "Length", "Midi", "Neckline", "Surplice")),
                new SeedProduct("Ribbed Knit Top", "western-wear", "tara-studio", "1199", "849", "5", false, 95,
                        "Buttery-soft ribbed top that layers effortlessly.",
                        "A fitted rib-knit top with a rounded neckline and cap sleeves. Stretch fabric recovers beautifully and feels gentle against the skin.",
                        List.of("XS", "S", "M", "L"), List.of("Ivory", "Black", "Sage"),
                        Map.of("Material", "Cotton Modal Rib", "Fit", "Bodycon", "Sleeve", "Cap Sleeve")),
                new SeedProduct("High-Rise Wide Leg Jeans", "western-wear", "tara-studio", "2799", "2099", "5", true, 60,
                        "Vintage-inspired wide leg denim with all-day comfort.",
                        "Structured at the waist and roomy through the leg, these high-rise jeans are crafted from rigid-look stretch denim with a flattering full-length hem.",
                        List.of("26", "28", "30", "32", "34"), List.of("Mid Blue", "Black"),
                        Map.of("Material", "99% Cotton, 1% Spandex", "Fit", "Wide Leg", "Rise", "High Rise")),
                new SeedProduct("Kundan Jhumka Earrings", "accessories", "meenakshi-jewels", "1299", "899", "18", true, 120,
                        "Traditional kundan jhumkas with pearl drops.",
                        "Handcrafted brass jhumkas set with kundan stones and dangling faux pearls. A classic accessory for sarees, lehengas and festive suits.",
                        List.of(), List.of("Gold", "Rose Gold"),
                        Map.of("Material", "Brass with gold-tone finish", "Stones", "Kundan & faux pearls", "Closure", "Push-back", "Care", "Wipe with dry cloth")),
                new SeedProduct("Silk Banarasi Dupatta", "accessories", "mayuri-weaves", "1499", "999", "5", false, 100,
                        "Woven Banarasi silk dupatta with tasselled edges.",
                        "A versatile Banarasi silk dupatta featuring delicate zari buttis throughout and hand-knotted tassels at both ends. Drape it over kurtis or lehengas.",
                        List.of("Free Size"), List.of("Rani Pink", "Emerald"),
                        Map.of("Fabric", "Banarasi Silk", "Length", "2.25 m", "Width", "1 m", "Care", "Dry clean only")),
                new SeedProduct("Embroidered Potli Bag", "accessories", "vv-signature", "999", "699", "18", true, 85,
                        "Hand-embroidered potli bag with a drawstring closure.",
                        "A compact raw silk potli bag decorated with zardozi-style embroidery and beaded tassels. Finished with a gold-tone wrist loop.",
                        List.of(), List.of("Gold", "Maroon"),
                        Map.of("Material", "Raw silk & brocade", "Closure", "Drawstring", "Strap", "Gold-tone wrist loop", "Care", "Spot clean only"))
        );

        int skuCounter = 1000;
        for (SeedProduct seed : seeds) {
            Category category = categories.get(seed.category());
            Brand brand = brands.get(seed.brand());
            String slug = SlugUtils.slugify(seed.name());
            Product product = new Product();
            product.category = category;
            product.brand = brand;
            product.name = seed.name();
            product.slug = slug;
            product.sku = "SS-" + category.slug.substring(0, Math.min(3, category.slug.length())).toUpperCase() + "-" + (++skuCounter);
            product.shortDescription = seed.shortDesc();
            product.description = seed.description();
            product.price = new BigDecimal(seed.price());
            product.discountPrice = seed.discountPrice() == null ? null : new BigDecimal(seed.discountPrice());
            product.taxPercentage = new BigDecimal(seed.tax());
            product.status = ProductStatus.ACTIVE;
            product.featured = seed.featured();
            productRepository.persist(product);

            // Demo artwork is generated per colour (and per view) so each colour option owns its gallery.
            int imageOrder = 0;
            if (seed.colors().isEmpty()) {
                for (int view = 1; view <= 2; view++) {
                    addSeedImage(product, productImageUrl(slug, null, view),
                            seed.name() + (view == 1 ? " - front view" : " - detail view"), null, imageOrder);
                    imageOrder++;
                }
            } else {
                for (String color : seed.colors()) {
                    for (int view = 1; view <= 2; view++) {
                        addSeedImage(product, productImageUrl(slug, color, view),
                                seed.name() + " - " + color + (view == 1 ? " front view" : " detail view"),
                                color, imageOrder);
                        imageOrder++;
                    }
                }
            }

            int sizeOrder = 0;
            for (String size : seed.sizes()) {
                ProductVariant variant = new ProductVariant();
                variant.product = product;
                variant.variantType = VariantType.SIZE;
                variant.value = size;
                variant.sortOrder = sizeOrder++;
                product.variants.add(variant);
            }
            int colorOrder = 0;
            for (String color : seed.colors()) {
                ProductVariant variant = new ProductVariant();
                variant.product = product;
                variant.variantType = VariantType.COLOR;
                variant.value = color;
                variant.hexCode = COLOR_HEX.get(color);
                variant.sortOrder = colorOrder++;
                product.variants.add(variant);
            }
            int attrOrder = 0;
            for (Map.Entry<String, String> attr : seed.attrs().entrySet()) {
                ProductAttribute attribute = new ProductAttribute();
                attribute.product = product;
                attribute.attributeName = attr.getKey();
                attribute.attributeValue = attr.getValue();
                attribute.sortOrder = attrOrder++;
                product.attributes.add(attribute);
            }
            Inventory inventory = new Inventory();
            inventory.product = product;
            inventory.availableStock = seed.stock();
            inventory.reservedStock = 0;
            inventory.soldStock = 0;
            inventory.lowStockThreshold = 8;
            product.inventory = inventory;
            inventoryRepository.persist(inventory);
        }
    }

    /** Deterministic URL of the generated demo artwork for a product (optionally per colour) and view. */
    static String productImageUrl(String productSlug, String color, int view) {
        String base = "/images/demo/products/" + productSlug;
        if (color != null && !color.isBlank()) {
            base += "-" + SlugUtils.slugify(color);
        }
        return base + "-" + view + ".svg";
    }

    private static void addSeedImage(Product product, String url, String altText, String color, int sortOrder) {
        ProductImage image = new ProductImage();
        image.product = product;
        image.url = url;
        image.altText = altText;
        image.color = color;
        image.sortOrder = sortOrder;
        image.primary = sortOrder == 0;
        product.images.add(image);
    }

    /**
     * Upgrades databases seeded before colour-specific images existed: replaces the old shared
     * category placeholders with per-colour artwork and fills in missing colour hex codes.
     */
    private void backfillColorImages() {
        int updated = 0;
        for (Product product : productRepository.<Product>listAll()) {
            if (product.deletedAt != null || product.sku == null || !product.sku.startsWith("SS-")) {
                continue;
            }
            boolean legacyImages = !product.images.isEmpty() && product.images.stream()
                    .allMatch(i -> i.url != null && i.url.startsWith("/images/demo/") && !i.url.startsWith("/images/demo/products/"));
            boolean missingHex = product.variants.stream()
                    .anyMatch(v -> v.variantType == VariantType.COLOR && (v.hexCode == null || v.hexCode.isBlank()));
            if (!legacyImages && !missingHex) {
                continue;
            }
            for (ProductVariant variant : product.variants) {
                if (variant.variantType == VariantType.COLOR && (variant.hexCode == null || variant.hexCode.isBlank())) {
                    variant.hexCode = COLOR_HEX.get(variant.value);
                }
            }
            if (legacyImages) {
                List<String> colors = product.variants.stream()
                        .filter(v -> v.variantType == VariantType.COLOR)
                        .sorted(java.util.Comparator.comparingInt(v -> v.sortOrder))
                        .map(v -> v.value)
                        .toList();
                product.images.clear();
                productRepository.flush();
                int imageOrder = 0;
                if (colors.isEmpty()) {
                    for (int view = 1; view <= 2; view++) {
                        addSeedImage(product, productImageUrl(product.slug, null, view),
                                product.name + (view == 1 ? " - front view" : " - detail view"), null, imageOrder++);
                    }
                } else {
                    for (String color : colors) {
                        for (int view = 1; view <= 2; view++) {
                            addSeedImage(product, productImageUrl(product.slug, color, view),
                                    product.name + " - " + color + (view == 1 ? " front view" : " detail view"),
                                    color, imageOrder++);
                        }
                    }
                }
                updated++;
            }
        }
        if (updated > 0) {
            LOG.infof("Backfilled colour-specific demo images for %d products", updated);
        }
    }

    private void seedCoupons() {
        Instant now = Instant.now();
        Long adminId = userRepository.findByEmail(properties.admin().email()).map(u -> u.id).orElse(null);
        Coupon welcome = new Coupon();
        welcome.code = "WELCOME10";
        welcome.description = "Get 10% off your first order above ₹999 (max ₹300 off).";
        welcome.discountType = DiscountType.PERCENTAGE;
        welcome.discountValue = new BigDecimal("10");
        welcome.minOrderAmount = new BigDecimal("999");
        welcome.maxDiscountAmount = new BigDecimal("300");
        welcome.startDate = now.minus(Duration.ofDays(1));
        welcome.endDate = now.plus(Duration.ofDays(365));
        welcome.perCustomerLimit = 1;
        welcome.active = true;
        welcome.createdBy = adminId;
        couponRepository.persist(welcome);

        Coupon flat = new Coupon();
        flat.code = "FLAT200";
        flat.description = "Flat ₹200 off on orders above ₹1499.";
        flat.discountType = DiscountType.FIXED;
        flat.discountValue = new BigDecimal("200");
        flat.minOrderAmount = new BigDecimal("1499");
        flat.startDate = now.minus(Duration.ofDays(1));
        flat.endDate = now.plus(Duration.ofDays(180));
        flat.perCustomerLimit = 2;
        flat.active = true;
        flat.createdBy = adminId;
        couponRepository.persist(flat);

        Coupon festive = new Coupon();
        festive.code = "FESTIVE5";
        festive.description = "Extra 5% off on lehengas (max ₹800 off).";
        festive.discountType = DiscountType.PERCENTAGE;
        festive.discountValue = new BigDecimal("5");
        festive.minOrderAmount = new BigDecimal("999");
        festive.maxDiscountAmount = new BigDecimal("800");
        festive.startDate = now.minus(Duration.ofDays(1));
        festive.endDate = now.plus(Duration.ofDays(120));
        festive.perCustomerLimit = 3;
        festive.active = true;
        festive.createdBy = adminId;
        Category lehengas = categoryRepository.find("slug", "lehengas").firstResult();
        if (lehengas != null) {
            festive.categoryIds.add(lehengas.id);
        }
        couponRepository.persist(festive);
    }

    private void seedBanners() {
        Instant now = Instant.now();
        banner("Wedding Season Edit", "Up to 40% off handpicked sarees, lehengas and festive sets.", "/images/demo/banner-hero-1.svg",
                "/products?discounted=true", "Shop Festive Deals", BannerPosition.HERO, 0, now);
        banner("Sarees for Every Story", "From everyday handloom cottons to heirloom Kanjeevaram silks.", "/images/demo/banner-hero-2.svg",
                "/category/sarees", "Explore Sarees", BannerPosition.HERO, 1, now);
        banner("Grace in Every Drape", "New chudidars, kurtis and lehengas arriving this week.", "/images/demo/banner-hero-3.svg",
                "/category/chudidars", "Shop New Arrivals", BannerPosition.HERO, 2, now);
        banner("Free delivery above ₹499", "Plus easy 7-day returns on every order.", null,
                "/products", "Start Shopping", BannerPosition.STRIP, 0, now);
    }

    private void banner(String title, String subtitle, String imageUrl, String linkUrl, String cta, BannerPosition position, int order, Instant now) {
        Banner banner = new Banner();
        banner.title = title;
        banner.subtitle = subtitle;
        banner.imageUrl = imageUrl;
        banner.linkUrl = linkUrl;
        banner.ctaLabel = cta;
        banner.position = position;
        banner.sortOrder = order;
        banner.active = true;
        banner.startDate = now.minus(Duration.ofDays(1));
        banner.endDate = now.plus(Duration.ofDays(365));
        bannerRepository.persist(banner);
    }
}
