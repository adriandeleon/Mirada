package com.mirada.ui;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.mirada.diagnostics.Doctor;
import com.mirada.diagnostics.Doctor.Check;

import static com.mirada.i18n.Messages.tr;

/**
 * Help › Doctor (DIAG-07, Pauta 6.2.0): a row for each thing Mirada depends on outside itself, its
 * name, its status, what was found, and for a row not OK what to do and a link to read more. Built
 * like {@link PautaWindow}, the first time it is opened; each opening checks again, off the FX
 * thread, the window saying it is checking until the rows land.
 */
final class DoctorWindow {

    private static final double WIDTH = 640;

    private final Stage stage = new Stage();
    private final Supplier<List<Check>> probe;
    private final Consumer<String> openLink;
    private final Label summary = new Label(tr("doctor.checking"));
    private final GridPane rows = new GridPane();
    private final Button copy = new Button(tr("doctor.copy"));

    /** Which opening the rows on screen answer: a slow check landing after a newer one is dropped. */
    private int asked;

    /**
     * @param probe runs the checks; called on a virtual thread
     * @param run runs a command: Copy as text is one (KBD-01)
     * @param openLink opens a row's link
     */
    DoctorWindow(Supplier<List<Check>> probe, Consumer<Command> run, Consumer<String> openLink, String stylesheet) {
        this.probe = probe;
        this.openLink = openLink;
        stage.setTitle(tr("doctor.title"));
        WindowIcon.applyTo(stage);

        Label title = new Label(tr("doctor.title"));
        title.getStyleClass().add("about-name");
        summary.getStyleClass().add("doctor-summary");
        summary.setWrapText(true);
        Label note = new Label(tr("doctor.note"));
        note.getStyleClass().add("pauta-meaning");
        note.setWrapText(true);

        UiZoom.bind(rows.hgapProperty(), 12);
        UiZoom.bind(rows.vgapProperty(), 10);
        ColumnConstraints name = new ColumnConstraints();
        name.setHalignment(HPos.LEFT);
        ColumnConstraints status = new ColumnConstraints();
        status.setHalignment(HPos.CENTER);
        ColumnConstraints found = new ColumnConstraints();
        found.setHgrow(Priority.ALWAYS);
        found.setFillWidth(true);
        rows.getColumnConstraints().addAll(name, status, found);
        rows.getStyleClass().add("doctor-rows");
        UiZoom.pad(rows, 4, 8, 4, 0);
        ScrollPane scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPrefViewportHeight(360);
        scroll.getStyleClass().add("pauta-list");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        // In the content, not a button bar, so pressing it cannot close the window, as the Pauta window's.
        copy.setOnAction(e -> {
            run.accept(Command.COPY_DOCTOR);
            copy.setText(tr("doctor.copied"));
        });
        copy.setDisable(true);
        stage.setOnHidden(e -> copy.setText(tr("doctor.copy")));
        Button close = new Button(tr("doctor.close"));
        close.setDefaultButton(true);
        close.setOnAction(e -> stage.hide());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox footer = UiZoom.hbox(8, copy, spacer, close);
        footer.setAlignment(Pos.CENTER_LEFT);

        VBox root = UiZoom.vbox(10, title, summary, note, scroll, footer);
        UiZoom.pad(root, 20);
        root.getStyleClass().addAll("pauta", "doctor");
        UiZoom.bind(root.prefWidthProperty(), WIDTH);
        Scene scene = new Scene(root);
        scene.getStylesheets().add(stylesheet);
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) stage.hide();
        });
        stage.setScene(scene);
    }

    /** Shows the window beside {@code from}, or brings it forward, and checks again. */
    void show(Window from) {
        if (stage.isShowing()) {
            stage.toFront();
        } else {
            stage.setX(from.getX() + Math.max(0, (from.getWidth() - WIDTH) / 2));
            stage.setY(from.getY() + 60);
            stage.show();
        }
        check();
    }

    /** Runs the checks off the FX thread; the rows land when they are done. */
    private void check() {
        int now = ++asked;
        summary.setText(tr("doctor.checking"));
        copy.setDisable(true);
        Thread.ofVirtual().name("doctor").start(() -> {
            List<Check> checks = probe.get();
            Platform.runLater(() -> {
                if (now == asked) fill(checks);
            });
        });
    }

    /** One row a check: its name, its status, what was found, and the fix with its link. */
    void fill(List<Check> checks) {
        summary.setText(Doctor.summary(checks));
        rows.getChildren().clear();
        int row = 0;
        for (Check check : checks) {
            Label name = new Label(check.name());
            name.getStyleClass().add("doctor-name");
            name.setMinWidth(Region.USE_PREF_SIZE);
            Label status = new Label(check.status().title());
            status.getStyleClass().addAll("doctor-status", check.status().key());
            status.setMinWidth(Region.USE_PREF_SIZE);
            UiZoom.bind(status.prefWidthProperty(), 76);
            status.setAlignment(Pos.CENTER);
            Label detail = new Label(check.detail());
            detail.getStyleClass().add("doctor-detail");
            detail.setWrapText(true);
            VBox found = UiZoom.vbox(2, detail);
            String fix = check.fix();
            if (fix != null) {
                Label what = new Label(fix);
                what.getStyleClass().add("doctor-fix");
                what.setWrapText(true);
                found.getChildren().add(what);
            }
            String link = check.link();
            if (link != null) {
                Hyperlink more = new Hyperlink(linkText(link));
                more.getStyleClass().add("doctor-link");
                more.setOnAction(e -> openLink.accept(link));
                found.getChildren().add(more);
            }
            GridPane.setValignment(name, VPos.TOP);
            GridPane.setValignment(status, VPos.TOP);
            rows.addRow(row++, name, status, found);
        }
        copy.setDisable(false);
    }

    /** A link as the row shows it: the address without its scheme. */
    static String linkText(String link) {
        return link.replaceFirst("^https?://", "");
    }

    Stage stage() {
        return stage;
    }

    GridPane rows() {
        return rows;
    }

    Button copyButton() {
        return copy;
    }
}
