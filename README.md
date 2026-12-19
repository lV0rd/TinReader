# TinReader

A free, open Android ebook reader. Nothing is locked behind a paywall.

Native Kotlin + Jetpack Compose (Material 3), built on the open-source
[Readium Kotlin toolkit](https://github.com/readium/kotlin-toolkit) for rendering.

## Download

Get the latest **TinReader-x.y.z.apk** from [Releases](https://github.com/lV0rd/TinReader/releases/latest)
and open it on your phone. After that, TinReader updates itself (About & updates in the side menu).

Every release is built and signed automatically by GitHub Actions. Signing certificate SHA-256:
`30:34:6F:4E:2F:D9:BE:D1:B1:2C:73:61:ED:DF:1D:F8:02:72:A4:F6:30:6D:B8:EB:82:9F:4D:48:52:C0:57:EB`

## What works in v0.6

See [CHANGELOG.md](CHANGELOG.md) for what changed in each version, and [Releases](https://github.com/lV0rd/TinReader/releases) to download the app.

**Library**
- **Scan folders**: pick a folder and TinReader finds every EPUB and PDF in it and its subfolders.
  Books are read in place (no copies), and new files are picked up automatically on launch or with Rescan
- Or pick files directly, or "Open with TinReader" from any file manager
- **Shelves**: import into your main library, then put books on the shelves you create.
  A book can be on several shelves. Optionally choose a shelf while importing
- Long-press to select books, then add them to shelves, take them off, or remove them
- **Your order**: drag shelves into the order you want, and arrange books by hand ("My order" sort);
  nothing is sorted or placed for you unless you pick a sort
- Search bar, shelves in a side drawer, **Continue reading** card, filters (All / Reading / Finished / Not started)
- **Also reading** row for the other books you're reading; finished books (marked by you, or automatically at 99%) lead the rest of the library
- Grid, compact grid or list view; search; sort (recent / title / author / progress / my order)

**Reading**
- EPUB (reflowable) and PDF
- Tap the middle of the screen for menus, tap the edges or use the volume keys to turn pages
- Remembers your exact position in every book
- Detailed progress: chapter name, page X of Y in chapter, pages and time left (from your reading speed), chapter marks on the slider, previous/next chapter
- Optional reading footer (time, chapter, progress); in scroll mode, keep scrolling to move on to the next chapter
- Read aloud with sentence highlighting (your phone's voices; speed, pitch and voice)
- Search in the book, auto scroll, and a toolbar you arrange yourself

**Updates**
- Built-in updater: checks GitHub Releases, shows what's new, downloads and installs (you confirm)
- Privacy: the only network access is to GitHub, for updates. No tracking or analytics. Automatic checks can be turned off
- Table of contents

**Highlights, notes, bookmarks**
- Select text, then **Highlight** or **Note** (5 colors)
- Tap a highlight to edit its note or color, or to delete it
- Bookmarks with one tap
- Export all highlights and notes as Markdown (share to Obsidian, Keep, Docs…)

**Customization**
- 8 reading themes (Paper, Ivory, Sepia, Linen, Mint, Dusk, Night, Black) and 6 textured ones (paper, wood, linen, parchment, slate, fabric), plus your own, for all books or just one
- Font, text size, line spacing, margins, justification, paged or continuous scrolling
- App theme: System / Light / Dark, pure-black AMOLED mode, Material You wallpaper colors or 6 accent colors
- Keep screen on while reading

## Roadmap

| Phase | Features |
|---|---|
| 2 | Text-to-speech read-aloud with sentence highlighting (Readium TTS); in-book full-text search; dictionary / translate on selection; reading stats & streaks |
| 3 | Sync via WebDAV / Nextcloud / a folder on Google Drive or OneDrive (progress, highlights, bookmarks); backup & restore to a file |
| 4 | More formats: CBZ/CBR comics, TXT, FB2, MOBI/AZW3 (DRM-free); PDF highlights & annotations; tags; OPDS catalogs (Project Gutenberg, Standard Ebooks, Calibre server) |
| 5 | Custom fonts (load your own .ttf), page-turn animations, tablet / foldable two-page layout, home-screen widget "continue reading" |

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

It uses the [Readium Kotlin toolkit](https://github.com/readium/kotlin-toolkit) (BSD-3-Clause).
