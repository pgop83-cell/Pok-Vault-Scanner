package com.pokevault.scanner

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pokevault.core.CardHints
import com.pokevault.core.CardKind
import com.pokevault.core.HintAccumulator
import com.pokevault.core.Matching
import com.pokevault.core.OcrParser
import com.pokevault.core.Price
import com.pokevault.core.Pricing
import com.pokevault.core.TcgBrief
import com.pokevault.core.TcgCard
import com.pokevault.core.Variant
import com.pokevault.scanner.data.AppDatabase
import com.pokevault.scanner.data.Backup
import com.pokevault.scanner.data.CardEntity
import com.pokevault.scanner.net.TcgdexClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

/** Estado de la ventana de resultado del escáner. */
sealed interface ScanState {
    data object Idle : ScanState
    data class Searching(val hints: CardHints) : ScanState
    data class Candidates(val hints: CardHints, val briefs: List<TcgBrief>, val message: String) : ScanState
    data class Selected(
        val hints: CardHints,
        val card: TcgCard,
        val variant: Variant,
        val price: Price?,
        val others: List<TcgBrief>,
    ) : ScanState
    data class NotFound(val hints: CardHints, val message: String) : ScanState
}

/** Datos para la animación de celebración al guardar una carta. */
data class Celebration(val name: String, val imageUrl: String?, val priceEur: Double, val repeated: Int, val dexId: Int? = null)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val dao = AppDatabase.get(app).cards()
    private val api = TcgdexClient()
    private val prefs = app.getSharedPreferences("pokevault", Context.MODE_PRIVATE)

    val cards: StateFlow<List<CardEntity>> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _scan = MutableStateFlow<ScanState>(ScanState.Idle)
    val scan: StateFlow<ScanState> = _scan.asStateFlow()

    private val _live = MutableStateFlow(CardHints())
    val live: StateFlow<CardHints> = _live.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private val _celebrate = MutableStateFlow<Celebration?>(null)
    val celebrate: StateFlow<Celebration?> = _celebrate.asStateFlow()
    fun endCelebration() { _celebrate.value = null }

    private val _busy = MutableStateFlow<String?>(null)
    /** Mensaje de una tarea larga en curso (p. ej. actualizar precios), o null. */
    val busy: StateFlow<String?> = _busy.asStateFlow()

    private val accumulator = HintAccumulator()

    init {
        // Cartas guardadas sin imagen (p. ej. con una versión anterior): buscarles carátula.
        fillMissingCovers()
    }

    var autoScan: Boolean
        get() = prefs.getBoolean("autoScan", true)
        set(v) { prefs.edit().putBoolean("autoScan", v).apply() }

    var sound: Boolean
        get() = prefs.getBoolean("sound", true)
        set(v) { prefs.edit().putBoolean("sound", v).apply() }

    /** Orden de idiomas para buscar: "es" primero o "en" primero. */
    var spanishFirst: Boolean
        get() = prefs.getBoolean("spanishFirst", true)
        set(v) { prefs.edit().putBoolean("spanishFirst", v).apply() }

    private val langs: List<String> get() = if (spanishFirst) listOf("es", "en") else listOf("en", "es")

    fun clearToast() { _toast.value = null }

    /** El analizador está en pausa mientras se muestra un resultado. */
    fun isScannerPaused(): Boolean = _scan.value !is ScanState.Idle

    /** Llega una lectura de un fotograma. */
    fun onHints(h: CardHints) {
        if (isScannerPaused()) return
        accumulator.add(h)
        _live.value = accumulator.current()
        if (autoScan && accumulator.isReady()) {
            identify(accumulator.current())
        }
    }

    /** Botón "Capturar": busca con lo que se haya leído hasta ahora. */
    fun captureNow() {
        val h = accumulator.current()
        if (h.name == null && h.number == null) {
            _toast.value = "Aún no leo la carta. Acércala un poco y que no tenga reflejos."
            return
        }
        identify(h)
    }

    fun manualSearch(name: String, number: String) {
        val parsedNum = OcrParser.findNumber(listOf(com.pokevault.core.OcrLine(number)))
        val h = CardHints(
            name = name.trim().ifEmpty { null },
            number = parsedNum?.first ?: number.trim().takeIf { it.isNotEmpty() }?.let { OcrParser.normalizeNumber(it) },
            total = parsedNum?.second,
        )
        if (h.name == null) {
            _toast.value = "Escribe el nombre de la carta"
            return
        }
        identify(h)
    }

    fun closeResult() {
        accumulator.reset()
        _live.value = CardHints()
        _scan.value = ScanState.Idle
    }

    private fun identify(h: CardHints) {
        _scan.value = ScanState.Searching(h)
        viewModelScope.launch {
            try {
                _scan.value = runIdentify(h)
            } catch (e: Exception) {
                _scan.value = ScanState.NotFound(h, "No hay conexión con la base de cartas. Revisa el wifi y vuelve a intentarlo.")
            }
        }
    }

    private suspend fun runIdentify(h: CardHints): ScanState {
        val name = h.name ?: return ScanState.NotFound(h, "No he podido leer el nombre. Prueba a buscarla a mano.")
        val base = OcrParser.baseName(name).ifEmpty { name }
        var lastBriefs: List<TcgBrief> = emptyList()
        var lastLang = langs.first()

        for (lang in langs) {
            var briefs = api.search(base, lang)
            if (briefs.isEmpty() && base.length >= 6) {
                // Nombre mal leído: probar con el principio del nombre.
                briefs = api.search(base.take(5), lang)
            }
            if (briefs.isEmpty()) continue

            // 1) Coincidencia por número: identifica la carta exacta.
            val byNumber = Matching.filterByNumber(briefs, h.number)
            if (byNumber.isNotEmpty()) {
                val details = byNumber.take(8).mapNotNull { runCatching { api.card(it.id, lang) }.getOrNull() }
                val exact = details.filter { Matching.totalMatches(it, h.total) }
                val best = Matching.rank(exact.ifEmpty { details }, h).firstOrNull()
                if (best != null) {
                    val others = sortBriefs(briefs, h).filter { it.id != best.id }.take(30)
                    return selected(h, best, others)
                }
            }
            if (lastBriefs.isEmpty()) {
                lastBriefs = briefs
                lastLang = lang
            }
            // Si no tenemos número, no hace falta probar el otro idioma.
            if (h.number == null) break
        }

        if (lastBriefs.isEmpty()) {
            return ScanState.NotFound(h, "No encuentro \"$name\". Comprueba el nombre o búscala a mano.")
        }
        val sorted = sortBriefs(lastBriefs, h).take(40)
        // Una sola candidata: elegirla directamente.
        if (sorted.size == 1) {
            api.card(sorted.first().id, lastLang)?.let { return selected(h, it, emptyList()) }
        }
        val msg = if (h.number != null) {
            "No encuentro el número ${h.number}. Toca tu carta en la lista:"
        } else {
            "He encontrado ${sorted.size} cartas de \"$name\". Toca la tuya:"
        }
        return ScanState.Candidates(h, sorted, msg).also { pendingLang = lastLang }
    }

    private var pendingLang = "es"

    /** Primero los nombres que coinciden exactamente y las colecciones más recientes. */
    private fun sortBriefs(briefs: List<TcgBrief>, h: CardHints): List<TcgBrief> {
        val wanted = h.name?.lowercase()
        val indexed = briefs.withIndex()
        return indexed.sortedWith(
            compareByDescending<IndexedValue<TcgBrief>> { wanted != null && it.value.name.lowercase() == wanted }
                .thenBy { if (wanted == null) 0 else Matching.levenshtein(it.value.name.lowercase(), wanted) }
                .thenByDescending { it.index } // TCGdex ordena de más antigua a más nueva
        ).map { it.value }
    }

    private fun selected(h: CardHints, card: TcgCard, others: List<TcgBrief>): ScanState.Selected {
        val v = Pricing.defaultVariant(card)
        return ScanState.Selected(h, card, v, Pricing.priceFor(card, v), others)
    }

    /** El usuario toca una candidata de la lista. */
    fun pick(brief: TcgBrief) {
        val current = _scan.value
        val h = when (current) {
            is ScanState.Candidates -> current.hints
            is ScanState.Selected -> current.hints
            else -> CardHints()
        }
        val others = when (current) {
            is ScanState.Candidates -> current.briefs
            is ScanState.Selected -> current.others + listOfNotNull(
                TcgBrief(current.card.id, current.card.localId, current.card.name, current.card.image)
            )
            else -> emptyList()
        }.filter { it.id != brief.id }
        val lang = (current as? ScanState.Selected)?.card?.lang ?: pendingLang
        _scan.value = ScanState.Searching(h)
        viewModelScope.launch {
            val card = runCatching { api.card(brief.id, lang) }.getOrNull()
            _scan.value = if (card != null) {
                selected(h, card, others)
            } else {
                ScanState.NotFound(h, "No he podido cargar esa carta. Inténtalo otra vez.")
            }
        }
    }

    fun chooseVariant(v: Variant) {
        val s = _scan.value as? ScanState.Selected ?: return
        _scan.value = s.copy(variant = v, price = Pricing.priceFor(s.card, v))
    }

    /** Guarda la carta elegida. Si ya estaba en el álbum con la misma variante, suma una más. */
    fun saveSelected(qty: Int) {
        val s = _scan.value as? ScanState.Selected ?: return
        viewModelScope.launch {
            val existing = dao.findSame(s.card.id, s.variant.name)
            if (existing != null) {
                dao.update(existing.copy(qty = existing.qty + qty))
                _celebrate.value = Celebration(s.card.name, existing.imageUrl, existing.priceEur, existing.qty + qty, s.card.dexId)
            } else {
                val cover = s.card.image ?: coverFromOtherLang(s.card) ?: findCover(s.card.name, s.card.localId)
                dao.insert(entityFrom(s.card, s.variant, s.price, qty).copy(imageUrl = cover))
                _celebrate.value = Celebration(s.card.name, cover, s.price?.eur ?: 0.0, 0, s.card.dexId)
            }
            playChime()
            closeResult()
        }
    }

    private fun entityFrom(card: TcgCard, variant: Variant, price: Price?, qty: Int) = CardEntity(
        id = UUID.randomUUID().toString(),
        tcgId = card.id,
        lang = card.lang,
        name = card.name,
        kind = card.category.name,
        hp = card.hp ?: 0,
        types = card.types.joinToString(","),
        rarity = card.rarity ?: "",
        setName = card.setName,
        number = card.printedNumber,
        variant = variant.name,
        qty = qty.coerceAtLeast(1),
        priceEur = price?.eur ?: 0.0,
        priceSource = price?.source ?: "Sin precio",
        priceApprox = price?.approximate ?: true,
        priceUpdatedAt = System.currentTimeMillis(),
        imageUrl = card.image,
        favorite = false,
        createdAt = System.currentTimeMillis(),
        dexId = card.dexId,
    )

    /** Guarda una carta escrita a mano, sin datos de TCGdex. */
    fun saveManual(name: String, priceEur: Double, qty: Int) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val cover = findCover(name.trim(), null)
            dao.insert(
                CardEntity(
                    id = UUID.randomUUID().toString(), tcgId = null, lang = "es", name = name.trim(),
                    kind = CardKind.POKEMON.name, hp = 0, types = "", rarity = "", setName = "", number = "",
                    variant = Variant.NORMAL.name, qty = qty.coerceAtLeast(1), priceEur = priceEur,
                    priceSource = "Puesto a mano", priceApprox = true, priceUpdatedAt = System.currentTimeMillis(),
                    imageUrl = cover, favorite = false, createdAt = System.currentTimeMillis(),
                )
            )
            _celebrate.value = Celebration(name.trim(), cover, priceEur, 0)
            playChime()
            closeResult()
        }
    }

    // ---------- Álbum ----------

    fun toggleFavorite(c: CardEntity) = viewModelScope.launch { dao.update(c.copy(favorite = !c.favorite)) }

    fun changeQty(c: CardEntity, delta: Int) = viewModelScope.launch {
        val q = (c.qty + delta).coerceAtLeast(1)
        dao.update(c.copy(qty = q))
    }

    fun setPrice(c: CardEntity, eur: Double) = viewModelScope.launch {
        dao.update(c.copy(priceEur = eur, priceSource = "Puesto a mano", priceApprox = true, priceUpdatedAt = System.currentTimeMillis()))
    }

    fun delete(c: CardEntity) = viewModelScope.launch { dao.delete(c) }

    fun deleteAll() = viewModelScope.launch {
        dao.deleteAll()
        _toast.value = "Álbum vaciado"
    }

    /** Vuelve a consultar el precio de una carta (o de todas si [only] es null). */
    fun refreshPrices(only: CardEntity? = null) {
        if (_busy.value != null) return
        viewModelScope.launch {
            val list = only?.let { listOf(it) } ?: dao.getAll()
            var ok = 0
            list.filter { it.tcgId != null }.forEachIndexed { i, c ->
                _busy.value = "Actualizando precios ${i + 1}/${list.size}..."
                val card = runCatching { api.card(c.tcgId!!, c.lang) }.getOrNull() ?: return@forEachIndexed
                val v = runCatching { Variant.valueOf(c.variant) }.getOrDefault(Variant.NORMAL)
                val p = Pricing.priceFor(card, v) ?: return@forEachIndexed
                val fresh = dao.byId(c.id) ?: return@forEachIndexed
                dao.update(fresh.copy(priceEur = p.eur, priceSource = p.source, priceApprox = p.approximate, priceUpdatedAt = System.currentTimeMillis()))
                ok++
            }
            _busy.value = null
            _toast.value = if (ok == 0) "No se pudo actualizar ningún precio (¿sin conexión?)" else "Precios actualizados: $ok"
            if (only == null) fillMissingCovers()
        }
    }

    // ---------- Copias de seguridad ----------

    fun exportTo(uri: Uri) = viewModelScope.launch {
        val ctx = getApplication<Application>()
        val ok = runCatching {
            val json = Backup.export(dao.getAll())
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        }.isSuccess
        _toast.value = if (ok) "Copia guardada" else "No se pudo guardar la copia"
    }

    fun importFrom(uri: Uri) = viewModelScope.launch {
        val ctx = getApplication<Application>()
        val result = runCatching {
            val text = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            val existing = dao.getAll().map { it.id }.toSet()
            val incoming = Backup.import(text)
            var added = 0
            incoming.forEach { if (it.id !in existing) { dao.insert(it); added++ } }
            added to (incoming.size - added)
        }
        _toast.value = result.fold(
            onSuccess = { (added, skipped) -> "Cartas añadidas: $added" + if (skipped > 0) " (ya estaban: $skipped)" else "" },
            onFailure = { "El archivo no es una copia válida de PokéVault" }
        )
        if (result.isSuccess) fillMissingCovers()
    }

    // ---------- Carátulas ----------

    /** La misma carta en el otro idioma suele tener imagen aunque esta no la tenga. */
    private suspend fun coverFromOtherLang(card: TcgCard): String? {
        val other = if (card.lang == "es") "en" else "es"
        return runCatching { api.card(card.id, other)?.image }.getOrNull()
    }

    /**
     * Busca la imagen oficial de una carta por nombre (y número si se conoce).
     * Solo devuelve una imagen si el nombre coincide, para no poner la carta equivocada.
     */
    private suspend fun findCover(name: String, number: String?): String? {
        val base = OcrParser.baseName(name).ifEmpty { name }
        val wanted = name.lowercase()
        val num = number?.substringBefore("/")?.takeIf { it.isNotBlank() }?.let { OcrParser.normalizeNumber(it) }
        for (lang in listOf("en", "es")) {
            val briefs = runCatching { api.search(base, lang) }.getOrDefault(emptyList()).filter { it.image != null }
            if (briefs.isEmpty()) continue
            val byNumber = num?.let { n -> briefs.filter { OcrParser.normalizeNumber(it.localId) == n } }.orEmpty()
            val pick = byNumber.firstOrNull { it.name.lowercase() == wanted }
                ?: byNumber.firstOrNull()
                ?: briefs.lastOrNull { it.name.lowercase() == wanted } // la más reciente con ese nombre
                ?: briefs.lastOrNull { it.name.lowercase().startsWith(base.lowercase()) }
            if (pick?.image != null) return pick.image
        }
        return null
    }

    /** Pone carátula a las cartas del álbum que no tienen. */
    fun fillMissingCovers() {
        viewModelScope.launch {
            val missing = dao.getAll().filter { it.imageUrl == null }
            if (missing.isEmpty()) return@launch
            var found = 0
            missing.take(100).forEach { c ->
                val img = if (c.tcgId != null) {
                    runCatching { api.card(c.tcgId, "en")?.image ?: api.card(c.tcgId, "es")?.image }.getOrNull()
                } else null
                val cover = img ?: findCover(c.name, c.number.ifBlank { null })
                if (cover != null) {
                    dao.byId(c.id)?.let { fresh -> dao.update(fresh.copy(imageUrl = cover)) }
                    found++
                }
            }
            if (found > 0) _toast.value = "Carátulas añadidas: $found"
        }
    }

    /** Busca carátula para una carta concreta (botón de la ficha). */
    fun findCoverFor(c: CardEntity) {
        viewModelScope.launch {
            val img = c.tcgId?.let { id -> runCatching { api.card(id, "en")?.image ?: api.card(id, "es")?.image }.getOrNull() }
                ?: findCover(c.name, c.number.ifBlank { null })
            if (img != null) {
                dao.byId(c.id)?.let { dao.update(it.copy(imageUrl = img)) }
                _toast.value = "¡Carátula encontrada!"
            } else {
                _toast.value = "No he encontrado una imagen de ${c.name}"
            }
        }
    }

    // ---------- Sonido ----------

    private fun playChime() {
        if (!sound) return
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 70)
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 300)
            viewModelScope.launch {
                kotlinx.coroutines.delay(500)
                tg.release()
            }
        }
    }
}
