package com.mirada.settings;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import com.mirada.edit.Crop;
import com.mirada.edit.Edit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** DIAG-08: an unsaved edit kept on disk while it is made, and what a crash leaves of it. */
class EditRecoveryTest {

    @TempDir
    Path dir;

    private static final Edit TURNED = new Edit(1, true, false, new Crop(0.1, 0.2, 0.5, 0.6));

    @Test
    void anEditIsKeptUntilThereIsNothingToLose() throws Exception {
        EditRecovery recovery = new EditRecovery(dir, FileWrites.direct());
        EditRecovery.Slot slot = recovery.slot();
        Path photo = dir.resolve("photo.jpg");
        slot.keep(photo, TURNED, "SQUARE");
        List<EditRecovery.Kept> left = recovery.left();
        assertEquals(1, left.size());
        assertEquals(photo.toAbsolutePath(), left.getFirst().image());
        assertEquals(TURNED, left.getFirst().edit());
        assertEquals("SQUARE", left.getFirst().shape());

        slot.keep(photo, TURNED.turned(1), "FREE");
        assertEquals(1, recovery.left().size(), "one file per editor, written over");
        assertEquals(2, recovery.left().getFirst().edit().turns());

        slot.clear();
        assertTrue(recovery.left().isEmpty(), "saved, discarded or closed: nothing left");
    }

    @Test
    void twoEditorsKeepTwoAndForgettingOneLeavesTheOther() {
        EditRecovery recovery = new EditRecovery(dir, FileWrites.direct());
        recovery.slot().keep(dir.resolve("a.jpg"), TURNED, "FREE");
        recovery.slot().keep(dir.resolve("b.jpg"), TURNED, "FREE");
        List<EditRecovery.Kept> left = recovery.left();
        assertEquals(2, left.size());
        recovery.forget(left.getFirst());
        assertEquals(1, recovery.left().size());
    }

    @Test
    void aFileThatWillNotReadIsSkipped() throws Exception {
        Path folder = Files.createDirectories(dir.resolve(EditRecovery.FOLDER));
        Files.writeString(
                folder.resolve("edit-broken.json"), "{\"image\":\"/a.jpg\",\"crop\":\"NaN,0,1,1\",\"turns\":1}");
        Files.writeString(folder.resolve("edit-none.json"), "{\"image\":\"/a.jpg\",\"turns\":0}");
        Files.writeString(folder.resolve("edit-newer.json"), "{\"schemaVersion\":99,\"image\":\"/a.jpg\",\"turns\":1}");
        Files.writeString(folder.resolve("edit-garbled.json"), "not json");
        assertTrue(new EditRecovery(dir, FileWrites.direct()).left().isEmpty());
    }

    @Test
    void theFileRoundTrips() {
        Properties properties = EditRecovery.properties(Path.of("/photos/a.jpg"), TURNED, "FOUR_THREE");
        EditRecovery.Kept kept = EditRecovery.kept(Path.of("x"), properties);
        assertEquals(TURNED, kept == null ? null : kept.edit());
        assertNull(EditRecovery.kept(Path.of("x"), new Properties()), "no image named");
    }

    @Test
    void keptEditsAreNotExported() {
        assertFalse(ConfigExport.exported(Path.of(EditRecovery.FOLDER, "edit-1.json")));
    }
}
