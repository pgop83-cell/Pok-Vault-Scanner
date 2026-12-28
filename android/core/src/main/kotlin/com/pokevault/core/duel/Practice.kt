package com.pokevault.core.duel

import kotlin.random.Random

enum class Level(val label: String, internal val defend: Float, internal val giveBack: Float, internal val slowness: Float) {
    EASY("Fácil", 0.30f, 0.15f, 1.5f),
    NORMAL("Normal", 0.55f, 0.35f, 0.7f),
    HARD("Difícil", 0.78f, 0.55f, 0.25f),
}

/** Partida contra la app: el rival juega en otro campo de verdad, con las mismas reglas. */
class Practice(mine: List<Fighter>, theirs: List<Fighter>, level: Level, random: Random = Random.Default) {
    private val a = ArrayDeque<Message>()
    private val b = ArrayDeque<Message>()
    val game = ArenaGame(mine, theirs, MemoryLink(a, b), random)
    private val bot = Bot(ArenaGame(theirs, mine, MemoryLink(b, a), random), level, random)

    fun step(seconds: Float) {
        game.step(seconds)
        bot.step(seconds)
    }
}

internal class MemoryLink(private val inbox: ArrayDeque<Message>, private val outbox: ArrayDeque<Message>) : Link {
    override fun send(m: Message) { outbox.addLast(m) }
    override fun poll(): Message? = inbox.removeFirstOrNull()
    override val ended: DuelError? = null
}

/** Juega como un niño: tarda en reaccionar y no llega a todo. */
internal class Bot(val game: ArenaGame, private val level: Level, private val random: Random) {
    private class Plan(var wait: Float, val act: () -> Unit)
    private val plans = mutableMapOf<Int, Plan>()

    fun step(seconds: Float) {
        game.step(seconds)
        game.takeFx()
        if (game.phase == Phase.FINISHED) {
            plans.clear()
            if (game.rivalWantsRematch) game.rematch()
            return
        }
        if (game.phase != Phase.PLAYING) return
        for (o in game.field.orbs) {
            if (o.state != OrbState.OUTGOING && o.id !in plans) plans[o.id] = plan(o)
        }
        val present = game.field.orbs.mapTo(HashSet()) { it.id }
        plans.keys.retainAll(present)
        val due = plans.values.filter { it.wait -= seconds; it.wait <= 0f }
        due.forEach {
            it.wait = Float.MAX_VALUE
            it.act()
        }
        if (game.field.energy >= 1f && random.nextFloat() < seconds / (1f + level.slowness)) game.superShot()
        if (game.field.gift != null && random.nextFloat() < seconds * level.defend * 0.4f) game.openGift()
    }

    private fun plan(o: Orb): Plan {
        val aim = { game.rivalLife.indices.filter { game.rivalLife[it] > 0 }.randomOrNull(random)?.let { (it + 0.5f) / game.rivalLife.size } ?: 0.5f }
        if (o.state == OrbState.READY) return Plan(0.2f + random.nextFloat() * 1.3f * level.slowness) { game.launch(o.id, aim()) }
        val reaction = 0.6f + random.nextFloat() * 0.8f
        return when {
            random.nextFloat() > level.defend -> Plan(Float.MAX_VALUE) {}
            random.nextFloat() < level.giveBack -> Plan(reaction) { game.launch(o.id, aim()) }
            else -> Plan(reaction) { repeat(2) { game.pop(o.id) } }
        }
    }
}
