# LunarTune — ওয়ার্কস্পেস নোট (পরে পরিবর্তনের জন্য প্রস্তুত)

## ১. এখন কোথায় কী আছে

| জায়গা | কী |
|---|---|
| `~/LunarTune/` | পুরো প্রজেক্ট (git repo, `main` ব্রাঞ্চ, ১টা commit: `Initial import`) |
| `~/LunarTune/app/` | মূল Android অ্যাপ — ৬৫০টা `.kt` ফাইল |
| `~/LunarTune/.github/` | workflows (build, release, notify_telegram), issue templates, FUNDING |
| `~/LunarTune/fastlane/` | store metadata + স্ক্রিনশট + `title.txt` (LunarTune) |
| `~/LunarTune/assets/` | অ্যাপ আইকন (`lunartune-app-icon.png`), ব্যাজ |
| `~/_source/LunarTune-main.zip` | আপনার দেওয়া আসল zip (অপরিবর্তিত ব্যাকআপ) |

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
   `t.me/LunarTuneGC`, Discord লিংক README ও `OnboardingUseCases.kt`, `AboutViewModel.kt`-এ।

## ৩. ব্র্যান্ডিং কোথায় কোথায় আছে (বদলাতে হলে এই ফাইলগুলো)

| ফাইল | কী আছে |
|---|---|
| `app/src/main/res/values/app_name.xml` | `app_name` = LunarTune (লঞ্চার নাম) |
| `app/src/debug/res/values/app_name.xml` | `LunarTune Debug` |
| `app/build.gradle.kts` (লাইন ৬১–৬৯) | `namespace`, `applicationId`, `versionCode 550`, `versionName 5.5.0` |
| `app/src/main/kotlin/dev/citali/lunartune/**` | ৬৮৯টা ফাইলে প্যাকেজ নাম `dev.citali.lunartune` |
| `app/src/main/res/mipmap-*` | লঞ্চার আইকন (all densities + adaptive) |
| `assets/lunartune-app-icon.png`, `lunartune-icon-rounded.png` | README/store আইকন |
| `README.md`, `README_JA.md` | badge + লিংক সব `cognitiveshadows03/LunarTune` |
| `fastlane/metadata/android/en-US/title.txt` | store নাম |
| `app/src/main/res/values*/strings.xml` | `gatekeeper_connection_blocked`-এ পুরনো URL |
| `app/src/main/res/xml-v25/shortcuts.xml`, `AndroidManifest.xml` | activity class/package নাম |
| `benchmark/build.gradle.kts` | namespace |

## ৪. পরে পাবলিশ করার ধাপ (আমি push করতে পারি না, কমান্ড আপনি চালাবেন)

```bash
# GitHub-এ আগে খালি repo বানান (README/gitignore ছাড়া), তারপর:
cd ~/LunarTune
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
| **Update Channel** লিংক (t.me/LunarTuneGC) | About-এর primaryLinks, onboarding-এর community action, README/README_JA badge + "Need Help" সেকশন | ✅ বাদ |
| credit রক্ষা | lrc.red + ArchiveTune credit এখন Legal Notice লেখায় (lrc.red-এর শর্ত ও GPL credit) | ✅ |
| avatar fallback | যার ছবি নেই, তার নামের প্রথম অক্ষর রঙিন গোলায় দেখাবে | ✅ |

**নাম বদলাতে চাইলে এক কমান্ড:**
```bash
cd ~/LunarTune && ./tools/set-owner.sh "আপনার নাম" "https://github.com/আপনার-ইউজারনেম"
```
(দ্বিতীয় অংশ না দিলে প্রোফাইল লিংক থাকবে না।) তারপর `git commit -am "Set lead developer name"`।

**যা ইচ্ছাকৃতভাবে বদলাইনি:** Settings → Developer Options-এর *Update channel* (stable/canary) সেটিংটা রেখে দিয়েছি —
এটা কোডের updater-এর সাথে জড়ানো, সরালে আপডেট চেক ভাঙতে পারে। বললে ওটাও সরিয়ে দেবো।
