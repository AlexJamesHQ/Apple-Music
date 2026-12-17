# GitHub-এ push → APK build → public release (automatic)

এই রিপোতে এখন **একটাই** workflow আছে: `.github/workflows/build.yml`।
পুরনো Telegram/Discord/reproducibility workflows সরিয়ে দেওয়া হয়েছে, তাই কোনো secret ছাড়াই
প্রথমবার থেকে বিল্ড চলবে।

```
main-এ push  ──►  ৫টা APK build + sign  ──►  "nightly" pre-release (প্রতি push-এ আপডেট)
v5.5.0 tag   ──►  ৫টা APK build + sign  ──►  v5.5.0 stable release (Latest)
```

---

## ধাপ ১ — রিপো ও পুশ

```bash
cd ~/LunarTune
git remote set-url origin https://github.com/AlexJamesHQ/LunarTune-Android.git   # খালি নতুন রিপো
git push -u origin main
```
> ⚠️ `AlexJamesHQ/LunarTune` রিপোতে এখন Vite/React ওয়েবসাইট আছে। ওখানে `--force` দিলে ওটা মুছে যাবে।
> তাই নতুন রিপো (যেমন `LunarTune-Android`) সুপারিশ করছি। নাম যা-ই দেন, পরে
> `tools/ios_icons.py`-এর মতো কোডের ভেতরের লিংকগুলোও ওই নামে বদলে নিতে হবে।

Submodule-গুলো (`core`, `lyrics`, `morideobfuscator`, `IconPack`) পাবলিক — Actions নিজেই
`--recursive` দিয়ে নামিয়ে নেবে। লোকালি বিল্ড করতে:
```bash
git submodule update --init --recursive
```

## ধাপ ২ — Secrets (একবারই)

GitHub → repo → **Settings → Secrets and variables → Actions → New repository secret**

| Secret | কোথায় পাবেন |
|---|---|
| `KEYSTORE_BASE64` | `~/LunarTune-signing/keystore.b64` ফাইলের **পুরো এক লাইন** |
| `STORE_PASSWORD` | `~/LunarTune-signing/credentials.txt` এর `STORE_PASSWORD=` |
| `KEY_ALIAS` | একই ফাইলে `lunartune` |
| `KEY_PASSWORD` | একই ফাইলে `KEY_PASSWORD=` |

আপনার জন্য একটা নতুন signing key আগেই বানানো আছে (`~/LunarTune-signing/release.keystore`,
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

**ফাইল:** workflow = `.github/workflows/build.yml` · signing key = `~/LunarTune-signing/`
(রিপোর বাইরে, ইচ্ছাকৃতভাবে) · বাকি নোট = `NOTES-BN.md`
