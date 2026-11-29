package io.github.leostumpf.staralarm.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.leostumpf.staralarm.MainActivity
import io.github.leostumpf.staralarm.R
import io.github.leostumpf.staralarm.sky.FieldOfView
import io.github.leostumpf.staralarm.sky.Fmt
import io.github.leostumpf.staralarm.sky.Kind
import io.github.leostumpf.staralarm.sky.Night
import io.github.leostumpf.staralarm.sky.Settings
import io.github.leostumpf.staralarm.sky.Sighting
import io.github.leostumpf.staralarm.sky.Special

object Notifications {
    const val CH_TONIGHT = "tonight"
    const val CH_EVENTS = "events"
    const val CH_SAT = "satellite"

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_TONIGHT, "Heute Nacht", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Tägliche Meldung, wenn sich das Teleskop heute lohnt"
        })
        nm.createNotificationChannel(NotificationChannel(CH_EVENTS, "Besondere Ereignisse", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Vorwarnung für Finsternisse, Oppositionen, enge Begegnungen"
        })
        nm.createNotificationChannel(NotificationChannel(CH_SAT, "Raumstation-Überflüge", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Kurz vor einem sichtbaren ISS-/Tiangong-Überflug"
        })
    }

    private fun allowed(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(ctx: Context, id: Int, channel: String, title: String, text: String) {
        if (!allowed(ctx)) return
        val intent = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text.lineSequence().firstOrNull())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(intent)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(id, n)
        } catch (_: SecurityException) {
        }
    }

    /** Was heute Nacht gemeldet würde – null, wenn nichts die Schwelle erreicht oder es zu bewölkt ist. */
    fun tonightMessage(night: Night, s: Settings): Pair<String, String>? {
        val good = night.sightings
            .filter { it.kind != Kind.SATELLITE && it.score >= s.minScore }
            .filter { it.cloudPct == null || it.cloudPct <= s.maxCloudPct }
        if (good.isEmpty()) return null
        if (s.useWeather && night.cloudPct != null && night.cloudPct > s.maxCloudPct && good.all { it.cloudPct == null }) return null
        val names = good.take(3).joinToString(", ") { shortName(it) }
        val cloud = night.cloudPct?.let { " · Wolken ~$it %" } ?: ""
        val lines = good.take(6).joinToString("\n") { line(it) }
        return "Heute lohnt sich's: $names" to "$lines\nMond: ${night.moonPhaseName}, ${(night.moonIllum * 100).toInt()} %$cloud"
    }

    fun line(it: Sighting): String {
        val cloud = it.cloudPct?.let { c -> " ☁$c %" } ?: ""
        return "${Fmt.range(it.start, it.end)} ${shortName(it)} – best ${Fmt.time(it.best)} im ${FieldOfView.compass(it.bestAz)}, ${it.bestAlt.toInt()}°$cloud"
    }

    private fun shortName(s: Sighting) = s.title.substringBefore(" (")

    fun specialMessage(sp: Special): Pair<String, String> {
        val where = when (sp.inFov) {
            true -> "Im Sichtfeld deines Balkons."
            false -> "Achtung: außerhalb deines Sichtfelds."
            null -> ""
        }
        return "Bald: ${sp.title}" to "${Fmt.dayYear(sp.time)}, ${Fmt.time(sp.time)}. ${sp.detail} $where".trim()
    }
}
