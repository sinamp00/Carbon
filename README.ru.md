<p align="center">
  <img src="docs/assets/icon.png" width="104" alt="Carbon">
</p>

<h1 align="center">Carbon</h1>

<p align="center">Бесплатный VPN для сетей со строгой цензурой.</p>

<p align="center">
  <a href="https://github.com/sinamp00/Carbon/releases/latest"><img src="https://img.shields.io/github/v/release/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&label=release" alt="Последний релиз"></a>
  <a href="https://github.com/sinamp00/Carbon/releases"><img src="https://img.shields.io/github/downloads/sinamp00/Carbon/total?style=flat-square&color=F2F2EE&labelColor=0B0B0C&label=downloads" alt="downloads"></a>
  <a href="https://github.com/sinamp00/Carbon/stargazers"><img src="https://img.shields.io/github/stars/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&logo=github&logoColor=white&label=stars" alt="GitHub stars"></a>
  <a href="https://github.com/sinamp00/Carbon/forks"><img src="https://img.shields.io/github/forks/sinamp00/Carbon?style=flat-square&color=F2F2EE&labelColor=0B0B0C&logo=github&logoColor=white&label=forks" alt="GitHub forks"></a>
  <a href="https://t.me/Carbon_git"><img src="https://img.shields.io/badge/Telegram-Carbon__git-F2F2EE?style=flat-square&labelColor=0B0B0C&logo=telegram&logoColor=white" alt="Telegram"></a>
  <img src="https://img.shields.io/badge/Android-7%2B-F2F2EE?style=flat-square&labelColor=0B0B0C&logo=android&logoColor=white" alt="Android 7 и новее">
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.carbonvpn.app%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fsinamp00%2FCarbon%22%2C%22author%22%3A%22sinamp00%22%2C%22name%22%3A%22Carbon%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%2C%5C%22fallbackToOlderReleases%5C%22%3Atrue%2C%5C%22autoApkFilterByArch%5C%22%3Atrue%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%2C%5C%22about%5C%22%3A%5C%22Free%2C%20open-source%20anti-censorship%20VPN%20for%20Android.%5C%22%7D%22%7D"><img src="https://img.shields.io/badge/Obtainium-auto--update-F2F2EE?style=flat-square&labelColor=0B0B0C" alt="Obtainium"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-F2F2EE?style=flat-square&labelColor=0B0B0C" alt="AGPL-3.0"></a>
</p>

<p align="center"><a href="README.md">English</a> · <a href="README.fa.md">فارسی</a> · <a href="README.ja.md">日本語</a> · <b>Русский</b> · <a href="README.zh.md">中文</a> · <a href="README.es.md">Español</a></p>

## Что такое Carbon?

Carbon — это бесплатный VPN с открытым исходным кодом для Android, созданный для сетей с жёсткими блокировками. Внутри уже есть готовые серверы и несколько способов обхода, поэтому ничего покупать или настраивать не нужно: без аккаунта, без рекламы и без подписки. Когда один способ блокируется, следующий уже установлен. Свои серверы тоже можно добавить.

<p align="center">
  <img src="docs/assets/showcase.png" width="100%" alt="Carbon: пять из десяти тем оформления">
</p>

<p align="center">
  <img src="docs/assets/demo.webp" width="300" alt="Подключение Carbon, серверы и настройки">
</p>

## Встроенные серверы

| Сервер | Как подключается | Ваш IP |
|---|---|---|
| Automatic | проверяет серверы и выбирает самый быстрый | меняется |
| Turbo, Python, Dual Tunnel, QUIC | Cloudflare MASQUE поверх HTTP/2 или HTTP/3 | меняется |
| Gool, WireGuard | WireGuard напрямую или внутри MASQUE | меняется |
| Lantern | лучшая страна или одна из десяти на выбор | меняется |
| Mozilla, Mozilla MASQUE | города в сети Mozilla; нужен бесплатный аккаунт Firefox | меняется |
| Psiphon | сеть Psiphon поверх Turbo; без аккаунта | меняется |
| Serverless | фрагментирует первый пакет, чтобы сайты открывались напрямую | не меняется |
| SNI Spoof | показывает фильтру имя разрешённого сайта | не меняется |
| DNS | зашифрованный или обычный DNS на выбор | не меняется |

Некоторые серверы Cloudflare выходят в той же стране, откуда вы подключаетесь. Для зарубежного IP выбирайте Psiphon, Gool, Lantern или Mozilla; QUIC тоже даёт зарубежный выход после входа в аккаунт Mozilla.

## Возможности

- **Свои серверы:** ссылки, подписки, QR-коды, JSON для Xray и sing-box, `.ovpn`, WireGuard, AmneziaWG, OpenConnect и SSH
- **Раздача VPN** на другие устройства через точку доступа или USB без root. На Android 12 и выше после разовой настройки на других устройствах ничего менять не нужно
- **ИИ-помощник**, который ищет и исправляет проблемы с вашим ключом любого из 20 сервисов
- **Раздельное туннелирование** для каждого приложения (иранские сайты и приложения можно оставить вне туннеля)
- Тест скорости, реальный ping внутри туннеля, живое уведомление, виджеты и карта маршрута
- Десять тем оформления (чёрно-белый Noir, 8-bit, Blocks, ASCII, XP, Liquid Glass, Bento, Pixel и Classic) и 48 иконок приложения; интерфейс на английском, персидском, испанском, русском и китайском

## Скачать

Скачайте APK со страницы [Releases](https://github.com/sinamp00/Carbon/releases/latest):

| Файл | Для чего |
|---|---|
| `arm64-v8a` | почти все современные смартфоны |
| `armeabi-v7a` | старые телефоны и ТВ-приставки |
| `x86_64` | эмуляторы и Chromebook |

Контрольные суммы каждого релиза публикуются в `SHA256SUMS.txt` рядом с APK. Для автоматических обновлений через **Obtainium** нажмите [ссылку добавления в один клик](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.carbonvpn.app%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fsinamp00%2FCarbon%22%2C%22author%22%3A%22sinamp00%22%2C%22name%22%3A%22Carbon%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%2C%5C%22fallbackToOlderReleases%5C%22%3Atrue%2C%5C%22autoApkFilterByArch%5C%22%3Atrue%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%2C%5C%22about%5C%22%3A%5C%22Free%2C%20open-source%20anti-censorship%20VPN%20for%20Android.%5C%22%7D%22%7D) или импортируйте [`docs/obtainium.json`](docs/obtainium.json).

Carbon 4 устанавливается поверх Carbon 3 и сохраняет серверы. Код десктопной версии уже есть в репозитории, но готовой сборки для скачивания пока нет.

## Сборка из исходников

Нужны JDK 17 и Android SDK.

```sh
./tools/get-cores.sh android     # готовые нативные ядра
./gradlew :app:assembleRelease   # APK под каждую ABI
./gradlew :desktop:run           # десктопное приложение из исходников
```

Точные версии используемых ядер перечислены в [`tools/cores.txt`](tools/cores.txt).

## Поддержка

Carbon бесплатен и не принимает оплату. Лучшая помощь — звезда этому репозиторию, рекомендация другу или [отчёт о проблеме](https://github.com/sinamp00/Carbon/issues). Новости и обновления — в [Telegram](https://t.me/Carbon_git).

## Участие

Вопросы и идеи — в [Discussions](https://github.com/sinamp00/Carbon/discussions), баги — в [Issues](https://github.com/sinamp00/Carbon/issues). Подробнее — в [CONTRIBUTING.md](CONTRIBUTING.md).

## Благодарности

Carbon 4 создан на основе [ZedSecure](https://github.com/CluvexStudio/ZedSecure) от CluvexStudio, который также собирает большинство используемых ядер. Serverless и методы SNI основаны на работе [patterniha](https://github.com/patterniha). Основные идеи DNS-туннеля взяты из [SlipNet](https://github.com/anonvector/SlipNet) от anonvector.

Также проект опирается на: [Xray-core](https://github.com/XTLS/Xray-core), [sing-box](https://github.com/SagerNet/sing-box), [Lantern](https://github.com/getlantern), [VayDNS](https://github.com/net2share/vaydns), [dnstt](https://www.bamsoftware.com/software/dnstt/), [MasterDnsVPN](https://github.com/masterking32/MasterDnsVPN), [AmneziaWG](https://github.com/amnezia-vpn/amneziawg-go), [OpenConnect](https://www.infradead.org/openconnect/), [hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel), [zeptun](https://github.com/Noisemux/zeptun). Их лицензии перечислены в [NOTICE](NOTICE).

## Лицензия

[AGPL-3.0](LICENSE). Компоненты с другими лицензиями сохраняют их; полный список — в [NOTICE](NOTICE).
