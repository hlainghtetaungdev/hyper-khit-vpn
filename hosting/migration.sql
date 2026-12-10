-- Hyper Khit VPN Premium Activation & Server Management Schema Migration
-- Compatible with MySQL 8.0+ / MariaDB 10.4+ (UTC timestamps recommended)

SET NAMES utf8mb4;
SET time_zone = '+00:00';

-- 1. Existing core tables (preserved if already present)
CREATE TABLE IF NOT EXISTS servers (
  id INT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(150) NOT NULL,
  protocol VARCHAR(32) NOT NULL DEFAULT 'vless',
  country VARCHAR(64) NOT NULL DEFAULT 'Global',
  raw_uri TEXT NULL,
  host VARCHAR(255) NULL,
  port INT NOT NULL DEFAULT 443,
  username VARCHAR(128) NULL,
  password VARCHAR(255) NULL,
  payload TEXT NULL,
  access_tier ENUM('free', 'premium') NOT NULL DEFAULT 'free',
  priority INT NOT NULL DEFAULT 0,
  recommended TINYINT(1) NOT NULL DEFAULT 0,
  tag VARCHAR(64) NOT NULL DEFAULT '',
  maintenance TINYINT(1) NOT NULL DEFAULT 0,
  is_active TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_servers_tier_active (access_tier, is_active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Safe upgrades if `servers` already existed before this migration
SET @col_exists := (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'servers' AND COLUMN_NAME = 'access_tier'
);
SET @sql_stmt := IF(@col_exists = 0,
  "ALTER TABLE servers ADD COLUMN access_tier ENUM('free','premium') NOT NULL DEFAULT 'free' AFTER payload",
  'SELECT 1');
PREPARE stmt FROM @sql_stmt;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_priority := (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'servers' AND COLUMN_NAME = 'priority'
);
SET @sql_priority := IF(@col_priority = 0,
  "ALTER TABLE servers ADD COLUMN priority INT NOT NULL DEFAULT 0, ADD COLUMN recommended TINYINT(1) NOT NULL DEFAULT 0, ADD COLUMN tag VARCHAR(64) NOT NULL DEFAULT '', ADD COLUMN maintenance TINYINT(1) NOT NULL DEFAULT 0",
  'SELECT 1');
PREPARE stmt_p FROM @sql_priority;
EXECUTE stmt_p;
DEALLOCATE PREPARE stmt_p;

CREATE TABLE IF NOT EXISTS notifications (
  id INT AUTO_INCREMENT PRIMARY KEY,
  title VARCHAR(200) NOT NULL,
  message TEXT NOT NULL,
  category VARCHAR(64) NOT NULL DEFAULT 'General',
  notice_type ENUM('inbox', 'popup') NOT NULL DEFAULT 'inbox',
  frequency ENUM('once', 'launch') NOT NULL DEFAULT 'once',
  action_label VARCHAR(80) NOT NULL DEFAULT 'Open Link',
  action_url VARCHAR(500) NOT NULL DEFAULT '',
  starts_at DATETIME NULL,
  expires_at DATETIME NULL,
  is_active TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS settings (
  setting_key VARCHAR(64) PRIMARY KEY,
  setting_value TEXT NOT NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. Device Registry & Cryptographic Token Storage
CREATE TABLE IF NOT EXISTS devices (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  device_id VARCHAR(64) NOT NULL,
  device_token_hash CHAR(64) NOT NULL,
  app_version VARCHAR(32) NOT NULL DEFAULT '',
  device_model VARCHAR(128) NOT NULL DEFAULT '',
  status ENUM('active', 'blocked') NOT NULL DEFAULT 'active',
  registered_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_seen_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uq_devices_device_id (device_id),
  INDEX idx_devices_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. Premium Membership Packages
CREATE TABLE IF NOT EXISTS premium_packages (
  id INT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(32) NOT NULL,
  name VARCHAR(64) NOT NULL,
  duration_days INT NOT NULL,
  default_price_mmk INT NOT NULL DEFAULT 0,
  is_active TINYINT(1) NOT NULL DEFAULT 1,
  UNIQUE KEY uq_package_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO premium_packages (code, name, duration_days, default_price_mmk, is_active) VALUES
  ('1_MONTH', 'Premium 1 Month', 30, 5000, 1),
  ('2_MONTHS', 'Premium 2 Months', 60, 9500, 1),
  ('3_MONTHS', 'Premium 3 Months', 90, 13500, 1)
ON DUPLICATE KEY UPDATE
  name = VALUES(name),
  duration_days = VALUES(duration_days);

-- 4. Single-Use Activation Keys (HK-VPN-XXXXXX)
CREATE TABLE IF NOT EXISTS activation_keys (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  key_hash CHAR(64) NOT NULL,
  key_code VARCHAR(16) NOT NULL,
  package_id INT NOT NULL,
  duration_days INT NOT NULL,
  price_mmk INT NOT NULL DEFAULT 0,
  bound_device_id VARCHAR(64) NULL,
  status ENUM('unused', 'used', 'revoked', 'expired') NOT NULL DEFAULT 'unused',
  notes VARCHAR(255) NOT NULL DEFAULT '',
  created_by VARCHAR(64) NOT NULL DEFAULT 'admin',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  redeemed_at DATETIME NULL,
  redeemed_device_id VARCHAR(64) NULL,
  revoked_at DATETIME NULL,
  UNIQUE KEY uq_activation_keys_hash (key_hash),
  UNIQUE KEY uq_activation_keys_code (key_code),
  INDEX idx_activation_keys_status (status, created_at),
  INDEX idx_activation_keys_device (redeemed_device_id),
  CONSTRAINT fk_activation_keys_package FOREIGN KEY (package_id) REFERENCES premium_packages(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. Device-Bound Memberships
CREATE TABLE IF NOT EXISTS memberships (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  device_id VARCHAR(64) NOT NULL,
  package_id INT NULL,
  package_name VARCHAR(64) NOT NULL,
  activation_key_id BIGINT NULL,
  status ENUM('active', 'expired', 'revoked') NOT NULL DEFAULT 'active',
  activated_at DATETIME NOT NULL,
  expires_at DATETIME NOT NULL,
  last_verified_at DATETIME NOT NULL,
  revoked_at DATETIME NULL,
  revoke_reason VARCHAR(255) NOT NULL DEFAULT '',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uq_memberships_device_id (device_id),
  INDEX idx_memberships_status_exp (status, expires_at),
  CONSTRAINT fk_memberships_package FOREIGN KEY (package_id) REFERENCES premium_packages(id) ON DELETE SET NULL,
  CONSTRAINT fk_memberships_key FOREIGN KEY (activation_key_id) REFERENCES activation_keys(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 6. Sales & Revenue Ledger
CREATE TABLE IF NOT EXISTS sales_records (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  activation_key_id BIGINT NULL,
  package_id INT NULL,
  package_name VARCHAR(64) NOT NULL,
  duration_days INT NOT NULL,
  amount_mmk INT NOT NULL DEFAULT 0,
  device_id VARCHAR(64) NOT NULL,
  sale_type ENUM('activation', 'renewal', 'admin_extend') NOT NULL DEFAULT 'activation',
  recorded_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_sales_recorded_at (recorded_at),
  INDEX idx_sales_package (package_id),
  CONSTRAINT fk_sales_key FOREIGN KEY (activation_key_id) REFERENCES activation_keys(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 7. Admin Activity Audit Logs
CREATE TABLE IF NOT EXISTS admin_activity_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  admin_user VARCHAR(64) NOT NULL,
  action VARCHAR(64) NOT NULL,
  target_type VARCHAR(64) NOT NULL,
  target_id VARCHAR(128) NOT NULL,
  details TEXT NULL,
  ip_address VARCHAR(64) NOT NULL DEFAULT '',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_admin_logs_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 8. Rate Limiting for Activation Brute-Force Protection
CREATE TABLE IF NOT EXISTS activation_rate_limits (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  rate_key VARCHAR(128) NOT NULL,
  attempts INT NOT NULL DEFAULT 1,
  window_started_at DATETIME NOT NULL,
  locked_until DATETIME NULL,
  UNIQUE KEY uq_rate_key (rate_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
