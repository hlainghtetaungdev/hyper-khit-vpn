# Hyper Khit VPN — Web UI Hosting & Subscription Setup

## 1. Hosting Files Included
- `index.html`: Remote WebView UI (`https://hyperkhitvpn.hlainghtetaung.com/`)
- `api.php`: Optional XOR-encoded server, notification, and settings API
- `admin.php`: Web Admin Panel for servers, announcements, and app settings
- `db.php`: PDO MySQL connector & automatic schema setup
- `config.php` & `config.example.php`: Environment/local config loader
- `migration.sql`: Standalone MySQL 8.0+ / MariaDB 10.4+ schema script

## 2. Client Subscription Endpoint & Auto-Update
- **Main Subscription Endpoint:** `https://api.hlainghtetaung.com/vpn-key/api.php`
- **Auto-Update Schedule:** Both the native Android background sync (`SubscriptionRepository.AUTO_UPDATE_INTERVAL_MS`) and the WebView UI (`AUTO_SYNC_INTERVAL_MS`) automatically call the main subscription endpoint every **15 minutes** (`900,000 ms`) while active, and also support manual refresh.

## 3. Optional Hosting Deployment (`https://hyperkhitvpn.hlainghtetaung.com/`)
1. Upload the files in the hosting bundle to your web root (e.g. `public_html/`).
2. If using `api.php` / `admin.php`, import `migration.sql` into your MySQL database (or let `db.php` initialize tables automatically).
3. Copy `config.example.php` to `config.local.php` (`chmod 600 config.local.php`) or set `HK_DB_*` environment variables.
4. Open `admin.php` in a browser to set up your administrator account.
