package com.pokevault.core.towers

import com.pokevault.core.duel.Clan

/*
 * "Guerra de Torres": juego por turnos para dos móviles que no tienen por qué estar encendidos a la vez.
 *
 * Cada jugador tiene tres torres y cinco cartas. En su turno ve qué cartas le atacan y a qué torre van,
 * y cada una de las suyas hace una sola cosa: defender o atacar. Gana quien derribe dos torres.
 *
 * La partida es la lista de turnos: los dos móviles la repiten entera y llegan al mismo resultado, así
 * que aquí no puede haber nada al azar.
 */

/** Una carta del equipo. Las grandes defienden mejor y las pequeñas atacan mejor: todas sirven. */
data class Troop(
    val name: String,
    /** PS impresos en la carta; 0 si no se conocen. */
    val hp: Int,
    val clan: Clan,
    val imageUrl: String? = null,
    /** Ayudante que completa el equipo cuando faltan cartas. */
    val recruit: Boolean = false,
) {
    private val printed = if (hp <= 0) 60 else hp.coerceIn(30, 340)
    val attack: Int = if (recruit) 24 else 34 - printed / 24
    val defense: Int = if (recruit) 18 else 14 + printed / 24
}

/** Comodines: cada uno vale una vez por partida, y como mucho uno por turno. */
enum class Trick(val icon: String, val label: String) {
    REPAIR("🔨", "Reparar"),
    FURY("⚡", "Furia"),
    MASK("🎭", "Disfraz"),
}

/** Saludo que acompaña al turno. Son fijos: entre los móviles nunca viaja texto escrito por el niño. */
enum class Mood(val icon: String) { HELLO("👋"), LAUGH("😂"), COOL("😎"), WOW("😱"), STRONG("💪"), HEART("❤️") }

enum class Side {
    /** Creó la partida. */
    HOST,
    /** Entró con el código. */
    GUEST;

    val other: Side get() = if (this == HOST) GUEST else HOST
}

/** Lo que hace un jugador en su turno. Las cartas son posiciones en su equipo; [NONE] es nadie. */
data class Move(
    /** Quién defiende cada una de mis torres. */
    val defend: List<Int> = List(LANES) { NONE },
    /** Quién ataca cada torre del rival. */
    val attack: List<Int> = List(LANES) { NONE },
    val trick: Trick? = null,
    /** Torre a la que se aplica el comodín: mía en Reparar, del rival en los otros dos. */
    val trickLane: Int = 0,
    val mood: Mood? = null,
) {
    companion object {
        const val NONE = -1
    }
}

/** Cómo acabó un ataque a una torre. */
data class Clash(
    val lane: Int,
    /** Posición en el equipo del que ataca y del que defiende (o [Move.NONE]). */
    val attacker: Int,
    val defender: Int,
    val damage: Int,
    /** Daño que vuelve a la torre del atacante cuando el clan del defensor gana. */
    val rebound: Int,
    val fury: Boolean,
    val masked: Boolean,
)

/** Una partida después de unos cuantos turnos. Es inmutable: [play] devuelve la siguiente. */
class TowersGame private constructor(
    val first: Side,
    val teams: Map<Side, List<Troop>>,
    val moves: List<Move>,
    /** Vida de las torres de cada uno. */
    val towers: Map<Side, List<Int>>,
    val used: Map<Side, Set<Trick>>,
    /** Los choques resueltos en el último turno: ataques del rival contra quien acaba de mover. */
    val lastClashes: List<Clash>,
    val winner: Side?,
) {
    val turn: Int get() = moves.size
    /** A quién le toca. */
    val toMove: Side get() = if (turn % 2 == 0) first else first.other
    val over: Boolean get() = winner != null
    /** Ataques que esperan respuesta: son los del último turno. */
    val incoming: Move? get() = moves.lastOrNull()?.takeIf { !over }

    fun team(s: Side): List<Troop> = teams[s].orEmpty()
    fun standing(s: Side): Int = towers.getValue(s).count { it > 0 }
    fun tricksLeft(s: Side): List<Trick> = Trick.entries.filter { it !in used.getValue(s) }

    /** La partida justo antes del último turno. */
    fun before(): TowersGame? {
        if (moves.isEmpty()) return null
        var g = start(first, team(first))
        moves.dropLast(1).forEachIndexed { i, m ->
            if (i == 1) g = g.withTeam(first.other, team(first.other))
            g = g.play(m)
        }
        return if (turn == 2) g.withTeam(first.other, team(first.other)) else g
    }

    /** Los golpes crecen con los turnos, para que ninguna partida se eternice. */
    fun bonus(turn: Int = this.turn): Int = (turn / 2) * GROWTH

    fun power(t: Troop, turn: Int, fury: Boolean): Int = (t.attack + bonus(turn)) * (if (fury) 3 else 2) / 2

    /** Ataques permitidos este turno: el primero es más corto, para compensar que se empieza antes. */
    val attacksAllowed: Int get() = if (turn == 0) FIRST_ATTACKS else LANES

    /** Por qué no vale la jugada, o null si vale. */
    fun problem(m: Move): Problem? {
        val me = toMove
        val busy = (m.defend + m.attack).filter { it != Move.NONE }
        return when {
            over -> Problem.OVER
            m.defend.size != LANES || m.attack.size != LANES || busy.any { it !in 0 until TEAM } -> Problem.BAD
            busy.size != busy.toSet().size -> Problem.REPEATED
            m.attack.count { it != Move.NONE } > attacksAllowed -> Problem.TOO_MANY
            m.attack.all { it == Move.NONE } -> Problem.NO_ATTACK
            m.defend.indices.any { m.defend[it] != Move.NONE && incoming?.attack?.get(it).let { a -> a == null || a == Move.NONE } } -> Problem.NOTHING_TO_DEFEND
            m.attack.indices.any { m.attack[it] != Move.NONE && towers.getValue(me.other)[it] <= 0 } -> Problem.TOWER_DOWN
            m.trick != null && !trickFits(m, me) -> Problem.BAD_TRICK
            else -> null
        }
    }

    private fun trickFits(m: Move, me: Side): Boolean = m.trick !in used.getValue(me) && m.trickLane in 0 until LANES && when (m.trick) {
        // Se repara después de los golpes: una torre que cae en este turno ya no se levanta.
        Trick.REPAIR -> towers.getValue(me)[m.trickLane] > 0
        else -> m.attack[m.trickLane] != Move.NONE
    }

    /** Añade el equipo del segundo jugador, que se conoce cuando entra. */
    fun withTeam(side: Side, team: List<Troop>): TowersGame {
        require(team.size == TEAM && side !in teams)
        return TowersGame(first, teams + (side to team), moves, towers, used, lastClashes, winner)
    }

    fun play(m: Move): TowersGame {
        problem(m)?.let { throw IllegalArgumentException(it.name) }
        val me = toMove
        val rival = me.other
        val mine = towers.getValue(me).toMutableList()
        val theirs = towers.getValue(rival).toMutableList()
        val clashes = incoming?.let { clashes(it, m) }.orEmpty()
        for (c in clashes) {
            mine[c.lane] = (mine[c.lane] - c.damage).coerceAtLeast(0)
            theirs[c.lane] = (theirs[c.lane] - c.rebound).coerceAtLeast(0)
        }
        if (m.trick == Trick.REPAIR && mine[m.trickLane] > 0) mine[m.trickLane] = (mine[m.trickLane] + REPAIR).coerceAtMost(TOWER)
        val left = mapOf(me to mine.toList(), rival to theirs.toList())
        fun down(s: Side) = left.getValue(s).count { it <= 0 }
        val winner = when {
            down(me) < TO_WIN && down(rival) < TO_WIN -> null
            down(me) < TO_WIN -> me
            // Si caen las dos a la vez, gana quien atacaba.
            else -> rival
        }
        return TowersGame(
            first, teams, moves + m, left,
            if (m.trick == null) used else used + (me to used.getValue(me) + m.trick), clashes, winner,
        )
    }

    /** Resultado de los ataques [a] del rival si quien mueve defiende con [m]. Sirve también para avisar antes de enviar. */
    fun clashes(a: Move, m: Move): List<Clash> {
        val attackers = team(toMove.other)
        val defenders = team(toMove)
        return (0 until LANES).filter { a.attack[it] != Move.NONE && towers.getValue(toMove)[it] > 0 }.map { lane ->
            val attacker = attackers[a.attack[lane]]
            val fury = a.trick == Trick.FURY && a.trickLane == lane
            val hit = power(attacker, turn - 1, fury)
            val defender = m.defend[lane].takeIf { it != Move.NONE }?.let { defenders[it] }
            val perfect = defender != null && defender.clan.beats(attacker.clan)
            val damage = when {
                defender == null -> hit
                perfect -> 0
                attacker.clan.beats(defender.clan) -> hit - defender.defense / 2
                else -> hit - defender.defense
            }.coerceAtLeast(0)
            Clash(lane, a.attack[lane], m.defend[lane], damage, if (perfect) REBOUND else 0, fury, a.trick == Trick.MASK && a.trickLane == lane)
        }
    }

    enum class Problem { OVER, BAD, REPEATED, TOO_MANY, NO_ATTACK, NOTHING_TO_DEFEND, TOWER_DOWN, BAD_TRICK }

    companion object {
        const val TEAM = 5
        const val TOWER = 60
        const val TO_WIN = 2
        const val REPAIR = 25
        const val REBOUND = 10
        const val GROWTH = 3
        const val FIRST_ATTACKS = 2

        fun start(first: Side, team: List<Troop>): TowersGame {
            require(team.size == TEAM)
            return TowersGame(
                first, mapOf(first to team), emptyList(), Side.entries.associateWith { List(LANES) { TOWER } },
                Side.entries.associateWith { emptySet() }, emptyList(), null,
            )
        }

        /** Completa el equipo con ayudantes, para que se pueda jugar aunque se tengan pocas cartas. */
        fun fill(cards: List<Troop>): List<Troop> {
            val clans = listOf(Clan.SOL, Clan.BOSQUE, Clan.MAR)
            return cards.take(TEAM) + List((TEAM - cards.size).coerceAtLeast(0)) { Troop("Ayudante ${it + 1}", 0, clans[it % 3], recruit = true) }
        }
    }
}

const val LANES = 3
