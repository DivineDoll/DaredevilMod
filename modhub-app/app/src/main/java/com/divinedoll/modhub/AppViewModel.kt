package com.divinedoll.modhub

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class AppViewModel(private val app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("modhub", Context.MODE_PRIVATE)
    private val store = PackStore(File(app.filesDir, "packs.json"))

    /** Mensajes cortos para la barra inferior. */
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 16)

    private fun toast(text: String) {
        messages.tryEmit(text)
    }

    // ---------- Ajustes ----------

    var cfKey by mutableStateOf(prefs.getString("cf_key", "") ?: "")
        private set

    fun saveCfKey(key: String) {
        cfKey = key.trim()
        CurseForge.apiKey = cfKey
        prefs.edit().putString("cf_key", cfKey).apply()
        toast("API key guardada")
    }

    // ---------- Explorar ----------

    var query by mutableStateOf("")
    var source by mutableStateOf(Source.MODRINTH)
    var type by mutableStateOf(ContentType.MOD)
    var mc by mutableStateOf(prefs.getString("mc", "1.20.1") ?: "1.20.1")
    var loader by mutableStateOf<Loader?>(Loader.FABRIC)
    var sortDownloads by mutableStateOf(true)

    var results by mutableStateOf<List<Project>>(emptyList())
    var loading by mutableStateOf(false)
    var canLoadMore by mutableStateOf(false)
    var searched by mutableStateOf(false)

    var gameVersions by mutableStateOf(
        listOf("1.21.4", "1.21.1", "1.20.6", "1.20.4", "1.20.1", "1.19.4", "1.19.2", "1.18.2", "1.16.5", "1.12.2")
    )

    private var searchJob: Job? = null
    private var saveJob: Job? = null

    init {
        CurseForge.apiKey = cfKey
        viewModelScope.launch {
            runCatching { Modrinth.gameVersions() }.onSuccess { if (it.isNotEmpty()) gameVersions = it }
        }
    }

    fun setVersion(v: String) {
        mc = v
        prefs.edit().putString("mc", v).apply()
        search()
    }

    fun search(reset: Boolean = true) {
        searchJob?.cancel()
        searched = true
        searchJob = viewModelScope.launch {
            loading = true
            try {
                val offset = if (reset) 0 else results.size
                val r = Providers.search(
                    source, query.trim(), type, mc.ifBlank { null }, loader, sortDownloads, offset
                )
                results = if (reset) r else results + r
                canLoadMore = r.size >= 20
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (reset) results = emptyList()
                canLoadMore = false
                toast(e.message ?: "Error de red")
            } finally {
                loading = false
            }
        }
    }

    // ---------- Detalle ----------

    var detail by mutableStateOf<Project?>(null)
        private set
    var versions by mutableStateOf<List<FileVersion>>(emptyList())
        private set
    var versionsLoading by mutableStateOf(false)
        private set

    fun openDetail(p: Project) {
        detail = p
        versions = emptyList()
        val loaderFilter = loader
        viewModelScope.launch {
            versionsLoading = true
            try {
                versions = Providers.versions(p.source, p.id, mc.ifBlank { null }, loaderFilter, p.type)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(e.message ?: "Error de red")
            } finally {
                versionsLoading = false
            }
        }
    }

    fun closeDetail() {
        detail = null
    }

    // ---------- Descargas ----------

    /** Texto del progreso mientras se descarga algo; null si no hay nada en curso. */
    var busy by mutableStateOf<String?>(null)
        private set

    fun downloadVersion(p: Project, v: FileVersion) {
        if (busy != null) return
        viewModelScope.launch {
            busy = "Descargando ${v.fileName}…"
            try {
                Downloads.save(app, p.type.folder, v.fileName) { Http.download(v.downloadUrl, it) }
                toast("Guardado en Descargas/NexMods/${p.type.folder}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("No se pudo descargar: ${e.message}")
            } finally {
                busy = null
            }
        }
    }

    // ---------- Modpacks ----------

    var packs by mutableStateOf(store.load())
        private set
    var openPackId by mutableStateOf<String?>(null)

    private fun persist(newPacks: List<Pack>) {
        packs = newPacks
        // Se guarda en segundo plano y esperando un momento, para no trabar al escribir.
        saveJob?.cancel()
        saveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(300)
            store.save(newPacks)
        }
    }

    private fun updatePack(id: String, change: (Pack) -> Pack) {
        persist(packs.map { if (it.id == id) change(it) else it })
    }

    fun createPack(name: String, mcVersion: String, loader: Loader) {
        viewModelScope.launch {
            val loaderVersion = LoaderVersions.latest(loader, mcVersion) ?: ""
            val pack = Pack(
                id = UUID.randomUUID().toString(),
                name = name.trim().ifBlank { "Mi modpack" },
                mcVersion = mcVersion,
                loader = loader.name,
                loaderVersion = loaderVersion
            )
            persist(packs + pack)
            openPackId = pack.id
            if (loaderVersion.isBlank()) toast("Escribe la versión del loader para poder exportar")
        }
    }

    fun deletePack(id: String) {
        persist(packs.filterNot { it.id == id })
        if (openPackId == id) openPackId = null
    }

    fun setLoaderVersion(id: String, value: String) {
        updatePack(id) { it.copy(loaderVersion = value.trim()) }
    }

    fun removeEntry(packId: String, entry: PackEntry) {
        updatePack(packId) { p ->
            p.copy(entries = p.entries.filterNot { it.source == entry.source && it.projectId == entry.projectId })
        }
    }

    fun addToPack(packId: String, project: Project, version: FileVersion) {
        if (busy != null) return
        val pack = packs.firstOrNull { it.id == packId } ?: return
        if (project.type == ContentType.MODPACK) {
            toast("Un modpack no se puede añadir dentro de otro")
            return
        }
        if (project.type == ContentType.MOD && pack.mcVersion !in version.gameVersions) {
            toast("Esa versión no es para Minecraft ${pack.mcVersion}")
            return
        }
        viewModelScope.launch {
            busy = "Añadiendo ${project.title}…"
            try {
                val added = ArrayList<PackEntry>()
                collect(pack, project, version, 0, HashSet(), added)

                // Si ya estaba el mismo proyecto, se reemplaza por la versión nueva.
                updatePack(packId) { p ->
                    val kept = p.entries.filterNot { old ->
                        added.any { it.source == old.source && it.projectId == old.projectId }
                    }
                    p.copy(entries = kept + added)
                }
                val deps = added.size - 1
                toast(
                    if (deps > 0) "Añadido ${project.title} y $deps dependencia(s)"
                    else "Añadido ${project.title} a ${pack.name}"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("No se pudo añadir: ${e.message}")
            } finally {
                busy = null
            }
        }
    }

    /** Añade el archivo y busca sus dependencias obligatorias (hasta 3 niveles). */
    private suspend fun collect(
        pack: Pack,
        project: Project,
        version: FileVersion,
        depth: Int,
        seen: MutableSet<String>,
        out: MutableList<PackEntry>
    ) {
        if (!seen.add("${project.source}:${project.id}")) return
        out += PackEntry(
            source = project.source.name,
            projectId = project.id,
            title = project.title,
            type = project.type.name,
            fileName = version.fileName,
            downloadUrl = version.downloadUrl,
            sha1 = version.sha1,
            sha512 = version.sha512,
            size = version.size,
            iconUrl = project.iconUrl
        )
        if (depth >= 3) return

        for (depId in version.requiredDeps) {
            val already = pack.entries.any { it.source == project.source.name && it.projectId == depId }
            if (already || "${project.source}:$depId" in seen) continue
            val info = runCatching { Providers.project(project.source, depId) }.getOrNull() ?: continue
            val depVersion = runCatching {
                Providers.versions(project.source, depId, pack.mcVersion, pack.loaderEnum, ContentType.MOD)
                    .firstOrNull()
            }.getOrNull() ?: continue
            collect(pack, info, depVersion, depth + 1, seen, out)
        }
    }

    fun downloadPack(pack: Pack) {
        if (busy != null) return
        if (pack.entries.isEmpty()) {
            toast("El modpack está vacío")
            return
        }
        viewModelScope.launch {
            var failed = 0
            try {
                pack.entries.forEachIndexed { i, e ->
                    busy = "Descargando ${i + 1}/${pack.entries.size}: ${e.fileName}"
                    try {
                        val folder = ContentType.valueOf(e.type).folder
                        Downloads.save(app, "${safeName(pack.name)}/$folder", e.fileName) {
                            Http.download(e.downloadUrl, it)
                        }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        failed++
                    }
                }
                val ok = pack.entries.size - failed
                toast(
                    if (failed == 0) "Listo: $ok archivos en Descargas/NexMods/${safeName(pack.name)}"
                    else "Descargados $ok, fallaron $failed (algunos mods no permiten descarga externa)"
                )
            } finally {
                busy = null
            }
        }
    }

    fun exportPack(pack: Pack) {
        if (busy != null) return
        if (pack.entries.isEmpty()) {
            toast("El modpack está vacío")
            return
        }
        if (pack.loaderVersion.isBlank()) {
            toast("Escribe la versión del loader para poder exportar")
            return
        }
        viewModelScope.launch {
            busy = "Creando ${safeName(pack.name)}.mrpack…"
            try {
                Downloads.save(app, "Exports", "${safeName(pack.name)}.mrpack") { Exporter.writeMrpack(pack, it) }
                toast("Exportado en Descargas/NexMods/Exports")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("No se pudo exportar: ${e.message}")
            } finally {
                busy = null
            }
        }
    }
}
