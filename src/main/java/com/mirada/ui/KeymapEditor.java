package com.mirada.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import com.mirada.os.Os;
import com.mirada.settings.Settings;
import org.jspecify.annotations.Nullable;

import static com.mirada.i18n.Messages.tr;

/**
 * Settings' list of every command and its keys (KBD-12, Pauta 6.2.0), on the Keys page: a filter
 * over the commands by name or key, a row for each with its group and the keys in force, and under
 * the list what changes the chosen row's keys: Add a key… (then the key), No keys, Default. The
 * rules are {@link KeymapEdits}'; the keys are written to the settings, which every window follows.
 *
 * <p>A key another command has is named at once, under the list and in that command's row, and
 * moves only once the user says so ({@link Confirm#reassignKey}). The list is one Tab stop: the
 * arrows walk it, Enter or Space records a key for the row, Delete takes its keys away; Escape
 * cancels a recording. The keys shown are those with the thumbnails along the bottom, the ones the
 * settings file holds.
 */
final class KeymapEditor {

    /** Starts waiting for a key in the Settings window: the key's token, or the cancel if none comes. */
    interface Recorder {
        void record(Consumer<String> take, Runnable cancel);
    }

    private final Settings settings;
    private final Recorder recorder;
    private final java.util.function.Supplier<@Nullable Window> owner;

    private final TextField filter = new TextField();
    private final ListView<Command> list = new ListView<>();
    private final Button add = new Button(tr("settings.addKey"));
    private final Button remove = new Button(tr("settings.keys.remove"));
    private final Button reset = new Button(tr("settings.defaultKeys"));
    private final Label message = new Label();
    private final VBox node;

    private Map<String, String> layer = Map.of();
    private Keybindings keys = Keybindings.layered(new Keymap("", "", Map.of(), Map.of(), Map.of()), false, Map.of());
    private Keymap base = new Keymap("", "", Map.of(), Map.of(), Map.of());

    /** The row waiting for a key, or null. */
    private @Nullable Command recordingFor;
    /** The other command of the last conflict, and what its row says of it; null for none. */
    private @Nullable Command marked;

    private String markText = "";
    /** The query the Settings search last carried into the filter. */
    private String pushed = "";

    KeymapEditor(Settings settings, Recorder recorder, java.util.function.Supplier<@Nullable Window> owner) {
        this.settings = settings;
        this.recorder = recorder;
        this.owner = owner;

        filter.setPromptText(tr("settings.keys.filter"));
        filter.setAccessibleText(tr("settings.keys.filter"));
        filter.getStyleClass().add("keymap-filter");
        TextInputKeys.install(filter);
        filter.textProperty().addListener((o, was, now) -> showRows());

        list.getStyleClass().add("keymap-list");
        list.setAccessibleText(tr("settings.commandKeys.title"));
        list.setCellFactory(view -> new Row());
        UiZoom.bind(list.prefHeightProperty(), 300);
        list.addEventHandler(KeyEvent.KEY_PRESSED, this::onListKey);
        list.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> updateButtons());
        list.focusedProperty().addListener((o, was, now) -> {
            if (now && list.getSelectionModel().isEmpty() && !list.getItems().isEmpty())
                list.getSelectionModel().select(0);
        });

        add.setOnAction(e -> {
            Command command = selected();
            if (command != null) record(command);
        });
        remove.setOnAction(e -> {
            Command command = selected();
            if (command != null) removeKeys(command);
        });
        reset.setOnAction(e -> {
            Command command = selected();
            if (command != null) resetKeys(command);
        });
        HBox buttons = UiZoom.hbox(6, add, remove, reset);
        buttons.setAlignment(Pos.CENTER_LEFT);

        message.getStyleClass().add("keymap-message");
        message.setWrapText(true);
        message.setMinHeight(Region.USE_PREF_SIZE);
        message.setManaged(false);
        message.setVisible(false);

        node = UiZoom.vbox(8, filter, list, buttons, message);
        node.setMaxWidth(Double.MAX_VALUE);
        refresh();
    }

    /** What Settings shows. */
    VBox node() {
        return node;
    }

    /** Reads the keys again: the keymap or the user's keys changed, here or anywhere else. */
    void refresh() {
        base = Keymap.load(settings.keymap(), Os.isMac());
        layer = Keybindings.userLayer(settings.keys(), settings.paletteKeys());
        keys = Keybindings.layered(base, false, layer);
        showRows();
    }

    /** Puts the cursor in the filter, its text selected. */
    void focusFilter() {
        filter.requestFocus();
        filter.selectAll();
    }

    /**
     * The Settings search, carried into the filter when Settings found this list only by a command's
     * name ({@code byNames}), and taken back out once it stops; a filter the user typed is kept.
     */
    void searched(String query, boolean byNames) {
        String next = byNames ? query.strip() : "";
        String shown = filter.getText();
        if (shown.isEmpty() || shown.equals(pushed)) filter.setText(next);
        pushed = next;
    }

    /** Every command's title, so the Settings search finds this list by one. */
    static String searchText() {
        return KeymapEdits.commands().stream().map(Command::label).collect(Collectors.joining(" "));
    }

    private void showRows() {
        Command chosen = selected();
        String query = filter.getText();
        List<Command> kept = new ArrayList<>();
        for (Command command : KeymapEdits.commands()) {
            if (KeymapEdits.matches(
                    query,
                    command.label(),
                    command.group(),
                    command.id(),
                    shown(command) + " " + String.join(" ", keys.tokens(command)))) kept.add(command);
        }
        // The command a conflict named stays in sight whatever the filter, under the rows it keeps.
        Command other = marked;
        if (other != null && !kept.contains(other)) kept.add(other);
        list.getItems().setAll(kept);
        if (chosen != null && kept.contains(chosen)) list.getSelectionModel().select(chosen);
        list.refresh();
        updateButtons();
    }

    private @Nullable Command selected() {
        return list.getSelectionModel().getSelectedItem();
    }

    private void updateButtons() {
        Command command = selected();
        if (command == null) {
            add.setDisable(true);
            remove.setDisable(true);
            reset.setDisable(true);
            return;
        }
        add.setDisable(false);
        remove.setDisable(command == Command.PALETTE || keys.tokens(command).isEmpty());
        reset.setDisable(!KeymapEdits.changed(layer, command, paletteDefaults()));
        String help = tr("settings.keys.for", command.label());
        add.setAccessibleHelp(help);
        remove.setAccessibleHelp(help);
        reset.setAccessibleHelp(help);
    }

    /** Enter or Space records a key for the row the arrows are on; Delete or Backspace takes its keys. */
    private void onListKey(KeyEvent e) {
        Command command = selected();
        if (command == null || e.isControlDown() || e.isAltDown() || e.isMetaDown()) return;
        if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE) {
            record(command);
            e.consume();
        } else if (e.getCode() == KeyCode.DELETE || e.getCode() == KeyCode.BACK_SPACE) {
            if (!remove.isDisabled()) removeKeys(command);
            e.consume();
        }
    }

    /** Waits for the key to give {@code command}; Escape cancels. */
    void record(Command command) {
        list.getSelectionModel().select(command);
        recordingFor = command;
        clearMark();
        say(tr("settings.keys.pressFor", command.label()), false);
        list.refresh();
        recorder.record(token -> taken(command, token), () -> {
            recordingFor = null;
            say("", false);
            list.refresh();
            list.requestFocus();
        });
    }

    /** {@code token} was pressed for {@code command}. */
    private void taken(Command command, String token) {
        recordingFor = null;
        String key = KeyChord.display(token);
        if (keys.tokens(command).contains(Keybindings.canonical(token))) {
            say(tr("settings.keys.already", key, command.label()), false);
            list.refresh();
            list.requestFocus();
            return;
        }
        Map<String, String> next = KeymapEdits.withKey(layer, keys, command, token);
        Command other = KeymapEdits.conflict(keys, command, token);
        if (other == null) {
            write(next);
            say(tr("settings.keys.added", key, command.label()), false);
        } else if (KeymapEdits.paletteKeyless(next)) {
            mark(other, tr("settings.keys.wantedBy", key, command.label()));
            say(tr("settings.keys.paletteNeedsKey", key), true);
        } else {
            // Named before anything changes, under the list and in the other command's row.
            mark(other, tr("settings.keys.wantedBy", key, command.label()));
            say(tr("settings.keys.conflict", key, other.label()), true);
            showRows();
            if (Confirm.ask(Confirm.reassignKey(key, other.label(), command.label()), owner.get())) {
                write(next);
                mark(other, tr("settings.keys.movedFrom", key, command.label()));
                say(tr("settings.keys.moved", key, command.label(), other.label()), false);
            } else {
                say(tr("settings.keys.kept", key, other.label()), true);
            }
        }
        showRows();
        list.getSelectionModel().select(command);
        list.requestFocus();
    }

    private void removeKeys(Command command) {
        clearMark();
        if (KeymapEdits.changed(layer, command, paletteDefaults())
                && !Confirm.ask(Confirm.removeKeys(command.label(), shown(command)), owner.get())) return;
        write(KeymapEdits.withoutKeys(layer, command));
        say(tr("settings.keys.removed", command.label()), false);
    }

    private void resetKeys(Command command) {
        clearMark();
        Map<String, String> next = KeymapEdits.reset(layer, command, paletteDefaults());
        List<KeymapEdits.Conflict> taken = KeymapEdits.taken(base, next, command, paletteDefaults());
        List<String> lines = new ArrayList<>();
        for (KeymapEdits.Conflict conflict : taken)
            lines.add(tr(
                    "confirm.resetKeys.taken",
                    KeyChord.display(conflict.token()),
                    conflict.command().label()));
        String now = keys.tokens(command).isEmpty() ? tr("settings.keys.none") : shown(command);
        if (!Confirm.ask(Confirm.resetKeys(command.label(), now, lines), owner.get())) return;
        Keybindings after = Keybindings.layered(base, false, next);
        write(KeymapEdits.taking(next, after, taken));
        say(tr("settings.keys.reset", command.label()), false);
    }

    /** Writes the layer to the settings: the palette's keys, and everyone else's {@code keys.*}. */
    private void write(Map<String, String> next) {
        Map<String, String> kept = KeymapEdits.pruned(base, next);
        settings.setKeys(KeymapEdits.userKeys(kept));
        String palette = kept.get(Command.PALETTE.id());
        if (palette != null) settings.setPaletteKeys(palette);
        refresh();
    }

    private void mark(Command other, String text) {
        marked = other;
        markText = text;
    }

    private void clearMark() {
        marked = null;
        markText = "";
    }

    /** The line under the list: what was done, or in amber, a key that is taken. */
    private void say(String text, boolean warning) {
        message.setText(text);
        message.getStyleClass().remove("keymap-warning");
        if (warning) message.getStyleClass().add("keymap-warning");
        message.setVisible(!text.isEmpty());
        message.setManaged(!text.isEmpty());
    }

    /** {@code command}'s keys as the platform writes them, or that it has none. */
    private String shown(Command command) {
        List<KeyCombination> chords = keys.chords(command);
        if (chords.isEmpty()) return tr("settings.keys.none");
        return chords.stream().map(KeyCombination::getDisplayText).distinct().collect(Collectors.joining(", "));
    }

    private static String paletteDefaults() {
        return Settings.defaultPaletteKeys(Os.isMac());
    }

    // ---- for tests ----

    TextField filter() {
        return filter;
    }

    ListView<Command> list() {
        return list;
    }

    Label message() {
        return message;
    }

    Button addButton() {
        return add;
    }

    Button removeButton() {
        return remove;
    }

    Button resetButton() {
        return reset;
    }

    /** What {@code command}'s row says under its title: its group, or the last conflict's words. */
    String rowNote(Command command) {
        return command == marked ? markText : group(command);
    }

    private String group(Command command) {
        return KeymapEdits.changed(layer, command, paletteDefaults())
                ? tr("settings.keys.yours", command.group())
                : command.group();
    }

    /** A row: the command's title, its group (or a conflict's words), and its keys. */
    private final class Row extends ListCell<Command> {
        private final Label title = new Label();
        private final Label note = new Label();
        private final Label chords = new Label();
        private final HBox graphic;

        Row() {
            title.getStyleClass().add("info-value");
            note.getStyleClass().add("info-label");
            title.setMinWidth(0);
            note.setMinWidth(0);
            chords.getStyleClass().add("shortcut-key");
            chords.setMinWidth(Region.USE_PREF_SIZE);
            VBox words = UiZoom.vbox(1, title, note);
            words.setMinWidth(0);
            HBox.setHgrow(words, Priority.ALWAYS);
            graphic = UiZoom.hbox(12, words, chords);
            graphic.setAlignment(Pos.CENTER_LEFT);
            setPrefWidth(0); // never wider than the list
        }

        @Override
        protected void updateItem(@Nullable Command command, boolean empty) {
            super.updateItem(command, empty);
            setText(null);
            if (empty || command == null) {
                setGraphic(null);
                setAccessibleText(null);
                return;
            }
            boolean recording = command == recordingFor;
            String keysText = recording ? tr("settings.pressAKey") : shown(command);
            String noteText = rowNote(command);
            title.setText(command.label());
            note.setText(noteText);
            note.getStyleClass().remove("keymap-warning");
            if (command == marked) note.getStyleClass().add("keymap-warning");
            chords.setText(keysText);
            setGraphic(graphic);
            // What a screen reader says for the row (ACC-01): the command, its group or the conflict, its keys.
            setAccessibleText(tr("settings.keys.row", command.label(), noteText, keysText));
        }
    }
}
