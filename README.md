<div align="center">

<h1>
  <img src="docs/icon.svg" width="44" height="44" align="absmiddle" alt="Hop icon" />&nbsp; Hop
</h1>

**Privacy-first Android GPS test simulator & GPX route player with a 60/120 fps GPU vector map**

[![Version](https://img.shields.io/badge/version-1.1.0-6b4eff.svg?style=flat-square)](https://github.com/seroxiko/Hop/releases/tag/v1.1.0)
[![Android CI](https://github.com/seroxiko/Hop/actions/workflows/android-ci.yml/badge.svg)](https://github.com/seroxiko/Hop/actions/workflows/android-ci.yml)
[![Android](https://img.shields.io/badge/Android-8.0%E2%80%9317%20(API%2026%E2%80%9337)-3ddc84.svg?style=flat-square)](https://developer.android.com/)
[![Map](https://img.shields.io/badge/MapLibre-OpenGL%20ES-00b894.svg?style=flat-square)](https://maplibre.org/)
[![Themes](https://img.shields.io/badge/Themes-7%20(incl.%20OLED)-ff6b35.svg?style=flat-square)](#map--ui-themes)
[![Languages](https://img.shields.io/badge/Languages-6-2979ff.svg?style=flat-square)](#languages)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg?style=flat-square)](LICENSE)

[Download](https://github.com/seroxiko/Hop/releases/latest) · [Screenshots](#screenshots) · [Features](#highlights) · [Themes](#map--ui-themes) · [Route Toolbar](#route-mode--side-toolbar) · [Delivery Modes](#delivery-modes) · [Build](#building-from-source)

</div>

---

**Hop** is a lightweight, open-source Android GPS simulator and route playback utility built for mobile developers, QA engineers, and navigation testing. It packs a hardware-accelerated MapLibre vector map, **7 curated map & UI themes**, **6 languages**, a **floating Route Mode side toolbar** with GPX import/export, and **two delivery backends** (**Smali** system mock provider & **LSPosed** scoped hook) into a single APK — without ever requesting location permissions.

> **Disclaimer — Intended for Testing & Development**
> Hop is designed strictly for legitimate software development, QA verification, and privacy-preserving location testing. It never requests access to your real device location, never requests root permissions, never modifies system settings automatically, and always marks simulated fixes as mock locations (`isMock = true`, `hop_test = true`). Please respect local laws and third-party terms of service.

---

## Screenshots

Captured on a physical Android device running **Hop** (MapLibre Native OpenGL ES vector rendering):

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/01-moscow-metro-hop.png" width="245" alt="Hop theme in Moscow with metro badges and exit numbers" />
      <br />
      <strong>Moscow · Metro &amp; Exit Numbers</strong>
      <br />
      <sub>Line-colored M badges, numbered exits &amp; quick route button</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/02-paris-mirage-route.png" width="245" alt="Mirage OLED theme with Route Mode side rail in Paris" />
      <br />
      <strong>Paris · Mirage OLED + Route Rail</strong>
      <br />
      <sub>Dark OLED theme, looped Seine route &amp; side toolbar</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/05-amsterdam-moss-route.png" width="245" alt="Moss theme with Route Mode in Amsterdam" />
      <br />
      <strong>Amsterdam · Moss + Route Mode</strong>
      <br />
      <sub>Nordic atlas canals, speed presets &amp; GPX controls</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/03-london-anchor-settings.png" width="245" alt="Settings menu in London with Anchor theme" />
      <br />
      <strong>London · Anchor &amp; Settings</strong>
      <br />
      <sub>Method, Themes, Language, ms Interval &amp; GitHub Star</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/04-newyork-flip-themes.png" width="245" alt="7 Themes picker in New York with Flip theme" />
      <br />
      <strong>New York · 7 Live Themes</strong>
      <br />
      <sub>Instant palette switching with mini map previews</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/06-berlin-stroke-languages.png" width="245" alt="6 Languages picker in Berlin with Stroke theme" />
      <br />
      <strong>Berlin · Stroke &amp; 6 Languages</strong>
      <br />
      <sub>In-app switcher + Android 13+ Per-App Language</sub>
    </td>
  </tr>
</table>

---

## Highlights

- **Crisp GPU Vector Map** — Powered by [MapLibre Native (OpenGL ES)](https://maplibre.org/) rendering OpenStreetMap Shortbread vector tiles (`vector.openstreetmap.org`) with automatic failover to [VersaTiles](https://versatiles.org/) and bundled Noto Sans SDF glyphs for sharp typography at any screen density.
- **Line-Colored Metro Badges & Exit Numbers** — Displays color-coded **`M`** emblems at subway stations (`z ≥ 11.5`) and numbered exit badges (`z ≥ 14.5`) fetched from OpenStreetMap with local 7-day disk caching.
- **7 Built-In Map & UI Themes** — Live-switchable palettes across map layers, pins, arrows, dialogs, and HUD buttons, including a true night OLED theme (**Mirage**).
- **Quick Route Toggle & Side Toolbar** — Dedicated one-tap Route/Point toggle right under the Settings button, plus a floating side rail in Route mode: cycle speed presets (long-press to customize), add/finish waypoints, undo last point (long-press to clear route), toggle loop, preview/pause playback, and import/export GPX.
- **Configurable Update Interval (ms)** — Tune GPS publish frequency from `50 ms` to `5000 ms` (`250 ms` default) via presets or custom input, applied live.
- **6 Languages + Per-App Locale** — English, Russian, German, Spanish, French, and Simplified Chinese, switchable directly in Settings or via Android 13+ Per-App Language.
- **Dual Delivery Engines** — Switch between Android's system test-provider API (**Smali**, default) and a built-in **LSPosed** Xposed module for debuggable apps.
- **Broad Device Compatibility** — Android 8.0 through Android 17 (API 26–37), OpenGL ES rendering (no Vulkan hardware requirement), universal 4-ABI packaging (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`), adaptive layout for phones, foldables, tablets, split-screen, and keyboard/mouse input.
- **Zero Location Permissions** — Hop never declares `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACCESS_WIFI_STATE`, or `SYSTEM_ALERT_WINDOW`.

---

## Map & UI Themes

Open **⚙ Settings → Appearance** to switch themes live without interrupting an active GPS session:

| Theme | Aesthetic | Mode |
| :--- | :--- | :--- |
| **Hop** *(default)* | Lilac pop cartography, yellow pin, tilted neo-brutalist action button | Light |
| **Anchor** | Warm parchment palette, burnt-orange pin, classic pill controls | Light |
| **Stroke** | Architectural ink blueprint, crisp monochrome lines & hard shadows | Light |
| **Mirage** | Deep carbon night palette with mint accents for AMOLED displays | Dark OLED |
| **Shift** | Industrial hardware tones with tactile matte controls | Light |
| **Moss** | Nordic atlas greens with calm organic surfaces | Light |
| **Flip** | Ice-blue map paired with vibrant indigo gradient controls | Light |

---

## Languages

Open **⚙ Settings → Language** (or Android 13+ **System Settings → Apps → Hop → Language**) to switch between:

- **System default**
- **English** (`en`)
- **Русский** (`ru`)
- **Deutsch** (`de`)
- **Español** (`es`)
- **Français** (`fr`)
- **简体中文** (`zh-CN`)

---

## Route Mode & Side Toolbar

Switch to Route mode via the dedicated **Route toggle button** right below the Settings gear (or **⚙ Settings → Route**) to reveal the themed vertical toolbar:

| Button | Tap Action | Long-Press Action |
| :--- | :--- | :--- |
| **Speed** *(km/h)* | Cycle through 3 speed presets (`5`, `15`, `50` km/h by default) | Open custom speed editor (`0.1–300 km/h`) |
| **`+` / `✓`** | Start / finish placing waypoints by tapping the map | — |
| **Undo** | Remove the last waypoint | Clear entire route (with confirmation) |
| **Loop** | Toggle closed-loop playback (connect last point to first) | — |
| **Play / Pause** | Preview route locally or pause/resume active playback | — |
| **Import** | Load a `.gpx` file (`trkpt` / `rtept`, UTF-8, 2–5,000 points, max 5 MB) | — |
| **Export** | Save the current route to a standard GPX 1.1 file (`Hop.gpx`) | — |

Additional route utilities — **Add current position**, **Reverse route**, **Restart route**, and total distance — are available under **⚙ Settings → Options & GPX**. A sample route (`example.gpx`) is bundled in this repository.

---

## Delivery Modes

Hop bundles two independent delivery backends under **⚙ Settings → Method** (stop any active session before switching):

### 1. Smali *(default on first launch)*

Uses Android's standard `LocationManager` test-provider API.

1. Ensure Location is enabled on the device and stop any other active GPS simulator.
2. Open **⚙ Settings → Check GPS** to verify that your ROM / mock-location setup allows creating, enabling, and removing a temporary test provider (no coordinates are sent during the check).
3. Tap anywhere on the map (or enter exact coordinates / pick a favorite) and tap **Start**.
4. Hop publishes synchronized fixes at the configured interval (`250 ms` default, tunable `50–5000 ms`) to `gps` and — only if already present and enabled — `network`.
5. Tap **Stop** (or the **Stop** action in the foreground notification) to cleanly remove the test providers.

Hop never modifies Developer Options or shows mock-location nag prompts on launch.

### 2. LSPosed *(scoped debuggable receiver)*

Built-in Xposed API 82 module for isolated testing without touching system-wide GPS providers.

1. Open **⚙ Settings → Method → LSPosed**.
2. In LSPosed Manager, enable the **Hop** module (`dev.hop.gps`) and add your `debuggable` target app to its scope.
3. Force-stop and relaunch the target app after changing LSPosed scope.
4. Set the receiver package in **⚙ Settings → Target app**, pick a point or route, and tap **Start**.

**LSPosed hook coverage (Android 8–17):**
- Providers: `gps`, `network`, `fused`, `passive`
- Methods: `getLastKnownLocation`, `getCurrentLocation` (API 30+), `requestLocationUpdates` (all `LocationListener` overloads), `requestSingleUpdate` (legacy), `isProviderEnabled`, `removeUpdates`

---

## Controls & Accessibility

- **Touch**: Tap to place pin or waypoint; drag with one or two fingers to pan; pinch or double-tap to zoom; long-press the map or Start/Stop button to open Settings.
- **Active Fixed Pin Guard**: Tapping the map while a fixed point is transmitting asks for confirmation before relocating the pin.
- **Keyboard & Mouse**: `Menu` / `F1` opens Settings, `+` / `-` or scroll wheel zooms, `Home` centers on the marker, right-click opens Settings.

---

## Privacy & Security Architecture

- **No tracking, analytics, or telemetry.**
- **Zero location permissions.** Hop declares only `INTERNET`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `ACCESS_MOCK_LOCATION`, and optional `POST_NOTIFICATIONS` (for the Stop notification button on Android 13+).
- **Strict LSPosed scoping:** `HopModule` activates only inside the main process of non-system apps marked `FLAG_DEBUGGABLE`, authenticates coordinate broadcasts with a `signature`-level permission (`dev.hop.gps.SEND_FIX`), and expires stale fixes after 3 seconds.
- **Map network traffic:** Vector map tiles are fetched directly from OpenStreetMap / VersaTiles. Tile servers only see your IP address and requested tile coordinates (`z/x/y`) — never your marker position, favorites, or GPX files.
- **Hardened GPX parser:** Rejects null bytes, `<!DOCTYPE`, `<!ENTITY`, and external XML entities; caps file size at 5 MB, nesting depth at 64, and waypoint count at 5,000.

See [SECURITY.md](SECURITY.md) for details and private vulnerability reporting.

---

## Building from Source

### Prerequisites

- **JDK 17 or 21** (Android Studio JBR recommended)
- **Android SDK** with Platform 37 (Android 17) & Build Tools 36.0.0
- Included **Gradle Wrapper 9.6.0** (Android Gradle Plugin 9.3.3)

### Build & Test Commands

```bash
# Build Hop debug APK
./gradlew :app:assembleDebug

# Run JVM unit tests
./gradlew :app:testDebugUnitTest

# Run full Robolectric UI, localization & multi-screen tests (57 tests)
./gradlew -PuiTests :app:testDebugUnitTest

# Run Android Lint
./gradlew :app:lintDebug
```

On Windows PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat -PuiTests :app:testDebugUnitTest :app:lintDebug
```

To compile against a local Xposed API jar instead of Maven, pass `-PxposedJar=/path/to/api-82.jar`.

### Release Signing

Release builds read keystore credentials from environment variables so signing keys are never committed to Git:

```bash
export HOP_KEYSTORE=/path/to/release.jks
export HOP_KEYSTORE_PASSWORD=...
export HOP_KEY_ALIAS=...
export HOP_KEY_PASSWORD=...
./gradlew :app:assembleRelease
```

---

## Contributing

Contributions — especially new translations, map themes, and OEM compatibility improvements — are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request.

---

## Credits & License

- Map data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright) (ODbL)
- Vector rendering by [MapLibre Native](https://github.com/maplibre/maplibre-native)
- Fallback vector tiles & Noto Sans glyphs via [VersaTiles](https://versatiles.org/)

Released under the [MIT License](LICENSE).
