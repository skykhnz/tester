package com.ozgymusic.build

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import org.json.JSONObject
import kotlinx.coroutines.launch

@Composable fun PcManagement(vm: BuildViewModel) {
    val s = vm.state
    var info by remember(s.url,s.token) { mutableStateOf<JSONObject?>(null) }
    var message by remember { mutableStateOf("") }
    var tasks by remember(s.url,s.token) { mutableStateOf<JSONObject?>(null) }
    var taskHistory by remember(s.url,s.token) { mutableStateOf<JSONObject?>(null) }
    var historyKey by remember(s.url,s.token) { mutableStateOf("") }
    var discovery by remember(s.url,s.token) { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Pair<String,String>?>(null) }
    var scriptPending by remember { mutableStateOf<String?>(null) }
    var taskPending by remember(s.url,s.token) { mutableStateOf<Pair<String,String>?>(null) }
    var powerPending by remember(s.url,s.token) { mutableStateOf<String?>(null) }
    var processPending by remember(s.url,s.token) { mutableStateOf<JSONObject?>(null) }
    var schedulePending by remember(s.url,s.token) { mutableStateOf<Pair<String,String>?>(null) }
    var scheduleWhen by remember(s.url,s.token) { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    SectionCard("PC management") {
        OutlinedButton(enabled = !busy && s.connected, onClick = {
            busy = true; message = "Loading…"
            scope.launch {
                try { info = RemoteApi(s.url,s.token).request("/pc-status"); message = "" }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { info = null; message = e.message ?: "Diagnostics unavailable" }
                finally { busy = false }
            }
        }) { Text("Refresh PC diagnostics") }
        OutlinedButton(enabled = !busy && s.connected, onClick = {
            busy = true
            scope.launch {
                try { tasks = RemoteApi(s.url,s.token).request("/pc-tasks"); message = "" }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { tasks = null; message = e.message ?: "Task inventory unavailable" }
                finally { busy = false }
            }
        }) { Text("List Windows scheduled tasks") }
        tasks?.optJSONArray("tasks")?.let { items ->
            if (items.length() == 0) Text("No tasks found")
            for (i in 0 until items.length()) {
                val task = items.getJSONObject(i)
                Text("${task.optString("TaskPath")}${task.optString("TaskName")} · ${task.optString("State")}")
                for ((field, label) in listOf("LastRun" to "Last run", "NextRun" to "Next run", "LastResult" to "Last result")) {
                    if (task.has(field) && !task.isNull(field)) Text("$label: ${task.optString(field)}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if ("pc_schedule" in s.actions) tasks?.optJSONArray("scheduleScripts")?.let { scripts ->
            Text("Managed script schedules (PC local time)")
            for (i in 0 until scripts.length()) {
                val key = scripts.getString(i)
                Text(key)
                Row { for (op in listOf("create", "reschedule", "delete")) TextButton(enabled = s.ready, onClick = { scheduleWhen = ""; schedulePending = key to op }) { Text(op) } }
            }
        }
        if ("pc_task" in s.actions) tasks?.optJSONObject("registered")?.let { registered ->
            Text("Registered task controls")
            if (registered.length() == 0) Text("No tasks registered on PC")
            for (key in registered.keys().asSequence().toList().sorted()) {
                Text(registered.optString(key))
                if ("pc-task-history" in s.features) TextButton(enabled = !busy && s.connected, onClick = {
                    busy = true; taskHistory = null; historyKey = key
                    scope.launch {
                        try { taskHistory = RemoteApi(s.url,s.token).request("/pc-task-history?task=" + java.net.URLEncoder.encode(key,"UTF-8")); message = "" }
                        catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (e: Exception) { message = e.message ?: "Task history unavailable" }
                        finally { busy = false }
                    }
                }) { Text("Recent history") }
                if (historyKey == key) taskHistory?.optJSONArray("events")?.let { events ->
                    if (events.length() == 0) Text("No matching recent events")
                    for (i in 0 until events.length()) {
                        val event = events.getJSONObject(i)
                        Text("${event.optString("Time")} · Event ${event.optInt("Id")} · ${event.optString("LevelDisplayName")}", style = MaterialTheme.typography.bodySmall)
                    }
                }

                val operations = tasks?.optJSONArray("operations")
                val supported = if (operations == null) listOf("run", "stop") else (0 until operations.length()).map { operations.getString(it) }.filter { it in listOf("run", "stop", "enable", "disable") }
                Row { for (op in supported.filter { it in listOf("run", "stop") }) TextButton(enabled = s.ready, onClick = { taskPending = key to op }) { Text(op) } }
                Row { for (op in supported.filter { it in listOf("enable", "disable") }) TextButton(enabled = s.ready, onClick = { taskPending = key to op }) { Text(op) } }
            }
        }
        if ("pc-discovery" in s.features) OutlinedButton(enabled = !busy && s.connected, onClick = {
            busy = true
            scope.launch {
                try { discovery = RemoteApi(s.url,s.token).request("/pc-discovery"); message = "" }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { discovery = null; message = e.message ?: "Discovery unavailable" }
                finally { busy = false }
            }
        }) { Text("Discover web services and ports") }
        discovery?.let { data ->
            Text("Discovered services (read only)")
            val found = data.optJSONArray("services")
            for (i in 0 until (found?.length() ?: 0)) {
                val service = found!!.getJSONObject(i)
                Text("${service.optString("Name")} · ${service.optString("Status")}")
            }
            data.optJSONObject("ports")?.let { ports ->
                for (port in ports.keys().asSequence().toList().sorted()) Text("TCP $port: ${if (ports.optBoolean(port)) "Reachable" else "Unavailable"}")
            }
        }
        if (message.isNotEmpty()) Text(message)
        info?.let { data ->
            if ("pc_power" in s.actions) {
                val power = data.optJSONArray("power")
                for (i in 0 until (power?.length() ?: 0)) {
                    val op = power!!.getString(i)
                    OutlinedButton(enabled = s.ready, onClick = { powerPending = op }) { Text("PC $op") }
                }
            }
            Text("CPU: ${data.optString("cpu")} %")
            Text("RAM free: ${data.optLong("ramFree") / 1048576} / ${data.optLong("ramTotal") / 1048576} MiB")
            Text("Uptime: ${data.optLong("uptime") / 60} minutes")
            val ports = data.optJSONObject("ports")
            if (ports != null) {
                Text("Local TCP ports")
                for (port in listOf("80", "443", "3306")) Text("$port: ${if (ports.optBoolean(port)) "Listening" else "Unavailable"}")
            }
            val scripts = data.optJSONArray("scripts")
            if ("pc_script" in s.actions) {
                Text("Registered scripts")
                if (scripts == null || scripts.length() == 0) Text("No scripts registered on PC")
                for (i in 0 until (scripts?.length() ?: 0)) {
                    val key = scripts!!.getString(i)
                    OutlinedButton(enabled = s.ready, onClick = { scriptPending = key }) { Text(key) }
                }
            }
            val services = data.optJSONArray("services")
            for (i in 0 until (services?.length() ?: 0)) {
                val service = services!!.getJSONObject(i)
                val name = service.optString("Name")
                val key = service.optString("key", if (name.equals("Apache2.4",true)) "apache" else if (name.equals("mysql",true)) "mysql" else "")
                Text("$name: ${service.optString("Status")}")
                Row { for (op in listOf("start","stop","restart")) TextButton(enabled = s.ready && key.isNotEmpty(), onClick = { pending = key to op }) { Text(op) } }
            }
            var show by remember { mutableStateOf(false) }
            TextButton(onClick = { show = !show }) { Text(if (show) "Hide processes" else "Show top processes") }
            if (show) {
                val processes = data.optJSONArray("processes")
                for (i in 0 until (processes?.length() ?: 0)) {
                    val p = processes!!.getJSONObject(i)
                    Text("${p.optString("ProcessName")} · PID ${p.optInt("Id")} · ${p.optLong("WorkingSet64") / 1048576} MiB")
                    val paths = data.optJSONArray("processPaths")
                    val path = p.optString("Path", "")
                    if ("pc_process" in s.actions && path.isNotEmpty() && p.optString("Ticks", "").matches(Regex("[0-9]{1,19}")) && (0 until (paths?.length() ?: 0)).any { paths!!.optString(it).equals(path, true) }) {
                        TextButton(enabled = s.ready, onClick = { processPending = p }) { Text("Terminate") }
                    }
                }
            }
        }
    }
    schedulePending?.let { (key, op) ->
        AlertDialog(onDismissRequest = { schedulePending = null }, title = { Text("$op schedule for $key?") }, text = {
            Column {
                Text("Only the dedicated managed script task is affected. It may run independently of builds.")
                if (op != "delete") OutlinedTextField(value = scheduleWhen, onValueChange = { scheduleWhen = it }, label = { Text("YYYY-MM-DD HH:MM (PC time)") }, singleLine = true)
            }
        }, confirmButton = { TextButton(enabled = s.ready && (op == "delete" || scheduleWhen.isNotBlank()), onClick = { schedulePending = null; vm.submit(JSONObject().put("action", "pc_schedule").put("script", key).put("operation", op).put("when", scheduleWhen).put("confirm", "SCHEDULE")) }) { Text("Confirm") } }, dismissButton = { TextButton(onClick = { schedulePending = null }) { Text("Cancel") } })
    }
    processPending?.let { p ->
        AlertDialog(onDismissRequest = { processPending = null }, title = { Text("Terminate ${p.optString("ProcessName")}? ") }, text = { Text("PID ${p.optInt("Id")}. Forced termination can lose unsaved work.") }, confirmButton = { TextButton(enabled = s.ready, onClick = { processPending = null; vm.submit(JSONObject().put("action", "pc_process").put("pid", p.optInt("Id")).put("ticks", p.optString("Ticks")).put("path", p.optString("Path")).put("confirm", "PROCESS")) }) { Text("Terminate") } }, dismissButton = { TextButton(onClick = { processPending = null }) { Text("Cancel") } })
    }
    powerPending?.let { op ->
        AlertDialog(onDismissRequest = { powerPending = null }, title = { Text("Confirm PC $op?") }, text = { Text("The PC may disconnect immediately. Independent tasks and unsaved work may be affected.") }, confirmButton = { TextButton(enabled = s.ready, onClick = { powerPending = null; vm.submit(JSONObject().put("action", "pc_power").put("operation", op).put("confirm", "POWER")) }) { Text("Confirm $op") } }, dismissButton = { TextButton(onClick = { powerPending = null }) { Text("Cancel") } })
    }
    taskPending?.let { (key, op) ->
        AlertDialog(onDismissRequest = { taskPending = null }, title = { Text("$op task $key?") }, text = { Text("This requests a Windows scheduled task operation. The task may continue independently of this app.") }, confirmButton = { TextButton(enabled = s.ready, onClick = { taskPending = null; vm.submit(JSONObject().put("action", "pc_task").put("task", key).put("operation", op).put("confirm", "TASK")) }) { Text("Confirm") } }, dismissButton = { TextButton(onClick = { taskPending = null }) { Text("Cancel") } })
    }
    scriptPending?.let { key ->
        AlertDialog(onDismissRequest = { scriptPending = null }, title = { Text("Run $key?") }, text = { Text("Execute the registered Python script on the PC.") }, confirmButton = { TextButton(enabled = s.ready, onClick = { scriptPending = null; vm.submit(JSONObject().put("action", "pc_script").put("script", key).put("confirm", "SCRIPT")) }) { Text("Run") } }, dismissButton = { TextButton(onClick = { scriptPending = null }) { Text("Cancel") } })
    }
    pending?.let { (service,op) ->
        AlertDialog(onDismissRequest = { pending = null }, title = { Text("$op $service?") }, text = { Text("This can interrupt local website services. Administrator permissions may be required.") }, confirmButton = { TextButton(enabled = s.ready,onClick = { pending = null; vm.submit(JSONObject().put("action","pc_service").put("service",service).put("operation",op).put("confirm","SERVICE")) }) { Text("Confirm") } }, dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } })
    }
}
