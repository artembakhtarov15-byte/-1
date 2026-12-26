# Privacy policy

Goblin VPN is a client application. It does not provide VPN/proxy servers and has no built-in analytics, advertising SDK, or third-party crash-reporting SDK. This policy covers the Android app and the browser-based web client.

## Android app data

Imported proxy profiles (including their connection credentials), subscription metadata, app preferences, traffic history, cached update APKs, and local tunnel/crash logs are stored in the application's private storage. The app does not enable Android cloud backup. Uninstalling the app removes its private files.

SOCKS5 credentials and the app-lock PIN verifier are stored using Android Keystore-backed encrypted preferences. The PIN itself is not stored; the app stores a salted SHA-256 verifier inside encrypted preferences. The About screen derives a short device identifier from Android ID locally; it is not automatically sent to the project.

Backups can contain profile connection credentials. Keep exported files private. Password-protected backups use PBKDF2-HMAC-SHA256 and AES-256-GCM; an encrypted backup cannot be restored without its password. SOCKS5 passwords and Android app permissions are not exported.

## Web client data

The web client stores profiles, subscription metadata, settings, logs, session history, traffic history, and backups in the browser's `localStorage`. This data remains in that browser profile until the user clears it. Avoid using a shared or untrusted browser profile for sensitive proxy credentials. Password-protected backups use PBKDF2-HMAC-SHA256 and AES-256-GCM.

The web client cannot create an operating-system VPN tunnel. Its connection screen is a local simulation; it can still contact third-party services for update checks, HTTPS subscription imports, and optional Cloudflare/Google connectivity checks. Those services and any subscription providers may process request data under their own policies.

## Optional diagnostic reports

The Android app can send a diagnostic report to an HTTPS endpoint chosen by the user. This feature is disabled unless the user opts in and configures the destination. Reports may include app/Android versions, connection status, ping-check text, and sanitized error details. Profile URLs, common credential fields, IPv4 addresses, and email addresses are redacted before sending. The endpoint is operated by whoever the user configures, not by this project. Check the report before enabling or sending it; sanitization cannot guarantee that every sensitive value in arbitrary error text is removed.

Local crash logs remain on the device unless the user explicitly copies or shares them. The web client currently stores diagnostic-consent and endpoint preferences locally but does not automatically transmit reports.

## Network connections

The Android app connects to user-provided proxy servers and HTTPS subscription/update endpoints. Update checks use the GitHub API. The optional connectivity/ping check may contact Cloudflare; subscription refreshes contact the subscription URLs saved by the user. The web client may contact GitHub for update information, Cloudflare or Google for connectivity checks, and user-provided HTTPS subscription URLs. These service operators and proxy providers may process connection data according to their own policies. Do not import profiles from sources you do not trust.

## Contact

For privacy questions, open a GitHub issue at <https://github.com/artembakhtarov15-byte/-1/issues>. Do not include profile links, credentials, or personal data in a public issue.
