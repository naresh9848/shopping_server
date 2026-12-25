-- Reference data required for the application to operate.

INSERT INTO roles (name, description) VALUES
    ('CUSTOMER', 'Customer who can browse, purchase and manage their own orders'),
    ('ADMIN', 'Full access to every administrative feature'),
    ('MANAGER', 'Catalog, inventory, coupon and order management access'),
    ('DELIVERY_PARTNER', 'Delivery partner who updates assigned shipments');

INSERT INTO shipping_methods (name, code, description, base_charge, free_shipping_threshold, estimated_days_min, estimated_days_max, active, sort_order) VALUES
    ('Standard Delivery', 'STANDARD', 'Reliable doorstep delivery in 3-5 business days', 49.00, 499.00, 3, 5, TRUE, 1),
    ('Express Delivery', 'EXPRESS', 'Priority handling and faster delivery in 1-2 business days', 99.00, 1999.00, 1, 2, TRUE, 2);

INSERT INTO app_settings (setting_key, value, description) VALUES
    ('store_name', 'ShopSphere', 'Store display name'),
    ('store_tagline', 'Everything you love, delivered.', 'Short brand tagline'),
    ('support_email', 'support@shopsphere.local', 'Customer support email displayed on the storefront'),
    ('support_phone', '+91 1800 123 4567', 'Customer support phone number'),
    ('store_address', 'ShopSphere Retail Pvt. Ltd., 42 MG Road, Bengaluru, Karnataka 560001, India', 'Registered store address'),
    ('announcement', 'Free delivery on orders above ₹499 • Easy 7-day returns', 'Announcement shown in the storefront header strip'),
    ('return_window_days', '7', 'Number of days after delivery during which returns can be requested');
