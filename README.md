# Goblin VPN

Goblin VPN is an Android client for importing and connecting to user-provided proxy profiles. It provides the client software only: it does not sell, operate, or provide VPN/proxy servers.

The app stores profiles and settings locally. It does not include analytics or third-party crash reporting. Optional diagnostic reports are sent only after the user enables consent and configures an HTTPS endpoint; reports are sanitized before transmission. See [PRIVACY.md](PRIVACY.md).

## Features

- Import a profile from a clipboard, QR code, deep link, or HTTPS subscription.
- Manage subscriptions, search and sort servers, check latency, and choose a primary server.
- Connect through Android's VPN/TUN interface with Xray Core.
- Configure per-app routing, DNS, excluded routes, and SOCKS settings.
- Export and restore local settings and profiles; optionally protect backup files with a password.
- Optionally protect the app with an encrypted local PIN.
- Verify update APK SHA-256 and (when configured) the signing certificate before installation.

## Supported profiles

- VLESS: TCP, WebSocket, gRPC, XHTTP, TLS, and Reality.
- VMess, Trojan, Shadowsocks, Hysteria, and Hysteria2.

Support depends on the configuration fields implemented by the bundled Xray Core.

## Build

Requirements: Android Studio/JDK 17, Android SDK 36, and NDK `27.0.12077973`.

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

The release workflow runs for `v*` tags. Configure `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` as GitHub Actions secrets before publishing. The workflow attaches the signed APK and its `.sha256` file to the GitHub Release.

## Release and support

- [Releases](https://github.com/artembakhtarov15-byte/-1/releases)
- [Report a bug](https://github.com/artembakhtarov15-byte/-1/issues/new?template=bug_report.md)
- [Request a feature](https://github.com/artembakhtarov15-byte/-1/issues/new?template=feature_request.md)
- [Contributing](CONTRIBUTING.md)

Screenshots are not included yet; they should be captured from a real Android device/emulator after building the app, rather than represented by mockups.
