package com.pokevault.scanner.data

import com.pokevault.core.CardKind
import com.pokevault.core.RewardState
import com.pokevault.core.Variant
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Copias de seguridad en JSON.
 * Lee tanto las copias de esta app como las que exporta la versión web (v1.x).
 * Todo lo que entra se valida: una carta sin nombre se descarta en vez de romper el álbum.
 */
object Backup {
    const val FORMAT = "pokevault-android-1"

    fun export(cards: List<CardEntity>, rewards: RewardState = RewardState()): String {
        val arr = JSONArray()
        cards.forEach { c ->
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("tcgId", c.tcgId ?: JSONObject.NULL)
                    .put("lang", c.lang)
                    .put("name", c.name)
                    .put("kind", c.kind)
                    .put("hp", c.hp)
                    .put("types", c.types)
                    .put("rarity", c.rarity)
                    .put("setName", c.setName)
                    .put("number", c.number)
                    .put("variant", c.variant)
                    .put("qty", c.qty)
                    .put("priceEur", c.priceEur)
                    .put("priceSource", c.priceSource)
                    .put("priceApprox", c.priceApprox)
                    .put("priceUpdatedAt", c.priceUpdatedAt)
                    .put("imageUrl", c.imageUrl ?: JSONObject.NULL)
                    .put("favorite", c.favorite)
                    .put("createdAt", c.createdAt)
                    .put("scanned", c.scanned)
            )
        }
        return JSONObject()
            .put("app", "PokéVault Android")
            .put("format", FORMAT)
            .put("exportedAt", System.currentTimeMillis())
            .put("cards", arr)
            .put("rewards", JSONObject(rewards.toMap()))
            .toString(2)
    }

    /** Premios de la copia, o null si no los lleva (copias antiguas o de la web). */
    fun importRewards(text: String): RewardState? = runCatching {
        val o = JSONObject(text).getJSONObject("rewards")
        RewardState.fromMap(o.keys().asSequence().associateWith { o.optString(it) })
    }.getOrNull()

    fun import(text: String): List<CardEntity> {
        val trimmed = text.trim()
        val arr: JSONArray = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> JSONObject(trimmed).optJSONArray("cards") ?: throw IllegalArgumentException("Sin cartas")
            else -> throw IllegalArgumentException("No es JSON")
        }
        val now = System.currentTimeMillis()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optString("name").trim().take(80)
            if (name.isEmpty()) return@mapNotNull null
            val isWeb = !o.has("variant") && (o.has("priceMarket") || o.has("supertype"))
            if (isWeb) fromWeb(o, name, now) else fromAndroid(o, name, now)
        }
    }

    private fun fromAndroid(o: JSONObject, name: String, now: Long) = CardEntity(
        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
        tcgId = o.optString("tcgId").takeIf { it.isNotBlank() && it != "null" },
        lang = o.optString("lang", "es").take(5),
        name = name,
        kind = o.optString("kind").takeIf { k -> CardKind.entries.any { it.name == k } } ?: CardKind.POKEMON.name,
        hp = o.optInt("hp").coerceIn(0, 999),
        types = o.optString("types").take(80),
        rarity = o.optString("rarity").take(60),
        setName = o.optString("setName").take(80),
        number = o.optString("number").take(20),
        variant = o.optString("variant").takeIf { v -> Variant.entries.any { it.name == v } } ?: Variant.NORMAL.name,
        qty = o.optInt("qty", 1).coerceIn(1, 999),
        priceEur = o.optDouble("priceEur", 0.0).takeIf { !it.isNaN() && it >= 0 } ?: 0.0,
        priceSource = o.optString("priceSource", "Copia").take(60),
        priceApprox = o.optBoolean("priceApprox", true),
        priceUpdatedAt = o.optLong("priceUpdatedAt", now),
        imageUrl = o.optString("imageUrl").takeIf { it.startsWith("https://") },
        favorite = o.optBoolean("favorite", false),
        createdAt = o.optLong("createdAt", now),
        // Las copias antiguas no lo dicen: mismo criterio que al actualizar la app.
        scanned = o.optBoolean("scanned", o.optString("tcgId").let { it.isNotBlank() && it != "null" }),
    )

    /** Formato de la app web v1.x (IndexedDB exportado). */
    private fun fromWeb(o: JSONObject, name: String, now: Long): CardEntity {
        val kind = when (o.optString("supertype")) {
            "Entrenador" -> CardKind.TRAINER
            "Energía" -> CardKind.ENERGY
            else -> CardKind.POKEMON
        }
        val webType = o.optString("pokemonType")
        // La web guardaba fotos como data:image; solo se conserva si es una URL https (imagen oficial).
        val image = o.optString("image").takeIf { it.startsWith("https://") }
            ?.removeSuffix("/high.webp")?.removeSuffix("/low.webp")
        return CardEntity(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            tcgId = null,
            lang = "es",
            name = name,
            kind = kind.name,
            hp = o.optInt("hp").coerceIn(0, 999),
            types = if (webType.isBlank() || webType == "Sin tipo") "" else webType,
            rarity = o.optString("rarity").take(60),
            setName = o.optString("set").take(80),
            number = o.optString("number").take(20),
            variant = Variant.NORMAL.name,
            qty = o.optInt("qty", 1).coerceIn(1, 999),
            priceEur = o.optDouble("priceMarket", 0.0).takeIf { !it.isNaN() && it >= 0 } ?: 0.0,
            priceSource = "Importada de la web",
            priceApprox = true,
            priceUpdatedAt = o.optLong("createdAt", now),
            imageUrl = image,
            favorite = o.optBoolean("favorite", false),
            createdAt = o.optLong("createdAt", now),
        )
    }
}
