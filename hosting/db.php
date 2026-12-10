<?php
declare(strict_types=1);

require_once __DIR__ . '/config.php';

/**
 * Returns a configured PDO instance connected in UTC and ensures schema exists.
 */
function hk_get_pdo(): PDO
{
    static $pdo = null;
    if ($pdo instanceof PDO) {
        return $pdo;
    }

    $cfg = hk_load_config();
    if ($cfg['db_user'] === '' || $cfg['db_user'] === 'CHANGE_ME_DB_USER') {
        throw new RuntimeException('Database credentials are not configured. Copy config.example.php to config.local.php or set HK_DB_* environment variables.');
    }

    $dsn = sprintf(
        'mysql:host=%s;port=%s;dbname=%s;charset=utf8mb4',
        $cfg['db_host'],
        $cfg['db_port'],
        $cfg['db_name']
    );

    $pdo = new PDO($dsn, $cfg['db_user'], $cfg['db_pass'], [
        PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
        PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
        PDO::ATTR_EMULATE_PREPARES => false,
    ]);

    $pdo->exec("SET time_zone = '+00:00'");
    hk_ensure_schema($pdo);
    return $pdo;
}

function hk_ensure_schema(PDO $pdo): void
{
    static $ensured = false;
    if ($ensured) {
        return;
    }
    $ensured = true;

    $statements = [
        "CREATE TABLE IF NOT EXISTS servers (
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
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS notifications (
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
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS settings (
            setting_key VARCHAR(64) PRIMARY KEY,
            setting_value TEXT NOT NULL,
            updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS devices (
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
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS premium_packages (
            id INT AUTO_INCREMENT PRIMARY KEY,
            code VARCHAR(32) NOT NULL,
            name VARCHAR(64) NOT NULL,
            duration_days INT NOT NULL,
            default_price_mmk INT NOT NULL DEFAULT 0,
            is_active TINYINT(1) NOT NULL DEFAULT 1,
            UNIQUE KEY uq_package_code (code)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS activation_keys (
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
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS memberships (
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
            INDEX idx_memberships_status_exp (status, expires_at)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS sales_records (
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
            INDEX idx_sales_package (package_id)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS admin_activity_logs (
            id BIGINT AUTO_INCREMENT PRIMARY KEY,
            admin_user VARCHAR(64) NOT NULL,
            action VARCHAR(64) NOT NULL,
            target_type VARCHAR(64) NOT NULL,
            target_id VARCHAR(128) NOT NULL,
            details TEXT NULL,
            ip_address VARCHAR(64) NOT NULL DEFAULT '',
            created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
            INDEX idx_admin_logs_created (created_at)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS activation_rate_limits (
            id BIGINT AUTO_INCREMENT PRIMARY KEY,
            rate_key VARCHAR(128) NOT NULL,
            attempts INT NOT NULL DEFAULT 1,
            window_started_at DATETIME NOT NULL,
            locked_until DATETIME NULL,
            UNIQUE KEY uq_rate_key (rate_key)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
    ];

    foreach ($statements as $sql) {
        $pdo->exec($sql);
    }

    // Safely migrate pre-existing `servers` columns if upgrading an older database
    $colCheck = $pdo->query("SELECT COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'servers'");
    $existingCols = [];
    if ($colCheck !== false) {
        foreach ($colCheck->fetchAll() as $row) {
            $existingCols[$row['COLUMN_NAME']] = true;
        }
    }
    if (!isset($existingCols['access_tier'])) {
        $pdo->exec("ALTER TABLE servers ADD COLUMN access_tier ENUM('free','premium') NOT NULL DEFAULT 'free'");
    }
    if (!isset($existingCols['priority'])) {
        $pdo->exec("ALTER TABLE servers ADD COLUMN priority INT NOT NULL DEFAULT 0");
    }
    if (!isset($existingCols['recommended'])) {
        $pdo->exec("ALTER TABLE servers ADD COLUMN recommended TINYINT(1) NOT NULL DEFAULT 0");
    }
    if (!isset($existingCols['tag'])) {
        $pdo->exec("ALTER TABLE servers ADD COLUMN tag VARCHAR(64) NOT NULL DEFAULT ''");
    }
    if (!isset($existingCols['maintenance'])) {
        $pdo->exec("ALTER TABLE servers ADD COLUMN maintenance TINYINT(1) NOT NULL DEFAULT 0");
    }

    // Seed default Premium packages (30 / 60 / 90 days)
    $pdo->exec(
        "INSERT INTO premium_packages (code, name, duration_days, default_price_mmk, is_active) VALUES
        ('1_MONTH', 'Premium 1 Month', 30, 5000, 1),
        ('2_MONTHS', 'Premium 2 Months', 60, 9500, 1),
        ('3_MONTHS', 'Premium 3 Months', 90, 13500, 1)
        ON DUPLICATE KEY UPDATE name = VALUES(name), duration_days = VALUES(duration_days)"
    );

    // Ensure a per-installation cryptographic server pepper exists if not configured via env
    $cfg = hk_load_config();
    if ($cfg['server_pepper'] === '') {
        $stmt = $pdo->prepare("SELECT setting_value FROM settings WHERE setting_key = 'server_hmac_secret'");
        $stmt->execute();
        if (!$stmt->fetchColumn()) {
            $secret = bin2hex(random_bytes(32));
            $ins = $pdo->prepare("INSERT IGNORE INTO settings (setting_key, setting_value) VALUES ('server_hmac_secret', ?)");
            $ins->execute([$secret]);
        }
    }
}

function hk_get_server_pepper(PDO $pdo): string
{
    $cfg = hk_load_config();
    if ($cfg['server_pepper'] !== '') {
        return $cfg['server_pepper'];
    }
    $stmt = $pdo->prepare("SELECT setting_value FROM settings WHERE setting_key = 'server_hmac_secret'");
    $stmt->execute();
    $val = $stmt->fetchColumn();
    return is_string($val) && $val !== '' ? $val : 'hyperkhit-default-pepper-install-first';
}

function hk_get_all_settings(PDO $pdo): array
{
    $defaults = [
        'website_url' => 'https://www.hyperkhit.com',
        'telegram_url' => 'https://t.me/hlainghtetaung',
        'support_url' => 'https://t.me/hlainghtetaung',
        'apk_url' => '',
        'privacy_url' => '',
        'terms_url' => '',
        'app_version_label' => '1.0',
        'about_text' => 'Hyper Khit VPN',
        'accent' => '#0000ff',
        'theme' => 'light',
        'maintenance' => '0',
        'maintenance_text' => 'Service maintenance',
        'feature_smart' => '1',
        'feature_auto_connect' => '1',
        'feature_auto_ping' => '1',
        'feature_graph' => '1',
        'feature_history' => '1',
        'feature_favorites' => '1',
        'feature_inbox' => '1',
        'feature_popup' => '1',
        'feature_settings' => '1',
    ];

    $stmt = $pdo->query("SELECT setting_key, setting_value FROM settings");
    if ($stmt !== false) {
        foreach ($stmt->fetchAll() as $row) {
            $k = $row['setting_key'];
            // Never expose internal admin/secret settings to public views
            if (in_array($k, ['server_hmac_secret', 'admin_password_hash', 'admin_username'], true)) {
                continue;
            }
            $defaults[$k] = (string)$row['setting_value'];
        }
    }
    return $defaults;
}
