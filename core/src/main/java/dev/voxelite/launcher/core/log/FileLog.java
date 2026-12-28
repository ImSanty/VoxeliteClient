package dev.voxelite.launcher.core.log;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * T7.6 (Fase 7): log-file en `%APPDATA%/voxelite-launcher/logs` (mejora
 * respecto al original, que no persistía logs). Un archivo por día por
 * CATEGORÍA (`<category>-YYYY-MM-DD.log`), writer buffered compartido (el
 * stdout del juego emite ráfagas) y append con flush por línea (visible en
 * vivo). Best-effort: un fallo de disco NO rompe el log en consola (el sink
 * ANSI sigue independiente).
 *
 * Categorías (2026-12-26, pedido usuario — los logs de lanzamiento no se
 * guardaban, vivían solo en el buffer RAM de ConsoleUi): `launcher` = Logger
 * del backend (sink de Logger), `launch` = pipeline de lanzamiento (args,
 * descargas, extract, patch, fases), `game` = stdout/stderr del proceso de
 * Minecraft. ConsoleUi enruta por fuente; el backend NO pasa por aquí (su
 * sink ya escribe `launcher`, se duplicaría).
 */
public final class FileLog {

    private static final AtomicBoolean REGISTERED = new AtomicBoolean();
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final Object LOCK = new Object();
    private static final Map<String, BufferedWriter> WRITERS = new HashMap<>();
    private static final Map<String, Path> FILES = new HashMap<>();

    /** Registra el sink de archivo UNA vez (idempotente; lo llama LauncherApp). */
    public static void enable() {
        if (REGISTERED.compareAndSet(false, true)) {
            Logger.addSink((level, name, ansi, message) -> append(level, name, message));
            // Banner de sesión: garantiza que `launcher-<fecha>.log` exista
            // desde el arranque aunque el Logger backend no emita nada (pedido
            // usuario 2026-12-26: el archivo faltaba cuando no había mensajes).
            appendCategory("launcher", "INFO", "launcher", "Log del launcher habilitado");
        }
    }

    public static void append(Logger.Level level, String name, String message) {
        appendCategory("launcher", level.name(), name, message);
    }

    /** Escribe una línea al archivo del día de la categoría (buffered, flush por línea). */
    public static void appendCategory(String category, String level, String name, String message) {
        String line = LocalDateTime.now().format(STAMP) + " [" + level + "] [" + name + "]: "
            + message + System.lineSeparator();
        try {
            Path dir = Path.of(System.getenv("APPDATA"), "voxelite-launcher", "logs");
            Files.createDirectories(dir);
            Path file = dir.resolve(category + "-" + LocalDate.now() + ".log");
            synchronized (LOCK) {
                BufferedWriter writer = WRITERS.get(category);
                if (writer == null || !file.equals(FILES.get(category))) {
                    if (writer != null) {
                        writer.close();
                    }
                    writer = Files.newBufferedWriter(file, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                    WRITERS.put(category, writer);
                    FILES.put(category, file);
                }
                writer.write(line);
                writer.flush();
            }
        } catch (IOException e) {
            // best-effort: sin consola extra (el sink ANSI ya mostró el mensaje)
        }
    }

    private FileLog() {
    }
}