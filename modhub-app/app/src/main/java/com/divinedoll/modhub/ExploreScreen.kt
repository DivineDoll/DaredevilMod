@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)

package com.divinedoll.modhub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@Composable
fun ExploreScreen(vm: AppViewModel, onFinishedAdding: () -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val target = vm.packs.firstOrNull { it.id == vm.targetPackId }

    LaunchedEffect(Unit) {
        if (!vm.searched) vm.search()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (target != null) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Añadiendo a «${target.name}»",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "Minecraft ${target.mcVersion} · ${target.loaderEnum.label} · " +
                                    "${target.entries.size} archivos. Abre un mod y pulsa + para meterlo.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Button(onClick = onFinishedAdding) { Text("Listo") }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = vm.query,
                onValueChange = { vm.query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Buscar mods, texturas, shaders…") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    vm.search()
                })
            )
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !vm.both && vm.source == Source.MODRINTH,
                    onClick = { vm.both = false; vm.source = Source.MODRINTH; vm.search() },
                    label = { Text("Modrinth") }
                )
                FilterChip(
                    selected = !vm.both && vm.source == Source.CURSEFORGE,
                    onClick = { vm.both = false; vm.source = Source.CURSEFORGE; vm.search() },
                    label = { Text("CurseForge") }
                )
                FilterChip(
                    selected = vm.both,
                    onClick = { vm.both = true; vm.search() },
                    label = { Text("Ambos") }
                )
            }
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ContentType.values().forEach { t ->
                    FilterChip(
                        selected = vm.type == t,
                        onClick = { vm.type = t; vm.search() },
                        label = { Text(t.label) }
                    )
                }
            }
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Picker(
                    label = "Minecraft",
                    value = vm.mc.ifBlank { "Cualquiera" },
                    options = listOf("") + vm.gameVersions,
                    optionLabel = { it.ifBlank { "Cualquiera" } },
                    onPick = { vm.setVersion(it) }
                )
                if (vm.type.usesLoader) {
                    Picker(
                        label = "Loader",
                        value = vm.loader?.label ?: "Todos",
                        options = listOf<Loader?>(null) + Loader.values().toList(),
                        optionLabel = { it?.label ?: "Todos" },
                        onPick = { vm.loader = it; vm.search() }
                    )
                }
                if (vm.query.isBlank()) {
                    FilterChip(
                        selected = vm.sortDownloads,
                        onClick = { vm.sortDownloads = !vm.sortDownloads; vm.search() },
                        label = { Text("Más descargados") }
                    )
                }
            }
        }

        items(vm.results, key = { "${it.source}:${it.id}" }) { p ->
            ProjectCard(p) { vm.openDetail(p) }
        }

        item {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (vm.loading) {
                    CircularProgressIndicator()
                } else if (vm.canLoadMore) {
                    OutlinedButton(onClick = { vm.search(false) }) { Text("Cargar más") }
                }
                if (!vm.loading && vm.searched && vm.results.isEmpty()) {
                    Text("Sin resultados con esos filtros")
                    if (vm.mc.isNotBlank() || (vm.loader != null && vm.type.usesLoader)) {
                        OutlinedButton(onClick = { vm.clearFilters() }) {
                            Text("Buscar con cualquier versión y loader")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProjectCard(p: Project, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AsyncImage(
                model = p.iconUrl,
                contentDescription = null,
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp))
            )
            Column(Modifier.weight(1f)) {
                Text(
                    p.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${p.author.ifBlank { p.source.label }} · ${p.source.label} · ${formatCount(p.downloads)} descargas",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    p.description,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Botón que abre una lista (perezosa, para que no se trabe con muchas opciones). */
@Composable
fun <T> Picker(
    label: String,
    value: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onPick: (T) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }) { Text("$label: $value") }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(options) { o ->
                        TextButton(
                            onClick = {
                                open = false
                                onPick(o)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(optionLabel(o), modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Cerrar") } }
        )
    }
}
