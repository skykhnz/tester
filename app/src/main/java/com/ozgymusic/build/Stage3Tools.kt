package com.ozgymusic.build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.net.URLEncoder

@Composable fun Stage3Tools(vm:BuildViewModel) {
    val s=vm.state
    val scope=rememberCoroutineScope()
    var path by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    fun call(route:String,body:JSONObject?=null) {
        busy=true; scope.launch {
            try { val r=RemoteApi(s.url,s.token).request(route,body)
                if(body==null) { val a=r.getJSONArray("entries"); result=(if(r.optBoolean("truncated")) "Partial comparison\n" else "Comparison complete\n")+(0 until a.length()).map { a.getJSONObject(it) }.filter { it.optString("status") !in listOf("Same","Folder") }.joinToString("\n") { "${it.optString("status")}: ${it.optString("path")}" }.ifBlank { "No differences in scanned files" } }
                else result="Build submitted: ${r.optString("id")}" 
            } catch(e:CancellationException) { throw e } catch(e:Exception) { result=e.message ?: "Operation failed" } finally { busy=false }
        }
    }
    SectionCard("Advanced build and comparison") {
        OutlinedTextField(path,{path=it},label={Text("Relative directory (blank = root)")},modifier=Modifier.fillMaxWidth())
        OutlinedButton(enabled=!busy,onClick={call("/compare-tree?path="+URLEncoder.encode(path,"UTF-8"))}) { Text("Compare directory tree (up to 5 folders)") }
        OutlinedTextField(language,{language=it},label={Text("Article locale, e.g. en")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(source,{source=it},label={Text("Article source ID (blank = all)")},modifier=Modifier.fillMaxWidth())
        Button(enabled=!busy && s.ready && Regex("[a-z]{2}(-[a-z]{2})?").matches(language),onClick={confirm=true}) { Text("Build selected articles") }
        Text(result)
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Build $language articles?")},text={Text("Generates article pages only; does not publish or rebuild indexes.")},confirmButton={TextButton(onClick={confirm=false; call("/run",JSONObject().put("action","article_language").put("language",language).put("source",source))}) { Text("Build") }},dismissButton={TextButton(onClick={confirm=false}) { Text("Cancel") }})
}
