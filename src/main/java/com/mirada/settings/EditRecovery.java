package com.mirada.settings;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

import com.mirada.edit.Crop;
import com.mirada.edit.Edit;
import org.jspecify.annotations.Nullable;

/**
 * An edit not yet saved, kept on disk while it is made so that a Mirada that ends without closing its
 * editor offers it back at the next start (DIAG-08, Pauta 6.2.0). Each open editor writes its own
 * file in {@code recovery/} in the config folder, on the files' thread (PERF-01), the latest of a
 * burst only; saving the edit, discarding it or closing the editor deletes it. What is left at the
 * next start is what a crash, a kill or a power cut cut short.
 *
 * <p>The edit itself is a few numbers (the turns, the flips, the crop and the crop's shape) and the
 * image's path: the pixels are the file's, read again when the edit is reopened.
 */
public final class EditRecovery {

    static final String FOLDER = "recovery";

    /** The version of a kept edit's file ({@code schemaVersion}, SET-09). */
    static final int SCHEMA_VERSION = 1;

    /** An edit left behind: its file, the image it is of, the edit and the crop's shape by name. */
    public record Kept(Path file, Path image, Edit edit, String shape) {}

    private final Path folder;
    private final FileWrites writes;

    /** The kept edits of the config folder {@code configFolder}, written with {@code writes}. */
    public EditRecovery(Path configFolder, FileWrites writes) {
        this.folder = configFolder.resolve(FOLDER);
        this.writes = writes;
    }

    /** A place for one editor's edit, a file of its own. */
    public Slot slot() {
        return new Slot(folder.resolve("edit-" + UUID.randomUUID() + ".properties"));
    }

    /** One editor's kept edit: {@link #keep} as it changes, {@link #clear} once nothing is left to lose. */
    public final class Slot {

        private final Path file;

        Slot(Path file) {
            this.file = file;
        }

        /** Keeps {@code edit} of {@code image}, cropped to {@code shape}, in place of what was kept. */
        public void keep(Path image, Edit edit, String shape) {
            Properties properties = properties(image, edit, shape);
            writes.latest(file, () -> {
                try {
                    Files.createDirectories(folder);
                } catch (IOException e) {
                    return; // an unwritable home: nothing kept, the edit still on screen
                }
                write(file, properties);
            });
        }

        /** Nothing to lose any more: the edit was saved, discarded or undone, or the editor closed. */
        public void clear() {
            writes.latest(file, () -> delete(file));
        }

        Path file() {
            return file;
        }
    }

    /**
     * The edits left behind, the oldest first; a file that will not read is skipped and left where it
     * is. Reads the disk: off the FX thread.
     */
    public List<Kept> left() {
        List<Path> files = new ArrayList<>();
        if (!Files.isDirectory(folder)) return List.of();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(folder, "edit-*.properties")) {
            for (Path file : stream) files.add(file);
        } catch (IOException e) {
            return List.of();
        }
        files.sort(Comparator.comparingLong(EditRecovery::modified));
        List<Kept> kept = new ArrayList<>();
        for (Path file : files) {
            Properties properties = new Properties();
            try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                properties.load(in);
            } catch (IOException | IllegalArgumentException e) {
                continue;
            }
            Kept one = kept(file, properties);
            if (one != null) kept.add(one);
        }
        return List.copyOf(kept);
    }

    /** Forgets a kept edit: it was reopened (an editor keeps it from then on) or is not wanted. */
    public void forget(Kept kept) {
        writes.execute(() -> delete(kept.file()));
    }

    /** A kept edit's file as properties. Pure. */
    static Properties properties(Path image, Edit edit, String shape) {
        Properties p = new Properties();
        p.setProperty(Migrations.VERSION_KEY, Integer.toString(SCHEMA_VERSION));
        p.setProperty("image", image.toAbsolutePath().toString());
        p.setProperty("turns", Integer.toString(edit.turns()));
        p.setProperty("flipH", Boolean.toString(edit.flipH()));
        p.setProperty("flipV", Boolean.toString(edit.flipV()));
        Crop crop = edit.crop();
        p.setProperty("crop", crop.x() + "," + crop.y() + "," + crop.width() + "," + crop.height());
        p.setProperty("shape", shape);
        return p;
    }

    /** The kept edit {@code properties} hold, or null for a file that names no image or no edit. Pure. */
    static @Nullable Kept kept(Path file, Properties properties) {
        String image = properties.getProperty("image");
        if (image == null || image.isBlank()) return null;
        if (Migrations.versionOf(properties) > SCHEMA_VERSION) return null;
        Path path;
        try {
            path = Path.of(image.trim());
        } catch (InvalidPathException e) {
            return null;
        }
        String[] parts = properties.getProperty("crop", "0,0,1,1").split(",");
        if (parts.length != 4) return null;
        double[] crop = new double[4];
        try {
            for (int i = 0; i < 4; i++) {
                crop[i] = Double.parseDouble(parts[i].trim());
                if (!Double.isFinite(crop[i])) return null;
            }
            Edit edit = new Edit(
                    Integer.parseInt(properties.getProperty("turns", "0").trim()),
                    Settings.booleanOf(properties.getProperty("flipH"), false),
                    Settings.booleanOf(properties.getProperty("flipV"), false),
                    new Crop(crop[0], crop[1], crop[2], crop[3]));
            if (edit.isNone()) return null;
            return new Kept(file, path, edit, properties.getProperty("shape", "FREE"));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Through a temporary file moved into place, so a crash while writing leaves the last one whole. */
    private static void write(Path file, Properties properties) {
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            try (java.io.Writer out = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                properties.store(out, "An edit Mirada had not saved; deleted once it is.");
            }
            try {
                Files.move(
                        temporary,
                        file,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(temporary, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            // An unwritable home: nothing kept, the edit still on screen.
        }
    }

    private static long modified(Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }

    private static void delete(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            // Left behind: offered once more, and then deleted.
        }
    }
}
