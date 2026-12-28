package com.pokevault.core.duel

import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val FRAME = 1f / 60

private fun fighter(name: String = "x", hp: Int = 100, clan: Clan = Clan.NEUTRO) = Fighter(name, hp, clan)

class ArenaTest {
    private val a = ArrayDeque<Message>()
    private val b = ArrayDeque<Message>()
    private fun pair(mine: List<Fighter>, theirs: List<Fighter>, seed: Int = 1) =
        ArenaGame(mine, theirs, MemoryLink(a, b), Random(seed)) to ArenaGame(theirs, mine, MemoryLink(b, a), Random(seed + 1))

    private fun ArenaGame.run(seconds: Float) { repeat((seconds * 60).toInt()) { step(FRAME) } }
    private fun ArenaGame.firstReady(): Orb {
        repeat(600) { step(FRAME); field.orbs.firstOrNull { it.state == OrbState.READY }?.let { return it } }
        error("Ninguna chispa")
    }

    @Test fun unaChispaCruzaYDaEnLaCartaApuntada() {
        val (me, rival) = pair(List(3) { fighter() }, List(3) { fighter() })
        rival.run(3.1f)
        assertTrue(me.launch(me.firstReady().id, 0.9f))
        rival.run(3f)
        assertEquals(listOf(false, false, true), rival.field.cards.map { it.life < it.fighter.maxLife })
        me.step(FRAME)
        assertEquals(rival.field.cards.map { it.life }, me.rivalLife)
        assertTrue(me.takeFx().any { it is Fx.RivalHurt })
    }

    @Test fun explotarlaODevolverla() {
        val (me, rival) = pair(listOf(fighter()), listOf(fighter()))
        rival.run(3.1f)
        me.launch(me.firstReady().id, 0.5f)
        rival.run(1f)
        val coming = rival.field.orbs.first { it.state == OrbState.INCOMING }
        assertTrue(rival.launch(coming.id, 0.5f))
        me.step(FRAME)
        val back = me.field.orbs.first { it.state == OrbState.INCOMING }
        assertEquals(1, back.bounces)
        assertTrue(back.power > coming.power)
        assertTrue(me.pop(back.id))
        assertFalse(me.pop(back.id))
        me.run(3f); rival.run(3f)
        assertEquals(1000, me.field.lifeLeft)
        assertEquals(1000, rival.field.lifeLeft)
        assertTrue(me.field.energy > 0 && rival.field.energy > 0)
    }

    @Test fun elClanPegaMas() {
        val (me, rival) = pair(listOf(fighter(clan = Clan.SOL)), listOf(fighter(clan = Clan.BOSQUE)))
        rival.run(3.1f)
        val o = me.firstReady()
        me.launch(o.id, 0.5f)
        rival.run(3f)
        assertEquals(o.power * 3 / 2, rival.field.cards[0].fighter.maxLife - rival.field.cards[0].life)
    }

    @Test fun elSuperHayQueRomperloConDosToques() {
        val (me, rival) = pair(List(3) { fighter() }, List(3) { fighter() })
        assertFalse(me.superShot())
        rival.run(3.1f); me.run(3.1f)
        repeat(13) { rival.field.receive(Shot(Clan.SOL, 10, 0.5f, 0.5f, 0, 1)); rival.pop(rival.field.orbs.last().id) }
        assertTrue(rival.superShot())
        me.step(FRAME)
        val big = me.field.orbs.filter { it.state == OrbState.INCOMING }
        assertEquals(3, big.size)
        assertTrue(big[0].big)
        me.pop(big[0].id)
        assertTrue(big[0] in me.field.orbs)
        me.launch(big[0].id, 0.5f) // tampoco se devuelve: el segundo toque la rompe
        assertFalse(big[0] in me.field.orbs)
    }

    @Test fun siElRivalNoContestaAlFinalSeAcaba() {
        val (me, _) = pair(listOf(fighter()), listOf(fighter()))
        me.run(ArenaGame.MATCH_S + 4)
        assertEquals(Phase.COUNTING, me.phase)
        assertNull(me.ended)
        me.run(13f)
        assertEquals(DuelError.LOST, me.ended)
    }

    @Test fun volverDeSegundoPlanoRecuperaElTiempo() {
        val (me, rival) = pair(listOf(fighter()), listOf(fighter()))
        me.run(3.1f); rival.run(3.1f)
        me.launch(me.firstReady().id, 0.5f)
        rival.step(20f)
        assertTrue(rival.field.lifeLeft < 1000)
        assertTrue(rival.timeLeft < 71)
    }

    private fun play(x: List<Fighter>, y: List<Fighter>, lx: Level, ly: Level, seed: Int, check: (ArenaGame, ArenaGame, Float) -> Unit) {
        a.clear(); b.clear()
        val (gx, gy) = pair(x, y, seed)
        val r = Random(seed)
        val bx = Bot(gx, lx, r); val by = Bot(gy, ly, r)
        var t = 0f
        while (gx.outcome == null || gy.outcome == null) {
            bx.step(FRAME); by.step(FRAME); t += FRAME
            check(t < 120)
        }
        check(gx, gy, t)
    }

    @Test fun lasPartidasAcabanYLosDosVenElMismoResultado() {
        val r = Random(5)
        val times = mutableListOf<Float>()
        repeat(200) { n ->
            fun team() = List(1 + r.nextInt(3)) { fighter(hp = r.nextInt(0, 350), clan = Clan.entries.random(r)) }
            play(team(), team(), Level.entries.random(r), Level.entries.random(r), n) { x, y, t ->
                val mirrored = when (x.outcome!!) { Outcome.WIN -> Outcome.LOSE; Outcome.LOSE -> Outcome.WIN; Outcome.DRAW -> Outcome.DRAW }
                assertEquals(mirrored, y.outcome)
                times += t
            }
        }
        println("duración: mediana ${times.sorted()[100]} s, de ${times.min()} a ${times.max()}")
    }

    /** Una conexión mala: cada mensaje tarda entre 0,2 y 1,2 segundos, pero llegan en orden. */
    private class SlowLink(private val out: ArrayDeque<Pair<Float, Message>>, private val into: ArrayDeque<Pair<Float, Message>>, private val r: Random) : Link {
        var now = 0f
        override val ended: DuelError? = null
        override fun send(m: Message) { out.addLast(maxOf(out.lastOrNull()?.first ?: 0f, now + 0.2f + r.nextFloat()) to m) }
        override fun poll(): Message? = into.firstOrNull()?.takeIf { it.first <= now }?.let { into.removeFirst().second }
    }

    @Test fun conMalaConexionElResultadoSigueSiendoElMismo() {
        repeat(100) { n ->
            val r = Random(n)
            val q1 = ArrayDeque<Pair<Float, Message>>(); val q2 = ArrayDeque<Pair<Float, Message>>()
            val la = SlowLink(q1, q2, r); val lb = SlowLink(q2, q1, r)
            val x = ArenaGame(List(3) { fighter() }, List(3) { fighter() }, la, r); val y = ArenaGame(List(3) { fighter() }, List(3) { fighter() }, lb, r)
            val bx = Bot(x, Level.NORMAL, r); val by = Bot(y, Level.NORMAL, r)
            while (x.outcome == null || y.outcome == null) {
                la.now += FRAME; lb.now += FRAME
                check(la.now < 120)
                bx.step(FRAME); by.step(FRAME)
            }
            assertNull(x.ended); assertNull(y.ended)
            assertEquals(x.outcome == Outcome.DRAW, x.outcome == y.outcome)
        }
    }

    @Test fun jugarBienImportaMasQueLasCartas() {
        fun wins(x: Int, y: Int, lx: Level, ly: Level): Int {
            var w = 0; var total = 0f
            repeat(200) { n -> play(List(3) { fighter(hp = x) }, List(3) { fighter(hp = y) }, lx, ly, n) { g, _, t -> if (g.outcome == Outcome.WIN) w++; total += t } }
            println("PS $x ($lx) contra PS $y ($ly): gana ${w / 2} %, ${total / 200} s")
            return w / 2
        }
        assertTrue(wins(60, 300, Level.NORMAL, Level.NORMAL) in 25..75)
        assertTrue(wins(60, 300, Level.HARD, Level.NORMAL) > 60)
        assertTrue(wins(300, 60, Level.HARD, Level.NORMAL) > 60)
        assertTrue(wins(100, 100, Level.NORMAL, Level.EASY) > 70)
    }

    @Test fun practicaConRevancha() {
        val p = Practice(List(3) { fighter() }, List(3) { fighter() }, Level.HARD, Random(2))
        repeat(60 * 110) { p.step(FRAME) }
        assertEquals(Outcome.LOSE, p.game.outcome)
        p.game.rematch()
        repeat(5) { p.step(FRAME) }
        assertEquals(Phase.COUNTDOWN, p.game.phase)
        assertEquals(1000, p.game.field.lifeLeft)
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
    private val teamA = listOf(Fighter("Ñandú | raro\t1", 90, Clan.SOL, "https://assets.tcgdex.net/es/x/1"), Fighter("Dos", 200, Clan.MAR))
    private val teamB = listOf(Fighter("Uno", 60, Clan.BOSQUE, "http://malo.example/x"), Fighter("Dos", 120, Clan.NEUTRO), Fighter("Tres", 70, Clan.SOL))

    @Test fun partidaPorWifiYRevancha() {
        val host = LanHost(9, port = 0)
        val accepted = CompletableFuture.supplyAsync { host.accept(teamA) }
        val b = DuelMatch.joinLan("127.0.0.1", 9, teamB, host.port)
        playTwice(accepted.get(5, TimeUnit.SECONDS), b)
    }

    /**
     * Por internet, contra servidores de verdad. Solo si se pide, para que las pruebas normales no
     * dependan de nadie: DUEL_TEST_BROKERS=public, o servidor:puerto sin cifrar.
     */
    private val brokers = System.getenv("DUEL_TEST_BROKERS")?.takeIf { it.isNotBlank() }?.let { v ->
        if (v == "public") Relay.PUBLIC
        else v.split(",").map { Relay.Broker(it.substringBefore(":"), it.substringAfter(":").toInt(), tls = false) }
    }

    @Test fun partidaPorInternetYRevancha() {
        for (broker in (brokers ?: return).indices) {
            // Con el primero de la lista caído se usa el siguiente.
            val list = brokers.mapIndexed { i, x -> if (i < broker) Relay.Broker("127.0.0.1", 9, tls = false) else x }
            val host = Relay.host(list)
            println("${list[broker].host}: sala ${host.code}")
            val accepted = CompletableFuture.supplyAsync { host.accept(teamA) }
            val b = Relay.join(host.code, teamB, list)
            playTwice(accepted.get(10, TimeUnit.SECONDS), b)
        }
    }

    @Test fun porInternetSinNadieEnLaSalaLoDice() {
        val list = brokers ?: return
        assertEquals(DuelError.UNREACHABLE, assertFailsWith<DuelException> { Relay.join(RoomCode.newOnline(0), teamB, list) }.error)
    }

    @Test fun sinInternetLoDice() {
        val dead = listOf(Relay.Broker("127.0.0.1", 9, tls = false))
        assertEquals(DuelError.NO_INTERNET, assertFailsWith<DuelException> { Relay.host(dead) }.error)
        assertEquals(DuelError.NO_INTERNET, assertFailsWith<DuelException> { Relay.join(RoomCode.newOnline(0), teamB, dead) }.error)
    }

    /** Dos partidas completas, con el tiempo del juego acelerado ocho veces respecto al de la red. */
    private fun playTwice(la: DuelMatch, lb: DuelMatch) {
        assertEquals(teamA[0], lb.rivalTeam[0])
        assertNull(la.rivalTeam[0].imageUrl)
        la.start(); lb.start()
        val r = Random(1)
        val a = ArenaGame(la.myTeam, la.rivalTeam, la, r); val b = ArenaGame(lb.myTeam, lb.rivalTeam, lb, r)
        assertEquals(2, b.field.cards.size)
        val pa = Bot(a, Level.HARD, r); val pb = Bot(b, Level.NORMAL, r)
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(60)
        fun until(done: () -> Boolean) {
            while (!done()) {
                check(System.nanoTime() < end) { "Sin terminar: ${a.phase} ${b.phase} ${a.ended} ${b.ended}" }
                pa.step(FRAME * 2); pb.step(FRAME * 2)
                Thread.sleep(4)
            }
        }
        repeat(2) { n ->
            until { a.outcome != null && b.outcome != null }
            assertNull(a.ended); assertNull(b.ended)
            assertEquals(a.outcome == Outcome.DRAW, b.outcome == a.outcome)
            if (n == 0) {
                a.rematch()
                until { a.outcome == null && b.outcome == null }
            }
        }
        la.leave()
        while (lb.ended == null) { Thread.sleep(5); check(System.nanoTime() < end) }
        assertEquals(DuelError.LEFT, lb.ended)
    }

    @Test fun unaSalaEquivocadaNoEntraPeroLaBuenaSi() {
        val host = LanHost(4, port = 0)
        val accepted = CompletableFuture.supplyAsync { host.accept(teamA) }
        assertEquals(DuelError.WRONG_ROOM, assertFailsWith<DuelException> { DuelMatch.joinLan("127.0.0.1", 5, teamB, host.port) }.error)
        DuelMatch.joinLan("127.0.0.1", 4, teamB, host.port)
        accepted.get(5, TimeUnit.SECONDS)
    }

    @Test fun siNadieEsperaLoDice() {
        val host = LanHost(1, port = 0)
        val port = host.port
        host.close()
        assertEquals(DuelError.UNREACHABLE, assertFailsWith<DuelException> { DuelMatch.joinLan("127.0.0.1", 1, teamB, port) }.error)
    }

    @Test fun mensajesRarosNoRompenNada() {
        for (bad in listOf("", "LAUNCH", "LAUNCH\t1\tSOL\t9999\t0\t0\t0\t1", "LAUNCH\t1\tZ\t9\t0\t0\t0\t1", "LIFE\t1", "FINAL\t1\t5000", "WELCOME", "WELCOME\ta|b", "HELLO\t2\t2\t%|1|SOL|", "WELCOME\tx|9999|SOL|")) {
            assertNull(DuelProtocol.decode(bad), bad)
        }
        assertNotNull(DuelProtocol.decode("HELLO\t99\t2\tcualquier cosa"))
        val shot = Message.Launch(3, Shot(Clan.MAR, 20, 0.25f, 0.75f, 2, 1))
        assertEquals(shot, DuelProtocol.decode(DuelProtocol.encode(shot)))
    }
}
