<?php
declare(strict_types=1);

require_once __DIR__ . '/lib_premium.php';

ini_set('session.use_strict_mode', '1');
session_set_cookie_params([
    'httponly' => true,
    'samesite' => 'Strict',
    'secure' => (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off'),
]);
session_start();

if (empty($_SESSION['hk_csrf'])) {
    $_SESSION['hk_csrf'] = bin2hex(random_bytes(32));
}

function hk_h(?string $val): string
{
    return htmlspecialchars((string)$val, ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8');
}

function hk_require_csrf(): void
{
    $token = (string)($_POST['csrf_token'] ?? '');
    if ($token === '' || !hash_equals((string)$_SESSION['hk_csrf'], $token)) {
        http_response_code(403);
        exit('Invalid CSRF security token.');
    }
}

$cfg = hk_load_config();
$clientIp = (string)($_SERVER['REMOTE_ADDR'] ?? '');
$errorMsg = '';
$flashMsg = '';
$newlyGeneratedKeys = [];

try {
    $pdo = hk_get_pdo();
} catch (Throwable $e) {
    http_response_code(500);
    echo '<!doctype html><html><body style="font-family:sans-serif;padding:32px;max-width:640px;margin:auto">'
        . '<h2>Hyper Khit Admin Setup Needed</h2><p>' . hk_h($e->getMessage()) . '</p></body></html>';
    exit;
}

// Determine configured Admin Password Hash (env/config OR DB setup)
$adminHash = $cfg['admin_password_hash'];
$adminUserConfigured = $cfg['admin_user'];
if ($adminHash === '') {
    $st = $pdo->prepare("SELECT setting_value FROM settings WHERE setting_key = 'admin_password_hash'");
    $st->execute();
    $adminHash = (string)($st->fetchColumn() ?: '');

    $su = $pdo->prepare("SELECT setting_value FROM settings WHERE setting_key = 'admin_username'");
    $su->execute();
    $dbUser = (string)($su->fetchColumn() ?: '');
    if ($dbUser !== '') {
        $adminUserConfigured = $dbUser;
    }
}

// First-run administrator initialization (avoids hardcoded passwords)
if ($adminHash === '') {
    if ($_SERVER['REQUEST_METHOD'] === 'POST' && ($_POST['admin_action'] ?? '') === 'setup_admin') {
        hk_require_csrf();
        $newUser = trim((string)($_POST['username'] ?? 'admin'));
        $newPass = (string)($_POST['password'] ?? '');
        if (strlen($newPass) < 8 || $newUser === '') {
            $errorMsg = 'Username is required and password must be at least 8 characters.';
        } else {
            $hashed = password_hash($newPass, PASSWORD_DEFAULT);
            $pdo->prepare("INSERT INTO settings (setting_key, setting_value) VALUES ('admin_username', ?) ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value)")->execute([$newUser]);
            $pdo->prepare("INSERT INTO settings (setting_key, setting_value) VALUES ('admin_password_hash', ?) ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value)")->execute([$hashed]);
            $_SESSION['hk_admin_user'] = $newUser;
            hk_log_admin_activity($pdo, $newUser, 'ADMIN_SETUP', 'admin', $newUser, 'Initialized admin credentials', $clientIp);
            header('Location: admin.php');
            exit;
        }
    }
    ?>
    <!doctype html>
    <html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
    <title>Hyper Khit VPN — Initial Admin Setup</title>
    <style>body{font-family:system-ui,sans-serif;background:#f4f6fb;color:#111b35;display:grid;place-items:center;min-height:100vh;margin:0;padding:16px}.card{background:#fff;border:1px solid #e3e8f2;border-radius:20px;padding:28px;max-width:420px;width:100%;box-shadow:0 12px 32px #14204e12}input,button{width:100%;padding:12px;border-radius:12px;border:1px solid #d7dfef;margin-top:8px;box-sizing:border-box}button{background:#0000ff;color:#fff;font-weight:700;border:0;cursor:pointer;margin-top:16px}.err{background:#fee2e2;color:#b91c1c;padding:10px;border-radius:10px;margin:10px 0;font-size:13px}</style>
    </head><body><form class="card" method="post">
    <h2>Hyper Khit Admin Setup</h2><p style="font-size:13px;color:#47536e">Create your administrator login to unlock the dashboard.</p>
    <?php if ($errorMsg !== ''): ?><div class="err"><?= hk_h($errorMsg) ?></div><?php endif; ?>
    <input type="hidden" name="csrf_token" value="<?= hk_h($_SESSION['hk_csrf']) ?>">
    <input type="hidden" name="admin_action" value="setup_admin">
    <label>Admin Username<input name="username" value="admin" required></label>
    <label style="display:block;margin-top:12px">Password (min 8 chars)<input type="password" name="password" minlength="8" required></label>
    <button type="submit">Save &amp; Continue</button>
    </form></body></html>
    <?php
    exit;
}

// Handle Logout
if (($_GET['logout'] ?? '') === '1') {
    session_destroy();
    header('Location: admin.php');
    exit;
}

// Handle Login
if (empty($_SESSION['hk_admin_user'])) {
    if ($_SERVER['REQUEST_METHOD'] === 'POST' && ($_POST['admin_action'] ?? '') === 'login') {
        hk_require_csrf();
        $user = trim((string)($_POST['username'] ?? ''));
        $pass = (string)($_POST['password'] ?? '');
        if (hash_equals($adminUserConfigured, $user) && password_verify($pass, $adminHash)) {
            session_regenerate_id(true);
            $_SESSION['hk_admin_user'] = $user;
            header('Location: admin.php');
            exit;
        }
        $errorMsg = 'Invalid administrator username or password.';
    }
    ?>
    <!doctype html>
    <html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
    <title>Hyper Khit VPN Admin Login</title>
    <style>body{font-family:system-ui,sans-serif;background:#f4f6fb;color:#111b35;display:grid;place-items:center;min-height:100vh;margin:0;padding:16px}.card{background:#fff;border:1px solid #e3e8f2;border-radius:20px;padding:28px;max-width:400px;width:100%;box-shadow:0 12px 32px #14204e12}input,button{width:100%;padding:12px;border-radius:12px;border:1px solid #d7dfef;margin-top:8px;box-sizing:border-box}button{background:#0000ff;color:#fff;font-weight:700;border:0;cursor:pointer;margin-top:16px}.err{background:#fee2e2;color:#b91c1c;padding:10px;border-radius:10px;margin:10px 0;font-size:13px}</style>
    </head><body><form class="card" method="post">
    <h2>Hyper Khit Admin</h2><p style="font-size:13px;color:#47536e">Sign in to manage servers, keys, memberships, and notices.</p>
    <?php if ($errorMsg !== ''): ?><div class="err"><?= hk_h($errorMsg) ?></div><?php endif; ?>
    <input type="hidden" name="csrf_token" value="<?= hk_h($_SESSION['hk_csrf']) ?>">
    <input type="hidden" name="admin_action" value="login">
    <label>Username<input name="username" required autocomplete="username"></label>
    <label style="display:block;margin-top:12px">Password<input type="password" name="password" required autocomplete="current-password"></label>
    <button type="submit">Sign In</button>
    </form></body></html>
    <?php
    exit;
}

$adminUser = (string)$_SESSION['hk_admin_user'];
$activeTab = (string)($_GET['tab'] ?? 'premium');
$keyFilter = (string)($_GET['filter'] ?? 'all');
$searchQuery = trim((string)($_GET['q'] ?? ''));

// Handle Key Exports (CSV / TXT)
if (isset($_GET['export']) && in_array($_GET['export'], ['csv', 'txt'], true)) {
    $expFilter = (string)($_GET['filter'] ?? 'unused');
    $sql = 'SELECT ak.key_code, pp.name AS package_name, ak.duration_days, ak.price_mmk, ak.status, ak.bound_device_id, ak.redeemed_device_id, ak.created_at
            FROM activation_keys ak JOIN premium_packages pp ON pp.id = ak.package_id';
    $params = [];
    if (in_array($expFilter, ['unused', 'used', 'revoked', 'expired'], true)) {
        $sql .= ' WHERE ak.status = ?';
        $params[] = $expFilter;
    }
    $sql .= ' ORDER BY ak.id DESC LIMIT 2000';
    $st = $pdo->prepare($sql);
    $st->execute($params);
    $rows = $st->fetchAll();

    hk_log_admin_activity($pdo, $adminUser, 'EXPORT_KEYS', 'activation_keys', $expFilter, 'Format=' . $_GET['export'] . ' Rows=' . count($rows), $clientIp);

    if ($_GET['export'] === 'csv') {
        header('Content-Type: text/csv; charset=utf-8');
        header('Content-Disposition: attachment; filename="hyperkhit-keys-' . $expFilter . '.csv"');
        $out = fopen('php://output', 'w');
        fputcsv($out, ['Key Code', 'Package', 'Days', 'Price MMK', 'Status', 'Bound Device', 'Redeemed Device', 'Created At (UTC)']);
        foreach ($rows as $r) {
            fputcsv($out, [$r['key_code'], $r['package_name'], $r['duration_days'], $r['price_mmk'], $r['status'], $r['bound_device_id'], $r['redeemed_device_id'], $r['created_at']]);
        }
        fclose($out);
        exit;
    }

    header('Content-Type: text/plain; charset=utf-8');
    header('Content-Disposition: attachment; filename="hyperkhit-keys-' . $expFilter . '.txt"');
    foreach ($rows as $r) {
        echo $r['key_code'] . ' | ' . $r['package_name'] . ' (' . $r['duration_days'] . 'd) | ' . $r['price_mmk'] . ' MMK | ' . strtoupper($r['status']) . "\n";
    }
    exit;
}

// Handle Authenticated Admin POST Actions
if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    hk_require_csrf();
    $action = (string)($_POST['admin_action'] ?? '');

    try {
        if ($action === 'generate_keys') {
            $activeTab = 'premium';
            $packageId = (int)($_POST['package_id'] ?? 1);
            $count = (int)($_POST['count'] ?? 1);
            $customPriceRaw = trim((string)($_POST['custom_price'] ?? ''));
            $customPrice = ($customPriceRaw !== '') ? (int)$customPriceRaw : null;
            $boundDev = trim((string)($_POST['bound_device_id'] ?? ''));
            $notes = trim((string)($_POST['notes'] ?? ''));
            $newlyGeneratedKeys = hk_create_activation_keys($pdo, $packageId, $count, $customPrice, $boundDev, $notes, $adminUser, $clientIp);
            $flashMsg = sprintf('Generated %d activation key(s) successfully.', count($newlyGeneratedKeys));
        } elseif ($action === 'revoke_key') {
            $activeTab = 'premium';
            hk_revoke_key_by_id($pdo, (int)($_POST['key_id'] ?? 0), $adminUser, $clientIp);
            $flashMsg = 'Activation key and linked membership revoked.';
        } elseif ($action === 'extend_membership') {
            $activeTab = 'premium';
            $devId = (string)($_POST['device_id'] ?? '');
            $days = (int)($_POST['extra_days'] ?? 30);
            hk_extend_membership($pdo, $devId, $days, $adminUser, $clientIp);
            $flashMsg = "Membership for {$devId} extended by {$days} days.";
        } elseif ($action === 'revoke_membership') {
            $activeTab = 'premium';
            $devId = (string)($_POST['device_id'] ?? '');
            $reason = trim((string)($_POST['reason'] ?? 'Revoked by administrator'));
            hk_revoke_membership($pdo, $devId, $reason, $adminUser, $clientIp);
            $flashMsg = "Membership for {$devId} revoked.";
        } elseif ($action === 'transfer_device') {
            $activeTab = 'premium';
            $oldDev = (string)($_POST['old_device_id'] ?? '');
            $newDev = (string)($_POST['new_device_id'] ?? '');
            hk_reset_or_transfer_device($pdo, $oldDev, $newDev, $adminUser, $clientIp);
            $flashMsg = $newDev !== ''
                ? "Membership transferred from {$oldDev} to {$newDev}."
                : "Device authentication reset for {$oldDev}.";
        } elseif ($action === 'save_server') {
            $activeTab = 'servers';
            $id = (int)($_POST['server_id'] ?? 0);
            $name = trim((string)($_POST['name'] ?? ''));
            $protocol = trim((string)($_POST['protocol'] ?? 'vless'));
            $country = trim((string)($_POST['country'] ?? 'Global'));
            $rawUri = trim((string)($_POST['raw_uri'] ?? ''));
            $host = trim((string)($_POST['host'] ?? ''));
            $port = max(1, min(65535, (int)($_POST['port'] ?? 443)));
            $username = trim((string)($_POST['username'] ?? ''));
            $password = (string)($_POST['password'] ?? '');
            $payload = (string)($_POST['payload'] ?? '');
            $accessTier = ($_POST['access_tier'] ?? 'free') === 'premium' ? 'premium' : 'free';
            $priority = (int)($_POST['priority'] ?? 0);
            $recommended = isset($_POST['recommended']) ? 1 : 0;
            $tag = trim((string)($_POST['tag'] ?? ''));
            $maintenance = isset($_POST['maintenance']) ? 1 : 0;
            $isActive = isset($_POST['is_active']) ? 1 : 0;

            if ($name === '') {
                throw new InvalidArgumentException('Server name is required.');
            }

            if ($id > 0) {
                $pdo->prepare(
                    'UPDATE servers SET name=?, protocol=?, country=?, raw_uri=?, host=?, port=?, username=?, password=?, payload=?, access_tier=?, priority=?, recommended=?, tag=?, maintenance=?, is_active=? WHERE id=?'
                )->execute([$name, $protocol, $country, $rawUri, $host, $port, $username, $password, $payload, $accessTier, $priority, $recommended, $tag, $maintenance, $isActive, $id]);
                hk_log_admin_activity($pdo, $adminUser, 'UPDATE_SERVER', 'server', (string)$id, "$name ($accessTier)", $clientIp);
                $flashMsg = 'Server updated.';
            } else {
                $pdo->prepare(
                    'INSERT INTO servers (name, protocol, country, raw_uri, host, port, username, password, payload, access_tier, priority, recommended, tag, maintenance, is_active)
                     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
                )->execute([$name, $protocol, $country, $rawUri, $host, $port, $username, $password, $payload, $accessTier, $priority, $recommended, $tag, $maintenance, $isActive]);
                hk_log_admin_activity($pdo, $adminUser, 'CREATE_SERVER', 'server', (string)$pdo->lastInsertId(), "$name ($accessTier)", $clientIp);
                $flashMsg = 'Server added.';
            }
        } elseif ($action === 'delete_server') {
            $activeTab = 'servers';
            $id = (int)($_POST['server_id'] ?? 0);
            $pdo->prepare('DELETE FROM servers WHERE id = ?')->execute([$id]);
            hk_log_admin_activity($pdo, $adminUser, 'DELETE_SERVER', 'server', (string)$id, '', $clientIp);
            $flashMsg = 'Server deleted.';
        } elseif ($action === 'save_settings') {
            $activeTab = 'settings';
            $allowedKeys = ['website_url', 'telegram_url', 'support_url', 'accent', 'theme', 'maintenance', 'maintenance_text'];
            $upd = $pdo->prepare('INSERT INTO settings (setting_key, setting_value) VALUES (?, ?) ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value)');
            foreach ($allowedKeys as $k) {
                $v = (string)($_POST[$k] ?? '');
                $upd->execute([$k, trim($v)]);
            }
            hk_log_admin_activity($pdo, $adminUser, 'UPDATE_SETTINGS', 'settings', 'global', 'Updated app settings', $clientIp);
            $flashMsg = 'Settings saved.';
        } elseif ($action === 'add_notice') {
            $activeTab = 'settings';
            $pdo->prepare(
                'INSERT INTO notifications (title, message, category, notice_type, frequency, action_label, action_url, is_active) VALUES (?, ?, ?, ?, ?, ?, ?, 1)'
            )->execute([
                trim((string)$_POST['title']),
                trim((string)$_POST['message']),
                trim((string)($_POST['category'] ?? 'General')),
                ($_POST['notice_type'] ?? 'inbox') === 'popup' ? 'popup' : 'inbox',
                ($_POST['frequency'] ?? 'once') === 'launch' ? 'launch' : 'once',
                trim((string)($_POST['action_label'] ?? 'Open Link')),
                trim((string)($_POST['action_url'] ?? '')),
            ]);
            hk_log_admin_activity($pdo, $adminUser, 'CREATE_NOTICE', 'notification', (string)$pdo->lastInsertId(), trim((string)$_POST['title']), $clientIp);
            $flashMsg = 'Announcement created.';
        }
    } catch (Throwable $e) {
        $errorMsg = $e->getMessage();
    }
}

// Fetch Dashboard Stats & Data
$packages = $pdo->query('SELECT * FROM premium_packages WHERE is_active = 1 ORDER BY duration_days ASC')->fetchAll();
$revenueTotal = (int)$pdo->query('SELECT COALESCE(SUM(amount_mmk), 0) FROM sales_records')->fetchColumn();
$activeMembershipsCount = (int)$pdo->query("SELECT COUNT(*) FROM memberships WHERE status = 'active' AND expires_at > UTC_TIMESTAMP()")->fetchColumn();
$unusedKeysCount = (int)$pdo->query("SELECT COUNT(*) FROM activation_keys WHERE status = 'unused'")->fetchColumn();
$totalKeysSold = (int)$pdo->query('SELECT COUNT(*) FROM sales_records')->fetchColumn();

// Keys & Memberships query with filter & search
$keySql = 'SELECT ak.*, pp.name AS package_name
           FROM activation_keys ak
           JOIN premium_packages pp ON pp.id = ak.package_id
           WHERE 1=1';
$keyParams = [];
if (in_array($keyFilter, ['unused', 'used', 'revoked', 'expired'], true)) {
    $keySql .= ' AND ak.status = ?';
    $keyParams[] = $keyFilter;
}
if ($searchQuery !== '') {
    $keySql .= ' AND (ak.key_code LIKE ? OR ak.redeemed_device_id LIKE ? OR ak.bound_device_id LIKE ? OR ak.notes LIKE ?)';
    $like = '%' . $searchQuery . '%';
    array_push($keyParams, $like, $like, $like, $like);
}
$keySql .= ' ORDER BY ak.id DESC LIMIT 150';
$kStmt = $pdo->prepare($keySql);
$kStmt->execute($keyParams);
$keysList = $kStmt->fetchAll();

// Memberships query (with expired auto-classification in display)
$memSql = 'SELECT * FROM memberships WHERE 1=1';
$memParams = [];
if ($keyFilter === 'active') {
    $memSql .= " AND status = 'active' AND expires_at > UTC_TIMESTAMP()";
} elseif ($keyFilter === 'expired') {
    $memSql .= " AND (status = 'expired' OR (status = 'active' AND expires_at <= UTC_TIMESTAMP()))";
} elseif ($keyFilter === 'revoked') {
    $memSql .= " AND status = 'revoked'";
}
if ($searchQuery !== '') {
    $memSql .= ' AND (device_id LIKE ? OR package_name LIKE ?)';
    $like = '%' . $searchQuery . '%';
    array_push($memParams, $like, $like);
}
$memSql .= ' ORDER BY updated_at DESC LIMIT 150';
$mStmt = $pdo->prepare($memSql);
$mStmt->execute($memParams);
$membershipsList = $mStmt->fetchAll();

$salesList = $pdo->query('SELECT * FROM sales_records ORDER BY id DESC LIMIT 100')->fetchAll();
$serversList = $pdo->query('SELECT * FROM servers ORDER BY access_tier DESC, priority DESC, id ASC')->fetchAll();
$logsList = $pdo->query('SELECT * FROM admin_activity_logs ORDER BY id DESC LIMIT 120')->fetchAll();
$settingsMap = hk_get_all_settings($pdo);
?>
<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>Hyper Khit VPN — Admin &amp; Premium Manager</title>
  <style>
    :root { --bg:#f4f6fb; --card:#ffffff; --ink:#111b35; --muted:#5b6782; --border:#e2e8f3; --blue:#0000ff; --blue-soft:#eeeeff; --green:#059669; --red:#dc2626; --amber:#b45309; }
    * { box-sizing:border-box; }
    body { margin:0; font-family:system-ui,-apple-system,sans-serif; background:var(--bg); color:var(--ink); }
    header { background:#fff; border-bottom:1px solid var(--border); padding:14px 22px; display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; gap:12px; }
    .brand { font-weight:800; font-size:18px; color:var(--blue); }
    .tabs { display:flex; gap:8px; flex-wrap:wrap; }
    .tab { padding:8px 14px; border-radius:10px; text-decoration:none; color:var(--muted); font-weight:700; font-size:13px; border:1px solid transparent; }
    .tab.active { background:var(--blue-soft); color:var(--blue); border-color:#d0d8ff; }
    main { max-width:1220px; margin:0 auto; padding:20px 16px 60px; display:grid; gap:18px; }
    .stats { display:grid; grid-template-columns:repeat(auto-fit,minmax(200px,1fr)); gap:12px; }
    .stat-card { background:var(--card); border:1px solid var(--border); border-radius:16px; padding:16px; }
    .stat-card small { color:var(--muted); font-size:12px; font-weight:600; }
    .stat-card strong { display:block; font-size:24px; margin-top:6px; color:var(--ink); }
    .panel { background:var(--card); border:1px solid var(--border); border-radius:18px; padding:18px; }
    h2 { margin:0 0 14px; font-size:16px; }
    .form-grid { display:grid; grid-template-columns:repeat(auto-fit,minmax(190px,1fr)); gap:12px; }
    label { font-size:12px; font-weight:700; color:var(--muted); display:block; }
    input, select, textarea { width:100%; padding:10px 12px; border:1px solid var(--border); border-radius:10px; margin-top:5px; font-size:13px; color:var(--ink); background:#fff; }
    .btn { display:inline-flex; align-items:center; justify-content:center; gap:6px; padding:9px 14px; border-radius:10px; border:1px solid var(--border); background:#fff; color:var(--ink); font-weight:700; font-size:12.5px; cursor:pointer; text-decoration:none; }
    .btn.primary { background:var(--blue); border-color:var(--blue); color:#fff; }
    .btn.danger { background:#fee2e2; border-color:#fecaca; color:var(--red); }
    .btn.sm { padding:5px 9px; font-size:11.5px; border-radius:8px; }
    .flash { background:#dcfce7; color:#166534; border:1px solid #bbf7d0; padding:12px 14px; border-radius:12px; font-size:13px; font-weight:600; }
    .err { background:#fee2e2; color:#b91c1c; border:1px solid #fecaca; padding:12px 14px; border-radius:12px; font-size:13px; font-weight:600; }
    table { width:100%; border-collapse:collapse; font-size:12.5px; }
    th, td { text-align:left; padding:10px 8px; border-bottom:1px solid var(--border); vertical-align:middle; }
    th { color:var(--muted); font-size:11px; text-transform:uppercase; letter-spacing:.5px; }
    .badge { display:inline-block; padding:3px 8px; border-radius:999px; font-size:11px; font-weight:700; }
    .b-unused,.b-active,.b-free { background:#dcfce7; color:#166534; }
    .b-used,.b-premium { background:var(--blue-soft); color:var(--blue); }
    .b-revoked { background:#fee2e2; color:var(--red); }
    .b-expired { background:#fef3c7; color:var(--amber); }
    .mono { font-family:ui-monospace,SFMono-Regular,Menlo,monospace; font-weight:700; }
    .row-actions { display:flex; gap:6px; flex-wrap:wrap; }
    .overflow-x { overflow-x:auto; }
  </style>
</head>
<body>
<header>
  <div class="brand">HYPER KHIT VPN — Admin Panel</div>
  <nav class="tabs">
    <a class="tab <?= $activeTab === 'premium' ? 'active' : '' ?>" href="?tab=premium">Premium Manager</a>
    <a class="tab <?= $activeTab === 'servers' ? 'active' : '' ?>" href="?tab=servers">Servers (Free &amp; Premium)</a>
    <a class="tab <?= $activeTab === 'sales' ? 'active' : '' ?>" href="?tab=sales">Sales &amp; Revenue</a>
    <a class="tab <?= $activeTab === 'settings' ? 'active' : '' ?>" href="?tab=settings">Notices &amp; Settings</a>
    <a class="tab <?= $activeTab === 'logs' ? 'active' : '' ?>" href="?tab=logs">Activity Logs</a>
    <a class="tab" href="?logout=1">Logout (<?= hk_h($adminUser) ?>)</a>
  </nav>
</header>

<main>
  <?php if ($flashMsg !== ''): ?><div class="flash"><?= hk_h($flashMsg) ?></div><?php endif; ?>
  <?php if ($errorMsg !== ''): ?><div class="err"><?= hk_h($errorMsg) ?></div><?php endif; ?>

  <section class="stats">
    <div class="stat-card"><small>Total Revenue (MMK)</small><strong><?= number_format($revenueTotal) ?> MMK</strong></div>
    <div class="stat-card"><small>Active Premium Devices</small><strong><?= number_format($activeMembershipsCount) ?></strong></div>
    <div class="stat-card"><small>Unused Activation Keys</small><strong><?= number_format($unusedKeysCount) ?></strong></div>
    <div class="stat-card"><small>Total Key Redemptions</small><strong><?= number_format($totalKeysSold) ?></strong></div>
  </section>

  <?php if ($activeTab === 'premium'): ?>
    <section class="panel">
      <h2>Generate Activation Keys (HK-VPN-XXXXXX)</h2>
      <form method="post" class="form-grid">
        <input type="hidden" name="csrf_token" value="<?= hk_h($_SESSION['hk_csrf']) ?>">
        <input type="hidden" name="admin_action" value="generate_keys">
        <label>Package Duration
          <select name="package_id">
            <?php foreach ($packages as $pkg): ?>
              <option value="<?= (int)$pkg['id'] ?>"><?= hk_h($pkg['name']) ?> (<?= (int)$pkg['duration_days'] ?> days — <?= number_format((int)$pkg['default_price_mmk']) ?> MMK)</option>
            <?php endforeach; ?>
          </select>
        </label>
        <label>Quantity (Single / Bulk 1–200)<input type="number" name="count" min="1" max="200" value="1" required></label>
        <label>Custom Price (MMK, optional)<input type="number" name="custom_price" min="0" placeholder="Uses package default"></label>
        <label>Bind to Device ID (optional)<input name="bound_device_id" placeholder="HK-XXXXXXXXXXXXXXXX"></label>
        <label>Admin Note (optional)<input name="notes" placeholder="Customer / reseller ref"></label>
        <div style="display:flex;align-items:flex-end"><button class="btn primary" type="submit" style="width:100%">Generate Key(s)</button></div>
      </form>

      <?php if (!empty($newlyGeneratedKeys)): ?>
        <div style="margin-top:16px;padding:14px;background:#f8faff;border:1px solid #d0d8ff;border-radius:14px">
          <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:8px;flex-wrap:wrap;gap:8px">
            <strong>Newly Generated Keys</strong>
            <button type="button" class="btn sm" onclick="copyText('<?= hk_h(implode("\n", array_column($newlyGeneratedKeys, 'key_code'))) ?>', this)">Copy All</button>
          </div>
          <div class="overflow-x">
            <table>
              <tr><th>Key</th><th>Package</th><th>Days</th><th>Price</th><th>Action</th></tr>
              <?php foreach ($newlyGeneratedKeys as $nk): ?>
                <tr>
                  <td class="mono"><?= hk_h($nk['key_code']) ?></td>
                  <td><?= hk_h($nk['package_name']) ?></td>
                  <td><?= (int)$nk['duration_days'] ?>d</td>
                  <td><?= number_format((int)$nk['price_mmk']) ?> MMK</td>
                  <td><button type="button" class="btn sm" onclick="copyText('<?= hk_h($nk['key_code']) ?>', this)">Copy Key</button></td>
                </tr>
              <?php endforeach; ?>
            </table>
          </div>
        </div>
      <?php endif; ?>
    </section>

    <section class="panel">
      <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:10px;margin-bottom:12px">
        <h2 style="margin:0">Activation Keys &amp; Filter</h2>
        <div class="row-actions">
          <a class="btn sm" href="?tab=premium&filter=<?= hk_h($keyFilter) ?>&export=csv">Export CSV</a>
          <a class="btn sm" href="?tab=premium&filter=<?= hk_h($keyFilter) ?>&export=txt">Export TXT</a>
        </div>
      </div>

      <form method="get" style="display:flex;gap:8px;flex-wrap:wrap;margin-bottom:14px">
        <input type="hidden" name="tab" value="premium">
        <select name="filter" style="width:auto;margin:0">
          <?php foreach (['all'=>'All Status','unused'=>'Unused Keys','used'=>'Used Keys','active'=>'Active Memberships','expired'=>'Expired','revoked'=>'Revoked'] as $fVal => $fLabel): ?>
            <option value="<?= hk_h($fVal) ?>" <?= $keyFilter === $fVal ? 'selected' : '' ?>><?= hk_h($fLabel) ?></option>
          <?php endforeach; ?>
        </select>
        <input name="q" value="<?= hk_h($searchQuery) ?>" placeholder="Search Key HK-VPN-... or Device ID HK-..." style="flex:1;min-width:220px;margin:0">
        <button class="btn primary" type="submit">Search / Filter</button>
      </form>

      <div class="overflow-x">
        <table>
          <tr><th>Key Code</th><th>Package</th><th>Price</th><th>Status</th><th>Bound / Redeemed Device</th><th>Created (UTC)</th><th>Actions</th></tr>
          <?php foreach ($keysList as $k): ?>
            <tr>
              <td class="mono"><?= hk_h($k['key_code']) ?></td>
              <td><?= hk_h($k['package_name']) ?> (<?= (int)$k['duration_days'] ?>d)</td>
              <td><?= number_format((int)$k['price_mmk']) ?> MMK</td>
              <td><span class="badge b-<?= hk_h($k['status']) ?>"><?= hk_h(strtoupper($k['status'])) ?></span></td>
              <td class="mono" style="font-size:11.5px"><?= hk_h($k['redeemed_device_id'] ?: ($k['bound_device_id'] ?: 'Unbound')) ?></td>
              <td><?= hk_h($k['created_at']) ?></td>
              <td class="row-actions">
                <button type="button" class="btn sm" onclick="copyText('<?= hk_h($k['key_code']) ?>', this)">Copy</button>
                <?php if ($k['status'] !== 'revoked'): ?>
                  <form method="post" onsubmit="return confirm('Revoke this key and any linked membership?')">
                    <input type="hidden" name="csrf_token" value="<?= hk_h($_SESSION['hk_csrf']) ?>">
                    <input type="hidden" name="admin_action" value="revoke_key">
                    <input type="hidden" name="key_id" value="<?= (int)$k['id'] ?>">
                    <button class="btn danger sm" type="submit">Revoke</button>
                  </form>
                <?php endif; ?>
              </td>
            </tr>
          <?php endforeach; ?>
        </table>
      </div>
    </section>

    <section class="panel">
      <h2>Device Memberships (Extend, Revoke, Device ID Transfer/Reset)</h2>
      <div class="overflow-x">
        <table>
          <tr><th>Device ID</th><th>Package</th><th>Status</th><th>Activated (UTC)</th><th>Expires (UTC)</th><th>Actions</th></tr>
          <?php foreach ($membershipsList as $m):
            $isEffExpired = ($m['status'] === 'active' && strtotime($m['expires_at'] . ' UTC') <= time());
            $dispStatus = $isEffExpired ? 'expired' : $m['status'];
          ?>
            <tr>
              <td class="mono" style="font-size:12px"><?= hk_h($m['device_id']) ?></td>
              <td><?= hk_h($m['package_name']) ?></td>
              <td><span class="badge b-<?= hk_h($dispStatus) ?>"><?= hk_h(strtoupper($dispStatus)) ?></span></td>
              <td><?= hk_h($m['activated_at']) ?></td>
              <td><?= hk_h($m['expires_at']) ?></td>
              <td>
                <div class="row-actions">
                  <form method="post" style="display:flex;gap:4px;align-items:center">
                    <input type="hidden" name="csrf_token" value="<?= hk_h($_SESSION['hk_csrf']) ?>">
                    <input type="hidden" name="admin_action" value="extend_membership">
                    <input type="hidden" name="device_id" value="<?= hk_h($m['device_id']) ?>">
                    <input type="number" name="extra_days" value="30" min="1" max="365" style="width:66px;padding:4px 6px;margin:0">
                    <button class="btn sm" type="submit">+Days</button>
                  </form>
                  <form method="post" style="display:flex;gap:4px;align-items:center" onsubmit="return confirm('Reset or transfer this Device ID?')">
                    <input type="hidden" name="csrf_token" value="<?= hk_h($_SESSION['hk_csrf']) ?>">
                    <input type="hidden" name="admin_action" value="transfer_device">
                    <input type="hidden" name="old_device_id" value="<?= hk_h($m['device_id']) ?>">
                    <input name="new_device_id" placeholder="New HK-... (blank=reset token)" style="width:165px;padding:4px 6px;margin:0">
                    <button class="btn sm" type="submit">Transfer/Reset</button>
                  </form>
                  <?php if ($dispStatus !== 'revoked'): ?>
                    <form method="post" onsubmit="return confirm('Revoke Premium membership for this device?')">
                      <input type="hidden" name="csrf_token" value="<?= hk_h($_SESSION['hk_csrf']) ?>">
                      <input type="hidden" name="admin_action" value="revoke_membership">
                      <input type="hidden" name="device_id" value="<?= hk_h($m['device_id']) ?>">
                      <input type="hidden" name="reason" value="Revoked by Admin">
                      <button class="btn danger sm" type="submit">Revoke</button>
                    </form>
                  <?php endif; ?>
                </div>
              </td>
            </tr>
          <?php endforeach; ?>
        </table>
      </div>
    </section>

  <?php elseif ($activeTab === 'servers'): ?>
    <section class="panel">
      <h2>Add / Update Server (Free or Premium)</h2>
      <form method="post" class="form-grid">
        <input type="hidden" name="csrf_token" value="<?= hk_h($_SESSION['hk_csrf']) ?>">
        <input type="hidden" name="admin_action" value="save_server">
        <input type="hidden" name="server_id" id="srv-id" value="0">
        <label>Name<input name="name" id="srv-name" required placeholder="Singapore VIP 01"></label>
        <label>Tier
          <select name="access_tier" id="srv-tier">
            <option value="free">Free (All Users)</option>
            <option value="premium">Premium Only (Device-Bound)</option>
          </select>
        </label>
        <label>Protocol
          <select name="protocol" id="srv-protocol">
            <option value="vless">VLESS</option><option value="vmess">VMess</option>
            <option value="trojan">Trojan</option><option value="ss">Shadowsocks</option><option value="ssh">MEC SSH</option>
          </select>
        </label>
        <label>Country<input name="country" id="srv-country" value="Singapore"></label>
        <label>Priority<input type="number" name="priority" id="srv-priority" value="10"></label>
        <label>Tag (e.g. VIP, Gaming)<input name="tag" id="srv-tag"></label>
        <label style="grid-column:1/-1">V2Ray/Xray Raw URI (vless://, vmess://, trojan://, ss://) — kept strictly server-side if Premium<input name="raw_uri" id="srv-raw-uri"></label>
        <label>SSH Host<input name="host" id="srv-host"></label>
        <label>SSH Port<input type="number" name="port" id="srv-port" value="80"></label>
        <label>SSH Username<input name="username" id="srv-username"></label>
        <label>SSH Password<input name="password" id="srv-password"></label>
        <label style="grid-column:1/-1">SSH HTTP Payload<textarea name="payload" id="srv-payload" rows="2"></textarea></label>
        <div style="display:flex;gap:14px;align-items:center">
          <label><input type="checkbox" name="is_active" id="srv-active" checked style="width:auto"> Active</label>
          <label><input type="checkbox" name="recommended" id="srv-rec" style="width:auto"> Recommended</label>
          <label><input type="checkbox" name="maintenance" id="srv-maint" style="width:auto"> Maintenance</label>
        </div>
        <div><button class="btn primary" type="submit" style="width:100%">Save Server</button></div>
      </form>
    </section>

    <section class="panel">
      <h2>Configured Servers</h2>
      <div class="overflow-x">
        <table>
          <tr><th>ID</th><th>Name</th><th>Tier</th><th>Protocol</th><th>Country</th><th>Status</th><th>Action</th></tr>
          <?php foreach ($serversList as $s): ?>
            <tr>
              <td><?= (int)$s['id'] ?></td>
              <td><strong><?= hk_h($s['name']) ?></strong></td>
              <td><span class="badge b-<?= hk_h($s['access_tier']) ?>"><?= hk_h(strtoupper($s['access_tier'])) ?></span></td>
              <td><?= hk_h(strtoupper($s['protocol'])) ?></td>
              <td><?= hk_h($s['country']) ?></td>
              <td><?= ((int)$s['is_active'] ? ((int)$s['maintenance'] ? 'Maintenance' : 'Active') : 'Disabled') ?></td>
              <td class="row-actions">
                <form method="post" onsubmit="return confirm('Delete this server?')">
                  <input type="hidden" name="csrf_token" value="<?= hk_h($_SESSION['hk_csrf']) ?>">
                  <input type="hidden" name="admin_action" value="delete_server">
                  <input type="hidden" name="server_id" value="<?= (int)$s['id'] ?>">
                  <button class="btn danger sm" type="submit">Delete</button>
                </form>
              </td>
            </tr>
          <?php endforeach; ?>
        </table>
      </div>
    </section>

  <?php elseif ($activeTab === 'sales'): ?>
    <section class="panel">
      <h2>Premium Sales &amp; Revenue Ledger</h2>
      <div class="overflow-x">
        <table>
          <tr><th>ID</th><th>Package</th><th>Days</th><th>Amount (MMK)</th><th>Device ID</th><th>Type</th><th>Recorded At (UTC)</th></tr>
          <?php foreach ($salesList as $sr): ?>
            <tr>
              <td>#<?= (int)$sr['id'] ?></td>
              <td><?= hk_h($sr['package_name']) ?></td>
              <td><?= (int)$sr['duration_days'] ?>d</td>
              <td><strong><?= number_format((int)$sr['amount_mmk']) ?> MMK</strong></td>
              <td class="mono" style="font-size:11.5px"><?= hk_h($sr['device_id']) ?></td>
              <td><?= hk_h(strtoupper($sr['sale_type'])) ?></td>
              <td><?= hk_h($sr['recorded_at']) ?></td>
            </tr>
          <?php endforeach; ?>
        </table>
      </div>
    </section>

  <?php elseif ($activeTab === 'settings'): ?>
    <section class="panel">
      <h2>App Links &amp; Maintenance Settings</h2>
      <form method="post" class="form-grid">
        <input type="hidden" name="csrf_token" value="<?= hk_h($_SESSION['hk_csrf']) ?>">
        <input type="hidden" name="admin_action" value="save_settings">
        <label>Support / Admin Contact URL<input name="support_url" value="<?= hk_h($settingsMap['support_url']) ?>"></label>
        <label>Telegram URL<input name="telegram_url" value="<?= hk_h($settingsMap['telegram_url']) ?>"></label>
        <label>Website URL<input name="website_url" value="<?= hk_h($settingsMap['website_url']) ?>"></label>
        <label>Accent Hex<input name="accent" value="<?= hk_h($settingsMap['accent']) ?>"></label>
        <label>Default Theme<select name="theme"><option value="light" <?= $settingsMap['theme']==='light'?'selected':'' ?>>Light</option><option value="dark" <?= $settingsMap['theme']==='dark'?'selected':'' ?>>Dark</option></select></label>
        <label>Maintenance Mode<select name="maintenance"><option value="0" <?= $settingsMap['maintenance']==='0'?'selected':'' ?>>Off</option><option value="1" <?= $settingsMap['maintenance']==='1'?'selected':'' ?>>On</option></select></label>
        <label style="grid-column:1/-1">Maintenance Message<input name="maintenance_text" value="<?= hk_h($settingsMap['maintenance_text']) ?>"></label>
        <div><button class="btn primary" type="submit">Save Settings</button></div>
      </form>
    </section>

    <section class="panel">
      <h2>Publish In-App Announcement</h2>
      <form method="post" class="form-grid">
        <input type="hidden" name="csrf_token" value="<?= hk_h($_SESSION['hk_csrf']) ?>">
        <input type="hidden" name="admin_action" value="add_notice">
        <label>Title<input name="title" required></label>
        <label>Category<input name="category" value="General"></label>
        <label>Type<select name="notice_type"><option value="inbox">Inbox</option><option value="popup">Popup</option></select></label>
        <label>Frequency<select name="frequency"><option value="once">Once</option><option value="launch">Every Launch</option></select></label>
        <label style="grid-column:1/-1">Message<textarea name="message" rows="2" required></textarea></label>
        <label>Button Label<input name="action_label" value="Open Link"></label>
        <label>Action URL<input name="action_url"></label>
        <div style="display:flex;align-items:flex-end"><button class="btn primary" type="submit">Publish Notice</button></div>
      </form>
    </section>

  <?php elseif ($activeTab === 'logs'): ?>
    <section class="panel">
      <h2>Admin Activity Logs</h2>
      <div class="overflow-x">
        <table>
          <tr><th>Time (UTC)</th><th>Admin</th><th>Action</th><th>Target</th><th>Details</th><th>IP</th></tr>
          <?php foreach ($logsList as $lg): ?>
            <tr>
              <td><?= hk_h($lg['created_at']) ?></td>
              <td><?= hk_h($lg['admin_user']) ?></td>
              <td><strong><?= hk_h($lg['action']) ?></strong></td>
              <td class="mono" style="font-size:11.5px"><?= hk_h($lg['target_type'] . ':' . $lg['target_id']) ?></td>
              <td><?= hk_h($lg['details']) ?></td>
              <td><?= hk_h($lg['ip_address']) ?></td>
            </tr>
          <?php endforeach; ?>
        </table>
      </div>
    </section>
  <?php endif; ?>
</main>

<script>
function copyText(text, btn) {
  navigator.clipboard?.writeText(text).then(() => {
    const prev = btn.textContent;
    btn.textContent = "Copied!";
    setTimeout(() => btn.textContent = prev, 1400);
  }).catch(() => {});
}
</script>
</body>
</html>
