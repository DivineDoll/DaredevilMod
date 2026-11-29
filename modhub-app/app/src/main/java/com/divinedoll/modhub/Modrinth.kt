package com.divinedoll.modhub

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object Modrinth {
    private const val BASE = "https://api.modrinth.com/v2"

    suspend fun search(
        query: String,
        type: ContentType,
        mc: String?,
        loader: Loader?,
        byDownloads: Boolean,
        offset: Int
    ): List<Project> {
        val facets = JSONArray().put(JSONArray().put("project_type:${type.modrinth}"))
        if (!mc.isNullOrBlank()) facets.put(JSONArray().put("versions:$mc"))
        if (loader != null && type.usesLoader) facets.put(JSONArray().put("categories:${loader.modrinth}"))

        val index = if (byDownloads) "downloads" else "relevance"
        val url = "$BASE/search?query=${enc(query)}&facets=${enc(facets.toString())}" +
            "&index=$index&limit=20&offset=$offset"

        val hits = JSONObject(Http.getString(url)).getJSONArray("hits")
        val out = ArrayList<Project>()
        for (i in 0 until hits.length()) {
            val h = hits.getJSONObject(i)
            val slug = h.optString("slug")
            out += Project(
                source = Source.MODRINTH,
                id = h.getString("project_id"),
                slug = slug,
                title = h.getString("title"),
                description = h.optString("description"),
                author = h.optString("author"),
                iconUrl = h.str("icon_url"),
                downloads = h.optLong("downloads"),
                type = type,
                url = "https://modrinth.com/${type.modrinth}/$slug"
            )
        }
        return out
    }

    suspend fun versions(
        projectId: String,
        mc: String?,
        loader: Loader?,
        type: ContentType
    ): List<FileVersion> {
        val params = ArrayList<String>()
        if (!mc.isNullOrBlank()) params += "game_versions=${enc(JSONArray().put(mc).toString())}"
        if (loader != null && type.usesLoader) params += "loaders=${enc(JSONArray().put(loader.modrinth).toString())}"
        val url = "$BASE/project/$projectId/version" +
            if (params.isEmpty()) "" else "?" + params.joinToString("&")

        val arr = JSONArray(Http.getString(url))
        val out = ArrayList<FileVersion>()
        for (i in 0 until arr.length()) {
            parseVersion(arr.getJSONObject(i), projectId)?.let { out += it }
        }
        return out
    }

    private fun parseVersion(v: JSONObject, projectId: String): FileVersion? {
        val files = v.optJSONArray("files") ?: return null
        if (files.length() == 0) return null
        var file = files.getJSONObject(0)
        for (i in 0 until files.length()) {
            val f = files.getJSONObject(i)
            if (f.optBoolean("primary")) {
                file = f
                break
            }
        }
        val hashes = file.optJSONObject("hashes")

        val required = ArrayList<String>()
        val deps = v.optJSONArray("dependencies")
        if (deps != null) {
            for (i in 0 until deps.length()) {
                val d = deps.getJSONObject(i)
                if (d.optString("dependency_type") == "required") {
                    d.str("project_id")?.let { required += it }
                }
            }
        }

        return FileVersion(
            source = Source.MODRINTH,
            projectId = projectId,
            versionId = v.getString("id"),
            name = v.optString("name"),
            versionNumber = v.optString("version_number"),
            gameVersions = strings(v.optJSONArray("game_versions")),
            loaders = strings(v.optJSONArray("loaders")),
            fileName = file.getString("filename"),
            downloadUrl = file.getString("url"),
            sha1 = hashes?.str("sha1"),
            sha512 = hashes?.str("sha512"),
            size = file.optLong("size"),
            requiredDeps = required
        )
    }

    suspend fun project(id: String): Project {
        val o = JSONObject(Http.getString("$BASE/project/$id"))
        val slug = o.optString("slug")
        return Project(
            source = Source.MODRINTH,
            id = o.getString("id"),
            slug = slug,
            title = o.getString("title"),
            description = o.optString("description"),
            author = "",
            iconUrl = o.str("icon_url"),
            downloads = o.optLong("downloads"),
            type = ContentType.MOD,
            url = "https://modrinth.com/mod/$slug"
        )
    }

    suspend fun gameVersions(): List<String> {
        val body = Http.getString("$BASE/tag/game_version")
        return withContext(Dispatchers.Default) {
            val arr = JSONArray(body)
            val out = ArrayList<String>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.optString("version_type") == "release") out += o.getString("version")
            }
            out
        }
    }

    /** Devuelve sha1 -> id del proyecto, para los archivos que Modrinth reconoce. */
    suspend fun identify(sha1s: List<String>): Map<String, String> {
        if (sha1s.isEmpty()) return emptyMap()
        val body = JSONObject().put("hashes", JSONArray(sha1s)).put("algorithm", "sha1").toString()
        val resp = JSONObject(Http.postJson("$BASE/version_files", body))
        val out = HashMap<String, String>()
        for (k in resp.keys()) out[k] = resp.getJSONObject(k).getString("project_id")
        return out
    }

    suspend fun projects(ids: List<String>): Map<String, Project> {
        val out = HashMap<String, Project>()
        for (chunk in ids.chunked(50)) {
            val arr = JSONArray(Http.getString("$BASE/projects?ids=${enc(JSONArray(chunk).toString())}"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val slug = o.optString("slug")
                out[o.getString("id")] = Project(
                    source = Source.MODRINTH,
                    id = o.getString("id"),
                    slug = slug,
                    title = o.getString("title"),
                    description = o.optString("description"),
                    author = "",
                    iconUrl = o.str("icon_url"),
                    downloads = o.optLong("downloads"),
                    type = ContentType.MOD,
                    url = "https://modrinth.com/mod/$slug"
                )
            }
        }
        return out
    }

    private fun strings(a: JSONArray?): List<String> {
        val out = ArrayList<String>()
        if (a != null) for (i in 0 until a.length()) out += a.getString(i)
        return out
    }
}
