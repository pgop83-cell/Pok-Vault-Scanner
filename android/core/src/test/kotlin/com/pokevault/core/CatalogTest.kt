package com.pokevault.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CatalogTest {
    private fun c(id: String, name: String, lang: String = "es") =
        CatalogCard(TcgBrief(id, id.substringAfterLast('-'), name, "img/$id"), lang)

    private val catalog = Catalog(
        listOf(
            c("sv01-025", "Pikachu"), c("sv03.5-025", "Pikachu"), c("svp-085", "Pikachu"), c("sv02-063", "Pikachu"),
            c("other-025", "Snorlax"), c("sv01-125", "Charizard ex"), c("sv03-125", "Charizard ex"), c("sv01-040", "Charmander"),
            c("sv01-025", "Pikachu", "en"), c("sv01-147", "Professor's Research", "en"),
        ),
        mapOf("sv01" to SetCount(198, 258), "sv03.5" to SetCount(165, 207), "sv02" to SetCount(193, 279), "other" to SetCount(198, 210), "sv03" to SetCount(197, 230)),
    )

    private fun match(name: String?, number: NumberRead?, votes: Int = 1) =
        catalog.match(listOfNotNull(name?.let { it to votes.toFloat() }), listOfNotNull(number?.let { it to votes }))

    @Test fun oneGoodFrameIsEnough() {
        assertEquals("sv01-025", match("Pikachu", NumberRead("25", "198")).sure?.brief?.id)
        assertEquals("sv03.5-025", match("Pikachu", NumberRead("25", "165")).sure?.brief?.id)
    }

    @Test fun misreadNameStillWorks() {
        assertEquals("sv01-025", match("Plkacnu", NumberRead("25", "198"), votes = 2).sure?.brief?.id)
        assertEquals("sv03-125", match("Charizard", NumberRead("125", "197")).sure?.brief?.id)
    }

    @Test fun numberAloneNeedsToBeUnique() {
        assertEquals("sv03.5-025", match(null, NumberRead("25", "165"), votes = 3).sure?.brief?.id)
        assertNull(match(null, NumberRead("25", "198"), votes = 3).sure)
    }

    @Test fun nameAloneIsNeverSureWithSeveralCards() {
        val m = match("Pikachu", null, votes = 9)
        assertNull(m.sure)
        assertEquals(4, m.candidates.size)
    }

    @Test fun wrongNumberDoesNotPickAnotherPokemon() {
        val m = match("Pikachu", NumberRead("40", "198"), votes = 3)
        assertNull(m.sure)
        assertEquals("sv01-025", m.candidates.first().brief.id)
    }

    @Test fun promo() = assertEquals("svp-085", match("Pikachu", NumberRead("85", null, "svp")).sure?.brief?.id)

    @Test fun phoneGameCardsAreLeftOut() {
        assertTrue(listOf("A1-001", "A2b-030", "P-A-012", "B1a-004").all { Matching.isDigitalOnly(it) })
        assertTrue(listOf("sv01-025", "swsh9tg-TG17", "base1-4", "svp-085").none { Matching.isDigitalOnly(it) })
    }

    // ---------- Marco ----------

    @Test fun guideMapsBackToTheSensor() {
        val g = ScanGeometry.guide(1500, 2000, 0.75f)
        assertEquals(1110, g.width)
        assertEquals(750, (g.left + g.right) / 2)
        // Punto de arriba a la izquierda de la imagen derecha = abajo a la izquierda del sensor con giro de 90.
        assertEquals(Area(0, 1400, 200, 1500), ScanGeometry.toSensor(Area(0, 0, 100, 200), 90, 2000, 1500))
        assertEquals(Area(1800, 0, 2000, 100), ScanGeometry.toSensor(Area(0, 0, 100, 200), 270, 2000, 1500))
    }

    // ---------- Dibujo ----------

    private fun art(seed: Int): Pixels {
        val r = Random(seed)
        val spots = List(14) { floatArrayOf(r.nextFloat(), r.nextFloat(), .08f + r.nextFloat() * .2f, r.nextInt(0xFFFFFF).toFloat()) }
        return Pixels(240, 330, IntArray(240 * 330) { i ->
            val x = (i % 240) / 240f; val y = (i / 240) / 330f
            spots.lastOrNull { (it[0] - x) * (it[0] - x) + (it[1] - y) * (it[1] - y) < it[2] * it[2] }?.get(3)?.toInt() ?: 0xE8D060
        })
    }

    /** Foto con la carta movida, más pequeña, oscura, con ruido y un reflejo. */
    private fun shot(card: Pixels, scale: Float, ox: Float, oy: Float): Pixels {
        val w = 300; val h = 412; val r = Random(5)
        val cw = w / 1.3f * scale; val ch = cw * 88 / 63
        return Pixels(w, h, IntArray(w * h) { i ->
            val x = ((i % w) - w / 2f - ox * w) / cw + .5f; val y = ((i / w) - h / 2f - oy * h) / ch + .5f
            val v = if (x in 0f..0.999f && y in 0f..0.999f) card.argb[(y * 330).toInt() * 240 + (x * 240).toInt()] else 0x806040
            val shine = if (x + y in 0.5f..0.62f) 90 else 0
            fun ch(s: Int) = ((v shr s and 255) * .7f + shine + r.nextInt(-25, 25)).toInt().coerceIn(0, 255) shl s
            ch(16) or ch(8) or ch(0)
        })
    }

    @Test fun findsTheArtEvenIfMovedAndShiny() {
        val refs = (1..60).map { VisualMatch.reference(art(it)) }
        for (n in listOf(3, 17, 42)) {
            val photo = VisualMatch.photo(shot(art(n), .87f, .03f, -.03f), 1 / 1.3f)
            val scores = refs.map { VisualMatch.score(photo, it) }
            val best = scores.indices.maxBy { scores[it] } + 1
            assertEquals(n, best)
            assertTrue(scores.max() - scores.sortedDescending()[1] > .08f, "margen ${scores.sortedDescending().take(2)}")
        }
    }
}
