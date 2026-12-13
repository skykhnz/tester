package com.ozgymusic.build

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable fun CodexScheduler(vm: BuildViewModel) {
    val s=vm.state
    val scope=rememberCoroutineScope()
    val context=LocalContext.current
    var sessions by remember(s.url,s.token) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var tasks by remember(s.url,s.token) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var logs by remember(s.url,s.token) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var selected by remember(s.url,s.token) { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var page by remember { mutableIntStateOf(0) }
    var prompt by remember { mutableStateOf("Continue the unfinished task.") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var time by remember { mutableStateOf(LocalTime.now().plusMinutes(5).withSecond(0).withNano(0)) }
    var pcTime by remember { mutableStateOf("") }
    var timezone by remember { mutableStateOf("") }
    var executable by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var logText by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<JSONObject?>(null) }
    val format=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")
    val at=LocalDateTime.of(date,time).format(format)
    fun rows(r:JSONObject,key:String):List<JSONObject> { val a=r.optJSONArray(key) ?: return emptyList(); return (0 until a.length()).map { a.getJSONObject(it) } }
    fun refresh(body:JSONObject?=null) {
        busy=true; message=""
        scope.launch {
            try {
                val api=RemoteApi(s.url,s.token)
                if(body!=null) { api.request("/codex-scheduler",body); message=if(body.optString("op")=="cancel") "Scheduled task removed. Already queued messages are not withdrawn." else "Windows task registered. Check execution logs after the scheduled time." }
                val r=api.request("/codex-scheduler")
                sessions=rows(r,"sessions"); tasks=rows(r,"tasks"); logs=rows(r,"logs")
                val initial=pcTime.isBlank(); pcTime=r.optString("pcTime"); timezone=r.optString("timezone"); executable=r.optString("executable")
                if(initial) runCatching { LocalDateTime.parse(pcTime,format).plusMinutes(5) }.getOrNull()?.let { date=it.toLocalDate(); time=it.toLocalTime() }
                if(sessions.none { it.optString("id")==selected }) selected=""
            } catch(e:CancellationException) { throw e } catch(e:Exception) { message=e.message.orEmpty() } finally { busy=false }
        }
    }
    LaunchedEffect(s.url,s.token) { refresh() }
    val matches=sessions.filter { it.optString("title").contains(query,true) || it.optString("id").contains(query,true) }
    SectionCard("Schedule Codex continuation") {
        Text(if(pcTime.isBlank()) "Loading Windows clock…" else "Windows time: $pcTime · $timezone",style=MaterialTheme.typography.bodySmall)
        if(executable.isBlank() && !busy) Text("Codex executable not detected. Install or open the desktop app.",color=MaterialTheme.colorScheme.error)
        OutlinedButton(enabled=!busy,onClick={refresh()}) { Text("Refresh conversations and tasks") }
        OutlinedTextField(query,{query=it;page=0},label={Text("Search title or session ID")},singleLine=true,modifier=Modifier.fillMaxWidth())
        Text("${matches.size} conversations")
        matches.drop(page*10).take(10).forEach { row ->
            val id=row.optString("id")
            Row { RadioButton(selected==id,onClick={selected=id}); TextButton(onClick={selected=id}) { Text(row.optString("title")) } }
        }
        Row { TextButton(enabled=page>0,onClick={page--}) { Text("Previous") }; TextButton(enabled=(page+1)*10<matches.size,onClick={page++}) { Text("Next") } }
        if(selected.isNotBlank()) Text("Selected: "+(sessions.firstOrNull{it.optString("id")==selected}?.optString("title") ?: selected))
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick={DatePickerDialog(context,{_,y,m,d->date=LocalDate.of(y,m+1,d)},date.year,date.monthValue-1,date.dayOfMonth).show()},modifier=Modifier.weight(1f)) { Text(date.toString()) }
            OutlinedButton(onClick={TimePickerDialog(context,{_,h,m->time=LocalTime.of(h,m)},time.hour,time.minute,true).show()},modifier=Modifier.weight(1f)) { Text(time.format(DateTimeFormatter.ofPattern("HH:mm"))) }
        }
        OutlinedTextField(prompt,{prompt=it.take(2000)},label={Text("Continuation message")},modifier=Modifier.fillMaxWidth())
        val existing=tasks.any { it.optBoolean("managed") && it.optString("id")==selected }
        Button(enabled=!busy && executable.isNotBlank() && selected.isNotBlank() && prompt.isNotBlank(),onClick={confirm=JSONObject().put("op","schedule").put("session",selected).put("at",at).put("prompt",prompt).put("confirm","CODEX")},modifier=Modifier.fillMaxWidth()) { Text(if(existing) "Reschedule continuation" else "Schedule continuation") }
        Text("One-time Windows task. Keep PC awake, Windows logged in and Codex open. Runs when available if the time is missed. No automatic retry.",style=MaterialTheme.typography.bodySmall)
        if(message.isNotBlank()) Text(message)
    }
    SectionCard("Scheduled tasks") {
        if(tasks.isEmpty()) Text("No Codex tasks found.")
        tasks.forEach { row ->
            Text(row.optString("title"),style=MaterialTheme.typography.titleSmall)
            Text("${row.optString("state")} · Next: ${row.optString("next").ifBlank { "None" }} · Result: ${row.optString("lastResult")}",style=MaterialTheme.typography.bodySmall)
            if(row.optBoolean("managed")) Row {
                TextButton(enabled=!busy && row.optString("state")!="Running",onClick={selected=row.optString("id");query=selected;page=0;prompt=row.optString("prompt").ifBlank { "Continue the unfinished task." };runCatching { LocalDateTime.parse(row.optString("at"),format) }.getOrNull()?.let { date=it.toLocalDate();time=it.toLocalTime() };message="Choose a new date and time, then reschedule above."}) { Text("Reschedule") }
                TextButton(enabled=!busy && row.optString("state")!="Running",onClick={confirm=JSONObject().put("op","cancel").put("session",row.optString("id")).put("confirm","CODEX")}) { Text("Cancel task") }
            } else Text("Legacy task: manage on PC.",color=Muted)
            HorizontalDivider()
        }
    }
    SectionCard("Execution logs") {
        Text("Exit code 0 confirms CLI execution only, not successful conversation resumption.",style=MaterialTheme.typography.bodySmall)
        if(logs.isEmpty()) Text("No execution logs yet.")
        logs.forEach { row -> TextButton(enabled=!busy,onClick={busy=true;scope.launch { try { logText=RemoteApi(s.url,s.token).request("/codex-scheduler",JSONObject().put("op","log").put("name",row.optString("name"))).optString("text") } catch(e:CancellationException) { throw e } catch(e:Exception) { message=e.message.orEmpty();logText=message } finally { busy=false } }}) { Text(row.optString("modified")+" · "+row.optString("name").take(8)) } }
    }
    confirm?.let { body -> AlertDialog(onDismissRequest={confirm=null},title={Text(if(body.optString("op")=="cancel") "Cancel scheduled task?" else "Schedule / replace Codex task?")},text={Text(if(body.optString("op")=="cancel") "This removes the Windows task, not an already queued Codex message." else "Run once at ${body.optString("at")} (PC time). This may modify project files. An existing compatible task for this conversation will be replaced.")},confirmButton={TextButton(onClick={confirm=null;refresh(body)}) { Text("Confirm") }},dismissButton={TextButton(onClick={confirm=null}) { Text("Back") }}) }
    logText?.let { text -> AlertDialog(onDismissRequest={logText=null},title={Text("Execution log (tail)")},text={androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max=420.dp)) { item { SelectionContainer { Text(text) } } }},confirmButton={TextButton(onClick={logText=null}) { Text("Close") }}) }
}
