# Hyper Khit VPN — Premium Activation System Setup & API Guide

## 1. Hosting Files Included
- `index.html`: Remote WebView UI (`https://hyperkhitvpn.hlainghtetaung.com/`)
- `api.php`: Public/Free legacy endpoint + Authenticated Premium device API
- `admin.php`: Web Admin Panel & Premium Key/Membership Manager
- `lib_premium.php`: Key generation, atomic key redemption, rate limiting, membership checks, encryption helpers
- `db.php`: PDO MySQL connector & idempotent automatic schema upgrade
- `config.php` & `config.example.php`: Environment/local config loader
- `migration.sql`: Standalone MySQL 8.0+ / MariaDB 10.4+ migration script

## 2. Deployment & Database Migration
1. Upload all files inside the hosting bundle to your web root (e.g. `public_html/` for `https://hyperkhitvpn.hlainghtetaung.com/`).
2. Import `migration.sql` into your existing MySQL database (or let `db.php` apply missing tables and columns automatically). Pre-existing `servers`, `notifications`, and `settings` rows are preserved; existing servers default to `access_tier = 'free'`.
3. Copy `config.example.php` to `config.local.php` (restrict permissions to `chmod 600 config.local.php`) or set environment variables (`HK_DB_HOST`, `HK_DB_NAME`, `HK_DB_USER`, `HK_DB_PASS`, `HK_SERVER_PEPPER`).
4. Open `https://hyperkhitvpn.hlainghtetaung.com/admin.php` in a browser to complete first-run Administrator account setup (stored hashed with `password_hash`).
5. Ensure HTTPS (TLS) is forced at your web server / Cloudflare layer and add `.htaccess` protection so `config.local.php`, `migration.sql`, and `.env` are not directly downloadable.

## 3. Security Model
- **Zero Credential Exposure:** `?view=public` and the legacy `GET /api.php` Free endpoint never emit `access_tier = 'premium'` credentials (`raw_uri`, `host`, `password`, `payload`).
- **Device Authentication:** Each Android install generates an app-specific `HK-...` Device ID (no IMEI/MAC) and receives a cryptographic `device_token` stored in Android Keystore-encrypted internal storage.
- **Encrypted Premium Transport:** `action=premium_servers` verifies `X-Device-Id`, `X-Device-Token`, and active non-expired membership on the server using UTC timestamps, then encrypts the server configs with `AES-256-GCM` keyed from the device token. WebView JS only receives sanitized metadata (`id`, `name`, `country`, `locked`, `tag`) and connects natively via `AndroidBridge.connectServerById(serverId)`.
- **Atomic Single-Use Redemption:** Keys follow `HK-VPN-XXXXXX` (`A-Z`, `0-9` via `random_int`), stored with unique DB constraints and redeemed inside a `SELECT ... FOR UPDATE` transaction with brute-force rate limiting.

## 4. API Reference (`api.php`)
- `GET /api.php` → Legacy XOR (`v:1`) encrypted response containing Free (`access_tier='free'`) servers only.
- `GET /api.php?view=public` → Public server directory metadata (`locked: true/false` for Premium, zero credentials), notices, and app settings.
- `POST /api.php?action=register_device` → `{ device_id, app_version, device_model }` → registers device and returns `device_token` + initial `membership`.
- `POST /api.php?action=membership_status` (Headers: `X-Device-Id`, `X-Device-Token`) → authoritative UTC `membership` object (`free` / `active` / `expired` / `revoked`, `activated_at`, `expires_at`, `remaining_days`, `offline_grace_hours`).
- `POST /api.php?action=activate_premium` (Headers: `X-Device-Id`, `X-Device-Token`, Body: `{ activation_key }`) → validates `HK-VPN-XXXXXX`, binds device, extends/activates `expires_at` by 30/60/90 days, logs sale.
- `POST /api.php?action=premium_servers` (Headers: `X-Device-Id`, `X-Device-Token`) → returns AES-256-GCM encrypted Premium server configs (HTTP 403 if free/expired/revoked).

## 5. Offline Validation & Server-Side VPN Node Note
- **Offline Policy:** The Android app checks the stored server-issued `expires_at` timestamp locally on every Premium connect attempt and periodically during active tunnels. Once `expires_at` passes or online re-validation reports `revoked`/`expired`, the native VPN service immediately disconnects and locks Premium servers.
- **VPS Daemon Limitation:** This PHP/MySQL system enforces membership and credential access inside the API, admin panel, and Android client. If your Xray/SSH VPS nodes themselves use static shared credentials (same UUID/SSH password per server), revoking a user stops the Android app from connecting or syncing configs, whereas automatic per-user credential revocation at the VPS daemon layer would additionally require dynamic Xray API / SSH account provisioning scripts on each VPN node.
