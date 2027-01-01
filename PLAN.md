# Ponify (app-linux/) — план и текущее состояние

> Дата среза: **2027-01-02** (релиз-чекпоинт **`0.0.0-dev10`**, `versionCode=10`, коммит `21a3577e`; единый кроссплатформенный клиент Ponify: Linux Desktop + Android APK из `app-linux/`; `app/` — архивный; добавлены Telegram/QR Auth, Ponify Connect + `ntfy`/UnifiedPush, offline-first статистика прослушиваний, `synced_lyrics`, постоянная подпись release APK, Android 16/17 Live Updates, `READ_MEDIA_AUDIO` + автоскан `Music/Ponify`, чанковый загрузчик `ChunkedDownloadClient` + `ProxyRelayPool` + `PonifyProxyMode`, быстрый fail-over торрентов `20s`/`25s`, `AudioSourceRegistry` + `StreamRouting.keptFile`, адаптивный UI загрузок, системный жест «Назад» и динамический заголовок/прогресс на Desktop). Репозиторий: `r4r1ty-tech/ponify-client` (локально `/home/alex/dev/spotik/app-linux`, ветка `spotik`, апстрим `PabloSoage/Rustify` `v6.1.2-beta`). Ключевые коммиты форка: `1bbdb4b4`, `f7bdd29f`, `c245f09a`, `09f146c0`, `e83e8ee1`, `38e8b604`, `8e6d78e5`, `21a3577e`.
> Продукт: **Ponify** (единый клиент для Linux Desktop и Android, форк Rustify). Ребрендинг Spotik→Ponify **выполнен и ACCEPT** (имена/ID/пути/CLI/упаковка на `ponify`); внутренние имена `spotik-core`/`Spotik*`/`com.varuna.rustify.*` сохранены осознанно (legacy internal).
> Общий контекст: `/home/alex/dev/spotik/PLAN.md`; требования — `/home/alex/dev/spotik/docs/spec/06-LINUX-APP.md`, `/home/alex/dev/spotik/docs/ADR-0004-linux-player.md`, `/home/alex/dev/spotik/app-linux/docs/PIXELPLAYER-UI-SPEC.md`, `/home/alex/dev/spotik/docs/CLIENTS.md`.

## 1. Что это за проект и его место

**Ponify (`r4r1ty-tech/ponify-client`)** — единый кроссплатформенный плеер экосистемы Ponify для **Linux Desktop** (Fedora/niri, Wayland/XWayland) и **Android** на базе форка **Rustify** `v6.1.2-beta` (`36a6147…`, GPL-3.0-only, Kotlin/Compose Multiplatform + Rust `core_engine`):

- локальная библиотека Ponify (`~/Music/Ponify` на Linux, `Music/Ponify` через MediaStore на Android), воспроизведение FLAC/Opus/MP3 (Ogg Opus через pure-Rust `opus-pure`, MPRIS на Linux);
- дизайн-система **Material 3 Expressive**: светлая/тёмная/AMOLED темы, 6 цветовых пресетов + динамическая тема из обложки, OKLCH-палитра / `matugen` на Linux, шрифт Roboto Flex (кириллица), Material Symbols Rounded, фирменная иконка **Gem-Note**;
- единое KMP-ядро синхронизации `:spotik-core` (SQLite WAL, HLC/LWW, outbox, сканер FLAC/Opus/MP3, trash/restore, M3U, `wanted`, Auth Telegram/QR, Ponify Connect SSE + `ntfy`/UnifiedPush, offline-first статистика) + headless CLI и systemd user timer на Linux; докачка — через внешний `ponify-fetcher` (Go, из `ponify-server`) на Linux и встроенный загрузчик на Android;
- апстрим-интеграции отключены: обновления, ProblemReport, голосовые `MODEL_URLS`, MCP (порт 39517), ServerLink, `rustify://`, спонсоры; сторонние источники музыки (YouTube, Deezer, Subsonic, веб-плеер) по умолчанию скрыты политикой `SpotikUiPolicy` и включаются пользовательским переключателем `ponify_allow_external_sources` (дефолт **OFF**) в Настройках;
- **внутренние имена — не бренд**: Kotlin namespace `com.varuna.rustify.*` (WM_CLASS — остаточный риск), имена классов `Spotik*`, модуль `spotik-core`, `SpotikTheme` — legacy internal; наружу — бренд **Ponify**, флаг `--ponify-sync`.
- Лицензия: **GPL-3.0-only**; `LICENSE`, `NOTICE`, `THIRD-PARTY-NOTICES` и атрибуция Rustify сохранены; `opus-pure` (BSD-3), Roboto Flex (OFL-1.1), Material Symbols Rounded (Apache-2.0) отражены в `NOTICE`/`THIRD-PARTY-NOTICES`/`licenses/`.

## 2. Архитектура и расположение

```
app-linux/ (корень репо, форк Rustify)
├── desktopApp/          # jvmMain: Main.kt, SpotikTheme/окно, WindowMemory, HiDPI; jpackage RPM/AppImage (build.gradle.kts)
├── shared/              # desktopMain: AppDirs.kt, SpotikUiScale.kt (HiDPI-резолвер niri), platform-интеграции
├── sharedUi/            # Compose UI (commonMain/desktopMain): тема SpotikTheme, Look, экраны, mini/floating-плеер, строки
│   └── src/commonMain/composeResources/font/{roboto_flex.ttf, material_symbols_rounded.ttf}
├── spotik-core/         # ядро синка (Kotlin/JVM)
│   ├── commonMain/.../spotik/core/{Hlc.kt, HlcClock.kt, Models.kt, Reducer.kt, Api.kt, Sync.kt, Validation.kt, SpotikLog.kt}
│   └── desktopMain/.../spotik/core/{SqliteSpotikStore.kt, SpotikScanner.kt, AudioMetadata.kt, SpotikTrash.kt,
│       SpotikPlaylists.kt, SpotikRuntime.kt, SpotikSyncCli.kt, SpotikConfig.kt, TokenStore.kt, SyncLock.kt, SpotikPaths.kt}
├── core_engine/         # Rust (Symphonia, cpal, souvlaki/MPRIS, opus-pure, lofty); Cargo.toml
├── app/                 # Android-таргет единого клиента Ponify (MediaStore, Keystore, UnifiedPush/ntfy, встроенный загрузчик)
├── wear/, iosApp/, server/   # прочие апстрим-модули (не основные)
├── packaging/
│   ├── systemd/{ponify-sync.service, ponify-sync.timer}   # уже переименованы (ранее spotik-sync.*)
│   └── config.example.json
├── design-tokens.json   # общие токены (radii/spacing/typography/colorRoles/seed) ↔ SpotikDesignTokens (тест паритета)
├── licenses/, NOTICE, THIRD-PARTY-NOTICES, LICENSE
├── docs/screenshots/, README.md (апстрим; исторический), README.PONIFY.md, spotik-core/README.md (модуль spotik-core — внутр. имя)
└── gradle/, settings.gradle.kts, scripts/, site/, tools/, assets/, build.gradle.kts
```

**Идентификаторы и пути (ребрендинг Ponify выполнен):**

| Что | Значение (Ponify) | Было (Spotik) |
|---|---|---|
| Имя приложения | **Ponify** | Spotik Linux |
| app-id / desktop / MPRIS / keyring SERVICE | **`fun.r4r1ty.ponify`** | `fun.r4r1ty.spotik` |
| RPM / package | **`ponify-linux`** | `spotik-linux` |
| Данные | `~/.local/share/ponify` (`$XDG_DATA_HOME/ponify`) | `~/.local/share/spotik` |
| Конфиг/секреты | `~/.config/ponify` (`config.json`; token fallback 0600) | `~/.config/spotik` |
| Состояние | `~/.local/state/ponify` (`sync.lock`, `app.log`) | `~/.local/state/spotik` |
| SQLite | `~/.local/share/ponify/ponify/ponify.sqlite` (WAL, `busy_timeout=5000`, **`schema_version=4`**; миграции 2→3 `artwork_url`/`lyrics`, 3→4 `synced_lyrics` + `listening_events`) | `…/spotik/spotik.sqlite` |
| Корзина | `~/.local/share/ponify/ponify/trash/<track_id>/` | `…/spotik/trash/` |
| M3U | `<library>/.ponify/playlists/` → `liked_newest.m3u8`, `liked_oldest.m3u8`, `top_2026.m3u8` | — |
| CLI | `Ponify --ponify-sync --config …` (проверено в E2E) | — |
| systemd | `ponify-sync.service`/`ponify-sync.timer` (раз в 5 мин, `Persistent=true`, `LANG=C.UTF-8`; в `packaging/systemd/` уже `ponify-sync.*`) | `spotik-sync.*` |

**Хранилище `spotik-core`:** таблицы `tracks`, `field_clocks`, `local_tracks`, `outbox_ops`, `sync_state`, `wanted`, `trash_index`, `listening_events`; **schema 4** (`artwork_url`/`lyrics`, `synced_lyrics`, offline-буфер статистики); блокировка `flock`/`FileChannel.tryLock` на `~/.local/state/ponify/sync.lock`.

**Синк:** `/healthz` (protocol/features, без поля → v1) → `/v1/time` (HLC, offset RTT/2) → первый синк строго `GET /v1/snapshot?include_deleted=1` до любого локального `add`, затем точный replay `GET /v1/ops?since=0&limit=500` до `seq` снимка (лимит 200 страниц / 50k опов; fallback seeded с `warn`), `tracks+clocks+cursor` одной транзакцией → инкрементальный pull по 500 → `OutboxPusher` батчи ≤500/≤1 MiB (split на 413/`too_many_ops`/400, quarantine единичного `invalid_op`, 401/403 без ретраев, 429 `Retry-After` раньше 401/403) → скан/trash/restore/wanted/M3U → опционально `ponify-fetcher`. Контракт — `/home/alex/dev/spotik/docs/protocol.md` (§10 v2 `album_completion`, §11 `artwork_url`/`lyrics`), векторы v1 (8) + v2 (11) в `spotik-core/src/desktopTest/resources/`; `artwork_url`/`lyrics` в исходящих ops — только при `features` `artwork`/`lyrics` из `/healthz` (feature-gating); `Track.artworkUrl`/`lyrics` в `Models.kt`, `lyricsForPath`/`ponifyLyricsText` для UI «Текст».

**Сканер и корзина:** FLAC/Ogg Opus/MP3 нативно (без `ffprobe`/GUI), ISRC (Vorbis/ID3 `TSRC`/`TXXX:ISRC`, UTF-16 BOM), SHA-256 потоково 128 KiB с кэшем `(path,size,mtime)`, дедуп ISRC в пользу lossless/большего файла, `trk_<26 Crockford ULID>` для файлов без ISRC с manifest-fallback (size + duration ±2.5 с + title/artist/album), grace удаления 24 ч / 2 скана, известные tombstone не воскрешаются (файл → `trash/`, 30 дней), `restore` из trash или `wanted`. **Artwork/lyrics (0.3.0, ACCEPT):** `AudioMetadata` читает `LYRICS`/`LABEL`/`TPUB`/`USLT`/`TXXX`, сканер подхватывает теги и обложки; UI показывает обложки из манифеста (fallback `artworkUrl`; локальная обложка приоритетом; фикс подбора по артисту — `artifacts/linux-ui-artwork-20261230-183923/REPORT.md`), экран/панель «Текст» (`ponifyLyricsText`).

**Тема/дизайн:** `SpotikTheme.kt` (`MaterialExpressiveTheme` + `MotionScheme.expressive()`), `design-tokens.json` + `SpotikDesignTokens` (паритет тестом), PixelPlayer-паритет: seed `#6C4FF5`, точные fallback Light/Dark (48 ролей), AMOLED `#000000/#080808/#101010/#181818/#242424`, Shapes 8/16/24/28, MaterialShapes (`Cookie9Sided`, `Clover8Leaf`, `SoftBurst`, `Cookie4Sided`), Roboto Flex 300–800, 15 стилей + Emphasized, пресеты Океан/Мята/Лес/Янтарный/Закат/Роза/Лаванда/Графит, режимы System/Light/Dark, `~/.config/ponify/matugen.properties`; для не-#6C4FF5 seed пока OKLCH + точные fixed-роли (HCT — остаточный gate). **Апстрим-аудио:** `core_engine` + `OpusBackend` на `opus-pure 0.2.7` (Ogg Opus, pre-skip/end-trim, fallback Symphonia), MPRIS `org.mpris.MediaPlayer2.fun.r4r1ty.ponify`.

**Что скрыто/выключено:** по умолчанию активны и видны только собственные источники Ponify; сторонние бэкенды/сервисы (YouTube, Deezer, Subsonic, веб-плеер) скрыты политикой `SpotikUiPolicy` за переключателем `ponify_allow_external_sources` (дефолт **OFF**) в Настройках; AI/подкасты/радио/Wear, апдейтер, ProblemReport, voice `MODEL_URLS`, MCP, `rustify://`, ServerLink, спонсоры отключены/скрыты (`CommandPalette`/`Visualizer` сохранены).

## 3. Что уже сделано (статусы)

| Работа | Что | Статус | Дата / артефакты |
|---|---|---|---|
| **Spike T11R** | desktop-сборка `-Prustify.loginHelper=false`, niri/XWayland, MPRIS, FLAC+Opus (добавлен `opus-pure 0.2.7`, 10/10 decode-тестов), `SpotikTheme`-прототип (light/dark/AMOLED, WCAG 4/4), `spotik-core` JVM (HLC, 8 векторов v1, живой контракт, 429/Retry-After, token-file 0600), CLI `--ponify-sync`, RPM | **ACCEPT** (технический Go по ADR-0004; Rustify основной, Looper не нужен) | `artifacts/linux-spike-20261229-232441/report.md` |
| **P0** | Ребрендинг/ID/пути, отключение апстрим-интеграций, `SpotikMode`/UI-политика, унификация секретов с TokenStore, NOTICE BSD-3 `opus-pure`, иконка 512, RPM пересобран, анти-сетевые тесты | **ACCEPT** | `artifacts/linux-p0-20261230-002642/report.md` |
| **L2** | Тема/дизайн: бандл Roboto Flex (OFL-1.1) + Material Symbols Rounded (Apache-2.0), OKLCH light/dark/AMOLED, Appearance-настройки, `design-tokens.json`/`SpotikDesignTokens`, миграция ~100+ UI-файлов на токены, `THIRD-PARTY-NOTICES`, `licenses/` | **ACCEPT** | `artifacts/linux-l2-theme-20261230-011405/report.md` |
| **L3** | Prod `spotik-core`: SQLite (schema 2→3, 7 таблиц), первый синк + replay `since=0`, outbox/split/quarantine, сканер/trash/restore/wanted/M3U, `SpotikRuntime`, headless CLI (`--config/--server/--library/--token-file/--device-id/--once/--watch/--dry-run/--only/--fetcher/--run-fetcher/--restore/--delete/--allow-insecure-http`), systemd unit/timer; live E2E `PASS=36/FAIL=0` (сервер 0.3.0, schema 3) | **ACCEPT** | `artifacts/linux-l3-core-20261230-014942/report.md`, `artifacts/linux-l3-final-20261230-034214/report.md`, `artifacts/linux-l3-e2e-20261230-183607/report.md` |
| **Artwork/lyrics** | `ponify-fetcher` `internal/tagwriter` (ffmetadata через ffmpeg: title/artist/album/album_artist/track/disc/date/label/ISRC/lyrics/обложка, атомарно, `tagging.*`, ошибки не валят импорт, state `manifest_sha256`/`manifest_size_bytes`, раздельная проверка SHA/size); `spotik-core`: `Track.artworkUrl`/`lyrics`, `AudioMetadata` (`LYRICS`/`LABEL`/`TPUB`/`USLT`/`TXXX`), сканер, SQLite schema v3 (миграция 2→3), `lyricsForPath`, `ponifyLyricsText`, UI «Текст» и обложки из манифеста (fallback `artworkUrl`, фикс подбора по артисту); RPM пересобран | **ACCEPT** | `artifacts/artwork-fetcher-20261230-173730/`, `artifacts/artwork-fetcher-fix-20261230-180555/REPORT.md`, `artifacts/linux-ui-artwork-20261230-183923/REPORT.md`, `artifacts/linux-l3-e2e-20261230-183607/report.md` |
| **Synced lyrics, прогресс докачки, новый профиль** | `Track.syncedLyrics` + schema v4 (`tracks.synced_lyrics`), парсер `SYNCEDLYRICS`/LRC в `AudioMetadata`/сканере, `tagwriter` пишет `SYNCEDLYRICS` (ffprobe-тест); `PonifyLyrics`/`lyricsForTrack`; LRC-парсер `SpotikLyricsLrc` + синхронный «Текст» с подсветкой/автоскроллом; по-трековая/по-альбомная докачка `downloadTrack`/`downloadAlbum` (`--only` список в fetcher), фоновый `PonifyDownloadProgress` с парсером событий fetcher, баннер прогресса/итогов/ошибок, отмена; онбординг нового профиля с авто-первым синком и тумблером `auto_download`; error mapping/redaction | **выполнено** (в составе 0.4.0 и единого клиента; `go test -race` / Gradle / E2E PASS) | `artifacts/linux-sync-ux-20261230-193839/`, `artifacts/e2e-unified-apk-pass-20261231-032849/REPORT.md` |
| **HiDPI niri** | `SpotikUiScale.kt` (`PONIFY_UI_SCALE` → `ui_scale` → niri IPC → AWT → `GDK_SCALE` → 1.0), `LocalSpotikUiScale`/`Density`, пересчёт окна и `FloatingPlayer`, `maximize-column` на niri; проверено на `eDP-1 2880×1800` scale 1.75 → окно `2867×1715` физ. px | **ACCEPT** | `artifacts/linux-hidpi-l3fix-20261230-024342/report.md` |
| **Ребрендинг Ponify** | `fun.r4r1ty.ponify`, desktop `fun.r4r1ty.ponify.desktop`, MPRIS `org.mpris.MediaPlayer2.fun.r4r1ty.ponify`, XDG-пути/data `ponify`, `AppDirs`, build.gradle, `README.PONIFY.md`, `ponify-sync.*`, `--ponify-sync`, строки 9 локалей, иконки, NOTICE/THIRD-PARTY, P0-тесты | **ACCEPT** | `artifacts/linux-rebrand-20261230-040200/`, `artifacts/linux-ui-fix-20261230-044456/` |
| **UI 1:1 PixelPlayer (L4)** | Тема/токены/формы/типографика PixelPlayer (seed `#6C4FF5`, fallback-схемы, AMOLED, MaterialShapes, Roboto Flex), PonifyShell (desktop-only, rail 232 dp, Главная/Поиск/Медиатека/Now Playing/MiniPlayer/Настройки/Вид и язык), рабочая CommandPalette, оживлённые контролы, 9 локалей/195 ключей строк, Ponify-экраны Любимые/Альбомы/Синхронизация, DesktopPonifyBridge → `spotik-core` | **ACCEPT** (ревьюер; после фиксов: полные скриншоты 1472×868, тесты 43 PASS — SpotikThemeTest 12, SpotikP0ContractTest 9, SpotikUiLogicTest 7, SpotikBridgeTest 7, LanguagesTest 2, StringsTest 7; живой E2E PASS) | `artifacts/linux-pixel-ui-20261230-042448/`, `artifacts/linux-ui-fix-20261230-044456/`, `artifacts/linux-ui-fix2-20261230-051852/`, `app-linux/docs/PIXELPLAYER-UI-SPEC.md` |
| **UI-фиксы: rail 232 dp и Shuffle/Repeat** | Ширина rail 232 dp (подпись «Синхронизация» не обрезается; `f7bdd29f`); Now Playing Shuffle → `toggleShuffle`, Repeat → OFF→ALL→ONE (`RepeatMode`, `queue_v2.json`, RepeatOne; `c245f09a`) | **ACCEPT** (ревьюер; живой E2E повторно PASS) | `artifacts/linux-ui-fix3-20261230-053006/`, `artifacts/linux-playback-fix-20261230-055409/REPORT.md`, `artifacts/e2e-tester-playback-recheck-20261230-060507/REPORT.md` |
| **Единый APK + Auth/Connect/Stats (повторный E2E Tinydroid)** | `ponify-unified-debug-universal.apk` (sha256 `fe981461274b184a8392274e323e8a98a05b3fcc07a59da999df16b0b5aa8f95`); `go test -race` 5/5, `e2e.sh` PASS=51/FAIL=0, Gradle (`spotik-core` 24/24, `sharedUi` 47/47, `app` 41/41) OK. Живой E2E на Tinydroid: 5 вкладок помещаются на 720px, `defaultDeviceId="ponify-android"`, нет Linux-строк, Telegram Auth (`--tg-api-base-url`, отказ `999999999`, approve `1074442235`), QR-автологин до Keystore + автосинк, SSE `143.8s` без timeout, Connect `pause`/`transfer`/`track_missing` без краша, WAV-302 + обложка 600x600 + lyrics + `local_tracks=present` (`Любимые`/`Альбомы` `1 на устройстве`), Stats API + UI, `ntfy` Go-тест, `FATAL EXCEPTION=0`, `UnsatisfiedLinkError=0`, утечек токена 0 | **PASS** (все P0/P1/P2 баги #8a/#8b/#4/#5/#7/#1/#2/#3/#6 закрыты; мелкий Low-хвост: плитки `PonifySyncScreen` читают `localTracks.size`/`status.wanted.size` без фильтра `done`, косметика усечения на 720px) | `2026-12-31`, `artifacts/e2e-unified-apk-pass-20261231-032849/REPORT.md` |
| **Переключатель «Сторонние источники музыки» (`ponify_allow_external_sources`)** | Пользовательский переключатель в Настройках (дефолт **OFF** — только Ponify); скрывает/открывает сторонние бэкенды (YouTube, Deezer, Subsonic, веб-плеер) через единую `SpotikUiPolicy` на Linux и Android | **ACCEPT** | `app-linux/` |
| **Фиксы вёрстки и надписей Android APK (Задача 2)** | Исправлены статус-бар светлой темы, обрезания «Перемешать»/«Любимые»/«К загрузке», склонения числительных, счётчики плиток `PonifySyncScreen`, форматирование времени синка и дубли заголовков в настройках; пересобран единый APK `/home/alex/dev/spotik/artifacts/apk/ponify-unified-debug-universal.apk` (`273M`, sha256 `e7ff17adfab9c67617b834115e7517a0edbfd9be578d75038ef7ef07878822e9`); пройдены юнит-тесты и `:app:assembleDebug`, живой E2E обновлённого APK пока не перезапускался | **ACCEPT** | `app-linux/`, `artifacts/apk/ponify-unified-debug-universal.apk` |
| **Подпись release APK и версионирование** | Постоянная подпись из `~/.config/ponify/signing.properties` (или `-Pponify.signingProps` / env `PONIFY_KEYSTORE_*`), `ponify.versionCode=10` и `ponify.versionName=0.0.0-dev10` в `gradle.properties` | **выполнено** | коммиты `09f146c0`, `21a3577e` |
| **Android 16/17 Live Updates и Desktop-прогресс** | `Notification.ProgressStyle` с сегментами, `POST_PROMOTED_NOTIFICATIONS`, короткий чип статуса, ETA, троттлинг 1 с; на Desktop — динамический заголовок окна, прогресс, скорость и ETA (`SpotikDownloadProgress`, `DesktopPonifyBridge`, `Main.kt`) | **выполнено** | коммиты `e83e8ee1`, `b4c44ea8` |
| **`READ_MEDIA_AUDIO` + автоскан `Music/Ponify`** | Разрешение `READ_MEDIA_AUDIO` (и legacy `READ_EXTERNAL_STORAGE` ≤32), автоскан `PonifyLocalLibraryScanner` в `AndroidPonifyBridge.load()` с троттлингом 3 с, fallback-сопоставление с треками манифеста, сохранение `content://` URI | **выполнено** | коммит `38e8b604` |
| **Загрузки dev10: чанки, прокси-релеи, fail-over, UI** | `ChunkedDownloadClient.kt` (`.part.meta` + адаптивное чанкование `128 KiB`–`1 MiB`), `ProxyRelayPool.kt` (`ponify_proxy_mirrors` + Circuit Breaker + EWMA), `PonifyProxyMode` (`AUTO`/`ALWAYS`/`DIRECT`), интеграция `AudioSourceRegistry` + `StreamRouting.keptFile`, быстрый fail-over торрентов (`20s`/`25s`, `torrent_no_peers`), адаптивная вёрстка окна загрузок и карточек треков, кнопки «Повторить» / «Повторить упавшие», системный жест «Назад» (`PlatformBackHandler` + `backStack` + `ponifyParentRoute`) | **выполнено** | коммиты `8e6d78e5`, `21a3577e` |

## 4. Что делаем сейчас / в работе

- **Ребрендинг Ponify выполнен и ACCEPT:** приложение **Ponify**, `fun.r4r1ty.ponify`, desktop `fun.r4r1ty.ponify.desktop`, MPRIS `org.mpris.MediaPlayer2.fun.r4r1ty.ponify`, `/opt/ponify-linux/bin/Ponify` + `/usr/bin/ponify-linux`, XDG-пути `~/.local/share/ponify` (`ponify/ponify.sqlite`), `~/.config/ponify`, `~/.local/state/ponify`, `~/.cache/ponify`, `README.PONIFY.md`, `ponify-sync.*`, `--ponify-sync`, строки/иконки/`core_engine`; модуль `spotik-core` и классы `Spotik*` — внутренние имена. Тесты и RPM собраны, smoke на niri пройден.
- **UI 1:1 PixelPlayer (L4) — ACCEPT** ревьюером (после фиксов: desktop-only PonifyShell, рабочая CommandPalette, оживлённые контролы, 9 локалей/195 ключей строк, полные скриншоты 1472×868, тесты 43 PASS; дополнительно приняты фиксы rail 232 dp `f7bdd29f` и Shuffle/Repeat `c245f09a`, живой E2E повторно PASS). Остаточные gate до прода (не блокируют ACCEPT) — HCT-палитра для не-`#6C4FF5` seed, Secret Service keyring (сейчас token-file 0600), 7 локалей — english fallback, 5 подэкранов настроек открывают legacy SettingsScreen, golden-тесты, subset шрифтов, формальный §13-чеклист Go.
- **L2/L3/HiDPI** — ACCEPT; фиксы L3 внесены.
- **Прод и сервер 0.4.0:** прод `glebprod` (`https://player.r4r1ty.fun`) обновлён до **`ponify-syncd 0.4.0`** + self-hosted `ntfy` (`/ntfy/*`), `max_seq: 6843`, 1871 активный трек, `auth_telegram_enabled=false` (`PONIFY_TG_BOT_TOKEN` пока не задан), отчёт `artifacts/deploy-0.4.0-20261230-235536/REPORT.md`.
- **Единый клиент (`r4r1ty-tech/ponify-client`):** Auth (Telegram/QR), Ponify Connect (SSE + `ntfy`/UnifiedPush), offline-first Stats и `synced_lyrics` реализованы и проверены на E2E; Задача 2 (фиксы вёрстки/надписей Android APK, пересобран `ponify-unified-debug-universal.apk` `273M`, sha256 `e7ff17adfab9c67617b834115e7517a0edbfd9be578d75038ef7ef07878822e9`) — **ACCEPT** (пройдены юнит-тесты и `:app:assembleDebug`, живой E2E обновлённого APK пока не перезапускался); переключатель «Сторонние источники музыки» (`ponify_allow_external_sources`, дефолт OFF, `SpotikUiPolicy`) — **ACCEPT**.
- **Актуальное состояние (`0.0.0-dev10`, `versionCode=10`, коммит `21a3577e`):** завершены постоянная подпись release APK (`~/.config/ponify/signing.properties`), Android 16/17 Live Updates (`Notification.ProgressStyle`, `POST_PROMOTED_NOTIFICATIONS`), `READ_MEDIA_AUDIO` + автоскан `Music/Ponify`, чанковый загрузчик `ChunkedDownloadClient.kt` (`.part.meta`, `128 KiB`–`1 MiB`), `ProxyRelayPool.kt` (`ponify_proxy_mirrors`, Circuit Breaker), `PonifyProxyMode` (`AUTO`/`ALWAYS`/`DIRECT`), интеграция `AudioSourceRegistry` + `StreamRouting.keptFile`, быстрый fail-over торрентов (`20s`/`25s`), адаптивный UI загрузок и карточек треков, кнопки «Повторить» / «Повторить упавшие», системный жест «Назад» (`PlatformBackHandler` + `backStack` + `ponifyParentRoute`) и динамический заголовок/прогресс на Desktop.
- **Коммиты** — ветка `spotik` в `app-linux/` до коммита `21a3577e` включительно (push в `origin/spotik` выполнен ранее для `21a3577e`).

## 5. Что осталось / следующая цель

1. **Прод-гейты UI 1:1 (L4 уже ACCEPT):** HCT-палитра для не-`#6C4FF5` seed, Secret Service keyring в GUI (сейчас token-file 0600), перевод 7 локалей (`de/es/fr/it/ja/pt/zh` — english fallback), перенос 5 legacy-подэкранов настроек (Воспроизведение/Звук/Источники/Загрузки/Дополнительное) с legacy SettingsScreen, golden-тесты, subset шрифтов, формальный §13-чеклист Go.
2. **fetcher bridge (O16):** запуск `ponify-fetcher` с `--snapshot`/`--wanted`/`--server` без передачи токена в argv; `--run-fetcher` уже есть в CLI, нужен GUI/интеграция и согласование формата.
3. **Прод-полировка:** Opus conformance RFC 6716 / сверка с libopus + fallback (`libopus`/ffmpeg), поддержка WebM, `duration_ms` для Opus (crossfade/BPM), Seek O(n), формальный §13-чеклист Go до MVP.
4. **Упаковка/установка:** реальная установка RPM (`sudo dnf install`) и запуск из меню/desktop-файла, systemd user units на хосте + dry-run; **Deb** (нужен `fakeroot`, в спайке `packageDeb` падал), AppImage; **Flatpak** — опционально (O11, внешний fetcher в песочнице — отдельное решение).
5. **Тех. долг:** локаль-зависимый тест `EnginePlayerControllerCastTest` (из спайка), WM_CLASS/namespace `com.varuna.rustify.*`, subset шрифтов (Material Symbols Rounded 15,2 МБ, Roboto Flex 1,8 МБ), паритет токенов с Android, проверка HTTPS/TLS к `player.r4r1ty.fun` (прод задеплоен, 0.4.0 + `ntfy`; O9 resolved); adapter HCT/golden-тесты; `tools/desktop/make-appimage.sh` апстримный; массовая загрузка аудио не запускалась (только манифест).

## 6. Как запускать / тестировать

```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk   # или ~/.jdks/temurin-21.0.13+2
export ANDROID_HOME="$HOME/Android/Sdk"; export ANDROID_SDK_ROOT="$ANDROID_HOME"
cd /home/alex/dev/spotik/app-linux

# сборка app-image Desktop (без пересборки Rust-ядра)
./gradlew -Prustify.desktop=true -Prustify.loginHelper=false -Pponify.skipRustCore=true \
  -x :desktopApp:buildRustCoreDesktop :desktopApp:createDistributable
./gradlew -Prustify.desktop=true -Prustify.loginHelper=false :desktopApp:packageRpm
./gradlew -Prustify.desktop=true -Prustify.loginHelper=false :desktopApp:packageDistributionForCurrentOS  # rpm/deb (deb требует fakeroot)

# сборка release APK (arm64-v8a; подпись из ~/.config/ponify/signing.properties)
./gradlew -Pponify.skipRustCore=true :app:assembleRelease -Pponify.abis=arm64-v8a

# тесты (инкрементально, без пересборки Rust-ядра)
./gradlew -Prustify.desktop=true -Prustify.loginHelper=false -Pponify.skipRustCore=true \
  :spotik-core:desktopTest --no-daemon
./gradlew -Prustify.desktop=true -Prustify.loginHelper=false -Pponify.skipRustCore=true \
  :sharedUi:desktopTest :shared:desktopTest :app:testDebugUnitTest
PONIFY_TEST_URL=http://127.0.0.1:<port> PONIFY_TEST_TOKEN_FILE=/tmp/.../token \
  ./gradlew -Prustify.desktop=true :spotik-core:spotikLiveTest --no-daemon   # live-контракт (env-имена PONIFY_TEST_* после ребрендинга)
cargo test --locked --manifest-path core_engine/Cargo.toml --features desktop-audio,media-controls,secure-store

# запуск на niri
desktopApp/build/compose/binaries/main/app/Ponify/bin/Ponify > artifacts/linux-run.log 2>&1 &   # (app-image Ponify)
playerctl -l; grim artifacts/linux-screen.png

# живой E2E ядра/CLI (герметичный, PASS=36/FAIL=0; сервер 0.3.0, schema 3): из корня main-репо
cd /home/alex/dev/spotik && scripts/linux-e2e.sh   # CLI: $PONIFY_CLI (по умолчанию app-linux/.../Ponify/bin/Ponify)
```

- **Логи:** `~/.local/state/ponify/app.log` (тег `[Ponify]` / `[PonifyUi]`), journald для CLI; `playerctl`/`busctl` для MPRIS; скриншоты — `grim`/niri.
- **Артефакты:** `artifacts/linux-<этап>-<timestamp>/` (`report.md`, логи, скриншоты, RPM+sha256, `checks.tsv`/`security-scan.json` в E2E).
- **DoD/ревью-гейт:** 1 кодер + 1 ревьюер; ACCEPT фиксируется ревьюером; тесты/сборка зелёные; секреты только в keyring/0600 и не в логах (тест на синтетический маркер); `pending` ≠ `accepted`; коммиты только по просьбе, по-русски, без AI-трейлеров.

## 7. Решения PM / архитектурные (даты)

| Дата | Решение |
|---|---|
| 2026-12-29 | ADR-0004: Linux = форк Rustify `v6.1.2-beta`, GPL-3.0-only; Looper не нужен; spike T11R — технический Go. |
| 2026-12-30 | Linux P0: отключение апстрим-интеграций и скрытие чужих разделов через флаг режима/UI-политику (O12 default), CommandPalette/Visualizer сохранены; `SpotikSecrets` унифицирован с `TokenStore`. |
| 2026-12-30 | PM: имена/ID/пути Linux — **после ребрендинга** `fun.r4r1ty.ponify`, `ponify-linux`, `~/.local/share/ponify`, `~/.config/ponify`, `~/.local/state/ponify`; ранее — `fun.r4r1ty.spotik`/`spotik-linux`/`~/*/spotik`. Namespace `com.varuna.rustify.*` сохранён (WM_CLASS — остаточный риск). |
| 2026-12-30 | Точные per-field клоки: replay `GET /v1/ops?since=0` после `snapshot?include_deleted=1`, fallback seeded с `warn`; outbox-coalescing только для никогда не отправленных (`attempts=0`) опов. |
| 2026-12-30 | HiDPI: масштаб берётся из niri IPC (приоритет `PONIFY_UI_SCALE` → `ui_scale` → niri → AWT → `GDK_SCALE`), диапазон `0.5..4.0`. |
| 2026-12-30 | Дизайн: OKLCH-палитра и `design-tokens.json` как единый источник токенов; HCT и subset шрифтов — тех. долг. |
| 2026-12-30 | External identity: GPL-атрибуция Rustify сохранена (`LICENSE`, `NOTICE`, `THIRD-PARTY-NOTICES`), атрибуция `opus-pure`/Roboto Flex/Material Symbols отражена. |
| 2026-12-31 | **Политика сторонних источников (`ponify_allow_external_sources`):** по умолчанию в Ponify видны и активны только собственные источники Ponify (дефолт **OFF**); сторонние бэкенды/сервисы (YouTube, Deezer, Subsonic, веб-плеер) скрыты за переключателем «Сторонние источники музыки» в Настройках и контролируются единой `SpotikUiPolicy` на Linux и Android. |
| 2026-12-31 | **Вёрстка/надписи Android APK (Задача 2):** фиксы статус-бара светлой темы, обрезаний «Перемешать»/«Любимые»/«К загрузке», склонения числительных, счётчиков плиток `PonifySyncScreen`, форматирования времени синка и дублей заголовков в настройках; пересобран `ponify-unified-debug-universal.apk` (`273M`, sha256 `e7ff17adfab9c67617b834115e7517a0edbfd9be578d75038ef7ef07878822e9`), **ACCEPT** (юнит-тесты + `:app:assembleDebug`; живой E2E обновлённого APK пока не перезапускался). |

## 8. Открытые вопросы и блокеры

- **O16** — формат интеграции `spotik-core` ↔ `ponify-fetcher` (`--snapshot`/`--server`/`wanted.json`/SQLite): внешний фетчер по `--snapshot`/`--server`; bridge не реализован.
- **O19 resolved** — путь конфига фетчера: `~/.config/ponify/fetcher.json`, env-файл юнита `~/.config/ponify/env` (ссылка в Linux-доке — `docs/CLIENTS.md`).
- **O11** — Flatpak (опционален, внешний fetcher в песочнице — через host systemd/`flatpak-spawn`).
- **O9/O5 resolved** — `ponify-syncd` **0.4.0** + self-hosted `ntfy` (`/ntfy/*`) работают на проде `glebprod`: `https://player.r4r1ty.fun`, `max_seq` 6843, 1871 активный трек, `protocol: 2`, `features: ["album_completion","artwork","lyrics","synced_lyrics","auth","connect","stats","auth_pair"]`, `PONIFY_TG_BOT_TOKEN` пока не задан (`auth_telegram_enabled=false`), бэкап-таймер активен, restore-test 18087 (O5 — AAAA пуст). Итоги: `artifacts/deploy-0.4.0-20261230-235536/REPORT.md` (первичный деплой 0.3.0 — `artifacts/deploy-0.3.0-20261230T142913Z/REPORT.md`). Массовая загрузка аудио не запускалась (по указанию Алексея — только манифест).
- **O10** — AVD/API 37 (для Linux не блокер, общий для Android).
- **Deb** требует `fakeroot` (в спайке отсутствовал); установка RPM/systemd на хост и smoke из установленного пакета не выполнялись.
- **WM_CLASS/namespace** `com.varuna.rustify.*` — остаточный риск ребрендинга; **Secret Service** на машине разработки отсутствует (проверен только token-file 0600).
- **E2E-тестеры 6/6 PASS** (прослушивание/плеер — после фикса Shuffle/Repeat; стиль/UI — 48 Light + 48 Dark ролей совпали с Android, AMOLED 10/10, seed `#6C4FF5`, скриншоты 1472×868); RPM `ponify-linux-6.1.2-1.x86_64.rpm` sha256 `7cf9a95358ce385fbc576c402bdb7447038dda21e641224ce31b9f12ae7e2ff3`.
- **Кто решает:** прод-гейты UI (HCT для не-`#6C4FF5` seed, Secret Service keyring, 7 локалей EN-fallback, 5 legacy-подэкранов настроек, adapter HCT/golden, subset шрифтов, §13 Go), fetcher bridge, Opus conformance/libopus-fallback/WebM, `duration_ms`, Seek O(n) — Linux-исполнитель + ревьюер; O11 (Flatpak/Deb) — Алексей; O16 — Linux-исполнитель + доки; O19/O9/O5/O22 закрыты.
