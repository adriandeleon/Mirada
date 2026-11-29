package com.mirada.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.input.ZoomEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.ImagePattern;
import javafx.scene.shape.Rectangle;

import com.mirada.image.Orientation;
import org.jspecify.annotations.Nullable;

/**
 * One image on a canvas: fitted to the window until the user zooms, then panned by dragging.
 *
 * <p>The image is an {@link ImageView} sized to the zoomed image and turned about its centre, so
 * the GPU does the scaling and rotation and the pixels are never copied. All placement happens in
 * {@link #layoutChildren}, from four numbers: the scale, whether it follows the window ({@code
 * fitted}), and the image's top-left corner on screen ({@code offsetX}, {@code offsetY}) as the
 * upright, turned image would stand.
 *
 * <p>Wheel and pinch zoom about the pointer, drag pans, double-click toggles between fitting and
 * 100 %. A trackpad's scroll pans what is zoomed in and otherwise swipes to the next image
 * ({@link Scrolling}), and so does a three-finger swipe where macOS sends one.
 */
public final class ImageViewport extends Region {

    /** Wheel zoom per unit of scroll delta; a mouse notch is 40 units, so about 22 % a notch. */
    private static final double WHEEL_RATE = 1.005;

    private final ImageView view = new ImageView();
    /** The checkerboard under the image, where a transparent one lets it show. */
    private final Rectangle checkers = new Rectangle();

    private final ReadOnlyDoubleWrapper scale = new ReadOnlyDoubleWrapper(this, "scale", 1);
    private final ReadOnlyBooleanWrapper fitted = new ReadOnlyBooleanWrapper(this, "fitted", true);

    private @Nullable Image image;
    /**
     * The real image's size, unturned. The same as {@link #image}'s, except while a preview stands
     * in for it: then the smaller preview is stretched to this size, so zoom, fit and what the user
     * sees do not jump when the full image replaces it.
     */
    private double imageWidth;

    private double imageHeight;
    private Orientation orientation = Orientation.NORMAL;
    /** The user's turns on top of the file's own orientation, clockwise, 0 to 3. */
    private int turns;

    private double offsetX;
    private double offsetY;
    private double dragX;
    private double dragY;
    /** How far this trackpad gesture has swiped, and whether it has stepped already: once a gesture. */
    private double swipeX;

    private double swipeY;
    private boolean swiped;
    private @Nullable IntConsumer onSwipe;
    private Supplier<@Nullable Path> dragOut = () -> null;

    /** The longest side of the picture under the pointer while dragging a file out. */
    private static final double DRAG_VIEW = 128;

    public ImageViewport() {
        getStyleClass().add("viewport");
        view.setPreserveRatio(false);
        view.setManaged(false);
        checkers.setManaged(false);
        checkers.setFill(checkerPattern());
        checkers.setMouseTransparent(true);
        getChildren().addAll(checkers, view);

        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);

        setOnScroll(this::onScroll);
        addEventHandler(ScrollEvent.SCROLL_STARTED, e -> {
            swipeX = 0;
            swipeY = 0;
            swiped = false;
        });
        setOnZoom(this::onZoom);
        setOnSwipeLeft(e -> swipe(1));
        setOnSwipeRight(e -> swipe(-1));
        // The picture, to a screen reader; what a press or a drag does, the keyboard's commands do (ACC-02).
        setAccessibleRole(javafx.scene.AccessibleRole.IMAGE_VIEW);
        getStyleClass().add("image-viewport");
        setOnMousePressed(this::onPressed);
        setOnMouseDragged(this::onDragged);
        // Back to none of its own, so the window's (hidden in full screen) shows through.
        setOnMouseReleased(e -> setCursor(null));
        setOnMouseClicked(this::onClicked);
        setOnDragDetected(this::onDragDetected);
    }

    /**
     * What a drag out of the image carries: the file showing, or null for nothing. A drag pans an
     * image zoomed in; one that fits has nothing to pan, so dragging it hands its file to wherever
     * it is dropped, a chat, a mail or a folder, as a file manager's drag does.
     */
    public void setOnDragOut(Supplier<@Nullable Path> file) {
        dragOut = file;
    }

    private void onDragDetected(MouseEvent e) {
        Path file = dragOut.get();
        if (e.getButton() != MouseButton.PRIMARY || pannable() || file == null) return;
        startDrag(this, file, image);
        e.consume();
    }

    /** Starts a drag of {@code file} from {@code source}, showing a small {@code picture} under the pointer. */
    static void startDrag(Node source, Path file, @Nullable Image picture) {
        Dragboard board = source.startDragAndDrop(TransferMode.COPY);
        ClipboardContent content = new ClipboardContent();
        content.putFiles(List.of(file.toFile()));
        board.setContent(content);
        if (picture != null && picture.getWidth() > 0 && picture.getHeight() > 0) {
            // The drag view is the picture itself at a small size: no pixels are copied for it.
            double scale = Math.min(1, DRAG_VIEW / Math.max(picture.getWidth(), picture.getHeight()));
            ImageView small = new ImageView(picture);
            small.setFitWidth(picture.getWidth() * scale);
            small.setFitHeight(picture.getHeight() * scale);
            SnapshotParameters transparent = new SnapshotParameters();
            transparent.setFill(Color.TRANSPARENT);
            board.setDragView(small.snapshot(transparent, null));
        }
    }

    /** For the strip's cells, which drag the same way. */
    ThumbnailStrip.Dragger thumbnailDragger() {
        return ImageViewport::startDrag;
    }

    /** Whether a newly shown image keeps the zoom and position, rather than being fitted. */
    private boolean keepZoom;

    /** A focus to put at the centre once the view has a size ({@link #zoomToFocus}), or null. */
    private double @Nullable [] pendingFocus;

    /** Shows {@code image} upright by {@code orientation}, with the user's turns reset. */
    public void show(Image image, Orientation orientation) {
        show(image, orientation, image.getWidth(), image.getHeight());
    }

    /**
     * Shows a preview of an image {@code width} × {@code height} pixels, laid out as that image would
     * be, until {@link #replace} hands over the image itself.
     *
     * <p>Fitted, unless {@link #setKeepZoom keeping the zoom} and the last image was zoomed: then at
     * the same scale and position, to compare the same detail across a burst of photos.
     */
    public void show(Image preview, Orientation orientation, double width, double height) {
        this.image = preview;
        this.imageWidth = width;
        this.imageHeight = height;
        this.orientation = orientation;
        this.turns = 0;
        this.pendingFocus = null;
        view.setImage(preview);
        if (!keepZoom) fitted.set(true);
        requestLayout();
    }

    public void setKeepZoom(boolean keep) {
        keepZoom = keep;
    }

    /** What a swipe does: given +1 for the next image, -1 for the previous. */
    public void setOnSwipe(IntConsumer step) {
        onSwipe = step;
    }

    /**
     * Moves a zoomed-in image by a fraction of the window: {@code (-0.1, 0)} shows what is to the
     * left. Nothing happens to an image that fits.
     */
    public void pan(double fractionX, double fractionY) {
        if (image == null || fitted.get()) return;
        offsetX -= fractionX * getWidth();
        offsetY -= fractionY * getHeight();
        requestLayout();
    }

    /** Puts the full image in place of its preview, keeping the zoom, position and turns. */
    public void replace(Image full) {
        this.image = full;
        this.imageWidth = full.getWidth();
        this.imageHeight = full.getHeight();
        view.setImage(full);
        requestLayout();
    }

    public void clear() {
        image = null;
        view.setImage(null);
        requestLayout();
    }

    public ReadOnlyDoubleProperty scaleProperty() {
        return scale.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty fittedProperty() {
        return fitted.getReadOnlyProperty();
    }

    /** The image's width as it stands on screen, turned: what the status bar reports. */
    public double contentWidth() {
        if (image == null) return 0;
        return sideways() ? imageHeight : imageWidth;
    }

    public double contentHeight() {
        if (image == null) return 0;
        return sideways() ? imageWidth : imageHeight;
    }

    public void fit() {
        fitted.set(true);
        requestLayout();
    }

    public void zoomIn() {
        zoomTo(Zoom.zoomIn(scale.get()), getWidth() / 2, getHeight() / 2);
    }

    public void zoomOut() {
        zoomTo(Zoom.zoomOut(scale.get()), getWidth() / 2, getHeight() / 2);
    }

    public void actualSize() {
        zoomTo(1, getWidth() / 2, getHeight() / 2);
    }

    /** The user's quarter turns clockwise on top of the file's orientation, 0 to 3. */
    public int turns() {
        return turns;
    }

    /** Turns the image a quarter clockwise ({@code +1}) or counterclockwise ({@code -1}). */
    public void rotate(int quarterTurns) {
        turns = Math.floorMod(turns + quarterTurns, 4);
        requestLayout();
    }

    /**
     * The point of the image at the centre of the view, as fractions of its width and height on
     * screen ({@link Zoom#focusOf}), or null while it fits or nothing is shown: what WIN-09 keeps.
     */
    double @Nullable [] focus() {
        if (image == null || fitted.get()) return null;
        double s = scale.get();
        return new double[] {
            Zoom.focusOf(offsetX, contentWidth() * s, getWidth()),
            Zoom.focusOf(offsetY, contentHeight() * s, getHeight())
        };
    }

    /**
     * Zooms to {@code newScale} with the image's point at ({@code focusX}, {@code focusY}), fractions
     * of it, at the centre: a remembered zoom put back ({@link #focus}). Placed at the next layout, so
     * it holds for a view not yet sized.
     */
    void zoomToFocus(double newScale, double focusX, double focusY) {
        if (image == null) return;
        scale.set(Zoom.clamp(newScale));
        fitted.set(false);
        pendingFocus = new double[] {focusX, focusY};
        requestLayout();
    }

    /** Zooms to {@code newScale}, keeping the image point under ({@code pivotX}, {@code pivotY}) still. */
    void zoomTo(double newScale, double pivotX, double pivotY) {
        if (image == null) return;
        double target = Zoom.clamp(newScale);
        double old = scale.get();
        offsetX = Zoom.offsetAbout(offsetX, pivotX, old, target);
        offsetY = Zoom.offsetAbout(offsetY, pivotY, old, target);
        scale.set(target);
        fitted.set(false);
        requestLayout();
    }

    @Override
    protected void layoutChildren() {
        if (image == null || imageWidth <= 0 || imageHeight <= 0) {
            view.setVisible(false);
            checkers.setVisible(false);
            return;
        }
        double width = contentWidth();
        double height = contentHeight();
        if (fitted.get()) scale.set(Zoom.fitScale(width, height, getWidth(), getHeight()));
        double s = scale.get();
        double[] focus = pendingFocus;
        if (focus != null && getWidth() > 0 && getHeight() > 0) {
            offsetX = Zoom.offsetFor(focus[0], width * s, getWidth());
            offsetY = Zoom.offsetFor(focus[1], height * s, getHeight());
            pendingFocus = null;
        }
        offsetX = Zoom.clampOffset(offsetX, width * s, getWidth());
        offsetY = Zoom.clampOffset(offsetY, height * s, getHeight());

        // The view is laid out unturned and turns about its own centre, so place that centre on
        // the centre of where the turned image should stand.
        double viewWidth = imageWidth * s;
        double viewHeight = imageHeight * s;
        double centreX = offsetX + width * s / 2;
        double centreY = offsetY + height * s / 2;
        view.setFitWidth(viewWidth);
        view.setFitHeight(viewHeight);
        view.setLayoutX(centreX - viewWidth / 2);
        view.setLayoutY(centreY - viewHeight / 2);
        view.setScaleX(orientation.mirrored() ? -1 : 1);
        view.setRotate(totalDegrees());
        view.setSmooth(s < Zoom.CRISP_FROM);
        view.setVisible(true);
        // Under the image, a pixel in from its edges so an opaque photo shows no fringe of it.
        double inset = Math.min(1, Math.min(viewWidth, viewHeight) / 4);
        checkers.setX(view.getLayoutX() + inset);
        checkers.setY(view.getLayoutY() + inset);
        checkers.setWidth(Math.max(0, viewWidth - 2 * inset));
        checkers.setHeight(Math.max(0, viewHeight - 2 * inset));
        checkers.setRotate(view.getRotate());
        checkers.setVisible(true);
    }

    /**
     * Two greys in 8-pixel squares, the usual sign of transparency: drawn under every image, where an
     * opaque one covers it, so nothing has to find out first whether a file has an alpha channel.
     */
    private static ImagePattern checkerPattern() {
        int square = 8;
        WritableImage tile = new WritableImage(2 * square, 2 * square);
        PixelWriter pixels = tile.getPixelWriter();
        Color light = Color.rgb(160, 160, 160);
        Color dark = Color.rgb(122, 122, 122);
        for (int y = 0; y < 2 * square; y++) {
            for (int x = 0; x < 2 * square; x++) {
                pixels.setColor(x, y, (x / square + y / square) % 2 == 0 ? light : dark);
            }
        }
        return new ImagePattern(tile, 0, 0, 2 * square, 2 * square, false);
    }

    private int totalDegrees() {
        return Math.floorMod(orientation.degrees() + 90 * turns, 360);
    }

    private boolean sideways() {
        return totalDegrees() % 180 != 0;
    }

    private boolean pannable() {
        double s = scale.get();
        return contentWidth() * s > getWidth() + 0.5 || contentHeight() * s > getHeight() + 0.5;
    }

    private void onScroll(ScrollEvent e) {
        if (image == null) return;
        // macOS counts the fingers on a trackpad; the glide after they lift is inertia.
        boolean trackpad = e.getTouchCount() > 0 || e.isInertia();
        switch (Scrolling.of(trackpad, e.isShortcutDown() || e.isControlDown(), pannable())) {
            case ZOOM -> {
                if (e.getDeltaY() == 0) return;
                zoomTo(scale.get() * Math.pow(WHEEL_RATE, e.getDeltaY()), e.getX(), e.getY());
            }
            case PAN -> {
                offsetX += e.getDeltaX();
                offsetY += e.getDeltaY();
                requestLayout();
            }
            case SWIPE -> {
                if (e.isInertia() || swiped) break;
                swipeX += e.getDeltaX();
                swipeY += e.getDeltaY();
                int step = Scrolling.swipeStep(swipeX, swipeY);
                if (step != 0) {
                    swiped = true;
                    swipe(step);
                }
            }
        }
        e.consume();
    }

    private void onZoom(ZoomEvent e) {
        if (image == null || e.getZoomFactor() <= 0) return;
        zoomTo(scale.get() * e.getZoomFactor(), e.getX(), e.getY());
        e.consume();
    }

    private void swipe(int step) {
        IntConsumer handler = onSwipe;
        if (handler != null && image != null) handler.accept(step);
    }

    private void onPressed(MouseEvent e) {
        dragX = e.getX();
        dragY = e.getY();
        if (e.getButton() == MouseButton.PRIMARY && pannable()) setCursor(Cursor.CLOSED_HAND);
    }

    private void onDragged(MouseEvent e) {
        if (e.getButton() != MouseButton.PRIMARY || !pannable()) return;
        offsetX += e.getX() - dragX;
        offsetY += e.getY() - dragY;
        dragX = e.getX();
        dragY = e.getY();
        requestLayout();
    }

    private void onClicked(MouseEvent e) {
        if (e.getButton() != MouseButton.PRIMARY || e.getClickCount() != 2 || !e.isStillSincePress()) return;
        if (fitted.get()) {
            zoomTo(1, e.getX(), e.getY());
        } else {
            fit();
        }
    }
}
