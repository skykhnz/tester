package com.ozgymusic.build

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONArray

object AppNotifications {
    const val MONITOR_ID = 71
    const val MONITOR_CHANNEL = "job-monitor"
    private fun manager(c: Context) = c.getSystemService(NotificationManager::class.java)
    private fun prefs(c: Context) = c.getSharedPreferences("notice-events", Context.MODE_PRIVATE)
    fun permitted(c: Context): Boolean = manager(c).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    fun channels(c: Context) {
        val channels = NoticeType.entries.map { type -> NotificationChannel(type.name, type.title,
            if (type == NoticeType.FAILURE) NotificationManager.IMPORTANCE_HIGH
            else if (type in setOf(NoticeType.CANCELLED, NoticeType.CONNECTION)) NotificationManager.IMPORTANCE_LOW
            else NotificationManager.IMPORTANCE_DEFAULT).apply { description = type.detail } }
        manager(c).createNotificationChannels(channels + listOf(
            NotificationChannel(MONITOR_CHANNEL, "Active Job Monitor", NotificationManager.IMPORTANCE_LOW).apply { description = "Shown only while monitoring a running PC operation"; setShowBadge(false) },
            NotificationChannel("test", "Notification Tests", NotificationManager.IMPORTANCE_DEFAULT)))
    }
    fun openJob(c: Context, id: String) = PendingIntent.getActivity(c, id.hashCode(),
        Intent(c, MainActivity::class.java).putExtra("job_id", id).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun build(c: Context, channel: String, title: String, text: String, job: String = ""): Notification =
        Notification.Builder(c, channel).setSmallIcon(R.drawable.ic_notification).setColor(0xFFBEDB43.toInt())
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(openJob(c, job)).setAutoCancel(true).build()
    fun watched(c: Context): String = prefs(c).getString("watched", "").orEmpty()
    fun watch(c: Context, id: String) { prefs(c).edit().putString("watched", id).apply() }
    @SuppressLint("MissingPermission") // permitted() checks both runtime permission and the system switch.
    @Synchronized fun completed(c: Context, job: Job) {
        val type = noticeType(job) ?: return
        val p = prefs(c)
        val seen = runCatching { JSONArray(p.getString("seen", "[]")).strings() }.getOrDefault(emptyList())
        if (job.id in seen) return
        p.edit().putString("seen", JSONArray((seen + job.id).takeLast(200)).toString()).commit()
        val settings = ConnectionStore(c).noticeSettings()
        if (!settings.enabled || type.name !in settings.types || !permitted(c)) return
        channels(c)
        val title = "${actionName(job.action)} ${when(job.status) { "success" -> "completed"; "cancelled" -> "cancelled"; "interrupted" -> "interrupted"; else -> "failed" }}"
        manager(c).notify(job.id.hashCode() and 0x3fffffff, build(c, type.name, title,
            "${job.elapsed()} · Open the app to view details", job.id))
    }
    @SuppressLint("MissingPermission")
    @Synchronized fun connection(c: Context, connected: Boolean) {
        val p = prefs(c); val had = p.contains("connected"); val previous = p.getBoolean("connected", false)
        p.edit().putBoolean("connected", connected).apply()
        val settings = ConnectionStore(c).noticeSettings()
        if (!had || previous == connected || !settings.enabled || NoticeType.CONNECTION.name !in settings.types || !permitted(c)) return
        channels(c)
        manager(c).notify(73, build(c, NoticeType.CONNECTION.name,
            if (connected) "PC connection restored" else "PC connection lost",
            if (connected) "The build server is reachable again." else "The operation may still be running. Monitoring will retry."))
    }
    @SuppressLint("MissingPermission")
    fun test(c: Context) {
        check(permitted(c)) { "Allow notifications in Android settings first." }
        channels(c); manager(c).notify(74, build(c, "test", "Ozgy Build Studio", "Test notification · notifications are working"))
    }
    fun monitoring(c: Context, job: Job?): Notification {
        channels(c)
        val stop = PendingIntent.getService(c, 72, Intent(c, JobMonitorService::class.java).setAction("stop"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(c, MONITOR_CHANNEL).setSmallIcon(R.drawable.ic_notification)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentTitle(job?.let { "${actionName(it.action)} · ${it.elapsed()}" } ?: "Monitoring PC operation")
            .setContentText(job?.stage?.takeIf { it.isNotBlank() } ?: "Waiting for status; the PC job runs independently")
            .setContentIntent(openJob(c, job?.id ?: watched(c))).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, "Stop Monitoring", stop).build()).build()
    }
    fun muted(c: Context, id: String) = prefs(c).getString("muted_job", "") == id
    fun mute(c: Context, id: String) { prefs(c).edit().putString("muted_job", id).apply() }
    fun clearMute(c: Context) { prefs(c).edit().remove("muted_job").apply() }
}
