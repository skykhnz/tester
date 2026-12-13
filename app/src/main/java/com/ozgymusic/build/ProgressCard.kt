package com.ozgymusic.build

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject

@Composable fun ProgressCard(parsed: ParsedLog, finished: Boolean = false) {
    val progress = parsed.progress
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        parsed.stage?.let { Text("Generation stages · ${it.summary}", color = Muted, style = MaterialTheme.typography.labelSmall) }
        Text(if (finished) "Operation finished" else progress?.label ?: "Waiting for generator output…", style = MaterialTheme.typography.bodyMedium)
        if (!finished) {
            val fraction = progress?.fraction
            if (fraction != null) {
                LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                Text("${progress.summary} items completed", color = Blue, style = MaterialTheme.typography.labelSmall)
            } else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

