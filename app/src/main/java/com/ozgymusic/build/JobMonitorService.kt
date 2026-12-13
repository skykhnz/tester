package com.ozgymusic.build

import android.app.NotificationManager
import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.*

class JobMonitorService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var polling: kotlinx.coroutines.Job? = null
    override fun onBind(intent: Intent?): IBinder? = null
    @SuppressLint("MissingPermission") // Permission is checked at entry and before each notification update.
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") {
            runningJob?.let { AppNotifications.mute(this, it) }
            stopSelf(); return START_NOT_STICKY
        }
        val id = intent?.getStringExtra("job_id").orEmpty()
        if (!Regex("[0-9a-f]{32}").matches(id) || !ConnectionStore(this).noticeSettings().let { it.enabled && it.background } || !AppNotifications.permitted(this)) {
            stopSelf(); return START_NOT_STICKY
        }
        runningJob = id
        val notification = AppNotifications.monitoring(this, null)
        if (Build.VERSION.SDK_INT >= 29) startForeground(AppNotifications.MONITOR_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(AppNotifications.MONITOR_ID, notification)
        AppNotifications.watch(this, id)
        polling?.cancel()
        polling = scope.launch {
            var failures = 0
            while (isActive) {
                val store = ConnectionStore(this@JobMonitorService)
                if (!store.noticeSettings().let { it.enabled && it.background } || !AppNotifications.permitted(this@JobMonitorService) || store.url.isBlank()) { stopSelf(); break }
                try {
                    val api = RemoteApi(store.url, store.token())
                    val status = api.request("/status")
                    val active = status.optJSONObject("active")?.let { Job.parse(it) }
                    failures = 0; AppNotifications.connection(this@JobMonitorService, true)
                    if (active?.id == id) {
                        getSystemService(NotificationManager::class.java).notify(AppNotifications.MONITOR_ID, AppNotifications.monitoring(this@JobMonitorService, active))
                    } else {
                        val rows = api.request("/history").getJSONArray("jobs")
                        val completed = (0 until rows.length()).map { Job.parse(rows.getJSONObject(it)) }.find { it.id == id && !it.running }
                        if (completed != null) { AppNotifications.completed(this@JobMonitorService, completed); stopSelf(); break }
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) {
                    failures++
                    if (failures >= 3) AppNotifications.connection(this@JobMonitorService, false)
                }
                delay(if (failures > 2) 30000 else 8000)
            }
        }
        return START_NOT_STICKY
    }
    override fun onTimeout(startId: Int, fgsType: Int) {
        runningJob?.let { AppNotifications.mute(this, it) }
        stopSelf()
    }
    override fun onDestroy() {
        polling?.cancel(); scope.cancel(); runningJob = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
    companion object {
        var runningJob: String? = null
            private set
        fun ensure(c: Context, id: String) {
            val settings = ConnectionStore(c).noticeSettings()
            if (!settings.enabled || !settings.background || !AppNotifications.permitted(c) || runningJob == id || AppNotifications.muted(c, id)) return
            c.startForegroundService(Intent(c, JobMonitorService::class.java).putExtra("job_id", id))
        }
        fun stop(c: Context) { c.stopService(Intent(c, JobMonitorService::class.java)) }
    }
}
