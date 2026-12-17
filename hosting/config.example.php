<?php
declare(strict_types=1);

/**
 * Copy this file to config.local.php (or set environment variables in your PHP host/cPanel/Docker)
 * with your production database credentials.
 * Never commit production secrets into version control.
 */
return [
    'db_host' => '127.0.0.1',
    'db_port' => '3306',
    'db_name' => 'hyperkhit_vpn',
    'db_user' => 'CHANGE_ME_DB_USER',
    'db_pass' => 'CHANGE_ME_DB_PASSWORD',
    // XOR envelope key expected by Hyper Khit API
    'api_xor_secret' => 'hsuhsumyat',
];
