package com.ozgymusic.build

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

@Composable fun CodexScheduler(vm: BuildViewModel) {
    val s = vm.state
    val scope = rememberCoroutineScope()
    var sessions by remember(s.url,s.token) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var selected by remember(s.url,s.token) { mutableStateOf("") }
    var prompt by remember(s.url,s.token) { mutableStateOf("Continue the unfinished task.") }
    var delay by remember { mutableStateOf("0") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var confirm by remember(s.url,s.token) { mutableStateOf(false) }
    SectionCard("Codex scheduler") {
        OutlinedButton(enabled=!busy,onClick={
            busy=true
            scope.launch {
                try {
                    val a=RemoteApi(s.url,s.token).request("/codex").getJSONArray("sessions")
                    sessions=(0 until a.length()).map { a.getJSONObject(it) }; selected=""
                    message=if(sessions.isEmpty()) "No locally authorized conversations" else "Select a conversation"
                } catch(e: CancellationException) { throw e } catch(e: Exception) { sessions=emptyList(); selected=""; message=e.message.orEmpty() } finally { busy=false }
            }
        }) { Text("Load registered conversations") }
        sessions.forEach { session ->
            Row { RadioButton(selected==session.getString("id"), { selected=session.getString("id") }); Text(session.getString("title")) }
        }
        OutlinedTextField(prompt,{prompt=it.take(2000)},label={Text("Continuation prompt")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(delay,{delay=it.take(6)},label={Text("Delay in minutes")},singleLine=true)
        Button(enabled=!busy && selected.isNotEmpty() && prompt.isNotBlank() && delay.toIntOrNull()?.let { it in 0..525600 }==true,onClick={confirm=true}) { Text("Schedule Codex resume") }
        Text(message)
        Text("Cancel pending requests in Build queue. Job success means CLI submission succeeded, not conversation completion.")
        s.history.filter { it.action=="codex" }.take(5).forEach { job -> TextButton(onClick={vm.viewJob(job.id)}) { Text("${job.status} · ${job.id.take(8)}") } }
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Schedule Codex continuation?")},text={Text("Submit the selected prompt after $delay minutes. Codex may modify project files.")},confirmButton={TextButton(onClick={
        confirm=false; busy=true
        scope.launch {
            try {
                RemoteApi(s.url,s.token).request("/queue",JSONObject().put("op","codex").put("delay",delay.toInt()).put("request",JSONObject().put("action","codex").put("session",selected).put("prompt",prompt).put("confirm","CODEX")))
                message="Queued; refresh Build queue to manage."
            } catch(e: CancellationException) { throw e } catch(e: Exception) { message=e.message.orEmpty() } finally { busy=false }
        }
    }) { Text("Confirm") }},dismissButton={TextButton(onClick={confirm=false}) { Text("Cancel") }})
}
