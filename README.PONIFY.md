# Ponify — плеер для Linux (форк Rustify)

<p align="center">
  <img alt="Ponify" src="https://img.shields.io/badge/Ponify-Linux%20client-1DB954?style=for-the-badge&labelColor=0b1a13">
  <img alt="License" src="https://img.shields.io/badge/license-GPL--3.0--only-1DB954?style=for-the-badge&labelColor=0b1a13">
  <img alt="Base" src="https://img.shields.io/badge/base-Rustify%20v6.1.2--beta-1DB954?style=for-the-badge&labelColor=0b1a13">
  <img alt="Stack" src="https://img.shields.io/badge/stack-Kotlin%2FCMP%20%2B%20Rust-1DB954?style=for-the-badge&labelColor=0b1a13">
</p>

Этот репозиторий — **Linux-клиент (плеер) Ponify**. Его задача — воспроизведение локальной музыки на Linux, сканирование и поддержание медиатеки в папке `~/Music/Ponify` и синхронизация её манифеста с сервером Ponify.
Кодовая база — форк [Rustify](https://github.com/PabloSoage/Rustify) (`v6.1.2-beta`, приложение `6.1.2b`, автор Pablo Soage и контрибьюторы).

- **Название приложения и идентификаторы:** **Ponify** · app-id / `.desktop` / MPRIS / ключ Secret Service **`fun.r4r1ty.ponify`** · RPM-пакет **`ponify-linux`** (`/usr/bin/ponify-linux`).
- **Ветка форка:** `spotik` · **Платформа:** Linux desktop (Fedora, Wayland / композитор **niri**, XWayland).
- **Лицензия:** **GPL-3.0-only** — [LICENSE](LICENSE), [NOTICE](NOTICE), [THIRD-PARTY-NOTICES](THIRD-PARTY-NOTICES) сохранены; апстрим — Rustify.

> **Связанные проекты (не этот репозиторий):**
> - **Сервер Ponify и инструменты — [r4r1ty-tech/ponify](https://github.com/r4r1ty-tech/ponify):** там живут сервер `ponify-syncd` (хранит только манифест и журнал операций, без аудио), внешний фетчер `ponify-fetcher` и контракт API ([docs/API.md](https://github.com/r4r1ty-tech/ponify/blob/main/docs/API.md)). Наш плеер и CLI синхронизируются с этим сервером по HTTPS.
> - **Android-клиент Ponify — [r4r1ty-tech/ponify-player](https://github.com/r4r1ty-tech/ponify-player):** мобильный плеер на базе PixelPlayer для телефона.

> **Внутренние legacy-имена в исходниках (не бренд):** модуль `spotik-core`, классы `Spotik*`, флаг режима `SpotikMode` и Kotlin namespace `com.varuna.rustify.*` оставлены без переименования для совместимости кода. Наружу приложение, окно, пакет и интерфейс называются **Ponify**.

## Статусы (принятые этапы)

- **ACCEPT:** **P0** (бренд, `fun.r4r1ty.ponify`, отключение апстрим-интеграций), **L2** (M3E-тема, Roboto Flex, Material Symbols, OKLCH-палитры), **L3** (prod-ядро синхронизации, SQLite, сканер, trash/restore, M3U, CLI `--ponify-sync`, systemd, live E2E `PASS=36/FAIL=0`), **HiDPI на niri**, **ребрендинг на Ponify** и **UI 1:1 PixelPlayer (L4)** — интерфейс с боковой навигацией и экранами «Любимые» / «Альбомы» / «Синхронизация Ponify».
- **Сквозные проверки:** E2E-тестеры клиентского контура **6/6 PASS**, серверный герметичный E2E `scripts/e2e.sh` из основного репозитория — `PASS=51 / FAIL=0`.

---

## Скриншоты

Реальные кадры окна **Ponify для Linux** с новым интерфейсом **1:1 как в PixelPlayer** (боковая навигация rail, экраны Ponify, темы M3 Expressive) — бренд Ponify уже на всех экранах.

| «Главная» и rail-навигация (тёмная тема) | «Главная» (светлая тема) |
|---|---|
| ![Ponify Linux — главная, тёмная тема](docs/screenshots/home-dark.png) | ![Ponify Linux — главная, светлая тема](docs/screenshots/home-light.png) |

| «Любимые песни» — треки на устройстве | «Альбомы» — прогресс и «Докачать альбом» |
|---|---|
| ![Ponify Linux — любимые песни](docs/screenshots/liked-dark.png) | ![Ponify Linux — альбомы](docs/screenshots/albums-dark.png) |

| «Синхронизация Ponify» — сервер и токен | «Сейчас играет» — экран воспроизведения |
|---|---|
| ![Ponify Linux — синхронизация Ponify](docs/screenshots/sync-dark.png) | ![Ponify Linux — сейчас играет](docs/screenshots/nowplaying.png) |

---

## Экраны и внешний вид (M3E как в PixelPlayer)

В интерфейсе форка теперь единый язык **Material 3 Expressive** и компоновка, повторяющая мобильный плеер PixelPlayer:

- **Боковая панель (rail, 232 dp):** «Главная» («Ваш микс», счётчики манифеста и быстрые переходы), «Поиск», «Медиатека» (треки, альбомы, исполнители, папки, плейлисты, избранное), «Любимые», «Альбомы», «Синхронизация» и «Настройки».
- **«Любимые песни»:** поиск, сортировка («Новые / Старые / Топ / Название»), счётчик «N треков · M на устройстве», бейджи «На устройстве» и воспроизведение/перемешивание.
- **«Альбомы»:** карточки альбомов с прогресс-баром «N из M на устройстве», статусом комплектности и кнопкой «Докачать альбом» (через `ponify-fetcher`).
- **«Синхронизация Ponify»:** поля сервера и Bearer-токена, проверка соединения, запуск синхронизации (`syncNow`), очередь недостающих (`wanted`), настройки M3U. Мост к локальному ядру — `DesktopPonifyBridge`.
- **«Сейчас играет» и мини-плеер:** экран воспроизведения в стиле PixelPlayer (ползунок прогресса, обложка, кнопки Shuffle/Repeat, «Любимые», «Очередь», «Текст»), нижний мини-плеер и плавающий мини-плеер поверх окон, MPRIS для интеграции с рабочим столом.
- **Темы и палитра:** «Вид и язык» переключает светлую, тёмную и **AMOLED** темы и цветовые пресеты акцента (`Стандарт`, `Океан`, `Мята`, `Лес`, `Янтарный`, `Закат`, `Роза`, `Лаванда`, `Графит`).

---

## Чем отличается от Rustify (апстрима)

| Область | Апстрим Rustify `v6.1.2-beta` | Форк **Ponify** |
|---|---|---|
| Назначение | «Вся музыка из всех сервисов в одной очереди»: Spotify, YouTube Music, Google Drive, Subsonic, радио, подкасты, FM | Локальная библиотека Ponify (`~/Music/Ponify`), синхронизированная с `ponify-syncd`, и воспроизведение локальных FLAC / Opus / MP3 |
| Идентичность и интеграция в ОС | Имя `Rustify`, `rustify://`, иконки Rustify, MPRIS Rustify | **Ponify**, app-id / desktop / MPRIS **`fun.r4r1ty.ponify`** (`org.mpris.MediaPlayer2.fun.r4r1ty.ponify`), RPM `ponify-linux`, иконка 512 px, ключевое кольцо `service=fun.r4r1ty.ponify` |
| Каталоги данных | `~/.local/share/rustify` и соседние | **Изолированные пути**: данные `~/.local/share/ponify` (или `$XDG_DATA_HOME/ponify`), кэш `~/.cache/ponify` (или `$XDG_CACHE_HOME/ponify`), конфиг `~/.config/ponify`, состояние/логи/блокировки `~/.local/state/ponify` (или `$XDG_STATE_HOME/ponify`). **Апстримный каталог не читается** — можно держать оба приложения одновременно |
| Разделы UI и настроек | Все сервисы, встроенные обновления, MCP для AI-агентов, голосовой поиск | Флаг **`spotikMode`** (`SpotikMode` / `SpotikUiPolicy`): скрыты Spotify, YouTube Music, Google Drive, AI-разделы, подкасты, радио, Wear OS, ServerLink, спонсоры; «Дополнительно» сведено к «Диагностике и журналам». CommandPalette и визуализатор сохранены |
| Фоновые сетевые службы | GitHub updater, ProblemReport, загрузка voice-моделей, loopback MCP на порту `39517`, схема `rustify://`, SpotifyHash | **Всё это отключено**: автообновления нет, проблем-репорты не уходят, голосовые модели не качаются, флаг `--mcp` отклоняется (`MCP is disabled`, порт не открывается), регистрация `rustify://` выключена |
| Тема и типографика | Темы апстрима | **Дизайн-система M3E (L2)** на общих с Android-токенах `design-tokens.json`, OKLCH-палитры из seed `#1DB954` / обложки / **matugen** / системного акцента, **светлая / тёмная / AMOLED** темы, шрифт **Roboto Flex** и иконки **Material Symbols Rounded** |
| Кодеки | Symphonia 0.5 (без декодера Opus — Ogg Opus не играл или играл с ошибками) | Добавлен путь **Ogg Opus → `opus-pure`** (pure Rust, Ogg demux + `OpusHead` pre-skip и end-trim) — библиотека Ponify и `.opus` от yt-dlp играют напрямую |
| Окно и HiDPI на Wayland/niri | Skiko/Compose через XWayland берёт `scaleX = 1.0` из AWT `defaultTransform` → мелкий интерфейс и маленькое окно 1100×760 на 2880×1800 | **`SpotikUiScaleResolver`** читает scale focused output из **niri IPC** (+ env `PONIFY_UI_SCALE` / `ui_scale` в конфиге) и выставляет Compose `Density`; на niri HiDPI окно само делает **`maximize-column`** и занимает всю плитку |
| Синхронизация | Google Drive / Spotify-аккаунт апстрима | **Продакшен-ядро `spotik-core`** с протоколом **v1/v2**, SQLite (WAL), HLC/LWW, outbox, сканером, trash/restore, M3U/wanted, headless CLI и **systemd-таймером** |
| Кириллица под systemd | Java NIO наследует локаль окружения; в ASCII-локали пути с кириллицей превращаются в `?` | Лаунчер `bin/Ponify` обёрнут скриптом `WrapSpotikLauncher`, который принудительно выставляет **`LC_ALL=C.UTF-8` / `LANG=C.UTF-8`** перед запуском JVM — кириллические папки и теги не ломаются ни в GUI, ни в таймере |

### 1. Дизайн-система M3E (L2)

- **Токены:** общий файл `design-tokens.json` (радиусы `4/8/12/16/20/28/32/48`, отступы `4/8/12/16/24`, шкала типографики, seed и цветовые роли) и его зеркало `SpotikDesignTokens` (`SpotikTheme.kt`) — совпадают с дизайн-токенами Android-клиента PixelPlayer (проверяется контрактными тестами темы).
- **Цвет:** перцептивные **OKLCH** тональные палитры строятся из:
  1. выбранного в настройках seed-цвета (по умолчанию изумрудный **`#1DB954`**);
  2. доминантного цвета текущей обложки («С обложки»);
  3. **`matugen`** — файла `~/.config/ponify/matugen.properties` (ключи `primary` / `accent`), чтобы плеер подстраивался под обои рабочего стола;
  4. системного акцента.
- **Режимы темы:** **светлая / тёмная / AMOLED («Чёрный фон»)** со всеми ролями Material 3 и проверкой контраста **WCAG AA**; поддерживается подсветка «В цвет обложки» и тактильная/световая подсветка в такт музыке. Выбор сохраняется в `rustify_settings` (`look_dark`, `look_black`, `look_accent`).
- **Шрифт и иконки:** в поставку вшиты **Roboto Flex** (OFL-1.1, с кириллицей) как основной UI-шрифт и **Material Symbols Rounded** (Apache-2.0). Лицензии шрифтов и иконок включены в `THIRD-PARTY-NOTICES` и `licenses/`.

### 2. Исправленный Opus (`core_engine/src/engine/decode.rs`)

Базовая библиотека декодирования Rust-движка Rustify — **Symphonia 0.5**, в которой нет кодека Opus. При этом библиотека Ponify и выгрузки `yt-dlp` — это прежде всего **Ogg Opus** (`.opus`).

В Ponify добавлен отдельный бэкенд `OpusBackend` на pure-Rust крейте **`opus-pure`** (лицензия BSD-3-Clause, отражена в `NOTICE`):
- формат определяется сниффингом сигнатур `OggS` + `OpusHead` **до** пробера Symphonia, поэтому пути FLAC/MP3/AAC/ALAC/Vorbis/WAV не затронуты;
- Ogg-страницы демультиплексируются с корректной обработкой `pre-skip` из `OpusHead` и конечного обрезания (`end-trim`) по granule position;
- если крейт отказывается открывать поток (ложное срабатывание сигнатур), источник перематывается обратно и управление возвращается Symphonia.

### 3. HiDPI и окно на niri (`SpotikUiScale.kt`)

Проблема на Wayland: приложение JVM/Skiko работает через XWayland, где `GraphicsConfiguration.defaultTransform` возвращает `scaleX = 1.0` и `xrandr` показывает `Xft.dpi=96`. Compose Desktop берёт `Density` из `defaultTransform`, поэтому на панели 2880×1800 с масштабом niri `1.75` плеер рисовал UI как на экране 1× и открывался маленькой плиткой `1100×760`.

Решение в форке:
- **`SpotikUiScaleResolver`** определяет масштаб по приоритету:
  `PONIFY_UI_SCALE` (env) → `ui_scale` в `~/.config/ponify/config.json` → `logical.scale` focused output из **niri IPC** (`niri msg --json outputs` и `workspaces`) → AWT `defaultTransform` (если `> 1.01`) → `GDK_SCALE` → `1.0`.
  Допустимый диапазон `0.5..4.0`; некорректные значения игнорируются с предупреждением в лог. `ui_scale: 0` (или отсутствие ключа) означает автоопределение.
- Масштаб пробрасывается через `LocalSpotikUiScale` в `Density(scale, fontScale)` темы для **главного окна и плавающего плеера (`FloatingPlayer`)** (логический размер мини-плеера 400×112 dp пересчитывается относительно AWT, чтобы он не масштабировался дважды). Размеры окна в настройках (`WindowMemory`) по-прежнему хранятся в логических dp (`ratio = scale / awtScale`).
- **Автомаксимизация плитки niri:** при старте на niri с `scale > 1.05` окно сначала получает размер под logical output, а затем `maximizeNiriWindowIfNeeded` дожидается появления окна, даёт layout устояться, фокусирует его по id и вызывает `niri msg action maximize-column` с проверкой `tile_size` и повтором (на 1×, X11 и Xvfb это no-op).
- **Проверено на живом niri** (`eDP-1`, `2880×1800`, `scale=1.75`): в логе `[PonifyUi] ui_scale=1.7500 source=niri`, итоговый размер окна — **`2867×1715` физических пикселей** (заполняет всю колонку niri с учётом боковых отступов и верхней панели), шрифты и иконки читаемы, список не перекрыт нижним мини-плеером.

### 4. Продакшен-ядро синхронизации `spotik-core` (L3)

В отличие от раннего in-memory спайка, рабочее ядро хранит состояние на диске и рассчитано на независимые и фоновые запуски:

- **База SQLite:** `~/.local/share/ponify/ponify/ponify.sqlite` (WAL, `busy_timeout=5000`, `schema_version = 4` с идемпотентными additive-миграциями: v2→v3 добавляет `tracks.lyrics TEXT`, v3→v4 — `tracks.synced_lyrics TEXT`). Таблицы: `tracks`, `field_clocks`, `local_tracks`, `outbox_ops`, `sync_state`, `wanted`, `trash_index`. Блокировка от параллельных запусков — `~/.local/state/ponify/sync.lock` (`flock`).
- **Первый синк строго по правилам:**
  1. до первого `snapshot?include_deleted=1` свежий клиент **не сканирует локальную папку на предмет `add`** (чтобы не затереть серверные данные устаревшей локальной копией и не воскресить tombstone'ы);
  2. затем выполняется `GET /v1/ops?since=0&limit=500` до `seq` снимка для точного восстановления **per-field клоков** (лимит 200 страниц / 50k операций; при сбое или превышении — fallback на `updated_at`/`updated_by` с предупреждением);
  3. треки, часы и `seq`-курсор записываются в **одной транзакции**.
- **Инкремент и outbox:** страницы `GET /v1/ops?since=<cursor>&limit=500` применяются и сохраняют курсор в одной транзакции. Пачки исходящих операций — **≤500 опов / ≤1 MiB**; `413` / `too_many_ops` разбивают пачку, единичный `400 invalid_op` отправляется в карантин (`state=failed`) и не блокирует остальные операции, `401/403` никогда не ретраятся, `429` ждёт `Retry-After` (секунды и HTTP-date; проверяется раньше 401/403), сетевые ошибки и `5xx` повторяются с ограниченным экспоненциальным backoff + jitter. Повторный офлайн-скан того же файла **обновляет существующий pending `op_id`** (новый HLC и payload вместо дублей) и отменяет устаревший pending `update`, если файл вернулся к серверным метаданным.
- **Протокол v1/v2:** если в `/healthz` нет поля `protocol`, считается v1; поле **`album_completion`** отправляется только при `protocol >= 2`. Неизвестные поля ответа игнорируются (`ignoreUnknownKeys`), при кодировании `null` не сериализуются (`explicitNulls=false`), но явный `null` внутри update-набора сохраняется для очистки поля. `track_id` и `op_id` от сервера валидируются (невалидные — `422 invalid_response`).
- **URL и транспортная безопасность (`Api.kt`):** URL сервера проверяется через Ktor `Url` — запрещён любой `@` и `user:password` в authority, разрешены только схемы `http`/`https`; незашифрованный `http` принимается **только для точного loopback** (`localhost`, `127.0.0.1`, `[::1]`), для остальных нужен явный флаг `--allow-insecure-http`. В текстах ошибок исходный URL/userinfo не выводится.

#### Метаданные, обложка, лейбл, текст и синхронизированный LRC

- Протокол и `spotik-core` поддерживают поля `artwork_url` (nullable, ≤2048 байт), `lyrics` и `synced_lyrics` (nullable, ≤65536 байт) в модели `Track` и редьюсере (add/update/`null`-очистка; все три входят в `MODEL_FIELDS`). SQLite schema v4: additive-миграция добавляет `tracks.synced_lyrics TEXT`, чтение/запись идут и через payload, и через колонку.
- `AudioMetadataParser` читает `SYNCEDLYRICS`/`SYNCED_LYRICS` (Vorbis) и `TXXX:SYNCEDLYRICS` (ID3); если `LYRICS`/`USLT` содержит LRC-таймкоды (`[mm:ss`), текст дополнительно сохраняется в `syncedLyrics` (plain `lyrics` при этом остаётся как есть). Сканер пишет `synced_lyrics` в outbox add/update (с теми же лимитом 65536 байт и фильтром control-символов).
- `ponify-fetcher` после проверки файла и до импорта записывает теги манифеста (`title`, `artist`, `album`, `album_artist`, `track`, `disc`, `date`, `label`, `ISRC`, `lyrics`, `SYNCEDLYRICS`) и встраивает обложку по `artwork_url`: FLAC/MP3 — поток `attached_pic`, Opus/Ogg — `METADATA_BLOCK_PICTURE` в Vorbis-комментарии; для MP3 ISRC пишется в `TSRC` (и `TXXX:ISRC`), лейбл — в `TPUB`. Если plain `lyrics` нет, LRC дополнительно кладётся и в `lyrics` для старых читателей.
- Кнопка «Текст» на экране «Сейчас играет»: `LocalFileLyrics` читает `.lrc` рядом или встроенный текст; `DesktopPonifyBridge.lyricsForTrack(trackId, localPath)` отдаёт `PonifyLyrics(plain, synced)` из SQLite по `track_id` (работает и для манифестного трека без файла) или по пути внутри `libraryRoot`. UI показывает синхронизированные строки LRC (`SpotikLyricsLrc.kt`: `[mm:ss.xx]`, `[mm:ss.xxx]`, несколько меток в строке, `[offset:ms]`, пустые строки пропускаются): текущая строка по `positionMs` выделяется крупно/primary, остальные приглушены, `LazyColumn` автоматически скроллится к текущей строке; при отсутствии synced-текста — обычный plain-текст.

#### Докачка по трекам, прогресс и новый профиль

- **Онбординг нового устройства:** на чистом профиле (`~/.config/ponify` и `~/.local/share/ponify` отсутствуют) экран «Синхронизация» просит только сервер, device_id и токен (плюс тумблер «Автодокачка недостающих», по умолчанию выключен). После «Сохранить и подключиться» сохраняются `config.json`/токен 0600 и **автоматически запускается первый синк** (`snapshot?include_deleted=1` + replay ops), наполняя SQLite треками, `source`/`alt_sources` и `wanted` — метаданные вручную вводить не нужно. `ponify-fetcher` затем скачивает по рецептам манифеста.
- **Точечная докачка:** `downloadTrack(trackId)` → `SpotikRuntime` с `only=trackId` и `--only <track_id>` для фетчера; `downloadAlbum(albumKey)` → `only` = список track_id альбома через запятую (fetcher понимает список в `--only`); «Докачать недостающие (N)» — все `wanted` как раньше (без `--only`). Иконка загрузки в «Любимых», деталях альбома и поиске вызывает `downloadTrack`, кнопка альбома — `downloadAlbum`.
- **Фон и прогресс:** запуск не блокирует UI-корутину (фоновая корутина в bridge под мьютексом, повторный клик не запускает второй процесс; `cancelDownload()` останавливает fetcher). `PonifyDownloadProgress` (`running/total/processed/done/failed/needsManual/current*/lastError*/startedAt/finishedAt/progress`) обновляется по JSON-строкам fetcher’а (`старт загрузки`, `трек импортирован`, `ошибка попытки…`, `трек требует ручного разбора`, `проход завершён`, `fetcher_exit`). Баннер в PonifyShell показывает «Скачивается: Artist — Title», `LinearProgressIndicator`, «N из M», счётчики готово/ошибок/вручную, кнопку «Отменить»; после завершения — сводку «Скачано: N, ошибок: M, вручную: K» и человекочитаемую причину ошибки (YouTube cookies/прокси, qBittorrent не настроен, slskd не настроен, ручной разбор; сырые URL query/токены редактируются). `auto_download` (prefs `ponify_auto_download`, default `false`) при включении запускает синк с докачкой на старте/после синка.

#### Сканер, корзина (trash), restore, M3U и wanted

- **Сканер** (по умолчанию `~/Music/Ponify`, переопределяется `--library` / `library_root`):
  - читает теги **FLAC / Ogg Opus / MP3** нативно (без вызова `ffprobe` и без GUI), включая ISRC из Vorbis-комментариев и ID3-фреймов (`TSRC`, а также `TXXX`/`TXX` с описанием `ISRC` в любом регистре, кодировки UTF-8 / UTF-16 / Latin-1), **`lyrics`** (Vorbis `LYRICS`/`UNSYNCEDLYRICS`, ID3 `USLT` и `TXXX` с описанием `USLT`/`LYRICS`/`UNSYNCEDLYRICS`) и **`label`** (Vorbis `LABEL`/`ORGANIZATION`/`PUBLISHER`, ID3 `TPUB`); многострочный текст сохраняется без сворачивания в одну строку;
  - пропускает скрытые пути и служебную папку `.ponify/`;
  - **SHA-256** считается потоково буфером 128 KiB и кэшируется по `(path, size, mtime)` — повторный скан не перечитывает неизменившиеся многогигабайтные FLAC;
  - для файлов без ISRC выдаёт детерминированный **`trk_<26 символов Crockford ULID>`**, а перед этим пробует безопасный **manifest-fallback**: единственное совпадение по нормализованным `title + artists (+ album)`, `size` (если известен в манифесте) и длительности (±3 с, только когда длительность известна у обеих сторон);
  - дубликаты ISRC дедуплицируются в пользу **lossless / большего файла**; файлы с пустым title пропускаются;
  - локальный `add` пишет `"source": {"type":"local"}`, а также `lyrics` (до 65536 байт, с фильтрацией запрещённых управляющих символов) и `label`, если они есть в файле; переименования и правки тегов порождают `update` (`path`, `format`, `size_bytes`, `sha256`, `duration_ms`, а также изменившиеся `lyrics`/`label`);
  - **защита от случайного удаления:** исчезнувший файл получает grace-период **24 часа / 2 скана**, прежде чем уйдёт `delete`. Известные tombstone'ы **никогда не воскрешаются автоматически** — найденный локально файл с таким `track_id` просто перемещается в корзину.
- **Корзина и восстановление:**
  - путь `~/.local/share/ponify/ponify/trash/<track_id>/<basename>` — **вне музыкальной библиотеки** (чтобы сканер не видел «удалённые» файлы);
  - хранение **30 дней** (`trash_index`), затем очистка вместе с orphan-файлами;
  - `restore` (`--restore TRACK_ID|ISRC` или операция `restore` с сервера) атомарно возвращает файл в библиотеку; если возвращать нечего — трек остаётся в `wanted`;
  - пути валидируются против **path traversal** (`..`, выход за пределы `trashDir` отклоняются). Ошибки записи/перемещения не теряют строки БД — фиксируется маскированный `last_error`.
- **Wanted-очередь и `ponify-fetcher`:**
  - отсутствующие активные треки попадают в таблицу `wanted` (`pending` для поддерживаемых рецептов `http`/`youtube`/`torrent`/`soundcloud`; `needs_manual` для `soulseek`/`manual`/пустого рецепта);
  - параллельно пишется `~/.local/share/ponify/ponify/playlists/wanted.json` и снимок для внешнего **`ponify-fetcher`**.
- **M3U8-плейлисты:**
  - `liked_newest.m3u8`, `liked_oldest.m3u8`, `top_2026.m3u8` (`top_2026` включает только `top_rank` в диапазоне **1..99**);
  - пишутся атомарно (`tmp + fsync + rename`, UTF-8, переводы строк `LF`) в **`<library>/.ponify/playlists/`** с абсолютными путями `<library>/<rel>` и только существующими активными файлами;
  - если содержимое не изменилось побайтово — файл **не перезаписывается**, его `mtime` сохраняется (важно для плееров и синхронизаторов папок).

---

## Сборка

### Требования (Fedora и совместимые)

- **JDK 21** (Gradle собирает desktop-таргет Compose Multiplatform и вызывает `jpackage`).
- **Android SDK platform 37.1** (проект мультиплатформенный, `:shared` собирает и Android-таргет при конфигурации).
- **Rust** (проверено на `1.96`) и cargo — для нативного движка `core_engine` (`libcore_engine.so`).
- Утилиты пакетирования RPM (`rpmbuild`, `rpm-build`) для RPM; `appimagetool` — только если нужен `.AppImage`.
- Вход через Spotify/Google (`loginHelper` / WebKitGTK) в Ponify **не используется** и явно выключен (`-Prustify.loginHelper=false`).

### Дистрибутив app-image и RPM (основной, проверенный путь)

```bash
git clone https://github.com/r4r1ty-tech/ponify-linux.git
cd ponify-linux
git checkout spotik

./gradlew -Prustify.desktop=true -Prustify.loginHelper=false \
  :desktopApp:createDistributable :desktopApp:packageRpm
```

Что получается на выходе:
- распакованный app-image: **`desktopApp/build/compose/binaries/main/app/Ponify/`** с лаунчером `bin/Ponify` (уже обёрнутым для UTF-8 локали) и бинарным `bin/Ponify.bin`;
- RPM-пакет: **`desktopApp/build/compose/binaries/main/rpm/ponify-linux-6.1.2-1.x86_64.rpm`** (около 119–125 МБ, включает собственный Java runtime — системная Java для запуска не нужна).

Задача `packageRpm` финализируется форк-задачей **`spotikRpm`**, которая собирает настоящий RPM через `rpmbuild`. Установка:

```bash
sudo dnf install ./desktopApp/build/compose/binaries/main/rpm/ponify-linux-*.rpm
```

RPM раскладывает:
- `/opt/ponify-linux/` — всё приложение и нативное ядро;
- `/usr/bin/ponify-linux` → симлинк на `/opt/ponify-linux/bin/Ponify`;
- `/usr/share/applications/fun.r4r1ty.ponify.desktop` (`Name=Ponify`, без `%u` и без `x-scheme-handler/rustify`);
- `/usr/share/icons/hicolor/512x512/apps/fun.r4r1ty.ponify.png`;
- **`/usr/lib/systemd/user/ponify-sync.service` и `ponify-sync.timer`** (юзер-юниты уже установлены пакетом!);
- документацию и пример конфига: `/usr/share/doc/ponify-linux/README.PONIFY.md`, `/usr/share/doc/ponify-linux/config.example.json`;
- лицензии в `/usr/share/licenses/ponify-linux/` (`LICENSE`, `NOTICE`, `THIRD-PARTY-NOTICES`).

RPM проверено запускает headless CLI (`--dry-run`, `rc=0`) даже в окружении **`env -i` и `PATH=/nonexistent`** без системной Java.

### AppImage (ручная сборка)

В репозитории лежит апстримный скрипт `tools/desktop/make-appimage.sh`, который **пока не адаптирован под форк**: он ищет папку `.../main/app/Rustify` (а форк собирает `.../main/app/Ponify`) и пишет `rustify.desktop` с обработчиком `rustify://`. Поэтому `.AppImage` для Ponify собирайте напрямую через `appimagetool` из готового app-image плеера (скрипт `wrapSpotikLauncher` уже сделал `usr/bin/Ponify` UTF-8-обёрткой):

```bash
APP_DIR="$PWD/desktopApp/build/compose/binaries/main/app/Ponify"
OUT="$PWD/desktopApp/build/appimage"
ARCH="$(uname -m)"

rm -rf "$OUT/Ponify.AppDir"
mkdir -p "$OUT/Ponify.AppDir/usr"
cp -a "$APP_DIR"/. "$OUT/Ponify.AppDir/usr/"

cat > "$OUT/Ponify.AppDir/AppRun" <<'EOF'
#!/bin/sh
HERE="$(dirname "$(readlink -f "$0")")"
exec "$HERE/usr/bin/Ponify" "$@"
EOF
chmod +x "$OUT/Ponify.AppDir/AppRun"

cat > "$OUT/Ponify.AppDir/fun.r4r1ty.ponify.desktop" <<'EOF'
[Desktop Entry]
Type=Application
Name=Ponify
Comment=Local FLAC/Opus music player with Ponify sync
Exec=Ponify
Icon=fun.r4r1ty.ponify
Categories=AudioVideo;Audio;Player;
Terminal=false
EOF

cp desktopApp/icons/ponify.png "$OUT/Ponify.AppDir/fun.r4r1ty.ponify.png"

# Скачайте appimagetool с https://github.com/AppImage/appimagetool/releases и положите в PATH:
APPIMAGE_EXTRACT_AND_RUN=1 appimagetool "$OUT/Ponify.AppDir" "$OUT/ponify-linux-$ARCH.AppImage"
```

Адаптация штатного `make-appimage.sh` под бренд Ponify запланирована (см. «Ограничения»).

---

## Запуск, токены и конфигурация

### GUI-плеер

- После установки RPM: команда **`ponify-linux`** или ярлык **Ponify** в меню приложений (один экземпляр на профиль данных — повторный запуск передаёт фокус уже открытому окну).
- Из распакованного дистрибутива без установки: `desktopApp/build/compose/binaries/main/app/Ponify/bin/Ponify`.
- Каталог музыки по умолчанию — **`~/Music/Ponify`** (в настройках «Источники музыки — Локальная музыка и папки» и в `config.json` можно указать свой путь).
- Токен GUI сейчас сохраняется в файл `~/.config/ponify/token` с правами `0600` (мост `DesktopPonifyBridge` проверяет права после записи и честно пишет об этом в интерфейсе). Интеграция с **Secret Service / KWallet / gnome-keyring** (`service=fun.r4r1ty.ponify`, `username=<device_id>`) — оставшийся gate: на машине разработки Secret Service отсутствует, поэтому keyring-путь ещё не подключён.

### Конфигурация `~/.config/ponify/config.json`

Пример лежит в [`packaging/config.example.json`](packaging/config.example.json):

```json
{
  "server_url": "https://player.r4r1ty.fun",
  "device_id": "linux-laptop",
  "library_root": "~/Music/Ponify",
  "token_file": "~/.config/ponify/token",
  "auto_download": false,
  "fetcher_path": "~/.local/bin/ponify-fetcher",
  "state": "~/.local/state/ponify",
  "ui_scale": 0
}
```

| Поле | Назначение |
|---|---|
| `server_url` | Базовый URL `ponify-syncd`. `https://` везде; `http://` — только `localhost`/`127.0.0.1`/`[::1]` (либо явный `--allow-insecure-http` в CLI) |
| `device_id` | Идентификатор устройства, выданный при создании токена (`ponify-syncd token add linux-laptop ...`). Должен совпадать с владельцем токена, иначе сервер вернёт `403 device_mismatch` |
| `library_root` | Корень локальной музыкальной библиотеки (по умолчанию `~/Music/Ponify`) |
| `token_file` | Файл Bearer-токена для CLI (по умолчанию `~/.config/ponify/token`, **обязательно `chmod 0600`**) |
| `auto_download` | Запускать ли внешний `ponify-fetcher` для недостающих треков после синка |
| `fetcher_path` | Путь к бинарнику `ponify-fetcher` (собирается в [основном репо](https://github.com/r4r1ty-tech/ponify/tree/main/fetcher)) |
| `state` | Необязательный каталог состояния (lock, лог, `fetcher-state.json`) |
| `ui_scale` | Масштаб интерфейса окна: `0` / отсутствует = авто (niri IPC → AWT), `PONIFY_UI_SCALE` в env имеет наивысший приоритет |

**Секреты в конфиге и в SQLite не хранятся.**

---

## Headless-синхронизация CLI и systemd

Команда `--ponify-sync` запускает `spotik-core` **без открытия окна и без загрузки аудиодвижка** — это полноценный консольный клиент синхронизации.

### Запуск вручную

После установки RPM используйте `/usr/bin/ponify-linux` (в дистрибутиве — `/opt/ponify-linux/bin/Ponify` или `.../app/Ponify/bin/Ponify`):

```bash
# Подготовка токена (один раз):
mkdir -p ~/.config/ponify
cp /usr/share/doc/ponify-linux/config.example.json ~/.config/ponify/config.json
$EDITOR ~/.config/ponify/config.json     # впишите server_url и device_id
printf '%s' 'ВАШ_BEARER_ТОКЕН' > ~/.config/ponify/token
chmod 0600 ~/.config/ponify/token

# Прогон синхронизации (один проход):
/usr/bin/ponify-linux --ponify-sync --config ~/.config/ponify/config.json --once

# С докачкой недостающих через ponify-fetcher:
/usr/bin/ponify-linux --ponify-sync --config ~/.config/ponify/config.json --run-fetcher
```

Полный синтаксис флагов:

```bash
/usr/bin/ponify-linux --ponify-sync --config ~/.config/ponify/config.json \
  [--server URL] [--device-id ID] [--library PATH] [--token-file PATH] \
  [--once | --watch] [--dry-run] [--only TRACK_ID|ISRC] \
  [--fetcher PATH] [--run-fetcher] [--restore TRACK_ID|ISRC] [--delete TRACK_ID|ISRC] \
  [--allow-insecure-http]
```

- `--once` (по умолчанию) — один полный цикл (push outbox → pull изменений → скан/реконсиляция → опционально fetcher) и выход.
- `--watch` — постоянный режим с повторными циклами по расписанию.
- `--dry-run` — посчитать план сканирования и изменений **без** изменения файлов и без push в outbox.
- `--only TRACK_ID|ISRC` — ограничить операцию или докачку одним треком.
- `--restore` / `--delete` — точечное восстановление из корзины (`trash`) или безопасное удаление с перемещением в `trash` и `delete`-операцией в outbox.
- Старые spike-флаги `--base-url` / `--ops-file` / `--state-out` (in-memory путь без SQLite) принимаются **только** вместе с явным `--legacy-in-memory` и нужны исключительно контрактным тестам; без этого флага вы получите ошибку аргументов (код `2`).

**Коды выхода:**
- `0` — успех;
- `1` — ошибка синхронизации (401/403 авторизация, HTTP-ошибка, занят lock другого процесса);
- `2` — ошибка конфига, токена или аргументов командной строки (в том числе права файла токена не `0600` или файл пуст);
- `3` — устройство офлайн (outbox **сохранён** локально и уйдёт при следующем успешном запуске).

Логи пишутся с тегом `[Ponify]` и маскированием секретов (`SpotikLog.redact` — bearer-токены, ключи и секретные параметры заменяются на `<скрыто>`; то же маскирование применяется к `sync_state.last_error` в SQLite) в `~/.local/state/ponify/app.log` (ротация при достижении 5 MiB). В `sync.lock` используется `FileChannel.tryLock`, поэтому одновременный запуск ручного CLI и systemd-сервиса не приведёт к гонке по базе — второй процесс корректно получит `lock busy`.

### Как запускается внешний `ponify-fetcher` и где безопасность токена

При `--run-fetcher` (или `"auto_download": true`) ядро сохраняет временный JSON-снимок недостающих треков и вызывает:

```bash
ponify-fetcher sync --snapshot <tmp> --library <lib> [--only <key>] --state <stateDir>/fetcher-state.json
```

**Bearer-токен Ponify в argv fetcher'а и в его конфиг не передаётся** — fetcher читает уже выгруженный манифест недостающего и ходит только в источники аудио (HTTP, yt-dlp, qBittorrent и т.д.). Его stdout/stderr выводится в лог только после `redact`-маскирования.

Сам **`ponify-fetcher`** — отдельный статический Go-бинарник из [основного репозитория `r4r1ty-tech/ponify`](https://github.com/r4r1ty-tech/ponify/tree/main/fetcher), не из этого репозитория. Сборка там:

```bash
cd fetcher && CGO_ENABLED=0 go build -o ~/.local/bin/ponify-fetcher ./cmd/ponify-fetcher
```

В нём уже работают рецепты `torrent` (qBittorrent Web API), `youtube` / `soundcloud` (yt-dlp), `http` (Range), политика `soulseek` / manual, проверка аудио (`ffprobe`, `flac -t`, полное декодирование, длительность ±3 с, `sha256`) и state-очередь. Зависимости внешних исполнителей (`yt-dlp`, клиент qBittorrent и т.п.) настраиваются в конфиге самого fetcher'а — см. `fetcher/README.md` в репо `ponify`.

### systemd user service и timer

Юниты лежат в репозитории (`packaging/systemd/`) **и уже устанавливаются RPM-пакетом** в `/usr/lib/systemd/user/`. `ponify-sync.timer` запускает oneshot-сервис по расписанию `OnCalendar=*:0/5` (каждые 5 минут) с `Persistent=true` (пропущенный во время выключения ноутбука запуск выполнится сразу после включения).

- Если пакет установлен через RPM — достаточно создать `config.json` и `token` (права `0600`) и включить таймер:

  ```bash
  systemctl --user daemon-reload
  systemctl --user enable --now ponify-sync.timer
  systemctl --user list-timers ponify-sync.timer
  journalctl --user -u ponify-sync.service -n 50
  ```

- Если используется распакованный дистрибутив без RPM — скопируйте юниты вручную и поправьте путь к бинарнику в `ExecStart` при необходимости:

  ```bash
  install -d ~/.config/systemd/user ~/.config/ponify
  install -m 0644 packaging/systemd/ponify-sync.service packaging/systemd/ponify-sync.timer ~/.config/systemd/user/
  # для не-RPM пути отредактируйте ExecStart в ~/.config/systemd/user/ponify-sync.service
  systemctl --user daemon-reload
  systemctl --user enable --now ponify-sync.timer
  ```

Юнит работает с `Environment=LANG=C.UTF-8` и `NoNewPrivileges=yes`, а `README.PONIFY.md` указан в `Documentation=` пакетного юнита.

---

## Проверки и текущий статус

Ветка `spotik` (Fedora, niri, сервер `ponify-syncd 0.2.0` из репо `ponify`). Этапы **P0, L2, L3, HiDPI, ребрендинг Ponify и UI 1:1 PixelPlayer (L4)** прошли ревью со статусом **ACCEPT**; сводные статусы принятых этапов ведутся в [PLAN.md основного репозитория](https://github.com/r4r1ty-tech/ponify/blob/main/PLAN.md).

| Проверка | Результат |
|---|---|
| `:spotik-core:desktopTest` (векторы v1 8 кейсов и v2 11 кейсов, SQLite/миграции, сканер, trash, M3U/wanted, ошибки API mock, outbox, CLI, `ui_scale`/L3-кейсы) | **51 тест: 48 PASS, 3 SKIPPED (live), 0 FAIL** |
| `:shared:desktopTest` | **243 PASS, 0 FAIL** |
| `:sharedUi:desktopTest` (включая P0-контракт `Ponify` и проверку строк) | **271 PASS, 0 FAIL** |
| `spotik-core:spotikLiveTest` против живого локального `ponify-syncd 0.2.0` (контракт, `429 Retry-After`, headless CLI) | **3 / 3 PASS** |
| Rust `core_engine` (`cargo test --lib --features desktop-audio,media-controls,secure-store,window-style`) | **639 passed, 0 failed, 11 ignored** |
| Живой E2E `scripts/linux-e2e.sh` (из репо `ponify`) | **PASS = 36, FAIL = 0** (~29 с); security scan `ok=true`, findings `[]` |
| RPM (`createDistributable` + `packageRpm`) | **BUILD SUCCESSFUL**, `ponify-linux-6.1.2-1.x86_64.rpm`: `fun.r4r1ty.ponify.desktop`, иконка `fun.r4r1ty.ponify.png`, `/opt/ponify-linux/bin/Ponify`, `ponify-sync.service/.timer`, `README.PONIFY.md` |
| Живой запуск app-image на niri | окно **Ponify**, MPRIS-шина `org.mpris.MediaPlayer2.fun.r4r1ty.ponify`, порт `39517` не слушается, лог `[PonifyUi] ui_scale=... source=niri` |

Что покрывает живой E2E `PASS=36`: поднятие настоящего `ponify-syncd`, импорт каталога, синк двух независимых устройств (A и B) и свежего третьего клиента, tombstone / `trash` / `restore` и защита от повторного появления удалённого файла сканером, офлайн-режим (код `3`, outbox не теряется, последующая доставка при выходе в сеть), докачку недостающих треков через мост с фетчером, отказ при плохом токене (`401`) и обработку `429 Retry-After`.

### Оставшиеся ограничения (после приёмки)

1. **AppImage-скрипт апстрима** (`tools/desktop/make-appimage.sh`) ещё ссылается на папку/бинарь `Rustify` и `rustify.desktop` — для форка используйте RPM или ручную сборку AppImage через `appimagetool` из блока выше. Адаптация скрипта под `Ponify` запланирована.
2. **Токен сейчас только в файле `0600`** (`--token-file` / `token_file`): и headless JVM CLI, и GUI-мост `DesktopPonifyBridge` читают токен из `~/.config/ponify/token`; GUI проверяет права `0600` после записи. Secret Service keyring (`service=fun.r4r1ty.ponify`) пока не подключён — это оставшийся gate (на машине разработки нет Secret Service). При правах `0644` или пустом файле CLI отказывается работать с кодом `2`.
3. **Opus-ограничения:**
   - путь `opus-pure` рассчитан на **Ogg Opus** (`.opus`/`.ogg` с `OpusHead`); Opus внутри контейнера Matroska/WebM отдельно не демультиплексируется этим бэкендом;
   - seek в Ogg Opus выполняется перемоткой в начало и декодированием/пропуском кадров до целевой позиции (пакеты по 20 мс, поэтому для обычных треков быстро, но сложность линейна по времени и позиции seek'а; полноценный byte-level seek index и часть edge-case'ов длительности/crossfade дорабатываются).
4. **`ui_scale` фиксируется при старте окна** по scale focused output niri. Если перетащить окно на внешний монитор с другим масштабом (например, с `1.75` на `1.0`), задайте `ui_scale` или `PONIFY_UI_SCALE` под этот монитор и перезапустите приложение.
5. **Внутренние имена `com.varuna.rustify.*`, `spotik-core`, `Spotik*`** сохранены (Kotlin namespace и классы `SpotikMode`, `SpotikUiPolicy`, `SpotikTheme`, `SpotikUiScaleResolver`, `SpotikPaths`, `SpotikLog` не переименовывались — осознанное решение, чтобы не трогать тысячи импортов); это внутренняя реализация, а продукт называется **Ponify**. На видимое имя окна, desktop-файл, пакет, MPRIS и пути данных это не влияет.
6. **Докачка из GUI:** экран «Синхронизация Ponify» работает с `DesktopPonifyBridge` (онбординг нового устройства с авто-первым синком, проверка соединения, `syncNow`, очередь `wanted`, настройки M3U); докачка запускает внешний `ponify-fetcher` по `--only` (трек/список альбома/все wanted), показывает баннер прогресса/сводку/человекочитаемые ошибки и умеет отменять процесс. Остаётся внешняя зависимость: бинарь `ponify-fetcher` должен быть доступен по `fetcher_path`/PATH.
7. **Flatpak** пока не собран (открытый вопрос упаковки O11; на данный момент поддерживаются RPM и распакованный дистрибутив).

---

## Лицензия и атрибуция

- Базовый код — **[Rustify](https://github.com/PabloSoage/Rustify)** от Pablo Soage и контрибьюторов, лицензия **GPL-3.0-only**.
- Файлы `LICENSE`, `NOTICE` и `THIRD-PARTY-NOTICES` сохранены и включаются в RPM (`/usr/share/licenses/ponify-linux/`). Изменения форка лицензируются под той же **GPL-3.0-only**.
- Встроенные шрифты и иконки: **Roboto Flex** — SIL Open Font License 1.1, **Material Symbols** — Apache License 2.0; аудиобэкенд **`opus-pure`** — BSD-3-Clause (отмечено в `NOTICE` и `licenses/`).
- Сервер `ponify-syncd` и внешний `ponify-fetcher` живут в [r4r1ty-tech/ponify](https://github.com/r4r1ty-tech/ponify) под лицензией MIT.
- Ниже в [`README.md`](README.md) сохранён оригинальный README апстрима Rustify (со ссылкой на этот файл в начале).
