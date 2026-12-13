package com.ozgymusic.build

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class NotificationSettingsTest {
    private lateinit var app: Application
    private lateinit var store: ConnectionStore
    private lateinit var manager: NotificationManager
    private fun job(id: String, status: String = "success") = Job(id, "build", status, "", 0.0, 1.0, null, "")
    @Before fun setup() {
        app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("connection", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("notice-events", Context.MODE_PRIVATE).edit().clear().commit()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        store = ConnectionStore(app)
        manager = app.getSystemService(NotificationManager::class.java)
        manager.cancelAll()
    }
    @Test fun onlySelectedEventsNotifyAndRepeatedPollingDoesNotDuplicate() {
        store.saveNoticeSettings(NoticeSettings(true, true, setOf(NoticeType.FAILURE.name)))
        AppNotifications.completed(app, job("a".repeat(32)))
        assertEquals(0, shadowOf(manager).allNotifications.size)
        val failure = job("b".repeat(32), "failed")
        AppNotifications.completed(app, failure)
        assertEquals(1, shadowOf(manager).allNotifications.size)
        val notification = shadowOf(manager).allNotifications.single()
        assertEquals(NoticeType.FAILURE.name, notification.channelId)
        assertEquals(failure.id, shadowOf(notification.contentIntent).savedIntent.getStringExtra("job_id"))
        manager.cancelAll()
        AppNotifications.completed(app, failure)
        assertEquals(0, shadowOf(manager).allNotifications.size)
    }
    @Test fun disabledOrDeniedNotificationsStaySilent() {
        AppNotifications.completed(app, job("c".repeat(32)))
        assertEquals(0, shadowOf(manager).allNotifications.size)
        store.saveNoticeSettings(NoticeSettings(enabled = true))
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AppNotifications.completed(app, job("d".repeat(32)))
        assertEquals(0, shadowOf(manager).allNotifications.size)
    }
    @Test fun workflowsAndNotificationChoicesPersistAndForgetDoesNotEraseThem() {
        val settings = NoticeSettings(true, false, setOf(NoticeType.CANCELLED.name))
        val workflows = listOf(SavedWorkflow("custom", "My Articles", setOf("article-last", "sitemap"), true))
        store.saveNoticeSettings(settings)
        store.saveWorkflows(workflows)
        store.forget()
        assertEquals(settings, ConnectionStore(app).noticeSettings())
        assertEquals(workflows, ConnectionStore(app).workflows())
        store.saveWorkflows(emptyList())
        assertTrue(ConnectionStore(app).workflows().isEmpty())
    }
    @Test fun connectionAlertsOnlyReportTransitionsWhenSelected() {
        store.saveNoticeSettings(NoticeSettings(true, true, setOf(NoticeType.CONNECTION.name)))
        AppNotifications.connection(app, true)
        assertEquals(0, shadowOf(manager).allNotifications.size)
        AppNotifications.connection(app, false)
        assertEquals(1, shadowOf(manager).allNotifications.size)
        manager.cancelAll()
        AppNotifications.connection(app, false)
        assertEquals(0, shadowOf(manager).allNotifications.size)
        AppNotifications.connection(app, true)
        assertEquals(1, shadowOf(manager).allNotifications.size)
    }
}
