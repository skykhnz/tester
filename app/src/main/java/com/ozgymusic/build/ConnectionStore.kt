package com.ozgymusic.build

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

class ConnectionStore(context: Context) {
    // Preserve the original app's preferences and Keystore alias for upgrades.
    private val prefs = context.getSharedPreferences("connection", Context.MODE_PRIVATE)
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return (store.getKey("ozgy-pairing", null) as? SecretKey) ?: KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore"
        ).apply {
            init(KeyGenParameterSpec.Builder("ozgy-pairing", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    val url get() = prefs.getString("url", "").orEmpty()
    fun token(): String {
        val encoded = prefs.getString("secret", "").orEmpty()
        if (encoded.isBlank()) return ""
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        require(bytes.size > 28) { "Saved pairing could not be read. Pair this phone again." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        return String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8)
    }
    fun save(url: String, token: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val bytes = cipher.iv + cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        check(prefs.edit().putString("url", url).putString("secret", Base64.encodeToString(bytes, Base64.NO_WRAP)).commit()) {
            "Could not save the connection."
        }
    }
    fun forget() { prefs.edit().remove("url").remove("secret").apply() }
    fun sections(): Set<String> = prefs.getStringSet("sections", setOf("all"))!!.filter { id -> buildSections.any { it.id == id } }.toSet()
    fun saveSections(value: Set<String>) { prefs.edit().putStringSet("sections", value).apply() }
    fun workflows(): List<SavedWorkflow> = runCatching {
        if (!prefs.contains("workflows")) return listOf(
            SavedWorkflow("weekly-news", "Weekly News", setOf("news", "pages", "sitemap"), false),
            SavedWorkflow("article-pass", "Article Pass", setOf("article-last", "sitemap"), false),
            SavedWorkflow("tool-pass", "Tool Pass", setOf("tool-last", "pages"), false))
        val rows = JSONArray(prefs.getString("workflows", "[]"))
        (0 until rows.length()).mapNotNull { index ->
            runCatching {
                val j = rows.getJSONObject(index)
                val sections = j.getJSONArray("sections").strings().toSet()
                require(validSections(sections))
                SavedWorkflow(j.getString("id"), j.getString("name"), sections, j.optBoolean("force"))
            }.getOrNull()
        }
    }.getOrDefault(emptyList())
    fun saveWorkflows(rows: List<SavedWorkflow>) {
        val data = JSONArray()
        rows.forEach { row -> data.put(JSONObject().put("id", row.id).put("name", row.name).put("sections", JSONArray(row.sections.toList())).put("force", row.force)) }
        prefs.edit().putString("workflows", data.toString()).apply()
    }
    fun refreshInterval() = prefs.getInt("refresh_interval", 8).coerceIn(5, 60)
    fun saveRefreshInterval(seconds: Int) { prefs.edit().putInt("refresh_interval", seconds.coerceIn(5, 60)).apply() }
    fun noticeSettings() = NoticeSettings(prefs.getBoolean("notices_enabled", false), prefs.getBoolean("notices_background", true),
        prefs.getStringSet("notice_types", NoticeSettings().types)!!.toSet())
    fun saveNoticeSettings(settings: NoticeSettings) {
        prefs.edit().putBoolean("notices_enabled", settings.enabled).putBoolean("notices_background", settings.background)
            .putStringSet("notice_types", settings.types).apply()
    }
}
