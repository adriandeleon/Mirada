package com.mirada.settings;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Config files for tests, written and read in the flat keys a {@code .properties} line holds: {@code
 * write(file, "theme=dark\n")} writes the JSON of {@code settings.json} (or of {@code
 * bookmarks.json}, by the file's name), its {@code schemaVersion} only when the text names one.
 */
public final class ConfigFixture {

    private ConfigFixture() {}

    /** Writes {@code properties}, the text of a {@code .properties} file, as {@code file}'s JSON. */
    public static Path write(Path file, String properties) throws IOException {
        Properties values = new Properties();
        values.load(new StringReader(properties));
        String version = (String) values.remove(Migrations.VERSION_KEY);
        Path folder = file.toAbsolutePath().getParent();
        if (folder != null) Files.createDirectories(folder);
        Files.write(
                file,
                ConfigJson.encode(values, shapeOf(file), version == null ? null : Integer.valueOf(version.trim())));
        return file;
    }

    /** Writes {@code values}, flat keys, as {@code file}'s JSON. */
    public static Path write(Path file, Properties values) throws IOException {
        java.io.StringWriter text = new java.io.StringWriter();
        values.store(text, null);
        return write(file, text.toString());
    }

    /** What {@code file}'s JSON holds, as flat keys, {@code schemaVersion} among them. */
    public static Properties read(Path file) {
        ConfigFile.Result read = ConfigFile.readJson(file, shapeOf(file));
        if (read.outcome() != ConfigFile.Outcome.READ) throw new AssertionError(file + ": " + read.outcome());
        return read.properties();
    }

    private static ConfigJson.Shape shapeOf(Path file) {
        return String.valueOf(file.getFileName()).startsWith("bookmarks")
                ? ConfigJson.Shape.MARKS
                : ConfigJson.Shape.FLAT;
    }
}
