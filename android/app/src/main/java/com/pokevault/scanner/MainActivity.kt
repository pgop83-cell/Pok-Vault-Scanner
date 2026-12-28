package com.pokevault.scanner

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pokevault.scanner.ui.AlbumScreen
import com.pokevault.scanner.ui.CardWhite
import com.pokevault.scanner.ui.CelebrationOverlay
import com.pokevault.scanner.ui.CollectionsScreen
import com.pokevault.scanner.ui.DuelScreen
import com.pokevault.scanner.ui.PetScreen
import com.pokevault.scanner.ui.PeekabooBuddy
import com.pokevault.scanner.ui.Ink
import com.pokevault.scanner.ui.Sky
import com.pokevault.scanner.ui.ScannerScreen
import com.pokevault.scanner.ui.SettingsScreen
import com.pokevault.scanner.ui.Yellow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF3FA9F5),
                    onPrimary = Color.White,
                    background = Sky,
                    onBackground = Ink,
                    surface = CardWhite,
                    onSurface = Ink,
                    secondaryContainer = Yellow,
                    onSecondaryContainer = Ink,
                )
            ) {
                PokeVaultApp()
            }
        }
    }
}

private val tabs = listOf("📷" to "Escáner", "🧳" to "Mi baúl", "📚" to "Colecciones", "🥚" to "Mascota", "⚙️" to "Ajustes")

@Composable
fun PokeVaultApp(vm: AppViewModel = viewModel()) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var duel by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val toast by vm.toast.collectAsState()
    LaunchedEffect(toast) {
        toast?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            vm.clearToast()
        }
    }

    Scaffold(
        containerColor = Sky,
        bottomBar = {
            // En combate no hay pestañas, para no salirse sin querer.
            if (!duel) NavigationBar(containerColor = CardWhite) {
                tabs.forEachIndexed { i, (icon, label) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(icon, fontSize = 22.sp) },
                        label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = Yellow)
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (duel) {
                DuelScreen(vm, onExit = { duel = false })
            } else when (tab) {
                // La cámara solo está encendida en la pestaña del escáner.
                0 -> ScannerScreen(vm)
                1 -> AlbumScreen(vm, onDuel = { duel = true })
                2 -> CollectionsScreen(vm)
                3 -> PetScreen()
                else -> SettingsScreen(vm)
            }
            // De vez en cuando aparece un Pokémon con una frase (no en la cámara ni en la mascota).
            PeekabooBuddy(enabled = !duel && tab != 0 && tab != 3)
            CelebrationOverlay(vm)
        }
    }
}
