package com.pokevault.core

import kotlin.random.Random

/** Lo que puede salir de un baúl de premios. */
sealed interface Prize {
    /** Pegatina de un Pokémon (1-151), normal o brillante. */
    data class Sticker(val dex: Int, val shiny: Boolean) : Prize
    /** Un mundo nuevo para el fondo de la app. */
    data class NewWorld(val world: World) : Prize
}

/** Mundos de fondo. El primero lo tiene todo el mundo; los demás salen en los baúles. */
enum class World(val label: String) {
    PRADERA("Pradera"), PLAYA("Playa"), DULCE("Valle dulce"), CRISTAL("Cueva de cristal"), ESPACIO("Espacio");

    companion object {
        fun of(name: String?): World? = entries.firstOrNull { it.name == name }
    }
}

/** Por qué se ganan estrellas, cuántas dan y cuántas como mucho al día (para que no se puedan repetir sin fin). */
enum class StarSource(val stars: Int, val dailyCap: Int) {
    NEW_CARD(4, Int.MAX_VALUE),
    REPEATED_CARD(1, 5),
    BALLOON(1, 5),
    DUEL_WON(5, 15),
    DUEL_PLAYED(3, 9),
}

/**
 * Premios del niño: las estrellas llenan una barra, cada barra llena da un baúl y en cada baúl hay una pegatina
 * o un mundo. Todo es gratis, no caduca y nunca se pierde nada por no entrar un día.
 *
 * Es inmutable: cada acción devuelve el estado nuevo. Los días van como "yyyy-MM-dd".
 */
data class RewardState(
    val stars: Int = 0,
    /** Baúles sin abrir. */
    val chests: Int = 0,
    val opened: Int = 0,
    /** Pegatinas: "25" normal, "25s" brillante. */
    val stickers: Set<String> = emptySet(),
    val worlds: Set<World> = setOf(World.PRADERA),
    val world: World = World.PRADERA,
    /** Insignias que ya han dado su baúl. */
    val badges: Set<String> = emptySet(),
    val lastGift: String = "",
    val capDay: String = "",
    /** Estrellas ganadas hoy por cada motivo con tope. */
    val today: Map<StarSource, Int> = emptyMap(),
) {
    fun has(dex: Int, shiny: Boolean) = key(dex, shiny) in stickers
    fun giftReady(day: String) = lastGift != day

    /** El regalo del día: un baúl. */
    fun claimGift(day: String): RewardState = if (giftReady(day)) copy(lastGift = day, chests = chests + 1) else this

    fun earn(source: StarSource, day: String): RewardState {
        val counts = if (capDay == day) today else emptyMap()
        val used = counts[source] ?: 0
        val gain = source.stars.coerceAtMost(source.dailyCap - used)
        if (gain <= 0) return this
        val total = stars + gain
        return copy(
            stars = total % STARS_PER_CHEST,
            chests = chests + total / STARS_PER_CHEST,
            capDay = day,
            today = if (source.dailyCap == Int.MAX_VALUE) counts else counts + (source to used + gain),
        )
    }

    /** Un baúl por cada insignia que aún no lo había dado. */
    fun unlockBadges(unlocked: Set<String>): RewardState {
        val fresh = unlocked - badges
        return if (fresh.isEmpty()) this else copy(badges = badges + fresh, chests = chests + fresh.size)
    }

    fun chooseWorld(w: World): RewardState = if (w in worlds) copy(world = w) else this

    /** Abre un baúl. No sale nada repetido mientras quede algo por conseguir. */
    fun open(random: Random = Random): Pair<RewardState, Prize>? {
        if (chests <= 0) return null
        val base = copy(chests = chests - 1, opened = opened + 1)
        val nextWorld = World.entries.firstOrNull { it !in worlds }
        if (nextWorld != null && base.opened % CHESTS_PER_WORLD == 0) {
            return base.copy(worlds = worlds + nextWorld) to Prize.NewWorld(nextWorld)
        }
        val normal = DEX.filter { !has(it, false) }
        val shiny = DEX.filter { !has(it, true) }
        val wantShiny = random.nextInt(SHINY_ONE_IN) == 0
        val isShiny = (wantShiny && shiny.isNotEmpty()) || (normal.isEmpty() && shiny.isNotEmpty())
        val pool = (if (isShiny) shiny else normal).ifEmpty { DEX.toList() }
        val dex = pool[random.nextInt(pool.size)]
        return base.copy(stickers = stickers + key(dex, isShiny)) to Prize.Sticker(dex, isShiny)
    }

    /** Junta lo de una copia de seguridad con lo que ya hay: nunca quita nada. */
    fun merge(o: RewardState): RewardState = copy(
        stars = maxOf(stars, o.stars), chests = maxOf(chests, o.chests), opened = maxOf(opened, o.opened),
        stickers = stickers + o.stickers, worlds = worlds + o.worlds, badges = badges + o.badges,
        lastGift = maxOf(lastGift, o.lastGift),
    )

    /** Para guardarlo como texto (preferencias y copia de seguridad). */
    fun toMap(): Map<String, String> = mapOf(
        "stars" to "$stars", "chests" to "$chests", "opened" to "$opened",
        "stickers" to stickers.joinToString(","), "worlds" to worlds.joinToString(",") { it.name }, "world" to world.name,
        "badges" to badges.joinToString(","), "lastGift" to lastGift, "capDay" to capDay,
        "today" to today.entries.joinToString(",") { "${it.key.name}:${it.value}" },
    )

    companion object {
        const val STARS_PER_CHEST = 10
        const val CHESTS_PER_WORLD = 4
        private const val SHINY_ONE_IN = 6
        val DEX = 1..151

        fun key(dex: Int, shiny: Boolean) = if (shiny) "${dex}s" else "$dex"

        /** Lee lo guardado; lo que no se entienda se ignora. */
        fun fromMap(m: Map<String, String>): RewardState {
            fun int(k: String) = m[k]?.toIntOrNull()?.coerceIn(0, 100_000) ?: 0
            fun list(k: String) = m[k].orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val worlds = list("worlds").mapNotNull { World.of(it) }.toSet() + World.PRADERA
            return RewardState(
                stars = int("stars") % STARS_PER_CHEST, chests = int("chests"), opened = int("opened"),
                stickers = list("stickers").filter { it.removeSuffix("s").toIntOrNull() in DEX }.toSet(),
                worlds = worlds,
                world = World.of(m["world"])?.takeIf { it in worlds } ?: World.PRADERA,
                badges = list("badges").toSet(),
                lastGift = m["lastGift"].orEmpty(), capDay = m["capDay"].orEmpty(),
                today = list("today").mapNotNull { e ->
                    val source = StarSource.entries.firstOrNull { it.name == e.substringBefore(":") } ?: return@mapNotNull null
                    source to (e.substringAfter(":").toIntOrNull() ?: 0)
                }.toMap(),
            )
        }
    }
}

private operator fun IntRange.contains(v: Int?): Boolean = v != null && v >= first && v <= last
