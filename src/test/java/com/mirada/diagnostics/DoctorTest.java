package com.mirada.diagnostics;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.mirada.AppInfo;
import com.mirada.diagnostics.Doctor.Check;
import com.mirada.diagnostics.Doctor.Status;
import com.mirada.image.Codecs.Library;
import com.mirada.os.Os;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Doctor's rules (DIAG-07): each row's verdict from the facts probed, and its report as text.
 * Every row that is not OK carries a fix.
 */
class DoctorTest {

    @Test
    void aBundledCodecSaysItsVersionAndASystemOneWhereItCameFrom() {
        Check bundled = Doctor.codec(Library.LIBHEIF, true, "bundle", "v1.23.7", true);
        assertEquals(new Check("libheif", Status.OK, "v1.23.7, bundled with Mirada", null, null), bundled);
        assertEquals(
                "the system's copy",
                Doctor.codec(Library.LIBJXL, true, "system", null, false).detail());
        assertEquals(
                "from /opt/homebrew/lib",
                Doctor.codec(Library.LIBWEBP, true, "/opt/homebrew/lib", "v1.6.0", false)
                        .detail(),
                "the bundle's version is not the system's");
    }

    @Test
    void aMissingCodecFailsWhenItsFormatsDoNotOpenAndWarnsWhenAnotherDecoderTakesThem() {
        Check heif = Doctor.codec(Library.LIBHEIF, false, null, null, true);
        assertEquals(Status.FAILED, heif.status());
        assertEquals(AppInfo.RELEASES_URL, heif.link(), "a bundle without it: reinstall");
        assertNotNull(heif.fix());
        assertEquals(
                Status.FAILED,
                Doctor.codec(Library.LIBJXL, false, null, null, true).status());
        Check jpeg = Doctor.codec(Library.LIBJPEG_TURBO, false, null, null, false);
        assertEquals(Status.WARNING, jpeg.status());
        assertEquals(AppInfo.DOCS_URL + "formats/", jpeg.link(), "no bundle: the formats page");
        assertTrue(jpeg.fix() != null && jpeg.fix().contains("libjpeg-turbo"), jpeg.fix());
        assertEquals(
                Status.WARNING,
                Doctor.codec(Library.LIBWEBP, false, null, null, false).status());
    }

    @Test
    void theBundlesVersionIsTheWordAfterTheLibrarysName() {
        List<String> lines = List.of("libheif v1.23.7", "dav1d 1.5.4 (asm: true)", "libjpeg-turbo 3.2.0 (simd: ON)");
        assertEquals("v1.23.7", Doctor.version("libheif", lines));
        assertEquals("3.2.0", Doctor.version("libjpeg-turbo", lines));
        assertNull(Doctor.version("libjxl", lines));
        assertNull(Doctor.version("libheif", List.of("libheif")));
    }

    @Test
    void theConfigFolderMustBeWritableOrMakeable(@TempDir Path dir) throws Exception {
        assertEquals(Status.OK, Doctor.configFolder(dir, true, true).status());
        Check notYet = Doctor.configFolder(dir.resolve("new"), false, true);
        assertEquals(Status.OK, notYet.status());
        assertTrue(notYet.detail().endsWith("made at the first change"), notYet.detail());
        Check readOnly = Doctor.configFolder(dir, true, false);
        assertEquals(Status.FAILED, readOnly.status());
        assertTrue(readOnly.detail().startsWith(AppInfo.tildeHome(dir.toString())), readOnly.detail());
        assertNotNull(readOnly.fix());

        assertTrue(Doctor.writable(dir));
        assertTrue(Doctor.writable(dir.resolve("a/b/c")), "made under a writable folder");
        Path file = Files.writeString(dir.resolve("file"), "");
        assertFalse(Doctor.writable(file), "a file is no folder");
    }

    @Test
    void linuxsTrashMustBeWritableAndWantsGioTheOthersAreTheDesktops() {
        Path trash = Path.of("/home/someone/.local/share/Trash");
        assertEquals(Status.OK, Doctor.trash(Os.Kind.LINUX, trash, true, true).status());
        Check noGio = Doctor.trash(Os.Kind.LINUX, trash, true, false);
        assertEquals(Status.WARNING, noGio.status());
        assertTrue(noGio.fix() != null && noGio.fix().contains("gio"), noGio.fix());
        Check readOnly = Doctor.trash(Os.Kind.LINUX, trash, false, true);
        assertEquals(Status.FAILED, readOnly.status());
        assertNotNull(readOnly.fix());
        assertEquals(
                "Recycle Bin",
                Doctor.trash(Os.Kind.WINDOWS, trash, false, false).name());
        assertEquals(
                Status.OK, Doctor.trash(Os.Kind.WINDOWS, trash, false, false).status());
        assertEquals("Trash", Doctor.trash(Os.Kind.MAC, trash, false, false).name());
        assertEquals(Status.OK, Doctor.trash(Os.Kind.MAC, trash, false, false).status());
    }

    @Test
    void printingNeedsGtkAndTheRuntimeIsForTheRecord() {
        assertEquals(Status.OK, Doctor.printing(true).status());
        Check noGtk = Doctor.printing(false);
        assertEquals(Status.FAILED, noGtk.status());
        assertNotNull(noGtk.fix());
        assertEquals(
                "Java 25.0.1 (Oracle Corporation) · JavaFX 27 · native image",
                Doctor.runtime("25.0.1", "Oracle Corporation", "27", true).detail());
        assertEquals("Java 25 · JVM", Doctor.runtime("25", "", null, false).detail());
    }

    @Test
    void theSummaryCountsWhatIsNotOkAndTheReportGivesEachFix() {
        Check ok = new Check("Runtime", Status.OK, "Java 25", null, null);
        Check failed = new Check("libheif", Status.FAILED, "Not loaded.", "Reinstall.", "https://example.org/r");
        Check warning = new Check("Trash", Status.WARNING, "No gio.", "Install gio.", null);
        assertEquals("Everything Mirada depends on is in place.", Doctor.summary(List.of(ok)));
        assertEquals("1 failed · 1 with a warning", Doctor.summary(List.of(ok, failed, warning)));
        assertEquals("1 with a warning", Doctor.summary(List.of(warning)));
        assertEquals("""
                Mirada Doctor
                1 failed · 1 with a warning

                [OK] Runtime: Java 25
                [Failed] libheif: Not loaded.
                    Reinstall.
                    https://example.org/r
                [Warning] Trash: No gio.
                    Install gio.
                """, Doctor.report(List.of(ok, failed, warning)));
    }

    /** The checks on this machine: a row each, and every row not OK with its fix. */
    @Test
    void everyCheckRunsHereAndEveryProblemHasAFix(@TempDir Path dir) {
        List<Check> checks = Doctor.run(dir);
        assertTrue(checks.size() >= 7, checks.toString());
        assertEquals("Runtime", checks.getFirst().name());
        for (Check check : checks) {
            if (check.status() != Status.OK) assertNotNull(check.fix(), check.toString());
        }
        assertEquals(
                Status.OK,
                checks.stream()
                        .filter(c -> c.name().equals("Config folder"))
                        .findFirst()
                        .orElseThrow()
                        .status());
    }
}
