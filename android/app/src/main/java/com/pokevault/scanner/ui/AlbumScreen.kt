package com.pokevault.scanner.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pokevault.core.RewardState
import com.pokevault.core.Variant
import com.pokevault.scanner.AppViewModel
import com.pokevault.scanner.data.CardEntity
import com.pokevault.scanner.data.badgesOf
import com.pokevault.scanner.data.isShiny
import java.text.DateFormat
import java.util.Date

private enum class SortMode(val label: String) { VALUE("💶 Valor"), RECENT("🕒 Nuevas"), HP("❤️ PS"), NAME("🔤 Nombre") }

@Composable
fun AlbumScreen(vm: AppViewModel, onDuel: () -> Unit, onChest: () -> Unit) {
    val cards by vm.cards.collectAsState()
    val busy by vm.busy.collectAsState()
    val rewards by vm.rewards.collectAsState()
    var open by remember { mutableStateOf<CardEntity?>(null) }

    AlbumList(cards, busy, rewards, onDuel, onChest, onOpen = { open = it }, onFav = { vm.toggleFavorite(it) })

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
internal fun AlbumList(
    cards: List<CardEntity>, busy: String?, rewards: RewardState,
    onDuel: () -> Unit, onChest: () -> Unit, onOpen: (CardEntity) -> Unit, onFav: (CardEntity) -> Unit,
) {
    var filter by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(SortMode.VALUE) }
    var favOnly by remember { mutableStateOf(false) }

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
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(top = 12.dp)) {
                ScreenHeader("Mi baúl") { PokeArt(headerBuddy.dex, 76.dp) }
                StarMeter(rewards, Modifier.padding(top = 4.dp), onChest)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                    Stat("cartas", "$totalQty", Purple, Modifier.weight(1f))
                    Stat("valor total", euros(totalValue), Green, Modifier.weight(1.4f))
                }
                CandyButton("¡Choque de Baúles!", Pink, Modifier.fillMaxWidth().padding(top = 8.dp), icon = "duel", fontSize = 21.sp, minHeight = 62.dp, onClick = onDuel)
                Badges(cards)
                busy?.let { SpeechBubble(it, Modifier.padding(top = 6.dp)) }
                SearchField(filter, { filter = it }, "Buscar en mi baúl", Modifier.padding(top = 10.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CandyChip("⭐ Favoritas", favOnly) { favOnly = !favOnly }
                    SortMode.entries.forEach { m ->
                        CandyChip(m.label, sort == m) { sort = m }
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    PokeArt(25, 170.dp)
                    SpeechBubble(if (cards.isEmpty()) "¡Tu baúl está vacío! Vamos a escanear tu primera carta" else "Ninguna carta coincide. ¡Prueba otra búsqueda!")
                }
            }
        }
        items(shown, key = { it.id }) { c -> AlbumTile(c, onClick = { onOpen(c) }, onFav = { onFav(c) }) }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun Stat(label: String, value: String, color: Color, modifier: Modifier) {
    Column(
        modifier.candySurface(color.lighter(.12f), color.darker(.12f)).padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        GameTitle(value, 27.sp, outline = color.darker(.55f), maxLines = 1)
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Badges(cards: List<CardEntity>) {
    val badges = remember(cards) { badgesOf(cards) }
    val almost = badges.filter { !it.unlocked && it.progress >= 0.6f }
    CandyPanel(Modifier.padding(top = 10.dp)) {
        Text("Mis insignias (${badges.count { it.unlocked }}/${badges.size})", color = Ink, fontWeight = FontWeight.Black, fontSize = 18.sp)
        Text(
            if (almost.isNotEmpty()) "¡Casi lo tienes! ${almost.joinToString { it.icon + " " + it.name }}" else "Cada insignia te regala un baúl",
            color = Color(0xFFD96A00), fontWeight = FontWeight.Bold, fontSize = 13.sp
        )
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            badges.forEach { b ->
                Column(
                    Modifier.width(94.dp)
                        .candySurface(if (b.unlocked) Color(0xFFFFE97A) else Color(0xFFF1EAFF), if (b.unlocked) Orange else Color(0xFFD8C2FF), 18.dp)
                        .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(b.icon, fontSize = 30.sp, modifier = Modifier.alpha(if (b.unlocked) 1f else 0.35f))
                    Text(b.name, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
                    if (!b.unlocked) {
                        CandyBar(b.progress, Green, Modifier.padding(top = 4.dp), height = 10.dp)
                        Text("${b.have.coerceAtMost(b.need)}/${b.need}", color = Muted, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun AlbumTile(c: CardEntity, onClick: () -> Unit, onFav: () -> Unit) {
    // Cada carta aparece con un saltito.
    val pop = remember { Animatable(.8f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = .5f, stiffness = 380f)) }
    Column(
        Modifier
            .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
            .candySurface(Color.White, typeColor(c.types), 20.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable { Sfx.play("pop"); onClick() }
            .padding(start = 7.dp, end = 7.dp, top = 7.dp, bottom = 9.dp)
    ) {
        Box {
            // Imagen oficial de la carta a tamaño grande (nunca la foto de la cámara).
            CardImage(
                base = c.imageUrl, dexId = c.dexId,
                modifier = Modifier.fillMaxWidth().aspectRatio(63f / 88f).clip(RoundedCornerShape(12.dp)).holoShine(c.isShiny || c.priceEur >= 5, c.id.hashCode())
            )
            Box(
                Modifier.align(Alignment.TopEnd).padding(3.dp).size(42.dp).clip(RoundedCornerShape(50)).background(Color(0xD9FFFFFF)).clickable { Sfx.play("star"); onFav() },
                contentAlignment = Alignment.Center
            ) { Art("star", Modifier.size(32.dp).alpha(if (c.favorite) 1f else .28f)) }
            if (c.qty > 1) CountBadge("x${c.qty}", Modifier.align(Alignment.TopStart).padding(3.dp))
            Text(
                euros(c.priceEur), color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF14894F))
                    .border(2.dp, Color.White, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        Text(c.name, color = Ink, fontWeight = FontWeight.Black, fontSize = 16.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp, start = 2.dp))
    }
}

@Composable
private fun CardDetailDialog(vm: AppViewModel, c: CardEntity, onClose: () -> Unit) {
    var editingPrice by remember { mutableStateOf(false) }
    var priceText by remember { mutableStateOf(String.format(java.util.Locale.US, "%.2f", c.priceEur)) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleteWord by remember { mutableStateOf("") }

    CandyDialog(c.name, onClose) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            CardImage(
                base = c.imageUrl, dexId = c.dexId,
                modifier = Modifier.fillMaxWidth(.86f).aspectRatio(63f / 88f).clip(RoundedCornerShape(14.dp)).holoShine(true)
            )
            c.dexId?.let { PokeArt(it, 120.dp, Modifier.align(Alignment.BottomEnd)) }
        }
        if (c.imageUrl == null) CandyButton("Buscar carátula", Blue, Modifier.fillMaxWidth()) { vm.findCoverFor(c) }
        val variantLabel = runCatching { Variant.valueOf(c.variant).label }.getOrDefault(c.variant)
        CandyPanel {
            GameTitle(euros(c.priceEur * c.qty), 32.sp, color = Green, outline = Color.White)
            if (c.qty > 1) Text("${euros(c.priceEur)} cada una", color = Ink, fontWeight = FontWeight.Bold)
            Text(listOf(c.setName, c.number, c.rarity, variantLabel).filter { it.isNotBlank() }.joinToString(" · "), color = Ink, fontSize = 14.sp)
            if (c.hp > 0 || c.types.isNotBlank()) {
                Text(
                    listOfNotNull(kindLabel(c.kind), c.hp.takeIf { it > 0 }?.let { "PS $it" }, c.types.split(",").filter { it.isNotBlank() }.joinToString(", ") { typeLabel(it) }.ifBlank { null }).joinToString(" · "),
                    color = Ink, fontSize = 14.sp
                )
            }
            Text(
                "${c.priceSource}${if (c.priceApprox) " (aprox.)" else ""} · " + DateFormat.getDateInstance(DateFormat.SHORT).format(Date(c.priceUpdatedAt)),
                color = Muted, fontSize = 12.sp
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Tengo", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            QtyPicker(c.qty) { vm.changeQty(c, it) }
        }
        if (c.tcgId != null) CandyButton("Actualizar precio", Blue, Modifier.fillMaxWidth()) { vm.refreshPrices(c) }
        TextButton(onClick = { editingPrice = !editingPrice }) { Text("✏️ Poner precio a mano", color = Ink) }
        if (editingPrice) {
            OutlinedTextField(
                value = priceText, onValueChange = { priceText = it }, singleLine = true, shape = RoundedCornerShape(16.dp),
                label = { Text("Euros") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
            )
            CandyButton("Guardar precio", Green, Modifier.fillMaxWidth()) {
                priceText.replace(',', '.').toDoubleOrNull()?.let { vm.setPrice(c, it) }
                editingPrice = false
            }
        }
        TextButton(onClick = { confirmDelete = !confirmDelete }) { Text("🗑️ Quitar del baúl", color = Color(0xFFD42F45)) }
        if (confirmDelete) {
            Text("Para quitarla, escribe ELIMINAR:", color = Ink, fontSize = 13.sp)
            OutlinedTextField(value = deleteWord, onValueChange = { deleteWord = it }, singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
            CandyButton("Quitar carta", PokeRed, Modifier.fillMaxWidth(), enabled = deleteWord.trim() == "ELIMINAR") { vm.delete(c); onClose() }
        }
    }
}

/** Menos, cantidad y más. [onChange] recibe -1 o +1. */
@Composable
internal fun QtyPicker(qty: Int, onChange: (Int) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    CandyButton("−", Purple, Modifier.size(52.dp), enabled = qty > 1, fontSize = 24.sp, minHeight = 52.dp) { onChange(-1) }
    Text("$qty", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Black)
    CandyButton("+", Purple, Modifier.size(52.dp), fontSize = 24.sp, minHeight = 52.dp) { onChange(1) }
}

/** Buscador con fondo blanco, para que se lea sobre cualquier mundo. */
@Composable
internal fun SearchField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) = OutlinedTextField(
    value = value, onValueChange = onChange, singleLine = true, placeholder = { Text("🔍 $label", color = Muted) }, shape = RoundedCornerShape(20.dp),
    colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, focusedBorderColor = Purple, unfocusedBorderColor = Color(0xFFD8C2FF),
    ),
    modifier = modifier.fillMaxWidth()
)
