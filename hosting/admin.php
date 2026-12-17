<?php
declare(strict_types=1);

require_once __DIR__ . '/db.php';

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
$errorMsg = '';
$flashMsg = '';

try {
    $pdo = hk_get_pdo();
} catch (Throwable $e) {
    http_response_code(500);
    echo '<!doctype html><html><body style="font-family:sans-serif;padding:32px;max-width:640px;margin:auto">'
        . '<h2>Hyper Khit Admin Setup Needed</h2><p>' . hk_h($e->getMessage()) . '</p></body></html>';
    exit;
}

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

if (($_GET['logout'] ?? '') === '1') {
    session_destroy();
    header('Location: admin.php');
    exit;
}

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
    <h2>Hyper Khit Admin</h2><p style="font-size:13px;color:#47536e">Sign in to manage servers, announcements, and app settings.</p>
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
$activeTab = (string)($_GET['tab'] ?? 'servers');
if (!in_array($activeTab, ['servers', 'settings'], true)) {
    $activeTab = 'servers';
}

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    hk_require_csrf();
    $action = (string)($_POST['admin_action'] ?? '');

    try {
        if ($action === 'save_server') {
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
                    'UPDATE servers SET name=?, protocol=?, country=?, raw_uri=?, host=?, port=?, username=?, password=?, payload=?, priority=?, recommended=?, tag=?, maintenance=?, is_active=? WHERE id=?'
                )->execute([$name, $protocol, $country, $rawUri, $host, $port, $username, $password, $payload, $priority, $recommended, $tag, $maintenance, $isActive, $id]);
                $flashMsg = 'Server updated.';
            } else {
                $pdo->prepare(
                    'INSERT INTO servers (name, protocol, country, raw_uri, host, port, username, password, payload, priority, recommended, tag, maintenance, is_active)
                     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
                )->execute([$name, $protocol, $country, $rawUri, $host, $port, $username, $password, $payload, $priority, $recommended, $tag, $maintenance, $isActive]);
                $flashMsg = 'Server added.';
            }
        } elseif ($action === 'delete_server') {
            $activeTab = 'servers';
            $id = (int)($_POST['server_id'] ?? 0);
            $pdo->prepare('DELETE FROM servers WHERE id = ?')->execute([$id]);
            $flashMsg = 'Server deleted.';
        } elseif ($action === 'save_settings') {
            $activeTab = 'settings';
            $allowedKeys = ['website_url', 'telegram_url', 'support_url', 'accent', 'theme', 'maintenance', 'maintenance_text'];
            $upd = $pdo->prepare('INSERT INTO settings (setting_key, setting_value) VALUES (?, ?) ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value)');
            foreach ($allowedKeys as $k) {
                $v = (string)($_POST[$k] ?? '');
                $upd->execute([$k, trim($v)]);
            }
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
            $flashMsg = 'Announcement created.';
        } elseif ($action === 'delete_notice') {
            $activeTab = 'settings';
            $nid = (int)($_POST['notice_id'] ?? 0);
            $pdo->prepare('DELETE FROM notifications WHERE id = ?')->execute([$nid]);
            $flashMsg = 'Announcement deleted.';
        }
    } catch (Throwable $e) {
        $errorMsg = $e->getMessage();
    }
}

$serversList = $pdo->query('SELECT * FROM servers ORDER BY priority DESC, id ASC')->fetchAll();
$noticesList = $pdo->query('SELECT * FROM notifications ORDER BY id DESC LIMIT 50')->fetchAll();
$settingsMap = hk_get_all_settings($pdo);
?>
<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>Hyper Khit VPN — Admin Panel</title>
  <style>
    :root { --bg:#f4f6fb; --card:#ffffff; --ink:#111b35; --muted:#5b6782; --border:#e2e8f3; --blue:#0000ff; --blue-soft:#eeeeff; --green:#059669; --red:#dc2626; }
    * { box-sizing:border-box; }
    body { margin:0; font-family:system-ui,-apple-system,sans-serif; background:var(--bg); color:var(--ink); }
    header { background:#fff; border-bottom:1px solid var(--border); padding:14px 22px; display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; gap:12px; }
    .brand { font-weight:800; font-size:18px; color:var(--blue); }
    .tabs { display:flex; gap:8px; flex-wrap:wrap; }
    .tab { padding:8px 14px; border-radius:10px; text-decoration:none; color:var(--muted); font-weight:700; font-size:13px; border:1px solid transparent; }
    .tab.active { background:var(--blue-soft); color:var(--blue); border-color:#d0d8ff; }
    main { max-width:1220px; margin:0 auto; padding:20px 16px 60px; display:grid; gap:18px; }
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
    .row-actions { display:flex; gap:6px; flex-wrap:wrap; }
    .overflow-x { overflow-x:auto; }
  </style>
</head>
<body>
<header>
  <div class="brand">HYPER KHIT VPN — Admin Panel</div>
  <nav class="tabs">
    <a class="tab <?= $activeTab === 'servers' ? 'active' : '' ?>" href="?tab=servers">Servers</a>
    <a class="tab <?= $activeTab === 'settings' ? 'active' : '' ?>" href="?tab=settings">Notices &amp; Settings</a>
    <a class="tab" href="?logout=1">Logout (<?= hk_h($adminUser) ?>)</a>
  </nav>
</header>

<main>
  <?php if ($flashMsg !== ''): ?><div class="flash"><?= hk_h($flashMsg) ?></div><?php endif; ?>
  <?php if ($errorMsg !== ''): ?><div class="err"><?= hk_h($errorMsg) ?></div><?php endif; ?>

  <?php if ($activeTab === 'servers'): ?>
    <section class="panel">
      <h2>Add / Update Server</h2>
      <form method="post" class="form-grid">
        <input type="hidden" name="csrf_token" value="<?= hk_h($_SESSION['hk_csrf']) ?>">
        <input type="hidden" name="admin_action" value="save_server">
        <input type="hidden" name="server_id" id="srv-id" value="0">
        <label>Name<input name="name" id="srv-name" required placeholder="Singapore 01"></label>
        <label>Protocol
          <select name="protocol" id="srv-protocol">
            <option value="vless">VLESS</option><option value="vmess">VMess</option>
            <option value="trojan">Trojan</option><option value="ss">Shadowsocks</option><option value="ssh">MEC SSH</option>
          </select>
        </label>
        <label>Country<input name="country" id="srv-country" value="Singapore"></label>
        <label>Priority<input type="number" name="priority" id="srv-priority" value="10"></label>
        <label>Tag (e.g. Fast, Gaming)<input name="tag" id="srv-tag"></label>
        <label style="grid-column:1/-1">V2Ray/Xray Raw URI (vless://, vmess://, trojan://, ss://)<input name="raw_uri" id="srv-raw-uri"></label>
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
          <tr><th>ID</th><th>Name</th><th>Protocol</th><th>Country</th><th>Status</th><th>Action</th></tr>
          <?php foreach ($serversList as $s): ?>
            <tr>
              <td><?= (int)$s['id'] ?></td>
              <td><strong><?= hk_h($s['name']) ?></strong></td>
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

    <section class="panel">
      <h2>Recent Announcements</h2>
      <div class="overflow-x">
        <table>
          <tr><th>ID</th><th>Title</th><th>Type</th><th>Message</th><th>Action</th></tr>
          <?php foreach ($noticesList as $n): ?>
            <tr>
              <td><?= (int)$n['id'] ?></td>
              <td><strong><?= hk_h($n['title']) ?></strong></td>
              <td><?= hk_h(strtoupper($n['notice_type'])) ?></td>
              <td><?= hk_h($n['message']) ?></td>
              <td>
                <form method="post" onsubmit="return confirm('Delete this announcement?')">
                  <input type="hidden" name="csrf_token" value="<?= hk_h($_SESSION['hk_csrf']) ?>">
                  <input type="hidden" name="admin_action" value="delete_notice">
                  <input type="hidden" name="notice_id" value="<?= (int)$n['id'] ?>">
                  <button class="btn danger sm" type="submit">Delete</button>
                </form>
              </td>
            </tr>
          <?php endforeach; ?>
        </table>
      </div>
    </section>
  <?php endif; ?>
</main>
</body>
</html>
