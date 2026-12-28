package com.pokevault.scanner.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.pokevault.core.duel.Fx
import com.pokevault.core.duel.Outcome
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Efectos de sonido fabricados con fórmulas: no hay archivos de audio en la app. */
internal class ArenaSounds(context: Context, enabled: Boolean) {
    /** Notas que suben o bajan: frecuencia inicial y final en Hz, y duración en segundos. */
    private class Note(val from: Double, val to: Double, val seconds: Double, val noise: Double = 0.0)

    private enum class Effect(val notes: List<Note>) {
        LAUNCH(listOf(Note(420.0, 980.0, 0.11))),
        RETURN(listOf(Note(500.0, 1300.0, 0.08), Note(900.0, 1700.0, 0.08))),
        POP(listOf(Note(1100.0, 380.0, 0.07, 0.15))),
        CRACK(listOf(Note(300.0, 500.0, 0.06, 0.4))),
        HIT(listOf(Note(210.0, 70.0, 0.2, 0.45))),
        SCORE(listOf(Note(780.0, 780.0, 0.05), Note(1170.0, 1170.0, 0.08))),
        GIFT(listOf(Note(660.0, 660.0, 0.07), Note(880.0, 880.0, 0.07), Note(1320.0, 1320.0, 0.14))),
        SUPER(listOf(Note(200.0, 1400.0, 0.4, 0.1))),
        WIN(listOf(Note(523.0, 523.0, 0.13), Note(659.0, 659.0, 0.13), Note(784.0, 784.0, 0.13), Note(1175.0, 1175.0, 0.35))),
        LOSE(listOf(Note(440.0, 415.0, 0.2), Note(370.0, 330.0, 0.35))),
    }

    private val pool: SoundPool? = if (!enabled) null else SoundPool.Builder().setMaxStreams(6)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .build()
    private val ids = java.util.concurrent.ConcurrentHashMap<Effect, Int>()

    init {
        val pool = pool
        if (pool != null) thread(isDaemon = true) {
            runCatching {
                for (e in Effect.entries) {
                    val file = File(context.cacheDir, "choque_${e.name.lowercase()}.wav")
                    file.writeBytes(wav(e.notes))
                    ids[e] = pool.load(file.path, 1)
                }
            }
        }
    }

    fun play(fx: List<Fx>) = fx.mapNotNullTo(mutableSetOf()) {
        when (it) {
            is Fx.Launched -> if (it.returned) Effect.RETURN else Effect.LAUNCH
            is Fx.Popped -> Effect.POP
            is Fx.Cracked, is Fx.Blocked -> Effect.CRACK
            is Fx.Hit -> Effect.HIT
            is Fx.RivalHurt -> Effect.SCORE
            is Fx.Opened, Fx.SuperReady -> Effect.GIFT
            Fx.SuperFired -> Effect.SUPER
            is Fx.Knockout, is Fx.RivalKnockout -> null
        }
    }.forEach(::play)

    fun finish(o: Outcome?) = play(if (o == Outcome.LOSE) Effect.LOSE else Effect.WIN)

    private fun play(e: Effect) {
        ids[e]?.let { pool?.play(it, 0.6f, 0.6f, 1, 0, 1f) }
    }

    fun release() { pool?.release() }

    private fun wav(notes: List<Note>): ByteArray {
        val samples = notes.flatMap { n ->
            val count = (n.seconds * RATE).toInt()
            var phase = 0.0
            List(count) { i ->
                val k = i.toDouble() / count
                phase += 2 * PI * (n.from + (n.to - n.from) * k) / RATE
                val fade = minOf(1.0, i / 60.0) * (1 - k)
                val tone = sin(phase) + 0.3 * sin(2 * phase)
                ((tone * (1 - n.noise) + (Random.nextDouble() * 2 - 1) * n.noise) * fade * 0.6 * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()
            }
        }
        val bytes = samples.size * 2
        return ByteBuffer.allocate(44 + bytes).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + bytes); put("WAVEfmt ".toByteArray())
            putInt(16); putShort(1); putShort(1); putInt(RATE); putInt(RATE * 2); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(bytes)
            samples.forEach(::putShort)
        }.array()
    }

    private companion object {
        const val RATE = 22_050
    }
}
