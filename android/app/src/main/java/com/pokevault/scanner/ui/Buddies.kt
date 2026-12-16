package com.pokevault.scanner.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlin.random.Random

/** Pokémon animados que acompañan al niño. Los GIF van dentro de la app (assets/buddies). */
data class Buddy(val dex: Int, val name: String)

object Buddies {
    val all = listOf(
        Buddy(25, "Pikachu"), Buddy(133, "Eevee"), Buddy(1, "Bulbasaur"), Buddy(4, "Charmander"),
        Buddy(7, "Squirtle"), Buddy(39, "Jigglypuff"), Buddy(54, "Psyduck"), Buddy(175, "Togepi"),
        Buddy(393, "Piplup"), Buddy(143, "Snorlax"), Buddy(52, "Meowth"), Buddy(151, "Mew"),
        Buddy(158, "Totodile"), Buddy(172, "Pichu"), Buddy(258, "Mudkip"), Buddy(906, "Sprigatito"),
        Buddy(909, "Fuecoco"), Buddy(912, "Quaxly"), Buddy(94, "Gengar"), Buddy(132, "Ditto"),
    )

    fun random(except: Int? = null): Buddy = all.filter { it.dex != except }.random()

    fun assetUrl(b: Buddy) = "file:///android_asset/buddies/${b.dex}.gif"

    /** GIF animado de cualquier Pokémon (para el que se acaba de escanear). */
    fun spriteUrl(dex: Int) = "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/showdown/$dex.gif"

    /** Ilustración oficial grande, como respaldo si la carta no tiene imagen. */
    fun artworkUrl(dex: Int) = "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/$dex.png"

    val thanks = listOf(
        "¡Muchas gracias por escanear, entrenador!",
        "¡Qué carta tan chula! ¡Gracias!",
        "¡Hala, menuda captura!",
        "¡Tu baúl está cada vez mejor!",
        "¡Eres un coleccionista de primera!",
        "¡Bien hecho! ¡A por la siguiente!",
        "¡Gracias! Me encanta esta carta",
        "¡Choca esos cinco, entrenador!",
    )

    val scannerTips = listOf(
        "¡Pon la carta dentro del marco amarillo!",
        "Si brilla mucho, inclínala un poquito",
        "Con poca luz, pulsa la linterna 🔦",
        "¡Mantén el móvil quieto un segundo!",
        "Toca la pantalla para enfocar",
        "Cuando el marco se ponga verde, ¡ya casi está!",
    )

    val randomChat = listOf(
        "¡Hola! ¿Escaneamos otra carta?",
        "¿Sabías que hay más de 1.000 Pokémon?",
        "¡Mira qué baúl tan bonito tienes!",
        "¡Toca la estrella para marcar tus favoritas!",
        "¡Consigue todas las insignias!",
        "¿Cuál es tu carta favorita?",
        "¡Vamos a por la carta más valiosa!",
        "¡Me encanta jugar contigo!",
    )
}

/**
 * Animaciones de "¡Gracias por escanear!" que hizo Pablo (assets/thanks, WebP animado).
 * Se reparten como una baraja: no se repite ninguna hasta que han salido todas.
 */
object ThanksClips {
    private const val COUNT = 11
    private val bag = mutableListOf<Int>()
    private var last = -1

    fun next(): String {
        if (bag.isEmpty()) {
            bag.addAll((1..COUNT).shuffled())
            if (bag.first() == last && bag.size > 1) bag.add(bag.removeAt(0))
        }
        last = bag.removeAt(0)
        return "file:///android_asset/thanks/thanks_$last.webp"
    }
}

/** Un Pokémon animado. */
@Composable
fun BuddyGif(url: String, size: Dp, modifier: Modifier = Modifier) {
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        filterQuality = FilterQuality.None,
        modifier = modifier.size(size)
    )
}

/** Bocadillo de cómic con el texto. */
@Composable
fun SpeechBubble(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Ink,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .widthIn(max = 230.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White)
            .border(3.dp, Ink, RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

/** Pokémon con bocadillo, uno al lado del otro. */
@Composable
fun BuddyWithBubble(buddy: Buddy, text: String, size: Dp = 72.dp, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        BuddyGif(Buddies.assetUrl(buddy), size)
        SpeechBubble(text)
    }
}

/**
 * Cada cierto tiempo aparece un Pokémon por abajo, dice algo y se va.
 * Va dentro de un Box a pantalla completa.
 */
@Composable
fun BoxScope.PeekabooBuddy(enabled: Boolean) {
    var visible by remember { mutableStateOf(false) }
    var buddy by remember { mutableStateOf(Buddies.random()) }
    var phrase by remember { mutableStateOf(Buddies.randomChat.random()) }
    var fromLeft by remember { mutableStateOf(true) }
    LaunchedEffect(enabled) {
        if (!enabled) { visible = false; return@LaunchedEffect }
        delay(8_000)
        while (true) {
            buddy = Buddies.random(buddy.dex)
            phrase = Buddies.randomChat.random()
            fromLeft = Random.nextBoolean()
            visible = true
            delay(5_500)
            visible = false
            delay(Random.nextLong(35_000, 70_000))
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = Modifier.align(if (fromLeft) Alignment.BottomStart else Alignment.BottomEnd).padding(12.dp)
    ) {
        BuddyWithBubble(buddy, phrase, size = 80.dp, onClick = { visible = false })
    }
}

/** Dibujitos de fondo: estrellitas, nubes y bolitas, muy suaves. */
@Composable
fun DoodleBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val seeds = remember { List(26) { Triple(Random.nextFloat(), Random.nextFloat(), Random.nextInt(3)) } }
    Box(modifier.background(Sky)) {
        Canvas(Modifier.fillMaxSize()) {
            seeds.forEach { (fx, fy, kind) ->
                val c = Offset(fx * size.width, fy * size.height)
                when (kind) {
                    0 -> { // bolita con raya
                        val r = 26f
                        drawCircle(Color(0x22FF5A5F), r, c)
                        drawLine(Color(0x2222304F), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 4f)
                        drawCircle(Color(0x2222304F), r, c, style = Stroke(4f))
                        drawCircle(Color(0x55FFFFFF), 7f, c)
                    }
                    1 -> { // estrella sencilla
                        val path = androidx.compose.ui.graphics.Path()
                        for (i in 0 until 10) {
                            val ang = Math.PI / 5 * i - Math.PI / 2
                            val rr = if (i % 2 == 0) 22f else 9f
                            val x = c.x + (rr * kotlin.math.cos(ang)).toFloat()
                            val y = c.y + (rr * kotlin.math.sin(ang)).toFloat()
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        path.close()
                        drawPath(path, Color(0x33FFC93C))
                    }
                    else -> { // nube
                        drawCircle(Color(0x66FFFFFF), 22f, c)
                        drawCircle(Color(0x66FFFFFF), 28f, Offset(c.x + 26f, c.y - 8f))
                        drawCircle(Color(0x66FFFFFF), 20f, Offset(c.x + 52f, c.y))
                    }
                }
            }
        }
        content()
    }
}

/**
 * Imagen oficial de una carta, con respaldos: si la imagen grande no carga, prueba otros formatos;
 * si la carta no tiene imagen, usa la ilustración oficial del Pokémon.
 */
@Composable
fun CardImage(base: String?, dexId: Int?, modifier: Modifier = Modifier, large: Boolean = true) {
    val candidates = remember(base, dexId) {
        buildList {
            cardImageUrl(base, large)?.let { add(it) }
            if (base != null && cardImageUrl(base, large)?.endsWith(".webp") == true) {
                add("$base/${if (large) "high" else "low"}.png")
            }
            // Muchas cartas en español no tienen imagen propia: probar la misma en inglés.
            if (base != null && base.contains("/es/")) cardImageUrl(base.replace("/es/", "/en/"), large)?.let { add(it) }
            dexId?.let { add(Buddies.artworkUrl(it)) }
        }
    }
    var index by remember(candidates) { mutableIntStateOf(0) }
    if (index < candidates.size) {
        AsyncImage(
            model = candidates[index],
            contentDescription = null,
            contentScale = ContentScale.Fit,
            onError = { index++ },
            modifier = modifier
        )
    } else {
        Box(
            modifier.clip(RoundedCornerShape(10.dp)).background(Brush.verticalGradient(listOf(Yellow, Orange))),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                BuddyGif(Buddies.assetUrl(Buddies.all.first()), 64.dp)
                Text("Buscando\nimagen...", color = Ink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}
