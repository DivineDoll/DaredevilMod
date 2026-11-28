package com.divinedoll.modhub

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Guarda los modpacks del usuario en un JSON dentro de la app. */
class PackStore(private val file: File) {
    fun load(): List<Pack> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            val out = ArrayList<Pack>()
            for (i in 0 until arr.length()) out += Pack.fromJson(arr.getJSONObject(i))
            out as List<Pack>
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun save(packs: List<Pack>) {
        val arr = JSONArray()
        packs.forEach { arr.put(it.toJson()) }
        file.writeText(arr.toString())
    }
}

/** Guarda archivos en Descargas/NexMods/... usando MediaStore (no pide permisos). */
object Downloads {
    suspend fun save(
        ctx: Context,
        relativeDir: String,
        fileName: String,
        write: suspend (OutputStream) -> Unit
    ): Uri = withContext(Dispatchers.IO) {
        val resolver = ctx.contentResolver
        val rel = "${Environment.DIRECTORY_DOWNLOADS}/NexMods/$relativeDir/"

        // Si ya existía un archivo con ese nombre, se reemplaza.
        resolver.delete(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?",
            arrayOf(fileName, rel)
        )

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
            put(MediaStore.MediaColumns.RELATIVE_PATH, rel)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("No se pudo crear $fileName")

        try {
            val stream = resolver.openOutputStream(uri) ?: throw IOException("No se pudo abrir $fileName")
            stream.use { write(it) }
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }
}

/** Exporta un modpack en formato .mrpack (Modrinth), que importan la mayoría de launchers. */
object Exporter {
    suspend fun writeMrpack(pack: Pack, out: OutputStream) {
        val loader = pack.loaderEnum
        val files = JSONArray()
        val overrides = ArrayList<PackEntry>()

        for (e in pack.entries) {
            val folder = ContentType.valueOf(e.type).folder
            // Solo los archivos de Modrinth (con hashes) pueden ir como enlace;
            // el resto (CurseForge) se mete dentro del paquete.
            if (e.source == Source.MODRINTH.name && e.sha1 != null && e.sha512 != null) {
                files.put(
                    org.json.JSONObject()
                        .put("path", "$folder/${e.fileName}")
                        .put("hashes", org.json.JSONObject().put("sha1", e.sha1).put("sha512", e.sha512))
                        .put(
                            "env",
                            org.json.JSONObject()
                                .put("client", "required")
                                .put("server", if (folder == "mods") "optional" else "unsupported")
                        )
                        .put("downloads", JSONArray().put(e.downloadUrl))
                        .put("fileSize", e.size)
                )
            } else {
                overrides += e
            }
        }

        val index = org.json.JSONObject()
            .put("formatVersion", 1)
            .put("game", "minecraft")
            .put("versionId", "1.0.0")
            .put("name", pack.name)
            .put("summary", "Creado con NexMods")
            .put("files", files)
            .put(
                "dependencies",
                org.json.JSONObject()
                    .put("minecraft", pack.mcVersion)
                    .put(loader.mrpackKey, pack.loaderVersion)
            )

        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("modrinth.index.json"))
            zip.write(index.toString(2).toByteArray())
            zip.closeEntry()

            for (e in overrides) {
                val folder = ContentType.valueOf(e.type).folder
                zip.putNextEntry(ZipEntry("overrides/$folder/${e.fileName}"))
                Http.download(e.downloadUrl, zip)
                zip.closeEntry()
            }
        }
    }
}
