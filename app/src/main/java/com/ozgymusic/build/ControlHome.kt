package com.ozgymusic.build

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.net.URLEncoder
import org.json.JSONObject
import kotlinx.coroutines.launch

@Composable fun ControlHome(vm: BuildViewModel) {
    val s = vm.state
    var rollbackConfirm by remember { mutableStateOf(false) }
    var browsing by remember { mutableStateOf(false) }
    var path by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var message by remember { mutableStateOf("") }
    var selectedFile by remember { mutableStateOf<String?>(null) }
    var comparison by remember { mutableStateOf(false) }
    var hash by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var saveMessage by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var fileText by remember { mutableStateOf("") }
    LaunchedEffect(selectedFile, s.url, s.token) {
        val file = selectedFile ?: return@LaunchedEffect
        hash = ""; editing = false; saveMessage = ""
        fileText = "Loading…"
        try {
            val result = RemoteApi(s.url,s.token).request("/file-preview?path=" + URLEncoder.encode(file,"UTF-8"))
            draft = result.optString("text")
            hash = if (result.optBoolean("truncated") || result.isNull("sha256")) "" else result.optString("sha256")
            fileText = result.optString("text") + if (result.optBoolean("truncated")) "\n[Preview truncated]" else "\n\nSHA-256: " + result.optString("sha256")
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { fileText = e.message ?: "Preview unavailable" }
    }
    if (selectedFile != null) AlertDialog(onDismissRequest = { if (!saving) selectedFile = null }, title = { Text(selectedFile.orEmpty()) }, text = {
        Column {
            if (editing) OutlinedTextField(value = draft, onValueChange = { draft = it }, modifier = Modifier.heightIn(max = 350.dp), enabled = !saving)
            else LazyColumn(modifier = Modifier.heightIn(max = 350.dp)) { item { SelectionContainer { Text(fileText) } } }
            Text(saveMessage)
        }
    }, confirmButton = {
        if (editing) TextButton(enabled = !saving && s.ready, onClick = {
            val file = selectedFile ?: return@TextButton
            saving = true
            scope.launch {
                try {
                    val result = RemoteApi(s.url,s.token).request("/file-edit", JSONObject().put("path",file).put("text",draft).put("sha256",hash))
                    hash = result.getString("sha256"); fileText = draft; editing = false; saveMessage = "Saved locally. Not published."
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { saveMessage = e.message ?: "Save failed" }
                finally { saving = false }
            }
        }) { Text("Save local file") }
        else TextButton(enabled = hash.isNotEmpty() && "file-edit" in s.features && s.ready && selectedFile?.substringAfterLast('.')?.lowercase() in setOf("html","css","js","json","xml","txt","md"), onClick = { editing = true }) { Text("Edit") }
    }, dismissButton = { TextButton(enabled = !saving, onClick = { selectedFile = null }) { Text("Close") } })
    var revision by remember { mutableIntStateOf(0) }
    LaunchedEffect(browsing, path, revision, comparison, s.connected, s.url, s.token) {
        entries = emptyList()
        if (browsing && s.connected && "inventory" in s.features) {
            message = "Loading…"
            try {
                val result = RemoteApi(s.url,s.token).request((if (comparison) "/compare?path=" else "/inventory?path=") + URLEncoder.encode(path,"UTF-8"))
                val rows = result.getJSONArray("entries")
                entries = (0 until rows.length()).map { rows.getJSONObject(it) }
                message = if (result.optBoolean("truncated")) "First 500 entries" else "${entries.size} entries"
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { message = e.message ?: "Inventory unavailable" }
        }
    }
    if (rollbackConfirm) AlertDialog(onDismissRequest = { rollbackConfirm = false }, title = { Text("Restore previous deployment?") }, text = { Text("This changes the live website. Only the latest recoverable deployment can be restored. Local deployment history is not reset.") }, confirmButton = { TextButton(onClick = { rollbackConfirm = false; vm.submit(JSONObject().put("action", "deployment_rollback").put("confirm", "ROLLBACK")) }) { Text("Restore") } }, dismissButton = { TextButton(onClick = { rollbackConfirm = false }) { Text("Cancel") } })
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item { Text("Overview", style = MaterialTheme.typography.headlineMedium) }
        if (s.connected && "build-queue" in s.features) item { BuildQueue(vm) }
        if (s.connected && "workflow-scheduler" in s.features) item { WorkflowScheduler(vm) }
        if (s.connected && "codex-queue" in s.features) item { CodexScheduler(vm) }
        if (s.connected && "pc-management" in s.features) item { PcManagement(vm) }
        if (s.connected && "website-health" in s.features) item { WebsiteHealth(vm) }
        if (s.connected && "site-audit" in s.features) item { SiteAudit(vm) }
        if (s.connected && "site-content" in s.features) item { SiteContent(vm) }
        if (s.connected && "article-source" in s.features) item { ArticleSource(vm) }
        if (s.connected && "file-operations" in s.features) item { AdvancedFiles(vm) }
        if (s.connected && "stage3-tools" in s.features) item { Stage3Tools(vm) }
        item { SectionCard("Build PC", if (s.connected) "Connected" else "Disconnected") {
            Text(if (s.active != null) "Operation running" else if (s.desktopBusy) "Desktop busy" else if (s.connected) "Idle" else "Status unavailable")
            if (s.connected && s.diskTotalBytes > 0) {
                Text("Free disk: ${s.diskFreeBytes / 1073741824} GB")
                LinearProgressIndicator(progress = { (1.0 - s.diskFreeBytes.toDouble()/s.diskTotalBytes).toFloat().coerceIn(0f,1f) }, modifier = Modifier.fillMaxWidth())
            }
            s.history.firstOrNull()?.let { Text("Last operation: ${actionName(it.action)} · ${it.status}") }
        } }
        item { SectionCard("Quick actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.tab(BUILD_TAB) }) { Text("Build") }
                OutlinedButton(onClick = { vm.tab(PUBLISH_TAB) }) { Text("Publish") }
            }
            OutlinedButton(onClick = { browsing = !browsing }, enabled = s.connected && "inventory" in s.features) { Text(if (browsing) "Close files" else "Browse local output") }
            if ("inventory" !in s.features) Text("File inventory requires the updated PC server.")
        } }
        if ("deployment_status" in s.actions) item { SectionCard("Live deployment recovery") {
            OutlinedButton(onClick = { vm.submit(JSONObject().put("action", "deployment_status")) }, enabled = s.ready) { Text("Check deployment status") }
            OutlinedButton(onClick = { rollbackConfirm = true }, enabled = s.ready && "deployment_rollback" in s.actions) { Text("Restore latest deployment") }
            Text("Results appear in Logs. Requires the upgraded PHP endpoint.")
        } }
        if (browsing && s.connected && "inventory" in s.features) {
            item { Text("/" + path); Text(message); TextButton(enabled = "compare" in s.features, onClick = { comparison = !comparison }) { Text(if (comparison) "Local only view" else "Compare with live") }; Row {
                TextButton(onClick = { path = path.substringBeforeLast('/', "") }, enabled = path.isNotEmpty()) { Text("Parent") }
                TextButton(onClick = { revision++ }) { Text("Refresh") }
            } }
            items(entries) { entry ->
                val name = entry.getString("name")
                if (entry.optBoolean("directory")) TextButton(enabled = entry.optBoolean("local",true), onClick = { path = listOf(path,name).filter { it.isNotEmpty() }.joinToString("/") }) { Text("Folder: $name ${entry.optString("status")}") }
                else TextButton(onClick = { selectedFile = listOf(path,name).filter { it.isNotEmpty() }.joinToString("/") }, enabled = entry.optBoolean("preview") && "file-preview" in s.features) { Text("$name · ${entry.optLong("bytes")} B ${entry.optString("status")}") }
            }
        }
    }
}
