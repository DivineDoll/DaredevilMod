package com.divinedoll.modhub

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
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

/** Carpeta donde se guardan los .mrpack importados (para conservar sus configs al exportar). */
fun importsDir(ctx: Context): File = File(ctx.filesDir, "imports").apply { mkdirs() }

/** Importa un .mrpack (Modrinth) como un modpack editable. */
object Importer {
    fun read(ctx: Context, uri: Uri): Pack {
        val id = UUID.randomUUID().toString()
        val dest = File(importsDir(ctx), "$id.mrpack")
        try {
            val input = ctx.contentResolver.openInputStream(uri)
                ?: throw IOException("No se pudo abrir el archivo")
            input.use { src -> dest.outputStream().use { src.copyTo(it, 64 * 1024) } }

            val indexText = ZipFile(dest).use { zip ->
                val e = zip.getEntry("modrinth.index.json")
                    ?: throw IOException("No es un .mrpack válido (falta modrinth.index.json)")
                zip.getInputStream(e).bufferedReader().use { it.readText() }
            }

            val index = JSONObject(indexText)
            val deps = index.optJSONObject("dependencies") ?: JSONObject()
            val mc = deps.optString("minecraft")
            if (mc.isBlank()) throw IOException("El modpack no indica la versión de Minecraft")

            var loader = Loader.FABRIC
            var loaderVersion = ""
            for (l in Loader.values()) {
                if (deps.has(l.mrpackKey)) {
                    loader = l
                    loaderVersion = deps.optString(l.mrpackKey)
                    break
                }
            }

            val files = index.optJSONArray("files") ?: JSONArray()
            val entries = ArrayList<PackEntry>()
            val extra = JSONArray()
            for (i in 0 until files.length()) {
                val f = files.getJSONObject(i)
                val path = f.getString("path")
                val folder = path.substringBefore('/', "")
                val type = ContentType.values().firstOrNull { it.folder == folder && it != ContentType.MODPACK }
                val download = f.optJSONArray("downloads")?.optString(0).orEmpty()
                // Lo que no es mod, textura o shader en su carpeta se conserva tal cual.
                if (type == null || path.count { it == '/' } != 1 || download.isBlank()) {
                    extra.put(f)
                    continue
                }
                val fileName = path.substringAfter('/')
                val hashes = f.optJSONObject("hashes")
                val sha1 = hashes?.str("sha1")
                entries += PackEntry(
                    source = Source.MODRINTH.name,
                    projectId = "file:" + (sha1 ?: fileName),
                    title = fileName.substringBeforeLast('.'),
                    type = type.name,
                    fileName = fileName,
                    downloadUrl = download,
                    sha1 = sha1,
                    sha512 = hashes?.str("sha512"),
                    size = f.optLong("fileSize"),
                    iconUrl = null
                )
            }

            return Pack(
                id = id,
                name = index.optString("name").ifBlank { "Modpack importado" },
                mcVersion = mc,
                loader = loader.name,
                loaderVersion = loaderVersion,
                entries = entries,
                baseFile = dest.name,
                extraFiles = extra.toString()
            )
        } catch (e: ZipException) {
            dest.delete()
            throw IOException("El archivo no es un .mrpack válido")
        } catch (e: Exception) {
            dest.delete()
            throw e
        }
    }

    /** Reconoce los mods por su hash en Modrinth para poner nombre e ícono (si falla, se deja como está). */
    suspend fun enrich(entries: List<PackEntry>): List<PackEntry> = runCatching {
        val byHash = Modrinth.identify(entries.mapNotNull { it.sha1 })
        val projects = Modrinth.projects(byHash.values.distinct())
        entries.map { e ->
            val pid = e.sha1?.let { byHash[it] }
            val pr = pid?.let { projects[it] }
            if (pid != null) e.copy(projectId = pid, title = pr?.title ?: e.title, iconUrl = pr?.iconUrl) else e
        }
    }.getOrDefault(entries)
}

/** Exporta un modpack en formato .mrpack (Modrinth), que importan la mayoría de launchers. */
object Exporter {
    suspend fun writeMrpack(ctx: Context, pack: Pack, out: OutputStream) {
        val loader = pack.loaderEnum
        val files = JSONArray()
        val overrides = ArrayList<PackEntry>()

        for (e in pack.entries) {
            val folder = ContentType.valueOf(e.type).folder
            // Solo los archivos de Modrinth (con hashes) pueden ir como enlace;
            // el resto (CurseForge) se mete dentro del paquete.
            if (e.source == Source.MODRINTH.name && e.sha1 != null && e.sha512 != null) {
                files.put(
                    JSONObject()
                        .put("path", "$folder/${e.fileName}")
                        .put("hashes", JSONObject().put("sha1", e.sha1).put("sha512", e.sha512))
                        .put(
                            "env",
                            JSONObject()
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

        // Archivos del modpack original que no son mods/texturas/shaders.
        val extra = JSONArray(pack.extraFiles)
        for (i in 0 until extra.length()) files.put(extra.getJSONObject(i))

        val index = JSONObject()
            .put("formatVersion", 1)
            .put("game", "minecraft")
            .put("versionId", "1.0.0")
            .put("name", pack.name)
            .put("summary", "Creado con NexMods")
            .put("files", files)
            .put(
                "dependencies",
                JSONObject()
                    .put("minecraft", pack.mcVersion)
                    .put(loader.mrpackKey, pack.loaderVersion)
            )

        val written = HashSet<String>()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("modrinth.index.json"))
            zip.write(index.toString(2).toByteArray())
            zip.closeEntry()
            written += "modrinth.index.json"

            for (e in overrides) {
                val folder = ContentType.valueOf(e.type).folder
                val name = "overrides/$folder/${e.fileName}"
                if (!written.add(name)) continue
                zip.putNextEntry(ZipEntry(name))
                Http.download(e.downloadUrl, zip)
                zip.closeEntry()
            }

            // Configuraciones y demás archivos del modpack importado.
            val base = pack.baseFile?.let { File(importsDir(ctx), it) }
            if (base != null && base.exists()) {
                ZipFile(base).use { zf ->
                    val en = zf.entries()
                    while (en.hasMoreElements()) {
                        val ze = en.nextElement()
                        val n = ze.name
                        if (ze.isDirectory) continue
                        val isOverride = n.startsWith("overrides/") ||
                            n.startsWith("client-overrides/") ||
                            n.startsWith("server-overrides/")
                        if (!isOverride || !written.add(n)) continue
                        zip.putNextEntry(ZipEntry(n))
                        zf.getInputStream(ze).use { it.copyTo(zip, 64 * 1024) }
                        zip.closeEntry()
                    }
                }
            }
        }
    }
}
