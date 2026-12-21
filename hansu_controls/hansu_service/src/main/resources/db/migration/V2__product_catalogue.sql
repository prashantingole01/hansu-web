-- Product catalogue: code, material and datasheet fields on products,
-- plus specs, standards and the current drawing in child tables.

-- Catalogue items are quoted on request, so price is optional.
ALTER TABLE products
  ADD COLUMN code          VARCHAR(50)  NOT NULL AFTER id,
  ADD COLUMN material      VARCHAR(100) NOT NULL AFTER name,
  ADD COLUMN finish        VARCHAR(200)          AFTER description,
  ADD COLUMN notes         TEXT                  AFTER finish,
  ADD COLUMN datasheet_url VARCHAR(500)          AFTER notes,
  MODIFY COLUMN price      DECIMAL(10,2) NULL,
  ADD CONSTRAINT uk_products_code UNIQUE (code);

CREATE INDEX idx_products_material ON products (material);

CREATE TABLE product_specs (
  product_id BIGINT       NOT NULL,
  position   INT          NOT NULL,
  label      VARCHAR(100) NOT NULL,
  value      VARCHAR(200) NOT NULL,
  PRIMARY KEY (product_id, position),
  CONSTRAINT fk_specs_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE
);

CREATE TABLE product_standards (
  product_id BIGINT       NOT NULL,
  position   INT          NOT NULL,
  standard   VARCHAR(100) NOT NULL,
  PRIMARY KEY (product_id, position),
  CONSTRAINT fk_standards_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE
);

-- One current drawing per product. shape/length/width drive the preview
-- shown when no drawing file is attached.
CREATE TABLE product_drawings (
  product_id BIGINT        NOT NULL PRIMARY KEY,
  drawing_no VARCHAR(50)   NOT NULL,
  revision   VARCHAR(10)   NOT NULL,
  scale      VARCHAR(20)   NOT NULL,
  sheet_size VARCHAR(10)   NOT NULL,
  drawn_by   VARCHAR(100),
  drawn_on   DATE,
  shape      VARCHAR(10)   NOT NULL DEFAULT 'ROUND',
  length_mm  DECIMAL(10,2) NOT NULL,
  width_mm   DECIMAL(10,2) NOT NULL,
  file_url   VARCHAR(500),
  CONSTRAINT uk_drawings_no UNIQUE (drawing_no),
  CONSTRAINT ck_drawings_shape CHECK (shape IN ('ROUND', 'BLOCK')),
  CONSTRAINT fk_drawings_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE CASCADE
);
