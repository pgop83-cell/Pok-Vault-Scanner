package com.pokevault.scanner.net

import com.pokevault.core.CardKind
import com.pokevault.core.Matching
import com.pokevault.core.TcgBrief
import com.pokevault.core.TcgCard
import com.pokevault.core.Variant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Colección (expansión) de cartas. */
data class SetInfo(
    val id: String,
    val name: String,
    /** URL base del logo, sin extensión. */
    val logo: String?,
    val symbol: String?,
    val official: Int,
    val total: Int,
)

data class SetDetail(
    val info: SetInfo,
    val releaseDate: String?,
    val serieName: String?,
    val cards: List<TcgBrief>,
)

/**
 * Cliente de la API gratuita de TCGdex (https://tcgdex.dev). No necesita clave.
 * Trae nombres en español e inglés y precios de Cardmarket en euros.
 */
class TcgdexClient {

    private val base = "https://api.tcgdex.net/v2"

    private fun get(url: String, readTimeout: Int = 10000): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8000
            conn.readTimeout = readTimeout
            conn.setRequestProperty("User-Agent", "PokeVault-Android")
            conn.setRequestProperty("Accept", "application/json")
            val code = conn.responseCode
            if (code == 404) return ""
            if (code !in 200..299) throw IOException("HTTP $code")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** Busca cartas cuyo nombre contiene [name]. */
    suspend fun search(name: String, lang: String): List<TcgBrief> = withContext(Dispatchers.IO) {
        parseBriefs(get("$base/$lang/cards?name=${enc(name)}"))
    }

    fun parseBriefs(body: String): List<TcgBrief> {
        if (body.isBlank() || !body.trimStart().startsWith("[")) return emptyList()
        val arr = JSONArray(body)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            TcgBrief(
                id = o.optString("id"),
                localId = o.opt("localId")?.toString() ?: "",
                name = o.optString("name"),
                image = o.optStringOrNull("image"),
            )
        }.filter { it.id.isNotEmpty() && !Matching.isDigitalOnly(it.id) }
    }

    /** Texto con la lista completa de cartas de un idioma (unos pocos MB). */
    suspend fun allCardsJson(lang: String): String = withContext(Dispatchers.IO) { get("$base/$lang/cards", readTimeout = 60000) }

    /** Todas las colecciones, de la más nueva a la más antigua. */
    suspend fun sets(lang: String): List<SetInfo> = withContext(Dispatchers.IO) {
        val body = get("$base/$lang/sets")
        if (body.isBlank() || !body.trimStart().startsWith("[")) return@withContext emptyList()
        val arr = JSONArray(body)
        (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { parseSetInfo(it) } }
            .filter { it.id.isNotEmpty() }
            .reversed()
    }

    /** Una colección con la lista de todas sus cartas. */
    suspend fun set(id: String, lang: String): SetDetail? = withContext(Dispatchers.IO) {
        val body = get("$base/$lang/sets/${enc(id)}")
        if (body.isBlank() || !body.trimStart().startsWith("{")) return@withContext null
        val o = JSONObject(body)
        val cardsArr = o.optJSONArray("cards") ?: JSONArray()
        val cards = (0 until cardsArr.length()).mapNotNull { i ->
            val c = cardsArr.optJSONObject(i) ?: return@mapNotNull null
            TcgBrief(
                id = c.optString("id"),
                localId = c.opt("localId")?.toString() ?: "",
                name = c.optString("name"),
                image = c.optStringOrNull("image"),
            )
        }
        SetDetail(
            info = parseSetInfo(o),
            releaseDate = o.optStringOrNull("releaseDate"),
            serieName = o.optJSONObject("serie")?.optStringOrNull("name"),
            cards = cards,
        )
    }

    private fun parseSetInfo(o: JSONObject): SetInfo {
        val count = o.optJSONObject("cardCount")
        return SetInfo(
            id = o.optString("id"),
            name = o.optString("name"),
            logo = o.optStringOrNull("logo"),
            symbol = o.optStringOrNull("symbol"),
            official = count?.optInt("official") ?: 0,
            total = count?.optInt("total") ?: 0,
        )
    }

    /** Detalle completo de una carta, con precios. */
    suspend fun card(id: String, lang: String): TcgCard? = withContext(Dispatchers.IO) {
        val body = get("$base/$lang/cards/${enc(id)}")
        if (body.isBlank() || !body.trimStart().startsWith("{")) return@withContext null
        parseCard(JSONObject(body), lang)
    }

    private fun parseCard(o: JSONObject, lang: String): TcgCard {
        val category = o.optString("category").lowercase()
        val kind = when {
            category.contains("trainer") || category.contains("entrenador") -> CardKind.TRAINER
            category.contains("energ") -> CardKind.ENERGY
            else -> CardKind.POKEMON
        }
        val set = o.optJSONObject("set") ?: JSONObject()
        val count = set.optJSONObject("cardCount")
        val variantsObj = o.optJSONObject("variants")
        val variants = buildSet {
            if (variantsObj == null) {
                add(Variant.NORMAL)
            } else {
                if (variantsObj.optBoolean("normal")) add(Variant.NORMAL)
                if (variantsObj.optBoolean("holo")) add(Variant.HOLO)
                if (variantsObj.optBoolean("reverse")) add(Variant.REVERSE)
                if (variantsObj.optBoolean("firstEdition")) add(Variant.FIRST_EDITION)
                if (isEmpty()) add(Variant.NORMAL)
            }
        }
        val pricing = o.optJSONObject("pricing")
        val cm = pricing?.optJSONObject("cardmarket")
        val cardmarket = mutableMapOf<String, Double>()
        cm?.keys()?.forEach { k ->
            val v = cm.opt(k)
            if (v is Number) cardmarket[k] = v.toDouble()
        }
        val tp = pricing?.optJSONObject("tcgplayer")
        val tcgplayer = mutableMapOf<String, Double>()
        tp?.keys()?.forEach { k ->
            val v = tp.optJSONObject(k)
            val market = v?.optDouble("marketPrice", Double.NaN) ?: Double.NaN
            if (!market.isNaN()) tcgplayer[k] = market
        }
        val types = o.optJSONArray("types")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
        return TcgCard(
            id = o.optString("id"),
            localId = o.opt("localId")?.toString() ?: "",
            name = o.optString("name"),
            image = o.optStringOrNull("image"),
            category = kind,
            hp = if (o.has("hp")) o.optInt("hp").takeIf { it > 0 } else null,
            types = types,
            rarity = o.optStringOrNull("rarity"),
            setId = set.optString("id"),
            setName = set.optString("name"),
            setOfficialCount = count?.optInt("official")?.takeIf { it > 0 },
            setTotalCount = count?.optInt("total")?.takeIf { it > 0 },
            variants = variants,
            cardmarket = cardmarket,
            cardmarketUpdated = cm?.optStringOrNull("updated"),
            tcgplayerMarket = tcgplayer,
            lang = lang,
            dexId = o.optJSONArray("dexId")?.optInt(0)?.takeIf { it > 0 },
        )
    }

    companion object {
        fun smallImage(base: String?): String? = base?.let { "$it/low.webp" }
        fun largeImage(base: String?): String? = base?.let { "$it/high.webp" }
    }
}

private fun JSONObject.optStringOrNull(key: String): String? =
    if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotBlank() } else null
