package com.pokevault.scanner.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pokevault.core.duel.Clan
import com.pokevault.core.duel.OrbState
import com.pokevault.core.towers.Clash
import com.pokevault.core.towers.LANES
import com.pokevault.core.towers.Mood
import com.pokevault.core.towers.Move
import com.pokevault.core.towers.Side
import com.pokevault.core.towers.TowersGame
import com.pokevault.core.towers.Trick
import com.pokevault.core.towers.Troop

internal val MyTower = Color(0xFF3F9BFF)
internal val RivalTower = Color(0xFFFF6B7A)

/** El turno que se está preparando. */
internal class Plan {
    var move by mutableStateOf(Move())
    /** Carta elegida, esperando a que se toque una torre. */
    var card by mutableStateOf<Int?>(null)
    /** Comodín elegido, esperando a que se toque una torre. */
    var trick by mutableStateOf<Trick?>(null)

    fun pickCard(i: Int) {
        trick = null
        if (i in move.defend || i in move.attack) free(i) else card = if (card == i) null else i
    }

    fun pickTrick(t: Trick) {
        card = null
        if (move.trick == t) move = move.copy(trick = null) else trick = if (trick == t) null else t
    }

    private fun free(i: Int) = change(move.defend.map { if (it == i) Move.NONE else it }, move.attack.map { if (it == i) Move.NONE else it })

    private fun change(defend: List<Int>, attack: List<Int>) {
        var m = move.copy(defend = defend, attack = attack)
        // El comodín se va con la carta a la que acompañaba.
        if ((m.trick == Trick.FURY || m.trick == Trick.MASK) && attack[m.trickLane] == Move.NONE) m = m.copy(trick = null)
        move = m
    }

    fun canTapMine(g: TowersGame, me: Side, lane: Int): Boolean {
        val attacked = g.incoming?.attack?.get(lane).let { it != null && it != Move.NONE } && g.towers.getValue(me)[lane] > 0
        return if (trick == Trick.REPAIR) g.towers.getValue(me)[lane] > 0 else trick == null && attacked && (card != null || move.defend[lane] != Move.NONE)
    }

    fun tapMine(lane: Int) {
        val c = card
        if (trick == Trick.REPAIR) { move = move.copy(trick = trick, trickLane = lane); trick = null; return }
        change(move.defend.mapIndexed { i, v -> if (i == lane) c ?: Move.NONE else v }, move.attack)
        card = null
    }

    fun canTapRival(g: TowersGame, me: Side, lane: Int): Boolean = when {
        trick == Trick.FURY || trick == Trick.MASK -> move.attack[lane] != Move.NONE
        trick != null || g.towers.getValue(me.other)[lane] <= 0 -> false
        card != null -> move.attack[lane] != Move.NONE || move.attack.count { it != Move.NONE } < g.attacksAllowed
        else -> move.attack[lane] != Move.NONE
    }

    fun tapRival(lane: Int) {
        if (trick != null) { move = move.copy(trick = trick, trickLane = lane); trick = null; return }
        val c = card
        change(move.defend, move.attack.mapIndexed { i, v -> if (i == lane) c ?: Move.NONE else v })
        card = null
    }
}

/** Choques del último turno, para verlos: [before] es como estaban las torres antes. */
internal class Replay(val before: TowersGame, val after: TowersGame) {
    /** De quién son las torres atacadas. */
    val target: Side = before.toMove
    val clashes: List<Clash> = after.lastClashes
    val seconds: Float = clashes.size * STEP + 1.2f

    fun hitAt(i: Int) = i * STEP + FLIGHT

    fun life(side: Side, lane: Int, t: Float): Int {
        if (t >= seconds) return after.towers.getValue(side)[lane]
        val i = clashes.indexOfFirst { it.lane == lane }
        val start = before.towers.getValue(side)[lane]
        if (i < 0) return start
        val c = clashes[i]
        val loss = if (side == target) c.damage.takeIf { t >= hitAt(i) } else c.rebound.takeIf { t >= hitAt(i) + FLIGHT * .7f }
        return (start - (loss ?: 0)).coerceAtLeast(0)
    }

    companion object {
        const val STEP = 1.15f
        const val FLIGHT = .7f
    }
}

@Composable
internal fun rememberSeconds(): State<Float> =
    rememberInfiniteTransition(label = "torres").animateFloat(0f, 74f, infiniteRepeatable(tween(74_000, easing = LinearEasing)), label = "tiempo")

/**
 * El tablero. Con [onSend] se puede preparar el turno; sin él solo se mira. [replay] se ve antes de nada y
 * al acabar llama a [onReplayed]. [replayAt] fija un instante concreto, para las capturas.
 */
@Composable
internal fun TowersBoard(
    game: TowersGame, me: Side, nick: String, plan: Plan, replay: Replay?, footer: @Composable () -> Unit,
    onReplayed: () -> Unit, onSend: ((Move) -> Unit)?, modifier: Modifier = Modifier, replayAt: Float? = null,
) {
    val time = rememberSeconds()
    val clock = remember(replay) { Animatable(0f) }
    LaunchedEffect(replay) {
        if (replay == null || replayAt != null) return@LaunchedEffect
        clock.animateTo(replay.seconds, tween((replay.seconds * 1000).toInt(), easing = LinearEasing))
        onReplayed()
    }
    replay?.clashes?.forEachIndexed { i, c ->
        val hit = clock.value >= replay.hitAt(i)
        LaunchedEffect(replay, i, hit) { if (hit) Sfx.play(if (c.damage > 0) "shake" else "star", rate = if (c.damage > 0) 1.2f else 1.4f) }
    }
    val t = replayAt ?: clock.value
    val planning = replay == null && onSend != null
    // Mientras se ven los choques, los ataques del turno nuevo todavía no están.
    val incoming = if (replay == null && game.toMove == me) game.incoming else null
    // Mis cartas que ya van hacia el rival, mientras espero.
    val flying = if (replay == null && game.toMove != me) game.incoming else null
    val towers = remember { mutableStateMapOf<Pair<Side, Int>, LayoutCoordinates>() }
    var root by remember { mutableStateOf<LayoutCoordinates?>(null) }
    fun life(s: Side, lane: Int) = replay?.life(s, lane, t) ?: game.towers.getValue(s)[lane]

    BoxWithConstraints(modifier.fillMaxSize().onGloballyPositioned { root = it }) {
        // En móviles bajitos todo encoge un poco para que el botón de enviar quede a la vista.
        val small = maxHeight < 620.dp
        val slot = if (small) 42.dp else 50.dp
        val tower = ((maxHeight - if (small) 372.dp else 400.dp) / 2).coerceIn(66.dp, 128.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(if (small) 4.dp else 6.dp)) {
            // Rival
            if (!small) Text(nick, color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp, maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(50)).background(RivalTower.darker(.2f)).padding(horizontal = 12.dp, vertical = 2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(LANES) { lane ->
                    val target = planning && plan.canTapRival(game, me, lane)
                    val attacker = if (planning) plan.move.attack[lane] else flying?.attack?.get(lane) ?: Move.NONE
                    val aid = if (planning) plan.move else flying
                    Lane(target && (plan.card != null || plan.trick != null), Modifier.testTag("rival$lane").clickable(remember { MutableInteractionSource() }, null, enabled = target) { Sfx.play("pop"); plan.tapRival(lane) }) {
                        TowerView(RivalTower, life(me.other, lane), tower, time) { towers[me.other to lane] = it }
                        Box(Modifier.height(slot), contentAlignment = Alignment.Center) {
                            if (attacker != Move.NONE) {
                                val fury = aid?.trick == Trick.FURY && aid.trickLane == lane
                                Slot(
                                    game.team(me)[attacker].clan, "⚔️${game.power(game.team(me)[attacker], if (planning) game.turn else game.turn - 1, fury)}",
                                    OrbState.READY, time, when { fury -> "⚡"; aid?.trick == Trick.MASK && aid.trickLane == lane -> "🎭"; else -> null },
                                )
                            } else if (planning && target) Text("⚔️", fontSize = 24.sp, modifier = Modifier.graphicsLayer { alpha = .55f })
                        }
                    }
                }
            }
            Hint(game, me, plan, planning, replay != null, incoming)
            // Yo
            val clashes = incoming?.let { game.clashes(it, plan.move) }.orEmpty()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(LANES) { lane ->
                    val target = planning && plan.canTapMine(game, me, lane)
                    val clash = clashes.firstOrNull { it.lane == lane }
                    val hidden = clash?.masked == true
                    Lane(target && (plan.card != null || plan.trick != null), Modifier.testTag("mia$lane").clickable(remember { MutableInteractionSource() }, null, enabled = target) { Sfx.play("pop"); plan.tapMine(lane) }) {
                        Box(Modifier.height(slot), contentAlignment = Alignment.Center) {
                            if (clash != null) {
                                val a = game.team(me.other)[clash.attacker]
                                if (hidden) Text("🎭 ⚔️?", fontSize = 22.sp, color = Ink, fontWeight = FontWeight.Black)
                                else Slot(a.clan, "⚔️${game.power(a, game.turn - 1, clash.fury)}", OrbState.INCOMING, time, if (clash.fury) "⚡" else null)
                            }
                        }
                        Box(contentAlignment = Alignment.BottomCenter) {
                            TowerView(MyTower, life(me, lane), tower, time) { towers[me to lane] = it }
                            val d = if (planning) plan.move.defend[lane] else Move.NONE
                            if (d != Move.NONE) Box(Modifier.padding(bottom = 22.dp)) { Slot(game.team(me)[d].clan, "🛡️${game.team(me)[d].defense}", OrbState.READY, time, null) }
                            if (planning && plan.move.trick == Trick.REPAIR && plan.move.trickLane == lane) Text("🔨+${TowersGame.REPAIR}", fontSize = 15.sp, fontWeight = FontWeight.Black, color = Green, modifier = Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(50)).background(Color.White).padding(horizontal = 5.dp))
                        }
                        if (planning) Forecast(clash, hidden)
                    }
                }
            }
            if (planning) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    game.team(me).forEachIndexed { i, troop -> TroopCard(troop, plan.card == i, i in plan.move.defend, i in plan.move.attack, time, Modifier.weight(1f).testTag("carta$i")) { Sfx.play("pop"); plan.pickCard(i) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Trick.entries.forEach { k ->
                        val left = k in game.tricksLeft(me)
                        CandyButton(
                            "${k.icon} ${k.label}", if (plan.move.trick == k) Green else if (plan.trick == k) Orange else Blue, Modifier.weight(1f).testTag(k.name),
                            enabled = left, fontSize = 13.sp, minHeight = 44.dp
                        ) { plan.pickTrick(k) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    var moods by remember { mutableStateOf(false) }
                    if (moods) {
                        Mood.entries.forEach { m ->
                            Text(m.icon, fontSize = 27.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).candySurface(corner = 14.dp).clickable { Sfx.play("pop"); plan.move = plan.move.copy(mood = m); moods = false }.padding(top = 6.dp, bottom = 9.dp))
                        }
                    } else {
                        CandyButton(plan.move.mood?.icon ?: "🙂+", Yellow, Modifier.width(74.dp), fontSize = 20.sp) { moods = true }
                        CandyButton("¡Enviar turno!", Pink, Modifier.weight(1f).testTag("enviar"), enabled = game.problem(plan.move) == null, fontSize = 22.sp, minHeight = 60.dp) { onSend?.invoke(plan.move) }
                    }
                }
            } else if (replay == null) footer()
        }
        if (replay != null) Shots(replay, me, t, time, towers, root)
    }
}

@Composable
private fun RowScope.Lane(glow: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    val pulse by rememberInfiniteTransition(label = "aqui").animateFloat(.35f, .9f, infiniteRepeatable(tween(480), RepeatMode.Reverse), label = "aqui")
    Column(
        modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (glow) Yellow.copy(alpha = pulse) else Color(0x73FFFFFF)).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) { content() }
}

@Composable
private fun TowerView(color: Color, life: Int, height: Dp, time: State<Float>, onPlaced: (LayoutCoordinates) -> Unit) {
    val part = life / TowersGame.TOWER.toFloat()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(height * .84f, height - 22.dp).onGloballyPositioned(onPlaced)) { drawTower(color, part, time.value) }
        Box(Modifier.width(height * .84f).height(20.dp), contentAlignment = Alignment.Center) {
            CandyBar(part, if (part > .4f) Green else PokeRed, height = 18.dp)
            Text(if (life > 0) "$life" else "¡Derribada!", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Black)
        }
    }
}

/** Una chispa con su número. Las chispas son los personajes de los juegos de la app: cada clan tiene la suya. */
@Composable
private fun Slot(clan: Clan, label: String, state: OrbState, time: State<Float>, extra: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xE6FFFFFF)).padding(start = 2.dp, end = 7.dp)) {
        Spark(clan, 40.dp, state, time)
        Text(label + extra.orEmpty(), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1)
    }
}

@Composable
internal fun Spark(clan: Clan, size: Dp, state: OrbState = OrbState.READY, time: State<Float>) = Canvas(Modifier.size(size)) {
    drawSpark(Offset(center.x, center.y + this.size.height * .1f), this.size.width * .3f, clan, if (state == OrbState.OUTGOING) OrbState.READY else state, 0, 1, time.value)
}

@Composable
private fun Forecast(c: Clash?, hidden: Boolean) {
    val (text, color) = when {
        c == null -> "tranquila" to Muted
        hidden -> "¿quién será?" to Purple
        c.rebound > 0 -> "¡rebota! ↩️${c.rebound}" to Green
        c.damage == 0 -> "¡parado!" to Green
        else -> "-${c.damage}" to PokeRed
    }
    Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1)
}

@Composable
private fun TroopCard(t: Troop, selected: Boolean, defending: Boolean, attacking: Boolean, time: State<Float>, modifier: Modifier, onClick: () -> Unit) {
    val busy = defending || attacking
    Column(
        modifier.graphicsLayer { translationY = if (selected) -8.dp.toPx() else 0f; alpha = if (busy) .6f else 1f }
            .candySurface(if (selected) Color(0xFFFFE36B) else Color.White, clanColor(t.clan), 14.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spark(t.clan, 44.dp, time = time)
        Text(t.name, color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (defending) "🛡️ defiende" else if (attacking) "⚔️ ataca" else "⚔️${t.attack} 🛡️${t.defense}", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Una frase que dice siempre qué se puede hacer ahora. */
@Composable
private fun Hint(g: TowersGame, me: Side, plan: Plan, planning: Boolean, replaying: Boolean, incoming: Move?) {
    val m = plan.move
    val threatened = incoming != null && incoming.attack.withIndex().any { it.value != Move.NONE && g.towers.getValue(me)[it.index] > 0 }
    val text = when {
        replaying -> "¡Allá van!"
        !planning -> return
        plan.trick == Trick.REPAIR -> "Toca la torre tuya que quieres reparar"
        plan.trick == Trick.FURY -> if (m.attack.all { it == Move.NONE }) "Primero manda una carta a atacar" else "Toca el ataque que pegará más fuerte"
        plan.trick == Trick.MASK -> if (m.attack.all { it == Move.NONE }) "Primero manda una carta a atacar" else "Toca el ataque que irá disfrazado"
        plan.card != null && threatened -> "Toca una torre: roja para atacar, azul para defender"
        plan.card != null -> if (m.attack.count { it != Move.NONE } >= g.attacksAllowed) "En el primer turno solo atacan ${TowersGame.FIRST_ATTACKS}" else "Toca una torre roja para atacarla"
        m.attack.all { it == Move.NONE } && m.defend.all { it == Move.NONE } -> if (threatened) "¡Te atacan! Elige una carta de abajo" else "Elige una carta de abajo"
        m.attack.all { it == Move.NONE } -> "Manda al menos una carta a atacar"
        else -> "Cuando estés listo, ¡envía tu turno!"
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().candySurface(Color.White, Color(0xFFB07BFF), 16.dp).padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 9.dp)) {
        if (incoming?.mood != null) Text(incoming.mood!!.icon, fontSize = 22.sp)
        Text(text, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        if (g.bonus() > 0) Text("🔥+${g.bonus()}", color = PokeRed, fontSize = 14.sp, fontWeight = FontWeight.Black)
    }
}

/** Las chispas que vuelan hacia las torres, con el daño que hacen. */
@Composable
private fun Shots(r: Replay, me: Side, t: Float, time: State<Float>, towers: Map<Pair<Side, Int>, LayoutCoordinates>, root: LayoutCoordinates?) {
    val origin = root?.takeIf { it.isAttached }?.positionInRoot() ?: return
    fun center(s: Side, lane: Int): Offset? = towers[s to lane]?.takeIf { it.isAttached }?.boundsInRoot()?.center?.minus(origin)
    r.clashes.forEachIndexed { i, c ->
        val from = center(r.target.other, c.lane) ?: return@forEachIndexed
        val to = center(r.target, c.lane) ?: return@forEachIndexed
        val k = (t - r.hitAt(i)) / Replay.FLIGHT + 1f
        val attacker = r.after.team(r.target.other)[c.attacker]
        val back = Replay.FLIGHT * .7f
        val since = t - r.hitAt(i)
        val at = when {
            k in 0f..1f -> from + (to - from) * (k * k)
            c.rebound > 0 && since in 0f..back -> to + (from - to) * (since / back)
            else -> null
        }
        Canvas(Modifier.fillMaxSize()) {
            if (at != null) drawSpark(at, 24.dp.toPx() * if (c.fury) 1.35f else 1f, attacker.clan, if (r.target == me) OrbState.INCOMING else OrbState.OUTGOING, if (c.fury) 5 else 0, 1, time.value)
            if (since in 0f..Replay.STEP) {
                val p = since / Replay.STEP
                repeat(12) { n ->
                    val a = n * 30f / 57.3f
                    val d = 62.dp.toPx() * p
                    drawPath(starPath(Offset(to.x + kotlin.math.cos(a) * d, to.y + kotlin.math.sin(a) * d), 8.dp.toPx() * (1 - p) + 1f, p * 3), if (c.damage > 0) Orange else Green)
                }
            }
        }
        if (since in 0f..Replay.STEP) {
            val text = when { c.rebound > 0 -> "¡Rebota!"; c.damage == 0 -> "¡Parado!"; else -> "-${c.damage}" }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.width(130.dp).offset { androidx.compose.ui.unit.IntOffset((to.x - 65.dp.toPx()).toInt(), (to.y - 30.dp.toPx() - since * 26.dp.toPx()).toInt()) }
            ) { GameTitle(text, 30.sp, color = if (c.damage > 0) Yellow else Color.White, maxLines = 1) }
        }
    }
}
