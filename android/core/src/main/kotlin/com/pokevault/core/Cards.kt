package com.pokevault.core

/** Resultado corto de una búsqueda en TCGdex. */
data class TcgBrief(
    val id: String,
    val localId: String,
    val name: String,
    /** URL base de la imagen, sin "/high.webp". Puede faltar. */
    val image: String?,
)

enum class Variant(val label: String) {
    NORMAL("Normal"),
    HOLO("Holo"),
    REVERSE("Reverse holo"),
    FIRST_EDITION("1.ª edición");
}

/** Datos completos de una carta de TCGdex. */
data class TcgCard(
    val id: String,
    val localId: String,
    val name: String,
    val image: String?,
    val category: CardKind,
    val hp: Int?,
    val types: List<String>,
    val rarity: String?,
    val setId: String,
    val setName: String,
    val setOfficialCount: Int?,
    val setTotalCount: Int?,
    val variants: Set<Variant>,
    val cardmarket: Map<String, Double>,
    val cardmarketUpdated: String?,
    /** Precio de mercado de TCGplayer en dólares por variante ("normal", "holofoil", "reverse-holofoil"...). */
    val tcgplayerMarket: Map<String, Double>,
    val lang: String,
    /** Número de Pokédex nacional del Pokémon de la carta, si lo tiene. */
    val dexId: Int? = null,
) {
    val printedNumber: String
        get() = if (setOfficialCount != null) "$localId/$setOfficialCount" else localId
}

data class Price(
    val eur: Double,
    /** Texto corto que explica de dónde sale el precio. */
    val source: String,
    /** true si es una estimación (dólares convertidos con un cambio fijo). */
    val approximate: Boolean,
)

object Pricing {
    /** Solo se usa si no hay precio de Cardmarket. Aproximado. */
    const val USD_TO_EUR = 0.86

    /** Variante por defecto: la primera que tenga la carta en este orden. */
    fun defaultVariant(card: TcgCard): Variant = when {
        Variant.NORMAL in card.variants -> Variant.NORMAL
        Variant.HOLO in card.variants -> Variant.HOLO
        Variant.REVERSE in card.variants -> Variant.REVERSE
        Variant.FIRST_EDITION in card.variants -> Variant.FIRST_EDITION
        else -> Variant.NORMAL
    }

    /**
     * Precio en euros para una variante.
     * Cardmarket da un precio para la carta "normal" (que en una rara holo ya es la holo)
     * y otro con sufijo "-holo" que corresponde a la versión reverse holo.
     */
    fun priceFor(card: TcgCard, variant: Variant): Price? {
        val cm = card.cardmarket
        val suffix = if (variant == Variant.REVERSE) "-holo" else ""
        val keys = listOf("trend", "avg30", "avg7", "avg", "low")
        for (k in keys) {
            val v = cm["$k$suffix"]
            if (v != null && v > 0) {
                return Price(round2(v), "Cardmarket ($k)", approximate = false)
            }
        }
        // Si se pidió reverse y no hay dato específico, usar el normal de Cardmarket.
        if (suffix.isNotEmpty()) {
            for (k in keys) {
                val v = cm[k]
                if (v != null && v > 0) return Price(round2(v), "Cardmarket ($k, versión normal)", approximate = true)
            }
        }
        val tpKeys = when (variant) {
            Variant.NORMAL -> listOf("normal", "holofoil", "unlimited")
            Variant.HOLO -> listOf("holofoil", "unlimited-holofoil", "normal")
            Variant.REVERSE -> listOf("reverse-holofoil", "reverse", "normal")
            Variant.FIRST_EDITION -> listOf("1st-edition-holofoil", "1st-edition", "holofoil")
        }
        for (k in tpKeys) {
            val usd = card.tcgplayerMarket[k]
            if (usd != null && usd > 0) {
                return Price(round2(usd * USD_TO_EUR), "TCGplayer en dólares (aprox.)", approximate = true)
            }
        }
        return null
    }

    fun round2(v: Double): Double = Math.round(v * 100.0) / 100.0
}

object Matching {
    private val digitalSet = Regex("^(?:[A-Z]\\d+[a-z]?|P-[A-Z])-")

    /** Cartas del juego de móvil (TCG Pocket: "A1-001", "P-A-012"), que no existen en papel. */
    fun isDigitalOnly(cardId: String): Boolean = digitalSet.containsMatchIn(cardId)

    /** Candidatas cuyo número coincide con el leído. */
    fun filterByNumber(briefs: List<TcgBrief>, number: String?): List<TcgBrief> {
        if (number == null) return emptyList()
        return briefs.filter { OcrParser.normalizeNumber(it.localId) == number }
    }

    /** true si el total impreso coincide con el de la colección (o no se puede comprobar). */
    fun totalMatches(card: TcgCard, total: String?): Boolean {
        val t = total?.toIntOrNull() ?: return true
        val official = card.setOfficialCount ?: return true
        // Algunas colecciones imprimen el total oficial y otras el total con secretas.
        return t == official || t == card.setTotalCount
    }

    /** Orden de candidatas: primero las que coinciden en número, luego en PS, luego nombre exacto. */
    fun rank(cards: List<TcgCard>, hints: CardHints): List<TcgCard> {
        val wanted = hints.name?.lowercase()
        return cards.sortedWith(
            compareByDescending<TcgCard> { hints.number != null && OcrParser.normalizeNumber(it.localId) == hints.number && totalMatches(it, hints.total) }
                .thenByDescending { hints.hp != null && it.hp == hints.hp }
                .thenByDescending { wanted != null && it.name.lowercase() == wanted }
        )
    }

    /** Distancia de edición simple, para comparar nombres mal leídos. */
    fun levenshtein(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val tmp = dp[j]
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = tmp
            }
        }
        return dp[b.length]
    }
}

/**
 * Junta las lecturas de los últimos fotogramas. Los antiguos caducan solos, así que
 * al cambiar de carta no se mezclan los datos de la anterior.
 */
class HintAccumulator(private val minVotes: Int = 2, private val window: Int = 12) {
    private val recent = ArrayDeque<CardHints>()

    /** Fotogramas con algo leído de los que aún cuentan. */
    val frames: Int get() = recent.count { !it.isEmpty }

    fun reset() = recent.clear()

    /** Hay que llamarla también con los fotogramas vacíos, para que caduque lo anterior. */
    fun add(h: CardHints) {
        recent.addLast(h)
        while (recent.size > window) recent.removeFirst()
    }

    private fun <K : Any> votes(of: (CardHints) -> K?): Map<K, Int> {
        val m = LinkedHashMap<K, Int>()
        // De más nuevo a más viejo: en caso de empate gana lo último leído.
        for (h in recent.reversed()) of(h)?.let { m[it] = (m[it] ?: 0) + 1 }
        return m
    }

    private fun <K : Any> best(m: Map<K, Int>, min: Int): K? = m.maxByOrNull { it.value }?.takeIf { it.value >= min }?.key

    /** Lecturas distintas de "número/total/colección" con sus votos, primero la más repetida. */
    fun numbers(): List<Pair<NumberRead, Int>> =
        votes { h -> h.number?.let { NumberRead(it, h.total, h.setId) } }.toList().sortedByDescending { it.second }

    /** Posibles nombres con su peso, primero el más repetido. */
    fun names(): List<Pair<String, Float>> {
        val m = LinkedHashMap<String, Float>()
        for (h in recent.reversed()) {
            h.name?.let { m[it] = (m[it] ?: 0f) + 1f }
            h.moreNames.forEachIndexed { i, n -> m[n] = (m[n] ?: 0f) + 0.5f / (i + 1) }
        }
        return m.toList().sortedByDescending { it.second }.take(6)
    }

    fun current(): CardHints {
        val num = numbers().firstOrNull()?.takeIf { it.second >= minVotes }?.first
        return CardHints(
            name = best(votes { it.name }, 1),
            hp = best(votes { it.hp }, minVotes),
            number = num?.number,
            total = num?.total,
            kind = best(votes { h -> h.kind.takeIf { !h.isEmpty } }, 1) ?: CardKind.POKEMON,
            setId = num?.setId,
        )
    }

    /**
     * Listo para buscar sin catálogo: número confirmado, o el nombre tras muchos fotogramas.
     * El número es lo que dice qué carta exacta es, por eso se le da tiempo.
     */
    fun isReady(): Boolean {
        val c = current()
        val nameSeen = (votes { it.name }.values.maxOrNull() ?: 0) >= minVotes
        if (c.number != null && c.name != null && (nameSeen || frames >= 4)) return true
        return frames >= window && c.name != null
    }
}

data class NumberRead(val number: String, val total: String?, val setId: String? = null)
