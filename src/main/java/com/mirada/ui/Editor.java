package com.mirada.ui;

import java.io.File;
import java.io.IOException;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.PixelBuffer;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;

import com.mirada.diagnostics.MessageLog;
import com.mirada.edit.AspectRatio;
import com.mirada.edit.CropBox;
import com.mirada.edit.Edit;
import com.mirada.edit.Encoder;
import com.mirada.edit.ExifBlock;
import com.mirada.edit.History;
import com.mirada.edit.IccProfile;
import com.mirada.edit.Raster;
import com.mirada.edit.Xmp;
import com.mirada.image.ImageCache;
import com.mirada.image.Orientation;
import com.mirada.image.Shrink;
import org.jspecify.annotations.Nullable;

import static com.mirada.i18n.Messages.tr;

/**
 * The editor, GNOME Image Viewer's: crop (free, or held to a shape), turn, flip, reset; Cancel or
 * Save. It takes the window's content area, below the header, and works on a preview of at most
 * {@value #PREVIEW_SIZE} pixels so every turn and drag is instant; Save applies the same edit to the
 * full image off the FX thread and writes it as a new file, the original untouched unless it is
 * chosen in the save dialog.
 *
 * <p>Every step can be undone, Reset included: a turn, a flip, a new shape, each drag of the box,
 * and each run of arrow presses. The saved file keeps the original's EXIF, made true of the edit
 * ({@link ExifBlock}), and its colour profile ({@link IccProfile}) when the pixels are still in its
 * colours.
 *
 * <p>Every tool is a command ({@link Command.Context#EDITOR}): its buttons, its keys and the palette
 * all run it ({@link #run}). The keys are the keymap's, by default Enter or Ctrl+S saves, Escape
 * cancels, R and Shift+R turn, H and V flip, A steps through the shapes, Backspace resets, Ctrl+Z
 * undoes and Ctrl+Shift+Z or Ctrl+Y redoes. The arrows, the editor's own keys ({@link #onKey}), move
 * the box (Shift: further) and Ctrl+arrows resize it.
 */
final class Editor {

    static final int PREVIEW_SIZE = 1600;

    /** What one undo takes back: the edit and the shape the crop is held to. */
    private record Step(Edit edit, AspectRatio shape) {}

    /** The runs of arrow presses that undo as one: moving the box, and resizing it. */
    private enum Nudging {
        MOVE,
        RESIZE
    }

    private final BorderPane window;
    private final Node viewer;
    private final BorderPane node = new BorderPane();
    private final CropView crop = new CropView(this::cropped, this::record);
    private final ChoiceBox<AspectRatio> shape = new ChoiceBox<>();
    private final Label title = new Label(tr("editor.titleBare"));
    private final BiConsumer<String, MessageLog.Severity> say;

    private @Nullable Image full;
    private Orientation orientation = Orientation.NORMAL;
    private @Nullable Path source;
    private Consumer<Path> saved = file -> {};
    private Raster uprightPreview = new Raster(1, 1, new int[] {0});
    private Edit edit = Edit.NONE;
    private final History<Step> history = new History<>(new Step(Edit.NONE, AspectRatio.FREE));
    /** Whether the image has an edit not yet saved: the window title's ● (TABS-10). */
    private final javafx.beans.property.ReadOnlyBooleanWrapper unsaved =
            new javafx.beans.property.ReadOnlyBooleanWrapper();
    /** The controls whose tooltip names a command, and that command, for {@link #relabel} (TBAR-03). */
    private final Map<Control, Command> tipped = new LinkedHashMap<>();

    private final Button undoButton = tool(tr("editor.undo"), Command.EDITOR_UNDO);
    private final Button redoButton = tool(tr("editor.redo"), Command.EDITOR_REDO);
    /** True while the editor sets the shape itself, so the shape's listener records no step. */
    private boolean quiet;

    private boolean saving;

    /** Told after every change to the edit, and as the editor closes: what DIAG-08 keeps. */
    private Runnable changed = () -> {};

    /**
     * @param window the window's layout, whose centre the editor takes while it is open
     * @param viewer what that centre holds otherwise, put back when the editor closes
     * @param say shows a short message over the window, as the viewer does
     */
    Editor(BorderPane window, Node viewer, BiConsumer<String, MessageLog.Severity> say) {
        this.window = window;
        this.viewer = viewer;
        this.say = say;
        node.getStyleClass().add("editor");

        Button cancel = new Button(tr("editor.cancel"));
        cancel.setCancelButton(true);
        cancel.setOnAction(e -> run(Command.EDITOR_CANCEL));
        Button save = new Button(tr("editor.save"));
        save.getStyleClass().add("accent");
        save.setDefaultButton(true);
        save.setOnAction(e -> run(Command.EDITOR_SAVE));
        title.getStyleClass().add("editor-title");
        Region left = new Region();
        Region right = new Region();
        HBox.setHgrow(left, Priority.ALWAYS);
        HBox.setHgrow(right, Priority.ALWAYS);
        HBox top = UiZoom.hbox(12, cancel, left, title, right, save);
        top.setAlignment(Pos.CENTER);
        UiZoom.pad(top, 10, 14, 10, 14);
        top.getStyleClass().add("editor-bar");

        shape.getItems().addAll(AspectRatio.values());
        shape.setConverter(new StringConverter<>() {
            @Override
            public String toString(AspectRatio ratio) {
                return ratio == null ? "" : ratio.label();
            }

            @Override
            public AspectRatio fromString(String text) {
                return AspectRatio.FREE;
            }
        });
        shape.setValue(AspectRatio.FREE);
        shape.valueProperty().addListener((o, was, now) -> {
            if (quiet) return;
            shapeChanged();
            record();
        });
        tipped.put(shape, Command.EDITOR_NEXT_SHAPE);
        // Three groups that wrap to a second row rather than cut a word, in any language (INTL-04).
        Label cropLabel = new Label(tr("editor.crop"));
        cropLabel.setLabelFor(shape); // what a screen reader calls the shape (ACC-01)
        HBox shapeGroup = group(cropLabel, shape);
        HBox turnGroup = group(
                tool(tr("editor.rotateLeft"), Command.EDITOR_ROTATE_LEFT),
                tool(tr("editor.rotateRight"), Command.EDITOR_ROTATE_RIGHT),
                tool(tr("editor.flipHorizontally"), Command.EDITOR_FLIP_HORIZONTALLY),
                tool(tr("editor.flipVertically"), Command.EDITOR_FLIP_VERTICALLY));
        HBox historyGroup = group(undoButton, redoButton, tool(tr("editor.reset"), Command.EDITOR_RESET));
        FlowPane bottom = new FlowPane(shapeGroup, turnGroup, historyGroup);
        UiZoom.bind(bottom.hgapProperty(), 28);
        UiZoom.bind(bottom.vgapProperty(), 8);
        bottom.setAlignment(Pos.CENTER);
        UiZoom.pad(bottom, 10, 14, 10, 14);
        bottom.getStyleClass().add("editor-bar");

        node.setTop(top);
        node.setCenter(crop);
        node.setBottom(bottom);
        relabel();
    }

    /**
     * Every tool's tooltip from its command's title and its chord now (TBAR-03): at first, and again
     * when the keys change.
     */
    void relabel() {
        tipped.forEach((control, command) -> {
            String text = Icons.tooltip(Icons.shortTitle(command), command.chord());
            if (control.getTooltip() == null) control.setTooltip(Icons.tip(text));
            else control.getTooltip().setText(text);
        });
    }

    boolean isShowing() {
        return window.getCenter() == node;
    }

    /** The picture and its crop box: what the editor's right-click menu opens over. */
    Node view() {
        return crop;
    }

    /**
     * Opens on {@code image} (full resolution), shown upright by {@code imageOrientation}; {@code
     * whenSaved} receives the file written.
     */
    void open(Image image, Orientation imageOrientation, Path file, Consumer<Path> whenSaved) {
        full = image;
        orientation = imageOrientation;
        source = file;
        saved = whenSaved;
        uprightPreview = Edit.upright(raster(Shrink.toFit(image, PREVIEW_SIZE)), imageOrientation);
        edit = Edit.NONE;
        quiet = true;
        shape.setValue(AspectRatio.FREE);
        quiet = false;
        history.reset(new Step(Edit.NONE, AspectRatio.FREE));
        updateUndo();
        title.setText(tr("editor.title", name(file)));
        showArranged();
        if (!isShowing()) window.setCenter(node);
        node.requestFocus();
    }

    void close() {
        if (isShowing()) window.setCenter(viewer);
        full = null;
        unsaved.set(false);
        changed.run();
    }

    /** Runs {@code listener} after every change to the edit, and as the editor closes. */
    void setOnChange(Runnable listener) {
        changed = listener;
    }

    /** The image being edited, or null when the editor is closed. */
    @Nullable
    Path source() {
        return full == null ? null : source;
    }

    /** The edit as it stands. */
    Edit edit() {
        return edit;
    }

    /** The crop's shape as it stands. */
    AspectRatio shape() {
        AspectRatio value = shape.getValue();
        return value == null ? AspectRatio.FREE : value;
    }

    /**
     * Puts back an edit kept from an earlier run (DIAG-08) on the image just opened: one step, so
     * Undo goes back to the image as it is.
     */
    void restore(Edit kept, AspectRatio keptShape) {
        quiet = true;
        shape.setValue(keptShape);
        quiet = false;
        apply(kept);
    }

    /** Whether the image has an edit not yet saved, while the editor is open. */
    javafx.beans.property.ReadOnlyBooleanProperty unsavedProperty() {
        return unsaved.getReadOnlyProperty();
    }

    /** Cancel and Escape: closes, after asking when there is an edit to lose (CONF-01). */
    private void cancel() {
        if (mayDiscard(() -> {})) close();
    }

    /**
     * Whether the editor may go without saving: true when it is closed or has nothing to lose, or
     * when the user answers Discard. The window asks it before closing. Save, the question's
     * default (CONF-05, CONF-13), starts saving and answers false: once the edit is written the
     * editor closes and {@code afterSaving} runs; a save that fails or is cancelled leaves it open.
     */
    boolean mayDiscard(Runnable afterSaving) {
        Path file = source;
        if (!isShowing() || edit.isNone() || file == null) return true;
        return switch (Confirm.askOrSave(Confirm.discardEdit(name(file)), owner())) {
            case ACTION -> true;
            case SAVE -> {
                save(afterSaving);
                yield false;
            }
            case CANCEL -> false;
        };
    }

    private @Nullable Window owner() {
        return node.getScene() == null ? null : node.getScene().getWindow();
    }

    /**
     * Runs one of the editor's tools, from its button, its key or the palette. Only while it shows;
     * the others are not the editor's.
     */
    void run(Command command) {
        if (!isShowing()) return;
        switch (command) {
            case EDITOR_ROTATE_LEFT -> turn(-1);
            case EDITOR_ROTATE_RIGHT -> turn(1);
            case EDITOR_FLIP_HORIZONTALLY -> apply(edit.flippedHorizontally());
            case EDITOR_FLIP_VERTICALLY -> apply(edit.flippedVertically());
            case EDITOR_NEXT_SHAPE -> shape.setValue(shape.getValue().next());
            case EDITOR_RESET -> reset();
            case EDITOR_UNDO -> undo();
            case EDITOR_REDO -> redo();
            case EDITOR_SAVE -> save(() -> {});
            case EDITOR_CANCEL -> cancel();
            default -> {}
        }
    }

    /** Why one of the editor's tools cannot run now, or null when it can; the palette greys it. */
    @Nullable
    String unavailable(Command command) {
        return switch (command) {
            case EDITOR_UNDO -> history.canUndo() ? null : tr("editor.nothingToUndo");
            case EDITOR_REDO -> history.canRedo() ? null : tr("editor.nothingToRedo");
            case EDITOR_SAVE -> saving ? tr("editor.alreadySaving") : null;
            default -> null;
        };
    }

    /**
     * The editor's own keys, while it shows, those no command has: the arrows move the crop box
     * (Shift: further) and the shortcut with them resizes it. True when one was used.
     */
    boolean onKey(KeyEvent e) {
        KeyCode code = e.getCode();
        double step = e.isShiftDown() ? 0.1 : 0.01;
        double dx = step * crop.pictureWidth();
        double dy = step * crop.pictureHeight();
        switch (code) {
            case LEFT, RIGHT ->
                nudge(e.isShortcutDown() ? CropBox.Handle.E : CropBox.Handle.MOVE, code == KeyCode.LEFT ? -dx : dx, 0);
            case UP, DOWN ->
                nudge(e.isShortcutDown() ? CropBox.Handle.S : CropBox.Handle.MOVE, 0, code == KeyCode.UP ? -dy : dy);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void nudge(CropBox.Handle handle, double dx, double dy) {
        CropBox moved = crop.box().dragged(handle, dx, dy, ratio(), crop.pictureWidth(), crop.pictureHeight());
        crop.setBox(moved, ratio());
        cropped(moved);
        history.record(new Step(edit, shape.getValue()), handle == CropBox.Handle.MOVE ? Nudging.MOVE : Nudging.RESIZE);
        updateUndo();
    }

    private void turn(int quarterTurns) {
        edit = edit.turned(quarterTurns);
        showArranged();
        shapeChanged(); // the whole picture again, held to the shape if one is chosen
        record();
    }

    private void reset() {
        quiet = true;
        shape.setValue(AspectRatio.FREE);
        quiet = false;
        apply(Edit.NONE);
    }

    private void apply(Edit next) {
        edit = next;
        showArranged();
        record();
    }

    /** The edit and shape as they are now, a step to undo. */
    private void record() {
        history.record(new Step(edit, shape.getValue()));
        updateUndo();
    }

    private void undo() {
        restore(history.undo());
    }

    private void redo() {
        restore(history.redo());
    }

    private void restore(Step step) {
        quiet = true;
        shape.setValue(step.shape());
        quiet = false;
        edit = step.edit();
        showArranged();
        updateUndo();
    }

    private void updateUndo() {
        undoButton.setDisable(!history.canUndo());
        redoButton.setDisable(!history.canRedo());
        unsaved.set(!edit.isNone());
        changed.run();
    }

    /** The preview turned and flipped as the edit says, with its crop box. */
    private void showArranged() {
        Raster arranged = edit.arranged(uprightPreview);
        CropBox box = CropBox.of(edit.crop(), arranged.width(), arranged.height());
        crop.show(image(arranged), box, ratio(arranged.width(), arranged.height()));
    }

    private void shapeChanged() {
        double width = crop.pictureWidth();
        double height = crop.pictureHeight();
        double ratio = ratio(width, height);
        CropBox box = edit.crop().isAll() || ratio <= 0
                ? CropBox.largest(ratio, width, height)
                : crop.box().heldTo(ratio, width, height);
        crop.setBox(box, ratio);
        cropped(box);
    }

    private void cropped(CropBox box) {
        edit = edit.withCrop(box.toCrop(crop.pictureWidth(), crop.pictureHeight()));
    }

    private double ratio() {
        return ratio(crop.pictureWidth(), crop.pictureHeight());
    }

    private double ratio(double width, double height) {
        AspectRatio chosen = shape.getValue();
        return chosen == null ? 0 : chosen.ratio(width, height);
    }

    /**
     * Asks where, then applies the edit to the full image and writes it, off the FX thread. The
     * suggested name is the original's with "(edited)", in a format Mirada can write.
     */
    private void save(Runnable afterSaving) {
        Image image = full;
        Path file = source;
        if (image == null || file == null || saving) return;
        if (edit.isNone()) {
            say.accept(tr("editor.nothingToSave"), MessageLog.Severity.INFO);
            return;
        }
        Path folder = file.toAbsolutePath().getParent();
        String stem = name(file).replaceFirst("\\.[^.]+$", "");
        String extension = Encoder.extensionFor(file, true);
        FileChooser chooser = new FileChooser();
        chooser.setTitle(tr("editor.saveDialogTitle"));
        if (folder != null) chooser.setInitialDirectory(folder.toFile());
        chooser.setInitialFileName(tr("editor.editedFileName", stem, extension));
        chooser.getExtensionFilters()
                .addAll(
                        new FileChooser.ExtensionFilter("JPEG", "*.jpg", "*.jpeg"),
                        new FileChooser.ExtensionFilter("PNG", "*.png"),
                        new FileChooser.ExtensionFilter("TIFF", "*.tif", "*.tiff"),
                        new FileChooser.ExtensionFilter("BMP", "*.bmp"));
        File chosen = FileDialogs.save(chooser, owner());
        if (chosen == null) return;
        Path target = withExtension(chosen.toPath(), extension);
        Edit applied = edit;
        Orientation turnedBy = orientation;
        saving = true;
        if (target.equals(chosen.toPath())) {
            write(image, file, target, applied, turnedBy, afterSaving);
            return;
        }
        // The dialog asked about the name typed, not the one an added extension made (CONF-01);
        // whether that one is there is asked off the FX thread (PERF-01).
        Thread.ofVirtual().name("save-check").start(() -> {
            boolean there = Files.exists(target);
            Platform.runLater(() -> {
                if (there && !Confirm.ask(Confirm.replaceFile(name(target)), owner())) {
                    saving = false;
                    return;
                }
                write(image, file, target, applied, turnedBy, afterSaving);
            });
        });
    }

    /**
     * Applies {@code applied} to the full image and writes it to {@code target}, off the FX thread;
     * written, the editor closes and {@code afterSaving} runs.
     */
    private void write(Image image, Path file, Path target, Edit applied, Orientation turnedBy, Runnable afterSaving) {
        say.accept(tr("editor.saving", name(target)), MessageLog.Severity.INFO);
        Thread.ofPlatform().daemon().name("save").start(() -> {
            try {
                Raster result = applied.apply(Edit.upright(raster(image), turnedBy));
                Encoder.write(
                        result,
                        target,
                        ExifBlock.carried(file, result.width(), result.height()),
                        ImageCache.keepsColours(file) ? IccProfile.carried(file) : null,
                        Xmp.carried(file, result.width(), result.height()));
                Platform.runLater(() -> {
                    saving = false;
                    close();
                    saved.accept(target);
                    afterSaving.run();
                });
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                Platform.runLater(() -> {
                    saving = false;
                    say.accept(tr("editor.couldNotSave", name(target), e.getMessage()), MessageLog.Severity.ERROR);
                });
            }
        });
    }

    /** {@code file}, given {@code extension} when its name has none Mirada can write. */
    static Path withExtension(Path file, String extension) {
        String name = name(file);
        int dot = name.lastIndexOf('.');
        String own = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        return Encoder.EXTENSIONS.contains(own) ? file : file.resolveSibling(name + "." + extension);
    }

    /** Every pixel of a loaded image, premultiplied. Any thread. */
    static Raster raster(Image image) {
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        int[] pixels = new int[width * height];
        image.getPixelReader().getPixels(0, 0, width, height, PixelFormat.getIntArgbPreInstance(), pixels, 0, width);
        return new Raster(width, height, pixels);
    }

    static Image image(Raster raster) {
        return new WritableImage(new PixelBuffer<>(
                raster.width(), raster.height(), IntBuffer.wrap(raster.pixels()), PixelFormat.getIntArgbPreInstance()));
    }

    /** A tool's button, running its command; the tooltip names the command and its key ({@link #relabel}). */
    private Button tool(String label, Command command) {
        Button button = new Button(label);
        tipped.put(button, command);
        button.setOnAction(e -> run(command));
        button.setFocusTraversable(false);
        return button;
    }

    /** Controls side by side, none narrower than its text. */
    private static HBox group(Node... controls) {
        for (Node control : controls) if (control instanceof Region region) region.setMinWidth(Region.USE_PREF_SIZE);
        HBox group = UiZoom.hbox(8, controls);
        group.setAlignment(Pos.CENTER_LEFT);
        return group;
    }

    private static String name(Path file) {
        Path name = file.getFileName();
        return name == null ? file.toString() : name.toString();
    }
}
