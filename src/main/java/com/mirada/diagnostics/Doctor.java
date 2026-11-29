package com.mirada.diagnostics;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;

import com.mirada.AppInfo;
import com.mirada.image.Codecs;
import com.mirada.image.NativeLibraries;
import com.mirada.os.Os;
import com.mirada.os.ToolPath;
import com.mirada.os.Trash;
import com.mirada.print.Printing;
import org.jspecify.annotations.Nullable;

import static com.mirada.i18n.Messages.tr;

/**
 * The Doctor (DIAG-07, Pauta 6.2.0): what Mirada depends on outside itself, each a row with a
 * status and, when it is not OK, what to do and where to read more. The image codecs, the config
 * folder, the trash, Linux's print dialog and the runtime. {@link #run} probes, off the FX thread;
 * each row's verdict is a rule of its own, from the facts probed.
 */
public final class Doctor {

    /** A row's verdict: works, works without something, or does not work. */
    public enum Status {
        OK,
        WARNING,
        FAILED;

        /** {@code ok}, {@code warning}, {@code failed}: its catalog key and its style class. */
        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** OK, Warning or Failed, in the language in use. */
        public String title() {
            return tr("doctor.status." + key());
        }
    }

    /** One row: what was checked, how it went, what was found, and for a row not OK its fix and link. */
    public record Check(
            String name,
            Status status,
            String detail,
            @Nullable String fix,
            @Nullable String link) {}

    private Doctor() {}

    /**
     * Every check, in order: the runtime, the codecs, the config folder, the trash, then printing
     * on Linux. Loads the codecs the first time and reads the disk: never on the FX thread.
     */
    public static List<Check> run(Path configFolder) {
        List<Check> checks = new ArrayList<>();
        checks.add(runtime(
                System.getProperty("java.runtime.version", System.getProperty("java.version", "")),
                System.getProperty("java.vendor", ""),
                System.getProperty("javafx.runtime.version"),
                "runtime".equals(System.getProperty("org.graalvm.nativeimage.imagecode"))));
        List<String> versions = bundleVersions();
        boolean bundled = Codecs.bundled();
        for (Codecs.Codec codec : Codecs.probe()) {
            checks.add(codec(
                    codec.library(),
                    codec.loaded(),
                    codec.origin(),
                    version(codec.library().title(), versions),
                    bundled));
        }
        checks.add(configFolder(configFolder, Files.isDirectory(configFolder), writable(configFolder)));
        Os.Kind os = Os.host();
        Path trash = Trash.homeTrash();
        checks.add(trash(os, trash, os == Os.Kind.LINUX && writable(trash), ToolPath.onPath("gio") != null));
        if (os == Os.Kind.LINUX) checks.add(printing(Printing.gtkAvailable()));
        return List.copyOf(checks);
    }

    /** The bundle's {@code VERSIONS.txt}, a line a library; empty without a bundle. */
    private static List<String> bundleVersions() {
        Path file = NativeLibraries.versionsFile();
        if (file == null) return List.of();
        try {
            return Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException unreadable) {
            return List.of();
        }
    }

    /** {@code library}'s version in the bundle's list ({@code libheif v1.23.7}), or null. */
    static @Nullable String version(String library, List<String> lines) {
        for (String line : lines) {
            String[] words = line.strip().split("\\s+");
            if (words.length >= 2 && words[0].equals(library)) return words[1];
        }
        return null;
    }

    /**
     * Whether {@code folder} can be written, or made where it does not exist yet: the nearest folder
     * that exists is writable.
     */
    static boolean writable(Path folder) {
        Path at = folder.toAbsolutePath();
        while (at != null && !Files.exists(at)) at = at.getParent();
        return at != null && Files.isDirectory(at) && Files.isWritable(at);
    }

    /** The runtime, for the record: Java and its vendor, JavaFX, and the native image or the JVM. */
    static Check runtime(String java, String vendor, @Nullable String javafx, boolean nativeImage) {
        StringBuilder detail = new StringBuilder("Java ").append(java);
        if (!vendor.isBlank()) detail.append(" (").append(vendor).append(')');
        if (javafx != null) detail.append(" · JavaFX ").append(javafx);
        detail.append(" · ").append(tr(nativeImage ? "doctor.runtime.native" : "doctor.runtime.jvm"));
        return new Check(tr("doctor.runtime"), Status.OK, detail.toString(), null, null);
    }

    /**
     * A codec: where it loaded from, with its version when it is the bundle's. A missing one fails
     * when its formats then do not open (libheif, libjxl) and warns when another decoder takes them
     * (libjpeg-turbo, libwebp). The fix is a reinstall where the bundle should have had it, else the
     * system's package.
     */
    static Check codec(
            Codecs.Library library,
            boolean loaded,
            @Nullable String origin,
            @Nullable String version,
            boolean bundled) {
        String key = library.name().toLowerCase(Locale.ROOT);
        if (!loaded) {
            boolean opens = library == Codecs.Library.LIBJPEG_TURBO || library == Codecs.Library.LIBWEBP;
            return new Check(
                    library.title(),
                    opens ? Status.WARNING : Status.FAILED,
                    tr("doctor.codec.missing." + key),
                    bundled ? tr("doctor.codec.reinstall") : tr("doctor.codec.install", library.title()),
                    bundled ? AppInfo.RELEASES_URL : AppInfo.DOCS_URL + "formats/");
        }
        String where = origin == null || origin.equals("system")
                ? tr("doctor.codec.system")
                : origin.equals("bundle") ? tr("doctor.codec.bundle") : tr("doctor.codec.folder", origin);
        String detail = version != null && "bundle".equals(origin) ? version + ", " + where : where;
        return new Check(library.title(), Status.OK, detail, null, null);
    }

    /** The config folder: there and writable, or still to be made where it can be, or not writable. */
    static Check configFolder(Path folder, boolean exists, boolean writable) {
        String path = AppInfo.tildeHome(folder.toString());
        if (writable) {
            return new Check(
                    tr("doctor.config"), Status.OK, exists ? path : tr("doctor.config.notYet", path), null, null);
        }
        return new Check(
                tr("doctor.config"),
                Status.FAILED,
                tr("doctor.config.readOnly", path),
                tr("doctor.config.fix"),
                AppInfo.DOCS_URL + "settings/");
    }

    /**
     * The trash: on Linux the home trash must be writable, and {@code gio} is wanted for a file on
     * another drive; the Recycle Bin and the Mac's Trash are the desktop's own, with nothing to check.
     */
    static Check trash(Os.Kind os, Path linuxTrash, boolean writable, boolean gio) {
        String name = tr(os == Os.Kind.WINDOWS ? "trash.recycleBin" : "trash.trash");
        if (os == Os.Kind.MAC) return new Check(name, Status.OK, tr("doctor.trash.mac"), null, null);
        if (os == Os.Kind.WINDOWS) return new Check(name, Status.OK, tr("doctor.trash.windows"), null, null);
        String path = AppInfo.tildeHome(linuxTrash.toString());
        if (!writable) {
            return new Check(name, Status.FAILED, tr("doctor.trash.readOnly", path), tr("doctor.trash.fix"), null);
        }
        if (!gio) {
            return new Check(name, Status.WARNING, tr("doctor.trash.noGio", path), tr("doctor.trash.gioFix"), null);
        }
        return new Check(name, Status.OK, tr("doctor.trash.linux", path), null, null);
    }

    /** Linux's print dialog, GTK 3's. */
    static Check printing(boolean gtk) {
        return gtk
                ? new Check(tr("doctor.print"), Status.OK, tr("doctor.print.ok"), null, null)
                : new Check(
                        tr("doctor.print"), Status.FAILED, tr("doctor.print.missing"), tr("doctor.print.fix"), null);
    }

    /** The line over the rows: everything in place, or how many failed and warn. */
    public static String summary(List<Check> checks) {
        long failed = checks.stream().filter(c -> c.status() == Status.FAILED).count();
        long warnings =
                checks.stream().filter(c -> c.status() == Status.WARNING).count();
        if (failed == 0 && warnings == 0) return tr("doctor.summary.ok", AppInfo.NAME);
        StringJoiner line = new StringJoiner(" · ");
        if (failed > 0) line.add(tr("doctor.summary.failed", failed));
        if (warnings > 0) line.add(tr("doctor.summary.warnings", warnings));
        return line.toString();
    }

    /**
     * Copy as text: the title and summary, then a line a check, its status in brackets, and under a
     * row not OK its fix and link, indented.
     */
    public static String report(List<Check> checks) {
        StringBuilder text = new StringBuilder();
        text.append(tr("doctor.reportTitle", AppInfo.NAME))
                .append('\n')
                .append(summary(checks))
                .append("\n\n");
        for (Check check : checks) {
            text.append('[')
                    .append(check.status().title())
                    .append("] ")
                    .append(check.name())
                    .append(": ")
                    .append(check.detail())
                    .append('\n');
            String fix = check.fix();
            if (fix != null) text.append("    ").append(fix).append('\n');
            String link = check.link();
            if (link != null) text.append("    ").append(link).append('\n');
        }
        return text.toString();
    }
}
