# Mardas Cloak

![Mardas Cloak](./assets/readme/mardas-cloak.svg)

> VPN and proxy connections for desktop, Android and the terminal

![Language](https://img.shields.io/badge/Language-TypeScript-742bf4?style=flat-square&labelColor=292929) ![Desktop](https://img.shields.io/badge/Desktop-Electron-742bf4?style=flat-square&labelColor=292929) ![Android](https://img.shields.io/badge/Android-Kotlin-742bf4?style=flat-square&labelColor=292929) ![Version](https://img.shields.io/badge/Version-v2.2.8-742bf4?style=flat-square&labelColor=292929) ![License](https://img.shields.io/badge/License-MIT-742bf4?style=flat-square&labelColor=292929)

[Quick start](#quick-start) · [Profile compatibility](docs/guides/PROFILES.fa.md) · [Development](#architecture) · [Testing](#testing)

## Overview

**Mardas Cloak** lets you choose a connection, decide which traffic should use it and check the result. The desktop app runs on Windows, macOS and Linux. The Android app supports phones and TVs. A terminal client exposes the shared core for interactive use and scripting.

Use a personal profile from a provider you trust, or sign in with an eligible Mozilla account for Firefox IP Protection. The desktop and Android apps show which profiles the installed engines can run before you connect.

### Choose a starting point

| Goal | Start here |
| --- | --- |
| Try the desktop client | [Build and open the app](#desktop-application), then open **Locations**. |
| Import a profile | Open **My configs** under **Locations** and select **Add config**. Check the preview before saving. |
| Check an unfamiliar file offline | Use the [command line](#command-line) to list protocol and engine requirements. |
| Build for a phone or TV | Follow the [Android build](#android) and choose an APK for your device. |
| Work on the client | Start with [architecture](#architecture) and the [verification commands](#testing). |

## Design

Cloak uses Geist typography, light and dark surfaces and a violet mark. Connection state is shown in the main window and tray. The desktop and Android interfaces support English, Persian with right-to-left layout, and Russian. On Android TV, navigation uses the remote's directional controls.

## Features

- **Personal profiles.** Preview supported links, JSON, YAML and HTTPS subscriptions. Refresh a subscription and inspect individual connections.
- **Routing.** On desktop, choose a system tunnel or a local SOCKS5 and HTTP proxy. A local proxy serves applications configured to use it.
- **Split tunneling.** Select sites or applications for routing exceptions where the platform supports them.
- **Connection controls.** Use the desktop tray, Android Quick Settings tile or the app itself. A desktop kill switch is available on supported systems.
- **Engine selection.** Standard builds include Xray. Extended builds add sing-box for profiles that require it. Check the protocol and transport together.

## Architecture

```text
Electron desktop     Android / TV       Terminal
      |                   |                 |
   preload           Node host            CLI / TUI
      +-------------------+-----------------+
                          |
                Shared TypeScript core
                          |
            Connection, routing and session state
```

### Shared core

The [command definitions](src/commands.ts) and [application controller](src/application/controller.js) coordinate client requests. The [profile modules](src/profiles/) parse inputs and identify engine requirements. The [profile session](src/profile-session.ts) manages the selected connection.

### Interfaces

| Client | Entry points | Responsibility |
| --- | --- | --- |
| Desktop | [Main process](gui/main.js) · [Preload](gui/preload.cjs) · [Renderer](gui/renderer/) | Native windows, tray, local controls and settings |
| Android | [Kotlin app](mobile/android/app/) · [Node host](mobile/node/main.mjs) | Compose screens, VPN service and device controls |
| Terminal | [CLI](src/cli.ts) · [TUI](src/tui.ts) | Commands, interactive navigation and offline profile inspection |

## Quick Start

Use Git, Node.js 24 and npm. Run the following commands in a terminal from the directory where you want the checkout.

```sh
git clone https://github.com/mragetsars/Mardas-Cloak.git
cd Mardas-Cloak
npm ci
```

### Desktop application

```sh
npm ci --prefix gui
npm start --prefix gui
```

The first launch builds the shared core and prepares the engine binaries. It requires network access. On Linux, use a graphical session with a working Electron sandbox.

Open **Locations** and choose a connection. For a personal profile, review the import summary and check that its engine is available. If the preview reports unsupported entries, check the [profile guide](docs/guides/PROFILES.fa.md) before changing network settings.

### Command line

```sh
npm run build
node dist/cli.js --help
```

Run `node dist/cli.js` to open the terminal interface. To inspect a profile file you already have, replace `profiles.yaml` with its path.

```sh
node dist/cli.js profiles < profiles.yaml
```

The command reads standard input and prints a JSON summary with the format, counts and required engines. It does not start a connection or print profile addresses or credentials.

### Android

Use JDK 17, Android SDK Platform 37, Build Tools 37.0.0, NDK 27.1.12297006, CMake and `unzip`. From the repository root, run the following in Bash.

```sh
npm run prepare-android --prefix mobile
(cd mobile/android && ./gradlew testDebugUnitTest assembleDebug)
```

Look in `mobile/android/app/build/outputs/apk/debug/` for the arm64-v8a, x86_64 and universal debug APKs. The universal APK includes both architectures.

### Extended builds

To include sing-box, set `MARDAS_EXTENDED=1` for the preparation or packaging command. For example, in Bash you can run `MARDAS_EXTENDED=1 npm start --prefix gui` or `MARDAS_EXTENDED=1 npm run prepare-android --prefix mobile`. Rebuild the APK after changing the Android engine set.

## Repository Structure

```text
Mardas-Cloak/
├── .github/workflows/    Verification and release workflows
├── assets/               Brand artwork, routing lists and setup resources
├── docs/                 Guides, notices and the upstream web demo
├── gui/                  Electron main process, preload and renderer
├── mobile/
│   ├── android/          Kotlin, Jetpack Compose and VPN service
│   └── node/             Android host for the shared core
├── scripts/              Build preparation, artifact checks and test runner
├── src/
│   ├── application/      Shared client commands and engine lifecycle
│   ├── profiles/         Formats, protocol parsing and capabilities
│   ├── cli.ts            Command-line entry point
│   └── tui.ts            Interactive terminal
└── test/                 Core regression tests and fixtures
```

## Documentation

| Topic | Reference |
| --- | --- |
| Profile imports and supported combinations | [Profiles and subscriptions](docs/guides/PROFILES.fa.md) (Persian) |
| Components and data flow | [Architecture and development](docs/development/ARCHITECTURE.fa.md) (Persian) |
| Mozilla account integration | [Authentication notes](docs/development/AUTH.md) |
| Fonts, flags, lists and external engines | [Third-party notices](docs/NOTICE.md) |

## Builds and Releases

Check [GitHub Releases](https://github.com/mragetsars/Mardas-Cloak/releases) for published packages. The version badge reflects the source version. If no compatible package is available, use the source instructions above.

Run `npm run dist --prefix gui` to package the desktop client or `npm run build --prefix mobile` to assemble Android release APKs. Check the actual signing identity before distributing a build. Without a configured release keystore the Android build uses the debug signing configuration.

## Testing

Run the first three commands in order from the repository root after installing the core and desktop dependencies. The two npm suites rebuild shared files.

| Command | What it checks |
| --- | --- |
| `npm test` | Core behavior, routing, profiles and session handling |
| `npm test --prefix gui` | Desktop controls, localization and integration with the core |
| `node mobile/node/main.test.mjs` | Commands and state transitions in the Android Node host |
| `xvfb-run -a npm run test:window --prefix gui` | Electron windows on Linux with Xvfb and a working sandbox |
| `(cd mobile/android && ./gradlew testDebugUnitTest)` | Android JVM tests after native preparation |

See the [verification workflow](.github/workflows/verify.yml) for the checks run on GitHub. A passing host test covers the host code. Device routing, network recovery and signed installers need separate verification.

## Security Model

- Treat profile links, subscription URLs, account data and QR codes as credentials. Use synthetic examples in reports and screenshots.
- Review the route before connecting. A proxy applies only to configured applications. System routing may require administrator approval or Android VPN consent.
- The build scripts check downloaded engine archives against pinned digests. See [artifact verification](scripts/artifacts.mjs) and [optional engine preparation](scripts/optional-engine.mjs).

## Limitations

- The Android app requires Android 9 or newer. Supported ABIs depend on the package.
- The terminal exposes a subset of desktop features. Manage personal profiles and subscriptions in the desktop or Android app.
- Availability of Firefox IP Protection depends on account eligibility and service availability. Personal profiles depend on their provider, transport and installed engine.

## Contributors

- **[mragetsars](https://github.com/mragetsars)** — Mardas Cloak maintainer
- **[Dier Cohen](https://github.com/DierCohen)** — author of [Foxhole VPN](https://github.com/DierCohen/foxhole-vpn), the original project

## License

The source is distributed under the [MIT License](LICENSE). Bundled fonts, flags, routing data and other components retain their [respective licenses](docs/NOTICE.md).
