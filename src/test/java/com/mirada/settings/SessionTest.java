package com.mirada.settings;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** SET-08, TABS-15 and WIN-09: what Mirada keeps of where it was, apart from its settings. */
class SessionTest {

    private static Settings loaded(Path file) {
        Settings settings = new Settings(file);
        settings.load();
        return settings;
    }

    private static Properties read(Path file) throws IOException {
        Properties properties = new Properties();
        try (Reader in = Files.newBufferedReader(file)) {
            properties.load(in);
        }
        return properties;
    }

    @Test
    void theSessionIsAFileBesideTheSettings(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("settings.properties");
        Settings settings = loaded(file);
        settings.session().setWindow(new Session.WindowPlace(10, 20, 800, 600, false));
        settings.setKeepZoom(true);

        Path session = dir.resolve(Session.FILE_NAME);
        assertEquals(session, settings.session().file());
        assertEquals("10,20,800,600", read(session).getProperty("window.bounds"));
        assertNull(read(file).getProperty("window.bounds"), "no session in the settings");
        assertEquals("true", read(file).getProperty("view.keepZoom"));
        assertEquals("1", read(session).getProperty("schemaVersion"));
    }

    @Test
    void anOlderSettingsFileHandsItsSessionOverAndDropsIt(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("settings.properties");
        Files.writeString(file, """
                schemaVersion=3
                theme=dark
                window.bounds=10,20,800,600
                window.maximized=true
                recent.0=/photos/a
                recent.1=/photos/b
                updates.lastCheck=1700000000000
                """);
        Settings settings = loaded(file);
        Session session = settings.session();
        assertEquals(new Session.WindowPlace(10, 20, 800, 600, true), session.window());
        assertEquals(List.of(Path.of("/photos/a"), Path.of("/photos/b")), session.recent());
        assertEquals(1700000000000L, session.lastUpdateCheck());
        assertTrue(Files.exists(dir.resolve(Session.FILE_NAME)), "written at once, before the settings drop them");

        settings.setKeepZoom(true); // the settings' next write
        Properties after = read(file);
        assertEquals("4", after.getProperty("schemaVersion"));
        assertEquals("dark", after.getProperty("theme"));
        for (String key : List.of("window.bounds", "window.maximized", "recent.0", "updates.lastCheck"))
            assertNull(after.getProperty(key), key);

        Settings again = loaded(file);
        assertEquals(
                new Session.WindowPlace(10, 20, 800, 600, true), again.session().window());
        assertEquals(2, again.session().recent().size());
    }

    @Test
    void aSessionFileWinsOverWhatAnOlderSettingsFileStillHolds(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("settings.properties");
        Files.writeString(file, "schemaVersion=3\nrecent.0=/old\n");
        Files.writeString(dir.resolve(Session.FILE_NAME), "schemaVersion=1\nrecent.0=/new\n");
        assertEquals(List.of(Path.of("/new")), loaded(file).session().recent());
    }

    @Test
    void recentFoldersAreKeptLatestFirstWithoutCopies(@TempDir Path dir) {
        Path file = dir.resolve("settings.properties");
        Session session = loaded(file).session();
        session.addRecent(Path.of("/photos/a"));
        session.addRecent(Path.of("/photos/b"));
        session.addRecent(Path.of("/photos/a"));
        assertEquals(
                List.of(Path.of("/photos/a"), Path.of("/photos/b")),
                loaded(file).session().recent());
    }

    @Test
    void onlyTheLatestTenAreKept() {
        List<Path> folders = List.of();
        for (int i = 0; i < 15; i++) folders = Session.withRecent(folders, Path.of("/f" + i));
        assertEquals(Session.MAX_RECENT, folders.size());
        assertEquals(Path.of("/f14"), folders.getFirst());
        assertEquals(Path.of("/f5"), folders.getLast());
    }

    @Test
    void theWindowsPlaceIsKept(@TempDir Path dir) {
        Path file = dir.resolve("settings.properties");
        Session session = loaded(file).session();
        assertNull(session.window());
        session.setWindow(new Session.WindowPlace(-1200, 40, 1400, 900, true));
        assertEquals(
                new Session.WindowPlace(-1200, 40, 1400, 900, true),
                loaded(file).session().window());
    }

    @Test
    void aBadWindowPlaceIsNone() {
        assertNull(Session.windowOf("10,20,800", null));
        assertNull(Session.windowOf("10,20,800,x", null));
        assertNull(Session.windowOf("10,20,30,40", null)); // too small to be a window
        assertNull(Session.windowOf("NaN,20,800,600", null));
        assertEquals(new Session.WindowPlace(10, 20, 800, 600, false), Session.windowOf(" 10, 20,800 ,600", "nope"));
    }

    @Test
    void thePanelsAreKeptAsTheyWereLeft(@TempDir Path dir) {
        Path file = dir.resolve("settings.properties");
        Session session = loaded(file).session();
        assertFalse(session.thumbnails() || session.info() || session.allMetadata(), "closed until left open");
        session.setPanels(true, true, false);
        Session again = loaded(file).session();
        assertTrue(again.thumbnails());
        assertTrue(again.info());
        assertFalse(again.allMetadata());
    }

    @Test
    void theLastImageLeftZoomedInIsKeptUntilItIsLeftFitted(@TempDir Path dir) {
        Path file = dir.resolve("settings.properties");
        Path a = Path.of("/photos/a.jpg");
        Path b = Path.of("/photos/b.jpg");
        Session session = loaded(file).session();
        session.leave(a, new Session.Zoomed(a, 2.5, 0.25, 0.75));
        session.leave(b, null); // another image left fitted: a's zoom stays
        assertEquals(
                new Session.Zoomed(a, 2.5, 0.25, 0.75), loaded(file).session().zoomFor(a));
        assertNull(session.zoomFor(b));

        session.leave(b, new Session.Zoomed(b, 4, 0.5, 0.5));
        assertNull(session.zoomFor(a), "one image only: the last left zoomed in");
        session.leave(b, null);
        assertNull(loaded(file).session().zoomed(), "left fitted, so forgotten");
    }

    @Test
    void aBadZoomIsNone() {
        assertNull(Session.zoomedOf(null, "2", "0.5,0.5"));
        assertNull(Session.zoomedOf("/a.jpg", "0", "0.5,0.5"));
        assertNull(Session.zoomedOf("/a.jpg", "x", "0.5,0.5"));
        assertNull(Session.zoomedOf("/a.jpg", "2", "0.5"));
        assertEquals(
                new Session.Zoomed(Path.of("/a.jpg"), 2, 1, 0),
                Session.zoomedOf("/a.jpg", "2", "7,-3"),
                "the focus is clamped to the image");
    }

    @Test
    void theSessionIsNotExported() {
        assertFalse(ConfigExport.exported(Path.of(Session.FILE_NAME)));
        assertTrue(ConfigExport.exported(Path.of(Settings.FILE_NAME)));
    }
}
