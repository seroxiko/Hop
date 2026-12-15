# Security Policy

## Supported Versions

| Version | Supported |
| :--- | :--- |
| `1.0.x` | Yes |
| `< 1.0.0` | No — please upgrade to `1.0.0` or newer |

## Security Architecture & Design Boundaries

Hop is engineered with explicit safety boundaries:

- **Minimal Permissions**: Hop declares only `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, and `POST_NOTIFICATIONS`. Transitive location and Wi-Fi permissions from third-party libraries are explicitly stripped during manifest merging.
- **No Root or System Patching**: Hop never requests root access, never modifies system partitions, and never alters Developer Options.
- **Scoped LSPosed Module (`HopModule`)**:
  - Activates only in the main process of non-system applications with `ApplicationInfo.FLAG_DEBUGGABLE`.
  - Rejects system server (`android`) and non-debuggable apps.
  - Protects coordinate broadcasts with a `signature`-level Android permission (`dev.hop.gps.SEND_FIX`).
  - Explicitly flags injected fixes with `Location.setMock(true)` (API 31+) and `hop_test=true`.
  - Automatically expires fixes after 3 seconds if the controller stops or disconnects.
- **Hardened GPX Import (`Gpx`)**:
  - Rejects null bytes, `<!DOCTYPE`, `<!ENTITY`, and external XML entities.
  - Caps input file size at 5 MB, XML nesting depth at 64, and waypoint count at 5,000.

## Reporting a Vulnerability

If you discover a security issue (such as a permission bypass, XML/GPX parser vulnerability, or unintended hook escalation):

1. **Do not** open a public issue with exploit details.
2. Use GitHub's **Private Vulnerability Reporting** (Security → Advisories → Report a vulnerability) on this repository.
3. Include affected version, Android API level, reproduction steps, and potential impact.

We will acknowledge reports within 72 hours and work on a fix before coordinated public disclosure.
