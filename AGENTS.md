# AGENTS.md

Orientation file for AI agents and new contributors. **Read this before changing anything.**
If a rule here conflicts with a request, say so instead of silently breaking it.

---

## 1. What this project is

**Apple Music** — an Android client that plays YouTube Music plus local files, with background
playback, word-synced lyrics, offline downloads, playlist import and Last.fm/ListenBrainz scrobbling.

- Repo: `https://github.com/AlexJamesHQ/Apple-Music`
- Website: `https://alexjameshq.github.io/Apple-Music/` (served from `docs/` by GitHub Pages)
- License: **GPL-3.0**. It is a fork of the open-source **ArchiveTune** project by
  [Rukamori](https://github.com/rukamori/ArchiveTune), built on the work of
  [cognitiveshadows03](https://github.com/cognitiveshadows03). Per-file copyright headers must
  never be removed or altered (GPL-3.0 §4–§5).
- Not affiliated with Apple Inc. or Google. The name is branding only.

## 2. Facts that must not drift

| Thing | Value | Where |
|---|---|---|
| `versionCode` / `versionName` | **230** / **"2.3"** | `app/build.gradle.kts` |
| `applicationId` | `com.alexjames.applemusic` | `app/build.gradle.kts` |
| Gradle `namespace` | the legacy upstream package id, kept unchanged on purpose (read it from the file) | `app/build.gradle.kts` |
| Released APK filename | exactly `Apple-Music.apk` (no version in the name) | CI copies to `dist/Apple-Music.apk` |
| Release tag | `Apple-Music-v2.3` — force-updated to the newest commit, only one release visible | GitHub releases |
| Distribution | **GMS only** (the `foss` flavour still exists in Gradle but is not shipped) | `app/build.gradle.kts` |

Changing any of the above is a product decision, not a cleanup. Confirm before touching.

## 3. Repo map

```
app/                 the Android app (Compose, MVVM). 625 Kotlin files under
                     app/src/main/kotlin/dev/citali/<legacy-id>/
  about/             About screen: hero, credits, contributor fetch
  playback/          MusicService, queue, players, sleep timer, crossfade
  playlistimport/    "Paste a link" importer (Spotify/Apple/YT Music/Deezer/SoundCloud)
  scrobbling/        Last.fm + ListenBrainz settings and routing
  utils/             ScrobbleManager, HeaderStatus, ComposeToImage (share cards), etc.
  ui/                245 files: screens, components, theme, menus
  db/                Room: songs, playlists, events, caches
  innertube/         YouTube Music API layer
  together/          multi-device listening sessions
  wedge of the rest: ai/, downloads/, equalizer/, lyrics/, search/, widget/, cast/
lastfm/              key-less legacy Last.fm handshake/scrobble client (in-repo module)
canvas/              canvas/visual provider
shazamkit/           audio recognition
spotifycore/         Spotify metadata helpers
buildSrc/            Gradle tasks, incl. GenerateIconPackTask (icon packs)
IconPack/            shipped icon-pack SVG catalog (the fork's own icons; empty for now)
core/, lyrics/, morideobfuscator/   **git submodules** (rukamori/*) — not vendored
docs/                the website: index.html + assets/ → GitHub Pages
fastlane/            store metadata + screenshots (same files README shows)
assets/              images used by README only (not by the build)
tools/               one-off python/shell helpers (not part of the build)
scripts/             repo maintenance scripts (not part of the build)
```

Submodules are **not** vendored. A fresh clone needs:

```bash
git submodule update --init --recursive
```

Without it Gradle cannot resolve `:core`, `:lyrics:*` and `:morideobfuscator`.

## 4. Build & release

```bash
# the only configuration CI ships
./gradlew assembleGmsMobileUniversalRelease

# flavours: distribution (gms|foss) × device (mobile|tv) × abi (universal|arm64|armeabi|x86|x86_64)
# build types: debug | release | profileable ; benchmark module is opt-in with -Pbenchmark
```

Release flow (as used for 2.3):

```bash
git push origin main
git tag -f Apple-Music-v2.3 <sha> && git push -f origin refs/tags/Apple-Music-v2.3
```

The release tag is `Apple-Music-v2.3` (it still matches `v*`, so it publishes the GitHub release and
renames the artifact to `Apple-Music.apk`). A plain `main` push only compiles. `docs/**`, `assets/**`, `fastlane/**`, `tools/**` and
`**.md` are in `paths-ignore`, so editing them triggers no CI run at all.

Signing: `app/keystore/release.keystore` is restored in CI from `KEYSTORE_BASE64`; passwords come
from `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Never commit a keystore or a token.

CI: `.github/workflows/build.yml`, one matrix entry (`gms-mobile-universal`), ~10–28 min.

## 5. Branding rules

- The product name is **Apple Music**. The upstream project's name must not appear in
  user-visible text, commit messages, release notes or filenames. (The Kotlin package id is
  upstream's own and stays untouched — renaming it is a 700-file refactor, do it as its own
  change, never hidden inside another task.)
- Icon and wordmark assets are called `apple-music-*` (`assets/apple-music-app-icon.png`, …).
- Commit messages start with `Apple-Music:` and describe one change.
- Upstream credit (ArchiveTune / © cognitiveshadows03) stays in README, the website and headers.

## 6. Editing gotchas (learned the hard way)

1. **`app/src/main/res/values/strings.xml`**: apostrophes break the Android string flatten step
   (`Invalid unicode escape sequence`). Write the line without apostrophes or escape them.
   `&mdash;` / `&ndash;` entities are not accepted there either.
2. Kotlin: don't expose `internal` types from public APIs; JSON helpers return `JsonElement`,
   so cast with `as? JsonObject` before reading fields.
3. One `private companion object` per class — merge constants instead of adding a second.
4. `resources.arsc` strings inside a built APK are UTF-8, not UTF-16.
5. Compose screens: keep the existing design language (Material 3, iOS-flavoured status stamp in
   the header). Don't restyle a screen while fixing a bug in it.
6. Building locally needs the Android SDK + JDK 17 and the submodules; the sandbox usually cannot
   build, so use CI (`workflow_dispatch`) to verify compilation.

## 7. Feature → file index

| Feature | Start here |
|---|---|
| Playback, queue, sleep timer | `app/.../playback/MusicService.kt` |
| Header status dots (network/sound/app) | `app/.../utils/HeaderStatus.kt`, `app/.../ui/component/ConnectionStatusPill.kt` |
| Paste a link / playlist import | `app/.../playlistimport/LinkPlaylistImporter.kt`, `.../ui/screens/settings/MusicTransferScreen.kt` |
| Last.fm scrobbling | `app/.../utils/ScrobbleManager.kt`, `lastfm/.../LegacyScrobbler.kt`, `app/.../scrobbling/LastFmSettingsRepository.kt` |
| Share cards / Year in Music image | `app/.../utils/ComposeToImage.kt` |
| About screen, credits, version badges | `app/.../ui/screens/settings/AboutScreen.kt`, `app/.../about/*Repository.kt` |
| Preferences keys | `app/.../constants/PreferenceKeys.kt` |
| Website | `docs/index.html` (+ `docs/assets/`, `docs/assets/screens/`) |

## 8. Website rules (`docs/`)

- Single self-contained `docs/index.html`: inline CSS/JS, no external fonts or CSS frameworks.
- iOS idiom on purpose: status bar, translucent nav, grouped inset lists, SF-Symbol tab bar
  (outline when idle, filled when selected), floating dock on wide screens.
- Screenshots live in `fastlane/.../phoneScreenshots/` **and** `docs/assets/screens/` — replace in
  both, keep them optimised (≤ 540 px wide, quality ≈ 86).
- `docs/assets/og-image.png` (1200×630) plus the `og:` / `twitter:` tags drive every link preview.
  If the site URL changes, update the absolute URLs in those tags.
- Never claim an update, a version or a store listing that does not exist.

## 9. Definition of done

1. `./gradlew assembleGmsMobileUniversalRelease` (or a CI `workflow_dispatch` run) is green.
2. Strings are in `strings.xml`, not hardcoded; the app still opens offline.
3. No upstream project name in user-visible text; version still 2.3 / 230 unless the task says otherwise.
4. If `docs/` changed, the page still has no external dependencies and its metadata still points
   at a real image.
5. Commit message starts with `Apple-Music:` and the diff contains only the intended change.

## Branches

- `main` — the only branch that moves. Everything ships from here.
- `Apple-Music-v3.2-Backup` — frozen snapshot kept for reference; never commit to it.

Releases are cut by force-updating the `Apple-Music-v2.3` tag onto a `main` commit; the version
stays 2.3 / 230 on every build.
