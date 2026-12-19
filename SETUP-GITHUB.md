# GitHub-এ push → APK build → public release (automatic)

> **অবস্থা (আজ):** ✅ লাইভ। রিপো = `github.com/AlexJamesHQ/Apple-Music-main`, version **2.0** (versionCode 200),
> matrix = **GMS universal + FOSS universal**, রিলিজ = `releases/tag/nightly` (দুইটাই সাইনড)।
> প্রতি `main` push-এ nightly আপডেট হয়; `git tag v2.0 && git push origin v2.0` দিলে stable রিলিজ হয়।

এই রিপোতে এখন **একটাই** workflow আছে: `.github/workflows/build.yml`।
পুরনো Telegram/Discord/reproducibility workflows সরিয়ে দেওয়া হয়েছে, তাই কোনো secret ছাড়াই প্রথমবার থেকে বিল্ড চলবে।

```
main-এ push  ──►  GMS + FOSS APK build + sign  ──►  "nightly" pre-release (প্রতি push-এ আপডেট)
v2.0 tag     ──►  GMS + FOSS APK build + sign  ──►  v2.0 stable release (Latest)
```

---

## ধাপ ১ — রিপো ও পুশ

```bash
cd ~/Apple-Music
git remote set-url origin https://github.com/AlexJamesHQ/Apple-Music-Android.git   # খালি নতুন রিপো
git push -u origin main
```
> ✅ রিপো ঠিক হয়েছে: **`AlexJamesHQ/Apple-Music-main`** (public)। push হয়ে গেছে, origin সেট করা আছে।
> `AlexJamesHQ/Apple-Music` রিপোতে থাকা Vite/React ওয়েবসাইট অক্ষত আছে — সেটাকে ছোঁয়া হয়নি।

Submodule-গুলো (`core`, `lyrics`, `morideobfuscator`, `IconPack`) পাবলিক — Actions নিজেই
`--recursive` দিয়ে নামিয়ে নেয়। লোকালি বিল্ড করতে:
```bash
git submodule update --init --recursive
```

> ⚠️ **জরুরি:** এই রিপো সোর্স zip থেকে বানানো, তাই git-এর gitlink (mode 160000) এন্ট্রি হারিয়ে গিয়েছিল।
> `tools/pin-submodules.sh` দিয়ে সেগুলো আবার বসানো হয়েছে। ভবিষ্যতে `git commit -a` চালাবেন **না**
> (খালি সাবমডিউল ফোল্ডারকে deletion ভেবে পিন মুছে দেয়) — `git add <নির্দিষ্ট ফাইল>` ব্যবহার করুন।
> পিন হারালে: `./tools/pin-submodules.sh` চালিয়ে commit করুন।

## ধাপ ২ — Secrets (একবারই)

GitHub → repo → **Settings → Secrets and variables → Actions → New repository secret**

| Secret | কোথায় পাবেন |
|---|---|
| `KEYSTORE_BASE64` | `~/Apple-Music-signing/keystore.b64` ফাইলের **পুরো এক লাইন** |
| `STORE_PASSWORD` | `~/Apple-Music-signing/credentials.txt` এর `STORE_PASSWORD=` |
| `KEY_ALIAS` | একই ফাইলে `KEY_ALIAS=` (keystore-এর alias) |
| `KEY_PASSWORD` | একই ফাইলে `KEY_PASSWORD=` |

আপনার জন্য একটা নতুন signing key আগেই বানানো আছে (`~/Apple-Music-signing/release.keystore`,
SHA-256 `B3:BF:3B:...:3B:BC`, মেয়াদ 2054 পর্যন্ত)।

> 🔒 **এই key হারাবেন না।** Android-এ একই key দিয়ে সাইন করা APK ছাড়া আপডেট ইনস্টল হয় না।
> `release.keystore` + `credentials.txt` দুটোই GitHub-এর বাইরে (পাসওয়ার্ড ম্যানেজার/প্রাইভেট ড্রাইভে) রেখে দিন।
> `credentials.txt` কখনো commit করবেন না — `.gitignore`-এ `*.jks`, `*.keystore`, `app/keystore/` ব্লক করা আছে।

ঐচ্ছিক (ফিচার চালু রাখতে চাইলে): `LASTFM_API_KEY`, `LASTFM_SECRET`, `API_BEARER_TOKEN`,
`TOGETHER_BEARER_TOKEN`, `CANVAS_BEARER_TOKEN`, `LRC_RED_CONTACT` — না দিলেও বিল্ড হয়, শুধু ওই ফিচারগুলো বন্ধ থাকবে।

## ধাপ ৩ — প্রথম বিল্ড

repo → **Actions → Build APKs → Run workflow** (publish টিক দেবেন না)।
~১০–১৫ মিনিটে ৫টা artifact: `apk-gms-mobile-universal`, `apk-gms-mobile-arm64`,
`apk-gms-mobile-armeabi`, `apk-gms-tv-universal`, `apk-foss-mobile-universal`।

## ধাপ ৪ — পাবলিক রিলিজ

**Nightly (স্বয়ংক্রিয়):** `main`-এ যেকোনো push → `nightly` ট্যাগে pre-release, APK নাম
`app-<variant>-nightly.apk`।

**Stable (ট্যাগ দিলে):**
```bash
# app/build.gradle.kts এ versionCode/versionName বাড়ান, commit করুন
git tag v5.6.0 && git push origin v5.6.0
```
→ Actions বিল্ড করে `v5.6.0` release বানাবে, APK নাম `app-<variant>-release.apk`, Latest মার্ক হবে।

## ধাপ ৫ — কেন APK-র নাম এরকম

অ্যাপের ভেতরের আপডেটার (`Updater.kt`) ঠিক এই নামগুলোই খোঁজে:

```
app-gms-mobile-universal-release.apk      ← stable
app-gms-mobile-universal-nightly.apk      ← canary/nightly চ্যানেল
```
নাম বদলালে in-app "Update" কাজ করবে না। nightly চ্যানেল দেখতে চাইলে
Settings → Developer options → Update channel → Canary (canary repo আর লাগবে না, এখন একই রিপোর
`nightly` release থেকে আসে — `Updater.kt`-এ canary অংশটা লাগলে বলে দেবো)।

## ধাপ ৬ — সমস্যা হলে

| সমস্যা | সমাধান |
|---|---|
| `No release APK was produced` | ওই variant-এ SDK/NDK মিসিং; Gradle লগে `compileSdk 37` চেক করুন |
| `Checkout`-এ submodule ফাঁকা | `on: push` ফাইলে `submodules: recursive` আছে কিনা; `.gitmodules`-এর URL পাবলিক কিনা |
| Release বানায়নি, শুধু warning | `KEYSTORE_BASE64` secret নেই — ধাপ ২ করুন |
| APK ইনস্টল হয় না (পুরনো অ্যাপের উপর) | ভিন্ন signing key; পুরনোটা আনইনস্টল করে নতুনটা দিন |
| বিল্ড খুব ধীর | Gradle cache ঠিক আছে; প্রথমবার ~১৫ মিনিট স্বাভাবিক |

---

**ফাইল:** workflow = `.github/workflows/build.yml` · signing key = `~/Apple-Music-signing/`
(রিপোর বাইরে, ইচ্ছাকৃতভাবে) · বাকি নোট = `NOTES-BN.md`
