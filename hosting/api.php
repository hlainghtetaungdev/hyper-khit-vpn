<?php
declare(strict_types=1);

require_once __DIR__ . '/db.php';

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

try {
    $pdo = hk_get_pdo();
    $cfg = hk_load_config();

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

    $srvStmt = $pdo->query(
        "SELECT id, name, protocol, country, raw_uri, host, port, username, password, payload,
                priority, recommended, tag, maintenance, updated_at
         FROM servers
         WHERE is_active = 1
         ORDER BY priority DESC, id ASC"
    );
    $servers = [];
    if ($srvStmt !== false) {
        foreach ($srvStmt->fetchAll() as $row) {
            $row['id'] = (string)$row['id'];
            $row['port'] = (int)$row['port'];
            $row['priority'] = (int)$row['priority'];
            $row['recommended'] = (int)$row['recommended'];
            $row['maintenance'] = (int)$row['maintenance'];
            $servers[] = $row;
        }
    }

    $payload = hk_xor_encode_envelope([
        'servers' => $servers,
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
