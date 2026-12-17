package com.pokevault.scanner.ui

import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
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
            .background(Color(0xF7E6F4FF))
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
                        BuddyGif(Buddies.assetUrl(b), 120.dp)
                        SpeechBubble("¡Estoy buscando ${state.hints.name ?: "tu carta"}! Un momentito...")
                        CircularProgressIndicator(color = Orange, modifier = Modifier.padding(top = 16.dp))
                    }
                }

                is ScanState.Selected -> {
                    item(span = { GridItemSpan(maxLineSpan) }) { SelectedCard(vm, state, onNotThis = { showOthers = !showOthers }) }
                    if (showOthers && state.others.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text("¿Cuál es la tuya?", color = Orange, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }
                        items(state.others, key = { it.id }) { BriefTile(it) { vm.pick(it) } }
                    }
                }

                is ScanState.Candidates -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(state.message, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    items(state.briefs, key = { it.id }) { BriefTile(it) { vm.pick(it) } }
                }

                is ScanState.NotFound -> item(span = { GridItemSpan(maxLineSpan) }) { NotFound(vm, state) }

                ScanState.Idle -> {}
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                OutlinedButton(
                    onClick = { vm.closeResult() },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp).height(52.dp)
                ) { Text("🔄 Escanear otra", color = Ink, fontSize = 16.sp) }
            }
        }
    }
}

@Composable
private fun SelectedCard(vm: AppViewModel, s: ScanState.Selected, onNotThis: () -> Unit) {
    var qty by remember(s.card.id) { mutableIntStateOf(1) }
    val card = s.card
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text("✨ ¡Carta encontrada!", color = Orange, fontSize = 26.sp, fontWeight = FontWeight.Black)
        card.dexId?.let { BuddyGif(Buddies.spriteUrl(it), 90.dp) }
        AsyncImage(
            model = cardImageUrl(card.image, large = true),
            contentDescription = card.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier.padding(top = 12.dp).width(220.dp).aspectRatio(63f / 88f).clip(RoundedCornerShape(10.dp))
        )
        Text(card.name, color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
        val album by vm.cards.collectAsState()
        val alreadyHave = album.filter { it.tcgId == card.id }.sumOf { it.qty }
        if (alreadyHave > 0) {
            Text(
                "✅ ¡Ya tienes $alreadyHave en tu baúl!",
                color = Color.White, fontWeight = FontWeight.Black,
                modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(12.dp)).background(Green).padding(horizontal = 12.dp, vertical = 6.dp)
            )
        } else {
            Text(
                "🆕 ¡Es nueva para tu baúl!",
                color = Ink, fontWeight = FontWeight.Black,
                modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(12.dp)).background(Yellow).padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
        Text(
            listOfNotNull(card.setName, card.printedNumber, card.rarity, card.hp?.let { "PS $it" }).joinToString(" · "),
            color = Muted, textAlign = TextAlign.Center
        )

        if (card.variants.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 10.dp)) {
                Variant.entries.filter { it in card.variants }.forEach { v ->
                    FilterChip(selected = s.variant == v, onClick = { vm.chooseVariant(v) }, label = { Text(v.label) })
                }
            }
        }

        val price = s.price
        Text(
            if (price != null) euros(price.eur) else "Sin precio",
            color = if (price != null) Green else Muted,
            fontSize = 36.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 8.dp)
        )
        Text(
            when {
                price == null -> "No hay precio para esta carta. Podrás ponerlo a mano en el álbum."
                price.approximate -> "Precio aproximado · ${price.source}"
                else -> "Precio de tendencia en ${price.source}"
            },
            color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center
        )

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
            Text("¿Cuántas tienes?", color = Ink)
            Spacer(Modifier.width(12.dp))
            OutlinedButton(onClick = { if (qty > 1) qty-- }, modifier = Modifier.size(44.dp), contentPadding = ButtonDefaults.TextButtonContentPadding) {
                Text("−", color = Ink, fontSize = 20.sp)
            }
            Text("$qty", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp))
            OutlinedButton(onClick = { qty++ }, modifier = Modifier.size(44.dp), contentPadding = ButtonDefaults.TextButtonContentPadding) {
                Text("+", color = Ink, fontSize = 20.sp)
            }
        }

        Button(
            onClick = { vm.saveSelected(qty) },
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(60.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Ink)
        ) { Text("⭐ Guardar en mi álbum", fontSize = 20.sp, fontWeight = FontWeight.Bold) }

        if (s.others.isNotEmpty()) {
            OutlinedButton(onClick = onNotThis, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("🤔 No es esta, ver otras", color = Ink)
            }
        }
    }
}

@Composable
private fun BriefTile(b: TcgBrief, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(CardWhite)
            .clickable(onClick = onClick)
            .padding(6.dp),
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
            BuddyGif(Buddies.assetUrl(Buddies.all.first { it.dex == 54 }), 80.dp)
            SpeechBubble(s.message)
        }
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = number, onValueChange = { number = it }, label = { Text("Número (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(onClick = { vm.manualSearch(name, number) }, modifier = Modifier.fillMaxWidth()) { Text("🔍 Buscar otra vez") }
        Text("¿No aparece? Guárdala a mano:", color = Muted, modifier = Modifier.padding(top = 12.dp))
        OutlinedTextField(
            value = price, onValueChange = { price = it }, label = { Text("Valor en euros (opcional)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(
            onClick = { vm.saveManual(name, price.replace(',', '.').toDoubleOrNull() ?: 0.0, 1) },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Guardar a mano", color = Ink) }
    }
}
