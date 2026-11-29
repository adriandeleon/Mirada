package com.mirada.ui;

import java.util.function.BooleanSupplier;

import org.jspecify.annotations.Nullable;

import static com.mirada.i18n.Messages.tr;

/**
 * Why a viewer command cannot run right now, or null when it can (KBD-04): the reason a greyed menu
 * row, palette row or button gives. The window gathers what it knows into a {@link State}; the
 * decision is here, pure, with its tests (QUAL-05, Pauta 6.2.0). The editor's commands and the
 * Bookmarks window's are decided by the editor and that window, which the viewer asks first.
 */
final class Availability {

    private Availability() {}

    /**
     * What the viewer knows as a menu opens. The two bookmark searches walk the folder, so they are
     * asked only for the commands that need them.
     *
     * @param editing the editor is open over the image
     * @param noRecent Open Recent has no folder to offer
     * @param titleBarMenus why the menus cannot move into the title bar here, or null when they can
     * @param uiZoom the interface zoom, in percent
     * @param nothingBookmarked no image or folder is bookmarked anywhere
     * @param index the image's place in the folder, or -1 with none
     * @param size the folder's images
     * @param imageShowing an image is on screen, not the placeholder
     * @param bookmarkAfter whether a bookmarked image follows this one in the folder
     * @param bookmarkBefore whether one precedes it
     * @param releaseKnown the update check found a newer release, with its page
     * @param updateChecked the update check has answered, or failed, at least once this run
     * @param checking the update check is asking now
     * @param nothingLogged the Debug Log is empty
     * @param nothingSaid the Message Log is empty
     * @param nothingTrashed this run moved nothing to the trash that it can put back
     * @param trashRestores this desktop's trash lets Mirada put a file back
     * @param windows the desktop calls it the Recycle Bin
     */
    record State(
            boolean editing,
            boolean noRecent,
            @Nullable String titleBarMenus,
            int uiZoom,
            boolean nothingBookmarked,
            int index,
            int size,
            boolean imageShowing,
            BooleanSupplier bookmarkAfter,
            BooleanSupplier bookmarkBefore,
            boolean releaseKnown,
            boolean updateChecked,
            boolean checking,
            boolean nothingLogged,
            boolean nothingSaid,
            boolean nothingTrashed,
            boolean trashRestores,
            boolean windows) {}

    /** Why {@code command} cannot run in {@code state}, or null when it can. Pure. */
    static @Nullable String reason(Command command, State state) {
        if (state.editing() && !duringEdit(command)) return tr("viewer.finishEditingReason");
        if (command == Command.OPEN_RECENT && state.noRecent()) return tr("viewer.noRecentFolder");
        if (command == Command.TITLE_BAR_MENUS) return state.titleBarMenus();
        String zoomReason = SettingsCommands.uiZoomUnavailable(command, state.uiZoom());
        if (zoomReason != null) return zoomReason;
        if (command == Command.GO_TO_BOOKMARK && state.nothingBookmarked()) return tr("viewer.nothingBookmarkedReason");
        String folderReason = command.unavailable(state.index(), state.size(), state.imageShowing());
        if (folderReason == null
                && command == Command.NEXT_BOOKMARK
                && !state.bookmarkAfter().getAsBoolean()) return tr("viewer.noBookmarkAfterReason");
        if (folderReason == null
                && command == Command.PREVIOUS_BOOKMARK
                && !state.bookmarkBefore().getAsBoolean()) return tr("viewer.noBookmarkBeforeReason");
        if (command == Command.OPEN_RELEASE && !state.releaseKnown())
            return state.updateChecked() ? tr("viewer.noNewerRelease") : tr("viewer.noReleaseKnown");
        if (command == Command.CHECK_FOR_UPDATES && state.checking()) return tr("viewer.alreadyChecking");
        if (command == Command.COPY_DEBUG_LOG && state.nothingLogged()) return tr("viewer.nothingLogged");
        if (command == Command.COPY_MESSAGES && state.nothingSaid()) return tr("viewer.nothingSaid");
        if (command == Command.UNDO_TRASH && state.nothingTrashed()) {
            String trash = Command.trash(state.windows());
            return state.trashRestores() ? tr("viewer.nothingTrashed", trash) : tr("viewer.putBackFromTrash", trash);
        }
        return folderReason;
    }

    /** The commands that leave the image alone, so they can run while the editor is open: its own too. Pure. */
    static boolean duringEdit(Command command) {
        if (command.context() != Command.Context.VIEWER) return true;
        return switch (command) {
            case PALETTE,
                    COPY_DETAILS,
                    FULL_SCREEN,
                    INFO,
                    ALL_METADATA,
                    THUMBNAILS,
                    SETTINGS,
                    SHORTCUTS,
                    DOCUMENTATION,
                    ABOUT,
                    HOME_PAGE,
                    RELEASES,
                    RELEASE_NOTES,
                    PAUTA,
                    PAUTA_RULES,
                    PAUTA_DOCS,
                    COPY_PAUTA,
                    CLOSE,
                    QUIT,
                    TITLE_BAR_MENUS,
                    BOOKMARK,
                    BOOKMARK_FOLDER,
                    NOTE,
                    FOLDER_NOTE,
                    BOOKMARKS,
                    STATUS_BAR,
                    MESSAGE_LOG,
                    COPY_MESSAGES,
                    CLEAR_MESSAGES,
                    DEBUG_LOG,
                    COPY_DEBUG_LOG,
                    EXPORT_DEBUG_LOG,
                    CLEAR_DEBUG_LOG,
                    DOCTOR,
                    COPY_DOCTOR,
                    EDIT_KEYS,
                    REPORT_PROBLEM,
                    CHECK_FOR_UPDATES,
                    OPEN_RELEASE,
                    THEME,
                    LANGUAGE,
                    KEYMAP,
                    THUMBNAILS_AT_START,
                    PROPERTIES_AT_START,
                    HIDE_CONTROLS_AFTER,
                    SLIDESHOW_SPEED,
                    UI_ZOOM,
                    UI_ZOOM_IN,
                    UI_ZOOM_OUT,
                    UI_ZOOM_RESET,
                    PALETTE_KEYS,
                    RESET_PALETTE_KEYS,
                    CHECK_DAILY,
                    EXPORT_CONFIG -> true;
            default -> false;
        };
    }
}
