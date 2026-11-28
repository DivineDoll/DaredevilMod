@file:OptIn(ExperimentalMaterial3Api::class)

package com.divinedoll.modhub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(vm: AppViewModel) {
    var key by remember { mutableStateOf(vm.cfKey) }
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Ajustes", style = MaterialTheme.typography.titleLarge)

        Text("CurseForge", style = MaterialTheme.typography.titleMedium)
        Text(
            "Modrinth funciona sin configurar nada. Para buscar en CurseForge necesitas una API key " +
                "gratuita: entra a console.curseforge.com, crea una cuenta y copia tu key aquí. " +
                "Se guarda solo en tu teléfono.",
            style = MaterialTheme.typography.bodyMedium
        )
        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("API key de CurseForge") },
            visualTransformation = PasswordVisualTransformation()
        )
        Button(onClick = { vm.saveCfKey(key) }) { Text("Guardar key") }
        OutlinedButton(onClick = { uriHandler.openUri("https://console.curseforge.com") }) {
            Text("Conseguir una key")
        }

        Text("Descargas", style = MaterialTheme.typography.titleMedium)
        Text(
            "Los archivos se guardan en la carpeta Descargas/NexMods de tu teléfono. " +
                "Los modpacks exportados (.mrpack) van a Descargas/NexMods/Exports; " +
                "impórtalos desde tu launcher.",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            "Algunos autores de CurseForge no permiten descargas fuera de su web: " +
                "esos mods pueden fallar y habrá que bajarlos desde la página oficial.",
            style = MaterialTheme.typography.bodySmall
        )

        Text("NexMods 0.2.0", style = MaterialTheme.typography.labelSmall)
    }
}
