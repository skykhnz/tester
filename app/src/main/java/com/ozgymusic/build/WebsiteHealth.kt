package com.ozgymusic.build

import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

@Composable fun WebsiteHealth(vm: BuildViewModel) {
    val s = vm.state
    val scope = rememberCoroutineScope()
    var result by remember(s.url, s.token) { mutableStateOf<JSONObject?>(null) }
    var busy by remember(s.url, s.token) { mutableStateOf(false) }
    var message by remember(s.url, s.token) { mutableStateOf("") }
    var details by remember { mutableStateOf(false) }
    SectionCard("Website health") {
        Text("Public homepage · HTTPS")
        OutlinedButton(enabled = !busy, onClick = {
            busy = true; message = ""; result = null
            scope.launch {
                try { result = RemoteApi(s.url, s.token).request("/website-health") }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { message = e.message ?: "Probe unavailable" }
                finally { busy = false }
            }
        }) { Text(if (busy) "Checking…" else "Check website") }
        result?.let { r ->
            Text("HTTP: " + if (r.isNull("status")) "Unavailable" else r.optInt("status").toString())
            if (details || !r.isNull("error")) {
            Text("Elapsed: ${r.optLong("responseMs")} ms")
            Text("Certificate: " + if (r.isNull("certificateDays")) "Not verified" else "${r.optInt("certificateDays")} days remaining")
            Text("Checked: ${r.optString("checkedAt")}")
            if (!r.isNull("error")) Text("Probe error: ${r.optString("error")}")
            }
        }
        if (message.isNotBlank()) Text(message)
        TextButton(onClick={details=!details}) { Text(if(details) "Hide diagnostics" else "Show diagnostics / detailed audit") }
    }
    if (details && "site-audit" in s.features) SiteAudit(vm)
}
