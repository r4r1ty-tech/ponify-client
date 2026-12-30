<p align="center">
  <img alt="Ponify" src="https://img.shields.io/badge/Ponify-Linux%20%2B%20Android-1DB954?style=for-the-badge&labelColor=0b1a13">
  <img alt="License" src="https://img.shields.io/badge/license-GPL--3.0--only-1DB954?style=for-the-badge&labelColor=0b1a13">
  <img alt="UI" src="https://img.shields.io/badge/UI-Compose%20MP%20M3E-1DB954?style=for-the-badge&labelColor=0b1a13">
  <img alt="Connect" src="https://img.shields.io/badge/Connect-SSE%20%2B%20ntfy%2FUnifiedPush-1DB954?style=for-the-badge&labelColor=0b1a13">
</p>

# Ponify — единый кроссплатформенный клиент (Linux Desktop + Android)

Этот репозиторий — **единое клиентское приложение Ponify (`fun.r4r1ty.ponify`)** для **Linux Desktop и Android** с общим адаптивным интерфейсом **Compose Multiplatform Material 3 Expressive** и общим KMP-ядром синхронизации.

- **Сервер и спецификация протокола:** [r4r1ty-tech/ponify](https://github.com/r4r1ty-tech/ponify) (`ponify-syncd 0.4.0`, Go + SQLite, без аудио на сервере).
- **Сайт проекта:** https://r4r1ty-tech.github.io/ponify/
- **Подробное руководство по сборке и архитектуре клиента:** [README.PONIFY.md](README.PONIFY.md)
- **Лицензия:** **GPL-3.0-only** — файлы [LICENSE](LICENSE), [NOTICE](NOTICE) и [THIRD-PARTY-NOTICES](THIRD-PARTY-NOTICES) сохранены.

---

## Возможности

- **Единый адаптивный UI (Linux + Android):** Compose Multiplatform Material 3 Expressive — боковая панель (rail) на широком окне ПК и мобильная навигация на телефоне; плавный адаптивный масштаб на Wayland/HiDPI.
- **Темы и брендинг:** **6 цветовых тем** + **истинный `#000000` AMOLED** + **динамическая тема из обложки трека**, поддержка `matugen`, шрифт **Roboto Flex**, иконки **Material Symbols Rounded** и фирменная иконка **Gem-Note**.
- **Синхронизация манифеста (протокол v2):** общее KMP-ядро с локальным SQLite (WAL), HLC/LWW по каждому полю, офлайн-outbox, `album_completion`, `artwork_url`, `lyrics`, **синхронные тексты (`synced_lyrics`, LRC)** и `genres`.
- **Авторизация без ручных токенов:** вход через **Telegram**, **QR-пейринг** с уже подключённого устройства или Bearer-токен. Токен хранится в системном хранилище секретов (Android Keystore / Linux Secret Service с fallback на файл `0600`).
- **Ponify Connect:** управление и перенос воспроизведения между ПК и Android в реальном времени (SSE + REST). Спящий Android пробуждается через **self-hosted `ntfy` + UnifiedPush** на вашей VDS. Если выбранного трека нет на целевом устройстве, клиент **пропускает его на следующий доступный трек** и предлагает скачать.
- **Опциональная offline-first статистика:** отключаемый локальный SQLite-буфер событий воспроизведения → фоновая отправка на сервер при наличии сети; минуты и прослушивания по трекам, артистам, альбомам и жанрам.
- **Докачка аудио:**
  - **Android APK:** встроенный загрузчик (HTTP с `Range`/`If-Range`, YouTube, торренты; Soulseek — `needs_manual`), публикация в `Music/Ponify` через MediaStore.
  - **Linux Desktop:** внешний исполнитель `ponify-fetcher` (qBittorrent / yt-dlp / HTTP / Soulseek) с проверкой аудио и записью тегов, обложек и LRC в `~/Music/Ponify`.
- **Локальное воспроизведение:** FLAC, Ogg Opus, MP3 и другие форматы; встроенная интеграция **MPRIS** на Linux; генерация плейлистов `liked_newest.m3u8`, `liked_oldest.m3u8`, `top_2026.m3u8`.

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

## Быстрая сборка

Подробные инструкции для Linux (RPM / distributable / systemd user-таймер) и Android (APK), структура модулей и конфигурация описаны в **[README.PONIFY.md](README.PONIFY.md)**.

```bash
# Требования: JDK 21, Rust 1.96+ (для audio core), Android SDK (для Android/shared)

# Linux Desktop (пакет или запуск)
# Примечание: модуль :desktopApp включается opt-in через desktop-свойство
# в gradle.properties (см. условие include(":desktopApp") в settings.gradle.kts)
# или передачей соответствующего -P-флага из settings.gradle.kts.
./gradlew :desktopApp:createDistributable

# Android APK
./gradlew :app:assembleDebug
```

> Предыдущий отдельный Android-репозиторий [r4r1ty-tech/ponify-player](https://github.com/r4r1ty-tech/ponify-player) переведён в архив. Вся актуальная разработка ведётся здесь.
