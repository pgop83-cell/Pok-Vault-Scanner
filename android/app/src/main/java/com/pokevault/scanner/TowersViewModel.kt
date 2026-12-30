package com.pokevault.scanner

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pokevault.core.duel.Clan
import com.pokevault.core.duel.RoomCode
import com.pokevault.core.towers.Letter
import com.pokevault.core.towers.Move
import com.pokevault.core.towers.Side
import com.pokevault.core.towers.TowersBot
import com.pokevault.core.towers.TowersGame
import com.pokevault.core.towers.TowersMail
import com.pokevault.core.towers.Troop
import com.pokevault.scanner.data.CardEntity
import com.pokevault.scanner.data.TowersMatch
import com.pokevault.scanner.data.TowersStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface TowersUi {
    data object List : TowersUi
    /** Eligiendo equipo para [match], o para una partida nueva si es null. */
    data class Pick(val match: String?, val solo: Boolean = false) : TowersUi
    /** Jugando. [draft] es la partida que aún no tiene ningún turno enviado. */
    data class Board(val match: String?, val draft: TowersGame?, val solo: Boolean = false) : TowersUi
}

class TowersViewModel(app: Application) : AndroidViewModel(app) {
    private val store = TowersStore.of(app)
    val matches: StateFlow<List<TowersMatch>> = store.matches

    private val _ui = MutableStateFlow<TowersUi>(TowersUi.List)
    val ui: StateFlow<TowersUi> = _ui.asStateFlow()

    /** Mensaje para la lista (un código que no vale, sin conexión...). */
    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    private val _joining = MutableStateFlow(false)
    val joining: StateFlow<Boolean> = _joining.asStateFlow()

    /** false si la última vez no se llegó a ningún servidor. */
    private val _online = MutableStateFlow(true)
    val online: StateFlow<Boolean> = _online.asStateFlow()

    private val syncing = Mutex()

    fun list() { _ui.value = TowersUi.List }
    fun newGame(solo: Boolean) { _notice.value = null; _ui.value = TowersUi.Pick(null, solo) }

    fun open(code: String) {
        val m = store.find(code) ?: return
        TowersWorker.clearNotice(getApplication(), code)
        val g = m.letter.game
        _ui.value = if (m.broken == null && !g.over && g.toMove == m.me && g.team(m.me).isEmpty()) TowersUi.Pick(code) else TowersUi.Board(code, null, m.solo)
        // Por si se cerró la app justo cuando le tocaba a ella.
        if (m.solo) answer()
    }

    fun rematch(code: String) { if (code == TowersMatch.SOLO) newGame(solo = true) else _ui.value = TowersUi.Pick(code) }

    /** Con el equipo elegido, empieza a planear el turno. */
    fun chooseTeam(cards: List<CardEntity>) {
        val pick = _ui.value as? TowersUi.Pick ?: return
        val team = TowersGame.fill(cards.map(::troop))
        val m = pick.match?.let(store::find)
        val draft = when {
            m == null -> TowersGame.start(Side.HOST, team)
            m.letter.game.over -> TowersGame.start(Letter.starter(m.letter.round + 1), team)
            else -> m.letter.game.withTeam(m.me, team)
        }
        _ui.value = TowersUi.Board(pick.match, draft, pick.solo)
    }

    /** Envía el turno: se guarda en el móvil y luego se deja en el buzón. */
    fun play(move: Move) {
        val board = _ui.value as? TowersUi.Board ?: return
        val old = board.match?.let(store::find)
        val base = board.draft ?: old?.letter?.game ?: return
        if (base.problem(move) != null) return
        val after = base.play(move)
        val match = when {
            old == null -> TowersMatch(if (board.solo) TowersMatch.SOLO else TowersMail.newCode(), Side.HOST, if (board.solo) "La app" else freeNick(), Letter(1, after))
            else -> old.copy(
                letter = Letter(if (base.turn == 0) old.letter.round + 1 else old.letter.round, after), sent = false, updatedAt = System.currentTimeMillis()
            )
        }.copy(seen = after.turn)
        store.put(match)
        _ui.value = TowersUi.Board(match.code, null, match.solo)
        if (match.solo) answer() else sync()
    }

    /** Turno de la app en la partida de práctica. */
    private fun answer() {
        viewModelScope.launch(Dispatchers.Default) {
            delay(BOT_THINKS_MS)
            store.update(TowersMatch.SOLO) { m ->
                var g = m.letter.game
                if (g.over || g.toMove == m.me) return@update m
                if (g.team(m.me.other).isEmpty()) g = g.withTeam(m.me.other, rivalTeam(g.team(m.me)))
                m.copy(letter = m.letter.copy(game = g.play(TowersBot(BOT_TRIES).move(g))))
            }
        }
    }

    /** La app juega con cartas parecidas a las del niño, pero suyas. */
    private fun rivalTeam(mine: List<Troop>): List<Troop> = mine.shuffled().mapIndexed { i, t ->
        Troop("Guardián ${i + 1}", t.hp, Clan.entries.random(), recruit = t.recruit)
    }

    fun join(text: String) {
        val code = RoomCode.clean(text)
        _notice.value = null
        if (!TowersMail.validCode(code)) { _notice.value = "Ese código no es de Guerra de Torres. Mira que esté bien copiado."; return }
        if (store.find(code) != null) { open(code); return }
        if (_joining.value) return
        _joining.value = true
        viewModelScope.launch {
            val report = withContext(Dispatchers.IO) { TowersMail(code, Side.GUEST).sync(null) }
            val letter = report.rival.maxByOrNull { it.round * 1000 + it.game.turn }
            when {
                report.reached == 0 -> _notice.value = NO_NET
                report.rivalLeft -> _notice.value = "Esa partida ya no existe. Pide un código nuevo."
                letter == null -> _notice.value = "No encuentro esa partida. Mira el código, y que el otro móvil tenga internet y haya enviado su turno."
                letter.round != 1 || letter.game.turn != 1 -> _notice.value = "Esa partida ya tiene dos jugadores."
                else -> {
                    store.put(TowersMatch(code, Side.GUEST, freeNick(), letter))
                    open(code)
                }
            }
            _joining.value = false
        }
    }

    /** Mira el buzón de todas las partidas. Si ya se está mirando, espera y vuelve a mirar. */
    fun sync() {
        viewModelScope.launch { syncNow() }
    }

    private suspend fun syncNow() = syncing.withLock {
        val codes = store.matches.value.filter { it.waiting || it.mineToSend && !it.sent && it.broken == null }.map { it.code }
        if (codes.isNotEmpty()) _online.value = withContext(Dispatchers.IO) { codes.map { runCatching { store.sync(it) }.getOrDefault(false) }.any { it } }
        TowersWorker.schedule(getApplication())
    }

    /** Mientras la pantalla está abierta se mira a menudo: si los dos están jugando a la vez, va seguido. */
    suspend fun keepLooking() {
        while (kotlin.coroutines.coroutineContext.isActive) {
            syncNow()
            delay(LOOK_MS)
        }
    }

    fun rename(code: String, nick: String) { store.update(code) { it.copy(nick = nick.trim().take(16).ifBlank { it.nick }) } }

    fun markSeen(code: String) { store.update(code) { it.copy(seen = it.letter.game.turn) } }

    /** true una sola vez por partida terminada contra otro niño. */
    fun claimReward(code: String): Boolean {
        var first = false
        store.update(code) { m ->
            first = !m.solo && m.letter.game.over && m.rewarded < m.letter.round
            if (first) m.copy(rewarded = m.letter.round) else m
        }
        return first
    }

    fun delete(code: String) {
        val m = store.find(code) ?: return
        store.remove(code)
        list()
        TowersWorker.clearNotice(getApplication(), code)
        TowersWorker.schedule(getApplication())
        if (!m.solo && m.broken == null) viewModelScope.launch(Dispatchers.IO) { runCatching { TowersMail(m.code, m.me).leave() } }
    }

    private fun freeNick(): String {
        val used = store.matches.value.map { it.nick }.toSet()
        return generateSequence(1) { it + 1 }.map { "Rival $it" }.first { it !in used }
    }

    private fun troop(c: CardEntity) = Troop(c.name.take(80), c.hp.coerceIn(0, 999), Clan.of(c.types), c.imageUrl)

    companion object {
        private const val LOOK_MS = 12_000L
        private const val BOT_THINKS_MS = 2_600L
        private const val BOT_TRIES = 6
        private const val NO_NET = "No hay conexión con los servidores del juego. Mira tu internet y prueba otra vez en un rato."
    }
}
