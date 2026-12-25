-- Replace legacy ShopSphere wording in demo data created before the VV Boutique rebrand.

UPDATE notifications
   SET title = 'Welcome to VV Boutique!'
 WHERE title = 'Welcome to ShopSphere!';

UPDATE notifications
   SET message = replace(message, 'ShopSphere', 'VV Boutique')
 WHERE message LIKE '%ShopSphere%';

UPDATE shipments
   SET carrier = 'VV Boutique Logistics'
 WHERE carrier = 'ShopSphere Logistics';

UPDATE shipment_tracking
   SET location = 'VV Boutique Fulfilment Centre'
 WHERE location = 'ShopSphere Fulfilment Centre';
