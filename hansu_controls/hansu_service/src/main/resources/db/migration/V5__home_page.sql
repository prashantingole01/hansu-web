-- Phase 1 home page content, edited from admin: the company details in the site header (logo, name, address,
-- phone numbers, emails) and the product photo tabs under "Our Products".
-- Seeded with what hansu_web/src/data/company.ts showed before. The seeded logo and photos point at the
-- frontend's own files (/logo.png, /products/...) until the admin uploads replacements (/api/files/...).

-- One row (id 1): there is one company.
CREATE TABLE company_details (
  id            INT          NOT NULL PRIMARY KEY,
  name          VARCHAR(100) NOT NULL,
  logo_url      VARCHAR(500) NOT NULL,
  address       VARCHAR(600) NOT NULL, -- one line per row of the postal address, separated by line breaks
  short_address VARCHAR(60)  NOT NULL, -- shown in the top bar
  phones        VARCHAR(200) NOT NULL, -- one per line; the first is the main number
  emails        VARCHAR(500) NOT NULL, -- one per line; the first is the main address
  updated_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT ck_company_details_one_row CHECK (id = 1)
);

INSERT INTO company_details (id, name, logo_url, address, short_address, phones, emails) VALUES (
  1,
  'Hansu Controls',
  '/logo.png',
  CONCAT_WS(CHAR(10 USING utf8mb4), 'Plot W-281, TTC Industrial Area', 'Rabale MIDC, Navi Mumbai 400701', 'Maharashtra, India'),
  'Rabale MIDC, Navi Mumbai',
  CONCAT_WS(CHAR(10 USING utf8mb4), '98215 50302', '98211 85228'),
  CONCAT_WS(CHAR(10 USING utf8mb4), 'hansucontrols@gmail.com', 'hansucontrols29@rediffmail.com')
);

-- Tabs on the home page, in sort_order. A tab with no photos is hidden on the website.
CREATE TABLE product_groups (
  id         BIGINT      AUTO_INCREMENT PRIMARY KEY,
  name       VARCHAR(40) NOT NULL,
  sort_order INT         NOT NULL,
  CONSTRAINT uk_product_groups_name UNIQUE (name)
);

-- Products shown in a tab: a name and a photo. Not related to the parked products table.
-- No cascade: a tab can only be deleted once it is empty.
CREATE TABLE product_photos (
  id         BIGINT       AUTO_INCREMENT PRIMARY KEY,
  group_id   BIGINT       NOT NULL,
  name       VARCHAR(200) NOT NULL,
  image_url  VARCHAR(500) NOT NULL,
  sort_order INT          NOT NULL,
  CONSTRAINT fk_product_photos_group FOREIGN KEY (group_id) REFERENCES product_groups (id)
);

CREATE INDEX idx_product_photos_group_order ON product_photos (group_id, sort_order);

INSERT INTO product_groups (id, name, sort_order) VALUES
  (1, 'Flameproof', 1),
  (2, 'Weatherproof', 2),
  (3, 'FRP', 3);

INSERT INTO product_photos (group_id, name, image_url, sort_order) VALUES
  (1, 'Flameproof Junction Box, 100 mm Dia', '/products/flp-junction-box-100mm.webp', 1),
  (1, 'Flameproof 20W LED Light Fitting', '/products/flp-led-light-20w.webp', 2),
  (1, 'Flameproof 45W LED Light Fitting', '/products/flp-led-light-45w.webp', 3),
  (1, 'Flameproof Break Glass', '/products/flp-break-glass.webp', 4),
  (1, 'Flameproof Socket Outlet', '/products/flp-socket-outlet.webp', 5),
  (1, 'Flameproof Start/Stop Push Button Station', '/products/flp-start-stop-pb-station.webp', 6),
  (1, 'Flameproof Limit Switch', '/products/flp-limit-switch.webp', 7),
  (2, 'Weatherproof Cast Aluminium (LM-6) Junction Box', '/products/wp-junction-box-lm6.webp', 1),
  (2, 'Weatherproof Socket Outlet', '/products/wp-socket-outlet.webp', 2),
  (2, 'Weatherproof Start/Stop Push Button Station', '/products/wp-start-stop-pb-station.webp', 3),
  (2, 'Weatherproof Isolator', '/products/wp-isolator.webp', 4),
  (3, 'FRP Start/Stop Push Button Station', '/products/frp-start-stop-pb-station.webp', 1),
  (3, 'FRP Socket Outlet', '/products/frp-socket-outlet.webp', 2),
  (3, 'FRP Junction Box', '/products/frp-junction-box.webp', 3);
