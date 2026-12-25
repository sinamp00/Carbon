<p align="center">
  <img src="docs/assets/icon.png" width="104" alt="Carbon">
</p>

<h1 align="center">Carbon</h1>

<p align="center">专为严格审查网络打造的免费 VPN。</p>

<p align="center">
  <a href="https://github.com/sinamp00/Carbon/releases/latest"><img src="https://img.shields.io/github/v/release/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&label=release" alt="最新版本"></a>
  <a href="https://github.com/sinamp00/Carbon/releases"><img src="https://img.shields.io/github/downloads/sinamp00/Carbon/total?style=flat-square&color=F2F2EE&labelColor=0B0B0C&label=downloads" alt="downloads"></a>
  <a href="https://github.com/sinamp00/Carbon/stargazers"><img src="https://img.shields.io/github/stars/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&logo=github&logoColor=white&label=stars" alt="GitHub stars"></a>
  <a href="https://github.com/sinamp00/Carbon/forks"><img src="https://img.shields.io/github/forks/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&logo=github&logoColor=white&label=forks" alt="GitHub forks"></a>
  <a href="https://t.me/Carbon_git"><img src="https://img.shields.io/badge/Telegram-Carbon__git-F2F2EE?style=flat-square&labelColor=0B0B0C&logo=telegram&logoColor=white" alt="Telegram"></a>
  <img src="https://img.shields.io/badge/Android-7%2B-F2F2EE?style=flat-square&labelColor=0B0B0C&logo=android&logoColor=white" alt="Android 7 及以上">
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.carbonvpn.app%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fsinamp00%2FCarbon%22%2C%22author%22%3A%22sinamp00%22%2C%22name%22%3A%22Carbon%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%2C%5C%22fallbackToOlderReleases%5C%22%3Atrue%2C%5C%22autoApkFilterByArch%5C%22%3Atrue%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%2C%5C%22about%5C%22%3A%5C%22Free%2C%20open-source%20anti-censorship%20VPN%20for%20Android.%5C%22%7D%22%7D"><img src="https://img.shields.io/badge/Obtainium-auto--update-F2F2EE?style=flat-square&labelColor=0B0B0C" alt="Obtainium"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-F2F2EE?style=flat-square&labelColor=0B0B0C" alt="AGPL-3.0"></a>
</p>

<p align="center"><a href="README.md">English</a> · <a href="README.fa.md">فارسی</a> · <a href="README.ja.md">日本語</a> · <a href="README.ru.md">Русский</a> · <b>中文</b> · <a href="README.es.md">Español</a></p>

## Carbon 是什么？

Carbon 是一款适用于 Android 的免费开源 VPN，专为高强度过滤网络而设计。它内置服务器与多种连接方式，无需购买或繁琐配置：无账号、无广告、无订阅。当一种连接方式被封锁时，另一种已经安装在应用里。你也可以添加自己的服务器。

<p align="center">
  <img src="docs/assets/showcase.png" width="100%" alt="Carbon：十种外观中的五种">
</p>

<p align="center">
  <img src="docs/assets/demo.webp" width="300" alt="Carbon 连接过程、服务器与设置">
</p>

## 内置服务器

| 服务器 | 连接方式 | 你的 IP |
|---|---|---|
| Automatic | 自动测速并选择最快节点 | 变化 |
| Turbo、Python、Dual Tunnel、QUIC | 基于 HTTP/2 或 HTTP/3 的 Cloudflare MASQUE | 变化 |
| Gool、WireGuard | 独立 WireGuard 或封装在 MASQUE 内 | 变化 |
| Lantern | 自动选择最佳国家，或从十个国家中手动选择 | 变化 |
| Mozilla、Mozilla MASQUE | Mozilla 网络节点（需免费 Firefox 账号） | 变化 |
| Psiphon | 通过 Turbo 接入 Psiphon 网络（无需账号） | 变化 |
| Serverless | 分片首包以直连打开受限网站 | 不变 |
| SNI Spoof | 向防火墙伪装为允许访问的域名 | 不变 |
| DNS | 可选加密 DNS 或普通 DNS | 不变 |

部分 Cloudflare 节点会从你当前所在国家出口。如需境外 IP，请选择 Psiphon、Gool、Lantern 或 Mozilla；登录 Mozilla 账号后 QUIC 同样提供境外出口。

## 主要功能

- **自定义服务器：** 支持分享链接、订阅、二维码、Xray 与 sing-box JSON、`.ovpn`、WireGuard、AmneziaWG、OpenConnect 与 SSH
- **免 Root 共享 VPN：** 通过热点或 USB 将 VPN 共享给其他设备。Android 12 及以上一次配置后，被共享设备无需任何设置
- **AI 助手：** 使用你自己的任意 AI 服务密钥排查并修复连接问题（支持 20 家服务）
- **分应用代理：** 可为每个应用单独设置分流规则（也支持让本地应用绕过隧道）
- 内置测速、隧道内真实延迟测试、实时速度通知、桌面小组件与路径地图
- 十种界面外观（黑白 Noir、8-bit、Blocks、ASCII、XP、Liquid Glass、Bento、Pixel 与 Classic）及 48 个应用图标；支持英语、波斯语、西班牙语、俄语与中文

## 下载

前往 [Releases](https://github.com/sinamp00/Carbon/releases/latest) 下载对应 APK：

| 文件 | 适用设备 |
|---|---|
| `arm64-v8a` | 几乎所有现代手机 |
| `armeabi-v7a` | 较老的手机与电视盒子 |
| `x86_64` | 模拟器与 Chromebook |

每个版本的校验值都会随 APK 一起发布在 `SHA256SUMS.txt` 中。如需使用 **Obtainium** 自动接收更新，请点击[一键添加链接](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.carbonvpn.app%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fsinamp00%2FCarbon%22%2C%22author%22%3A%22sinamp00%22%2C%22name%22%3A%22Carbon%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%2C%5C%22fallbackToOlderReleases%5C%22%3Atrue%2C%5C%22autoApkFilterByArch%5C%22%3Atrue%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%2C%5C%22about%5C%22%3A%5C%22Free%2C%20open-source%20anti-censorship%20VPN%20for%20Android.%5C%22%7D%22%7D)或导入 [`docs/obtainium.json`](docs/obtainium.json)。

Carbon 4 可直接覆盖安装 Carbon 3 并保留原有服务器。桌面版源码已包含在仓库中，但暂未提供预编译安装包。

## 从源码构建

需要 JDK 17 与 Android SDK。

```sh
./tools/get-cores.sh android     # 下载预编译原生内核
./gradlew :app:assembleRelease   # 构建各 ABI 的 Release APK
./gradlew :desktop:run           # 从源码运行桌面版
```

内核的具体构建版本列于 [`tools/cores.txt`](tools/cores.txt)。

## 支持项目

Carbon 完全免费且不收取费用。给仓库点个 Star、分享给朋友，或在 [Issues](https://github.com/sinamp00/Carbon/issues) 反馈问题就是最大的帮助。最新动态发布于 [Telegram](https://t.me/Carbon_git)。

## 参与贡献

提问与建议请前往 [Discussions](https://github.com/sinamp00/Carbon/discussions)，缺陷报告请提交至 [Issues](https://github.com/sinamp00/Carbon/issues)。详见 [CONTRIBUTING.md](CONTRIBUTING.md)。

## 致谢

Carbon 4 基于 CluvexStudio 开发的 [ZedSecure](https://github.com/CluvexStudio/ZedSecure) 修改而来，其大部分底层内核也由该项目构建。Serverless 与 SNI 方法基于 [patterniha](https://github.com/patterniha) 的工作。DNS 隧道的核心思路来自 anonvector 的 [SlipNet](https://github.com/anonvector/SlipNet)。

同时基于以下开源项目构建：[Xray-core](https://github.com/XTLS/Xray-core)、[sing-box](https://github.com/SagerNet/sing-box)、[Lantern](https://github.com/getlantern)、[VayDNS](https://github.com/net2share/vaydns)、[dnstt](https://www.bamsoftware.com/software/dnstt/)、[MasterDnsVPN](https://github.com/masterking32/MasterDnsVPN)、[AmneziaWG](https://github.com/amnezia-vpn/amneziawg-go)、[OpenConnect](https://www.infradead.org/openconnect/)、[hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel)、[zeptun](https://github.com/Noisemux/zeptun)。各自许可证详见 [NOTICE](NOTICE)。

## 许可证

[AGPL-3.0](LICENSE)。采用其他许可证的组件保留其原许可证，清单见 [NOTICE](NOTICE)。
