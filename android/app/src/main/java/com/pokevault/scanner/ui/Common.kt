package com.pokevault.scanner.ui

import androidx.compose.ui.graphics.Color
import java.util.Locale

val Navy = Color(0xFF0B132B)
val NavyLight = Color(0xFF1C2541)
val Yellow = Color(0xFFFFCB05)
val PokeRed = Color(0xFFE63946)
val Green = Color(0xFF2EC4B6)
val Muted = Color(0xFFA9B4D0)

private val es = Locale("es", "ES")

fun euros(v: Double): String = String.format(es, "%.2f €", v)

/**
 * URL de imagen de una carta. TCGdex da una URL base a la que se añade la calidad;
 * las copias importadas pueden traer ya una URL completa.
 */
fun cardImageUrl(base: String?, large: Boolean = false): String? {
    if (base.isNullOrBlank()) return null
    val lower = base.lowercase()
    if (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".webp")) return base
    return if (large) "$base/high.webp" else "$base/low.webp"
}

/** Nombre en español de un tipo de TCGdex (puede venir ya en español). */
fun typeLabel(t: String): String = when (t.lowercase()) {
    "fire" -> "Fuego"
    "water" -> "Agua"
    "grass" -> "Planta"
    "lightning" -> "Rayo"
    "psychic" -> "Psíquico"
    "fighting" -> "Lucha"
    "darkness" -> "Oscuro"
    "metal" -> "Metálico"
    "dragon" -> "Dragón"
    "colorless" -> "Incoloro"
    "fairy" -> "Hada"
    else -> t
}

fun kindLabel(kind: String): String = when (kind) {
    "TRAINER" -> "Entrenador"
    "ENERGY" -> "Energía"
    else -> "Pokémon"
}
