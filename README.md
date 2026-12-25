<p align="center">
  <img src="docs/assets/icon.png" width="104" alt="Carbon">
</p>

<h1 align="center">Carbon</h1>

<p align="center">A free VPN for networks that fight back.</p>

<p align="center">
  <a href="https://github.com/sinamp00/Carbon/releases/latest"><img src="https://img.shields.io/github/v/release/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&label=release" alt="Latest release"></a>
  <a href="https://github.com/sinamp00/Carbon/releases"><img src="https://img.shields.io/github/downloads/sinamp00/Carbon/total?style=flat-square&color=F2F2EE&labelColor=0B0B0C&label=downloads" alt="downloads"></a>
  <a href="https://github.com/sinamp00/Carbon/stargazers"><img src="https://img.shields.io/github/stars/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&logo=github&logoColor=white&label=stars" alt="GitHub stars"></a>
  <a href="https://github.com/sinamp00/Carbon/forks"><img src="https://img.shields.io/github/forks/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&logo=github&logoColor=white&label=forks" alt="GitHub forks"></a>
  <a href="https://t.me/Carbon_git"><img src="https://img.shields.io/badge/Telegram-Carbon__git-F2F2EE?style=flat-square&labelColor=0B0B0C&logo=telegram&logoColor=white" alt="Telegram"></a>
  <img src="https://img.shields.io/badge/Android-7%2B-F2F2EE?style=flat-square&labelColor=0B0B0C&logo=android&logoColor=white" alt="Android 7 or newer">
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.carbonvpn.app%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fsinamp00%2FCarbon%22%2C%22author%22%3A%22sinamp00%22%2C%22name%22%3A%22Carbon%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%2C%5C%22fallbackToOlderReleases%5C%22%3Atrue%2C%5C%22autoApkFilterByArch%5C%22%3Atrue%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%2C%5C%22about%5C%22%3A%5C%22Free%2C%20open-source%20anti-censorship%20VPN%20for%20Android.%5C%22%7D%22%7D"><img src="https://img.shields.io/badge/Obtainium-auto--update-F2F2EE?style=flat-square&labelColor=0B0B0C" alt="Get it on Obtainium"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-F2F2EE?style=flat-square&labelColor=0B0B0C" alt="AGPL-3.0"></a>
</p>

<p align="center"><b>English</b> · <a href="README.fa.md">فارسی</a> · <a href="README.ja.md">日本語</a> · <a href="README.ru.md">Русский</a> · <a href="README.zh.md">中文</a> · <a href="README.es.md">Español</a></p>

## What is Carbon?

Carbon is a free, open-source VPN for Android, made for heavily filtered networks. It comes with
servers and several ways to reach them, so there is nothing to buy or set up: no account, no ads, no
subscription. When one way is blocked, another one is already installed. You can also add servers of your own.

<p align="center">
  <img src="docs/assets/showcase.png" width="100%" alt="Carbon: five of its ten looks">
</p>

<p align="center">
  <img src="docs/assets/demo.webp" width="300" alt="Carbon connecting, its servers and its settings">
</p>

## Built-in servers

| Server | How it connects | Your IP |
|---|---|---|
| Automatic | tests the servers and takes the fastest | changes |
| Turbo, Python, Dual Tunnel, QUIC | Cloudflare MASQUE over HTTP/2 or HTTP/3 | changes |
| Gool, WireGuard | WireGuard, on its own or inside MASQUE | changes |
| Lantern | the best country, or one of ten you pick | changes |
| Mozilla, Mozilla MASQUE | cities on Mozilla's network; needs a free Firefox account | changes |
| Psiphon | Psiphon's own network, reached from inside Turbo; no account | changes |
| Serverless | splits the first packet, so blocked sites open directly | stays |
| SNI Spoof | shows the filter an allowed site's name | stays |
| DNS | encrypted or plain DNS of your choice | stays |

Some Cloudflare servers come out in the country you connect from. For a foreign IP, take Psiphon, Gool,
Lantern or Mozilla; QUIC does it too once you are signed in to Mozilla.

## Features

- **Your own servers:** share links, subscriptions, QR codes, Xray and sing-box JSON, `.ovpn`, WireGuard, AmneziaWG, OpenConnect and SSH
- **Share the VPN** with other devices over hotspot or USB. No root needed, and nothing to set on them after a one-time setup on Android 12 and later
- **AI assistant** that finds and fixes problems, with your own key from any AI service
- **Iranian apps** can stay outside the tunnel, and routing can be set for every app
- Speed test, real ping through the tunnel, live notification, widgets and a map of your route
- Ten looks (Noir in black and white, 8-bit, Blocks, ASCII, XP, Liquid Glass, Bento, Pixel and Classic) and 48 app icons, in English, Persian, Spanish, Russian and Chinese

## Download

Get the APK from [Releases](https://github.com/sinamp00/Carbon/releases/latest):

| File | For |
|---|---|
| `arm64-v8a` | almost every phone |
| `armeabi-v7a` | older phones and TV boxes |
| `x86_64` | emulators and Chromebooks |
| `universal` | any device, larger file |

Checksums for each release are published in `SHA256SUMS.txt` alongside the APKs. For automatic updates with **Obtainium**, click the [one-click install link](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.carbonvpn.app%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fsinamp00%2FCarbon%22%2C%22author%22%3A%22sinamp00%22%2C%22name%22%3A%22Carbon%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%2C%5C%22fallbackToOlderReleases%5C%22%3Atrue%2C%5C%22autoApkFilterByArch%5C%22%3Atrue%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%2C%5C%22about%5C%22%3A%5C%22Free%2C%20open-source%20anti-censorship%20VPN%20for%20Android.%5C%22%7D%22%7D) or import [`docs/obtainium.json`](docs/obtainium.json).

Carbon 4 installs over Carbon 3 and keeps your servers. The desktop app is in this repository, but there
is no ready-made download for it yet.

## Building

You need JDK 17 and the Android SDK.

```sh
./tools/get-cores.sh android     # the ready-made native engines
./gradlew :app:assembleRelease   # one APK per ABI, and a universal one
./gradlew :desktop:run           # the desktop app, from source
```

[`tools/cores.txt`](tools/cores.txt) lists the exact engine builds that are used.

## Support

Carbon takes no money. A star on this page, a friend you send it to, or an
[issue](https://github.com/sinamp00/Carbon/issues) about what broke is what helps. News is on [Telegram](https://t.me/Carbon_git).

## Contributing

Questions and ideas go to [Discussions](https://github.com/sinamp00/Carbon/discussions), bugs to
[Issues](https://github.com/sinamp00/Carbon/issues). [CONTRIBUTING.md](CONTRIBUTING.md) has the rest, in English and Persian.

## Credits

Carbon 4 is a modified version of [ZedSecure](https://github.com/CluvexStudio/ZedSecure) by CluvexStudio,
which also builds most of the engines it uses. Serverless and the SNI methods are based on the work of
[patterniha](https://github.com/patterniha). The DNS tunnel's main ideas come from
[SlipNet](https://github.com/anonvector/SlipNet) by anonvector.

It also stands on [Xray-core](https://github.com/XTLS/Xray-core), [sing-box](https://github.com/SagerNet/sing-box), [Lantern](https://github.com/getlantern), [VayDNS](https://github.com/net2share/vaydns), [dnstt](https://www.bamsoftware.com/software/dnstt/), [MasterDnsVPN](https://github.com/masterking32/MasterDnsVPN), [AmneziaWG](https://github.com/amnezia-vpn/amneziawg-go), [OpenConnect](https://www.infradead.org/openconnect/), [hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel), [zeptun](https://github.com/Noisemux/zeptun). Their licences are in [NOTICE](NOTICE).

## License

[AGPL-3.0](LICENSE). Parts under other licences keep their own; [NOTICE](NOTICE) lists them.
