<img src="branding/mirada.png" alt="" width="96" align="left" hspace="14" vspace="4">

# Mirada

**A fast, folder-oriented image viewer.** Double-click a photo, look, arrow through the folder, close.

[![CI](https://github.com/adriandeleon/Mirada/actions/workflows/ci.yml/badge.svg)](https://github.com/adriandeleon/Mirada/actions/workflows/ci.yml)
[![licence: MIT](https://img.shields.io/badge/licence-MIT-blue.svg)](LICENSE)
[![JDK 25](https://img.shields.io/badge/JDK-25-orange.svg)](https://openjdk.org/projects/jdk/25/)
[![JavaFX 27](https://img.shields.io/badge/JavaFX-27-blue.svg)](https://openjfx.io/)
[![platforms](https://img.shields.io/badge/platforms-Linux%20%7C%20macOS%20%7C%20Windows-lightgrey.svg)](#installing-it)
[![docs](https://img.shields.io/badge/docs-mirada--project.dev-0e8577)](https://mirada-project.dev/docs/)
[![Pauta](https://img.shields.io/badge/Pauta-6.2.0%20%C2%B7%20Core-5b8def)](https://mirada-project.dev/docs/pauta/)

Java 25 + JavaFX 27. Built to [Pauta (the adl desktop apps guidelines)](https://pauta-project.dev/), edition [6.2.0](https://pauta-project.dev/6.2.0/), [Pauta conformance: Core](https://mirada-project.dev/docs/pauta/).

An image viewer is the app you open a hundred times a day for three seconds each. Mirada treats the
folder as the document: open one photo and the rest of the folder is already there, in the order
you'd number it, one arrow key away. The image fills the window; the properties sidebar says
which file, where it sits in the folder, how large it is, and what took it.

Mirada's first window was modelled on [GNOME Image Viewer](https://apps.gnome.org/Loupe/) (Loupe):
the header bar, the controls that float over the image and fade, and the properties sidebar all
started from its design.

<br clear="left">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screenshot-dark.png">
  <img alt="Mirada showing a bay at dusk, with the properties sidebar open on the right and the thumbnail strip along the bottom" src="docs/screenshot-light.png">
</picture>

<sub>The real window, drawn at 2× by `scripts/readme-shots.sh`; the pictures in it are drawn by the
website's `gen-sample-photos.py`.</sub>

**The user guide is at [mirada-project.dev/docs](https://mirada-project.dev/docs/)**:
[getting started](https://mirada-project.dev/docs/getting-started),
[the keyboard](https://mirada-project.dev/docs/keyboard), [Settings](https://mirada-project.dev/docs/settings)
and the [FAQ](https://mirada-project.dev/docs/faq). What changed in each release is in the
[changelog](CHANGELOG.md).

## Highlights

- **Fast.** The packaged app shows the first image about an eighth of a second after launch, the
  first image decoding while the window is still being built; the neighbours are decoded before you
  step to them.
- **Every common format, upright.** JPEG, PNG, GIF, BMP, WebP, TIFF, PSD, HEIC, AVIF and JPEG XL,
  turned by their EXIF orientation, animated where the file is. The native decoders (libjpeg-turbo,
  libwebp, libheif, libjxl) are built from source and bundled
  ([formats](https://mirada-project.dev/docs/formats)).
- **The folder is the document.** Natural name order, or by date or size; a thumbnail strip along
  the bottom or down the side; Go to Image and Open Recent by name
  ([the folder](https://mirada-project.dev/docs/the-folder)).
- **Keyboard first, with a command palette.** Every command has a key and a name: Ctrl+Shift+P,
  Alt+X or F1 finds and runs any of them, and Ctrl+? lists every key
  ([the keyboard](https://mirada-project.dev/docs/keyboard)).
- **Crop, turn and flip**, and save the result as a new file that keeps the photo's EXIF, colour
  profile and XMP ([editing](https://mirada-project.dev/docs/editing)).
- **Bookmarks and notes** on images and folders, kept by Mirada, never written into the file.
- **Properties**: file, image and camera details in a sidebar
  ([properties](https://mirada-project.dev/docs/properties)).
- **Rename, Move to Trash, Copy, Show in Folder, a slideshow**, and full screen
  ([files](https://mirada-project.dev/docs/files), [viewing](https://mirada-project.dev/docs/viewing)).
- **The same on every OS, native where it counts**: the menus in the title bar on Windows and Linux
  and in the menu bar on macOS, Finder's and Preview's keys on a Mac, the Recycle Bin on Windows, and
  the system's accent colour everywhere.

## Installing it

Installers for Linux (x64 and arm64), macOS (Apple silicon and Intel) and Windows are on the
[releases page](https://github.com/adriandeleon/Mirada/releases). Each registers Mirada for the image
types it opens. Until the first signed release, each platform asks once:

- **Linux** — `sudo apt install ./Mirada-<version>-linux-x64.deb` (apt fetches what it needs), or
  the `.rpm` with `dnf`. The `.AppImage` runs as it is, on any distribution with GTK 3
  (`chmod +x`, then run it); the `.tar.gz` runs from wherever it is unpacked: `bin/Mirada`.
- **macOS** — open the `.dmg` and drag Mirada to Applications. macOS refuses the first launch of an
  unnotarized app: open **System Settings → Privacy & Security**, find Mirada near the bottom, and
  choose **Open Anyway**.
- **Windows** — run the `.msi`. SmartScreen warns about an unknown publisher: **More info → Run
  anyway**.

On Debian, Ubuntu and their derivatives, Mirada is also in the
[Vitrina](https://vitrina-project.dev) apt repository (amd64 and arm64), so `sudo apt upgrade` keeps
it up to date:

```bash
sudo install -d -m 0755 /etc/apt/keyrings
curl -fsSL https://vitrina-project.dev/vitrina.asc | sudo tee /etc/apt/keyrings/vitrina.asc > /dev/null
sudo tee /etc/apt/sources.list.d/vitrina.sources > /dev/null <<'EOF'
Types: deb
URIs: https://vitrina-project.dev/apt
Suites: stable
Components: main
Architectures: amd64 arm64
Signed-By: /etc/apt/keyrings/vitrina.asc
EOF
sudo apt update
sudo apt install mirada
```

From 0.4.0 the macOS dmg is notarized and opens without **Open Anyway**. Every release carries
`checksums_sha256.txt`, its signature `checksums_sha256.txt.asc` and the key that signed it,
`mirada-signing-key.asc` (also [`packaging/linux/signing-key.asc`](packaging/linux/signing-key.asc)):
`gpg --import mirada-signing-key.asc && gpg --verify checksums_sha256.txt.asc && sha256sum
--check --ignore-missing checksums_sha256.txt` checks a download. Each Linux file has its own `.asc`,
and every download its build provenance: `gh attestation verify <file> --repo adriandeleon/Mirada`.
0.3.0 and earlier have `SHA256SUMS` and `SHA256SUMS.asc` instead.

## Using it

Open a photo or a folder from the command line, with Ctrl+O, or by dropping it on the window; an
empty window has Open Image and Open Folder buttons. Arrow keys step through the folder, the wheel
zooms about the pointer, and dragging pans a zoomed image. On macOS, Cmd takes Ctrl's place.

Every key, and how to change the palette's, is on the website's
[keyboard page](https://mirada-project.dev/docs/keyboard); in the app, **Help → Documentation**
opens the guide, and Ctrl+? lists every key.

## Command line

```
Usage: mirada [options] [files...]

Opens an image with its folder behind it, or a folder at its first image.
Several images open together, to step through just those.

Options:
  -h, --help          print this, and exit
  -v, -V, --version   print the version, build, commit and Pauta edition, and exit
  --config-dir <dir>  keep settings and bookmarks in <dir> (default ~/.mirada)
  --dev               keep them in ~/.mirada-dev, apart from your own
  --new-instance      start a window of its own, even when Mirada is running
  --no-session        open only what is named; Mirada reopens no images, so
                      this changes nothing, and is taken for scripts that pass it
  --report            write a redacted problem report in the current folder,
                      open a prefilled GitHub issue with it, and exit; for
                      when Mirada will not start
  --                  what follows is a file, even if it starts with -

One Mirada runs per config folder: a second launch hands its files to the
running one, which opens them and comes to the front, and exits.

MIRADA_CONFIG_DIR names the config folder too; --config-dir and --dev win over it.
```

## Config folder

Mirada keeps three plain JSON files, meant to be readable and mendable by hand, in `~/.mirada` (your
home folder's `.mirada`) on Linux, macOS and Windows alike. Mirada 0.x kept them in
`~/Library/Application Support/Mirada` on macOS and `%APPDATA%\Mirada` on Windows; the first start
that finds no `~/.mirada` moves that folder there, once.

- `settings.json` — your preferences: the theme, the panels to open at every start, the folder's
  order, the slideshow's pace, the palette's keys. One value per key, the file's version first:

  ```json
  {
    "schemaVersion" : 5,
    "keys.go.next" : "n space",
    "slideshow.seconds" : 5,
    "start.info" : false,
    "theme" : "dark"
  }
  ```

  Every value is checked as it is read, so a bad edit cannot stop Mirada starting.
- `session.json` — where Mirada was: the window's place, which panels were open, the recent
  folders and the zoom of the last image left zoomed in. Not exported with Export Configuration, as
  it describes this computer.
- `bookmarks.json` — your bookmarks and notes, a list of marks by path.
- `instance.lock` and, while Mirada runs, `instance.sock`: how a second launch finds the running
  one and hands it its file. Neither holds anything to read.

Mirada 0.4 and earlier kept `settings.properties` and `bookmarks.properties`. The first start of a
newer Mirada converts each to JSON with the same values and keeps the old file as
`<name>.properties.bak`.

A file that will not read is kept beside it as `<name>.corrupt.bak`, and Mirada starts with the
defaults; one a newer Mirada wrote is kept as `<name>.v<n>.bak`. `--config-dir`, `--dev` or
`MIRADA_CONFIG_DIR` point Mirada at another folder, to try something without touching your own
settings; `--config-dir` wins over `--dev`, and either over the variable.

## Building it

JDK 25 or newer is required (on 26 and later the format check is skipped); Oracle GraalVM 25.4 for
the native image that ships.
The Maven wrapper fetches everything else, including the native codec bundle for your platform from
the project's `codecs-N` release.

```
./mvnw javafx:run                                   # an empty window
./mvnw javafx:run -Djavafx.args=/path/to/photo.jpg  # a photo and its folder
./mvnw verify                                       # tests, null checks, coverage, formatting
./mvnw clean -Pdist,native -DskipTests package      # the app as it ships, in target/dist (GraalVM)
./mvnw clean -Pdist -DskipTests package             # the JVM app, on any JDK 25
```

Add `-Dskip.installers=false` to wrap it into this platform's installers, in `target/installers`.
How the pieces fit together is in
[docs/building-and-packaging.md](docs/building-and-packaging.md).

## Contributing

[CONTRIBUTING.md](CONTRIBUTING.md) says how to build, test and open a pull request, and
[docs/](docs/README.md) how Mirada is built: its architecture, conventions, tests and the things
that will bite you. Coding agents start at [AGENTS.md](AGENTS.md). A bug report is easiest with
**About → Copy details** pasted into the
[bug report form](https://github.com/adriandeleon/Mirada/issues/new?template=bug_report.yml).

## Licence

MIT — see [LICENSE](LICENSE). Third-party notices are in [NOTICE](NOTICE).
