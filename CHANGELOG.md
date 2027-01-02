# Changelog

## 0.4.0

- Show live upload and download totals from native TUN byte counters instead of packet counts.
- Record per-day traffic history during VPN sessions and save the final counter values on disconnect.
- Synchronize Android and web app version metadata for the release.

## 0.3.16

- Version bump with a new Android version code; no functional changes since 0.3.15.

## 0.3.15

- Add the React + TypeScript web client for profile management, Xray Core JSON generation, encrypted backups, themes, and RU/EN localization.
- Keep the Android VPN client and add image-based QR import, stricter network/exported-component settings, ARM-only APK splits, and v2/v3 release signature verification.
- Publish separate ARM Android APKs and the web client archive from the same release.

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
