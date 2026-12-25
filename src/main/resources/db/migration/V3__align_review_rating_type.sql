-- Align the rating column with the JPA entity (Integer) so Hibernate schema validation succeeds.
ALTER TABLE product_reviews ALTER COLUMN rating TYPE INTEGER;
