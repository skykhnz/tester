package com.ozgymusic.build

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable fun ColumnScope.WorkflowsScreen(vm: BuildViewModel, load: (SavedWorkflow) -> Unit) {
    val s = vm.state
    Text("Load a saved build preset; nothing starts automatically.", color = Muted)
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (s.workflows.isEmpty()) item { Text("No saved workflows yet.", color = Muted) }
        items(s.workflows, key = { it.id }) { row ->
            OutlinedCard(onClick = { load(row) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(row.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    }
                    Text(row.sections.joinToString { id -> buildSections.find { it.id == id }?.label ?: id } + if (row.force) " · Force Rewrite" else "", color = Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable fun ColumnScope.ReadinessScreen(vm: BuildViewModel) {
    val s = vm.state
    Text("Read-only quick checks. No site files are generated, uploaded or changed. This does not replace the full build's validation.", color = Muted, style = MaterialTheme.typography.bodySmall)
    if (s.checkingReady) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Checking selected sections…") }
    if (s.readyError.isNotBlank()) Text(s.readyError, color = MaterialTheme.colorScheme.error)
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(s.readyChecks) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(when (row.status) { "pass" -> Icons.Rounded.CheckCircle; "warn" -> Icons.Rounded.WarningAmber; else -> Icons.Rounded.Cancel },
                    row.status, tint = when (row.status) { "pass" -> Lime; "warn" -> androidx.compose.ui.graphics.Color(0xFFFFCD80); else -> MaterialTheme.colorScheme.error })
                Column { Text(row.title, style = MaterialTheme.typography.titleSmall); Text(row.detail, style = MaterialTheme.typography.bodySmall, color = Muted) }
            }
        }
    }
    OutlinedButton(onClick = vm::checkReadiness, enabled = s.connected && !s.checkingReady && validSections(s.sections), modifier = Modifier.fillMaxWidth()) { Text("Check Again") }
}
