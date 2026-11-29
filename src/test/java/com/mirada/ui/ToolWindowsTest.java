package com.mirada.ui;

import java.nio.file.Path;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import javafx.beans.property.SimpleBooleanProperty;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Labeled;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.mirada.AppInfo;
import com.mirada.PautaConformance;
import com.mirada.diagnostics.MessageLog;
import com.mirada.os.Os;
import com.mirada.report.Redactor;
import com.mirada.settings.Settings;
import com.mirada.update.ReleaseInfo;
import com.mirada.update.UpdateCoordinator;
import com.mirada.update.UpdateService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static com.mirada.ui.FxTestSupport.call;
import static com.mirada.ui.FxTestSupport.fx;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The smaller windows and the chrome around the image: every link, button and menu item does what
 * it says (opens its link, runs its command, copies what it names), and Escape closes each window.
 */
@Tag("fx")
class ToolWindowsTest {

    @TempDir
    Path dir;

    private final List<String> links = new ArrayList<>();
    private final List<Command> ran = new ArrayList<>();
    private Settings settings = new Settings(Path.of("unset"));
    private Stage owner = null;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.start();
        settings = new Settings(dir.resolve("settings.properties"));
        owner = call(Stage::new);
        fx(() -> {
            owner.setX(0);
            owner.setY(0);
            owner.setWidth(800);
            owner.setHeight(600);
        });
    }

    @AfterEach
    void close() throws Exception {
        FxToolkit.cleanupStages();
        fx(() -> Keybindings.use(Settings.DEFAULT_KEYMAP, java.util.Map.of(), Settings.defaultPaletteKeys(Os.isMac())));
    }

    /** The button or link under {@code root} whose text is {@code text}. */
    private static ButtonBase named(Parent root, String text) throws Exception {
        return call(() -> {
            for (Node node : all(root)) {
                if (node instanceof ButtonBase button && text.equals(button.getText())) return button;
            }
            throw new AssertionError("no button " + text);
        });
    }

    private static List<Node> all(Parent root) {
        List<Node> nodes = new ArrayList<>();
        nodes.add(root);
        for (Node child : root.getChildrenUnmodifiable()) {
            if (child instanceof Parent parent) nodes.addAll(all(parent));
            else nodes.add(child);
        }
        return nodes;
    }

    private static void press(Stage stage, KeyCode code) throws Exception {
        fx(() -> {
            Scene scene = Objects.requireNonNull(stage.getScene());
            Node target = scene.getFocusOwner() != null ? scene.getFocusOwner() : scene.getRoot();
            Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
        });
    }

    private UpdateCoordinator updates(UpdateService.Outcome outcome) {
        return new UpdateCoordinator(
                settings,
                version -> outcome,
                (delay, task) -> {},
                Runnable::run,
                Runnable::run,
                (text, severity) -> {},
                () -> 0L);
    }

    /** KBD-01, ABOUT-02, ABOUT-09, PWIN-04: every link and button in About runs a command. */
    @Test
    void aboutsLinksAndButtonsRunTheirCommands() throws Exception {
        UpdateCoordinator updates =
                updates(new UpdateService.Outcome(new ReleaseInfo("99.0.0", "https://example.org/release"), null));
        AboutWindow about = call(() -> new AboutWindow(settings.file(), ran::add, updates, ViewerWindow.stylesheet()));
        fx(() -> about.show(owner));
        Parent root = call(() -> about.stage().getScene().getRoot());
        PautaConformance.Conformance conformance = PautaConformance.conformance();
        fx(() -> named(root, AppInfo.HOMEPAGE).fire());
        fx(() -> named(root, "Source code and releases").fire());
        fx(() -> named(root, "Release notes").fire());
        fx(() -> named(root, AboutWindow.pautaLink(conformance, AppInfo.PAUTA_EDITION))
                .fire());
        fx(() -> named(root, "Pauta conformance: " + conformance.english()).fire());
        assertEquals(
                List.of(Command.HOME_PAGE, Command.RELEASES, Command.RELEASE_NOTES, Command.PAUTA_RULES, Command.PAUTA),
                ran);
        assertTrue(
                call(() -> all(root).stream()
                        .anyMatch(n -> n instanceof Labeled l
                                && Objects.equals(
                                        l.getText(), AppInfo.environment(AppInfo.runtime(), settings.file())))),
                "the environment block names the conformance");
        ran.clear();

        ButtonBase copy = named(root, "Copy details");
        fx(copy::fire);
        assertEquals(List.of(Command.COPY_DETAILS), ran, "the button runs the command");
        assertFalse(call(copy::getText).equals("Copy details"), "it says it copied");

        // A newer release, once checked, is named in amber with a link to it (ABOUT-10).
        fx(() -> updates.checkNow(true));
        Labeled line = call(() -> all(root).stream()
                .filter(n -> n instanceof Labeled l
                        && l.getText() != null
                        && l.getText().contains("99.0.0"))
                .map(n -> (Labeled) n)
                .findFirst()
                .orElseThrow());
        assertTrue(call(() -> line.getStyleClass().contains("update-available")));
        fx(() -> named(root, "Open its page").fire());
        assertEquals(Command.OPEN_RELEASE, ran.getLast());

        press(about.stage(), KeyCode.ESCAPE);
        assertFalse(call(() -> about.stage().isShowing()));
        fx(() -> about.show(owner));
        assertEquals("Copy details", call(copy::getText), "reset once closed");
        fx(() -> named(root, "Close").fire());
        assertFalse(call(() -> about.stage().isShowing()));
    }

    /** PWIN-02 to PWIN-06: the window lists every exception and its links run their commands. */
    @Test
    void thePautaWindowListsEveryExceptionAndItsLinksRunTheirCommands() throws Exception {
        List<PautaConformance.Entry> exceptions = PautaConformance.exceptions();
        PautaWindow window = call(() -> new PautaWindow(exceptions, ran::add, links::add, ViewerWindow.stylesheet()));
        fx(() -> window.show(owner));
        Parent root = call(() -> window.stage().getScene().getRoot());
        PautaConformance.Entry first = PautaConformance.sorted(exceptions).getFirst();
        fx(() -> named(root, first.rule()).fire());
        assertEquals(List.of(first.url()), links, "a rule's ID opens its address in this edition");
        long rows = call(() -> window.list().getChildren().stream()
                .filter(n -> n.getStyleClass().contains("pauta-row"))
                .count());
        assertEquals(exceptions.size(), rows);

        fx(() -> named(root, "Pauta " + AppInfo.PAUTA_EDITION + " rules").fire());
        fx(() -> named(root, "Conformance in the docs").fire());
        ButtonBase copy = window.copyButton();
        fx(copy::fire);
        assertEquals(List.of(Command.PAUTA_RULES, Command.PAUTA_DOCS, Command.COPY_PAUTA), ran);
        assertEquals("Copied", call(copy::getText));
        press(window.stage(), KeyCode.ESCAPE);
        assertFalse(call(() -> window.stage().isShowing()));
        assertEquals("Copy as text", call(copy::getText), "reset once closed");
    }

    /**
     * DIAG-07: the Doctor lists a row a check once they land, a failed row's link opens its page,
     * Copy as text runs its command, and Escape closes the window.
     */
    @Test
    void theDoctorListsItsChecksAndAFailedRowsLinkOpens() throws Exception {
        List<com.mirada.diagnostics.Doctor.Check> checks = List.of(
                new com.mirada.diagnostics.Doctor.Check(
                        "libheif",
                        com.mirada.diagnostics.Doctor.Status.FAILED,
                        "Not loaded.",
                        "Reinstall.",
                        AppInfo.RELEASES_URL),
                new com.mirada.diagnostics.Doctor.Check(
                        "Runtime", com.mirada.diagnostics.Doctor.Status.OK, "Java 25", null, null));
        DoctorWindow window =
                call(() -> new DoctorWindow(() -> checks, ran::add, links::add, ViewerWindow.stylesheet()));
        fx(() -> window.show(owner));
        FxTestSupport.waitUntil("the rows", () -> !window.rows().getChildren().isEmpty());
        assertEquals(6, call(() -> window.rows().getChildren().size()), "three cells a row");
        Parent root = call(() -> window.stage().getScene().getRoot());
        fx(() -> named(root, DoctorWindow.linkText(AppInfo.RELEASES_URL)).fire());
        assertEquals(List.of(AppInfo.RELEASES_URL), links);
        ButtonBase copy = window.copyButton();
        fx(copy::fire);
        assertEquals(List.of(Command.COPY_DOCTOR), ran);
        assertEquals("Copied", call(copy::getText));
        press(window.stage(), KeyCode.ESCAPE);
        assertFalse(call(() -> window.stage().isShowing()));
        assertEquals("Copy as text", call(copy::getText), "reset once closed");
    }

    /** DIAG-07, from the viewer: Help › Doctor checks this machine, and Copy puts the report on the clipboard. */
    @Test
    void theViewersDoctorChecksThisMachineAndCopiesItsReport() throws Exception {
        try (WindowFixture fixture = WindowFixture.open(dir.resolve("config"), null)) {
            fixture.run(Command.DOCTOR);
            DoctorWindow window = fixture.field("doctorWindow");
            FxTestSupport.waitUntil(
                    "the rows", () -> !window.rows().getChildren().isEmpty());
            assertTrue(call(() -> window.stage().isShowing()));
            assertTrue(call(() -> window.rows().getChildren().size()) >= 3 * 7, "runtime, four codecs, config, trash");
            fixture.run(Command.COPY_DOCTOR);
            fixture.waitToSay("Copied the Doctor");
            assertTrue(call(() -> Clipboard.getSystemClipboard().getString()).startsWith("Mirada Doctor\n"));
        }
    }

    /** PWIN-08: with no exceptions, one line says so where the list would be. */
    @Test
    void withNoExceptionsThePautaWindowSaysSoInOneLine() throws Exception {
        PautaWindow window = call(() -> new PautaWindow(List.of(), ran::add, links::add, ViewerWindow.stylesheet()));
        assertEquals(1, call(() -> window.list().getChildren().size()));
        assertEquals(
                "No exceptions: Mirada meets every MUST and SHOULD of Pauta " + AppInfo.PAUTA_EDITION + ".",
                call(() -> ((Labeled) window.list().getChildren().getFirst()).getText()));
    }

    @Test
    void reportAProblemCopiesTheReportAndOpensAPrefilledIssue() throws Exception {
        List<String> said = new ArrayList<>();
        ReportProblemWindow report = call(() -> new ReportProblemWindow(
                settings,
                Redactor.forThisMachine(),
                links::add,
                (text, severity) -> said.add(text),
                ViewerWindow.stylesheet()));
        fx(() -> report.show(owner));
        TextArea text = report.report();
        assertTrue(call(text::getText).contains(AppInfo.VERSION)
                || !call(text::getText).isEmpty());
        fx(() -> text.setText("It turned my photo upside down."));
        Parent root = call(() -> report.stage().getScene().getRoot());
        fx(() -> named(root, "Copy and Open Issue").fire());
        assertEquals(1, links.size());
        assertTrue(links.getFirst().startsWith("https://github.com/"), links.getFirst());
        assertTrue(call(() -> Clipboard.getSystemClipboard().getString()).contains("It turned my photo upside down."));
        assertTrue(said.getFirst().startsWith("Opened a new issue"));
        assertFalse(call(() -> report.stage().isShowing()));

        fx(() -> report.show(owner));
        fx(() -> named(root, "Cancel").fire());
        assertFalse(call(() -> report.stage().isShowing()));
        fx(() -> report.show(owner));
        press(report.stage(), KeyCode.ESCAPE);
        assertFalse(call(() -> report.stage().isShowing()));
    }

    @Test
    void theDebugLogsButtonsRunTheirCommands() throws Exception {
        DebugLogWindow log = call(() -> new DebugLogWindow(ran::add, ViewerWindow.stylesheet()));
        fx(() -> log.show(owner));
        Parent root = call(() -> log.stage().getScene().getRoot());
        for (String button : List.of("Refresh", "Copy", "Clear", "Export…", "Report a Problem…")) {
            fx(() -> named(root, button).fire());
        }
        assertEquals(
                List.of(
                        Command.DEBUG_LOG_REFRESH,
                        Command.COPY_DEBUG_LOG,
                        Command.CLEAR_DEBUG_LOG,
                        Command.EXPORT_DEBUG_LOG,
                        Command.REPORT_PROBLEM),
                ran);
        // F5 is log.refresh's chord in the keymap (KBD-01), no key of the window's own.
        press(log.stage(), KeyCode.F5);
        assertEquals(Command.DEBUG_LOG_REFRESH, ran.getLast());
        fx(() -> log.show(owner));
        press(log.stage(), KeyCode.ESCAPE);
        assertFalse(call(() -> log.stage().isShowing()));
    }

    @Test
    void theMessageLogFiltersAndItsButtonsRunTheirCommands() throws Exception {
        MessageLog messages = new MessageLog();
        messages.add("Copied a.png", MessageLog.Severity.INFO, LocalTime.NOON);
        messages.add("Couldn't open b.png: broken", MessageLog.Severity.ERROR, LocalTime.NOON.plusSeconds(1));
        StackPane root = new StackPane();
        fx(() -> {
            Stage stage = new Stage();
            stage.setScene(new Scene(root, 600, 400));
            stage.show();
            // The Emacs keymap: its cancel chord, C-g, and its copy chord, M-w (MLOG-03, MLOG-04).
            Keybindings.use("emacs", java.util.Map.of(), Settings.defaultPaletteKeys(Os.isMac()));
        });
        OverlayHost host = new OverlayHost(root);
        MessageLogView log = call(() -> new MessageLogView(host, messages, ran::add));
        fx(() -> log.show(0));
        assertEquals(2, call(() -> log.listed().size()));
        javafx.scene.control.TextField filter = FxTestSupport.field(log, "filter");
        fx(() -> {
            filter.setText("b.png");
            FxTestSupport.<FxThrottle>field(log, "filtering").flush(); // not the pause a typist leaves
        });
        assertEquals(1, call(() -> log.listed().size()));
        Parent card = FxTestSupport.field(log, "card");
        fx(() -> named(card, "Copy").fire());
        fx(() -> named(card, "Clear").fire());
        assertEquals(List.of(Command.COPY_MESSAGES, Command.CLEAR_MESSAGES), ran);
        // A message said while it is open joins the list.
        fx(() -> {
            filter.clear();
            FxTestSupport.<FxThrottle>field(log, "filtering").flush();
        });
        fx(() -> messages.add("Renamed to c.png", MessageLog.Severity.INFO, LocalTime.NOON.plusSeconds(2)));
        assertEquals(3, call(() -> log.listed().size()));
        // From the filter, Down and Return go into the list; there, the shortcut and C copies.
        javafx.scene.control.ListView<?> list = FxTestSupport.field(log, "list");
        fx(filter::requestFocus);
        FxTestSupport.waitUntil("the filter's focus", filter::isFocused);
        logKey(card, KeyCode.DOWN, false, false);
        FxTestSupport.waitUntil("the list's focus", list::isFocused);
        assertEquals(0, call(() -> list.getSelectionModel().getSelectedIndex()));
        logKey(card, KeyCode.C, true, false);
        assertEquals(Command.COPY_MESSAGES, ran.getLast());
        logKey(card, KeyCode.C, true, true); // with Shift, not a copy
        assertEquals(Command.COPY_MESSAGES, ran.getLast());
        int copies = ran.size();
        fx(() -> Event.fireEvent(
                card, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.W, false, false, true, false)));
        assertEquals(copies + 1, ran.size(), "M-w, Emacs's copy, copies too");
        // C-n and C-p, Emacs's list moves, walk the list (QOPEN-12).
        fx(() -> Event.fireEvent(
                card, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.N, false, true, false, false)));
        assertEquals(1, call(() -> list.getSelectionModel().getSelectedIndex()));
        fx(() -> Event.fireEvent(
                card, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.P, false, true, false, false)));
        assertEquals(0, call(() -> list.getSelectionModel().getSelectedIndex()));
        logKey(card, KeyCode.G, false, true); // Alt+G: not C-g
        assertTrue(call(log::isShowing));
        controlKey(card, KeyCode.G); // C-g closes, as Escape does: Control on a Mac too, never Cmd
        assertFalse(call(log::isShowing));
        fx(() -> log.show(0));
        assertEquals(List.of(), call(() -> MessageLogView.matching(log.listed(), "no such words")));
        logKey(card, KeyCode.ESCAPE, false, false);
        assertFalse(call(log::isShowing));
        fx(() -> log.show(0));
        Node backdrop = FxTestSupport.field(host, "backdrop");
        fx(() -> backdrop.fireEvent(new MouseEvent(
                MouseEvent.MOUSE_PRESSED,
                1,
                1,
                1,
                1,
                MouseButton.PRIMARY,
                1,
                false,
                false,
                false,
                false,
                true,
                false,
                false,
                false,
                false,
                true,
                null)));
        assertFalse(call(log::isShowing), "a press outside closes it");
    }

    @Test
    void theSidebarShowsTheMarksAndItsButtonsEditTheNotesAndOpenTheFolder() throws Exception {
        Path photo = WindowFixture.png(dir.resolve("photos"), "a.png", 30, 20, java.awt.Color.RED);
        InfoPanel panel = call(() -> new InfoPanel(ran::add));
        ImageDetails details = ImageDetails.read(photo, 0, 1, 30, 20);
        fx(() -> panel.show(details, new InfoPanel.Marks(true, "By the sea", true, "Summer")));
        List<String> shown = call(() -> {
            List<String> found = new ArrayList<>();
            collect(panel.node().getContent(), found);
            return found;
        });
        assertTrue(shown.contains("This image and its folder"), shown.toString());
        assertTrue(shown.contains("By the sea"));
        assertTrue(shown.contains("Summer"));
        List<ButtonBase> buttons = call(() -> {
            List<ButtonBase> found = new ArrayList<>();
            for (Node node : all((Parent) panel.node().getContent())) if (node instanceof ButtonBase b) found.add(b);
            return found;
        });
        for (ButtonBase button : buttons) fx(button::fire);
        assertEquals(Set.of(Command.NOTE, Command.FOLDER_NOTE, Command.SHOW_IN_FOLDER), Set.copyOf(ran));
        assertEquals(3, ran.size());
        fx(() -> panel.show(details, new InfoPanel.Marks(false, "", true, "")));
        fx(() -> panel.show(null, InfoPanel.Marks.NONE));
    }

    private static void logKey(Parent card, KeyCode code, boolean shortcut, boolean alt) throws Exception {
        fx(() -> {
            Node target = card.getScene() != null && card.getScene().getFocusOwner() != null
                    ? card.getScene().getFocusOwner()
                    : card;
            boolean mac = Os.isMac();
            Event.fireEvent(
                    target,
                    new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, shortcut && !mac, alt, shortcut && mac));
        });
    }

    /** {@code code} with Control held, on every platform: Emacs's keys are Control on a Mac too. */
    private static void controlKey(Parent card, KeyCode code) throws Exception {
        fx(() -> {
            Node target = card.getScene() != null && card.getScene().getFocusOwner() != null
                    ? card.getScene().getFocusOwner()
                    : card;
            Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, true, false, false));
        });
    }

    private static void collect(Node node, List<String> found) {
        if (node instanceof Labeled labeled && labeled.getText() != null) found.add(labeled.getText());
        if (node instanceof Parent parent) for (Node child : parent.getChildrenUnmodifiable()) collect(child, found);
    }

    @Test
    void theBadgesButtonsTakeTheBookmarkOffAndEditTheNote() throws Exception {
        StackPane canvas = new StackPane();
        MarksBadge badge = call(() -> new MarksBadge(canvas, ran::add));
        fx(() -> badge.show(true, "A note", false));
        for (Node node : call(() -> all(canvas))) {
            if (node instanceof ButtonBase button) fx(button::fire);
        }
        assertEquals(List.of(Command.BOOKMARK, Command.NOTE), ran);
        fx(() -> badge.show(false, "", true));
    }

    @Test
    void theHeadersButtonsAndMenuBarRunTheirCommands() throws Exception {
        SimpleBooleanProperty info = new SimpleBooleanProperty(false);
        TitleBar bar = call(() -> new TitleBar(owner, ran::add, info, false));
        List<String> said = new ArrayList<>();
        MenuBar menus = call(() -> AppMenus.inWindow(
                ran::add,
                command -> command == Command.COPY ? "The image is still loading." : null,
                command -> command == Command.INFO,
                Command::label,
                said::add));
        fx(() -> {
            owner.setScene(new Scene(new javafx.scene.layout.BorderPane(null, bar.node(), null, null, null)));
            owner.show();
            bar.finish(menus);
            bar.setTitle("a.png");
            bar.setFolder(dir);
            bar.setImageShowing(true);
        });
        assertSame(menus, call(bar::menuBar));
        ButtonBase rotate = FxTestSupport.field(bar, "rotate");
        fx(rotate::fire);
        fx(() -> {
            rotate.fireEvent(new MouseEvent(
                    MouseEvent.MOUSE_PRESSED,
                    1,
                    1,
                    1,
                    1,
                    MouseButton.PRIMARY,
                    1,
                    true,
                    false,
                    false,
                    false,
                    true,
                    false,
                    false,
                    false,
                    false,
                    true,
                    null));
            rotate.fire();
        });
        assertEquals(List.of(Command.ROTATE_CLOCKWISE, Command.ROTATE_COUNTERCLOCKWISE), ran);
        // The in-window bar: every row a CustomMenuItem of icon, title, spacer and chord, with no
        // accelerator (MENU-02), its chord the keymap's (MENU-15).
        ran.clear();
        for (Menu menu : menus.getMenus()) {
            fx(() -> menu.getOnShowing().handle(new Event(Menu.ON_SHOWING)));
            for (MenuItem item : menu.getItems()) {
                if (item instanceof javafx.scene.control.SeparatorMenuItem) continue;
                assertTrue(item instanceof javafx.scene.control.CustomMenuItem, item.toString());
                assertNull(item.getAccelerator());
                Command command = (Command) item.getUserData();
                javafx.scene.layout.HBox row =
                        (javafx.scene.layout.HBox) ((javafx.scene.control.CustomMenuItem) item).getContent();
                javafx.scene.control.Label chord =
                        (javafx.scene.control.Label) row.getChildren().get(3);
                KeyCombination key = command.chord();
                assertEquals(key == KeyCombination.NO_MATCH ? "" : key.getDisplayText(), chord.getText());
                if (command == Command.COPY) {
                    assertTrue(item.getStyleClass().contains("unavailable"), "greyed, and says why (KBD-04)");
                    assertEquals("The image is still loading.", row.getAccessibleHelp());
                }
                if (command == Command.INFO) {
                    javafx.scene.Node tick = row.lookup(".menu-item-tick");
                    assertTrue(
                            tick instanceof javafx.scene.control.Label l && AppMenus.TICK.equals(l.getText()),
                            "ticked in the icon column");
                    javafx.scene.control.Label title =
                            (javafx.scene.control.Label) row.getChildren().get(1);
                    assertEquals(Command.INFO.label(), title.getText(), "the title as any row's");
                }
                if (AppMenus.DESTRUCTIVE.contains(command))
                    assertTrue(item.getStyleClass().contains("danger"));
                fx(item::fire);
            }
        }
        assertTrue(ran.contains(Command.OPEN) && ran.contains(Command.QUIT), ran.toString());
        assertFalse(ran.contains(Command.COPY), "a row that cannot run does not");
        assertEquals(List.of("The image is still loading."), said);
        fx(() ->
                bar.fullScreen((javafx.scene.layout.BorderPane) owner.getScene().getRoot(), true));
        fx(() ->
                bar.fullScreen((javafx.scene.layout.BorderPane) owner.getScene().getRoot(), false));
        fx(() -> bar.setFolder(null));
    }

    @Test
    void theMacsMenuBarRunsCommandsAndGreysAndTicksThemWhileOpen() throws Exception {
        MenuBar bar = call(() -> AppMenus.system(
                ran::add,
                command -> command == Command.COPY ? "The image is still loading." : null,
                command -> command == Command.INFO,
                command -> command == Command.FULL_SCREEN ? "Leave Full Screen" : command.label()));
        List<String> headings = bar.getMenus().stream().map(Menu::getText).toList();
        assertEquals(AppMenus.HEADINGS.stream().map(AppMenus.Heading::title).toList(), headings);
        for (Menu menu : bar.getMenus()) {
            fx(() -> menu.getOnShowing().handle(new Event(Menu.ON_SHOWING)));
            for (MenuItem item : menu.getItems()) {
                if (item.getUserData() == Command.COPY) assertTrue(item.isDisable(), "greyed while it cannot run");
                if (item.getUserData() == Command.INFO) assertTrue(((CheckMenuItem) item).isSelected(), "ticked");
                if (item.getUserData() == Command.FULL_SCREEN)
                    assertTrue(item.getText().startsWith("Leave Full Screen"), item.getText());
            }
            fx(() -> menu.getOnHidden().handle(new Event(Menu.ON_HIDDEN)));
            for (MenuItem item : menu.getItems()) assertFalse(item.isDisable(), "enabled again once closed");
        }
        MenuItem first = bar.getMenus().getFirst().getItems().getFirst();
        fx(first::fire);
        assertEquals(List.of((Command) first.getUserData()), ran);
    }
}
