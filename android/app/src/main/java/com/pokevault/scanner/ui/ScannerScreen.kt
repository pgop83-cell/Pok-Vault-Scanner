package com.pokevault.scanner.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.pokevault.core.CardHints
import com.pokevault.core.ScanGeometry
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
    DisposableEffect(Unit) {
        vm.cardPhoto = analyzer::cardPhoto
        vm.prepareCatalog()
        onDispose { vm.cardPhoto = { null }; analyzer.close() }
    }

    Box(Modifier.fillMaxSize()) {
        if (hasCamera) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth().background(CameraDark)) {
                    CameraPreview(analyzer = analyzer, modifier = Modifier.fillMaxSize())
                    CardGuide(live)
                    TipBuddy(Modifier.align(Alignment.TopStart).padding(8.dp))
                }
                Row(
                    Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFFB07BFF), Color(0xFF7A3FE0)))).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CandyButton("¡Capturar!", Pink, Modifier.weight(1.4f), fontSize = 23.sp, icon = "nav_scan", minHeight = 66.dp) { vm.captureNow() }
                    CandyButton("Escribir", Blue, Modifier.weight(1f), fontSize = 18.sp, minHeight = 66.dp) { showManual = true }
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PokeArt(25, 160.dp)
                SpeechBubble("Necesito la cámara para escanear tus cartas")
                CandyButton("Permitir cámara", Pink, Modifier.fillMaxWidth(), fontSize = 22.sp, icon = "nav_scan", minHeight = 66.dp) { launcher.launch(Manifest.permission.CAMERA) }
                CandyButton("Buscar por el nombre", Blue, Modifier.fillMaxWidth()) { showManual = true }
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

/** Marco con la proporción de una carta, que late mientras busca, y lo que se va leyendo. */
@Composable
internal fun CardGuide(live: CardHints) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val reading = live.name != null || live.number != null
        val beat by rememberInfiniteTransition(label = "marco").animateFloat(
            0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "marco"
        )
        val color by animateColorAsState(if (live.number != null) Color(0xFF3DF08A) else if (reading) Orange else Yellow, label = "color")
        Canvas(Modifier.fillMaxWidth(ScanGeometry.GUIDE_WIDTH).aspectRatio(63f / 88f)) {
            val r = 24.dp.toPx()
            val arm = size.width * .2f
            val grow = beat * 5.dp.toPx()
            // Solo las cuatro esquinas, gruesas y redondeadas.
            for (sx in listOf(0, 1)) for (sy in listOf(0, 1)) {
                val x = if (sx == 0) -grow else size.width + grow
                val y = if (sy == 0) -grow else size.height + grow
                val dx = if (sx == 0) 1f else -1f
                val dy = if (sy == 0) 1f else -1f
                val path = Path().apply {
                    moveTo(x, y + dy * (r + arm)); lineTo(x, y + dy * r)
                    quadraticTo(x, y, x + dx * r, y); lineTo(x + dx * (r + arm), y)
                }
                drawPath(path, Color(0xCC4A2370), style = Stroke(13.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path, color, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        val text = if (!reading) {
            "Pon la carta dentro del marco"
        } else {
            listOfNotNull(
                live.name,
                live.hp?.let { "PS $it" },
                live.number?.let { n -> if (live.total != null) "$n/${live.total}" else n }
            ).joinToString(" · ")
        }
        GameTitle(text, 21.sp, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp, start = 16.dp, end = 16.dp), color = color, align = TextAlign.Center)
    }
}

@Composable
fun ManualSearchDialog(onDismiss: () -> Unit, onSearch: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    CandyDialog("Buscar carta", onDismiss) {
        SearchField(name, { name = it }, "Nombre (ej. Pikachu)")
        SearchField(number, { number = it }, "Número, opcional (ej. 025/198)")
        CandyButton("¡Buscar!", Green, Modifier.fillMaxWidth(), fontSize = 21.sp) { onSearch(name, number) }
    }
}

/** Un Pokémon en la esquina que va dando consejos y cambia cada pocos segundos. */
@Composable
private fun TipBuddy(modifier: Modifier) {
    var buddy by remember { mutableStateOf(Buddies.random()) }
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
    BuddyWithBubble(buddy, tip, size = 88.dp, modifier = modifier.padding(end = 60.dp))
}
