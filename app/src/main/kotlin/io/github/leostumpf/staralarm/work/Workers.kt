package io.github.leostumpf.staralarm.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.leostumpf.staralarm.data.Repository
import io.github.leostumpf.staralarm.sky.Kind
import io.github.leostumpf.staralarm.sky.Settings
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object Scheduler {
    private const val DAILY = "daily-check"
    private const val WATCHDOG = "watchdog"

    /** Tägliche Meldung zur eingestellten Uhrzeit planen; der Wachhund sorgt dafür, dass die Kette nie abreißt. */
    fun ensure(ctx: Context, s: Settings, replace: Boolean = false) {
        val wm = WorkManager.getInstance(ctx)
        if (!s.notifyEnabled) {
            wm.cancelUniqueWork(DAILY)
            wm.cancelUniqueWork(WATCHDOG)
            return
        }
        wm.enqueueUniqueWork(
            DAILY,
            if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<DailyWorker>().setInitialDelay(delayToNext(s), TimeUnit.MILLISECONDS).build(),
        )
        wm.enqueueUniquePeriodicWork(
            WATCHDOG,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WatchdogWorker>(12, TimeUnit.HOURS).build(),
        )
    }

    fun delayToNext(s: Settings): Long {
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        var next = now.withHour(s.notifyHour).withMinute(s.notifyMinute).withSecond(0).withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next).toMillis()
    }

    fun scheduleSatAlert(ctx: Context, id: String, at: Long, title: String, text: String) {
        val delay = at - System.currentTimeMillis()
        if (delay < 0) return
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            "sat-$id",
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<SatAlertWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf("title" to title, "text" to text, "id" to id))
                .build(),
        )
    }
}

/** Läuft einmal täglich zur Meldezeit: Heute-Nacht-Meldung, Vorwarnungen, ISS-Wecker. */
class DailyWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val repo = Repository(applicationContext)
        val s = repo.currentSettings()
        try {
            runChecks(applicationContext, repo, s)
        } finally {
            // Nächsten Tag planen, auch wenn diesmal etwas schiefging.
            Scheduler.ensure(applicationContext, s, replace = true)
        }
        return Result.success()
    }

    companion object {
        suspend fun runChecks(ctx: Context, repo: Repository, s: Settings, force: Boolean = false) {
            if (!s.notifyEnabled && !force) return
            val plan = repo.plan(s, days = 2, refresh = true)
            val tonight = plan.nights.firstOrNull() ?: return
            val now = System.currentTimeMillis()

            val tonightId = "tonight@${tonight.date}"
            if (force || !repo.wasNotified(tonightId)) {
                Notifications.tonightMessage(tonight, s)?.let { (title, text) ->
                    Notifications.show(ctx, 1, Notifications.CH_TONIGHT, title, text)
                    repo.markNotified(listOf(tonightId))
                }
            }

            val horizon = now + s.advanceDays * 86_400_000L
            val upcoming = plan.specials.filter { it.time in now..horizon && it.score >= 75 && it.inFov != false }
            for (sp in upcoming) {
                if (repo.wasNotified(sp.id)) continue
                val (title, text) = Notifications.specialMessage(sp)
                Notifications.show(ctx, sp.id.hashCode(), Notifications.CH_EVENTS, title, text)
                repo.markNotified(listOf(sp.id))
            }

            if (s.satLeadMinutes > 0) {
                plan.nights.flatMap { it.sightings }
                    .filter { it.kind == Kind.SATELLITE && it.score >= 45 && it.start > now }
                    .filter { it.cloudPct == null || it.cloudPct <= s.maxCloudPct }
                    .forEach { sat ->
                        Scheduler.scheduleSatAlert(
                            ctx, sat.id, sat.start - s.satLeadMinutes * 60_000L,
                            "${sat.title} in ${s.satLeadMinutes} min", sat.detail,
                        )
                    }
            }
        }
    }
}

class WatchdogWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Scheduler.ensure(applicationContext, Repository(applicationContext).currentSettings())
        return Result.success()
    }
}

class SatAlertWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("id") ?: return Result.success()
        val repo = Repository(applicationContext)
        if (repo.wasNotified(id)) return Result.success()
        Notifications.show(
            applicationContext, id.hashCode(), Notifications.CH_SAT,
            inputData.getString("title").orEmpty(), inputData.getString("text").orEmpty(),
        )
        repo.markNotified(listOf(id))
        return Result.success()
    }
}
