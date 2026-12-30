# Push to GitHub → APK build → public release (automatic)

> **Status:** ✅ live. Repo = `github.com/AlexJamesHQ/Apple-Music`, version **2.5** (versionCode 270),
> release tag = `Apple.Music.v2.5` (signed).
> Every push to `main` can build; a tag build publishes a stable release.

This repo keeps **one** workflow: `.github/workflows/build.yml`.
The old Telegram/Discord/reproducibility workflows are gone, so a first build runs without any secret.

```
push to main  ──►  GMS + FOSS APK build + sign  ──►  release asset
v* tag        ──►  GMS + FOSS APK build + sign  ──►  stable release (Latest)
```

---

## Step 1 — Repo and push

```bash
cd ~/Apple-Music
git remote set-url origin https://github.com/AlexJamesHQ/Apple-Music.git
git push -u origin main
```

The submodules (`core`, `lyrics`, `morideobfuscator`, `IconPack`) are public — Actions pulls them
with `--recursive`. To build locally:

```bash
git submodule update --init --recursive
```

> ⚠️ **Important:** this repo was built from a source zip, so the gitlinks (mode 160000) were lost.
> `tools/pin-submodules.sh` put them back. Do **not** run `git commit -a` (an empty submodule folder
> looks like a deletion and removes the pin) — use `git add <specific file>`.
> If a pin is lost: run `./tools/pin-submodules.sh` and commit.

## Step 2 — Secrets (once)

GitHub → repo → **Settings → Secrets and variables → Actions → New repository secret**

| Secret | Where to find it |
|---|---|
| `KEYSTORE_BASE64` | the whole single line of `~/Apple-Music-signing/keystore.b64` |
| `STORE_PASSWORD` | `STORE_PASSWORD=` in `~/Apple-Music-signing/credentials.txt` |
| `KEY_ALIAS` | `KEY_ALIAS=` in the same file (the keystore alias) |
| `KEY_PASSWORD` | `KEY_PASSWORD=` in the same file |

A signing key already exists (`~/Apple-Music-signing/release.keystore`,
SHA-256 `B3:BF:3B:...:3B:BC`, valid until 2054).

> 🔒 **Never lose this key.** Android only installs an update over an APK signed with the same key.
> Keep `release.keystore` and `credentials.txt` outside GitHub (password manager / private drive).
> Never commit `credentials.txt` — `.gitignore` blocks `*.jks`, `*.keystore`, `app/keystore/`.

Optional (only if those features should stay on): `LASTFM_API_KEY`, `LASTFM_SECRET`, `API_BEARER_TOKEN`,
`TOGETHER_BEARER_TOKEN`, `CANVAS_BEARER_TOKEN`, `LRC_RED_CONTACT` — the build runs without them,
the features just stay off.

## Step 3 — First build

repo → **Actions → Build APKs → Run workflow** (leave publish unticked).
In about 10–15 minutes you get the artifacts: `apk-gms-mobile-universal`, `apk-gms-mobile-arm64`,
`apk-gms-mobile-armeabi`, `apk-gms-tv-universal`, `apk-foss-mobile-universal`.

## Step 4 — Public release

**Automatic:** any push that is not docs-only runs the build; the workflow uploads
`Apple-Music.apk` to the tagged release.

**Stable (on a tag):**

```bash
# bump versionCode/versionName in app/build.gradle.kts, then commit
git tag Apple.Music.v2.5 && git push origin Apple.Music.v2.5
```

→ Actions builds, creates the `Apple.Music.v2.5` release, marks it Latest.

## Step 5 — Why the APK has this name

The in-app updater (`Updater.kt`) looks for exactly these names:

```
app-gms-mobile-universal-release.apk      ← stable
app-gms-mobile-universal-nightly.apk      ← canary/nightly channel
```

Renaming breaks the in-app "Update" button. To see the nightly channel:
Settings → Developer options → Update channel → Canary (no separate canary repo is needed now —
it reads the `nightly` release of this same repo).

## Step 6 — When something fails

| Symptom | Fix |
|---|---|
| `No release APK was produced` | SDK/NDK missing for that variant; check `compileSdk 37` in the Gradle log |
| Empty submodule at `Checkout` | confirm `submodules: recursive` in the workflow and public URLs in `.gitmodules` |
| No release, only warnings | `KEYSTORE_BASE64` secret missing — do step 2 |
| APK will not install over the old app | different signing key; uninstall the old one first |
| Build very slow | Gradle cache cold; ~15 minutes the first time is normal |

---

**Files:** workflow = `.github/workflows/build.yml` · signing key = `~/Apple-Music-signing/`
(outside the repo on purpose) · other notes live outside the repo.
