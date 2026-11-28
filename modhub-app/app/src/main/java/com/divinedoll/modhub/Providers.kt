package com.divinedoll.modhub

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Unifica Modrinth y CurseForge detrás de las mismas funciones. */
object Providers {
    suspend fun search(
        source: Source,
        query: String,
        type: ContentType,
        mc: String?,
        loader: Loader?,
        byDownloads: Boolean,
        offset: Int
    ): List<Project> = withContext(Dispatchers.Default) {
        when (source) {
            Source.MODRINTH -> Modrinth.search(query, type, mc, loader, byDownloads, offset)
            Source.CURSEFORGE -> CurseForge.search(query, type, mc, loader, byDownloads, offset)
        }
    }

    suspend fun versions(
        source: Source,
        projectId: String,
        mc: String?,
        loader: Loader?,
        type: ContentType
    ): List<FileVersion> = withContext(Dispatchers.Default) {
        when (source) {
            Source.MODRINTH -> Modrinth.versions(projectId, mc, loader, type)
            Source.CURSEFORGE -> CurseForge.versions(projectId, mc, loader, type)
        }
    }

    suspend fun project(source: Source, id: String): Project = withContext(Dispatchers.Default) {
        when (source) {
            Source.MODRINTH -> Modrinth.project(id)
            Source.CURSEFORGE -> CurseForge.project(id)
        }
    }
}

/** Busca la última versión del loader para rellenar el modpack automáticamente. */
object LoaderVersions {
    suspend fun latest(loader: Loader, mc: String): String? = runCatching {
        when (loader) {
            Loader.FABRIC -> {
                val a = JSONArray(Http.getString("https://meta.fabricmc.net/v2/versions/loader"))
                var found: String? = null
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    if (o.optBoolean("stable")) {
                        found = o.getString("version")
                        break
                    }
                }
                found
            }
            Loader.QUILT -> {
                val a = JSONArray(Http.getString("https://meta.quiltmc.org/v3/versions/loader"))
                a.getJSONObject(0).getString("version")
            }
            Loader.FORGE -> {
                val promos = JSONObject(
                    Http.getString("https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json")
                ).getJSONObject("promos")
                promos.optString("$mc-latest").ifBlank { null }
            }
            Loader.NEOFORGE -> null
        }
    }.getOrNull()
}
