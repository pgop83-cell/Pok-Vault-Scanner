package com.pokevault.scanner.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.pokevault.core.RewardState
import com.pokevault.core.World
import com.pokevault.scanner.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/*
 * Piezas con las que está hecha toda la app: tipografías, botones con volumen, paneles, Pokémon en alta
 * resolución que se mueven, fondos y sonidos.
 */

val TitleFont = FontFamily(Font(R.font.lilita_one))
val BodyFont = FontFamily(Font(R.font.baloo2_600, FontWeight.Normal), Font(R.font.baloo2_800, FontWeight.Bold), Font(R.font.baloo2_800, FontWeight.Black))

/** Tipografía base. Baloo 2 trae mucho interlineado: se recorta aquí para todos los textos. */
val BaseText = TextStyle(
    fontFamily = BodyFont, lineHeight = 1.2.em,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

/** Los campos de texto y ventanas de Material usan sus propios estilos: también con nuestra letra. */
val AppTypography = Typography().run {
    copy(
        bodyLarge = bodyLarge.copy(fontFamily = BodyFont), bodyMedium = bodyMedium.copy(fontFamily = BodyFont), bodySmall = bodySmall.copy(fontFamily = BodyFont),
        labelLarge = labelLarge.copy(fontFamily = BodyFont, fontWeight = FontWeight.Bold), headlineSmall = headlineSmall.copy(fontFamily = TitleFont),
    )
}

val Outline = Color(0xFF4A2370)   // morado oscuro de los bordes de los dibujos
val Pink = Color(0xFFFF4F8B)
val Blue = Color(0xFF2FA8F5)

internal fun Color.darker(f: Float = .28f) = lerp(this, Color(0xFF2B0F55), f).copy(alpha = alpha)
internal fun Color.lighter(f: Float = .35f) = lerp(this, Color.White, f).copy(alpha = alpha)

// ---------- Sonidos ----------

/** Sonidos cortos (assets/sfx). Respeta el interruptor de Ajustes. */
object Sfx {
    private val names = listOf("pop", "star", "shake", "open", "saved")
    private var pool: SoundPool? = null
    private val ids = mutableMapOf<String, Int>()
    private var enabled: () -> Boolean = { true }

    fun init(context: Context) {
        if (pool != null) return
        val prefs = context.getSharedPreferences("pokevault", Context.MODE_PRIVATE)
        enabled = { prefs.getBoolean("sound", true) }
        runCatching {
            val p = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            ).build()
            names.forEach { n -> context.assets.openFd("sfx/$n.ogg").use { ids[n] = p.load(it, 1) } }
            pool = p
        }
    }

    fun play(name: String, volume: Float = .8f, rate: Float = 1f) {
        if (enabled()) ids[name]?.let { pool?.play(it, volume, volume, 1, 0, rate) }
    }
}

// ---------- Dibujos ----------

/** Un dibujo propio de assets/art. */
@Composable
fun Art(name: String, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Fit) {
    AsyncImage(
        model = "file:///android_asset/art/$name.webp", contentDescription = null,
        contentScale = contentScale, filterQuality = FilterQuality.Medium, modifier = modifier
    )
}

/**
 * Un Pokémon en alta resolución (imagen 3D de unos 400 px). Los 151 primeros y los acompañantes van dentro
 * del APK; los demás se bajan. Con [animated] respira y da saltitos.
 */
@Composable
fun PokeArt(
    dex: Int, size: Dp, modifier: Modifier = Modifier, shiny: Boolean = false, animated: Boolean = true,
    colorFilter: ColorFilter? = null, shadow: Boolean = animated,
) {
    val sources = remember(dex, shiny) { Buddies.imageUrls(dex, shiny) }
    var index by remember(sources) { mutableIntStateOf(0) }
    if (index >= sources.size) return
    val phase = if (animated) {
        rememberInfiniteTransition(label = "poke").animateFloat(
            0f, 1f, infiniteRepeatable(tween(4200, easing = LinearEasing)), label = "fase"
        )
    } else null
    Box(
        modifier.size(size).then(
            if (shadow) Modifier.drawBehind {
                val hop = phase?.let { hopOf(it.value) } ?: 0f
                val w = this.size.width * .5f * (1f - hop * .35f)
                drawOval(Color(0x382B0F55), Offset((this.size.width - w) / 2, this.size.height * .93f), Size(w, this.size.height * .07f))
            } else Modifier
        ),
        contentAlignment = Alignment.BottomCenter
    ) {
        AsyncImage(
            model = sources[index], contentDescription = null, contentScale = ContentScale.Fit, alignment = Alignment.BottomCenter,
            filterQuality = FilterQuality.High, colorFilter = colorFilter, onError = { index++ },
            modifier = Modifier.fillMaxSize().padding(bottom = if (shadow) size * .035f else 0.dp).graphicsLayer {
                val p = phase?.value ?: return@graphicsLayer
                val breathe = sin(p * 2 * PI * 3).toFloat()
                val hop = hopOf(p)
                transformOrigin = TransformOrigin(.5f, 1f)
                scaleY = 1f + breathe * .018f + hop * .03f
                scaleX = 1f - breathe * .012f - hop * .02f
                translationY = -hop * this.size.height * .1f
                rotationZ = sin(p * 2 * PI).toFloat() * 1.6f
            }
        )
    }
}

/** Dos saltitos al final de cada ciclo. */
private fun hopOf(p: Float): Float = if (p < .8f) 0f else abs(sin((p - .8f) / .2f * 2 * PI)).toFloat()

// ---------- Textos ----------

/** Título con letras gordas y borde, como en los juegos. */
@Composable
fun GameTitle(
    text: String, size: TextUnit, modifier: Modifier = Modifier, color: Color = Color.White, outline: Color = Outline,
    align: TextAlign = TextAlign.Start, maxLines: Int = Int.MAX_VALUE,
) {
    val base = TextStyle(fontFamily = TitleFont, fontSize = size, lineHeight = 1.12.em, textAlign = align)
    Box(modifier) {
        Text(
            text, maxLines = maxLines, color = outline, modifier = Modifier.graphicsLayer { translationY = size.toPx() * .06f },
            style = base.copy(drawStyle = Stroke(width = with(androidx.compose.ui.platform.LocalDensity.current) { size.toPx() * .22f }, join = StrokeJoin.Round))
        )
        Text(text, maxLines = maxLines, color = color, style = base)
    }
}

// ---------- Botones y paneles ----------

private fun DrawScope.candyFace(color: Color, press: Float, corner: Float, lip: Float) {
    val r = CornerRadius(corner, corner)
    val h = size.height - lip
    val dy = press * lip * .75f
    drawRoundRect(color.darker(.42f), cornerRadius = r)
    drawRoundRect(Brush.verticalGradient(listOf(color.lighter(.3f), color, color.darker(.1f)), dy, h + dy), Offset(0f, dy), Size(size.width, h), r)
    val m = h * .09f
    drawRoundRect(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = .55f), Color.White.copy(alpha = .08f)), dy + m, dy + h * .5f),
        Offset(m * 1.6f, dy + m), Size(size.width - m * 3.2f, h * .4f), CornerRadius(corner * .75f)
    )
}

/** Botón brillante con volumen: se hunde al pulsarlo, suena y vibra un poco. */
@Composable
fun CandyButton(
    text: String, color: Color, modifier: Modifier = Modifier, enabled: Boolean = true, fontSize: TextUnit = 17.sp,
    icon: String? = null, minHeight: Dp = 54.dp, onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = .45f, stiffness = 900f), label = "pulsar")
    val c = if (enabled) color else Color(0xFFB9BED0)
    Box(
        modifier
            .heightIn(min = minHeight)
            .graphicsLayer { scaleX = 1f + press * .03f; scaleY = 1f - press * .04f }
            .drawBehind { candyFace(c, press.coerceIn(0f, 1f), 20.dp.toPx().coerceAtMost(size.height * .45f), 6.dp.toPx()) }
            .clickable(source, null, enabled) { Sfx.play("pop"); onClick() }
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.graphicsLayer { translationY = press * 4.dp.toPx() }
        ) {
            icon?.let { Art(it, Modifier.size(minHeight * .58f)) }
            GameTitle(text, fontSize, outline = c.darker(.5f), align = TextAlign.Center)
        }
    }
}

/** Panel blanco con borde y relieve. */
@Composable
fun CandyPanel(
    modifier: Modifier = Modifier, color: Color = Color.White, border: Color = Color(0xFFD8C2FF), padding: Dp = 12.dp,
    align: Alignment.Horizontal = Alignment.Start, content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().candySurface(color, border).padding(start = padding, end = padding, top = padding, bottom = padding + 4.dp),
        horizontalAlignment = align, content = content
    )
}

/** Fondo de panel: borde de color, cara clara y un labio abajo que le da grosor. */
fun Modifier.candySurface(color: Color = Color.White, border: Color = Color(0xFFD8C2FF), corner: Dp = 20.dp): Modifier = drawBehind {
    val lip = 4.dp.toPx()
    val b = 3.dp.toPx()
    val r = corner.toPx()
    drawRoundRect(border.darker(.3f), cornerRadius = CornerRadius(r))
    drawRoundRect(border, size = Size(size.width, size.height - lip), cornerRadius = CornerRadius(r))
    drawRoundRect(
        Brush.verticalGradient(listOf(color, lerp(color, border, .16f))),
        Offset(b, b), Size(size.width - 2 * b, size.height - lip - 2 * b), CornerRadius((r - b).coerceAtLeast(0f))
    )
}

/** Opción que se marca y desmarca. */
@Composable
fun CandyChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val pop by animateFloatAsState(if (selected) 1.04f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "chip")
    Text(
        text, color = if (selected) Outline else Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = modifier.graphicsLayer { scaleX = pop; scaleY = pop }
            .candySurface(if (selected) Color(0xFFFFE36B) else Color.White, if (selected) Color(0xFFFFA91F) else Color(0xFFD8C2FF), 16.dp)
            .clip(RoundedCornerShape(16.dp)).clickable { Sfx.play("pop", .5f); onClick() }
            .padding(start = 13.dp, end = 13.dp, top = 9.dp, bottom = 12.dp)
    )
}

/** Barra de progreso rechoncha y brillante. */
@Composable
fun CandyBar(progress: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 16.dp) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700), label = "barra")
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(Color(0xFFCDB9F2), cornerRadius = r)
        val b = size.height * .14f
        drawRoundRect(Color(0xFFEDE4FF), Offset(b, b), Size(size.width - 2 * b, size.height - 2 * b), r)
        if (p > 0f) {
            val w = ((size.width - 2 * b) * p).coerceAtLeast(size.height - 2 * b)
            drawRoundRect(Brush.verticalGradient(listOf(color.lighter(.35f), color, color.darker(.12f))), Offset(b, b), Size(w, size.height - 2 * b), r)
            drawRoundRect(Color.White.copy(alpha = .55f), Offset(b * 3, b * 1.9f), Size((w - b * 4).coerceAtLeast(0f), size.height * .2f), r)
        }
    }
}

/** Ventana con aspecto de juego. */
@Composable
fun CandyDialog(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CandyDialogBody(title, onDismiss, content)
    }
}

@Composable
internal fun CandyDialogBody(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val pop = remember { Animatable(.7f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = .55f, stiffness = 420f)) }
    Column(
        Modifier.padding(horizontal = 18.dp, vertical = 28.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
            .candySurface(Color(0xFFFFFBF2), Color(0xFFB07BFF), 28.dp).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GameTitle(title, 25.sp, Modifier.weight(1f), color = Yellow, maxLines = 2)
            CloseButton(onDismiss)
        }
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(9.dp), content = content
        )
    }
}

@Composable
fun CloseButton(onClick: () -> Unit, modifier: Modifier = Modifier) = CandyButton("X", PokeRed, modifier.size(46.dp), fontSize = 19.sp, minHeight = 46.dp, onClick = onClick)

/** Bocadillo de cómic con el texto. */
@Composable
fun SpeechBubble(text: String, modifier: Modifier = Modifier) {
    Text(
        text, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold,
        modifier = modifier.candySurface(Color.White, Color(0xFFB07BFF), 18.dp).padding(start = 13.dp, end = 13.dp, top = 9.dp, bottom = 13.dp)
    )
}

/** Barra de estrellas con el baúl al final: cuando se llena, hay premio. */
@Composable
fun StarMeter(state: RewardState, modifier: Modifier = Modifier, onChest: () -> Unit) {
    val ready = state.chests > 0
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        Row(
            Modifier.fillMaxWidth().padding(end = 26.dp).candySurface(Color.White, Color(0xFFFFB52E), 24.dp).padding(start = 6.dp, end = 42.dp, top = 5.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Art("star", Modifier.size(32.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (ready) "¡Toca el baúl para abrirlo!" else "Te faltan ${RewardState.STARS_PER_CHEST - state.stars} estrellas",
                    color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1
                )
                CandyBar(state.stars / RewardState.STARS_PER_CHEST.toFloat(), Orange, height = 15.dp)
            }
        }
        ChestButton(state.chests, 68.dp, Modifier.align(Alignment.CenterEnd), onChest)
    }
}

/** El baúl de premios; si hay alguno por abrir, se menea y lleva el número. */
@Composable
fun ChestButton(count: Int, size: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val t = rememberInfiniteTransition(label = "baul").animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "menear")
    Box(modifier.size(size).clickable(remember { MutableInteractionSource() }, null, onClick = onClick)) {
        if (count > 0) Rays(Modifier.fillMaxSize().graphicsLayer { scaleX = 1.35f; scaleY = 1.35f }, Color(0xFFFFE667))
        Art("chest", Modifier.fillMaxSize().graphicsLayer {
            if (count > 0) {
                val k = (1f - t.value * 2f).coerceAtLeast(0f)
                rotationZ = sin(t.value * 40f) * 9f * k
                val s = 1f + .08f * k
                scaleX = s; scaleY = s
            }
        })
        if (count > 0) CountBadge("$count", Modifier.align(Alignment.TopEnd))
    }
}

@Composable
fun CountBadge(text: String, modifier: Modifier = Modifier) = Text(
    text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
    modifier = modifier.clip(RoundedCornerShape(50)).background(PokeRed).border(2.dp, Color.White, RoundedCornerShape(50)).padding(horizontal = 7.dp, vertical = 1.dp)
)

// ---------- Efectos ----------

/** Rayos de luz que giran despacio y se difuminan hacia fuera. */
@Composable
fun Rays(modifier: Modifier, color: Color) {
    val turn = rememberInfiniteTransition(label = "rayos").animateFloat(0f, 360f, infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "giro")
    Canvas(modifier) {
        val r = size.minDimension / 2
        val brush = Brush.radialGradient(listOf(color.copy(alpha = .9f), color.copy(alpha = 0f)), center, r)
        rotate(turn.value) {
            repeat(12) { i ->
                val a = i * PI / 6
                val b = a + PI / 12
                drawPath(Path().apply {
                    moveTo(center.x, center.y)
                    lineTo(center.x + r * cos(a).toFloat(), center.y + r * sin(a).toFloat())
                    lineTo(center.x + r * cos(b).toFloat(), center.y + r * sin(b).toFloat())
                    close()
                }, brush)
            }
        }
    }
}

internal fun starPath(c: Offset, r: Float, turn: Float = 0f) = Path().apply {
    for (i in 0 until 10) {
        val a = PI / 5 * i - PI / 2 + turn
        val rr = if (i % 2 == 0) r else r * .5f
        val x = c.x + (rr * cos(a)).toFloat()
        val y = c.y + (rr * sin(a)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private class Spark(val at: Offset, val born: Long, val angle: Float, val speed: Float, val size: Float, val color: Color)

/** Estrellitas que saltan donde se toca la pantalla. No interfiere con los botones ni con el desplazamiento. */
fun Modifier.touchSparks(): Modifier = composed {
    val sparks = remember { mutableStateListOf<Spark>() }
    var now by remember { mutableLongStateOf(0L) }
    val alive = sparks.isNotEmpty()
    LaunchedEffect(alive) {
        while (sparks.isNotEmpty()) {
            withFrameNanos { now = it }
            sparks.removeAll { now - it.born > 550_000_000L }
        }
    }
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { c ->
                    if (c.changedToDownIgnoreConsumed() && sparks.size < 40) {
                        val t = System.nanoTime()
                        repeat(8) { i ->
                            sparks += Spark(c.position, t, i * .785f + Random.nextFloat() * .5f, 46f + Random.nextFloat() * 60f, 5f + Random.nextFloat() * 6f, confettiColors.random())
                        }
                    }
                }
            }
        }
    }.drawWithContent {
        drawContent()
        sparks.forEach { s ->
            val k = ((now - s.born) / 550_000_000f).coerceIn(0f, 1f)
            val d = s.speed * density * (1 - (1 - k) * (1 - k))
            val p = Offset(s.at.x + cos(s.angle) * d, s.at.y + sin(s.angle) * d + 30 * density * k * k)
            drawPath(starPath(p, s.size * density * (1 - k), k * 4), s.color)
        }
    }
}

/** Brillo que cruza de vez en cuando una carta especial. */
@Composable
fun Modifier.holoShine(enabled: Boolean, seed: Int = 0): Modifier {
    if (!enabled) return this
    val t = rememberInfiniteTransition(label = "brillo").animateFloat(
        0f, 1f, infiniteRepeatable(tween(3600 + (seed and 7) * 260, easing = LinearEasing), RepeatMode.Restart), label = "paso"
    )
    return drawWithContent {
        drawContent()
        val k = t.value * 2.6f
        if (k < 1f) {
            val x = -size.width * .6f + k * size.width * 2.2f
            drawRect(
                Brush.linearGradient(
                    listOf(Color.Transparent, Color(0x55FF9DE2), Color(0xAAFFFFFF), Color(0x5588F0FF), Color.Transparent),
                    Offset(x - size.width * .35f, 0f), Offset(x + size.width * .35f, size.width * .3f)
                )
            )
        }
    }
}

// ---------- Fondo ----------

private class Floaty(val x: Float, val y: Float, val speed: Float, val size: Float, val sway: Float)

internal fun World.art() = "world_${name.lowercase()}"

/** El mundo elegido por el niño, con burbujas o lucecitas que suben despacio. */
@Composable
fun WorldBackground(world: World, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val floaties = remember { List(16) { Floaty(Random.nextFloat(), Random.nextFloat(), .5f + Random.nextFloat(), 3f + Random.nextFloat() * 9f, Random.nextFloat() * 6f) } }
    val t = rememberInfiniteTransition(label = "mundo").animateFloat(0f, 1f, infiniteRepeatable(tween(36_000, easing = LinearEasing)), label = "subir")
    val bubble = world == World.PLAYA || world == World.DULCE
    Box(modifier.background(Sky)) {
        Art(world.art(), Modifier.fillMaxSize(), ContentScale.Crop)
        Canvas(Modifier.fillMaxSize()) {
            floaties.forEach { f ->
                // La velocidad se redondea a vueltas enteras para que el ciclo empalme sin saltos.
                val turns = if (f.speed > 1f) 2 else 1
                val y = ((f.y - t.value * turns) % 1f + 1f) % 1f
                val c = Offset((f.x + sin(t.value * 2 * PI * 3 + f.sway).toFloat() * .02f) * size.width, y * size.height)
                val r = f.size * density
                if (bubble) {
                    drawCircle(Color(0x30FFFFFF), r, c)
                    drawCircle(Color(0x80FFFFFF), r, c, style = Stroke(1.5f * density))
                    drawCircle(Color(0xB0FFFFFF), r * .22f, Offset(c.x - r * .35f, c.y - r * .35f))
                } else {
                    val glow = .35f + .35f * sin(t.value * 2 * PI * 9 + f.sway).toFloat()
                    drawPath(starPath(c, r * .8f, f.sway), Color(0xFFFFF6C2).copy(alpha = glow.coerceIn(0f, 1f)))
                }
            }
        }
        content()
    }
}
