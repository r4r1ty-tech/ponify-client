# Ponify Client — архитектура, возможности и сборка

<p align="center">
  <img alt="Ponify Client" src="https://img.shields.io/badge/Ponify-Unified%20Client-1DB954?style=for-the-badge&labelColor=0b1a13">
  <img alt="License" src="https://img.shields.io/badge/license-GPL--3.0--only-1DB954?style=for-the-badge&labelColor=0b1a13">
  <img alt="Platforms" src="https://img.shields.io/badge/platforms-Linux%20%7C%20Android-1DB954?style=for-the-badge&labelColor=0b1a13">
  <img alt="Stack" src="https://img.shields.io/badge/stack-Compose%20MP%20%2B%20KMP%20%2B%20Rust-1DB954?style=for-the-badge&labelColor=0b1a13">
</p>

Этот репозиторий (**`r4r1ty-tech/ponify-client`**) — единое кроссплатформенное приложение **Ponify** для **Linux Desktop** (Fedora / Wayland / niri / XWayland) и **Android**. Обе платформы делят общий интерфейс **Compose Multiplatform Material 3 Expressive**, общую тему и дизайн-токены, единое KMP-ядро синхронизации и протокол **`ponify-syncd 0.4.0`**.

- **Идентификаторы и версия:** **Ponify** · `fun.r4r1ty.ponify` (Linux `.desktop` / MPRIS / Secret Service и Android `applicationId`) · **`0.0.0-dev10`** (`versionCode=10`, коммит `21a3577e`).
- **Лицензия:** **GPL-3.0-only** — [LICENSE](LICENSE), [NOTICE](NOTICE), [THIRD-PARTY-NOTICES](THIRD-PARTY-NOTICES) сохранены без изменений.
- **Сервер и спецификация:** [r4r1ty-tech/ponify-server](https://github.com/r4r1ty-tech/ponify-server) (`ponify-syncd 0.4.0`, Go + SQLite, без хранения аудио на сервере).
- **Готовые сборки:** [github.com/r4r1ty-tech/ponify-client/releases](https://github.com/r4r1ty-tech/ponify-client/releases)
- **Сайт проекта:** https://r4r1ty-tech.github.io/ponify-server/

---

## Архитектура и стек

Единое кроссплатформенное ядро объединяет **Kotlin / Compose Multiplatform** и **Rust audio engine**:

| Слой | Назначение |
|---|---|
| Общий Compose Multiplatform UI (`:sharedUi`) | Адаптивный Material 3 Expressive интерфейс: боковая панель (rail 232 dp) на ПК и компактная мобильная навигация на телефоне; системный жест «Назад» (`PlatformBackHandler` + `backStack` + `ponifyParentRoute`); адаптивные карточки треков и окно загрузок (`PonifyDownloadDetailsSheet`, `PonifyDownloadItemRow`); общие экраны «Главная», «Поиск», «Медиатека», «Любимые песни», «Альбомы», «Синхронизация», «Ponify Connect», «Статистика», «Сейчас играет» и «Настройки» |
| Единое KMP-ядро синхронизации (`:spotik-core`) | Клиент HTTP API `ponify-syncd 0.4.0`, HLC/LWW-редьюсер, offline-outbox, проверка v1/v2 `features`, локальное хранилище SQLite (WAL, schema v4), Connect-клиент (SSE + polling fallback), буфер offline-first статистики и генерация M3U8 |
| Платформа Linux (`:desktopApp`) | Окно Compose Desktop с динамическим заголовком и прогрессом загрузок (`SpotikDownloadProgress`, `DesktopPonifyBridge`), адаптивный HiDPI-масштаб (в т.ч. niri IPC), MPRIS (`org.mpris.MediaPlayer2.fun.r4r1ty.ponify`), Secret Service keyring (fallback `~/.config/ponify/token` `0600`), фоновый CLI `--ponify-sync` и systemd-таймер, внешний `ponify-fetcher` |
| Платформа Android (`:app`) | MediaStore (`Music/Ponify`) с `READ_MEDIA_AUDIO` и автосканом, Android Keystore, постоянная подпись release APK, Android 16/17 Live Updates (`Notification.ProgressStyle`), встроенный чанковый загрузчик с пулом прокси-релеев (HTTP / YouTube / торренты), интеграция `AudioSourceRegistry` + `StreamRouting.keptFile`, пробуждение спящего устройства через self-hosted `ntfy` + UnifiedPush |
| Аудиоядро (`core_engine`, Rust) | Воспроизведение локальных FLAC, Ogg Opus (pure-Rust декодер с `pre-skip`/`end-trim`), MP3 и других форматов |

---

## Дизайн, темы и Gem-Note

- **Фирменная иконка Gem-Note:** минималистичный геометрический знак Ponify используется на Linux (`.desktop` / панель) и Android.
- **6 цветовых тем + истинный `#000000` AMOLED + динамическая тема из обложки:**
  - 6 подобранных пресетов акцента на перцептивной палитре OKLCH с проверкой контраста WCAG AA;
  - истинно чёрный `#000000` режим AMOLED для OLED-экранов;
  - динамическая палитра, извлекаемая из обложки текущего трека (и поддержка `matugen` на Linux);
  - светлая, тёмная и системная темы.
- **Типографика и движение:** **Roboto Flex** (с кириллицей и `tnum`), иконки **Material Symbols Rounded**, сгруппированные списки M3E (`2.dp`), `LinearWavyProgressIndicator`, `MotionScheme.expressive()` и морфинг углов Play/Pause.

---

## Функциональность

### 1. Синхронизация манифеста (`ponify-syncd 0.4.0`, протокол v2)

- **Первый синк:** строго `GET /v1/snapshot?include_deleted=1` (включая tombstone) + replay `GET /v1/ops?since=0` для точного восстановления per-field HLC-клоков в одной транзакции.
- **Инкрементальный цикл:** `GET /v1/ops?since=<cursor>&limit=500`, атомарный `POST /v1/ops` батчами ≤500 операций / ≤1 MiB; деление батча при `413` / `too_many_ops`, карантин одиночного `400 invalid_op`, ожидание `Retry-After` на `429`.
- **Поля v2:** `album_completion`, `artwork_url`, `lyrics`, **`synced_lyrics` (LRC с временными метками)** и **`genres` (`[]string`)**. Опциональные поля проверяются по списку `features` из `/healthz`.
- **Синхронные тексты:** парсер LRC (`[mm:ss.xx]`, `[mm:ss.xxx]`, несколько меток, `[offset:ms]`), подсветка текущей строки по `positionMs`, автоскролл и fallback на plain `lyrics` или встроенный текст / `.lrc` рядом с файлом.
- **Сканер, корзина и плейлисты:** потоковый SHA-256 с кэшированием по `(path, size, mtime)`, детерминированный `trk_<ULID>` без ISRC, grace-период 24 ч / 2 скана перед `delete`, корзина (trash) вне библиотеки на 30 дней и атомарная запись `liked_newest.m3u8`, `liked_oldest.m3u8`, `top_2026.m3u8`.

### 2. Авторизация: Telegram + QR-пейринг + Bearer-токен

- **Telegram:** `POST /v1/auth/telegram/start` → подтверждение в боте → `POST /v1/auth/poll`.
- **QR-пейринг:** новое устройство вызывает `POST /v1/auth/pair/start` и показывает QR/код; авторизованное устройство сканирует и подтверждает через `POST /v1/auth/pair/approve`.
- **Управление устройствами:** просмотр подключённых клиентов (`GET /v1/auth/devices`) и мгновенный отзыв доступа (`POST /v1/auth/devices/{id}/revoke`).
- **Секреты:** на Android — **Android Keystore** (`EncryptedSharedPreferences`, без plain-fallback, исключён из системного бэкапа), на Linux — **Secret Service** (`service=fun.r4r1ty.ponify`) или файл `~/.config/ponify/token` с правами `0600`. В логах и `config.json` токены никогда не хранятся.

### 3. Ponify Connect (`ntfy` + UnifiedPush)

- **Управление и перенос воспроизведения:** просмотр онлайн-устройств (`GET /v1/connect/devices`), публикация состояния (`POST /v1/connect/state`), отправка команд play/pause/seek/skip (`POST /v1/connect/command`), перенос очереди (`POST /v1/connect/transfer`).
- **Realtime:** постоянный поток `GET /v1/connect/stream` (SSE) с автоматическим fallback на `GET /v1/connect/pending`.
- **Пробуждение спящего Android:** клиент регистрирует подписку **UnifiedPush** на **self-hosted `ntfy`** через `PUT /v1/connect/push` (и удаляет при выходе через `DELETE /v1/connect/push`). Push служит сигналом «проснуться и забрать pending-команды», не перенося токены или секреты.
- **Сценарий отсутствующего трека:** если при переносе воспроизведения выбранного трека нет на целевом устройстве, клиент **автоматически пропускает его на следующий доступный трек**, отправляет уведомление через `POST /v1/connect/event` и предлагает скачать отсутствующий трек (встроенно на Android или через `ponify-fetcher` на Linux).

### 4. Опциональная offline-first статистика прослушиваний

- **Отключается одной настройкой** и уважает локальную приватность (`DELETE /v1/stats/events` полностью стирает историю на сервере).
- **Offline-first:** факты прослушивания сначала копятся в локальном SQLite-буфере; при появлении сети отправляются батчами через `POST /v1/stats/events`.
- **Сводка:** `GET /v1/stats/summary` агрегирует минуты и количество прослушиваний по трекам, артистам, альбомам и жанрам (`genres`).

### 5. Докачка аудио (Android APK и Linux `ponify-fetcher`)

- **Android (внутри APK):**
  - **Адаптивный чанковый HTTP-загрузчик** (`ChunkedDownloadClient.kt`): атомарная докачка через `.part.meta`, динамический размер чанков **`128 KiB`–`1 MiB`**, проверка `sha256` и длительности.
  - **Пул прокси-релеев** (`ProxyRelayPool.kt`): список зеркал из `ponify_proxy_mirrors`, **Circuit Breaker** и EWMA health-scoring.
  - **Режим прокси** (`PonifyProxyMode`): `AUTO` / `ALWAYS` / `DIRECT` (единый контракт между UI и загрузчиком).
  - **Каскад источников:** приоритет `http` → `torrent` → `youtube` (`SpotikDownloadEngine`), **быстрый fail-over торрентов** (`metadataTimeout = 20s`, `noPeersTimeout = 25s`, причина `torrent_no_peers`). Soulseek — статус `needs_manual`.
  - **Интеграция локального кэша и библиотеки:** `AudioSourceRegistry` + `StreamRouting.keptFile` для приоритетного воспроизведения уже скачанных файлов; разрешение `READ_MEDIA_AUDIO` (и legacy `READ_EXTERNAL_STORAGE` ≤ API 32) с автосканом `Music/Ponify` и fallback-сопоставлением треков манифеста (`PonifyLocalLibraryScanner`).
  - **UI и уведомления:** адаптивная вёрстка окна загрузок (`PonifyDownloadDetailsSheet`, `PonifyDownloadItemRow`) и карточек треков, кнопки «Повторить» и «Повторить упавшие», системный жест «Назад» (`PlatformBackHandler` + `backStack` + `ponifyParentRoute`); **Android 16/17 Live Updates** (`Notification.ProgressStyle` с сегментами, `POST_PROMOTED_NOTIFICATIONS`, чип статуса, ETA, троттлинг 1 с).
- **Linux (`ponify-fetcher` и Desktop UI):** внешний Go-бинарник из [ponify-server](https://github.com/r4r1ty-tech/ponify-server) для qBittorrent / `yt-dlp` / HTTP / Soulseek, проверка `ffprobe`/`flac -t`/`sha256`, запись тегов/обложки/`SYNCEDLYRICS` (`tagwriter`) и публикация в `~/Music/Ponify`; в окне Desktop отображаются динамический заголовок окна, прогресс, скорость и ETA (`SpotikDownloadProgress`, `DesktopPonifyBridge`, `Main.kt`).
- **Выбор качества:** настройка `ASK_EVERY_TIME` по умолчанию с возможностью запомнить предпочтение.

---

## Скриншоты

| «Главная» (тёмная тема) | «Главная» (светлая тема) |
|---|---|
| ![Ponify — главная, тёмная тема](docs/screenshots/home-dark.png) | ![Ponify — главная, светлая тема](docs/screenshots/home-light.png) |

| «Любимые песни» | «Альбомы» |
|---|---|
| ![Ponify — любимые песни](docs/screenshots/liked-dark.png) | ![Ponify — альбомы](docs/screenshots/albums-dark.png) |

| «Синхронизация Ponify» | «Сейчас играет» |
|---|---|
| ![Ponify — синхронизация](docs/screenshots/sync-dark.png) | ![Ponify — сейчас играет](docs/screenshots/nowplaying.png) |

---

## Установка и подключение к серверу

### Готовые пакеты

Скачайте сборки из **[github.com/r4r1ty-tech/ponify-client/releases](https://github.com/r4r1ty-tech/ponify-client/releases)**:

```bash
# Linux Desktop (RPM, x86_64)
sudo dnf install ./ponify-*.x86_64.rpm

# Android APK (arm64-v8a для телефонов, universal для эмуляторов/x86_64)
adb install -r ponify-android-*-arm64-v8a.apk
```

### Подключение к `ponify-server`

1. Разверните **`ponify-syncd 0.4.0`** (и `ntfy` для UnifiedPush) по инструкции в **[r4r1ty-tech/ponify-server](https://github.com/r4r1ty-tech/ponify-server#deploy)**.
2. На экране входа укажите HTTPS-адрес вашего сервера и авторизуйтесь через **Telegram**, **QR-пейринг** или **Bearer-токен**.
3. Для пробуждения Android в фоне установите дистрибьютор UnifiedPush (`ntfy`), подключённый к вашему self-hosted `ntfy`.

---

## Пути данных, CLI и systemd (Linux)

- Конфиг: `~/.config/ponify/config.json` (`0644`, без токена)
- Токен (fallback/CLI): `~/.config/ponify/token` (`0600`)
- БД и корзина: `~/.local/share/ponify/` (`ponify/ponify.sqlite`, `ponify/trash/`)
- Состояние, блокировка и логи: `~/.local/state/ponify/` (`sync.lock`, `app.log`)
- Кэш: `~/.cache/ponify/`
- Музыкальная библиотека: `~/Music/Ponify` (плейлисты: `~/Music/Ponify/.ponify/playlists/*.m3u8`)

Пример headless-синхронизации:

```bash
ponify --ponify-sync --config ~/.config/ponify/config.json
```

Коды выхода CLI: `0` — успех, `1` — ошибка синка/HTTP, `2` — ошибка конфига/токена, `3` — офлайн (outbox сохранён). Юниты user-systemd: `packaging/systemd/ponify-sync.service` и `ponify-sync.timer`.

HiDPI на Wayland/niri: приоритет масштаба `PONIFY_UI_SCALE` → `ui_scale` в `config.json` → focused output из `niri msg --json` → AWT `defaultTransform` → `GDK_SCALE` → `1.0`.

---

## Сборка из исходников

Требования: **JDK 21**, **Rust 1.96+**, **Android SDK** (`platforms;android-37.1` и `ANDROID_HOME` / `local.properties`), а для Linux-пакета также `alsa-lib-devel`, `dbus-devel`, `rpm-build`, `pkgconf-pkg-config`, `clang`, `cmake`, `ninja-build`.

### Версионирование и постоянная подпись release APK

- Версия задаётся в `gradle.properties` через свойства `ponify.versionCode` и `ponify.versionName` (сейчас `ponify.versionCode=10`, `ponify.versionName=0.0.0-dev10`).
- Постоянная подпись release APK читается из `~/.config/ponify/signing.properties` (путь можно переопределить через `-Pponify.signingProps=/path/to/signing.properties`) с ключами `storeFile`, `storePassword`, `keyAlias`, `keyPassword`.
- Для CI поддерживаются переменные окружения `PONIFY_KEYSTORE_PATH`, `PONIFY_KEYSTORE_PASSWORD`, `PONIFY_KEYSTORE_ALIAS`, `PONIFY_KEY_PASSWORD` (имеют приоритет над файлом). Секреты и keystore в репозиторий не коммитятся.

```bash
# Linux Desktop (app-image / distributable, без пересборки Rust-ядра)
./gradlew -Prustify.desktop=true -Prustify.loginHelper=false -Pponify.skipRustCore=true \
  -x :desktopApp:buildRustCoreDesktop :desktopApp:createDistributable

# Android release APK (arm64-v8a)
./gradlew -Pponify.skipRustCore=true :app:assembleRelease -Pponify.abis=arm64-v8a

# Юнит-тесты (пример точечного прогона без пересборки Rust-ядра)
./gradlew -Prustify.desktop=true -Prustify.loginHelper=false -Pponify.skipRustCore=true \
  :spotik-core:desktopTest :sharedUi:desktopTest :app:testDebugUnitTest
```

Примечание: при работе на локальной машине с ограниченными ресурсами рекомендуется запускать сборку и тесты инкрементально (`nice -n 19`, `--max-workers=1`, `-Pponify.skipRustCore=true`, точечные `--tests`). Полные сборки с Rust `core_engine` удобно выполнять в CI.

---

## Лицензия и атрибуция

- Лицензия клиента: **GPL-3.0-only**.
- Все обязательные юридические файлы сохранены без изменений: [LICENSE](LICENSE), [NOTICE](NOTICE), [THIRD-PARTY-NOTICES](THIRD-PARTY-NOTICES).
- Встроенные шрифты (Roboto Flex, OFL-1.1), иконки (Material Symbols Rounded, Apache-2.0) и кодек Ogg Opus (`opus-pure`, BSD-3-Clause) перечислены в `NOTICE` и `THIRD-PARTY-NOTICES`.
