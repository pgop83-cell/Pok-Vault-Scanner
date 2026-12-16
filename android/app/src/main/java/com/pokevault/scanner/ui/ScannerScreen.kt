package com.pokevault.scanner.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.pokevault.core.CardHints
import com.pokevault.scanner.AppViewModel
import com.pokevault.scanner.CameraPreview
import com.pokevault.scanner.ScanState
import com.pokevault.scanner.scan.CardTextAnalyzer

@Composable
fun ScannerScreen(vm: AppViewModel) {
    val context = LocalContext.current
    var hasCamera by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCamera = it }
    LaunchedEffect(Unit) { if (!hasCamera) launcher.launch(Manifest.permission.CAMERA) }

    val scan by vm.scan.collectAsState()
    val live by vm.live.collectAsState()
    var showManual by remember { mutableStateOf(false) }

    val analyzer = remember { CardTextAnalyzer(isPaused = { vm.isScannerPaused() }, onHints = { vm.onHints(it) }) }
    DisposableEffect(Unit) { onDispose { analyzer.close() } }

    Box(Modifier.fillMaxSize().background(Sky)) {
        if (hasCamera) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth().background(CameraDark)) {
                    CameraPreview(analyzer = analyzer, modifier = Modifier.fillMaxSize())
                    CardGuide(live)
                    TipBuddy(Modifier.align(Alignment.TopStart).padding(8.dp))
                }
                Row(
                    Modifier.fillMaxWidth().background(CardWhite).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { vm.captureNow() },
                        modifier = Modifier.weight(1.3f).height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PokeRed, contentColor = Color.White)
                    ) { Text("📸 ¡Capturar!", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = { showManual = true },
                        modifier = Modifier.weight(1f).height(56.dp)
                    ) { Text("✏️ Escribir", fontSize = 16.sp, color = Ink) }
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Necesito la cámara para escanear tus cartas",
                    color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                )
                Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }, modifier = Modifier.padding(top = 16.dp)) {
                    Text("Permitir cámara")
                }
                OutlinedButton(onClick = { showManual = true }, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Buscar escribiendo el nombre", color = Ink)
                }
            }
        }

        if (scan !is ScanState.Idle) {
            ResultPanel(vm = vm, state = scan)
        }
    }

    if (showManual) {
        ManualSearchDialog(
            onDismiss = { showManual = false },
            onSearch = { name, number ->
                showManual = false
                vm.manualSearch(name, number)
            }
        )
    }
}

/** Marco amarillo con la proporción de una carta y lo que se va leyendo. */
@Composable
private fun CardGuide(live: CardHints) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val reading = live.name != null || live.number != null
        Box(
            Modifier
                .fillMaxWidth(0.74f)
                .aspectRatio(63f / 88f)
                .border(4.dp, if (live.number != null) Green else Yellow, RoundedCornerShape(18.dp))
        )
        val text = if (!reading) {
            "Pon la carta dentro del marco 👆"
        } else {
            listOfNotNull(
                live.name,
                live.hp?.let { "PS $it" },
                live.number?.let { n -> if (live.total != null) "$n/${live.total}" else n }
            ).joinToString(" · ")
        }
        Text(
            text,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp, start = 16.dp, end = 16.dp)
                .background(Color(0xAA000000), RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

@Composable
fun ManualSearchDialog(onDismiss: () -> Unit, onSearch: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buscar carta") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Nombre (ej. Pikachu)") }, singleLine = true
                )
                OutlinedTextField(
                    value = number, onValueChange = { number = it },
                    label = { Text("Número, opcional (ej. 025/198)") }, singleLine = true
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSearch(name, number) }) { Text("Buscar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

/** Un Pokémon en la esquina que va dando consejos y cambia cada pocos segundos. */
@Composable
private fun TipBuddy(modifier: Modifier) {
    var buddy by remember { mutableStateOf(com.pokevault.scanner.ui.Buddies.random()) }
    var tip by remember { mutableStateOf(Buddies.scannerTips.first()) }
    LaunchedEffect(Unit) {
        var i = 0
        while (true) {
            kotlinx.coroutines.delay(7_000)
            i = (i + 1) % Buddies.scannerTips.size
            tip = Buddies.scannerTips[i]
            if (i % 2 == 0) buddy = Buddies.random(buddy.dex)
        }
    }
    BuddyWithBubble(buddy, tip, size = 64.dp, modifier = modifier.padding(end = 90.dp))
}
