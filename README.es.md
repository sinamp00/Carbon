<p align="center">
  <img src="docs/assets/icon.png" width="104" alt="Carbon">
</p>

<h1 align="center">Carbon</h1>

<p align="center">Un VPN gratuito para redes con fuerte censura.</p>

<p align="center">
  <a href="https://github.com/sinamp00/Carbon/releases/latest"><img src="https://img.shields.io/github/v/release/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&label=release" alt="Última versión"></a>
  <a href="https://github.com/sinamp00/Carbon/releases"><img src="https://img.shields.io/github/downloads/sinamp00/Carbon/total?style=flat-square&color=F2F2EE&labelColor=0B0B0C&label=downloads" alt="downloads"></a>
  <a href="https://github.com/sinamp00/Carbon/stargazers"><img src="https://img.shields.io/github/stars/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&logo=github&logoColor=white&label=stars" alt="GitHub stars"></a>
  <a href="https://github.com/sinamp00/Carbon/forks"><img src="https://img.shields.io/github/forks/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&logo=github&logoColor=white&label=forks" alt="GitHub forks"></a>
  <a href="https://t.me/Carbon_git"><img src="https://img.shields.io/badge/Telegram-Carbon__git-F2F2EE?style=flat-square&labelColor=0B0B0C&logo=telegram&logoColor=white" alt="Telegram"></a>
  <img src="https://img.shields.io/badge/Android-7%2B-F2F2EE?style=flat-square&labelColor=0B0B0C&logo=android&logoColor=white" alt="Android 7 o superior">
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.carbonvpn.app%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fsinamp00%2FCarbon%22%2C%22author%22%3A%22sinamp00%22%2C%22name%22%3A%22Carbon%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%2C%5C%22fallbackToOlderReleases%5C%22%3Atrue%2C%5C%22autoApkFilterByArch%5C%22%3Atrue%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%2C%5C%22about%5C%22%3A%5C%22Free%2C%20open-source%20anti-censorship%20VPN%20for%20Android.%5C%22%7D%22%7D"><img src="https://img.shields.io/badge/Obtainium-auto--update-F2F2EE?style=flat-square&labelColor=0B0B0C" alt="Obtainium"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-F2F2EE?style=flat-square&labelColor=0B0B0C" alt="AGPL-3.0"></a>
</p>

<p align="center"><a href="README.md">English</a> · <a href="README.fa.md">فارسی</a> · <a href="README.ja.md">日本語</a> · <a href="README.ru.md">Русский</a> · <a href="README.zh.md">中文</a> · <b>Español</b></p>

## ¿Qué es Carbon?

Carbon es un VPN gratuito y de código abierto para Android, diseñado para redes con bloqueo estricto. Incluye servidores integrados y varios métodos para llegar a ellos, así que no hay nada que comprar ni configurar: sin cuenta, sin anuncios y sin suscripción. Cuando un método se bloquea, el siguiente ya está instalado. También puedes añadir tus propios servidores.

<p align="center">
  <img src="docs/assets/showcase.png" width="100%" alt="Carbon: cinco de sus diez diseños">
</p>

<p align="center">
  <img src="docs/assets/demo.webp" width="300" alt="Carbon conectando, servidores y ajustes">
</p>

## Servidores integrados

| Servidor | Cómo se conecta | Tu IP |
|---|---|---|
| Automatic | prueba los servidores y elige el más rápido | cambia |
| Turbo, Python, Dual Tunnel, QUIC | Cloudflare MASQUE sobre HTTP/2 o HTTP/3 | cambia |
| Gool, WireGuard | WireGuard solo o dentro de MASQUE | cambia |
| Lantern | el mejor país o uno de los diez disponibles | cambia |
| Mozilla, Mozilla MASQUE | ciudades en la red de Mozilla; requiere cuenta gratuita de Firefox | cambia |
| Psiphon | red propia de Psiphon dentro de Turbo; sin cuenta | cambia |
| Serverless | divide el primer paquete para abrir sitios bloqueados directamente | se mantiene |
| SNI Spoof | muestra al filtro el nombre de un sitio permitido | se mantiene |
| DNS | DNS cifrado o normal a tu elección | se mantiene |

Algunos servidores de Cloudflare salen en el mismo país desde el que te conectas. Para obtener una IP extranjera, elige Psiphon, Gool, Lantern o Mozilla; QUIC también lo hace tras iniciar sesión en Mozilla.

## Funciones

- **Tus propios servidores:** enlaces compartidos, suscripciones, códigos QR, JSON de Xray y sing-box, `.ovpn`, WireGuard, AmneziaWG, OpenConnect y SSH
- **Compartir el VPN** con otros dispositivos por punto de acceso o USB sin root. En Android 12 o posterior, tras una configuración única, los demás dispositivos no requieren ningún ajuste
- **Asistente de IA** que detecta y corrige problemas usando tu propia clave de cualquiera de 20 servicios
- **Enrutamiento por aplicación** (las apps locales pueden quedar fuera del túnel)
- Prueba de velocidad, ping real a través del túnel, notificación en vivo, widgets y mapa de ruta
- Diez diseños (Noir en blanco y negro, 8-bit, Blocks, ASCII, XP, Liquid Glass, Bento, Pixel y Classic) y 48 iconos, en inglés, persa, español, ruso y chino

## Descargar

Descarga el APK desde [Releases](https://github.com/sinamp00/Carbon/releases/latest):

| Archivo | Para |
|---|---|
| `arm64-v8a` | casi todos los teléfonos |
| `armeabi-v7a` | teléfonos antiguos y TV boxes |
| `x86_64` | emuladores y Chromebooks |

Las sumas de verificación de cada versión se publican en `SHA256SUMS.txt` junto a los APK. Para actualizaciones automáticas con **Obtainium**, pulsa el [enlace de instalación en un clic](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.carbonvpn.app%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fsinamp00%2FCarbon%22%2C%22author%22%3A%22sinamp00%22%2C%22name%22%3A%22Carbon%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%2C%5C%22fallbackToOlderReleases%5C%22%3Atrue%2C%5C%22autoApkFilterByArch%5C%22%3Atrue%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%2C%5C%22about%5C%22%3A%5C%22Free%2C%20open-source%20anti-censorship%20VPN%20for%20Android.%5C%22%7D%22%7D) o importa [`docs/obtainium.json`](docs/obtainium.json).

Carbon 4 se instala sobre Carbon 3 conservando tus servidores. La aplicación de escritorio está en este repositorio, pero aún no tiene binarios listos para descargar.

## Compilación

Necesitas JDK 17 y el Android SDK.

```sh
./tools/get-cores.sh android     # motores nativos precompilados
./gradlew :app:assembleRelease   # un APK por ABI
./gradlew :desktop:run           # app de escritorio desde el código fuente
```

[`tools/cores.txt`](tools/cores.txt) indica las versiones exactas de cada motor.

## Apoyo

Carbon no cobra nada. Una estrella en este repositorio, recomendarlo a un amigo o abrir un [issue](https://github.com/sinamp00/Carbon/issues) si algo falla es lo que más ayuda. Las novedades salen en [Telegram](https://t.me/Carbon_git).

## Contribuir

Preguntas e ideas en [Discussions](https://github.com/sinamp00/Carbon/discussions), fallos en [Issues](https://github.com/sinamp00/Carbon/issues). Más detalles en [CONTRIBUTING.md](CONTRIBUTING.md).

## Créditos

Carbon 4 es una versión modificada de [ZedSecure](https://github.com/CluvexStudio/ZedSecure) de CluvexStudio, que también compila la mayoría de los motores que utiliza. Serverless y los métodos SNI se basan en el trabajo de [patterniha](https://github.com/patterniha). Las ideas principales del túnel DNS provienen de [SlipNet](https://github.com/anonvector/SlipNet) de anonvector.

También se apoya en: [Xray-core](https://github.com/XTLS/Xray-core), [sing-box](https://github.com/SagerNet/sing-box), [Lantern](https://github.com/getlantern), [VayDNS](https://github.com/net2share/vaydns), [dnstt](https://www.bamsoftware.com/software/dnstt/), [MasterDnsVPN](https://github.com/masterking32/MasterDnsVPN), [AmneziaWG](https://github.com/amnezia-vpn/amneziawg-go), [OpenConnect](https://www.infradead.org/openconnect/), [hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel), [zeptun](https://github.com/Noisemux/zeptun). Sus licencias figuran en [NOTICE](NOTICE).

## Licencia

[AGPL-3.0](LICENSE). Las partes bajo otras licencias conservan la suya; [NOTICE](NOTICE) las enumera.
