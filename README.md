# Dumbphone: The intentional Android launcher

A free, open-source, native Android launcher designed to reduce visual noise and add intentional friction before opening selected apps.

## What it does

- Text-only app drawer with search.
- Optional five-second pause for apps selected by the user.
- Three concise goals on the home screen.
- Local daily active-screen and unlock metrics on Android 9+, when Usage Access is enabled.
- System, dark and light themes.

The pause applies to launches made through Dumbphone. Android notifications, Recents, links and other entry points are not intercepted, so the feature is intentionally described as a pause rather than a global block.

Usage events and goals stay on the device. Application backup is disabled and the app has no network permission.

## Technical stack

- Kotlin and Jetpack Compose
- MVVM with unidirectional UI state
- Dagger Hilt
- Preferences DataStore
- `LauncherApps` for launcher activities and Android profiles
- Minimum SDK 26; target/compile SDK 35

## Build

Use JDK 17. The repository includes a Gradle wrapper and `.java-version`.

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Release builds are deliberately unsigned unless all four environment variables below are present:

```text
DUMBPHONE_KEYSTORE_PATH
DUMBPHONE_KEYSTORE_PASSWORD
DUMBPHONE_KEY_ALIAS
DUMBPHONE_KEY_PASSWORD
```

Never commit a keystore or its credentials. A CI workflow verifies tests, lint, debug compilation and the minified release bundle.

## Performance measurement

The `benchmark` module measures cold startup and app-drawer frame timing on a physical device or emulator. Run:

```bash
./gradlew :benchmark:connectedBenchmarkAndroidTest
```

The release package also includes startup baseline-profile rules so Android can precompile the launcher's hottest paths.

## Installation

1. Build and install the APK.
2. Open Android Settings > Apps > Default apps > Home app.
3. Select Dumbphone.

## Known interaction limitations

- The pause does not intercept launches outside Dumbphone.
- Drawer gestures are intentionally unchanged in the current implementation and still need a dedicated navigation/gesture pass.
- A dedicated accessibility pass is still required before production release.

## License

MIT. See [LICENSE](LICENSE).
