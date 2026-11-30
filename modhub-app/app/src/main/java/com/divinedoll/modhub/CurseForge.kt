package com.divinedoll.modhub

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Cliente de la API de CurseForge. Necesita una API key gratuita
 * (https://console.curseforge.com) que el usuario escribe en Ajustes.
 */
object CurseForge {
    private const val BASE = "https://api.curseforge.com/v1"
    private const val MINECRAFT = 432

    /** Key integrada para que la app funcione sin configurar nada. Se puede cambiar en Ajustes. */
    const val DEFAULT_KEY = "\$2a\$10\$bL4bIL5pUWqfcO7KQtnMReakwtfHbNKh6v1uTpKlzhwoueEJQnPnm"

    var apiKey: String = DEFAULT_KEY

    private fun headers() = mapOf("x-api-key" to apiKey, "Accept" to "application/json")

    /** GET con la key; si CurseForge la rechaza, explica qué hacer. */
    private suspend fun get(url: String): String {
        if (apiKey.isBlank()) throw IOException("Falta la API key de CurseForge. Ponla en Ajustes.")
        return try {
            Http.getString(url, headers())
        } catch (e: IOException) {
            val m = e.message.orEmpty()
            if (m.startsWith("HTTP 401") || m.startsWith("HTTP 403")) {
                throw IOException("CurseForge rechazó la API key ($m). Revísala en Ajustes y pulsa «Probar key».")
            }
            throw e
        }
    }

    /** Comprueba la key con una petición mínima y devuelve un texto para mostrar. */
    suspend fun test(): String {
        if (apiKey.isBlank()) return "Escribe tu API key primero."
        return try {
            get("$BASE/games/$MINECRAFT")
            "✔ La key funciona."
        } catch (e: Exception) {
            "✖ ${e.message}"
        }
    }

    suspend fun search(
        query: String,
        type: ContentType,
        mc: String?,
        loader: Loader?,
        byDownloads: Boolean,
        offset: Int
    ): List<Project> {
        val sb = StringBuilder(
            "$BASE/mods/search?gameId=$MINECRAFT&classId=${type.cfClass}" +
                "&pageSize=20&index=$offset&sortOrder=desc&sortField=${if (byDownloads) 6 else 2}"
        )
        if (query.isNotBlank()) sb.append("&searchFilter=").append(enc(query))
        if (!mc.isNullOrBlank()) sb.append("&gameVersion=").append(enc(mc))
        if (loader != null && type.usesLoader) sb.append("&modLoaderType=").append(loader.cf)

        val data = JSONObject(get(sb.toString())).getJSONArray("data")
        val out = ArrayList<Project>()
        for (i in 0 until data.length()) out += toProject(data.getJSONObject(i), type)
        return out
    }

    suspend fun versions(
        projectId: String,
        mc: String?,
        loader: Loader?,
        type: ContentType
    ): List<FileVersion> {
        val sb = StringBuilder("$BASE/mods/$projectId/files?pageSize=50")
        if (!mc.isNullOrBlank()) {
            sb.append("&gameVersion=").append(enc(mc))
            if (loader != null && type.usesLoader) sb.append("&modLoaderType=").append(loader.cf)
        }

        val data = JSONObject(get(sb.toString())).getJSONArray("data")
        val out = ArrayList<FileVersion>()
        for (i in 0 until data.length()) {
            val f = data.getJSONObject(i)
            val id = f.getLong("id")
            val fileName = f.getString("fileName")

            // Si el autor no permite descargas fuera de CurseForge, la API no da enlace:
            // en ese caso el archivo solo se puede bajar desde su página.
            val url = f.str("downloadUrl")

            val mcs = ArrayList<String>()
            val loaders = ArrayList<String>()
            val gv = f.optJSONArray("gameVersions")
            if (gv != null) {
                for (j in 0 until gv.length()) {
                    val s = gv.getString(j)
                    if (s.firstOrNull()?.isDigit() == true) mcs += s else loaders += s
                }
            }

            var sha1: String? = null
            val hashes = f.optJSONArray("hashes")
            if (hashes != null) {
                for (j in 0 until hashes.length()) {
                    val h = hashes.getJSONObject(j)
                    if (h.optInt("algo") == 1) sha1 = h.str("value")
                }
            }

            val required = ArrayList<String>()
            val deps = f.optJSONArray("dependencies")
            if (deps != null) {
                for (j in 0 until deps.length()) {
                    val d = deps.getJSONObject(j)
                    if (d.optInt("relationType") == 3) required += d.getLong("modId").toString()
                }
            }

            out += FileVersion(
                source = Source.CURSEFORGE,
                projectId = projectId,
                versionId = id.toString(),
                name = f.optString("displayName", fileName),
                versionNumber = fileName,
                gameVersions = mcs,
                loaders = loaders,
                fileName = fileName,
                downloadUrl = url ?: "",
                sha1 = sha1,
                sha512 = null,
                size = f.optLong("fileLength"),
                requiredDeps = required,
                webOnly = url == null
            )
        }
        return out
    }

    suspend fun project(id: String): Project {
        val o = JSONObject(get("$BASE/mods/$id")).getJSONObject("data")
        return toProject(o, ContentType.MOD)
    }

    private fun toProject(o: JSONObject, type: ContentType): Project {
        val authors: JSONArray? = o.optJSONArray("authors")
        val author = if (authors != null && authors.length() > 0) {
            authors.getJSONObject(0).optString("name")
        } else ""
        val logo = o.optJSONObject("logo")
        return Project(
            source = Source.CURSEFORGE,
            id = o.getLong("id").toString(),
            slug = o.optString("slug"),
            title = o.getString("name"),
            description = o.optString("summary"),
            author = author,
            iconUrl = logo?.str("thumbnailUrl"),
            downloads = o.optLong("downloadCount"),
            type = type,
            url = o.optJSONObject("links")?.str("websiteUrl") ?: "https://www.curseforge.com/minecraft"
        )
    }
}
