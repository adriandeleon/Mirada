# Decisions

One record for each choice a newcomer would question: what was known, what was decided, and what it
costs. Numbered in order; a record is not edited once accepted, only superseded by a later one.

| Record | Decision |
|---|---|
| [0001](0001-native-image-over-jlink.md) | Ship a GraalVM native image, not the jlink image |
| [0002](0002-libjpeg-turbo-over-imageio.md) | Decode JPEG with libjpeg-turbo, not ImageIO or JavaFX |
| [0003](0003-codecs-built-from-source.md) | Build the native codecs from source, never from a package manager |
| [0004](0004-properties-config.md) | Settings and bookmarks in `.properties` files (superseded by 0009) |
| [0005](0005-no-testfx-yet.md) | No TestFX yet: plain JUnit, JavaFX's Headless platform and our own driver (superseded by 0006) |
| [0006](0006-testfx-and-coverage-gate.md) | TestFX over the Headless glass, and a coverage gate at `verify` |
| [0007](0007-print-through-the-desktops-dialog.md) | Print through the desktop's own dialog: GTK on Linux, AWT headful on Windows |
| [0008](0008-start-empty-not-where-you-left-off.md) | A launch with no file starts empty, not at the image you left on |
| [0009](0009-config-in-json.md) | Config files in JSON, read and written by Jackson as plain classes |
