# Mardas Cloak

> Cross-platform VPN and proxy client with personal profiles and split tunneling.

![Language](https://img.shields.io/badge/Language-TypeScript-blue) ![Desktop](https://img.shields.io/badge/Desktop-Electron-blue) ![Android](https://img.shields.io/badge/Android-Kotlin-green) ![Status](https://img.shields.io/badge/Status-In%20Progress-yellow) ![License](https://img.shields.io/badge/License-MIT-green)

## Overview

This repository contains **Mardas Cloak**, a cross-platform VPN and proxy client built with TypeScript, Electron, and Kotlin. The desktop client targets Windows, macOS, and Linux, and the Android client targets phones and Android TV. Mardas Cloak is based on [Foxhole VPN](https://github.com/DierCohen/foxhole-vpn).

A **shared Node.js core** manages connections, routing, and session state for the Electron desktop app, the native Android app, and the terminal interface. The desktop and Android apps run compatible personal profiles through Xray and can use sing-box in extended builds.

## Features

- Import personal profiles from links, supported JSON or YAML files, and HTTPS subscriptions. Preview imports, refresh subscriptions, and check connection health.
- Route traffic through a system tunnel or a local SOCKS5 and HTTP proxy on desktop. Split tunneling and a desktop kill switch are available where supported.
- Select personal profiles or use Firefox IP Protection with an eligible Mozilla account.
- Use native Android controls, including a Quick Settings tile and a data widget on supported devices.
- Use the desktop and Android interfaces in English, Persian, or Russian.

## System Architecture

| Component | Responsibility |
| --- | --- |
| Shared core | Manages connections, routing, profile parsing, and external engine processes in `src/`. |
| Desktop | Hosts the Electron main process, preload bridge, and renderer in `gui/`. |
| Android | Uses Kotlin and Jetpack Compose in `mobile/android/`. The Node host in `mobile/node/` connects the native app to the shared core. |
| Terminal | Exposes the CLI and interactive terminal UI through `src/cli.ts` and `src/tui.ts`. |

The [architecture and development guide](docs/development/ARCHITECTURE.fa.md) describes component boundaries. The [profile guide](docs/guides/PROFILES.fa.md) lists supported formats and protocol combinations. Both guides are in Persian.

## Repository Structure

The project is organized as follows:

```text
Mardas-Cloak/
├── .github/workflows/       # Verification and release workflows
├── assets/                  # Branding, routing lists, and setup resources
├── docs/                    # Guides, development notes, and upstream web demo
│   ├── archive/             # Historical guides, plans, and reviews
│   ├── development/         # Architecture and Mozilla authentication notes
│   └── guides/              # Personal profile and subscription guide
├── gui/                     # Electron desktop entry point and renderer
├── mobile/                  # Kotlin Android client and Node host
├── news/                    # In-app news feed source and signing instructions
├── reports/                 # Optional usage-report receiver
├── sandbox/                 # Container configuration for the terminal client
├── scripts/                 # Build preparation and test runner
├── src/                     # Shared core and terminal entry point
│   ├── application/         # Host coordination and engine lifecycle
│   ├── profiles/            # Profile parsing and capability checks
│   └── cli.ts               # Command-line entry point
├── test/                    # Core regression tests and fixtures
├── package.json             # Node.js dependencies and build commands
├── LICENSE                  # Source code license
└── README.md
```

## Build & Run

Use Git, Node.js 24, and npm to build from source. Installer availability is listed on [GitHub Releases](https://github.com/mragetsars/Mardas-Cloak/releases).

```sh
git clone https://github.com/mragetsars/Mardas-Cloak.git
cd Mardas-Cloak
npm ci
```

**Terminal**

```sh
npm run build
node dist/cli.js --help
```

Run `node dist/cli.js` to open the interactive terminal interface.

**Desktop**

```sh
npm ci --prefix gui
npm start --prefix gui
```

**Android**

Install JDK 17, Android SDK Platform 37, Build Tools 37.0.0, NDK 27.1.12297006, and CMake. With those tools available, run this command from Bash:

```sh
npm run build --prefix mobile
```

## Testing

Run these commands from the repository root after installing the dependencies.

| Command | Scope and expected result |
| --- | --- |
| `npm test` | Builds the core and runs its regression tests. The runner reports that every test file passed. |
| `npm test --prefix gui` | Builds the desktop runtime and runs the desktop behavior tests. The runner reports that every test file passed. |
| `node mobile/node/main.test.mjs` | Checks the Android-to-core command and state flow after the core build. The test exits with status zero. |
| `xvfb-run -a npm run test:window --prefix gui` | Checks Electron window behavior on Linux with Xvfb. Both window suites exit with status zero. |

These checks were run on Ubuntu under WSL with Node.js 24. The Android host test exercises the Node side of the app. Native Android builds, installed packages, and live VPN sessions require separate verification.

## Limitations

- Android requires Android 9 or newer. The native mobile client targets Android.
- The terminal interface covers a subset of desktop features. Manage personal profiles and subscriptions from the desktop or Android app.
- Compatibility depends on the profile format and the engine included in the build. The profile guide documents the supported combinations.

## Contributors

* **[mragetsars](https://github.com/mragetsars)** — Mardas Cloak maintainer
* **[Dier Cohen](https://github.com/DierCohen)** — original Foxhole VPN author

## License and Data Rights

The project source uses the [MIT License](LICENSE). See the [third-party notices](docs/NOTICE.md) for bundled fonts, flags, routing data, and separately licensed components.
