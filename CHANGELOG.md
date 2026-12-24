# Changelog

## 0.3.15

- Rewrite Goblin VPN as a React + TypeScript web client preserving core profile parsing, subscriptions, Xray Core JSON generation, QR scan/share, encrypted AES-256-GCM backups, PIN app lock, themes, logs, diagnostics, and RU/EN localization.
- Remove legacy Android project files and update documentation for web development.

## 0.3.14

- Prepare the next release with a new Android version code.

## 0.3.13

- Release the complete current app feature set, including the changes from 0.3.12.1.
- Release APKs require the configured repository signing key.

## 0.3.12.1

- Fix Android SDK setup in GitHub Actions by removing the obsolete `tools` package.
- Include the completed UX, app-lock, backup encryption, update-integrity, logging, and localization work.

## 0.3.12

- Added server search and context actions for subscription servers.
- Added local tunnel status logs and the latest local crash report controls.
- Added password-protected AES-GCM backups.
- Added optional app lock with a 4–6 digit PIN and encrypted local storage.
- Verify downloaded update APK signatures as well as SHA-256 checksums.
- Added English strings for key main, settings, About, update, and security screens, plus a tag-triggered signed release workflow.
- Expanded parser and Xray configuration tests and added privacy/community documentation.
