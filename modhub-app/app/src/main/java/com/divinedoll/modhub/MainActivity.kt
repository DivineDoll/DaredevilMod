@file:OptIn(ExperimentalMaterial3Api::class)

package com.divinedoll.modhub

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NexModsTheme {
                NexModsApp()
            }
        }
    }
}

@Composable
fun NexModsTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) {
        darkColorScheme(
            primary = Color(0xFF7CF29C),
            onPrimary = Color(0xFF00391B),
            background = Color(0xFF10151C),
            surface = Color(0xFF10151C),
            surfaceVariant = Color(0xFF1C242E)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF1B7A45),
            onPrimary = Color.White
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun NexModsApp(vm: AppViewModel = viewModel()) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }

    BackHandler(enabled = vm.detail != null || (tab == 1 && vm.openPackId != null)) {
        if (vm.detail != null) vm.closeDetail() else vm.openPackId = null
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.Explore, null) },
                    label = { Text("Explorar") }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1; vm.closeDetail() },
                    icon = { Icon(Icons.Default.Inventory2, null) },
                    label = { Text("Modpacks") }
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2; vm.closeDetail() },
                    icon = { Icon(Icons.Default.Settings, null) },
                    label = { Text("Ajustes") }
                )
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).statusBarsPadding()) {
            when {
                tab == 0 && vm.detail != null -> DetailScreen(vm)
                tab == 0 -> ExploreScreen(vm)
                tab == 1 -> PacksScreen(vm)
                else -> SettingsScreen(vm)
            }

            val status = vm.busy
            if (status != null) {
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                    tonalElevation = 6.dp
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(status, style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                    }
                }
            }
        }
    }
}
