@file:OptIn(ExperimentalMaterial3Api::class)

package com.divinedoll.modhub

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@Composable
fun PacksScreen(vm: AppViewModel, onAddMods: (Pack) -> Unit) {
    val open = vm.packs.firstOrNull { it.id == vm.openPackId }
    if (open == null) PackList(vm) else PackDetail(vm, open, onAddMods)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PackList(vm: AppViewModel) {
    var showCreate by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importMrpack(uri)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { Text("Mis modpacks", style = MaterialTheme.typography.titleLarge) }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showCreate = true }) {
                    Icon(Icons.Default.Add, null)
                    Text(" Nuevo")
                }
                OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }) {
                    Icon(Icons.Default.FolderOpen, null)
                    Text(" Importar .mrpack")
                }
            }
        }

        if (vm.packs.isEmpty()) {
            item {
                Text(
                    "Aún no tienes modpacks. Crea uno, o importa un .mrpack que ya tengas " +
                        "para seguir añadiéndole mods."
                )
            }
        }

        items(vm.packs, key = { it.id }) { pk ->
            Card(onClick = { vm.openPackId = pk.id }, modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(pk.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Minecraft ${pk.mcVersion} · ${pk.loaderEnum.label} · ${pk.entries.size} archivos",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    IconButton(onClick = { vm.deletePack(pk.id) }) {
                        Icon(Icons.Default.Delete, "Borrar modpack")
                    }
                }
            }
        }
    }

    if (showCreate) CreatePackDialog(vm) { showCreate = false }
}

@Composable
private fun CreatePackDialog(vm: AppViewModel, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var mcVersion by remember { mutableStateOf(vm.mc.ifBlank { vm.gameVersions.firstOrNull() ?: "1.20.1" }) }
    var loader by remember { mutableStateOf(vm.loader ?: Loader.FABRIC) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Nuevo modpack") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre") },
                    singleLine = true
                )
                Picker("Minecraft", mcVersion, vm.gameVersions, { it }) { mcVersion = it }
                Picker("Loader", loader.label, Loader.values().toList(), { it.label }) { loader = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.createPack(name, mcVersion, loader)
                onClose()
            }) { Text("Crear") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PackDetail(vm: AppViewModel, pack: Pack, onAddMods: (Pack) -> Unit) {
    var renaming by remember { mutableStateOf(false) }
    if (renaming) {
        var text by remember { mutableStateOf(pack.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Cambiar nombre") },
            text = {
                OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, label = { Text("Nombre") })
            },
            confirmButton = {
                TextButton(onClick = { vm.renamePack(pack.id, text); renaming = false }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancelar") } }
        )
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.openPackId = null }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver")
                }
                Text(
                    pack.name,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = { renaming = true }) { Icon(Icons.Default.Edit, "Cambiar nombre") }
            }
        }

        item {
            Text(
                "Minecraft ${pack.mcVersion} · ${pack.loaderEnum.label} · ${pack.entries.size} archivos",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        item {
            Button(onClick = { onAddMods(pack) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, null)
                Text(" Añadir mods")
            }
        }

        item {
            OutlinedTextField(
                value = pack.loaderVersion,
                onValueChange = { vm.setLoaderVersion(pack.id, it) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Versión de ${pack.loaderEnum.label} (para exportar)") }
            )
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.downloadPack(pack) }) {
                    Icon(Icons.Default.Download, null)
                    Text(" Descargar todo")
                }
                OutlinedButton(onClick = { vm.exportPack(pack) }) {
                    Icon(Icons.Default.Share, null)
                    Text(" Exportar .mrpack")
                }
            }
        }

        if (pack.baseFile != null) {
            item {
                Text(
                    "Importado: al exportar se conservan las configuraciones del modpack original.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        if (pack.entries.isEmpty()) {
            item { Text("Vacío. Pulsa «Añadir mods» para empezar.") }
        }

        ContentType.values().filter { it != ContentType.MODPACK }.forEach { t ->
            val list = pack.entries.filter { it.type == t.name }
            if (list.isNotEmpty()) {
                item { Text("${t.label} (${list.size})", style = MaterialTheme.typography.titleSmall) }
                items(list, key = { "${it.source}:${it.projectId}" }) { e ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AsyncImage(
                                model = e.iconUrl,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp))
                            )
                            Column(Modifier.weight(1f)) {
                                val isNew = "${e.source}:${e.projectId}" in vm.recentlyAdded
                                Text(
                                    if (isNew) "★ NUEVO · ${e.title}" else e.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isNew) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    e.fileName,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { vm.removeEntry(pack.id, e) }) {
                                Icon(Icons.Default.Delete, "Quitar")
                            }
                        }
                    }
                }
            }
        }
    }
}
