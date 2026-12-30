# Mardas Cloak

![Mardas Cloak](./assets/readme/mardas-cloak.svg)

> Personal profiles, subscriptions, and traffic routing for desktop, Android, and the terminal

![Language](https://img.shields.io/badge/TypeScript-7.0-742bf4?style=flat-square&labelColor=292929) ![Desktop](https://img.shields.io/badge/Desktop-Electron-742bf4?style=flat-square&labelColor=292929) ![Android](https://img.shields.io/badge/Android-Kotlin-742bf4?style=flat-square&labelColor=292929) ![Version](https://img.shields.io/badge/Version-v2.2.8-742bf4?style=flat-square&labelColor=292929) ![License](https://img.shields.io/badge/License-MIT-742bf4?style=flat-square&labelColor=292929)

## Overview

This repository contains **Mardas Cloak**, a network client for Windows, macOS, Linux, Android, and Android TV. You can import connection profiles, manage subscriptions, and decide which apps and sites use a connection. A shared TypeScript core powers the desktop, Android, and terminal clients.

A personal profile can come from a link, a file, or a subscription. Before you connect, Cloak identifies the protocol and transport, checks which engine can run the profile, and shows any compatibility issues.

```text
Profile or subscription -> Compatibility check -> Connection engine -> Traffic routing
```

Cloak also offers a **built-in VPN** for users with an eligible Mozilla account. It uses Guardian, the service behind Firefox’s built-in VPN. This integration builds on work from the [Foxhole VPN project](./docs/NOTICE.md). You can use personal profiles without a Mozilla account.

## Design

Cloak uses Geist typography, neutral surfaces, and a violet accent across light and dark themes. The main window shows the selected connection and its current state. On desktop, the tray keeps connection controls available when the window is closed.

The desktop and Android interfaces support English, Persian, and Russian. Persian uses a right-to-left layout. On Android TV, you can navigate with the directional buttons on the remote.

## Features

- **Profile imports.** Preview links, JSON, and YAML before saving a connection. Check the import summary for unsupported entries.
- **Subscriptions.** Refresh a subscription over HTTPS and review the connections it provides.
- **Engine selection.** Standard builds include Xray. Extended builds add sing-box for profiles that require it.
- **Traffic routing.** Route the whole system through a tunnel or point individual desktop applications at a local SOCKS5 or HTTP proxy.
- **Split tunneling.** Include or exclude sites and applications where the platform supports it.
- **Connection controls.** Connect or disconnect from the desktop tray or the Android Quick Settings tile. A kill switch is available on supported desktop systems.
- **Offline inspection.** Check a profile file from the command line to see its format and engine requirements before importing it.

## Architecture

### Profile processing

The [profile modules](./src/profiles/) parse links and files into a common representation. The [capability checks](./src/profiles/capabilities.js) match each profile’s protocol and transport to an engine. This lets the clients explain an unsupported combination before starting a session.

### Connections and routing

The [application controller](./src/application/controller.js) handles [client commands](./src/commands.ts). The [profile session](./src/profile-session.ts) keeps the current connection active while it prepares a replacement. The [routing layer](./src/routing.ts) selects endpoints and defines which networks bypass the system tunnel.

### Interfaces

| Interface | Entry points | Purpose |
| :--- | :--- | :--- |
| Desktop application | [Main process](./gui/main.js), [preload](./gui/preload.cjs), [renderer](./gui/renderer/) | Electron windows, tray controls, and settings |
| Android and TV | [Android app](./mobile/android/app/), [Node host](./mobile/node/main.mjs) | Jetpack Compose screens, VPN service, and device controls |
| Command line | [CLI](./src/cli.ts) | Scripted commands and offline profile inspection |
| Interactive terminal | [TUI](./src/tui.ts) | Keyboard navigation and connection management |

## Quick Start

### Desktop application

Check [GitHub Releases](https://github.com/mragetsars/Mardas-Cloak/releases) for a package that matches your system. The version badge above identifies the source version.

| Platform | Package |
| :--- | :--- |
| Windows | `Mardas-Cloak-X.Y.Z-setup.exe` |
| macOS | `Mardas-Cloak-X.Y.Z-arm64.dmg` for Apple silicon or `Mardas-Cloak-X.Y.Z-x64.dmg` for Intel |
| Linux | AppImage or Debian package (`.deb`) |

Open **Locations** to choose a connection. To add a personal profile, select **My configs** → **Add config**, review the import summary, and save the profile. If an entry is unsupported, check the [profile guide](./docs/guides/PROFILES.fa.md) for the required engine.

### Building from source

Install Git, Node.js 24, and npm. Clone the repository and install the core dependencies.

```bash
git clone https://github.com/mragetsars/Mardas-Cloak.git
cd Mardas-Cloak
npm ci
```

To launch the desktop application, install its dependencies and start Electron from the repository root.

```bash
npm ci --prefix gui
npm start --prefix gui
```

The first launch builds the shared core and downloads the engine binaries. On Linux, use a graphical session with a working Electron sandbox.

### Command line

```bash
npm run build
node dist/cli.js --help
```

Run `node dist/cli.js` to open the terminal interface. To inspect a profile file you already have, replace `profiles.yaml` with its path.

```bash
node dist/cli.js profiles < profiles.yaml
```

The command reads standard input and prints a JSON summary with the format, counts and required engines. It does not start a connection or print profile addresses or credentials.

### Android

Use JDK 17, Android SDK Platform 37, Build Tools 37.0.0, NDK 27.1.12297006, CMake and `unzip`. From the repository root, run the following in Bash.

```bash
npm run prepare-android --prefix mobile
(cd mobile/android && ./gradlew testDebugUnitTest assembleDebug)
```

Look in `mobile/android/app/build/outputs/apk/debug/` for the arm64-v8a, x86_64 and universal debug APKs. The universal APK includes both architectures.

For an extended build with sing-box, use `MARDAS_EXTENDED=1 npm run prepare-android --prefix mobile` before running Gradle. To try the same engine set on desktop, run `MARDAS_EXTENDED=1 npm start --prefix gui` in Bash.

## Repository Structure

The following files and directories cover the shared core, client applications, and build tools.

```text
Mardas-Cloak/
├── src/                        # Shared TypeScript and JavaScript core
│   ├── application/            # Client commands and connection lifecycle
│   │   ├── controller.js       # Coordinates accounts, profiles, and sessions
│   │   ├── configs.js          # Personal profiles and subscriptions
│   │   └── engine.js           # Starts and stops profile engines
│   ├── profiles/               # Parsers and protocol support
│   │   ├── import.js           # Profile import and validation
│   │   └── capabilities.js     # Engine requirements
│   ├── profile-session.ts      # Active profile and connection changes
│   ├── commands.ts             # Shared client commands
│   ├── connection.ts           # Connection state and server selection
│   ├── guardian.ts             # Built-in VPN service client
│   ├── routing.ts              # System routing and endpoint selection
│   ├── split.ts                # Routing exceptions
│   ├── cli.ts                  # Command-line interface
│   └── tui.ts                  # Interactive terminal
├── gui/                        # Electron desktop application
│   ├── main.js                 # Windows, tray, and application lifecycle
│   ├── preload.cjs             # Bridge between the renderer and main process
│   ├── renderer/               # Desktop views, styles, and translations
│   └── engine-build.mjs        # Desktop engine packaging
├── mobile/                     # Android phone and TV clients
│   ├── android/app/            # Kotlin, Jetpack Compose, and VPN service
│   ├── node/main.mjs           # Android host for the shared core
│   └── scripts/                # Android build preparation
├── docs/                       # Guides, architecture, and third-party notices
├── scripts/                    # Build tools, artifact checks, and test runner
├── test/                       # Core regression tests and fixtures
├── assets/readme/              # Repository artwork
├── .github/workflows/          # Continuous integration and release automation
├── package.json                # Core dependencies and commands
├── LICENSE                     # MIT license
└── README.md                   # Project overview and usage
```

## Documentation

Start with the profile guide to check whether a connection works with your build.

- [Profiles and subscriptions](./docs/guides/PROFILES.fa.md) — supported formats, protocols, transports, and engine requirements (in Persian).
- [Architecture and development](./docs/development/ARCHITECTURE.fa.md) — how the clients share connection state and routing logic (in Persian).
- [Authentication](./docs/development/AUTH.md) — how the built-in VPN uses a Mozilla account.
- [Third-party notices](./docs/NOTICE.md) — project credits, licenses, and sources for bundled components.

## Release Verification and Offline Bundles

The [release workflow](./.github/workflows/release.yml) runs verification before packaging the clients. To build a package locally, run the command for your target.

```bash
npm run dist --prefix gui       # Desktop installer or application package
npm run build --prefix mobile   # Android release APKs
```

The build downloads and verifies the selected engines before bundling them. Standard packages include Xray. Set `MARDAS_EXTENDED=1` when packaging to include sing-box. Rebuild the APK after changing the Android engine set.

Check the target architecture, included engines, and signing identity before distributing a build. Without a configured release keystore, Android uses the debug signing configuration.

## Testing

After installing the core and desktop dependencies, run the checks in order. The two npm suites rebuild the same core files.

```bash
npm test                                     # Shared core and routing
npm test --prefix gui                        # Desktop interface and controller
node mobile/node/main.test.mjs               # Android host
xvfb-run -a npm run test:window --prefix gui  # Electron windows on Linux
```

The window tests require Xvfb and a working Electron sandbox on Linux. For Android JVM tests, prepare the Android project using the [Android build instructions](#android), then run the following from the repository root.

```bash
(cd mobile/android && ./gradlew testDebugUnitTest)
```

The [verification workflow](./.github/workflows/verify.yml) runs the full Node suites on Linux, selected native tests on Windows and macOS, and Electron window tests on all three systems. Device routing, network recovery, and installer signatures require separate checks.

## Security Model

Treat profile links, subscription URLs, QR codes, and account data as credentials. Use synthetic profiles in bug reports and screenshots.

Review the routing mode before connecting. A local proxy applies only to applications configured to use it. System routing may require administrator approval or Android VPN consent.

The build scripts verify downloaded engine archives against pinned digests. See [artifact verification](./scripts/artifacts.mjs) and [optional engine preparation](./scripts/optional-engine.mjs).

## Limitations

- The Android app requires Android 9 or newer. The package determines which CPU architectures it supports.
- The terminal exposes a subset of desktop features. Manage personal profiles and subscriptions in the desktop or Android app.
- The built-in VPN depends on account eligibility and regional availability. Personal profiles depend on their provider, transport, and installed engine.

## Contributors

This project is developed and maintained by

- **[mragetsars](https://github.com/mragetsars)**

## License

This project is licensed under the MIT License. See [LICENSE](./LICENSE) for details.
