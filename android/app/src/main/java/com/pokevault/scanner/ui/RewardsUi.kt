package com.pokevault.scanner.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pokevault.core.Prize
import com.pokevault.core.RewardState
import com.pokevault.core.World
import com.pokevault.scanner.AppViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Nombres de los 151 Pokémon de las pegatinas (los mismos datos que la mascota). */
object Dex {
    private var names: List<String>? = null

    fun name(context: Context, dex: Int): String {
        val list = names ?: runCatching {
            val arr = JSONArray(context.assets.open("pet/dex.json").bufferedReader().use { it.readText() })
            List(arr.length()) { arr.getJSONArray(it).getString(0) }
        }.getOrDefault(emptyList()).also { names = it }
        return list.getOrNull(dex - 1) ?: "Pokémon $dex"
    }
}

// ---------- Abrir un baúl ----------

private const val TAPS = 3

/** Pantalla para abrir baúles: tres toques, estalla y sale el premio. */
@Composable
fun ChestOverlay(vm: AppViewModel, onClose: () -> Unit) {
    val state by vm.rewards.collectAsState()
    BackHandler(onBack = onClose)
    ChestContent(state, open = vm::openChest, onUseWorld = vm::chooseWorld, onClose = onClose)
}

@Composable
internal fun ChestContent(
    state: RewardState, open: () -> Prize?, onUseWorld: (World) -> Unit, onClose: () -> Unit, startPrize: Prize? = null,
) {
    var taps by remember { mutableIntStateOf(0) }
    var prize by remember { mutableStateOf(startPrize) }
    val shake = remember { Animatable(0f) }
    val burst = remember { Animatable(if (startPrize != null) .45f else 0f) }
    val rise = remember { Animatable(if (startPrize != null) 1f else 0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val sparks = remember { List(60) { Triple(Random.nextFloat() * 6.283f, .4f + Random.nextFloat() * .8f, confettiColors.random()) } }

    fun tap() {
        if (prize != null || state.chests <= 0) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        taps++
        if (taps < TAPS) {
            Sfx.play("shake", rate = .9f + taps * .15f)
            scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(450, easing = LinearEasing)) }
        } else {
            prize = open()
            Sfx.play("open")
            scope.launch { burst.snapTo(0f); burst.animateTo(1f, tween(2200, easing = FastOutSlowInEasing)) }
            scope.launch { rise.snapTo(0f); rise.animateTo(1f, spring(dampingRatio = .55f, stiffness = 90f)) }
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xE6321063)).clickable(remember { MutableInteractionSource() }, null) { tap() },
        contentAlignment = Alignment.Center
    ) {
        Rays(Modifier.size(620.dp).graphicsLayer { alpha = if (prize != null) .75f else .3f + taps * .12f }, Color(0xFFFFD84A))
        CloseButton(onClose, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(14.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
            val p = prize
            GameTitle(
                when {
                    p is Prize.Sticker && p.shiny -> "¡PEGATINA BRILLANTE!"
                    p is Prize.Sticker -> "¡Pegatina nueva!"
                    p is Prize.NewWorld -> "¡Mundo nuevo!"
                    state.chests <= 0 -> "¡No quedan baúles!"
                    else -> "¡Baúl sorpresa!"
                }, 34.sp, color = Yellow, align = TextAlign.Center
            )
            Box(Modifier.fillMaxWidth().height(400.dp), contentAlignment = Alignment.BottomCenter) {
                Art(
                    if (p == null) "chest" else "chest_open",
                    Modifier.size(if (p == null) 270.dp else 230.dp).graphicsLayer {
                        val k = shake.value
                        rotationZ = sin(k * 34f) * 11f * k
                        val s = 1f + k * .08f + taps * .04f
                        scaleX = s; scaleY = s
                    }
                )
                if (p != null) {
                    Box(
                        Modifier.align(Alignment.TopCenter).graphicsLayer {
                            val k = rise.value
                            translationY = (1f - k) * 190.dp.toPx()
                            scaleX = .2f + .8f * k; scaleY = .2f + .8f * k
                            rotationZ = (1f - k) * -30f
                        }
                    ) { PrizeArt(p, 220.dp) }
                }
                Canvas(Modifier.fillMaxSize()) {
                    val k = burst.value
                    if (k <= 0f || k >= 1f) return@Canvas
                    val from = Offset(size.width / 2, size.height * .62f)
                    sparks.forEach { (a, speed, color) ->
                        val d = speed * size.width * .75f * k
                        val at = Offset(from.x + cos(a) * d, from.y + sin(a) * d + size.height * .5f * k * k)
                        drawPath(starPath(at, 11.dp.toPx() * (1 - k) + 2f, k * 7), color)
                    }
                }
            }
            when {
                p != null -> {
                    val context = LocalContext.current
                    GameTitle(
                        when (p) { is Prize.Sticker -> Dex.name(context, p.dex); is Prize.NewWorld -> p.world.label },
                        30.sp, Modifier.padding(top = 6.dp), align = TextAlign.Center
                    )
                    Column(Modifier.padding(top = 14.dp).width(290.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (p is Prize.NewWorld) CandyButton("¡Ir a este mundo!", Blue, Modifier.fillMaxWidth()) { onUseWorld(p.world); onClose() }
                        if (state.chests > 0) {
                            CandyButton("Abrir otro (${state.chests})", Pink, Modifier.fillMaxWidth(), icon = "chest") { taps = 0; prize = null }
                        }
                        CandyButton("¡Genial!", Green, Modifier.fillMaxWidth(), onClick = onClose)
                    }
                }
                state.chests > 0 -> GameTitle(
                    listOf("Tócalo para abrirlo", "¡Otra vez!", "¡Una más!")[taps.coerceIn(0, 2)], 24.sp, Modifier.padding(top = 18.dp), align = TextAlign.Center
                )
                else -> GameTitle("Escanea cartas para ganar estrellas", 20.sp, Modifier.padding(top = 18.dp), align = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun PrizeArt(p: Prize, size: Dp) {
    when (p) {
        is Prize.Sticker -> Sticker(p.dex, p.shiny, size)
        is Prize.NewWorld -> Art(
            p.world.art(),
            Modifier.width(size * .72f).height(size).candySurface(Color.White, Yellow, 24.dp).padding(6.dp).clip(RoundedCornerShape(18.dp)),
            ContentScale.Crop
        )
    }
}

private val white = ColorFilter.tint(Color.White)

/** Pegatina: el Pokémon con su borde blanco recortado. */
@Composable
fun Sticker(dex: Int, shiny: Boolean, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        val inner = size * .88f
        val edge = size * .028f
        for (i in 0 until 12) {
            val a = i * Math.PI / 6
            PokeArt(dex, inner, Modifier.offset(edge * cos(a).toFloat(), edge * sin(a).toFloat()), shiny, animated = false, colorFilter = white)
        }
        PokeArt(dex, inner, Modifier, shiny, animated = false)
        if (shiny) {
            Art("star", Modifier.align(Alignment.TopEnd).size(size * .24f))
        }
    }
}

// ---------- Colección de pegatinas ----------

@Composable
fun StickersScreen(vm: AppViewModel, onChest: () -> Unit, onBack: () -> Unit) {
    val state by vm.rewards.collectAsState()
    BackHandler(onBack = onBack)
    StickersContent(state, onChest, vm::chooseWorld, onBack)
}

@Composable
internal fun StickersContent(state: RewardState, onChest: () -> Unit, onWorld: (World) -> Unit, onBack: () -> Unit) {
    var shiny by rememberSaveable { mutableStateOf(false) }
    var big by remember { mutableStateOf<Int?>(null) }
    val context = LocalContext.current
    val normalCount = state.stickers.count { !it.endsWith("s") }
    val shinyCount = state.stickers.size - normalCount

    LazyVerticalGrid(
        columns = GridCells.Fixed(3), modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ScreenHeader("Mis premios", onBack = onBack)
                StarMeter(state, onChest = onChest)
                CandyPanel {
                    Text("Elige tu mundo", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Black)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        World.entries.forEach { w -> WorldTile(w, w in state.worlds, w == state.world) { onWorld(w) } }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CandyChip("Pegatinas $normalCount/151", !shiny) { shiny = false }
                    CandyChip("✨ Brillantes $shinyCount/151", shiny) { shiny = true }
                }
            }
        }
        items(RewardState.DEX.toList(), key = { it }) { dex ->
            val have = state.has(dex, shiny)
            Column(
                Modifier.candySurface(if (have) Color.White else Color(0xFFE9DEFF), if (have) (if (shiny) Yellow else Blue) else Color(0xFFC3ADEB), 18.dp)
                    .clip(RoundedCornerShape(18.dp)).clickable(enabled = have) { Sfx.play("pop"); big = dex }.padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PokeArt(
                    dex, 84.dp, Modifier.alpha(if (have) 1f else .28f), shiny && have, animated = false,
                    colorFilter = if (have) null else ColorFilter.tint(Color(0xFF5B3A96))
                )
                Text(
                    if (have) Dex.name(context, dex) else "?", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(24.dp)) }
    }
    big?.let { dex ->
        CandyDialog(Dex.name(context, dex), onDismiss = { big = null }) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Rays(Modifier.size(290.dp), Color(0xFFFFD84A))
                PokeArt(dex, 200.dp, shiny = shiny)
            }
        }
    }
}

@Composable
private fun WorldTile(w: World, unlocked: Boolean, selected: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(78.dp)) {
        Box(
            Modifier.fillMaxWidth().height(112.dp).candySurface(Color.White, if (selected) Green else Color(0xFFD8C2FF), 18.dp)
                .padding(4.dp).padding(bottom = 4.dp).clip(RoundedCornerShape(14.dp)).clickable(enabled = unlocked) { Sfx.play("pop"); onClick() },
            contentAlignment = Alignment.Center
        ) {
            Art(w.art(), Modifier.fillMaxSize().alpha(if (unlocked) 1f else .35f), ContentScale.Crop)
            if (!unlocked) Text("🔒", fontSize = 28.sp)
            if (selected) CountBadge("✓", Modifier.align(Alignment.TopEnd).padding(3.dp))
        }
        Text(w.label, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** Cabecera de una pantalla: volver (si procede), título y un Pokémon. */
@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        if (onBack != null) CandyButton("‹", Purple, Modifier.size(50.dp), fontSize = 32.sp, minHeight = 50.dp, onClick = onBack)
        GameTitle(title, 31.sp, Modifier.weight(1f), maxLines = 1)
        trailing()
    }
}

// ---------- Globo con regalo ----------

/** De vez en cuando sube un globo por la pantalla. Si se toca, explota y da una estrella. */
@Composable
fun BoxScope.GiftBalloon(enabled: Boolean, onPop: () -> Unit) {
    var flight by remember { mutableIntStateOf(0) }
    var popped by remember { mutableStateOf(false) }
    val up = remember { Animatable(0f) }
    LaunchedEffect(enabled) {
        flight = 0
        if (!enabled) return@LaunchedEffect
        delay(Random.nextLong(20_000, 45_000))
        while (true) {
            popped = false
            up.snapTo(0f)
            flight++
            up.animateTo(1f, tween(11_000, easing = LinearEasing))
            flight = -flight
            delay(Random.nextLong(70_000, 140_000))
            flight = -flight
        }
    }
    if (flight <= 0 || popped) return
    val lane = remember(flight) { .08f + Random.nextFloat() * .6f }
    BoxWithConstraints(Modifier.matchParentSize()) {
        val w = maxWidth
        val h = maxHeight
        Art(
            "balloon",
            Modifier.width(92.dp).height(141.dp).graphicsLayer {
                translationX = w.toPx() * lane + sin(up.value * 16f) * 20.dp.toPx()
                translationY = h.toPx() - up.value * (h + 141.dp).toPx()
                rotationZ = sin(up.value * 16f + 1f) * 6f
            }.clickable(remember { MutableInteractionSource() }, null) { popped = true; Sfx.play("pop", 1f, .7f); onPop() }
        )
    }
}

/** "+4 ★" que sube y se desvanece al ganar estrellas. */
@Composable
fun BoxScope.StarGainPopup(vm: AppViewModel) {
    val gain by vm.starGain.collectAsState()
    val k = remember { Animatable(1f) }
    var shownId by rememberSaveable { mutableStateOf(gain?.id ?: 0L) }
    LaunchedEffect(gain?.id) {
        val g = gain ?: return@LaunchedEffect
        if (g.id == shownId) return@LaunchedEffect
        shownId = g.id
        k.snapTo(0f)
        k.animateTo(1f, tween(1700, easing = LinearEasing))
    }
    val g = gain ?: return
    if (k.value >= 1f) return
    Row(
        Modifier.align(Alignment.Center).graphicsLayer {
            val pop = (k.value * 6f).coerceAtMost(1f)
            translationY = -k.value * 130.dp.toPx()
            alpha = ((1f - k.value) * 3f).coerceAtMost(1f)
            scaleX = pop; scaleY = pop
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        GameTitle("+${g.stars}", 46.sp, color = Yellow)
        Art("star", Modifier.size(58.dp))
    }
}
