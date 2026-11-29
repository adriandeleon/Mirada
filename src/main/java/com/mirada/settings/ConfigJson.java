package com.mirada.settings;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.jspecify.annotations.Nullable;

/**
 * The JSON form of Mirada's config files (PLAT-14, Pauta 6.2.0; decision 0009): read and written
 * by Jackson as plain classes, never built or parsed by hand. Two shapes.
 *
 * <p>{@code settings.json} and {@code session.json} are {@link Flat}: the version, then one value
 * per dotted key, the keys the code and the docs have always used, sorted:
 *
 * <pre>
 * {
 *   "schemaVersion" : 5,
 *   "keymap" : "cua",
 *   "slideshow.seconds" : 5,
 *   "start.info" : false,
 *   "theme" : "dark"
 * }
 * </pre>
 *
 * A true or false is written as a JSON boolean and a number as a number, but only when it reads back
 * to exactly the same text; everything is read back as text, which the {@code xxxOf} readers of
 * {@link Settings} and {@link Session} clamp or default one value at a time, as they always have. A
 * value that is a list or an object is not one of ours and is dropped, not fatal.
 *
 * <p>{@code bookmarks.json} is {@link StoredMarks}: the version, then the marks in order, the
 * oldest first:
 *
 * <pre>
 * {
 *   "schemaVersion" : 3,
 *   "marks" : [ {
 *     "path" : "/home/me/Pictures/2026/IMG_0412.jpg",
 *     "bookmark" : true,
 *     "note" : "The lake at dawn; print this one"
 *   } ]
 * }
 * </pre>
 *
 * <p>Inside, both are {@link Properties} of the keys a {@code .properties} file of 0.1 to 0.4 held
 * ({@code mark.N.path} for a mark), so {@link Migrations}, the merge ({@link ConfigFile#merged}) and
 * the import's parts ({@link ConfigImport#partOf}) work over one flat map whichever file it came
 * from.
 */
final class ConfigJson {

    /**
     * The one mapper: a file may hold a field this build does not know, nothing may follow the
     * object, keys are written sorted (a file changes only where a value did), indented for a hand,
     * with {@code \n} between lines on every system, so a file is the same bytes wherever it was
     * written.
     */
    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .enable(SerializationFeature.INDENT_OUTPUT)
            .defaultPrettyPrinter(new DefaultPrettyPrinter().withObjectIndenter(new DefaultIndenter("  ", "\n")))
            .build();

    /** How a file's JSON turns into the flat keys and back. */
    enum Shape {
        /** One value per key: {@code settings.json}, {@code session.json}. */
        FLAT,
        /** A list of marks: {@code bookmarks.json}. */
        MARKS
    }

    /** {@code settings.json} and {@code session.json}: the version, then every other key's value. */
    @JsonPropertyOrder({Migrations.VERSION_KEY})
    public static final class Flat {
        public @Nullable Integer schemaVersion;

        private final Map<String, @Nullable Object> values = new TreeMap<>();

        @JsonAnySetter
        public void put(String key, @Nullable Object value) {
            values.put(key, value);
        }

        @JsonAnyGetter
        public Map<String, @Nullable Object> values() {
            return values;
        }
    }

    /** {@code bookmarks.json}: the version, then the marks, the oldest first. */
    @JsonPropertyOrder({Migrations.VERSION_KEY, "marks"})
    public static final class StoredMarks {
        public @Nullable Integer schemaVersion;
        public @Nullable List<@Nullable StoredMark> marks;
    }

    /** One mark: its path, and what is kept on it; a false or a blank is left out of the file. */
    @JsonPropertyOrder({"path", "folder", "bookmark", "note"})
    @JsonInclude(JsonInclude.Include.NON_DEFAULT)
    public static final class StoredMark {
        public @Nullable String path;
        public boolean folder;
        public boolean bookmark;
        public @Nullable String note;
    }

    private ConfigJson() {}

    /**
     * The flat keys a file's JSON holds, {@code schemaVersion} among them when it says one.
     *
     * @throws IOException for anything that is not a JSON object of this shape
     */
    static Properties decode(byte[] json, Shape shape) throws IOException {
        return switch (shape) {
            case FLAT -> flatOf(read(json, Flat.class));
            case MARKS -> marksOf(read(json, StoredMarks.class));
        };
    }

    /** {@code properties} as the file's JSON, at {@code version}, with a line break at the end. */
    static byte[] encode(Properties properties, Shape shape, int version) {
        return encode(properties, shape, Integer.valueOf(version));
    }

    /** {@link #encode}, with no {@code schemaVersion} at all for a null version: a test's old file. */
    static byte[] encode(Properties properties, Shape shape, @Nullable Integer version) {
        Object stored =
                switch (shape) {
                    case FLAT -> flat(properties, version);
                    case MARKS -> marks(properties, version);
                };
        try {
            String text = MAPPER.writeValueAsString(stored) + "\n";
            return text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("writing to a string cannot fail", e);
        }
    }

    private static <T> T read(byte[] json, Class<T> type) throws IOException {
        T stored = MAPPER.readValue(json, type);
        if (stored == null) throw new IOException("not a JSON object"); // the text null
        return stored;
    }

    private static Properties flatOf(Flat stored) {
        Properties out = new Properties();
        stored.values().forEach((key, value) -> {
            // A value this build cannot hold, an object or a list, is dropped, not fatal.
            if (value instanceof String || value instanceof Number || value instanceof Boolean)
                out.setProperty(key, String.valueOf(value));
        });
        Integer version = stored.schemaVersion;
        if (version != null) out.setProperty(Migrations.VERSION_KEY, Integer.toString(version));
        return out;
    }

    private static Properties marksOf(StoredMarks stored) {
        Properties out = new Properties();
        List<@Nullable StoredMark> marks = stored.marks;
        if (marks != null) {
            int n = 0;
            for (StoredMark mark : marks) {
                if (mark == null || mark.path == null) continue; // a hand edit: that one is dropped
                String prefix = "mark." + n++ + ".";
                out.setProperty(prefix + "path", mark.path);
                if (mark.folder) out.setProperty(prefix + "folder", "true");
                if (mark.bookmark) out.setProperty(prefix + "bookmark", "true");
                String note = mark.note;
                if (note != null && !note.isEmpty()) out.setProperty(prefix + "note", note);
            }
        }
        Integer version = stored.schemaVersion;
        if (version != null) out.setProperty(Migrations.VERSION_KEY, Integer.toString(version));
        return out;
    }

    private static Flat flat(Properties properties, @Nullable Integer version) {
        Flat stored = new Flat();
        stored.schemaVersion = version;
        for (String key : properties.stringPropertyNames()) {
            if (key.equals(Migrations.VERSION_KEY)) continue;
            stored.put(key, typed(properties.getProperty(key)));
        }
        return stored;
    }

    private static StoredMarks marks(Properties properties, @Nullable Integer version) {
        StoredMarks stored = new StoredMarks();
        stored.schemaVersion = version;
        List<@Nullable StoredMark> out = new ArrayList<>();
        for (Bookmarks.Mark mark : Bookmarks.marksOf(properties)) {
            StoredMark one = new StoredMark();
            one.path = mark.path().toString();
            one.folder = mark.folder();
            one.bookmark = mark.bookmarked();
            one.note = mark.hasNote() ? mark.note() : null;
            out.add(one);
        }
        stored.marks = out;
        return stored;
    }

    /**
     * A value as the file holds it: a boolean or a number where the text reads back as exactly that,
     * so a {@code 007} stays text; text otherwise. Pure.
     */
    static Object typed(String value) {
        if (value.equals("true") || value.equals("false")) return Boolean.parseBoolean(value);
        if (isCanonicalInteger(value)) return Long.parseLong(value);
        if (isCanonicalDecimal(value)) return Double.parseDouble(value);
        return value;
    }

    /** {@code 42} or {@code -7}, but not {@code 007} or {@code +3}, which would read back otherwise. */
    static boolean isCanonicalInteger(String value) {
        return value.matches("0|-?[1-9][0-9]{0,17}");
    }

    /** {@code 1.25} as Java's own {@code Double.toString} writes it, which is what is stored. */
    static boolean isCanonicalDecimal(String value) {
        if (!value.matches("-?(0|[1-9][0-9]{0,14})\\.[0-9]{1,15}")) return false;
        return Double.toString(Double.parseDouble(value)).equals(value);
    }
}
