package com.ozgymusic.build

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable fun AdvancedFiles(vm: BuildViewModel) {
    val s=vm.state
    val scope=rememberCoroutineScope()
    var path by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("") }
    var data by remember { mutableStateOf("") }
    var hash by remember { mutableStateOf("") }
    var snapshot by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf("") }
    val context=LocalContext.current
    val upload=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) { busy=true; val target=path; scope.launch {
            try {
                val bytes=withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { stream ->
                    val out=java.io.ByteArrayOutputStream(); val buffer=ByteArray(8192)
                    while(true) { val n=stream.read(buffer); if(n<0) break; require(out.size()+n<=262144) { "File too large" }; out.write(buffer,0,n) }; out.toByteArray()
                } ?: error("Cannot open file") }
                RemoteApi(s.url,s.token).request("/file-operations",JSONObject().put("op","upload").put("path",target).put("data",Base64.encodeToString(bytes,Base64.NO_WRAP)))
                message="File created locally"; hash=""
            } catch(e:CancellationException) { throw e } catch(e:Exception) { message=e.message ?: "Upload failed" } finally { busy=false }
        } }
    }
    val download=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if(uri!=null) { busy=true; val target=path; scope.launch {
            try {
                val result=RemoteApi(s.url,s.token).request("/file-operations",JSONObject().put("op","download").put("path",target))
                val bytes=Base64.decode(result.getString("data"),Base64.DEFAULT)
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("Cannot open destination") }
                message="Downloaded ${bytes.size} bytes"
            } catch(e:CancellationException) { throw e } catch(e:Exception) { message=e.message ?: "Download failed" } finally { busy=false }
        } }
    }
    fun request(op:String) {
        busy=true
        val body=JSONObject().put("op",op).put("path",path).put("destination",destination).put("sha256",hash).put("id",snapshot).put("data",Base64.encodeToString(data.toByteArray(Charsets.UTF_8),Base64.NO_WRAP))
        scope.launch {
            try {
                val r=RemoteApi(s.url,s.token).request("/file-operations",body)
                if(op=="download") { hash=r.getString("sha256"); message="File checksum loaded. Binary transfer is available through the API." }
                else { message=r.toString(); hash=""; if(r.has("snapshot")) snapshot=r.getString("snapshot") }
            } catch(e:CancellationException) { throw e } catch(e:Exception) { message=e.message ?: "Operation failed" } finally { busy=false }
        }
    }
    SectionCard("Advanced local files") {
        Text("Requires local authorization. Changes are not published. Maximum 256 KiB per file.")
        OutlinedTextField(path,{path=it; hash=""},label={Text("Relative file path")},enabled=!busy,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(destination,{destination=it},label={Text("Rename destination")},enabled=!busy,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(data,{data=it.take(60000)},label={Text("New UTF-8 file contents")},enabled=!busy,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(snapshot,{snapshot=it},label={Text("Recovery snapshot ID")},enabled=!busy,modifier=Modifier.fillMaxWidth())
        listOf("download" to "Read checksum","history" to "Recovery history","upload" to "Create text file","rename" to "Rename","delete" to "Delete","restore" to "Restore missing file","restore_replace" to "Restore previous version").forEach { (op,label) ->
            OutlinedButton(enabled=!busy && s.ready && path.isNotBlank() && (op !in listOf("rename","delete","restore_replace") || hash.isNotBlank()),onClick={if(op in listOf("download","history")) request(op) else confirm=op}) { Text(label) }
        }
        OutlinedButton(enabled=!busy && s.ready && path.isNotBlank(),onClick={confirm="pick-upload"}) { Text("Upload device file") }
        OutlinedButton(enabled=!busy && s.ready && path.isNotBlank(),onClick={download.launch(path.substringAfterLast('/'))}) { Text("Download to device") }
        Text(message)
    }
    if(confirm.isNotEmpty()) AlertDialog(onDismissRequest={confirm=""},title={Text("Confirm $confirm")},text={Text("Local file: $path")},confirmButton={TextButton(onClick={val op=confirm; confirm=""; if(op=="pick-upload") upload.launch(arrayOf("*/*")) else request(op)}){Text("Confirm")}},dismissButton={TextButton(onClick={confirm=""}){Text("Cancel")}})
}
