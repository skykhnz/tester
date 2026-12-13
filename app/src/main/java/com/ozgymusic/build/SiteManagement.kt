package com.ozgymusic.build

import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.net.URLEncoder

@Composable fun SiteAudit(vm: BuildViewModel) {
    val s = vm.state
    val scope = rememberCoroutineScope()
    var result by remember(s.url,s.token) { mutableStateOf<JSONObject?>(null) }
    var busy by remember(s.url,s.token) { mutableStateOf(false) }
    var error by remember(s.url,s.token) { mutableStateOf("") }
    fun load(start: Boolean) {
        busy = true; error = ""
        scope.launch {
            try {
                val api = RemoteApi(s.url,s.token)
                if (start) api.request("/site-audit",JSONObject())
                do {
                    val current = api.request("/site-audit")
                    result = current
                    if (!current.optBoolean("running")) break
                    delay(3000)
                } while (true)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "Audit unavailable" }
            finally { busy = false }
        }
    }
    SectionCard("Website audit") {
        Text("Live sample: up to 40 pages and 60 internal references. Redirects are not followed.")
        OutlinedButton(enabled = !busy,onClick = { load(true) }) { Text("Start audit") }
        OutlinedButton(enabled = !busy,onClick = { load(false) }) { Text("Load report") }
        if (busy) Text("Audit running or loading…")
        if (error.isNotBlank()) Text(error)
        result?.let { r ->
            if (!r.isNull("error")) Text(r.optString("error"))
            r.optJSONObject("report")?.let { report ->
                Text("Checked: ${report.optString("checkedAt")}")
                Text("References: ${report.optInt("referencesChecked")} / ${report.optInt("referencesDiscovered")}")
                for (key in listOf("notes","pages","referenceIssues")) {
                    val rows = report.optJSONArray(key) ?: continue
                    for (i in 0 until rows.length()) {
                        val row = rows.optJSONObject(i)
                        if (row == null) Text(rows.optString(i))
                        else if (key != "pages" || (row.optJSONArray("issues")?.length() ?: 0) > 0)
                            Text("${row.optString("path")} · ${row.optString("status")} ${row.optJSONArray("issues") ?: ""}")
                    }
                }
            }
        }
    }
}

@Composable fun SiteContent(vm: BuildViewModel) {
    val s = vm.state
    val scope = rememberCoroutineScope()
    var query by remember(s.url,s.token) { mutableStateOf("") }
    var language by remember(s.url,s.token) { mutableStateOf("") }
    var result by remember(s.url,s.token) { mutableStateOf<JSONObject?>(null) }
    var busy by remember(s.url,s.token) { mutableStateOf(false) }
    var error by remember(s.url,s.token) { mutableStateOf("") }
    fun load(offset: Int) {
        busy = true; error = ""
        val q = URLEncoder.encode(query,"UTF-8"); val lang = URLEncoder.encode(language,"UTF-8")
        scope.launch {
            try { result = RemoteApi(s.url,s.token).request("/site-content?q=$q&language=$lang&offset=$offset") }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "Inventory unavailable" }
            finally { busy = false }
        }
    }
    SectionCard("Ozpanel content inventory") {
        Text("Read-only local generated snapshot, not live publication status.")
        OutlinedTextField(value=query,onValueChange={query=it},label={Text("Title or path")},singleLine=true)
        OutlinedTextField(value=language,onValueChange={language=it},label={Text("Language code (optional)")},singleLine=true)
        OutlinedButton(enabled=!busy,onClick={load(0)}) { Text("Search") }
        if (error.isNotBlank()) Text(error)
        result?.let { r ->
            val offset=r.optInt("offset"); val total=r.optInt("total")
            Text("Generated: ${r.optString("generatedAt")} · $total matches")
            Text("Local checks: ${r.optJSONObject("issueCounts") ?: "None"}")
            val rows=r.optJSONArray("items")
            if (rows!=null) for (i in 0 until rows.length()) {
                val item=rows.getJSONObject(i)
                Text("${item.optString("title")} · ${item.optString("language")} · ${item.optString("date")}")
                Text(item.optString("url"),style=MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(enabled=!busy && offset>0,onClick={load((offset-30).coerceAtLeast(0))}) { Text("Previous") }
            OutlinedButton(enabled=!busy && offset+30<total,onClick={load(offset+30)}) { Text("Next") }
        }
    }
}

