package com.pokevault.scanner.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pokevault.core.duel.ArenaGame
import com.pokevault.core.duel.DuelError
import com.pokevault.core.duel.Fighter
import com.pokevault.core.duel.Orb
import com.pokevault.core.duel.OrbState
import com.pokevault.core.duel.Outcome
import com.pokevault.core.duel.Phase
import com.pokevault.scanner.DuelSession
import kotlin.math.ceil
import kotlin.math.hypot

private const val CARD_TOP = 0.72f
private const val RIVAL_BAR = 0.15f

/** El campo de juego: arriba el rival, abajo mis cartas y en medio las chispas volando. */
@Composable
internal fun ArenaScreen(session: DuelSession, sound: Boolean, onFinished: (won: Boolean) -> Unit, onLeave: () -> Unit) {
    val game = session.game
    val context = LocalContext.current
    val view = LocalView.current
    val effects = remember(session) { ArenaEffects() }
    val sounds = remember(session) { ArenaSounds(context, sound) }
    DisposableEffect(sounds) { onDispose { sounds.release() } }

    // Cambia en cada fotograma; lo que lo lee se vuelve a dibujar.
    var frame by remember(session) { mutableLongStateOf(0L) }
    LaunchedEffect(session) {
        var last = 0L
        var phase = game.phase
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else (now - last) / 1e9f
                last = now
                session.step(dt)
                val fx = game.takeFx()
                effects.add(fx, game)
                effects.step(dt.coerceAtMost(0.05f))
                sounds.play(fx)
                if (fx.any(ArenaEffects::shakesPhone)) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                if (phase != game.phase) {
                    phase = game.phase
                    if (phase == Phase.FINISHED) {
                        sounds.finish(game.outcome)
                        // Las estrellas de premio son para las partidas contra otro niño.
                        if (!session.practice) onFinished(game.outcome == Outcome.WIN)
                    }
                }
                frame = now
            }
        }
    }
    ArenaContent(game, effects, { frame }, onLeave)
}

/** [frame] se lee solo donde hace falta, para no recomponer toda la pantalla 60 veces por segundo. */
@Composable
internal fun ArenaContent(game: ArenaGame, effects: ArenaEffects, frame: () -> Long, onLeave: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().clip(RoundedCornerShape(0.dp))) {
        val w = maxWidth
        val h = maxHeight
        val text = rememberTextMeasurer()

        Canvas(
            Modifier.fillMaxSize()
                .graphicsLayer { frame(); translationX = effects.shakeX * density }
                .pointerInput(game) { orbGestures(game) }
        ) {
            frame()
            drawArenaBackground(effects.time)
            effects.drawBehindOrbs(this)
            game.field.gift?.let { drawGift(Offset(it.x * size.width, it.y * size.height), size.width * 0.08f, effects.time) }
        }

        TeamRow(w, h * 0.005f, h * (RIVAL_BAR - 0.03f), game.rivalTeam, small = true) { i ->
            frame()
            CardLook(game.rivalLife[i], effects.rivalFlash[i], 0f)
        }
        TeamRow(w, h * CARD_TOP, h * 0.17f, game.field.cards.map { it.fighter }, small = false) { i ->
            frame()
            CardLook(game.field.cards[i].life, effects.flash[i], game.field.cards[i].charge)
        }

        // Las chispas van por encima de las cartas, pero no reciben los toques: los recibe el campo.
        Canvas(Modifier.fillMaxSize()) {
            frame()
            if (game.field.shield > 0) drawShield(game.field.shield, effects.time)
            val r = size.width * ORB_RADIUS
            for (o in game.field.orbs) {
                drawSpark(Offset(o.x * size.width, o.y * size.height), if (o.big) r * 1.5f else r, o.clan, o.state, o.bounces, o.toughness, effects.time + o.id)
            }
            effects.draw(this, text)
        }

        Hud(game, frame, Modifier.align(Alignment.TopCenter).offset(y = h * RIVAL_BAR))
        SuperBar(game, effects, frame, Modifier.align(Alignment.BottomCenter).height(h * 0.085f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp))
        Overlay(game, frame, onLeave)
        Text(
            "✕", color = Ink, fontWeight = FontWeight.Black, fontSize = 18.sp,
            modifier = Modifier.align(Alignment.TopStart).offset(y = h * RIVAL_BAR).padding(6.dp).clip(RoundedCornerShape(50)).background(Color(0xAAFFFFFF)).clickable(onClick = onLeave).padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

private const val ORB_RADIUS = 0.068f

/**
 * Deslizar hacia arriba lanza o devuelve; un toque explota la que cae o lanza la propia. Valen varios
 * dedos a la vez, y también arrastrar por encima de las chispas sin levantar el dedo.
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.orbGestures(game: ArenaGame) {
    class Grab(val orb: Int, val from: Offset)
    val grabs = mutableMapOf<PointerId, Grab>()
    val slop = 14.dp.toPx()

    fun nearest(p: Offset, reach: Float): Orb? = game.field.orbs
        .filter { it.state != OrbState.OUTGOING }
        .map { it to hypot(it.x * size.width - p.x, it.y * size.height - p.y) }
        .filter { (o, d) -> d < reach * if (o.big) 1.4f else 1f }
        // Si hay dudas, primero la que está cayendo.
        .minByOrNull { (o, d) -> if (o.state == OrbState.INCOMING) d * 0.7f else d }?.first

    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            for (c in event.changes) {
                val p = c.position
                val grab = grabs[c.id]
                if (c.changedToDown()) {
                    val g = game.field.gift
                    if (g != null && hypot(g.x * size.width - p.x, g.y * size.height - p.y) < size.width * 0.15f) game.openGift()
                    else nearest(p, size.width * 0.15f)?.let { grabs[c.id] = Grab(it.id, p) }
                } else if (c.changedToUp()) {
                    grabs.remove(c.id)?.let { tapped(game, it.orb) }
                } else if (grab == null) {
                    if (c.pressed) nearest(p, size.width * 0.09f)?.let { grabs[c.id] = Grab(it.id, c.previousPosition) }
                } else {
                    val dx = p.x - grab.from.x
                    val dy = p.y - grab.from.y
                    if (dy < -slop) {
                        // Prolonga la dirección del dedo hasta arriba: ahí están las cartas del rival.
                        val o = game.field.orbs.firstOrNull { it.id == grab.orb }
                        if (o != null) game.launch(o.id, o.x + dx / -dy * o.y * size.height / size.width)
                        grabs.remove(c.id)
                    } else if (hypot(dx, dy) > slop * 3) {
                        grabs.remove(c.id)?.let { tapped(game, it.orb) }
                    }
                }
            }
        }
    }
}

private fun tapped(game: ArenaGame, id: Int) {
    val o = game.field.orbs.firstOrNull { it.id == id } ?: return
    if (o.state == OrbState.INCOMING) game.pop(id)
    // Un toque sin dirección va a la carta más floja del rival.
    else game.rivalLife.withIndex().filter { it.value > 0 }.minByOrNull { it.value }?.let { game.launch(id, (it.index + 0.5f) / game.rivalLife.size) }
}

private class CardLook(val life: Int, val flash: Float, val charge: Float)

@Composable
private fun TeamRow(width: Dp, top: Dp, height: Dp, team: List<Fighter>, small: Boolean, look: (Int) -> CardLook) {
    val cardW = height * 63f / 88f
    team.forEachIndexed { i, f ->
        Column(
            Modifier.offset(x = width * ((i + 0.5f) / team.size) - cardW / 2, y = top).width(cardW)
                .graphicsLayer {
                    val l = look(i)
                    alpha = if (l.life > 0) 1f else 0.3f
                    rotationZ = l.flash * 9f
                    val s = 1f - l.flash * 0.12f
                    scaleX = s
                    scaleY = s
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box {
                DuelCard(
                    f.imageUrl, f.clan,
                    Modifier.fillMaxWidth().border(if (small) 2.dp else 3.dp, clanColor(f.clan), RoundedCornerShape(10.dp)), large = !small
                )
                Text(f.clan.icon, fontSize = if (small) 13.sp else 18.sp, modifier = Modifier.align(Alignment.TopStart).padding(2.dp))
            }
            Box(
                Modifier.padding(top = 3.dp).fillMaxWidth().height(if (small) 7.dp else 10.dp).drawBehind {
                    val part = (look(i).life.toFloat() / f.maxLife).coerceIn(0f, 1f)
                    val round = CornerRadius(size.height / 2)
                    drawRoundRect(Color(0x66000000), cornerRadius = round)
                    drawRoundRect(if (part > 0.35f) Green else PokeRed, size = Size(size.width * part, size.height), cornerRadius = round)
                }
            )
            if (!small) Text(f.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Hud(game: ArenaGame, frame: () -> Long, modifier: Modifier) {
    // Solo se recompone cuando cambia el segundo, no en cada fotograma.
    val seconds by rememberDerived { frame(); ceil(game.timeLeft).toInt() }
    Text(
        "⏱ $seconds", color = if (seconds <= 10) PokeRed else Ink, fontSize = 18.sp, fontWeight = FontWeight.Black,
        modifier = modifier.padding(top = 6.dp).clip(RoundedCornerShape(50)).background(Color(0xCCFFFFFF)).padding(horizontal = 14.dp, vertical = 3.dp)
    )
}

@Composable
private fun SuperBar(game: ArenaGame, effects: ArenaEffects, frame: () -> Long, modifier: Modifier) {
    val full by rememberDerived { frame(); game.field.energy >= 1f }
    Box(
        modifier
            .graphicsLayer {
                frame()
                val s = if (full) 1f + 0.03f * kotlin.math.sin(effects.time * 9f) else 1f
                scaleX = s
                scaleY = s
            }
            .clip(RoundedCornerShape(50)).background(Color(0x88202A55))
            .clickable(enabled = full) { game.superShot() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            frame()
            val r = CornerRadius(size.height / 2)
            drawRoundRect(Brush.horizontalGradient(listOf(Yellow, Orange, PokeRed)), size = Size(size.width * game.field.energy, size.height), cornerRadius = r)
            drawRoundRect(Color(0x44FFFFFF), size = Size(size.width * game.field.energy, size.height * 0.4f), cornerRadius = r)
        }
        Text(if (full) "🌟 ¡SÚPER! ¡TOCA! 🌟" else "🌟 Defiende para llenar el SÚPER", color = Color.White, fontWeight = FontWeight.Black, fontSize = if (full) 20.sp else 13.sp)
    }
}

private class OverlayState(val phase: Phase, val count: Int, val outcome: Outcome?, val mine: Boolean, val theirs: Boolean, val ended: DuelError?) {
    private val key get() = listOf(phase, count, outcome, mine, theirs, ended)
    override fun equals(other: Any?) = other is OverlayState && other.key == key
    override fun hashCode() = key.hashCode()
}

@Composable
private fun Overlay(game: ArenaGame, frame: () -> Long, onLeave: () -> Unit) {
    val s by rememberDerived {
        frame()
        OverlayState(game.phase, ceil(game.countdown).toInt(), game.outcome, game.iWantRematch, game.rivalWantsRematch, game.ended)
    }
    if (s.phase == Phase.PLAYING && s.ended == null) return
    Box(Modifier.fillMaxSize().background(Color(0x55101A40)), contentAlignment = Alignment.Center) {
        if (s.phase == Phase.COUNTDOWN && s.ended == null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${s.count.coerceAtLeast(1)}", color = Yellow, fontSize = 120.sp, fontWeight = FontWeight.Black)
                Text("Lanza hacia arriba 👆\nToca las que caen 💥", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            }
            return@Box
        }
        Column(
            Modifier.padding(28.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(CardWhite).border(5.dp, Yellow, RoundedCornerShape(26.dp)).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val (title, color) = when {
                s.outcome == Outcome.WIN -> "🏆 ¡Has ganado!" to Green
                s.outcome == Outcome.LOSE -> "¡Casi! Gana tu rival" to Purple
                s.outcome == Outcome.DRAW -> "🤝 ¡Empate!" to Orange
                s.ended == DuelError.LEFT -> "Tu rival se ha ido" to Ink
                s.ended != null -> "Se ha cortado la conexión" to Ink
                else -> "¡Contando la vida!" to Ink
            }
            Text(title, color = color, fontSize = 28.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            if (s.phase == Phase.FINISHED) when {
                s.ended != null -> Text("Tu rival se ha ido.", color = Muted)
                s.mine -> Text("Esperando a que tu rival quiera la revancha...", color = Muted, textAlign = TextAlign.Center)
                else -> {
                    if (s.theirs) Text("¡Tu rival quiere la revancha!", color = Orange, fontWeight = FontWeight.Bold)
                    DuelButton("⚔️ ¡Revancha!", PokeRed, true, Modifier.fillMaxWidth()) { game.rematch() }
                }
            }
            if (s.phase == Phase.FINISHED || s.ended != null) DuelButton("Volver", Purple, true, Modifier.fillMaxWidth(), onLeave)
        }
    }
}

@Composable
private fun <T> rememberDerived(calculation: () -> T) = remember { androidx.compose.runtime.derivedStateOf(calculation) }
