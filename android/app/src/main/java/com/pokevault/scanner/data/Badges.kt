package com.pokevault.scanner.data

/** Insignia del baúl: se consigue al llegar a [need]. Cada una regala un baúl de premios la primera vez. */
data class Badge(val id: String, val icon: String, val name: String, val have: Int, val need: Int) {
    val unlocked get() = have >= need
    val progress get() = (have.toFloat() / need).coerceIn(0f, 1f)
}

private val shinyWords = listOf("holo", "rara", "rare", "ultra", "ilustración", "illustration", "secret", "secreta", "hiper", "hyper")

/** Carta con brillo, según su rareza. */
val CardEntity.isShiny: Boolean get() = shinyWords.any { rarity.contains(it, true) }

fun badgesOf(cards: List<CardEntity>): List<Badge> {
    val total = cards.sumOf { it.qty }
    val types = cards.flatMap { it.types.split(",") }.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet().size
    return listOf(
        Badge("primera", "🥚", "Primera carta", total, 1),
        Badge("cartas5", "🎒", "5 cartas", total, 5),
        Badge("cartas10", "👑", "10 cartas", total, 10),
        Badge("cartas50", "🏆", "50 cartas", total, 50),
        Badge("cartas100", "🚀", "100 cartas", total, 100),
        Badge("brillante", "✨", "Carta brillante", cards.count { it.isShiny }, 1),
        Badge("tipos5", "🌈", "5 tipos distintos", types, 5),
        Badge("tesoro", "💎", "Tesoro de +10 €", cards.count { it.priceEur >= 10.0 }, 1),
        Badge("favoritas", "⭐", "3 favoritas", cards.count { it.favorite }, 3),
    )
}
