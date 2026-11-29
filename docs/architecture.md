# Architecture

How Mirada is put together: its packages, its decoders and where their native libraries come from.
How it is built and shipped is in [building-and-packaging.md](building-and-packaging.md), what will
bite you in each part in [gotchas.md](gotchas.md), and why the larger choices were made in
[decisions/](decisions/README.md).

## Packages

| Package | What |
|---|---|
| `com.mirada.folder` | The "document": the images in one folder, in the chosen order (`Sorting`: natural name order, date or size), and which one is showing (`FolderImages`, `NaturalOrder`, `ImageFormats`) |
| `com.mirada.i18n` | Every string the interface shows, by key (`Messages.tr`): `messages.properties`, English, the base, and `messages_es`, `_pt`, `_fr`, `_it`, `_de` over it, held to the same keys by `MessagesTest`. The language is the one Settings names, else the system's, else English, chosen as the settings are read and fixed for the run; the JVM's default locale follows it, so JavaFX's own dialog buttons match |
| `com.mirada.image` | Loading: decoded images cached by path (`ImageCache`), EXIF orientation and the camera line (`Exif`, `Orientation`), the sidebar's camera card and every metadata tag (`ExifDetails`), the strip's thumbnails (`Thumbnails`) |
| `com.mirada.edit` | The editor's rules and pixel work, none of it UI: the edit and its order (`Edit`: turn, flip, crop), the crop as fractions (`Crop`) and as a box being dragged (`CropBox`), the shapes (`AspectRatio`), turns and mirrors on ARGB ints (`Raster`), undo and redo (`History`), the EXIF, colour profile and XMP a saved edit keeps (`ExifBlock`, `IccProfile`, `Xmp`, all reading through `Containers`), and writing JPEG, PNG, TIFF or BMP (`Encoder`) |
| `com.mirada.diagnostics` | What Mirada tells about itself: the Message Log behind the status bar (`MessageLog`), the Debug Log that keeps `java.util.logging` and uncaught errors (`DebugLog`), and the Doctor (`Doctor`, DIAG-07): a row for the runtime, each native codec (`image.Codecs`: loaded or not, bundled or the system's, the bundle's version), the config folder, the trash and, on Linux, GTK's print dialog, each a status from a rule and, when not OK, a fix and a link; Help → Doctor shows it (`ui.DoctorWindow`), its checks run on a virtual thread |
| `com.mirada.print` | Print, through the desktop's own dialog (`Printing`): GTK's print operation through FFM on Linux, its `draw-page` painting with cairo (`GtkPrint`); `javafx.print` on macOS and Windows (`FxPrint`); the image fitted and centred on the page (`PrintLayout`) |
| `com.mirada.os` | Platform glue: which OS this is, the one reader of `os.name` (`Os`: `current` for behaviour, which tests override, `host` for native code); the console a Windows launch typed in a shell prints to (`WindowsConsole`); the files Finder opens Mirada with (`MacOpenFiles`) and About and Settings in its application menu (`MacAppMenu`); moving a file to the desktop's trash (`Trash`); the one rule for `java.awt.headless` (`Awt`); showing a file in Finder, File Explorer or the freedesktop file manager (`Reveal`); one Mirada per config folder, a second launch handing its file over a Unix-domain socket (`SingleInstance`), the folder's advisory lock settling which process listens (`InstanceLock`); the programs it starts found on the login shell's `PATH` too (`ToolPath`) |
| `com.mirada.settings` | `settings.json` in the config folder, `~/.mirada` on every OS (`ConfigDir.resolve`: `--config-dir`, `--dev`, `MIRADA_CONFIG_DIR`, the default), the folder 0.x kept on macOS or Windows moved there once (`ConfigDir.adoptOldFolder`): theme, what opens at start, how long the floating controls stay; clamped on read, written through on every change. Beside it, `session.json`: where Mirada was, not what it is set to do (`Session`, SET-08): the window's place, the panels left open, the recent folders, the last update check and the zoom of the last image left zoomed in; never exported. And `bookmarks.json`: the user's bookmarks and notes on images and folders (`Bookmarks`), read after the first paint, re-read before every change so two windows add to each other's. All three carry a `schemaVersion` (`Settings.SCHEMA_VERSION`, `Session.SCHEMA_VERSION`, `Bookmarks.SCHEMA_VERSION`) and are JSON read and written by Jackson as plain classes (`ConfigJson`, PLAT-14), through `ConfigFile`, which brings an older file forward by the steps in `Migrations`, keeps a newer or broken one aside, and converts the `.properties` file of Mirada 0.4 and before once, keeping it as `<name>.properties.bak`; `ConfigExport` and `ConfigImport` write the folder to a zip and put the parts the user ticks back; `EditRecovery` keeps each open editor's unsaved edit in `recovery/` as it is made, for the next start to offer back after a crash (DIAG-08) |
| `com.mirada.ui` | The window (`ViewerWindow`), laid out as GNOME Image Viewer's: the header bar (`TitleBar`: the menu bar on the left on Windows and Linux, in the title bar or, with the setting off, under the system's), the zoom/pan canvas (`ImageViewport`, `Zoom`, `Scrolling`) with floating controls over it (`OnScreenControls`), the properties sidebar (`InfoPanel`, `ImageDetails`) and the thumbnail strip (`ThumbnailStrip`, along the bottom or down the left, pictures or names, as the settings say); every bookmark and note by folder (`BookmarksWindow`, `BookmarkList`); the editor (`Editor`, `CropView`); every command with its id, name, description, group and where its keys work (`Command`), the keys from a bundled keymap (`Keymap`, `keymaps/cua.json`, `cua.mac.json`, `emacs.json`, and IntelliJ IDEA's, VS Code's and Sublime Text's) with the user's own on top (`Keybindings`), the command palette (`CommandPalette`, one in the viewer and one in the Bookmarks window, its card and the Message Log's in the window's `OverlayHost`, one at a time, moved by `PaletteKeys` from the keymap's `lists`), the Debug Log's find bar (`FindBar`, `LogSearch`), the menu bar, the same menus on every OS (`AppMenus`: drawn in the window on Windows and Linux, the system's on macOS; also every right-click menu's rows), `AboutWindow`, the Pauta window (`PautaWindow`: the edition, the conformance and each exception, from `pauta.json` through `com.mirada.PautaConformance`), `SettingsWindow` (its pages, rows and search in `SettingsPages` and `SettingsSearch`; each setting's palette command and Export and Import in `SettingsCommands`), the list of every command and its keys on its Keys page (`KeymapEditor`, its rules in `KeymapEdits`), `ShortcutsWindow`, the rename rules (`Renaming`), the theme, the system's accent colour and high contrast (`Theme`, `Accent`, `high-contrast.css`), the UI zoom, which scales the stylesheets and the sizes the code fixes (`UiZoom`), motion that follows the system's reduced-motion setting (`Motion`), Inter and the stylesheet that names it on every scene (`Fonts`, `ui-font.css`), the symbolic icons, each command's included, and the one way to build and name an icon-only button (`Icons`), menus' closing and the keyboard's right-click (`Popups`) |

## Decoders

Six decoders (`ImageFormats.Decoder`, by extension). JavaFX's own `Image` decodes BMP, GIF
(animated) and PNG in its background thread, and the JPEGs libjpeg-turbo declines; a decoder with
a `fallback()` hands what it declines, or cannot load for, to that one. The rest run on
two decoder threads in `ImageCache`, into premultiplied ARGB ints (`ArgbPixels`) that become a
`WritableImage` without a copy (`PixelBuffer`):

| Formats | Decoder | How |
|---|---|---|
| JPEG | `TurboJpegDecoder` | libjpeg-turbo's TurboJPEG, through FFM; JavaFX for CMYK, YCCK and 12-bit |
| WebP (still and animated) | `WebpDecoder` | libwebp's animation decoder, through FFM; ImageIO for WebP without libwebp |
| TIFF, PSD | `ImageIoDecoder` | ImageIO with the TwelveMonkeys plugins, pure Java |
| HEIC, AVIF | `HeifDecoder` | libheif (with libde265 and dav1d), through FFM |
| JPEG XL | `JxlDecoder` | libjxl, through FFM, on every core via `libjxl_threads` |

The native libraries are found by `NativeLibraries`: first in the folder named by the
`mirada.codecs` system property, then the system's search path, then Homebrew's. Runs and tests set
it to `target/codecs` (`codecs.dir` in the pom); the installers will set it to their own copy.

A missing library is not fatal: its files still list, and open with a message
naming the library. EXIF is metadata-extractor. The libraries come from the codec bundle, built from source
([building-and-packaging.md](building-and-packaging.md#the-codec-bundle),
[decision 0003](decisions/0003-codecs-built-from-source.md)).
