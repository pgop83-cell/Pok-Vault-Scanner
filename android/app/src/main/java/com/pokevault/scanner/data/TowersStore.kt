package com.pokevault.scanner.data

import android.content.Context
import com.pokevault.core.towers.Letter
import com.pokevault.core.towers.Side
import com.pokevault.core.towers.TowersMail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Una partida de Guerra de Torres guardada en este móvil. */
data class TowersMatch(
    /** Código de la partida, o [SOLO] contra la app. */
    val code: String,
    val me: Side,
    /** Nombre que le pone el niño al rival. No sale del móvil. */
    val nick: String,
    val letter: Letter,
    /** Mi última jugada está guardada en algún servidor. */
    val sent: Boolean = false,
    /** Hasta qué turno se ha visto ya la animación. */
    val seen: Int = 0,
    /** Última partida por la que se han dado estrellas. */
    val rewarded: Int = 0,
    /** Por qué no se puede seguir, o null. */
    val broken: Broken? = null,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    enum class Broken { LEFT, TAKEN }

    val solo: Boolean get() = code == SOLO
    private val game get() = letter.game
    /** Me toca mover en esta partida, o empezar la revancha. */
    val myTurn: Boolean get() = broken == null && if (game.over) Letter.starter(letter.round + 1) == me else game.toMove == me
    /** Espero algo del rival. */
    val waiting: Boolean get() = broken == null && !solo && !myTurn
    /** El último turno es mío, así que soy yo quien tiene que dejarlo en el buzón. */
    val mineToSend: Boolean get() = !solo && game.toMove != me
    /** Hay algo nuevo que ver: me toca, o el rival ha acabado la partida. */
    val news: Boolean get() = broken == null && if (game.over) seen < game.turn else myTurn

    companion object {
        const val SOLO = "SOLO"
    }
}

/** Partidas de Guerra de Torres. Hay una sola para toda la app, porque también la usa el aviso en segundo plano. */
class TowersStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("pokevault_torres", Context.MODE_PRIVATE)
    private val _matches = MutableStateFlow(load())
    val matches: StateFlow<List<TowersMatch>> = _matches.asStateFlow()

    fun find(code: String): TowersMatch? = _matches.value.firstOrNull { it.code == code }

    @Synchronized
    fun put(m: TowersMatch) = set(listOf(m) + _matches.value.filter { it.code != m.code })

    /** Cambia una partida si todavía existe, y devuelve cómo queda. */
    @Synchronized
    fun update(code: String, change: (TowersMatch) -> TowersMatch): TowersMatch? {
        val old = find(code) ?: return null
        val new = change(old)
        if (new != old) set(_matches.value.map { if (it.code == code) new else it })
        return new
    }

    @Synchronized
    fun remove(code: String) = set(_matches.value.filter { it.code != code })

    /**
     * Pasa por el buzón: deja lo mío y recoge lo del rival. Bloquea. Devuelve false si no hay conexión.
     * La partida puede cambiar mientras tanto (el niño juega), así que lo que llega se mira contra lo último.
     */
    fun sync(code: String, mailOf: (TowersMatch) -> TowersMail = { TowersMail(it.code, it.me) }): Boolean {
        val m = find(code)?.takeIf { !it.solo && it.broken == null } ?: return true
        val report = mailOf(m).sync(m.letter.takeIf { m.mineToSend })
        if (report.reached == 0) return false
        update(code) { now ->
            val news = report.rival.firstOrNull { now.letter.accept(it, now.me) }
            val current = now.letter.encode() == m.letter.encode()
            when {
                news != null -> now.copy(letter = news, sent = false, seen = if (news.round != now.letter.round) 0 else now.seen, updatedAt = System.currentTimeMillis())
                report.rivalLeft && !now.letter.game.over -> now.copy(broken = TowersMatch.Broken.LEFT)
                report.rival.any { it.round == now.letter.round && it.game.turn >= now.letter.game.turn && it.game.turn >= 2 && it.encode() != now.letter.encode() } ->
                    now.copy(broken = TowersMatch.Broken.TAKEN)
                current && now.mineToSend -> now.copy(sent = report.stored > 0)
                else -> now
            }
        }
        return true
    }

    private fun set(list: List<TowersMatch>) {
        _matches.value = list
        val arr = JSONArray()
        list.forEach { m ->
            arr.put(
                JSONObject().put("code", m.code).put("me", m.me.name).put("nick", m.nick).put("letter", m.letter.encode()).put("sent", m.sent)
                    .put("seen", m.seen).put("rewarded", m.rewarded).put("broken", m.broken?.name.orEmpty()).put("updatedAt", m.updatedAt)
            )
        }
        prefs.edit().putString("partidas", arr.toString()).apply()
    }

    private fun load(): List<TowersMatch> = runCatching {
        val arr = JSONArray(prefs.getString("partidas", "[]"))
        (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val o = arr.getJSONObject(i)
                TowersMatch(
                    o.getString("code"), Side.valueOf(o.getString("me")), o.getString("nick"), Letter.decode(o.getString("letter"))!!, o.getBoolean("sent"),
                    o.getInt("seen"), o.getInt("rewarded"), TowersMatch.Broken.entries.firstOrNull { it.name == o.getString("broken") }, o.getLong("updatedAt"),
                )
            }.getOrNull()
        }
    }.getOrDefault(emptyList())

    companion object {
        @Volatile private var instance: TowersStore? = null

        fun of(context: Context): TowersStore = instance ?: synchronized(this) {
            instance ?: TowersStore(context.applicationContext).also { instance = it }
        }
    }
}
