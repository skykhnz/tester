package com.ozgymusic.build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import org.json.JSONObject

@Composable fun Stage3Tools(vm: BuildViewModel) {
    val s=vm.state
    var source by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    SectionCard("Individual article / language build") {
        OutlinedTextField(language,{language=it},label={Text("Article locale, e.g. en")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(source,{source=it},label={Text("Article source ID (blank = all)")},modifier=Modifier.fillMaxWidth())
        Button(enabled=s.ready && Regex("[a-z]{2}(-[a-z]{2})?").matches(language),onClick={confirm=true}) { Text("Build selected articles") }
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Build $language articles?")},text={Text("Generates article pages only; does not publish or rebuild indexes.")},confirmButton={TextButton(onClick={confirm=false; vm.submit(JSONObject().put("action","article_language").put("language",language).put("source",source))}) { Text("Build") }},dismissButton={TextButton(onClick={confirm=false}) { Text("Cancel") }})
}
