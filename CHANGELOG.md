# Changelog

Versionado del launcher: la fuente de verdad es `version` en `gradle.properties`
(equivalente al `version` de package.json del original). 1.0.0 es la primera
release del launcher.

Procedimiento de release:

1. Bump de `version` en `gradle.properties`.
2. Entry en este changelog.
3. Tag `v{version}` en GitHub → el job `release` del CI
   (`.github/workflows/build.yml`) compila, genera MSI+EXE y publica el
   release con los assets. Tags con `beta`/`alpha` se publican como
   prerelease (como el original).
4. El auto-update del launcher (T6.5) compara la versión del release contra
   `app.version` (`-Dapp.version` que inyecta jpackage) y, si hay versión
   mayor con asset `.msi`, descarga e instala (`msiexec /passive`).

## [1.0.1] - 2026-12-29

- Rename a **VoxeliteClient**: repo `ImSanty/VoxeliteClient`, instaladores
  `VoxeliteClient-win-x64.msi/.exe`, instalación en `%LOCALAPPDATA%\VoxeliteClient`.
- Datos propios (ya no compartidos con el launcher Electron): `%APPDATA%\voxelite-client`
  (userData: `.vdb`, logs, cookies) y `%APPDATA%\.voxeliteclient` (datos de juego);
  el directorio de datos se reporta a la API vía presence (`dataDir`).
- Instancias del servidor en vivo: poll cada 15 s + fetch forzado al cambiar de
  cuenta — whitelist/instancias nuevas se ven sin reiniciar el launcher.

## [1.0.0] - 2026-12-28

- Primera versión oficial: Java 21 + JavaFX 21, runtime autocontenido, MSI/EXE per-user.
- UI rework solid-dark (base #292929, verde #0dd166) inspirado en Prism/Modrinth; popups de error con resumen corto y código `ERR-` indexado en el log.
- Instancias del servidor con override de Java y args JVM (`java.args` de `instances.json`); import/export de modpacks.
- Auto-update por releases de GitHub, Discord RPC, progreso en taskbar, estado de servidores y news RSS.

## [0.0.7-alpha] - 2026-12-20

- Fix: el cache de la lista de instancias se llamaba a sí mismo
  (`StackOverflowError`) → las instancias no cargaban. Ahora el helper usa el
  fetch real de red y un fetch vacío no se cachea (un fallo transitorio ya no
  envenena la sesión).

## [0.0.6-alpha] - 2026-12-20

- Fix: el popup de instancias ya no espera la red — la lista se cachea (se
  calienta al abrir el home), así que abre instantáneo. También acelera la
  selección de instancia y el botón JUGAR.

## [0.0.5-alpha] - 2026-12-20

- Optimización de rendimiento (arranque, responsividad y memoria):
  - Splash en paralelo (update-check + config remota a la vez) y sleeps de
    arranque de 2.1 s → 0.4 s.
  - `startLauncher` optimista: el home se muestra ya con las cuentas
    cacheadas; el refresh de tokens corre en background (rompe la paridad
    serie del original).
  - Fondo re-codificado (PNG 4 MB → JPEG 210 KB, 1600x900) y fuentes de la
    consola de carga perezosa.
  - Consola con buffer acotado (5000 entradas) bajo lock + drain coalescido
    (elimina el O(n²) de sesiones largas); throttle del progreso del launch.
  - Workers 16 → 8, cache de imágenes estáticas, cap de heap `-Xmx512m`.

## [0.0.4-alpha] - 2026-12-19

- Fix del relanzado post-update: el proceso JVM del app instalado es hijo del
  stub, así que el relanzado apuntaba al `java.exe` interno (no abría nada).
  Ahora se relanza el stub (`VoxeliteLauncher.exe`, proceso padre), con
  fallbacks. El log de msiexec queda persistente (`%TEMP%\voxelite-update.log`)
  para diagnóstico.

## [0.0.3-alpha] - 2026-12-19

- El update automático **relanza la versión nueva** tras instalar (paridad con
  `runAfterFinish:true` del NSIS original): el script desacoplado relanza el
  exe del launcher solo si `msiexec` terminó con éxito. Flujo completo: abrir
  el launcher → detecta actualización → descarga e instala → se abre la
  versión actualizada.

## [0.0.2-alpha] - 2026-12-19

- Fix del update automático: el instalador se lanza **desacoplado** (paridad
  con `quitAndInstall` del original). El flujo viejo corría `msiexec` en
  proceso y lo esperaba — la JVM del launcher vivía con sus archivos locked
  durante el upgrade MSI, así que desinstalaba la versión vieja pero fallaba
  al instalar la nueva. Flujo nuevo: powershell desacoplado espera a que el
  PID del launcher termine y recién ahí corre `msiexec /passive` + cleanup de
  temporales; el splash sale inmediatamente tras lanzarlo.

## [0.0.1-alpha] - 2026-12-19

- Fix runtime TLS: `jdk.crypto.ec` en el runtime jlink (sin él TODO TLS
  fallaba en el runtime instalado — popup de conexión y update silencioso).
- Vendor/publisher `SantiAgüero` en version info + firma Authenticode
  autofirmada (antes salía "Unknown").
- Carpeta del menú inicio nombrada (`--win-menu-group`): antes "Unknown".
- Splash usa `icon.png` (logo viejo eliminado del repo).
- Hardening Fase 7: suite core 137 tests, smoke TestFX headless, handler de
  excepciones no capturadas, poll de news cancelable, log-file diario en
  `%APPDATA%/voxelite-launcher/logs`.

## [0.0.0-alpha] - 2026-12-19

- Primera release: Java 21 + JavaFX 21, jpackage MSI/EXE
  (`VoxeliteLauncher-win-x64.msi` / `.exe`, convención electron-builder del
  original).
- Paridad funcional con el launcher Electron (Fases 0–4: auth Microsoft,
  motor de lanzamiento, multi-cuenta, news, server status, consola, Discord
  RPC, auto-update) y paridad visual 1:1 (Fase 5).
- Datos compartidos con el original: `%APPDATA%\voxelite-launcher`, `.vdb`,
  esquemas remotos (`config.json`, `instances.json` con typos originales).