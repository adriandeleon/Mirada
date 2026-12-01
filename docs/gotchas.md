# Things that will bite you

What the code does not say by itself, by part of the app. Packaging's are in
[building-and-packaging.md](building-and-packaging.md#things-that-will-bite-you-when-packaging), and
looking at the UI without the desktop in [testing.md](testing.md#looking-at-the-ui-headless).

## Decoding and the first image

- **The first image decodes before JavaFX is up** (`HeadStart`, started from `App.main`). JavaFX's
  own decoder cannot (it asks for the screens' scale), so that head start needs a decoder of ours:
  every format but PNG, GIF and BMP. `ImageCache.load` claims it for that one file; the first claim
  closes the door, so a head start that loses the race gives up instead of holding its pixels.
  `WritableImage` still needs the toolkit: `ArgbPixels` is the toolkit-free form, wrapped later.
- **libjpeg-turbo must not change how a photo looks.** It ignores an embedded ICC profile exactly
  as JavaFX does; the JDK's ImageIO reader converts it, which is why ImageIO is not the JPEG path.
  What TurboJPEG will not decode to 8-bit RGB (CMYK, YCCK, 12-bit) is an `IOException`, and
  `ImageCache` hands the file to JavaFX: the matrix's CMYK JPEG is the test.
- **Animations decode after the still is up.** `ImageCache.animation` decodes every frame of a WebP,
  AVIF/HEIC sequence or JPEG XL on the low-priority thread once the first frame shows, so stepping
  costs no more for an animated file; `ViewerWindow` then swaps frames with `replace`. The frames
  are whole pictures (libwebp and libjxl compose partial ones) and limited to `Animation.MAX_PIXELS`
  in all; a larger animation stays a still. HEIF sequences need libheif 1.20, colour output for JPEG
  XL libjxl 0.9: both are optional bindings, so an older system library still decodes stills.
- **libheif and libjxl turn the image upright themselves; the EXIF orientation must then be
  skipped.** HEIF readers are required to apply the container's `irot`/`imir`, and iPhones write an
  EXIF orientation too; applying both turns the photo twice. `Decoder.turnsUpright` says which
  decoders do it, and `ImageCache` hands those an `Exif.upright()`. The matrix's `heic-grid.heic`
  is laid out as an iPhone's (`scripts/WriteHeicGrid.java`: cropped tiles, irot and EXIF 6, the
  profile on the tiles), and `NativeDecodersTest` checks it is turned once; no real iPhone photo yet.
- **The FFM bindings are hand-written against the C headers.** `heif_error` is returned by value (a
  struct; the handle takes a `SegmentAllocator` first), `JxlPixelFormat` has 4 bytes of padding
  before its `size_t`, and `JxlBasicInfo`'s offsets (`xsize` 4, `ysize` 8, `alpha_bits` 60) are
  libjxl's ABI from 0.7 to 0.12. A version that moves them breaks decoding, not the build:
  `NativeDecodersTest` is what notices. CI sets `MIRADA_REQUIRE_CODECS=1` on Linux and macOS so
  those tests fail rather than skip when a library stops loading.
- **Native access is enabled for `com.mirada`** in the javafx plugin's options (and for the
  classpath in surefire's `argLine`); without it the JDK warns on every launch. A jlink launcher
  will need the same flag.
- **Windows finds a DLL's dependencies beside the program, not beside the DLL.** `jxl.dll` loaded
  by full path cannot find `brotlidec.dll` next to it, so `NativeLibraries.preloadOnWindows` loads
  every DLL in the bundle first, retrying until nothing more loads. Linux and macOS libraries carry
  `$ORIGIN` / `@loader_path` rpaths instead, which `check-codecs.sh` asserts on Linux.
- **libjxl writes to stderr on a bad file** (`decode.cc: invalid signature`). Noise, not a failure.
- **The TwelveMonkeys readers are found by service lookup**, so nothing names their classes.
  `module-info` requires them anyway, or a jlink image would drop them silently, and
  `ImageFormatsTest.everyImageIoExtensionHasAReader` fails if one leaves the pom.

## Showing an image

- **JavaFX ignores EXIF orientation.** Phones store pixels as the sensor read them and tag how the
  phone was held; untreated, portrait photos lie on their side. `Orientation` is "mirror first, then
  turn clockwise", which is the order JavaFX applies a node's `scaleX` and `rotate`, and
  `ExifTest.mirrorThenTurnPutsTheCornerWhereTheTagSays` checks all eight against the tag's
  definition. Change one without the other and the mirrored orientations (2, 4, 5, 7) go wrong
  while the common ones still look right.
- **The window waits for both the pixels and the EXIF before it swaps images.** Showing the image as
  soon as it decodes flashes it sideways for a frame; showing it before it decodes flashes an empty
  canvas. `ImageCache.Entry.ready` completes when both are in, and `ViewerWindow.display` drops a
  result for any image other than the one most recently asked for (`wanted`).
- **A preview stands in at the full image's size.** `ImageViewport` lays out by `imageWidth` and
  `imageHeight`, not the `Image`'s own, so a 1280-pixel preview fills exactly what the full image
  will, and `replace` swaps the pixels without touching zoom or turns.
- **The viewport turns an `ImageView`, it never copies pixels.** The view is laid out unturned at the
  zoomed size and rotated about its centre, so `layoutChildren` places that centre on the centre of
  where the turned image should stand. Sizes the user sees (properties, fit) are the turned ones:
  `contentWidth`/`contentHeight`.
- **The cache holds full resolution, so it is small.** A decoded image is four bytes a pixel: a
  48-megapixel photo is about 190 MB. Three entries (the current image and one either side).
  Downsampled previews for the fitted view would let it hold more; not done.
- **Every image is weighed against the heap before it is decoded** (`DecodeGuard`, PERF-12, Editora's
  `LoadHeapGuard` moved to pictures). Eight bytes a pixel (the ARGB int and the decoder's buffer
  beside it) must fit what the heap leaves, less 64 MB; a heap that looks full is collected once and
  asked again, as what looks used may be images let go. A refusal is a `DecodeGuard.TooLarge`, an
  `IOException`, so the window says it like a broken file. Each decoder asks from its header:
  libjpeg-turbo, libwebp and libjxl before decoding, libheif before the copy into Java (its decode is
  native memory), ImageIO through `ImageReader.getWidth` before `read` (ImageIO.read would allocate
  first), and JavaFX's own decoder only after `ImageHeader` has read a PNG's, GIF's or BMP's size
  off the FX thread, as `new Image` allocates the whole picture before anyone can ask. Every pixel
  array goes through `ArgbPixels.allocate`. An animation's frames stop at `Animation.MAX_PIXELS`,
  and a WebP, which says how many frames it has, is not decoded past its first when they will not
  fit (`Animation.fits`).
- **A strip thumbnail of a JPEG is usually the camera's own** (`Thumbnails.embedded`): IFD1's
  JPEG, taken when it is at least 160 pixels and within 2 % of the photo's shape (`Thumbnails.fits`),
  else the photo at an eighth. metadata-extractor's "adjusted" thumbnail offset counts from the APP1
  segment, not the file, so `Thumbnails.exifTiff` walks the segments to find the TIFF block. On this
  machine's photo folders that took 56–100 % of them and made each 1–5 ms instead of 13–52. The
  queue is newest first and a cell scrolled past releases its request (`Thumbnails.release`).
- **A step tells the strip nothing new by identity** (PERF-08). `FolderImages` keeps the same list
  object from step to step (`List.copyOf` of an unmodifiable list is that list), so
  `ThumbnailStrip.show` compares it with `==` and puts it in only when it is another; `equals` read
  every image of the folder on every step. `HotPathsTest` fails on the old comparison.

## Editing and saving

- **The editor works on a preview and saves from the full image.** `Editor` shrinks the image to
  1600 pixels, makes it upright by the file's orientation (`Edit.upright`, the same "mirror, then
  turn" as `Orientation`), and every turn and flip re-arranges that preview at once. The crop is kept
  as fractions (`Crop`), so the same edit applies to the full image when saving, off the FX thread.
  It takes the window's centre, below the header, so the window's own controls stay usable; while
  it is open, `ViewerWindow.run` refuses what would change the image under it.
- **Saving never overwrites by default.** The save dialog suggests "name (edited).ext" in a format
  Mirada can write (HEIC, AVIF, JPEG XL and WebP become JPEG or PNG); the file is written beside its
  target and moved over it.
- **A saved edit keeps the EXIF, patched in place, never rebuilt.** `ExifBlock` reads the raw TIFF
  block (JPEG's APP1, PNG's eXIf, WebP's EXIF chunk, the HEIF Exif item through iinf and iloc, JPEG
  XL's Exif box) and changes only fixed-size values: orientation to 1, the image sizes to the
  edit's (a SHORT entry widened to LONG in place), and IFD0's link to the thumbnail cut. Nothing
  moves, so maker notes, whose offsets other tools break, survive. `Encoder` puts it into JPEG
  (after JFIF) and PNG (after IHDR), but not a block over JPEG's 64 KB; BMP gets none.
- **A saved TIFF is written by `Encoder.writeTiff`, not ImageIO, around the EXIF block.** The
  block is a TIFF structure whose offsets count from its own header, so the file *starts* with it,
  in its byte order: every offset, maker notes' too, stays true unread. Uncompressed strips and a
  new IFD0 follow, and the header points there; that IFD0 takes the block's IFD0 tags except those
  saying how pixels are stored (`STORAGE_TAGS`), and the profile and XMP as tags 34675 and 700.
- **A saved edit keeps the XMP, as text with a few values changed** (`Xmp`): the orientation to 1
  and the sizes to the edit's wherever it repeats EXIF's (`tiff:`, `exif:`, whatever prefixes the
  packet binds them to), and the xmp: thumbnail, Camera Raw's crop and the extended-XMP note go. A
  packet whose orientation it cannot find to set (another form, a default namespace) is dropped, as
  it would turn the upright picture again. JPEG's extended XMP (past 64 KB) is not carried.
- **A saved edit keeps the ICC profile only while it still describes the pixels.** `IccProfile`
  reads it (JPEG's APP2 segments, PNG's iCCP, WebP's ICCP, the HEIF primary item's colr through
  ipma) and `Encoder` writes it into JPEG, PNG and TIFF beside the EXIF. Mirada shows pixels as
  they are stored, profile unapplied, so carrying it is right for every decoder that leaves them so;
  `Decoder.keepsColours` names the two that do not: libjxl (asked for sRGB) and ImageIO, whose
  TwelveMonkeys WebP reader converts to sRGB. `ImageCache.keepsColours` counts a WebP as ImageIO's
  when libwebp is missing. Only an RGB profile is carried, as the edit is RGB: a CMYK JPEG's profile
  is dropped. A HEIF that gives its colours as nclx codes has no profile to carry; one is not made
  up for it. `NativeDecodersTest` checks each decoder against P3-tagged fixtures.
- **Undo is a history of whole steps** (`History`): each records the edit and the shape. A drag
  records once, when the mouse is released; a run of arrow presses records once, as a "run" that
  joins steps until something else happens. Setting the shape from code (open, reset, undo) goes
  through `Editor.quiet`, or its listener would record a step of its own.

## The window

- **Inter is the interface's face, on every platform** (`Fonts`, Pauta ICON-01, ICON-02). Its four
  faces are under `com/mirada/fonts/inter/` with their `OFL.txt`; `App.start` starts registering
  them on a thread of their own (`Fonts.load`) and waits for them just before the window is shown
  (`Fonts.ready`), which then puts `ui-font.css` on every window's scene as it appears: dialogs,
  menus and tooltips are scenes of their own and share no stylesheet. JavaFX does not fall through
  a font-family list, so without the sheet everything is drawn in the "System" face. The wait
  measured 0 ms on the Headless platform (the faces are in before the window is built), and launch
  to the first image was faster with Inter, about 500 ms against 720, than with "System". Menus pin
  Inter 14px and their keys 11px in absolute pixels (MENU-16): a popup's CSS parent is the node it
  was shown from, and `em` would follow that node's size. The native image needs the `.ttf` files and
  the sheet in its resource metadata, added by hand.
- **Every colour `mirada.css` uses is named once, in the `.root` block at its top** (PLAT-06,
  ICON-08): the rules below use the names, and `StyleContrastTest` fails a fixed colour anywhere
  else. A colour that differs between the themes is a `ladder()` of `-color-bg-default`, as
  `-state-key` is. Cupertino's tinted text and emphasis fills are overridden there, moved the least
  they need to read (ICON-10, ICON-11): tinted text 4.5:1 on both grounds and on its own subtle
  fill, white 4.5:1 on an emphasis fill, and the accent's fill, which is the focus ring too, 3:1 on
  every ground (ICON-12; Cupertino Light's #007aff was 4.0:1 under white). `Accent` applies the same
  rules to the system's accent on macOS and Windows, and gives the stylesheet's values back for
  Cupertino's blue. The test reads Cupertino's palette from AtlantaFX's jar and the overrides from
  `mirada.css`, ladders resolved, and does the WCAG arithmetic. The keyboard's focus ring is one
  `:focus-visible` layer at the end of `mirada.css`, in `-focus-ring`; keep it last.
- **The UI zoom scales pixels, and only pixels** (`UiZoom`, WIN-12, MENU-16). At any zoom but 100 %
  every window gets a copy of `mirada.css`, `ui-font.css` and Cupertino with each `px` length
  multiplied (a `data:` URL; Cupertino is read from AtlantaFX's jar, so the native image's metadata
  lists `cupertino-*.css` beside the `.bss`). A bare number stays its size at every zoom: write a
  size in `mirada.css` with `px` (or `em`), which `UiZoomTest` holds, and leave a border's width
  and a shadow's radius bare on purpose. A size the code fixes goes through `UiZoom.bind`, `pad`,
  `hbox`/`vbox` or the `…Margin` helpers, never a plain `setPrefWidth(620)`. At 100 % nothing is
  read or scaled. A hidden tool window keeps the old sheet until it shows again, when `UiZoom`
  swaps it; a dialog's own pane is swapped too. On the Headless platform a menu taller than the
  1000-pixel screen loops in `FxTestSupport.moveOnScreen`: test a zoomed menu at 110 %.
- **High contrast is a sheet, not a theme** (`high-contrast.css`, ACC-09): Cupertino Dark with the
  roles set to black, white and saturated colours, added last on every window so it beats
  `mirada.css`'s `.root`; the system's accent sheet is left off while it is on. `Theme` follows
  `Windows.SPI.HighContrast` and goes back to the chosen theme as it ends.
- **Editora's themes are Editora's sheets, with Editora's roles put back** (`editora-light.css`,
  `editora-dark.css`, copied from Editora with their rules unchanged): `mirada.css`'s `.root` moves
  Cupertino's accent, warning, success and danger fills, so `editora-roles.css` goes last on every
  window while either is on, as `high-contrast.css` does, and gives Editora's own back as ladders of
  `-color-bg-default`. The system's accent is left off, so the teal stays. `StyleContrastTest` runs
  every contrast rule over both. They are Mirada's resources, not AtlantaFX's: `UiZoom.userAgent`
  hands their bundled URL (the `.bss` in a release) at 100 % and reads them from Mirada's module to
  scale them; the native image's metadata lists the three `.css`. A newer Editora palette is copied
  over both files and the ladders in `editora-roles.css` follow it.
- **Tooltips come from `Icons.tip` and motion from `Motion.play`** (TBAR-14, ACC-04): the one
  400 ms delay, and a fade that jumps to its end while the system asks for reduced motion.
  `UiZoomTest` fails a `new Tooltip`, a `setShowDelay` or an animation started anywhere else. A
  `PauseTransition` that only waits is no motion.

- **Only what the first frame shows is built before it.** The header bar is; the floating controls
  are built on the first pointer movement over the image, the properties sidebar and the thumbnail
  strip the first time they open, About and Settings the first time they are asked for, and the
  folder's tooltip, the menu bar and the window icon run from
  `ViewerWindow.afterFirstPaint`, on the pulse after the first image is shown (or half a second
  after start without one). Building them first measured +40 ms; deferred, +20 ms over the old
  window. Put new chrome behind the same door. `HeaderBar` itself is not the cost: switched off, the
  start-up was the same. The header's three buttons are named, tooltips included, as they are built
  (`Icons.button`, which names a button with its glyph): on the Headless platform that was within
  the runs' noise.
- **No file is read or written on the FX thread** (PERF-01), not even a stat. Listing a folder
  (`ViewerWindow.Listed`, so `open` returns before the folder is there: tests wait for the title or
  the placeholder), a sort by date or size (`Sorting.sort` reads every file's stats; the order comes
  back and `FolderImages.reordered` applies it to the folder as it is by then, on the image showing),
  a rename's move and re-sort, which marks and recent folders are still there, the sidebar's details,
  the Debug Log's export, the window icon (`WindowIcon.load`), the keymap's parse
  (`Keybindings.preload`) and the codec versions (`AppInfo.runtime`, read once) all run on named
  virtual threads (`ViewerWindow.FILES`), the last three after the first paint. Each result whose
  request a newer one supersedes goes through a `LatestOnly` (Editora's, verbatim): its generation is
  checked again on the FX thread, so a late answer never overwrites a newer one (PERF-03). A window
  that has closed drops what still arrives (`released`), as its decoders have stopped.
- **The settings and bookmarks are written on a thread of their own** (`FileWrites`, one daemon,
  `config-files`). A settings write that a newer one overtakes before it runs is skipped
  (`FileWrites.latest`); `App.stop` waits up to two seconds for what is queued, or the daemon would
  be stopped mid-write at quit. The settings are read before the toolkit starts, on `settings-read`
  (`App.readSettings`, PERF-16), and `start` takes them. Tests construct `Settings` without
  `writeOn`, so their writes stay on the calling thread (`FileWrites.direct`), and the window's
  bookmarks follow the settings' choice.
- **`MIRADA_PERF_SAMPLE=1` names what holds the FX thread** (`FxSampler`, PERF-20): it samples the
  FX thread's stack every 5 ms, prints any busy stretch of 100 ms or more with its frames, and at exit
  tallies the busy samples by the deepest `com.mirada` frame. Off, it is one boolean test at start.
- **Settings changes are frequent now; theme changes are not.** The window's place, its panels and
  the zoom of the image on screen are saved to `session.json` as it closes (and from
  `App.stop`, as Cmd-Q may not hide it first), the recent folders on every folder opened (after the
  first paint: writing the session is not start-up's), and every settings change runs every settings
  listener. The session (`Session`) has listeners of its own; a settings listener does not hear it. `Theme.apply` returns at once unless the theme itself changed, as restyling
  every window costs tens of milliseconds.
- **A config file's version is a step, and a newer file is kept, not read.** `settings.json`,
  `bookmarks.json` and `session.json` say their `schemaVersion` (a file without one is 1, as 0.1 to
  0.3 wrote them). Changing what a file holds means bumping its `SCHEMA_VERSION` and adding the step from the
  old version to `Migrations`, the identity for a purely additive key; `MigrationsTest` fails on a
  gap. A file of a newer version is copied to `<name>.v<n>.bak` and the defaults load
  (`ConfigFile.read`); it is left in place until the first change writes over it, so a newer
  Mirada started again before then still finds it. A migrated file is not written back at start:
  the next change writes it at the current version, as writing the settings is not start-up's. The
  one exception is the conversion below, once per file.
- **The config files are JSON, read and written by Jackson as plain classes** (PLAT-14, [decision
  0009](decisions/0009-config-in-json.md)). `ConfigJson` holds the one `ObjectMapper` and the three
  classes (`Flat` for the settings and the session, `StoredMarks` and `StoredMark` for the
  bookmarks); everything past it works over the flat keys as `Properties`, so the steps, the merge
  and the import's parts are what they were. Three traps:
  - **The `opens` in `module-info.java` is invisible to the tests.** They run on the class path,
    where every package is open; a class Jackson fills outside `com.mirada.settings`, or the
    `opens` removed, passes `verify` and fails in the app. Run `scripts/headless-run.sh` on a config
    folder after touching either.
  - **The native image needs each class's fields and methods in the reachability metadata**
    (`ConfigJson$Flat`, `$StoredMarks`, `$StoredMark`, and `Java7SupportImpl` and a few `java.lang`
    types Jackson asks after). A field added to one of them, or a new class, goes there too, or the
    native image reads it as missing; `scripts/native-metadata.sh` records them as a tour loads and
    writes the settings, and a hand-made entry follows the same shape.
  - **A value of the wrong kind refuses a bookmarks file whole.** The settings and the session read
    every value as text and clamp it one at a time (`"slideshow.seconds" : "fast"` is the default),
    but a mark's `"bookmark" : "yes"` is not a boolean to Jackson, and the file is set aside as
    `bookmarks.json.corrupt.bak`. It is kept, not lost.
- **A `.properties` file from 0.4 or before is converted at its first read** (`ConfigFile.convert`):
  read the old way, brought forward by the steps, written as JSON beside it and renamed
  `<name>.properties.bak`. Nothing else ever reads a `.properties` file but an old export's zip
  (`ConfigImport`). A folder Mirada cannot write keeps the old file and converts it next time. A
  `settings.json` beside a `settings.properties` (a hand copy, or an older Mirada run since) wins,
  and the old file is left alone.
- **Jackson costs start-up on the JVM, not in the native image.** Building the `ObjectMapper` and
  its first reader loads most of jackson-databind: about 150 ms on a cold JVM without a CDS or AOT
  archive, on the `settings-read` thread that the window waits for. The native image has it compiled
  in, and the jlink image's AOT cache has it loaded; `scripts/dev-run.sh` pays it every time.
- **Each Mirada process has its own `Settings`, and they meet in the file** (SET-05). `Settings`
  keeps the file's time and size and what it held as it last read or wrote it
  (`ConfigFile.Stamp`); a window coming to the front calls `reloadIfChanged`, and every change
  first takes another process's file with this change on top (`ConfigFile.merged`), so the last
  writer no longer wins whole. One stat each time; nothing is watched in the background. All of it
  runs on the files' thread (`FileWrites`, PERF-01): a change is gathered on the FX thread and put on
  top of the disk's file there, as the difference from the last change written (`lastOurs`), so a
  write skipped for a newer one loses nothing. What another process wrote comes back to the FX
  thread (`Settings.adopt`) with any change made here since on top. `CrossProcessSettingsTest`
  holds both threads apart. The bookmarks do the same by reading, changing and writing the file on
  that thread for every change; a file they set aside is said when they arrive
  (`Bookmarks.takeSetAside`).
- **Import replaces whole parts, never single keys.** `ConfigImport` sorts every key of
  `settings.json` into Preferences, Keys (`keymap`, `palette.keys`, `keys.*`) or this
  computer's own (the window's place, `recent.*`, the last update check, the version), which are
  never imported. A ticked part is taken whole from the zip, so a `keys.<id>` the zip lacks goes;
  an unticked one stays as it is. The live `Settings` and `Bookmarks` are then `reload()`ed, which
  runs every listener as a change would. A new setting is a Preference unless it is listed there.
- **Every setting has a palette command, and every row of the Settings window names it**
  (`SettingsPages.ROWS`, SET-06): `SettingsPagesTest` fails for a command in the `Settings` group
  without a row. A new setting needs its row there (page, card, words), its control in
  `SettingsWindow`, its line in the window's settings listener, and its command, which flips it or
  asks in the palette (`SettingsCommands.choose`).
- **Copy puts the picture as it stands on screen and the file.** `ViewerWindow.copy` turns the
  full image upright by the file's orientation and the user's turns (`Edit.upright`, then
  `Raster.turned`, off the FX thread) and puts it on the clipboard with the file, so an app that
  takes images pastes the picture and a folder the file. JavaFX's clipboard refuses grey pixels (a
  grey PNG loads so): `putOnClipboard` converts those to ARGB. The metadata recording's tours copy
  every image they show (`-Dmirada.tourCopies`), as nothing else there reaches the clipboard.
- **Every dialog goes through `Dialogs.styled`** (WIN-04): a dialog is its own scene and inherits
  nothing. It puts `mirada.css` first on the dialog's *scene*, not its pane: a pane's stylesheets
  outrank the scene's, so on the pane they beat `high-contrast.css`, which `Theme` adds to the
  scene as the dialog shows. It also sets one `ButtonBar` order, `Dialogs.BUTTON_ORDER`, Cancel
  first (WIN-11; JavaFX's default changes with the OS), and words JavaFX's stock buttons from the
  catalog (CONF-14). `DialogsTest` fails for a file that builds a dialog without it.
- **`ButtonData.NO` is a cancel button to JavaFX, and `OK_DONE` and `YES` are default buttons.** The
  unsaved-edit question's Discard is `NO` (so the order draws Cancel, Save, Discard), and Escape
  would answer it: `Confirm.dialog` calls `setCancelButton(false)` and `setDefaultButton(false)` on
  the red action and makes Cancel, or Save, the one default (CONF-13). Answer a dialog in a test by
  `CANCEL_CLOSE`, never `isCancelButton()`. `Confirm.answeredBy` answers a question without one
  (CONF-12).
- **The window buttons on Linux are JavaFX's, and follow the scene's colour scheme, not the
  stylesheet.** An extended window's minimize, maximize and close are drawn by JavaFX
  (`HeaderButtonOverlay`), light or dark by `Scene.Preferences.colorScheme`, which falls back to
  the system's: `Theme` sets it on every window from the theme chosen, or a dark theme over a light
  system draws the light buttons, dark grey on the dark header. An unfocused window draws them
  `#777` in either style; `mirada.css` lightens the dark one, as a scene's stylesheet reaches the
  overlay. To tell the styles apart in a screenshot: focused, dark draws white glyphs, light `#333`.
- **A window covered by others runs at about one frame a second here.** GNOME throttles a covered
  XWayland window's frame callbacks, so every JavaFX animation and even mouse delivery slows to that
  rate: the floating controls seemed to fade seconds late in a test until timestamps showed wake and
  idle on time and only the pulses slow. Judge timing on an uncovered window, or by timestamps.

## Keys, commands and the palette

- **The keys in force are global (`Keybindings.use`), and every window follows its settings into
  them.** A closed window's settings can still change, as an update check that answers late writes
  when it asked, and its listener would put its keymap back over everyone's: in the tests, over the
  Emacs keymap `PaletteKeyboardTest` had just set, so C-n did nothing now and then on macOS. A
  closed window follows nothing (`ViewerWindow.followKeys`).
- **The in-window menu bar takes F10 and a lone Alt, and then the arrows, without the focus.**
  `MenuBarSkin` opens its menu mode from a scene accelerator (F10) and a scene handler (Alt), so the
  window's key filter, which runs first, must leave both alone (no keymap binds them;
  `MenusFxTest.f10AndALoneAltAreLeftToTheMenuBar`). In menu mode JavaFX gives no node the focus:
  the arrows reach the window's filter too, and would step the folder as they walk the menus. The
  filter steps aside while a menu is open or the skin reports a focused menu
  (`queryAccessibleAttribute(FOCUS_NODE)`, `ViewerWindow.menuBarActive`). A test fires the key
  events at the scene's focus owner, which the scene's accelerators see: the Robot's keys go to
  whichever window the Headless platform holds focused, which in a full run is now and then another
  test's, so a test driven by it failed once in a few runs.
- **A command reaches what is out of the Tab order.** All Metadata's `TitledPane` stays out of it,
  as the viewer's filter takes Space and Enter before a focused control would: the
  `view.allMetadata` command unfolds it (KBD-15). Its rows are made only as it first unfolds, so a
  test that looks for a tag's text unfolds it first.
- **A `CustomMenuItem`'s text is not drawn, only its content.** `AppMenus.inWindowRow` sets it all
  the same, to the title without the tick: code and tests that find a row by `getText()` keep
  working. The row lays out its own 22 px icon column, title, spacer and chord (MENU-18), so every
  row of a right-click menu is one too, and a submenu among them carries the same layout as its
  graphic (`AppMenus.submenuRow`); a plain `MenuItem` beside them would put its glyph in another
  column.
- **A `CustomMenuItem` runs only on a click on its content, and its content is narrower than its
  row.** JavaFX hangs the row's action on its content's `MOUSE_CLICKED` and lays the content out at
  its preferred width, left in the row: a click on the row's padding or right of a short chord
  highlighted it and did nothing, and as the press was on a `.menu-item`, `Popups` left the menu up.
  `AppMenus.runsOnReleaseAnywhere` has the row (the content's parent) turn a primary release
  anywhere on it into a click on the content, JavaFX's own way in, and drops the content's real
  clicks so it runs once (`MenusFxTest.aRowRunsOnAReleaseAnywhereOnItOnce`).
- **A highlighted menu row is not the accent in every theme.** Cupertino fills it with the accent,
  under `-color-fg-emphasis`; Editora's pair (the default, Caret & Ink) with `-color-base-1` or
  `-color-base-7`, under the ordinary ink, and its `-color-fg-emphasis` is white in light and near
  black in dark. A rule for what a highlighted row draws uses `-menu-focused-ink`, `-key` or
  `-danger`, which `editora-roles.css` sets back to Editora's colours
  (`StyleContrastTest.aHighlightedMenuRowReadsOnItsThemesHighlight`, against each theme's own fill).
- **A disabled menu row shows no tooltip.** A disabled node gets no mouse events, so its reason
  (KBD-04) would never show. A row that cannot run stays enabled with the `unavailable` style class,
  its reason as tooltip and accessible help, and choosing it says the reason
  (`AppMenus.showAvailability`); a submenu does the same on its own row and greys the rows inside.
- **Search that leaves the FX thread waits for typing to pause.** The Debug Log's find bar uses
  `Debounce` (PERF-23): the search runs once the keys stop for 150 ms. `FxThrottle`, which runs the
  first key at once, is for filters over a list in memory (the Bookmarks window, the Message Log).
- **The stage's style is fixed before it shows.** The menu bar in the title bar (the setting, on by
  default) is read once, as the window is made: switched off, the window keeps the system's title
  bar and the same row goes under it, from the next start (the setting says so).

- **Every command is in `Command`, with a dotted id** (`go.next`, `editor.save`, `help.copyDetails`;
  `<area>.<camelCase>`, KBD-02), its name, its description, its group and where its keys work
  (`Command.Context`: the viewer, the editor while it is open, the Bookmarks and Notes window). The
  key filters, the palettes, the menus and the buttons all run commands from there (KBD-01): the
  editor's tools (`Editor.run`), the Bookmarks window's row actions (`BookmarksWindow.run`) and
  About's Copy details (`help.copyDetails`) included. Translations will key their strings by the id.
- **Keys come from a keymap, never from code** (KBD-09, KBD-11). `keymaps/cua.json` (Mirada's own
  keys), `cua.mac.json` (Cmd for Ctrl, with Finder's and Preview's keys: ⌘⌫ to trash, as a Mac's
  Delete is Backspace, which steps back; Return to rename, as F2 is a brightness key; ⌘L, ⌘I, ⌃⌘F)
  and `emacs.json` bind ids to `KeyChord` tokens, the shown one first, as do `intellij.json`,
  `vscode.json` and `sublime.json` (KBD-10: CUA's file with each editor's keys for the commands it
  has too, each with a `.mac.json`; no file inherits from another, so a key added to CUA goes into
  all four of its copies); `keymap` in the settings picks one. The palette's keys are the
  `palette.keys` setting in every keymap, laid on as the user's, so a keymap's `palette.show` is never
  what opens it: IntelliJ's Find Action, Ctrl+Shift+A, cannot open the palette from the keymap. `Keybindings.layered` is the one place the layers go on: the keymap, its `vertical`
  bindings while the strip stands down the side (`Command.vertical`, set by
  `ViewerWindow.stepAlong`: Up and Down step and Left and Right pan, and `chord()`, the floating
  arrows and the shortcuts window follow), then the user's (`keys.<id>` in the settings, blank to
  unbind, and `palette.keys`). A user key takes the same key from another command where both work.
  `CommandTest.everyShownChordRunsItsCommand` checks every key of every command in every keymap,
  both platforms and both axes, runs that command; `everyKeymapBindsCommandsToKeysOnce` that no key
  is bound twice. A token's modifiers may come in any order; one whose key is a character no key is
  named for (`C-?`) matches that character with or without Shift. The JSON is read with the update
  check's small reader (`update.Json`) the first time a key is pressed or a chord shown, which is
  after the first paint (`TitleBar.finish`), and registered as resources in the native metadata.
- **Settings' list of keys writes a command's keys whole** (KBD-12, `KeymapEditor`, its rules in
  `KeymapEdits`). A `keys.<id>` line replaces all of a command's keys, so adding one writes the
  keys it has now plus the new one; a line that comes out the keymap's own is dropped, so the
  command follows the keymap again. A key another command has is taken from it only after
  `Confirm.reassignKey`, and written as that command's keys without it. The palette's keys are
  `palette.keys`, never `keys.palette.show` (`Keybindings.userLayer`): its row writes them there,
  and no edit may take its last key. The list shows and edits the keys with the strip along the
  bottom (`layered(…, false, …)`): the `vertical` ones are the keymap's alone, never the user's.
  It records through `SettingsWindow.record`, the palette keys' recorder, so one key is waited for
  at a time and Escape or closing the window cancels it.
- **A menu's keys are shown, never registered** (`MenuChord`). JavaFX puts a `MenuButton`'s and
  a context menu's accelerators into the scene, where a bare one fires under the palette's text
  field and any other runs a second time. `MenuChord` is a `KeyCombination` that names the
  command's chord and never matches, so the key filter (`Keybindings.commandFor`) stays the only way in. Styled as Editora's
  `.menu-item-chord`: Inter 11px (`ui-font.css`) in its `-state-key` periwinkle, defined on `.root`
  in `mirada.css`.
- **A press outside a menu closes it and still lands** (`Popups`, Pauta MENU-07). Mirada's own
  right-click menus have auto-hide off (XWayland honours GTK's pointer grab only some of the time),
  so the window's scene closes them on any press, which then goes on: a click on a thumbnail shows
  that image, a right-click opens its own menu. `Popups.show` closes every other menu first, so one
  shows at a time (MENU-06). The Menu key and Shift+F10 open the selected thing's menu from the key
  filter (`Popups.isMenuKey`, MENU-09): the image's, under the strip's current cell or in the middle
  of the image; in Bookmarks and Notes the selected row's, under it, though the keys stay in the
  filter. The platform's own keyboard request (GTK and Windows send one, Headless none) is dropped
  (`Popups.menusByKey`), or a menu would open twice. `MenusFxTest` holds all three.
- **Every icon-only button is `Icons.button` or named by `Icons.name`** (ICON-21, KBD-17, TBAR-01):
  the tooltip and what a screen reader says set together, the tooltip built from the command's
  title and its chord now ("Rotate Right (R)", `Icons.tooltip`, TBAR-03), and rebuilt when the
  palette's keys or the strip's axis change (`ViewerWindow.relabelButtons`). The button wears its
  command's glyph from `Icons.forCommand`, the menus' (ICON-20): the zoom button the glyph of Actual
  Size or Zoom to Fit, whichever it would do; full screen's is the way out while in it, in the menus
  too (`Icons.setFullScreen`). A command without a fitting glyph gets one of its own (MENU-14):
  `MenusFxTest` opens the menus and fails on a row with none. Previous and Next are in the menu
  bar's Go menu too, so the floating arrows are never the only way (TBAR-08).
- **Escape is ours, not the stage's.** JavaFX's full-screen exit key would leave full screen and
  then let the same press reach the key filter, which would close the window.
  `setFullScreenExitKeyCombination(NO_MATCH)` hands it to `Command.ESCAPE`: stop the slideshow or
  leave full screen, and otherwise nothing, on every OS (OS-04). It used to close the window on
  Linux only, GNOME's habit; a difference by OS that no row of Pauta's table allows.
- **A scroll is a wheel's or a trackpad's** (`Scrolling`): macOS reports the fingers
  (`ScrollEvent.getTouchCount`), and those scrolls pan, or swipe once a gesture when there is nothing
  to pan; a wheel zooms. Windows and Linux touchpads report no fingers and so still zoom; Windows
  sends a pinch as Ctrl+wheel. Untested on a real Mac trackpad. A command that cannot run (`Command.unavailable`)
  is greyed with its reason in the palette and disabled in the context menu.
- **The command palette is a port of Termina's, which is Editora's, and the pure parts are verbatim.**
  `FuzzyMatch`, `PaletteKeys`, `TextInputKeys`, `KeyChord` and `MatchText` are Termina's files with
  the package renamed and `PaletteKeys`' localised legend replaced by plain English. A ranking or
  navigation change belongs in all three projects, or the palettes stop agreeing. One fix went the
  other way and is not in Termina yet: `TextInputKeys.actionFor` checks for a null chord, because a
  bare Ctrl or Shift press has none and `Map.ofEntries` throws on a null key.
- **The palette also finds images** (`Command.GO_TO_IMAGE`, `CommandPalette.showImages`): its rows
  are `Row`s, a command or an image of the folder, and file names rank by the same `FuzzyMatch`,
  ties in the folder's order (`orderedImages`). Ctrl+P opens it but does not close it: inside the
  palette Ctrl+P is the Emacs key for the row above, so only the palette's own keys close it from
  the keyboard; Escape closes either.
- **While the palette is up, the scene's key filter stands aside.** Filters run from the scene down,
  so `ViewerWindow.onKey` sees every key before the palette's card does; it returns early while the
  palette shows (or typing "r" would rotate the image) and handles only the palette's own keys, to
  close it, and not even those when the open palette moves or edits by them
  (`PaletteChords.keptByPalette`: a user who binds C-p keeps C-p as the row above in there). Escape
  is the palette's then, not the window's.
- **The palette's keys are the user's** (`PaletteChords`, `palette.keys` in the settings, as
  `KeyChord` tokens: `C-S-p M-x f1` by default, `Cmd-S-p` on a Mac): the user's layer over the
  keymap's `palette.show`, put on before any other user key, so nothing takes them. `onKey` asks them
  before any other key, the editor's too, in the viewer and in the Bookmarks window, which has a
  palette of its own. The first is the one shown (`Command.PALETTE.chord()`), the Mac menu's is the
  first with Cmd, and a setting with no readable key is the default. Parsed on the first key press,
  not at start-up.
- **The palette lists every command** (PAL-02), Escape, Command Palette, the Pan commands, the
  editor's tools and the Bookmarks window's included, greyed with the reason where they cannot run
  (`ViewerWindow.unavailable`: "The editor is not open.", or "Finish editing first" for what would
  change the image under the editor). Those that work where it opened lead its list
  (`Command.inPalette(Context)`).
- **The editor's and the Bookmarks window's own keys stay theirs where no command fits.** The arrows
  move and size the crop (`Editor.onKey`); the Bookmarks window's list moves on the palette's keys
  (`PaletteKeys`), Escape or the cancel chord peels the filter, and Delete removes while the filter
  is empty. Everything else there is a command, so it has a key in the keymap and a row in the
  palette.
- **A list overlay's moves are the keymap's, but not commands.** The palette, its pickers, the
  Message Log and the Bookmarks list move on the arrows, the pages and Ctrl/Cmd+Home and End, and on
  the keymap's `lists` section (`nav.lineDown`, `nav.lineUp`, `nav.pageDown`, `nav.pageUp`,
  `nav.first`, `nav.last`; only Emacs binds them, C-n, C-p, C-v, M-v, M-<, M->). They are not in
  `Command`, so the palette does not list "Line Down" and `everyKeymapBindsCommandsToKeysOnce` stays
  about commands; `keys.nav.*` in the settings rebinds them all the same (`Keybindings.layered`).
  The cancel chord is whatever `window.escape` is bound to (C-g beside Escape in Emacs), and the
  Message Log's copy chord is `image.copy`'s (M-w). CUA binds no moves, so Ctrl+N in a CUA palette is
  nothing: the old fixed Emacs table answered in every keymap (PAL-06).
- **One card at a time in a window's overlay** (`OverlayHost`): the palette, a picker and the
  Message Log all show through it, a second replaces the first (QOPEN-11), and the focus owner from
  before the *first* card is what `hide` gives back. A card shown again (the palette's card turning
  into a picker) keeps its place and does not run its own `onHide`, which would drop the names it was
  just given.
- **The Debug Log's find bar takes its keys before the log and the field do.** `log.find` works in
  `Command.Context.DEBUG_LOG`, read by a scene filter in `DebugLogWindow`, so Ctrl+F (C-s in Emacs)
  finds the next match even from the field (FIND-04). The field's Emacs chords are on only under the
  Emacs keymap (`TextInputKeys.install(field, Keybindings::emacs)`): under CUA, C-f is find and C-a
  select all, not Emacs's forward and line start (FIND-09). A text area draws its selection faintly
  when it lacks the focus, and the match is the selection while the field has the focus, so the
  log's highlight colours are set for both states in `mirada.css` (FIND-05).

## Translations

- **`tr` is never called while a class loads.** The language is chosen as the settings are read,
  after some classes may already have loaded, so a `static final String` set from `tr` would be
  English for good. Constants hold keys; the text is asked for where it is shown
  (`SettingsPages.Row`, `AspectRatio`).
- **The language is fixed for the run.** The window is built once, in one language; choosing
  another in Settings says it applies from the next start. JavaFX words its own dialog buttons by
  the JVM's default locale (below): it ships `de`, `es`, `fr`, `it` and `pt_BR`, so Portuguese
  chosen on a system of another language has English buttons (`pt` finds no `pt_BR`). Their bundles are listed
  for the native image beside `com/mirada/i18n/messages*.properties`.
- **The locale that formats is not the language.** `App.start` sets the JVM's default to
  `Messages.locale`: the system's whole (region and all) unless another bundled language is chosen,
  then the bare language; the catalog formats with `new MessageFormat(pattern)`, the default, never
  a locale made from the language code (INTL-14). A Japanese system with English menus keeps
  `ja_JP`, so JavaFX's own dialog buttons are Japanese there.
- **A `choice` with a `1#` first limb words 0 as one.** `ChoiceFormat` gives a number below the
  first limit the first limb, so `{0,choice,1#1 file|1<…}` says "1 file" for 0: every count starts
  with a `0#` limb (`MessagesTest.aCountIsAChoiceInEveryLanguageAndNeverAnS`).
- **A value with a placeholder is a `MessageFormat` pattern; one without is shown as written.** So
  an apostrophe is doubled only beside a `{0}` (`l''image {0}`, but `l'image`), and a count is
  `{0,number,integer}` (grouped, "1,234 images") while an identifier is `{0,number,#}`. Plurals are
  a choice: `{0,choice,1#1 image|1<{0,number,integer} images}`. `MessagesTest` holds the
  apostrophes and that each language keeps the base's placeholders.
- **The palette finds a command by its English words too.** `Command`'s keywords and the settings
  rows' stay English, so someone who knows the English name, or reads a guide, still finds it.

## Bookmarks and notes

- **Bookmarks and notes are Mirada's, never the file's** (`Bookmarks`, Editora's bookmarks and
  personal notes moved to pictures). One mark per path, image or folder: bookmarked, a note, or
  both; with neither it is dropped. Paths are kept absolute and normalised, as `FolderImages` lists
  them, so `indexOf` finds a mark in the open folder. The file is read after the first paint, off
  the FX thread (`ViewerWindow.showMarks` does nothing before, so the first image never waits for
  it). A change applies to the marks in memory at once, then on `FileWrites`' thread reads the file
  again, makes the same change to what it holds and writes it, so a second window's marks survive;
  what was written comes back as the marks unless a later read or change was asked for since
  (`Bookmarks.current`, a generation guard). So the change is a function of the marks
  (`Bookmarks.toggled`, `renamed`), applied twice, never a value computed from memory. A rename in Mirada
  carries the mark (`Bookmarks.moved`); a file moved or renamed elsewhere loses it, and a mark
  whose file is gone is kept (an unplugged drive) but left out of Go to Bookmark. The badge over
  the image (`MarksBadge`) is built the first time a shown image has a mark. The Bookmarks and
  Notes window (`BookmarksWindow`, Editora's two tool windows in one) lists them by folder, the
  rules in `BookmarkList` (latest folder first, images by name, every word in name, folder or
  note); it is built when first asked for and reads the file again each time it is brought up. Its
  keys stay in the filter field, as the palette's do: the list is not focus-traversable. The filter
  makes the list again through an `FxThrottle` (Editora's, PERF-06): the first key at once, then at
  most every 150 ms while typing goes on, so tests flush it (`BookmarksWindowTest.filterBy`). Whether
  each mark's file is there is looked up off the FX thread when the marks change or the window is
  brought up (`BookmarksWindow.gone`), never per key. Remove asks nothing (CONF-07): the window
  keeps what it removed, 20 deep, and Undo Remove puts the last back (`Bookmarks.restore`, at the
  end of the order). With nothing to undo its key is left to the filter field, whose own undo it is.

## Platforms

- **One Mirada per config folder, and the check is one file test.** `App.main` asks
  `SingleInstance.handOff` before anything decodes: with no `instance.sock` in the config folder
  (or, for a folder whose path is too long for a socket, in the temp folder) it returns at once and
  loads no networking classes. Becoming the one that listens (`claimInBackground`) runs on a thread
  of its own: the folder's `instance.lock` (`InstanceLock`, byte 0 exclusive for the primary, byte 1
  shared by every other) decides who binds the socket, so two launches in one instant never take it
  from each other, and a crash leaves a socket nobody answers, which the next primary removes.
  Measured headless, interleaved with the commit before, under load: 650 against 660 ms to the first
  paint, within noise. **A thread waiting in `accept()` held the JVM's exit back by about 300 ms**;
  a shutdown hook closes the socket first. A measured start (`MIRADA_PERF`) or a tour (AOT training,
  the smoke tests) never hands off, so a Mirada you have open cannot swallow a training run; a dev run
  on your own config folder does, so use `--dev` or `--new-instance` beside your own Mirada. macOS's
  Finder and `open` never make a second process: their Apple Event reaches the running app
  (`MacOpenFiles`). `scripts/headless-run.sh` uses a throwaway config folder, so it is always alone,
  and `dev-run.sh` now hands Mirada's own options to the app, not the JVM.
- **The programs Mirada starts get the login shell's `PATH` after its own** (`ToolPath`, CLI-10): the
  shell (`$SHELL -l -i`) is asked once, the first time a program starts, never at start-up. Its own
  comes first so a launcher's or the headless runs' stubs still win; Java looks a program up on its
  own `PATH`, not the child's, so `ToolPath` resolves it to a full path too. Windows keeps its own.
- **Ask `Os`, never `os.name`** (OS-02): `Os.isMac()` and its kin are what Mirada *behaves* as, which
  `Os.override` or `-Dmirada.os=mac` move for a test (`SameOnEveryOsFxTest` runs the window as each);
  code that loads a native library, starts a program or registers with the system asks `Os.host()`,
  which no override moves, or a test run as macOS looks for a `.dylib` on Linux. A `static final`
  copied from `Os.isMac()` would freeze it for the run: ask where it is used.
- **The config folder is `~/.mirada` everywhere** (SET-07). 0.x kept it in `~/Library/Application
  Support/Mirada` and `%APPDATA%\Mirada`; `App.main` moves that folder once when `~/.mirada` is not
  there (`ConfigDir.adoptOldFolder`, one `exists` on macOS and Windows, none on Linux), copying it
  when it is on another drive. Only for the default folder: a `--config-dir`, `--dev` or
  `MIRADA_CONFIG_DIR` run moves nothing.
- **Windows' executable has no console.** The StaticFX feature links the native image
  `/SUBSYSTEM:WINDOWS`, and jpackage's launcher is a GUI one, so `--help` printed nowhere.
  `WindowsConsole.attach` (`AttachConsole(ATTACH_PARENT_PROCESS)` through FFM, then `CONOUT$`) runs
  for every launch that prints, only when standard output or error has no handle, so a redirect
  still works. Its `jint(jint)` downcall is in the native metadata by hand. Not run on Windows yet.
- **Every launch enters through `Launcher`, a plain class** (PERF-16): the native image, the jlink
  image, `javafx:run`, the AOT training run and `scripts/dev-run.sh`. Started as an `Application`,
  the JDK's launcher starts the toolkit before `main`, so the settings read `main` begins would follow
  it instead of overlapping it. Measured headless (2026-11-16, `measure-startup.sh -n 11`, two pairs
  run in turn): 641 against 711 ms and 491 against 572 ms to the first image from `Launcher`; an
  earlier build had measured the other way (611 against 563), so measure again when the start-up
  path moves. The window class stays `com.mirada.App` (`StartupWMClass`): JavaFX names it after the
  `Application` class, not the main class. `--help` and `--version` still `System.exit`, for a
  launch from `App` itself.
- **`java.awt.headless` is decided in `App.main`, as the first statement**, before `HeadStart` can
  touch ImageIO: headless on Linux only (`Awt.headless`). macOS needs AWT for Move to Trash
  (`Desktop`) and printing, Windows for printing ([decision 0007](decisions/0007-print-through-the-desktops-dialog.md));
  AWT's toolkit itself loads only when a file is first trashed or printed. ImageIO and `BufferedImage` are `java.desktop` and need no display; tests are
  headless on every platform through surefire's `java.awt.headless`.
- **Printing never runs in a test, and must not.** Under a headless AWT, `javafx.print`'s
  `showPrintDialog` shows nothing and answers yes, so the page goes straight to the default
  printer: the tests' AWT is headless on every OS. `FxTestSupport.start` puts a printer that throws
  in place (`ViewerWindow.printWith`), `CommandSweepTest` leaves Print out, and
  `ViewerWindowTest` prints into a stand-in. GTK's own path is tested through its export action
  (`GtkPrint.run` with a file), which writes the PDF with no dialog and needs no display; never use
  `GTK_PRINT_OPERATION_ACTION_PRINT`, which prints at once.
- **GTK's print operation runs on the FX thread**, which is GTK's main thread under glass, and
  blocks there in a nested main loop until the dialog closes and the page is drawn; JavaFX keeps
  painting meanwhile. Its `draw-page` upcall must never throw (an exception in an FFM upcall ends
  the process), so `GtkPrint.drawPage` keeps the failure for `print` to report. The dialog has no
  parent window: glass does not hand out its `GtkWindow`.
- **Move to Trash is three implementations.** Linux follows the freedesktop.org spec itself (info
  file first, created exclusively to reserve the name, then an atomic move) and leaves a file on
  another drive to `gio trash`; Windows calls `SHFileOperationW` through FFM with undo; macOS uses
  AWT's `Desktop`, AWT being headful there. Only Linux's is tested here (`TrashTest`, against a
  temporary trash). Only Linux's can be undone (`Trash.restore`, `Command.UNDO_TRASH`): Mirada
  wrote the info file, so it knows where the file went; it never overwrites a file that came since.
  A file sent to `gio trash` (another drive) cannot be, nor the Recycle Bin's or the Mac's, whose
  Trash needs Full Disk Access to read.
- **macOS does not pass a double-clicked file as an argument.** Linux (`Exec=… %f`) and Windows do.
  macOS sends an "open documents" Apple Event, which AppKit gives the application's delegate,
  JavaFX's `GlassApplication`. Since JavaFX 25 (JDK-8354631) that delegate answers
  `application:openURLs:`, which AppKit prefers to `application:openFiles:`, and only posts an
  `AWTEmbeddedEvent` notification with each URL, for an AWT embedded in JavaFX: glass's own
  open-files event (`Application.EventHandler.handleOpenFilesAction`) never fires, and AWT's
  `Desktop` handlers start too late for the event that launched the app. So 0.1.0 opened nothing from
  Finder (jpackage's launcher had hidden it before the native image replaced it), and so did a glass
  handler. `MacOpenFiles` observes the notification itself: an Objective-C class made at run time
  through FFM, its method an upcall, registered from `App.main` before `launch`; files that arrive
  before the window are held until `App.start` asks. A file named on the command line also arrives
  as an event and is dropped once (`besides`). The upcall, its lookup and the `objc_msgSend` shapes
  are in the native metadata by hand: the tracing agent never sees a Finder event. Proved on CI's
  Macs, not by hand: the smoke test given `Mirada.app` opens a fixture through `open -a`, then
  again in the running app. If JavaFX starts calling `openFiles:` again, check this is not doubled.
  **The JVM image (Intel) misses the launching file**: jpackage's launcher (`JLI_Launch`) starts
  Java on a second thread while the main thread waits without AppKit, and the event comes and goes
  in between. Files sent to a running Mirada arrive; the smoke test warns there and fails the
  native image.
- **The macOS menu bar is JavaFX's system `MenuBar`, the application menu is glass's.** `AppMenus`
  builds File, Edit, Image, View, Go, Bookmarks and Help from `Command` after the first paint,
  unmanaged in the scene (it draws nothing there); Windows and Linux get the same menus in the
  window (`AppMenus.inWindow`), and the header holds no menu on a Mac (WIN-03). No item
  has a key equivalent (Pauta MENU-02): the native menu would take the key before `onKey`, and a
  bare one while the palette's field has focus. Each chord is written into its item's title instead
  ("Rotate Right   R", `AppMenus.title`, MENU-15), as the native menu draws text only (and so no
  icons); a Cmd key reaches `Keybindings.commandFor` like any other. Items grey, and their titles are
  written again, only while their menu is open (`onShowing`, by `Command.unavailable`). JavaFX gives no way into the application menu (Hide, Quit), so `MacAppMenu`
  gets it from `com.sun.glass.ui.mac.MacApplication.getAppleMenu`, by reflection, since that
  package exists only in macOS's JavaFX. `MacApplication` is package-private, so even its public
  method throws `IllegalAccessException` until `setAccessible(true)`, on the JVM and in the native
  image alike; until 0.5.0 it was only exported, and About and Settings never reached the menu
  (issue #6). macOS's launchers pass `--add-opens
  javafx.graphics/com.sun.glass.ui.mac=com.mirada` (the pom's `glass.mac.option`, a harmless `-D`
  elsewhere, as the open would warn; `dev-run.sh` and `aot-train.sh` add it on Darwin, and the
  AOT cache needs training and launch to agree), and the native image has the method in its
  reflection metadata, added by hand. Checked on a Mac (macOS 27, arm64, the native image).
