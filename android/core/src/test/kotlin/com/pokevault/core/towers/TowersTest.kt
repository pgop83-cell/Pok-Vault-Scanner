package com.pokevault.core.towers

import com.pokevault.core.duel.Clan
import com.pokevault.core.duel.Relay
import java.io.DataInputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val X = Move.NONE
private fun team(hp: Int = 100, clan: Clan = Clan.NEUTRO) = List(TowersGame.TEAM) { Troop("Carta $it", hp, clan) }
private fun game(a: List<Troop> = team(), b: List<Troop> = team()) = TowersGame.start(Side.HOST, a).withTeam(Side.GUEST, b)
private fun attack(vararg a: Int, defend: List<Int> = listOf(X, X, X), trick: Trick? = null, lane: Int = 0) = Move(defend, a.toList(), trick, lane)

class TowersGameTest {
    @Test fun elAtaqueEsperaALaRespuesta() {
        val g = game().play(attack(0, X, 1))
        assertEquals(List(3) { TowersGame.TOWER }, g.towers[Side.GUEST])
        assertEquals(Side.GUEST, g.toMove)
        val after = g.play(attack(1, 2, 3, defend = listOf(0, X, X)))
        val hit = team()[0].attack
        assertEquals(listOf(TowersGame.TOWER - (hit - team()[0].defense).coerceAtLeast(0), TowersGame.TOWER, TowersGame.TOWER - hit), after.towers[Side.GUEST])
    }

    @Test fun elClanDecide() {
        val g = game(team(clan = Clan.SOL), team(clan = Clan.MAR)).play(attack(0, X, X))
        val c = g.play(attack(1, X, X, defend = listOf(0, X, X)))
        assertEquals(0, c.lastClashes.single().damage)
        assertEquals(TowersGame.TOWER - TowersGame.REBOUND, c.towers.getValue(Side.HOST)[0])
        val weak = game(team(clan = Clan.SOL), team(clan = Clan.BOSQUE)).play(attack(0, X, X)).play(attack(1, X, X, defend = listOf(0, X, X)))
        assertTrue(weak.lastClashes.single().damage > 0)
    }

    @Test fun jugadasQueNoValen() {
        val g = game()
        assertEquals(TowersGame.Problem.NO_ATTACK, g.problem(attack(X, X, X)))
        assertEquals(TowersGame.Problem.TOO_MANY, g.problem(attack(0, 1, 2)))
        assertEquals(TowersGame.Problem.REPEATED, g.problem(attack(0, 0, X)))
        assertEquals(TowersGame.Problem.NOTHING_TO_DEFEND, g.problem(attack(0, X, X, defend = listOf(1, X, X))))
        assertEquals(TowersGame.Problem.BAD_TRICK, g.problem(attack(0, X, X, trick = Trick.FURY, lane = 1)))
        assertEquals(TowersGame.Problem.BAD, g.problem(attack(7, X, X)))
        val used = g.play(attack(0, X, X, trick = Trick.FURY)).play(attack(0, X, X))
        assertEquals(TowersGame.Problem.BAD_TRICK, used.problem(attack(0, X, X, trick = Trick.FURY)))
    }

    /** Muchas partidas entre máquinas: siempre acaban, y ni empezar ni tener cartas grandes lo decide todo. */
    @Test fun equilibrio() {
        val r = Random(7)
        val turns = mutableListOf<Int>()
        fun cards(hp: IntRange) = List(TowersGame.TEAM) { Troop("c", hp.random(r), Clan.entries.random(r)) }
        /** Porcentaje que gana quien lleva [a], empezando la mitad de las veces. */
        fun rate(n: Int, think: Int = 40, a: () -> List<Troop>, b: () -> List<Troop>, alwaysFirst: Boolean = false): Double {
            val won = List(n) {
                val side = if (alwaysFirst || it % 2 == 0) Side.HOST else Side.GUEST
                var g = if (side == Side.HOST) game(a(), b()) else game(b(), a())
                val bots = mapOf(side to TowersBot(40, r), side.other to TowersBot(think, r))
                while (!g.over) { g = g.play(bots.getValue(g.toMove).move(g)); assertTrue(g.turn < 60) }
                turns += g.turn
                g.winner == side
            }
            return won.count { it } * 100.0 / n
        }
        val any = { cards(40..330) }
        val first = rate(1000, a = any, b = any, alwaysFirst = true)
        val length = turns.sorted()
        val small = rate(1000, a = { cards(40..90) }, b = { cards(200..330) })
        val helped = rate(600, a = { TowersGame.fill(any().take(1)) }, b = any)
        val thinks = rate(300, think = 1, a = any, b = any)
        println("empieza $first% | cartas pequeñas $small% | con cuatro ayudantes $helped% | pensar $thinks% | turnos ${length[50]}-${length[500]}-${length[950]}")
        assertTrue(first in 42.0..58.0 && small in 40.0..60.0 && helped > 20 && thinks > 90 && length[950] <= 18)
    }
}

class LetterTest {
    private val start = Letter(1, TowersGame.start(Side.HOST, team()).play(attack(0, 1, X, trick = Trick.MASK, lane = 1)))
    private val reply = start.copy(game = start.game.withTeam(Side.GUEST, team(60)).play(attack(1, 2, X, defend = listOf(0, X, X))))

    @Test fun vaYVuelve() {
        for (l in listOf(start, reply)) assertEquals(l.encode(), Letter.decode(l.encode())!!.encode())
        assertEquals(reply.game.towers, Letter.decode(reply.encode())!!.game.towers)
        val named = Letter(1, TowersGame.start(Side.HOST, listOf(Troop("Ñu|\t&", 0, Clan.MAR, "https://otra.web/x")) + team().drop(1)).play(attack(0, X, X)))
        val back = Letter.decode(named.encode())!!.game.team(Side.HOST)[0]
        assertEquals("Ñu|\t&", back.name)
        assertNull(back.imageUrl)
    }

    @Test fun lasTrampasNoEntran() {
        val text = reply.encode()
        assertNull(Letter.decode(""))
        assertNull(Letter.decode(text.dropLast(20)))
        assertNull(Letter.decode(text.replace("TORRES\t1", "TORRES\t9")))
        assertNull(Letter.decode(text.lines().let { it.dropLast(1) + it.last().replaceFirst("1\t2", "2\t2") }.joinToString("\n")))
        assertNull(Letter.decode(text.replace("|100|", "|99999|")))
    }

    @Test fun soloSeAceptaElTurnoQueToca() {
        assertTrue(start.accept(reply, Side.HOST))
        assertFalse(start.accept(reply, Side.GUEST))
        assertFalse(reply.accept(start, Side.HOST))
        assertFalse(start.accept(start, Side.HOST))
        // Cambiar mis cartas o mis turnos anteriores tampoco vale.
        val cheat = Letter(1, TowersGame.start(Side.HOST, team(50)).play(attack(0, 1, X, trick = Trick.MASK, lane = 1)).withTeam(Side.GUEST, team()).play(attack(1, X, X)))
        assertFalse(start.accept(cheat, Side.HOST))
    }

    @Test fun laRevanchaLaEmpiezaElOtro() {
        var g = reply.game
        val bot = TowersBot(20, Random(3))
        while (!g.over) g = g.play(bot.move(g))
        val end = Letter(1, g)
        val again = Letter(2, TowersGame.start(Letter.starter(2), team(70)).play(attack(0, X, X)))
        assertEquals(Side.GUEST, again.game.first)
        assertTrue(end.accept(again, Side.HOST))
        assertFalse(end.accept(again, Side.GUEST))
        assertFalse(reply.accept(again, Side.HOST))
        assertEquals(again.encode(), Letter.decode(again.encode())!!.encode())
    }
}

class TowersMailTest {
    private val start = Letter(1, TowersGame.start(Side.HOST, team()).play(attack(0, 1, X)))
    private fun mail(code: String, side: Side, vararg b: FakeBroker) = TowersMail(code, side, b.map { it.address })

    @Test fun laJugadaEsperaConLosDosMovilesApagados() = FakeBroker().use { a -> FakeBroker().use { b ->
        val code = TowersMail.newCode()
        assertTrue(TowersMail.validCode(code))
        assertEquals(TowersMail.Report(2, 2, emptyList(), false), mail(code, Side.HOST, a, b).sync(start))
        assertEquals(start.encode(), mail(code, Side.GUEST, a, b).sync(null).rival.single().encode())
        assertTrue(mail(TowersMail.newCode(), Side.GUEST, a, b).sync(null).rival.isEmpty())
        // En el servidor no se ve nada legible.
        assertTrue(a.kept.isNotEmpty() && a.kept.values.none { "Carta" in String(it, Charsets.ISO_8859_1) })
    } }

    @Test fun siUnServidorLoPierdeSeVuelveADejar() = FakeBroker().use { a -> FakeBroker().use { b ->
        val code = TowersMail.newCode()
        mail(code, Side.HOST, a, b).sync(start)
        a.kept.clear()
        assertEquals(1, mail(code, Side.GUEST, a, b).sync(null).rival.size)
        assertEquals(2, mail(code, Side.HOST, a, b).sync(start).stored)
        assertEquals(1, a.kept.size)
    } }

    @Test fun conUnServidorCaidoOQueNoGuarda() = FakeBroker().use { a -> FakeBroker(keeps = false).use { b ->
        val code = TowersMail.newCode()
        val dead = Relay.Broker("127.0.0.1", 9, tls = false)
        val r = TowersMail(code, Side.HOST, listOf(dead, b.address, a.address)).sync(start)
        assertEquals(2, r.reached)
        assertEquals(1, r.stored)
        assertEquals(0, TowersMail(code, Side.HOST, listOf(dead)).sync(start).reached)
    } }

    @Test fun borrarAvisaAlRival() = FakeBroker().use { a ->
        val code = TowersMail.newCode()
        mail(code, Side.HOST, a).sync(start)
        assertTrue(mail(code, Side.HOST, a).leave())
        val r = mail(code, Side.GUEST, a).sync(null)
        assertTrue(r.rivalLeft && r.rival.isEmpty())
    }

    /** Con los servidores de verdad: deja una jugada, se desconecta y la recoge otro. */
    @Test fun servidoresPublicos() {
        if (System.getenv("DUEL_TEST_BROKERS") != "public") return
        for (broker in Relay.PUBLIC) {
            val code = TowersMail.newCode()
            val sent = TowersMail(code, Side.HOST, listOf(broker)).sync(start)
            Thread.sleep(5_000)
            val got = TowersMail(code, Side.GUEST, listOf(broker)).sync(null)
            println("TORRES ${broker.host}: contesta=${sent.reached} guarda=${sent.stored} recoge=${got.rival.size}")
            TowersMail(code, Side.HOST, listOf(broker)).leave()
        }
    }
}

/** Servidor MQTT mínimo que guarda el último mensaje retenido de cada canal. */
private class FakeBroker(private val keeps: Boolean = true) : AutoCloseable {
    val kept = ConcurrentHashMap<String, ByteArray>()
    private val server = ServerSocket(0)
    val address = Relay.Broker("127.0.0.1", server.localPort, tls = false)

    init {
        thread(isDaemon = true) { runCatching { while (true) server.accept().let { s -> thread(isDaemon = true) { runCatching { s.use(::serve) } } } } }
    }

    private fun serve(s: Socket) {
        val i = DataInputStream(s.getInputStream())
        val o = s.getOutputStream()
        while (true) {
            val type = i.readUnsignedByte()
            var size = 0
            var shift = 0
            do { val b = i.readUnsignedByte(); size = size or (b and 0x7F shl shift); shift += 7 } while (b and 0x80 != 0)
            val body = ByteArray(size).also(i::readFully)
            fun int(at: Int) = (body[at].toInt() and 0xFF shl 8) or (body[at + 1].toInt() and 0xFF)
            when (type and 0xF0) {
                0x10 -> o.write(byteArrayOf(0x20, 2, 0, 0))
                0x30 -> {
                    assertEquals(0x33, type)
                    val n = int(0)
                    if (keeps) kept[String(body, 2, n)] = body.copyOfRange(4 + n, size)
                    o.write(byteArrayOf(0x40, 2, body[2 + n], body[3 + n]))
                }
                0x80 -> {
                    val topics = mutableListOf<String>()
                    var at = 2
                    while (at < size) { val n = int(at); topics += String(body, at + 2, n); at += n + 3 }
                    o.write(byteArrayOf(0x90.toByte(), (2 + topics.size).toByte(), body[0], body[1]) + ByteArray(topics.size))
                    for (t in topics) kept[t]?.let { p ->
                        val out = byteArrayOf((t.length shr 8).toByte(), t.length.toByte()) + t.toByteArray() + p
                        o.write(byteArrayOf(0x31, (out.size and 0x7F or 0x80).toByte(), (out.size shr 7).toByte()) + out)
                    }
                }
            }
            o.flush()
        }
    }

    override fun close() = server.close()
}
