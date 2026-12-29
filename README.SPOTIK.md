# Spotik Linux (Rustify fork)

Spotik Linux is the Linux player fork of Rustify `v6.1.2-beta` (GPL-3.0-only, see `LICENSE` and
`NOTICE`). Upstream attribution and GPL notices are preserved.

- App id / desktop id / MPRIS: `fun.r4r1ty.spotik` (`fun.r4r1ty.spotik.desktop`,
  `org.mpris.MediaPlayer2.fun.r4r1ty.spotik`); keyring `service=fun.r4r1ty.spotik`,
  `username=<device_id>`.
- Data: `~/.local/share/spotik` (settings under `settings/`, cache under `cache/`); config:
  `~/.config/spotik` (`token` 0600 fallback, `config.json`); state:
  `~/.local/state/spotik` (`sync.lock`, `app.log`). Upstream `~/.local/share/rustify` is not read.
- P0 `spotikMode` hides upstream Spotify/YouTube/Drive/AI/podcasts/radio/Wear/ServerLink, disables
  GitHub updater, problem reports, loopback MCP (`--mcp` is rejected), and `rustify://`.
- Build (Fedora, JDK 21, Android SDK platform 37.1, Rust 1.96; no login helper/WebKitGTK):
  `./gradlew -Prustify.desktop=true -Prustify.loginHelper=false :desktopApp:createDistributable :desktopApp:packageRpm`
- Headless sync CLI: `/opt/spotik-linux/bin/Spotik --spotik-sync ...` (or `/usr/bin/spotik-linux
  --spotik-sync ...` after RPM install) with `--base-url URL --device-id ID
  [--token-file ~/.config/spotik/token]`.
- Opus: Ogg Opus decoded through `opus-pure`; see `core_engine/src/engine/decode.rs` limitations.

## Design system (L2)

- Shared tokens: `design-tokens.json` (radii 4/8/12/16/20/28/32/48, spacing 4/8/12/16/24,
  typography, seed/roles) mirrored in `SpotikDesignTokens`; Android/PixelPlayer parity is validated
  by `SpotikThemeTest` / `SpotikDesignTokens` and will be wired into PixelPlayer in P9.
- Palette: perceptual OKLCH tonal palettes from seed (`#1DB954` default), cover colour, `matugen`
  (`~/.config/spotik/matugen.properties`, `primary`/`accent` key) or system accent; light/dark/AMOLED
  with all M3 roles (WCAG AA checked). Switches persist in `rustify_settings` (`look_dark`,
  `look_black`, `look_accent`).
- Fonts/icons: bundled Roboto Flex (OFL-1.1, Cyrillic) as primary UI font and Material Symbols
  Rounded (Apache-2.0) for chrome/player icons; licenses in `THIRD-PARTY-NOTICES` / `licenses/`.

## Sync core / headless CLI (L3)

- Production `spotik-core` stores state in `~/.local/share/spotik/spotik/spotik.sqlite` (WAL,
  `busy_timeout=5000`, schema_version 2) with lock `~/.local/state/spotik/sync.lock`.
  Trash: `~/.local/share/spotik/spotik/trash/<track_id>/<basename>` (outside the library, 30 days);
  wanted JSON: `~/.local/share/spotik/spotik/playlists/wanted.json`.
- Library scanner (default `~/Music/Spotik`, override `--library` / `library_root`): FLAC/Opus/MP3
  tags + ISRC parsed natively, streaming SHA-256 cache by path/size/mtime, deterministic
  `trk_<26 Crockford>` ULID for ISRC-less files, ISRC dedupe (lossless/larger wins), empty title
  skipped, 24h/2-scan delete grace, tombstone protection, trash/restore, wanted queue.
- M3U8 playlists written atomically to `~/Music/Spotik/.spotik/playlists/`:
  `liked_newest.m3u8`, `liked_oldest.m3u8`, `top_2026.m3u8` (absolute paths, UTF-8 LF, active
  existing files only).
- Config `~/.config/spotik/config.json` (example: `packaging/config.example.json`):
  `server_url`, `device_id`, `library_root`, `token_file`, `auto_download`, `fetcher_path`,
  optional `state`. No tokens/secrets are stored in config or SQLite.
- Token file: `~/.config/spotik/token` mode `0600` (missing/unsafe permissions -> exit 2). Headless
  CLI reads only this file; the GUI keyring path is Secret Service `service=fun.r4r1ty.spotik`,
  `username=<device_id>`, and the JVM CLI has no keyring binding (documented fallback).
- CLI:

  ```bash
  /usr/bin/spotik-linux --spotik-sync --config ~/.config/spotik/config.json \
    [--server URL] [--device-id ID] [--library PATH] [--token-file PATH] \
    [--once|--watch] [--dry-run] [--only TRACK_ID|ISRC] \
    [--fetcher PATH] [--run-fetcher] [--restore TRACK_ID|ISRC] [--delete TRACK_ID|ISRC]
  ```

  Exit codes: `0` ok, `1` sync error, `2` config/token/argv, `3` offline (outbox preserved; fresh
  client does not scan before the mandatory first `snapshot?include_deleted=1`). Logs are tagged
  `[Spotik]`, redacted, and appended to `~/.local/state/spotik/app.log` (rotated at 5 MiB).
- systemd user units: `packaging/systemd/spotik-sync.service` (oneshot) and
  `spotik-sync.timer` (`OnCalendar=*:0/5`, `Persistent=true`). Install:

  ```bash
  install -d ~/.config/systemd/user ~/.config/spotik
  install -m 0644 packaging/systemd/spotik-sync.service packaging/systemd/spotik-sync.timer \
    ~/.config/systemd/user/
  install -m 0644 packaging/config.example.json ~/.config/spotik/config.json
  install -m 0600 /dev/null ~/.config/spotik/token   # then paste the device token
  systemctl --user daemon-reload
  systemctl --user enable --now spotik-sync.timer
  journalctl --user -u spotik-sync.service -n 50
  ```

- Sync protocol: v1/v2 (`album_completion` only for `protocol >= 2`), first sync strictly
  `GET /v1/snapshot?include_deleted=1` + exact per-field clock replay (`GET /v1/ops?since=0` up to
  snapshot seq, fallback seeded with warn), incremental `GET /v1/ops?since=cursor` applied with
  cursor in one SQLite transaction, outbox batches ≤500/≤1 MiB, quota-safe error handling
  (413 split, 400 `invalid_op` quarantine, 401/403 no retry, 429 `Retry-After` seconds/HTTP-date,
  5xx/network backoff+jitter), `op_id` idempotency.
- Tests: `:spotik-core:desktopTest` (v1/v2 vectors, SQLite/migrations, scanner 25 files, trash,
  M3U/wanted, API mock errors, outbox, CLI) and `scripts/linux-e2e.sh` live E2E against local
  `spotik-syncd 0.2.0`.
