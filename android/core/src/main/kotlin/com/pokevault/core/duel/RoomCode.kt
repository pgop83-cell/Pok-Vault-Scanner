package com.pokevault.core.duel

import java.security.SecureRandom

/**
 * Código de sala de 6 caracteres. Hay dos clases, y el que entra solo tiene que escribirlo:
 * - Wifi: lleva dentro la dirección del móvil en la red de casa y un número de sala, así el otro
 *   móvil se conecta directamente.
 * - Internet: un número al azar que solo conocen los dos móviles (ver [Relay]).
 */
object RoomCode {
    /** Sin 0, O, 1 ni I, para que no se confundan al copiarlo. */
    private const val ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
    const val LENGTH = 6
    const val ROOMS = 32

    private const val SIZE_10 = 1L shl 24
    private const val SIZE_172 = 1L shl 20
    private const val SIZE_192 = 1L shl 16

    /** Los códigos por encima de este valor son de internet. */
    private const val ONLINE_START = (SIZE_192 + SIZE_172 + SIZE_10) * ROOMS
    private const val BROKER_SLOTS = 4
    private const val ONLINE_ROOMS = ((1L shl 30) - ONLINE_START) / BROKER_SLOTS

    sealed interface Target {
        data class Lan(val ip: String, val room: Int) : Target
        /** [broker] es la posición en la lista de servidores de [Relay]. */
        data class Online(val broker: Int, val code: String) : Target
    }

    fun newOnline(broker: Int): String {
        require(broker in 0 until BROKER_SLOTS)
        val n = (SecureRandom().nextDouble() * ONLINE_ROOMS).toLong()
        return write(ONLINE_START + n * BROKER_SLOTS + broker)
    }

    /** null si la dirección no es de una red privada (10.x, 172.16-31.x o 192.168.x). */
    fun encode(ip: String, room: Int): String? {
        require(room in 0 until ROOMS)
        val p = ip.split(".").map { it.toIntOrNull()?.takeIf { n -> n in 0..255 } ?: return null }
        if (p.size != 4) return null
        val tail = p[2] * 256L + p[3]
        val index = when {
            p[0] == 192 && p[1] == 168 -> tail
            p[0] == 172 && p[1] in 16..31 -> SIZE_192 + (p[1] - 16) * 65536L + tail
            p[0] == 10 -> SIZE_192 + SIZE_172 + p[1] * 65536L + tail
            else -> return null
        }
        return write(index * ROOMS + room)
    }

    private fun write(value: Long): String {
        var v = value
        val out = CharArray(LENGTH)
        for (i in LENGTH - 1 downTo 0) {
            out[i] = ALPHABET[(v % 32).toInt()]
            v /= 32
        }
        return String(out)
    }

    /** Deja solo los caracteres válidos, en mayúsculas. */
    fun clean(text: String): String = text.uppercase().filter { it in ALPHABET }.take(LENGTH)

    fun decode(code: String): Target? {
        val c = clean(code)
        if (c.length != LENGTH) return null
        val v = c.fold(0L) { acc, ch -> acc * 32 + ALPHABET.indexOf(ch) }
        if (v >= ONLINE_START) return Target.Online(((v - ONLINE_START) % BROKER_SLOTS).toInt(), c)
        val room = (v % ROOMS).toInt()
        var i = v / ROOMS
        val ip = when {
            i < SIZE_192 -> "192.168.${i / 256}.${i % 256}"
            i < SIZE_192 + SIZE_172 -> {
                i -= SIZE_192
                "172.${16 + i / 65536}.${i / 256 % 256}.${i % 256}"
            }
            else -> {
                i -= SIZE_192 + SIZE_172
                "10.${i / 65536}.${i / 256 % 256}.${i % 256}"
            }
        }
        return Target.Lan(ip, room)
    }
}
