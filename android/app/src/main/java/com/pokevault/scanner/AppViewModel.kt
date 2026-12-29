package com.pokevault.scanner

import android.app.Application
import android.content.Context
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
import com.pokevault.core.Prize
import com.pokevault.core.RewardState
import com.pokevault.core.StarSource
import com.pokevault.core.TcgBrief
import com.pokevault.core.TcgCard
import com.pokevault.core.Variant
import com.pokevault.core.World
import com.pokevault.scanner.data.AppDatabase
import com.pokevault.scanner.data.Backup
import com.pokevault.scanner.data.CardEntity
import com.pokevault.scanner.data.RewardStore
import com.pokevault.scanner.data.ValueSnapshot
import com.pokevault.scanner.data.WishEntity
import com.pokevault.scanner.data.badgesOf
import com.pokevault.scanner.net.SetDetail
import com.pokevault.scanner.net.SetInfo
import com.pokevault.scanner.net.TcgdexClient
import com.pokevault.scanner.ui.PetBridge
import com.pokevault.scanner.ui.Sfx
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import android.graphics.drawable.BitmapDrawable
import android.os.SystemClock
import coil.imageLoader
import coil.request.ImageRequest
import com.pokevault.core.Catalog
import com.pokevault.core.CatalogCard
import com.pokevault.core.CatalogMatch
import com.pokevault.core.Pixels
import com.pokevault.core.VisualMatch
import com.pokevault.scanner.data.CatalogStore
import com.pokevault.scanner.scan.CardTextAnalyzer
import com.pokevault.scanner.scan.toPixels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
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
data class Celebration(
    val name: String, val imageUrl: String?, val priceEur: Double, val repeated: Int, val dexId: Int? = null,
    /** Estrellas de premio ganadas con esta carta. */
    val stars: Int = 0,
)

/** Aviso de "+N estrellas" que sube por la pantalla. [id] distingue dos avisos iguales seguidos. */
data class StarGain(val stars: Int, val id: Long)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val dao = AppDatabase.get(app).cards()
    private val extra = AppDatabase.get(app).extra()
    private val api = TcgdexClient()
    private val prefs = app.getSharedPreferences("pokevault", Context.MODE_PRIVATE)

    val cards: StateFlow<List<CardEntity>> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val wishlist: StateFlow<List<WishEntity>> =
        extra.observeWishlist().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val history: StateFlow<List<ValueSnapshot>> =
        extra.observeHistory().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _sets = MutableStateFlow<List<SetInfo>?>(null)
    /** Colecciones de TCGdex; null mientras cargan. */
    val sets: StateFlow<List<SetInfo>?> = _sets.asStateFlow()

    private val _setsError = MutableStateFlow(false)
    val setsError: StateFlow<Boolean> = _setsError.asStateFlow()

    private val _setDetail = MutableStateFlow<SetDetail?>(null)
    val setDetail: StateFlow<SetDetail?> = _setDetail.asStateFlow()

    private val _scan = MutableStateFlow<ScanState>(ScanState.Idle)
    val scan: StateFlow<ScanState> = _scan.asStateFlow()

    private val _live = MutableStateFlow(CardHints())
    val live: StateFlow<CardHints> = _live.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private val _celebrate = MutableStateFlow<Celebration?>(null)
    val celebrate: StateFlow<Celebration?> = _celebrate.asStateFlow()
    fun endCelebration() { _celebrate.value = null }

    // ---------- Premios ----------

    private val rewardStore = RewardStore(app)
    private val _rewards = MutableStateFlow(rewardStore.load())
    /** Estrellas, baúles por abrir, pegatinas y mundos. */
    val rewards: StateFlow<RewardState> = _rewards.asStateFlow()

    private val _starGain = MutableStateFlow<StarGain?>(null)
    val starGain: StateFlow<StarGain?> = _starGain.asStateFlow()

    fun today(): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())

    private fun setRewards(s: RewardState) {
        if (s == _rewards.value) return
        _rewards.value = s
        rewardStore.save(s)
    }

    /** Suma estrellas y devuelve cuántas han sido (0 si ya se llegó al tope de hoy). */
    private fun earn(source: StarSource, announce: Boolean = true): Int {
        val before = _rewards.value
        val after = before.earn(source, today())
        val gain = (after.chests - before.chests) * RewardState.STARS_PER_CHEST + after.stars - before.stars
        setRewards(after)
        if (gain > 0 && announce) {
            _starGain.value = StarGain(gain, System.nanoTime())
            Sfx.play("star")
        }
        return gain
    }

    /** Recoge el regalo del día (un baúl). */
    fun claimGift() = setRewards(_rewards.value.claimGift(today()))

    /** Abre un baúl; el premio queda guardado en ese momento. */
    fun openChest(): Prize? {
        val (next, prize) = _rewards.value.open() ?: return null
        setRewards(next)
        return prize
    }

    /** Ha explotado un globo. */
    fun popBalloon() { earn(StarSource.BALLOON) }

    /** Hay que llamarla una vez por partida terminada contra otro niño. */
    fun duelFinished(won: Boolean) { earn(if (won) StarSource.DUEL_WON else StarSource.DUEL_PLAYED) }

    fun chooseWorld(w: World) = setRewards(_rewards.value.chooseWorld(w))

    private val _busy = MutableStateFlow<String?>(null)
    /** Mensaje de una tarea larga en curso (p. ej. actualizar precios), o null. */
    val busy: StateFlow<String?> = _busy.asStateFlow()

    private val accumulator = HintAccumulator()

    // ---------- Catálogo ----------

    private val catalogStore = CatalogStore(app, api)
    @Volatile private var catalog: Catalog? = null
    private var catalogJob: Job? = null

    /** La última foto de la carta que ha visto la cámara. La pone la pantalla del escáner. */
    var cardPhoto: () -> Pixels? = { null }

    /** Carga la lista de cartas guardada y, si falta o es antigua, la descarga. */
    fun prepareCatalog() {
        if (catalogJob?.isActive == true) return
        catalogJob = viewModelScope.launch {
            if (catalog == null) catalog = catalogStore.load(langs)
            if (catalog == null || catalogStore.isOld) {
                if (runCatching { catalogStore.download() }.isSuccess) catalog = catalogStore.load(langs) ?: catalog
            }
        }
    }

    /** Cuándo se empezó a leer la carta que hay delante. */
    private var readingSince = 0L
    private var emptyFrames = 0

    /** La búsqueda en curso viene de la cámara, no de un nombre escrito a mano. */
    private var fromCamera = false

    init {
        // Cartas guardadas sin imagen (p. ej. con una versión anterior): buscarles carátula.
        fillMissingCovers()
        // Las insignias conseguidas (también las de antes de que hubiera premios) dan un baúl cada una.
        viewModelScope.launch {
            cards.collect { list -> setRewards(_rewards.value.unlockBadges(badgesOf(list).filter { it.unlocked }.map { it.id }.toSet())) }
        }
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
        set(v) { prefs.edit().putBoolean("spanishFirst", v).apply(); catalog = null }

    private val langs: List<String> get() = if (spanishFirst) listOf("es", "en") else listOf("en", "es")

    fun clearToast() { _toast.value = null }

    /** El analizador está en pausa mientras se muestra un resultado. */
    fun isScannerPaused(): Boolean = _scan.value !is ScanState.Idle

    /** Llega una lectura de un fotograma (también las vacías). Viene del hilo de la cámara. */
    fun onHints(h: CardHints) {
        // La comparación con el catálogo se hace aquí, fuera del hilo de la pantalla.
        val match: CatalogMatch?
        val current: CardHints
        synchronized(accumulator) {
            if (isScannerPaused()) return
            accumulator.add(h)
            val now = SystemClock.elapsedRealtime()
            emptyFrames = if (h.isEmpty) emptyFrames + 1 else 0
            if (emptyFrames >= 3) { accumulator.reset(); readingSince = 0L }
            else if (!h.isEmpty && readingSince == 0L) readingSince = now
            current = accumulator.current()
            match = if (h.isEmpty) null else catalog?.match(accumulator)
        }
        viewModelScope.launch {
            if (isScannerPaused()) return@launch
            _live.value = match?.candidates?.firstOrNull()?.let { current.copy(name = it.brief.name) } ?: current
            if (!autoScan || h.isEmpty) return@launch
            val waited = SystemClock.elapsedRealtime() - readingSince
            when {
                match?.sure != null -> choose(current, match, compare = false)
                // El número no se deja leer: comparar el dibujo con las que se llaman así.
                match != null && match.candidates.isNotEmpty() && waited > 3500 -> choose(current, match, compare = true)
                catalog == null && synchronized(accumulator) { accumulator.isReady() } -> identify(current, camera = true)
            }
        }
    }

    /** Botón "Capturar": busca con lo que se haya leído hasta ahora. */
    fun captureNow() {
        if (isScannerPaused()) return
        val (h, match) = synchronized(accumulator) { accumulator.current() to catalog?.match(accumulator) }
        if (match != null && match.candidates.isNotEmpty()) {
            choose(h, match, compare = match.sure == null)
        } else if (h.name == null) {
            _toast.value = "Aún no leo la carta. Ponla dentro del marco y que no tenga reflejos."
        } else {
            identify(h, camera = true)
        }
    }

    /** Muestra la carta reconocida con el catálogo o, si hay dudas, la que más se parece a la foto. */
    private fun choose(h: CardHints, match: CatalogMatch, compare: Boolean) {
        val cat = catalog ?: return
        fromCamera = true
        val hints = h.copy(name = match.candidates.firstOrNull()?.brief?.name ?: h.name)
        _scan.value = ScanState.Searching(hints)
        viewModelScope.launch {
            val photo = if (compare) withContext(Dispatchers.Default) { cardPhoto() } else null
            val looks = if (photo != null) compareArt(cat, match.candidates, photo) else null
            val ordered = looks?.ordered ?: match.candidates
            val pick = match.sure ?: looks?.winner
            val briefs = ordered.map { it.brief.copy(image = cat.imageOf(it)) }
            pendingLang = ordered.firstOrNull()?.lang ?: langs.first()
            pickLang = ordered.associate { it.brief.id to it.lang }
            _scan.value = if (pick != null) {
                val card = runCatching { api.card(pick.brief.id, pick.lang) }.getOrNull()
                if (card != null) selected(hints, card, briefs.filter { it.id != card.id }.take(40))
                else ScanState.NotFound(hints, "He reconocido a ${pick.brief.name}, pero no hay conexión. Revisa el wifi y vuelve a intentarlo.")
            } else {
                ScanState.Candidates(hints, briefs.take(40), "Creo que es una de estas. ¡Toca la tuya!")
            }
        }
    }

    private class Looks(val ordered: List<CatalogCard>, val winner: CatalogCard?)

    /** Ordena las candidatas por parecido con la foto. Hay ganadora si destaca con claridad. */
    private suspend fun compareArt(cat: Catalog, cards: List<CatalogCard>, photo: Pixels): Looks {
        val ctx = getApplication<Application>()
        val shot = withContext(Dispatchers.Default) { VisualMatch.photo(photo, CardTextAnalyzer.CARD_FRACTION) }
        val gate = Semaphore(8)
        val scores = ConcurrentHashMap<String, Float>()
        val pool = cards.take(120)
        // Con mala conexión se compara lo que haya dado tiempo a bajar.
        withTimeoutOrNull(7000) {
            pool.map { c ->
                launch(Dispatchers.Default) {
                    gate.withPermit {
                        val url = TcgdexClient.smallImage(cat.imageOf(c)) ?: return@withPermit
                        val req = ImageRequest.Builder(ctx).data(url).allowHardware(false).build()
                        val bmp = (ctx.imageLoader.execute(req).drawable as? BitmapDrawable)?.bitmap ?: return@withPermit
                        scores[c.brief.id] = VisualMatch.score(shot, VisualMatch.reference(bmp.toPixels()))
                    }
                }
            }.joinAll()
        }
        val ordered = cards.sortedByDescending { scores[it.brief.id] ?: -1f }
        val ranked = ordered.mapNotNull { scores[it.brief.id] }
        // Solo se decide si se han comparado todas las que tienen imagen: una sin bajar podría ser la buena.
        val complete = cards.all { scores.containsKey(it.brief.id) || cat.imageOf(it) == null }
        val clear = complete && VisualMatch.isClear(ranked)
        return Looks(ordered, ordered.firstOrNull().takeIf { clear })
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
        identify(h, camera = false)
    }

    fun closeResult() {
        synchronized(accumulator) { accumulator.reset(); readingSince = 0L; emptyFrames = 0 }
        _live.value = CardHints()
        _scan.value = ScanState.Idle
    }

    private fun identify(h: CardHints, camera: Boolean) {
        fromCamera = camera
        pickLang = emptyMap()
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
        // Sin número pero con los PS leídos: mirar el detalle de las primeras candidatas y quedarse
        // con la más reciente que coincide en PS. Se muestra ya elegida; las demás quedan en
        // "otras versiones" por si no es esa. Así solo sale la lista cuando de verdad hay dudas.
        if (h.hp != null) {
            val wanted = h.name?.lowercase()
            val pool = sorted.filter { wanted != null && it.name.lowercase() == wanted }.ifEmpty { sorted }.take(12)
            val details = coroutineScope {
                pool.map { b -> async { runCatching { api.card(b.id, lastLang) }.getOrNull() } }.awaitAll()
            }.filterNotNull()
            val best = Matching.rank(details.filter { it.hp == h.hp }, h).firstOrNull()
            if (best != null) {
                return selected(h, best, sorted.filter { it.id != best.id }.take(30))
            }
        }
        val msg = if (h.number != null) {
            "No encuentro el número ${h.number}. Toca tu carta en la lista:"
        } else {
            "He encontrado ${sorted.size} cartas de \"$name\". Toca la tuya:"
        }
        return ScanState.Candidates(h, sorted, msg).also { pendingLang = lastLang }
    }

    private var pendingLang = "es"

    /** Idioma de cada candidata del catálogo, que puede mezclar los dos. */
    private var pickLang: Map<String, String> = emptyMap()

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
        val lang = pickLang[brief.id] ?: (current as? ScanState.Selected)?.card?.lang ?: pendingLang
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
        val scanned = fromCamera
        viewModelScope.launch {
            val existing = dao.findSame(s.card.id, s.variant.name)
            if (existing != null) {
                dao.update(existing.copy(qty = existing.qty + qty, scanned = existing.scanned || scanned))
                val stars = if (scanned) earn(StarSource.REPEATED_CARD, announce = false) else 0
                _celebrate.value = Celebration(s.card.name, existing.imageUrl, existing.priceEur, existing.qty + qty, s.card.dexId, stars)
            } else {
                val cover = s.card.image ?: coverFromOtherLang(s.card) ?: findCover(s.card.name, s.card.localId)
                dao.insert(entityFrom(s.card, s.variant, s.price, qty).copy(imageUrl = cover, scanned = scanned))
                val stars = if (scanned) earn(StarSource.NEW_CARD, announce = false) else 0
                _celebrate.value = Celebration(s.card.name, cover, s.price?.eur ?: 0.0, 0, s.card.dexId, stars)
            }
            extra.removeWish(s.card.id)
            snapshotValue()
            PetBridge.cardSaved(getApplication(), s.card.name)
            Sfx.play("saved")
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
            Sfx.play("saved")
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
            snapshotValue()
            if (only == null) fillMissingCovers()
        }
    }

    // ---------- Colecciones ----------

    private var setsLang = "es"

    fun loadSets(force: Boolean = false) {
        if (_sets.value != null && !force) return
        _setsError.value = false
        viewModelScope.launch {
            var list: List<SetInfo> = emptyList()
            for (lang in langs) {
                list = runCatching { api.sets(lang) }.getOrDefault(emptyList())
                if (list.isNotEmpty()) { setsLang = lang; break }
            }
            if (list.isEmpty()) _setsError.value = true else _sets.value = list
        }
    }

    fun openSet(id: String?) {
        _setDetail.value = null
        if (id == null) return
        viewModelScope.launch {
            _setDetail.value = runCatching { api.set(id, setsLang) }.getOrNull()
                ?: runCatching { api.set(id, if (setsLang == "es") "en" else "es") }.getOrNull()
            if (_setDetail.value == null) _toast.value = "No se pudo abrir la colección (¿sin conexión?)"
        }
    }

    /** Id de colección a partir del id de carta ("sv03.5-025" -> "sv03.5"). */
    fun setIdOf(tcgId: String): String = tcgId.substringBeforeLast('-')

    /** Añade al baúl una carta tocada en una colección. */
    fun addFromSet(brief: TcgBrief) {
        viewModelScope.launch {
            val lang = setsLang
            val card = runCatching { api.card(brief.id, lang) }.getOrNull()
            if (card == null) {
                _toast.value = "No se pudo cargar la carta (¿sin conexión?)"
                return@launch
            }
            val v = Pricing.defaultVariant(card)
            val price = Pricing.priceFor(card, v)
            val existing = dao.findSame(card.id, v.name)
            if (existing != null) {
                dao.update(existing.copy(qty = existing.qty + 1))
                _celebrate.value = Celebration(card.name, existing.imageUrl, existing.priceEur, existing.qty + 1, card.dexId)
            } else {
                val cover = card.image ?: coverFromOtherLang(card) ?: brief.image
                dao.insert(entityFrom(card, v, price, 1).copy(imageUrl = cover))
                _celebrate.value = Celebration(card.name, cover, price?.eur ?: 0.0, 0, card.dexId)
            }
            extra.removeWish(card.id)
            snapshotValue()
            Sfx.play("saved")
        }
    }

    fun toggleWish(brief: TcgBrief, setName: String) {
        viewModelScope.launch {
            if (wishlist.value.any { it.tcgId == brief.id }) {
                extra.removeWish(brief.id)
                _toast.value = "Quitada de tu lista de deseos"
            } else {
                extra.addWish(
                    WishEntity(
                        tcgId = brief.id, lang = setsLang, name = brief.name, imageUrl = brief.image,
                        setName = setName, number = brief.localId, addedAt = System.currentTimeMillis()
                    )
                )
                _toast.value = "💝 ¡${brief.name} añadida a tu lista de deseos!"
            }
        }
    }

    fun removeWish(w: WishEntity) = viewModelScope.launch { extra.removeWish(w.tcgId) }

    /** Guarda el valor del baúl de hoy para la gráfica. */
    private suspend fun snapshotValue() {
        val all = dao.getAll()
        val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        extra.putSnapshot(
            ValueSnapshot(day, Pricing.round2(all.sumOf { it.priceEur * it.qty }), all.sumOf { it.qty })
        )
    }

    // ---------- Copias de seguridad ----------

    fun exportTo(uri: Uri) = viewModelScope.launch {
        val ctx = getApplication<Application>()
        val ok = runCatching {
            val json = Backup.export(dao.getAll(), _rewards.value)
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
            // Antes que las cartas, para que las insignias de la copia no vuelvan a dar su baúl.
            Backup.importRewards(text)?.let { setRewards(_rewards.value.merge(it)) }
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
}
