<p align="center">
  <img src="docs/assets/og-image.png" alt="Apple Music — YouTube Music, without the ads." />
</p>

<div align="center">

  <sub>Apple Music হলো Android-এর জন্য একটি ফ্রি ও ওপেন-সোর্স YouTube Music ক্লায়েন্ট — বিজ্ঞাপন নেই, ট্র্যাকিং নেই। এখনো ডেভেলপমেন্টে আছে, তাই কিছু জায়গায় এখনো খসখসে লাগতে পারে।</sub>

  <div style="display: flex; gap: 0.5rem; align-items: center; justify-content: center; flex-wrap: wrap; margin: 14px 0;">
    <a href="https://github.com/AlexJamesHQ/Apple-Music/releases"><img src="https://shieldcn.dev/github/downloads/AlexJamesHQ/Apple-Music.svg?mode=dark&radius=999&font=geist&split=true&height=28&fontSize=13&labelColor=1e1e2e&labelTextColor=ffffff&color=313244&valueColor=ffffff&logoColor=fab387" alt="Downloads" /></a>
    <a href="https://github.com/AlexJamesHQ/Apple-Music/stargazers"><img src="https://shieldcn.dev/github/stars/AlexJamesHQ/Apple-Music.svg?mode=dark&radius=999&font=geist&split=true&height=28&fontSize=13&labelColor=1e1e2e&labelTextColor=ffffff&color=313244&valueColor=ffffff&logoColor=f9e2af" alt="Stars" /></a>
    <a href="https://github.com/AlexJamesHQ/Apple-Music/releases"><img src="https://shieldcn.dev/badge/Android-8.0%2B-313244.svg?mode=dark&radius=999&font=geist&split=true&height=28&fontSize=13&labelColor=1e1e2e&labelTextColor=ffffff&color=313244&valueColor=ffffff&logo=android&logoColor=94e2d5" alt="Android 8.0+" /></a>
    <a href="https://github.com/AlexJamesHQ/Apple-Music/releases"><img src="https://shieldcn.dev/badge/Version-2.5-313244.svg?mode=dark&radius=999&font=geist&split=true&height=28&fontSize=13&labelColor=1e1e2e&labelTextColor=ffffff&color=313244&valueColor=ffffff&logoColor=a6e3a1" alt="Version 2.5" /></a>
    <a href="https://github.com/AlexJamesHQ/Apple-Music/issues/new/choose"><img src="https://shieldcn.dev/badge/Report_an_issue-313244.svg?mode=dark&radius=999&font=geist&split=true&height=28&fontSize=13&labelColor=1e1e2e&labelTextColor=ffffff&color=313244&valueColor=ffffff&logo=github&logoColor=ffffff" alt="Report an issue" /></a>
    <a href="https://alexjameshq.github.io/Apple-Music/"><img src="https://shieldcn.dev/badge/Website-Open-313244.svg?mode=dark&radius=999&font=geist&split=true&height=28&fontSize=13&labelColor=1e1e2e&labelTextColor=ffffff&color=313244&valueColor=ffffff&logo=googlechrome&logoColor=58a6ff" alt="Website" /></a>
  </div>

  <sub><a href="README.md">🇺🇸 English</a> · <a href="README_BN.md">🇧🇩 বাংলা</a> · <a href="README_JA.md">🇯🇵 日本語</a></sub>

</div>

<hr />

> [!NOTE]  
> Apple-Music হলো Archivetune-এর একটি কাস্টম (বর্তমানে ভাইব-কোড করা) ফর্ক।

> [!TIP]
> কোড নিয়ে কাজ করছেন — মানুষ হোন বা AI এজেন্ট? বিল্ড কমান্ড, রিলিজ প্রক্রিয়া, ব্র্যান্ডিং
> নিয়ম আর ফিচার → ফাইল তালিকার জন্য পড়ুন **[AGENTS.md](AGENTS.md)**; তারপর মডিউলগুলো
> কীভাবে একসাথে বসে সেটার জন্য **[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)**।

---

> [!IMPORTANT]  
> **ভৌগোলিক প্রাপ্যতা:** আপনার অঞ্চলে YouTube Music সমর্থিত না হলে, প্রথমবার ডেটা আনতে সমর্থিত অঞ্চলের VPN বা প্রক্সি ব্যবহার করতে হবে।

---

## 📸 স্ক্রিনশট

<div align="center">

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_1.jpg" alt="হোম" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_2.jpg" alt="প্লেয়ার" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_3.jpg" alt="লাইভ লিরিক্স" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_4.jpg" alt="লাইব্রেরি" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_5.jpg" alt="সার্চ" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_6.jpg" alt="রিপ্লে" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_7.jpg" alt="প্লেলিস্ট" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_8.jpg" alt="অ্যালবাম" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_9.jpg" alt="বছরের গান" width="30%" />

</div>

---

## ✨ ফিচার

<div align="center">

<table>
  <tr>
    <td width="50%" valign="top">
      <div align="left">
        <h3>প্লেব্যাক</h3>
        <ul>
          <li>একাধিক অ্যাকাউন্ট, দ্রুত বদলানো যায়</li>
          <li>বিজ্ঞাপন ছাড়া প্লেব্যাক, ব্যাকগ্রাউন্ডে শোনা</li>
          <li>সাইন-ইনের পর আপনার প্লেলিস্ট, পছন্দের গান আর সাবস্ক্রিপশন দেখা যায়</li>
          <li>লোকাল ফাইল ও লোকাল গান চালানোর সুবিধা</li>
          <li>দ্রুত চালু হয়, হালকা</li>
          <li>ব্যক্তিগত ও নিরবচ্ছিন্ন শোনার অভিজ্ঞতার জন্য তৈরি</li>
        </ul>
      </div>
    </td>
    <td width="50%" valign="top">
      <div align="left">
        <h3>অডিও</h3>
        <ul>
          <li>EBU R128 লাউডনেস নরমালাইজেশন</li>
          <li>টেম্পো, পিচ ও প্লেব্যাক স্পিড নিয়ন্ত্রণ</li>
          <li>গানের মাঝে ক্রসফেড</li>
          <li>সিস্টেম ইকুয়ালাইজার ও স্পেসিয়াল অডিও</li>
        </ul>
      </div>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <div align="left">
        <h3>লিরিক্স ও আবিষ্কার</h3>
        <ul>
          <li>লাইভ সিঙ্ক করা লিরিক্স</li>
          <li>লিরিক্স অনুবাদ, AI অনুবাদ ও রোমানাইজেশন</li>
          <li>আশেপাশে বাজছে এমন গান চিনে নেওয়া</li>
          <li>যখন খুশি শোনার পরিসংখ্যান</li>
        </ul>
      </div>
    </td>
    <td width="50%" valign="top">
      <div align="left">
        <h3>সিঙ্ক ও সোশ্যাল</h3>
        <ul>
          <li>Spotify থেকে প্লেলিস্ট ইমপোর্ট</li>
          <li>YouTube Music অ্যাকাউন্ট ইন্টিগ্রেশন</li>
          <li>Last.fm স্ক্রবলিং</li>
          <li>ListenBrainz হিস্ট্রি সিঙ্ক</li>
          <li>Discord rich presence</li>
        </ul>
      </div>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <div align="left">
        <h3>ইন্টারফেস</h3>
        <ul>
          <li>Material 3 ডিজাইন</li>
          <li>অ্যালবাম আর্ট থেকে নেওয়া ডায়নামিক রঙ</li>
          <li>৯টি পর্যন্ত আলাদা প্লেয়ার স্টাইল</li>
          <li>৮টি পর্যন্ত আলাদা প্লেয়ার ব্যাকগ্রাউন্ড স্টাইল</li>
          <li>নানা স্ক্রিন সাইজের জন্য রেসপন্সিভ লেআউট</li>
          <li>পরিষ্কার ব্রাউজ, প্লেয়ার, শিল্পী, অ্যালবাম ও লিরিক্স ভিউ</li>
        </ul>
      </div>
    </td>
    <td width="50%" valign="top">
      <div align="left">
        <h3>কাস্টমাইজেশন</h3>
        <ul>
          <li>গভীর প্লেব্যাক ও ইন্টারফেস সেটিংস</li>
          <li>ডায়নামিক কালার থিমের অপশন</li>
          <li>জেসচার কাস্টমাইজ</li>
          <li>অ্যানিমেশন ও লেআউট টিউনিং</li>
          <li>নিজের মতো চালাতে নমনীয় কন্ট্রোল</li>
        </ul>
      </div>
    </td>
  </tr>
</table>

</div>

---

## ❓ সাহায্য বা প্রশ্ন আছে?
এই ফর্কের জন্য কোনো চ্যাট চ্যানেল চালানো হয় না। বাগ ও প্রশ্নের জন্য
[GitHub Issues](https://github.com/AlexJamesHQ/Apple-Music/issues) ব্যবহার করুন,
অথবা [প্রজেক্টের ওয়েবসাইট](https://alexjameshq.github.io/Apple-Music/) দিয়ে
মেইনটেইনারের সাথে যোগাযোগ করুন।

---

### 🛠️ ডেভেলপমেন্ট ও ইঞ্জিনিয়ারিং
প্রজেক্টটি নিজে বিল্ড করতে বা কনট্রিবিউট করতে চান? Apple-Music তৈরি এক উচ্চ-পারফরম্যান্স Kotlin স্ট্যাকের উপর।
<a href="CONTRIBUTING.md"><b>বিল্ড ও কনট্রিবিউশন গাইড পড়ুন →</b></a>

---

### 👤 কৃতজ্ঞতা

| ভূমিকা | নাম |
|---|---|
| **লিড ডেভেলপার** | [ΛLΞX JΛMΞS ᗪEV](https://github.com/AlexJamesHQ) |
| **টিম** | [cognitiveshadows03](https://github.com/cognitiveshadows03) |

### ওপেন-সোর্স কৃতজ্ঞতা

Apple-Music সম্ভব হয়েছে অনেক ওপেন-সোর্স প্রজেক্ট ও কমিউনিটির কাজে:
- **ArchiveTune** — [Rukamori](https://github.com/rukamori/ArchiveTune), বেস ফ্রেমওয়ার্কের জন্য।
- **Vivi Music** — [vivizzz007](https://github.com/vivizzz007/vivi-music), Dolby ও Dirac ইকুয়ালাইজার প্রিসেটের জন্য।
- **Metrolist** — [Mostafa Alagamy](https://github.com/mostafaalagamy/Metrolist), প্লেব্যাক ক্লায়েন্ট ফলব্যাক অর্ডারের জন্য।
- **Mochy Music** — [realidkroo](https://github.com/realidkroo/Mochy-Music), প্রোফাইল স্ক্রিনের অনুপ্রেরণার জন্য।
- **SimpMusic** — [maxrave-dev](https://github.com/maxrave-dev/SimpMusic), লিরিক্স API প্রোভাইডারের জন্য।
- **Monochrome** — [monochrome-music](https://github.com/monochrome-music/monochrome), লসলেস FLAC স্ট্রিমিং সোর্সের জন্য।
- [BetterLyrics](https://better-lyrics.boidu.dev/) — শব্দে-শব্দে লিরিক্স, unison ও আর্টওয়ার্ক সাপোর্টের জন্য।
- [Material Color Utilities](https://github.com/material-foundation/material-color-utilities)
- [Read You](https://github.com/Ashinch/ReadYou) ও [Seal](https://github.com/JunkFood02/Seal) — UI কম্পোনেন্টের অনুপ্রেরণার জন্য।
- অনুবাদক, বিটা টেস্টার, কনট্রিবিউটর ও কমিউনিটির সদস্যরা, যাঁরা প্রজেক্টটিকে এগিয়ে নিচ্ছেন।

### ডেটার উৎস

Apple-Music কয়েক জায়গায় তৃতীয় পক্ষের ডেটা দেখায়। প্রতিটি উৎসের কথা এখানে এবং অ্যাপের About স্ক্রিনে লেখা আছে,যেমন তাদের শর্তে বলা আছে:

- **লিরিক্স** আসে [lrc.red](https://lrc.red) থেকে, একটি ফ্রি কমিউনিটি লিরিক্স সার্ভিস। এর API ব্যবহার করা হয় [lrc.red-এর শর্ত](https://lrc.red/api) মেনে — অনুরোধে User-Agent-এ Apple-Music লেখা থাকে, আর যেখানে লিরিক্স দেখানো হয় সেখানে lrc.red-কে কৃতিত্ব দেওয়া হয়।

---

## ⚖️ আইনি দাবিত্যাগ

Apple-Music একটি স্বতন্ত্র তৃতীয়-পক্ষ ক্লায়েন্ট। এটি কোনো কনটেন্ট হোস্ট করে না — সব গানের কনটেন্ট আসে তৃতীয় পক্ষের উৎস থেকে, YouTube Music এবং ঐচ্ছিক Monochrome লসলেস স্ট্রিমিং সোর্সের মাধ্যমে।
- Google LLC বা YouTube-এর সাথে কোনো সম্পর্ক নেই।
- YouTube-এর কারিগরি সুরক্ষা ভাঙা হয় না।
- ঐচ্ছিক Monochrome সোর্স ব্যবহারকারীর নিজের কনফিগার করা তৃতীয়-পক্ষ সার্ভিসে যুক্ত হয়, সম্পূর্ণ নিজের ঝুঁকিতে; Apple-Music কোনো কনটেন্ট দেয় না এবং ওই সার্ভিসের সাথে সম্পর্কিত নয়।
- ব্যবহারকারীদের অনুরোধ করা হচ্ছে — অফিশিয়াল চ্যানেল থেকে গান কিনে শিল্পীদের সমর্থন করুন।

কপিরাইট আইন মানুন এবং অফিশিয়াল শিল্পী ও পরিবেশকদের সমর্থন করুন।

## ⚖️ লাইসেন্স, কপিরাইট ও ট্রেডমার্ক নোটিশ

Apple-Music **GNU General Public License v3.0 (GPLv3)**-এর অধীনে লাইসেন্সকৃত।

আপনি সোর্স কোড কপি, পরিবর্তন ও পুনর্বিতরণ করতে পারেন — বাণিজ্যিকভাবেও — শর্ত হলো GPLv3 মেনে চলা। এর মধ্যে প্রযোজ্য কপিরাইট ও লাইসেন্স নোটিশ সংরক্ষণ, পরিবর্তিত সংস্করণ স্পষ্টভাবে চিহ্নিত করা এবং প্রয়োজনে সংশ্লিষ্ট সোর্স কোড দেওয়া অন্তর্ভুক্ত।

কপিরাইট © cognitiveshadows03 এবং Apple-Music কনট্রিবিউটরদের নিজ নিজ অবদানের জন্য।

**Apple-Music™** নাম, লোগো, অ্যাপ আইকন ও অফিশিয়াল ব্র্যান্ডিং GPLv3-এর অধীনে লাইসেন্সকৃত নয়। আনঅফিশিয়াল ফর্ক নিজেদের অফিশিয়াল Apple-Music রিলিজ হিসেবে উপস্থাপন করতে পারবে না, বা Apple-Music মেইনটেইনারদের সমর্থন আছে এমন ইঙ্গিত দিতে পারবে না।

সম্পূর্ণ GPLv3 শর্তের জন্য দেখুন [`LICENSE`](LICENSE) ফাইলটি।

---

<div align="center">
 <p>
 <b>Apple-Music আপনার গানের অভিজ্ঞতা ভালো করে থাকলে, একটা ⭐ দেওয়ার কথা ভাবুন</b></p>
  <br />
</div>
