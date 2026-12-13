package com.ozgymusic.build

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class StudioState(
    val url: String = "", val token: String = "", val draftUrl: String = "", val draftToken: String = "",
    val connected: Boolean = false, val checking: Boolean = false, val submitting: Boolean = false,
    val connectionError: String = "", val error: String = "", val notice: String = "",
    val active: Job? = null, val history: List<Job> = emptyList(), val archives: List<String> = emptyList(),
    val log: String = "", val logTruncated: Boolean = false, val selectedJob: String = "",
    val tab: Int = 4, val sections: Set<String> = setOf("all"), val force: Boolean = false,
    val lastContact: Long = 0, val logMode: LogMode = LogMode.COMPACT,
    val diskTotalBytes: Long = 0,
    val desktopBusy: Boolean = false, val serverVersion: Int = 1, val diskFreeBytes: Long = 0,
    val actions: Set<String> = setOf("build", "deploy", "build_deploy", "sync", "video", "indexnow"),
    val features: Set<String> = emptySet(), val workflows: List<SavedWorkflow> = emptyList(),
    val notices: NoticeSettings = NoticeSettings(), val notificationPermission: Boolean = false,
    val checkingReady: Boolean = false, val readyChecks: List<ReadyCheck> = emptyList(), val readyError: String = "",
    val logQuery: String = "", val follow: Boolean = true, val keepAwake: Boolean = false
) {
    val ready get() = connected && !checking && !submitting && active == null && !desktopBusy
    val displayedJob get() = history.find { it.id == selectedJob } ?: active?.takeIf { it.id == selectedJob }
}

class BuildViewModel(application: Application) : AndroidViewModel(application) {
    var pendingFullLogId = ""
    private val store = ConnectionStore(application)
    var state by mutableStateOf(StudioState())
        private set
    init {
        val restored = runCatching { store.token() }
        state = state.copy(url = store.url, token = restored.getOrDefault(""), draftUrl = store.url,
            draftToken = restored.getOrDefault(""), sections = store.sections(), workflows = store.workflows(),
            notices = store.noticeSettings(), notificationPermission = AppNotifications.permitted(application),
            connectionError = if (restored.isFailure) "Saved pairing cannot be decrypted. Pair this phone again." else "")
    }
    private fun update(change: (StudioState) -> StudioState) { state = change(state) }
    fun tab(value: Int) { require(value in BUILD_TAB..4); update { it.copy(tab = value) } }
    fun section(key: String) {
        val selected = toggleSection(state.sections, key)
        store.saveSections(selected); update { it.copy(sections = selected) }
    }
    fun preset(ids: Set<String>) { store.saveSections(ids); update { it.copy(sections = ids) } }
    fun loadWorkflow(workflow: SavedWorkflow) {
        if (!validSections(workflow.sections)) { error("This workflow has invalid sections."); return }
        preset(workflow.sections); update { it.copy(force = workflow.force, notice = "${workflow.name} loaded. Nothing started.") }
    }
    fun saveWorkflow(name: String, id: String? = null): Boolean {
        val label = name.trim()
        if (label.isEmpty() || label.length > 40 || !validSections(state.sections)) { error("Use a name of 1–40 characters and a valid build selection."); return false }
        val rows = state.workflows.filter { it.id != id }
        if (rows.any { it.name.equals(label, true) }) { error("A workflow with this name already exists."); return false }
        val workflow = SavedWorkflow(id ?: UUID.randomUUID().toString(), label, state.sections, state.force)
        store.saveWorkflows(rows + workflow); update { it.copy(workflows = rows + workflow, notice = "Workflow saved.") }
        return true
    }
    fun deleteWorkflow(id: String) {
        val rows = state.workflows.filter { it.id != id }; store.saveWorkflows(rows); update { it.copy(workflows = rows) }
    }
    fun renameWorkflow(id: String, name: String) {
        val label = name.trim()
        if (label.isBlank() || label.length > 40 || state.workflows.any { it.id != id && it.name.equals(label, true) }) { error("Choose a unique name of 1–40 characters."); return }
        val rows = state.workflows.map { if (it.id == id) it.copy(name = label) else it }
        store.saveWorkflows(rows); update { it.copy(workflows = rows, notice = "Workflow renamed.") }
    }
    fun noticeSettings(value: NoticeSettings) {
        if (value.enabled && (!state.notices.enabled || value.background && !state.notices.background)) AppNotifications.clearMute(getApplication())
        store.saveNoticeSettings(value)
        update { it.copy(notices = value, notificationPermission = AppNotifications.permitted(getApplication())) }
        if (!value.enabled || !value.background) JobMonitorService.stop(getApplication())
        else state.active?.let { monitor(it) }
    }
    fun refreshNotificationPermission() { update { it.copy(notificationPermission = AppNotifications.permitted(getApplication())) } }
    fun testNotification() { runCatching { AppNotifications.test(getApplication()) }.onFailure { error(it.message.orEmpty()) } }
    private fun monitor(job: Job) {
        if (state.notices.enabled) AppNotifications.watch(getApplication(), job.id)
        runCatching { JobMonitorService.ensure(getApplication(), job.id) }.onFailure {
            update { s -> s.copy(notice = "Background monitoring could not start. Keep the app open for live updates.") }
        }
    }
    fun checkReadiness() {
        if (state.checkingReady) return
        update { it.copy(checkingReady = true, readyError = "", readyChecks = emptyList()) }
        val sections = state.sections
        viewModelScope.launch {
            try {
                check("readiness" in state.features) { "Update and restart the PC mobile server to enable readiness checks." }
                val result = RemoteApi(state.url, state.token).request("/readiness", JSONObject().put("sections", JSONArray(sections.toList())))
                val rows = result.getJSONArray("checks")
                update { it.copy(readyChecks = (0 until rows.length()).map { i -> rows.getJSONObject(i).let { row -> ReadyCheck(row.getString("title"), row.getString("status"), row.getString("detail")) } }) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { update { it.copy(readyError = e.message ?: "Readiness check failed.") } }
            finally { update { it.copy(checkingReady = false) } }
        }
    }
    fun force(value: Boolean) { update { it.copy(force = value) } }
    fun draft(url: String = state.draftUrl, token: String = state.draftToken) { update { it.copy(draftUrl = url, draftToken = token) } }
    fun logMode(value: LogMode) { update { it.copy(logMode = value) } }
    fun logQuery(value: String) { update { it.copy(logQuery = value) } }
    fun follow(value: Boolean) { update { it.copy(follow = value) } }
    fun keepAwake(value: Boolean) { update { it.copy(keepAwake = value) } }
    fun clearNotice() { update { it.copy(notice = "") } }
    fun clearError() { update { it.copy(error = "") } }
    fun error(message: String) { update { it.copy(error = message) } }
    fun notice(message: String) { update { it.copy(notice = message) } }
    fun viewJob(id: String) { update { it.copy(selectedJob = id, log = "", logQuery = "", tab = LOGS_TAB, follow = true) }; refresh() }
    fun forget() {
        JobMonitorService.stop(getApplication())
        store.forget()
        update { StudioState(tab = BUILD_TAB, sections = it.sections, workflows = it.workflows, notices = it.notices, notificationPermission = it.notificationPermission) }
    }
    fun connectDraft() {
        if (state.checking) return
        val base = runCatching { validatedBase(state.draftUrl) }.getOrElse { error(it.message.orEmpty()); return }
        val token = state.draftToken.trim()
        if (token.isBlank() || token.length > 512 || token.any { it.isWhitespace() }) { error("Enter the pairing token from your PC."); return }
        update { it.copy(checking = true, error = "") }
        viewModelScope.launch {
            try {
                val response = RemoteApi(base, token).request("/status")
                val currentJob = response.optJSONObject("active")?.let { Job.parse(it) }
                store.save(base, token)
                update { it.copy(url = base, token = token, draftUrl = base, draftToken = token,
                    active = currentJob, desktopBusy = response.optBoolean("desktopBusy"),
                    history = emptyList(), selectedJob = currentJob?.id.orEmpty(), log = "",
                    connected = true, connectionError = "", notice = "Connection tested and saved.") }
                refreshNow()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error(e.message ?: "Could not connect. Check Tailscale and the PC server.") }
            finally { update { it.copy(checking = false) } }
        }
    }
    private var observedHistory: Set<String>? = null
    private var observedConnection: String = ""
    suspend fun poll() {
        refreshNotificationPermission()
        while (true) {
            refreshNow()
            delay(if (state.active != null || state.tab == LOGS_TAB) 2000 else if (state.connected) store.refreshInterval() * 1000L else 12000)
        }
    }
    fun refresh() { viewModelScope.launch { refreshNow() } }
    private var refreshing = false
    private suspend fun refreshNow() {
        if (refreshing || state.url.isBlank() || state.token.isBlank()) return
        refreshing = true
        val url = state.url
        val token = state.token
        try {
            val api = RemoteApi(url, token)
            val status = api.request("/status")
            val jobs = api.request("/history").getJSONArray("jobs")
            val history = (0 until jobs.length()).map { Job.parse(jobs.getJSONObject(it)) }
            val active = status.optJSONObject("active")?.let { Job.parse(it) }
            if (state.url != url || state.token != token) return
            val previous = state.active
            val finished = previous?.takeIf { active?.id != it.id }?.let { old -> history.find { it.id == old.id && !it.running } }
            AppNotifications.connection(getApplication(), true)
            val connection = "$url\n${token.hashCode()}"
            if (observedConnection != connection) { observedHistory = null; observedConnection = connection }
            val seen = observedHistory
            if (seen != null) history.filter { !it.running && it.id !in seen }.forEach { AppNotifications.completed(getApplication(), it) }
            observedHistory = history.filter { !it.running }.map { it.id }.toSet()
            finished?.let { AppNotifications.completed(getApplication(), it) }
            history.find { it.id == AppNotifications.watched(getApplication()) && !it.running }?.let { AppNotifications.completed(getApplication(), it) }
            val id = state.selectedJob.ifBlank { active?.id ?: history.firstOrNull()?.id.orEmpty() }
            update { it.copy(active = active, history = history, connected = true, connectionError = "",
                desktopBusy = status.optBoolean("desktopBusy"), serverVersion = status.optInt("serverVersion", 1),
                diskFreeBytes = status.optLong("diskFreeBytes"), diskTotalBytes = status.optJSONObject("overview")?.optLong("diskTotal") ?: 0,
                actions = status.optJSONArray("actions")?.strings()?.toSet() ?: it.actions,
                features = status.optJSONArray("features")?.strings()?.toSet().orEmpty(),
                lastContact = System.currentTimeMillis(), archives = status.optJSONArray("archives")?.strings().orEmpty(),
                selectedJob = id, notice = finished?.let { job -> "${actionName(job.action)} ${job.status} · ${job.elapsed()}" } ?: it.notice) }
            active?.let { monitor(it) }
            if (id.isNotBlank() && (state.tab == LOGS_TAB || active != null || state.log.isBlank())) {
                val result = api.request("/log/$id")
                if (state.selectedJob == id) update { it.copy(log = result.getString("log"), logTruncated = result.optBoolean("truncated", false)) }
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            if (state.url == url && state.token == token) {
                AppNotifications.connection(getApplication(), false)
                update { it.copy(connected = false,
                    connectionError = e.message ?: "PC unavailable. Check Tailscale and the mobile server.") }
            }
        } finally { refreshing = false }
    }
    fun buildPayload() = JSONObject().put("action", "build").put("sections", JSONArray(state.sections.toList())).put("force", state.force)
    fun submit(body: JSONObject, cancel: Boolean = false) {
        if (state.submitting || (!cancel && !state.ready)) return
        update { it.copy(submitting = true, error = "") }
        viewModelScope.launch {
            try {
                val result = RemoteApi(state.url, state.token).request(if (cancel) "/cancel" else "/run", body)
                if (cancel) update { it.copy(notice = "Cancellation requested. Waiting for the PC.") }
                else {
                    val job = Job.parse(result)
                    monitor(job)
                    update { it.copy(active = job, selectedJob = job.id, log = "", logQuery = "", tab = LOGS_TAB, follow = true) }
                }
                refreshNow()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                update { it.copy(connected = false, error = (e.message ?: "Request failed.") +
                    " The request may have reached the PC. Refresh status before retrying.") }
            } finally { update { it.copy(submitting = false) } }
        }
    }
}
