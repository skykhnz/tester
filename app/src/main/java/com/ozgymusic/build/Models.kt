package com.ozgymusic.build

import java.net.URI
import org.json.JSONArray
import org.json.JSONObject

const val BUILD_TAB = 0
const val PUBLISH_TAB = 1
const val MAINTENANCE_TAB = 2
const val LOGS_TAB = 3

data class SavedWorkflow(val id: String, val name: String, val sections: Set<String>, val force: Boolean)
fun validSections(sections: Set<String>): Boolean = sections.isNotEmpty() && sections.all { id -> buildSections.any { it.id == id } } &&
    !("all" in sections && sections.size > 1) && sections.count { it in setOf("articles", "articles-fast", "article-last") } <= 1 &&
    sections.count { it in setOf("tools", "tool-last") } <= 1

enum class NoticeType(val title: String, val detail: String) {
    BUILD_SUCCESS("Builds Completed", "Article, tool and other local builds"),
    PUBLISH_SUCCESS("Publishing Completed", "Deploy and build-and-publish operations"),
    MAINTENANCE_SUCCESS("Maintenance Completed", "Data sync, video refresh and IndexNow"),
    FAILURE("Failures & Interruptions", "Any operation that fails or stops unexpectedly"),
    CANCELLED("Cancellations", "Confirmation when an operation is cancelled"),
    CONNECTION("Connection Changes", "PC unreachable and connection restored")
}
data class NoticeSettings(val enabled: Boolean = false, val background: Boolean = true,
    val types: Set<String> = NoticeType.entries.filter { it != NoticeType.CONNECTION }.map { it.name }.toSet())
fun noticeType(job: Job): NoticeType? = when (job.status) {
    "failed", "interrupted" -> NoticeType.FAILURE
    "cancelled" -> NoticeType.CANCELLED
    "success" -> when (job.action) { "build", "article_language" -> NoticeType.BUILD_SUCCESS; "deploy", "build_deploy" -> NoticeType.PUBLISH_SUCCESS; else -> NoticeType.MAINTENANCE_SUCCESS }
    else -> null
}
data class ReadyCheck(val title: String, val status: String, val detail: String)

data class BuildSection(val id: String, val label: String)
val buildSections = listOf(
    BuildSection("all", "Entire Site"), BuildSection("articles", "Articles"),
    BuildSection("articles-fast", "Fast Articles"), BuildSection("article-last", "Latest Article"),
    BuildSection("tools", "Tools"), BuildSection("tool-last", "Latest Tool"),
    BuildSection("news", "News"), BuildSection("glossary", "Glossary"),
    BuildSection("discography", "Music"), BuildSection("videos", "Videos"),
    BuildSection("pages", "Landing Pages"), BuildSection("sitemap", "Sitemap")
)

fun toggleSection(selected: Set<String>, key: String): Set<String> {
    require(buildSections.any { it.id == key })
    if (key == "all") return setOf("all")
    if (key in selected) return selected - key
    val exclusive = when (key) {
        "articles", "articles-fast", "article-last" -> setOf("articles", "articles-fast", "article-last")
        "tools", "tool-last" -> setOf("tools", "tool-last")
        else -> emptySet()
    }
    return selected - "all" - exclusive + key
}

fun validatedBase(raw: String): String {
    val value = raw.trim().trimEnd('/')
    val uri = runCatching { URI(value) }.getOrElse { throw IllegalArgumentException("Enter a valid HTTPS server URL.") }
    require(uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null &&
        uri.rawQuery == null && uri.rawFragment == null && uri.path.isNullOrEmpty()) {
        "Use the HTTPS server address only, without a path, query or credentials."
    }
    return value
}

fun actionName(action: String) = when (action) {
    "pc_schedule" -> "Managed script schedule"
    "pc_task" -> "Windows scheduled task control"
    "pc_script" -> "Registered PC script"
    "pc_service" -> "PC service control"
    "deployment_status" -> "Deployment status"
    "deployment_rollback" -> "Deployment rollback"
    "build" -> "Build"; "build_deploy" -> "Build & Deploy"; "deploy" -> "Deploy"
    "sync" -> "Sync Private Data"; "video" -> "Refresh Videos"; "indexnow" -> "IndexNow"; "account" -> "Sync Panel Account"
    else -> action.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

data class Job(
    val id: String, val action: String, val status: String, val stage: String,
    val started: Double, val finished: Double?, val request: String?, val error: String
) {
    val running get() = status == "running"
    fun elapsed(now: Long = System.currentTimeMillis()): String {
        if (!running && finished == null) return "Duration unavailable"
        val seconds = (((finished?.times(1000))?.toLong() ?: now) - (started * 1000).toLong()).coerceAtLeast(0) / 1000
        return if (seconds >= 3600) "${seconds / 3600}h ${seconds % 3600 / 60}m" else "${seconds / 60}m ${seconds % 60}s"
    }
    companion object {
        fun parse(j: JSONObject) = Job(j.getString("id"), j.optString("action"), j.optString("status"),
            j.optString("stage"), j.optDouble("started", 0.0),
            if (j.has("finished")) j.optDouble("finished") else null,
            j.optJSONObject("request")?.toString(), j.optString("error"))
    }
}

data class Progress(val label: String, val done: Int?, val total: Int?, val kind: String) {
    val fraction: Float? get() = if (total != null && total > 0 && done != null) (done.toFloat() / total).coerceIn(0f, 1f) else null
    val summary: String get() = fraction?.let { "${(it * 100).toInt()}% · $done / $total" } ?: "Working"
}
data class LogLine(val text: String, val error: Boolean, val compact: Boolean)
enum class LogMode(val title: String) { FULL("Full"), COMPACT("Compact"), ERRORS("Errors Only") }
data class ParsedLog(val lines: List<LogLine>, val progress: Progress?, val stage: Progress?)

fun parseLog(raw: String): ParsedLog {
    val ansi = Regex("\u001B\\[[0-?]*[ -/]*[@-~]")
    val buckets = mutableMapOf<String, Int>()
    var tracing = false
    var progress: Progress? = null
    var stage: Progress? = null
    val lines = raw.lineSequence().map { rawLine ->
        var text = rawLine.replace(ansi, "")
        var compact = Regex("^(===|---|Running |Elapsed:|LANGUAGE:|Built |Build |Created:|Refreshed |Ozpanel )").containsMatchIn(text)
        if (text.startsWith("@@BUILD_PROGRESS:")) {
            runCatching {
                val j = JSONObject(text.substringAfter("@@BUILD_PROGRESS:"))
                val p = Progress(j.getString("label"), if (j.has("completed")) j.getInt("completed") else null,
                    if (j.has("total")) j.getInt("total") else null, j.getString("kind"))
                if (p.kind == "stage") { stage = p; progress = null }
                else if (p.kind != "page" || progress == null) progress = p
                text = "${p.summary} — ${p.label}"
                compact = p.kind != "page"
                if (p.kind == "item") {
                    val scope = p.label.substringBefore(':')
                    val bucket = ((p.fraction ?: 0f) * 10).toInt()
                    compact = buckets[scope] != bucket
                    buckets[scope] = bucket
                }
            }
        } else if (text.startsWith("@@BUILD_STAGE:")) {
            text = "Stage · " + text.substringAfter(':'); compact = true
        } else if (text.startsWith("@@DEPLOY_STAGE:")) {
            text = "Deploy · " + text.substringAfter(':'); compact = true
        }
        if (text.startsWith("Traceback (most recent call last):")) tracing = true
        val error = tracing || Regex("\\b(ERROR|WARNING|\\w*Error|\\w*Exception|FAILED|FAILURE)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
        if (text.isBlank()) tracing = false
        LogLine(text, error, compact || error)
    }.toList()
    return ParsedLog(lines, progress, stage)
}

fun filteredLog(log: ParsedLog, mode: LogMode, query: String): List<LogLine> = log.lines.filter {
    (mode == LogMode.FULL || if (mode == LogMode.ERRORS) it.error else it.compact) &&
        (query.isBlank() || it.text.contains(query, ignoreCase = true))
}

fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
