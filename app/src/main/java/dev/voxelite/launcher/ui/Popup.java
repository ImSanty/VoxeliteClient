package dev.voxelite.launcher.ui;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import dev.voxelite.launcher.state.LauncherContext;

/**
 * Popup del launcher (T4.4, `popup.js`): title/content/options con OK;
 * `color` 'red'/'var(--color)'; `background:false` → sin bloqueo del main;
 * `exit:true` → OK cierra el app (gate de splash). 2026-12-23: vive en su
 * propia ventana (DialogWindow) — ya no hay overlay sobre el main; la ventana
 * misma es el recuadro (surface del tema, alto computado).
 *
 * Redesign 2026-12-28 (pedido del usuario): los popups de error NO vuelcan el
 * error completo — resumen corto + código `ERR-xxxxxxxx` que indexa el detalle
 * completo en el log del launcher (se escribe acá con el mismo código). El
 * color del popup vive en el dot del header, no tiñe todo el texto.
 */
public final class Popup {

    private static final int SUMMARY_MAX = 240;

    private final LauncherContext ctx;
    private final DialogWindow window;
    private final VBox tab;
    private final Region dot = new Region();
    private final Label titleLabel = new Label();
    private final Label contentLabel = new Label();
    private final Label codeLabel = new Label();
    private final ScrollPane scroll;
    private final HBox optionsRow = new HBox();
    private final Button okButton = new Button("OK");
    private Runnable onExit;

    private Popup(LauncherContext ctx) {
        this.ctx = ctx;
        window = new DialogWindow(ctx);

        dot.getStyleClass().add("popup-dot");
        titleLabel.getStyleClass().add("popup-title");
        HBox header = new HBox(10, dot, titleLabel);
        header.getStyleClass().add("popup-header");
        header.setAlignment(Pos.CENTER_LEFT);

        contentLabel.getStyleClass().add("popup-content");
        contentLabel.setWrapText(true);
        /* Label con wrapText calcula prefHeight como si el texto fuera de una
           linea → el ScrollPane medía bajo y recortaba la 2a linea; prefWidth
           fijo hace determinista el wrap (la ventana es de ancho fijo 500). */
        contentLabel.setPrefWidth(400);
        codeLabel.getStyleClass().add("popup-code");
        okButton.getStyleClass().add("popup-button");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        optionsRow.getStyleClass().add("popup-options");
        optionsRow.setAlignment(Pos.CENTER_LEFT);
        optionsRow.getChildren().addAll(codeLabel, spacer, okButton);

        // .popup-content del original es overflow auto → ScrollPane con
        // scrollbar fina (popup-scroll); max-height acota contenido largo.
        scroll = new ScrollPane(contentLabel);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("popup-scroll");
        scroll.setMaxHeight(200);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        tab = new VBox(14, header, scroll, optionsRow);
        tab.getStyleClass().add("dialog-window");
        Motion.attachAll(tab);

        okButton.setOnAction(e -> {
            if (onExit != null) {
                onExit.run();
            } else {
                close();
            }
        });
    }

    public static Popup create(LauncherContext ctx) {
        return new Popup(ctx);
    }

    public Button okButton() {
        return okButton;
    }

    public boolean showing() {
        return window.showing();
    }

    /** Accessores para los smoke tests de UI (T7.2). */
    public Label titleLabel() {
        return titleLabel;
    }

    public Label contentLabel() {
        return contentLabel;
    }

    public Label codeLabel() {
        return codeLabel;
    }


    /** `openPopup(titulo, contenido, color, background, options, exit)`. */
    public void open(String title, String content, String color, boolean background,
        boolean options, boolean exit) {
        // El color del popup vive en el dot del header (el texto va neutro);
        // 'red' → error. El text-transform uppercase va en código (JavaFX no
        // lo tiene).
        String css = "red".equals(color) ? "#e21212"
            : ("var(--color)".equals(color) ? hex(Theme.paint("color")) : "#e21212");
        dot.setStyle("-fx-background-color: " + css + ";");
        titleLabel.setText(title == null ? "" : title.toUpperCase());
        String full = htmlToText(content);
        /* Errores: resumen corto + código ERR-xxxxxxxx; el detalle completo se
           escribe al log con el mismo código (indexable por el usuario). */
        String code = null;
        if ("red".equals(color) && !full.isEmpty()) {
            code = errorCode(full);
            ctx.launcherLog.error("popup " + code + ": " + full);
        }
        contentLabel.setText("red".equals(color) ? summarize(full) : full);
        codeLabel.setText(code == null ? ""
            : "Código " + code + " · detalle completo en el log del launcher");
        codeLabel.setVisible(code != null);
        codeLabel.setManaged(code != null);
        // V1 (PLAN-REPARACION batch 0): los popups de progreso ("Iniciando
        // sesion", flow de login Microsoft) no deben bloquear la UI; el modal
        // solo cuando hay fondo u opcion OK (salida garantizada).
        boolean blocksMouse = background || options;
        boolean showOptions = options || blocksMouse;
        optionsRow.setVisible(showOptions);
        optionsRow.setManaged(showOptions);
        onExit = exit ? () -> System.exit(0) : null;
        window.open(tab, title == null ? "" : title, 500, blocksMouse);
    }

    public void close() {
        titleLabel.setText("");
        contentLabel.setText("");
        codeLabel.setText("");
        onExit = null;
        window.close();
    }

    /** Resumen del error: todo si entra, si no se corta en palabra con "..."
        al final (indica que el resto sigue en el log). */
    static String summarize(String full) {
        if (full.length() <= SUMMARY_MAX) {
            return full;
        }
        int cut = full.lastIndexOf(' ', SUMMARY_MAX);
        if (cut < 60) {
            cut = SUMMARY_MAX;
        }
        return full.substring(0, cut).trim() + "...";
    }

    /** Código estable por mensaje: ERR- + 8 hex de sha256. */
    static String errorCode(String full) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(full.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder("ERR-");
            for (int i = 0; i < 4; i++) {
                sb.append(String.format("%02X", digest[i]));
            }
            return sb.toString();
        } catch (Exception e) {
            return "ERR-00000000";
        }
    }

    /** Contenido HTML del original → texto (`<br>` → \n, tags recortados). */
    public static String htmlToText(String html) {
        if (html == null) {
            return "";
        }
        String t = html.replace("</br>", "\n").replace("<br/>", "\n").replace("<br>", "\n");
        t = t.replaceAll("</div>", "\n").replaceAll("<div[^>]*>", "\n");
        t = t.replaceAll("</p>", "\n").replaceAll("<p[^>]*>", "\n");
        t = t.replaceAll("<span[^>]*>", "").replace("</span>", "");
        t = t.replace("<b>", "").replace("</b>", "");
        t = t.replace("&quot;", "\"").replace("&#39;", "'")
            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">");
        t = t.replaceAll("\n{2,}", "\n");
        return t.trim();
    }

    /** Color → "#rrggbb" (toString() de JavaFX emite 0xRRGGBBAA, inválido en CSS). */
    private static String hex(javafx.scene.paint.Color c) {
        return String.format("#%02X%02X%02X", (int) (c.getRed() * 255),
            (int) (c.getGreen() * 255), (int) (c.getBlue() * 255));
    }
}