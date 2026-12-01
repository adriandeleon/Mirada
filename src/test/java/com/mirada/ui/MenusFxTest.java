package com.mirada.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Control;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.mirada.os.Os;
import com.mirada.settings.Bookmarks;
import com.mirada.settings.Settings;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The menus and icon buttons as a user meets them, in a real window on the Headless platform (Pauta
 * MENU-06, MENU-07, MENU-09, MENU-14, MENU-16, ICON-20, ICON-21, TBAR-01, TBAR-03, TBAR-08).
 */
@Tag("fx")
class MenusFxTest {

    @TempDir
    static Path config;

    private static Stage stage;
    private static ViewerWindow window;

    @BeforeAll
    static void open() throws Exception {
        FxTestSupport.start();
        Fonts.load();
        fx(() -> {
            Fonts.ready();
            Theme.apply(Settings.ThemeChoice.LIGHT);
            stage = new Stage();
            Settings settings = new Settings(config.resolve("settings.json"));
            window = new ViewerWindow(stage, settings, link -> {});
            window.show();
            // The Headless platform's screen is 1000 pixels square and draws nothing past it.
            stage.setX(0);
            stage.setY(0);
            stage.setWidth(900);
            stage.setHeight(700);
            return null;
        });
        // The menu bar is built after the first paint, or half a second after start without one.
        FxTestSupport.waitUntil(
                "the menu bar to be built",
                Duration.ofSeconds(10),
                () -> FxTestSupport.field(window, "afterFirstPaint") == null);
    }

    @AfterAll
    static void close() throws Exception {
        fx(() -> {
            closeMenus();
            stage.hide();
            return null;
        });
    }

    @Test
    void everyRowOfEveryMenuHasAGlyph() throws Exception {
        List<String> blank = new ArrayList<>();
        fx(() -> {
            // A Mac's system menu bar draws no icons (MENU-02).
            if (!Os.isMac()) {
                for (Menu menu : menuBar().getMenus())
                    unglyphed("menu bar > " + menu.getText(), menu.getItems(), blank);
            }
            OnScreenControls controls = new OnScreenControls(new StackPane(), c -> {});
            unglyphed("zoom menu", controls.zoomMenu().getItems(), blank);
            unglyphed("image menu", rightClick(viewport()).getItems(), blank);
            closeMenus();
            return null;
        });
        assertTrue(blank.isEmpty(), "rows without a glyph: " + blank);
    }

    @Test
    void previousAndNextAreInTheMenuBar() throws Exception {
        // TBAR-08: the floating arrows are not the only way to them.
        List<Object> commands = fx(() -> menuBar().getMenus().stream()
                .flatMap(menu -> menu.getItems().stream())
                .map(MenuItem::getUserData)
                .toList());
        assertTrue(commands.contains(Command.PREVIOUS) && commands.contains(Command.NEXT), commands.toString());
    }

    /**
     * MENU-17: no keymap, on any OS, takes F10 or a lone Alt, so the window's key filter leaves them
     * to JavaFX, which opens the in-window menu bar's first menu on either.
     */
    @Test
    void f10AndALoneAltAreLeftToTheMenuBar() {
        for (String keymap : Keymap.PRESETS) {
            for (boolean mac : new boolean[] {false, true}) {
                for (boolean vertical : new boolean[] {false, true}) {
                    Keybindings keys = Keybindings.layered(Keymap.load(keymap, mac), vertical, java.util.Map.of());
                    for (Command.Context where : Command.Context.values()) {
                        assertEquals(null, keys.commandFor(where, key(KeyCode.F10, false)), keymap);
                        assertEquals(
                                null,
                                keys.commandFor(
                                        where,
                                        new KeyEvent(
                                                KeyEvent.KEY_PRESSED, "", "", KeyCode.ALT, false, false, true, false)),
                                keymap);
                    }
                }
            }
        }
    }

    @Test
    void menusAreInterFourteenWhateverTheyOpenFrom() throws Exception {
        assertTrue(fx(Fonts::registered).contains("Inter Bold"), "Inter's faces are registered");
        fx(() -> {
            if (!Os.isMac()) {
                menuBar().getMenus().getFirst().show();
                assertInter(showingMenu(), "menu bar");
                closeMenus();
            }
            assertInter(rightClick(viewport()), "image menu");
            closeMenus();
            return null;
        });
    }

    /** MENU-16, WIN-12: the menus' 14 and 11 px are the UI zoom's, whatever opens them. */
    @Test
    void theUiZoomScalesEveryMenu() throws Exception {
        try {
            fx(() -> {
                // 110 %: a taller menu would pass the Headless platform's 1000-pixel screen.
                UiZoom.apply(110);
                return null;
            });
            fx(() -> {
                if (!Os.isMac()) {
                    Menu view = menuBar().getMenus().getFirst();
                    view.hide();
                    view.show();
                    assertInter(showingMenu(), "menu bar at 110 %", 1.1);
                    view.hide();
                    closeMenus();
                }
                assertInter(rightClick(viewport()), "image menu at 110 %", 1.1);
                closeMenus();
                return null;
            });
        } finally {
            fx(() -> {
                UiZoom.apply(Settings.DEFAULT_UI_ZOOM);
                return null;
            });
        }
    }

    @Test
    void oneRightClickMenuAtATimeAndThePressThatClosesItStillLands() throws Exception {
        fx(() -> {
            rightClick(viewport());
            rightClick(viewport());
            assertEquals(1, showingMenus().size(), "a second right-click replaces the first menu");
            int[] pressed = {0};
            var count = (javafx.event.EventHandler<MouseEvent>) e -> pressed[0]++;
            viewport().addEventHandler(MouseEvent.MOUSE_PRESSED, count);
            Event.fireEvent(viewport(), press(viewport(), MouseButton.PRIMARY));
            viewport().removeEventHandler(MouseEvent.MOUSE_PRESSED, count);
            assertTrue(showingMenus().isEmpty(), "a press inside the menu's own control closes it");
            assertEquals(1, pressed[0], "and is not consumed");
            return null;
        });
    }

    /**
     * A row runs on a release anywhere on it, its padding and the room right of a short chord
     * included, and closes its menu; JavaFX ran a {@link CustomMenuItem} only on a click on its
     * content, so a click there was lost. The content's own click does not run it a second time.
     */
    @Test
    void aRowRunsOnAReleaseAnywhereOnItOnce() throws Exception {
        fx(() -> {
            int[] ran = {0};
            CustomMenuItem item = AppMenus.inWindowRow(Command.FIT).item();
            item.setOnAction(e -> ran[0]++);
            CustomMenuItem wide = AppMenus.inWindowRow(Command.OPEN_RECENT).item();
            ContextMenu menu = new ContextMenu(item, wide);
            Bounds at = viewport().localToScreen(viewport().getBoundsInLocal());
            Popups.show(menu, viewport(), at.getMinX() + 20, at.getMinY() + 20);
            Node content = item.getContent();
            Node row = content.getParent();
            assertNotNull(row, "the row holds its content");
            Bounds onRow = row.getBoundsInLocal();
            Bounds ofContent = row.sceneToLocal(content.localToScene(content.getBoundsInLocal()));
            assertTrue(onRow.getMaxX() > ofContent.getMaxX(), "the row reaches past its content: " + onRow);

            // Released in the row's right padding, off the content.
            Event.fireEvent(row, release(row, onRow.getMaxX() - 2, onRow.getHeight() / 2));
            assertEquals(1, ran[0], "a release on the row's padding runs it");
            assertFalse(menu.isShowing(), "and closes the menu");

            Popups.show(menu, viewport(), at.getMinX() + 20, at.getMinY() + 20);
            Node title = content.lookup(".menu-item-title");
            Event.fireEvent(title, release(title, 2, 2));
            Event.fireEvent(title, mouse(MouseEvent.MOUSE_CLICKED, title, 2, 2));
            assertEquals(2, ran[0], "a click on the title runs it once");
            closeMenus();
            return null;
        });
    }

    private static MouseEvent release(Node target, double x, double y) {
        return mouse(MouseEvent.MOUSE_RELEASED, target, x, y);
    }

    private static MouseEvent mouse(javafx.event.EventType<MouseEvent> type, Node target, double x, double y) {
        javafx.geometry.Point2D screen = target.localToScreen(x, y);
        return new MouseEvent(
                type,
                x,
                y,
                screen.getX(),
                screen.getY(),
                MouseButton.PRIMARY,
                1,
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                true,
                false,
                true,
                null);
    }

    /** A press inside a menu on none of its rows, on a separator or its padding, closes it. */
    @Test
    void aPressInAMenuOffItsRowsClosesIt() throws Exception {
        fx(() -> {
            ContextMenu menu = rightClick(viewport());
            Node root = menu.getScene().getRoot();
            Node row = root.lookup(".menu-item");
            assertNotNull(row, "a row");
            Event.fireEvent(row, press(row, MouseButton.PRIMARY));
            assertEquals(1, showingMenus().size(), "a press on a row leaves the menu up");

            Node separator = root.lookup(".separator");
            assertNotNull(separator, "a separator");
            Event.fireEvent(separator, press(separator, MouseButton.PRIMARY));
            assertTrue(showingMenus().isEmpty(), "a press on a separator closes the menu");

            menu = rightClick(viewport());
            Node padding = menu.getScene().getRoot().lookup(".context-menu");
            assertNotNull(padding, "the menu's own region");
            Event.fireEvent(padding, press(padding, MouseButton.PRIMARY));
            assertTrue(showingMenus().isEmpty(), "a press on the menu's padding closes it");

            menu = rightClick(viewport());
            Node sortRow = menu.getScene().getRoot().lookup(".menu");
            Event.fireEvent(
                    sortRow,
                    new MouseEvent(
                            MouseEvent.MOUSE_ENTERED,
                            1,
                            1,
                            1,
                            1,
                            MouseButton.NONE,
                            0,
                            false,
                            false,
                            false,
                            false,
                            false,
                            false,
                            false,
                            false,
                            false,
                            false,
                            null));
            ContextMenu owner = menu;
            ContextMenu submenu = showingMenus().stream()
                    .filter(m -> m.getOwnerWindow() == owner)
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("the sort submenu shows"));
            Node subPadding = submenu.getScene().getRoot().lookup(".context-menu");
            Event.fireEvent(subPadding, press(subPadding, MouseButton.PRIMARY));
            assertTrue(showingMenus().isEmpty(), "a press on a submenu's padding closes the whole menu");
            return null;
        });
    }

    /** MENU-06, MENU-07, MENU-09 in the Debug Log's window: one menu, closed by a press, opened by key. */
    @Test
    void theDebugLogsMenuIsOneAtATimeClosedByAPressAndOpenedByTheMenuKey() throws Exception {
        fx(() -> {
            FxTestSupport.invoke(window, "run", new Class<?>[] {Command.class}, Command.DEBUG_LOG);
            DebugLogWindow log = FxTestSupport.field(window, "debugLog");
            Stage shown = log.stage();
            shown.setX(0);
            shown.setY(0);
            shown.getScene().getRoot().applyCss();
            shown.getScene().getRoot().layout();
            Node text = log.text();
            rightClick(text);
            rightClick(text);
            assertEquals(1, showingMenus().size(), "a second right-click replaces the first menu");
            assertFalse(showingMenus().getFirst().isAutoHide(), "the window closes it, not the grab");
            int[] pressed = {0};
            var count = (javafx.event.EventHandler<MouseEvent>) e -> pressed[0]++;
            text.addEventHandler(MouseEvent.MOUSE_PRESSED, count);
            Event.fireEvent(text, press(text, MouseButton.PRIMARY));
            text.removeEventHandler(MouseEvent.MOUSE_PRESSED, count);
            assertTrue(showingMenus().isEmpty(), "a press inside the log closes its menu");
            assertEquals(1, pressed[0], "and is not consumed");
            for (KeyEvent key : List.of(key(KeyCode.CONTEXT_MENU, false), key(KeyCode.F10, true))) {
                Event.fireEvent(text, key);
                assertEquals(1, showingMenus().size(), key.getCode().toString());
                closeMenus();
            }
            shown.hide();
            return null;
        });
    }

    /** MENU-09 in the Message Log: the keyboard's right-click opens the selected row's menu under it. */
    @Test
    void theMenuKeyOpensTheSelectedMessagesMenuUnderItsRow() throws Exception {
        fx(() -> {
            com.mirada.diagnostics.MessageLog messages = FxTestSupport.field(window, "messages");
            for (int i = 0; i < 3; i++)
                messages.add(
                        "message " + i, com.mirada.diagnostics.MessageLog.Severity.INFO, java.time.LocalTime.now());
            FxTestSupport.invoke(window, "run", new Class<?>[] {Command.class}, Command.MESSAGE_LOG);
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
            ListView<?> list = (ListView<?>) stage.getScene().lookup(".message-log-list");
            list.getSelectionModel().clearAndSelect(1);
            list.requestFocus();
            for (KeyEvent key : List.of(key(KeyCode.CONTEXT_MENU, false), key(KeyCode.F10, true))) {
                Event.fireEvent(list, key);
                List<ContextMenu> menus = showingMenus();
                assertEquals(1, menus.size(), key.getCode().toString());
                Bounds row = Popups.selectedRow(list);
                assertNotNull(row);
                assertEquals(row.getMaxY(), menus.getFirst().getAnchorY(), 1, "under the selected row");
                closeMenus();
            }
            MessageLogView view = FxTestSupport.field(window, "messageLog");
            view.hide();
            return null;
        });
    }

    /** KBD-04: with no folder, the image menu's Sort submenu stays, greyed, and says why. */
    @Test
    void theSortSubmenuSaysWhyItCannotRun() throws Exception {
        fx(() -> {
            ContextMenu menu = rightClick(viewport());
            Menu sort = menu.getItems().stream()
                    .filter(Menu.class::isInstance)
                    .map(Menu.class::cast)
                    .filter(m -> com.mirada.i18n.Messages.tr("viewer.sortMenu")
                            .equals(m.getGraphic().getAccessibleText()))
                    .findFirst()
                    .orElseThrow();
            assertTrue(sort.getStyleClass().contains("unavailable"));
            assertEquals(
                    com.mirada.i18n.Messages.tr("reason.noFolder"),
                    sort.getGraphic().getAccessibleHelp());
            assertTrue(
                    sort.getItems().stream().allMatch(item -> item.isDisable() || item instanceof SeparatorMenuItem));
            closeMenus();
            return null;
        });
    }

    @Test
    void theMenuKeyAndShiftF10OpenTheImagesMenu() throws Exception {
        fx(() -> {
            for (KeyEvent key : List.of(key(KeyCode.CONTEXT_MENU, false), key(KeyCode.F10, true))) {
                Event.fireEvent(stage.getScene().getRoot(), key);
                List<ContextMenu> menus = showingMenus();
                assertEquals(1, menus.size(), key.getCode().toString());
                Bounds image = viewport().localToScreen(viewport().getBoundsInLocal());
                assertEquals(image.getCenterX(), menus.getFirst().getAnchorX(), 1);
                // At the middle of the image; a menu too tall for the screen below it is moved up.
                double y = menus.getFirst().getAnchorY();
                assertTrue(y <= image.getCenterY() + 1 && y > image.getMinY(), "anchored at " + y);
                closeMenus();
            }
            return null;
        });
    }

    @Test
    void theMenuKeyOpensTheSelectedBookmarksMenuUnderItsRow() throws Exception {
        Path picture = Files.createFile(config.resolve("photo.jpg"));
        Bookmarks bookmarks = new Bookmarks(config.resolve("bookmarks-menu-key.properties"));
        bookmarks.load();
        bookmarks.toggle(picture, false);
        fx(() -> {
            BookmarksWindow marks = new BookmarksWindow(
                    bookmarks, (p, f) -> {}, p -> {}, c -> {}, c -> null, ViewerWindow.stylesheet());
            marks.show(stage);
            Window shown = Window.getWindows().stream()
                    .filter(w -> w.getScene() != null && w.getScene().lookup(".bookmarks-window") != null)
                    .findFirst()
                    .orElseThrow();
            shown.setX(0);
            shown.setY(0);
            Scene scene = shown.getScene();
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            ListView<?> list = (ListView<?>) scene.lookup(".bookmarks-list");
            list.getSelectionModel().select(list.getItems().size() - 1);
            Event.fireEvent(
                    scene.getFocusOwner() == null ? scene.getRoot() : scene.getFocusOwner(), key(KeyCode.F10, true));
            List<ContextMenu> menus = showingMenus();
            assertEquals(1, menus.size());
            Bounds row = Popups.selectedRow(list);
            assertNotNull(row);
            assertEquals(row.getMaxY(), menus.getFirst().getAnchorY(), 1, "under the selected row");
            List<String> blank = new ArrayList<>();
            unglyphed("bookmark's menu", menus.getFirst().getItems(), blank);
            assertTrue(blank.isEmpty(), blank.toString());
            assertInter(menus.getFirst(), "bookmark's menu");
            closeMenus();
            shown.hide();
            return null;
        });
    }

    @Test
    void everyIconButtonIsNamedAndWearsItsCommandsGlyph() throws Exception {
        fx(() -> {
            List<Control> buttons = new ArrayList<>();
            OnScreenControls controls = new OnScreenControls(new StackPane(), c -> {});
            buttons.addAll(controls.buttons());
            for (Node node : stage.getScene().getRoot().lookupAll(".header-button")) buttons.add((Control) node);
            assertTrue(buttons.size() >= 7, "found " + buttons.size());
            for (Control button : buttons) {
                String name = button.getAccessibleText();
                assertNotNull(name, button.toString());
                assertNotNull(button.getTooltip(), name);
                // TBAR-01: what a screen reader says is what the tooltip shows, chord and all.
                assertEquals(name, button.getTooltip().getText());
                // TBAR-03: built from the title and the chord, never typed.
                Command command = byTooltip(name);
                if (command == null) continue;
                // ICON-20: the glyph the menus give the command.
                if (button instanceof ButtonBase labeled && !(button instanceof MenuButton)) {
                    SVGPath glyph = (SVGPath) labeled.getGraphic().lookup(".icon");
                    assertEquals(Icons.forCommand(command), glyph.getContent(), name);
                }
            }
            return null;
        });
    }

    private static Command byTooltip(String tooltip) {
        for (Command command : Command.values()) if (Icons.tooltip(command).equals(tooltip)) return command;
        return null;
    }

    private static void unglyphed(String where, List<MenuItem> items, List<String> blank) {
        for (MenuItem item : items) {
            if (item instanceof SeparatorMenuItem || item instanceof RadioMenuItem) continue;
            if (item instanceof CustomMenuItem row) {
                // A row Mirada draws: its glyph in the icon column, where its command has one.
                Command command = (Command) item.getUserData();
                Node icon = row.getContent().lookup(".menu-item-icon");
                boolean drawn = icon instanceof javafx.scene.Parent parent
                        && !parent.getChildrenUnmodifiable().isEmpty();
                if (!drawn && Icons.forCommand(command) != null) blank.add(where + ": " + command);
                continue;
            }
            if (item.getGraphic() == null && !(item instanceof CheckMenuItem)) blank.add(where + ": " + item.getText());
            if (item instanceof Menu menu) unglyphed(where + " > " + menu.getText(), menu.getItems(), blank);
        }
    }

    private static void assertInter(ContextMenu menu, String where) {
        assertInter(menu, where, 1);
    }

    private static void assertInter(ContextMenu menu, String where, double zoom) {
        Node content = menu.getSkin().getNode();
        content.applyCss();
        int rows = 0;
        for (Node node : content.lookupAll(".label")) {
            if (!(node instanceof Label label)
                    || label.getText() == null
                    || label.getText().isEmpty()) continue;
            Font font = label.getFont();
            assertEquals(Fonts.FAMILY, font.getFamily(), where + ": " + label.getText());
            double size = label.getStyleClass().contains("accelerator-text")
                            || label.getStyleClass().contains("menu-item-chord")
                    ? 11
                    : 14;
            assertEquals(size * zoom, font.getSize(), 0.01, where + ": " + label.getText());
            rows++;
        }
        assertTrue(rows > 3, where + " has rows");
    }

    /** The menu bar: in the window's title bar, or on a Mac the system's. */
    private static MenuBar menuBar() {
        if (Os.isMac()) return FxTestSupport.field(window, "macMenus");
        TitleBar titleBar = FxTestSupport.field(window, "titleBar");
        MenuBar bar = titleBar.menuBar();
        assertNotNull(bar, "the in-window menu bar");
        return bar;
    }

    private static Node viewport() {
        return stage.getScene().getRoot().lookup(".viewport");
    }

    private static ContextMenu rightClick(Node target) {
        Bounds b = target.localToScreen(target.getBoundsInLocal());
        Event.fireEvent(target, press(target, MouseButton.SECONDARY));
        Event.fireEvent(
                target,
                new ContextMenuEvent(
                        ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                        b.getWidth() / 2,
                        b.getHeight() / 2,
                        b.getCenterX(),
                        b.getCenterY(),
                        false,
                        null));
        return showingMenu();
    }

    private static MouseEvent press(Node target, MouseButton button) {
        Bounds b = target.localToScreen(target.getBoundsInLocal());
        return new MouseEvent(
                MouseEvent.MOUSE_PRESSED,
                b.getWidth() / 3,
                b.getHeight() / 3,
                b.getMinX() + b.getWidth() / 3,
                b.getMinY() + b.getHeight() / 3,
                button,
                1,
                false,
                false,
                false,
                false,
                button == MouseButton.PRIMARY,
                false,
                button == MouseButton.SECONDARY,
                true,
                button == MouseButton.SECONDARY,
                true,
                null);
    }

    private static KeyEvent key(KeyCode code, boolean shift) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, false, false, false);
    }

    private static List<ContextMenu> showingMenus() {
        return Window.getWindows().stream()
                .filter(w -> w instanceof ContextMenu m && m.isShowing())
                .map(w -> (ContextMenu) w)
                .toList();
    }

    private static ContextMenu showingMenu() {
        List<ContextMenu> menus = showingMenus();
        assertEquals(
                1,
                menus.size(),
                () -> "menus showing: "
                        + menus.stream()
                                .map(m -> m.getOwnerNode() + " " + m.getItems().size() + " items, first "
                                        + (m.getItems().isEmpty()
                                                ? "-"
                                                : m.getItems().getFirst().getText()))
                                .toList());
        return menus.getFirst();
    }

    private static void closeMenus() {
        showingMenus().forEach(ContextMenu::hide);
        assertFalse(showingMenus().size() > 0);
    }

    private static <T> T fx(Callable<T> task) throws Exception {
        CompletableFuture<T> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                done.complete(task.call());
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        try {
            return done.get(20, TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException e) {
            if (e.getCause() instanceof Exception cause) throw cause;
            if (e.getCause() instanceof Error error) throw error;
            throw e;
        }
    }
}
