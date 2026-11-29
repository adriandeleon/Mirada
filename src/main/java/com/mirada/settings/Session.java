package com.mirada.settings;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import org.jspecify.annotations.Nullable;

/**
 * Where Mirada was, as against what it is set to do (SET-08, Pauta 6.2.0): {@code session.json}
 * beside {@code settings.json}, one value per dotted key ({@link ConfigJson}; a {@code
 * session.properties} of a development build is converted once). The window's place, the recent
 * folders, when the update check last answered, which panels were open (TABS-15) and the zoom of
 * the last image left zoomed in (WIN-09). None of it is a preference, so none of it is exported
 * ({@link ConfigExport}) or shown in Settings.
 *
 * <p>Until 0.4.0 all of it was in {@code settings.properties}; the first run that finds no session
 * file takes those keys from it ({@link #load}), and the settings file drops them as it is next
 * written. Last writer wins: two Mirada processes on one config folder ({@code --new-instance}) each
 * leave their own session, and the one that closes last is the one the next start finds.
 */
public final class Session {

    static final String FILE_NAME = "session.json";

    /**
     * The version of {@code session.json} this build writes ({@code schemaVersion}, SET-09): 1 for
     * the {@code session.properties} of the builds between 0.4.0 and the JSON files, 2 since
     * (PLAT-14). A bump needs a step in {@link Migrations}.
     */
    public static final int SCHEMA_VERSION = 2;

    public static final int MAX_RECENT = 10;

    static final String WINDOW_BOUNDS = "window.bounds";
    static final String WINDOW_MAXIMIZED = "window.maximized";
    static final String RECENT = "recent.";
    static final String LAST_UPDATE_CHECK = "updates.lastCheck";
    static final String THUMBNAILS = "panel.thumbnails";
    static final String INFO = "panel.info";
    static final String ALL_METADATA = "panel.allMetadata";
    static final String ZOOM_IMAGE = "zoom.image";
    static final String ZOOM_SCALE = "zoom.scale";
    static final String ZOOM_FOCUS = "zoom.focus";

    /**
     * Where the window was when it last closed: its size and place when not maximised, and whether
     * it was. Screen coordinates.
     */
    public record WindowPlace(double x, double y, double width, double height, boolean maximized) {}

    /**
     * The last image left zoomed in: its scale, and the point of it at the centre of the view, as a
     * fraction of its width and height on screen (turned as it stood), so it comes back to the same
     * detail in a window of another size.
     */
    public record Zoomed(Path image, double scale, double focusX, double focusY) {}

    private final Path file;
    private final List<Runnable> listeners = new ArrayList<>();

    private @Nullable WindowPlace window;
    private List<Path> recent = List.of();
    private long lastUpdateCheck;
    private boolean thumbnails;
    private boolean info;
    private boolean allMetadata;
    private @Nullable Zoomed zoomed;

    /** False after a read that failed on a file that is there: it is not written over this run. */
    private boolean writable = true;

    private FileWrites writes = FileWrites.direct();

    Session(Path file) {
        this.file = file;
    }

    public Path file() {
        return file;
    }

    /**
     * Reads the file. Without one (or a {@code session.properties} to convert), the session keys of
     * an older settings file ({@code fromSettings}) are taken and written at once, so they outlive
     * the settings file dropping them.
     */
    void load(Properties fromSettings) {
        ConfigFile.Result read = ConfigFile.read(file, Migrations.SESSION);
        writable = read.writable();
        if (read.outcome() == ConfigFile.Outcome.MISSING) {
            apply(fromSettings);
            if (window != null || !recent.isEmpty() || lastUpdateCheck > 0) save();
        } else {
            apply(read.properties());
        }
    }

    /** Sets every field from {@code properties}, each defaulted when it is missing or will not read. */
    private void apply(Properties properties) {
        window = windowOf(properties.getProperty(WINDOW_BOUNDS), properties.getProperty(WINDOW_MAXIMIZED));
        List<Path> folders = new ArrayList<>();
        for (int i = 0; i < MAX_RECENT; i++) {
            Path folder = pathOf(properties.getProperty(RECENT + i));
            if (folder != null) folders.add(folder);
        }
        recent = List.copyOf(folders);
        lastUpdateCheck = Settings.millisOf(properties.getProperty(LAST_UPDATE_CHECK));
        thumbnails = Settings.booleanOf(properties.getProperty(THUMBNAILS), false);
        info = Settings.booleanOf(properties.getProperty(INFO), false);
        allMetadata = Settings.booleanOf(properties.getProperty(ALL_METADATA), false);
        zoomed = zoomedOf(
                properties.getProperty(ZOOM_IMAGE),
                properties.getProperty(ZOOM_SCALE),
                properties.getProperty(ZOOM_FOCUS));
    }

    /** The session as the file holds it, at {@link #SCHEMA_VERSION}. */
    Properties properties() {
        Properties properties = new Properties();
        properties.setProperty(Migrations.VERSION_KEY, Integer.toString(SCHEMA_VERSION));
        WindowPlace place = window;
        if (place != null) {
            properties.setProperty(
                    WINDOW_BOUNDS,
                    Math.round(place.x()) + "," + Math.round(place.y()) + "," + Math.round(place.width()) + ","
                            + Math.round(place.height()));
            properties.setProperty(WINDOW_MAXIMIZED, Boolean.toString(place.maximized()));
        }
        for (int i = 0; i < recent.size(); i++)
            properties.setProperty(RECENT + i, recent.get(i).toString());
        if (lastUpdateCheck > 0) properties.setProperty(LAST_UPDATE_CHECK, Long.toString(lastUpdateCheck));
        properties.setProperty(THUMBNAILS, Boolean.toString(thumbnails));
        properties.setProperty(INFO, Boolean.toString(info));
        properties.setProperty(ALL_METADATA, Boolean.toString(allMetadata));
        Zoomed last = zoomed;
        if (last != null) {
            properties.setProperty(ZOOM_IMAGE, last.image().toString());
            properties.setProperty(ZOOM_SCALE, Double.toString(last.scale()));
            properties.setProperty(ZOOM_FOCUS, last.focusX() + "," + last.focusY());
        }
        return properties;
    }

    /** Whether {@code key} is one of the session's, which an older {@code settings.properties} held. */
    static boolean isSessionKey(String key) {
        return key.equals(WINDOW_BOUNDS)
                || key.equals(WINDOW_MAXIMIZED)
                || key.equals(LAST_UPDATE_CHECK)
                || key.startsWith(RECENT);
    }

    /** Where the window last was, or null before it has closed once (or after a bad edit). */
    public @Nullable WindowPlace window() {
        return window;
    }

    public void setWindow(WindowPlace value) {
        window = value;
        changed();
    }

    /** {@code x,y,width,height}, or null for anything that is not four finite numbers of a sane size. */
    static @Nullable WindowPlace windowOf(@Nullable String bounds, @Nullable String maximized) {
        double[] values = numbersOf(bounds, 4);
        if (values == null || values[2] < 100 || values[3] < 100) return null;
        return new WindowPlace(values[0], values[1], values[2], values[3], Settings.booleanOf(maximized, false));
    }

    /** The folders opened lately, the latest first; some may be gone since. */
    public List<Path> recent() {
        return recent;
    }

    /** Puts {@code folder} first among the recent ones; nothing is written when it already is. */
    public void addRecent(Path folder) {
        List<Path> next = withRecent(recent, folder);
        if (next.equals(recent)) return;
        recent = next;
        changed();
    }

    /** {@code folders} with {@code folder} first and no copy of it further down, at most {@link #MAX_RECENT}. */
    static List<Path> withRecent(List<Path> folders, Path folder) {
        List<Path> next = new ArrayList<>(MAX_RECENT);
        next.add(folder);
        for (Path other : folders) {
            if (next.size() == MAX_RECENT) break;
            if (!other.equals(folder)) next.add(other);
        }
        return List.copyOf(next);
    }

    /** When the update check last had an answer, in milliseconds since the epoch; 0 for never. */
    public long lastUpdateCheck() {
        return lastUpdateCheck;
    }

    public void setLastUpdateCheck(long value) {
        lastUpdateCheck = Math.max(0, value);
        changed();
    }

    /** Whether the thumbnail strip was open when the window last closed. */
    public boolean thumbnails() {
        return thumbnails;
    }

    /** Whether the Image Info panel was open when the window last closed. */
    public boolean info() {
        return info;
    }

    /** Whether the Image Info panel's All Metadata was unfolded when the window last closed. */
    public boolean allMetadata() {
        return allMetadata;
    }

    /** The panels as the window leaves them; nothing is written when they are as they were. */
    public void setPanels(boolean thumbnails, boolean info, boolean allMetadata) {
        if (thumbnails == this.thumbnails && info == this.info && allMetadata == this.allMetadata) return;
        this.thumbnails = thumbnails;
        this.info = info;
        this.allMetadata = allMetadata;
        changed();
    }

    /** The last image left zoomed in, or null when the last one left was fitted. */
    public @Nullable Zoomed zoomed() {
        return zoomed;
    }

    /**
     * Remembers how {@code image} was left: {@code value} when zoomed in, or null when fitted, which
     * forgets it if it was the one remembered and leaves another image's zoom alone.
     */
    public void leave(Path image, @Nullable Zoomed value) {
        Zoomed last = zoomed;
        Zoomed next = value != null ? value : last != null && last.image().equals(image) ? null : last;
        if (java.util.Objects.equals(next, last)) return;
        zoomed = next;
        changed();
    }

    /** The zoom to show {@code image} at, if it is the one last left zoomed in. */
    public @Nullable Zoomed zoomFor(Path image) {
        Zoomed last = zoomed;
        return last != null && last.image().equals(image) ? last : null;
    }

    /**
     * A remembered zoom, or null for a bad edit: an image path, a positive finite scale and a focus of
     * two fractions, each clamped to the image.
     */
    static @Nullable Zoomed zoomedOf(@Nullable String image, @Nullable String scale, @Nullable String focus) {
        Path path = pathOf(image);
        double[] numbers = numbersOf(scale, 1);
        double[] point = numbersOf(focus, 2);
        if (path == null || numbers == null || point == null || numbers[0] <= 0) return null;
        return new Zoomed(path, numbers[0], clampFraction(point[0]), clampFraction(point[1]));
    }

    private static double clampFraction(double value) {
        return Math.clamp(value, 0, 1);
    }

    /** {@code count} finite numbers split by commas, or null. */
    private static double @Nullable [] numbersOf(@Nullable String text, int count) {
        if (text == null) return null;
        String[] parts = text.split(",");
        if (parts.length != count) return null;
        double[] values = new double[count];
        try {
            for (int i = 0; i < count; i++) values[i] = Double.parseDouble(parts[i].trim());
        } catch (NumberFormatException e) {
            return null;
        }
        for (double value : values) if (!Double.isFinite(value)) return null;
        return values;
    }

    private static @Nullable Path pathOf(@Nullable String text) {
        if (text == null || text.isBlank()) return null;
        try {
            return Path.of(text.trim());
        } catch (InvalidPathException e) {
            return null; // a bad edit: that one is dropped
        }
    }

    /** Called after every change, so whatever shows the session (Open Recent) can follow it. */
    public void addListener(Runnable listener) {
        listeners.add(listener);
    }

    private void changed() {
        save();
        for (Runnable listener : List.copyOf(listeners)) listener.run();
    }

    /** Writes the session on the files' thread, the latest of a burst only (PERF-01). */
    void save() {
        if (!writable) return;
        Properties ours = properties();
        writes.latest(file, () -> ConfigFile.write(file, ours, Migrations.SESSION));
    }

    /** Writes the file from now on with {@code writes}: the settings', off the FX thread. */
    void writeOn(FileWrites writes) {
        this.writes = writes;
    }
}
