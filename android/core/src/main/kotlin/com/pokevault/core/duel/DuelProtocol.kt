package com.pokevault.core.duel

import java.net.URLDecoder
import java.net.URLEncoder

/** Mensajes entre los dos móviles: una línea de texto por mensaje, con campos separados por tabuladores. */
internal sealed interface Message {
    data class Hello(val version: Int, val room: Int, val team: List<Fighter>) : Message
    data class Welcome(val team: List<Fighter>) : Message
    data class Refused(val reason: String) : Message
    data class Play(val round: Int, val move: Move) : Message
    data object Rematch : Message
    data object Ping : Message
    data object Bye : Message
}

internal object DuelProtocol {
    const val VERSION = 1
    const val MAX_LINE = 8192
    const val WRONG_ROOM = "room"
    const val WRONG_VERSION = "version"

    private val imageHosts = listOf("https://assets.tcgdex.net/", "https://images.pokemontcg.io/")

    fun encode(m: Message): String = when (m) {
        is Message.Hello -> (listOf("HELLO", "${m.version}", "${m.room}") + m.team.map(::fighter)).joinToString("\t")
        is Message.Welcome -> (listOf("WELCOME") + m.team.map(::fighter)).joinToString("\t")
        is Message.Refused -> "REFUSED\t${m.reason}"
        is Message.Play -> "PLAY\t${m.round}\t${move(m.move)}"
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
            "PLAY" -> Message.Play(f.getOrNull(1)?.toIntOrNull() ?: return null, parseMove(f.getOrNull(2)) ?: return null)
            "REMATCH" -> Message.Rematch
            "PING" -> Message.Ping
            "BYE" -> Message.Bye
            else -> null
        }
    }

    private fun move(m: Move): String = when (m) {
        Move.Hit -> "H"
        Move.Guard -> "G"
        Move.Trick -> "T"
        Move.Super -> "S"
        is Move.Swap -> "C${m.index}"
    }

    private fun parseMove(s: String?): Move? = when {
        s == "H" -> Move.Hit
        s == "G" -> Move.Guard
        s == "T" -> Move.Trick
        s == "S" -> Move.Super
        s != null && s.startsWith("C") -> s.drop(1).toIntOrNull()?.let { Move.Swap(it) }
        else -> null
    }

    private fun fighter(f: Fighter): String =
        listOf(enc(f.name), "${f.hp}", f.clan.name, enc(f.imageUrl ?: "")).joinToString("|")

    private fun team(fields: List<String>): List<Fighter>? {
        if (fields.size !in 1..DuelState.TEAM_SIZE) return null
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
