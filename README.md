# Goblin VPN (Web)

Goblin VPN is a React + TypeScript web client for importing, organizing, and configuring user-provided proxy profiles (VLESS, VMess, Trojan, Shadowsocks, Hysteria, and Hysteria2). It provides the client interface only — it does not sell, operate, or provide VPN/proxy servers.

Profiles, subscriptions, logs, session history, traffic history, and settings are stored locally in `localStorage`.

## Features

- Import profiles and subscriptions from clipboard, QR code (camera or image upload), Base64 payloads, HTTPS subscription URLs, or `goblin://` deep-link payloads.
- Search, sort (by ping or country), favorite, copy, share as QR, and delete servers.
- Generate, inspect, copy, and download real **Xray Core JSON** configurations matching all tunnel settings (SOCKS5 auth, sniffing, mux, LAN routing, DNS, log level).
- Export and restore plain or password-encrypted backups (`goblin-encrypted-backup-v1`, PBKDF2-HMAC-SHA256 210,000 iterations + AES-256-GCM via Web Crypto API — compatible with the Android client).
- Local 4–6 digit PIN **App Lock** that locks on launch and when returning from the background.
- Themes (`Зелёная`, `Светлая`, `Тёмная`, `Авто`), AMOLED black mode, text scaling, classic/compact connection styles, and Russian/English localization.
- Tunnel log viewer with sanitization and retention pruning, crash log viewer, session history, traffic summary (1/7/30 days), CIDR excluded routes, and `goblin://` URL scheme reference & tester.
- Check for the latest GitHub release and run browser-based IP/HTTPS latency checks.

## Browser Runtime Notes

Browsers cannot create OS-level TUN/VPN interfaces, open raw TCP sockets, or enumerate installed device apps. Therefore:

- Connecting runs a local Xray Core session simulation (recording tunnel logs, session history, and simulated traffic deltas) while building the real Xray JSON configuration for inspection and export.
- Fetching HTTPS subscription URLs may be restricted by CORS depending on the server; pasting the Base64 or URI list directly works offline.
- Latency checks use HTTPS round-trip timing to Cloudflare or Google rather than raw TCP socket pings.

## Development

```bash
npm install
npm run dev
npm run build
```
