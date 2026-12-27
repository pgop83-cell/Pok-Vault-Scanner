package com.pokevault.core.duel

import java.util.concurrent.CompletableFuture
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DuelRulesTest {
    private fun f(name: String, hp: Int = 100, clan: Clan = Clan.NEUTRO) = Fighter(name, hp, clan)
    private fun duel(a: Fighter = f("A"), b: Fighter = f("B")) = DuelState.start(listOf(a, a, a), listOf(b, b, b))

    @Test fun trianguloDeJugadas() {
        for ((win, lose) in listOf(Move.Hit to Move.Trick, Move.Guard to Move.Hit, Move.Trick to Move.Guard)) {
            val s = duel().play(win, lose)
            assertEquals(0, s.last!!.damageToMe)
            assertEquals(s.me.fighter.strength, s.last!!.damageToThem)
            assertEquals(1, s.me.stars)
            assertEquals(0, s.them.stars)
        }
    }

    @Test fun losEmpatesRozanYDosEscudosNoHacenNada() {
        val hit = duel().play(Move.Hit, Move.Hit)
        assertEquals(hit.me.fighter.strength / 2, hit.last!!.damageToMe)
        assertEquals(hit.last!!.damageToMe, hit.last!!.damageToThem)
        assertEquals(0, duel().play(Move.Guard, Move.Guard).last!!.damageToMe)
    }

    @Test fun elClanDaVentaja() {
        val s = duel(f("A", clan = Clan.SOL), f("B", clan = Clan.BOSQUE)).play(Move.Hit, Move.Trick)
        assertEquals(s.me.fighter.strength * 3 / 2, s.last!!.damageToThem)
        assertEquals(Clan.SOL, Clan.of("Fuego,Agua"))
        assertEquals(Clan.MAR, Clan.of("Water"))
        assertEquals(Clan.NEUTRO, Clan.of(""))
    }

    @Test fun superGastaEstrellasYElEscudoLoFrena() {
        assertFailsWith<IllegalArgumentException> { duel().play(Move.Super, Move.Hit) }
        val ready = duel().play(Move.Hit, Move.Trick).play(Move.Hit, Move.Trick)
        val full = ready.play(Move.Super, Move.Hit)
        assertEquals(0, full.last!!.damageToMe)
        assertEquals(full.last!!.myFighter.strength * 2, full.last!!.damageToThem)
        assertEquals(0, full.me.stars)
        assertEquals(full.last!!.myFighter.strength / 2, ready.play(Move.Super, Move.Guard).last!!.damageToThem)
    }

    @Test fun alCambiarRecibeLaCartaQueEntra() {
        val s = duel().play(Move.Swap(2), Move.Hit)
        assertEquals(2, s.me.active)
        assertEquals(s.me.team[2].maxLife - s.last!!.damageToMe, s.me.life[2])
        assertEquals(s.me.team[0].maxLife, s.me.life[0])
        assertFailsWith<IllegalArgumentException> { s.play(Move.Swap(2), Move.Hit) }
    }

    @Test fun juegaElMismoNumeroDeCartas() {
        val s = DuelState.start(listOf(f("A")), listOf(f("B"), f("C"), f("D")))
        assertEquals(1, s.them.team.size)
    }

    @Test fun todosLosCombatesTerminanYLosDosMovilesVenLoMismo() {
        val r = Random(7)
        repeat(3000) {
            fun team() = List(1 + r.nextInt(3)) { f("x", r.nextInt(0, 400), Clan.entries.random(r)) }
            val a = team(); val b = team()
            var here = DuelState.start(a, b)
            var there = DuelState.start(b, a)
            while (here.outcome == Outcome.ONGOING) {
                fun pick(s: Side) = (listOf(Move.Hit, Move.Guard, Move.Trick, Move.Super) + s.team.indices.map { Move.Swap(it) }).filter(s::canPlay).random(r)
                val x = pick(here.me); val y = pick(here.them)
                here = here.play(x, y); there = there.play(y, x)
                assertEquals(here.me, there.them)
                assertEquals(here.them, there.me)
            }
            assertTrue(here.round <= DuelState.MAX_ROUNDS + 1)
            val mirrored = when (here.outcome) { Outcome.WIN -> Outcome.LOSE; Outcome.LOSE -> Outcome.WIN; else -> here.outcome }
            assertEquals(mirrored, there.outcome)
        }
    }

    /** Un baúl con cartas grandes tiene ventaja, pero el de cartas pequeñas también gana a menudo. */
    @Test fun lasCartasPequenasTienenOportunidad() {
        val r = Random(3)
        var small = 0
        val n = 4000
        repeat(n) {
            var s = duel(f("peque", 60), f("grande", 300))
            while (s.outcome == Outcome.ONGOING) {
                fun pick(x: Side) = listOf(Move.Hit, Move.Guard, Move.Trick, Move.Super).filter(x::canPlay).random(r)
                s = s.play(pick(s.me), pick(s.them))
            }
            if (s.outcome == Outcome.WIN) small++
        }
        println("victorias de las pequeñas: ${small * 100 / n} %")
        assertTrue(small * 100 / n in 15..50, "ganan ${small * 100 / n} %")
    }
}

class RoomCodeTest {
    @Test fun idaYVuelta() {
        for (ip in listOf("192.168.1.37", "192.168.0.0", "192.168.255.255", "172.16.0.1", "172.31.255.254", "10.0.0.2", "10.255.255.255")) {
            for (room in listOf(0, 17, 31)) {
                val code = RoomCode.encode(ip, room)!!
                assertEquals(RoomCode.LENGTH, code.length)
                assertEquals(RoomCode.Target.Lan(ip, room), RoomCode.decode(" ${code.take(3).lowercase()}-${code.drop(3)}"))
            }
        }
    }

    @Test fun rechazaLoQueNoVale() {
        assertNull(RoomCode.encode("8.8.8.8", 1))
        assertNull(RoomCode.encode("fe80::1", 1))
        assertNull(RoomCode.decode("ABC"))
    }

    @Test fun losCodigosDeInternetNoSeConfundenConLosDeWifi() {
        repeat(5000) {
            val code = RoomCode.newOnline(it % 4)
            assertEquals(RoomCode.Target.Online(it % 4, code), RoomCode.decode(code))
        }
    }
}

/** Dos "móviles" de verdad hablando por la red de esta máquina. */
class DuelMatchTest {
    private class Phone {
        val views = LinkedBlockingQueue<MatchView>()
        lateinit var match: DuelMatch
        fun await(what: String, check: (MatchView) -> Boolean): MatchView {
            val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (true) {
                val v = views.poll(end - System.nanoTime(), TimeUnit.NANOSECONDS) ?: error("No llegó: $what")
                if (check(v)) return v
            }
        }
    }

    private val teamA = listOf(Fighter("Ñandú | raro\t1", 90, Clan.SOL, "https://assets.tcgdex.net/es/x/1"), Fighter("Dos", 200, Clan.MAR))
    private val teamB = listOf(Fighter("Uno", 60, Clan.BOSQUE, "http://malo.example/x"), Fighter("Dos", 120, Clan.NEUTRO), Fighter("Tres", 70, Clan.SOL))

    private fun connect(): Pair<Phone, Phone> {
        val a = Phone(); val b = Phone()
        val host = LanHost(9, port = 0)
        val accepted = CompletableFuture.supplyAsync { host.accept(teamA) { a.views.add(it) } }
        b.match = DuelMatch.joinLan("127.0.0.1", 9, teamB, host.port) { b.views.add(it) }
        a.match = accepted.get(5, TimeUnit.SECONDS)
        a.match.start(); b.match.start()
        return a to b
    }

    @Test fun combatePorWifiYRevancha() = playTwice(connect())

    /**
     * Por internet, contra servidores de verdad. Solo si se pide, para que las pruebas normales no
     * dependan de nadie: DUEL_TEST_BROKERS=public, o servidor:puerto sin cifrar.
     */
    private val brokers = System.getenv("DUEL_TEST_BROKERS")?.takeIf { it.isNotBlank() }?.let { v ->
        if (v == "public") Relay.PUBLIC
        else v.split(",").map { Relay.Broker(it.substringBefore(":"), it.substringAfter(":").toInt(), tls = false) }
    }

    @Test fun combatePorInternetYRevancha() {
        for (broker in (brokers ?: return).indices) {
            val a = Phone(); val b = Phone()
            // Con el primero de la lista caído se usa el siguiente.
            val list = brokers.mapIndexed { i, x -> if (i < broker) Relay.Broker("127.0.0.1", 9, tls = false) else x }
            val host = Relay.host(list)
            println("${list[broker].host}: sala ${host.code}")
            val accepted = CompletableFuture.supplyAsync { host.accept(teamA) { a.views.add(it) } }
            b.match = Relay.join(host.code, teamB, list) { b.views.add(it) }
            a.match = accepted.get(10, TimeUnit.SECONDS)
            a.match.start(); b.match.start()
            playTwice(a to b)
        }
    }

    @Test fun porInternetSinNadieEnLaSalaLoDice() {
        val list = brokers ?: return
        assertEquals(DuelError.UNREACHABLE, assertFailsWith<DuelException> { Relay.join(RoomCode.newOnline(0), teamB, list) {} }.error)
    }

    @Test fun sinInternetLoDice() {
        val dead = listOf(Relay.Broker("127.0.0.1", 9, tls = false))
        assertEquals(DuelError.NO_INTERNET, assertFailsWith<DuelException> { Relay.host(dead) }.error)
        assertEquals(DuelError.NO_INTERNET, assertFailsWith<DuelException> { Relay.join(RoomCode.newOnline(0), teamB, dead) {} }.error)
    }

    private fun playTwice(phones: Pair<Phone, Phone>) {
        val (a, b) = phones
        var va = a.await("inicio") { true }
        var vb = b.await("inicio") { true }
        assertEquals(teamA[0], vb.state.them.team[0])
        assertNull(va.state.them.team[0].imageUrl)
        val r = Random(1)
        repeat(2) { game ->
            while (va.state.outcome == Outcome.ONGOING) {
                fun pick(s: Side) = listOf(Move.Hit, Move.Guard, Move.Trick, Move.Super).filter(s::canPlay).random(r)
                val round = va.state.round
                a.match.play(pick(va.state.me))
                // El rival sabe que ya he elegido, pero la vista no dice qué.
                assertTrue(b.await("listo") { it.rivalReady }.rivalReady)
                b.match.play(pick(vb.state.me))
                va = a.await("ronda") { it.state.round == round + 1 }
                vb = b.await("ronda") { it.state.round == round + 1 }
                assertEquals(va.state.me.life to va.state.me.active, vb.state.them.life to vb.state.them.active)
                assertEquals(va.state.them.life to va.state.them.active, vb.state.me.life to vb.state.me.active)
            }
            if (game == 0) {
                a.match.rematch(); b.match.rematch()
                va = a.await("revancha") { it.state.round == 1 }
                vb = b.await("revancha") { it.state.round == 1 }
            }
        }
        a.match.leave()
        assertEquals(DuelError.LEFT, b.await("adiós") { it.ended != null }.ended)
    }

    @Test fun unaSalaEquivocadaNoEntraPeroLaBuenaSi() {
        val host = LanHost(4, port = 0)
        val a = Phone(); val b = Phone()
        val accepted = CompletableFuture.supplyAsync { host.accept(teamA) { a.views.add(it) } }
        val e = assertFailsWith<DuelException> { DuelMatch.joinLan("127.0.0.1", 5, teamB, host.port) {} }
        assertEquals(DuelError.WRONG_ROOM, e.error)
        b.match = DuelMatch.joinLan("127.0.0.1", 4, teamB, host.port) { b.views.add(it) }
        accepted.get(5, TimeUnit.SECONDS)
    }

    @Test fun siNadieEsperaLoDice() {
        val host = LanHost(1, port = 0)
        val port = host.port
        host.close()
        assertEquals(DuelError.UNREACHABLE, assertFailsWith<DuelException> { DuelMatch.joinLan("127.0.0.1", 1, teamB, port) {} }.error)
    }

    @Test fun mensajesRarosNoRompenNada() {
        for (bad in listOf("", "PLAY", "PLAY\tx\tH", "PLAY\t1\tZ", "WELCOME", "WELCOME\ta|b", "HELLO\t1\t2\t%|1|SOL|", "WELCOME\tx|9999|SOL|")) {
            assertNull(DuelProtocol.decode(bad), bad)
        }
        assertNotEquals(null, DuelProtocol.decode("HELLO\t99\t2\tcualquier cosa"))
    }
}
