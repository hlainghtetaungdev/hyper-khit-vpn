<?php
declare(strict_types=1);

/**
 * Copy this file to config.local.php (or set environment variables in your PHP host/cPanel/Docker)
 * with your production database credentials and secrets.
 * Never commit production secrets into version control.
 */
return [
    'db_host' => '127.0.0.1',
    'db_port' => '3306',
    'db_name' => 'hyperkhit_vpn',
    'db_user' => 'CHANGE_ME_DB_USER',
    'db_pass' => 'CHANGE_ME_DB_PASSWORD',
    // Legacy Free-server XOR envelope key expected by Hyper Khit Free API
    'api_xor_secret' => 'hsuhsumyat',
    // Random 32+ char secret for key hashing & membership signatures
    'server_pepper' => '',
    // Hours of cached offline grace before requiring online re-validation (must still be <= expires_at)
    'offline_grace_hours' => 6,
    // Rate limiting for key activation
    'rate_limit_max_attempts' => 8,
    'rate_limit_window_seconds' => 600,
];
