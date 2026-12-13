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
    SectionCard("Workflow scheduler") {
        Text("Select a predefined workflow. No steps can be edited here.")
        val presets = listOf("Full site build" to listOf(JSONObject().put("action","build").put("sections",JSONArray().put("all"))), "Build current selection" to listOf(vm.buildPayload()), "Refresh videos" to listOf(JSONObject().put("action","video")), "Refresh videos and build full site" to listOf(JSONObject().put("action","video"),JSONObject().put("action","build").put("sections",JSONArray().put("all"))))
        presets.forEach { (title, plan) -> OutlinedButton(enabled=!busy,onClick={name=title; steps=plan; confirm=false}) { Text(title) } }
        val keys = prefs.all.keys.filter { it.startsWith("template:") || it == "template" }.sorted()
        keys.forEach { key -> OutlinedButton(enabled=!busy,onClick={
            try { val template=JSONObject(prefs.getString(key,null) ?: error("Template unavailable")); name=template.getString("name"); val a=template.getJSONArray("steps"); steps=(0 until a.length()).map { a.getJSONObject(it) }; confirm=false; message="Template loaded" } catch(e:Exception) { message=e.message.orEmpty() }
        }) { Text("Saved: " + key.removePrefix("template:").ifBlank { "Default" }) } }
        if (name.isNotBlank()) Text("Selected: $name · ${steps.size} step(s)")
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
        Text(message)
    }
}
