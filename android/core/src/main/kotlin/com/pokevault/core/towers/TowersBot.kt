package com.pokevault.core.towers

import kotlin.random.Random

/** Rival de la app: prueba jugadas al azar y se queda con la que mejor pinta tiene. */
class TowersBot(private val tries: Int = 60, private val random: Random = Random.Default) {
    fun move(g: TowersGame): Move {
        val me = g.toMove
        return List(tries) { guess(g) }.filter { g.problem(it) == null }.maxByOrNull { score(g, it, me) } ?: simplest(g)
    }

    private fun guess(g: TowersGame): Move {
        val me = g.toMove
        val cards = (0 until TowersGame.TEAM).shuffled(random).toMutableList()
        val defend = MutableList(LANES) { Move.NONE }
        val attack = MutableList(LANES) { Move.NONE }
        val threatened = (0 until LANES).filter { g.incoming?.attack?.get(it) != Move.NONE && g.incoming != null && g.towers.getValue(me)[it] > 0 }
        threatened.shuffled(random).take(random.nextInt(threatened.size + 1)).forEach { defend[it] = cards.removeAt(0) }
        (0 until LANES).filter { g.towers.getValue(me.other)[it] > 0 }.shuffled(random).take(g.attacksAllowed).forEach { cards.removeFirstOrNull()?.let { c -> attack[it] = c } }
        val trick = if (random.nextInt(4) == 0) g.tricksLeft(me).randomOrNull(random) else null
        val lane = if (trick == Trick.REPAIR) random.nextInt(LANES) else attack.indices.filter { attack[it] != Move.NONE }.randomOrNull(random) ?: 0
        return Move(defend, attack, trick, lane, if (random.nextInt(3) == 0) Mood.entries.random(random) else null)
    }

    private fun simplest(g: TowersGame): Move {
        val lane = g.towers.getValue(g.toMove.other).indexOfFirst { it > 0 }
        return Move(attack = List(LANES) { if (it == lane) 0 else Move.NONE })
    }

    private fun score(g: TowersGame, m: Move, me: Side): Double {
        val after = g.play(m)
        if (after.winner != null) return if (after.winner == me) 1e6 else -1e6
        fun worth(s: Side) = after.towers.getValue(s).sortedDescending().take(TowersGame.TO_WIN).sumOf { it.toDouble() } + after.towers.getValue(s).sum() * .3
        val threat = m.attack.withIndex().filter { it.value != Move.NONE }.sumOf { (lane, i) ->
            val hit = after.power(g.team(me)[i], g.turn, m.trick == Trick.FURY && m.trickLane == lane)
            val left = after.towers.getValue(me.other)[lane]
            // El rival parará parte: un golpe que derriba vale más.
            minOf(hit, left) * .5 + if (hit >= left) 12.0 else 0.0
        }
        return worth(me) - worth(me.other) + threat - (if (m.trick != null) 6 else 0) + random.nextDouble() * 4
    }
}
