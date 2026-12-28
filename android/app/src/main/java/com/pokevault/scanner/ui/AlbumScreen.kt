package com.pokevault.scanner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pokevault.core.Variant
import com.pokevault.scanner.AppViewModel
import com.pokevault.scanner.data.CardEntity
import java.text.DateFormat
import java.util.Date

private enum class SortMode(val label: String) { VALUE("💶 Valor"), RECENT("🕒 Nuevas"), HP("❤️ PS"), NAME("🔤 Nombre") }

@Composable
fun AlbumScreen(vm: AppViewModel, onDuel: () -> Unit) {
    val cards by vm.cards.collectAsState()
    val busy by vm.busy.collectAsState()
    var filter by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(SortMode.VALUE) }
    var favOnly by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<CardEntity?>(null) }

    val totalQty = cards.sumOf { it.qty }
    val totalValue = cards.sumOf { it.priceEur * it.qty }
    val shown = cards
        .filter { !favOnly || it.favorite }
        .filter {
            filter.isBlank() || it.name.contains(filter, true) || it.setName.contains(filter, true) ||
                it.types.contains(filter, true) || it.rarity.contains(filter, true)
        }
        .let { list ->
            when (sort) {
                SortMode.VALUE -> list.sortedByDescending { it.priceEur }
                SortMode.RECENT -> list.sortedByDescending { it.createdAt }
                SortMode.HP -> list.sortedByDescending { it.hp }
                SortMode.NAME -> list.sortedBy { it.name.lowercase() }
            }
        }

    val headerBuddy = remember { Buddies.random() }
    DoodleBackground(Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(top = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🧳 Mi baúl", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                    BuddyGif(Buddies.assetUrl(headerBuddy), 64.dp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                    Stat("🃏 Cartas", "$totalQty", Purple, Modifier.weight(1f))
                    Stat("💶 Valor total", euros(totalValue), Green, Modifier.weight(1.4f))
                }
                BigButton("⚔️ ¡Choque de Baúles!", PokeRed, Modifier.fillMaxWidth().padding(top = 10.dp), onDuel)
                Badges(cards, totalQty)
                busy?.let { Text(it, color = Orange, modifier = Modifier.padding(top = 6.dp)) }
                OutlinedTextField(
                    value = filter, onValueChange = { filter = it },
                    label = { Text("Buscar en mi álbum") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(selected = favOnly, onClick = { favOnly = !favOnly }, label = { Text("⭐ Favoritas") })
                    SortMode.entries.forEach { m ->
                        FilterChip(selected = sort == m, onClick = { sort = m }, label = { Text(m.label) })
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    BuddyGif(Buddies.assetUrl(Buddies.all.first()), 120.dp)
                    SpeechBubble(if (cards.isEmpty()) "¡Tu baúl está vacío! Vamos a escanear tu primera carta 📸" else "Ninguna carta coincide. ¡Prueba otra búsqueda!")
                }
            }
        }
        items(shown, key = { it.id }) { c -> AlbumTile(c, onClick = { open = c }, onFav = { vm.toggleFavorite(c) }) }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(24.dp)) }
    }
    }

    open?.let { sel ->
        // Usar la versión más reciente de la carta (cambia al sumar o restar).
        val current = cards.firstOrNull { it.id == sel.id }
        if (current == null) {
            open = null
        } else {
            CardDetailDialog(vm, current, onClose = { open = null })
        }
    }
}

@Composable
private fun Stat(label: String, value: String, color: Color, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(color).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

private data class Badge(val icon: String, val name: String, val have: Int, val need: Int) {
    val unlocked get() = have >= need
    val progress get() = (have.toFloat() / need).coerceIn(0f, 1f)
}

@Composable
private fun Badges(cards: List<CardEntity>, totalQty: Int) {
    val shinyWords = listOf("holo", "rara", "rare", "ultra", "ilustración", "illustration", "secret", "secreta", "hiper", "hyper")
    val shiny = cards.count { c -> shinyWords.any { c.rarity.contains(it, true) } }
    val treasure = cards.count { it.priceEur >= 10.0 }
    val typesSeen = cards.flatMap { it.types.split(",") }.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet().size
    val favs = cards.count { it.favorite }
    val badges = listOf(
        Badge("🥚", "Primera carta", totalQty, 1),
        Badge("🎒", "5 cartas", totalQty, 5),
        Badge("👑", "10 cartas", totalQty, 10),
        Badge("🏆", "50 cartas", totalQty, 50),
        Badge("🚀", "100 cartas", totalQty, 100),
        Badge("✨", "Carta brillante", shiny, 1),
        Badge("🌈", "5 tipos distintos", typesSeen, 5),
        Badge("💎", "Tesoro de +10 €", treasure, 1),
        Badge("⭐", "3 favoritas", favs, 3),
    )
    val almost = badges.filter { !it.unlocked && it.progress >= 0.6f }
    Column(Modifier.padding(top = 10.dp)) {
        Text("🏅 Mis insignias (${badges.count { it.unlocked }}/${badges.size})", color = Ink, fontWeight = FontWeight.Black, fontSize = 18.sp)
        if (almost.isNotEmpty()) {
            Text("¡Casi lo tienes! ${almost.joinToString { it.icon + " " + it.name }}", color = Orange, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            badges.forEach { b ->
                Column(
                    Modifier
                        .width(92.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (b.unlocked) Yellow else CardWhite)
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(b.icon, fontSize = 30.sp, modifier = Modifier.alpha(if (b.unlocked) 1f else 0.35f))
                    Text(b.name, color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
                    if (!b.unlocked) {
                        LinearProgressIndicator(
                            progress = { b.progress },
                            color = Green, trackColor = SkyDeep,
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(6.dp).clip(RoundedCornerShape(3.dp))
                        )
                        Text("${b.have.coerceAtMost(b.need)}/${b.need}", color = Muted, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumTile(c: CardEntity, onClick: () -> Unit, onFav: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(CardWhite)
            .border(4.dp, typeColor(c.types), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(6.dp)
    ) {
        Box {
            // Imagen oficial de la carta a tamaño grande (nunca la foto de la cámara).
            CardImage(
                base = c.imageUrl, dexId = c.dexId,
                modifier = Modifier.fillMaxWidth().aspectRatio(63f / 88f).clip(RoundedCornerShape(12.dp))
            )
            Text(
                if (c.favorite) "⭐" else "☆",
                fontSize = 28.sp,
                color = if (c.favorite) Yellow else Ink,
                modifier = Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(50)).background(Color(0xCCFFFFFF)).clickable(onClick = onFav).padding(horizontal = 6.dp)
            )
            if (c.qty > 1) {
                Text(
                    "x${c.qty}", color = Ink, fontWeight = FontWeight.Black, fontSize = 18.sp,
                    modifier = Modifier.align(Alignment.TopStart).clip(RoundedCornerShape(10.dp)).background(Yellow).padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            Text(
                euros(c.priceEur), color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(RoundedCornerShape(10.dp)).background(Green).padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        Text(c.name, color = Ink, fontWeight = FontWeight.Black, fontSize = 15.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp, start = 2.dp))
    }
}

@Composable
private fun CardDetailDialog(vm: AppViewModel, c: CardEntity, onClose: () -> Unit) {
    var editingPrice by remember { mutableStateOf(false) }
    var priceText by remember { mutableStateOf(String.format(java.util.Locale.US, "%.2f", c.priceEur)) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleteWord by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(c.name) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    CardImage(
                        base = c.imageUrl, dexId = c.dexId,
                        modifier = Modifier.fillMaxWidth().aspectRatio(63f / 88f).clip(RoundedCornerShape(10.dp))
                    )
                    c.dexId?.let { BuddyGif(Buddies.spriteUrl(it), 90.dp) }
                }
                if (c.imageUrl == null) {
                    TextButton(onClick = { vm.findCoverFor(c) }) { Text("🖼️ Buscar carátula en internet") }
                }
                val variantLabel = runCatching { Variant.valueOf(c.variant).label }.getOrDefault(c.variant)
                Text(listOf(c.setName, c.number, c.rarity, variantLabel).filter { it.isNotBlank() }.joinToString(" · "))
                if (c.hp > 0 || c.types.isNotBlank()) {
                    Text(listOfNotNull(kindLabel(c.kind), c.hp.takeIf { it > 0 }?.let { "PS $it" }, c.types.split(",").filter { it.isNotBlank() }.joinToString(", ") { typeLabel(it) }.ifBlank { null }).joinToString(" · "))
                }
                Text(
                    "Valor: ${euros(c.priceEur)} cada una" + if (c.qty > 1) " · ${euros(c.priceEur * c.qty)} en total" else "",
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "${c.priceSource}${if (c.priceApprox) " (aprox.)" else ""} · " +
                        DateFormat.getDateInstance(DateFormat.SHORT).format(Date(c.priceUpdatedAt)),
                    fontSize = 12.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Tengo:")
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = { vm.changeQty(c, -1) }) { Text("−") }
                    Text("${c.qty}", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp))
                    OutlinedButton(onClick = { vm.changeQty(c, +1) }) { Text("+") }
                }
                if (c.tcgId != null) {
                    TextButton(onClick = { vm.refreshPrices(c) }) { Text("🔄 Actualizar precio") }
                }
                TextButton(onClick = { editingPrice = !editingPrice }) { Text("✏️ Poner precio a mano") }
                if (editingPrice) {
                    OutlinedTextField(
                        value = priceText, onValueChange = { priceText = it }, singleLine = true,
                        label = { Text("Euros") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    TextButton(onClick = {
                        priceText.replace(',', '.').toDoubleOrNull()?.let { vm.setPrice(c, it) }
                        editingPrice = false
                    }) { Text("Guardar precio") }
                }
                TextButton(onClick = { confirmDelete = !confirmDelete }) { Text("🗑️ Quitar del álbum", color = PokeRed) }
                if (confirmDelete) {
                    Text("Para quitarla, escribe ELIMINAR:", fontSize = 12.sp)
                    OutlinedTextField(value = deleteWord, onValueChange = { deleteWord = it }, singleLine = true)
                    TextButton(
                        enabled = deleteWord.trim() == "ELIMINAR",
                        onClick = { vm.delete(c); onClose() }
                    ) { Text("Confirmar", color = PokeRed) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Cerrar") } }
    )
}
