package com.ozgymusic.build

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.Manifest
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricPrompt
import androidx.biometric.BiometricManager
import androidx.core.content.ContextCompat
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {
    private val security by lazy { getSharedPreferences("studio-security", MODE_PRIVATE) }
    private var locked by mutableStateOf(true)
    private var prompting = false
    private var protectScreens by mutableStateOf(false)
    private fun applyScreenProtection(enabled: Boolean) {
        protectScreens = enabled
        if (enabled) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    private val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    private fun authenticate(success: () -> Unit) {
        if (prompting) return
        prompting = true
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { prompting = false; success() }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { prompting = false }
        })
        // Device credential + strong biometrics is supported as a combination on API 30+.
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Ozgy Build Studio")
            .setAllowedAuthenticators(authenticators).build())
    }
    override fun onStop() {
        super.onStop()
        if (security.getBoolean("lock", false)) locked = true
    }

    private lateinit var model: BuildViewModel
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        model.noticeSettings(model.state.notices.copy(enabled = allowed))
        if (!allowed) model.notice("Notifications remain off. You can enable them later in Settings.")
    }
    private fun enableNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else model.noticeSettings(model.state.notices.copy(enabled = true))
    }
    private fun openNotificationSettings() {
        startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    }
    private val export = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) lifecycleScope.launch {
            runCatching {
                check(model.pendingFullLogId.isNotEmpty()) { "Log is no longer available. Open the operation and save again." }
                withContext(Dispatchers.IO) {
                    contentResolver.openOutputStream(uri)?.use { stream ->
                        RemoteApi(model.state.url, model.state.token).downloadLog(model.pendingFullLogId, stream)
                    }
                        ?: error("Could not open the selected file.")
                }
            }.onSuccess { model.notice("Full PC log saved.") }.onFailure { model.error("Log download failed; the selected file may be incomplete. ${it.message}") }
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyScreenProtection(security.getBoolean("protectScreens", false))
        locked = security.getBoolean("lock", false)
        enableEdgeToEdge()
        model = ViewModelProvider(this)[BuildViewModel::class.java]
        AppNotifications.channels(this)
        handleNotificationIntent(intent)
        setContent {
            StudioTheme {
                if (locked) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Ozgy Build Studio is locked")
                            Button(onClick = { authenticate { locked = false } }) { Text("Unlock") }
                        }
                    }
                } else StudioApp(model,
                    copy = { text -> (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                        .setPrimaryClip(ClipData.newPlainText("Ozgy build log", text)) },
                    save = { _ ->
                        if ("full-log" !in model.state.features) model.error("Update and restart the PC mobile server to download complete logs.")
                        else { model.pendingFullLogId = model.state.selectedJob
                            export.launch("ozgy-build-${model.state.selectedJob.take(8).ifBlank { "log" }}.log") }
                    },
                    share = { text -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text)
                    }, "Share build log")) },
                    open = { url -> runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        .onFailure { model.error("No browser is available.") } },
                    enableNotifications = ::enableNotifications, systemNotifications = ::openNotificationSettings,
                    protectScreens = protectScreens, screenProtection = { enabled ->
                        security.edit().putBoolean("protectScreens", enabled).apply(); applyScreenProtection(enabled)
                    }, securitySettings = {
                        val enabled = security.getBoolean("lock", false)
                        if (android.os.Build.VERSION.SDK_INT < 30 || BiometricManager.from(this).canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
                            model.error("App lock requires Android 11 or later and a configured device credential or strong biometric.")
                        } else authenticate {
                            security.edit().putBoolean("lock", !enabled).apply()
                            model.notice(if (enabled) "App lock disabled" else "App lock enabled; locks when backgrounded")
                        }
                    })
            }
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent); setIntent(intent); handleNotificationIntent(intent)
    }
    private fun handleNotificationIntent(intent: Intent?) {
        val id = intent?.getStringExtra("job_id").orEmpty()
        if (Regex("[0-9a-f]{32}").matches(id)) model.viewJob(id)
        intent?.removeExtra("job_id")
    }
}
