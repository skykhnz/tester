package com.ozgymusic.build

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

@Composable fun ColumnScope.SettingsScreen(vm: BuildViewModel, forget: () -> Unit, enableNotifications: () -> Unit, systemNotifications: () -> Unit, securitySettings: () -> Unit, protectScreens: Boolean, screenProtection: (Boolean) -> Unit) {
    val s = vm.state
    var visible by remember { mutableStateOf(false) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (s.error.isNotBlank()) TextButton(onClick = vm::clearError) { Text(s.error + " · Dismiss", color = MaterialTheme.colorScheme.error) }
        SectionCard("Your PC", "Use the Tailscale HTTPS address shown by Tailscale Serve.") {
            OutlinedTextField(s.draftUrl, { vm.draft(url = it) }, label = { Text("Server URL") }, placeholder = { Text("https://your-pc.your-tailnet.ts.net") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(s.draftToken, { vm.draft(token = it) }, label = { Text("Pairing Token") }, singleLine = true,
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
                trailingIcon = { IconButton(onClick = { visible = !visible }) { Icon(if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (visible) "Hide token" else "Show token") } })
            Button(onClick = vm::connectDraft, enabled = !s.checking && !s.submitting, modifier = Modifier.fillMaxWidth()) {
                if (s.checking) { CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                Text(if (s.checking) "Testing Connection…" else "Test & Save Connection")
            }
            Text("Saved tokens stay encrypted with Android Keystore. Editing these fields does not change the active connection until the test succeeds.", color = Muted, style = MaterialTheme.typography.bodySmall)
            if (s.url.isNotBlank()) TextButton(onClick = forget) { Icon(Icons.Rounded.LinkOff, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Forget Saved Connection") }
        }
        SectionCard("Connection status") {
            StatusPill(if (s.connected) "Connected" else "Offline", if (s.connected) Lime else Muted)
            if (s.lastContact > 0) Text("Last response · " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(s.lastContact)), style = MaterialTheme.typography.bodySmall)
            if (s.connectionError.isNotBlank()) Text(s.connectionError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Text("PC server protocol ${s.serverVersion}", color = Muted, style = MaterialTheme.typography.labelSmall)
            if (s.connected && s.serverVersion < 3) Text("Update and restart the PC mobile server to enable readiness checks and complete-log downloads.", color = Blue, style = MaterialTheme.typography.bodySmall)
        }
        SectionCard("Notifications") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Enable Notifications", modifier = Modifier.weight(1f))
                Switch(s.notices.enabled, onCheckedChange = { if (it) enableNotifications() else vm.noticeSettings(s.notices.copy(enabled = false)) })
            }
            if (!s.notificationPermission) Text("Android permission is required to display notifications.", color = Muted, style = MaterialTheme.typography.bodySmall)
            Text("Notification Types", style = MaterialTheme.typography.labelLarge)
            NoticeType.entries.forEach { type ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(type.name in s.notices.types, onCheckedChange = { checked -> vm.noticeSettings(s.notices.copy(types = if (checked) s.notices.types + type.name else s.notices.types - type.name)) })
                    Column(Modifier.weight(1f)) { Text(type.title, style = MaterialTheme.typography.bodyMedium); Text(type.detail, color = Muted, style = MaterialTheme.typography.labelSmall) }
                }
            }
            HorizontalDivider(color = Stroke)
            SwitchRow("Monitor Active Jobs in Background", "Keeps watching after you leave the app. An ongoing monitor notification is shown only while watching a job.", s.notices.background) {
                vm.noticeSettings(s.notices.copy(background = it))
            }
            Text("Stopping monitoring never cancels the PC operation. Android may stop monitoring if the app is force-stopped or reaches its service limit.", color = Muted, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = vm::testNotification, enabled = s.notices.enabled && s.notificationPermission) { Text("Send Test") }
                TextButton(onClick = systemNotifications) { Text("Android Settings") }
            }
            Text("Sounds, vibration and channel importance are configurable in Android Settings.", color = Muted, style = MaterialTheme.typography.labelSmall)
        }
        val context = androidx.compose.ui.platform.LocalContext.current
        val refreshStore = remember(context) { ConnectionStore(context) }
        var interval by remember { mutableStateOf(refreshStore.refreshInterval()) }
        SectionCard("Automatic refresh") {
            Text("Idle refresh: $interval seconds. Active operations refresh every two seconds.", color = Muted)
            Slider(value = interval.toFloat(), onValueChange = { interval = it.toInt() }, valueRange = 5f..60f,
                onValueChangeFinished = { refreshStore.saveRefreshInterval(interval) })
        }
        SectionCard("Session security") {
            Text("Require device authentication after leaving the app.", color = Muted)
            TextButton(onClick = securitySettings) { Text("Enable / disable app lock") }
            SwitchRow("Block screenshots", "Optional protection; off by default. Keep pairing tokens out of shared screenshots.", protectScreens, screenProtection)
        }
        if ("request-audit" in s.features) {
            var events by remember { mutableStateOf("") }
            val scope = rememberCoroutineScope()
            SectionCard("PC request audit") {
                TextButton(onClick = { scope.launch {
                    events = try {
                        val rows = RemoteApi(s.url, s.token).request("/audit").getJSONArray("events")
                        (0 until rows.length()).joinToString("\n") { i ->
                            val e = rows.getJSONObject(i)
                            "${DateFormat.getDateTimeInstance().format(Date(e.optLong("time") * 1000))} · ${e.optString("method")} ${e.optString("route")} · ${e.optInt("status")}"
                        }.ifBlank { "No events" }
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { "Audit unavailable: ${e.message}" }
                } }) { Text("Refresh audit") }
                if (events.isNotBlank()) Text(events, style = MaterialTheme.typography.bodySmall)
            }
        }
        SectionCard("When the PC is unreachable") {
            Text("1. Connect both devices to Tailscale.\n2. Keep the PC awake.\n3. Start START-MOBILE-SERVER.pyw on the PC.\n4. Check the HTTPS address and pairing token.", style = MaterialTheme.typography.bodyMedium)
            Text("Jobs continue on the PC when you close this app. Enable background monitoring above for completion alerts while a job is active.", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        Text("Ozgy Build Studio · 0.30", color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(bottom = 18.dp))
    }
}

@Composable fun ColumnScope.HistoryScreen(vm: BuildViewModel, retry: (Job) -> Unit, openLog: (String) -> Unit = { vm.viewJob(it) }) {
    val s = vm.state
    var query by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("all") }
    val jobs = s.history.filter { (status == "all" || if (status == "failed") it.status in setOf("failed", "interrupted") else it.status == status) &&
        (query.isBlank() || actionName(it.action).contains(query, true) || it.stage.contains(query, true) || it.id.contains(query, true)) }
    OutlinedTextField(query, { query = it }, placeholder = { Text("Search operations") }, singleLine = true,
        modifier = Modifier.fillMaxWidth(), leadingIcon = { Icon(Icons.Rounded.Search, null) })
    Choices(listOf("all", "success", "failed", "cancelled"), status, { if (it == "all") "All" else it.replaceFirstChar(Char::uppercase) }) { status = it }
    Text("${jobs.size} of ${s.history.size} saved operations", color = Muted, style = MaterialTheme.typography.labelSmall)
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
        if (jobs.isEmpty()) item { Text("No matching operations. Pull fresh status with the refresh button above.", color = Muted, modifier = Modifier.padding(vertical = 20.dp)) }
        items(jobs, key = { it.id }) { job ->
            OutlinedCard(onClick = { openLog(job.id) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(actionName(job.action), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        StatusPill(job.status.replaceFirstChar(Char::uppercase), statusColor(job.status))
                    }
                    Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date((job.started * 1000).toLong())), color = Muted, style = MaterialTheme.typography.bodySmall)
                    Text("${job.elapsed()} · ${job.stage.ifBlank { "Queued" }}", style = MaterialTheme.typography.bodySmall)
                    if (job.error.isNotBlank()) Text(job.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton(onClick = { openLog(job.id) }) { Text("View Log") }
                        if (!job.running && job.request != null) TextButton(onClick = { retry(job) }, enabled = s.ready) { Icon(Icons.Rounded.Replay, null, Modifier.size(17.dp)); Spacer(Modifier.width(5.dp)); Text("Repeat…") }
                    }
                }
            }
        }
    }
}
