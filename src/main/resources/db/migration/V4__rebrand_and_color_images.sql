-- VV Boutique rebrand + colour-specific product images.

-- Each product image can be linked to one colour option (NULL = shown for every colour).
ALTER TABLE product_images ADD COLUMN color VARCHAR(60);
CREATE INDEX ix_product_images_product_color ON product_images (product_id, color);

-- Storefront settings
UPDATE app_settings
   SET value = 'VV Boutique'
 WHERE setting_key = 'store_name' AND value = 'ShopSphere';
UPDATE app_settings
   SET value = 'support@vvboutique.local'
 WHERE setting_key = 'support_email' AND value = 'support@shopsphere.local';
UPDATE app_settings
   SET value = 'VV Boutique Retail Pvt. Ltd., 42 MG Road, Bengaluru, Karnataka 560001, India'
 WHERE setting_key = 'store_address' AND value LIKE 'ShopSphere%';

-- Seeded demo accounts keep their passwords; only the e-mail domain changes.
UPDATE users
   SET email = replace(email, '@shopsphere.local', '@vvboutique.local')
 WHERE email IN ('admin@shopsphere.local', 'manager@shopsphere.local', 'delivery@shopsphere.local', 'customer@shopsphere.local');
