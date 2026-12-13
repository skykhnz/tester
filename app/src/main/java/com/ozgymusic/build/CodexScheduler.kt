package com.ozgymusic.build

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.LocalDateTime

@Composable fun CodexScheduler(vm: BuildViewModel) {
    val s = vm.state
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var sessions by remember(s.url, s.token) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var tasks by remember(s.url, s.token) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var logs by remember(s.url, s.token) { mutableStateOf<List<JSONObject>>(emptyList()) }
    // Saveable primitives retain drafts across rotation and tab navigation.
    var selected by rememberSaveable(s.url, s.token) { mutableStateOf("") }
    var query by rememberSaveable(s.url, s.token) { mutableStateOf("") }
    var page by rememberSaveable(s.url, s.token) { mutableIntStateOf(0) }
    var prompt by rememberSaveable(s.url, s.token) { mutableStateOf("Continue the unfinished task.") }
    var dateText by rememberSaveable(s.url, s.token) { mutableStateOf("") }
    var timeText by rememberSaveable(s.url, s.token) { mutableStateOf("") }
    var editing by rememberSaveable(s.url, s.token) { mutableStateOf(false) }
    var picking by rememberSaveable(s.url, s.token) { mutableStateOf(false) }
    var showLogs by rememberSaveable(s.url, s.token) { mutableStateOf(false) }
    var showPast by rememberSaveable(s.url, s.token) { mutableStateOf(false) }
    var pcTime by remember(s.url, s.token) { mutableStateOf("") }
    var timezone by remember(s.url, s.token) { mutableStateOf("") }
    var executable by remember(s.url, s.token) { mutableStateOf("") }
    var loaded by remember(s.url, s.token) { mutableStateOf(false) }
    var busy by remember(s.url, s.token) { mutableStateOf(false) }
    var message by remember(s.url, s.token) { mutableStateOf("") }
    var readError by remember(s.url, s.token) { mutableStateOf("") }
    var logText by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<JSONObject?>(null) }
    fun rows(r: JSONObject, key: String): List<JSONObject> {
        val a = r.optJSONArray(key) ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }
    }
    suspend fun reload(body: JSONObject? = null) {
        if (busy) return
        busy = true
        var written = false
        try {
            val api = RemoteApi(s.url, s.token)
            if (body != null) {
                api.request("/codex-scheduler", body); written = true
                message = if (body.optString("op") == "cancel") "Task removed. An already queued message is not withdrawn."
                    else "Windows task registered. Conversation resumption is unverified."
                if (body.optString("op") == "schedule") {
                    editing = false; picking = false; selected = ""; query = ""; page = 0
                    prompt = "Continue the unfinished task."; dateText = ""; timeText = ""
                }
            }
            val r = api.request("/codex-scheduler")
            sessions = rows(r, "sessions"); tasks = rows(r, "tasks"); logs = rows(r, "logs")
            pcTime = r.optString("pcTime"); timezone = r.optString("timezone"); executable = r.optString("executable")
            // A refresh must never overwrite the user's draft.
            if (dateText.isBlank() || timeText.isBlank()) runCatching { LocalDateTime.parse(pcTime, codexTimeFormat).plusMinutes(5) }.getOrNull()?.let {
                dateText = it.toLocalDate().toString(); timeText = it.toLocalTime().toString()
            }
            loaded = true; readError = ""
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            readError = if (written) "Change saved; status refresh failed. Refresh to check it. ${e.message.orEmpty()}"
                else e.message.orEmpty().ifBlank { "Scheduler unavailable" }
        } finally { busy = false }
    }
    LaunchedEffect(owner, s.url, s.token, s.connected) {
        if (s.connected) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                reload()
                delay(if (tasks.any { it.optString("state") == "Running" }) 10_000L
                    else codexRefreshDelay(pcTime, tasks.filter { it.optString("state") != "Disabled" }.map { it.optString("next") }))
            }
        }
    }
    val selectedTitle = sessions.firstOrNull { it.optString("id") == selected }?.optString("title").orEmpty()
    val existing = tasks.any { it.optBoolean("managed") && it.optString("id") == selected }
    val at = "$dateText $timeText"
    val date = runCatching { LocalDate.parse(dateText) }.getOrNull()
    val time = runCatching { LocalTime.parse(timeText) }.getOrNull()
    val upcoming = tasks.filter { it.optString("state") == "Running" || it.optString("next").isNotBlank() && it.optString("state") != "Disabled" }.sortedBy { it.optString("next") }
    BackHandler(enabled = editing && confirm == null && logText == null) {
        if (picking && selected.isNotBlank()) picking = false else { editing = false; picking = false }
    }
    fun editTask(row: JSONObject) {
        selected = row.optString("id"); prompt = row.optString("prompt").ifBlank { "Continue the unfinished task." }
        val previous = row.optString("at")
        if (previous > pcTime) runCatching { LocalDateTime.parse(previous, codexTimeFormat) }.getOrNull()?.let {
            dateText = it.toLocalDate().toString(); timeText = it.toLocalTime().toString()
        }
        editing = true; picking = false
    }

    Text("Codex", style = MaterialTheme.typography.headlineSmall)
    Text(if (pcTime.isBlank()) "Reading Windows clock…" else "PC time: $pcTime · $timezone", style = MaterialTheme.typography.bodySmall, color = Muted)
    if (readError.isNotBlank()) Text("Status may be outdated. $readError", color = MaterialTheme.colorScheme.error)
    if (message.isNotBlank()) Text(message)
    if (!editing) {
        Button(enabled = loaded && !busy, onClick = { editing = true; picking = selected.isBlank() }, modifier = Modifier.fillMaxWidth()) {
            Text(if (selected.isBlank()) "Schedule continuation" else "Continue scheduling draft")
        }
        Row {
            TextButton(enabled = !busy, onClick = { scope.launch { reload() } }) { Text(if (busy) "Refreshing…" else "Refresh") }
            TextButton(onClick = { showLogs = !showLogs }) { Text(if (showLogs) "Hide execution logs" else "Execution logs") }
        }
        SectionCard("Upcoming continuations") {
            if (!loaded) Text("Loading scheduled tasks…")
            else if (upcoming.isEmpty()) Text("No upcoming continuation. Schedule one for the token refresh time shown by Codex.")
            upcoming.forEach { row -> CodexTaskRow(row, pcTime, busy, reschedule = { editTask(row) }, cancel = {
                confirm = JSONObject().put("op", "cancel").put("session", row.optString("id")).put("confirm", "CODEX").put("title", row.optString("title"))
            }) }
        }
        val past = tasks.filter { it !in upcoming }
        if (past.isNotEmpty()) {
            TextButton(onClick = { showPast = !showPast }) { Text(if (showPast) "Hide past and disabled tasks" else "Past and disabled tasks (${past.size})") }
            if (showPast) SectionCard("Previous tasks") { past.forEach { row ->
                Text(row.optString("title"), style = MaterialTheme.typography.titleSmall)
                Text(codexTaskStatus(row.optString("state"), row.optString("next"), pcTime, row.optString("lastRun"), row.optLong("lastResult")), style = MaterialTheme.typography.bodySmall)
                if (row.optBoolean("managed")) TextButton(enabled = !busy, onClick = { editTask(row) }) { Text("Schedule again") }
                else Text("Legacy task · manage on PC", color = Muted)
            } }
        }
    } else {
        TextButton(onClick = { editing = false; picking = false }) { Text("Back to scheduled tasks · keep draft") }
        if (picking) {
            Text("Choose a conversation", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(query, { query = it; page = 0 }, label = { Text("Search title or session ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            val matches = sessions.filter { it.optString("title").contains(query, true) || it.optString("id").contains(query, true) }
            val lastPage = (matches.size - 1).coerceAtLeast(0) / 10
            val currentPage = page.coerceAtMost(lastPage)
            Text("${matches.size} conversations")
            matches.drop(currentPage * 10).take(10).forEach { row -> TextButton(onClick = { selected = row.optString("id"); picking = false }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth()) { Text(row.optString("title")); Text(row.optString("id").take(8), style = MaterialTheme.typography.bodySmall, color = Muted) }
            } }
            Row {
                TextButton(enabled = currentPage > 0, onClick = { page = currentPage - 1 }) { Text("Previous") }
                TextButton(enabled = currentPage < lastPage, onClick = { page = currentPage + 1 }) { Text("Next") }
            }
        } else SectionCard(if (existing) "Reschedule continuation" else "Schedule continuation") {
            Text(selectedTitle.ifBlank { "Conversation unavailable — choose another" }, style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { picking = true }) { Text("Change conversation") }
            Text("Run once at the token refresh time shown by Codex.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = date != null, onClick = { date?.let { d -> DatePickerDialog(context, { _, y, m, day -> dateText = LocalDate.of(y, m + 1, day).toString() }, d.year, d.monthValue - 1, d.dayOfMonth).show() } }, modifier = Modifier.weight(1f)) { Text(dateText.ifBlank { "Date" }) }
                OutlinedButton(enabled = time != null, onClick = { time?.let { t -> TimePickerDialog(context, { _, h, m -> timeText = LocalTime.of(h, m).toString() }, t.hour, t.minute, true).show() } }, modifier = Modifier.weight(1f)) { Text(timeText.ifBlank { "Time" }) }
            }
            Text("Windows timezone: $timezone", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(prompt, { prompt = it.take(2000) }, label = { Text("Continuation message") }, modifier = Modifier.fillMaxWidth())
            Button(enabled = !busy && executable.isNotBlank() && selectedTitle.isNotBlank() && prompt.isNotBlank() && date != null && time != null,
                onClick = { confirm = JSONObject().put("op", "schedule").put("session", selected).put("at", at).put("prompt", prompt).put("confirm", "CODEX").put("title", selectedTitle).put("timezone", timezone) }, modifier = Modifier.fillMaxWidth()) { Text("Review ${if (existing) "replacement" else "schedule"}") }
            if (executable.isBlank()) Text("Codex executable not detected on the PC.", color = MaterialTheme.colorScheme.error)
            Text("Keep PC awake, Windows logged in and Codex open. Missed tasks run when available. No automatic retry.", style = MaterialTheme.typography.bodySmall)
        }
    }
    if (showLogs && !editing) SectionCard("Execution logs") {
        Text("Command execution does not confirm that a conversation resumed. Check the desktop conversation.", style = MaterialTheme.typography.bodySmall)
        if (logs.isEmpty()) Text("No execution logs yet.")
        logs.forEach { row -> TextButton(enabled = !busy, onClick = {
            busy = true
            scope.launch {
                try { logText = RemoteApi(s.url, s.token).request("/codex-scheduler", JSONObject().put("op", "log").put("name", row.optString("name"))).optString("text") }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { logText = e.message.orEmpty() }
                finally { busy = false }
            }
        }) {
            val title = sessions.firstOrNull { row.optString("name").startsWith(it.optString("id")) }?.optString("title") ?: row.optString("name").take(8)
            Text("${row.optString("modified")} · $title")
        } }
    }
    confirm?.let { body -> AlertDialog(onDismissRequest = { confirm = null },
        title = { Text(if (body.optString("op") == "cancel") "Cancel continuation?" else "Confirm Codex continuation") },
        text = { androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 400.dp)) { item { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(body.optString("title"))
            if (body.optString("op") == "cancel") Text("Removes the Windows task. An already queued message is not withdrawn.")
            else {
                Text("Run once: ${body.optString("at")}\nTimezone: ${body.optString("timezone")}")
                Text("Message: ${body.optString("prompt")}")
                Text("This may modify project files. An existing compatible task for this conversation will be replaced. Resumption must be checked afterwards.")
            }
        } } } },
        confirmButton = { TextButton(enabled = !busy, onClick = {
            confirm = null
            val request = JSONObject(body.toString()).apply { remove("title"); remove("timezone") }
            scope.launch { reload(request) }
        }) { Text(if (body.optString("op") == "cancel") "Cancel task" else "Schedule once") } },
        dismissButton = { TextButton(onClick = { confirm = null }) { Text("Back") } }) }
    logText?.let { text -> AlertDialog(onDismissRequest = { logText = null }, title = { Text("Execution log (tail)") },
        text = { androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 420.dp)) { item { SelectionContainer { Text(text) } } } },
        confirmButton = { TextButton(onClick = { logText = null }) { Text("Close") } }) }
}

@Composable private fun ColumnScope.CodexTaskRow(row: JSONObject, pcTime: String, busy: Boolean, reschedule: () -> Unit, cancel: () -> Unit) {
    Text(row.optString("title"), style = MaterialTheme.typography.titleSmall)
    Text(codexTaskStatus(row.optString("state"), row.optString("next"), pcTime, row.optString("lastRun"), row.optLong("lastResult")), style = MaterialTheme.typography.bodySmall)
    if (row.optString("next").isNotBlank() && row.optString("lastRun").isNotBlank())
        Text("Previous command: ${row.optString("lastRun")} · exit ${row.optLong("lastResult")}; resume unverified", style = MaterialTheme.typography.bodySmall, color = Muted)
    if (row.optBoolean("managed")) Row {
        TextButton(enabled = !busy && row.optString("state") != "Running", onClick = reschedule) { Text("Reschedule") }
        TextButton(enabled = !busy && row.optString("state") != "Running", onClick = cancel) { Text("Cancel task") }
    } else Text("Legacy task · manage on PC", color = Muted)
    HorizontalDivider()
}
