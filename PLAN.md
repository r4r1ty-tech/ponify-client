# Ponify (app-linux/) — план и текущее состояние

> Дата среза: **2026-12-30** (после ребрендинга Ponify, L2/L3/HiDPI ACCEPT; UI 1:1 PixelPlayer — на повторном ревью). Репозиторий: `r4r1ty-tech/ponify-linux` (локально `/home/alex/dev/spotik/app-linux`, ветка `spotik`, апстрим `PabloSoage/Rustify` `v6.1.2-beta`). Коммитов форка нет — изменения в рабочем дереве.
> Продукт: **Ponify** (Linux-клиент «Ponify», форк Rustify). Ребрендинг Spotik→Ponify **выполнен и ACCEPT** (имена/ID/пути/CLI/упаковка на `ponify`); внутренние имена `spotik-core`/`Spotik*`/`com.varuna.rustify.*` сохранены осознанно (legacy internal).
> Общий контекст: `/home/alex/dev/spotik/PLAN.md`; требования — `/home/alex/dev/spotik/docs/spec/06-LINUX-APP.md`, `/home/alex/dev/spotik/docs/ADR-0004-linux-player.md`, `/home/alex/dev/spotik/app-linux/docs/PIXELPLAYER-UI-SPEC.md`, `/home/alex/dev/spotik/docs/CLIENTS.md`.

## 1. Что это за проект и его место

**Ponify (Linux)** — десктопный плеер экосистемы Ponify для Fedora/niri (Wayland/XWayland) на базе форка **Rustify** `v6.1.2-beta` (`36a6147…`, GPL-3.0-only, Kotlin/Compose Multiplatform + Rust `core_engine`):

- локальная библиотека Ponify (`~/Music/Ponify`, настраивается `library_root`/`--library`), воспроизведение FLAC/Opus/MP3 (Ogg Opus через pure-Rust `opus-pure`, MPRIS);
- дизайн-система **Material 3 Expressive**: светлая/тёмная/AMOLED темы, OKLCH-палитра из seed/обложки/`matugen`/акцента, шрифт Roboto Flex (кириллица), Material Symbols Rounded;
- продакшн-ядро синхронизации `spotik-core` (Kotlin/JVM: SQLite WAL, HLC/LWW, outbox, сканер FLAC/Opus/MP3, trash/restore, M3U, `wanted`) + headless CLI и systemd user timer; докачка — через внешний `ponify-fetcher` (Go, из main-репо);
- апстрим-интеграции отключены: обновления, ProblemReport, голосовые `MODEL_URLS`, MCP (порт 39517), ServerLink, `rustify://`, спонсоры; чужие разделы скрыты флагом режима (`SpotikMode`/`SpotikUiPolicy` → внутреннее имя);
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
├── app/, wear/, iosApp/, server/   # апстрим-модули (не основные для Linux-форка)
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
| SQLite | `~/.local/share/ponify/ponify/ponify.sqlite` (WAL, `busy_timeout=5000`, `schema_version=2`) | `…/spotik/spotik.sqlite` |
| Корзина | `~/.local/share/ponify/ponify/trash/<track_id>/` | `…/spotik/trash/` |
| M3U | `<library>/.ponify/playlists/` → `liked_newest.m3u8`, `liked_oldest.m3u8`, `top_2026.m3u8` | — |
| CLI | `Ponify --ponify-sync --config …` (проверено в E2E) | — |
| systemd | `ponify-sync.service`/`ponify-sync.timer` (раз в 5 мин, `Persistent=true`, `LANG=C.UTF-8`; в `packaging/systemd/` уже `ponify-sync.*`) | `spotik-sync.*` |

**Хранилище `spotik-core`:** таблицы `tracks`, `field_clocks`, `local_tracks`, `outbox_ops`, `sync_state`, `wanted`, `trash_index`; блокировка `flock`/`FileChannel.tryLock` на `~/.local/state/ponify/sync.lock`.

**Синк:** `/healthz` (protocol/features, без поля → v1) → `/v1/time` (HLC, offset RTT/2) → первый синк строго `GET /v1/snapshot?include_deleted=1` до любого локального `add`, затем точный replay `GET /v1/ops?since=0&limit=500` до `seq` снимка (лимит 200 страниц / 50k опов; fallback seeded с `warn`), `tracks+clocks+cursor` одной транзакцией → инкрементальный pull по 500 → `OutboxPusher` батчи ≤500/≤1 MiB (split на 413/`too_many_ops`/400, quarantine единичного `invalid_op`, 401/403 без ретраев, 429 `Retry-After` раньше 401/403) → скан/trash/restore/wanted/M3U → опционально `ponify-fetcher`. Контракт — `/home/alex/dev/spotik/docs/protocol.md` (§10 v2 `album_completion`), векторы v1 (8) + v2 (11) в `spotik-core/src/desktopTest/resources/`.

**Сканер и корзина:** FLAC/Ogg Opus/MP3 нативно (без `ffprobe`/GUI), ISRC (Vorbis/ID3 `TSRC`/`TXXX:ISRC`, UTF-16 BOM), SHA-256 потоково 128 KiB с кэшем `(path,size,mtime)`, дедуп ISRC в пользу lossless/большего файла, `trk_<26 Crockford ULID>` для файлов без ISRC с manifest-fallback (size + duration ±2.5 с + title/artist/album), grace удаления 24 ч / 2 скана, известные tombstone не воскрешаются (файл → `trash/`, 30 дней), `restore` из trash или `wanted`.

**Тема/дизайн:** `SpotikTheme.kt` (`MaterialExpressiveTheme` + `MotionScheme.expressive()`), `design-tokens.json` + `SpotikDesignTokens` (паритет тестом), PixelPlayer-паритет: seed `#6C4FF5`, точные fallback Light/Dark (48 ролей), AMOLED `#000000/#080808/#101010/#181818/#242424`, Shapes 8/16/24/28, MaterialShapes (`Cookie9Sided`, `Clover8Leaf`, `SoftBurst`, `Cookie4Sided`), Roboto Flex 300–800, 15 стилей + Emphasized, пресеты Океан/Мята/Лес/Янтарный/Закат/Роза/Лаванда/Графит, режимы System/Light/Dark, `~/.config/ponify/matugen.properties`; для не-#6C4FF5 seed пока OKLCH + точные fixed-роли (HCT — остаточный gate). **Апстрим-аудио:** `core_engine` + `OpusBackend` на `opus-pure 0.2.7` (Ogg Opus, pre-skip/end-trim, fallback Symphonia), MPRIS `org.mpris.MediaPlayer2.fun.r4r1ty.ponify`.

**Что скрыто/выключено:** Spotify/YouTube Music/Drive/AI/подкасты/радио/Wear (флаг режима + UI-политика; CommandPalette/Visualizer сохранены), апдейтер, ProblemReport, voice `MODEL_URLS`, MCP, `rustify://`, ServerLink, спонсоры.

## 3. Что уже сделано (статусы)

| Работа | Что | Статус | Дата / артефакты |
|---|---|---|---|
| **Spike T11R** | desktop-сборка `-Prustify.loginHelper=false`, niri/XWayland, MPRIS, FLAC+Opus (добавлен `opus-pure 0.2.7`, 10/10 decode-тестов), `SpotikTheme`-прототип (light/dark/AMOLED, WCAG 4/4), `spotik-core` JVM (HLC, 8 векторов v1, живой контракт, 429/Retry-After, token-file 0600), CLI `--ponify-sync`, RPM | **ACCEPT** (технический Go по ADR-0004; Rustify основной, Looper не нужен) | `artifacts/linux-spike-20261229-232441/report.md` |
| **P0** | Ребрендинг/ID/пути, отключение апстрим-интеграций, `SpotikMode`/UI-политика, унификация секретов с TokenStore, NOTICE BSD-3 `opus-pure`, иконка 512, RPM пересобран, анти-сетевые тесты | **ACCEPT** | `artifacts/linux-p0-20261230-002642/report.md` |
| **L2** | Тема/дизайн: бандл Roboto Flex (OFL-1.1) + Material Symbols Rounded (Apache-2.0), OKLCH light/dark/AMOLED, Appearance-настройки, `design-tokens.json`/`SpotikDesignTokens`, миграция ~100+ UI-файлов на токены, `THIRD-PARTY-NOTICES`, `licenses/` | **ACCEPT** | `artifacts/linux-l2-theme-20261230-011405/report.md` |
| **L3** | Prod `spotik-core`: SQLite (schema 2, 7 таблиц), первый синк + replay `since=0`, outbox/split/quarantine, сканер/trash/restore/wanted/M3U, `SpotikRuntime`, headless CLI (`--config/--server/--library/--token-file/--device-id/--once/--watch/--dry-run/--only/--fetcher/--run-fetcher/--restore/--delete/--allow-insecure-http`), systemd unit/timer; live E2E `PASS=36/FAIL=0` (~36 с) | **ACCEPT** | `artifacts/linux-l3-core-20261230-014942/report.md`, `artifacts/linux-l3-final-20261230-034214/report.md`, `artifacts/linux-l3-e2e-20261230-034330/report.md` |
| **HiDPI niri** | `SpotikUiScale.kt` (`PONIFY_UI_SCALE` → `ui_scale` → niri IPC → AWT → `GDK_SCALE` → 1.0), `LocalSpotikUiScale`/`Density`, пересчёт окна и `FloatingPlayer`, `maximize-column` на niri; проверено на `eDP-1 2880×1800` scale 1.75 → окно `2867×1715` физ. px | **ACCEPT** | `artifacts/linux-hidpi-l3fix-20261230-024342/report.md` |
| **Ребрендинг Ponify** | `fun.r4r1ty.ponify`, desktop `fun.r4r1ty.ponify.desktop`, MPRIS `org.mpris.MediaPlayer2.fun.r4r1ty.ponify`, XDG-пути/data `ponify`, `AppDirs`, build.gradle, `README.PONIFY.md`, `ponify-sync.*`, `--ponify-sync`, строки 9 локалей, иконки, NOTICE/THIRD-PARTY, P0-тесты | **ACCEPT** | `artifacts/linux-rebrand-20261230-040200/`, `artifacts/linux-ui-fix-20261230-044456/` |
| **UI 1:1 PixelPlayer (L4)** | Тема/токены/формы/типографика PixelPlayer (seed `#6C4FF5`, fallback-схемы, AMOLED, MaterialShapes, Roboto Flex), PonifyShell (rail/bar, Главная/Поиск/Медиатека/Now Playing/MiniPlayer/Настройки/Вид и язык), Ponify-экраны Любимые/Альбомы/Синхронизация, DesktopPonifyBridge → `spotik-core` | **реализовано, на повторном ревью** (ACCEPT WITH FIXES High/Medium → фиксы внесены; не ACCEPT до подтверждения) | `artifacts/linux-pixel-ui-20261230-042448/`, `artifacts/linux-ui-fix-20261230-044456/`, `app-linux/docs/PIXELPLAYER-UI-SPEC.md` |

## 4. Что делаем сейчас / в работе

- **Ребрендинг Ponify выполнен и ACCEPT:** приложение **Ponify**, `fun.r4r1ty.ponify`, desktop `fun.r4r1ty.ponify.desktop`, MPRIS `org.mpris.MediaPlayer2.fun.r4r1ty.ponify`, `/opt/ponify-linux/bin/Ponify` + `/usr/bin/ponify-linux`, XDG-пути `~/.local/share/ponify` (`ponify/ponify.sqlite`), `~/.config/ponify`, `~/.local/state/ponify`, `~/.cache/ponify`, `README.PONIFY.md`, `ponify-sync.*`, `--ponify-sync`, строки/иконки/`core_engine`; модуль `spotik-core` и классы `Spotik*` — внутренние имена. Тесты и RPM собраны, smoke на niri пройден.
- **UI 1:1 PixelPlayer (L4)** — реализован, **на повторном ревью** (не ACCEPT до подтверждения): тема/токены/формы/типографика PixelPlayer, PonifyShell, экраны «Любимые»/«Альбомы»/«Синхронизация», DesktopPonifyBridge к `spotik-core`; остаточные gate — HCT-палитра, Secret Service keyring, полный перенос подэкранов настроек, локализация Ponify-строк на 9 локалей, golden-тесты.
- **L2/L3/HiDPI** — ACCEPT; фиксы L3 внесены.
- **Коммиты** (по просьбе Алексея) — изменения P0+L2+L3+HiDPI+ребрендинг пока не закоммичены.

## 5. Что осталось / следующая цель

1. **Закрыть повторное ревью UI 1:1 PixelPlayer (L4)** и остаточные gate: HCT-палитра для не-`#6C4FF5` seed, Secret Service keyring в GUI, полный перенос подэкранов настроек (Звук/Источники/Загрузки/Дополнительно), локализация новых Ponify-строк во все 9 локалей, golden-тесты скриншотов.
2. **fetcher bridge (O16):** запуск `ponify-fetcher` с `--snapshot`/`--wanted`/`--server` без передачи токена в argv; `--run-fetcher` уже есть в CLI, нужен GUI/интеграция и согласование формата.
3. **Прод-полировка:** Opus conformance RFC 6716 / сверка с libopus + fallback (`libopus`/ffmpeg), поддержка WebM, `duration_ms` для Opus (crossfade/BPM), Seek O(n), формальный §13-чеклист Go до MVP.
4. **Упаковка/установка:** реальная установка RPM (`sudo dnf install`) и запуск из меню/desktop-файла, systemd user units на хосте + dry-run; **Deb** (нужен `fakeroot`, в спайке `packageDeb` падал), AppImage; **Flatpak** — опционально (O11, внешний fetcher в песочнице — отдельное решение).
5. **Тех. долг:** локаль-зависимый тест `EnginePlayerControllerCastTest` (из спайка), WM_CLASS/namespace `com.varuna.rustify.*`, subset шрифтов (Material Symbols Rounded 15,2 МБ, Roboto Flex 1,8 МБ), паритет токенов с Android, проверка HTTPS/TLS к `player.r4r1ty.fun` (после O9).

## 6. Как запускать / тестировать

```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk   # или ~/.jdks/temurin-21.0.13+2
export ANDROID_HOME="$HOME/Android/Sdk"; export ANDROID_SDK_ROOT="$ANDROID_HOME"
cd /home/alex/dev/spotik/app-linux

# сборка app-image и RPM/пакета (loginHelper отключён)
./gradlew -Prustify.desktop=true -Prustify.loginHelper=false :desktopApp:createDistributable
./gradlew -Prustify.desktop=true -Prustify.loginHelper=false :desktopApp:packageRpm
./gradlew -Prustify.desktop=true -Prustify.loginHelper=false :desktopApp:packageDistributionForCurrentOS  # rpm/deb (deb требует fakeroot)

# тесты
./gradlew -Prustify.desktop=true -Prustify.loginHelper=false :spotik-core:desktopTest --no-daemon
./gradlew -Prustify.desktop=true -Prustify.loginHelper=false :sharedUi:desktopTest :shared:desktopTest
PONIFY_TEST_URL=http://127.0.0.1:<port> PONIFY_TEST_TOKEN_FILE=/tmp/.../token \
  ./gradlew -Prustify.desktop=true :spotik-core:spotikLiveTest --no-daemon   # live-контракт (env-имена PONIFY_TEST_* после ребрендинга)
cargo test --locked --manifest-path core_engine/Cargo.toml --features desktop-audio,media-controls,secure-store

# запуск на niri
desktopApp/build/compose/binaries/main/app/Ponify/bin/Ponify > artifacts/linux-run.log 2>&1 &   # (app-image Ponify)
playerctl -l; grim artifacts/linux-screen.png

# живой E2E ядра/CLI (герметичный, PASS=36/FAIL=0): из корня main-репо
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

## 8. Открытые вопросы и блокеры

- **O16** — формат интеграции `spotik-core` ↔ `ponify-fetcher` (`--snapshot`/`--server`/`wanted.json`/SQLite): внешний фетчер по `--snapshot`/`--server`; bridge не реализован.
- **O19 resolved** — путь конфига фетчера: `~/.config/ponify/fetcher.json`, env-файл юнита `~/.config/ponify/env` (ссылка в Linux-доке — `docs/CLIENTS.md`).
- **O11** — Flatpak (опционален, внешний fetcher в песочнице — через host systemd/`flatpak-spawn`).
- **O9** — деплой `ponify-syncd` на `glebprod`: без него нет реального `player.r4r1ty.fun` для HTTPS-проверки.
- **O10** — AVD/API 37 (для Linux не блокер, общий для Android).
- **Deb** требует `fakeroot` (в спайке отсутствовал); установка RPM/systemd на хост и smoke из установленного пакета не выполнялись.
- **WM_CLASS/namespace** `com.varuna.rustify.*` — остаточный риск ребрендинга; **Secret Service** на машине разработки отсутствует (проверен только token-file 0600).
- **Кто решает:** L4/UI, fetcher bridge, Opus conformance, HCT/subset — Linux-исполнитель + ревьюер; O11/O9 — Алексей; O16 — Linux-исполнитель + доки; O19 закрыт.
