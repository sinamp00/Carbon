<p align="center">
  <img src="docs/assets/icon.png" width="104" alt="Carbon">
</p>

<h1 align="center">Carbon</h1>

<p align="center">厳しい検閲ネットワークのための無料 VPN。</p>

<p align="center">
  <a href="https://github.com/sinamp00/Carbon/releases/latest"><img src="https://img.shields.io/github/v/release/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&label=release" alt="最新リリース"></a>
  <a href="https://github.com/sinamp00/Carbon/releases"><img src="https://img.shields.io/github/downloads/sinamp00/Carbon/total?style=flat-square&color=F2F2EE&labelColor=0B0B0C&label=downloads" alt="downloads"></a>
  <a href="https://github.com/sinamp00/Carbon/stargazers"><img src="https://img.shields.io/github/stars/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&logo=github&logoColor=white&label=stars" alt="GitHub stars"></a>
  <a href="https://github.com/sinamp00/Carbon/forks"><img src="https://img.shields.io/github/forks/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&logo=github&logoColor=white&label=forks" alt="GitHub forks"></a>
  <a href="https://t.me/Carbon_git"><img src="https://img.shields.io/badge/Telegram-Carbon__git-F2F2EE?style=flat-square&labelColor=0B0B0C&logo=telegram&logoColor=white" alt="Telegram"></a>
  <img src="https://img.shields.io/badge/Android-7%2B-F2F2EE?style=flat-square&labelColor=0B0B0C&logo=android&logoColor=white" alt="Android 7 以降">
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.carbonvpn.app%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fsinamp00%2FCarbon%22%2C%22author%22%3A%22sinamp00%22%2C%22name%22%3A%22Carbon%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%2C%5C%22fallbackToOlderReleases%5C%22%3Atrue%2C%5C%22autoApkFilterByArch%5C%22%3Atrue%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%2C%5C%22about%5C%22%3A%5C%22Free%2C%20open-source%20anti-censorship%20VPN%20for%20Android.%5C%22%7D%22%7D"><img src="https://img.shields.io/badge/Obtainium-auto--update-F2F2EE?style=flat-square&labelColor=0B0B0C" alt="Obtainium"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-F2F2EE?style=flat-square&labelColor=0B0B0C" alt="AGPL-3.0"></a>
</p>

<p align="center"><a href="README.md">English</a> · <a href="README.fa.md">فارسی</a> · <b>日本語</b> · <a href="README.ru.md">Русский</a> · <a href="README.zh.md">中文</a> · <a href="README.es.md">Español</a></p>

## Carbon とは？

Carbon は、強くフィルタリングされたネットワーク向けに作られた、無料でオープンソースの Android 用 VPN です。サーバーと複数の接続方法が最初から入っているので、購入も設定も不要です。アカウント、広告、サブスクリプションはありません。ある方法がブロックされても、次の方法がすでにインストールされています。自分のサーバーも追加できます。

<p align="center">
  <img src="docs/assets/showcase.png" width="100%" alt="Carbon：10 種類のうち 5 つのデザイン">
</p>

<p align="center">
  <img src="docs/assets/demo.webp" width="300" alt="Carbon の接続、サーバー、設定">
</p>

## 内蔵サーバー

| サーバー | 接続方法 | IP アドレス |
|---|---|---|
| Automatic | サーバーを測定し、最も速いものを選択 | 変わる |
| Turbo、Python、Dual Tunnel、QUIC | HTTP/2 または HTTP/3 上の Cloudflare MASQUE | 変わる |
| Gool、WireGuard | WireGuard 単体、または MASQUE 内 | 変わる |
| Lantern | 最適な国、または 10 か国から選択 | 変わる |
| Mozilla、Mozilla MASQUE | Mozilla ネットワークの各都市（無料の Firefox アカウントが必要） | 変わる |
| Psiphon | Turbo 経由で Psiphon ネットワークに接続（アカウント不要） | 変わる |
| Serverless | 最初のパケットを分割し、ブロックされたサイトを直接開く | 変わらない |
| SNI Spoof | 許可されたサイトの名前をフィルターに見せる | 変わらない |
| DNS | 暗号化または通常の DNS を選択 | 変わらない |

一部の Cloudflare サーバーでは、出口が接続元と同じ国になります。海外の IP が必要な場合は Gool、Lantern、Mozilla を選んでください。QUIC も Mozilla にサインインすると海外の出口になります。

## 機能

- **自分のサーバー：** 共有リンク、サブスクリプション、QR コード、Xray と sing-box の JSON、`.ovpn`、WireGuard、AmneziaWG、OpenConnect、SSH
- **VPN の共有：** ホットスポットや USB で他のデバイスと共有。root 不要で、コードを読み取って手順に従うだけです
- **AI アシスタント：** 任意の AI サービスの自分のキーで、問題を見つけて修正します
- **アプリごとのルーティング：** イラン国内のアプリをトンネルの外に置くこともできます
- スピードテスト、トンネル経由の実測 ping、ライブ通知、ウィジェット、経路マップ
- 10 種類のデザイン（Noir の黒と白、8-bit、Blocks、ASCII、XP、Liquid Glass、Bento、Pixel、Classic）と 48 種類のアイコン。英語、ペルシア語、スペイン語、ロシア語、中国語に対応

## ダウンロード

APK は [Releases](https://github.com/sinamp00/Carbon/releases/latest) から入手できます。

| ファイル | 対象 |
|---|---|
| `arm64-v8a` | ほぼすべてのスマートフォン |
| `armeabi-v7a` | 古い機種と TV ボックス |
| `x86_64` | エミュレーターと Chromebook |
| `universal` | すべてのデバイス（サイズ大） |

各リリースのチェックサムは APK と並んで `SHA256SUMS.txt` に公開されています。**Obtainium** で自動更新するには[ワンクリック追加リンク](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.carbonvpn.app%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fsinamp00%2FCarbon%22%2C%22author%22%3A%22sinamp00%22%2C%22name%22%3A%22Carbon%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%2C%5C%22fallbackToOlderReleases%5C%22%3Atrue%2C%5C%22autoApkFilterByArch%5C%22%3Atrue%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%2C%5C%22about%5C%22%3A%5C%22Free%2C%20open-source%20anti-censorship%20VPN%20for%20Android.%5C%22%7D%22%7D)を開くか、[`docs/obtainium.json`](docs/obtainium.json) をインポートしてください。

Carbon 4 は Carbon 3 に上書きインストールでき、サーバーは引き継がれます。デスクトップ版のソースはこのリポジトリにありますが、配布用ファイルはまだありません。

## ビルド

JDK 17 と Android SDK が必要です。

```sh
./tools/get-cores.sh android     # the ready-made native engines
./gradlew :app:assembleRelease   # one APK per ABI, and a universal one
./gradlew :desktop:run           # the desktop app, from source
```

使用するエンジンの正確なビルドは [`tools/cores.txt`](tools/cores.txt) にあります。

## サポート

Carbon は寄付を受け取りません。このページへのスター、友人への紹介、不具合の[報告](https://github.com/sinamp00/Carbon/issues)が助けになります。お知らせは [Telegram](https://t.me/Carbon_git) で配信しています。

## クレジット

Carbon 4 は CluvexStudio の [ZedSecure](https://github.com/CluvexStudio/ZedSecure) を改変したもので、使用するエンジンの多くも同プロジェクトがビルドしています。Serverless と SNI の手法は [patterniha](https://github.com/patterniha) の成果に基づいています。DNS トンネルの主なアイデアは anonvector 氏の [SlipNet](https://github.com/anonvector/SlipNet) に由来します。

そのほか [Xray-core](https://github.com/XTLS/Xray-core)、[sing-box](https://github.com/SagerNet/sing-box)、[Lantern](https://github.com/getlantern)、[VayDNS](https://github.com/net2share/vaydns)、[dnstt](https://www.bamsoftware.com/software/dnstt/)、[MasterDnsVPN](https://github.com/masterking32/MasterDnsVPN)、[AmneziaWG](https://github.com/amnezia-vpn/amneziawg-go)、[OpenConnect](https://www.infradead.org/openconnect/)、[hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel)、[zeptun](https://github.com/Noisemux/zeptun) の上に成り立っています。ライセンスは [NOTICE](NOTICE) にあります。

## ライセンス

[AGPL-3.0](LICENSE)。別ライセンスの部分はそれぞれのライセンスを維持し、[NOTICE](NOTICE) に一覧があります。
