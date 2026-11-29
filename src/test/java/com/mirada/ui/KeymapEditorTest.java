package com.mirada.ui;

import java.awt.Color;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.mirada.os.Os;
import com.mirada.settings.Settings;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static com.mirada.ui.FxTestSupport.call;
import static com.mirada.ui.FxTestSupport.fx;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * KBD-12: Settings lists every command with its keys, finds one by name or key, records a key for
 * it that every window then follows, and names a key another command has before it moves.
 */
@Tag("fx")
class KeymapEditorTest {

    @TempDir
    Path dir;

    @AfterEach
    void cleanUp() throws Exception {
        Confirm.answeredBy(null);
        FxToolkit.cleanupStages();
        fx(() -> Keybindings.use(Settings.DEFAULT_KEYMAP, Map.of(), Settings.defaultPaletteKeys(Os.isMac())));
    }

    private WindowFixture open() throws Exception {
        Path image = WindowFixture.png(dir.resolve("photos"), "a.png", 20, 20, Color.ORANGE);
        WindowFixture window = WindowFixture.open(dir.resolve("config"), image);
        window.waitForImage("a.png");
        return window;
    }

    private static KeymapEditor editor(WindowFixture window) throws Exception {
        window.run(Command.EDIT_KEYS);
        SettingsWindow settings = window.field("settingsWindow");
        assertTrue(call(() -> settings.stage().isShowing()));
        assertEquals(SettingsPages.Page.KEYS, call(settings::page));
        return settings.keymapEditor();
    }

    private static void press(Node target, KeyCode code) throws Exception {
        fx(() -> Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false)));
    }

    /** Chooses {@code command}'s row and records {@code key} for it, from the keyboard. */
    private static void record(KeymapEditor editor, Command command, KeyCode key) throws Exception {
        fx(() -> {
            editor.filter().clear();
            editor.list().getSelectionModel().select(command);
        });
        press(editor.list(), KeyCode.ENTER);
        assertEquals(
                "Press the key for " + command.label() + ", or Esc to cancel.",
                call(() -> editor.message().getText()));
        press(editor.list().getScene().getRoot(), key);
    }

    @Test
    void everyCommandIsListedAndTheFilterFindsOneByNameOrKey() throws Exception {
        try (WindowFixture window = open()) {
            KeymapEditor editor = editor(window);
            assertEquals(
                    Command.values().length, call(() -> editor.list().getItems().size()));
            assertTrue(call(() -> editor.filter().isFocused()), "Customize Keys… puts the cursor in the filter");
            fx(() -> editor.filter().setText("rotate right"));
            assertTrue(call(() -> editor.list().getItems().contains(Command.ROTATE_CLOCKWISE)));
            assertFalse(call(() -> editor.list().getItems().contains(Command.NEXT)));
            String key = call(() -> Keybindings.current().chord(Command.RENAME).getDisplayText());
            fx(() -> editor.filter().setText(key));
            assertTrue(call(() -> editor.list().getItems().contains(Command.RENAME)), key);
            assertEquals(Command.RENAME.group(), call(() -> editor.rowNote(Command.RENAME)), "a row names its group");
        }
    }

    @Test
    void aRecordedKeyRunsTheCommandAndEscapeCancels() throws Exception {
        try (WindowFixture window = open()) {
            KeymapEditor editor = editor(window);
            record(editor, Command.FIRST, KeyCode.ESCAPE);
            assertFalse(window.settings.keys().containsKey(Command.FIRST.id()), "Escape records nothing");
            assertFalse(call(() -> editor.message().isVisible()));

            record(editor, Command.FIRST, KeyCode.F4);
            assertEquals(Command.FIRST, call(() -> Keybindings.current().commandFor(Command.Context.VIEWER, "f4")));
            assertTrue(window.settings.keys().get(Command.FIRST.id()).endsWith("f4"));
            assertEquals(
                    "F4 now runs " + Command.FIRST.label() + ".",
                    call(() -> editor.message().getText()));
            assertTrue(call(() -> editor.rowNote(Command.FIRST)).endsWith("your own keys"));

            // No keys, then Default: the keymap's keys again, the user's line gone.
            Confirm.answeredBy(q -> Confirm.Answer.ACTION);
            fx(editor.removeButton()::fire);
            assertEquals("", window.settings.keys().get(Command.FIRST.id()));
            assertNull(call(() -> Keybindings.current().commandFor(Command.Context.VIEWER, "f4")));
            fx(editor.resetButton()::fire);
            assertFalse(window.settings.keys().containsKey(Command.FIRST.id()));
            assertTrue(call(() -> editor.resetButton().isDisabled()));
        }
    }

    @Test
    void aTakenKeyIsNamedAndMovesOnlyOnceTheUserSaysSo() throws Exception {
        try (WindowFixture window = open()) {
            KeymapEditor editor = editor(window);
            record(editor, Command.FIRST, KeyCode.F4);
            List<Confirm.Question> asked = new CopyOnWriteArrayList<>();
            Confirm.answeredBy(q -> {
                asked.add(q);
                return Confirm.Answer.CANCEL;
            });
            record(editor, Command.LAST, KeyCode.F4);
            assertEquals(1, asked.size());
            assertEquals(
                    "Give F4 to " + Command.LAST.label() + "?", asked.getFirst().header());
            assertEquals(
                    "F4 still runs " + Command.FIRST.label() + ".",
                    call(() -> editor.message().getText()));
            assertTrue(call(() -> editor.message().getStyleClass().contains("keymap-warning")));
            assertEquals("F4 is wanted by " + Command.LAST.label(), call(() -> editor.rowNote(Command.FIRST)));
            assertEquals(Command.FIRST, call(() -> Keybindings.current().commandFor(Command.Context.VIEWER, "f4")));

            Confirm.answeredBy(q -> Confirm.Answer.ACTION);
            record(editor, Command.LAST, KeyCode.F4);
            assertEquals(Command.LAST, call(() -> Keybindings.current().commandFor(Command.Context.VIEWER, "f4")));
            assertEquals(
                    "F4 now runs " + Command.LAST.label() + ", no longer " + Command.FIRST.label() + ".",
                    call(() -> editor.message().getText()));
            assertEquals("F4 went to " + Command.LAST.label(), call(() -> editor.rowNote(Command.FIRST)));
            // First keeps its own keys, the keymap's again: its line is gone from the settings.
            assertFalse(window.settings.keys().containsKey(Command.FIRST.id()));
        }
    }

    @Test
    void thePalettesOnlyKeyIsNeverTaken() throws Exception {
        try (WindowFixture window = open()) {
            fx(() -> window.settings.setPaletteKeys("f6"));
            KeymapEditor editor = editor(window);
            Confirm.answeredBy(q -> {
                throw new AssertionError("asked: " + q.header());
            });
            record(editor, Command.NEXT, KeyCode.F6);
            assertEquals("f6", window.settings.paletteKeys());
            assertTrue(call(() -> editor.message().getText()).contains("only key"));
        }
    }

    @Test
    void theSettingsSearchFindsTheListByKeysAndCarriesACommandsName() throws Exception {
        try (WindowFixture window = open()) {
            KeymapEditor editor = editor(window);
            SettingsWindow settings = window.field("settingsWindow");
            for (String query : List.of("keys", "shortcut", "keymap")) {
                fx(() -> settings.search().setText(query));
                assertEquals(SettingsPages.Page.KEYS, call(settings::page), query);
                assertEquals("", call(() -> editor.filter().getText()), query + " finds the list, whole");
            }
            fx(() -> settings.search().setText("rotate right"));
            assertEquals("rotate right", call(() -> editor.filter().getText()));
            fx(() -> settings.search().clear());
            assertEquals("", call(() -> editor.filter().getText()));
        }
    }
}
