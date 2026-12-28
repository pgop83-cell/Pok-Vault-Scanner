package com.pokevault.core.towers

import com.pokevault.core.duel.MqttConnection
import com.pokevault.core.duel.Relay
import com.pokevault.core.duel.RoomCode
import com.pokevault.core.duel.RoomKeys
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * El buzón de una partida. Cada jugador tiene su hueco en los servidores públicos de [Relay], donde deja
 * la partida cifrada (un mensaje «retenido» de MQTT) hasta que el otro móvil se conecte.
 *
 * Esos servidores son gratuitos y no prometen guardar nada para siempre. Por eso se usan los dos a la vez
 * y cada [sync] vuelve a dejar lo que falte.
 */
class TowersMail(code: String, private val me: Side, private val brokers: List<Relay.Broker> = Relay.PUBLIC) {
    private val keys = RoomKeys(code, "torres")
    private val mine = keys.topic(toHost = me == Side.GUEST)
    private val theirs = keys.topic(toHost = me == Side.HOST)

    data class Report(
        /** Servidores que han contestado. 0 es que no hay internet. */
        val reached: Int,
        /** Servidores en los que se ha comprobado que está mi última jugada. */
        val stored: Int,
        /** Lo que ha dejado el rival, quizá distinto en cada servidor. */
        val rival: List<Letter>,
        /** El rival ha borrado la partida. */
        val rivalLeft: Boolean,
    )

    /** Recoge lo del rival y deja lo mío donde falte. Bloquea unos segundos. */
    fun sync(letter: Letter?): Report = exchange(letter?.encode())

    /** Avisa al rival de que esta partida se ha borrado. */
    fun leave(): Boolean = exchange(LEFT).stored > 0

    private class Answer(val stored: Boolean, val rival: String?)

    private fun exchange(text: String?): Report {
        val pool = Executors.newFixedThreadPool(brokers.size)
        val answers = try {
            pool.invokeAll(brokers.map { b -> Callable { runCatching { visit(b, text) }.getOrNull() } }).mapNotNull { it.get() }
        } finally {
            pool.shutdown()
        }
        return Report(
            answers.size, answers.count { it.stored },
            answers.mapNotNull { it.rival?.let(Letter::decode) }.distinctBy { it.encode() },
            answers.any { it.rival == LEFT },
        )
    }

    private fun visit(broker: Relay.Broker, text: String?): Answer {
        val mqtt = MqttConnection(broker)
        try {
            val there = mqtt.stored(listOf(mine, theirs))
            val rival = there[theirs]?.let { read(it, theirs) }
            if (text == null) return Answer(false, rival)
            var ok = there[mine]?.let { read(it, mine) } == text
            if (!ok) {
                mqtt.store(mine, keys.seal(text.toByteArray(), mine))
                // El servidor puede decir que sí y no guardarlo: se vuelve a leer.
                ok = mqtt.stored(listOf(mine))[mine]?.let { read(it, mine) } == text
            }
            return Answer(ok, rival)
        } finally {
            mqtt.close()
        }
    }

    private fun read(sealed: ByteArray, topic: String): String? = keys.open(sealed, topic)?.toString(Charsets.UTF_8)

    companion object {
        private const val LEFT = "FUERA"

        fun newCode(): String = RoomCode.newOnline(0)

        /** true si el código puede ser de una partida de torres (los de «Misma wifi» no lo son). */
        fun validCode(code: String): Boolean = RoomCode.decode(code) is RoomCode.Target.Online
    }
}
