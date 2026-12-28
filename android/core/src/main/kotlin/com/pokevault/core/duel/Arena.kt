package com.pokevault.core.duel

import kotlin.math.abs
import kotlin.random.Random

/*
 * "Choque de Baúles": acción en directo entre dos móviles.
 *
 * Las tres cartas de cada jugador fabrican chispas. Se lanzan con el dedo hacia arriba, salen de la
 * pantalla y caen en la del rival, que puede explotarlas con un toque o devolverlas.
 *
 * Cada móvil manda en su propio campo: decide qué chispas le dan y cuánta vida le queda, y se lo
 * cuenta al otro. Así el juego va fluido aunque la conexión tarde un poco.
 *
 * Coordenadas: x de 0 (izquierda) a 1, y de 0 (arriba) a 1. Tiempos en segundos.
 */

enum class OrbState { READY, INCOMING, OUTGOING }

class Orb internal constructor(
    val id: Int,
    val clan: Clan,
    val power: Int,
    var x: Float,
    var y: Float,
    var state: OrbState,
    /** Veces que ha cruzado de vuelta: cada una va más rápida y pega más. */
    val bounces: Int = 0,
    /** Toques que aguanta antes de explotar. */
    var toughness: Int = 1,
    /** Carta que la ha fabricado, si aún está en su sitio. */
    val card: Int = -1,
) {
    internal var vx = 0f
    internal var vy = 0f
    val big: Boolean get() = power >= BIG_POWER

    internal companion object {
        const val BIG_POWER = 45
    }
}

class CardState internal constructor(val fighter: Fighter, val lane: Float) {
    var life: Int = fighter.maxLife
        internal set
    /** De 0 a 1: cuánto le falta para fabricar otra chispa. */
    var charge: Float = 0f
        internal set
    val alive: Boolean get() = life > 0
}

enum class GiftKind { HEAL, SHIELD, FURY }

class Gift internal constructor(val kind: GiftKind, var x: Float, val y: Float, internal val vx: Float)

/** Cosas que acaban de pasar en mi campo, para los dibujos, los sonidos y la vibración. */
sealed interface Fx {
    data class Launched(val x: Float, val y: Float, val clan: Clan, val returned: Boolean) : Fx
    data class Popped(val x: Float, val y: Float, val clan: Clan) : Fx
    data class Cracked(val x: Float, val y: Float, val clan: Clan) : Fx
    data class Hit(val card: Int, val damage: Int, val strong: Boolean) : Fx
    data class Blocked(val card: Int) : Fx
    data class Knockout(val card: Int) : Fx
    data class RivalHurt(val card: Int, val damage: Int) : Fx
    data class RivalKnockout(val card: Int) : Fx
    data class Opened(val kind: GiftKind, val x: Float, val y: Float) : Fx
    data object SuperReady : Fx
    data object SuperFired : Fx
}

/** Lo que se ve y se toca en un móvil. No sabe nada de la red. */
class ArenaField internal constructor(team: List<Fighter>, private val random: Random) {
    val cards: List<CardState> = team.mapIndexed { i, f -> CardState(f, (i + 0.5f) / team.size) }
    private val _orbs = mutableListOf<Orb>()
    val orbs: List<Orb> get() = _orbs
    var gift: Gift? = null
        private set
    /** De 0 a 1; con 1 se puede lanzar el Súper. */
    var energy: Float = 0f
        private set
    var shield: Float = 0f
        private set
    var fury: Float = 0f
        private set
    val defeated: Boolean get() = cards.none { it.alive }
    /** Vida que queda en milésimas de la total, para comparar equipos distintos. */
    val lifeLeft: Int get() = cards.sumOf { it.life } * 1000 / cards.sumOf { it.fighter.maxLife }

    internal val fx = mutableListOf<Fx>()
    internal val outbox = mutableListOf<Shot>()
    private var nextId = 1
    private var nextGift = 8f + random.nextFloat() * 5f

    init {
        // La primera chispa sale enseguida, escalonada.
        cards.forEachIndexed { i, c -> c.charge = 0.8f - i * 0.25f }
    }

    internal fun step(dt: Float) {
        shield = (shield - dt).coerceAtLeast(0f)
        fury = (fury - dt).coerceAtLeast(0f)
        charge(dt)
        val it = _orbs.iterator()
        val landed = mutableListOf<Orb>()
        while (it.hasNext()) {
            val o = it.next()
            o.x += o.vx * dt
            o.y += o.vy * dt
            if (o.state == OrbState.OUTGOING && o.y < -0.08f) it.remove()
            if (o.state == OrbState.INCOMING && o.y >= LAND_Y) {
                it.remove()
                landed += o
            }
        }
        landed.forEach(::land)
        moveGift(dt)
    }

    private fun charge(dt: Float) {
        // Quien se queda con menos cartas carga más deprisa: siempre se puede remontar.
        val alive = cards.count { it.alive }
        val hurry = when {
            alive * 3 <= cards.size -> 1.7f
            alive < cards.size -> 1.25f
            else -> 1f
        } * if (fury > 0) 2.5f else 1f
        cards.forEachIndexed { i, c ->
            if (!c.alive || _orbs.any { it.state == OrbState.READY && it.card == i }) return@forEachIndexed
            c.charge += dt * hurry / CHARGE_S
            if (c.charge >= 1f) {
                c.charge = 0f
                _orbs += Orb(nextId++, c.fighter.clan, c.fighter.strength, c.lane, READY_Y, OrbState.READY, card = i)
            }
        }
    }

    private fun moveGift(dt: Float) {
        val g = gift
        if (g != null) {
            g.x += g.vx * dt
            if (g.x < -0.15f || g.x > 1.15f) gift = null
            return
        }
        nextGift -= dt
        if (nextGift > 0) return
        nextGift = 11f + random.nextFloat() * 6f
        val fromLeft = random.nextBoolean()
        val speed = 0.28f + random.nextFloat() * 0.1f
        gift = Gift(GiftKind.entries.random(random), if (fromLeft) -0.1f else 1.1f, 0.3f + random.nextFloat() * 0.2f, if (fromLeft) speed else -speed)
    }

    private fun land(o: Orb) {
        val i = cards.indices.filter { cards[it].alive }.minByOrNull { abs(cards[it].lane - o.x) } ?: return
        if (shield > 0) {
            fx += Fx.Blocked(i)
            return
        }
        val c = cards[i]
        val strong = o.clan.beats(c.fighter.clan)
        val damage = if (strong) o.power * 3 / 2 else o.power
        c.life = (c.life - damage).coerceAtLeast(0)
        fx += Fx.Hit(i, damage, strong)
        if (!c.alive) {
            fx += Fx.Knockout(i)
            _orbs.removeAll { it.state == OrbState.READY && it.card == i }
        }
    }

    internal fun receive(s: Shot) {
        val time = (FALL_S - 0.17f * s.bounces).coerceAtLeast(1.1f)
        _orbs += Orb(nextId++, s.clan, s.power, s.fromX, 0f, OrbState.INCOMING, s.bounces, s.toughness).apply {
            vy = LAND_Y / time
            vx = (s.toX - s.fromX) / time
        }
    }

    /** Lanza una chispa mía o devuelve una del rival hacia el punto [toX] de su campo. */
    internal fun launch(id: Int, toX: Float): Boolean {
        val o = _orbs.firstOrNull { it.id == id && it.state != OrbState.OUTGOING } ?: return false
        val returned = o.state == OrbState.INCOMING
        // Las gigantes hay que romperlas: no se pueden devolver.
        if (returned && o.toughness > 1) return crack(o)
        _orbs.remove(o)
        val bounces = if (returned) (o.bounces + 1).coerceAtMost(MAX_BOUNCES) else 0
        val power = if (returned) (o.power * 6 / 5).coerceAtMost(MAX_RETURN_POWER) else o.power
        fire(o.x, o.y, toX, o.clan, power, bounces, 1)
        fx += Fx.Launched(o.x, o.y, o.clan, returned)
        if (returned) charged(0.13f)
        return true
    }

    internal fun pop(id: Int): Boolean {
        val o = _orbs.firstOrNull { it.id == id && it.state == OrbState.INCOMING } ?: return false
        return crack(o)
    }

    private fun crack(o: Orb): Boolean {
        o.toughness--
        if (o.toughness > 0) {
            fx += Fx.Cracked(o.x, o.y, o.clan)
        } else {
            _orbs.remove(o)
            fx += Fx.Popped(o.x, o.y, o.clan)
            charged(0.08f)
        }
        return true
    }

    private fun charged(amount: Float) {
        if (energy >= 1f) return
        energy = (energy + amount).coerceAtMost(1f)
        if (energy >= 1f) fx += Fx.SuperReady
    }

    /** Una chispa gigante contra cada zona del rival. */
    internal fun superShot(): Boolean {
        val alive = cards.filter { it.alive }
        if (energy < 1f || alive.isEmpty()) return false
        energy = 0f
        val c = alive.maxBy { it.fighter.strength }
        for (lane in SUPER_LANES) fire(c.lane, READY_Y, lane, c.fighter.clan, SUPER_POWER, 0, 2)
        fx += Fx.SuperFired
        return true
    }

    private fun fire(x: Float, y: Float, toX: Float, clan: Clan, power: Int, bounces: Int, toughness: Int) {
        val to = toX.coerceIn(0f, 1f)
        _orbs += Orb(nextId++, clan, power, x, y, OrbState.OUTGOING, bounces, toughness).apply {
            vy = -(y + 0.1f) / EXIT_S
            vx = (to - x) / EXIT_S
        }
        // Se avisa ya, no al salir de la pantalla: el vuelo tapa lo que tarda la conexión.
        outbox += Shot(clan, power, x.coerceIn(0f, 1f), to, bounces, toughness)
    }

    internal fun openGift(): Boolean {
        val g = gift ?: return false
        gift = null
        when (g.kind) {
            GiftKind.HEAL -> cards.filter { it.alive }.minByOrNull { it.life * 1000 / it.fighter.maxLife }?.let {
                it.life = (it.life + it.fighter.maxLife * 3 / 10).coerceAtMost(it.fighter.maxLife)
            }
            GiftKind.SHIELD -> shield = 5f
            GiftKind.FURY -> fury = 5f
        }
        fx += Fx.Opened(g.kind, g.x, g.y)
        return true
    }

    companion object {
        const val READY_Y = 0.66f
        const val LAND_Y = 0.76f
        private const val CHARGE_S = 1.9f
        private const val FALL_S = 2.3f
        private const val EXIT_S = 0.4f
        internal const val MAX_BOUNCES = 9
        internal const val MAX_RETURN_POWER = 44
        internal const val SUPER_POWER = 50
        private val SUPER_LANES = listOf(1f / 6, 0.5f, 5f / 6)
    }
}

/** Una chispa que cruza de un móvil al otro. */
data class Shot(val clan: Clan, val power: Int, val fromX: Float, val toX: Float, val bounces: Int, val toughness: Int)

/** El camino hasta el rival: la red, o la memoria cuando se juega contra la app. */
interface Link {
    fun send(m: Message)
    /** Siguiente mensaje recibido, o null. No espera. */
    fun poll(): Message?
    /** Distinto de null cuando la conexión ha terminado. */
    val ended: DuelError?
}

enum class Phase { COUNTDOWN, PLAYING, COUNTING, FINISHED }
enum class Outcome { WIN, LOSE, DRAW }

/**
 * Una partida vista desde uno de los móviles. Se usa siempre desde el mismo hilo (el de la pantalla):
 * [step] en cada fotograma y las jugadas cuando el niño toca.
 */
class ArenaGame(mine: List<Fighter>, theirs: List<Fighter>, private val link: Link, private val random: Random = Random.Default) {
    // Los dos equipos juegan con el mismo número de cartas: el del equipo más corto.
    private val size = minOf(mine.size, theirs.size, TEAM_SIZE).also { require(it > 0) { "Hace falta al menos una carta" } }
    private val myTeam = mine.take(size)
    val rivalTeam: List<Fighter> = theirs.take(size)

    private var game = 1
    var field = ArenaField(myTeam, random)
        private set
    var rivalLife: List<Int> = rivalTeam.map { it.maxLife }
        private set
    var phase = Phase.COUNTDOWN
        private set
    var countdown = COUNTDOWN_S
        private set
    var timeLeft = MATCH_S
        private set
    var outcome: Outcome? = null
        private set
    var iWantRematch = false
        private set
    var rivalWantsRematch = false
        private set
    val ended: DuelError? get() = if (silent) DuelError.LOST else link.ended

    private var myFinal = 0
    private var rivalFinal: Int? = null
    private var sentLife = field.cards.map { it.life }
    private var waiting = 0f
    private var silent = false

    /** Avanza [seconds]. Si la app estuvo en segundo plano llega un salto grande, y se recupera a pasitos. */
    fun step(seconds: Float) {
        var left = seconds.coerceIn(0f, MATCH_S + COUNTDOWN_S)
        receive()
        while (left > 0f) {
            tick(minOf(left, TICK))
            left -= TICK
        }
    }

    /** Lo ocurrido desde la última llamada. */
    fun takeFx(): List<Fx> = field.fx.toList().also { field.fx.clear() }

    fun launch(orb: Int, toX: Float) = act { field.launch(orb, toX) }
    fun pop(orb: Int) = act { field.pop(orb) }
    fun openGift() = act { field.openGift() }
    fun superShot() = act { field.superShot() }

    fun rematch() {
        if (phase != Phase.FINISHED || iWantRematch) return
        iWantRematch = true
        link.send(Message.Rematch)
        restart()
    }

    private fun act(move: () -> Boolean): Boolean = (phase == Phase.PLAYING && move()).also { flush() }

    private fun tick(dt: Float) {
        when (phase) {
            Phase.COUNTDOWN -> {
                countdown -= dt
                if (countdown <= 0f) phase = Phase.PLAYING
            }
            Phase.PLAYING -> {
                if (link.ended != null) return
                timeLeft = (timeLeft - dt).coerceAtLeast(0f)
                field.step(dt)
                flush()
                if (field.defeated || timeLeft <= 0f) finish()
            }
            Phase.COUNTING -> {
                waiting += dt
                if (waiting > FINAL_WAIT_S) silent = true
            }
            Phase.FINISHED -> Unit
        }
    }

    private fun flush() {
        field.outbox.forEach { link.send(Message.Launch(game, it)) }
        field.outbox.clear()
        val now = field.cards.map { it.life }
        if (now != sentLife) {
            sentLife = now
            link.send(Message.Life(game, now))
        }
    }

    private fun receive() {
        while (true) {
            when (val m = link.poll() ?: return) {
                is Message.Launch -> if (m.game == game && phase != Phase.COUNTING && phase != Phase.FINISHED) field.receive(m.shot)
                is Message.Life -> if (m.game == game && m.life.size == size) rivalLife(m.life)
                is Message.Final -> if (m.game == game) {
                    rivalFinal = m.lifeLeft
                    if (phase == Phase.COUNTDOWN || phase == Phase.PLAYING) finish() else decide()
                }
                Message.Rematch -> if (phase == Phase.FINISHED) {
                    rivalWantsRematch = true
                    restart()
                }
                else -> Unit
            }
        }
    }

    private fun rivalLife(now: List<Int>) {
        now.forEachIndexed { i, raw ->
            val life = raw.coerceIn(0, rivalTeam[i].maxLife)
            if (life < rivalLife[i]) {
                field.fx += Fx.RivalHurt(i, rivalLife[i] - life)
                if (life == 0) field.fx += Fx.RivalKnockout(i)
            }
        }
        rivalLife = now.mapIndexed { i, raw -> raw.coerceIn(0, rivalTeam[i].maxLife) }
    }

    /** Mi campo se para y le digo al rival con cuánta vida he acabado; el resultado sale de los dos números. */
    private fun finish() {
        phase = Phase.COUNTING
        waiting = 0f
        myFinal = field.lifeLeft
        link.send(Message.Final(game, myFinal))
        decide()
    }

    private fun decide() {
        val theirs = rivalFinal ?: return
        if (phase != Phase.COUNTING) return
        phase = Phase.FINISHED
        outcome = when {
            myFinal > theirs -> Outcome.WIN
            myFinal < theirs -> Outcome.LOSE
            else -> Outcome.DRAW
        }
    }

    private fun restart() {
        if (!iWantRematch || !rivalWantsRematch) return
        game++
        field = ArenaField(myTeam, random)
        rivalLife = rivalTeam.map { it.maxLife }
        sentLife = field.cards.map { it.life }
        phase = Phase.COUNTDOWN
        countdown = COUNTDOWN_S
        timeLeft = MATCH_S
        outcome = null
        iWantRematch = false
        rivalWantsRematch = false
        rivalFinal = null
    }

    companion object {
        const val TEAM_SIZE = 3
        const val MATCH_S = 90f
        private const val COUNTDOWN_S = 3f
        private const val FINAL_WAIT_S = 12f
        private const val TICK = 1f / 60
    }
}
