package com.pokevault.scanner.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pokevault.core.RewardState
import com.pokevault.scanner.AppViewModel
import com.pokevault.scanner.Celebration
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

private data class Confetti(val x: Float, val speed: Float, val size: Float, val color: Color, val spin: Float, val delay: Float)

internal val confettiColors = listOf(Yellow, PokeRed, Green, Purple, Orange, Color(0xFF3FA9F5), Color(0xFFFF8FC8))

/** Fiesta de confeti con la carta saltando al guardar en el álbum. Se cierra sola o al tocar. */
@Composable
fun CelebrationOverlay(vm: AppViewModel, onChest: () -> Unit) {
    val c by vm.celebrate.collectAsState()
    val rewards by vm.rewards.collectAsState()
    c?.let { CelebrationContent(it, rewards, onDone = { vm.endCelebration() }, onChest = { vm.endCelebration(); onChest() }) }
}

@Composable
internal fun CelebrationContent(c: Celebration, rewards: RewardState, onDone: () -> Unit, onChest: () -> Unit) {
    val chestReady = c.stars > 0 && rewards.chests > 0
    val pieces = remember(c) {
        List(90) {
            Confetti(
                x = Random.nextFloat(),
                speed = 0.6f + Random.nextFloat() * 0.8f,
                size = 8f + Random.nextFloat() * 14f,
                color = confettiColors.random(),
                spin = Random.nextFloat() * 720f,
                delay = Random.nextFloat() * 0.35f,
            )
        }
    }
    val fall = remember(c) { Animatable(0f) }
    val pop = remember(c) { Animatable(0.2f) }
    LaunchedEffect(c) {
        launch { pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)) }
        launch { fall.animateTo(1f, tween(durationMillis = 2600, easing = LinearEasing)) }
        // Con un baúl listo se espera a que el niño decida.
        if (!chestReady) {
            delay(6500)
            onDone()
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xD9321063)).clickable(remember { MutableInteractionSource() }, null) { onDone() },
        contentAlignment = Alignment.Center
    ) {
        Rays(Modifier.size(640.dp), Color(0xFFFFD84A))
        Canvas(Modifier.fillMaxSize()) {
            val t = fall.value
            pieces.forEach { p ->
                val progress = ((t - p.delay) / (1f - p.delay)).coerceIn(0f, 1f)
                if (progress <= 0f) return@forEach
                val y = -40f + progress * p.speed * (size.height + 80f) * 1.2f
                val x = p.x * size.width + kotlin.math.sin(progress * 12f + p.x * 6f) * 30f
                rotate(degrees = p.spin * progress, pivot = Offset(x, y)) {
                    drawRect(p.color, topLeft = Offset(x, y), size = Size(p.size, p.size * 0.55f))
                }
            }
        }
        val thanksClip = remember(c) { ThanksClips.next() }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.scale(pop.value).padding(20.dp)) {
            GameTitle(if (c.repeated > 0) "¡Otra más!" else "¡Nueva carta!", 40.sp, color = Yellow, align = TextAlign.Center)
            Box(contentAlignment = Alignment.BottomEnd) {
                CardImage(
                    base = c.imageUrl, dexId = c.dexId,
                    modifier = Modifier.padding(vertical = 8.dp).width(180.dp).aspectRatio(63f / 88f).clip(RoundedCornerShape(12.dp)).holoShine(true)
                )
                // El Pokémon de la carta, saltando delante.
                c.dexId?.let { PokeArt(it, 128.dp, Modifier.offset(x = 54.dp, y = 10.dp)) }
            }
            GameTitle(c.name, 28.sp, align = TextAlign.Center)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (c.priceEur > 0) GameTitle(euros(c.priceEur), 28.sp, color = Color(0xFF8DF0A2))
                if (c.repeated > 0) GameTitle("Ya tienes ${c.repeated}", 20.sp)
                if (c.stars > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                    GameTitle("+${c.stars}", 28.sp, color = Yellow)
                    Art("star", Modifier.size(36.dp))
                }
            }
            if (c.stars > 0) StarMeter(rewards, Modifier.width(300.dp).padding(top = 6.dp), onChest = { if (rewards.chests > 0) onChest() })
            // Animación de "¡Gracias por escanear!" (una distinta cada vez).
            AsyncImage(
                model = thanksClip,
                contentDescription = "¡Gracias por escanear!",
                contentScale = ContentScale.Crop,
                modifier = Modifier.padding(top = 10.dp).width(236.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp))
            )
        }
    }
}
