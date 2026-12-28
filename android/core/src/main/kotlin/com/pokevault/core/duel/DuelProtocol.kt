package com.pokevault.core.duel

import java.net.URLDecoder
import java.net.URLEncoder

/** Mensajes entre los dos móviles: una línea de texto por mensaje, con campos separados por tabuladores. */
sealed interface Message {
    data class Hello(val version: Int, val room: Int, val team: List<Fighter>) : Message
    data class Welcome(val team: List<Fighter>) : Message
    data class Refused(val reason: String) : Message
    /** [game] distingue la partida de la revancha: lo que llegue tarde de la anterior se ignora. */
    data class Launch(val game: Int, val shot: Shot) : Message
    data class Life(val game: Int, val life: List<Int>) : Message
    /** Vida con la que acaba, en milésimas. */
    data class Final(val game: Int, val lifeLeft: Int) : Message
    data object Rematch : Message
    data object Ping : Message
    data object Bye : Message
}

internal object DuelProtocol {
    const val VERSION = 2
    const val MAX_LINE = 8192
    const val WRONG_ROOM = "room"
    const val WRONG_VERSION = "version"

    private val imageHosts = listOf("https://assets.tcgdex.net/", "https://images.pokemontcg.io/")

    fun encode(m: Message): String = when (m) {
        is Message.Hello -> (listOf("HELLO", "${m.version}", "${m.room}") + m.team.map(::fighter)).joinToString("\t")
        is Message.Welcome -> (listOf("WELCOME") + m.team.map(::fighter)).joinToString("\t")
        is Message.Refused -> "REFUSED\t${m.reason}"
        is Message.Launch -> with(m.shot) {
            listOf("LAUNCH", m.game, clan.name, power, thousandths(fromX), thousandths(toX), bounces, toughness).joinToString("\t")
        }
        is Message.Life -> (listOf("LIFE", m.game) + m.life).joinToString("\t")
        is Message.Final -> "FINAL\t${m.game}\t${m.lifeLeft}"
        Message.Rematch -> "REMATCH"
        Message.Ping -> "PING"
        Message.Bye -> "BYE"
    }

    /** null si la línea no se entiende. Lo que llega del otro móvil nunca se da por bueno sin mirar. */
    fun decode(line: String): Message? {
        val f = line.split("\t")
        return when (f[0]) {
            "HELLO" -> {
                val version = f.getOrNull(1)?.toIntOrNull() ?: return null
                val room = f.getOrNull(2)?.toIntOrNull() ?: return null
                // Una versión futura puede escribir el equipo de otra forma: basta con saber cuál es.
                if (version != VERSION) Message.Hello(version, room, emptyList())
                else Message.Hello(version, room, team(f.drop(3)) ?: return null)
            }
            "WELCOME" -> Message.Welcome(team(f.drop(1)) ?: return null)
            "REFUSED" -> Message.Refused(f.getOrElse(1) { "" })
            "LAUNCH" -> {
                val clan = Clan.entries.firstOrNull { it.name == f.getOrNull(2) } ?: return null
                val n = (f.take(2) + f.drop(3)).drop(1).map { it.toIntOrNull() ?: return null }
                if (n.size != 6 || n[1] !in 1..ArenaField.SUPER_POWER || n[2] !in 0..1000 || n[3] !in 0..1000 ||
                    n[4] !in 0..ArenaField.MAX_BOUNCES || n[5] !in 1..2) return null
                Message.Launch(n[0], Shot(clan, n[1], n[2] / 1000f, n[3] / 1000f, n[4], n[5]))
            }
            "LIFE" -> {
                val n = f.drop(1).map { it.toIntOrNull() ?: return null }
                if (n.size !in 2..ArenaGame.TEAM_SIZE + 1) return null
                Message.Life(n[0], n.drop(1))
            }
            "FINAL" -> Message.Final(f.getOrNull(1)?.toIntOrNull() ?: return null, f.getOrNull(2)?.toIntOrNull()?.takeIf { it in 0..1000 } ?: return null)
            "REMATCH" -> Message.Rematch
            "PING" -> Message.Ping
            "BYE" -> Message.Bye
            else -> null
        }
    }

    private fun thousandths(v: Float) = (v * 1000).toInt().coerceIn(0, 1000)

    private fun fighter(f: Fighter): String =
        listOf(enc(f.name), "${f.hp}", f.clan.name, enc(f.imageUrl ?: "")).joinToString("|")

    private fun team(fields: List<String>): List<Fighter>? {
        if (fields.size !in 1..ArenaGame.TEAM_SIZE) return null
        return fields.map { parseFighter(it) ?: return null }
    }

    private fun parseFighter(s: String): Fighter? {
        val p = s.split("|")
        if (p.size != 4) return null
        return Fighter(
            name = dec(p[0])?.take(80)?.takeIf { it.isNotBlank() } ?: return null,
            hp = p[1].toIntOrNull()?.takeIf { it in 0..999 } ?: return null,
            clan = Clan.entries.firstOrNull { it.name == p[2] } ?: return null,
            imageUrl = dec(p[3])?.takeIf { url -> imageHosts.any { url.startsWith(it) } },
        )
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun dec(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrNull()
}
