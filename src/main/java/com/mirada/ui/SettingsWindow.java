package com.mirada.ui;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.StringConverter;

import com.mirada.folder.Sorting;
import com.mirada.i18n.Messages;
import com.mirada.os.Os;
import com.mirada.settings.Settings;
import com.mirada.ui.SettingsPages.Page;
import com.mirada.ui.SettingsPages.Row;
import org.jspecify.annotations.Nullable;

import static com.mirada.i18n.Messages.tr;

/**
 * Settings (SET-02, SET-03, Pauta 4.0.1): a search field on top, a sidebar of pages with icons on
 * the left, the page on the right. The search hides every row and card that does not match and opens
 * the page with the best match; a page with none is greyed in the sidebar. What the pages hold and
 * how a search ranks is {@link SettingsPages}'s.
 *
 * <p>Termina's way otherwise: every control writes through at once, so there is no OK button, and
 * each row says what it does. A setting changed elsewhere (a command, the menu) shows here at once.
 * Built the first time it is opened, never before the first paint.
 */
final class SettingsWindow {

    static final double WIDTH = 780;
    static final double HEIGHT = 560;

    private final Stage stage = new Stage();
    private final Settings settings;
    private final TextField search = new TextField();
    private final ListView<Page> sidebar = new ListView<>();
    private final ScrollPane scroll = new ScrollPane();
    private final Map<Page, VBox> pages = new EnumMap<>(Page.class);
    /** Each row's node, by row; and each card, by page and heading. */
    private final Map<Row, Pane> rowNodes = new HashMap<>();
    /** The descriptions that name a command's chord, written again when the keys change (KBD-13). */
    private final Map<Row, Label> keyed = new HashMap<>();

    private final Map<Row, String> visibleText = new HashMap<>();
    private final List<VBox> cards = new ArrayList<>();
    private SettingsPages.Found found = SettingsPages.search("", Map.of());

    /** Takes the next key pressed while "Add a key…" waits for one; null otherwise. */
    private @Nullable EventHandler<KeyEvent> recording;
    /** What a recording given up does: Escape, the window closed, or another recording begun. */
    private @Nullable Runnable recordingCancelled;
    /** Whether the recording is the palette's, whose label then says to press a key. */
    private boolean recordingPalette;

    /** The list of every command and its keys (KBD-12), on the Keys page. */
    private final KeymapEditor keymapEditor;

    private final Label paletteKeys = new Label();
    private final Button addKey = new Button(tr("settings.addKey"));

    SettingsWindow(Settings settings, String stylesheet, Consumer<Command> run) {
        this.settings = settings;
        stage.setTitle(tr("settings.windowTitle"));
        WindowIcon.applyTo(stage);

        ChoiceBox<Settings.ThemeChoice> theme = new ChoiceBox<>();
        theme.getItems().addAll(Settings.ThemeChoice.values());
        theme.setConverter(converter(SettingsWindow::themeName, Settings.ThemeChoice.SYSTEM));
        theme.setValue(settings.theme());
        theme.valueProperty().addListener((o, was, now) -> {
            if (now != null && now != settings.theme()) settings.setTheme(now);
        });

        ChoiceBox<String> language = new ChoiceBox<>();
        language.getItems().addAll(SettingsCommands.languages());
        language.setConverter(converter(SettingsWindow::languageName, ""));
        language.setValue(Messages.available().containsKey(settings.language()) ? settings.language() : "");
        language.valueProperty().addListener((o, was, now) -> {
            if (now != null && !now.equals(settings.language())) settings.setLanguage(now);
        });

        CheckBox thumbnails = checkBox(
                settings.startWithThumbnails(), settings::startWithThumbnails, settings::setStartWithThumbnails);
        CheckBox info = checkBox(settings.startWithInfo(), settings::startWithInfo, settings::setStartWithInfo);
        CheckBox updates =
                checkBox(settings.checkForUpdates(), settings::checkForUpdates, settings::setCheckForUpdates);
        CheckBox statusBar = checkBox(settings.statusBar(), settings::statusBar, settings::setStatusBar);
        CheckBox titleBarMenus =
                checkBox(settings.titleBarMenus(), settings::titleBarMenus, settings::setTitleBarMenus);
        // On every OS (OS-01), and disabled with the reason where the system keeps the menus itself.
        String menusReason = TitleBar.titleBarMenusUnavailable();
        SettingSwitch titleBarMenusSwitch = SettingSwitch.boundTo(titleBarMenus);
        HBox titleBarMenusControl = new HBox(titleBarMenusSwitch);
        titleBarMenusControl.setAlignment(Pos.CENTER_RIGHT);
        if (menusReason != null) {
            titleBarMenus.setDisable(true);
            titleBarMenusSwitch.setAccessibleHelp(menusReason);
            Tooltip.install(titleBarMenusControl, Icons.tip(menusReason));
        }
        CheckBox keepZoom = checkBox(settings.keepZoom(), settings::keepZoom, settings::setKeepZoom);
        CheckBox atSide =
                checkBox(settings.thumbnailsAtSide(), settings::thumbnailsAtSide, settings::setThumbnailsAtSide);
        CheckBox captions =
                checkBox(settings.thumbnailCaptions(), settings::thumbnailCaptions, settings::setThumbnailCaptions);
        CheckBox names = checkBox(settings.thumbnailNames(), settings::thumbnailNames, settings::setThumbnailNames);

        Spinner<Integer> hide =
                new Spinner<>(Settings.MIN_HIDE_SECONDS, Settings.MAX_HIDE_SECONDS, settings.controlsHideSeconds());
        UiZoom.bind(hide.prefWidthProperty(), 110);
        hide.valueProperty().addListener((o, was, now) -> {
            if (now != null && now != settings.controlsHideSeconds()) settings.setControlsHideSeconds(now);
        });

        ChoiceBox<Sorting.By> sortBy = new ChoiceBox<>();
        sortBy.getItems().addAll(Sorting.By.values());
        sortBy.setConverter(converter(SettingsWindow::sortName, Sorting.By.NAME));
        sortBy.setValue(settings.sorting().by());
        sortBy.valueProperty().addListener((o, was, now) -> {
            if (now != null && now != settings.sorting().by())
                settings.setSorting(settings.sorting().by(now));
        });

        CheckBox reversed = new CheckBox();
        reversed.setSelected(settings.sorting().reversed());
        reversed.selectedProperty().addListener((o, was, now) -> {
            if (now != settings.sorting().reversed())
                settings.setSorting(settings.sorting().reverse());
        });

        Spinner<Integer> slideshow = new Spinner<>(
                Settings.MIN_SLIDESHOW_SECONDS, Settings.MAX_SLIDESHOW_SECONDS, settings.slideshowSeconds());
        UiZoom.bind(slideshow.prefWidthProperty(), 110);
        slideshow.valueProperty().addListener((o, was, now) -> {
            if (now != null && now != settings.slideshowSeconds()) settings.setSlideshowSeconds(now);
        });

        // The interface's zoom (WIN-12), in its steps; it applies to every window as it changes.
        Spinner<Integer> uiZoom = new Spinner<>();
        SpinnerValueFactory.IntegerSpinnerValueFactory zoomSteps = new SpinnerValueFactory.IntegerSpinnerValueFactory(
                Settings.MIN_UI_ZOOM, Settings.MAX_UI_ZOOM, settings.uiZoom(), UiZoom.STEP);
        zoomSteps.setConverter(new StringConverter<>() {
            @Override
            public String toString(@Nullable Integer value) {
                return value == null ? "" : SettingsCommands.percent(value);
            }

            @Override
            public Integer fromString(String text) {
                String digits = text.replaceAll("[^0-9]", "");
                return digits.isEmpty() ? settings.uiZoom() : Settings.clampUiZoom(Integer.parseInt(digits));
            }
        });
        uiZoom.setValueFactory(zoomSteps);
        UiZoom.bind(uiZoom.prefWidthProperty(), 110);
        uiZoom.valueProperty().addListener((o, was, now) -> {
            if (now != null && now != settings.uiZoom()) settings.setUiZoom(now);
        });

        // The bundled keymaps by name; one the file names that is not bundled shows as the default.
        ChoiceBox<String> keymap = new ChoiceBox<>();
        keymap.getItems().addAll(Keymap.PRESETS);
        keymap.setConverter(converter(Keymap::name, Keymap.DEFAULT));
        keymap.setValue(Keymap.resolve(settings.keymap()));
        keymap.valueProperty().addListener((o, was, now) -> {
            if (now != null && !now.equals(Keymap.resolve(settings.keymap()))) settings.setKeymap(now);
        });

        paletteKeys.setText(shownKeys(settings));
        paletteKeys.getStyleClass().add("shortcut-key");
        Button defaultKeys = new Button(tr("settings.defaultKeys"));
        defaultKeys.setOnAction(e -> run.accept(Command.RESET_PALETTE_KEYS));
        addKey.setOnAction(e -> recordKey());
        HBox keyButtons = UiZoom.hbox(6, addKey, defaultKeys);
        keyButtons.setAlignment(Pos.CENTER_RIGHT);
        VBox paletteControl = UiZoom.vbox(6, paletteKeys, keyButtons);
        paletteControl.setAlignment(Pos.CENTER_RIGHT);

        keymapEditor = new KeymapEditor(settings, this::record, () -> stage);

        Label folder = new Label(String.valueOf(settings.file().toAbsolutePath().getParent()));
        folder.getStyleClass().add("info-label");
        Button export = new Button(tr("settings.export"));
        export.setOnAction(e -> run.accept(Command.EXPORT_CONFIG));
        Button importButton = new Button(tr("settings.import"));
        importButton.setOnAction(e -> run.accept(Command.IMPORT_CONFIG));
        HBox backupButtons = UiZoom.hbox(6, export, importButton);
        backupButtons.setAlignment(Pos.CENTER_RIGHT);
        VBox backup = UiZoom.vbox(6, folder, backupButtons);
        backup.setAlignment(Pos.CENTER_RIGHT);

        Map<Command, Node> controls = Map.ofEntries(
                Map.entry(Command.THEME, theme),
                Map.entry(Command.LANGUAGE, language),
                Map.entry(Command.THUMBNAILS_AT_START, SettingSwitch.boundTo(thumbnails)),
                Map.entry(Command.PROPERTIES_AT_START, SettingSwitch.boundTo(info)),
                Map.entry(Command.CHECK_DAILY, SettingSwitch.boundTo(updates)),
                Map.entry(Command.STATUS_BAR, SettingSwitch.boundTo(statusBar)),
                Map.entry(Command.TITLE_BAR_MENUS, titleBarMenusControl),
                Map.entry(Command.HIDE_CONTROLS_AFTER, hide),
                Map.entry(Command.KEEP_ZOOM, SettingSwitch.boundTo(keepZoom)),
                Map.entry(Command.THUMBNAILS_AT_SIDE, SettingSwitch.boundTo(atSide)),
                Map.entry(Command.THUMBNAIL_CAPTIONS, SettingSwitch.boundTo(captions)),
                Map.entry(Command.THUMBNAIL_NAMES, SettingSwitch.boundTo(names)),
                Map.entry(Command.SORT_BY_NAME, sortBy),
                Map.entry(Command.REVERSE_ORDER, SettingSwitch.boundTo(reversed)),
                Map.entry(Command.SLIDESHOW_SPEED, slideshow),
                Map.entry(Command.UI_ZOOM, uiZoom),
                Map.entry(Command.KEYMAP, keymap),
                Map.entry(Command.PALETTE_KEYS, paletteControl),
                Map.entry(Command.EDIT_KEYS, keymapEditor.node()),
                Map.entry(Command.EXPORT_CONFIG, backup));

        // The same settings change from the palette, the keyboard and the menus; follow them.
        settings.addListener(() -> {
            if (!recordingPalette) paletteKeys.setText(shownKeys(settings));
            keymapEditor.refresh();
            theme.setValue(settings.theme());
            language.setValue(Messages.available().containsKey(settings.language()) ? settings.language() : "");
            thumbnails.setSelected(settings.startWithThumbnails());
            info.setSelected(settings.startWithInfo());
            updates.setSelected(settings.checkForUpdates());
            hide.getValueFactory().setValue(settings.controlsHideSeconds());
            slideshow.getValueFactory().setValue(settings.slideshowSeconds());
            uiZoom.getValueFactory().setValue(settings.uiZoom());
            sortBy.setValue(settings.sorting().by());
            reversed.setSelected(settings.sorting().reversed());
            keepZoom.setSelected(settings.keepZoom());
            atSide.setSelected(settings.thumbnailsAtSide());
            names.setSelected(settings.thumbnailNames());
            captions.setSelected(settings.thumbnailCaptions());
            statusBar.setSelected(settings.statusBar());
            titleBarMenus.setSelected(settings.titleBarMenus());
            keymap.setValue(Keymap.resolve(settings.keymap()));
        });

        Map<Page, Map<String, List<Row>>> layout = SettingsPages.cards();
        VBox content = new VBox();
        for (Page page : Page.values()) {
            Label title = new Label(page.title());
            title.getStyleClass().add("settings-page-title");
            VBox body = UiZoom.vbox(18, title);
            body.getStyleClass().add("settings-page");
            UiZoom.pad(body, 18, 22, 22, 22);
            for (Map.Entry<String, List<Row>> card :
                    layout.getOrDefault(page, Map.of()).entrySet()) {
                List<Node> rows = new ArrayList<>();
                for (Row row : card.getValue()) {
                    Node control = Objects.requireNonNull(controls.get(row.command()), row.title());
                    Pane node = row.command() == Command.EDIT_KEYS
                            ? wideRow(row.title(), row.description(), control)
                            : row(row.title(), row.description(), control);
                    rowNodes.put(row, node);
                    if (SettingsPages.TOGGLED_BY.containsKey(row.descriptionKey()))
                        keyed.put(row, (Label) ((VBox) node.getChildren().getFirst())
                                .getChildren()
                                .get(1));
                    visibleText.put(
                            row,
                            row.command() == Command.EDIT_KEYS
                                    ? visibleText(control) + KeymapEditor.searchText()
                                    : visibleText(control));
                    rows.add(node);
                }
                body.getChildren().add(group(card.getKey(), rows));
            }
            pages.put(page, body);
            content.getChildren().add(body);
        }
        scroll.setContent(content);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("settings-scroll");

        sidebar.getItems().setAll(Page.values());
        sidebar.setCellFactory(list -> new PageCell());
        sidebar.getStyleClass().add("settings-sidebar");
        sidebar.setAccessibleText(Icons.title(Command.SETTINGS));
        UiZoom.bind(sidebar.prefWidthProperty(), 190);
        sidebar.getSelectionModel().selectedItemProperty().addListener((o, was, page) -> {
            if (page != null) showPage(page);
        });

        search.setPromptText(tr("settings.search"));
        search.getStyleClass().add("settings-search");
        search.setAccessibleText(tr("settings.search"));
        search.textProperty().addListener((o, was, query) -> applySearch(query));
        HBox top = new HBox(search);
        HBox.setHgrow(search, Priority.ALWAYS);
        UiZoom.pad(top, 12, 14, 10, 14);
        top.getStyleClass().add("settings-top");

        BorderPane root = new BorderPane(scroll, top, null, null, sidebar);
        root.getStyleClass().add("settings");
        Scene scene = new Scene(root, UiZoom.px(WIDTH), UiZoom.px(HEIGHT));
        scene.getStylesheets().add(stylesheet);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (recording != null) return;
            if (e.getCode() == KeyCode.F && e.isShortcutDown()) {
                search.requestFocus();
                search.selectAll();
                e.consume();
            }
        });
        scene.setOnKeyPressed(e -> {
            if (e.getCode() != KeyCode.ESCAPE) return;
            // Escape empties the search first, then closes.
            if (!search.getText().isEmpty()) search.clear();
            else stage.hide();
        });
        stage.setScene(scene);
        stage.setOnHidden(e -> cancelRecording());
        sidebar.getSelectionModel().select(Page.GENERAL);
    }

    /** Shows the window beside {@code from} on the page it was last on, or brings it forward. */
    void show(Window from) {
        if (stage.isShowing()) {
            stage.toFront();
            return;
        }
        stage.setX(from.getX() + Math.max(0, (from.getWidth() - WIDTH) / 2));
        stage.setY(from.getY() + 60);
        stage.show();
        search.requestFocus();
    }

    /** Shows the window on {@code page}, the search emptied. */
    void show(Window from, Page page) {
        search.clear();
        sidebar.getSelectionModel().select(page);
        show(from);
    }

    /** The palette's Command Palette Keys…: the Keys page, waiting for the key to add or take off. */
    void recordPaletteKey(Window from) {
        show(from, Page.KEYS);
        recordKey();
    }

    /** The palette's Customize Keys…: the Keys page, the cursor in the list of commands' filter. */
    void editKeys(Window from) {
        show(from, Page.KEYS);
        keymapEditor.focusFilter();
    }

    private void showPage(Page shown) {
        for (Map.Entry<Page, VBox> page : pages.entrySet()) {
            boolean on = page.getKey() == shown;
            page.getValue().setVisible(on);
            page.getValue().setManaged(on);
        }
        scroll.setVvalue(0);
    }

    /** Hides every row and card the query does not match, and opens the page with the best match. */
    private void applySearch(String query) {
        found = SettingsPages.search(query, visibleText);
        rowNodes.forEach((row, node) -> {
            boolean on = found.rows().contains(row);
            node.setVisible(on);
            node.setManaged(on);
        });
        for (VBox card : cards) {
            VBox list = (VBox) card.getChildren().get(1);
            boolean first = true;
            for (Node row : list.getChildren()) {
                row.getStyleClass().remove("info-row-after");
                if (!row.isVisible()) continue;
                if (!first) row.getStyleClass().add("info-row-after");
                first = false;
            }
            card.setVisible(!first);
            card.setManaged(!first);
        }
        // Found by a command's name only, the list of keys shows those commands.
        Row keysRow = keymapEditorRow();
        keymapEditor.searched(
                query,
                !query.isBlank()
                        && found.rows().contains(keysRow)
                        && SettingsSearch.score(query, keysRow.entry(visibleText(keymapEditor.node()))) == 0);
        Page best = found.best();
        if (best != null) sidebar.getSelectionModel().select(best);
        sidebar.refresh();
    }

    private void recordKey() {
        if (recordingPalette) return;
        record(
                token -> {
                    settings.setPaletteKeys(PaletteChords.toggled(settings.paletteKeys(), token));
                    paletteKeys.setText(shownKeys(settings));
                },
                () -> paletteKeys.setText(shownKeys(settings)));
        recordingPalette = true;
        paletteKeys.setText(tr("settings.pressAKey"));
    }

    /**
     * Takes the next key pressed anywhere in the window for {@code take}, as a {@link KeyChord}
     * token; Escape, closing the window or another recording begun runs {@code cancel} instead.
     */
    private void record(Consumer<String> take, Runnable cancel) {
        cancelRecording();
        EventHandler<KeyEvent> filter = key -> {
            String token = KeyChord.of(key);
            if (token == null) return; // Ctrl or Shift on its own: wait for the key it goes with
            key.consume();
            stopRecording();
            if (token.equals("escape")) cancel.run();
            else take.accept(token);
        };
        recording = filter;
        recordingCancelled = cancel;
        stage.getScene().addEventFilter(KeyEvent.KEY_PRESSED, filter);
    }

    private void cancelRecording() {
        Runnable cancel = recordingCancelled;
        if (recording == null || cancel == null) return;
        stopRecording();
        cancel.run();
    }

    private void stopRecording() {
        EventHandler<KeyEvent> take = recording;
        if (take != null) stage.getScene().removeEventFilter(KeyEvent.KEY_PRESSED, take);
        recording = null;
        recordingCancelled = null;
        recordingPalette = false;
    }

    private static Row keymapEditorRow() {
        for (Row row : SettingsPages.ROWS) if (row.command() == Command.EDIT_KEYS) return row;
        throw new IllegalStateException("no row for " + Command.EDIT_KEYS.id());
    }

    /** The palette's keys as the platform writes keys. */
    private static String shownKeys(Settings settings) {
        return PaletteChords.display(PaletteChords.parse(settings.paletteKeys(), Os.isMac()));
    }

    /** A language by its own name, so anyone can find theirs; blank is the system's. */
    static String languageName(String code) {
        return code.isEmpty() ? tr("settings.followTheSystem") : Messages.languageName(code);
    }

    static String themeName(Settings.ThemeChoice choice) {
        return switch (choice) {
            case SYSTEM -> tr("settings.followTheSystem");
            case LIGHT -> tr("theme.light");
            case DARK -> tr("theme.dark");
            case HIGH_CONTRAST -> tr("theme.highContrast");
            case EDITORA_LIGHT -> tr("theme.editoraLight");
            case EDITORA_DARK -> tr("theme.editoraDark");
        };
    }

    static String sortName(Sorting.By by) {
        return switch (by) {
            case NAME -> tr("settings.sort.name");
            case DATE -> tr("settings.sort.dateModified");
            case SIZE -> tr("settings.sort.size");
        };
    }

    private static <T> StringConverter<T> converter(java.util.function.Function<T, String> name, T fallback) {
        return new StringConverter<>() {
            @Override
            public String toString(@Nullable T value) {
                return value == null ? "" : name.apply(value);
            }

            @Override
            public T fromString(String text) {
                return fallback;
            }
        };
    }

    /**
     * A setting's on/off value, which its row shows as a {@link SettingSwitch} bound to it (KBD-18);
     * the box itself is never in the scene.
     */
    private static CheckBox checkBox(boolean value, java.util.function.BooleanSupplier current, Consumer<Boolean> set) {
        CheckBox box = new CheckBox();
        box.setSelected(value);
        box.selectedProperty().addListener((o, was, now) -> {
            if (now != current.getAsBoolean()) set.accept(now);
        });
        return box;
    }

    /** The text a row's control shows (button and label text), so a search finds the row by it. */
    static String visibleText(Node control) {
        StringBuilder text = new StringBuilder();
        if (control instanceof Labeled labeled && labeled.getText() != null)
            text.append(labeled.getText()).append(' ');
        if (control instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) text.append(visibleText(child));
        }
        return text.toString();
    }

    private VBox group(String title, List<Node> rows) {
        Label heading = new Label(title);
        heading.getStyleClass().add("settings-group");
        VBox list = new VBox();
        list.getChildren().addAll(rows);
        list.getStyleClass().add("info-card");
        for (int i = 1; i < rows.size(); i++) rows.get(i).getStyleClass().add("info-row-after");
        VBox card = UiZoom.vbox(8, heading, list);
        cards.add(card);
        return card;
    }

    private static HBox row(String name, String description, Node control) {
        Label label = new Label(name);
        label.getStyleClass().add("info-value");
        Label detail = new Label(description);
        detail.getStyleClass().add("info-label");
        detail.setWrapText(true);
        // A wrapping label is laid out at its one-line height unless told otherwise, and its column
        // has to be allowed to shrink for the wrap to happen: without both, the text ends in "...".
        detail.setMinHeight(Region.USE_PREF_SIZE);
        VBox words = UiZoom.vbox(2, label, detail);
        words.setMinWidth(0);
        HBox.setHgrow(words, Priority.ALWAYS);
        // The control keeps its own width; the words give way.
        if (control instanceof Region region) region.setMinWidth(Region.USE_PREF_SIZE);
        // What a screen reader says for the control: the row's name (ACC-01).
        if (control instanceof Control named) label.setLabelFor(named);
        HBox row = UiZoom.hbox(12, words, control);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("info-row");
        return row;
    }

    /**
     * A row whose control is too wide to stand beside its words: the words, then the control under
     * them across the card.
     */
    private static VBox wideRow(String name, String description, Node control) {
        Label label = new Label(name);
        label.getStyleClass().add("info-value");
        Label detail = new Label(description);
        detail.getStyleClass().add("info-label");
        detail.setWrapText(true);
        detail.setMinHeight(Region.USE_PREF_SIZE);
        VBox words = UiZoom.vbox(2, label, detail);
        VBox row = UiZoom.vbox(10, words, control);
        row.getStyleClass().add("info-row");
        return row;
    }

    /** The descriptions that name a chord, from the keys now (KBD-13): the keymap or the user's keys changed. */
    void refreshKeys() {
        keyed.forEach((row, label) -> label.setText(row.description()));
        keymapEditor.refresh();
    }

    /** Its stage, closed with the viewer's. */
    Stage stage() {
        return stage;
    }

    // ---- for tests ----

    TextField search() {
        return search;
    }

    KeymapEditor keymapEditor() {
        return keymapEditor;
    }

    ListView<Page> sidebar() {
        return sidebar;
    }

    /** The page showing. */
    @Nullable
    Page page() {
        return sidebar.getSelectionModel().getSelectedItem();
    }

    /** Whether a search found nothing on {@code page}, which the sidebar greys. */
    boolean greyed(Page page) {
        return !search.getText().isBlank() && !found.pages().contains(page);
    }

    /** A sidebar row: the page's icon and name, greyed when a search finds nothing on it. */
    private final class PageCell extends ListCell<Page> {
        @Override
        protected void updateItem(@Nullable Page page, boolean empty) {
            super.updateItem(page, empty);
            getStyleClass().remove("no-match");
            if (empty || page == null) {
                setText(null);
                setGraphic(null);
                return;
            }
            setText(page.title());
            setGraphic(Icons.of(page.icon()));
            if (greyed(page)) getStyleClass().add("no-match");
        }
    }
}
