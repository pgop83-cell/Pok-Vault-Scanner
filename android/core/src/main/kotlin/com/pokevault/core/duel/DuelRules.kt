package com.pokevault.core.duel

/**
 * Reglas de "Choque de Baúles", el juego de combate propio de la app.
 *
 * Los dos niños eligen su jugada a la vez y en secreto. No hay azar: con los mismos equipos y las
 * mismas jugadas el resultado es siempre idéntico, así que cada móvil calcula el combate por su
 * cuenta y por la red solo viajan los equipos y las jugadas.
 */
enum class Clan(val icon: String, val label: String) {
    SOL("☀️", "Sol"),
    BOSQUE("🌿", "Bosque"),
    MAR("🌊", "Mar"),
    NEUTRO("⚪", "Neutro");

    /** Sol gana a Bosque, Bosque gana a Mar y Mar gana a Sol. */
    fun beats(other: Clan): Boolean = when (this) {
        SOL -> other == BOSQUE
        BOSQUE -> other == MAR
        MAR -> other == SOL
        NEUTRO -> false
    }

    companion object {
        /** Clan según el primer tipo de la carta, en español o en inglés. */
        fun of(types: String): Clan = when (types.split(",").first().trim().lowercase()) {
            "fire", "fuego", "fighting", "lucha", "dragon", "dragón" -> SOL
            "grass", "planta", "lightning", "rayo", "eléctrico", "psychic", "psíquico", "fairy", "hada" -> BOSQUE
            "water", "agua", "metal", "metálico", "acero", "darkness", "oscuro", "oscura" -> MAR
            else -> NEUTRO
        }
    }
}

/** Una carta preparada para combatir. */
data class Fighter(
    val name: String,
    /** PS impresos en la carta; 0 si no se conocen. */
    val hp: Int,
    val clan: Clan,
    val imageUrl: String? = null,
) {
    private val printed = if (hp <= 0) DEFAULT_HP else hp.coerceIn(30, 340)

    /** Las cartas grandes aguantan más, pero las pequeñas pegan más fuerte: todas sirven. */
    val maxLife: Int = 60 + printed / 2
    val strength: Int = 40 - maxLife / 8

    private companion object {
        const val DEFAULT_HP = 60
    }
}

sealed interface Move {
    /** Gana a Truco. */
    data object Hit : Move
    /** Gana a Golpe. */
    data object Guard : Move
    /** Gana a Escudo. */
    data object Trick : Move
    /** Cuesta [DuelState.SUPER_COST] estrellas. Solo la frena el Escudo. */
    data object Super : Move
    /** Saca otra carta del equipo. */
    data class Swap(val index: Int) : Move
}

data class Side(
    val team: List<Fighter>,
    val life: List<Int> = team.map { it.maxLife },
    val active: Int = 0,
    val stars: Int = 0,
) {
    val fighter: Fighter get() = team[active]
    val activeLife: Int get() = life[active]
    val defeated: Boolean get() = life.all { it <= 0 }
    val totalLife: Int get() = life.sum()

    fun canPlay(move: Move): Boolean = when (move) {
        Move.Hit, Move.Guard, Move.Trick -> true
        Move.Super -> stars >= DuelState.SUPER_COST
        is Move.Swap -> move.index in team.indices && move.index != active && life[move.index] > 0
    }
}

enum class Outcome { ONGOING, WIN, LOSE, DRAW }

/** Lo que pasó en una ronda, visto desde "mi" lado. */
data class Round(
    val number: Int,
    val mine: Move,
    val theirs: Move,
    val damageToMe: Int,
    val damageToThem: Int,
    val myFighter: Fighter,
    val theirFighter: Fighter,
    val myKnockout: Boolean,
    val theirKnockout: Boolean,
)

/** Estado del combate visto desde uno de los dos móviles. */
data class DuelState(val me: Side, val them: Side, val round: Int = 1, val last: Round? = null) {

    val outcome: Outcome
        get() = when {
            me.defeated && them.defeated -> Outcome.DRAW
            me.defeated -> Outcome.LOSE
            them.defeated -> Outcome.WIN
            round <= MAX_ROUNDS -> Outcome.ONGOING
            me.totalLife > them.totalLife -> Outcome.WIN
            me.totalLife < them.totalLife -> Outcome.LOSE
            else -> Outcome.DRAW
        }

    fun play(mine: Move, theirs: Move): DuelState {
        require(outcome == Outcome.ONGOING) { "El combate ya ha terminado" }
        require(me.canPlay(mine)) { "Jugada no válida: $mine" }
        require(them.canPlay(theirs)) { "Jugada no válida del rival: $theirs" }

        // Los cambios ocurren antes que los ataques: el golpe lo recibe la carta que entra.
        val a = if (mine is Move.Swap) me.copy(active = mine.index) else me
        val b = if (theirs is Move.Swap) them.copy(active = theirs.index) else them
        val toThem = damage(a, mine, b, theirs)
        val toMe = damage(b, theirs, a, mine)
        val nextMe = settle(a, mine, theirs, toMe)
        val nextThem = settle(b, theirs, mine, toThem)
        return DuelState(
            me = nextMe,
            them = nextThem,
            round = round + 1,
            last = Round(
                number = round, mine = mine, theirs = theirs, damageToMe = toMe, damageToThem = toThem,
                myFighter = a.fighter, theirFighter = b.fighter,
                myKnockout = a.activeLife - toMe <= 0, theirKnockout = b.activeLife - toThem <= 0,
            ),
        )
    }

    companion object {
        const val TEAM_SIZE = 3
        const val SUPER_COST = 2
        const val MAX_STARS = 3
        const val MAX_ROUNDS = 40

        /** Los dos equipos juegan con el mismo número de cartas: el del equipo más corto. */
        fun start(mine: List<Fighter>, theirs: List<Fighter>): DuelState {
            val n = minOf(mine.size, theirs.size, TEAM_SIZE)
            require(n > 0) { "Hace falta al menos una carta por equipo" }
            return DuelState(Side(mine.take(n)), Side(theirs.take(n)))
        }

        private fun wins(a: Move, b: Move): Boolean =
            (a == Move.Hit && b == Move.Trick) ||
                (a == Move.Guard && b == Move.Hit) ||
                (a == Move.Trick && b == Move.Guard)

        private fun damage(from: Side, move: Move, to: Side, reply: Move): Int {
            if (move is Move.Swap) return 0
            val full = from.fighter.strength.let { if (from.fighter.clan.beats(to.fighter.clan)) it * 3 / 2 else it }
            return when {
                move == Move.Super -> if (reply == Move.Guard) full / 2 else full * 2
                reply == Move.Super -> 0
                reply is Move.Swap -> if (move == Move.Guard) 0 else full / 2
                wins(move, reply) -> full
                // Empate de ataques: los dos se rozan. Dos escudos no se hacen nada.
                move == reply && move != Move.Guard -> full / 2
                else -> 0
            }
        }

        private fun settle(side: Side, move: Move, reply: Move, damage: Int): Side {
            val life = side.life.toMutableList()
            life[side.active] = (life[side.active] - damage).coerceAtLeast(0)
            val spent = if (move == Move.Super) SUPER_COST else 0
            val earned = if (wins(move, reply)) 1 else 0
            val active = if (life[side.active] > 0) side.active else life.indexOfFirst { it > 0 }.takeIf { it >= 0 } ?: side.active
            return side.copy(life = life, active = active, stars = (side.stars - spent + earned).coerceIn(0, MAX_STARS))
        }
    }
}
