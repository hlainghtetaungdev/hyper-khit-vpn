<?php
declare(strict_types=1);

require_once __DIR__ . '/lib_premium.php';

header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store, no-cache, must-revalidate, max-age=0');
header('Pragma: no-cache');
header('X-Content-Type-Options: nosniff');

function hk_json_response(array $data, int $statusCode = 200): void
{
    http_response_code($statusCode);
    echo json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

function hk_read_request_body(): array
{
    $raw = file_get_contents('php://input');
    if (is_string($raw) && trim($raw) !== '') {
        $decoded = json_decode($raw, true);
        if (is_array($decoded)) {
            return $decoded;
        }
    }
    return $_POST;
}

function hk_header_or_body(string $headerName, string $bodyKey, array $body): string
{
    $serverKey = 'HTTP_' . strtoupper(str_replace('-', '_', $headerName));
    if (!empty($_SERVER[$serverKey])) {
        return trim((string)$_SERVER[$serverKey]);
    }
    if (isset($body[$bodyKey])) {
        return trim((string)$body[$bodyKey]);
    }
    return '';
}

try {
    $pdo = hk_get_pdo();
    $cfg = hk_load_config();
    $clientIp = (string)($_SERVER['REMOTE_ADDR'] ?? '');

    $body = ($_SERVER['REQUEST_METHOD'] === 'POST') ? hk_read_request_body() : [];
    $action = trim((string)($_GET['action'] ?? ($body['action'] ?? '')));
    $view = trim((string)($_GET['view'] ?? ''));

    // ---------------------------------------------------------
    // 1. Authenticated Device & Premium JSON API Endpoints
    // ---------------------------------------------------------
    if ($action !== '') {
        $deviceId = hk_header_or_body('X-Device-Id', 'device_id', $body);
        $deviceToken = hk_header_or_body('X-Device-Token', 'device_token', $body);
        $appVersion = trim((string)($body['app_version'] ?? ''));
        $deviceModel = trim((string)($body['device_model'] ?? ''));

        if ($action === 'register_device') {
            $res = hk_register_or_auth_device($pdo, $deviceId, $deviceToken, $appVersion, $deviceModel);
            if (!$res['ok']) {
                hk_json_response(['status' => 'error', 'code' => $res['code'], 'message' => $res['message']], (int)$res['http']);
            }
            $membership = hk_get_membership_status($pdo, $res['device_id']);
            hk_json_response([
                'status' => 'success',
                'device_id' => $res['device_id'],
                'device_token' => $res['device_token'],
                'membership' => $membership,
            ]);
        }

        $auth = hk_authenticate_device($pdo, $deviceId, $deviceToken);
        if (!$auth['ok']) {
            hk_json_response(['status' => 'error', 'code' => $auth['code'], 'message' => $auth['message']], (int)$auth['http']);
        }
        $authedDeviceId = $auth['device_id'];

        if ($action === 'membership_status') {
            $membership = hk_get_membership_status($pdo, $authedDeviceId);
            hk_json_response([
                'status' => 'success',
                'membership' => $membership,
            ]);
        }

        if ($action === 'activate_premium') {
            $activationKey = trim((string)($body['activation_key'] ?? ($body['key'] ?? '')));
            $res = hk_redeem_activation_key($pdo, $authedDeviceId, $activationKey, $clientIp);
            if (!$res['ok']) {
                hk_json_response([
                    'status' => 'error',
                    'code' => $res['code'],
                    'message' => $res['message'],
                    'membership' => hk_get_membership_status($pdo, $authedDeviceId),
                ], (int)$res['http']);
            }
            hk_json_response([
                'status' => 'success',
                'code' => $res['code'],
                'message' => $res['message'],
                'membership' => $res['membership'],
            ]);
        }

        if ($action === 'premium_servers') {
            $membership = hk_get_membership_status($pdo, $authedDeviceId);
            if (!$membership['is_premium']) {
                hk_json_response([
                    'status' => 'error',
                    'code' => $membership['status'] === 'revoked' ? 'MEMBERSHIP_REVOKED' : 'MEMBERSHIP_REQUIRED',
                    'message' => $membership['message'],
                    'membership' => $membership,
                ], 403);
            }

            $stmt = $pdo->query(
                "SELECT id, name, protocol, country, raw_uri, host, port, username, password, payload,
                        priority, recommended, tag, maintenance, updated_at
                 FROM servers
                 WHERE is_active = 1 AND access_tier = 'premium'
                 ORDER BY priority DESC, id ASC"
            );
            $premiumServers = $stmt ? $stmt->fetchAll() : [];
            foreach ($premiumServers as &$row) {
                $row['id'] = (string)$row['id'];
                $row['port'] = (int)$row['port'];
                $row['priority'] = (int)$row['priority'];
                $row['recommended'] = (int)$row['recommended'];
                $row['maintenance'] = (int)$row['maintenance'];
                $row['access_tier'] = 'premium';
            }
            unset($row);

            $envelope = hk_encrypt_for_device([
                'servers' => $premiumServers,
                'membership' => $membership,
                'issued_at' => hk_iso_utc(hk_now_utc()),
            ], $auth['device_token']);

            hk_json_response([
                'status' => 'success',
                'membership' => $membership,
                'encrypted' => $envelope,
            ]);
        }

        hk_json_response(['status' => 'error', 'code' => 'UNKNOWN_ACTION', 'message' => 'Unknown API action.'], 400);
    }

    // ---------------------------------------------------------
    // 2. Shared Settings & Notices
    // ---------------------------------------------------------
    $settings = hk_get_all_settings($pdo);
    $notifStmt = $pdo->query("SELECT * FROM notifications WHERE is_active = 1 ORDER BY id DESC");
    $allNotices = $notifStmt ? $notifStmt->fetchAll() : [];
    $inbox = [];
    $popup = null;
    foreach ($allNotices as $n) {
        if ($n['notice_type'] === 'popup' && $popup === null) {
            $popup = $n;
        } else {
            $inbox[] = $n;
        }
    }
    $legacyNotif = $inbox[0] ?? $popup;

    // ---------------------------------------------------------
    // 3. Public Metadata View (?view=public) — NEVER returns secrets/credentials
    // ---------------------------------------------------------
    if ($view === 'public') {
        $srvStmt = $pdo->query(
            "SELECT id, name, protocol, country, access_tier, priority, recommended, tag, maintenance, updated_at
             FROM servers
             WHERE is_active = 1
             ORDER BY priority DESC, id ASC"
        );
        $publicServers = [];
        if ($srvStmt !== false) {
            foreach ($srvStmt->fetchAll() as $row) {
                $isPrem = ($row['access_tier'] === 'premium');
                $publicServers[] = [
                    'id' => (string)$row['id'],
                    'name' => (string)$row['name'],
                    'protocol' => (string)$row['protocol'],
                    'country' => (string)$row['country'],
                    'access_tier' => $isPrem ? 'premium' : 'free',
                    'locked' => $isPrem,
                    'priority' => (int)$row['priority'],
                    'recommended' => (int)$row['recommended'],
                    'tag' => (string)$row['tag'],
                    'maintenance' => (int)$row['maintenance'],
                    'updated_at' => (string)$row['updated_at'],
                ];
            }
        }

        hk_json_response([
            'status' => 'success',
            'settings' => $settings,
            'notification' => $legacyNotif,
            'inbox' => $inbox,
            'popup' => $popup,
            'servers' => $publicServers,
        ]);
    }

    // ---------------------------------------------------------
    // 4. Legacy Encrypted Free Server API (Strictly Free tier ONLY)
    // ---------------------------------------------------------
    $freeStmt = $pdo->query(
        "SELECT id, name, protocol, country, raw_uri, host, port, username, password, payload,
                priority, recommended, tag, maintenance, updated_at
         FROM servers
         WHERE is_active = 1 AND access_tier = 'free'
         ORDER BY priority DESC, id ASC"
    );
    $freeServers = [];
    if ($freeStmt !== false) {
        foreach ($freeStmt->fetchAll() as $row) {
            $row['id'] = (string)$row['id'];
            $row['port'] = (int)$row['port'];
            $row['priority'] = (int)$row['priority'];
            $row['recommended'] = (int)$row['recommended'];
            $row['maintenance'] = (int)$row['maintenance'];
            $row['access_tier'] = 'free';
            $freeServers[] = $row;
        }
    }

    $payload = hk_xor_encode_envelope([
        'servers' => $freeServers,
        'notification' => $legacyNotif,
        'inbox' => $inbox,
        'popup' => $popup,
        'settings' => $settings,
    ], $cfg['api_xor_secret']);

    hk_json_response($payload);
} catch (Throwable $e) {
    error_log('HyperKhit API error: ' . $e->getMessage());
    hk_json_response([
        'status' => 'error',
        'code' => 'SERVER_ERROR',
        'message' => 'Internal server error.',
    ], 500);
}
