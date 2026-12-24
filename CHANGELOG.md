# Changelog

All notable changes to TinReader. Versions follow `MAJOR.MINOR.PATCH`.

## [1.1.0] - 2026-12-24

A big one. Updating keeps your books, positions, highlights, shelves and settings, and backups made with
older versions still restore.

### Added
- **Seamless chapters**: in scrolling mode the next chapter follows right under the last one, with no
  stop in between. Flings, auto scroll and the volume keys all carry on through. Prefer the old way?
  Turn it off in Text & layout
- **Series**: select the volumes of a series and put them together. They share one stacked card in your
  library, the order is yours, and when you finish a volume the next one is offered. Nothing is ever
  grouped for you
- **Pictures**: tap an illustration to see it full screen, zoom in and save it. **Pictures** in the menu
  shows every picture in the book. The top and bottom of the screen still open the menus
- **Characters**: select a name and tap **Character** to write down who they are. Select the name again
  later to see your note. All volumes of a series share their characters
- **Highlights in PDFs**: tap **Highlight**, pick a color and drag over the text. On Android 15 and newer
  it follows the words; on older phones and scanned pages it marks the area
- **Your own fonts**: add any TTF or OTF file in Text & layout
- **Automatic night theme**: switch between a day and a night theme with your phone or on a schedule.
  A theme set for one book still wins
- **Daily goal** and a **yearly recap** in Reading stats
- **Sleep timer** for read aloud: 10 to 60 minutes, or the end of the chapter
- **Brightness**: slide a finger along the left edge of the page. Slide down past the end to go back to
  the phone's brightness
- **Back to page…**: after a jump (contents, search, a link, the slider) one tap brings you back
- **Save notes as a file**: your highlights, notes and characters as a Markdown file

### Changed
- The previous chapter button now opens that chapter at its start instead of its end

### Fixed
- Comics and PDFs with fewer than 100 pages are now marked as finished when you reach the last page
- Reading time of books you had removed was counted again each time you synced or restored a backup

## [1.0.2] - 2026-12-20

### Changed
- The Contents list now highlights the chapter you're reading, also in chapters split over several
  files, and opens scrolled to it.

## [1.0.1] - 2026-12-20

### Fixed
- The reader's bottom bar now shows the current chapter's name in books that split a chapter over
  several files (common in light novels). Before, the name was blank after the chapter's first file.
- "Page X of Y in chapter", the time left in the chapter, the chapter marks on the progress bar and
  the previous/next chapter buttons now count the whole chapter instead of a single file.

## [1.0.0] - 2026-12-19

The first full release of TinReader.

### Added
- **More formats**: MOBI and AZW3 (DRM-free Kindle books), FB2 (and .fb2.zip), TXT, and CBZ/CBR comics.
  MOBI, AZW3, FB2 and TXT are converted to EPUB when you add them, so every reading feature works on
  them; comics open in a dedicated image viewer. DRM-locked books are detected and explained
- **Read aloud in the background**: keeps reading with the screen off or in another app, with
  play/pause controls in the notification, on the lock screen and on Bluetooth headphones
- **Dictionary on long-press**: select a word and tap **Define** for its meaning (from Wiktionary),
  plus one-tap **Translate** (with any translation app you have) and **Search the web**
- **Page-turn animation**, with a switch to turn it off (⋮ menu in the reader)
- **Reading stats**: time read today and this week, daily streak, books finished per month, pages an
  hour, most-read books, a 7- and 30-day chart. Stats stay on your phone
- **Search in all books**: find a word, name or quote across your whole library and jump straight to it
- **Backup & sync**: save everything (library, shelves, positions, highlights, notes, bookmarks, stats,
  settings, and optionally the books themselves) to one file and restore it on any phone. Restores
  merge instead of overwriting. Optional sync through your own WebDAV storage (Nextcloud, ownCloud,
  a NAS, Koofr…), automatic or on demand
- **Online catalogs** (OPDS), tucked at the bottom of the side menu: browse and search Project
  Gutenberg, ManyBooks and Wikisource, or add your own Calibre, Kavita or Komga server; downloads go
  straight into your library
- **Continue reading widget** for the home screen: your current book's cover, title and progress,
  one tap from reading. Follows Material You colors and dark mode
- **العربية**: TinReader is now fully translated into Arabic, with a complete right-to-left layout

### Changed
- Folder scans and the file picker now pick up every supported format, not just EPUB and PDF
- Your sync password is kept out of Android's cloud backups and device transfers

## [0.7.2] - 2026-12-19

### Changed
- The logo mark (ensō and 本) is 20% smaller inside its black square, on the launcher icon, in the app
  and on the GitHub page, for a calmer, more balanced icon

## [0.7.1] - 2026-12-19

### Changed
- The side menu and About screen now show the real TinReader logo instead of a plain 本
- Launcher icon: the mark is a little smaller, with the same breathing room as the logo
- New dedicated themed-icon layer (Android 13+ themed icons and icon packs that use them), sized to
  Android's guidelines so it looks crisp next to other themed icons
- Added a round icon for launchers that ask for one

## [0.7.0] - 2026-12-19

### Added
- **Français**: TinReader is now fully translated into French. It follows your phone's language, or
  pick it for TinReader alone in Settings → Apps → TinReader → Language (Android 13+)
- All of the app's text now lives in Android string resources, so more languages can be added easily

### Changed
- The app icon's circle and 本 are now exactly centered
- New GitHub page with the icon, live download and star counts, and a feature overview

## [0.6.1] - 2026-12-19

### Fixed
- **Opening any book crashed after updating to 0.6.0.** The new transparent page setting used a color
  value Readium rejects; it now uses a raw CSS override instead
- Textured themes showed a plain white page (the texture only appeared behind the footer). The page
  is now cleared properly, including after changing themes
- Read aloud, which couldn't be reached in 0.6.0 because of the crash, was tested on a phone and works

### Changed
- Softer default texture strength (45%)
- Test builds now install as a separate "TinReader Debug" app, so testing never touches your library

## [0.6.0] - 2026-12-19

### Added
- **Textured pages**: six textured themes (Natural paper, Maple wood, Linen, Parchment, Slate,
  Fabric) under Reading themes → Textured, with a **texture strength** slider. Your own themes can
  have a texture too. The textures are drawn by the app, so they're crisp at any size
- **Read aloud**: TinReader reads the book to you with your phone's text-to-speech voices,
  highlighting each sentence and turning pages as it goes. Floating controls for play/pause,
  previous/next sentence, speed and stop; pick speed, pitch and voice in the Read aloud sheet.
  Jumping somewhere (contents, search) moves the voice there too
- Read aloud is on the toolbar by default for new installs (add it via ⋮ → Customize toolbar)

### Not yet
- Read aloud plays while TinReader is open; lock-screen controls and background playback come later
- Highlights in PDFs are planned for a future update

## [0.5.1] - 2026-12-19

### Changed
- **First officially signed release.** From now on every release is built and signed
  automatically on GitHub, so updates install straight over each other from About & updates
- **One-time step if you installed an earlier version:** earlier test builds were signed with a
  development key, so Android won't install this one over them. Uninstall the old TinReader,
  install this one, and re-add your folders (folder scanning finds all your books again).
  This is only needed once

## [0.5.0] - 2026-12-19

### Added
- **In-app updates**: TinReader checks GitHub Releases (once a day when you open it, or when you
  tap Check for updates), shows what's new, downloads the update and opens Android's installer.
  The first time, Android asks you to allow TinReader to install updates
- **About & updates** in the side drawer: version, update check, automatic checks on/off, links to
  release notes and the source code

### Privacy
- TinReader now has internet access, used only to talk to GitHub for update checks and downloads.
  No tracking, no analytics. Turn off automatic checks in About & updates and it never goes online
  unless you tap Check for updates

## [0.4.0] - 2026-12-19

### Library
- New look: a rounded search bar at the top (type to filter instantly), and your shelves moved
  into a side drawer (☰), in your own order, with Library folders and Appearance
- Big **Continue reading** card for the book you read last; your other books in progress sit
  under it in **Also reading**
- Filters: **All**, **Reading**, **Finished**, **Not started**
- Cleaner covers: rounded corners, a small progress badge, a PDF badge only on PDFs, ✓ on
  finished books

### Reader
- **Reading themes**: 8 presets (Paper, Ivory, Sepia, Linen, Mint, Dusk, Night, Black), plus
  **your own themes** with any page and text colors. Pick a theme for all books or just this book
- **Search in the book**: results with the surrounding text; tap one to jump there (it gets
  underlined)
- **Customizable toolbar**: choose up to 6 tools for the bottom bar and their order; everything
  else is in the ⋮ menu
- **Auto scroll**: glides through the text in scroll mode (and on into the next chapter), or
  turns pages at a steady pace; pause, speed and stop from a small floating control
- **Tap edges to turn pages** can now be turned off (then any tap opens the menus)
- Reading footer now shows the time, the chapter with your page in it, and progress to 0.1%
- Text & layout sheet with a Pages / Scrolling switch

## [0.3.0] - 2026-12-19

### Library
- Redesigned and decluttered: the top bar now has just Search and a ⋮ menu (view style, sort,
  arrange, library folders, appearance), smaller shelf pills, a compact + button
- Three view styles: **Grid**, **Compact grid** and **List** (remembered)
- **Continue reading** section on a tinted background: the books you're reading, most recent first
- **Finished books**: mark books finished (or not finished) from the selection bar; a book also
  counts as finished automatically when you reach 99%. Finished books sit at the top of the
  library section, latest first, with a ✓ badge

### Reader
- Much more detailed bottom bar: chapter name, page X of Y in the chapter, pages left,
  time left in the chapter and the book (learned from your own reading speed), chapter marks
  on the progress slider, previous/next chapter buttons, page X of Y in the book
- Optional **reading footer** under the text: chapter, pages left in chapter, percent
- Scroll mode: keep scrolling at the end of a chapter to continue to the next one
  (and past the top to go back to the previous one)

### Fixed
- The 0.2.0 commit on GitHub only contained the file moves, not their contents. The actual
  files are now in the repository

## [0.2.0] - 2026-12-19

### Added
- Renamed the app to **TinReader** (app ID `io.github.lv0rd.tinreader`; uninstall Lumen Reader first)
- **Folder scanning**: pick a folder and every EPUB/PDF in it and its subfolders is added.
  Books are read in place, new files are picked up on launch or with Rescan, and removed
  books aren't re-added
- **Shelves**: create, rename, delete and drag to reorder; long-press to select books and
  add them to shelves or take them off; optionally pick a shelf when importing
- **My order** sort with drag-to-arrange, for all books and per shelf
- Black and white ensō + 本 launcher icon

## [0.1.0] - 2026-12-18

### Added
- First version: EPUB and PDF reading (Readium), library with import, search and sort
- Highlights (5 colors), notes, bookmarks, Markdown export
- Reader themes (Light, Sepia, Dark, Black), fonts, text size, spacing, margins, paged or scrolling
- App themes: System/Light/Dark, AMOLED black, Material You or accent colors
