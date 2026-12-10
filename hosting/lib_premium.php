<?php
declare(strict_types=1);

require_once __DIR__ . '/db.php';

const HK_KEY_ALPHABET = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789';
const HK_KEY_REGEX = '/^HK-VPN-[A-Z0-9]{6}$/';
const HK_DEVICE_ID_REGEX = '/^HK-[A-Z0-9-]{8,48}$/';

function hk_now_utc(): string
{
    return gmdate('Y-m-d H:i:s');
}

function hk_iso_utc(?string $mysqlDatetime): string
{
    if ($mysqlDatetime === null || trim($mysqlDatetime) === '') {
        return '';
    }
    $ts = strtotime($mysqlDatetime . ' UTC');
    return $ts === false ? '' : gmdate('Y-m-d\TH:i:s\Z', $ts);
}

function hk_normalize_key(string $rawKey): string
{
    return strtoupper(trim($rawKey));
}

function hk_is_valid_key_format(string $key): bool
{
    return preg_match(HK_KEY_REGEX, hk_normalize_key($key)) === 1;
}

function hk_is_valid_device_id(string $deviceId): bool
{
    return preg_match(HK_DEVICE_ID_REGEX, strtoupper(trim($deviceId))) === 1;
}

function hk_hash_key(string $normalizedKey, string $pepper): string
{
    return hash_hmac('sha256', hk_normalize_key($normalizedKey), $pepper);
}

function hk_hash_token(string $token, string $pepper): string
{
    return hash_hmac('sha256', trim($token), 'token|' . $pepper);
}

/**
 * Generates an activation key in exact HK-VPN-XXXXXX format using random_int().
 */
function hk_generate_key_code(): string
{
    $chars = HK_KEY_ALPHABET;
    $maxIdx = strlen($chars) - 1;
    $suffix = '';
    for ($i = 0; $i < 6; $i++) {
        $suffix .= $chars[random_int(0, $maxIdx)];
    }
    return 'HK-VPN-' . $suffix;
}

/**
 * Generates N unique activation keys stored transactionally with DB uniqueness guard.
 */
function hk_create_activation_keys(
    PDO $pdo,
    int $packageId,
    int $count,
    ?int $customPriceMmk,
    ?string $boundDeviceId,
    string $notes,
    string $adminUser,
    string $ipAddress = ''
): array {
    $count = max(1, min(200, $count));

    $pkgStmt = $pdo->prepare('SELECT id, name, duration_days, default_price_mmk FROM premium_packages WHERE id = ? AND is_active = 1');
    $pkgStmt->execute([$packageId]);
    $pkg = $pkgStmt->fetch();
    if (!$pkg) {
        throw new RuntimeException('Selected Premium package does not exist.');
    }

    $normalizedBind = null;
    if ($boundDeviceId !== null && trim($boundDeviceId) !== '') {
        $candidate = strtoupper(trim($boundDeviceId));
        if (!hk_is_valid_device_id($candidate)) {
            throw new InvalidArgumentException('Bound Device ID format is invalid (expected HK-...).');
        }
        $normalizedBind = $candidate;
    }

    $priceMmk = ($customPriceMmk !== null && $customPriceMmk >= 0) ? $customPriceMmk : (int)$pkg['default_price_mmk'];
    $durationDays = (int)$pkg['duration_days'];
    $pepper = hk_get_server_pepper($pdo);

    $createdKeys = [];
    $pdo->beginTransaction();
    try {
        $insert = $pdo->prepare(
            'INSERT INTO activation_keys (key_hash, key_code, package_id, duration_days, price_mmk, bound_device_id, status, notes, created_by, created_at)
             VALUES (?, ?, ?, ?, ?, ?, \'unused\', ?, ?, ?)'
        );
        $nowUtc = hk_now_utc();

        for ($i = 0; $i < $count; $i++) {
            $inserted = false;
            for ($attempt = 0; $attempt < 15; $attempt++) {
                $code = hk_generate_key_code();
                $hash = hk_hash_key($code, $pepper);
                try {
                    $insert->execute([
                        $hash,
                        $code,
                        (int)$pkg['id'],
                        $durationDays,
                        $priceMmk,
                        $normalizedBind,
                        trim($notes),
                        $adminUser,
                        $nowUtc,
                    ]);
                    $createdKeys[] = [
                        'id' => (int)$pdo->lastInsertId(),
                        'key_code' => $code,
                        'package_name' => $pkg['name'],
                        'duration_days' => $durationDays,
                        'price_mmk' => $priceMmk,
                        'bound_device_id' => $normalizedBind,
                        'created_at' => $nowUtc,
                    ];
                    $inserted = true;
                    break;
                } catch (PDOException $e) {
                    // Duplicate collision retry (23000 integrity constraint)
                    if ((string)$e->getCode() !== '23000') {
                        throw $e;
                    }
                }
            }
            if (!$inserted) {
                throw new RuntimeException('Unable to allocate a unique activation key after retries.');
            }
        }

        hk_log_admin_activity(
            $pdo,
            $adminUser,
            'GENERATE_KEYS',
            'activation_keys',
            (string)count($createdKeys),
            sprintf('Package=%s, Count=%d, PriceMMK=%d, BoundDevice=%s', $pkg['name'], $count, $priceMmk, $normalizedBind ?? 'none'),
            $ipAddress
        );

        $pdo->commit();
    } catch (Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        throw $e;
    }

    return $createdKeys;
}

/**
 * Registers or authenticates a device using its Device ID and cryptographic device token.
 */
function hk_register_or_auth_device(
    PDO $pdo,
    string $deviceId,
    string $suppliedToken,
    string $appVersion = '',
    string $deviceModel = ''
): array {
    $deviceId = strtoupper(trim($deviceId));
    if (!hk_is_valid_device_id($deviceId)) {
        return ['ok' => false, 'code' => 'INVALID_DEVICE_ID', 'message' => 'Invalid Device ID format.', 'http' => 400];
    }

    $pepper = hk_get_server_pepper($pdo);
    $nowUtc = hk_now_utc();

    $stmt = $pdo->prepare('SELECT id, device_id, device_token_hash, status FROM devices WHERE device_id = ?');
    $stmt->execute([$deviceId]);
    $existing = $stmt->fetch();

    if (!$existing) {
        $newToken = bin2hex(random_bytes(32));
        $tokenHash = hk_hash_token($newToken, $pepper);
        $ins = $pdo->prepare(
            'INSERT INTO devices (device_id, device_token_hash, app_version, device_model, status, registered_at, last_seen_at)
             VALUES (?, ?, ?, ?, \'active\', ?, ?)'
        );
        $ins->execute([$deviceId, $tokenHash, substr($appVersion, 0, 32), substr($deviceModel, 0, 128), $nowUtc, $nowUtc]);
        return ['ok' => true, 'device_id' => $deviceId, 'device_token' => $newToken, 'is_new' => true];
    }

    if ($existing['status'] !== 'active') {
        return ['ok' => false, 'code' => 'DEVICE_BLOCKED', 'message' => 'This device has been blocked by administrator.', 'http' => 403];
    }

    // Re-issue only if token was explicitly cleared by admin during device reset/re-provision (`RESET_PENDING`)
    if ($existing['device_token_hash'] === 'RESET_PENDING') {
        $newToken = bin2hex(random_bytes(32));
        $tokenHash = hk_hash_token($newToken, $pepper);
        $upd = $pdo->prepare('UPDATE devices SET device_token_hash = ?, app_version = ?, device_model = ?, last_seen_at = ? WHERE id = ?');
        $upd->execute([$tokenHash, substr($appVersion, 0, 32), substr($deviceModel, 0, 128), $nowUtc, $existing['id']]);
        return ['ok' => true, 'device_id' => $deviceId, 'device_token' => $newToken, 'is_new' => false];
    }

    if ($suppliedToken === '') {
        return ['ok' => false, 'code' => 'DEVICE_AUTH_REQUIRED', 'message' => 'Device authentication credential required.', 'http' => 401];
    }

    $suppliedHash = hk_hash_token($suppliedToken, $pepper);
    if (!hash_equals($existing['device_token_hash'], $suppliedHash)) {
        return ['ok' => false, 'code' => 'DEVICE_AUTH_FAILED', 'message' => 'Device authentication credential is invalid.', 'http' => 401];
    }

    $upd = $pdo->prepare('UPDATE devices SET app_version = ?, device_model = ?, last_seen_at = ? WHERE id = ?');
    $upd->execute([substr($appVersion, 0, 32), substr($deviceModel, 0, 128), $nowUtc, $existing['id']]);

    return ['ok' => true, 'device_id' => $deviceId, 'device_token' => $suppliedToken, 'is_new' => false];
}

function hk_authenticate_device(PDO $pdo, string $deviceId, string $suppliedToken): array
{
    $deviceId = strtoupper(trim($deviceId));
    if (!hk_is_valid_device_id($deviceId) || trim($suppliedToken) === '') {
        return ['ok' => false, 'code' => 'UNAUTHORIZED', 'message' => 'Device credentials missing.', 'http' => 401];
    }
    $pepper = hk_get_server_pepper($pdo);
    $stmt = $pdo->prepare('SELECT id, device_id, device_token_hash, status FROM devices WHERE device_id = ?');
    $stmt->execute([$deviceId]);
    $row = $stmt->fetch();
    if (!$row) {
        return ['ok' => false, 'code' => 'DEVICE_NOT_REGISTERED', 'message' => 'Device is not registered.', 'http' => 401];
    }
    if ($row['status'] !== 'active') {
        return ['ok' => false, 'code' => 'DEVICE_BLOCKED', 'message' => 'Device is blocked.', 'http' => 403];
    }
    if (!hash_equals($row['device_token_hash'], hk_hash_token($suppliedToken, $pepper))) {
        return ['ok' => false, 'code' => 'DEVICE_AUTH_FAILED', 'message' => 'Invalid device token.', 'http' => 401];
    }
    $pdo->prepare('UPDATE devices SET last_seen_at = ? WHERE id = ?')->execute([hk_now_utc(), $row['id']]);
    return ['ok' => true, 'device_id' => $deviceId, 'device_token' => $suppliedToken];
}

/**
 * Evaluates a device's membership using authoritative server UTC time and expires stale rows.
 */
function hk_get_membership_status(PDO $pdo, string $deviceId): array
{
    $cfg = hk_load_config();
    $deviceId = strtoupper(trim($deviceId));
    $nowUtc = hk_now_utc();
    $nowTs = time();

    $stmt = $pdo->prepare('SELECT * FROM memberships WHERE device_id = ?');
    $stmt->execute([$deviceId]);
    $m = $stmt->fetch();

    if (!$m) {
        return [
            'device_id' => $deviceId,
            'is_premium' => false,
            'status' => 'free',
            'package_name' => 'Free Plan',
            'activated_at' => '',
            'expires_at' => '',
            'expires_at_epoch_ms' => 0,
            'remaining_days' => 0,
            'server_time' => hk_iso_utc($nowUtc),
            'offline_grace_hours' => $cfg['offline_grace_hours'],
            'message' => 'Free plan active',
        ];
    }

    $status = (string)$m['status'];
    $expTs = strtotime($m['expires_at'] . ' UTC') ?: 0;

    if ($status === 'active' && $expTs <= $nowTs) {
        $pdo->prepare("UPDATE memberships SET status = 'expired', last_verified_at = ? WHERE id = ?")
            ->execute([$nowUtc, $m['id']]);
        $status = 'expired';
    } else {
        $pdo->prepare('UPDATE memberships SET last_verified_at = ? WHERE id = ?')
            ->execute([$nowUtc, $m['id']]);
    }

    $isPremium = ($status === 'active' && $expTs > $nowTs);
    $remainingSeconds = $isPremium ? max(0, $expTs - $nowTs) : 0;
    $remainingDays = $isPremium ? (int)ceil($remainingSeconds / 86400) : 0;

    $msg = match ($status) {
        'active' => 'Premium membership active',
        'revoked' => ($m['revoke_reason'] !== '' ? 'Membership revoked: ' . $m['revoke_reason'] : 'Membership revoked by admin'),
        'expired' => 'Premium membership has expired',
        default => 'Free plan active',
    };

    return [
        'device_id' => $deviceId,
        'is_premium' => $isPremium,
        'status' => $status,
        'package_name' => (string)$m['package_name'],
        'activated_at' => hk_iso_utc((string)$m['activated_at']),
        'expires_at' => hk_iso_utc((string)$m['expires_at']),
        'expires_at_epoch_ms' => $expTs * 1000,
        'remaining_days' => $remainingDays,
        'server_time' => hk_iso_utc($nowUtc),
        'offline_grace_hours' => $cfg['offline_grace_hours'],
        'message' => $msg,
    ];
}

function hk_check_rate_limit(PDO $pdo, string $rateKey): array
{
    $cfg = hk_load_config();
    $maxAttempts = $cfg['rate_limit_max_attempts'];
    $windowSec = $cfg['rate_limit_window_seconds'];
    $nowTs = time();

    $stmt = $pdo->prepare('SELECT id, attempts, window_started_at, locked_until FROM activation_rate_limits WHERE rate_key = ?');
    $stmt->execute([$rateKey]);
    $row = $stmt->fetch();
    if (!$row) {
        return ['allowed' => true];
    }

    if (!empty($row['locked_until'])) {
        $lockedTs = strtotime($row['locked_until'] . ' UTC') ?: 0;
        if ($lockedTs > $nowTs) {
            return [
                'allowed' => false,
                'retry_after' => $lockedTs - $nowTs,
                'message' => 'Too many invalid activation attempts. Please wait a few minutes before retrying.',
            ];
        }
    }

    $winTs = strtotime($row['window_started_at'] . ' UTC') ?: 0;
    if (($nowTs - $winTs) > $windowSec) {
        $pdo->prepare('DELETE FROM activation_rate_limits WHERE id = ?')->execute([$row['id']]);
        return ['allowed' => true];
    }

    if ((int)$row['attempts'] >= $maxAttempts) {
        $lockUntil = gmdate('Y-m-d H:i:s', $nowTs + $windowSec);
        $pdo->prepare('UPDATE activation_rate_limits SET locked_until = ? WHERE id = ?')->execute([$lockUntil, $row['id']]);
        return [
            'allowed' => false,
            'retry_after' => $windowSec,
            'message' => 'Too many failed activation attempts. Please try again later.',
        ];
    }

    return ['allowed' => true];
}

function hk_record_failed_attempt(PDO $pdo, string $rateKey): void
{
    $cfg = hk_load_config();
    $windowSec = $cfg['rate_limit_window_seconds'];
    $maxAttempts = $cfg['rate_limit_max_attempts'];
    $nowUtc = hk_now_utc();
    $nowTs = time();

    $stmt = $pdo->prepare('SELECT id, attempts, window_started_at FROM activation_rate_limits WHERE rate_key = ?');
    $stmt->execute([$rateKey]);
    $row = $stmt->fetch();

    if (!$row) {
        $pdo->prepare('INSERT INTO activation_rate_limits (rate_key, attempts, window_started_at) VALUES (?, 1, ?)')
            ->execute([$rateKey, $nowUtc]);
        return;
    }

    $winTs = strtotime($row['window_started_at'] . ' UTC') ?: 0;
    if (($nowTs - $winTs) > $windowSec) {
        $pdo->prepare('UPDATE activation_rate_limits SET attempts = 1, window_started_at = ?, locked_until = NULL WHERE id = ?')
            ->execute([$nowUtc, $row['id']]);
        return;
    }

    $nextAttempts = (int)$row['attempts'] + 1;
    $lockUntil = ($nextAttempts >= $maxAttempts) ? gmdate('Y-m-d H:i:s', $nowTs + $windowSec) : null;
    $pdo->prepare('UPDATE activation_rate_limits SET attempts = ?, locked_until = ? WHERE id = ?')
        ->execute([$nextAttempts, $lockUntil, $row['id']]);
}

function hk_clear_rate_limit(PDO $pdo, string $rateKey): void
{
    $pdo->prepare('DELETE FROM activation_rate_limits WHERE rate_key = ?')->execute([$rateKey]);
}

/**
 * Atomically redeems an activation key (`HK-VPN-XXXXXX`) bound to `device_id`.
 */
function hk_redeem_activation_key(PDO $pdo, string $deviceId, string $rawKey, string $ipAddress = ''): array
{
    $deviceId = strtoupper(trim($deviceId));
    $normalizedKey = hk_normalize_key($rawKey);

    $devRateKey = 'dev:' . $deviceId;
    $ipRateKey = 'ip:' . ($ipAddress !== '' ? $ipAddress : 'unknown');

    foreach ([$devRateKey, $ipRateKey] as $rk) {
        $limit = hk_check_rate_limit($pdo, $rk);
        if (!$limit['allowed']) {
            return ['ok' => false, 'code' => 'RATE_LIMITED', 'message' => $limit['message'], 'http' => 429];
        }
    }

    if (!hk_is_valid_key_format($normalizedKey)) {
        hk_record_failed_attempt($pdo, $devRateKey);
        hk_record_failed_attempt($pdo, $ipRateKey);
        return ['ok' => false, 'code' => 'INVALID_KEY_FORMAT', 'message' => 'Invalid activation key format. Use HK-VPN-XXXXXX.', 'http' => 400];
    }

    $pepper = hk_get_server_pepper($pdo);
    $keyHash = hk_hash_key($normalizedKey, $pepper);

    $pdo->beginTransaction();
    try {
        $keyStmt = $pdo->prepare(
            'SELECT ak.*, pp.name AS package_name
             FROM activation_keys ak
             JOIN premium_packages pp ON pp.id = ak.package_id
             WHERE ak.key_hash = ?
             FOR UPDATE'
        );
        $keyStmt->execute([$keyHash]);
        $keyRow = $keyStmt->fetch();

        if (!$keyRow) {
            $pdo->rollBack();
            hk_record_failed_attempt($pdo, $devRateKey);
            hk_record_failed_attempt($pdo, $ipRateKey);
            return ['ok' => false, 'code' => 'INVALID_KEY', 'message' => 'Activation key not found or invalid.', 'http' => 404];
        }

        if ($keyRow['status'] === 'revoked') {
            $pdo->rollBack();
            return ['ok' => false, 'code' => 'KEY_REVOKED', 'message' => 'This activation key has been revoked.', 'http' => 403];
        }

        if ($keyRow['status'] === 'used' || !empty($keyRow['redeemed_device_id'])) {
            $pdo->rollBack();
            $code = ($keyRow['redeemed_device_id'] !== '' && $keyRow['redeemed_device_id'] !== $deviceId)
                ? 'KEY_BOUND_OTHER_DEVICE'
                : 'KEY_ALREADY_USED';
            $msg = $code === 'KEY_BOUND_OTHER_DEVICE'
                ? 'This activation key has already been used on another device.'
                : 'This activation key has already been redeemed.';
            return ['ok' => false, 'code' => $code, 'message' => $msg, 'http' => 409];
        }

        if ($keyRow['status'] !== 'unused') {
            $pdo->rollBack();
            return ['ok' => false, 'code' => 'KEY_EXPIRED', 'message' => 'This activation key is no longer valid.', 'http' => 409];
        }

        if (!empty($keyRow['bound_device_id']) && strtoupper((string)$keyRow['bound_device_id']) !== $deviceId) {
            $pdo->rollBack();
            return ['ok' => false, 'code' => 'DEVICE_ID_MISMATCH', 'message' => 'Device ID mismatch: this key is restricted to another Device ID.', 'http' => 403];
        }

        // Lock existing membership for this device if any
        $memStmt = $pdo->prepare('SELECT * FROM memberships WHERE device_id = ? FOR UPDATE');
        $memStmt->execute([$deviceId]);
        $existingMem = $memStmt->fetch();

        $nowTs = time();
        $nowUtc = gmdate('Y-m-d H:i:s', $nowTs);
        $durationDays = max(1, (int)$keyRow['duration_days']);

        $isRenewal = false;
        $baseTs = $nowTs;
        $activatedAt = $nowUtc;

        if ($existingMem && $existingMem['status'] === 'active') {
            $currentExpTs = strtotime((string)$existingMem['expires_at'] . ' UTC') ?: 0;
            if ($currentExpTs > $nowTs) {
                $baseTs = $currentExpTs;
                $activatedAt = (string)$existingMem['activated_at'];
                $isRenewal = true;
            }
        }

        $newExpiresTs = $baseTs + ($durationDays * 86400);
        $newExpiresUtc = gmdate('Y-m-d H:i:s', $newExpiresTs);

        // Consume key atomically (enforce single-use in SQL WHERE guard as belt-and-suspenders)
        $consume = $pdo->prepare(
            "UPDATE activation_keys
             SET status = 'used', redeemed_at = ?, redeemed_device_id = ?, bound_device_id = ?
             WHERE id = ? AND status = 'unused'"
        );
        $consume->execute([$nowUtc, $deviceId, $deviceId, $keyRow['id']]);
        if ($consume->rowCount() !== 1) {
            throw new RuntimeException('Concurrent activation conflict detected.');
        }

        if ($existingMem) {
            $updMem = $pdo->prepare(
                "UPDATE memberships
                 SET package_id = ?, package_name = ?, activation_key_id = ?, status = 'active',
                     activated_at = ?, expires_at = ?, last_verified_at = ?, revoked_at = NULL, revoke_reason = ''
                 WHERE id = ?"
            );
            $updMem->execute([
                $keyRow['package_id'],
                $keyRow['package_name'],
                $keyRow['id'],
                $activatedAt,
                $newExpiresUtc,
                $nowUtc,
                $existingMem['id'],
            ]);
        } else {
            $insMem = $pdo->prepare(
                "INSERT INTO memberships (device_id, package_id, package_name, activation_key_id, status, activated_at, expires_at, last_verified_at)
                 VALUES (?, ?, ?, ?, 'active', ?, ?, ?)"
            );
            $insMem->execute([
                $deviceId,
                $keyRow['package_id'],
                $keyRow['package_name'],
                $keyRow['id'],
                $activatedAt,
                $newExpiresUtc,
                $nowUtc,
            ]);
        }

        // Record sale
        $saleIns = $pdo->prepare(
            'INSERT INTO sales_records (activation_key_id, package_id, package_name, duration_days, amount_mmk, device_id, sale_type, recorded_at)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?)'
        );
        $saleIns->execute([
            $keyRow['id'],
            $keyRow['package_id'],
            $keyRow['package_name'],
            $durationDays,
            (int)$keyRow['price_mmk'],
            $deviceId,
            $isRenewal ? 'renewal' : 'activation',
            $nowUtc,
        ]);

        $pdo->commit();
    } catch (Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        throw $e;
    }

    hk_clear_rate_limit($pdo, $devRateKey);
    hk_clear_rate_limit($pdo, $ipRateKey);

    $statusPayload = hk_get_membership_status($pdo, $deviceId);
    $statusPayload['message'] = $isRenewal
        ? sprintf('Premium extended by %d days!', $durationDays)
        : sprintf('Premium activated (%s)!', (string)$keyRow['package_name']);

    return [
        'ok' => true,
        'code' => 'ACTIVATED',
        'message' => $statusPayload['message'],
        'membership' => $statusPayload,
        'http' => 200,
    ];
}

function hk_extend_membership(PDO $pdo, string $deviceId, int $extraDays, string $adminUser, string $ipAddress = ''): void
{
    $deviceId = strtoupper(trim($deviceId));
    $extraDays = max(1, min(3650, $extraDays));
    $nowTs = time();
    $nowUtc = gmdate('Y-m-d H:i:s', $nowTs);

    $pdo->beginTransaction();
    try {
        $stmt = $pdo->prepare('SELECT * FROM memberships WHERE device_id = ? FOR UPDATE');
        $stmt->execute([$deviceId]);
        $m = $stmt->fetch();
        if (!$m) {
            $newExp = gmdate('Y-m-d H:i:s', $nowTs + ($extraDays * 86400));
            $pdo->prepare(
                "INSERT INTO memberships (device_id, package_id, package_name, status, activated_at, expires_at, last_verified_at)
                 VALUES (?, NULL, ?, 'active', ?, ?, ?)"
            )->execute([$deviceId, "Admin Grant ($extraDays Days)", $nowUtc, $newExp, $nowUtc]);
        } else {
            $curExp = strtotime((string)$m['expires_at'] . ' UTC') ?: 0;
            $base = ($m['status'] === 'active' && $curExp > $nowTs) ? $curExp : $nowTs;
            $newExp = gmdate('Y-m-d H:i:s', $base + ($extraDays * 86400));
            $pdo->prepare(
                "UPDATE memberships SET status = 'active', expires_at = ?, last_verified_at = ?, revoked_at = NULL, revoke_reason = '' WHERE id = ?"
            )->execute([$newExp, $nowUtc, $m['id']]);
        }

        hk_log_admin_activity($pdo, $adminUser, 'EXTEND_MEMBERSHIP', 'membership', $deviceId, "Added +{$extraDays} days", $ipAddress);
        $pdo->commit();
    } catch (Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        throw $e;
    }
}

function hk_revoke_membership(PDO $pdo, string $deviceId, string $reason, string $adminUser, string $ipAddress = ''): void
{
    $deviceId = strtoupper(trim($deviceId));
    $nowUtc = hk_now_utc();
    $pdo->beginTransaction();
    try {
        $pdo->prepare(
            "UPDATE memberships SET status = 'revoked', revoked_at = ?, revoke_reason = ?, last_verified_at = ? WHERE device_id = ?"
        )->execute([$nowUtc, trim($reason), $nowUtc, $deviceId]);

        $pdo->prepare(
            "UPDATE activation_keys SET status = 'revoked', revoked_at = ? WHERE redeemed_device_id = ?"
        )->execute([$nowUtc, $deviceId]);

        hk_log_admin_activity($pdo, $adminUser, 'REVOKE_MEMBERSHIP', 'membership', $deviceId, trim($reason), $ipAddress);
        $pdo->commit();
    } catch (Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        throw $e;
    }
}

function hk_revoke_key_by_id(PDO $pdo, int $keyId, string $adminUser, string $ipAddress = ''): void
{
    $nowUtc = hk_now_utc();
    $pdo->beginTransaction();
    try {
        $stmt = $pdo->prepare('SELECT key_code, redeemed_device_id FROM activation_keys WHERE id = ? FOR UPDATE');
        $stmt->execute([$keyId]);
        $row = $stmt->fetch();
        if ($row) {
            $pdo->prepare("UPDATE activation_keys SET status = 'revoked', revoked_at = ? WHERE id = ?")
                ->execute([$nowUtc, $keyId]);
            if (!empty($row['redeemed_device_id'])) {
                $pdo->prepare("UPDATE memberships SET status = 'revoked', revoked_at = ?, revoke_reason = 'Key revoked by admin' WHERE device_id = ?")
                    ->execute([$nowUtc, $row['redeemed_device_id']]);
            }
            hk_log_admin_activity($pdo, $adminUser, 'REVOKE_KEY', 'activation_key', (string)$row['key_code'], 'Key revoked', $ipAddress);
        }
        $pdo->commit();
    } catch (Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        throw $e;
    }
}

/**
 * Transfers/resets a membership or bound key from old Device ID to a new Device ID (or clears binding).
 */
function hk_reset_or_transfer_device(
    PDO $pdo,
    string $oldDeviceId,
    string $newDeviceId,
    string $adminUser,
    string $ipAddress = ''
): void {
    $oldDeviceId = strtoupper(trim($oldDeviceId));
    $newDeviceId = strtoupper(trim($newDeviceId));
    if (!hk_is_valid_device_id($oldDeviceId)) {
        throw new InvalidArgumentException('Source Device ID is invalid.');
    }
    if ($newDeviceId !== '' && !hk_is_valid_device_id($newDeviceId)) {
        throw new InvalidArgumentException('Target Device ID is invalid (must start with HK-).');
    }

    $nowUtc = hk_now_utc();
    $pdo->beginTransaction();
    try {
        if ($newDeviceId === '' || $newDeviceId === $oldDeviceId) {
            // Re-auth reset: forces device re-provision while keeping same device ID or detaches unused key
            $pdo->prepare("UPDATE devices SET device_token_hash = 'RESET_PENDING', last_seen_at = ? WHERE device_id = ?")
                ->execute([$nowUtc, $oldDeviceId]);
            hk_log_admin_activity($pdo, $adminUser, 'RESET_DEVICE_TOKEN', 'device', $oldDeviceId, 'Token cleared for re-provisioning', $ipAddress);
        } else {
            // Transfer membership & key ownership to the new Device ID
            $pdo->prepare('DELETE FROM memberships WHERE device_id = ?')->execute([$newDeviceId]);
            $pdo->prepare('UPDATE memberships SET device_id = ?, last_verified_at = ? WHERE device_id = ?')
                ->execute([$newDeviceId, $nowUtc, $oldDeviceId]);
            $pdo->prepare('UPDATE activation_keys SET redeemed_device_id = ?, bound_device_id = ? WHERE redeemed_device_id = ? OR bound_device_id = ?')
                ->execute([$newDeviceId, $newDeviceId, $oldDeviceId, $oldDeviceId]);
            $pdo->prepare('UPDATE sales_records SET device_id = ? WHERE device_id = ?')
                ->execute([$newDeviceId, $oldDeviceId]);
            hk_log_admin_activity($pdo, $adminUser, 'TRANSFER_DEVICE_ID', 'membership', $oldDeviceId, 'Transferred to ' . $newDeviceId, $ipAddress);
        }
        $pdo->commit();
    } catch (Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        throw $e;
    }
}

function hk_log_admin_activity(
    PDO $pdo,
    string $adminUser,
    string $action,
    string $targetType,
    string $targetId,
    string $details = '',
    string $ipAddress = ''
): void {
    $stmt = $pdo->prepare(
        'INSERT INTO admin_activity_logs (admin_user, action, target_type, target_id, details, ip_address, created_at)
         VALUES (?, ?, ?, ?, ?, ?, ?)'
    );
    $stmt->execute([$adminUser, $action, $targetType, $targetId, $details, $ipAddress, hk_now_utc()]);
}

function hk_xor_encode_envelope(array $payloadData, string $secretKey): array
{
    $json = json_encode($payloadData, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    if ($json === false) {
        throw new RuntimeException('Failed to serialize API payload.');
    }
    $keyLen = strlen($secretKey);
    $out = '';
    $len = strlen($json);
    for ($i = 0; $i < $len; $i++) {
        $out .= chr(ord($json[$i]) ^ ord($secretKey[$i % $keyLen]));
    }
    return ['v' => 1, 'payload' => base64_encode($out)];
}

/**
 * Encrypts Premium server payloads per-request using AES-256-GCM keyed with SHA-256(deviceToken).
 */
function hk_encrypt_for_device(array $payloadData, string $deviceToken): array
{
    $json = json_encode($payloadData, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    if ($json === false) {
        throw new RuntimeException('Failed to serialize Premium server payload.');
    }
    $key = hash('sha256', $deviceToken, true);
    $iv = random_bytes(12);
    $tag = '';
    $cipher = openssl_encrypt($json, 'aes-256-gcm', $key, OPENSSL_RAW_DATA, $iv, $tag, '', 16);
    if ($cipher === false) {
        throw new RuntimeException('Failed to encrypt Premium server payload.');
    }
    return [
        'v' => 2,
        'alg' => 'AES-256-GCM',
        'iv' => base64_encode($iv),
        // Concatenate ciphertext + 16-byte GCM tag for standard Java/Kotlin AES/GCM/NoPadding
        'ciphertext' => base64_encode($cipher . $tag),
    ];
}
