package com.ozgymusic.build

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle

val Lime = Color(0xFFBEDB43)
val Blue = Color(0xFF72D7F4)
val Muted = Color(0xFF9BA7B8)
val Panel = Color(0xFF111722)
val Stroke = Color(0xFF283244)

@Composable fun StudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Lime, onPrimary = Color(0xFF182000),
        secondary = Blue, background = Color(0xFF080C13), surface = Panel,
        surfaceContainer = Panel, surfaceVariant = Color(0xFF1B2433), onSurface = Color(0xFFE8EDF5),
        outline = Stroke, error = Color(0xFFFF9B9B)), content = content)
}

@Composable fun SectionCard(title: String, subtitle: String = "", content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = Panel, border = BorderStroke(1.dp, Stroke), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Muted)
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun <T> Choices(values: List<T>, selected: T, label: (T) -> String = { it.toString() }, onChange: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        values.forEach { item -> FilterChip(selected == item, onClick = { onChange(item) }, label = { Text(label(item)) }) }
    }
}

@Composable fun SwitchRow(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Switch(checked, onCheckedChange = onChange)
    }
}

fun statusColor(status: String) = when (status) {
    "success" -> Lime; "running" -> Blue; "failed" -> Color(0xFFFF9B9B)
    "cancelled", "interrupted" -> Color(0xFFFFCD80); else -> Muted
}

@Composable fun StatusPill(label: String, color: Color) {
    Surface(color = color.copy(alpha = .10f), shape = RoundedCornerShape(50), border = BorderStroke(1.dp, color.copy(alpha = .35f))) {
        Text(label, color = color, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun StudioApp(vm: BuildViewModel, copy: (String) -> Unit, save: (String) -> Unit, share: (String) -> Unit, open: (String) -> Unit,
    enableNotifications: () -> Unit, systemNotifications: () -> Unit, securitySettings: () -> Unit, protectScreens: Boolean, screenProtection: (Boolean) -> Unit) {
    val s = vm.state
    val owner = LocalLifecycleOwner.current
    val snack = remember { SnackbarHostState() }
    val screenState = rememberSaveableStateHolder()
    var operation by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPayload by rememberSaveable { mutableStateOf<String?>(null) }
    var auxiliary by rememberSaveable { mutableStateOf<String?>(null) }
    var forget by remember { mutableStateOf(false) }
    LaunchedEffect(owner, s.url, s.token) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.poll() } }
    LaunchedEffect(s.notice) { if (s.notice.isNotBlank()) { snack.showSnackbar(s.notice); vm.clearNotice() } }
    val parsed = remember(s.log) { parseLog(s.log) }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("OZGY", color = Lime, style = MaterialTheme.typography.titleLarge)
                        Text("BUILD STUDIO", color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick = { auxiliary = "settings" }) {
                        Icon(if (s.connected) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                            if (s.connected) "PC connected. Open connection settings" else "PC offline. Open connection settings",
                            tint = if (s.connected) androidx.compose.ui.graphics.Color(0xFF86D98B) else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp))
                    }
                }
            }, actions = {
                IconButton(onClick = { auxiliary = "settings" }) { Icon(Icons.Rounded.Settings, "Settings") }
                IconButton(onClick = vm::refresh, enabled = s.url.isNotBlank() && !s.checking) { Icon(Icons.Rounded.Refresh, "Refresh status") }
            }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
        },
        bottomBar = {
            NavigationBar(containerColor = Panel, tonalElevation = 0.dp, modifier = Modifier.heightIn(min = 64.dp)) {
                listOf("Home" to Icons.Rounded.Home, "Build" to Icons.Rounded.Build, "Publish" to Icons.Rounded.CloudUpload, "Codex" to Icons.Rounded.Terminal, "More" to Icons.Rounded.Menu).forEachIndexed { index, (label, icon) ->
                    val i = listOf(4,0,1,5,2)[index]
                    NavigationBarItem(selected = s.tab == i, onClick = { vm.tab(i) },
                        icon = { Icon(icon, null, Modifier.size(21.dp)) }, label = { Text(label, style = MaterialTheme.typography.labelSmall) })
                }
            }
        }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (s.active != null && s.tab != LOGS_TAB) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${actionName(s.active.action)} · ${s.active.elapsed()}", color = Blue,
                    style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.viewJob(s.active.id) }) { Text("View") }
                IconButton(onClick = { operation = "cancel" }, enabled = s.connected && !s.submitting) { Icon(Icons.Rounded.StopCircle, "Stop operation", tint = MaterialTheme.colorScheme.error) }
            }
            if (s.error.isNotBlank()) Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer) {
                Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = vm::clearError) { Icon(Icons.Rounded.Close, "Dismiss error") }
                }
            }
            screenState.SaveableStateProvider(key = s.tab) { when (s.tab) {
                4 -> ControlHome(vm) { auxiliary = it }
                5 -> LazyTools { if (s.connected && "codex-scheduler" in s.features) CodexScheduler(vm) else Text("Connect and update the PC companion to use Codex scheduling.") }
                BUILD_TAB -> CompactBuildScreen(vm, settings = { auxiliary = "settings" }, workflows = { auxiliary = "workflows" }, readiness = { auxiliary = "readiness"; vm.checkReadiness() })
                PUBLISH_TAB -> PublishScreen(vm, confirm = { pendingPayload = it; operation = "publish-confirm" }, fullBuild = { operation = "build_deploy" })
                MAINTENANCE_TAB -> MoreScreen(vm) { auxiliary = it }
                LOGS_TAB -> LogScreen(vm, parsed, copy, save, share, stop = { operation = "cancel" })
            } }
        }
    }
    if (auxiliary != null) ModalBottomSheet(onDismissRequest = { auxiliary = null },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.93f).imePadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(when (auxiliary) { "settings" -> "Settings"; "workflows" -> "Saved Workflows"; "readiness" -> "Ready Check"; "files" -> "Files"; "health" -> "Website Health"; "pc" -> "PC Management"; "schedules" -> "Predefined Workflows"; "maintenance" -> "Maintenance"; "content" -> "Content Inventory"; else -> "Recent Operations" }, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = { auxiliary = null }) { Icon(Icons.Rounded.Close, "Close") }
            }
            if (auxiliary == "settings") SettingsScreen(vm, forget = { forget = true }, enableNotifications = enableNotifications, systemNotifications = systemNotifications, securitySettings = securitySettings, protectScreens = protectScreens, screenProtection = screenProtection)
            else if (auxiliary == "workflows") WorkflowsScreen(vm) { row -> vm.loadWorkflow(row); auxiliary = null; vm.tab(BUILD_TAB) }
            else if (auxiliary == "readiness") ReadinessScreen(vm)
            else if (auxiliary == "files") FileBrowser(vm)
            else if (auxiliary == "health") LazyTools { WebsiteHealth(vm) }
            else if (auxiliary == "pc") LazyTools { PcManagement(vm) }
            else if (auxiliary == "content") LazyTools { SiteContent(vm) }
            else if (auxiliary == "schedules") LazyTools { if (s.connected && "workflow-scheduler" in s.features) WorkflowScheduler(vm) else Text("Connect to an updated PC companion.") }
            else if (auxiliary == "maintenance") MaintenanceScreen(vm, request = { auxiliary = null; operation = it }, history = { auxiliary = "history" }, workflows = { auxiliary = "workflows" }, open = open)
            else HistoryScreen(vm, retry = { job -> pendingPayload = job.request; auxiliary = null; operation = "repeat" },
                openLog = { id -> auxiliary = null; vm.viewJob(id) })
        }
    }
    if (operation != null) OperationDialog(operation!!, s, pendingPayload, dismiss = { operation = null },
        submit = { payload, cancel -> vm.submit(payload, cancel); operation = null })
    if (forget) AlertDialog(onDismissRequest = { forget = false }, title = { Text("Forget this PC?") },
        text = { Text("Removes the saved connection from this phone. Running jobs and the PC pairing token remain unchanged.") },
        confirmButton = { Row {
            Button(onClick = { vm.forget(); forget = false }) { Text("Forget") }
            TextButton(onClick = { forget = false }) { Text("Cancel") }
        } })
}

