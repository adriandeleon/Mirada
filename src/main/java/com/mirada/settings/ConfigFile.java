package com.mirada.settings;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * Reading a config file that may be broken, newer than this build, or still the {@code .properties}
 * file of an older one (SET-09 to SET-11, PLAT-14, Pauta 6.2.0): a bad file never stops a start and
 * is never lost to one. The files are JSON ({@link ConfigJson}); in memory each is the flat keys it
 * holds, as {@link Properties}.
 *
 * <p>A file that is not JSON of its shape (a typo, a truncated copy, bytes that are not UTF-8) is
 * moved aside to {@code <name>.corrupt.bak}, where it can be mended, and the defaults load. A file a
 * newer Mirada wrote is copied to {@code <name>.v<n>.bak} and the defaults load, so this build never
 * clobbers it unseen; an older one is brought forward by its {@link Migrations.Schema}. A file that
 * cannot be read at all (permissions, a lock) is left where it is, and the caller must not write over
 * it this run.
 *
 * <p>Where there is no {@code settings.json} but a {@code settings.properties} of Mirada 0.1 to 0.4,
 * that is read the old way, brought forward, written as {@code settings.json}, and renamed {@code
 * settings.properties.bak} ({@link #convert}): once, at the first read, and nothing is lost.
 */
final class ConfigFile {

    static final String CORRUPT_SUFFIX = ".corrupt.bak";

    /** What a converted {@code .properties} file is renamed with: {@code settings.properties.bak}. */
    static final String CONVERTED_SUFFIX = ".bak";

    enum Outcome {
        /** Read as it is, brought forward from an older version, or converted from properties. */
        READ,
        /** Not there: the defaults, written on the first change. */
        MISSING,
        /** Would not decode: moved to {@link #CORRUPT_SUFFIX}, and the defaults load. */
        SET_ASIDE,
        /** Written by a newer Mirada: copied to {@code <name>.v<n>.bak}, and the defaults load. */
        NEWER,
        /** Could not be read: the defaults for this run, and the file left alone. */
        UNREADABLE
    }

    /**
     * @param backup where the file was kept, for {@link Outcome#SET_ASIDE} and {@link Outcome#NEWER}
     *     when the copy was made
     */
    record Result(
            Properties properties,
            Outcome outcome,
            @Nullable Path backup) {

        Result(Properties properties, Outcome outcome) {
            this(properties, outcome, null);
        }

        /** Whether the file may be written: never over one that is there and was not read, or kept. */
        boolean writable() {
            return outcome != Outcome.UNREADABLE && !(outcome == Outcome.NEWER && backup == null);
        }
    }

    private ConfigFile() {}

    /**
     * A file's last-modified time and size, to tell cheaply whether another process wrote it since:
     * {@link #NONE} for one that is not there.
     */
    record Stamp(long modified, long size) {

        static final Stamp NONE = new Stamp(-1, -1);

        static Stamp of(Path file) {
            try {
                return new Stamp(Files.getLastModifiedTime(file).toMillis(), Files.size(file));
            } catch (IOException e) {
                return NONE;
            }
        }
    }

    /**
     * Three files in one: {@code theirs}, the file as another process left it, with every key
     * {@code ours} changed since {@code base} (what this process last read or wrote) set or removed
     * as {@code ours} has it. A key both changed is ours, the change being made now. Pure: over the
     * flat keys, so a JSON file merges key by key as its properties did.
     */
    static Properties merged(Properties base, Properties ours, Properties theirs) {
        Properties out = new Properties();
        out.putAll(theirs);
        Set<String> keys = new HashSet<>(base.stringPropertyNames());
        keys.addAll(ours.stringPropertyNames());
        for (String key : keys) {
            String now = ours.getProperty(key);
            if (Objects.equals(base.getProperty(key), now)) continue;
            if (now == null) out.remove(key);
            else out.setProperty(key, now);
        }
        return out;
    }

    /**
     * The {@code .properties} file of Mirada 0.1 to 0.4 that {@code file} replaced: {@code
     * settings.properties} for {@code settings.json}. Pure.
     */
    static Path legacyOf(Path file) {
        String name = String.valueOf(file.getFileName());
        String base = name.endsWith(".json") ? name.substring(0, name.length() - ".json".length()) : name;
        return file.resolveSibling(base + ".properties");
    }

    /** Where a converted {@code .properties} file is kept: {@code settings.properties.bak}. Pure. */
    static Path convertedOf(Path legacy) {
        return legacy.resolveSibling(legacy.getFileName() + CONVERTED_SUFFIX);
    }

    /**
     * Reads {@code file}, a JSON file of {@code schema}'s shape, and brings it to {@code schema}'s
     * version: a file a newer Mirada wrote is copied to {@link #newerBackupOf} and the defaults load.
     * Without one, an older Mirada's {@code .properties} file beside it is converted ({@link
     * #convert}). The properties come back without {@code schemaVersion}.
     */
    static Result read(Path file, Migrations.Schema schema) {
        if (!Files.isRegularFile(file)) {
            Path legacy = legacyOf(file);
            if (Files.isRegularFile(legacy)) return convert(legacy, file, schema);
            return new Result(new Properties(), Outcome.MISSING);
        }
        Result read = readJson(file, schema.shape());
        return read.outcome() == Outcome.READ ? current(file, read.properties(), schema) : read;
    }

    /** {@code file}'s JSON as flat keys, unversioned; one that is not JSON of the shape is set aside. */
    static Result readJson(Path file, ConfigJson.Shape shape) {
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(file);
        } catch (NoSuchFileException e) {
            return new Result(new Properties(), Outcome.MISSING);
        } catch (IOException e) {
            return new Result(new Properties(), Outcome.UNREADABLE);
        }
        try {
            return new Result(ConfigJson.decode(bytes, shape), Outcome.READ);
        } catch (IOException e) {
            return setAside(file); // Jackson's refusal, or the empty file: not JSON of ours
        }
    }

    /** Brings what {@code file} held to {@code schema}'s version, or keeps a newer file aside. */
    private static Result current(Path file, Properties properties, Migrations.Schema schema) {
        int version = Migrations.versionOf(properties);
        if (version > schema.version()) {
            Path backup = newerBackupOf(file, version);
            return new Result(new Properties(), Outcome.NEWER, copied(file, backup) ? backup : null);
        }
        return new Result(Migrations.migrate(properties, schema), Outcome.READ);
    }

    /**
     * An older Mirada's {@code legacy} properties file, read the old way and brought forward, written
     * as {@code file} and renamed {@link #convertedOf}: what it held, now JSON. One that will not
     * decode is kept as {@code <name>.properties.corrupt.bak}, one that cannot be read is left where
     * it is, and when the JSON cannot be written the old file stays too, to be converted next time.
     */
    static Result convert(Path legacy, Path file, Migrations.Schema schema) {
        Result read = readProperties(legacy);
        if (read.outcome() != Outcome.READ) return read;
        Result current = current(legacy, read.properties(), schema);
        if (current.outcome() != Outcome.READ) return current;
        try {
            writeOrThrow(file, current.properties(), schema);
            Files.move(legacy, convertedOf(legacy), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            // An unwritable folder: the old file stays, and is converted at the next read.
        }
        return current;
    }

    /** Reads {@code file} as the {@code .properties} file of an older Mirada, unversioned. */
    static Result readProperties(Path file) {
        Properties properties = new Properties();
        if (!Files.isRegularFile(file)) return new Result(properties, Outcome.MISSING);
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(in);
            return new Result(properties, Outcome.READ);
        } catch (IllegalArgumentException | CharacterCodingException e) {
            return setAside(file);
        } catch (IOException e) {
            return new Result(new Properties(), Outcome.UNREADABLE);
        }
    }

    private static Result setAside(Path file) {
        Path backup = backupOf(file);
        return moved(file, backup)
                ? new Result(new Properties(), Outcome.SET_ASIDE, backup)
                : new Result(new Properties(), Outcome.UNREADABLE);
    }

    /** Where a file that would not decode is kept. */
    static Path backupOf(Path file) {
        return file.resolveSibling(file.getFileName() + CORRUPT_SUFFIX);
    }

    /** Where a file version {@code version} of a newer Mirada wrote is kept: {@code <name>.v<n>.bak}. */
    static Path newerBackupOf(Path file, int version) {
        return file.resolveSibling(file.getFileName() + ".v" + version + ".bak");
    }

    private static boolean moved(Path file, Path to) {
        try {
            Files.move(file, to, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean copied(Path file, Path to) {
        try {
            Files.copy(file, to, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Writes {@code properties} to {@code file} as {@code schema}'s JSON at its version, through a
     * temporary file moved into place, so a crash never leaves half a file. An unwritable home is
     * left alone: the change still applies until Mirada closes.
     */
    static void write(Path file, Properties properties, Migrations.Schema schema) {
        try {
            writeOrThrow(file, properties, schema);
        } catch (IOException e) {
            // Unwritable home: the change still applies until Mirada closes.
        }
    }

    /** {@link #write}, saying when it could not, as an import must. */
    static void writeOrThrow(Path file, Properties properties, Migrations.Schema schema) throws IOException {
        byte[] json = ConfigJson.encode(properties, schema.shape(), schema.version());
        Path folder = file.toAbsolutePath().getParent();
        if (folder != null) Files.createDirectories(folder);
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(temporary, json);
        try {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
