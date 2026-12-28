package com.pokevault.core.towers

import com.pokevault.core.duel.Clan
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * La partida entera escrita en unas líneas, que es lo que un móvil deja guardado para el otro.
 *
 * Al llevar siempre todos los turnos da igual cuántas veces llegue, y si un servidor la pierde basta
 * con que quien la escribió la vuelva a dejar.
 */
data class Letter(
    /** 1 para la primera partida, 2 para la revancha... Empieza cada vez uno. */
    val round: Int,
    val game: TowersGame,
) {
    fun encode(): String = buildString {
        append("TORRES\t$VERSION\t$round")
        for (s in Side.entries) append('\n').append(game.teams[s]?.joinToString("\t", transform = ::troop) ?: "-")
        for (m in game.moves) append('\n').append(move(m))
    }

    /** Cómo encaja lo que ha dejado el rival con lo que tiene este móvil. */
    fun accept(theirs: Letter, me: Side): Boolean = when {
        // Un turno más de la misma partida, y era suyo.
        theirs.round == round -> game.toMove != me && !game.over && theirs.game.turn == game.turn + 1 &&
            theirs.game.moves.dropLast(1) == game.moves && theirs.game.team(me) == game.team(me) &&
            game.teams.all { (s, t) -> theirs.game.team(s) == t }
        // La revancha, si le tocaba empezar a él.
        theirs.round == round + 1 -> game.over && starter(theirs.round) != me && theirs.game.turn == 1
        else -> false
    }

    companion object {
        private const val VERSION = 1
        private const val MAX = 12_000
        private const val MAX_ROUND = 9_999
        private val imageHosts = listOf("https://assets.tcgdex.net/", "https://images.pokemontcg.io/")

        fun starter(round: Int): Side = if (round % 2 == 1) Side.HOST else Side.GUEST

        /** null si no se entiende o si alguna jugada no vale: lo que llega de fuera nunca se da por bueno sin mirar. */
        fun decode(text: String): Letter? = runCatching {
            if (text.length > MAX) return null
            val lines = text.split("\n")
            val head = lines[0].split("\t")
            if (head.size != 3 || head[0] != "TORRES" || head[1].toInt() != VERSION) return null
            val round = head[2].toInt().takeIf { it in 1..MAX_ROUND } ?: return null
            val first = starter(round)
            val teams = Side.entries.associateWith { team(lines[1 + it.ordinal]) }
            var game = TowersGame.start(first, teams[first] ?: return null)
            for (line in lines.drop(3)) {
                if (game.turn == 1) game = game.withTeam(first.other, teams[first.other] ?: return null)
                val m = move(line) ?: return null
                if (game.problem(m) != null) return null
                game = game.play(m)
            }
            // El segundo equipo solo aparece cuando ya ha jugado.
            if (game.turn < 2 && teams[first.other] != null) return null
            Letter(round, game)
        }.getOrNull()

        private fun move(m: Move) = (m.defend + m.attack + listOf(m.trick?.name ?: "-", m.trickLane, m.mood?.name ?: "-")).joinToString("\t")

        private fun move(line: String): Move? {
            val f = line.split("\t")
            if (f.size != 2 * LANES + 3) return null
            val n = f.take(2 * LANES).map { it.toInt() }
            return Move(
                n.take(LANES), n.drop(LANES),
                if (f[6] == "-") null else Trick.entries.firstOrNull { it.name == f[6] } ?: return null,
                f[7].toInt().takeIf { it in 0 until LANES } ?: return null,
                Mood.entries.firstOrNull { it.name == f[8] },
            )
        }

        private fun troop(t: Troop) = listOf(enc(t.name), t.hp, t.clan.name, enc(t.imageUrl.orEmpty()), if (t.recruit) 1 else 0).joinToString("|")

        private fun team(line: String): List<Troop>? {
            if (line == "-") return null
            val list = line.split("\t").map { s ->
                val p = s.split("|")
                require(p.size == 5)
                Troop(
                    name = dec(p[0]).take(80).also { require(it.isNotBlank()) },
                    hp = p[1].toInt().also { require(it in 0..999) },
                    clan = Clan.entries.first { it.name == p[2] },
                    imageUrl = dec(p[3]).takeIf { url -> imageHosts.any(url::startsWith) },
                    recruit = p[4] == "1",
                )
            }
            require(list.size == TowersGame.TEAM)
            return list
        }

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        private fun dec(s: String) = URLDecoder.decode(s, "UTF-8")
    }
}
