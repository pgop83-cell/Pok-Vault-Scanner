package com.pokevault.scanner

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import com.pokevault.core.CardKind
import com.pokevault.core.duel.ArenaGame
import com.pokevault.core.duel.Clan
import com.pokevault.core.duel.DuelError
import com.pokevault.core.duel.DuelException
import com.pokevault.core.duel.DuelHost
import com.pokevault.core.duel.DuelMatch
import com.pokevault.core.duel.Fighter
import com.pokevault.core.duel.LanHost
import com.pokevault.core.duel.Level
import com.pokevault.core.duel.Practice
import com.pokevault.core.duel.Relay
import com.pokevault.core.duel.RoomCode
import com.pokevault.scanner.data.CardEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.Socket
import kotlin.concurrent.thread
import kotlin.random.Random

/** Una partida en pantalla, contra otro móvil o contra la app. */
class DuelSession internal constructor(
    val game: ArenaGame,
    /** Contra la app: si se sale un momento, la partida espera. */
    val practice: Boolean,
    private val advance: (Float) -> Unit,
) {
    fun step(seconds: Float) = advance(if (practice) seconds.coerceAtMost(0.05f) else seconds)
}

sealed interface DuelUi {
    /** Eligiendo equipo. [error] explica por qué no salió el último intento. */
    data class Lobby(val error: String? = null) : DuelUi
    /** Esperando al rival; [code] es null mientras se prepara la sala. */
    data class Waiting(val code: String?, val online: Boolean) : DuelUi
    data object Joining : DuelUi
    class Playing(val session: DuelSession) : DuelUi
}

class DuelViewModel(app: Application) : AndroidViewModel(app) {
    private val _ui = MutableStateFlow<DuelUi>(DuelUi.Lobby())
    val ui: StateFlow<DuelUi> = _ui.asStateFlow()

    private val lock = Any()
    /** Cambia al cancelar: lo que llegue de un intento anterior se ignora. */
    private var attempt = 0
    private var host: DuelHost? = null
    private var match: DuelMatch? = null

    fun createRoom(team: List<CardEntity>, online: Boolean) = begin(DuelUi.Waiting(null, online)) { id ->
        val code: String
        val room: DuelHost
        if (online) {
            room = Relay.host().also { code = it.code }
        } else {
            val number = Random.nextInt(RoomCode.ROOMS)
            code = localIp()?.let { RoomCode.encode(it, number) } ?: return@begin fail(id, NO_WIFI)
            room = LanHost(number)
        }
        val mine = synchronized(lock) {
            if (id == attempt) {
                host = room
                _ui.value = DuelUi.Waiting(code, online)
            }
            id == attempt
        }
        if (mine) play(id, room.accept(team.map(::fighter))) else room.close()
    }

    fun joinRoom(team: List<CardEntity>, code: String) = begin(DuelUi.Joining) { id ->
        val fighters = team.map(::fighter)
        when (val target = RoomCode.decode(code)) {
            null -> fail(id, "Al código le falta alguna letra: son ${RoomCode.LENGTH}.")
            is RoomCode.Target.Lan -> play(id, DuelMatch.joinLan(target.ip, target.room, fighters, newSocket = ::wifiSocket))
            is RoomCode.Target.Online -> play(id, Relay.join(target.code, fighters))
        }
    }

    /** Contra la app, que juega con otras cartas del mismo baúl (o las mismas, si no hay más). */
    fun practice(team: List<CardEntity>, all: List<CardEntity>, level: Level) {
        val rivals = (all.filter { it !in team }.shuffled() + team.shuffled()).take(team.size)
        val p = Practice(team.map(::fighter), rivals.map(::fighter), level)
        reset(DuelUi.Playing(DuelSession(p.game, practice = true, p::step)))
    }

    /** Cancela lo que haya en marcha y vuelve a elegir equipo. */
    fun leave() { reset(DuelUi.Lobby()) }

    override fun onCleared() = leave()

    private fun reset(next: DuelUi): Int = synchronized(lock) {
        val oldHost = host
        val oldMatch = match
        host = null
        match = null
        _ui.value = next
        // Cerrar conexiones también es usar la red, y Android no lo permite en el hilo de la pantalla.
        if (oldHost != null || oldMatch != null) thread(isDaemon = true) {
            oldMatch?.leave()
            oldHost?.close()
        }
        ++attempt
    }

    private fun begin(first: DuelUi, work: (Int) -> Unit) {
        val id = reset(first)
        thread(isDaemon = true, name = "duelo") {
            try {
                work(id)
            } catch (e: DuelException) {
                fail(id, explain(e.error))
            } catch (e: IOException) {
                fail(id, explain(DuelError.LOST))
            }
        }
    }

    private fun play(id: Int, m: DuelMatch) {
        val mine = synchronized(lock) {
            if (id == attempt) {
                match = m
                host = null
                val game = ArenaGame(m.myTeam, m.rivalTeam, m)
                _ui.value = DuelUi.Playing(DuelSession(game, practice = false, game::step))
            }
            id == attempt
        }
        if (mine) m.start() else m.leave()
    }

    private fun fail(id: Int, message: String) = synchronized(lock) {
        if (id == attempt) {
            host = null
            _ui.value = DuelUi.Lobby(message)
        }
    }

    private fun explain(e: DuelError): String = when (e) {
        DuelError.UNREACHABLE -> "No encuentro esa sala. Mira que el código esté bien y que el otro móvil siga esperando. Si es de «Misma wifi», los dos tenéis que estar en la misma."
        DuelError.WRONG_ROOM -> "Ese código ya no vale. Pide uno nuevo."
        DuelError.WRONG_VERSION -> "Los dos móviles necesitan la misma versión de PokéVault. ¡Actualizad la app!"
        DuelError.PORT_BUSY -> "No se pudo crear la sala. Espera un momento y prueba otra vez."
        DuelError.NO_INTERNET -> "No consigo conectar por internet. Prueba otra vez en un rato, o con «Misma wifi» si estáis juntos."
        DuelError.LOST, DuelError.LEFT -> "Se ha cortado la conexión. Prueba otra vez."
    }

    private fun fighter(c: CardEntity) = Fighter(c.name.take(80), c.hp.coerceIn(0, 999), Clan.of(c.types), c.imageUrl)

    /** Dirección de este móvil en la wifi (o en la wifi que comparte), nunca la de los datos móviles. */
    private fun localIp(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && WIFI_NAMES.any(it.name::startsWith) }
            .sortedBy { n -> WIFI_NAMES.indexOfFirst(n.name::startsWith) }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
    }.getOrNull()

    /** Si la wifi no tiene internet, Android mandaría la conexión por los datos: hay que pedirle la wifi. */
    @Suppress("DEPRECATION") // allNetworks: lo que lo sustituye es asíncrono y aquí no aporta nada
    private fun wifiSocket(): Socket {
        val socket = Socket()
        runCatching {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
                ?.bindSocket(socket)
        }
        return socket
    }

    companion object {
        private val WIFI_NAMES = listOf("wlan", "swlan", "ap", "softap", "wifi", "eth")
        private const val NO_WIFI = "Este móvil no está conectado a ninguna wifi. Conéctalo, o usa «Otra casa»."

        /** Solo combaten los Pokémon leídos con la cámara. */
        fun canFight(c: CardEntity): Boolean = c.scanned && c.kind == CardKind.POKEMON.name
    }
}
