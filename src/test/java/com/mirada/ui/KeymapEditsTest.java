package com.mirada.ui;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rules of Settings' list of commands and their keys (KBD-12): what it lists, finds and writes. */
class KeymapEditsTest {

    private static final String PALETTE = "C-S-p";

    private static Keymap base() throws Exception {
        return Keymap.parse("test", """
                {"bindings": {
                  "go.next": ["right", "space"],
                  "go.previous": "left",
                  "image.rotateRight": "r",
                  "editor.rotateRight": "r",
                  "palette.show": "f1"
                }}
                """);
    }

    private static Map<String, String> layer(Map<String, String> keys) {
        return Keybindings.userLayer(keys, PALETTE);
    }

    @Test
    void everyCommandIsListedOnceByGroup() {
        List<Command> listed = KeymapEdits.commands();
        assertEquals(Command.values().length, listed.size());
        assertEquals(EnumSet.allOf(Command.class), EnumSet.copyOf(listed));
        // A group's commands stand together.
        List<String> groups = listed.stream().map(Command::group).distinct().toList();
        for (int i = 1; i < listed.size(); i++) {
            String was = listed.get(i - 1).group();
            String now = listed.get(i).group();
            if (!was.equals(now)) assertTrue(groups.indexOf(was) < groups.indexOf(now), was + " then " + now);
        }
    }

    @Test
    void theFilterFindsATitleAGroupOrAKeyByEveryWord() {
        assertTrue(KeymapEdits.matches("", "Rotate Right", "Image", "image.rotateRight", "R"));
        assertTrue(KeymapEdits.matches("rot right", "Rotate Right", "Image", "image.rotateRight", "R"));
        assertTrue(KeymapEdits.matches("image", "Rotate Right", "Image", "image.rotateRight", "R"));
        assertTrue(KeymapEdits.matches("ctrl+r", "Rename", "Image", "file.rename", "Ctrl+R C-r"));
        assertTrue(KeymapEdits.matches("C-r", "Rename", "Image", "file.rename", "Ctrl+R C-r"));
        assertFalse(KeymapEdits.matches("rotate left", "Rotate Right", "Image", "image.rotateRight", "R"));
    }

    @Test
    void aKeyAnotherCommandHasWhereBothWorkIsAConflict() throws Exception {
        Keybindings keys = Keybindings.layered(base(), false, layer(Map.of()));
        assertEquals(Command.NEXT, KeymapEdits.conflict(keys, Command.PREVIOUS, "space"));
        assertNull(KeymapEdits.conflict(keys, Command.NEXT, "space"), "its own key");
        assertNull(KeymapEdits.conflict(keys, Command.PREVIOUS, "f4"), "a free key");
        // R turns the image in the viewer and the picture in the editor: no conflict between them.
        assertEquals(Command.ROTATE_CLOCKWISE, KeymapEdits.conflict(keys, Command.FIRST, "r"));
        assertNull(KeymapEdits.conflict(keys, Command.EDITOR_UNDO, "f4"));
        assertEquals(Command.EDITOR_ROTATE_RIGHT, KeymapEdits.conflict(keys, Command.EDITOR_UNDO, "r"));
    }

    @Test
    void aNewKeyGoesAfterTheCommandsOthers() throws Exception {
        Keybindings keys = Keybindings.layered(base(), false, layer(Map.of()));
        Map<String, String> next = KeymapEdits.withKey(layer(Map.of()), keys, Command.PREVIOUS, "S-tab");
        assertEquals("left S-tab", next.get("go.previous"));
        assertFalse(next.containsKey("go.next"), "nothing taken");
        assertEquals(PALETTE, next.get("palette.show"));
        Keybindings after = Keybindings.layered(base(), false, next);
        assertEquals(Command.PREVIOUS, after.commandFor(Command.Context.VIEWER, "S-tab"));
        assertEquals(Command.PREVIOUS, after.commandFor(Command.Context.VIEWER, "left"));
    }

    @Test
    void aTakenKeyMovesAndTheOtherCommandKeepsTheRest() throws Exception {
        Keybindings keys = Keybindings.layered(base(), false, layer(Map.of()));
        Map<String, String> next = KeymapEdits.withKey(layer(Map.of()), keys, Command.PREVIOUS, "space");
        assertEquals("left space", next.get("go.previous"));
        assertEquals("right", next.get("go.next"));
        Keybindings after = Keybindings.layered(base(), false, next);
        assertEquals(Command.PREVIOUS, after.commandFor(Command.Context.VIEWER, "space"));
        assertEquals(List.of("right"), after.tokens(Command.NEXT));
    }

    @Test
    void takingThePalettesOnlyKeyLeavesItKeyless() throws Exception {
        Map<String, String> layer = Keybindings.userLayer(Map.of(), "f4");
        Keybindings keys = Keybindings.layered(base(), false, layer);
        Map<String, String> next = KeymapEdits.withKey(layer, keys, Command.NEXT, "f4");
        assertTrue(KeymapEdits.paletteKeyless(next));
        assertFalse(KeymapEdits.paletteKeyless(layer));
    }

    @Test
    void noKeysIsABlankBindingAndDefaultDropsIt() {
        Map<String, String> none = KeymapEdits.withoutKeys(layer(Map.of()), Command.NEXT);
        assertEquals("", none.get("go.next"));
        assertTrue(KeymapEdits.changed(none, Command.NEXT, PALETTE));
        Map<String, String> back = KeymapEdits.reset(none, Command.NEXT, PALETTE);
        assertFalse(back.containsKey("go.next"));
        assertFalse(KeymapEdits.changed(back, Command.NEXT, PALETTE));
        // The palette's keys are always the user's: Default is its own first ones.
        Map<String, String> palette =
                KeymapEdits.reset(Keybindings.userLayer(Map.of(), "f4"), Command.PALETTE, PALETTE);
        assertEquals(PALETTE, palette.get("palette.show"));
        assertFalse(KeymapEdits.changed(palette, Command.PALETTE, PALETTE));
        assertTrue(KeymapEdits.changed(Keybindings.userLayer(Map.of(), "f4"), Command.PALETTE, PALETTE));
    }

    @Test
    void defaultNamesTheKeysItTakesBackAndTakingLeavesTheOthersTheirRest() throws Exception {
        // The user gave Space to Previous, so Next has Right alone.
        Map<String, String> mine = layer(Map.of("go.next", "right", "go.previous", "left space"));
        Map<String, String> reset = KeymapEdits.reset(mine, Command.NEXT, PALETTE);
        List<KeymapEdits.Conflict> taken = KeymapEdits.taken(base(), reset, Command.NEXT, PALETTE);
        assertEquals(List.of(new KeymapEdits.Conflict(Command.PREVIOUS, "space")), taken);
        Keybindings after = Keybindings.layered(base(), false, reset);
        Map<String, String> next = KeymapEdits.taking(reset, after, taken);
        assertEquals("left", next.get("go.previous"));
        Keybindings done = Keybindings.layered(base(), false, next);
        assertEquals(List.of("right", "space"), done.tokens(Command.NEXT));
        assertTrue(KeymapEdits.taken(base(), KeymapEdits.reset(mine, Command.FIRST, PALETTE), Command.FIRST, PALETTE)
                .isEmpty());
    }

    @Test
    void keysThatAreTheKeymapsOwnFollowItAgain() throws Exception {
        Map<String, String> layer =
                layer(Map.of("go.next", "right space", "go.previous", "left S-tab", "go.first", "right space"));
        Map<String, String> pruned = KeymapEdits.pruned(base(), layer);
        assertFalse(pruned.containsKey("go.next"), "the keymap's own keys");
        assertEquals("left S-tab", pruned.get("go.previous"));
        assertEquals("right space", pruned.get("go.first"), "another command's keys");
        assertEquals(PALETTE, pruned.get("palette.show"), "the palette's stay, the keymap's f1 or not");
        assertEquals(Map.of("go.first", "right space", "go.previous", "left S-tab"), KeymapEdits.userKeys(pruned));
    }

    @Test
    void keysInForceAreTokensInTheOrderShown() throws Exception {
        Keybindings keys = Keybindings.layered(base(), false, layer(Map.of("go.previous", "S-left M-S-left")));
        assertEquals(List.of("S-left", "M-S-left"), keys.tokens(Command.PREVIOUS));
        assertEquals(List.of(), keys.tokens(Command.LAST));
    }
}
