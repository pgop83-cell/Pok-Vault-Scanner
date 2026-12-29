package com.pokevault.core

import java.text.Normalizer

/** Una carta de la lista completa que se guarda en el móvil. */
data class CatalogCard(val brief: TcgBrief, val lang: String) {
    val setId: String get() = brief.id.substringBeforeLast('-')
}

/** Cuántas cartas dice tener una colección: las que imprime tras la barra y las que hay con secretas. */
data class SetCount(val official: Int, val total: Int)

/** Resultado de comparar lo leído con el catálogo. */
data class CatalogMatch(
    /** La carta exacta, si no hay dudas. */
    val sure: CatalogCard?,
    /** Las que encajan, de más a menos probable y sin repetir la misma carta en dos idiomas. */
    val candidates: List<CatalogCard>,
)

/**
 * Lista de todas las cartas para reconocerlas sin conexión y aunque el nombre se lea mal.
 *
 * El número y el total ("025/198") señalan casi siempre una carta o dos; el nombre, aunque
 * tenga letras cambiadas, confirma cuál es. [cards] va por orden de idioma preferido y
 * [counts], de la colección más antigua a la más nueva.
 */
class Catalog(private val cards: List<CatalogCard>, private val counts: Map<String, SetCount>) {

    private class Name(val full: String, val base: String)

    private val byNumber = cards.groupBy { OcrParser.normalizeNumber(it.brief.localId) }
    private val byName = cards.groupBy { it.brief.name }
    private val names = byName.keys.associateWith { Name(normalize(it), normalize(OcrParser.baseName(it))) }
    private val age = counts.keys.withIndex().associate { it.value to it.index }
    private val images = HashMap<String, String>().also { m ->
        cards.forEach { c -> c.brief.image?.let { m.putIfAbsent(c.brief.id, it) } }
    }

    val size: Int get() = cards.size

    /** Imagen de la carta; si falta en un idioma se usa la del otro. */
    fun imageOf(c: CatalogCard): String? = c.brief.image ?: images[c.brief.id]

    fun match(acc: HintAccumulator): CatalogMatch = match(acc.names(), acc.numbers())

    fun match(readNames: List<Pair<String, Float>>, readNumbers: List<Pair<NumberRead, Int>>): CatalogMatch {
        val wanted = readNames.map { (n, w) -> Name(normalize(n), normalize(OcrParser.baseName(n))) to w }.filter { it.first.full.length >= 3 }
        val top = wanted.maxOfOrNull { it.second } ?: 1f
        // Lo que se ha leído pocas veces cuenta un poco menos.
        val cache = HashMap<String, Float>()
        fun score(name: String): Float = cache.getOrPut(name) {
            val n = names.getValue(name)
            wanted.maxOfOrNull { (w, votes) -> similarity(w, n) * (0.85f + 0.15f * votes / top) } ?: 0f
        }

        // 1) Por número: la carta exacta.
        for ((read, votes) in readNumbers) {
            val hits = byNumber[read.number].orEmpty().filter { fits(it, read) }
            if (hits.isEmpty()) continue
            val ranked = hits.sortedByDescending { score(it.brief.name) }
            val best = ranked.first()
            val bestScore = score(best.brief.name)
            val rival = ranked.firstOrNull { it.brief.id != best.brief.id }?.let { score(it.brief.name) } ?: 0f
            val exact = read.total != null || read.setId != null
            val clear = bestScore - rival >= 0.15f
            val sure = when {
                exact && bestScore >= 0.8f -> clear
                exact && bestScore >= 0.55f -> clear && votes >= 2
                // Nombre ilegible (no se parece al de ninguna carta), pero ese número con ese total solo lo tiene una.
                exact && bestScore < 0.55f -> votes >= 3 && hits.distinctBy { it.brief.id }.size == 1 && names.keys.none { score(it) >= 0.7f }
                !exact -> bestScore >= 0.8f && clear && votes >= 2
                else -> false
            }
            if (sure) return CatalogMatch(best, unique(ranked.filter { it.brief.id == best.brief.id || score(it.brief.name) >= 0.55f } + sameName(best)))
            if (bestScore >= 0.55f) return CatalogMatch(null, unique(ranked.filter { score(it.brief.name) >= 0.55f } + sameName(best)))
        }

        // 2) Solo por nombre: todas las cartas que se llaman así.
        if (wanted.isEmpty()) return CatalogMatch(null, emptyList())
        val good = names.keys.map { it to score(it) }.filter { it.second >= 0.62f }.sortedByDescending { it.second }
        val bestScore = good.firstOrNull()?.second ?: return CatalogMatch(null, emptyList())
        val total = readNumbers.firstNotNullOfOrNull { it.first.total?.toIntOrNull() }
        val found = good.filter { it.second >= bestScore - 0.12f }.flatMap { (n, s) -> byName.getValue(n).map { it to s } }
        val sorted = found.sortedWith(
            // Si se ha leído bien el total, primero las de esa colección; luego las más nuevas.
            compareByDescending<Pair<CatalogCard, Float>> { total != null && totalFits(it.first, total) }
                .thenByDescending { it.second }
                .thenByDescending { age[it.first.setId] ?: 0 }
        ).map { it.first }
        val list = unique(sorted)
        return CatalogMatch(list.singleOrNull()?.takeIf { bestScore >= 0.9f }, list)
    }

    private fun sameName(c: CatalogCard) = byName[c.brief.name].orEmpty().reversed()

    private fun unique(list: List<CatalogCard>) = list.distinctBy { it.brief.id }

    private fun fits(c: CatalogCard, read: NumberRead): Boolean {
        if (read.setId != null && c.setId != read.setId) return false
        val t = read.total?.toIntOrNull() ?: return true
        return totalFits(c, t)
    }

    private fun totalFits(c: CatalogCard, t: Int): Boolean {
        val n = counts[c.setId] ?: return false
        return t == n.official || t == n.total
    }

    private fun similarity(read: Name, card: Name): Float {
        val full = ratio(read.full, card.full)
        // El "ex" o el "V" suele ser un dibujo que el lector no ve.
        val base = if (card.base.length >= 3 && read.base.length >= 3) ratio(read.base, card.base) * 0.93f else 0f
        return maxOf(full, base)
    }

    private fun ratio(a: String, b: String): Float {
        val longest = maxOf(a.length, b.length)
        if (longest == 0) return 0f
        if (kotlin.math.abs(a.length - b.length) > longest * 0.5f) return 0f
        return 1f - Matching.levenshtein(a, b).toFloat() / longest
    }

    companion object {
        private val marks = Regex("\\p{M}+")

        /** Minúsculas, sin tildes ni signos, y con las letras que más se confunden igualadas. */
        fun normalize(s: String): String =
            marks.replace(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD), "")
                .filter { it.isLetterOrDigit() }
                .replace('0', 'o').replace('1', 'l').replace('i', 'l')
    }
}
