# Third-party notices

Carbon is free software under the **GNU Affero General Public License v3.0** (see [LICENSE](LICENSE)).
It is built on the work of the projects below. Thank you to every one of them.
Each component keeps its own license; where that license requires it, its source is available at the link given.

## Bundled network cores (`app/src/main/jniLibs`)

| File | Project | Version | License | Source |
|:---|:---|:---|:---|:---|
| `libsingbox.so` | sing-box, extended fork, plus Carbon patches (see [patches/](patches/)) | v1.14.3-extended-2.7.3 | GPL-3.0-or-later | [SagerNet/sing-box](https://github.com/SagerNet/sing-box), [shtorm-7/sing-box-extended](https://github.com/shtorm-7/sing-box-extended) |
| `libxray.so` (arm64) | Xray-core, patterniha fork | v26.12.8 | MPL-2.0 | [patterniha/Xray-core](https://github.com/patterniha/Xray-core) |
| `libxray.so` (armeabi-v7a, x86_64) | Xray-core | v26.10.31 | MPL-2.0 | [XTLS/Xray-core](https://github.com/XTLS/Xray-core) |
| `libxraygeosite.so`, `libxraygeoip.so` | geosite.dat and geoip.dat shipped with the Xray release | v26.12.8 | see their sources | [v2fly/domain-list-community](https://github.com/v2fly/domain-list-community), [Loyalsoldier/v2ray-rules-dat](https://github.com/Loyalsoldier/v2ray-rules-dat) |
| `liblantern.so` | Lantern Radiance engine | 9.0.29 | GPL-3.0 | [getlantern/radiance](https://github.com/getlantern/radiance), [getlantern/lantern-box](https://github.com/getlantern/lantern-box) |
| `libaether.so` | Aether: MASQUE, WARP and WireGuard client (Rust) | 2.4.0 | see below | built on [boringtun](https://github.com/cloudflare/boringtun) (BSD-3-Clause), [arti](https://gitlab.torproject.org/tpo/core/arti) (MIT/Apache-2.0), [boring](https://github.com/cloudflare/boring) (Apache-2.0), [rustls](https://github.com/rustls/rustls) (Apache-2.0/MIT/ISC) |
| `libhev-socks5-tunnel.so` | hev-socks5-tunnel, through the AmneziaWG Android `TProxyService` wrapper | — | MIT | [heiher/hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel), [amnezia-vpn/amneziawg-android](https://github.com/amnezia-vpn/amneziawg-android) |

These binaries are not kept in git. `tools/fetch-native-libs.ps1` (Windows) or `tools/fetch-native-libs.sh`
downloads them from the matching GitHub release.

## Code and design included in Carbon

| Component | Use in Carbon | License | Source |
|:---|:---|:---|:---|
| ZedSecure Liquid Glass design (tag v3.2.0) | `ui/src/main/java/dev/cluvex/zedsecure/**` (copied, partly adapted), including strings from ZedSecure's composeResources | AGPL-3.0 | [CluvexStudio/ZedSecure](https://github.com/CluvexStudio/ZedSecure) |
| Serverless-for-Iran v68 ("fragA") | Serverless TLS profile, `core/engine/src/main/resources/.../serverless_v68.json` (changed to always fragment) | GPL-3.0 | [patterniha/Serverless-for-Iran](https://github.com/patterniha/Serverless-for-Iran) |
| Geist font | UI typeface | SIL Open Font License 1.1 ([ui/GEIST-OFL.txt](ui/GEIST-OFL.txt)) | [vercel/geist-font](https://github.com/vercel/geist-font) |
| Inter font | UI typeface | SIL Open Font License 1.1 | [rsms/inter](https://github.com/rsms/inter) |
| JetBrains Mono font | Numbers and ping values | SIL Open Font License 1.1 | [JetBrains/JetBrainsMono](https://github.com/JetBrains/JetBrainsMono) |
| Vazirmatn font | Persian typeface | SIL Open Font License 1.1 | [rastikerdar/vazirmatn](https://github.com/rastikerdar/vazirmatn) |
| FoxyConfig | Remote configuration for Carbon Global relays | see source | [Vauth/FoxyConfig](https://github.com/Vauth/FoxyConfig) |

## Rule sets downloaded at run time

| Data | License | Source |
|:---|:---|:---|
| Iran sing-box and v2ray rule sets (`geoip-ir`, `geosite-ir`, `category-ads-all`) | GPL-3.0 | [Chocolate4U/Iran-sing-box-rules](https://github.com/Chocolate4U/Iran-sing-box-rules), [chocolate4u/Iran-v2ray-rules](https://github.com/chocolate4u/Iran-v2ray-rules) |
| Russia rule sets | GPL-3.0 | [runetfreedom/russia-v2ray-rules-dat](https://github.com/runetfreedom/russia-v2ray-rules-dat) |
| sing-geosite and sing-geoip rule sets | GPL-3.0 | [SagerNet/sing-geosite](https://github.com/SagerNet/sing-geosite), [SagerNet/sing-geoip](https://github.com/SagerNet/sing-geoip) |
| Iranian IPv4 ranges (`core/vpn/.../iran_ipv4.txt`), taken from `geoip:ir` | see the geoip source | [Loyalsoldier/v2ray-rules-dat](https://github.com/Loyalsoldier/v2ray-rules-dat) |

## Android and JVM libraries

| Library | License |
|:---|:---|
| AndroidX: Activity, Compose (UI, Material, Material 3), Core, SplashScreen, Lifecycle, Navigation, Room, DataStore, Security Crypto, CameraX | Apache-2.0 |
| Kotlin and kotlinx.coroutines | Apache-2.0 |
| [Kyant backdrop](https://github.com/Kyant0/AndroidLiquidGlass) (`io.github.kyant0:backdrop`) | Apache-2.0 |
| [OkHttp](https://github.com/square/okhttp) and okhttp-dnsoverhttps | Apache-2.0 |
| [ZXing core](https://github.com/zxing/zxing) | Apache-2.0 |
| Google ML Kit Barcode Scanning | [ML Kit Terms](https://developers.google.com/ml-kit/terms) |
| [Bouncy Castle](https://www.bouncycastle.org/) (`bcpkix-jdk18on`) | Bouncy Castle License (MIT-style) |
| [SnakeYAML](https://bitbucket.org/snakeyaml/snakeyaml) | Apache-2.0 |
| [Kwik](https://github.com/ptrd/kwik) (QUIC) | LGPL-3.0 |

## Carbon Share for Windows

The release ZIP `carbon-share-windows-*.zip` contains `sing-box.exe` from
[SagerNet/sing-box](https://github.com/SagerNet/sing-box) (GPL-3.0-or-later; its LICENSE file is included in the ZIP)
and Carbon's own scripts from [tools/carbon-share-windows](tools/carbon-share-windows).

## Third-party art not included in the source tree

These files belong to their owners, so they are not committed here.
`tools/fetch-native-libs.*` restores them from `carbon-assets-<version>.zip` on the release, so that the app builds as published:

- `ui/src/main/res/font/ios_color_emoji.ttf`: an Apple-style color emoji font. The glyph artwork is © Apple Inc.
- `app/src/main/res/drawable-nodpi/theme_logo_barcelona.png`: the FC Barcelona crest, © FC Barcelona.
- `app/src/main/res/drawable-nodpi/theme_logo_gta_vi.webp`: the Grand Theft Auto VI logo, © Rockstar Games / Take-Two.

The app falls back to its own drawn emblems when the logos are missing.

## Services

Carbon connects to third-party networks. Their names belong to their owners, and Carbon is not affiliated with them:
Cloudflare WARP and MASQUE, Lantern, Mozilla VPN relays (Carbon Global), Google and AdGuard DNS, and the DNS
providers listed in Smart DNS (Shecan, Electro, Radar, 403, Begzar). "FC Barcelona" and "Grand Theft Auto VI"
logos are trademarks of their owners and are shown only as optional fan themes.
