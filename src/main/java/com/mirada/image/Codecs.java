package com.mirada.image;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Which native codec libraries loaded, and from where, for the Doctor (DIAG-07): asking loads each
 * one, as its first image would, so it blocks for a moment the first time. Any thread but the FX one.
 */
public final class Codecs {

    /** The libraries Mirada decodes with, by the name the codec bundle's {@code VERSIONS.txt} gives each. */
    public enum Library {
        LIBJPEG_TURBO("libjpeg-turbo"),
        LIBWEBP("libwebp"),
        LIBHEIF("libheif"),
        LIBJXL("libjxl");

        private final String title;

        Library(String title) {
            this.title = title;
        }

        /** {@code libjpeg-turbo}: the library's own name, the same in every language. */
        public String title() {
            return title;
        }
    }

    /**
     * One library: whether it loaded, and from where ({@code bundle}, {@code system} or the folder it
     * was found in), null when it did not.
     */
    public record Codec(
            Library library, boolean loaded, @Nullable String origin) {}

    private Codecs() {}

    /** Every library, loaded if it was not yet. */
    public static List<Codec> probe() {
        return List.of(
                codec(Library.LIBJPEG_TURBO, TurboJpegDecoder.available(), "turbojpeg", List.of("0")),
                codec(Library.LIBWEBP, WebpDecoder.available(), "webpdemux", List.of("2")),
                codec(Library.LIBHEIF, HeifDecoder.available(), "heif", List.of("1")),
                codec(Library.LIBJXL, JxlDecoder.available(), "jxl", JxlDecoder.VERSIONS));
    }

    /** Whether this run has a codec bundle: an installed copy, or a run with {@code target/codecs}. */
    public static boolean bundled() {
        return NativeLibraries.bundleFolder(
                        System.getProperty(NativeLibraries.BUNDLE_PROPERTY),
                        System.getProperty("org.graalvm.nativeimage.imagecode"),
                        ProcessHandle.current().info().command().orElse(null))
                != null;
    }

    private static Codec codec(Library library, boolean loaded, String base, List<String> versions) {
        String origin = loaded
                ? NativeLibraries.origin(
                                NativeLibraries.fileNames(base, versions).getFirst())
                        .orElse(null)
                : null;
        return new Codec(library, loaded, origin);
    }
}
