package com.pokevault.core.duel

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Combates por internet, para cuando los móviles están en casas distintas.
 *
 * Los dos se conectan a un servidor MQTT público y gratuito, sin cuenta, que solo pasa mensajes de
 * uno a otro. Como cualquiera puede escuchar en esos servidores, todo va cifrado con una clave que
 * sale del código de la sala. Aun así solo viajan nombres de cartas y jugadas, nada del niño.
 */
object Relay {
    data class Broker(val host: String, val port: Int, val tls: Boolean = true)

    /** El orden forma parte del código de sala: añadir al final, nunca reordenar (máximo 4). */
    val PUBLIC = listOf(
        Broker("test.mosquitto.org", 8886),
        Broker("broker.hivemq.com", 8883),
    )

    /** Crea una sala en el primer servidor que responda. Bloquea. */
    fun host(brokers: List<Broker> = PUBLIC): OnlineHost {
        for ((i, broker) in brokers.withIndex()) {
            val code = RoomCode.newOnline(i)
            val wire = try {
                RelayWire(broker, RoomKeys(code), isHost = true)
            } catch (_: IOException) {
                continue
            }
            return OnlineHost(code, broker, wire)
        }
        throw DuelException(DuelError.NO_INTERNET)
    }

    /** Entra en una sala de internet. Bloquea hasta conectar o lanza [DuelException]. */
    fun join(code: String, team: List<Fighter>, brokers: List<Broker> = PUBLIC): DuelMatch {
        val target = RoomCode.decode(code) as? RoomCode.Target.Online ?: throw DuelException(DuelError.WRONG_ROOM)
        val broker = brokers.getOrNull(target.broker) ?: throw DuelException(DuelError.WRONG_VERSION)
        val wire = try {
            RelayWire(broker, RoomKeys(target.code), isHost = false)
        } catch (_: IOException) {
            throw DuelException(DuelError.NO_INTERNET)
        }
        return DuelMatch.enter(wire, 0, team)
    }
}

class OnlineHost internal constructor(
    val code: String,
    private val broker: Relay.Broker,
    private var wire: RelayWire,
) : DuelHost {
    private var closed = false

    override fun accept(team: List<Fighter>): DuelMatch {
        while (true) {
            try {
                val hello = wire.waitForGuest()
                if (hello.version == DuelProtocol.VERSION) {
                    wire.write(Message.Welcome(team))
                    return DuelMatch(wire, team, hello.team)
                }
                wire.write(Message.Refused(DuelProtocol.WRONG_VERSION))
            } catch (e: IOException) {
                reconnect()
            }
        }
    }

    /** La espera puede ser larga: si se corta la conexión, se vuelve a la misma sala. */
    private fun reconnect() {
        wire.close()
        repeat(5) { attempt ->
            synchronized(this) { if (closed) throw IOException("Sala cerrada") }
            try {
                val fresh = RelayWire(broker, RoomKeys(code), isHost = true)
                synchronized(this) {
                    wire = fresh
                    if (closed) fresh.close()
                }
                return
            } catch (_: IOException) {
                Thread.sleep(1000L * (attempt + 1))
            }
        }
        throw DuelException(DuelError.NO_INTERNET)
    }

    @Synchronized
    override fun close() {
        closed = true
        wire.close()
    }
}

/** Clave de cifrado y nombre del canal, los dos sacados del código de la sala. */
internal class RoomKeys(code: String, game: String = "choque") {
    private val key: SecretKeySpec
    private val channel: String
    private val random = SecureRandom()

    init {
        // SHA-1 aquí es solo la base de PBKDF2; la variante con SHA-256 no existe en Android 7.
        val spec = PBEKeySpec(RoomCode.clean(code).toCharArray(), "PokeVault $game v1".toByteArray(), 60_000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
        key = SecretKeySpec(bytes, 0, 16, "AES")
        channel = "pokevault/$game/" + bytes.drop(16).joinToString("") { "%02x".format(it) }
    }

    fun topic(toHost: Boolean) = "$channel/${if (toHost) "a" else "b"}"

    fun seal(plain: ByteArray, topic: String): ByteArray {
        val nonce = ByteArray(NONCE).also(random::nextBytes)
        return nonce + cipher(Cipher.ENCRYPT_MODE, nonce, topic).doFinal(plain)
    }

    /** null si no lo cifró alguien con el código de la sala. */
    fun open(sealed: ByteArray, topic: String): ByteArray? = try {
        if (sealed.size <= NONCE) null
        else cipher(Cipher.DECRYPT_MODE, sealed.copyOf(NONCE), topic).doFinal(sealed, NONCE, sealed.size - NONCE)
    } catch (_: GeneralSecurityException) {
        null
    }

    private fun cipher(mode: Int, nonce: ByteArray, topic: String) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, key, GCMParameterSpec(128, nonce))
        updateAAD(topic.toByteArray())
    }

    private companion object {
        const val NONCE = 12
    }
}

/**
 * Conexión con el rival a través del servidor. Cada mensaje lleva el número de la partida (para
 * ignorar a un tercero) y un contador (para notar si se pierde o se repite alguno).
 */
internal class RelayWire(broker: Relay.Broker, private val keys: RoomKeys, private val isHost: Boolean) : Wire {
    private val mqtt = MqttConnection(broker)
    private val inbox = keys.topic(toHost = isHost)
    private val outbox = keys.topic(toHost = !isHost)
    private var session: Long? = if (isHost) null else SecureRandom().nextLong()
    private var sent = 0
    private var received = 0

    override val pingMs = 10_000L
    override var silenceMs = 0

    init {
        try {
            mqtt.subscribe(inbox)
        } catch (e: IOException) {
            mqtt.close()
            throw e
        }
    }

    /** Espera sin límite a que alguien entre, comprobando de vez en cuando que el servidor sigue ahí. */
    fun waitForGuest(): Message.Hello {
        session = null
        sent = 0
        received = 0
        val beat = Thread({
            try {
                while (true) {
                    Thread.sleep(BEAT_MS)
                    mqtt.ping()
                }
            } catch (_: InterruptedException) {
            } catch (_: IOException) {
            }
        }, "duelo-espera").apply { isDaemon = true; start() }
        try {
            while (true) {
                val payload = mqtt.receive((BEAT_MS * 5 / 2).toInt()) ?: continue
                val plain = keys.open(payload, inbox) ?: continue
                val (who, count, text) = unpack(plain) ?: continue
                val hello = DuelProtocol.decode(text) as? Message.Hello ?: continue
                if (count != 1) continue
                session = who
                received = 1
                return hello
            }
        } finally {
            beat.interrupt()
        }
    }

    override fun read(): Message? {
        val end = System.nanoTime() + silenceMs * 1_000_000L
        while (true) {
            val left = (end - System.nanoTime()) / 1_000_000L
            if (left <= 0) throw SocketTimeoutException("El rival no responde")
            val plain = mqtt.receive(left.toInt().coerceAtLeast(1))?.let { keys.open(it, inbox) } ?: continue
            val (who, count, text) = unpack(plain) ?: continue
            if (who != session || count <= received) continue
            if (count != received + 1) throw IOException("Se ha perdido un mensaje")
            received = count
            return DuelProtocol.decode(text)
        }
    }

    @Synchronized
    override fun write(m: Message) {
        val who = session ?: throw IOException("Sin rival")
        val text = DuelProtocol.encode(m).toByteArray(Charsets.US_ASCII)
        val plain = ByteBuffer.allocate(HEADER + text.size).putLong(who).putInt(++sent).put(text).array()
        mqtt.publish(outbox, keys.seal(plain, outbox))
    }

    override fun close() = mqtt.close()

    private fun unpack(plain: ByteArray): Triple<Long, Int, String>? {
        if (plain.size < HEADER) return null
        val b = ByteBuffer.wrap(plain)
        return Triple(b.getLong(), b.getInt(), String(plain, HEADER, plain.size - HEADER, Charsets.US_ASCII))
    }

    private companion object {
        const val HEADER = 12
        const val BEAT_MS = 20_000L
    }
}

/** Lo mínimo de MQTT 3.1.1 que hace falta: conectar, suscribirse a un canal y publicar. */
internal class MqttConnection(broker: Relay.Broker) {
    private val socket: Socket
    private val input: DataInputStream
    private val output: OutputStream
    private var packetId = 1

    init {
        val plain = Socket()
        try {
            plain.connect(InetSocketAddress(broker.host, broker.port), CONNECT_MS)
            plain.soTimeout = CONNECT_MS
            socket = if (broker.tls) secure(plain, broker) else plain
            socket.tcpNoDelay = true
            input = DataInputStream(socket.getInputStream().buffered())
            output = socket.getOutputStream()
            val client = "pv" + ByteArray(8).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
            send(0x10, text("MQTT") + byteArrayOf(4, CLEAN_SESSION, 0, KEEP_ALIVE_S) + text(client))
            val (type, body) = packet()
            if (type != 0x20 || body.size != 2 || body[1].toInt() != 0) throw IOException("El servidor no nos deja entrar")
        } catch (e: IOException) {
            runCatching { plain.close() }
            throw e
        } catch (e: RuntimeException) { // p. ej. dirección sin resolver
            runCatching { plain.close() }
            throw IOException(e)
        }
    }

    private fun secure(plain: Socket, broker: Relay.Broker): Socket {
        val ssl = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(plain, broker.host, broker.port, true) as SSLSocket
        // Sin esto Java acepta un certificado válido de cualquier otra web.
        ssl.sslParameters = ssl.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
        ssl.startHandshake()
        return ssl
    }

    fun subscribe(topic: String) {
        send(0x82, byteArrayOf(0, 1) + text(topic) + byteArrayOf(0))
        while (true) {
            val (type, body) = packet()
            if (type and 0xF0 != 0x90) continue
            if (body.size != 3 || body[2].toInt() and 0x80 != 0) throw IOException("Suscripción rechazada")
            return
        }
    }

    fun publish(topic: String, payload: ByteArray) = send(0x30, text(topic) + payload)

    fun ping() = send(0xC0, ByteArray(0))

    /** Deja [payload] guardado en el servidor para quien se conecte más tarde, y espera a que confirme que lo tiene. */
    fun store(topic: String, payload: ByteArray) {
        val id = ++packetId
        send(0x33, text(topic) + byteArrayOf((id shr 8).toByte(), id.toByte()) + payload)
        socket.soTimeout = CONNECT_MS
        while (true) {
            val (type, body) = packet()
            if (type == 0x40 && body.size == 2 && (body[0].toInt() and 0xFF shl 8 or (body[1].toInt() and 0xFF)) == id) return
        }
    }

    /** Lo que hay guardado en cada canal. Los que no tienen nada no aparecen: eso solo se sabe porque no llega. */
    fun stored(topics: List<String>, quietMs: Int = 2_500): Map<String, ByteArray> {
        val id = ++packetId
        send(0x82, byteArrayOf((id shr 8).toByte(), id.toByte()) + topics.fold(ByteArray(0)) { all, t -> all + text(t) + byteArrayOf(0) })
        val found = mutableMapOf<String, ByteArray>()
        var end = System.nanoTime() + CONNECT_MS * 1_000_000L
        while (found.size < topics.size) {
            val left = (end - System.nanoTime()) / 1_000_000L
            if (left <= 0) break
            socket.soTimeout = left.toInt().coerceAtLeast(1)
            val (type, body) = try {
                packet()
            } catch (_: SocketTimeoutException) {
                break
            }
            when (type and 0xF0) {
                0x90 -> {
                    if (body.size != 2 + topics.size || body.drop(2).any { it.toInt() and 0x80 != 0 }) throw IOException("Suscripción rechazada")
                    end = System.nanoTime() + quietMs * 1_000_000L
                }
                0x30 -> {
                    if (body.size < 2) continue
                    val size = (body[0].toInt() and 0xFF shl 8) or (body[1].toInt() and 0xFF)
                    val from = 2 + size + if (type and 0x06 != 0) 2 else 0
                    if (from > body.size) continue
                    val topic = String(body, 2, size, Charsets.UTF_8)
                    if (topic in topics) found[topic] = body.copyOfRange(from, body.size)
                }
            }
        }
        return found
    }

    /** Contenido del siguiente mensaje publicado, o null si era otra cosa. */
    fun receive(timeoutMs: Int): ByteArray? {
        socket.soTimeout = timeoutMs
        val (type, body) = packet()
        if (type and 0xF0 != 0x30 || body.size < 2) return null
        val skip = 2 + ((body[0].toInt() and 0xFF) shl 8 or (body[1].toInt() and 0xFF)) + if (type and 0x06 != 0) 2 else 0
        return if (skip <= body.size) body.copyOfRange(skip, body.size) else null
    }

    fun close() {
        runCatching { socket.close() }
    }

    private fun packet(): Pair<Int, ByteArray> {
        val type = input.readUnsignedByte()
        var size = 0
        var shift = 0
        while (true) {
            val b = input.readUnsignedByte()
            size = size or ((b and 0x7F) shl shift)
            if (b and 0x80 == 0) break
            shift += 7
            if (shift > 21) throw IOException("Mensaje mal formado")
        }
        if (size > MAX_PACKET) throw IOException("Mensaje demasiado largo")
        return type to ByteArray(size).also(input::readFully)
    }

    @Synchronized
    private fun send(type: Int, body: ByteArray) {
        val out = ByteArrayOutputStream(body.size + 5)
        out.write(type)
        var n = body.size
        do {
            val digit = n and 0x7F
            n = n ushr 7
            out.write(if (n > 0) digit or 0x80 else digit)
        } while (n > 0)
        out.write(body)
        output.write(out.toByteArray())
        output.flush()
    }

    private fun text(s: String): ByteArray {
        val b = s.toByteArray(Charsets.UTF_8)
        return byteArrayOf((b.size shr 8).toByte(), b.size.toByte()) + b
    }

    private companion object {
        const val CONNECT_MS = 7_000
        const val CLEAN_SESSION: Byte = 2
        const val KEEP_ALIVE_S: Byte = 60
        const val MAX_PACKET = 16_384
    }
}
