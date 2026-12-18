# Apple-Music — ওয়ার্কস্পেস নোট (পরে পরিবর্তনের জন্য প্রস্তুত)

## ১. এখন কোথায় কী আছে

| জায়গা | কী |
|---|---|
| `~/Apple-Music/` | পুরো প্রজেক্ট (git repo, `main` ব্রাঞ্চ, ১টা commit: `Initial import`) |
| `~/Apple-Music/app/` | মূল Android অ্যাপ — ৬৫০টা `.kt` ফাইল |
| `~/Apple-Music/.github/` | workflows (build, release, notify_telegram), issue templates, FUNDING |
| `~/Apple-Music/fastlane/` | store metadata + স্ক্রিনশট + `title.txt` (Apple-Music) |
| `~/Apple-Music/assets/` | অ্যাপ আইকন (`apple-music-app-icon.png`), ব্যাজ |
| `~/_source/Apple-Music-main.zip` | আপনার দেওয়া আসল zip (অপরিবর্তিত ব্যাকআপ) |

**অবস্থা:** সোর্স কোড সম্পূর্ণ, বিল্ড-যোগ্য নয় এখনই — নিচের ২ নম্বর কারণগুলো দেখুন।

## ২. যা এখনই আটকে আছে (পরে ঠিক করতে হবে)

1. **৪টা git submodule খালি** — zip-এ সাবমডিউলের ফাইল থাকে না:
   `core/`, `lyrics/`, `morideobfuscator/`, `IconPack/` (০ ফাইল)।
   বিল্ড করতে হলে: `git submodule update --init --recursive`
2. **Keystore repo-র ভেতরে** — `Koiverse.jks`, `Koiverse.jks.base64`, `app/persistent-debug.keystore`।
   পাবলিক করার আগে সরানো উচিত (নইলে যে কেউ আপনার নামে সাইন করা APK বানাতে পারবে)।
3. **Upstream-এর নিজস্ব সার্ভার/লিংক** — `DataServer.txt`, `ArchiveTuneKoiverseServer.txt`,
   `GATEKEEPER_ENABLED` + `gatekeeper_connection_blocked` স্ট্রিং (সব ভাষায়): অন্য কারো ডেটা সার্ভারের
   উপর নির্ভর করে, আর "official build" ভেরিফিকেশন আপনার ফর্কে কাজ করবে না।
4. **Upstream সোশ্যাল/ফান্ডিং** — `FUNDING.yml` (cognitiveshadows03 + koiiverse donate),
   `alex-james.vercel.app`, Discord লিংক README ও `OnboardingUseCases.kt`, `AboutViewModel.kt`-এ।

## ৩. ব্র্যান্ডিং কোথায় কোথায় আছে (বদলাতে হলে এই ফাইলগুলো)

| ফাইল | কী আছে |
|---|---|
| `app/src/main/res/values/app_name.xml` | `app_name` = Apple-Music (লঞ্চার নাম) |
| `app/src/debug/res/values/app_name.xml` | `Apple-Music Debug` |
| `app/build.gradle.kts` (লাইন ৬১–৬৯) | `namespace`, `applicationId`, `versionCode 550`, `versionName 5.5.0` |
| `app/src/main/kotlin/dev/citali/lunartune/**` | ৬৮৯টা ফাইলে প্যাকেজ নাম `dev.citali.lunartune` |
| `app/src/main/res/mipmap-*` | লঞ্চার আইকন (all densities + adaptive) |
| `assets/apple-music-app-icon.png`, `apple-music-app-icon.png` | README/store আইকন |
| `README.md`, `README_JA.md` | badge + লিংক সব `AlexJamesHQ/Apple-Music` |
| `fastlane/metadata/android/en-US/title.txt` | store নাম |
| `app/src/main/res/values*/strings.xml` | `gatekeeper_connection_blocked`-এ পুরনো URL |
| `app/src/main/res/xml-v25/shortcuts.xml`, `AndroidManifest.xml` | activity class/package নাম |
| `benchmark/build.gradle.kts` | namespace |

## ৪. পরে পাবলিশ করার ধাপ (আমি push করতে পারি না, কমান্ড আপনি চালাবেন)

```bash
# GitHub-এ আগে খালি repo বানান (README/gitignore ছাড়া), তারপর:
cd ~/Apple-Music
git remote add origin https://github.com/<username>/<repo>.git
git push -u origin main
```
টোকেন লাগলে: `git remote set-url origin https://<TOKEN>@github.com/<username>/<repo>.git`
(শেষে টোকেন revoke করে `set-url` আবার টোকেন ছাড়া করে দিন।)

**লাইসেন্স:** GPL-3.0 — ফর্ক পাবলিক করলে `LICENSE` ও upstream credit রাখতেই হবে (এখন আছে)।

## ৫. পরে শুধু বলুন

- "নাম বদলে X করো" / "package id বদলে com.x.y করো" → স্ক্রিপ্ট দিয়ে করে দেবো
- "আইকন নতুন বানাও" → আইকন জেনারেট করে mipmap-এ বসিয়ে দেবো
- "README আমার নামে সাজাও" / "keystore সরাও" / "submodule সেট করো" → করে দেবো

`tools/rebrand.sh` একটা ড্রাই-রান স্ক্রিপ্ট রেখেছি — কী কী বদলাবে আগে দেখায়, `APPLY=1` দিলে তখন বদলায়।

## ৬. শেষ পরিবর্তন (commit `3398a77`)

| কী | কোথায় | অবস্থা |
|---|---|---|
| **Lead Developer** = ΛLΞX JΛMΞS ᗪEV ([AlexJamesHQ](https://github.com/AlexJamesHQ)) | `AboutViewModel.kt` → `OwnerDisplayName` / `OwnerProfileUrl` / avatar + `README.md` Credits টেবিল | ✅ |
| **Team** = cognitiveshadows03 | `AboutViewModel.kt` → `collaborators` (আগের TherealCitali, ΛLΞX JΛMΞS বাদ) | ✅ |
| **Respecter** সেকশন | `AboutScreen.kt` থেকে সেকশন + `AboutUiModel.respecters` মডেল | ✅ বাদ |
| **Update Channel** লিংক (alex-james.vercel.app) | About-এর primaryLinks, onboarding-এর community action, README/README_JA badge + "Need Help" সেকশন | ✅ বাদ |
| credit রক্ষা | lrc.red + ArchiveTune credit এখন Legal Notice লেখায় (lrc.red-এর শর্ত ও GPL credit) | ✅ |
| avatar fallback | যার ছবি নেই, তার নামের প্রথম অক্ষর রঙিন গোলায় দেখাবে | ✅ |

**নাম বদলাতে চাইলে এক কমান্ড:**
```bash
cd ~/Apple-Music && ./tools/set-owner.sh "আপনার নাম" "https://github.com/আপনার-ইউজারনেম"
```
(দ্বিতীয় অংশ না দিলে প্রোফাইল লিংক থাকবে না।) তারপর `git commit -am "Set lead developer name"`।

**যা ইচ্ছাকৃতভাবে বদলাইনি:** Settings → Developer Options-এর *Update channel* (stable/canary) সেটিংটা রেখে দিয়েছি —
এটা কোডের updater-এর সাথে জড়ানো, সরালে আপডেট চেক ভাঙতে পারে। বললে ওটাও সরিয়ে দেবো।

## ৭. "Recent Commits" ও রিপো আপনার নামে (commit `73d62be`)

**১. কমিটের লেখক এখন আপনি।** ৬টা কমিটেরই author + committer:
`ΛLΞX JΛMΞS ᗪEV <169815417+AlexJamesHQ@users.noreply.github.com>` — GitHub-এ পুশ করলে কমিটগুলো
আপনার প্রোফাইলে (সবুজ বর্গে) দেখাবে, "Apple-Music <you@example.com>" নামে নয়।

**২. অ্যাপের ভেতরের ডেটাও আপনার রিপো থেকে আসবে:**

| জায়গা | কী বদলেছে |
|---|---|
| `UpdateScreen.kt` + `Updater.kt` → **Recent commits** | `api.github.com/repos/AlexJamesHQ/Apple-Music/commits`, nightly/canary + release চেকও একই রিপো |
| `AboutAttributionRepository.kt` | contributors/attribution commits API → `AlexJamesHQ/Apple-Music` |
| `AboutContributorsRepository.kt` | `GitHubOwner = "AlexJamesHQ"` |
| Discord RPC icons, Star dialog, onboarding, Together endpoint, lrc.red project URL | সব `AlexJamesHQ/Apple-Music` |
| `website/index.html`, `README.md`, `README_JA.md`, `PRIVACY.md`, issue templates | সব লিংক/ব্যাজ |
| `.github/FUNDING.yml` | শুধু `AlexJamesHQ` (upstream-এর ko-fi/donate সরানো) |

**৩. যা ইচ্ছাকৃতভাবে অপরিবর্তিত:** ৬২৫টা `.kt` ফাইলের মাথার `© cognitiveshadows03 — github.com/cognitiveshadows03`
নোটিশ (GPL §4–5 অনুযায়ী মোছা যায় না) — ওগুলো ফাংশনাল লিংক নয়, কপিরাইট নোটিশ।

**৪. remote:** `origin = https://github.com/AlexJamesHQ/Apple-Music.git` (সেট করা আছে, পুশ করা হয়নি)।

### ⚠️ পুশ করার আগে দুটো সতর্কতা

1. **`AlexJamesHQ/Apple-Music` রিপোতে এখন অন্য প্রজেক্ট আছে** (Vite/React ওয়েবসাইট — `App.tsx`, `package.json`, `src/`)।
   সরাসরি `git push` করলে rejected হবে; `--force` দিলে ওই ওয়েব প্রজেক্ট মুছে যাবে। নিরাপদ পথ:
   ```bash
   cd ~/Apple-Music
   git remote set-url origin https://github.com/AlexJamesHQ/Apple-Music-Android.git   # নতুন খালি রিপো
   git push -u origin main
   ```
2. **`AlexJamesHQ/canary` রিপো নেই** (404) — canary/nightly আপডেট চ্যানেল চালু রাখলে ওই রিপো বানাতে হবে,
   নয়তো Developer Options থেকে চ্যানেলটা বন্ধ/সরিয়ে দিতে হবে।

## ৮. About-এর লিংক: GitHub + নিজের ওয়েবসাইট (commit `fdb7a77`)

| স্লট | আগে | এখন |
|---|---|---|
| GitHub আইকন | `github.com/AlexJamesHQ/Apple-Music` | একই (রিপো লিংক) |
| ~~Telegram~~ → Website আইকন | `alex-james.vercel.app` | **`https://alexjameshq.github.io/Apple-Music/`** (`R.drawable.website`) |

- About স্ক্রিন: `AboutViewModel.kt` → `primaryLinks`
- Onboarding-এর "Stay connected" কার্ডেও Telegram-এর জায়গায় Website (`OnboardingUseCases.kt`, নতুন string: `onboarding_community_website_title/desc`)
- README হেডারে Website ব্যাজ, "Need Help" সেকশনে ওয়েবসাইট লিংক
- GitHub আইকনটা প্রোফাইলে (`github.com/AlexJamesHQ`) নিতে চাইলে এক লাইনের কাজ — বলুন।

## ৯. Settings/About/menu-র আইকন iOS স্টাইলে (commit `icon swap`)

**কীভাবে:** Apple-এর SF Symbols লাইসেন্সড, কপি করা যাবে না — তাই **Ionicons (MIT লাইসেন্স)**
ব্যবহার করেছি, যেগুলো iOS-স্টাইল লাইন আইকন। স্ট্রোক ওয়েট ৩২/৫১২ = ২৪dp-তে **১.৫dp**, অর্থাৎ
আগের আইকনের সমান ওজন, কিন্তু iOS-এর গোলাকার ক্যাপ/জয়েন।

| আইটেম | হিসাব |
|---|---|
| নতুন drawable | `app/src/main/res/drawable/ic_ios_*.xml` — **১২৯টা** |
| বদলানো কোড ফাইল | **৫৮টা** (Settings, About, overflow/song/artist/playlist menu) |
| revert | `./tools/ios_icons.py revert` |
| আবার apply | `./tools/ios_icons.py apply` |
| প্রিভিউ শিট | `tools/ios-icons/preview.html` (পুরনো → নতুন পাশাপাশি) |

**কোনগুলো বদলায়নি (ইচ্ছাকৃত):** ব্র্যান্ড/সোর্স আইকন (`discord`, `spotify_icon`, `github`,
`ic_source_*`, `lunartune_mark_tintable`) আর player screen-এর play/pause/skip (V2–V10-এর নিজস্ব আর্ট),
কারণ ওগুলোতে বদলালে মুভমেন্ট/স্টাইল নষ্ট হতে পারে। বললে ওইগুলোও করা যাবে।

**নতুন আইকন যোগ করতে:** `tools/ios_icons.py`-তে `MAPPING`-এ `"আপনার_নাম": "ionicon-name-outline"`
যোগ করে `generate` → `apply`।

## ১০. Volume আইকনও iOS স্টাইলে (app-wide)

`volume_up` / `volume_off` শুধু সেটিংসে নয়, player-এর ভেতরেও (Apple Music player, Lyrics screen,
PlayerComponents, Home-এর quick picks) ব্যবহার হচ্ছিল। তাই:
```bash
./tools/ios_icons.py apply --global volume_up volume_off      # app-wide, শুধু এই আইকনগুলো
./tools/ios_icons.py revert --global volume_up volume_off     # ফেরানো
```
- বদলানো ফাইল: `AppleMusicPlayer.kt`, `LyricsScreen.kt`, `PlayerComponents.kt`,
  `HomeAppleMusicQuickPicks.kt`, `HomeScreenComponents.kt`
- নতুন drawable: `ic_ios_volume_up` (volume-high), `ic_ios_volume_off` / `ic_ios_volume_mute` (volume-mute),
  `ic_ios_volume_down` (volume-low), `ic_ios_volume_medium` (volume-medium) — পরে দরকার হলে তৈরি
- তুলনা: `tools/ios-icons/volume-preview.png`, সব আইকনের শিট: `tools/ios-icons/preview.html`

## ১১. GitHub Actions: push → APK → public release (স্বয়ংক্রিয়)

- `.github/workflows/build.yml` **সম্পূর্ণ নতুন** — upstream-এর Telegram/Discord/reproducibility/
  iconpack-pin/notify workflows সব সরানো (তারা secret ছাড়া fail করত)।
- matrix: `gms-mobile-universal`, `gms-mobile-arm64`, `gms-mobile-armeabi`,
  `gms-tv-universal`, `foss-mobile-universal`
- signing: Gradle নিজেই করে — `app/keystore/release.keystore` + `STORE_PASSWORD`/`KEY_ALIAS`/`KEY_PASSWORD`
- `main` push → **nightly** pre-release · `v*` tag → **stable** release (APK নাম আপডেটারের সাথে মিলিয়ে)
- committ করা keystore (`Koiverse.jks`, `Koiverse.jks.base64`, `persistent-debug.keystore`) সরানো,
  `.gitignore`-এ `*.jks` / `*.keystore` / `app/keystore/` যোগ
- নতুন signing key: `~/Apple-Music-signing/` (রিপোর বাইরে) — বিস্তারিত `SETUP-GITHUB.md`-তে

## ১২. লাইভ অবস্থা — push ✅ build ✅ release ✅

| কী | মান |
|---|---|
| রিপো | `github.com/AlexJamesHQ/Apple-Music-main` (public) |
| version | **2.0** (versionCode 200) |
| build matrix | `gms-mobile-universal`, `foss-mobile-universal` |
| nightly | `releases/tag/nightly` → `app-gms-mobile-universal-nightly.apk` (19.6 MB), `app-foss-mobile-universal-nightly.apk` (18.5 MB) |
| signing | আপনার keystore, SHA-256 `B3:BF:3B:…:3B:BC` — APK-তে সার্টিফিকেট মিলিয়ে যাচাই করা |
| secrets | `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` (API দিয়ে বসানো) |

**যে দুটো ভুল হয়েছিল ও ঠিক হয়েছে:** (১) zip থেকে আসায় submodule gitlink হারানো → `tools/pin-submodules.sh`,
(২) `const val OwnerProfileUrl: String?` কম্পাইল এরর → `val`। আর `git commit -a` gitlink মুছে দেয় — সাবধান।

## ১৩. নিজের app identity + version-নামের ফাইল

| কী | আগে | এখন |
|---|---|---|
| applicationId | `dev.citali.lunartune` (upstream-এর সাথে একই) | **`com.alexjames.lunartune`** |
| release asset | `app-gms-mobile-universal-release.apk` | **`Apple-Music-2.0-gms-mobile-universal-release.apk`** |
| nightly asset | `app-...-nightly.apk` | **`Apple-Music-2.0-...-nightly.apk`** |
| Actions artifact | `apk-gms-mobile-universal` | `Apple-Music-2.0-gms-mobile-universal` |

- **অন্য কারো Apple-Music-এর সাথে আর সংঘর্ষ হবে না**: প্যাকেজ আইডি আলাদা, তাই ওটা ইনস্টল থাকলেও
  আমাদের APK পাশাপাশি ইনস্টল হয় — "App not installed"/আপডেট প্রম্পট আসে না, আর ওই অ্যাপও আমাদের
  APK-কে নিজের আপডেট ভাবে না। (namespace `dev.citali.lunartune`-ই আছে — শুধু প্যাকেজ আইডি আলাদা,
  তাই কোড/আর-ক্লাস অপরিবর্তিত।)
- **Updater ঠিক আছে**: `Updater.kt` এখন suffix দিয়ে asset মেলায় (`-gms-mobile-universal-release.apk`),
  তাই সামনের যেকোনো version-নাম কাজ করবে। `toolbar shortcuts`-এর targetPackage-ও নতুন আইডিতে বদলানো।
- পুরনো নামের ৪টা asset (v2.0 ও nightly) ডিলিট করা হয়েছে; এখন দুই রিলিজেই শুধু version-নামের ফাইল।
- ট্যাগ `v2.0` নতুন কমিটে সরানো হয়েছে (একই version, নতুন প্যাকেজ আইডি)।

## ১৪. ArchiveTune আইকন + Apple Music লঞ্চার আইকন

| কী | বিস্তারিত |
|---|---|
| আইকন সেট | **১৬৭টা drawable** `rukamori/ArchiveTune` থেকে নামিয়ে বসানো (একই বংশধর, তাই নামগুলো হুবহু মিলে গেছে) — Settings, search bar, player, menu সব |
| iOS সেট | `ic_ios_*` ১৩২টা ফাইল ও কোড-রেফারেন্স সরানো (`tools/ios_icons.py revert`), এখন আর নেই |
| অ্যাপ আইকন | `tools/appicon/apple-music.svg` (Drive থেকে) → legacy ৪৮–১৯২px, round (circle-clipped), adaptive background/foreground/monochrome ১০৮–৪৩২px — সব密度 |
| README/store আইকন | `assets/apple-music-app-icon.png`, `fastlane/.../icon.png` নতুন আইকনে |
| রিলিজ | `Apple-Music-2.0-*.apk` পুনরায় বিল্ড হয়েছে; APK-র ভেতরের ১৯২px launcher icon যাচাই — Apple Music squircle ✔ |

**আপডেট প্রম্পট প্রসঙ্গে:** প্যাকেজ আইডি `com.alexjames.lunartune` — upstream `dev.citali.lunartune` থেকে সম্পূর্ণ আলাদা,
তাই (ক) ওটা ইনস্টল থাকলেও আমাদের APK পাশাপাশি বসবে, (খ) একটার আপডেট প্রম্পট অন্যটায় আসবে না।
আমাদের apdater শুধু `AlexJamesHQ/Apple-Music-main`-এর release দেখে; ইনস্টল করা 2.0 = রিলিজ 2.0, তাই কোনো
"আপডেট আছে" দেখাবে না। (পুরনো Apple-Music অ্যাপটা নিজে অবশ্য cognitiveshadows03-এর আপডেট চাইতে পারে — ওটা ওই অ্যাপের ব্যাপার।)

