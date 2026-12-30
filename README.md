<p align="center">
  <img src="docs/assets/og-image.png" alt="Apple Music" width="100%">
</p>

<p align="center">
  <a href="https://github.com/AlexJamesHQ/Apple-Music/stargazers"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/tonal/badge-stars-dark.svg"><img src="docs/assets/tonal/badge-stars-light.svg" height="24" alt="Stars"></picture></a>
  <a href="https://github.com/AlexJamesHQ/Apple-Music/releases"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/tonal/badge-downloads-dark.svg"><img src="docs/assets/tonal/badge-downloads-light.svg" height="24" alt="Downloads"></picture></a>
  <a href="https://github.com/AlexJamesHQ/Apple-Music"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/tonal/badge-android-dark.svg"><img src="docs/assets/tonal/badge-android-light.svg" height="24" alt="Android 8.0+"></picture></a>
</p>

<p align="center">
  Apple Music for Android — a clean, ad-free player with YouTube-powered search and playlists,<br>
  synced lyrics, sleep timer and a Material 3 UI.<br>
  <strong>GMS build · GPL-3.0 · Android 8.0+</strong>
</p>

<p align="center">
  <a href="https://github.com/AlexJamesHQ/Apple-Music/releases"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/tonal/badge-downloads-dark.svg"><img src="docs/assets/tonal/badge-downloads-light.svg" height="28" alt="Downloads"></picture></a>
  <a href="https://github.com/AlexJamesHQ/Apple-Music/stargazers"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/tonal/badge-stars-dark.svg"><img src="docs/assets/tonal/badge-stars-light.svg" height="28" alt="Stars"></picture></a>
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/tonal/badge-android-dark.svg"><img src="docs/assets/tonal/badge-android-light.svg" height="28" alt="Android 8.0+"></picture>
  <a href="https://github.com/AlexJamesHQ/Apple-Music/releases"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/tonal/badge-version-dark.svg"><img src="docs/assets/tonal/badge-version-light.svg" height="28" alt="Version v2.5"></picture></a>
  <a href="https://github.com/AlexJamesHQ/Apple-Music/issues"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/tonal/badge-issue-dark.svg"><img src="docs/assets/tonal/badge-issue-light.svg" height="28" alt="Report an issue"></picture></a>
  <a href="https://alexjameshq.github.io/Apple-Music/"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/tonal/badge-website-dark.svg"><img src="docs/assets/tonal/badge-website-light.svg" height="28" alt="Website"></picture></a>
</p>

<p align="center">
  <a href="https://rookieenough.github.io/Orion-Data/app/?id=apple-music"><img src="https://raw.githubusercontent.com/RookieEnough/Orion-Store/main/assets/orion-badge.png" height="54" alt="Get it on Orion Store"></a>
</p>

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/tonal/lang-tonal-en-dark-on.svg"><img src="docs/assets/tonal/lang-tonal-en-light-on.svg" height="40" alt="English"></picture>
  <a href="README_BN.md"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/tonal/lang-tonal-bn-dark-off.svg"><img src="docs/assets/tonal/lang-tonal-bn-light-off.svg" height="40" alt="বাংলা"></picture></a>
  <a href="README_JA.md"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/tonal/lang-tonal-ja-dark-off.svg"><img src="docs/assets/tonal/lang-tonal-ja-light-off.svg" height="40" alt="日本語"></picture></a>
</p>

<p align="center"><sub><a href="https://alexjameshq.github.io/Apple-Music/readme.html">View the Material 3 tonal version →</a></sub></p>

<details>
<summary><b><img src="docs/assets/icon-music-note.svg" height="18" align="top"> Where the music comes from</b></summary>

Apple Music is a client, not a library. Search, playlists and playback resolve through YouTube Music, lyrics come from [lrc.red](https://lrc.red), and the optional lossless source is a Monochrome endpoint you configure yourself. The app ships no audio and hosts nothing.

</details>

<details>
<summary><b><img src="docs/assets/icon-public.svg" height="18" align="top"> Region note</b></summary>

If YouTube Music is not available in your country, a VPN or proxy set to a supported region is needed for the first data fetch.

</details>

## <img src="docs/assets/icon-info.svg" height="26" align="top"> Overview

Apple Music is a fork of **ArchiveTune**, rebuilt around a Material 3 interface, a playback stack that never stops, and settings that stay out of the way. It keeps your playlists, liked songs and subscriptions after sign-in, plays in the background without ads, and remembers what you were listening to.

---

## <img src="docs/assets/icon-dashboard.svg" height="26" align="top"> Feature atlas

<table>
  <tr>
    <td width="50%" valign="top">
      <img src="docs/assets/icon-play-circle.svg" width="56" alt=""><br>
      <strong>Playback</strong><br>
      Ad-free listening in the background, multiple accounts with quick switching, your playlists and liked songs after sign-in, plus local files.<br><br>
      <code>Ad-free</code> <code>Background</code> <code>Multi-account</code> <code>Local files</code>
    </td>
    <td width="50%" valign="top">
      <img src="docs/assets/icon-equalizer.svg" width="56" alt=""><br>
      <strong>Audio</strong><br>
      EBU R128 loudness normalisation, tempo and pitch control, crossfade, and the system equalizer with spatial audio.<br><br>
      <code>R128</code> <code>Pitch &amp; tempo</code> <code>Crossfade</code> <code>Spatial</code>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <img src="docs/assets/icon-lyrics.svg" width="56" alt=""><br>
      <strong>Lyrics &amp; discovery</strong><br>
      Live synced lyrics with translation and romanization, music recognition for songs around you, and listening statistics.<br><br>
      <code>Synced lyrics</code> <code>Translation</code> <code>Recognition</code> <code>Stats</code>
    </td>
    <td width="50%" valign="top">
      <img src="docs/assets/icon-palette.svg" width="56" alt=""><br>
      <strong>Player styles</strong><br>
      Up to nine player layouts and eight background styles, Material 3 with album-art dynamic colour, responsive on every screen.<br><br>
      <code>M3 Expressive</code> <code>9 styles</code> <code>8 backgrounds</code> <code>Dynamic colour</code>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <img src="docs/assets/icon-cloud-download.svg" width="56" alt=""><br>
      <strong>Offline &amp; sync</strong><br>
      Downloads keep playing without internet, Last.fm scrobbling, ListenBrainz history sync, and Spotify playlist import.<br><br>
      <code>Downloads</code> <code>Last.fm</code> <code>ListenBrainz</code> <code>Import</code>
    </td>
    <td width="50%" valign="top">
      <img src="docs/assets/icon-tune.svg" width="56" alt=""><br>
      <strong>Customisation</strong><br>
      Deep playback and interface settings, gesture customisation, animation tuning, and colours that follow the artwork.<br><br>
      <code>Settings</code> <code>Gestures</code> <code>Animation</code> <code>Themes</code>
    </td>
  </tr>
</table>

---

## <img src="docs/assets/icon-photo-library.svg" height="26" align="top"> Screenshots

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_1.jpg" alt="screenshot 1" width="31%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_2.jpg" alt="screenshot 2" width="31%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_3.jpg" alt="screenshot 3" width="31%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_4.jpg" alt="screenshot 4" width="31%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_5.jpg" alt="screenshot 5" width="31%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_6.jpg" alt="screenshot 6" width="31%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_7.jpg" alt="screenshot 7" width="31%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_8.jpg" alt="screenshot 8" width="31%" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/screenshot_9.jpg" alt="screenshot 9" width="31%" />
</p>

<p align="center"><sub>Home · Player · Live lyrics · Library · Search · Replay · Playlist · Album · Year in Music</sub></p>

---

## <img src="docs/assets/icon-download.svg" height="26" align="top"> Download &amp; install

<table>
  <tr>
    <td width="50%" valign="top">
      <strong>Orion Store</strong><br>
      One tap, updates handled for you.<br><br>
      <a href="https://rookieenough.github.io/Orion-Data/app/?id=apple-music"><img src="https://raw.githubusercontent.com/RookieEnough/Orion-Store/main/assets/orion-badge.png" height="46" alt="Get it on Orion Store"></a>
    </td>
    <td width="50%" valign="top">
      <strong>GitHub release</strong><br>
      <code>Apple-Music.apk</code> · 17.7 MB · v2.5<br><br>
      <a href="https://github.com/AlexJamesHQ/Apple-Music/releases/latest"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/tonal/badge-release-dark.svg"><img src="docs/assets/tonal/badge-release-light.svg" height="28" alt="Release Apple Music v2.5"></picture></a>
    </td>
  </tr>
</table>

<details>
<summary><b><img src="docs/assets/icon-verified-user.svg" height="18" align="top"> Verify the APK you downloaded</b></summary>

Every official build is signed with the project key. Compare the SHA-256 of your download with the release asset digest:

```
3e6ac6c500c83d512405f93adfbf232b13ea07d46024b3acdd6dd4efc479ec43
```

</details>

---

## <img src="docs/assets/icon-support.svg" height="26" align="top"> Support

No chat channel is run for this fork. Bugs and questions go to [GitHub Issues](https://github.com/AlexJamesHQ/Apple-Music/issues), or through [the project website](https://alexjameshq.github.io/Apple-Music/).

---

## <img src="docs/assets/icon-groups.svg" height="26" align="top"> Credits

<p align="center">
  <a href="https://github.com/AlexJamesHQ"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/tonal/credit-en-lead-dark.svg"><img src="docs/assets/tonal/credit-en-lead-light.svg" height="28" alt="Lead Developer ΛLΞX JΛMΞS ᗪEV"></picture></a>
  <a href="https://github.com/cognitiveshadows03"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/tonal/credit-en-team-dark.svg"><img src="docs/assets/tonal/credit-en-team-light.svg" height="28" alt="Team cognitiveshadows03"></picture></a>
</p>

<details>
<summary><b><img src="docs/assets/icon-handshake.svg" height="18" align="top"> Open-source acknowledgments</b></summary>

- **ArchiveTune** by [Rukamori](https://github.com/rukamori/ArchiveTune) — base framework.
- **Vivi Music** by [vivizzz007](https://github.com/vivizzz007/vivi-music) — Dolby and Dirac equalizer presets.
- **Metrolist** by [Mostafa Alagamy](https://github.com/mostafaalagamy/Metrolist) — playback client fallback order.
- **Mochy Music** by [realidkroo](https://github.com/realidkroo/Mochy-Music) — profile screen inspiration.
- **SimpMusic** by [maxrave-dev](https://github.com/maxrave-dev/SimpMusic) — lyrics API provider.
- **Monochrome** by [monochrome-music](https://github.com/monochrome-music/monochrome) — lossless FLAC source.
- [BetterLyrics](https://better-lyrics.boidu.dev/) — word-by-word lyrics, unison and artwork support.
- [Material Color Utilities](https://github.com/material-foundation/material-color-utilities)
- [Read You](https://github.com/Ashinch/ReadYou) and [Seal](https://github.com/JunkFood02/Seal) — UI component inspiration.
- Translators, beta testers, contributors, and everyone who keeps reporting bugs.

</details>

<details>
<summary><b><img src="docs/assets/icon-database.svg" height="18" align="top"> Data sources</b></summary>

Lyrics are provided by [lrc.red](https://lrc.red), a free community lyrics service. Its API is used under the [lrc.red terms](https://lrc.red/api) — requests identify Apple-Music in their User-Agent, and lrc.red is credited wherever its lyrics are shown.

</details>

<details>
<summary><b><img src="docs/assets/icon-gavel.svg" height="18" align="top"> Legal disclaimer</b></summary>

Apple Music is an independent third-party client. It does not host any content — all music content is provided by third-party sources through YouTube Music and the optional Monochrome lossless streaming source.

- Not affiliated with Google LLC or YouTube.
- Does not bypass YouTube's technical protections.
- The optional Monochrome source connects to a user-configured third-party service at the user's own risk.
- Please respect copyright laws and support official artists and distributors.

</details>

<details>
<summary><b><img src="docs/assets/icon-description.svg" height="18" align="top"> License, copyright and trademark</b></summary>

Apple Music is licensed under the **GNU General Public License v3.0 (GPLv3)**.

You may copy, modify, and redistribute the source code, including commercially, provided that you comply with the GPLv3. Copyright © cognitiveshadows03 and the Apple-Music contributors.

The **Apple-Music™** name, logo, application icon, and official branding are not licensed under the GPLv3. Unofficial forks must not present themselves as official Apple-Music releases.

See the [`LICENSE`](LICENSE) file for the complete terms.

</details>

---

<p align="center"><b>If Apple-Music improved your music experience, consider giving the repo a ⭐</b></p>

<p align="center"><sub>Bangladesh</sub></p>
