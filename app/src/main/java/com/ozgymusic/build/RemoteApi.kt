package com.ozgymusic.build

import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStream

class RemoteApi(private val base: String, private val token: String) {
    suspend fun downloadLog(id: String, destination: OutputStream): Long = withContext(Dispatchers.IO) {
        require(Regex("[0-9a-f]{32}").matches(id)) { "Invalid operation ID." }
        val connection = URL(validatedBase(base) + "/log/$id/download").openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5000; connection.readTimeout = 30000
            connection.setRequestProperty("Authorization", "Bearer $token")
            check(connection.responseCode == 200) { "Could not download log (HTTP ${connection.responseCode}). Update the PC server if this feature is unavailable." }
            val expected = connection.contentLengthLong
            val count = connection.inputStream.use { it.copyTo(destination, 65536) }
            check(expected < 0 || count == expected) { "Log download was incomplete. Please retry." }
            count
        } finally { connection.disconnect() }
    }
    suspend fun request(path: String, body: JSONObject? = null): JSONObject = withContext(Dispatchers.IO) {
        val connection = URL(validatedBase(base) + path).openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5000
            connection.readTimeout = if (path.substringBefore('?') in listOf("/compare-tree", "/codex-scheduler")) 60000 else if (path.substringBefore('?') in listOf("/pc-status", "/pc-tasks", "/pc-discovery", "/pc-task-history", "/website-health")) 25000 else 10000
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Accept", "application/json")
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val data = runCatching { JSONObject(text) }.getOrNull()
            if (status !in 200..299) error(when (status) {
                401 -> "Pairing token rejected. Check Settings."
                409 -> "Another operation is already running on the PC."
                in 300..399 -> "Server redirected the request. Use its final HTTPS address in Settings."
                else -> data?.optString("error")?.takeIf { it.isNotBlank() } ?: "Server returned HTTP $status."
            })
            data ?: error("The server returned an invalid response.")
        } finally { connection.disconnect() }
    }
}
