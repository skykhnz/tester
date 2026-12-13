package com.ozgymusic.build

import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

@Composable fun ColumnScope.LogScreen(vm: BuildViewModel, parsed: ParsedLog, copy: (String) -> Unit, save: (String) -> Unit, share: (String) -> Unit, stop: () -> Unit) {
    val s = vm.state
    val lines = remember(parsed, s.logMode, s.logQuery) { filteredLog(parsed, s.logMode, s.logQuery) }
    val listState = rememberLazyListState()
    val dragging by listState.interactionSource.collectIsDraggedAsState()
    val view = LocalView.current
    DisposableEffect(s.keepAwake, view) {
        val before = view.keepScreenOn
        view.keepScreenOn = s.keepAwake
        onDispose { view.keepScreenOn = before }
    }
    LaunchedEffect(dragging) { if (dragging) vm.follow(false) }
    LaunchedEffect(s.selectedJob, lines.size, lines.lastOrNull()?.text, s.follow) {
        if (s.follow && lines.isNotEmpty()) listState.scrollToItem(lines.lastIndex)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(s.displayedJob?.let { "${actionName(it.action)} · ${it.elapsed()} · ${it.status}" } ?: "Live output", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (s.active != null) IconButton(onClick = stop, enabled = s.connected && !s.submitting) { Icon(Icons.Rounded.StopCircle, "Stop operation", tint = MaterialTheme.colorScheme.error) }
    }
    if (s.active?.id == s.selectedJob) ProgressCard(parsed)
    Choices(LogMode.entries, s.logMode, { it.title }, vm::logMode)
    OutlinedTextField(value = s.logQuery, onValueChange = vm::logQuery, singleLine = true,
        placeholder = { Text("Find in log") }, modifier = Modifier.fillMaxWidth(),
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = { if (s.logQuery.isNotEmpty()) IconButton(onClick = { vm.logQuery("") }) { Icon(Icons.Rounded.Close, "Clear log search") } })
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = { vm.follow(!s.follow) }) { Icon(if (s.follow) Icons.Rounded.VerticalAlignBottom else Icons.Rounded.Pause, null, Modifier.size(17.dp)); Spacer(Modifier.width(5.dp)); Text(if (s.follow) "Following" else "Paused") }
        Row {
            IconButton(onClick = { copy(lines.joinToString("\n") { it.text }) }, enabled = lines.isNotEmpty()) { Icon(Icons.Rounded.ContentCopy, "Copy filtered log") }
            IconButton(onClick = { save(s.log) }, enabled = s.selectedJob.isNotEmpty() && s.connected) { Icon(Icons.Rounded.SaveAlt, "Download full PC log") }
            IconButton(onClick = { share(s.log) }, enabled = s.log.isNotEmpty()) { Icon(Icons.Rounded.Share, "Share complete received log") }
        }
    }
    if (s.logTruncated) Text("Showing the most recent 100 KB. Earlier output remains in the PC log file.", style = MaterialTheme.typography.labelSmall, color = Muted)
    Surface(color = androidx.compose.ui.graphics.Color(0xFF05080D), shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).fillMaxWidth()) {
        if (lines.none { it.text.isNotBlank() }) Box(Modifier.padding(18.dp)) {
            Text(if (s.logMode == LogMode.ERRORS && s.log.isNotBlank()) "No errors or warnings in this log." else if (s.logQuery.isNotBlank()) "No matching lines." else "No output yet. Select an operation in History, or start a build.", color = Muted)
        } else SelectionContainer {
            LazyColumn(state = listState, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                itemsIndexed(lines) { _, line -> Text(line.text, fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (line.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = { vm.follow(true) }) { Text("Jump to Latest") }
        FilterChip(selected = s.keepAwake, onClick = { vm.keepAwake(!s.keepAwake) }, label = { Text("Keep Screen On") })
    }
}
