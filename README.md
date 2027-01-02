# Goblin VPN

## What's new in 0.4.0

- Show live upload and download totals from the TUN tunnel byte counters.
- Record traffic history and retain the final sample when a VPN session ends.
- Keep Android update metadata in sync with the web app and release.

Goblin VPN provides an Android VPN client and a browser-based profile manager. Both are clients for user-provided proxy configurations; this project does not sell, operate, or provide VPN/proxy servers.

The Android app uses Android's VPN/TUN interface and Xray Core. The web client can import and manage profiles and generate Xray Core JSON, but browsers cannot create an OS-level VPN tunnel; its connection screen is a local simulation.

Neither client includes advertising or built-in analytics. Profiles and preferences are stored locally. Optional diagnostic reports are sent only when enabled and configured with an HTTPS endpoint. See [PRIVACY.md](PRIVACY.md).

## Android app

### Supported profiles

- VLESS: TCP, WebSocket, gRPC, XHTTP, TLS, and Reality.
- VMess, Trojan, Shadowsocks, Hysteria, and Hysteria2.

Support depends on the configuration fields implemented by the bundled Xray Core.

### Android build

Requirements: JDK 17, Android SDK 36, and NDK `27.0.12077973`.

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
./gradlew assembleRelease
```

Release builds use the repository's GitHub Actions secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`). The release workflow verifies v2/v3 APK signatures and attaches separate `arm64-v8a` and `armeabi-v7a` APKs with SHA-256 files to the GitHub Release.

## Web client

The React + TypeScript client supports importing profiles and subscriptions from clipboard, QR code, Base64, HTTPS URLs, or `goblin://` links; managing profiles; and generating/exporting Xray Core JSON. Browser limitations mean it cannot create a real VPN tunnel or open raw TCP sockets.

```bash
npm install
npm run dev
npm run lint
npm run build
```

## Screenshots

Screenshots of the Android app and web client are not included yet. Add captures from the current app builds when available; repository and editor screenshots are not representative of the product UI.

## RuStore listing draft

**Краткое описание:** Клиент для импорта и управления пользовательскими конфигурациями VPN и прокси.

**Описание:** Goblin VPN — клиентское приложение для работы с конфигурациями, которые предоставляет сам пользователь. Поддерживаются VLESS, VMess, Trojan, Shadowsocks, Hysteria и Hysteria2; для совместимых конфигураций доступны TCP, WebSocket, gRPC, XHTTP, TLS и Reality. Android-версия подключается через системный VPN-интерфейс и Xray Core. Приложение не предоставляет VPN-серверы и не собирает данные через встроенную аналитику или рекламные SDK. Профили и настройки хранятся локально; отправка диагностических отчётов возможна только после явного включения и настройки HTTPS-адреса пользователем. Подробнее — в [политике конфиденциальности](PRIVACY.md).

## Releases and support

- [GitHub Releases](https://github.com/artembakhtarov15-byte/-1/releases)
- [Report an issue](https://github.com/artembakhtarov15-byte/-1/issues)
- [Contributing](CONTRIBUTING.md)
