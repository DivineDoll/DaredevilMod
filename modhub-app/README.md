# NexMods

Tu centro de mods para Minecraft, directo en el teléfono: encuentra, descarga y
arma modpacks con contenido de **Modrinth** y **CurseForge**.

## Qué puedes hacer

- **Explorar:** mods, texturas, shaders y modpacks, filtrando por versión de
  Minecraft y por loader (Fabric, Forge, NeoForge, Quilt).
- **Descargar:** cada archivo se guarda en `Descargas/NexMods/<tipo>/`.
- **Armar modpacks:** añade archivos con el botón `+` (las dependencias obligatorias
  se agregan solas), descarga el pack completo o expórtalo como `.mrpack`.
- **Ajustes:** aquí va tu API key de CurseForge; Modrinth no necesita nada.

## CurseForge

Hace falta una API key gratuita de https://console.curseforge.com. Se escribe en
Ajustes y se guarda solo en el teléfono (no va en el repositorio). Algunos autores
no permiten descargas fuera de CurseForge, y esos archivos pueden fallar.

## Compilar

El workflow `app` de GitHub Actions compila el APK optimizado (release) al subir
cambios dentro de `modhub-app/`. Sale en Artifacts como `modhub-apk`.

En local: `cd modhub-app && gradle assembleRelease` (Java 17, Gradle 8.9, Android SDK 34).
