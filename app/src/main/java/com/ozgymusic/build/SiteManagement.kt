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

@Composable fun ArticleSource(vm: BuildViewModel) {
    val s=vm.state
    val scope=rememberCoroutineScope()
    var query by remember(s.url,s.token) { mutableStateOf("") }
    var result by remember(s.url,s.token) { mutableStateOf<JSONObject?>(null) }
    var source by remember(s.url,s.token) { mutableStateOf<JSONObject?>(null) }
    var draft by remember(s.url,s.token) { mutableStateOf("") }
    var busy by remember(s.url,s.token) { mutableStateOf(false) }
    var message by remember(s.url,s.token) { mutableStateOf("") }
    var confirm by remember(s.url,s.token) { mutableStateOf(false) }
    fun request(path:String, body:JSONObject?=null, done:(JSONObject)->Unit) {
        busy=true; message=""
        scope.launch {
            try { done(RemoteApi(s.url,s.token).request(path,body)) }
            catch(e:CancellationException) { throw e }
            catch(e:Exception) { message=e.message ?: "Request failed" }
            finally { busy=false }
        }
    }
    fun load(offset:Int) { request("/article-list?q=${URLEncoder.encode(query,"UTF-8")}&offset=$offset") { result=it } }
    SectionCard("Article source editor") {
        Text("Local Markdown sources. Saving does not publish. Build and publish separately using existing controls.")
        OutlinedTextField(value=query,onValueChange={query=it},label={Text("Source path search")},singleLine=true)
        OutlinedButton(enabled=!busy && source==null,onClick={load(0)}) { Text("Search") }
        result?.let { r ->
            if(source==null) {
                val rows=r.optJSONArray("items")
                if(rows!=null) for(i in 0 until rows.length()) {
                    val path=rows.getString(i)
                    OutlinedButton(enabled=!busy,onClick={request("/article-source?path=${URLEncoder.encode(path,"UTF-8")}") { source=it; draft=it.optString("text") }}) { Text(path) }
                }
                val offset=r.optInt("offset")
                OutlinedButton(enabled=!busy && offset>0,onClick={load((offset-30).coerceAtLeast(0))}) { Text("Previous") }
                OutlinedButton(enabled=!busy && offset+30<r.optInt("total"),onClick={load(offset+30)}) { Text("Next") }
            }
            source?.let { a ->
                Text(a.optString("path"))
                val editable=r.optBoolean("editable") && !a.isNull("sha256") && !a.optBoolean("truncated")
                OutlinedTextField(value=draft,onValueChange={draft=it},readOnly=!editable || busy,label={Text("Markdown")},maxLines=18)
                OutlinedButton(enabled=editable && !busy && draft!=a.optString("text"),onClick={confirm=true}) { Text("Save local source") }
                OutlinedButton(enabled=!busy,onClick={source=null; draft=""}) { Text("Close / discard edits") }
                if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Save source changes?")},text={Text("This changes the local Markdown file, not the live website.")},confirmButton={TextButton(onClick={confirm=false; request("/article-source",JSONObject().put("path",a.optString("path")).put("text",draft).put("sha256",a.optString("sha256"))) { saved -> a.put("sha256",saved.optString("sha256")); a.put("text",draft); source=JSONObject(a.toString()); message="Saved locally" }}) { Text("Save") }},dismissButton={TextButton(onClick={confirm=false}) { Text("Cancel") }})
            }
        }
        if(message.isNotBlank()) Text(message)
    }
}
