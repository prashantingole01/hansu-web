-- Admin activity (decided 2026-12-29): one row per add, change or delete the admin makes to the website, whether it
-- worked or not (outcome SUCCESS or FAILURE, with the reason). changes holds only what changed, as JSON:
-- {"title": {"old": "Junction Boxes", "new": "Junction Boxes, 2027"}}; for photos, the logo and PDFs, the file's address.
-- Kept small: every value is cut to 300 characters, and rows older than a year are deleted (activity.ActivityStore).
-- kept_files lists old photos and logos this row keeps on disk, so its "old" can still be opened; they are deleted
-- with the row, unless something else still uses them.
-- happened_at is in UTC, like the other times in the database (the connection's serverTimezone=UTC);
-- "hansu-logs activity" shows it in India time.

CREATE TABLE admin_activity (
  id          BIGINT        AUTO_INCREMENT PRIMARY KEY,
  happened_at DATETIME(3)   NOT NULL,
  username    VARCHAR(50)   NOT NULL,
  address     VARCHAR(45)   NOT NULL,
  action      VARCHAR(10)   NOT NULL,
  target      VARCHAR(30)   NOT NULL,
  target_id   BIGINT        NULL,
  target_name VARCHAR(200)  NULL,
  outcome     VARCHAR(10)   NOT NULL,
  reason      VARCHAR(500)  NULL,
  changes     VARCHAR(4000) NULL,
  kept_files  VARCHAR(1000) NULL
);

CREATE INDEX idx_admin_activity_happened_at ON admin_activity (happened_at);
