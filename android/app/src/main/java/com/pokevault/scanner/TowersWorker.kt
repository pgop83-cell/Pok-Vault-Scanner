package com.pokevault.scanner

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.pokevault.scanner.data.TowersMatch
import com.pokevault.scanner.data.TowersStore
import java.util.concurrent.TimeUnit

/**
 * Mira cada media hora, con la app cerrada, si el rival ha respondido, y avisa. De paso vuelve a dejar mi
 * jugada en el buzón si se había perdido. Solo está en marcha mientras hay alguna partida esperando.
 */
class TowersWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val store = TowersStore.of(applicationContext)
        for (m in store.matches.value.filter { it.waiting }) {
            runCatching { store.sync(m.code) }
            store.find(m.code)?.takeIf { !it.waiting && it.broken == null }?.let { notify(applicationContext, it) }
        }
        schedule(applicationContext)
        return Result.success()
    }

    companion object {
        private const val WORK = "torres"
        private const val CHANNEL = "torres"
        const val OPEN_TOWERS = "abrir_torres"

        /** Enciende o apaga la vigilancia según haya partidas esperando. */
        fun schedule(context: Context) {
            val manager = WorkManager.getInstance(context)
            if (TowersStore.of(context).matches.value.none { it.waiting }) {
                manager.cancelUniqueWork(WORK)
                return
            }
            val request = PeriodicWorkRequestBuilder<TowersWorker>(30, TimeUnit.MINUTES)
                .setInitialDelay(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            manager.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun clearNotice(context: Context, code: String) = NotificationManagerCompat.from(context).cancel(code.hashCode())

        private fun notify(context: Context, m: TowersMatch) {
            if (Build.VERSION.SDK_INT >= 26) {
                context.getSystemService(NotificationManager::class.java)
                    .createNotificationChannel(NotificationChannel(CHANNEL, "Turnos de Guerra de Torres", NotificationManager.IMPORTANCE_DEFAULT))
            }
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java).putExtra(OPEN_TOWERS, true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val text = if (m.letter.game.over) "Ha terminado tu partida contra ${m.nick}. ¡Mira cómo ha quedado!" else "${m.nick} ha atacado tus torres. ¡Defiéndelas!"
            val n = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_tower)
                .setContentTitle(if (m.letter.game.over) "Guerra de Torres" else "¡Te toca en Guerra de Torres!").setContentText(text)
                .setContentIntent(open).setAutoCancel(true).build()
            // Sin permiso de avisos simplemente no sale.
            try {
                NotificationManagerCompat.from(context).notify(m.code.hashCode(), n)
            } catch (_: SecurityException) {
            }
        }
    }
}
