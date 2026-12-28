package com.pokevault.scanner.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pokevault.core.TcgBrief
import com.pokevault.core.Variant
import com.pokevault.scanner.AppViewModel
import com.pokevault.scanner.ScanState

/** Ventana que aparece encima de la cámara con la carta encontrada. */
@Composable
fun ResultPanel(vm: AppViewModel, state: ScanState) {
    var showOthers by remember(state) { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF7A3FE0), Color(0xFFFF8FD0), Color(0xFFFFE0EF))))
            .clickable(enabled = false) {}
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(16.dp)) }
            when (state) {
                is ScanState.Searching -> item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 80.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val b = remember { Buddies.random() }
                        PokeArt(b.dex, 180.dp)
                        SpeechBubble("¡Estoy buscando ${state.hints.name ?: "tu carta"}! Un momentito...")
                    }
                }

                is ScanState.Selected -> {
                    item(span = { GridItemSpan(maxLineSpan) }) { SelectedCard(vm, state, onNotThis = { showOthers = !showOthers }) }
                    if (showOthers && state.others.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            GameTitle("¿Cuál es la tuya?", 24.sp, color = Yellow)
                        }
                        items(state.others, key = { it.id }) { BriefTile(it) { vm.pick(it) } }
                    }
                }

                is ScanState.Candidates -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SpeechBubble(state.message)
                    }
                    items(state.briefs, key = { it.id }) { BriefTile(it) { vm.pick(it) } }
                }

                is ScanState.NotFound -> item(span = { GridItemSpan(maxLineSpan) }) { NotFound(vm, state) }

                ScanState.Idle -> {}
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                CandyButton("Escanear otra", Blue, Modifier.fillMaxWidth().padding(vertical = 14.dp), icon = "nav_scan") { vm.closeResult() }
            }
        }
    }
}

@Composable
private fun SelectedCard(vm: AppViewModel, s: ScanState.Selected, onNotThis: () -> Unit) {
    val album by vm.cards.collectAsState()
    SelectedCardContent(
        s, alreadyHave = album.filter { it.tcgId == s.card.id }.sumOf { it.qty },
        onVariant = vm::chooseVariant, onSave = vm::saveSelected, onNotThis = onNotThis
    )
}

@Composable
internal fun SelectedCardContent(s: ScanState.Selected, alreadyHave: Int, onVariant: (Variant) -> Unit, onSave: (Int) -> Unit, onNotThis: () -> Unit) {
    var qty by remember(s.card.id) { mutableIntStateOf(1) }
    val card = s.card
    val pop = remember(card.id) { Animatable(.5f) }
    LaunchedEffect(card.id) { pop.animateTo(1f, spring(dampingRatio = .5f, stiffness = 260f)) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        GameTitle("¡Carta encontrada!", 34.sp, color = Yellow, align = TextAlign.Center)
        Box(contentAlignment = Alignment.Center) {
            Rays(Modifier.size(330.dp), Color(0xFFFFF0A0))
            Box(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }, contentAlignment = Alignment.BottomEnd) {
                CardImage(
                    base = card.image, dexId = card.dexId,
                    modifier = Modifier.width(224.dp).aspectRatio(63f / 88f).clip(RoundedCornerShape(12.dp)).holoShine(true)
                )
                card.dexId?.let { PokeArt(it, 124.dp, Modifier.offset(x = 58.dp, y = 14.dp)) }
            }
        }
        CandyPanel(align = Alignment.CenterHorizontally) {
            Text(card.name, color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            val have = alreadyHave > 0
            Text(
                if (have) "✅ ¡Ya tienes $alreadyHave en tu baúl!" else "🆕 ¡Es nueva para tu baúl!",
                color = Ink, fontWeight = FontWeight.Black,
                modifier = Modifier.padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(if (have) Color(0xFFB9F5CD) else Color(0xFFFFE36B)).padding(horizontal = 12.dp, vertical = 5.dp)
            )
            Text(
                listOfNotNull(card.setName, card.printedNumber, card.rarity, card.hp?.let { "PS $it" }).joinToString(" · "),
                color = Muted, fontSize = 14.sp, textAlign = TextAlign.Center
            )
            if (card.variants.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState())) {
                    Variant.entries.filter { it in card.variants }.forEach { v -> CandyChip(v.label, s.variant == v) { onVariant(v) } }
                }
            }
            val price = s.price
            GameTitle(
                if (price != null) euros(price.eur) else "Sin precio", 38.sp, Modifier.padding(top = 6.dp),
                color = if (price != null) Green else Muted, outline = Color.White, align = TextAlign.Center
            )
            Text(
                when {
                    price == null -> "No hay precio para esta carta. Podrás ponerlo a mano en el baúl."
                    price.approximate -> "Precio aproximado · ${price.source}"
                    else -> "Precio de tendencia en ${price.source}"
                },
                color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text("¿Cuántas tienes?", color = Ink, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                QtyPicker(qty) { qty = (qty + it).coerceAtLeast(1) }
            }
        }
        CandyButton("¡Guardar en mi baúl!", Green, Modifier.fillMaxWidth(), fontSize = 23.sp, icon = "nav_vault", minHeight = 72.dp) { onSave(qty) }
        if (s.others.isNotEmpty()) CandyButton("No es esta, ver otras", Orange, Modifier.fillMaxWidth(), onClick = onNotThis)
    }
}

@Composable
private fun BriefTile(b: TcgBrief, onClick: () -> Unit) {
    Column(
        Modifier
            .candySurface(corner = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { Sfx.play("pop"); onClick() }
            .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AsyncImage(
            model = cardImageUrl(b.image),
            contentDescription = b.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().aspectRatio(63f / 88f)
        )
        Text(b.name, color = Ink, fontSize = 12.sp, maxLines = 1, textAlign = TextAlign.Center)
        Text("Nº ${b.localId}", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun NotFound(vm: AppViewModel, s: ScanState.NotFound) {
    var name by remember { mutableStateOf(s.hints.name ?: "") }
    var number by remember { mutableStateOf(s.hints.number ?: "") }
    var price by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PokeArt(54, 120.dp)
            SpeechBubble(s.message)
        }
        SearchField(name, { name = it }, "Nombre")
        SearchField(number, { number = it }, "Número (opcional)")
        CandyButton("Buscar otra vez", Green, Modifier.fillMaxWidth(), fontSize = 20.sp) { vm.manualSearch(name, number) }
        CandyPanel {
            Text("¿No aparece? Guárdala a mano:", color = Ink, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = price, onValueChange = { price = it }, label = { Text("Valor en euros (opcional)") }, singleLine = true, shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
            )
            CandyButton("Guardar a mano", Purple, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = name.isNotBlank()) {
                vm.saveManual(name, price.replace(',', '.').toDoubleOrNull() ?: 0.0, 1)
            }
        }
    }
}
