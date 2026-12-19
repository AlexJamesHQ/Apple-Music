# Architecture

How Apple Music is put together. Pair this with `AGENTS.md` (rules, build, release).

---

## 1. Modules

```
:app              Android application, Compose UI, Jetpack Media3 playback
:lastfm           key-less legacy Last.fm client (handshake + now playing + scrobble)
:canvas           visual/canvas provider used by the player background
:shazamkit        on-device audio recognition helpers
:spotifycore      Spotify metadata helpers for playlist import
:buildSrc         Gradle tasks — GenerateIconPackTask builds app/src/main/assets icon packs
:benchmark        opt-in macrobenchmark (only with -Pbenchmark)
:core             submodule  (github.com/rukamori/core)            — NewPipe/InnerTube plumbing
:lyrics:*         submodules (github.com/rukamori/lyrics)          — kugou, lrclib, simpmusic,
                                                                     paxsenix, betterlyrics, unison,
                                                                     youlyplus, musixmatch
:morideobfuscator submodule  (github.com/rukamori/morideobfuscator) — obfuscation helper
```

Submodules are required for a build but are never vendored into this repo.

## 2. App layers (inside `:app`)

The app package (`app/src/main/kotlin/dev/citali/`) follows a plain MVVM + repository split. Roughly:

```
ui/            Compose screens + components (245 files) — no business logic
viewmodels/    state holders, one per screen family
repository/    data access, wraps network + db + preferences
innertube/     YouTube Music API (search, browse, stream URLs, auth)
db/            Room database: songs, playlists, events, caches, downloads
playback/      MusicService (Media3), queue, players, sleep timer, audio effects
network/       OkHttp/Ktor clients, interceptors, proxy & DNS-over-HTTPS support
di/            Hilt modules wiring the above together
```

`MusicService` is the single owner of playback state. Screens never talk to a player directly;
they observe the service through the existing controllers in `playback/` and `utils/`.

## 3. Data flow of one play

1. `ui/…` screen → `viewmodels/…` → `repository/…`
2. `repository` resolves the media item via `innertube/` (or a local file via `localmedia/`)
3. `playback/MusicService` receives the queue, resolves a stream, and reports state back through
   the service controller
4. Listening events are written to `db/` (play counts, minutes) and, if enabled, handed to
   `utils/ScrobbleManager.kt`, which routes to `scrobbling/` (Last.fm, ListenBrainz) and
   `discord/` (rich presence)
5. `utils/HeaderStatus.kt` publishes the three status dots; the header badge
   (`ui/component/ConnectionStatusPill.kt`) renders them

## 4. Cross-cutting utilities worth knowing

| Concern | File |
|---|---|
| Status dots (network / sound / app health) | `utils/HeaderStatus.kt`, `ui/component/ConnectionStatusPill.kt` |
| Scrobble queue + retry loop | `utils/ScrobbleManager.kt` (`QUEUE_RETRY_INTERVAL_MS`) |
| Key-less Last.fm protocol | `lastfm/src/main/kotlin/.../LegacyScrobbler.kt` |
| Share / replay image rendering | `utils/ComposeToImage.kt` (offline-first artwork via `loadArtworkBitmap`) |
| Link import (song/album/playlist) | `playlistimport/LinkPlaylistImporter.kt` |
| Preference keys | `constants/PreferenceKeys.kt` |
| About screen data (contributors, changelog) | `about/*Repository.kt` |

## 5. Networking & geography

YouTube Music is unavailable in some regions. `network/` exposes proxy, DNS-over-HTTPS, region and
Tor settings (Settings → Internet). The first data fetch needs a supported region; everything else
fails gracefully afterwards.

## 6. Website

`docs/` is served verbatim by GitHub Pages (no build step, `.nojekyll` disables Jekyll):

```
docs/index.html                 single self-contained page (inline CSS/JS)
docs/assets/icon.png            app icon used by the page
docs/assets/icon-512.png        favicon / PWA-ish icon
docs/assets/apple-touch-icon.png
docs/assets/og-image.png        1200×630 link-preview card
docs/assets/screens/*.jpg       the nine screenshots (≤540 px wide)
docs/assets/install-playprotect.jpg   Play Protect dialog shown in "How to install"
```

Metadata (`og:*`, `twitter:*`, JSON-LD `SoftwareApplication`) uses absolute URLs pointing at
`https://alexjameshq.github.io/Apple-Music/`. Changing the hosting URL means changing those tags.

## 7. Store metadata

`fastlane/metadata/android/en-US/` holds what the stores read:

```
images/icon.png, images/featureGraphic.png, images/phoneScreenshots/screenshot_1..9.jpg
full_description.txt, short_description.txt, title.txt, changelogs/
```

`README.md` renders the same nine screenshots from `fastlane/.../phoneScreenshots/`.

## 8. Secrets

Provided by CI, never committed: `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`,
`LASTFM_API_KEY`, `LASTFM_SECRET`, `API_BEARER_TOKEN`, `TOGETHER_BEARER_TOKEN`,
`CANVAS_BEARER_TOKEN`, `LRC_RED_CONTACT`.

`LASTFM_API_KEY` / `LASTFM_SECRET` matter: the real Last.fm API path needs them. Without a key the
app still logs in through the legacy key-less handshake, but the legacy submission endpoint no
longer records scrobbles server-side — queued scrobbles then stay queued, which is exactly what the
red status dot reports.
