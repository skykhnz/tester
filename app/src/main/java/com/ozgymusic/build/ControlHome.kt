package com.ozgymusic.build

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.net.URLEncoder

@Composable fun LazyTools(content: @Composable () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) { item { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { content() } } }
}

@Composable fun ControlHome(vm: BuildViewModel, open: (String) -> Unit) {
    val s = vm.state
    var health by remember(s.url,s.token,s.connected) { mutableStateOf("Not checked") }
    var next by remember(s.url,s.token,s.connected) { mutableStateOf("Not checked") }
    LaunchedEffect(s.url,s.token,s.connected,s.features) {
        if (!s.connected) return@LaunchedEffect
        while (true) {
            val api = RemoteApi(s.url,s.token)
            if ("website-health" in s.features) try {
                val r = api.request("/website-health")
                health = if (!r.isNull("error") || r.isNull("status")) "Check failed" else if (r.optInt("status") in 200..299) "HTTPS healthy" else "HTTP ${r.optInt("status")}"
            } catch (e: CancellationException) { throw e } catch (_: Exception) { health = "Unavailable" }
            if ("codex-scheduler" in s.features) try {
                val rows = api.request("/codex-scheduler?summary=1")
                next = rows.optString("next", "No upcoming task")
            } catch (e: CancellationException) { throw e } catch (_: Exception) { next = "Unavailable" }
            delay(60000)
        }
    }
    LazyTools {
        Text("Overview", style = MaterialTheme.typography.headlineSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) { SectionCard("Build PC") { StatusPill(if(s.connected) "Online" else "Offline", if(s.connected) Lime else MaterialTheme.colorScheme.error); Text(if(s.active!=null || s.desktopBusy) "Busy" else if(s.connected) "Idle" else "Unavailable") } }
            Column(Modifier.weight(1f)) { SectionCard("Website") { Text(health); TextButton(onClick={open("health")},enabled=s.connected) { Text("Details") } } }
        }
        SectionCard("Current operation") {
            s.active?.let { job -> Text(actionName(job.action)); TextButton(onClick={vm.viewJob(job.id)}) { Text("View progress") } } ?: Text(if(s.desktopBusy) "Desktop operation running" else if(s.connected) "No active operation" else "PC offline")
        }
        SectionCard("Quick actions") {
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { Button(onClick={vm.tab(BUILD_TAB)},modifier=Modifier.weight(1f)) { Text("Build") }; OutlinedButton(onClick={vm.tab(PUBLISH_TAB)},modifier=Modifier.weight(1f)) { Text("Publish") } }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { OutlinedButton(onClick={vm.tab(LOGS_TAB)},modifier=Modifier.weight(1f)) { Text("Logs") }; OutlinedButton(onClick={open("files")},modifier=Modifier.weight(1f)) { Text("Files") } }
        }
        SectionCard("Codex continuation") { Text(next); Button(onClick={vm.tab(5)},modifier=Modifier.fillMaxWidth()) { Text("Schedule / manage") } }
        SectionCard("Recent activity") { s.history.take(3).forEach { job -> TextButton(onClick={vm.viewJob(job.id)}) { Text("${actionName(job.action)} · ${job.status}") } }; if(s.history.isEmpty()) Text("No recent operations") }
    }
}

@Composable fun MoreScreen(vm: BuildViewModel, open: (String) -> Unit) {
    LazyTools {
        Text("More",style=MaterialTheme.typography.headlineSmall)
        listOf("files" to "Read-only files", "health" to "Website health", "pc" to "PC management", "content" to "Content inventory", "schedules" to "Predefined workflows", "maintenance" to "Maintenance", "history" to "Operation history", "settings" to "Settings").forEach { (key,label) ->
            OutlinedButton(onClick={open(key)},modifier=Modifier.fillMaxWidth()) { Text(label) }
        }
        OutlinedButton(onClick={vm.tab(LOGS_TAB)},modifier=Modifier.fillMaxWidth()) { Text("Logs") }
    }
}

@Composable fun ColumnScope.FileBrowser(vm: BuildViewModel) {
    val s=vm.state
    var path by remember(s.url,s.token) { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var message by remember { mutableStateOf("") }
    var revision by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<String?>(null) }
    var fileText by remember { mutableStateOf("") }
    LaunchedEffect(path,revision,s.connected,s.url,s.token,s.features) {
        entries=emptyList()
        if(!s.connected || "inventory" !in s.features) { message="Connect and update the PC server to browse files."; return@LaunchedEffect }
        message="Loading…"
        try { val r=RemoteApi(s.url,s.token).request("/inventory?path="+URLEncoder.encode(path,"UTF-8")); val a=r.getJSONArray("entries"); entries=(0 until a.length()).map { a.getJSONObject(it) }; message="${entries.size} entries" + if(r.optBoolean("truncated")) " (partial)" else "" }
        catch(e:CancellationException) { throw e } catch(e:Exception) { message=e.message.orEmpty() }
    }
    LaunchedEffect(selected,s.url,s.token) {
        val file=selected ?: return@LaunchedEffect
        fileText="Loading…"
        try { val r=RemoteApi(s.url,s.token).request("/file-preview?path="+URLEncoder.encode(file,"UTF-8")); fileText=r.optString("text") + if(r.optBoolean("truncated")) "\n[Preview truncated]" else "" }
        catch(e:CancellationException) { throw e } catch(e:Exception) { fileText=e.message.orEmpty() }
    }
    Text("/$path · $message")
    Row { TextButton(enabled=path.isNotEmpty(),onClick={path=path.substringBeforeLast('/',"")}) { Text("Parent") }; TextButton(onClick={revision++}) { Text("Refresh") } }
    LazyColumn(Modifier.weight(1f)) { items(entries) { row -> val name=row.getString("name"); val full=listOf(path,name).filter{it.isNotEmpty()}.joinToString("/"); val dir=row.optBoolean("directory"); TextButton(enabled=dir || (row.optBoolean("preview") && "file-preview" in s.features),onClick={if(dir) path=full else selected=full}) { Text(if(dir) "Folder: $name" else "$name · ${row.optLong("bytes")} B") } } }
    if(selected!=null) AlertDialog(onDismissRequest={selected=null},title={Text(selected.orEmpty())},text={LazyColumn(Modifier.heightIn(max=350.dp)) { item { SelectionContainer { Text(fileText) } } }},confirmButton={TextButton(onClick={selected=null}) { Text("Close") }})
}

@Composable fun DeploymentRecovery(vm: BuildViewModel) {
    val s=vm.state
    var confirm by remember { mutableStateOf(false) }
    if("deployment_status" in s.actions) SectionCard("Deployment recovery") {
        OutlinedButton(enabled=s.ready,onClick={vm.submit(JSONObject().put("action","deployment_status"))}) { Text("Check status") }
        OutlinedButton(enabled=s.ready && "deployment_rollback" in s.actions,onClick={confirm=true}) { Text("Restore latest deployment") }
        Text("Requires upgraded live endpoint. Results appear in Logs.")
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Restore previous deployment?")},text={Text("This modifies the live website. Only the latest recoverable deployment can be restored.")},confirmButton={TextButton(onClick={confirm=false;vm.submit(JSONObject().put("action","deployment_rollback").put("confirm","ROLLBACK"))}) { Text("Restore") }},dismissButton={TextButton(onClick={confirm=false}) { Text("Cancel") }})
}
