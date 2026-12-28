package com.pokevault.scanner.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pokevault.core.duel.ArenaField
import com.pokevault.core.duel.ArenaGame
import com.pokevault.core.duel.Clan
import com.pokevault.core.duel.Fx
import com.pokevault.core.duel.GiftKind
import com.pokevault.core.duel.OrbState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/*
 * Los dibujos de Choque de Baúles. Son propios y se pintan con formas, así que se ven nítidos en
 * cualquier pantalla. Las "chispas" son bolitas con cara: cada clan tiene su color y su peinado.
 */

private fun polar(c: Offset, r: Float, a: Float) = Offset(c.x + r * cos(a), c.y + r * sin(a))

internal fun DrawScope.drawSpark(c: Offset, r: Float, clan: Clan, state: OrbState, bounces: Int, toughness: Int, t: Float) {
    val base = clanColor(clan)
    val dark = lerp(base, Color.Black, 0.35f)
    val bob = if (state == OrbState.READY) sin(t * 5f) * r * 0.08f else 0f
    val p = Offset(c.x, c.y + bob)

    // Estela: más larga y caliente cuantas más veces ha rebotado.
    if (state != OrbState.READY) {
        val back = if (state == OrbState.INCOMING) -1f else 1f
        val hot = if (bounces > 0) lerp(Yellow, PokeRed, (bounces / 5f).coerceAtMost(1f)) else base
        for (i in 4 downTo 1) drawCircle(hot.copy(alpha = 0.32f - i * 0.06f), r * (1f - i * 0.13f), Offset(p.x, p.y + back * r * i * (0.55f + bounces * 0.05f)))
    }
    // Aro que avisa: blanco en las mías, rojo en las que vienen a por mí.
    if (state == OrbState.READY) drawCircle(Color.White.copy(alpha = 0.55f + 0.3f * sin(t * 5f)), r * 1.22f, p, style = Stroke(r * 0.1f))
    if (state == OrbState.INCOMING) drawCircle(PokeRed.copy(alpha = 0.7f), r * 1.2f, p, style = Stroke(r * 0.09f))

    when (clan) {
        Clan.SOL -> rotate(t * 40f, p) {
            repeat(8) { i -> drawLine(Yellow, polar(p, r * 0.8f, i * PI.toFloat() / 4), polar(p, r * 1.18f, i * PI.toFloat() / 4), r * 0.24f, StrokeCap.Round) }
        }
        Clan.BOSQUE -> listOf(-1f, 1f).forEach { side ->
            val leaf = Path().apply {
                moveTo(p.x, p.y - r * 0.8f)
                quadraticTo(p.x + side * r * 0.15f, p.y - r * 1.55f, p.x + side * r * 0.85f, p.y - r * 1.4f)
                quadraticTo(p.x + side * r * 0.75f, p.y - r * 0.8f, p.x, p.y - r * 0.8f)
            }
            drawPath(leaf, if (side < 0) Color(0xFF2FA84F) else Color(0xFF7ED957))
        }
        Clan.MAR -> drawPath(Path().apply {
            moveTo(p.x - r * 0.62f, p.y - r * 0.7f)
            quadraticTo(p.x - r * 0.1f, p.y - r * 1.1f, p.x + r * 0.15f, p.y - r * 1.55f)
            quadraticTo(p.x + r * 0.35f, p.y - r * 1.0f, p.x + r * 0.62f, p.y - r * 0.7f)
            close()
        }, base)
        Clan.NEUTRO -> listOf(-1f, 1f).forEach { drawCircle(dark, r * 0.26f, Offset(p.x + it * r * 0.62f, p.y - r * 0.72f)) }
    }
    drawCircle(Brush.radialGradient(listOf(lerp(base, Color.White, 0.55f), base, dark), Offset(p.x - r * 0.3f, p.y - r * 0.35f), r * 1.5f), r, p)
    drawOval(Color.White.copy(alpha = 0.6f), Offset(p.x - r * 0.62f, p.y - r * 0.78f), Size(r * 0.6f, r * 0.34f))

    // Cara: contenta si es mía, traviesa si viene.
    val look = if (state == OrbState.INCOMING) 0.12f else -0.12f
    listOf(-1f, 1f).forEach { side ->
        val e = Offset(p.x + side * r * 0.34f, p.y + r * 0.02f)
        drawCircle(Color.White, r * 0.25f, e)
        drawCircle(Ink, r * 0.14f, Offset(e.x, e.y + r * look))
        if (state == OrbState.INCOMING) drawLine(Ink, Offset(e.x + side * r * 0.24f, e.y - r * 0.38f), Offset(e.x - side * r * 0.16f, e.y - r * 0.2f), r * 0.1f, StrokeCap.Round)
        else drawCircle(Color(0x66FF6FA0), r * 0.13f, Offset(p.x + side * r * 0.62f, p.y + r * 0.34f))
    }
    drawArc(Ink, 15f, 150f, false, Offset(p.x - r * 0.24f, p.y + r * 0.2f), Size(r * 0.48f, r * 0.36f), style = Stroke(r * 0.1f, cap = StrokeCap.Round))
    if (toughness > 1) drawCircle(Yellow, r * 1.08f, p, style = Stroke(r * 0.14f))
}

internal fun DrawScope.drawGift(c: Offset, r: Float, t: Float) = rotate(sin(t * 6f) * 10f, c) {
    drawCircle(Color(0x55FFFFFF), r * (1.5f + 0.15f * sin(t * 8f)), c)
    drawRoundRect(Purple, Offset(c.x - r, c.y - r * 0.6f), Size(r * 2, r * 1.6f), CornerRadius(r * 0.2f))
    drawRoundRect(lerp(Purple, Color.White, 0.25f), Offset(c.x - r * 1.12f, c.y - r * 0.8f), Size(r * 2.24f, r * 0.5f), CornerRadius(r * 0.18f))
    drawRect(Yellow, Offset(c.x - r * 0.18f, c.y - r * 0.8f), Size(r * 0.36f, r * 1.8f))
    listOf(-1f, 1f).forEach { drawOval(Yellow, Offset(c.x - r * 0.35f + it * r * 0.38f, c.y - r * 1.25f), Size(r * 0.7f, r * 0.45f), style = Stroke(r * 0.18f)) }
}

internal fun DrawScope.drawShield(left: Float, t: Float) {
    val y = size.height * ArenaField.READY_Y
    val alpha = if (left < 1.2f) 0.25f + 0.25f * sin(t * 20f) else 0.5f
    drawArc(Color(0xFF7FE3FF).copy(alpha = alpha), 180f, 180f, false, Offset(-size.width * 0.1f, y), Size(size.width * 1.2f, size.height * 0.14f), style = Stroke(size.width * 0.03f, cap = StrokeCap.Round))
}

private val hills = listOf(Color(0xFF8C7BEA), Color(0xFF6A5BD0), Color(0xFF4C3FA8))

/** Cielo de atardecer con nubes que se mueven y colinas detrás de las cartas. */
internal fun DrawScope.drawArenaBackground(t: Float) {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF5EC8FF), Color(0xFFA9E1FF), Color(0xFFFFD9EC))))
    repeat(5) { i ->
        val span = size.width * 1.5f
        val x = ((i * 0.37f * span + t * (10f + i * 5f)) % span) - size.width * 0.25f
        val y = size.height * (0.2f + i * 0.09f)
        val r = size.width * (0.05f + (i % 3) * 0.015f)
        listOf(0f to 1f, 1.1f to 1.3f, 2.3f to 0.9f).forEach { (dx, k) -> drawCircle(Color(0x88FFFFFF), r * k, Offset(x + dx * r, y - k * r * 0.3f)) }
    }
    hills.forEachIndexed { i, color ->
        val top = size.height * (0.62f + i * 0.06f)
        drawPath(Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, top)
            val n = 3 + i
            for (k in 0 until n) {
                val x0 = size.width * k / n
                val step = size.width / n
                quadraticTo(x0 + step / 2, top - size.height * 0.07f * if ((k + i) % 2 == 0) 1f else -0.4f, x0 + step, top)
            }
            lineTo(size.width, size.height)
            close()
        }, color)
    }
}

/** Chispitas, letreros y temblores. Solo adornan: no cambian nada del juego. */
internal class ArenaEffects {
    private class Bit(var x: Float, var y: Float, val vx: Float, var vy: Float, val color: Color, val size: Float, var life: Float)
    private class Sign(val text: String, val x: Float, var y: Float, val color: Color, val big: Boolean, var life: Float)
    private class Ring(val x: Float, val y: Float, val color: Color, var life: Float)

    private val bits = mutableListOf<Bit>()
    private val signs = mutableListOf<Sign>()
    private val rings = mutableListOf<Ring>()
    val flash = FloatArray(ArenaGame.TEAM_SIZE)
    val rivalFlash = FloatArray(ArenaGame.TEAM_SIZE)
    var time = 0f
        private set
    private var shake = 0f
    val shakeX: Float get() = sin(time * 70f) * shake * 9f
    private var combo = 0

    fun add(fx: List<Fx>, game: ArenaGame) {
        val cards = game.field.cards
        for (f in fx) when (f) {
            is Fx.Launched -> {
                burst(f.x, f.y, clanColor(f.clan), 6)
                if (f.returned) good(f.x, f.y, "¡Devuelta!")
            }
            is Fx.Popped -> {
                burst(f.x, f.y, clanColor(f.clan), 16)
                rings += Ring(f.x, f.y, clanColor(f.clan), 1f)
                good(f.x, f.y, "¡Pop!")
            }
            is Fx.Cracked -> { burst(f.x, f.y, Yellow, 8); sign("¡Otra vez!", f.x, f.y, Yellow) }
            is Fx.Hit -> {
                combo = 0
                flash[f.card] = 1f
                shake = 1f
                burst(cards[f.card].lane, 0.76f, PokeRed, 14)
                sign(if (f.strong) "-${f.damage} ¡uf!" else "-${f.damage}", cards[f.card].lane, 0.7f, PokeRed)
            }
            is Fx.Blocked -> { rings += Ring(cards[f.card].lane, 0.72f, Color(0xFF7FE3FF), 1f); sign("¡Protegida!", cards[f.card].lane, 0.68f, Color(0xFF7FE3FF)) }
            is Fx.Knockout -> sign("¡Fuera!", cards[f.card].lane, 0.62f, Color.White, big = true)
            is Fx.RivalHurt -> { rivalFlash[f.card] = 1f; sign("¡Toma! -${f.damage}", lane(f.card, game), 0.17f, Yellow); burst(lane(f.card, game), 0.08f, Yellow, 10) }
            is Fx.RivalKnockout -> { sign("¡Una menos!", 0.5f, 0.32f, Yellow, big = true); confetti() }
            is Fx.Opened -> {
                burst(f.x, f.y, Purple, 20)
                sign(when (f.kind) { GiftKind.HEAL -> "❤️ ¡Vida!"; GiftKind.SHIELD -> "🛡️ ¡Escudo!"; GiftKind.FURY -> "⚡ ¡A tope!" }, f.x.coerceIn(0.25f, 0.75f), f.y, Color.White, big = true)
            }
            Fx.SuperReady -> sign("¡SÚPER listo!", 0.5f, 0.55f, Yellow, big = true)
            Fx.SuperFired -> { shake = 1f; sign("¡¡SÚPER!!", 0.5f, 0.4f, Yellow, big = true) }
        }
    }

    private fun lane(i: Int, game: ArenaGame) = (i + 0.5f) / game.rivalTeam.size

    private fun good(x: Float, y: Float, word: String) {
        combo++
        sign(if (combo >= 3) "¡Racha x$combo!" else word, x, y, if (combo >= 3) Yellow else Color.White, big = combo % 5 == 0)
    }

    private fun sign(text: String, x: Float, y: Float, color: Color, big: Boolean = false) {
        if (signs.size > 8) signs.removeAt(0)
        signs += Sign(text, x, y, color, big, 1f)
    }

    private fun burst(x: Float, y: Float, color: Color, n: Int) = repeat(n) {
        val a = Random.nextFloat() * 2 * PI.toFloat()
        val v = 0.1f + Random.nextFloat() * 0.35f
        bits += Bit(x, y, cos(a) * v, sin(a) * v, lerp(color, Color.White, Random.nextFloat() * 0.6f), 0.006f + Random.nextFloat() * 0.012f, 1f)
    }

    private fun confetti() = repeat(30) {
        bits += Bit(Random.nextFloat(), 0.12f, (Random.nextFloat() - 0.5f) * 0.3f, Random.nextFloat() * 0.3f, listOf(Yellow, PokeRed, Green, Purple).random(), 0.014f, 1.3f)
    }

    fun step(dt: Float) {
        time += dt
        shake = (shake - dt * 3.5f).coerceAtLeast(0f)
        for (a in listOf(flash, rivalFlash)) for (i in a.indices) a[i] = (a[i] - dt * 3f).coerceAtLeast(0f)
        bits.forEach { it.x += it.vx * dt; it.y += it.vy * dt; it.vy += 0.5f * dt; it.life -= dt * 1.6f }
        signs.forEach { it.y -= 0.07f * dt; it.life -= dt * 1.1f }
        rings.forEach { it.life -= dt * 2.8f }
        bits.removeAll { it.life <= 0 }
        signs.removeAll { it.life <= 0 }
        rings.removeAll { it.life <= 0 }
    }

    fun drawBehindOrbs(d: DrawScope) = with(d) {
        rings.forEach { drawCircle(it.color.copy(alpha = it.life.coerceIn(0f, 1f)), size.width * (0.06f + 0.13f * (1 - it.life)), Offset(it.x * size.width, it.y * size.height), style = Stroke(size.width * 0.02f * it.life)) }
    }

    fun draw(d: DrawScope, measurer: TextMeasurer) = with(d) {
        bits.forEach { drawCircle(it.color.copy(alpha = it.life.coerceIn(0f, 1f)), it.size * size.width, Offset(it.x * size.width, it.y * size.height)) }
        signs.forEach { s ->
            val alpha = (s.life * 2).coerceIn(0f, 1f)
            val style = TextStyle(fontSize = if (s.big) 32.sp else 19.sp, fontWeight = FontWeight.Black)
            val m = measurer.measure(s.text, style)
            val at = Offset((s.x * size.width - m.size.width / 2).coerceIn(4f, (size.width - m.size.width - 4f).coerceAtLeast(4f)), s.y * size.height - m.size.height)
            drawText(m, Ink, at, alpha, drawStyle = Stroke(if (s.big) 14f else 10f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            drawText(m, s.color, at, alpha, drawStyle = Fill)
        }
    }

    companion object {
        fun shakesPhone(f: Fx) = f is Fx.Hit || f is Fx.Knockout || f is Fx.Opened || f is Fx.SuperFired
    }
}
