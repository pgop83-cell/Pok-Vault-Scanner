package com.pokevault.core.duel

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit

/** Por qué no se pudo empezar o seguir el combate. */
enum class DuelError { UNREACHABLE, WRONG_ROOM, WRONG_VERSION, LOST, LEFT, PORT_BUSY, NO_INTERNET }

class DuelException(val error: DuelError) : IOException(error.name)

/** El móvil que crea la sala. */
interface DuelHost {
    /** Bloquea hasta que entra el rival; [close] lo interrumpe con una IOException. */
    fun accept(team: List<Fighter>): DuelMatch
    fun close()
}

/** Sala por wifi: el otro móvil se conecta directamente a este. */
class LanHost(private val room: Int, port: Int = DuelMatch.PORT) : DuelHost {
    private val server: ServerSocket = try {
        ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(port))
        }
    } catch (e: IOException) {
        throw DuelException(DuelError.PORT_BUSY)
    }
    val port: Int get() = server.localPort

    override fun accept(team: List<Fighter>): DuelMatch {
        while (true) {
            val socket = server.accept()
            val match = try {
                greet(socket, team)
            } catch (e: IOException) {
                null
            }
            if (match != null) {
                close()
                return match
            }
            runCatching { socket.close() }
        }
    }

    private fun greet(socket: Socket, team: List<Fighter>): DuelMatch? {
        val wire = SocketWire(socket)
        wire.silenceMs = DuelMatch.HANDSHAKE_MS
        val hello = wire.read() as? Message.Hello ?: return null
        val problem = when {
            hello.version != DuelProtocol.VERSION -> DuelProtocol.WRONG_VERSION
            hello.room != room -> DuelProtocol.WRONG_ROOM
            else -> null
        }
        if (problem != null) {
            wire.write(Message.Refused(problem))
            return null
        }
        wire.write(Message.Welcome(team))
        return DuelMatch(wire, team, hello.team)
    }

    override fun close() {
        runCatching { server.close() }
    }
}

/** La conexión con el móvil del rival durante la partida. */
class DuelMatch internal constructor(
    private val wire: Wire,
    val myTeam: List<Fighter>,
    val rivalTeam: List<Fighter>,
) : Link {
    private val inbox = ConcurrentLinkedQueue<Message>()
    // Las escrituras van en su propio hilo: Android no deja usar la red desde el de la pantalla.
    private val writer = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "duelo-envio").apply { isDaemon = true } }
    @Volatile override var ended: DuelError? = null
        private set

    /** Empieza a escuchar al rival. Llamar una sola vez. */
    fun start() {
        // Si el rival calla durante varios "sigo aquí" seguidos, se ha ido.
        wire.silenceMs = (wire.pingMs * 7 / 2).toInt()
        writer.scheduleWithFixedDelay({ write(Message.Ping) }, wire.pingMs, wire.pingMs, TimeUnit.MILLISECONDS)
        Thread({ listen() }, "duelo-escucha").apply { isDaemon = true }.start()
    }

    override fun poll(): Message? = inbox.poll()

    override fun send(m: Message) {
        try {
            writer.execute { write(m) }
        } catch (_: RejectedExecutionException) {
        }
    }

    fun leave() {
        if (ended == null) ended = DuelError.LEFT
        send(Message.Bye)
        try {
            writer.execute { wire.close() }
        } catch (_: RejectedExecutionException) {
        }
        writer.shutdown()
    }

    private fun listen() {
        val reason = try {
            var end: DuelError? = null
            while (end == null) {
                when (val m = wire.read()) {
                    null -> end = DuelError.LOST
                    Message.Bye -> end = DuelError.LEFT
                    Message.Ping -> Unit
                    else -> if (inbox.size < MAX_PENDING) inbox.add(m) else end = DuelError.LOST
                }
            }
            end
        } catch (_: IOException) {
            DuelError.LOST
        }
        finish(reason)
    }

    private fun write(m: Message) {
        try {
            wire.write(m)
        } catch (_: IOException) {
            finish(DuelError.LOST)
        }
    }

    private fun finish(reason: DuelError) {
        if (ended == null) ended = reason
        writer.shutdown()
        wire.close()
    }

    companion object {
        const val PORT = 47823
        internal const val HANDSHAKE_MS = 5_000
        /** De sobra para lo que llega mientras la app está un rato en segundo plano. */
        private const val MAX_PENDING = 5_000

        /** Entra en una sala por wifi. Bloquea hasta conectar o lanza [DuelException]. */
        fun joinLan(
            ip: String,
            room: Int,
            team: List<Fighter>,
            port: Int = PORT,
            newSocket: () -> Socket = { Socket() },
        ): DuelMatch {
            val socket = newSocket()
            val wire = try {
                socket.connect(InetSocketAddress(ip, port), HANDSHAKE_MS)
                SocketWire(socket)
            } catch (e: IOException) {
                runCatching { socket.close() }
                throw DuelException(DuelError.UNREACHABLE)
            }
            return enter(wire, room, team)
        }

        /** Saludo del que entra, igual por wifi que por internet. */
        internal fun enter(wire: Wire, room: Int, team: List<Fighter>): DuelMatch {
            try {
                wire.silenceMs = HANDSHAKE_MS
                wire.write(Message.Hello(DuelProtocol.VERSION, room, team))
                when (val m = wire.read()) {
                    is Message.Welcome -> return DuelMatch(wire, team, m.team)
                    is Message.Refused -> throw DuelException(
                        if (m.reason == DuelProtocol.WRONG_VERSION) DuelError.WRONG_VERSION else DuelError.WRONG_ROOM
                    )
                    else -> throw DuelException(DuelError.UNREACHABLE)
                }
            } catch (e: IOException) {
                wire.close()
                throw e as? DuelException ?: DuelException(DuelError.UNREACHABLE)
            }
        }
    }
}

/** Una conexión con el otro móvil, sea cual sea el camino. */
internal interface Wire {
    /** Cada cuánto hay que decir "sigo aquí". */
    val pingMs: Long
    /** Tiempo máximo sin noticias del otro antes de que [read] falle. */
    var silenceMs: Int
    /** null si llega algo que no se entiende. Lanza IOException si se corta la conexión. */
    fun read(): Message?
    fun write(m: Message)
    fun close()
}

/** Conexión directa por la wifi. */
internal class SocketWire(private val socket: Socket) : Wire {
    private val input: InputStream = socket.getInputStream().buffered()
    private val output: OutputStream = socket.getOutputStream()
    override val pingMs = 4_000L
    override var silenceMs: Int by socket::soTimeout

    init {
        socket.tcpNoDelay = true
    }

    override fun read(): Message? {
        val line = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) throw IOException("Conexión cerrada")
            if (b == '\n'.code) return DuelProtocol.decode(line.toString())
            if (line.length >= DuelProtocol.MAX_LINE) throw IOException("Mensaje demasiado largo")
            line.append(b.toChar())
        }
    }

    @Synchronized
    override fun write(m: Message) {
        output.write((DuelProtocol.encode(m) + "\n").toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    override fun close() {
        runCatching { socket.close() }
    }
}
