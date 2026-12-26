package dev.voxelite.launcher.ui;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.DataFormat;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Line;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.stage.Stage;

/**
 * Ventana de consola de juego — rediseño flat-dark (2026-12-26, pedido
 * usuario): se abandona el 1:1 con console.html del original (paleta azul/cian
 * + drag-strip decorativo) y se alinea al lenguaje del launcher principal:
 * base `-dark-color` (#292929), header `-surface` (#323232) con dot de fase +
 * título + label + meta chips + acciones (copy/clear), toolbar con búsqueda +
 * chips de nivel toggleables (punto de color + contador) + auto-scroll, log en
 * card inset (#1e1e1e, JetBrains Mono) y footer de contadores.
 *
 * Navegación/ergonomía: auto-scroll solo "se pega" al fondo si ya estabas ahí
 * (no te saca de la lectura al llegar stdout); Ctrl+F enfoca la búsqueda, Esc
 * limpia el filtro; niveles se filtran con chips (no checkboxes); el buffer
 * (`ConsoleUi`) sigue drenándose por `seq` con sync coalesce (T2.1/T2.2).
 *
 * T4.16: esta es la única consola del launcher — los `Logger` del backend
 * (update, config remota, workers, Discord IPC) llegan vía el puente
 * Logger→ConsoleUi registrado en `LauncherContext`; el historial sobrevive
 * ocultar/mostrar.
 */
public final class ConsoleWindow {

    /** Niveles que emite la consola de juego: launch (status/info/stdout) + backend (warn/error/info). */
    private static final String[] LEVEL_KEYS = { "status", "info", "stdout", "warn", "error" };

    /** Ráfagas mayores que esto se agregan sin animación (evita churn de timelines). */
    private static final int REVEAL_BATCH = 20;

    private final LauncherContextShim shim;
    private Stage stage;
    private Label statusText;
    private Region indicator;
    private Label metaInstance;
    private Label metaVersion;
    private Label metaAccount;
    private Label footerText;
    private TextField filter;
    private Button autoBtn;
    private VBox logBox;
    private ScrollPane scroll;

    // Solo se tocan desde el hilo FX (hooks, listeners y botones).
    private final Map<String, Button> levelChips = new HashMap<>();
    private final Map<String, Boolean> levelOn = new HashMap<>();
    private final Map<String, Label> levelCountLabels = new HashMap<>();
    private final Map<String, Integer> counts = new HashMap<>();
    private volatile String filterText = "";
    private volatile boolean autoScroll = true;

    // T2.1/T2.2: el buffer se trima → se drena por `seq`; sync coalesce (una
    // pasada FX por ráfaga).
    private long lastSeenSeq;
    private int visibleCount;
    private final java.util.concurrent.atomic.AtomicBoolean syncQueued =
        new java.util.concurrent.atomic.AtomicBoolean();

    public ConsoleWindow(dev.voxelite.launcher.state.LauncherContext ctx) {
        this.shim = new LauncherContextShim(ctx);
    }

    /** Ventana de consola visible (para el harness E2E). */
    public boolean isOpen() {
        return stage != null && stage.isShowing();
    }

    /** `ensureConsoleWindow(meta)` + `openConsole(focus:true)`. */
    public void open(boolean focus, Map<String, String> meta) {
        shim.ctx.runLater(() -> {
            if (meta != null) {
                shim.ctx.consoleUi.state(null, null, meta);
            }
            if (stage == null) {
                stage = build();
            }
            shim.ctx.consoleUi.hooks(this::syncLog, this::syncState, this::syncClear);
            statusText.setText("Esperando lanzamiento...");
            rebuildLog();
            syncState();
            stage.show();
            if (focus) {
                stage.requestFocus();
            }
        });
    }

    public void closeWindow() {
        shim.ctx.runLater(() -> {
            shim.ctx.consoleUi.clearHooks();
            if (stage != null) {
                stage.hide();
            }
        });
    }

    private Stage build() {
        // Solo JetBrains Mono (el log); la UI usa Segoe UI como el launcher
        // principal — Space Grotesk del original queda fuera (ahorra ~300 KB RAM).
        Fonts.loadConsoleFonts();
        Stage window = new Stage();
        window.setTitle("Voxelite Console");

        // ---- header: dot de fase + título/label | meta chips | acciones
        indicator = new Region();
        indicator.getStyleClass().add("console-indicator");
        Label title = new Label("Consola de juego");
        title.getStyleClass().add("console-title-strong");
        statusText = new Label("Esperando lanzamiento...");
        statusText.getStyleClass().add("console-status-text");
        VBox titleBlock = new VBox(2, title, statusText);
        HBox titleSide = new HBox(12, indicator, titleBlock);
        titleSide.setAlignment(Pos.CENTER_LEFT);

        metaInstance = metaChip("Instancia — ");
        metaVersion = metaChip("Versión — ");
        metaAccount = metaChip("Cuenta — ");
        HBox chipsRow = new HBox(8, metaInstance.getParent(), metaVersion.getParent(),
            metaAccount.getParent());
        chipsRow.getStyleClass().add("console-meta");

        Button copyBtn = new Button();
        copyBtn.setGraphic(copyIcon());
        copyBtn.setTooltip(new javafx.scene.control.Tooltip("Copiar todo"));
        copyBtn.getStyleClass().add("console-toolbar-btn");
        Button clearBtn = new Button();
        clearBtn.setGraphic(crossIcon());
        clearBtn.setTooltip(new javafx.scene.control.Tooltip("Limpiar"));
        clearBtn.getStyleClass().add("console-toolbar-btn");
        copyBtn.setOnAction(e -> {
            Clipboard clipboard = Clipboard.getSystemClipboard();
            clipboard.setContent(Map.of(DataFormat.PLAIN_TEXT, shim.ctx.consoleUi.copyText()));
            statusText.setText("Logs copiados al portapapeles");
            shim.ctx.schedule(() -> shim.ctx.runLater(
                () -> statusText.setText(shim.ctx.consoleUi.label())), 1500);
        });
        clearBtn.setOnAction(e -> shim.ctx.consoleUi.clear());
        HBox actions = new HBox(6, copyBtn, clearBtn);
        actions.getStyleClass().add("console-actions");

        Region headerSpacer = new Region();
        HBox.setHgrow(headerSpacer, Priority.ALWAYS);
        HBox header = new HBox(16, titleSide, headerSpacer, chipsRow, actions);
        header.getStyleClass().add("console-header");

        // ---- toolbar: búsqueda | chips de nivel | auto-scroll
        filter = new TextField();
        filter.setPromptText("Filtrar por texto...");
        filter.getStyleClass().add("console-filter");
        HBox.setHgrow(filter, Priority.ALWAYS);
        filter.textProperty().addListener((o, oldV, newV) -> {
            filterText = newV == null ? "" : newV.toLowerCase(Locale.ROOT);
            rebuildLog();
        });

        HBox levelsRow = new HBox(8);
        for (String key : LEVEL_KEYS) {
            Button chip = levelChip(key);
            levelChips.put(key, chip);
            levelsRow.getChildren().add(chip);
        }
        levelsRow.setAlignment(Pos.CENTER_LEFT);

        autoBtn = new Button();
        autoBtn.setGraphic(autoIcon());
        autoBtn.getStyleClass().addAll("console-auto", "on");
        autoBtn.setTooltip(new javafx.scene.control.Tooltip("Auto-scroll"));
        autoBtn.setOnAction(e -> {
            autoScroll = !autoScroll;
            List<String> cls = autoBtn.getStyleClass();
            cls.remove("on");
            cls.remove("off");
            cls.add(autoScroll ? "on" : "off");
        });

        HBox toolbar = new HBox(10, filter, levelsRow, autoBtn);
        toolbar.getStyleClass().add("console-toolbar");

        // ---- log card
        logBox = new VBox(0);
        logBox.getStyleClass().add("console-log");
        scroll = new ScrollPane(logBox);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("console-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);
        VBox.setMargin(scroll, new Insets(12, 16, 12, 16));

        // ---- footer: contadores + atajos
        footerText = new Label("");
        footerText.getStyleClass().add("console-footer-text");
        Label hint = new Label("Ctrl+F buscar · Esc limpiar");
        hint.getStyleClass().add("console-footer-hint");
        Region footerSpacer = new Region();
        HBox.setHgrow(footerSpacer, Priority.ALWAYS);
        HBox footer = new HBox(12, footerText, footerSpacer, hint);
        footer.getStyleClass().add("console-footer");

        VBox root = new VBox(header, toolbar, scroll, footer);
        root.getStyleClass().add("console-root");
        Motion.attachAll(root); /* hover/press de botones y chips */

        Scene scene = new Scene(root, 960, 620);
        // T5.1: base.css (GENERADO desde theme.json) va antes que app.css.
        scene.getStylesheets().add(ConsoleWindow.class.getResource("/css/base.css").toExternalForm());
        scene.getStylesheets().add(ConsoleWindow.class.getResource("/css/app.css").toExternalForm());
        scene.setOnKeyPressed(e -> {
            if (e.isControlDown() && e.getCode() == KeyCode.F) {
                filter.requestFocus();
                filter.selectAll();
                e.consume();
            } else if (e.getCode() == KeyCode.ESCAPE && !filterText.isEmpty()) {
                filter.setText("");
                e.consume();
            }
        });
        window.setScene(scene);
        window.setMinWidth(620);
        window.setMinHeight(420);
        TitleBarTheme.applyToStage(window);
        // La X de la barra de título nativa oculta la ventana: se limpian los
        // hooks igual que en closeWindow() para que los logs no sigan
        // encolando runLater contra una ventana oculta.
        window.setOnHidden(e -> shim.ctx.consoleUi.clearHooks());
        return window;
    }

    /** .meta-chip: "Prefijo — " muted + valor (syncState escribe solo el valor).
     *  Chip entero oculto si el valor llega vacío. */
    private Label metaChip(String prefix) {
        Label muted = new Label(prefix);
        muted.getStyleClass().add("console-chip-muted");
        Label value = new Label("");
        value.getStyleClass().add("console-chip-value");
        HBox chip = new HBox(4, muted, value);
        chip.getStyleClass().add("console-chip");
        return value;
    }

    /** Chip de nivel toggleable: punto de color + nombre + contador. */
    private Button levelChip(String key) {
        Region dot = new Region();
        dot.getStyleClass().addAll("console-lvl-dot", key);
        Label name = new Label(key);
        name.getStyleClass().add("console-lvl-name");
        Label count = new Label("0");
        count.getStyleClass().add("console-lvl-count");
        levelCountLabels.put(key, count);
        HBox content = new HBox(6, dot, name, count);
        content.setAlignment(Pos.CENTER_LEFT); /* el dot 6px quedaba arriba (default TOP_LEFT) */
        Button btn = new Button();
        btn.setGraphic(content);
        btn.getStyleClass().addAll("console-lvl", key);
        levelOn.put(key, true);
        /* Tinte activo por defecto: updateChip es no-op en el build (el map
           levelChips aún no contiene la key → return temprano); el "on" va
           directo a la lista de clases. */
        btn.getStyleClass().add("on");
        btn.setOnAction(e -> {
            levelOn.put(key, !levelOn.get(key));
            updateChip(key);
            rebuildLog();
        });
        return btn;
    }

    private void updateChip(String key) {
        Button btn = levelChips.get(key);
        if (btn == null) {
            return;
        }
        List<String> cls = btn.getStyleClass();
        cls.remove("on");
        cls.remove("off");
        cls.add(levelOn.get(key) ? "on" : "off");
    }

    /** .icon-copy del original (dos boxes 2px superpuestos) → shapes JavaFX. */
    private static Node copyIcon() {
        Region outer = new Region();
        outer.getStyleClass().add("console-icon-copy-outer");
        outer.setTranslateX(2);
        outer.setTranslateY(-2);
        Region inner = new Region();
        inner.getStyleClass().add("console-icon-copy-inner");
        StackPane box = new StackPane(inner, outer);
        box.getStyleClass().add("console-icon");
        return box;
    }

    /** .icon-clear/.icon-close del original (dos líneas 2px cruzadas). */
    private static Node crossIcon() {
        Line a = new Line(2, 2, 12, 12);
        Line b = new Line(2, 12, 12, 2);
        a.getStyleClass().add("console-icon-line");
        b.getStyleClass().add("console-icon-line");
        StackPane box = new StackPane(a, b);
        box.getStyleClass().add("console-icon");
        return box;
    }

    /** Flecha abajo (auto-scroll): vertical + chevron. Un único Path con tres
     *  subpaths — con Lines separadas el StackPane las centraba por bounds
     *  propias y se cruzaban en el centro (asterisco en vez de flecha). */
    private static Node autoIcon() {
        Path arrow = new Path();
        arrow.getElements().addAll(
            new MoveTo(7, 2), new LineTo(7, 9),
            new MoveTo(3, 6), new LineTo(7, 10), new LineTo(11, 6));
        arrow.getStyleClass().add("console-auto-line");
        StackPane box = new StackPane(arrow);
        box.getStyleClass().add("console-icon");
        return box;
    }

    /** es-AR 2 dígitos + milisegundos (consola oficial `01:17:49.203`). */
    private static String formatTimeMs(long timestamp) {
        LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp),
            ZoneId.systemDefault());
        return String.format("%02d:%02d:%02d.%03d", t.getHour(), t.getMinute(), t.getSecond(),
            t.getNano() / 1_000_000);
    }

    /** Filtro activo = nivel encendido + texto presente en mensaje/fuente. */
    private boolean passes(ConsoleUi.LogEntry entry) {
        if (levelOn.getOrDefault(entry.level(), true) == false) {
            return false;
        }
        String filter = filterText;
        if (filter.isEmpty()) {
            return true;
        }
        return entry.message().toLowerCase(Locale.ROOT).contains(filter)
            || entry.source().toLowerCase(Locale.ROOT).contains(filter);
    }

    private void rebuildLog() {
        if (logBox == null) {
            return;
        }
        double restoreV = scroll.getVvalue();
        counts.clear();
        List<ConsoleUi.LogEntry> entries = shim.ctx.consoleUi.entries();
        logBox.getChildren().clear();
        List<ConsoleUi.LogEntry> passing = new ArrayList<>();
        long maxSeq = 0;
        for (ConsoleUi.LogEntry entry : entries) {
            counts.merge(entry.level(), 1, Integer::sum);
            if (entry.seq() > maxSeq) {
                maxSeq = entry.seq();
            }
            if (passes(entry)) {
                passing.add(entry);
            }
        }
        lastSeenSeq = maxSeq;
        visibleCount = passing.size();
        appendLines(passing);
        updateCounts();
        updateFooter();
        if (autoScroll) {
            scroll.setVvalue(1.0);
        } else {
            scroll.setVvalue(restoreV);
        }
    }

    /**
     * T2.2: syncLog se coalesce — una sola pasada FX por ráfaga de logs. El CAS
     * asegura que lo llegado durante el drain se drena en la pasada siguiente.
     */
    private void syncLog() {
        if (!syncQueued.compareAndSet(false, true)) {
            return;
        }
        shim.ctx.runLater(() -> {
            syncQueued.set(false);
            drainLog();
        });
    }

    private void drainLog() {
        List<ConsoleUi.LogEntry> entries = shim.ctx.consoleUi.entries();
        List<ConsoleUi.LogEntry> passing = new ArrayList<>();
        for (ConsoleUi.LogEntry entry : entries) {
            if (entry.seq() <= lastSeenSeq) {
                continue;
            }
            counts.merge(entry.level(), 1, Integer::sum);
            if (passes(entry)) {
                passing.add(entry);
            }
            lastSeenSeq = entry.seq();
        }
        if (passing.isEmpty()) {
            return;
        }
        // auto-scroll "pegajoso": solo salta al fondo si ya estabas ahí.
        boolean stick = autoScroll && scroll.getVvalue() >= 0.97;
        visibleCount += passing.size();
        appendLines(passing);
        updateCounts();
        updateFooter();
        if (stick) {
            scroll.setVvalue(1.0);
        }
    }

    private void appendLines(List<ConsoleUi.LogEntry> passing) {
        boolean animate = passing.size() <= REVEAL_BATCH;
        for (ConsoleUi.LogEntry entry : passing) {
            addLine(entry, animate);
        }
    }

    /** Línea: time(84px) + source badge (color por nivel) + message (color por nivel). */
    private void addLine(ConsoleUi.LogEntry entry, boolean animate) {
        Label time = new Label(formatTimeMs(entry.timestamp()));
        time.getStyleClass().add("console-time");
        Label source = new Label(entry.source().toUpperCase()); /* text-transform */
        source.getStyleClass().add("console-source");
        Label message = new Label(entry.message());
        message.getStyleClass().add("console-message");
        message.setWrapText(true);
        message.setMaxWidth(Double.MAX_VALUE);
        HBox line = new HBox(10, time, source, message);
        line.getStyleClass().add("console-line");
        line.getStyleClass().add("console-line-" + entry.level());
        line.setAlignment(Pos.TOP_LEFT);
        HBox.setHgrow(message, Priority.ALWAYS);
        logBox.getChildren().add(line);
        if (animate) {
            Motion.reveal(line); /* logReveal 220ms del original */
        }
    }

    private void syncClear() {
        shim.ctx.runLater(() -> {
            logBox.getChildren().clear();
            counts.clear();
            visibleCount = 0;
            lastSeenSeq = 0;
            updateCounts();
            updateFooter();
        });
    }

    /** Contadores de los chips de nivel. */
    private void updateCounts() {
        for (String key : LEVEL_KEYS) {
            Label count = levelCountLabels.get(key);
            if (count != null) {
                count.setText(String.valueOf(counts.getOrDefault(key, 0)));
            }
        }
    }

    private void updateFooter() {
        int total = 0;
        for (int n : counts.values()) {
            total += n;
        }
        footerText.setText(total + " líneas · " + visibleCount + " visibles");
    }

    private void syncState() {
        shim.ctx.runLater(() -> {
            ConsoleUi ui = shim.ctx.consoleUi;
            String color = ui.color();
            indicator.setStyle("-fx-background-color: " + color + "; -fx-effect: dropshadow(gaussian, "
                + color + ", 14, 0.35, 0, 0);");
            statusText.setText(ui.label());
            setMeta(metaInstance, ui.metaValue("instance"));
            setMeta(metaVersion, ui.metaValue("version"));
            setMeta(metaAccount, ui.metaValue("account"));
        });
    }

    private static void setMeta(Label value, String text) {
        value.setText(text);
        if (value.getParent() != null) {
            value.getParent().setVisible(!text.isEmpty());
        }
    }

    /** Refringido para no importar state desde el paquete ui (circularidad). */
    private static final class LauncherContextShim {
        final dev.voxelite.launcher.state.LauncherContext ctx;

        LauncherContextShim(dev.voxelite.launcher.state.LauncherContext ctx) {
            this.ctx = ctx;
        }
    }
}