package com.divinedoll.modhub

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

enum class Source(val label: String) {
    MODRINTH("Modrinth"),
    CURSEFORGE("CurseForge")
}

enum class ContentType(
    val label: String,
    val modrinth: String,
    val cfClass: Int,
    val folder: String,
    val usesLoader: Boolean
) {
    MOD("Mods", "mod", 6, "mods", true),
    RESOURCEPACK("Texturas", "resourcepack", 12, "resourcepacks", false),
    SHADER("Shaders", "shader", 6552, "shaderpacks", false),
    MODPACK("Modpacks", "modpack", 4471, "modpacks", true)
}

enum class Loader(val label: String, val modrinth: String, val cf: Int, val mrpackKey: String) {
    FABRIC("Fabric", "fabric", 4, "fabric-loader"),
    FORGE("Forge", "forge", 1, "forge"),
    NEOFORGE("NeoForge", "neoforge", 6, "neoforge"),
    QUILT("Quilt", "quilt", 5, "quilt-loader")
}

/** Un proyecto (mod, textura, shader o modpack) de Modrinth o CurseForge. */
@Immutable
data class Project(
    val source: Source,
    val id: String,
    val slug: String,
    val title: String,
    val description: String,
    val author: String,
    val iconUrl: String?,
    val downloads: Long,
    val type: ContentType,
    val url: String
)

/** Un archivo descargable de un proyecto. */
@Immutable
data class FileVersion(
    val source: Source,
    val projectId: String,
    val versionId: String,
    val name: String,
    val versionNumber: String,
    val gameVersions: List<String>,
    val loaders: List<String>,
    val fileName: String,
    val downloadUrl: String,
    val sha1: String?,
    val sha512: String?,
    val size: Long,
    val requiredDeps: List<String>,
    /** true si el autor no permite descargarlo fuera de la web oficial (CurseForge). */
    val webOnly: Boolean = false
)

@Immutable
data class PackEntry(
    val source: String,
    val projectId: String,
    val title: String,
    val type: String,
    val fileName: String,
    val downloadUrl: String,
    val sha1: String?,
    val sha512: String?,
    val size: Long,
    val iconUrl: String?
) {
    fun toJson(): JSONObject = JSONObject()
        .put("source", source)
        .put("projectId", projectId)
        .put("title", title)
        .put("type", type)
        .put("fileName", fileName)
        .put("downloadUrl", downloadUrl)
        .put("sha1", sha1 ?: JSONObject.NULL)
        .put("sha512", sha512 ?: JSONObject.NULL)
        .put("size", size)
        .put("iconUrl", iconUrl ?: JSONObject.NULL)

    companion object {
        fun fromJson(o: JSONObject) = PackEntry(
            source = o.getString("source"),
            projectId = o.getString("projectId"),
            title = o.getString("title"),
            type = o.getString("type"),
            fileName = o.getString("fileName"),
            downloadUrl = o.getString("downloadUrl"),
            sha1 = o.str("sha1"),
            sha512 = o.str("sha512"),
            size = o.optLong("size"),
            iconUrl = o.str("iconUrl")
        )
    }
}

@Immutable
data class Pack(
    val id: String,
    val name: String,
    val mcVersion: String,
    val loader: String,
    val loaderVersion: String = "",
    val entries: List<PackEntry> = emptyList(),
    /** Archivo .mrpack original (si se importó), para conservar sus configuraciones. */
    val baseFile: String? = null,
    /** Archivos del .mrpack original que no son mods, texturas ni shaders (JSON). */
    val extraFiles: String = "[]"
) {
    val loaderEnum: Loader get() = Loader.valueOf(loader)

    fun toJson(): JSONObject {
        val arr = JSONArray()
        entries.forEach { arr.put(it.toJson()) }
        return JSONObject()
            .put("id", id)
            .put("name", name)
            .put("mcVersion", mcVersion)
            .put("loader", loader)
            .put("loaderVersion", loaderVersion)
            .put("entries", arr)
            .put("baseFile", baseFile ?: JSONObject.NULL)
            .put("extraFiles", extraFiles)
    }

    companion object {
        fun fromJson(o: JSONObject): Pack {
            val arr = o.optJSONArray("entries")
            val list = ArrayList<PackEntry>()
            if (arr != null) {
                for (i in 0 until arr.length()) list += PackEntry.fromJson(arr.getJSONObject(i))
            }
            return Pack(
                id = o.getString("id"),
                name = o.getString("name"),
                mcVersion = o.getString("mcVersion"),
                loader = o.getString("loader"),
                loaderVersion = o.optString("loaderVersion", ""),
                entries = list,
                baseFile = o.str("baseFile"),
                extraFiles = o.optString("extraFiles", "[]")
            )
        }
    }
}

/** Lee un texto de un JSON devolviendo null si falta, es null o está vacío. */
fun JSONObject.str(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

fun safeName(s: String): String =
    s.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "pack" }

fun formatCount(n: Long): String = when {
    n >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", n / 1_000_000.0)
    n >= 1_000 -> String.format(java.util.Locale.US, "%.1fK", n / 1_000.0)
    else -> n.toString()
}

fun formatSize(bytes: Long): String = when {
    bytes >= 1_048_576 -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024 -> String.format(java.util.Locale.US, "%.0f KB", bytes / 1_024.0)
    else -> "$bytes B"
}

/** Nombre bonito de un loader tal como lo dan las APIs ("fabric" → "Fabric"). */
fun prettyLoader(raw: String): String = when (raw.lowercase()) {
    "fabric" -> "Fabric"
    "quilt" -> "Quilt"
    "forge" -> "Forge"
    "neoforge" -> "NeoForge"
    "liteloader" -> "LiteLoader"
    "rift" -> "Rift"
    else -> raw.replaceFirstChar { it.uppercase() }
}
