package com.divinedoll.modhub

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    var cfKey by mutableStateOf(
        (prefs.getString("cf_key", "") ?: "").ifBlank { CurseForge.DEFAULT_KEY }
    )
        private set

    var cfTestResult by mutableStateOf<String?>(null)
        private set

    /** Guarda la key quitando espacios, saltos de línea y comillas que se cuelan al pegar. */
    fun saveCfKey(key: String, silent: Boolean = false) {
        val clean = key.filter { !it.isWhitespace() && it != '"' && it != '\'' }
        // Si se deja vacía o igual a la integrada, se vuelve a usar la integrada.
        val custom = clean.isNotBlank() && clean != CurseForge.DEFAULT_KEY
        cfKey = if (custom) clean else CurseForge.DEFAULT_KEY
        CurseForge.apiKey = cfKey
        prefs.edit().putString("cf_key", if (custom) clean else "").apply()
        if (!silent) toast("API key guardada")
    }

    fun testCfKey(key: String) {
        saveCfKey(key, silent = true)
        viewModelScope.launch {
            cfTestResult = "Probando…"
            cfTestResult = CurseForge.test()
        }
    }

    // ---------- Explorar ----------

    var query by mutableStateOf("")
    var source by mutableStateOf(Source.MODRINTH)

    /** Si es true se busca en Modrinth y CurseForge a la vez. */
    var both by mutableStateOf(false)
    var type by mutableStateOf(ContentType.MOD)

    /** Versión de Minecraft; vacío = cualquiera. */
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
    private val offsets = HashMap<Source, Int>()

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

    fun clearFilters() {
        mc = ""
        loader = null
        prefs.edit().putString("mc", "").apply()
        search()
    }

    fun search(reset: Boolean = true) {
        searchJob?.cancel()
        searched = true
        searchJob = viewModelScope.launch {
            loading = true
            try {
                if (reset) offsets.clear()
                val sources = if (both) listOf(Source.MODRINTH, Source.CURSEFORGE) else listOf(source)
                val text = query.trim()
                // Con texto se ordena por relevancia, para que salga primero lo que escribiste.
                val byDownloads = sortDownloads && text.isEmpty()
                val mcFilter = mc.ifBlank { null }

                val outcomes = coroutineScope {
                    sources.map { s ->
                        async {
                            s to runCatching {
                                Providers.search(s, text, type, mcFilter, loader, byDownloads, offsets[s] ?: 0)
                            }
                        }
                    }.awaitAll()
                }

                val errors = ArrayList<String>()
                val batches = ArrayList<List<Project>>()
                var more = false
                for ((s, res) in outcomes) {
                    val list = res.getOrNull()
                    if (list == null) {
                        val msg = res.exceptionOrNull()?.message ?: "Error de red"
                        errors += if (both) "${s.label}: $msg" else msg
                        continue
                    }
                    offsets[s] = (offsets[s] ?: 0) + list.size
                    if (list.size >= 20) more = true
                    batches += list
                }

                // Intercala los resultados de cada sitio; en "Ambos" quita los repetidos por nombre.
                val seen = HashSet<String>()
                if (!reset) results.forEach { seen += it.title.lowercase() }
                val merged = ArrayList<Project>()
                val longest = batches.maxOfOrNull { it.size } ?: 0
                for (i in 0 until longest) {
                    for (b in batches) {
                        val p = b.getOrNull(i) ?: continue
                        if (!both || seen.add(p.title.lowercase())) merged += p
                    }
                }

                results = if (reset) merged else results + merged
                canLoadMore = more
                if (errors.isNotEmpty()) toast(errors.first())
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

    /** true cuando se están mostrando todas las versiones, sin filtro de Minecraft ni loader. */
    var versionsAll by mutableStateOf(false)
        private set

    fun openDetail(p: Project) {
        detail = p
        loadVersions(false)
    }

    fun loadVersions(all: Boolean) {
        val p = detail ?: return
        versionsAll = all
        versions = emptyList()
        val mcFilter = if (all) null else mc.ifBlank { null }
        val loaderFilter = if (all) null else loader
        viewModelScope.launch {
            versionsLoading = true
            try {
                versions = Providers.versions(p.source, p.id, mcFilter, loaderFilter, p.type)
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
        if (v.webOnly || v.downloadUrl.isBlank()) {
            toast("Ese archivo solo se puede bajar desde la web de CurseForge")
            return
        }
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

    /** Modpack al que se están añadiendo mods desde Explorar (null = ninguno). */
    var targetPackId by mutableStateOf<String?>(null)
        private set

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

    /** Abre Explorar con los filtros de este modpack para ir añadiéndole mods. */
    fun startAdding(pack: Pack) {
        targetPackId = pack.id
        mc = pack.mcVersion
        loader = pack.loaderEnum
        type = ContentType.MOD
        closeDetail()
        search()
    }

    fun stopAdding() {
        targetPackId = null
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

    fun importMrpack(uri: Uri) {
        if (busy != null) return
        viewModelScope.launch {
            busy = "Importando modpack…"
            try {
                val raw = withContext(Dispatchers.IO) { Importer.read(app, uri) }
                val pack = raw.copy(entries = Importer.enrich(raw.entries))
                persist(packs + pack)
                openPackId = pack.id
                toast("Importado «${pack.name}» con ${pack.entries.size} archivos")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("No se pudo importar: ${e.message}")
            } finally {
                busy = null
            }
        }
    }

    fun deletePack(id: String) {
        packs.firstOrNull { it.id == id }?.baseFile?.let { File(importsDir(app), it).delete() }
        persist(packs.filterNot { it.id == id })
        if (openPackId == id) openPackId = null
        if (targetPackId == id) targetPackId = null
    }

    fun renamePack(id: String, name: String) {
        val n = name.trim()
        if (n.isNotBlank()) updatePack(id) { it.copy(name = n) }
    }

    fun setLoaderVersion(id: String, value: String) {
        updatePack(id) { it.copy(loaderVersion = value.trim()) }
    }

    fun removeEntry(packId: String, entry: PackEntry) {
        updatePack(packId) { p ->
            p.copy(entries = p.entries.filterNot { it.source == entry.source && it.projectId == entry.projectId })
        }
    }

    /** Añadido pendiente de confirmar porque el mod necesita dependencias. */
    class PendingAdd(
        val packId: String,
        val project: Project,
        val version: FileVersion,
        val deps: List<Pair<Project, FileVersion>>,
        val missing: List<String>
    )

    var pending by mutableStateOf<PendingAdd?>(null)
        private set

    /** Mods añadidos en esta sesión (para marcarlos como nuevos), con clave "fuente:id". */
    var recentlyAdded by mutableStateOf<Set<String>>(emptySet())
        private set

    fun isInPack(packId: String?, project: Project): Boolean =
        packs.firstOrNull { it.id == packId }?.entries
            ?.any { it.source == project.source.name && it.projectId == project.id } == true

    fun cancelPending() {
        pending = null
    }

    fun confirmPending(withDeps: Boolean) {
        val p = pending ?: return
        pending = null
        commit(p.packId, listOf(p.project to p.version) + if (withDeps) p.deps else emptyList(), p.missing, withDeps)
    }

    fun addToPack(packId: String, project: Project, version: FileVersion) {
        if (busy != null) return
        val pack = packs.firstOrNull { it.id == packId } ?: return
        if (project.type == ContentType.MODPACK) {
            toast("Un modpack no se puede añadir dentro de otro")
            return
        }
        if (version.webOnly || version.downloadUrl.isBlank()) {
            toast("Ese archivo solo se puede bajar desde la web de CurseForge")
            return
        }
        if (project.type == ContentType.MOD && pack.mcVersion !in version.gameVersions) {
            toast("Esa versión no es para Minecraft ${pack.mcVersion}")
            return
        }
        viewModelScope.launch {
            busy = "Buscando dependencias de ${project.title}…"
            try {
                val deps = ArrayList<Pair<Project, FileVersion>>()
                val missing = ArrayList<String>()
                resolveDeps(pack, project, version, 0, hashSetOf("${project.source}:${project.id}"), deps, missing)
                if (deps.isEmpty() && missing.isEmpty()) {
                    commit(packId, listOf(project to version), emptyList(), false)
                } else {
                    pending = PendingAdd(packId, project, version, deps, missing)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("No se pudo añadir: ${e.message}")
            } finally {
                busy = null
            }
        }
    }

    private fun commit(
        packId: String,
        items: List<Pair<Project, FileVersion>>,
        missing: List<String>,
        withDeps: Boolean
    ) {
        val pack = packs.firstOrNull { it.id == packId } ?: return
        val added = items.map { (p, v) ->
            PackEntry(
                source = p.source.name,
                projectId = p.id,
                title = p.title,
                type = p.type.name,
                fileName = v.fileName,
                downloadUrl = v.downloadUrl,
                sha1 = v.sha1,
                sha512 = v.sha512,
                size = v.size,
                iconUrl = p.iconUrl
            )
        }
        // Si ya estaba el mismo proyecto, se reemplaza por la versión nueva.
        updatePack(packId) { cur ->
            val kept = cur.entries.filterNot { old ->
                added.any { it.source == old.source && it.projectId == old.projectId }
            }
            cur.copy(entries = kept + added)
        }
        recentlyAdded = recentlyAdded + added.map { "${it.source}:${it.projectId}" }
        var msg = "Añadido a ${pack.name}: " + added.joinToString { it.title }
        if (missing.isNotEmpty() && withDeps) msg += ". Sin descarga directa: ${missing.joinToString()}"
        toast(msg)
    }

    /** Busca las dependencias obligatorias que aún no están en el modpack (hasta 3 niveles). */
    private suspend fun resolveDeps(
        pack: Pack,
        project: Project,
        version: FileVersion,
        depth: Int,
        seen: MutableSet<String>,
        out: MutableList<Pair<Project, FileVersion>>,
        missing: MutableList<String>
    ) {
        if (depth >= 3) return
        for (depId in version.requiredDeps) {
            val key = "${project.source}:$depId"
            val already = pack.entries.any { it.source == project.source.name && it.projectId == depId }
            if (already || !seen.add(key)) continue
            val info = runCatching { Providers.project(project.source, depId) }.getOrNull() ?: continue
            val depVersion = runCatching {
                Providers.versions(project.source, depId, pack.mcVersion, pack.loaderEnum, ContentType.MOD)
                    .firstOrNull()
            }.getOrNull()
            if (depVersion == null || depVersion.webOnly || depVersion.downloadUrl.isBlank()) {
                missing += info.title
                continue
            }
            out += info to depVersion
            resolveDeps(pack, info, depVersion, depth + 1, seen, out, missing)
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
                    else "Descargados $ok, fallaron $failed"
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
                Downloads.save(app, "Exports", "${safeName(pack.name)}.mrpack") {
                    Exporter.writeMrpack(app, pack, it)
                }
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
