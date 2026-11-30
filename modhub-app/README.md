# NexMods

App de Android para buscar y descargar mods, texturas, shaders y modpacks de **Modrinth** y **CurseForge**, y para armar, importar y exportar modpacks (`.mrpack`).

## Qué hace
- Busca en Modrinth, CurseForge o en ambos a la vez.
- Muestra el loader (Fabric, Forge, NeoForge, Quilt) de cada versión.
- Crea modpacks, los renombra, les añade mods (avisa de las dependencias) e importa `.mrpack` existentes.
- Descarga a `Descargas/NexMods` y exporta a `.mrpack`.

## API key de CurseForge
La API de CurseForge exige una key en cada petición (cabecera `x-api-key`). La app trae una integrada en `CurseForge.kt` (`DEFAULT_KEY`) para que funcione sin configurar nada. Si se agota su límite o se revoca, cada usuario puede poner la suya en **Ajustes** o cambiarla en el código. Se consigue gratis en https://console.curseforge.com.

Modrinth no necesita key.

## Compilar
GitHub Actions (workflow `app`) genera el APK como artifact `modhub-apk` en cada push a `modhub-app/**`.
