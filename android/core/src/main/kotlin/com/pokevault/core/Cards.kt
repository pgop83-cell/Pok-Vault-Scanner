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
 * Junta las lecturas de varios fotogramas y decide cuándo hay datos suficientes.
 * Un dato se da por bueno cuando aparece igual en al menos [minVotes] fotogramas.
 */
class HintAccumulator(private val minVotes: Int = 2, private val maxFrames: Int = 12) {
    private val names = mutableMapOf<String, Int>()
    private val hps = mutableMapOf<Int, Int>()
    private val numbers = mutableMapOf<Pair<String, String?>, Int>()
    private val kinds = mutableMapOf<CardKind, Int>()
    var frames = 0
        private set

    fun reset() {
        names.clear(); hps.clear(); numbers.clear(); kinds.clear(); frames = 0
    }

    fun add(h: CardHints) {
        if (h.isEmpty) return
        frames++
        h.name?.let { names[it] = (names[it] ?: 0) + 1 }
        h.hp?.let { hps[it] = (hps[it] ?: 0) + 1 }
        h.number?.let { val k = it to h.total; numbers[k] = (numbers[k] ?: 0) + 1 }
        kinds[h.kind] = (kinds[h.kind] ?: 0) + 1
    }

    private fun <K> best(m: Map<K, Int>): K? = m.maxByOrNull { it.value }?.takeIf { it.value >= minVotes }?.key

    fun current(): CardHints {
        val num = best(numbers)
        return CardHints(
            name = best(names) ?: names.maxByOrNull { it.value }?.key,
            hp = best(hps),
            number = num?.first,
            total = num?.second,
            kind = kinds.maxByOrNull { it.value }?.key ?: CardKind.POKEMON,
        )
    }

    /** Listo para buscar: número confirmado, o nombre confirmado tras varios fotogramas. */
    fun isReady(): Boolean {
        val c = current()
        if (c.number != null && best(names) != null) return true
        if (c.number != null && frames >= 4) return true
        if (best(names) != null && frames >= maxFrames / 2) return true
        return frames >= maxFrames && c.name != null
    }
}
