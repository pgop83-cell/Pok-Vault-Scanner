package com.pokevault.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OcrParserTest {
    private fun lines(vararg l: Pair<String, Float>) = l.map { OcrLine(it.first, it.second) }

    @Test fun basicPokemon() {
        val h = OcrParser.parse(lines("BÁSICO" to 0.03f, "Pikachu PS 60" to 0.05f, "Ilus. 5ban Graphics" to 0.9f, "025/198" to 0.95f))
        assertEquals("Pikachu", h.name)
        assertEquals(60, h.hp)
        assertEquals("25", h.number)
        assertEquals("198", h.total)
        assertEquals(CardKind.POKEMON, h.kind)
    }

    @Test fun stageOneIsNotTheName() {
        val h = OcrParser.parse(lines("Fase 1" to 0.02f, "Raichu PS 120" to 0.05f, "Evoluciona de Pikachu" to 0.08f))
        assertEquals("Raichu", h.name)
        assertEquals(120, h.hp)
    }

    @Test fun stageGluedToName() {
        assertEquals("Raichu", OcrParser.parse(lines("FASE 1 Raichu 120PS" to 0.04f)).name)
        assertEquals("Charmeleon", OcrParser.parse(lines("STAGE 1 Charmeleon HP90" to 0.04f)).name)
    }

    @Test fun keepsModernExLowercase() {
        val h = OcrParser.parse(lines("Charizard ex PS 330" to 0.05f, "125/197" to 0.95f))
        assertEquals("Charizard ex", h.name)
        assertEquals(330, h.hp)
        assertEquals("125", h.number)
    }

    @Test fun trainerCard() {
        val h = OcrParser.parse(lines("ENTRENADOR" to 0.02f, "PARTIDARIO" to 0.05f, "Investigación de Profesores" to 0.1f, "147/165" to 0.95f))
        assertEquals(CardKind.TRAINER, h.kind)
        assertEquals("Investigación de Profesores", h.name)
        assertEquals("147", h.number)
    }

    @Test fun ocrConfusions() {
        assertEquals("25" to "198", OcrParser.findNumber(listOf(OcrLine("O25/l98"))))
        assertEquals("TG17" to "TG30", OcrParser.findNumber(listOf(OcrLine("TG17/TG30"))))
        assertEquals("SWSH50" to null, OcrParser.findNumber(listOf(OcrLine("SWSH050"))))
        assertNull(OcrParser.findNumber(listOf(OcrLine("30/3"))))
    }

    @Test fun normalize() {
        assertEquals("25", OcrParser.normalizeNumber("025"))
        assertEquals("TG7", OcrParser.normalizeNumber("tg07"))
        assertEquals("SV49", OcrParser.normalizeNumber("SV049"))
    }

    @Test fun baseName() {
        assertEquals("Charizard", OcrParser.baseName("Charizard ex"))
        assertEquals("Pikachu", OcrParser.baseName("Pikachu VMAX"))
    }

    @Test fun accumulatorNeedsVotes() {
        val acc = HintAccumulator()
        acc.add(CardHints(name = "Pikachu", number = "25", total = "198"))
        assertTrue(!acc.isReady())
        acc.add(CardHints(name = "Pikachu", number = "25", total = "198"))
        assertTrue(acc.isReady())
        assertEquals("25", acc.current().number)
    }

    @Test fun pricingReverseUsesHoloSuffix() {
        val card = TcgCard(
            id = "x", localId = "25", name = "Pikachu", image = null, category = CardKind.POKEMON, hp = 60,
            types = emptyList(), rarity = null, setId = "s", setName = "S", setOfficialCount = 198, setTotalCount = 250,
            variants = setOf(Variant.NORMAL, Variant.REVERSE),
            cardmarket = mapOf("trend" to 0.2, "trend-holo" to 0.55), cardmarketUpdated = null,
            tcgplayerMarket = emptyMap(), lang = "es",
        )
        assertEquals(0.2, Pricing.priceFor(card, Variant.NORMAL)!!.eur)
        assertEquals(0.55, Pricing.priceFor(card, Variant.REVERSE)!!.eur)
        val usOnly = card.copy(cardmarket = emptyMap(), tcgplayerMarket = mapOf("normal" to 1.0))
        assertTrue(Pricing.priceFor(usOnly, Variant.NORMAL)!!.approximate)
    }
}
