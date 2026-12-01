# Changelog

All notable changes to Mirada are documented in this file, newest first.

The format is based on [Keep a Changelog 1.1](https://keepachangelog.com/en/1.1.0/), and this project
adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html); until 1.0.0 the minor number
moves for anything user-visible. Each entry opens with a bold one-line summary written for users.

## [Unreleased]

## [0.5.0] - 2026-11-30

### Added

- **Print is in the image's right-click menu.** Print… now sits under Copy there, as well as in
  the File menu and the palette.

### Fixed

- **A click anywhere on a menu row chooses it.** A click on a row's edge, or to the right of a short
  key, highlighted the row and did nothing, and the menu stayed open. The whole row now answers,
  in the menu bar and the right-click menus alike.

- **A highlighted menu row's icon and key are readable in the default theme.** In Caret & Ink, light
  and dark, the row under the pointer turned its icon and key white (dark in the dark theme) on
  its pale highlight, and they all but vanished. They now keep the row's colours.

## [0.4.0] - 2026-11-30

### Added

- **Install and update Mirada with apt.** On Debian, Ubuntu and their derivatives, Mirada is in
  the Vitrina apt repository (vitrina-project.dev) for amd64 and arm64; add it once, then
  `sudo apt install mirada`, and `sudo apt upgrade` brings each new release. The README has the
  steps.

- **Every command's keys can be changed in Settings.** Settings → Keys lists every command with
  its group and its keys, and finds one by name or by key (Customize Keys… in the palette opens it).
  Choose a command, then Add a key and press it, or take its keys away with No keys; Default puts
  the keymap's back. A key another command already has is named, there and in that command's row,
  and moves to the new command only once you say so; the other command keeps its other keys.

- **IntelliJ IDEA, VS Code and Sublime Text keymaps.** Settings → Keys → Keymap now offers them
  beside CUA and Emacs. Each keeps Mirada's viewing keys and takes the editor's own for what an
  editor does too: IntelliJ IDEA goes to an image with Ctrl+Shift+N (⌘⇧O on a Mac), opens recent
  folders with Ctrl+E, Settings with Ctrl+Alt+S and closes with Ctrl+F4, and Alt+1 and Alt+7 open
  the thumbnails and the properties; VS Code opens recent folders with Ctrl+R. Sublime Text's keys
  are CUA's.

- **The editor has a right-click menu.** A right-click on the picture you are cropping, the Menu
  key or Shift+F10 opens the editor's tools (turn, flip, the next shape, Undo, Redo, Reset), then
  Save and Cancel. A right-click no longer drags the crop box.

- **Help → Doctor checks what Mirada needs from your system.** One row each for the image codecs
  (libjpeg-turbo, libwebp, libheif, libjxl: loaded or not, bundled or the system's, and which
  version), the config folder, the trash, Linux's print dialog and the Java runtime, with a status
  and, for a row that is not OK, what to do and a link. **Copy as text** (also **Copy Doctor Report**
  in the palette) puts it all on the clipboard for a bug report.

- **The palette's help key opens a command's page.** In the command palette, Ctrl+H (Shift+F1 in
  the Emacs keymap) opens the highlighted command's row on the website's Keybindings page for your
  version of Mirada, its keys and words as you have them. The palette's legend names the key.

- **An unsaved edit survives a crash.** While you crop, turn or flip, Mirada keeps a copy of the
  edit; if it ends before you save or discard it, the next start offers to reopen it in the editor,
  still unsaved. Cancel keeps it for another start.

- **F6 moves between the image and the panels.** Next Region and Previous Region (F6 and
  Shift+F6, or Alt+Page Down and Alt+Page Up) take the focus to the thumbnail strip and the
  properties sidebar while they are open, and ring the one it is in, so a screen reader can say
  where you are. The keys still act on the image wherever the focus is.

- **The panels and the zoom come back.** The thumbnails and the properties sidebar open at the
  next start as you left them, and the last image you left zoomed in comes back at the same zoom,
  on the same detail, when you open it again. The two "at start" settings still open their panel
  every time; off, it opens as you left it.

- **Print.** **Print…** in the File menu and the palette prints the image as it stands on screen,
  turned as you turned it, through your desktop's own print dialog: GTK's on Linux, the system's on
  macOS and Windows, with their printers, paper, copies and Print to File. The image fills the page,
  centred, and a wide image starts on a landscape page. It has no key of its own (Ctrl+P is Go to
  Image); `keys.file.print=…` in the settings file gives it one.
- **Editora Light and Editora Dark themes.** Settings → Theme and **Theme…** in the palette offer
  Editora's "Caret & Ink" pair beside light, dark and high contrast: its grounds, its controls and
  its teal accent, which stays teal whatever accent colour the system has.
- **All Metadata opens from the keyboard.** **All Metadata** in the View menu and the palette opens
  the properties sidebar with every tag the file carries unfolded, and folds them away again; it
  stays unfolded from image to image. The list shows its first 300 tags and says how many more the
  file has.
- **The empty window shows the keys of its ways in**: Open Image, Open Folder and, once there is a
  recent folder, Open Recent, each with its key under it from the keymap in use.
- **The window title names the folder too**, "photo.jpg — Holiday — Mirada", and starts with ● while
  an edit is not saved.
- **A screen reader names every control**: the thumbnails, the lists of the Message Log, Bookmarks,
  the palette and Settings, their filter fields, each bookmark row (its name, whether it is
  bookmarked, its folder and its note), each Settings control by its row's name, the editor's crop
  shape, and the Debug Log and Report a Problem texts. The status bar's message and error count are
  buttons to it, and an icon button reads its key as its tooltip shows it.
- **AppStream metainfo of its own** (`packaging/linux/io.github.adriandeleon.Mirada.metainfo.xml`),
  which the AppImage carries.

- **Find in the Debug Log.** Ctrl+F (⌘F on a Mac, C-s in Emacs), F3, or **Find in Debug Log** in
  the palette or the log's right-click menu opens a find bar under the log: it searches as you type
  and counts the matches, Enter and Shift+Enter step to the next and the previous one, round the
  ends, the find key again finds the next, and Escape or Close puts the keyboard back in the log.
- **The Debug Log's find bar steps back and matches case from the keyboard too.** **Find Previous in
  Debug Log** (Shift+F3, ⌘⇧G on a Mac, C-r in Emacs), **Match Case in Debug Log** (Alt+C, ⌘⌥C, M-c)
  and **Refresh Debug Log** (F5, ⌘R) are commands, in the palette and the keymaps; the Previous and
  Refresh buttons and Shift+Enter run them.
- **The Menu key and Shift+F10 open the Message Log's and the Debug Log's right-click menus**, under
  the selected message in the Message Log.
- **A screen reader hears the palette's rows**: the row the arrows land on is announced, with its
  key, and one that cannot run says why.

- **The whole interface can be made larger or smaller.** Settings › General › **Interface zoom**
  (or **Interface Zoom…** in the palette) draws the menus, the header, the status bar, the palette,
  the floating controls and every window from 80 % to 200 %, at once and in every open window, and
  keeps it for the next start. **Zoom Interface In**, **Zoom Interface Out** and **Reset Interface
  Zoom** are in the View menu, on Ctrl+Alt+=, Ctrl+Alt+- and Ctrl+Alt+0 (⌘⌥ on a Mac); Ctrl+=,
  Ctrl+- and Ctrl+0 still zoom the image, now in the Emacs keymap too.
- **A high-contrast theme**: black, white and saturated colours, every text 7:1 or better. Pick it
  in Settings › General › Theme, or let Windows' high-contrast mode switch Mirada to it and back.
- **Motion follows the system**: with reduced motion asked for, the floating controls appear and go
  at once instead of fading.
- **Several images named on the command line open together**: `mirada a.jpg b.jpg c.jpg` steps
  through just those three (a folder among them adds its images), and a second launch hands all of
  its files to the running Mirada. `-h` is `--help`, and `-v` or `-V` is `--version`.
- **The menus are in the title bar on Windows and Linux, as on a Mac's menu bar.** File, Edit,
  Image, View, Go, Bookmarks and Help sit on the left of the window's top row, the same menus as
  macOS's menu bar; F10 or Alt opens them from the keyboard in every keymap, and each row shows its
  icon and its key. A row that cannot run now stays, greyed, and says why. Settings › General ›
  **Menu bar in the title bar** (on by default, or **Menu Bar in the Title Bar** in the palette)
  puts them under the system's title bar instead, from the next start. The ☰ menu is gone.
- **Quit Mirada** (Ctrl+Q, ⌘Q on a Mac) ends File, and is in the palette; it asks first about an
  edit not yet saved, as closing the window does.
- **Help lists everything in one order**: Command Palette, Documentation, Keyboard Shortcuts,
  Check for Updates, Message Log, Debug Log, Report a Problem, Pauta Conformance and About.
- **Keyboard Shortcuts has a search field** that finds a command by its name or its key.
- **More right-click menus.** A right-click on a thumbnail shows that image and opens its menu; the
  Debug Log and the Message Log have Copy, Clear and their other commands on a right-click.

- **Help › Pauta Conformance shows how far Mirada meets its guidelines.** Mirada is now built to
  [Pauta 6.1.0](https://pauta-project.dev/6.1.0/), the adl desktop apps guidelines, and says how
  fully it conforms (Core: every MUST met) and lists each rule it does not meet yet, with one plain
  sentence and the issue that tracks it. **Copy as text** copies the list as Markdown; About links
  the window and names the conformance, and its environment block (and Copy details) carries a
  `Pauta conformance:` line.

- **Mirada speaks Spanish, Portuguese, French, Italian and German.** It follows the system's
  language, or the one chosen in Settings › General › Language (or **Language…** in the command
  palette), from its next start. Every window, menu, message and command name is translated, and
  the palette still finds a command by its English name.
- **Settings has pages and a search.** A sidebar of pages (General, Viewer, Thumbnails, Folder,
  Keys, Backup) with the page beside it, and a search field on top that finds a setting by its
  name, its description or a word for it, opens its page and hides the rest; Escape empties it,
  Ctrl+F returns to it. The window now fits a small screen and scrolls.
- **Every setting is in the command palette.** Theme…, Keymap…, Hide Controls After… and Slideshow
  Speed… ask for the value in the palette with the one in use ticked; Thumbnails at Start,
  Properties at Start and Check for Updates Daily turn on and off; Command Palette Keys… opens
  Settings waiting for the key to add.
- **Export Configuration… and Import Configuration…** save the settings, keys, bookmarks and notes
  in a `mirada-config-<date>-<time>.zip`, and put them back from one, after asking which of the
  three to replace. The window's place and the recent folders stay this computer's. They are in the
  palette, the Settings window's Backup page and the Mac's File menu.
- **Two Mirada windows keep each other's settings.** A setting changed in one shows in the other
  as it comes to the front, and a change made in either no longer puts back what the other changed.
- **Settings and bookmarks written by a newer Mirada are kept, not overwritten.** The files now
  carry a `schemaVersion`; one from a newer version is copied to `settings.properties.v<n>.bak` (or
  `bookmarks.properties.v<n>.bak`) and this version starts from the defaults, and says so in the
  status bar, as it now also does for a file that could not be read.
- **One Mirada per config folder.** Opening an image while Mirada is running, from a file
  manager or a terminal, shows it in the running window, which comes to the front, instead of
  starting a second Mirada; a launch with nothing to open just brings the window forward. `--dev`
  and each `--config-dir` are Mirada's apart. **`--new-instance`** starts a window of its own all
  the same. On a Mac, Finder already sent files to the running app. **`--no-session`** is taken
  too, for scripts written for the other adl apps; Mirada restores no session, so it changes nothing.
- **Programs Mirada starts are found on your login shell's `PATH` too** (Show in Folder, Move to
  Trash on another drive, `--report`'s browser), so a Mirada started from a menu or Finder finds what
  your shell would.
- **Keymaps: Mirada's own keys or Emacs's, and your own on top.** Settings › Keys › Keymap picks
  one; in Emacs's, N and P step, M-< and M-> go to the first and last image, C-f, C-b, C-n and C-p
  pan, M-w copies and C-g leaves. Any command can be given keys of your own with
  `keys.<command id>` in the settings file (`keys.go.next=n space`; blank takes its keys away), and
  they win over the keymap's. Every command now has an id, such as `go.next` or `editor.save`.
- **The editor's tools and the Bookmarks and Notes window's actions are in the command palette.**
  The palette's keys open it while the editor is up, its tools listed first; the Bookmarks window has
  a palette of its own, for Open, Edit Note, Bookmark, Show in Folder, Remove and the three lists.
  **Copy Details**, About's button, is a command too. The palette now lists every command, Escape
  and the Pan commands included, greyed with the reason where one cannot run.
- **The Menu key and Shift+F10 open the right-click menu** of what is selected: the image's, under
  its thumbnail or in the middle of the image, and in Bookmarks and Notes the selected row's.
- **Previous Image and Next Image are in the header's menu**, so the floating arrows are not the
  only way to them with the mouse.
- **Help → Documentation opens the user guide** at
  [mirada-project.dev/docs](https://mirada-project.dev/docs/) in your browser: in the palette, in the
  header's menu and the Mac's Help menu right after Command Palette, and as a link in an empty
  window. **About links this version's release notes** (the changelog, for a development build).
- **A status bar along the bottom of the window** says what the last command did, errors in red
  and warnings in amber, with a count of errors not yet seen. Click it for the **Message Log**:
  everything said this session, newest first, with the time, to filter, copy or clear (Escape
  closes it). What used to fade over the image now waits there; over a full-screen image or a
  slideshow it still shows over the image. Status Bar, in the menus, the palette and Settings, turns
  it off.
- **Help › Debug Log** shows what Mirada has logged this session, errors with their details, in a
  window of its own beside the viewer, with Refresh, Copy, Clear, Export… and Report a Problem…. It
  is also written to `mirada-session.log` beside the settings, and the session before is kept as
  `mirada-session.prev.log`, so a crash can still be read after it.
- **Help › Report a Problem…** writes a report (version, runtime, codecs, OS, settings and the end
  of the Debug Log) with home folders, user and host names, e-mail addresses and tokens taken out,
  for you to read and edit, then copies it and opens a GitHub issue with it filled in. Nothing is
  sent by itself. **`mirada --report`** does the same from the command line, for when Mirada will
  not start.
- **Mirada says when a newer release is out.** Once a day, a few seconds after start, it asks
  GitHub for the latest release; a newer one shows in the status bar and in About, whose link opens
  its page. **Help › Check for Updates** asks now. Nothing is ever downloaded or installed, and
  Settings › Updates turns the check off. About says "not checked" until a check has answered.
- **`mirada --help` and `mirada --version`** print and exit without opening a window; `--version`
  names the build, the commit and the Pauta edition. `--config-dir <folder>` keeps settings and
  bookmarks in another folder, and `--dev` in `~/.mirada-dev`, apart from your own.
- **About names the commit and the [Pauta](https://pauta-project.dev/4.0.1/) edition Mirada is
  built to (4.0.1), with Copy details**, which copies the version, runtime, codecs and OS for a bug
  report.
- **The menus show each command's key**, right-aligned beside it in Editora's small periwinkle: the
  header's menu, the right-click menus over the image and the thumbnail strip, and the zoom menu.
  The palette's is whichever key Settings gives it. They only name the keys: pressing one runs it as
  before, and never twice, nor while typing in the palette.
- **The thumbnail strip has a menu of its own**: right-click it to hide it, stand it at the side or
  along the bottom, or show names instead of pictures or under them. The header's menu ticks
  Thumbnails and Image Properties while they are open, and turns them on and off.
- **With the thumbnails at the side, Up and Down step through the folder**, as the strip runs, and
  the arrows over the image point up and down; Left and Right pan a zoomed-in image instead, and
  Shift+Up and Shift+Down pan up and down. Along the bottom, the keys are as before.
- **Open Image and Open Folder buttons in an empty window**, under "Open an image with Ctrl+O",
  and **Open Folder…** (Ctrl+Shift+F, ⇧⌘F on a Mac) in the menus and the palette: a folder can now
  be opened without dropping it on the window. Open… is now called Open Image….
- **Bookmarks and notes on images and folders**, as Editora keeps them on files. `B` bookmarks the
  image and Shift+`B` its folder; `N` writes a note of your own on the image and Shift+`N` on the
  folder, kept by Mirada (`bookmarks.properties`, beside the settings), never in the file.
  `]` and `[` step to the next and previous bookmarked image in the folder, and **Go to
  Bookmark…** (Ctrl+B) finds any bookmark or note, in any folder, by its name or its note's words.
  A bookmarked image wears a bookmark in its corner and in the thumbnail strip, its note is a
  click away over the image, and the properties sidebar shows both, the folder's too. A rename in
  Mirada keeps them.
- **Bookmarks and Notes** (Ctrl+Shift+B, ⇧⌘B on a Mac; also in the header's menu, the right-click
  menu and the palette): a window listing every bookmark and note, as Editora's Bookmarks and
  Personal Notes tool windows do, grouped by folder, each image with its thumbnail and its note.
  Type to filter by name, folder or note; show all, only bookmarks or only notes (Ctrl+1–3).
  Return or a double-click opens the image in the viewer, F2 edits the note, Ctrl+B takes the
  bookmark off or puts it on, and Ctrl+Delete removes the mark (asking first when it has a note).
  A mark whose file has gone is listed dimmed, so it can be removed.
- **An AppImage for Linux** (x64 and arm64): one file that runs on any distribution with GTK 3,
  without installing anything or needing root.

### Changed

- **Settings' on/off rows are switches.** Each takes the focus with Tab and flips with Space or
  Enter, and a screen reader calls it a toggle and says whether it is on.

- **Settings and bookmarks are JSON files now; your old ones are converted once.** The config
  folder holds `settings.json`, `session.json` and `bookmarks.json` in place of the three
  `.properties` files. The first start finds your `settings.properties` and `bookmarks.properties`,
  writes the same values as JSON, and keeps each old file beside it as `<name>.properties.bak`, so
  nothing is lost. The keys in `settings.json` are the ones you know (`"theme" : "dark"`, `"keys.go.next"
  : "n space"`); each bookmark is one entry of a list. A file that is not valid JSON is set aside as
  `<name>.json.corrupt.bak` and Mirada starts with the defaults, as before. Import Configuration
  still takes a zip exported by an older Mirada.

- **Mirada wears Caret & Ink by default.** Follow the System, the default theme, now shows
  Editora's Caret & Ink pair (its teal accent and its grounds), light or dark as the system is.
  Mirada's earlier look is still there as Light and Dark in Settings › Appearance.

- **Where Mirada was is kept apart from your settings.** The window's place, the open panels, the
  recent folders and the last zoom are in `session.json`, beside `settings.json`, which
  now holds only your preferences. Your existing window place and recent folders move over on the
  first start. Export Configuration leaves the session out, as it describes this computer.

- **Mirada is built to Pauta 6.2.0.** About, the Pauta window and the version text name
  [Pauta 6.2.0](https://pauta-project.dev/6.2.0/), and their links open its pages. Nothing else
  moves: the status bar's left side was already the echo area the new edition asks of every app.

- **The image's right-click menu is shorter.** What acts on the image (fit, rotate, copy, rename,
  trash, bookmark) stays at the top; the other bookmark commands, the order and the thumbnail
  options are in Bookmarks, Sort and Thumbnails submenus. Open and Open Folder show only in an
  empty window; with an image open they stay in the header's menu and on their keys. Full Screen
  and Slideshow are in the View and Go menus and the palette, not on the image's menu.
- **Default Command Palette Keys asks first** when the palette has keys of your own, and only then
  puts its default keys back.
- **The Debug Log's find bar searches once typing pauses**, not on the first key.
- **The Debug Log's right-click menu closes on a click anywhere in the window**, the log included, and
  a second right-click replaces it rather than open another.
- **The Bookmarks window's right-click menu and the zoom menu are drawn as the other menus**: the
  glyph column, the key in its own column, and a row that cannot run greyed with the reason as its
  tooltip. With no folder open, the image menu's **Sort** says why instead of being greyed silently.
- **The palette puts a command whose title you typed first**, then one whose title you began,
  before looser matches.
- **The sidebar's Show in Folder and note buttons name the new key** as soon as the keys change.
- **Settings' descriptions name the keys of the keymap in use** ("T toggles it") rather than a
  fixed letter.

- **The sidebar's and the thumbnails' commands are `tool.properties` and `tool.thumbnails`**
  (they were `view.properties` and `view.thumbnails`), and in the Emacs keymap M-1 and M-2 open
  them, besides I and T. Keys you set for them yourself move to the new names at the next start.
- **The editor's tooltips name their commands and keys again when the keys change**, and so do the
  empty window's Open buttons; the crop shape's tooltip is **Next Crop Shape** with its key. The
  bookmark badge's tooltip is **Bookmark Image** and the note badge's **Note on Image**, with the note
  under it.
- **Lists redraw once a frame**: a burst of messages, bookmark changes or keys typed in a search
  makes the Message Log, the Bookmarks window, Keyboard Shortcuts and the thumbnails' marks once.
- **Choosing a keymap or changing the interface zoom reads nothing on the window's thread**: the
  keymaps are read after the first paint, and a new zoom's stylesheets are scaled on a thread of
  their own before they are put on.
- **The JVM build starts reading the settings before the window toolkit**, as the native build did;
  the release build ships its stylesheets precompiled.
- **No translated text names a key**: the empty Bookmarks list names the keymap's keys for
  bookmarks and notes, and the slideshow speed's description no longer names F5.

- **The palette, its pickers, the Message Log and the Bookmarks list move on your keymap's keys.**
  In Emacs, C-n, C-p, C-v, M-v, M-< and M-> move and C-g cancels in all four; the CUA keymaps move on
  the arrows, Page Up and Down and Ctrl+Home and End (⌘ on a Mac) alone, as before, without Emacs's
  letters. The Message Log also copies on the keymap's copy key (M-w in Emacs). Closing the palette
  or a picker puts the focus back where it was, a picker opened while the palette is up takes its
  place, and Go to Image, Go to Bookmark and Open Recent name themselves over the field.

- **Enter in a question never removes or discards.** Every question before something is lost opens
  with Cancel as its default; leaving the editor with an unsaved edit now asks **Cancel**, **Save**
  (the default) or **Discard**, and Save keeps the editor open when the save does not go through.
  Every dialog draws its buttons in the same order on every system, Cancel on the left, and Rename
  says **Rename** and **Cancel** in Mirada's language rather than the system's OK.
- **Removing a bookmark in the Bookmarks and Notes window no longer asks, and can be undone.**
  Ctrl+Z (⌘Z on a Mac, C-/ in Emacs) or **Bookmarks: Undo Remove** in the palette puts the bookmark
  and its note back.
- **Every tooltip shows after the same short pause**, 0.4 seconds.

- **Mirada keeps its settings in `~/.mirada` on every system.** On macOS and Windows they were in
  `~/Library/Application Support/Mirada` and `%APPDATA%\Mirada`; the first start that finds no
  `~/.mirada` moves that folder there, once, and says so in the Debug Log. `--config-dir` now wins
  over `--dev` whichever comes first, and either over `MIRADA_CONFIG_DIR`.
- **`mirada --report` writes `problem-report.txt` in the folder you typed it in** (the temp folder
  when that one can't be written), not beside the settings.
- **An option Mirada doesn't know stops it, with one dash as with two:** `mirada -x` names `-x`,
  says to run `mirada --help`, and exits with status 2, where it used to look for a file called
  `-x`. The options a launcher can leave behind (`--add-exports`, `--add-opens`, `-p`) are skipped.
- **On Windows, `--help`, `--version`, `--report` and a mistyped option print in the console** they
  were typed in, which they did not before.
- **Dates and numbers keep your region.** With the language left to the system, or set to the
  system's own, an Austrian or a Mexican system's numbers and dates are written its way, and a
  number inside a message is written as the rest of the window's; another language chosen writes
  them that language's way. "1 older not kept" and the conformance counts are worded for one.
- **A setting typed by hand as anything but `true` or `false` is its default**: `yes` or `1` no
  longer turns off the status bar or the update check.
- **A menu row that is on shows its tick in place of its icon**, so its words line up with the rows
  around it.
- **"A slideshow needs a folder with more than one image" is translated** with the rest.

- **Escape no longer closes the window on Linux.** It stops a slideshow or leaves full screen, the
  same on every system; Ctrl+W closes the window.
- **The system's accent colour is followed on Linux too**, as on macOS and Windows, and the file
  name stays in the middle of the title bar on Windows, as elsewhere.
- **Menus look the same everywhere**: rounded cards with a soft shadow, taller rows, keys in one
  column, and Move to Trash, Clear and Remove in red. The zoom menu's keys follow a keymap change.
- **On a Mac, Settings in the application menu shows the keymap's key** for it, and no longer takes
  ⌘, for itself under a keymap that binds another.

- **About links the website, the source code and releases, and colours the update check.** Its
  links are now the website, *Source code and releases*, this version's release notes, the Pauta
  edition and the conformance, and each is a command in the palette too (Mirada Website, Source Code
  and Releases, Release Notes, Pauta Rules). An available update is bold amber, up to date green and
  a failed check red.
- **Settings' Default button for the palette's keys is a command too:** *Default Command Palette
  Keys* in the palette puts them back.

- **Opening a folder, sorting it, renaming, and saving settings and bookmarks no longer hold up the
  window.** Listing a folder, the dates and sizes a sort reads, renaming a file, finding which
  bookmarks and recent folders are still there, writing the settings and the bookmarks file, and
  reading the window icon, the keymap and the codec versions all happen off the interface thread, so
  a large folder or a slow drive never freezes the window while it works.
- **The Bookmarks and Notes window's filter keeps up with fast typing:** the list is made again at
  most every 150 ms while keys keep coming, and whether each mark's file is still there is looked up
  in the background, once, not on every key.
- **Stepping in a folder of thousands of images costs the same as in a small one:** the thumbnail
  strip no longer compares the whole folder on every step.

- **Mirada builds on JDK 25 or newer**, not on 25 alone. On 26 and later the build skips the
  format check, with a warning, as the formatter runs only on 25.
- **Keyboard Shortcuts lists each command's first few keys** (Right, Page Down, Space for Next
  Image), from the keymap in use, in place of a paragraph of the second ways. A key with Shift no
  longer does what it does without (Shift+F was full screen, Alt+Right the next image), except
  where Shift is part of the key: Shift+Space still steps back.
- **Mirada draws its interface in Inter** on every platform, bundled with it, instead of the
  system's default face; every menu is Inter at one size, its keys smaller beside it, whatever it
  was opened from.
- **Tooltips name the command and its key, as the key is now**: "Rotate Right (R)", Next Image's
  the Down key while the thumbnails stand down the side, and the editor's say Cmd on a Mac. The
  floating zoom button wears the icon of what it will do, as the zoom menu does, and the sidebar's
  folder button now shows the image in its folder (Show in Folder). Bookmarks and Notes, About,
  Hide Thumbnails and a bookmark's Remove have icons of their own.
- **The macOS menu bar shows every command's key** beside its name, the bare ones too, and no
  longer takes keys itself: every key goes to the window, as in the palette.
- **Leaving the editor with an edit not yet saved asks first**: Cancel, Escape, Close Window and the
  window's close button offer Discard or Cancel. Saving under a name that only the added extension
  makes into an existing file asks before replacing it.
- **Removing a note asks with a Remove button**, and says the note cannot be brought back.

- **Full screen is a floating button over the image's top left**, with the previous/next and zoom
  controls, in place of the header's button; in full screen it leaves it, so the mouse has a way
  back with the header gone. A Mac has it too. An image's bookmark and note badge stands beside it.
- **macOS: the header's ☰ menu is back**, beside the menu bar rather than instead of it, so the
  window's own commands are a click away there as on Linux and Windows.
- **The header shows the folder before the file name**, as "folder / photo.jpg" on one line. It
  stood on a second line under the name, which the header was too short to show.
- **A saved edit keeps the photo's XMP**: its title, description, keywords, rating and rights, as
  Lightroom, Photos or a phone wrote them, in a JPEG, PNG or TIFF; the orientation and size in it
  become the edit's.
- **A saved TIFF keeps the EXIF and the colour profile**, as JPEG and PNG already did: the camera,
  the date, the exposure, the location, and the colours of a wide-gamut photo.
- **The macOS download is notarized by Apple, and every release is signed**: the dmg opens without
  **Open Anyway**, and a release is no longer published without its signatures. The checksums are
  now `checksums_sha256.txt`, signed as `checksums_sha256.txt.asc` (they were `SHA256SUMS` and
  `SHA256SUMS.asc`); the deb also carries a debsigs origin signature, which `debsig-verify` checks;
  each Linux file keeps its `.asc`, and the signing key stays `mirada-signing-key.asc`.

### Fixed

- **On macOS, Settings and About are in the Mirada menu**, the one named after the app, where
  every Mac app keeps them. They were meant to be there since 0.2.0, but macOS's JavaFX refused
  Mirada's way in.

- **A click inside a right-click menu but on none of its items closes it**, as a click outside it
  does: on its edge, its padding or a separator, in a submenu too.
- **An image too large for the memory left is refused with a message** naming its size, how much
  memory it needs and how much is free, read from its header before it is decoded, instead of
  running out of memory and leaving the window stuck; an animation too long to hold shows as a still,
  decided before its frames are decoded where the file says how many there are.
- **The sidebar never shows the details of an image you have moved on from:** a read that comes
  back late is dropped, even for the same image turned since.

- **`mirada --help` and `--version` exit** on the JVM build (Intel Macs, development runs); they
  printed and then waited.
- **Coloured text and highlighted rows read better.** Accent, warning, success and error text,
  and the white text on a highlighted menu row or selection, now reach 4.5:1 against what they
  stand on in the light and dark themes (the light theme's blue was 4.0:1), and the system accent
  on macOS and Windows is adjusted by the same rule. Pressing Tab shows one focus ring, in the
  accent, around the control it reached.
- **A click that closes a menu is no longer lost.** Clicking elsewhere in the window while a menu
  is open closes it and also does what the click does: a click on a thumbnail shows that image,
  and a right-click opens its own menu at once. Only one right-click menu shows at a time.
- **Closing the viewer closes its other windows** (About, Settings, Keyboard Shortcuts, Bookmarks
  and Notes, Debug Log, Report a Problem): one left open used to keep Mirada running with no viewer.
  The viewer's decoding and thumbnail threads now stop with it too.
- **The Bookmarks and Notes window opens when only a folder is marked.** A folder bookmarked or
  noted with no image marked in it made the window fail to list anything.
- **A settings or bookmarks file that will not read is no longer lost.** One that will not decode is
  kept beside it as `….corrupt.bak`, and Mirada starts from the defaults; one that cannot be read at
  all is left alone, where before the next bookmark could replace every mark in it.
- **An error no code caught is said over the window** and written to standard error, instead of
  passing unseen.
- **A click anywhere outside a menu closes it.** On Linux a click on the image could leave the
  right-click menu open, and each further right-click opened another beside it. Any press in the
  window now closes its open menus, the right-click menus and the header's and zoom menus alike.
- **The minimize, maximize and close buttons are legible in the dark theme on Linux.** JavaFX drew
  them by the system's light or dark setting, not Mirada's theme, so a dark theme over a light
  setting left them dark grey on the dark header bar; they now follow the theme.

## [0.3.0] - 2026-11-05

### Added

- **The command palette opens with M-x too** (Alt+X; Option+X on macOS), besides Ctrl+Shift+P and
  F1, and **its keys are yours to choose**: Settings → Keys → Command palette adds a key by pressing
  it, or takes one off by pressing it again; or edit `palette.keys` in `settings.properties`. A key
  chosen there wins over what it did before.

### Changed

- **The thumbnail strip fills four to fifty times faster with photos**: a camera's or phone's JPEG
  carries a small copy of itself, and the strip now shows that (when it is large enough and the
  photo's shape) instead of decoding the photo. Up to four thumbnails are made at once, the ones on
  screen first, and those scrolled past before they were made are no longer made at all.

### Fixed

- **Windows: Mirada starts on a PC without the Visual C++ runtime.** 0.2.x needed it installed
  and otherwise failed at once ("vcruntime140.dll was not found", or exit code 0xC0000135); the
  three DLLs now come with Mirada.
- **The thumbnail strip no longer disappears when it is moved from the side back to the bottom.**
- **Copy works on a greyscale PNG**: it did nothing, as the clipboard takes only colour pixels; it
  now goes as colour.

## [0.2.2] - 2026-11-05

### Fixed

- **Linux x64: Mirada starts again on Debian 13, Ubuntu 24.04 and 22.04.** 0.2.0 and 0.2.1 were
  built on Ubuntu 26.04 and needed its glibc 2.43 ("version `GLIBC_2.43' not found"). The arm64
  packages were not affected.

## [0.2.1] - 2026-11-05

### Fixed

- **Linux: the deb upgrades and uninstalls.** Installing a new version over 0.1.0 or 0.2.0 failed
  with "pre-removal script subprocess returned error exit status 2", as did removing them: their
  removal script did not parse. Installing this version over either works (dpkg warns about the old
  script once).

## [0.2.0] - 2026-11-05

### Added

- **macOS: a menu bar.** File, Image, View, Go and Help hold every command, with Preview's ⌘ keys
  beside them and ticks on what is on (the panels, the order); About and Settings… (⌘,) are in the
  Mirada menu, and the Help menu's search finds any command by name. The header's ☰ menu is gone
  on a Mac.
- **Go to Image** (Ctrl+P, ⌘P): the palette over the folder's file names, the current one under the
  cursor; type part of a name and press Enter to show it.
- **Open Recent** (Ctrl+Shift+O, ⇧⌘O): the palette over the last ten folders, by name, the path under
  the list.
- **Copy** (Ctrl+C, ⌘C): the image as it stands on screen, turned as shown, and its file, so it
  pastes into an app as a picture and into a folder as the file.
- **Show in Finder / Show in File Explorer / Show in Folder**: the image's folder in the file
  manager, with the image selected.
- **Undo Move to Trash** (Ctrl+Z) on Linux: puts the last image moved to the Trash back where it
  was, and again for the one before, up to twenty. The Recycle Bin and the Mac's Trash do not say
  where a file went, so there it is put back from the desktop's own.
- **Drag a photo out**: a fitted image, or a thumbnail, drags its file into a chat, a mail or a
  folder. Zoomed in, dragging still pans.
- **The thumbnail strip can stand down the left side and list file names instead of pictures**:
  Thumbnails at the Side and Names Instead of Thumbnails, in the palette, the menus and Settings.
  Names load no thumbnails at all, which suits a folder of thousands.
- **Names under thumbnails**: each thumbnail can have its file name centred under it, along the
  bottom or down the side (Names Under Thumbnails, in the palette, the menus and Settings).
- **The header names the folder being shown**, under the file name, with its whole path as the
  tooltip.
- **Icons in the menus**: the main menu, the right-click menu and the zoom menu show each command's
  icon, and settings and panels are ticked when on.
- **A checkerboard behind transparent images**, so their transparent parts show as such.
- **Screen readers name the icon buttons** in the header and the floating controls.
- **A saved edit keeps the photo's colour profile**, in JPEG and PNG: a wide-gamut photo (an
  iPhone's Display P3, a camera's Adobe RGB) no longer saves duller than it was in apps that manage
  colour. Read from JPEG, PNG, WebP, HEIC and AVIF.

### Changed

- **A trackpad pans and swipes**: pinch to zoom, two fingers to move about a zoomed-in image, and a
  sideways swipe for the next or previous image when there is nothing to pan. A mouse wheel still
  zooms, and Ctrl or ⌘ with any scroll zooms (a Windows touchpad's pinch arrives that way).
- **macOS has Preview's and Finder's keys** besides Mirada's own: Return renames, ⌘I shows the
  properties, ⌘R and ⌘L rotate, ⌃⌘F is full screen; the function keys still work. Ctrl+R and
  Ctrl+Shift+R rotate on every platform.
- **The header follows the platform**: no full-screen button on a Mac, whose green window button
  is one, and the title on the left on Windows, as its own title bars have it.
- **macOS and Windows: the system's accent colour** for the current thumbnail, the palette's
  highlighted row and every selection, in place of a fixed blue, and followed as it changes. A pale
  or deep accent is adjusted for text so it stays legible. Linux keeps the blue.
- **Settings are kept where each platform keeps them**: `~/Library/Application Support/Mirada` on
  macOS and `%APPDATA%\Mirada` on Windows, moved there from `~/.mirada` on the first start. Linux
  keeps `~/.mirada`.
- **Windows calls it the Recycle Bin**: "Move to Recycle Bin", and so do the messages.
- **The window opens where it was**, at its size, and maximised if it was; a place no longer on any
  screen (a monitor unplugged) is left to the system.
- **The pointer hides in full screen** after the same rest as the floating controls.

### Fixed

- **macOS: an image opened from Finder shows**: a double-click, "Open With" or a file dropped on the
  Dock icon opened an empty window in 0.1.0, because the file never reached Mirada. On an Intel
  Mac, the file reaches Mirada only when it is already open.
- **macOS: Move to Trash has a key**: ⌘⌫, as in Finder. Its Delete key is Backspace, which steps
  back an image and never deletes.
- **macOS and Windows: Escape no longer closes the window**; it stops the slideshow and leaves full
  screen. Linux keeps GNOME's habit.

## [0.1.0] - 2026-11-01

The first version: open a photo, look, arrow through its folder, close.

### Added

- **WebP, TIFF and PSD**, alongside JPEG, PNG, GIF and BMP. An animated WebP shows its first frame.
- **HEIC, AVIF and JPEG XL**, through libheif and libjxl, built from source for each platform and
  bundled (3–4 MB): nothing to install, and the same versions everywhere. JPEG XL decodes on every
  core.
- **The packaged app shows the first image about an eighth of a second after launch** (Linux,
  measured): it is compiled ahead of time into a native executable (GraalVM, with JavaFX linked in
  by StaticFX) on Linux, Windows and Apple silicon, and uses a third less memory. Intel Macs get a
  jlink runtime with an AOT cache trained across every format.
- **JPEG decodes two to three times faster**, through libjpeg-turbo (bundled, like the other
  codecs); JavaFX still takes the CMYK and 12-bit files it declines. A 24-megapixel photo opens
  in about 170 ms from launch.
- **The first image decodes while the window is still being built**, for every format but PNG,
  GIF and BMP, so a large photo is often ready before the window is.
- **An editor** (E): crop, freely or held to a shape (square, 5:4, 4:3, 3:2, 16:9, or the
  original's), turn and flip, then save the result as a new file in JPEG, PNG, TIFF or BMP. The
  original is untouched unless you choose it in the save dialog. Every step has a key, and every
  step can be undone (Ctrl+Z) and redone (Ctrl+Shift+Z or Ctrl+Y), Reset included.
- **A saved edit keeps the photo's EXIF**: camera, lens, exposure, date and location, from a JPEG,
  HEIC, AVIF, WebP, PNG or JPEG XL, into a JPEG or PNG. It is marked upright and given the edit's
  size, and the old thumbnail is left out.
- **Animated WebP, AVIF and JPEG XL play**, as GIFs already did. The still shows at once and starts
  moving when the rest of the frames are in.
- **WebP opens ten times faster**, through libwebp (bundled): a 24-megapixel WebP in about a fifth
  of a second instead of two.
- **JPEG XL shows in the right colours**: it is converted to sRGB like every other format, rather
  than shown in whatever colour space it was stored in.
- **Move to Trash** (Delete), **Rename** (F2), **a slideshow** (F5, full screen, at the speed set in
  Settings), and **sorting by name, date or size**, reversible and remembered.
- **Keep the zoom when stepping** (Z), to compare the same detail across a burst of shots; and the
  arrow keys pan a zoomed image (Shift+Left and Right, Up and Down).
- **A Keyboard Shortcuts window** (Ctrl+?), listing every key from the same table the keys run on.
- **Stepping back is instant further back**: the last two dozen images leave a preview behind,
  shown at once while the full resolution decodes again. Thumbnails of JPEGs decode at an eighth
  of the size.
- **Installers**: deb, rpm and tar.gz for Linux (x64 and arm64), dmg for macOS (Apple silicon and
  Intel), msi for Windows, each registering Mirada for the image types it opens. Not signed yet.
  On macOS, a double-click in Finder, "Open With" and a file dropped on the Dock icon open the
  image, at launch and while Mirada is running.
- **An icon**, in the family of Editora, Termina and Torrenta: a teal iris in a periwinkle eye.
- **32-bit BMPs with transparency open.** JavaFX's own decoder fails on them; Mirada now hands
  any file JavaFX cannot decode to ImageIO before calling it an error.
- **A file whose metadata cannot be read still opens.** A failure inside the EXIF reader no longer
  takes the image with it, and anything unexpected on the way to the screen is shown and logged
  rather than leaving the previous image up.
- **Opening a file opens its folder.** The images around it are listed in natural name order, so
  `IMG_9` comes before `IMG_10`, and hidden files are left out. Opening a folder starts at its first
  image.
- **Photos are turned upright from their EXIF orientation**, including the mirrored ones.
- **A window laid out as GNOME Image Viewer's.** A header bar with the file name, full screen,
  rotate, properties and the main menu, drawn in the title bar where the platform allows; floating
  previous/next and zoom controls over the image that fade when the pointer rests.
- **A properties sidebar** (I): folder, position, image size, format, file size, dates, and for
  photos a camera card (camera, lens, date taken, exposure, aperture, ISO, focal length, flash,
  location) and every metadata tag under All Metadata.
- **A thumbnail strip** (T), closed by default: the folder's images along the bottom, made in the
  background for the ones in view.
- **Settings** (Ctrl+,): theme (follow the system, light or dark), what opens at start, how long the
  floating controls stay. Applied as you change them, saved in `~/.mirada/settings.properties`.
- **About** (F12): version, licence, and the Java, JavaFX and codec versions.
- **Zoom and pan.** The wheel zooms about the pointer, `+` and `-` step through zoom stops, `0` fits
  the window and `1` shows actual size; double-click toggles the two. Drag to pan. Above 200 % the
  pixels are drawn as crisp squares.
- **Rotate** with `R` and Shift+`R`, **full screen** with `F` or F11, and **Escape** to leave full
  screen or close the window.
- **Stepping is instant** for the image either side: they load once the current image is up, and
  the window keeps the previous image on screen until the next one is ready.
- **A command palette** (Ctrl+Shift+P or F1; Cmd+Shift+P on macOS): every command by name, with its
  key and a one-line description, matched as you type. Commands that cannot run right now, such as
  Next Image on the last image, are greyed with the reason. The same palette as Termina and Editora.
- **Open with Ctrl+O, or drop a file or folder on the window.**
- **Light and dark themes** follow the system setting.
