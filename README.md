<div align="center">

# Voxelite Launcher

**Launcher de Minecraft para Windows — Java 21 + JavaFX, runtime autocontenido y actualizaciones automáticas.**

![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![JavaFX](https://img.shields.io/badge/JavaFX-21-5382A1?style=for-the-badge)
![Windows](https://img.shields.io/badge/Windows-10%20%2F%2011-0078D6?style=for-the-badge&logo=windows&logoColor=white)
![Sin Java](https://img.shields.io/badge/no%20requiere%20Java%20instalado-0dd166?style=for-the-badge)
![Descargas](https://img.shields.io/github/downloads/ImSanty/VoxeliteLauncher/total?style=for-the-badge&logo=github&logoColor=white)

</div>

---

## ✨ ¿Qué es?

Voxelite Launcher es un launcher de escritorio para Minecraft escrito íntegramente en **Java**: gestiona cuentas, instancias y modloaders, lanza el juego con la configuración correcta de Java y se actualiza solo. Interfaz moderna en español, tema oscuro/claro según el sistema.

## 🧠 Cómo funciona

- **Una sola JVM** — el motor (`core`) y la UI (`app`, JavaFX) viven en el mismo proceso y se comunican por un bus de eventos interno (sin IPC).
- **Tres ventanas** — splash (arranque + chequeo de update), principal (home, login, settings) y consola (log en vivo del launcher y del juego).
- **Pipeline de lanzamiento** — descargas paralelas con reglas, assets y libs; Java por instancia que se autoinstala si falta; instaladores de Forge, NeoForge, Fabric, LegacyFabric y Quilt.
- **Instancias y modpacks** — instancias locales y del servidor (config remota `instances.json`), import/export de packs y argumentos JVM por instancia o servidor.
- **Datos cifrados** — cuentas en `.vdb` (AES-256-CBC) bajo `%APPDATA%\voxelite-launcher`; config, novedades y estado de servidores desde `api.imsanty.com`.
- **Auto-update** — compara las releases de GitHub, descarga el MSI nuevo, lo instala en segundo plano y relanza la versión nueva.
- **Extras** — Discord RPC, progreso en la taskbar, estado de servidores (SLP + API externa), feed RSS y modo mantenimiento remoto.

## 🛠️ Stack

| Capa | Tecnología |
|------|------------|
| Lenguaje | **Java 21** (todo el código) |
| Interfaz | **JavaFX 21** — ventanas nativas de Windows |
| Empaquetado | **jpackage + jlink** — runtime autocontenido, un solo instalador |
| Instalación | MSI per-user (sin admin) o EXE bundle |

No necesita Java, Visual C++ ni nada del sistema: el launcher trae su propio runtime.

## 📥 Instalación

1. Descargá el `.msi` o el `.exe` de la [última release](../../releases).
2. Ejecutá el instalador (el MSI es per-user: no pide admin).
3. Iniciá sesión con tu cuenta Microsoft y jugá.

Las actualizaciones llegan solas al arrancar: barra de progreso, instalación en segundo plano y relanzado automático.

## 🔨 Compilar desde el código

```bash
./gradlew run            # launcher en desarrollo
./gradlew build          # compila y corre los tests
./gradlew jpackageMsi    # instalador Windows (requiere WiX 3.14)
```

El toolchain JDK 21 se descarga solo; el runtime de distribución se arma con jlink (JavaFX + módulos de red/crypto necesarios para TLS).

## 📁 El repo

| Directorio | Qué contiene |
|------------|--------------|
| `core/` | Motor sin UI: lanzamiento, auth, descargas, config remota, base de datos, status de servidores |
| `app/` | UI JavaFX: paneles, consola, popups, Discord RPC, temas y empaquetado |
| `CHANGELOG.md` | Historial de versiones |

---

<div align="center">

[Changelog](CHANGELOG.md) · [Releases](../../releases)

Desarrollado por **SantiAgüero**

</div>