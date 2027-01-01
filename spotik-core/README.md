# spotik-core (Ponify Linux production sync core)

> Internal module/class names (`spotik-core`, `Spotik*`) are kept for source compatibility;
> the product is **Ponify** (`0.0.0-dev10`, `versionCode=10`, commit `21a3577e`).

Kotlin/JVM core of Ponify sync: protocol v1/v2 models, HLC, deterministic per-field reducer,
Ktor API client, persistent SQLite store, scanner, trash/restore, wanted/M3U, headless CLI.

## Storage and sync semantics

- SQLite: `$XDG_DATA_HOME/ponify/ponify/ponify.sqlite` (`AppDirs.data/ponify/ponify.sqlite`),
  WAL, `busy_timeout=5000`, schema version `4` (`SpotikStore.CURRENT_SCHEMA_VERSION = 4`) with
  idempotent additive migrations (2→3: `artwork_url`/`lyrics`, 3→4: `synced_lyrics` +
  `listening_events`).
  Tables: `local_tracks`, `outbox_ops`, `sync_state`, `tracks`, `field_clocks`, `wanted`,
  `trash_index`, `listening_events`.
- File lock: `$XDG_STATE_HOME/ponify/sync.lock` (`FileChannel.tryLock`/`flock`).
- First sync: strictly `GET /v1/snapshot?include_deleted=1` before any local scan/add, then exact
  per-field clocks are rebuilt via `GET /v1/ops?since=0&limit=500` up to the snapshot seq and
  verified against the snapshot (limit 200 pages / 50k ops). On replay failure/mismatch/limit the
  clocks are seeded from `updated_at`/`updated_by` with a warning. Tracks+clocks+cursor are written
  in one transaction.
- Incremental pull: `GET /v1/ops?since=cursor&limit=500`; each page is applied and cursor saved in
  one transaction. Outbox batches are ≤500 ops / ≤1 MiB; 413/`too_many_ops` splits batches,
  individual `400 invalid_op` is quarantined (`state=failed`) without blocking others, 401/403 is
  never retried, 429 respects `Retry-After` (seconds and HTTP-date, checked before 401/403), 5xx and
  network errors use bounded exponential backoff + jitter.
- Protocol v1/v2: `/healthz` without `protocol` means v1; `album_completion` is sent only when
  `protocol >= 2`. Unknown JSON fields are ignored (`ignoreUnknownKeys`), model encoding omits nulls
  (`explicitNulls=false`) while raw update sets keep explicit `null` for field clearing.

## Scanner, trash, wanted, M3U

- `--library` defaults to `~/Music/Ponify`. FLAC / Ogg Opus / MP3 tags (including ISRC) are parsed
  natively without GUI/ffprobe; `.ponify/` and hidden paths are skipped, trash lives outside the
  library at `$XDG_DATA_HOME/ponify/ponify/trash/<track_id>/<basename>`.
- SHA-256 is streamed with a 128 KiB buffer and cached by path/size/mtime. Duplicate ISRCs keep the
  lossless/larger file; empty titles are not added; files without ISRC get deterministic
  `trk_<26 Crockford ULID>` (manifest fallback: size + duration ±2.5s + title/artist/album).
- Renames/content changes emit `update` (`path`, `format`, `size_bytes`, `sha256`, `duration_ms`);
  missing files get a 24h / 2-scan grace period before `delete`; known tombstones are never
  auto-resurrected — matching files are moved to trash instead. Delete/restore/wanted updates are
  transactional with outbox enqueue.
- `trash_index` keeps entries for 30 days; restore moves the file back (or leaves the track in
  wanted). Expired entries and orphan trash files are cleaned up on sync.
- Wanted active missing tracks are stored in `wanted` (`pending` for supported recipes
  http/youtube/torrent/soundcloud, `needs_manual` for soulseek/manual/none); `wanted.json` is written
  to `$XDG_DATA_HOME/ponify/ponify/playlists/wanted.json`.
- M3U8 playlists `liked_newest.m3u8`, `liked_oldest.m3u8`, `top_2026.m3u8` are written atomically
  (tmp+fsync+rename, UTF-8 LF) to `<library>/.ponify/playlists/` with absolute `<library>/<rel>`
  paths, only active existing files.

## Tests

```bash
./gradlew -Prustify.desktop=true -Prustify.loginHelper=false -Pponify.skipRustCore=true \
  :spotik-core:desktopTest --no-daemon
# Live contract against local ponify-syncd (skipped unless env vars are set):
PONIFY_TEST_URL=... PONIFY_TEST_TOKEN_FILE=... ./gradlew -Prustify.desktop=true :spotik-core:spotikLiveTest --no-daemon
```

Test resources bundle copies of `docs/protocol-test-vectors.json` (8 v1 cases) and
`docs/protocol-test-vectors-v2.json` (11 v2 cases); parity tests compare them with `../docs` when
present.

## Headless CLI

```bash
Ponify --ponify-sync --config ~/.config/ponify/config.json \
  [--server URL] [--device-id ID] [--library PATH] [--token-file PATH] \
  [--once|--watch] [--dry-run] [--only TRACK_ID|ISRC] [--fetcher PATH] [--run-fetcher]
```

Config fields (`packaging/config.example.json`): `server_url`, `device_id`, `library_root`,
`token_file` (optional, default `~/.config/ponify/token`), `auto_download`, `fetcher_path`, `state`
(optional state dir for lock/log/fetcher snapshot), `ui_scale` (desktop UI override; `0`/absent =
auto via niri IPC/AWT, `PONIFY_UI_SCALE` wins). No secrets are stored in config, SQLite or logs.

- Token is accepted only from `--token-file` / `token_file` with mode `0600`; missing/0644/empty
  files fail with exit code `2`.
- Secret Service integration uses `service=fun.r4r1ty.ponify`, `username=<device_id>` for the GUI
  (Rust keyring path). The JVM headless core has no keyring binding, so the CLI intentionally uses
  the 0600 token-file fallback only.
- Exit codes: `0` success, `1` sync error (auth, HTTP, lock busy), `2` config/token/arguments,
  `3` offline (outbox preserved; a fresh client does not scan before its first snapshot).
- `--run-fetcher`/`auto_download` runs external `ponify-fetcher sync --snapshot <tmp> --library
  <lib> [--only <key>] --state <stateDir>/fetcher-state.json`; the token is never passed to the
  fetcher or argv. Fetcher stdout/stderr is logged redacted.
- Legacy spike flags `--base-url --ops-file --state-out` remain only for the in-memory
  contract test and require the explicit `--legacy-in-memory` flag.
