@file:OptIn(ExperimentalMaterial3Api::class)

package com.divinedoll.modhub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@Composable
fun DetailScreen(vm: AppViewModel) {
    val p = vm.detail ?: return
    val uriHandler = LocalUriHandler.current
    var addingVersion by remember { mutableStateOf<FileVersion?>(null) }
    val target = vm.packs.firstOrNull { it.id == vm.targetPackId }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.closeDetail() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver")
                }
                Text(
                    p.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AsyncImage(
                    model = p.iconUrl,
                    contentDescription = null,
                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(12.dp))
                )
                Column(Modifier.weight(1f)) {
                    Text("${p.source.label} · ${p.type.label}", style = MaterialTheme.typography.labelMedium)
                    if (p.author.isNotBlank()) Text("por ${p.author}", style = MaterialTheme.typography.bodySmall)
                    Text("${formatCount(p.downloads)} descargas", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item { Text(p.description, style = MaterialTheme.typography.bodyMedium) }

        item {
            OutlinedButton(onClick = { uriHandler.openUri(p.url) }) {
                Icon(Icons.Default.OpenInBrowser, null)
                Text("  Abrir en la web")
            }
        }

        if (target != null) {
            item {
                Text(
                    if (vm.isInPack(target.id, p)) "✔ Ya está en «${target.name}» (pulsa + para cambiar de versión)"
                    else "Pulsa + en un archivo para meterlo en «${target.name}».",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        item {
            val title = if (vm.versionsAll) {
                "Todas las versiones"
            } else {
                val loaderText = if (p.type.usesLoader) " · ${vm.loader?.label ?: "cualquier loader"}" else ""
                "Archivos para Minecraft ${vm.mc.ifBlank { "cualquiera" }}$loaderText"
            }
            Text(title, style = MaterialTheme.typography.titleSmall)
        }

        if (!vm.versionsAll && !vm.versionsLoading) {
            item {
                OutlinedButton(onClick = { vm.loadVersions(true) }) { Text("Ver todas las versiones") }
            }
        }

        if (vm.versionsLoading) {
            item { CircularProgressIndicator() }
        } else if (vm.versions.isEmpty()) {
            item { Text("No hay archivos para esos filtros.") }
        }

        items(vm.versions, key = { it.versionId }) { v ->
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            v.name.ifBlank { v.fileName },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            v.fileName,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val loaderText = v.loaders.map { prettyLoader(it) }.distinct().take(4)
                            .joinToString(", ").ifBlank { "sin loader indicado" }
                        Text(
                            "Loader: $loaderText",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val mcText = v.gameVersions.take(4).joinToString(", ")
                        Text(
                            if (v.webOnly) "Minecraft $mcText · solo en la web de CurseForge"
                            else "Minecraft $mcText · ${formatSize(v.size)}",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (v.webOnly) {
                        IconButton(onClick = { uriHandler.openUri(p.url) }) {
                            Icon(Icons.Default.OpenInBrowser, "Abrir en CurseForge")
                        }
                    } else {
                        IconButton(onClick = { vm.downloadVersion(p, v) }) {
                            Icon(Icons.Default.Download, "Descargar")
                        }
                        if (p.type != ContentType.MODPACK) {
                            IconButton(onClick = {
                                if (target != null) vm.addToPack(target.id, p, v) else addingVersion = v
                            }) {
                                Icon(Icons.Default.Add, "Añadir a un modpack")
                            }
                        }
                    }
                }
            }
        }
    }

    val pend = vm.pending
    if (pend != null) {
        AlertDialog(
            onDismissRequest = { vm.cancelPending() },
            title = { Text("${pend.project.title} necesita dependencias") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Estos mods son obligatorios y no están en el modpack:")
                    pend.deps.forEach { (dp, dv) -> Text("• ${dp.title} (${dv.fileName})") }
                    pend.missing.forEach { Text("• $it (sin descarga directa, bájalo desde su web)") }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmPending(true) }) {
                    Text(if (pend.deps.isNotEmpty()) "Descargar con dependencias" else "Añadir igual")
                }
            },
            dismissButton = {
                Row {
                    if (pend.deps.isNotEmpty()) {
                        TextButton(onClick = { vm.confirmPending(false) }) { Text("Solo el mod") }
                    }
                    TextButton(onClick = { vm.cancelPending() }) { Text("Cancelar") }
                }
            }
        )
    }

    val adding = addingVersion
    if (adding != null) {
        AlertDialog(
            onDismissRequest = { addingVersion = null },
            title = { Text("Añadir a un modpack") },
            text = {
                if (vm.packs.isEmpty()) {
                    Text("Todavía no tienes modpacks. Crea uno o importa uno en la pestaña Modpacks.")
                } else {
                    Column {
                        vm.packs.forEach { pk ->
                            TextButton(onClick = {
                                vm.addToPack(pk.id, p, adding)
                                addingVersion = null
                            }) {
                                Text("${pk.name} (${pk.mcVersion} ${pk.loaderEnum.label})")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { addingVersion = null }) { Text("Cerrar") }
            }
        )
    }
}
