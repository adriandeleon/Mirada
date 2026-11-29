package com.mirada.ui;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static com.mirada.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** QUAL-05 and KBD-04: why a viewer command is greyed, decided without a window. */
class AvailabilityTest {

    /** The second image of five on screen, with everything else at hand. */
    private static Availability.State ready() {
        return state(false, false, null, 100, false, 1, 5, true, () -> true, () -> true, true, true, false);
    }

    private static Availability.State state(
            boolean editing,
            boolean noRecent,
            @Nullable String titleBarMenus,
            int uiZoom,
            boolean nothingBookmarked,
            int index,
            int size,
            boolean imageShowing,
            BooleanSupplier after,
            BooleanSupplier before,
            boolean releaseKnown,
            boolean updateChecked,
            boolean nothingTrashed) {
        return new Availability.State(
                editing,
                noRecent,
                titleBarMenus,
                uiZoom,
                nothingBookmarked,
                index,
                size,
                imageShowing,
                after,
                before,
                releaseKnown,
                updateChecked,
                false,
                false,
                false,
                nothingTrashed,
                true,
                false);
    }

    @Test
    void everythingRunsWhenAllIsAtHand() {
        for (Command command : Command.values()) {
            if (command.context() != Command.Context.VIEWER) continue;
            if (command == Command.UI_ZOOM_RESET) continue; // nothing to reset at 100%
            assertNull(Availability.reason(command, ready()), command.name());
        }
    }

    @Test
    void theEditorLeavesOnlyWhatLeavesTheImageAlone() {
        Availability.State editing =
                state(true, false, null, 100, false, 1, 5, true, () -> true, () -> true, true, true, false);
        assertEquals(tr("viewer.finishEditingReason"), Availability.reason(Command.ROTATE_CLOCKWISE, editing));
        assertEquals(tr("viewer.finishEditingReason"), Availability.reason(Command.NEXT, editing));
        assertNull(Availability.reason(Command.INFO, editing));
        assertNull(Availability.reason(Command.QUIT, editing));
        assertTrue(Availability.duringEdit(Command.PALETTE));
        assertFalse(Availability.duringEdit(Command.MOVE_TO_TRASH));
        assertTrue(Availability.duringEdit(Command.EDITOR_SAVE), "the editor's own");
    }

    @Test
    void theFolderDecidesStepping() {
        Availability.State last =
                state(false, false, null, 100, false, 4, 5, true, () -> true, () -> true, true, true, false);
        assertEquals(Command.NEXT.unavailable(4, 5, true), Availability.reason(Command.NEXT, last));
        assertNull(Availability.reason(Command.PREVIOUS, last));
    }

    @Test
    void theBookmarksAreLookedForOnlyByTheCommandsThatStepToThem() {
        AtomicInteger asked = new AtomicInteger();
        BooleanSupplier none = () -> {
            asked.incrementAndGet();
            return false;
        };
        Availability.State lonely = state(false, false, null, 100, false, 1, 5, true, none, none, true, true, false);
        assertNull(Availability.reason(Command.ZOOM_IN, lonely));
        assertEquals(0, asked.get(), "a menu of other rows walks no folder");
        assertEquals(tr("viewer.noBookmarkAfterReason"), Availability.reason(Command.NEXT_BOOKMARK, lonely));
        assertEquals(tr("viewer.noBookmarkBeforeReason"), Availability.reason(Command.PREVIOUS_BOOKMARK, lonely));
        Availability.State unmarked = state(false, false, null, 100, true, 1, 5, true, none, none, true, true, false);
        assertEquals(tr("viewer.nothingBookmarkedReason"), Availability.reason(Command.GO_TO_BOOKMARK, unmarked));
    }

    @Test
    void theSettingsAndTheSessionGreyWhatHasNothingToDo() {
        Availability.State fresh =
                state(false, true, "Not here.", 200, false, 1, 5, true, () -> true, () -> true, true, true, false);
        assertEquals(tr("viewer.noRecentFolder"), Availability.reason(Command.OPEN_RECENT, fresh));
        assertEquals("Not here.", Availability.reason(Command.TITLE_BAR_MENUS, fresh), "the title bar's own reason");
        assertEquals(
                SettingsCommands.uiZoomUnavailable(Command.UI_ZOOM_IN, 200),
                Availability.reason(Command.UI_ZOOM_IN, fresh));
    }

    @Test
    void theUpdateCheckSaysWhyThereIsNoReleaseToOpen() {
        Availability.State unasked =
                state(false, false, null, 100, false, 1, 5, true, () -> true, () -> true, false, false, false);
        assertEquals(tr("viewer.noReleaseKnown"), Availability.reason(Command.OPEN_RELEASE, unasked));
        Availability.State upToDate =
                state(false, false, null, 100, false, 1, 5, true, () -> true, () -> true, false, true, false);
        assertEquals(tr("viewer.noNewerRelease"), Availability.reason(Command.OPEN_RELEASE, upToDate));
    }

    @Test
    void undoMoveToTrashNamesTheDesktopsTrash() {
        Availability.State nothing =
                state(false, false, null, 100, false, 1, 5, true, () -> true, () -> true, true, true, true);
        assertEquals(
                tr("viewer.nothingTrashed", Command.trash(false)), Availability.reason(Command.UNDO_TRASH, nothing));
        Availability.State windows = new Availability.State(
                false,
                false,
                null,
                100,
                false,
                1,
                5,
                true,
                () -> true,
                () -> true,
                true,
                true,
                false,
                false,
                false,
                true,
                false,
                true);
        assertEquals(
                tr("viewer.putBackFromTrash", Command.trash(true)), Availability.reason(Command.UNDO_TRASH, windows));
    }
}
