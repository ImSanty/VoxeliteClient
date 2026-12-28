package dev.voxelite.launcher.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationExtension;
import org.junit.jupiter.api.extension.ExtendWith;

import dev.voxelite.launcher.core.db.VdbDatabase;
import dev.voxelite.launcher.state.LauncherContext;

/**
 * T7.2: smoke del popup: open con `red` muestra resumen + código ERR- en el
 * footer (texto neutro, el color vive en el dot), title en UPPERCASE, `<br>` →
 * \n; close oculta; OK sin exit cierra. 2026-12-23: el popup vive en su propia
 * ventana (DialogWindow) → el smoke usa `showing()` y un LauncherContext con db
 * temporal (owner null). Headless (Monocle) vía TestFX.
 */
@ExtendWith(ApplicationExtension.class)
class PopupSmokeTest {

    @Test
    void openMuestraResumenCodigoTitleUppercaseYCloseOculta() throws Exception {
        Popup popup = Popup.create(tempCtx());
        assertFalse(popup.showing(), "el popup nace oculto");

        fx(() -> popup.open("Error", "linea uno<br/>linea dos", "red", true, true, false));
        waitFor(() -> popup.showing());

        assertEquals("ERROR", popup.titleLabel().getText(), "title en UPPERCASE (JavaFX no tiene text-transform)");
        assertEquals("linea uno\nlinea dos", popup.contentLabel().getText(), "corto → contenido completo");
        assertTrue(popup.codeLabel().getText().startsWith("Código ERR-"),
            "codigo de error en el footer: " + popup.codeLabel().getText());
        assertFalse(popup.contentLabel().getStyle().contains("#e21212"),
            "content neutro (el color del popup vive en el dot)");

        fx(popup::close);
        waitFor(() -> !popup.showing());
    }

    @Test
    void okSinExitCierraElPopup() throws Exception {
        Popup popup = Popup.create(tempCtx());
        fx(() -> popup.open("Error", "x", "red", true, true, false));
        waitFor(() -> popup.showing());
        fx(() -> popup.okButton().fire());
        waitFor(() -> !popup.showing());
        assertFalse(popup.showing(), "OK con exit=false cierra");
    }

    @Test
    void summarizeTruncaYErrorCodeEstable() {
        assertEquals("todo entra", Popup.summarize("todo entra"));
        assertTrue(Popup.summarize("x".repeat(300)).endsWith("..."), "corta con ... al final");
        assertEquals(243, Popup.summarize("x".repeat(300)).length(), "240 chars + '...'");
        assertTrue(Popup.errorCode("mismo").startsWith("ERR-"));
        assertEquals(Popup.errorCode("mismo"), Popup.errorCode("mismo"), "estable por mensaje");
    }

    @Test
    void htmlToTextConvierteBrYRecortaTags() {
        assertEquals("a\nb", Popup.htmlToText("a</br>b"));
        assertEquals("a\nb", Popup.htmlToText("a<br/>b"));
        assertEquals("a\nb", Popup.htmlToText("a<br>b"));
        assertEquals("ab", Popup.htmlToText("<b>a</b>b"));
        assertEquals("", Popup.htmlToText(null));
    }

    /** Db temporal: el popup no toca datos, solo necesita un contexto. */
    private static LauncherContext tempCtx() throws Exception {
        return new LauncherContext(new VdbDatabase(Files.createTempDirectory("vdb-popup")));
    }

    /** show/hide del stage solo en la FX thread. */
    private static void fx(Runnable r) {
        javafx.application.Platform.runLater(r);
    }

    private static void waitFor(BooleanSupplier condition) throws InterruptedException {
        for (int i = 0; i < 200 && !condition.getAsBoolean(); i++) {
            Thread.sleep(25);
        }
    }
}