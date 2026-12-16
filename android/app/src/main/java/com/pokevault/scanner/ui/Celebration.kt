package com.pokevault.scanner.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import coil.compose.AsyncImage
import com.pokevault.scanner.AppViewModel
import com.pokevault.scanner.Celebration
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

private data class Confetti(val x: Float, val speed: Float, val size: Float, val color: Color, val spin: Float, val delay: Float)

private val confettiColors = listOf(Yellow, PokeRed, Green, Purple, Orange, Color(0xFF3FA9F5), Color(0xFFFF8FC8))

/** Fiesta de confeti con la carta saltando al guardar en el álbum. Se cierra sola o al tocar. */
@Composable
fun CelebrationOverlay(vm: AppViewModel) {
    val c by vm.celebrate.collectAsState()
    c?.let { CelebrationContent(it, onDone = { vm.endCelebration() }) }
}

@Composable
private fun CelebrationContent(c: Celebration, onDone: () -> Unit) {
    val pieces = remember(c) {
        List(70) {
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
        delay(5500)
        onDone()
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xCCE6F4FF)).clickable { onDone() },
        contentAlignment = Alignment.Center
    ) {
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
            Text(
                if (c.repeated > 0) "¡Otra más! 🎉" else "¡Nueva carta! 🎉",
                color = Ink, fontSize = 30.sp, fontWeight = FontWeight.Black
            )
            Box(contentAlignment = Alignment.BottomEnd) {
                CardImage(
                    base = c.imageUrl, dexId = c.dexId,
                    modifier = Modifier.padding(vertical = 8.dp).width(170.dp).aspectRatio(63f / 88f).clip(RoundedCornerShape(12.dp))
                )
                // El Pokémon de la carta, animado, saltando delante.
                c.dexId?.let { BuddyGif(Buddies.spriteUrl(it), 110.dp, Modifier.offset(x = 40.dp, y = 10.dp)) }
            }
            Text(c.name, color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            Text(
                if (c.repeated > 0) "Ya tienes ${c.repeated}" else "¡Se une a tu baúl!",
                color = Muted, fontSize = 16.sp
            )
            if (c.priceEur > 0) {
                Text(euros(c.priceEur), color = Green, fontSize = 30.sp, fontWeight = FontWeight.Black)
            }
            // Animación de "¡Gracias por escanear!" (una distinta cada vez).
            AsyncImage(
                model = thanksClip,
                contentDescription = "¡Gracias por escanear!",
                contentScale = ContentScale.Crop,
                modifier = Modifier.padding(top = 10.dp).width(300.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp))
            )
        }
    }
}
