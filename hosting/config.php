<?php
declare(strict_types=1);

/**
 * Runtime configuration loader for Hyper Khit VPN PHP Backend.
 * Reads configuration from environment variables and optional config.local.php.
 */
function hk_load_config(): array
{
    static $cached = null;
    if ($cached !== null) {
        return $cached;
    }

    $local = [];
    $localFile = __DIR__ . '/config.local.php';
    if (is_file($localFile)) {
        $loaded = require $localFile;
        if (is_array($loaded)) {
            $local = $loaded;
        }
    }

    $envOrLocal = static function (string $envKey, string $localKey, string $default = '') use ($local): string {
        $envVal = getenv($envKey);
        if ($envVal !== false && $envVal !== '') {
            return (string)$envVal;
        }
        if (isset($local[$localKey]) && (string)$local[$localKey] !== '') {
            return (string)$local[$localKey];
        }
        return $default;
    };

    $cached = [
        'db_host' => $envOrLocal('HK_DB_HOST', 'db_host', '127.0.0.1'),
        'db_port' => $envOrLocal('HK_DB_PORT', 'db_port', '3306'),
        'db_name' => $envOrLocal('HK_DB_NAME', 'db_name', 'hyperkhit_vpn'),
        'db_user' => $envOrLocal('HK_DB_USER', 'db_user', ''),
        'db_pass' => $envOrLocal('HK_DB_PASS', 'db_pass', ''),
        'api_xor_secret' => $envOrLocal('HK_API_XOR_SECRET', 'api_xor_secret', 'hsuhsumyat'),
        'server_pepper' => $envOrLocal('HK_SERVER_PEPPER', 'server_pepper', ''),
        'admin_user' => $envOrLocal('HK_ADMIN_USER', 'admin_user', 'admin'),
        'admin_password_hash' => $envOrLocal('HK_ADMIN_PASSWORD_HASH', 'admin_password_hash', ''),
        'offline_grace_hours' => max(1, (int)$envOrLocal('HK_OFFLINE_GRACE_HOURS', 'offline_grace_hours', '6')),
        'rate_limit_max_attempts' => max(3, (int)$envOrLocal('HK_RATE_LIMIT_MAX', 'rate_limit_max_attempts', '8')),
        'rate_limit_window_seconds' => max(60, (int)$envOrLocal('HK_RATE_LIMIT_WINDOW', 'rate_limit_window_seconds', '600')),
    ];

    return $cached;
}
