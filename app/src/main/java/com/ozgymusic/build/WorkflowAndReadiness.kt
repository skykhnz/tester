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
    var name by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val duplicate = s.workflows.any { it.id != editing && it.name.equals(name.trim(), true) }
    if (s.error.isNotBlank()) TextButton(onClick = vm::clearError) { Text(s.error + " · Dismiss", color = MaterialTheme.colorScheme.error) }
    Text("Workflows save build sections and Force Rewrite. Loading a workflow never starts or publishes anything.", color = Muted, style = MaterialTheme.typography.bodySmall)
    OutlinedTextField(name, { name = it.take(40) }, singleLine = true, label = { Text("Workflow Name") }, modifier = Modifier.fillMaxWidth(), isError = duplicate)
    if (editing == null) Text("Current: " + s.sections.joinToString { id -> buildSections.find { it.id == id }?.label ?: id } + if (s.force) " · Force Rewrite" else "", color = Muted, style = MaterialTheme.typography.labelSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { if (editing == null) vm.saveWorkflow(name) else vm.renameWorkflow(editing!!, name); name = ""; editing = null },
            enabled = name.isNotBlank() && !duplicate && (editing != null || validSections(s.sections))) { Text(if (editing == null) "Save Current Selection" else "Rename") }
        if (editing != null) TextButton(onClick = { name = ""; editing = null }) { Text("Cancel") }
    }
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (s.workflows.isEmpty()) item { Text("No saved workflows yet.", color = Muted) }
        items(s.workflows, key = { it.id }) { row ->
            OutlinedCard(onClick = { load(row) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(row.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        IconButton(onClick = { editing = row.id; name = row.name }) { Icon(Icons.Rounded.Edit, "Rename ${row.name}", Modifier.size(18.dp)) }
                        IconButton(onClick = { vm.deleteWorkflow(row.id); if (editing == row.id) { editing = null; name = "" } }) { Icon(Icons.Rounded.DeleteOutline, "Delete ${row.name}", Modifier.size(18.dp)) }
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
