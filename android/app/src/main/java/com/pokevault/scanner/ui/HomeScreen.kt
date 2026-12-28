package com.pokevault.scanner.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pokevault.core.RewardState
import com.pokevault.scanner.AppViewModel
import com.pokevault.scanner.data.CardEntity
import com.pokevault.scanner.data.TowersStore
import kotlinx.coroutines.launch

/** A dónde se puede ir desde la portada. */
class HomeActions(
    val scan: () -> Unit, val vault: () -> Unit, val duel: () -> Unit, val towers: () -> Unit, val stickers: () -> Unit,
    val settings: () -> Unit, val chest: () -> Unit, val gift: () -> Unit,
)

/** Portada: el Pokémon anfitrión, los premios y los botones grandes para jugar. */
@Composable
fun HomeScreen(vm: AppViewModel, go: HomeActions) {
    val cards by vm.cards.collectAsState()
    val rewards by vm.rewards.collectAsState()
    val matches by TowersStore.of(LocalContext.current).matches.collectAsState()
    HomeContent(cards, rewards, rewards.giftReady(vm.today()), go, turns = matches.count { !it.solo && it.news })
}

@Composable
internal fun HomeContent(cards: List<CardEntity>, rewards: RewardState, giftReady: Boolean, go: HomeActions, firstHost: Int? = null, turns: Int = 0) {
    // Hace de anfitrión un Pokémon de sus cartas; si aún no hay, uno de los acompañantes.
    var host by remember { mutableStateOf(firstHost) }
    val dex = host ?: remember(cards.isEmpty()) { cards.mapNotNull { it.dexId }.randomOrNull() ?: Buddies.random().dex }
    var phrase by remember { mutableStateOf("¡Hola, entrenador! ¿Jugamos?") }
    val jump = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            GameTitle("PokéVault", 42.sp, Modifier.weight(1f), color = Yellow, maxLines = 1)
            Art("nav_settings", Modifier.size(50.dp).clickable(remember { MutableInteractionSource() }, null) { Sfx.play("pop"); go.settings() })
        }
        StarMeter(rewards, onChest = go.chest)

        Box(Modifier.fillMaxWidth().heightIn(min = 250.dp), contentAlignment = Alignment.BottomCenter) {
            Rays(Modifier.size(300.dp).align(Alignment.Center), Color(0xCCFFFFFF))
            PokeArt(
                dex, 184.dp,
                Modifier.graphicsLayer {
                    transformOrigin = TransformOrigin(.5f, 1f)
                    translationY = -jump.value * 46.dp.toPx()
                    rotationZ = jump.value * 8f
                }.clickable(remember { MutableInteractionSource() }, null) {
                    Sfx.play("pop", rate = 1.3f)
                    phrase = Buddies.randomChat.random()
                    if (jump.value == 0f) scope.launch {
                        jump.animateTo(1f, tween(190, easing = FastOutSlowInEasing))
                        jump.animateTo(0f, spring(dampingRatio = .4f, stiffness = 300f))
                        if (cards.any { it.dexId != null } && Math.random() < .35) host = cards.mapNotNull { it.dexId }.random()
                    }
                }
            )
            SpeechBubble(phrase, Modifier.align(Alignment.TopCenter))
            if (giftReady) GiftButton(Modifier.align(Alignment.BottomStart), go.gift)
        }

        val pulse by rememberInfiniteTransition(label = "latido").animateFloat(
            1f, 1.035f, infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "latido"
        )
        CandyButton(
            "¡Escanear carta!", Pink, Modifier.fillMaxWidth().graphicsLayer { scaleX = pulse; scaleY = pulse },
            fontSize = 27.sp, icon = "nav_scan", minHeight = 82.dp, onClick = go.scan
        )
        CandyButton("¡Choque de Baúles!", Purple, Modifier.fillMaxWidth(), fontSize = 22.sp, icon = "duel", minHeight = 68.dp, onClick = go.duel)
        Box(Modifier.fillMaxWidth()) {
            CandyButton("Guerra de Torres", Green, Modifier.fillMaxWidth(), fontSize = 22.sp, icon = "towers", minHeight = 68.dp, onClick = go.towers)
            if (turns > 0) CountBadge(if (turns == 1) "¡Te toca!" else "¡Te toca en $turns!", Modifier.align(Alignment.TopEnd))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HomeTile("nav_vault", "${cards.sumOf { it.qty }}", "cartas en mi baúl", Blue, Modifier.weight(1f), go.vault)
            HomeTile("gift", "${rewards.stickers.size}", "pegatinas ganadas", Orange, Modifier.weight(1f), go.stickers)
        }
    }
}

@Composable
private fun HomeTile(icon: String, value: String, label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.candySurface(Color.White, color, 22.dp).clickable(remember { MutableInteractionSource() }, null) { Sfx.play("pop"); onClick() }
            .padding(start = 10.dp, end = 8.dp, top = 10.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Art(icon, Modifier.size(54.dp))
        Column {
            GameTitle(value, 26.sp, color = color, outline = Color.White, maxLines = 1)
            Text(label, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2)
        }
    }
}

@Composable
private fun GiftButton(modifier: Modifier, onClick: () -> Unit) {
    val k by rememberInfiniteTransition(label = "regalo").animateFloat(
        -1f, 1f, infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "regalo"
    )
    Column(
        modifier.clickable(remember { MutableInteractionSource() }, null) { Sfx.play("pop"); onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Art("gift", Modifier.size(78.dp).graphicsLayer { rotationZ = k * 6f; translationY = -kotlin.math.abs(k) * 8.dp.toPx() })
        GameTitle("¡Regalo\nde hoy!", 16.sp, color = Yellow, align = TextAlign.Center)
    }
}
