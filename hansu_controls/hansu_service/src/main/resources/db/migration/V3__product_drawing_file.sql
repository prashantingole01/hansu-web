-- Datasheets and drawings are now just uploaded files on the product.
-- The drawing file moves onto products; any existing drawing file link is carried over.
-- product_specs, product_standards, product_drawings, finish and notes are no longer used
-- by the app but are left in place so no data is lost; drop them in a later migration if wanted.

ALTER TABLE products
  ADD COLUMN drawing_url VARCHAR(500) AFTER datasheet_url;

UPDATE products p
JOIN product_drawings d ON d.product_id = p.id
SET p.drawing_url = d.file_url
WHERE d.file_url IS NOT NULL;
