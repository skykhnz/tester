package com.ozgymusic.build

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

@Composable fun BuildQueue(vm: BuildViewModel) {
    val s = vm.state
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var delay by remember { mutableStateOf("0") }
    var dry by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    fun request(body: JSONObject? = null) {
        busy = true
        scope.launch {
            try {
                val a = RemoteApi(s.url,s.token).request("/queue",body).getJSONArray("items")
                rows = (0 until a.length()).map { a.getJSONObject(it) }; message = "${rows.size} queued"
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = e.message ?: "Queue unavailable" }
            finally { busy = false }
        }
    }
    LaunchedEffect(s.url,s.token) { request() }
    SectionCard("Build queue") {
        Text("Current selection: ${s.sections.sorted().joinToString()}")
        OutlinedTextField(delay,{ delay = it.take(6) },label={Text("Delay in minutes (0 = now)")},singleLine=true,modifier=Modifier.fillMaxWidth())
        Row { Checkbox(dry,{dry=it}); Text("Dry run (plan only)") }
        Button(enabled=!busy && validSections(s.sections) && delay.toIntOrNull()?.let { it in 0..525600 } == true,onClick={request(JSONObject().put("op","add").put("delay",delay.toInt()).put("request",vm.buildPayload().put("dry_run",dry)))}) { Text("Queue current build") }
        OutlinedButton(enabled=!busy,onClick={request()}) { Text("Refresh queue") }
        Text(message)
        rows.forEach { row ->
            val id=row.getString("id")
            Text(row.getJSONObject("request").optString("name", row.getJSONObject("request").optJSONArray("sections").toString()))
            if (row.optInt("repeat") > 0) Text("Recurring every ${row.optInt("repeat") / 86400} day(s)")
            Text(DateFormat.getDateTimeInstance().format(Date((row.getDouble("due")*1000).toLong())))
            Row {
                TextButton(enabled=!busy,onClick={request(JSONObject().put("op","up").put("id",id))}) { Text("Move up") }
                TextButton(enabled=!busy,onClick={request(JSONObject().put("op","remove").put("id",id))}) { Text("Cancel queued") }
            }
        }
        s.history.filter { it.action == "build" && it.status in setOf("failed","cancelled") }.take(3).forEach { job ->
            TextButton(enabled=!busy,onClick={request(JSONObject().put("op","retry").put("id",job.id))}) { Text("Retry ${job.id.take(8)} (${job.status})") }
        }
    }
}
