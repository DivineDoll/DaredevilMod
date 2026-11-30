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
            "NexMods ya trae una key de CurseForge integrada, así que funciona sin configurar nada. " +
                "Si deja de funcionar (por límite de uso), puedes poner la tuya: entra a " +
                "console.curseforge.com, abre «API keys» y copia la key completa. " +
                "Déjala vacía y pulsa Guardar para volver a la integrada.",
            style = MaterialTheme.typography.bodyMedium
        )
        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("API key de CurseForge") }
        )
        Button(onClick = { vm.saveCfKey(key); key = vm.cfKey }) { Text("Guardar key") }
        OutlinedButton(onClick = { vm.testCfKey(key); key = vm.cfKey }) { Text("Probar key") }
        vm.cfTestResult?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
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
            "Algunos autores de CurseForge no permiten descargas fuera de su web. " +
                "Esos archivos salen marcados y se abren en la página oficial para bajarlos desde ahí.",
            style = MaterialTheme.typography.bodySmall
        )

        Text("NexMods 0.3.1", style = MaterialTheme.typography.labelSmall)
    }
}
