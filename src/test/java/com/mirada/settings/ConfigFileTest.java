package com.mirada.settings;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * A config file that will not read never stops a start and is never lost to one (SET-11), and an
 * older Mirada's {@code .properties} file is converted to JSON once, nothing lost (PLAT-14).
 */
class ConfigFileTest {

    private static final byte[] NOT_JSON = "{\"theme\": \"dark\",".getBytes(StandardCharsets.UTF_8);
    private static final byte[] MALFORMED_ESCAPE = {'m', '=', '\\', 'u', '1'};

    @Test
    void aFileThatIsNotJsonIsKeptAsABackup(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("settings.json");
        Files.write(file, NOT_JSON);
        ConfigFile.Result read = ConfigFile.read(file, Migrations.SETTINGS);
        assertEquals(ConfigFile.Outcome.SET_ASIDE, read.outcome());
        assertTrue(read.properties().isEmpty());
        assertTrue(read.writable());
        assertFalse(Files.exists(file));
        assertArrayEquals(NOT_JSON, Files.readAllBytes(dir.resolve("settings.json.corrupt.bak")));
    }

    @Test
    void bytesThatAreNotUtf8AreSetAsideToo(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("settings.json");
        Files.write(file, new byte[] {'{', '"', 't', '"', ':', '"', (byte) 0xC3, (byte) 0x28, '"', '}'});
        assertEquals(
                ConfigFile.Outcome.SET_ASIDE,
                ConfigFile.read(file, Migrations.SETTINGS).outcome());
    }

    @Test
    void anEmptyFileAListAndTrailingTextAreNotOurs(@TempDir Path dir) throws IOException {
        for (String text : new String[] {"", "null", "[1, 2]", "\"dark\"", "{} {}", "{\"schemaVersion\": \"x\"}"}) {
            Path file = dir.resolve("settings.json");
            Files.writeString(file, text);
            assertEquals(
                    ConfigFile.Outcome.SET_ASIDE,
                    ConfigFile.read(file, Migrations.SETTINGS).outcome(),
                    text);
        }
    }

    @Test
    void aMarkThatIsNotOneMakesAFileNotOurs(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("bookmarks.json");
        Files.writeString(file, "{\"schemaVersion\": 3, \"marks\": [{\"path\": \"/a.jpg\", \"bookmark\": \"yes\"}]}");
        assertEquals(
                ConfigFile.Outcome.SET_ASIDE,
                ConfigFile.read(file, Migrations.BOOKMARKS).outcome());
        assertTrue(Files.exists(dir.resolve("bookmarks.json.corrupt.bak")));
    }

    @Test
    void aMissingFileIsTheDefaults(@TempDir Path dir) {
        ConfigFile.Result read = ConfigFile.read(dir.resolve("settings.json"), Migrations.SETTINGS);
        assertEquals(ConfigFile.Outcome.MISSING, read.outcome());
        assertTrue(read.writable());
    }

    @Test
    void aNewerFileIsKeptAsideAndTheDefaultsLoad(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("settings.json");
        String newer = "{\"schemaVersion\": 99, \"theme\": \"dark\"}";
        Files.writeString(file, newer);
        ConfigFile.Result read = ConfigFile.read(file, Migrations.SETTINGS);
        assertEquals(ConfigFile.Outcome.NEWER, read.outcome());
        assertTrue(read.properties().isEmpty());
        assertEquals(dir.resolve("settings.json.v99.bak"), read.backup());
        assertEquals(newer, Files.readString(dir.resolve("settings.json.v99.bak")));
        assertEquals(newer, Files.readString(file), "the newer file stays where it is");
    }

    @Test
    void settingsStartFromTheDefaultsAndWriteAFreshFile(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("settings.json");
        Files.write(file, NOT_JSON);
        Settings settings = new Settings(file);
        settings.load();
        assertEquals(Settings.ThemeChoice.SYSTEM, settings.theme());
        settings.setTheme(Settings.ThemeChoice.DARK);
        assertTrue(Files.readString(file).contains("\"theme\" : \"dark\""), Files.readString(file));
        assertTrue(Files.exists(ConfigFile.backupOf(file)));
    }

    @Test
    void aBookmarksFileThatCannotBeReadIsNeverWrittenOver(@TempDir Path dir) throws IOException {
        assumeTrue(dir.getFileSystem().supportedFileAttributeViews().contains("posix"));
        Path file = dir.resolve("bookmarks.json");
        String held = "{\"schemaVersion\": 3, \"marks\": [{\"path\": \"/a.jpg\", \"bookmark\": true}]}";
        Files.writeString(file, held);
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("-w-------"));
        assumeTrue(!Files.isReadable(file)); // root reads anything
        try {
            new Bookmarks(file).toggle(dir.resolve("b.jpg"), false);
        } finally {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        }
        assertEquals(held, Files.readString(file));
    }

    @Test
    void anOlderSettingsPropertiesIsConvertedOnceAndKept(@TempDir Path dir) throws IOException {
        Path legacy = dir.resolve("settings.properties");
        String old = "schemaVersion=4\ntheme=dark\nslideshow.seconds=7\nstart.info=true\nkeys.tool.properties=C-i\n"
                + "palette.keys=C-S-p f1\nlanguage=es\n";
        Files.writeString(legacy, old);
        Path file = dir.resolve("settings.json");

        ConfigFile.Result read = ConfigFile.read(file, Migrations.SETTINGS);

        assertEquals(ConfigFile.Outcome.READ, read.outcome());
        assertEquals("dark", read.properties().getProperty("theme"));
        assertEquals("7", read.properties().getProperty("slideshow.seconds"));
        assertEquals("C-i", read.properties().getProperty("keys.tool.properties"));
        assertFalse(Files.exists(legacy), "renamed, not left to be read again");
        assertEquals(old, Files.readString(dir.resolve("settings.properties.bak")), "kept as it was");
        String json = Files.readString(file);
        assertTrue(json.contains("\"schemaVersion\" : " + Settings.SCHEMA_VERSION), json);
        assertTrue(json.contains("\"slideshow.seconds\" : 7"), json);
        assertTrue(json.contains("\"start.info\" : true"), json);
        assertTrue(json.contains("\"palette.keys\" : \"C-S-p f1\""), json);

        Settings settings = new Settings(file);
        settings.load();
        assertEquals(Settings.ThemeChoice.DARK, settings.theme());
        assertEquals(7, settings.slideshowSeconds());
        assertTrue(settings.startWithInfo());
        assertEquals("C-i", settings.keys().get("tool.properties"));
        assertEquals("es", settings.language());
    }

    @Test
    void anOlderFileIsBroughtForwardAsItIsConverted(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("settings.properties"), "schemaVersion=2\nkeys.view.thumbnails=C-t\n");
        Properties read = ConfigFile.read(dir.resolve("settings.json"), Migrations.SETTINGS)
                .properties();
        assertEquals("C-t", read.getProperty("keys.tool.thumbnails"));
        assertNull(read.getProperty("keys.view.thumbnails"));
    }

    @Test
    void aJsonFileBesideAnOldOneIsTheOneRead(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("settings.properties"), "theme=light\n");
        Files.writeString(dir.resolve("settings.json"), "{\"schemaVersion\": 5, \"theme\": \"dark\"}");
        assertEquals(
                "dark",
                ConfigFile.read(dir.resolve("settings.json"), Migrations.SETTINGS)
                        .properties()
                        .getProperty("theme"));
        assertTrue(Files.exists(dir.resolve("settings.properties")), "left alone");
    }

    @Test
    void anOldFileThatWillNotDecodeIsKeptAsABackup(@TempDir Path dir) throws IOException {
        Path legacy = dir.resolve("settings.properties");
        Files.write(legacy, MALFORMED_ESCAPE);
        ConfigFile.Result read = ConfigFile.read(dir.resolve("settings.json"), Migrations.SETTINGS);
        assertEquals(ConfigFile.Outcome.SET_ASIDE, read.outcome());
        assertArrayEquals(MALFORMED_ESCAPE, Files.readAllBytes(dir.resolve("settings.properties.corrupt.bak")));
        assertFalse(Files.exists(dir.resolve("settings.json")));
    }

    @Test
    void anOldFileStaysWhenTheJsonCannotBeWritten(@TempDir Path dir) throws IOException {
        assumeTrue(dir.getFileSystem().supportedFileAttributeViews().contains("posix"));
        Path legacy = dir.resolve("settings.properties");
        Files.writeString(legacy, "theme=dark\n");
        Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("r-x------"));
        try {
            assumeTrue(!Files.isWritable(dir)); // root writes anything
            ConfigFile.Result read = ConfigFile.read(dir.resolve("settings.json"), Migrations.SETTINGS);
            assertEquals("dark", read.properties().getProperty("theme"));
            assertTrue(Files.exists(legacy), "converted at the next read instead");
        } finally {
            Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("rwx------"));
        }
    }

    @Test
    void oldBookmarksBecomeAListOfMarks(@TempDir Path dir) throws IOException {
        Files.writeString(
                dir.resolve("bookmarks.properties"),
                "schemaVersion=2\nmark.0.path=/a.jpg\nmark.0.bookmark=true\nmark.0.note=Lake\n"
                        + "mark.3.path=/b\nmark.3.folder=true\nmark.3.note=Holiday\n");
        Path file = dir.resolve("bookmarks.json");
        Bookmarks bookmarks = new Bookmarks(file);
        bookmarks.ensureLoaded();
        assertTrue(bookmarks.isBookmarked(Path.of("/a.jpg")));
        assertEquals("Holiday", bookmarks.note(Path.of("/b")));
        assertTrue(Files.exists(dir.resolve("bookmarks.properties.bak")));
        String json = Files.readString(file);
        assertTrue(json.contains("\"schemaVersion\" : " + Bookmarks.SCHEMA_VERSION), json);
        assertTrue(json.contains("\"marks\" : ["), json);
        assertTrue(json.contains("\"bookmark\" : true"), json);
        assertTrue(json.contains("\"note\" : \"Lake\""), json);
        assertTrue(json.contains("\"folder\" : true"), json);
        assertFalse(json.contains("\"folder\" : false"), "a false is left out: " + json);
    }
}
