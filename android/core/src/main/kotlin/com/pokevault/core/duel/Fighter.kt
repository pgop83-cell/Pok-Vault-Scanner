package com.pokevault.core.duel

/** Los tres bandos del juego, más el neutro. Cada uno tiene su chispa. */
enum class Clan(val icon: String, val label: String) {
    SOL("☀️", "Sol"),
    BOSQUE("🌿", "Bosque"),
    MAR("🌊", "Mar"),
    NEUTRO("⚪", "Neutro");

    /** Sol gana a Bosque, Bosque gana a Mar y Mar gana a Sol. */
    fun beats(other: Clan): Boolean = when (this) {
        SOL -> other == BOSQUE
        BOSQUE -> other == MAR
        MAR -> other == SOL
        NEUTRO -> false
    }

    companion object {
        /** Clan según el primer tipo de la carta, en español o en inglés. */
        fun of(types: String): Clan = when (types.split(",").first().trim().lowercase()) {
            "fire", "fuego", "fighting", "lucha", "dragon", "dragón" -> SOL
            "grass", "planta", "lightning", "rayo", "eléctrico", "psychic", "psíquico", "fairy", "hada" -> BOSQUE
            "water", "agua", "metal", "metálico", "acero", "darkness", "oscuro", "oscura" -> MAR
            else -> NEUTRO
        }
    }
}

/** Una carta preparada para combatir. */
data class Fighter(
    val name: String,
    /** PS impresos en la carta; 0 si no se conocen. */
    val hp: Int,
    val clan: Clan,
    val imageUrl: String? = null,
) {
    private val printed = if (hp <= 0) DEFAULT_HP else hp.coerceIn(30, 340)

    /** Las cartas grandes aguantan más, pero las pequeñas pegan más fuerte: todas sirven. */
    val maxLife: Int = 200 + printed / 3
    val strength: Int = 60 - maxLife / 7

    private companion object {
        const val DEFAULT_HP = 60
    }
}
