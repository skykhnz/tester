package com.ozgymusic.build

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.json.JSONObject

@Composable fun OperationDialog(action: String, state: StudioState, repeat: String?, dismiss: () -> Unit, submit: (JSONObject, Boolean) -> Unit) {
    var destination by rememberSaveable(action) { mutableStateOf("both") }
    var syncMode by rememberSaveable(action) { mutableStateOf("check") }
    var clean by rememberSaveable(action) { mutableStateOf(false) }
    val repeatRequest = remember(repeat) { runCatching { JSONObject(repeat.orEmpty()) }.getOrNull() }
    val valid = when (action) {
        "repeat", "publish-confirm" -> repeatRequest != null
        "cancel" -> state.active != null
        else -> true
    }
    val title = when (action) { "publish-confirm" -> when (repeatRequest?.optInt("mode")) { 1 -> "Create Archive"; 2 -> "Confirm Upload"; else -> "Confirm Publication" }; "repeat" -> "Repeat Operation"; "cancel" -> "Cancel Operation"; else -> actionName(action) }
    AlertDialog(onDismissRequest = dismiss, title = { Text(title) },
        text = { Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (action) {
                "publish-confirm" -> {
                    val mode = repeatRequest?.optInt("mode", 3) ?: 3
                    Text(when (mode) { 1 -> "Create an archive on the PC without uploading."; 2 -> "Upload the archive without publishing it."; else -> "Upload and extract the selected archive on the live website." })
                    Text("Archive: " + (repeatRequest?.optString("archive")?.takeUnless { it == "new" } ?: "Create new"))
                    if (repeatRequest?.optString("archive") == "new") {
                        Text("Files: " + repeatRequest.optString("selection").replaceFirstChar(Char::uppercase))
                        if (repeatRequest.optBoolean("force")) Text("Unchanged files included.")
                    }
                }
                "sync" -> {
                    Text("Destination", style = MaterialTheme.typography.labelLarge)
                    Choices(listOf("both", "local", "server"), destination, { when (it) { "both" -> "Both"; "local" -> "Local PC"; else -> "Live Server" } }) { destination = it }
                    Text("Mode", style = MaterialTheme.typography.labelLarge)
                    Choices(listOf("check", "changed", "force"), syncMode, { when (it) { "check" -> "Preview Only"; "changed" -> "Changed Files"; else -> "Force Sync" } }) { syncMode = it }
                    SwitchRow("Clean Unmanaged Data", "Panel accounts and sessions remain protected.", clean) { clean = it }
                    Text(if (syncMode == "check") "Preview reports proposed changes without modifying files." else if (clean) "This synchronizes data and deletes unmanaged files. Review a preview first." else "Synchronizes the allowlisted shared data files.", color = if (clean && syncMode != "check") MaterialTheme.colorScheme.error else Muted)
                }
                "build_deploy" -> Text("Build the entire site, then publish changed files only if the build succeeds. This uses the normal full build, not the current section selection.")
                "cancel" -> Text("Stop ${state.active?.let { actionName(it.action) } ?: "the operation"} and its child processes? Files already written or uploaded remain. Partial deployment may need recovery.")
                "repeat" -> {
                    Text("Run the same saved request again. This may publish files if the original operation was a deployment.")
                    Text(repeatRequest?.toString(2).orEmpty(), style = MaterialTheme.typography.bodySmall)
                }
                "account" -> Text("Synchronize the local and live panel username/password hash. If both changed, the PC stops with a conflict instead of choosing one. Sessions are not copied.")
                "video" -> Text("Refresh channel uploads and playlist memberships from YouTube. Prepared playlists activate automatically when their videos become accessible. No site build or deployment is included.")
                "indexnow" -> Text("Run the existing IndexNow submission script on the PC.")
            }
        } },
        confirmButton = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val payload = when (action) {
                    "cancel" -> JSONObject().put("id", state.active?.id)
                    "repeat", "publish-confirm" -> repeatRequest!!
                    "sync" -> JSONObject().put("action", action).put("destination", destination).put("sync_mode", syncMode).put("clean", clean)
                    else -> JSONObject().put("action", action)
                }
                submit(payload, action == "cancel")
            }, enabled = valid && state.connected && !state.submitting && (action == "cancel" || state.ready)) {
                Text(when { action == "cancel" -> "Stop Operation"; action == "sync" && syncMode == "check" -> "Preview"; action == "publish-confirm" -> when (repeatRequest?.optInt("mode")) { 1 -> "Create ZIP"; 2 -> "Upload"; else -> "Publish" }; else -> "Run" })
            }
            TextButton(onClick = dismiss) { Text("Back") }
        } })
}
