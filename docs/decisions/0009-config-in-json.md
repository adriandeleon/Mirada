# 0009. Config files in JSON, read and written by Jackson as plain classes

Accepted, 2026-11-29. Supersedes [0004](0004-properties-config.md).

## Context

[0004](0004-properties-config.md) kept the settings and the bookmarks in `.properties` files, read
and written with `java.util.Properties`, partly because Mirada had no JSON library to bring in for
them. Pauta 6.2.0's PLAT-14 asks for more: config files are JSON, read and written by Jackson as
plain classes, never built or parsed by hand, with their schema versions and migrations as SET-09
has them. Termina made the same move in its 0.15 (its decision 0013), and Editora has always kept its config
in JSON through Jackson.

By then the config folder held three files: `settings.properties`, `session.properties` (where
Mirada was, SET-08) and `bookmarks.properties`. Everything past the reading and writing works over
their flat keys: the migration steps, the three-way merge of two processes' settings (SET-05) and
the import's parts (Preferences, Keys, Bookmarks).

## Decision

- **jackson-databind**, Editora's and Termina's version, and one `ObjectMapper` (`ConfigJson`): it
  passes over a field this build does not know, refuses anything after the object, writes keys
  sorted and indented with `\n` on every system, so a file changes only where a value did.
- **`settings.json` and `session.json` are one value per key**, the dotted keys the code, the docs
  and a user's hand edits already use (`"theme" : "dark"`, `"keys.go.next" : "n space"`), in a
  plain class with the version as a field and every other key through `@JsonAnySetter`. A true or
  false is written as a JSON boolean and a number as a number when it reads back as the same text;
  every value is read back as text and clamped by the same `xxxOf` readers as before, one value at a
  time, so a bad hand edit is still that setting's default and never a failed start.
- **`bookmarks.json` is a list of marks**, each a plain class (`path`, `folder`, `bookmark`, `note`),
  as a list is what JSON has and numbered keys (`mark.3.path`) were only what properties had.
- **Inside, a file is still its flat keys** (`Properties`): the steps in `Migrations`, the merge and
  the import's sorting of keys into parts are unchanged, and read a `.properties` file of 0.4 and a
  JSON file alike.
- **Each file's version moves by one**, with the identity step (settings 5, session 2, bookmarks 3).
- **An older Mirada's `.properties` file is converted once**: where there is no `<name>.json`, its
  `<name>.properties` is read the old way, brought forward, written as JSON and renamed
  `<name>.properties.bak`. Kept, not deleted, so nothing is lost and a downgrade can be mended by
  hand; renamed, not left in place, so there is one file to edit. A zip exported by 0.4 still
  imports.
- **The module opens `com.mirada.settings` to Jackson and to nothing else**, and the native image
  lists the three classes in its reachability metadata.

## Consequences

- **A value of the wrong kind refuses a bookmarks file whole** (`"bookmark" : "yes"`): it is set
  aside as `bookmarks.json.corrupt.bak`, as an unreadable file always was, and kept. The settings and
  the session read every value as text and do not have this edge.
- **The JVM pays Jackson at start-up**: about 150 ms on a cold JVM to load jackson-databind and
  build its first reader, on the thread that reads the settings while the toolkit starts. The native
  image, which ships, has it compiled in; the jlink image's AOT cache has it loaded.
- **The app grows by about 2 MB**: jackson-databind, jackson-core and jackson-annotations, all
  proper JPMS modules, so jlink links them without moditect.
- **Reflection is in the image**, on one package. The tests run on the class path and cannot see a
  missing `opens`, and a field added to a stored class needs its metadata; both are in
  [`docs/gotchas.md`](../gotchas.md).
- **A JSON file has no comments**, so the line that said "Edit freely; bad values fall back to
  defaults" is gone from the file; the README and the website say it instead.
