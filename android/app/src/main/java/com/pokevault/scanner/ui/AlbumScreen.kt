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
fun AlbumScreen(vm: AppViewModel) {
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

    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        modifier = Modifier.fillMaxSize().background(Navy).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(top = 12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat("Cartas", "$totalQty", Modifier.weight(1f))
                    Stat("Valor total", euros(totalValue), Modifier.weight(1.4f))
                }
                Badges(cards, totalQty)
                busy?.let { Text(it, color = Yellow, modifier = Modifier.padding(top = 6.dp)) }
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
                Text(
                    if (cards.isEmpty()) "Tu álbum está vacío. ¡Escanea tu primera carta! 📸" else "Ninguna carta coincide.",
                    color = Muted, textAlign = TextAlign.Center, fontSize = 18.sp,
                    modifier = Modifier.fillMaxWidth().padding(32.dp)
                )
            }
        }
        items(shown, key = { it.id }) { c -> AlbumTile(c, onClick = { open = c }, onFav = { vm.toggleFavorite(c) }) }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(24.dp)) }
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
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(NavyLight).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = Yellow, fontSize = 22.sp, fontWeight = FontWeight.Black)
        Text(label, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun Badges(cards: List<CardEntity>, totalQty: Int) {
    val shiny = cards.any { r -> listOf("holo", "rara", "rare", "ultra", "ilustración", "illustration", "secret", "secreta", "hiper", "hyper").any { r.rarity.contains(it, true) } }
    val treasure = cards.any { it.priceEur >= 10.0 }
    val badges = listOf(
        "🥚 Primera carta" to (totalQty >= 1),
        "🎒 5 cartas" to (totalQty >= 5),
        "👑 10 cartas" to (totalQty >= 10),
        "🏆 50 cartas" to (totalQty >= 50),
        "✨ Carta brillante" to shiny,
        "💎 Tesoro (+10 €)" to treasure,
    )
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        badges.forEach { (label, unlocked) ->
            Text(
                label,
                color = if (unlocked) Navy else Muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (unlocked) Yellow else NavyLight)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun AlbumTile(c: CardEntity, onClick: () -> Unit, onFav: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).background(NavyLight).clickable(onClick = onClick).padding(8.dp)
    ) {
        Box {
            val url = cardImageUrl(c.imageUrl, large = true)
            if (url != null) {
                AsyncImage(
                    model = url, contentDescription = c.name, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().aspectRatio(63f / 88f)
                )
            } else {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(63f / 88f).clip(RoundedCornerShape(8.dp)).background(Navy),
                    contentAlignment = Alignment.Center
                ) { Text("🃏", fontSize = 40.sp) }
            }
            Text(
                if (c.favorite) "⭐" else "☆",
                fontSize = 24.sp,
                color = if (c.favorite) Yellow else Color.White,
                modifier = Modifier.align(Alignment.TopEnd).clickable(onClick = onFav).padding(4.dp)
            )
            if (c.qty > 1) {
                Text(
                    "x${c.qty}", color = Navy, fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.TopStart).clip(RoundedCornerShape(8.dp)).background(Yellow).padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Text(c.name, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
        Text(listOf(c.setName, c.number).filter { it.isNotBlank() }.joinToString(" · "), color = Muted, fontSize = 11.sp, maxLines = 1)
        Text(euros(c.priceEur), color = Green, fontWeight = FontWeight.Black, fontSize = 16.sp)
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
                val big = cardImageUrl(c.imageUrl, large = true)
                if (big != null) {
                    AsyncImage(
                        model = big, contentDescription = c.name, contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().aspectRatio(63f / 88f).clip(RoundedCornerShape(10.dp))
                    )
                } else {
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
