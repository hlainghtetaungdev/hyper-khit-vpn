<?php
declare(strict_types=1);

require_once __DIR__ . '/config.php';

/**
 * Returns a configured PDO instance connected in UTC and ensures core schema exists.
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
            priority INT NOT NULL DEFAULT 0,
            recommended TINYINT(1) NOT NULL DEFAULT 0,
            tag VARCHAR(64) NOT NULL DEFAULT '',
            maintenance TINYINT(1) NOT NULL DEFAULT 0,
            is_active TINYINT(1) NOT NULL DEFAULT 1,
            created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
            updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
            INDEX idx_servers_active (is_active)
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
    ];

    foreach ($statements as $sql) {
        $pdo->exec($sql);
    }

    $colCheck = $pdo->query("SELECT COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'servers'");
    $existingCols = [];
    if ($colCheck !== false) {
        foreach ($colCheck->fetchAll() as $row) {
            $existingCols[$row['COLUMN_NAME']] = true;
        }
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
}

function hk_xor_encode_envelope(array $data, string $secret): array
{
    $json = json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    if ($json === false) {
        throw new RuntimeException('Failed to encode JSON payload.');
    }
    $secretLen = strlen($secret);
    if ($secretLen === 0) {
        return ['v' => 1, 'payload' => base64_encode($json)];
    }
    $len = strlen($json);
    $out = $json;
    for ($i = 0; $i < $len; $i++) {
        $out[$i] = $json[$i] ^ $secret[$i % $secretLen];
    }
    return [
        'v' => 1,
        'payload' => base64_encode($out),
    ];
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
            if (in_array($k, ['server_hmac_secret', 'admin_password_hash', 'admin_username'], true)) {
                continue;
            }
            $defaults[$k] = (string)$row['setting_value'];
        }
    }
    return $defaults;
}
