# Changelog

All notable changes to **Hop** are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0] - 2026-12-15

### Added
- **Multi-language support (6 languages)**: English (default), Russian (`ru`), German (`de`), Spanish (`es`), French (`fr`), and Simplified Chinese (`zh-CN`), with an in-app **Language** switcher in Settings and Android 13+ `locales_config.xml` Per-App Language support.
- **Route Mode floating side toolbar**: Compact themed vertical rail below the Settings button (shown only in Route mode) with quick controls for cycling speed presets (long-press to customize), adding/finishing waypoints, undoing the last point (long-press to clear route), looping, preview/pause, GPX import, and GPX export.
- **7 curated map & UI themes**: `Hop`, `Anchor`, `Stroke`, `Mirage` (Dark OLED), `Shift`, `Moss`, and `Flip`, complete with live mini-swatch theme picker and redesigned Settings menu.
- **GPU vector map engine**: Replaced raster tile rendering with MapLibre Native OpenGL ES (`13.8.0`), OpenStreetMap Shortbread vector tiles, automatic VersaTiles failover, and bundled Noto Sans Latin & Cyrillic SDF glyphs.
- **Universal device compatibility**: Full OpenGL ES rendering (no Vulkan hardware requirement), 4-ABI native packaging (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`), and expanded Android 8–16 LSPosed `LocationManager` hook support across `gps`, `network`, `fused`, and `passive` providers.
- **Open-source release packaging**: MIT License, English documentation, CI workflow, issue/PR templates, ProGuard rules, and environment-based release signing configuration.

### Changed
- Migrated application & LSPosed module identifiers to `dev.hop.gps` (`HopModule`) and `dev.hop.probe` (`Hop Probe`).
- Updated foreground service, map status indicators, dialogs, and **Hop Probe** to use localized string resources throughout.
- Removed unused MapLibre transitive permissions (`ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACCESS_WIFI_STATE`) via manifest merger directives.

### Fixed
- Fixed MapLibre initialization order relative to custom OkHttp client setup.
- Fixed antimeridian longitude wrapping on map tap, offline tile failover retry recovery, HTTP 404 ocean tile handling, route middle-waypoint redraw hashing, and Android 13+ `RECEIVER_EXPORTED` receiver registration in `HopModule`.

## [0.7.1] - 2026-12-13

### Added
- Unified **Smali** and **LSPosed** delivery methods in a single APK (`dev.vector.gps.standard`).
- Two initial map themes (`Hop` and `Anchor`) with raster OpenStreetMap tiling.
- Fixed-point simulation, route playback, speed presets, favorites, and GPX import/export.
