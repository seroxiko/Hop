# Contributing to Hop

Thank you for your interest in contributing to **Hop**! Whether you are fixing a bug, adding a translation, designing a map theme, or improving compatibility on another Android ROM, your help is welcome.

## Development Setup

1. Install **JDK 17 or 21** and the **Android SDK** (API 35 platform, Build Tools 36.0.0).
2. Clone the repository and open it in Android Studio, or build from the command line:

```bash
./gradlew :app:assembleDebug :probe:assembleDebug
```

## Running Tests & Lint

Before opening a pull request, verify that all unit tests, Robolectric UI tests, and Android Lint pass with zero errors:

```bash
./gradlew :app:testDebugUnitTest
./gradlew -PuiTests :app:testDebugUnitTest
./gradlew :app:lintDebug
```

## Adding a Translation

1. Copy `app/src/main/res/values/strings.xml` to `app/src/main/res/values-<lang>/strings.xml` (and optionally `probe/src/main/res/values-<lang>/strings.xml`).
2. Keep format placeholders (`%1$s`, `%1$d`, `%1$.2f`, etc.) intact and keep `map_retry_keyword` matching a substring of both `map_unavailable_retry` and `map_update_retry`.
3. Register the locale in:
   - `app/src/main/res/xml/locales_config.xml`
   - `app/src/main/java/dev/hop/gps/AppLocale.java`
4. Run `-PuiTests :app:testDebugUnitTest` to verify every locale loads and formats cleanly.

## Adding a Map Theme

1. Add a new enum entry to `app/src/main/java/dev/hop/gps/MapStyle.java` with its color tokens and localized subtitle string resource.
2. Style its HUD controls in `MapHud.java` and marker artwork in `MapIcons.java`.
3. Run `-PuiTests :app:testDebugUnitTest` to verify vector style JSON generation, glyph assets, and responsive layout across all 12 screen configurations.

## Scope & Security Guidelines

Please preserve Hop's core design principles:
- **Zero location permissions** in `AndroidManifest.xml`.
- **No automatic changes** to Android Developer Options or mock-location prompts on launch.
- **LSPosed safety boundaries**: `HopModule` must remain scoped to `FLAG_DEBUGGABLE` non-system apps, retain the `signature`-level broadcast permission, and preserve mock metadata (`isMock = true`, `hop_test = true`).

## Pull Requests

- Keep commits focused and descriptive.
- Include screenshots or screen recordings for UI or map style changes.
- Update `CHANGELOG.md` under an `Unreleased` section when adding user-visible changes.
