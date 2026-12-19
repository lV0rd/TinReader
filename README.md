<div align="center">

<img src="docs/icon.png" width="128" alt="TinReader icon">

# TinReader

**A free, open-source ebook reader for Android.**<br>
EPUB and PDF, shelves you arrange yourself, highlights, read aloud, textured pages.<br>
No ads. No tracking. Nothing locked behind a paywall.

[![Latest release](https://img.shields.io/github/v/release/lV0rd/TinReader?style=for-the-badge&label=version&color=111111)](https://github.com/lV0rd/TinReader/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/lV0rd/TinReader/total?style=for-the-badge&color=111111)](https://github.com/lV0rd/TinReader/releases)
[![Stars](https://img.shields.io/github/stars/lV0rd/TinReader?style=for-the-badge&color=111111)](https://github.com/lV0rd/TinReader/stargazers)

[![License: GPL-3.0](https://img.shields.io/github/license/lV0rd/TinReader?style=flat-square&color=555555)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-555555?style=flat-square&logo=android&logoColor=white)](#download)
[![Kotlin](https://img.shields.io/badge/Kotlin-Compose-555555?style=flat-square&logo=kotlin&logoColor=white)](#building)
[![Last commit](https://img.shields.io/github/last-commit/lV0rd/TinReader?style=flat-square&color=555555)](https://github.com/lV0rd/TinReader/commits/main)

<a href="https://github.com/lV0rd/TinReader/releases/latest"><img src="https://img.shields.io/badge/Download%20APK-000000?style=for-the-badge&logo=android&logoColor=white" height="48" alt="Download APK"></a>

</div>

---

## Why TinReader

Most good reader apps hide the features you actually want (themes, sync, highlights, read aloud)
behind a subscription. TinReader gives you all of it, free, forever, and the code is open so anyone can
check it or improve it.

## Features

<table>
<tr>
<td width="50%" valign="top">

### 📚 Library
- **Scan folders**: finds every EPUB and PDF, reads them in place, picks up new ones automatically
- **Shelves you control**: create shelves, put books where *you* want, drag them into your own order
- **Continue reading** card, an **Also reading** row, and finished books highlighted
- Filters (Reading / Finished / Not started), search, grid, compact or list view

</td>
<td width="50%" valign="top">

### 📖 Reading
- EPUB and PDF, paged or continuous scrolling
- Detailed progress: chapter, pages and **time left** from your reading speed
- **Search in the book**, auto scroll, volume-key page turns
- A toolbar you arrange yourself

</td>
</tr>
<tr>
<td valign="top">

### 🎨 Make it yours
- 8 color themes and **6 textured pages** (paper, wood, linen, parchment, slate, fabric)
- Create your own themes, for all books or just one
- Font, size, spacing, margins, justification
- App theme: light / dark / AMOLED black, Material You colors

</td>
<td valign="top">

### 🔊 Read aloud & notes
- **Read aloud** with your phone's voices: the sentence being read is highlighted and pages turn by themselves
- Highlights and notes in 5 colors, bookmarks
- Export highlights as Markdown (Obsidian, Keep, Docs…)

</td>
</tr>
</table>

### 🌍 Languages
English and **Français**. TinReader follows your phone's language, or pick one just for TinReader in
Settings → Apps → TinReader → Language. Want to add your language? Translate
[`values/strings.xml`](app/src/main/res/values/strings.xml) and open a pull request.

### 🔒 Privacy
The only thing TinReader ever connects to is GitHub, to check for updates (you can turn that off).
No accounts, no analytics, no ads.

## Download

1. Download **TinReader-x.y.z.apk** from the [latest release](https://github.com/lV0rd/TinReader/releases/latest).
2. Open it on your phone and allow installing from your browser or file manager when asked.
3. That's it. TinReader updates itself from then on (side menu → **About & updates**).

Every release is built and signed by GitHub Actions from the code in this repository.
Signing certificate SHA-256:
`30:34:6F:4E:2F:D9:BE:D1:B1:2C:73:61:ED:DF:1D:F8:02:72:A4:F6:30:6D:B8:EB:82:9F:4D:48:52:C0:57:EB`

What changed in each version: [CHANGELOG.md](CHANGELOG.md).

## Roadmap

- [x] Shelves, folder scanning, your own order
- [x] Themes, textured pages, custom themes
- [x] Search in book, auto scroll, customizable toolbar
- [x] Read aloud with sentence highlighting
- [x] Built-in updater
- [x] French translation (Français)
- [ ] Read aloud in the background with lock-screen controls
- [ ] Highlights in PDFs
- [ ] Sync and backup (WebDAV / Nextcloud / a file)
- [ ] More formats: CBZ/CBR comics, TXT, FB2, MOBI (DRM-free)
- [ ] Dictionary and translate on selection, reading stats
- [ ] Custom fonts, two-page layout for tablets and foldables

Ideas and bug reports are welcome in [Issues](https://github.com/lV0rd/TinReader/issues).

## Building

1. Install [Android Studio](https://developer.android.com/studio) (it includes the Android SDK and Java 17).
2. **File → Open** and choose this project folder. Let Gradle sync (first time takes a few minutes).
3. On your phone: **Settings → About phone → Software information**, tap **Build number** 7 times,
   then in **Developer options** turn on **USB debugging**.
4. Plug the phone in, pick it in the device dropdown, press **Run ▶**.

## License

Copyright (C) 2026 lV0rd

TinReader is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3 of the
License, or (at your option) any later version. See [LICENSE](LICENSE).

Built on the [Readium Kotlin toolkit](https://github.com/readium/kotlin-toolkit) (BSD-3-Clause).

<div align="center">

If TinReader is useful to you, a ⭐ helps other readers find it.

</div>
