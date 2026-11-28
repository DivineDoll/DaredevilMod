# NexMods

App de Android para buscar y descargar mods, texturas, shaders y modpacks de
**Modrinth** y **CurseForge**, y armar tus propios modpacks.

## Qué hace

- **Explorar:** busca en Modrinth o CurseForge, filtrando por tipo (mods, texturas,
  shaders, modpacks), versión de Minecraft y loader (Fabric, Forge, NeoForge, Quilt).
- **Descargar:** guarda el archivo en `Descargas/NexMods/<tipo>/`.
- **Modpacks:** crea packs, añade archivos con el botón `+` (añade también las
  dependencias obligatorias), descarga todo el pack o expórtalo como `.mrpack`.
- **Ajustes:** API key de CurseForge (Modrinth no necesita nada).

## CurseForge

Necesita una API key gratuita de https://console.curseforge.com. Se escribe en la
pestaña Ajustes y se guarda solo en el teléfono (no va en el repositorio).
Algunos autores no permiten descargas fuera de CurseForge: esos archivos pueden fallar.

## Compilar

GitHub Actions lo hace solo con el workflow `app` al subir cambios dentro de
`modhub-app/`. El APK sale en Artifacts, con el nombre `modhub-apk`.

Para compilar en local: `cd modhub-app && gradle assembleDebug`
(Java 17, Gradle 8.9 y Android SDK 34).
