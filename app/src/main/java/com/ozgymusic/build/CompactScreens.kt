package com.ozgymusic.build

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.json.JSONObject

@Composable private fun SectionHeading(text: String) { Text(text, color = Muted, style = MaterialTheme.typography.labelMedium) }

@Composable private fun BuildOptions(options: List<Pair<String, String>>, selected: Set<String>, choose: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { (id, title) ->
            FilterChip(selected = id in selected, onClick = { choose(id) }, modifier = Modifier.weight(1f),
                label = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Text(title) } })
        }
        if (options.size == 2) Spacer(Modifier.weight(1f))
    }
}

@Composable fun ColumnScope.CompactBuildScreen(vm: BuildViewModel, settings: () -> Unit, workflows: () -> Unit, readiness: () -> Unit) {
    val s = vm.state
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Build", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            Text("${s.sections.size} selected", color = Muted, style = MaterialTheme.typography.labelSmall)
        }
        if (!s.connected) TextButton(onClick = settings) { Text(if (s.url.isBlank()) "Pair your PC to begin" else "PC unavailable · Connection Settings") }
        if (s.desktopBusy) Text("A desktop operation is running.", color = Blue, style = MaterialTheme.typography.bodySmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            item { FilterChip(selected = "all" in s.sections, onClick = { vm.preset(setOf("all")) }, label = { Text("Entire Site") },
                leadingIcon = { if ("all" in s.sections) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp)) }) }
            items(s.workflows, key = { it.id }) { row -> FilterChip(selected = row.sections == s.sections && row.force == s.force,
                onClick = { vm.loadWorkflow(row) }, label = { Text(row.name) }, leadingIcon = { Icon(Icons.Rounded.BookmarkBorder, null, Modifier.size(16.dp)) }) }
            item { IconButton(onClick = workflows) { Icon(Icons.Rounded.Bookmarks, "Manage Saved Workflows") } }
        }
        HorizontalDivider(color = Stroke)
        SectionHeading("Articles")
        BuildOptions(listOf("articles" to "All", "articles-fast" to "Fast", "article-last" to "Latest"), s.sections, vm::section)
        SectionHeading("Tools")
        BuildOptions(listOf("tools" to "All", "tool-last" to "Latest"), s.sections, vm::section)
        HorizontalDivider(color = Stroke)
        SectionHeading("Sections")
        BuildOptions(listOf("news" to "News", "glossary" to "Glossary", "discography" to "Music"), s.sections, vm::section)
        BuildOptions(listOf("videos" to "Videos", "pages" to "Pages", "sitemap" to "Sitemap"), s.sections, vm::section)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Force Rewrite", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(s.force, onCheckedChange = vm::force)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Button(onClick = { vm.submit(vm.buildPayload()) }, enabled = s.ready && s.sections.isNotEmpty(), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
            Icon(Icons.Rounded.PlayArrow, null, Modifier.size(19.dp)); Spacer(Modifier.width(7.dp))
            Text(if (s.submitting) "Sending…" else if ("all" in s.sections) "Build Entire Site" else "Build Selected")
        }
        OutlinedButton(onClick = readiness, enabled = s.connected && validSections(s.sections) && !s.checkingReady, modifier = Modifier.heightIn(min = 48.dp)) { Icon(Icons.Rounded.Checklist, null, Modifier.size(17.dp)); Spacer(Modifier.width(4.dp)); Text("Check") }
        }
        if (s.connected && "stage3-tools" in s.features) Stage3Tools(vm)
        if (s.connected && "build-queue" in s.features) BuildQueue(vm)
        Text("Local files only · nothing published", color = Muted, style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp))
    }
}

@Composable fun ColumnScope.PublishScreen(vm: BuildViewModel, confirm: (String) -> Unit, fullBuild: () -> Unit) {
    val s = vm.state
    var mode by rememberSaveable { mutableIntStateOf(3) }
    var selection by rememberSaveable { mutableStateOf("changed") }
    var hours by rememberSaveable { mutableStateOf("12") }
    var archive by rememberSaveable { mutableStateOf("new") }
    var force by rememberSaveable { mutableStateOf(false) }
    var existing by rememberSaveable { mutableStateOf(false) }
    val number = hours.toDoubleOrNull()
    val valid = (archive == "new" || archive in s.archives) && (!existing || archive != "new") &&
        (archive == "new" || mode != 1) && (archive != "new" || selection != "recent" || (number != null && number.isFinite() && number > 0 && number <= 8760))
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text("Publish", style = MaterialTheme.typography.headlineSmall)
        SectionHeading("Archive")
        Choices(listOf(false, true), existing, { if (it) "Existing ZIP" else "Create New" }) {
            existing = it; archive = if (it) s.archives.firstOrNull().orEmpty() else "new"
            if (it && mode == 1) mode = 3
        }
        if (existing) {
            if (s.archives.isEmpty()) Text("No deployment archives on the PC.", color = Muted)
            s.archives.forEach { name ->
                Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(archive == name, onClick = { archive = name }); TextButton(onClick = { archive = name }) { Text(name, style = MaterialTheme.typography.bodySmall) } }
            }
        }
        HorizontalDivider(color = Stroke)
        SectionHeading("Mode")
        Choices(if (existing) listOf(2, 3) else listOf(1, 2, 3), mode,
            { when (it) { 1 -> "ZIP Only"; 2 -> "Upload"; else -> "Publish" } }) { mode = it }
        if (!existing) {
            SectionHeading("Files")
            Choices(listOf("changed", "recent", "all", "text"), selection, { it.replaceFirstChar(Char::uppercase) }) { selection = it }
            if (selection == "recent") OutlinedTextField(hours, { hours = it }, label = { Text("Last hours · up to 8760") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = !valid, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Include Unchanged Files", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(force, onCheckedChange = { force = it })
            }
        }
        Text(when (mode) { 1 -> "Creates a ZIP on the PC. No upload."; 2 -> "Uploads the archive without extracting it."; else -> "Uploads and extracts on the live site." }, color = Muted, style = MaterialTheme.typography.bodySmall)
        Button(onClick = { confirm(JSONObject().put("action", "deploy").put("mode", mode).put("archive", archive)
            .put("selection", selection).put("hours", number ?: 12).put("force", force).toString()) },
            enabled = s.ready && valid, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Icon(Icons.Rounded.CloudUpload, null, Modifier.size(19.dp)); Spacer(Modifier.width(7.dp))
            Text(when (mode) { 1 -> "Create ZIP"; 2 -> "Upload Archive"; else -> "Publish Changes" })
        }
        OutlinedButton(onClick = fullBuild, enabled = s.ready, modifier = Modifier.fillMaxWidth()) { Text("Build Entire Site & Publish…") }
        DeploymentRecovery(vm)
        Spacer(Modifier.height(10.dp))
    }
}

@Composable fun ColumnScope.MaintenanceScreen(vm: BuildViewModel, request: (String) -> Unit, history: () -> Unit, workflows: () -> Unit, open: (String) -> Unit) {
    val s = vm.state
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Maintenance", style = MaterialTheme.typography.headlineSmall)
        listOf(
            Triple("sync", "Sync Private Data", "Preview or synchronize"),
            Triple("video", "Refresh Videos", "Update YouTube and playlists"),
            Triple("account", "Sync Panel Account", "Local ↔ live credentials"),
            Triple("indexnow", "IndexNow", "Submit changed URLs")
        ).filter { it.first in s.actions }.forEach { (key, title, description) ->
            TextButton(onClick = { request(key) }, enabled = s.ready, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 10.dp, horizontal = 0.dp)) {
                Icon(when (key) { "video" -> Icons.Rounded.VideoLibrary; "account" -> Icons.Rounded.Lock; "indexnow" -> Icons.Rounded.TravelExplore; else -> Icons.Rounded.Sync }, null, tint = if (s.ready) Blue else Muted)
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f)) { Text(title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium); Text(description, color = Muted, style = MaterialTheme.typography.labelSmall) }
                Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
            }
            HorizontalDivider(color = Stroke)
        }
        TextButton(onClick = workflows, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Bookmarks, null, tint = Blue); Spacer(Modifier.width(13.dp)); Text("Saved Workflows", modifier = Modifier.weight(1f)); Icon(Icons.Rounded.ChevronRight, null, tint = Muted) }
        TextButton(onClick = history, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 12.dp, horizontal = 0.dp)) {
            Icon(Icons.Rounded.History, null, tint = Blue); Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) { Text("Recent Operations", color = MaterialTheme.colorScheme.onSurface); Text("History, results and repeat actions", color = Muted, style = MaterialTheme.typography.labelSmall) }
            Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { open("https://ozgymusic.com") }) { Text("Website") }
            TextButton(onClick = { open("https://ozgymusic.com/ozpanel") }) { Text("Ozpanel") }
        }
    }
}
