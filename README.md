# Lumen Reader

A free, open Android ebook reader. Nothing is locked behind a paywall.

Native Kotlin + Jetpack Compose (Material 3), built on the open-source
[Readium Kotlin toolkit](https://github.com/readium/kotlin-toolkit) for rendering.

## What works in v0.1

**Library**
- Import EPUB and PDF (several at once), or "Open with Lumen" from any file manager
- Cover grid with reading progress, search, sort (recent / title / author / progress)
- Long-press to remove a book

**Reading**
- EPUB (reflowable) and PDF
- Tap the middle of the screen for menus, tap the edges or use the volume keys to turn pages
- Remembers your exact position in every book
- Progress slider, chapter name, page number
- Table of contents

**Highlights, notes, bookmarks**
- Select text, then **Highlight** or **Note** (5 colors)
- Tap a highlight to edit its note or color, or to delete it
- Bookmarks with one tap
- Export all highlights and notes as Markdown (share to Obsidian, Keep, Docs…)

**Customization**
- Reader themes: Light, Sepia, Dark, Black (AMOLED)
- Font, text size, line spacing, margins, justification, paged or continuous scrolling
- App theme: System / Light / Dark, pure-black AMOLED mode, Material You wallpaper colors or 6 accent colors
- Keep screen on while reading

## Roadmap

| Phase | Features |
|---|---|
| 2 | Text-to-speech read-aloud with sentence highlighting (Readium TTS); in-book full-text search; dictionary / translate on selection; reading stats & streaks |
| 3 | Sync via WebDAV / Nextcloud / a folder on Google Drive or OneDrive (progress, highlights, bookmarks); backup & restore to a file |
| 4 | More formats: CBZ/CBR comics, TXT, FB2, MOBI/AZW3 (DRM-free); PDF highlights & annotations; collections / shelves, tags; OPDS catalogs (Project Gutenberg, Standard Ebooks, Calibre server) |
| 5 | Custom fonts (load your own .ttf), page-turn animations, tablet / foldable two-page layout, home-screen widget "continue reading" |

## Building

1. Install [Android Studio](https://developer.android.com/studio) (it includes the Android SDK and Java 17).
2. **File → Open** and choose this `LumenReader` folder. Let Gradle sync (first time takes a few minutes).
3. On your phone: **Settings → About phone → Software information**, tap **Build number** 7 times,
   then in **Developer options** turn on **USB debugging**.
4. Plug the phone in, pick it in the device dropdown, press **Run ▶**.

## License

Copyright (C) 2026 lV0rd

Lumen Reader is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3 of the
License, or (at your option) any later version. See [LICENSE](LICENSE).

It uses the [Readium Kotlin toolkit](https://github.com/readium/kotlin-toolkit) (BSD-3-Clause).
