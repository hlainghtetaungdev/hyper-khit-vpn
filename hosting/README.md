# Hyper Khit VPN — GitHub Pages (HTML Only)

This UI runs completely as a single static HTML file (`index.html`) with **no PHP, MySQL, or server-side backend required**.

## Upload to GitHub Pages
1. Upload `index.html` to the root of your `hlainghtetaungdev/hyper-khit-vpn` GitHub repository.
2. Enable **GitHub Pages** in Repository **Settings → Pages** (Branch: `main` / `/root`).
3. Your live UI URL is `https://hlainghtetaungdev.github.io/hyper-khit-vpn/`.
4. The Android app loads `https://hlainghtetaungdev.github.io/hyper-khit-vpn/` with automatic offline fallback to the bundled `index.html`, and fetches servers every 15 minutes from `https://api.hlainghtetaung.com/vpn-key/api.php`.
