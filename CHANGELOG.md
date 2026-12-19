# Changelog

All notable changes to TinReader. Versions follow `MAJOR.MINOR.PATCH`.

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
