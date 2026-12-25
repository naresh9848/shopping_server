-- VV Boutique is a ladies' boutique, not a general-merchandise store.
-- Remove the legacy seeded demo catalog (electronics, sports, home & living, men's wear,
-- beauty and the old generic women's seed) so DemoDataSeeder can populate the boutique
-- collection (sarees, chudidars, lehengas, kurtis, western wear, accessories) on next start.
-- Order history is unaffected: order_items keep their product name/SKU snapshot and the
-- product_id foreign key is set to NULL.

DELETE FROM coupon_usage
 WHERE coupon_id IN (SELECT id FROM coupons WHERE code IN ('WELCOME10', 'FLAT200', 'TECH5'));

DELETE FROM coupons
 WHERE code IN ('WELCOME10', 'FLAT200', 'TECH5');

DELETE FROM banners
 WHERE title IN ('Monsoon Mega Sale', 'New Season Essentials', 'Tech That Keeps Up', 'Free delivery above ₹499');

DELETE FROM products
 WHERE sku LIKE 'SS-%';

DELETE FROM brands
 WHERE slug IN ('urbanthread', 'aurel', 'novaaudio', 'zenhome', 'glowlab', 'trekpro', 'pulse');

DELETE FROM categories
 WHERE slug IN ('men', 'women', 'electronics', 'home-living', 'beauty', 'sports');
