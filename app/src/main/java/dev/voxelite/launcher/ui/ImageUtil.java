package dev.voxelite.launcher.ui;

import java.io.ByteArrayInputStream;
import java.util.Base64;

import javafx.scene.image.Image;

/**
 * Imagen desde data URI (`data:image/png;base64,...`) de skin2D/mcstatus/mcsrvstat;
 * los data URI no funcionan como `-fx-background-image` en JavaFX → se cargan
 * vía `Image(ByteArrayInputStream)`.
 */
public final class ImageUtil {

    private ImageUtil() {
    }

    /* Cache de data URIs (heads/skins/iconos server): el base64 se decodificaba
       en CADA repaint del presence board y de cada applyServerIcon → cache por
       URI (la key es la propia cadena base64; son pocas y estables por uuid).
       Image es inmutable tras el load y seguro de compartir entre ImageViews. */
    private static final java.util.Map<String, Image> dataUris =
        new java.util.concurrent.ConcurrentHashMap<>();

    public static Image fromDataUri(String uri) {
        int comma = uri.indexOf(',');
        if (uri == null || comma < 0) {
            return defaultHead();
        }
        Image cached = dataUris.get(uri);
        if (cached != null) {
            return cached;
        }
        byte[] bytes = Base64.getDecoder().decode(uri.substring(comma + 1));
        Image image = new Image(new ByteArrayInputStream(bytes), 40, 40, true, true);
        dataUris.put(uri, image);
        return image;
    }

    public static Image resource(String path) {
        return new Image(ImageUtil.class.getResource(path).toExternalForm());
    }

    /* Cache de imágenes de disco (icons de instancias): se re-leían y re-decodeaban
       en cada renderInstanceView (que corre en CADA selección) → cache por ruta +
       mtime (el stat es barato; el decode es lo caro). Si el icono cambia (mtime
       nuevo), se re-carga. */
    private static final java.util.Map<String, Image> files =
        new java.util.concurrent.ConcurrentHashMap<>();

    /** Image desde una ruta de disco: "C:/..." no es URL valida para JavaFX
     *  (unknown protocol c) → se carga via el URI file:// del Path. Cacheada. */
    public static Image file(String path) {
        java.nio.file.Path p = java.nio.file.Path.of(path);
        long mtime;
        try {
            mtime = java.nio.file.Files.getLastModifiedTime(p).toMillis();
        } catch (Exception e) {
            // sin stat (no existe?): load directo → Image en error, fallback del caller
            return new Image(p.toUri().toString());
        }
        String key = path + ":" + mtime;
        Image cached = files.get(key);
        if (cached != null) {
            return cached;
        }
        Image image = new Image(p.toUri().toString());
        files.put(key, image);
        return image;
    }

    // rework v4: iconos SVG (lucide, ISC) rasterizados a PNG en resources/icons;
    // cache simple — son estáticos y se comparten entre ImageViews.
    private static final java.util.Map<String, Image> icons =
        new java.util.concurrent.ConcurrentHashMap<>();

    public static Image icon(String name) {
        return icons.computeIfAbsent(name, n -> resource("/icons/" + n + ".png"));
    }

    // T3.4 (PLAN-OPTIMIZACION): las imágenes chicas estáticas (steve default,
    // icon) se cachean — antes se re-decodeaban en cada llamada (home, status,
    // cuentas). Image es inmutable tras el load y seguro de compartir entre
    // ImageViews; la init está sincronizada (doble-check) para no duplicar.
    private static Image defaultHead;
    private static Image defaultIcon;
    private static Image defaultVanilla;
    private static Image defaultSnapshot;
    private static Image defaultCustom;

    public static Image defaultHead() {
        Image img = defaultHead;
        if (img == null) {
            synchronized (ImageUtil.class) {
                img = defaultHead;
                if (img == null) {
                    img = resource("/images/default/steve.png");
                    defaultHead = img;
                }
            }
        }
        return img;
    }

    public static Image defaultIcon() {
        Image img = defaultIcon;
        if (img == null) {
            synchronized (ImageUtil.class) {
                img = defaultIcon;
                if (img == null) {
                    img = resource("/images/icon.png");
                    defaultIcon = img;
                }
            }
        }
        return img;
    }

    // Tile default por version de Minecraft (2026-12-22): latest_release → block
    // de grass, latest_snapshot → mesa de trabajo (PNG entregados por el usuario,
    // fondo negro keyeado a transparente). Mismo patrón de cache que defaultIcon.
    public static Image defaultVanilla() {
        Image img = defaultVanilla;
        if (img == null) {
            synchronized (ImageUtil.class) {
                img = defaultVanilla;
                if (img == null) {
                    img = resource("/images/default/vanilla.png");
                    defaultVanilla = img;
                }
            }
        }
        return img;
    }

    public static Image defaultSnapshot() {
        Image img = defaultSnapshot;
        if (img == null) {
            synchronized (ImageUtil.class) {
                img = defaultSnapshot;
                if (img == null) {
                    img = resource("/images/default/snapshot.png");
                    defaultSnapshot = img;
                }
            }
        }
        return img;
    }

    /** Default de las instancias custom (locales): block custom.png. */
    public static Image defaultCustom() {
        Image img = defaultCustom;
        if (img == null) {
            synchronized (ImageUtil.class) {
                img = defaultCustom;
                if (img == null) {
                    img = resource("/images/default/custom.png");
                    defaultCustom = img;
                }
            }
        }
        return img;
    }
}
