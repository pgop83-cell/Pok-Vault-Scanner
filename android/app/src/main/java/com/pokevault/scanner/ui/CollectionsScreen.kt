package com.pokevault.scanner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pokevault.core.TcgBrief
import com.pokevault.scanner.AppViewModel
import com.pokevault.scanner.data.CardEntity
import com.pokevault.scanner.data.WishEntity
import com.pokevault.scanner.net.SetDetail
import com.pokevault.scanner.net.SetInfo

private enum class CollPage { SETS, SET, WISHLIST, STATS }

/** Pestaña "Colecciones": colecciones con porcentaje, cartas que faltan, lista de deseos y estadísticas. */
@Composable
fun CollectionsScreen(vm: AppViewModel) {
    var page by rememberSaveable { mutableStateOf(CollPage.SETS) }
    var openSetId by rememberSaveable { mutableStateOf<String?>(null) }

    BackHandler(enabled = page != CollPage.SETS) {
        page = CollPage.SETS
        openSetId = null
        vm.openSet(null)
    }

    DoodleBackground(Modifier.fillMaxSize()) {
        when (page) {
            CollPage.SETS -> SetsList(
                vm,
                onOpen = { id -> openSetId = id; vm.openSet(id); page = CollPage.SET },
                onWishlist = { page = CollPage.WISHLIST },
                onStats = { page = CollPage.STATS },
            )
            CollPage.SET -> SetPage(vm, onBack = { page = CollPage.SETS; openSetId = null; vm.openSet(null) })
            CollPage.WISHLIST -> WishlistPage(vm, onBack = { page = CollPage.SETS })
            CollPage.STATS -> StatsPage(vm, onBack = { page = CollPage.SETS })
        }
    }
}

private fun logoUrl(base: String?) = base?.let { "$it.webp" }

/** Cuántas cartas distintas de cada colección hay en el baúl. */
private fun ownedBySet(cards: List<CardEntity>, vm: AppViewModel): Map<String, Set<String>> =
    cards.mapNotNull { it.tcgId }.groupBy { vm.setIdOf(it) }.mapValues { it.value.toSet() }

@Composable
private fun SetsList(vm: AppViewModel, onOpen: (String) -> Unit, onWishlist: () -> Unit, onStats: () -> Unit) {
    val sets by vm.sets.collectAsState()
    val error by vm.setsError.collectAsState()
    val cards by vm.cards.collectAsState()
    val wishes by vm.wishlist.collectAsState()
    var filter by remember { mutableStateOf("") }
    var onlyStarted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.loadSets() }
    val owned = remember(cards) { ownedBySet(cards, vm) }
    val buddy = remember { Buddies.random() }

    LazyVerticalGrid(
        columns = GridCells.Fixed(1),
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(Modifier.padding(top = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("📚 Colecciones", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                    BuddyGif(Buddies.assetUrl(buddy), 64.dp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                    BigButton("💝 La quiero (${wishes.size})", PokeRed, Modifier.weight(1f), onWishlist)
                    BigButton("📊 Estadísticas", Purple, Modifier.weight(1f), onStats)
                }
                OutlinedTextField(
                    value = filter, onValueChange = { filter = it }, singleLine = true,
                    label = { Text("Buscar colección") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                FilterChip(
                    selected = onlyStarted, onClick = { onlyStarted = !onlyStarted },
                    label = { Text("⭐ Solo las que he empezado") }, modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        val list = sets
        when {
            error -> item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                    SpeechBubble("No puedo cargar las colecciones. ¿Hay internet?")
                    Button(onClick = { vm.loadSets(force = true) }, modifier = Modifier.padding(top = 10.dp)) { Text("Reintentar") }
                }
            }
            list == null -> item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                    CircularProgressIndicator(color = Orange)
                    Text("Cargando colecciones...", color = Muted, modifier = Modifier.padding(top = 8.dp))
                }
            }
            else -> {
                val shown = list
                    .filter { filter.isBlank() || it.name.contains(filter, true) }
                    .filter { !onlyStarted || (owned[it.id]?.isNotEmpty() == true) }
                items(shown, key = { it.id }) { s -> SetRow(s, owned[s.id]?.size ?: 0) { onOpen(s.id) } }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
internal fun BigButton(text: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.height(52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        shape = RoundedCornerShape(16.dp)
    ) { Text(text, fontWeight = FontWeight.Black, fontSize = 15.sp, maxLines = 1) }
}

@Composable
private fun SetRow(s: SetInfo, have: Int, onClick: () -> Unit) {
    val total = if (s.official > 0) s.official else s.total
    val progress = if (total > 0) (have.toFloat() / total).coerceIn(0f, 1f) else 0f
    val complete = total > 0 && have >= total
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (complete) Yellow else CardWhite)
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Box(Modifier.width(90.dp).height(48.dp), contentAlignment = Alignment.Center) {
            if (s.logo != null) {
                AsyncImage(model = logoUrl(s.logo), contentDescription = s.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            } else {
                Text("📦", fontSize = 30.sp)
            }
        }
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(s.name, color = Ink, fontWeight = FontWeight.Black, fontSize = 15.sp, maxLines = 1)
            Text(
                if (complete) "🏆 ¡Completa!" else if (have > 0) "¡Llevas $have de $total!" else "$total cartas",
                color = if (have > 0) Green else Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp
            )
            LinearProgressIndicator(
                progress = { progress }, color = Green, trackColor = SkyDeep,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(8.dp).clip(RoundedCornerShape(4.dp))
            )
        }
        Text("${(progress * 100).toInt()}%", color = Ink, fontWeight = FontWeight.Black, modifier = Modifier.padding(start = 8.dp))
    }
}

/** Matriz para pintar en blanco y negro las cartas que faltan. */
private val grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
private fun SetPage(vm: AppViewModel, onBack: () -> Unit) {
    val detail by vm.setDetail.collectAsState()
    val cards by vm.cards.collectAsState()
    val wishes by vm.wishlist.collectAsState()
    var onlyMissing by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<TcgBrief?>(null) }
    val qtyById = remember(cards) { cards.filter { it.tcgId != null }.groupBy { it.tcgId!! }.mapValues { e -> e.value.sumOf { it.qty } } }
    val wishIds = remember(wishes) { wishes.map { it.tcgId }.toSet() }

    val d = detail
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(top = 8.dp)) {
                TextButton(onClick = onBack) { Text("⬅️ Volver a colecciones", color = Ink, fontWeight = FontWeight.Bold) }
                if (d == null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                        BuddyGif(Buddies.assetUrl(Buddies.all.first()), 100.dp)
                        CircularProgressIndicator(color = Orange)
                    }
                } else {
                    SetHeader(d, d.cards.count { (qtyById[it.id] ?: 0) > 0 })
                    FilterChip(
                        selected = onlyMissing, onClick = { onlyMissing = !onlyMissing },
                        label = { Text("🔍 Ver solo las que me faltan") }
                    )
                }
            }
        }
        if (d != null) {
            val shown = if (onlyMissing) d.cards.filter { (qtyById[it.id] ?: 0) == 0 } else d.cards
            items(shown, key = { it.id }) { b ->
                SetCardTile(b, qtyById[b.id] ?: 0, b.id in wishIds) { selected = b }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(24.dp)) }
    }

    selected?.let { b ->
        val have = qtyById[b.id] ?: 0
        val wished = b.id in wishIds
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(b.name) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CardImage(b.image, null, Modifier.fillMaxWidth().aspectRatio(63f / 88f).clip(RoundedCornerShape(10.dp)))
                    Text(
                        if (have > 0) "✅ ¡Ya la tienes! (x$have)" else "Todavía no la tienes",
                        color = if (have > 0) Green else Muted, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.addFromSet(b); selected = null }) { Text(if (have > 0) "➕ Tengo otra" else "➕ ¡La tengo!") }
            },
            dismissButton = {
                TextButton(onClick = { vm.toggleWish(b, d?.info?.name ?: ""); selected = null }) {
                    Text(if (wished) "💔 Ya no la quiero" else "💝 ¡La quiero!", color = PokeRed)
                }
            }
        )
    }
}

@Composable
private fun SetHeader(d: SetDetail, have: Int) {
    val total = if (d.info.official > 0) d.info.official else d.cards.size
    val progress = if (total > 0) (have.toFloat() / total).coerceIn(0f, 1f) else 0f
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (d.info.logo != null) {
            AsyncImage(model = logoUrl(d.info.logo), contentDescription = d.info.name, contentScale = ContentScale.Fit, modifier = Modifier.height(70.dp).fillMaxWidth())
        }
        Text(d.info.name, color = Ink, fontWeight = FontWeight.Black, fontSize = 20.sp, textAlign = TextAlign.Center)
        listOfNotNull(d.serieName, d.releaseDate).joinToString(" · ").takeIf { it.isNotBlank() }?.let {
            Text(it, color = Muted, fontSize = 12.sp)
        }
        Text(
            if (have >= total && total > 0) "🏆 ¡Colección completa!" else "¡Llevas $have de $total! (${(progress * 100).toInt()}%)",
            color = Green, fontWeight = FontWeight.Black, fontSize = 18.sp, modifier = Modifier.padding(top = 6.dp)
        )
        LinearProgressIndicator(
            progress = { progress }, color = Green, trackColor = SkyDeep,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(12.dp).clip(RoundedCornerShape(6.dp))
        )
        if (total - have in 1..5) {
            Text("¡Solo te faltan ${total - have}! 💪", color = Orange, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun SetCardTile(b: TcgBrief, have: Int, wished: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(CardWhite)
            .then(if (have > 0) Modifier.border(3.dp, Green, RoundedCornerShape(10.dp)) else Modifier)
            .clickable(onClick = onClick)
            .padding(3.dp)
    ) {
        val url = cardImageUrl(b.image, large = false)
        if (url != null) {
            AsyncImage(
                model = url, contentDescription = b.name, contentScale = ContentScale.Fit,
                colorFilter = if (have > 0) null else grayscale,
                modifier = Modifier.fillMaxWidth().aspectRatio(63f / 88f).alpha(if (have > 0) 1f else 0.45f)
            )
        } else {
            Box(
                Modifier.fillMaxWidth().aspectRatio(63f / 88f).alpha(if (have > 0) 1f else 0.5f).background(SkyDeep),
                contentAlignment = Alignment.Center
            ) { Text(b.name, color = Ink, fontSize = 11.sp, textAlign = TextAlign.Center) }
        }
        Text(
            "#${b.localId}", color = Ink, fontSize = 10.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.BottomStart).clip(RoundedCornerShape(6.dp)).background(Color(0xCCFFFFFF)).padding(horizontal = 4.dp)
        )
        if (have > 1) {
            Text(
                "x$have", color = Ink, fontWeight = FontWeight.Black, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.TopStart).clip(RoundedCornerShape(6.dp)).background(Yellow).padding(horizontal = 4.dp)
            )
        }
        if (wished) {
            Text("💝", fontSize = 18.sp, modifier = Modifier.align(Alignment.TopEnd))
        }
    }
}

@Composable
private fun WishlistPage(vm: AppViewModel, onBack: () -> Unit) {
    val wishes by vm.wishlist.collectAsState()
    var selected by remember { mutableStateOf<WishEntity?>(null) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(top = 8.dp)) {
                TextButton(onClick = onBack) { Text("⬅️ Volver", color = Ink, fontWeight = FontWeight.Bold) }
                Text("💝 Las cartas que quiero", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Black)
                if (wishes.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 16.dp)) {
                        BuddyGif(Buddies.assetUrl(Buddies.all.first { it.dex == 39 }), 90.dp)
                        SpeechBubble("Entra en una colección y toca una carta que te falte para pedirla. ¡Ideal para regalos!")
                    }
                }
            }
        }
        items(wishes, key = { it.tcgId }) { w ->
            Column(
                Modifier.clip(RoundedCornerShape(16.dp)).background(CardWhite).border(3.dp, PokeRed, RoundedCornerShape(16.dp))
                    .clickable { selected = w }.padding(6.dp)
            ) {
                CardImage(w.imageUrl, null, Modifier.fillMaxWidth().aspectRatio(63f / 88f).clip(RoundedCornerShape(10.dp)))
                Text(w.name, color = Ink, fontWeight = FontWeight.Black, maxLines = 1)
                Text(listOf(w.setName, "#${w.number}").filter { it.isNotBlank() }.joinToString(" · "), color = Muted, fontSize = 11.sp, maxLines = 1)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(24.dp)) }
    }
    selected?.let { w ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(w.name) },
            text = { Text("¿Ya la has conseguido?") },
            confirmButton = {
                TextButton(onClick = {
                    vm.addFromSet(TcgBrief(w.tcgId, w.number, w.name, w.imageUrl)); selected = null
                }) { Text("🎉 ¡Ya la tengo!") }
            },
            dismissButton = {
                TextButton(onClick = { vm.removeWish(w); selected = null }) { Text("Quitar de la lista", color = PokeRed) }
            }
        )
    }
}

@Composable
private fun StatsPage(vm: AppViewModel, onBack: () -> Unit) {
    val cards by vm.cards.collectAsState()
    val history by vm.history.collectAsState()
    val sets by vm.sets.collectAsState()
    LaunchedEffect(Unit) { vm.loadSets() }

    val totalQty = cards.sumOf { it.qty }
    val totalValue = cards.sumOf { it.priceEur * it.qty }
    val top = cards.maxByOrNull { it.priceEur }
    val byType = cards.groupBy { it.types.split(",").firstOrNull()?.trim().orEmpty().ifBlank { "—" } }
        .mapValues { e -> e.value.sumOf { it.qty } }.toList().sortedByDescending { it.second }
    val byRarity = cards.groupBy { it.rarity.ifBlank { "Sin rareza" } }
        .mapValues { e -> e.value.sumOf { it.qty } }.toList().sortedByDescending { it.second }
    val owned = ownedBySet(cards, vm)
    val completed = sets.orEmpty().count { s ->
        val total = if (s.official > 0) s.official else s.total
        total > 0 && (owned[s.id]?.size ?: 0) >= total
    }

    LazyVerticalGrid(columns = GridCells.Fixed(1), modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.padding(top = 8.dp)) {
                TextButton(onClick = onBack) { Text("⬅️ Volver", color = Ink, fontWeight = FontWeight.Bold) }
                Text("📊 Mis estadísticas", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Black)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox("🃏", "$totalQty", "cartas", Purple, Modifier.weight(1f))
                StatBox("💶", euros(totalValue), "valor", Green, Modifier.weight(1.3f))
                StatBox("🏆", "$completed", "completas", Orange, Modifier.weight(1f))
            }
        }
        if (top != null) item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).padding(10.dp)
            ) {
                CardImage(top.imageUrl, top.dexId, Modifier.width(80.dp).aspectRatio(63f / 88f).clip(RoundedCornerShape(8.dp)), large = false)
                Column(Modifier.padding(start = 12.dp)) {
                    Text("💎 Tu carta más valiosa", color = Muted, fontWeight = FontWeight.Bold)
                    Text(top.name, color = Ink, fontWeight = FontWeight.Black, fontSize = 20.sp)
                    Text(euros(top.priceEur), color = Green, fontWeight = FontWeight.Black, fontSize = 22.sp)
                }
            }
        }
        item { ValueChart(history.map { it.day to it.valueEur }) }
        item { Breakdown("🌈 Por tipo", byType.map { (k, v) -> typeLabel(k) to v }, colorFor = { typeColor(it) }) }
        item { Breakdown("✨ Por rareza", byRarity, colorFor = { Purple }) }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun StatBox(icon: String, value: String, label: String, color: Color, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(color).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(icon, fontSize = 22.sp)
        Text(value, color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp, maxLines = 1)
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Breakdown(title: String, rows: List<Pair<String, Int>>, colorFor: (String) -> Color) {
    if (rows.isEmpty()) return
    val max = rows.maxOf { it.second }.coerceAtLeast(1)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).padding(12.dp)) {
        Text(title, color = Ink, fontWeight = FontWeight.Black, fontSize = 18.sp)
        rows.take(10).forEach { (label, n) ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Text(label, color = Ink, fontSize = 13.sp, maxLines = 1, modifier = Modifier.width(120.dp))
                Box(
                    Modifier.weight(1f).height(16.dp).clip(RoundedCornerShape(8.dp)).background(SkyDeep)
                ) {
                    Box(Modifier.fillMaxWidth(n.toFloat() / max).height(16.dp).clip(RoundedCornerShape(8.dp)).background(colorFor(label)))
                }
                Text("$n", color = Ink, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

/** Gráfica sencilla del valor del baúl por días. */
@Composable
private fun ValueChart(points: List<Pair<String, Double>>) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).padding(12.dp)) {
        Text("📈 Cómo crece tu baúl", color = Ink, fontWeight = FontWeight.Black, fontSize = 18.sp)
        if (points.size < 2) {
            Text(
                "La gráfica aparecerá cuando guardes cartas o actualices precios en días distintos.",
                color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)
            )
            return@Column
        }
        val maxV = points.maxOf { it.second }.coerceAtLeast(0.01)
        Canvas(Modifier.fillMaxWidth().height(140.dp).padding(top = 10.dp)) {
            val stepX = size.width / (points.size - 1)
            val path = Path()
            points.forEachIndexed { i, (_, v) ->
                val x = i * stepX
                val y = size.height - (v / maxV).toFloat() * size.height
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, Green, style = Stroke(width = 8f))
            points.forEachIndexed { i, (_, v) ->
                drawCircle(Orange, 9f, Offset(i * stepX, size.height - (v / maxV).toFloat() * size.height))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text(points.first().first, color = Muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text("${points.last().first} · ${euros(points.last().second)}", color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}
