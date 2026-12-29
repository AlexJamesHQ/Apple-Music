<p align="center">
  <img src="docs/assets/og-image.png" alt="Apple Music — YouTube Music, without the ads." />
</p>

<div align="center">

  <sub>Apple Music is a free and open-source YouTube Music client for Android — no ads, no tracking. Still in development, so expect some rough edges.</sub>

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
> Apple-Music is a Custom Vibecoded(currently) fork of Archivetune

> [!TIP]
> Working on the code — human or AI agent? Read **[AGENTS.md](AGENTS.md)** for the build
> command, release flow, branding rules and a feature → file index, then
> **[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)** for how the modules fit together.



---

> [!IMPORTANT]  
> **Geographic Availability:** If YouTube Music is not supported in your region, a VPN or proxy set to a supported region is required for initial data fetching.

---

## 📸 Showcase

<div align="center">

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_1.jpg" alt="Home" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_2.jpg" alt="Player" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_3.jpg" alt="Live Lyrics" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_4.jpg" alt="Library" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_5.jpg" alt="Search" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_6.jpg" alt="Replay" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_7.jpg" alt="Playlist" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_8.jpg" alt="Album" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_9.jpg" alt="Year in Music" width="30%" />

</div>

---

## ✨ Features

<div align="center">

<table>
  <tr>
    <td width="50%" valign="top">
      <div align="left">
        <h3>Playback</h3>
        <ul>
          <li>Multiple account support with quick switching</li>
          <li>Ad-free playback with background listening</li>
          <li>Your playlists, liked songs, and subscriptions appear after sign-in</li>
          <li>Support local file and local song playback
          <li>Fast startup and lightweight performance</li>
          <li>Built for a private, uninterrupted listening experience</li>
        </ul>
      </div>
    </td>
    <td width="50%" valign="top">
      <div align="left">
        <h3>Audio</h3>
        <ul>
          <li>EBU R128 loudness normalization</li>
          <li>Tempo, pitch, and playback speed controls</li>
          <li>Crossfade between tracks</li>
          <li>System equalizer and spatial audio integration</li>
        </ul>
      </div>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <div align="left">
        <h3>Lyrics &amp; Discovery</h3>
        <ul>
          <li>Live synced lyrics</li>
          <li>Lyrics translation, AI Lyrics translation and romanization</li>
          <li>Music recognition for songs around you</li>
          <li>Listening statistics whenever you want them</li>
        </ul>
      </div>
    </td>
    <td width="50%" valign="top">
      <div align="left">
        <h3>Sync &amp; Social</h3>
        <ul>
          <li>Import playlist from spotify</li>
          <li>YouTube Music account integration</li>
          <li>Last.fm scrobbling</li>
          <li>ListenBrainz history sync</li>
          <li>Discord rich presence support</li>
        </ul>
      </div>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <div align="left">
        <h3>Interface</h3>
        <ul>
          <li>Material 3 design language</li>
          <li>Album-art powered dynamic colors</li>
          <li>Up to 9 different player styles</li>
          <li>Up to 8 different player background styles</li>
          <li>Responsive layouts for different screen sizes</li>
          <li>Clean browsing, player, artist, album, and lyrics views</li>
        </ul>
      </div>
    </td>
    <td width="50%" valign="top">
      <div align="left">
        <h3>Customization</h3>
        <ul>
          <li>Deep playback and interface settings</li>
          <li>Dynamic color theming options</li>
          <li>Gesture customization</li>
          <li>Animation and layout tuning</li>
          <li>Flexible controls to shape the app around your workflow</li>
        </ul>
      </div>
    </td>
  </tr>
</table>

</div>

---

## ❓ Need Help or Have Questions?
No chat channel is run for this fork. Please use
[GitHub Issues](https://github.com/AlexJamesHQ/Apple-Music/issues) for bugs and questions,
or reach the maintainer through [the project website](https://alexjameshq.github.io/Apple-Music/).

---

### 🛠️ Development & Engineering
Interested in building the project or contributing? Apple-Music is built on a high-performance Kotlin stack.
<a href="CONTRIBUTING.md"><b>Read the Build & Contribution Guide →</b></a>

---

### 👤 Credits

| Role | Name |
|---|---|
| **Lead Developer** | [ΛLΞX JΛMΞS ᗪEV](https://github.com/AlexJamesHQ) |
| **Team** | [cognitiveshadows03](https://github.com/cognitiveshadows03) |

### Open-Source Acknowledgments

Apple-Music is made possible by the work of many open-source projects and communities:
- **ArchiveTune** by [Rukamori](https://github.com/rukamori/ArchiveTune) for base framework.
- **Vivi Music** by [vivizzz007](https://github.com/vivizzz007/vivi-music) for Dolby and Dirac equalizer presets
- **Metrolist** by [Mostafa Alagamy](https://github.com/mostafaalagamy/Metrolist) for Playback client fallback order.
- **Mochy Music** by [realidkroo](https://github.com/realidkroo/Mochy-Music) for profile screen inspiration.
- **SimpMusic** by [maxrave-dev](https://github.com/maxrave-dev/SimpMusic) for the lyrics API provider.
- **Monochrome** by [monochrome-music](https://github.com/monochrome-music/monochrome) for the lossless FLAC streaming source.
- [BetterLyrics](https://better-lyrics.boidu.dev/) for word-by-word lyrics, unison and artwork provider support.
- [Material Color Utilities](https://github.com/material-foundation/material-color-utilities)
- [Read You](https://github.com/Ashinch/ReadYou) and [Seal](https://github.com/JunkFood02/Seal) for UI component inspiration.
- Translators, beta testers, contributors, and community members who continue to support the project.

### Data Sources

Apple-Music shows third-party data in a few places. Each source is credited here and in the app's About screen, as their terms require:

- **Lyrics** are provided by [lrc.red](https://lrc.red), a free community lyrics service. Its API is used under the [lrc.red terms](https://lrc.red/api) — requests identify Apple-Music in their User-Agent, and lrc.red is credited wherever its lyrics are shown.

---

## ⚖️ Legal Disclaimer

Apple-Music is an independent third-party client. It does not host any content — all music content is provided by third-party sources through YouTube Music and the optional Monochrome lossless streaming source.
- Not affiliated with Google LLC or YouTube.
- Does not bypass YouTube's technical protections.
- The optional Monochrome source connects to a user-configured third-party service at the user's own risk; Apple-Music ships no content and is unaffiliated with it.
- Users are encouraged to support artists by purchasing music via official channels.

Please respect copyright laws and support official artists and distributors.

## ⚖️ License, Copyright, and Trademark Notice

Apple-Music is licensed under the **GNU General Public License v3.0 (GPLv3)**.

You may copy, modify, and redistribute the source code, including commercially, provided that you comply with the GPLv3. This includes preserving applicable copyright and license notices, clearly identifying modified versions, and providing the corresponding source code when required.

Copyright © cognitiveshadows03 and the Apple-Music contributors for their respective original contributions.

The **Apple-Music™** name, logo, application icon, and official branding are not licensed under the GPLv3. Unofficial forks must not present themselves as official Apple-Music releases or imply endorsement by the Apple-Music maintainers.

See the [`LICENSE`](LICENSE) file for the complete GPLv3 terms.


---

<div align="center">
 <p>
 <b>If Apple-Music Improved your music experience, please consider giving us a ⭐</b></p>
  <br />
