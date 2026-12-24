-- Phase 1 catalogue list: one row per catalogue PDF, shown on the public Catalogues page in sort_order.
-- Separate from the parked products tables. file_url is an upload from POST /api/admin/files
-- (kind=catalogue), e.g. /api/files/catalogues/<uuid>.pdf; file_size is its size in bytes.

CREATE TABLE catalogues (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  title      VARCHAR(200) NOT NULL,
  file_url   VARCHAR(500) NOT NULL,
  file_size  BIGINT       NOT NULL,
  sort_order INT          NOT NULL,
  created_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_catalogues_sort_order ON catalogues (sort_order);
