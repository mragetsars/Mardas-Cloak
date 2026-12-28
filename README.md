<div align="center">
  <img src="assets/brand/Cloak.svg" alt="" width="90">

  <h1>Mardas Cloak</h1>

  <p>VPN and proxy client for Windows, macOS, Linux, and Android.</p>

  <a href="https://github.com/mragetsars/Mardas-Cloak/releases">Releases</a> ·
  <a href="#run-from-source">Run from source</a> ·
  <a href="https://github.com/mragetsars/Mardas-Cloak/issues">Issues</a> ·
  <a href="#persian">فارسی</a>
</div>

Mardas Cloak is an MIT-licensed fork of [Foxhole VPN](https://github.com/DierCohen/foxhole-vpn). It builds on Foxhole’s Firefox IP Protection integration and adds support for personal VPN and proxy profiles on desktop and Android.

## Features

- **Connection profiles.** Import individual links, supported JSON and YAML files, or HTTPS subscriptions. Preview profiles before saving, refresh subscriptions, and check connection health.
- **Protocol support.** Xray handles compatible VLESS, VMess, Trojan, Shadowsocks, Hysteria 2, WireGuard, SOCKS5, and HTTP(S) profiles. Extended builds use sing-box for additional compatible profiles. See the [profile compatibility guide](PROFILES.fa.md) for format and protocol limits.
- **Traffic routing.** Use whole-system routing or a local SOCKS5/HTTP proxy on desktop. Split tunneling and a desktop kill switch are available where supported.
- **Native Android controls.** Android 9 and later, including Android TV, with a VPN quick settings tile and a data widget on supported devices.
- **Languages.** The desktop and Android interfaces support English, Persian with right-to-left layout, and Russian.

Firefox IP Protection requires an eligible Mozilla account. Personal profiles use the credentials and endpoints supplied by your provider.

## Run from source

Use Node.js 24 for development, matching the repository’s build workflow.

```sh
git clone https://github.com/mragetsars/Mardas-Cloak.git
cd Mardas-Cloak
npm ci
npm run build
```

| Interface | Command |
| --- | --- |
| Desktop | Run `npm ci --prefix gui`, then `npm start --prefix gui`. |
| Terminal | Run `node dist/cli.js` for the interactive interface or add `--help` for CLI options. |
| Android | With the Android SDK, NDK, and JDK set up, run `npm run build --prefix mobile` from Bash. See the [Android development notes](mobile/NATIVE-UI.md). |

Run the core tests with `npm test`, the desktop tests with `npm test --prefix gui`, and the Android host tests with `npm test --prefix mobile`.

<a id="persian"></a>

## فارسی

مرداس کلوک یک کارخواه وی‌پی‌ان و پراکسی برای ویندوز، مک، لینوکس و اندروید است. در دسکتاپ و اندروید می‌توانید کانفیگ شخصی را از لینک یا فایل وارد کنید، اشتراک اضافه کنید و پیش از اتصال جزئیات کانفیگ را ببینید.

- [راهنمای کانفیگ‌ها، اشتراک‌ها و سازگاری پروتکل‌ها](PROFILES.fa.md)
- [راهنمای کانفیگ در دسکتاپ](CONFIGS-DESKTOP.fa.md) و [اندروید](mobile/CONFIGS.fa.md)
- [معماری پروژه و راهنمای توسعه](ARCHITECTURE.fa.md)

## License and credits

[MIT](LICENSE). The original Foxhole VPN project is by Dier Cohen. Mardas Cloak is an independent project and has no affiliation with Mozilla.
