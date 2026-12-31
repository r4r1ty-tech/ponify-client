<p align="center">
  <img alt="Ponify Client" src="https://img.shields.io/badge/Ponify%20Client-Linux%20%2B%20Android-1DB954?style=for-the-badge&labelColor=0b1a13">
  <img alt="License" src="https://img.shields.io/badge/license-GPL--3.0--only-1DB954?style=for-the-badge&labelColor=0b1a13">
  <img alt="UI" src="https://img.shields.io/badge/UI-Compose%20MP%20M3E-1DB954?style=for-the-badge&labelColor=0b1a13">
  <img alt="Connect" src="https://img.shields.io/badge/Connect-SSE%20%2B%20ntfy%2FUnifiedPush-1DB954?style=for-the-badge&labelColor=0b1a13">
</p>

# Ponify Client — единый клиент для Linux Desktop и Android

**[r4r1ty-tech/ponify-client](https://github.com/r4r1ty-tech/ponify-client)** — единое кроссплатформенное музыкальное приложение **Ponify** (`fun.r4r1ty.ponify`) для **Linux Desktop** и **Android**, собранное из одной кодовой базы на **Kotlin / Compose Multiplatform** и **Rust**.

- **Сервер синхронизации и спецификация протокола:** [r4r1ty-tech/ponify-server](https://github.com/r4r1ty-tech/ponify-server) (`ponify-syncd 0.4.0`, Go + SQLite, без хранения аудио на сервере).
- **Сайт проекта:** https://r4r1ty-tech.github.io/ponify-server/
- **Готовые сборки (RPM и APK):** https://github.com/r4r1ty-tech/ponify-client/releases
- **Подробное руководство по архитектуре и сборке:** [README.PONIFY.md](README.PONIFY.md)
- **Лицензия:** **GPL-3.0-only** — файлы [LICENSE](LICENSE), [NOTICE](NOTICE) и [THIRD-PARTY-NOTICES](THIRD-PARTY-NOTICES) сохранены.

---

## Какие клиенты входят

Из одного репозитория собираются оба приложения:

| Платформа | Модуль | Формат поставки | Особенности |
|---|---|---|---|
| **Linux Desktop** | `:desktopApp` | RPM (`x86_64`) / app-image | Wayland / HiDPI (в т.ч. niri IPC), MPRIS, Secret Service keyring, CLI `--ponify-sync`, user-systemd таймер, внешний `ponify-fetcher` |
| **Android** | `:app` | APK (`arm64-v8a` / `universal`) | MediaStore (`Music/Ponify`), Android Keystore, встроенный загрузчик аудио, пробуждение через **self-hosted `ntfy` + UnifiedPush** |

Обе платформы разделяют единый UI (**`:sharedUi`**, Compose Multiplatform Material 3 Expressive), общее **KMP-ядро синхронизации** (SQLite WAL, HLC/LWW, outbox, Ponify Connect, статистика) и нативный **Rust audio engine** (`core_engine`).

---

## Возможности

- **Адаптивный Material 3 Expressive UI:** боковая панель (rail) на широком окне ПК и компактная нижняя навигация на телефоне; плавный масштаб на HiDPI/Wayland.
- **Темы и брендинг:** **6 цветовых тем**, **истинный `#000000` AMOLED**, **динамическая тема из обложки трека** (плюс `matugen` на Linux), шрифт **Roboto Flex**, иконки **Material Symbols Rounded** и фирменная иконка **Gem-Note**.
- **Синхронизация манифеста (протокол v2):** локальный SQLite (WAL), по-полевое разрешение конфликтов HLC/LWW, офлайн-outbox, `album_completion`, `artwork_url`, `lyrics`, **синхронные тексты (`synced_lyrics`, LRC)** и `genres`.
- **Авторизация без ручной копии токенов:** вход через **Telegram**, **QR-пейринг** с уже подключённого устройства или Bearer-токен. На Android токен хранится в **Android Keystore** (без plain-fallback, исключён из бэкапа); на Linux — в **Secret Service keyring** (fallback `~/.config/ponify/token` с правами `0600`).
- **Ponify Connect:** управление и перенос воспроизведения между ПК и Android в реальном времени (SSE + REST). Спящий Android пробуждается через **self-hosted `ntfy` + UnifiedPush**. Если выбранного трека нет на целевом устройстве, клиент **автоматически пропускает его на следующий доступный трек** и предлагает скачать.
- **Опциональная offline-first статистика:** отключается одной настройкой; события пишутся в локальный SQLite и отправляются батчами при наличии сети. Сводка минут по трекам, артистам, альбомам и жанрам, полная очистка из настроек.
- **Докачка аудио:**
  - **Android APK:** встроенный загрузчик (HTTP с `Range`/`If-Range`, YouTube, торренты; Soulseek — `needs_manual`), публикация в `Music/Ponify` через MediaStore.
  - **Linux Desktop:** внешний исполнитель `ponify-fetcher` (qBittorrent / `yt-dlp` / HTTP / Soulseek) с проверкой аудио и записью тегов, обложек и LRC в `~/Music/Ponify`.
- **Локальное воспроизведение:** FLAC, Ogg Opus (pure-Rust декодер с `pre-skip`/`end-trim`), MP3 и другие форматы; плейлисты `liked_newest.m3u8`, `liked_oldest.m3u8`, `top_2026.m3u8`.

---

## Скриншоты

| «Главная» и rail-навигация (тёмная тема) | «Главная» (светлая тема) |
|---|---|
| ![Ponify — главная, тёмная тема](docs/screenshots/home-dark.png) | ![Ponify — главная, светлая тема](docs/screenshots/home-light.png) |

| «Любимые песни» | «Альбомы» и докачка |
|---|---|
| ![Ponify — любимые песни](docs/screenshots/liked-dark.png) | ![Ponify — альбомы](docs/screenshots/albums-dark.png) |

| «Синхронизация Ponify» | «Сейчас играет» |
|---|---|
| ![Ponify — синхронизация](docs/screenshots/sync-dark.png) | ![Ponify — сейчас играет](docs/screenshots/nowplaying.png) |

---

## Установка

Скачайте готовые файлы из последнего релиза: **https://github.com/r4r1ty-tech/ponify-client/releases**

### Linux Desktop (RPM, x86_64)

```bash
sudo dnf install ./ponify-*.x86_64.rpm
```

### Android (APK)

- Для большинства современных телефонов — сборка **`arm64-v8a`**.
- Для эмуляторов и устройств `x86_64` — сборка **`universal`**.

```bash
adb install -r ponify-android-*-arm64-v8a.apk
```

---

## Подключение к серверу `ponify-server`

1. Поднимите свой экземпляр **`ponify-syncd 0.4.0`** (и при желании `ntfy` для UnifiedPush) по инструкции в **[r4r1ty-tech/ponify-server](https://github.com/r4r1ty-tech/ponify-server#deploy)**.
2. Запустите Ponify на ПК или телефоне и укажите URL сервера (например, `https://player.example.com`).
3. Войдите через **Telegram**, **QR-пейринг** (с уже подключённого устройства) или **Bearer-токен** (`ponify-syncd token add <device_id>`).
4. Для пробуждения спящего Android установите на телефон дистрибьютор UnifiedPush (например, `ntfy`), укажите ваш self-hosted сервер `ntfy` и включите UnifiedPush в настройках Ponify.

---

## Сборка из исходников

Требования: **JDK 21**, **Rust 1.96+**, **Android SDK** (для Android и общего KMP-кода). Подробный список системных зависимостей Linux и описание модулей — в **[README.PONIFY.md](README.PONIFY.md)**.

```bash
# Linux Desktop (RPM / distributable)
# Модуль :desktopApp подключается opt-in через desktop-флаг в settings.gradle.kts
# (передайте соответствующее -P-свойство или включите его в gradle.properties).
./gradlew :desktopApp:createDistributable

# Android APK
./gradlew :app:assembleDebug
```
