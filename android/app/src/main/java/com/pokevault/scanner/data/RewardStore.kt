package com.pokevault.scanner.data

import android.content.Context
import com.pokevault.core.RewardState

/** Guarda los premios en las preferencias del móvil (aparte de la base de datos de cartas). */
class RewardStore(context: Context) {
    private val prefs = context.getSharedPreferences("pokevault_premios", Context.MODE_PRIVATE)

    fun load(): RewardState = RewardState.fromMap(prefs.all.mapValues { it.value.toString() })

    fun save(s: RewardState) {
        prefs.edit().apply { s.toMap().forEach { (k, v) -> putString(k, v) } }.apply()
    }
}
