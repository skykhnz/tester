package com.ozgymusic.build

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import org.json.JSONArray
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable fun WorkflowScheduler(vm: BuildViewModel) {
    val s=vm.state
    val scope=rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var at by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val prefs=androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("workflow-templates",0)
    var templateName by remember { mutableStateOf("") }
    val labels=linkedMapOf("build" to "Build selection", "video" to "Refresh videos", "sync" to "Sync private data", "deploy" to "Publish changed files", "deployment_status" to "Deployment status", "indexnow" to "IndexNow")
    SectionCard("Workflow scheduler") {
        OutlinedTextField(name,{name=it.take(60)},label={Text("Workflow name")},modifier=Modifier.fillMaxWidth())
        labels.forEach { (key,label) -> TextButton(enabled=steps.size<12 && !busy && (key!="build" || validSections(s.sections)),onClick={steps=steps+(when(key) { "build" -> vm.buildPayload(); "deploy" -> JSONObject().put("action",key).put("mode",3).put("selection","changed"); else -> JSONObject().put("action",key) }); confirm=false}) { Text("Add: $label") } }
        steps.forEachIndexed { i,step ->
            val key=step.getString("action")
            Text("${i+1}. ${labels[key]} ${if(key=="build") step.optJSONArray("sections").toString() else ""}")
            Row {
                TextButton(enabled=!busy,onClick={ val policies=listOf("stop","continue","on_failure","on_success"); val next=policies[(policies.indexOf(step.optString("policy","stop"))+1)%policies.size]; steps=steps.mapIndexed { index,x -> if(index==i) JSONObject(x.toString()).put("policy",next) else x }; confirm=false }) { Text(step.optString("policy","stop")) }
                TextButton(enabled=i>0 && !busy,onClick={steps=steps.toMutableList().apply { val x=removeAt(i); add(i-1,x) }; confirm=false}) { Text("Up") }
                TextButton(enabled=!busy,onClick={steps=steps.filterIndexed { index,_ -> index!=i }; confirm=false}) { Text("Remove") }
            }
        }
        Text("Build steps capture the Build selection when added. Sync uses changed data, both destinations. Step policy: stop = abort on error; continue = run regardless; on_failure/on_success = conditional. Publishing is blocked after any failure.")
        OutlinedTextField(at,{at=it.take(16)},label={Text("Local date/time: yyyy-MM-dd HH:mm")},supportingText={Text("Blank = now; uses phone timezone")},modifier=Modifier.fillMaxWidth())
        listOf(0 to "Once",86400 to "Every 24 hours",604800 to "Every 7 days").forEach { (value,label) -> Row { RadioButton(selected=repeat==value,onClick={repeat=value; confirm=false}); Text(label) } }
        if (steps.any { it.optString("action")=="deploy" }) Row { Checkbox(confirm,{confirm=it}); Text("Authorize live publishing for every occurrence") }
        Button(enabled=!busy && name.isNotBlank() && steps.isNotEmpty() && (!steps.any { it.optString("action")=="deploy" } || confirm),onClick={
            busy=true
            scope.launch {
                try {
                    val whenIso=if(at.isBlank()) "" else LocalDateTime.parse(at,DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(java.time.format.ResolverStyle.STRICT)).atZone(ZoneId.systemDefault()).toOffsetDateTime().toString()
                    val array=JSONArray()
                    steps.forEach { array.put(it) }
                    val plan=JSONObject().put("name",name).put("steps",array).put("publish_confirmed",confirm)
                    RemoteApi(s.url,s.token).request("/queue",JSONObject().put("op","workflow").put("request",plan).put("at",whenIso).put("repeat",repeat))
                    message="Workflow scheduled. Refresh Build queue to view or cancel."; confirm=false
                } catch(e: CancellationException) { throw e } catch(e: Exception) { message=e.message ?: "Scheduling failed" } finally { busy=false }
            }
        }) { Text("Schedule workflow") }
        OutlinedTextField(templateName,{templateName=it.take(60)},label={Text("Template name (blank = default)")},modifier=Modifier.fillMaxWidth())
        Text("Saved: "+prefs.all.keys.filter { it.startsWith("template:") }.map { it.removePrefix("template:") }.sorted().joinToString())
        Row {
            TextButton(enabled=!busy && name.isNotBlank() && steps.isNotEmpty(),onClick={
                prefs.edit().putString("template:"+templateName.trim(),JSONObject().put("name",name).put("steps",JSONArray().apply { steps.forEach { put(it) } }).toString()).apply(); message="Template saved on phone"
            }) { Text("Save template") }
            TextButton(enabled=!busy,onClick={
                try { val template=JSONObject(prefs.getString("template:"+templateName.trim(),null) ?: (if(templateName.isBlank()) prefs.getString("template",null) else null) ?: error("No saved template")); name=template.getString("name"); val a=template.getJSONArray("steps"); steps=(0 until a.length()).map { a.getJSONObject(it) }; confirm=false; message="Template loaded" } catch(e:Exception) { message=e.message ?: "Cannot load template" }
            }) { Text("Load template") }
        }
        Text(message)
    }
}
