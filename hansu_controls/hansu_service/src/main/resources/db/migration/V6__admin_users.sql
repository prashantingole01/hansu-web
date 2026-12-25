-- Admin sign-in accounts, so the password can be changed from the admin panel.
-- Phase 1 has one admin. The app creates it on its first start from ADMIN_USERNAME / ADMIN_PASSWORD
-- (see account.AdminBootstrap); after that those settings are ignored.
-- password_hash holds a Spring Security encoded password, e.g. {bcrypt}$2a$10$...

CREATE TABLE admin_users (
  id                  BIGINT       AUTO_INCREMENT PRIMARY KEY,
  username            VARCHAR(50)  NOT NULL,
  password_hash       VARCHAR(100) NOT NULL,
  password_changed_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_admin_users_username UNIQUE (username)
);
