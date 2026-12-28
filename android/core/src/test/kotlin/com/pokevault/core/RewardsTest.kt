package com.pokevault.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class RewardsTest {
    private val day = "2026-12-28"

    @Test
    fun `tres cartas nuevas llenan la barra y sobran estrellas`() {
        var s = RewardState()
        repeat(3) { s = s.earn(StarSource.NEW_CARD, day) }
        assertEquals(1, s.chests)
        assertEquals(2, s.stars)
    }

    @Test
    fun `los globos tienen tope diario y vuelven al dia siguiente`() {
        var s = RewardState()
        repeat(20) { s = s.earn(StarSource.BALLOON, day) }
        assertEquals(5, s.stars)
        assertSame(s, s.earn(StarSource.BALLOON, day))
        assertEquals(6, s.earn(StarSource.BALLOON, "2026-12-29").stars)
    }

    @Test
    fun `una carta nueva no borra el tope de los globos`() {
        var s = RewardState()
        repeat(5) { s = s.earn(StarSource.BALLOON, day) }
        s = s.earn(StarSource.NEW_CARD, day)
        assertSame(s, s.earn(StarSource.BALLOON, day))
    }

    @Test
    fun `un regalo al dia`() {
        val s = RewardState().claimGift(day)
        assertEquals(1, s.chests)
        assertFalse(s.giftReady(day))
        assertSame(s, s.claimGift(day))
        assertEquals(2, s.claimGift("2026-12-29").chests)
    }

    @Test
    fun `cada insignia da un baul una sola vez`() {
        val s = RewardState().unlockBadges(setOf("a", "b"))
        assertEquals(2, s.chests)
        assertSame(s, s.unlockBadges(setOf("a")))
        assertEquals(3, s.unlockBadges(setOf("a", "b", "c")).chests)
    }

    @Test
    fun `sin baules no sale nada y no se repite ninguna pegatina`() {
        assertNull(RewardState().open())
        var s = RewardState(chests = 306)
        val seen = mutableSetOf<Prize>()
        val random = Random(1)
        repeat(306) {
            val (next, prize) = s.open(random)!!
            assertTrue(seen.add(prize), "repetido: $prize")
            s = next
        }
        assertEquals(302, s.stickers.size)
        assertEquals(World.entries.toSet(), s.worlds)
        assertEquals(0, s.chests)
        // Con todo conseguido se puede seguir abriendo.
        assertTrue(s.copy(chests = 1).open(random)!!.second is Prize.Sticker)
    }

    @Test
    fun `se guarda y se lee igual, y lo raro se ignora`() {
        val s = RewardState(3, 2, 7, setOf("25", "6s"), setOf(World.PRADERA, World.PLAYA), World.PLAYA, setOf("x"), day, day, mapOf(StarSource.BALLOON to 2))
        assertEquals(s, RewardState.fromMap(s.toMap()))
        assertEquals(RewardState(), RewardState.fromMap(mapOf("stars" to "x", "stickers" to "999,hola", "world" to "ESPACIO", "today" to "nada")))
    }

    @Test
    fun `solo se elige un mundo conseguido y la copia nunca quita`() {
        val s = RewardState(stickers = setOf("1"), chests = 2)
        assertSame(s, s.chooseWorld(World.ESPACIO))
        val m = s.merge(RewardState(stickers = setOf("2s"), worlds = setOf(World.PRADERA, World.DULCE)))
        assertEquals(setOf("1", "2s"), m.stickers)
        assertEquals(2, m.chests)
        assertTrue(World.DULCE in m.worlds)
    }
}
