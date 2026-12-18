# Contributing

## Build and test

Install JDK 17, Android SDK 36, and NDK `27.0.12077973`, then run:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

For a signed release, use the GitHub Actions workflow and configure signing material only as repository secrets. Never commit keystores, passwords, private profile links, or generated APKs.

## Code style

- Keep changes focused and follow existing Kotlin and Jetpack Compose patterns.
- Put user-visible text in Android string resources; update translations where applicable.
- Avoid logging profile URLs, UUIDs, passwords, or generated Xray configuration.
- Add focused JUnit tests for parser, configuration, and other behavior changes.
- Do not add analytics or crash-reporting SDKs.

## Pull requests

1. Describe the user-visible change and any security/privacy implications.
2. Include test/build results and screenshots for UI changes when available.
3. Keep unrelated refactors out of the pull request.
4. Link related GitHub issues and note any setup required to reproduce the change.
