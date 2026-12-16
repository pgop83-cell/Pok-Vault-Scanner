package com.pokevault.scanner.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pokevault.scanner.AppViewModel
import com.pokevault.scanner.BuildConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

@Composable
fun SettingsScreen(vm: AppViewModel) {
    var sound by remember { mutableStateOf(vm.sound) }
    var auto by remember { mutableStateOf(vm.autoScan) }
    var parentUnlocked by remember { mutableStateOf(false) }

    DoodleBackground(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("⚙️ Ajustes", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            BuddyGif(Buddies.assetUrl(remember { Buddies.random() }), 64.dp)
        }
        Section {
            ToggleRow("🔊 Sonido al guardar", sound) { sound = it; vm.sound = it }
            ToggleRow("⚡ Captura automática al leer la carta", auto) { auto = it; vm.autoScan = it }
        }

        if (!parentUnlocked) {
            ParentGate(onUnlock = { parentUnlocked = true })
        } else {
            ParentZone(vm)
        }

        Text(
            "PokéVault ${BuildConfig.VERSION_NAME} · Gratis, sin anuncios ni cuentas.\n" +
                "Datos de cartas y precios: TCGdex (precios de Cardmarket). Lectura de texto dentro del móvil con ML Kit.\n" +
                "Pokémon es una marca de Nintendo, Creatures y GAME FREAK. App no oficial.",
            color = Muted, fontSize = 12.sp
        )
    }
    }
}

@Composable
private fun Section(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardWhite).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) { content() }
}

@Composable
private fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, color = Ink, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange)
    }
}

/** Pregunta sencilla para adultos antes de abrir la zona de padres. */
@Composable
private fun ParentGate(onUnlock: () -> Unit) {
    val a = remember { Random.nextInt(12, 20) }
    val b = remember { Random.nextInt(6, 10) }
    var answer by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    Section {
        Text("👨‍👩‍👧 Zona de padres", color = Purple, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("Para entrar, resuelve: ¿cuánto es $a × $b?", color = Ink)
        OutlinedTextField(
            value = answer, onValueChange = { answer = it; wrong = false }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            isError = wrong, modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { if (answer.trim().toIntOrNull() == a * b) onUnlock() else wrong = true }) { Text("Entrar") }
    }
}

@Composable
private fun ParentZone(vm: AppViewModel) {
    var spanishFirst by remember { mutableStateOf(vm.spanishFirst) }
    var confirmWipe by remember { mutableStateOf(false) }
    var wipeWord by remember { mutableStateOf("") }
    val busy by vm.busy.collectAsState()

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.exportTo(it) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importFrom(it) }
    }

    Section {
        Text("👨‍👩‍👧 Zona de padres", color = Purple, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        ToggleRow("🇪🇸 Buscar primero cartas en español", spanishFirst) { spanishFirst = it; vm.spanishFirst = it }

        Button(onClick = { vm.refreshPrices() }, enabled = busy == null, modifier = Modifier.fillMaxWidth()) {
            Text(busy ?: "🔄 Actualizar precios de todo el álbum")
        }
        OutlinedButton(
            onClick = {
                val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                exportLauncher.launch("pokevault-copia-$date.json")
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("⬇️ Guardar copia de seguridad", color = Ink) }
        OutlinedButton(
            onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("⬆️ Cargar copia (también la de la web)", color = Ink) }

        OutlinedButton(onClick = { confirmWipe = !confirmWipe }, modifier = Modifier.fillMaxWidth()) {
            Text("🗑️ Vaciar todo el álbum", color = PokeRed)
        }
        if (confirmWipe) {
            Text("Esto borra todas las cartas de este móvil. Escribe ELIMINAR para confirmar.", color = Ink, fontSize = 13.sp)
            OutlinedTextField(value = wipeWord, onValueChange = { wipeWord = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = { vm.deleteAll(); confirmWipe = false; wipeWord = "" },
                enabled = wipeWord.trim() == "ELIMINAR",
                colors = ButtonDefaults.buttonColors(containerColor = PokeRed),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Borrar todo") }
        }
    }
}
