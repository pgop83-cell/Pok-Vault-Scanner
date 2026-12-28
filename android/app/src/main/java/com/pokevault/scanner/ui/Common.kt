package com.pokevault.scanner.ui

import androidx.compose.ui.graphics.Color
import java.util.Locale

// Paleta alegre y clara pensada para niños.
val Sky = Color(0xFFE6F4FF)        // fondo: azul cielo muy suave
val SkyDeep = Color(0xFFBFE3FF)
val CardWhite = Color(0xFFFFFFFF)
val Ink = Color(0xFF22304F)        // texto principal
val Yellow = Color(0xFFFFC93C)     // amarillo sol
val PokeRed = Color(0xFFFF5A5F)
val Green = Color(0xFF22B573)
val Purple = Color(0xFF8E6CEF)
val Orange = Color(0xFFFF9F43)
val Muted = Color(0xFF5E6B8A)
// Fondo oscuro solo para la zona de cámara.
val CameraDark = Color(0xFF0B132B)

private val es = Locale("es", "ES")

fun euros(v: Double): String = String.format(es, "%.2f €", v)

/**
 * URL de imagen de una carta. TCGdex da una URL base a la que se añade la calidad;
 * las copias importadas pueden traer ya una URL completa.
 */
fun cardImageUrl(base: String?, large: Boolean = true): String? {
    if (base.isNullOrBlank()) return null
    val lower = base.lowercase()
    // Copias antiguas con la miniatura (245 px): pedir la grande (600 px).
    if (large && lower.endsWith("/low.webp")) return base.dropLast("/low.webp".length) + "/high.webp"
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

/** Color de cada tipo de energía, para el borde de las cartas del álbum. */
fun typeColor(types: String): Color {
    val first = types.split(",").firstOrNull()?.trim()?.lowercase() ?: ""
    return when (first) {
        "fire", "fuego" -> Color(0xFFFF6B4A)
        "water", "agua" -> Color(0xFF3FA9F5)
        "grass", "planta" -> Color(0xFF4CC46B)
        "lightning", "rayo", "eléctrico" -> Color(0xFFFFC93C)
        "psychic", "psíquico" -> Color(0xFFB06CEF)
        "fighting", "lucha" -> Color(0xFFD9822B)
        "darkness", "oscuro", "oscura" -> Color(0xFF3E5468)
        "metal", "metálico", "acero" -> Color(0xFF9AA7B8)
        "dragon", "dragón" -> Color(0xFFC9A227)
        "fairy", "hada" -> Color(0xFFFF8FC8)
        "colorless", "incoloro", "normal" -> Color(0xFFC7CEDB)
        else -> Color(0xFFC7CEDB)
    }
}
