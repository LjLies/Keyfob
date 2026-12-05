// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import io.github.ljlies.textremote.ui.AppRoot
import io.github.ljlies.textremote.ui.Confirm
import io.github.ljlies.textremote.ui.LockScreen
import io.github.ljlies.textremote.ui.OpenRequest
import io.github.ljlies.textremote.ui.PermissionState
import io.github.ljlies.textremote.ui.TextRemoteTheme
import io.github.ljlies.textremote.ui.commandLabel

class MainActivity : AppCompatActivity() {
    private val settings by lazy { App.settings(this) }
    private val repo by lazy { App.repo(this) }

    private val locked = mutableStateOf(lockedNow)
    private val open = mutableStateOf<OpenRequest?>(null)
    private val permissions = mutableStateOf(PermissionState(true, true) {})

    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refreshPermissions() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handle(intent)
        setContent {
            TextRemoteTheme {
                val request = open.value
                when {
                    !locked.value -> AppRoot(repo, settings, request, onOpened = { open.value = null }, permissions.value)
                    // A widget button, allowed without unlocking: just that command
                    request?.command != null && settings.widgetsSkipLock -> WidgetCommand(request)
                    else -> LockScreen(
                        title = stringResource(R.string.lock_title),
                        onPin = ::tryPin,
                        onBiometric = if (biometricReady()) ::biometric else null,
                        blockedUntil = settings.blockedUntil,
                        submitLabel = stringResource(R.string.unlock),
                    )
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun WidgetCommand(request: OpenRequest) {
        val device = repo.device(request.deviceId)
        val command = request.command
        if (device == null || command == null) { open.value = null; return }
        fun send() {
            repo.command(device.id, command)
            Toast.makeText(this, getString(R.string.sent_to, device.name), Toast.LENGTH_SHORT).show()
            open.value = null
            finish()
        }
        if (!settings.confirmCommands && !settings.confirmAll) { androidx.compose.runtime.LaunchedEffect(request) { send() }; return }
        Confirm(
            title = device.name,
            text = stringResource(R.string.confirm_send, stringResource(commandLabel(command))),
            confirm = stringResource(R.string.send),
            onConfirm = ::send,
            onDismiss = { open.value = null; finish() },
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        val id = intent?.getStringExtra(Links.EXTRA_DEVICE) ?: return
        open.value = OpenRequest(id, intent.getStringExtra(Links.EXTRA_COMMAND))
        intent.removeExtra(Links.EXTRA_DEVICE)
        intent.removeExtra(Links.EXTRA_COMMAND)
    }

    override fun onStart() {
        super.onStart()
        // Back from a theme or language change: the same visit, nothing to unlock again
        if (recreating) {
            recreating = false
        } else {
            val away = SystemClock.elapsedRealtime() - backgroundSince
            if (settings.lockEnabled && (backgroundSince == 0L || away >= settings.lockAfter * 1000L)) lock(true)
        }
        if (!settings.lockEnabled) lock(false)
        locked.value = lockedNow
    }

    private fun lock(value: Boolean) {
        lockedNow = value
        locked.value = value
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
    }

    override fun onStop() {
        super.onStop()
        recreating = isChangingConfigurations
        if (!recreating && !lockedNow) backgroundSince = SystemClock.elapsedRealtime()
    }

    private fun granted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private fun refreshPermissions() {
        val sms = granted(Manifest.permission.SEND_SMS) && granted(Manifest.permission.RECEIVE_SMS)
        val notify = Build.VERSION.SDK_INT < 33 || granted(Manifest.permission.POST_NOTIFICATIONS)
        permissions.value = PermissionState(sms, notify) {
            ask.launch(buildList {
                add(Manifest.permission.SEND_SMS)
                add(Manifest.permission.RECEIVE_SMS)
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            }.toTypedArray())
        }
    }

    private fun unlocked() {
        settings.failures = 0
        lock(false)
        backgroundSince = SystemClock.elapsedRealtime()
    }

    private fun tryPin(pin: String): Boolean {
        if (settings.blockedUntil > System.currentTimeMillis()) return false
        if (settings.checkPin(pin)) { unlocked(); return true }
        settings.failures += 1
        // After five wrong PINs, a growing wait
        if (settings.failures >= 5) settings.blockedUntil = System.currentTimeMillis() + 30_000L * (settings.failures - 4)
        return false
    }

    private fun biometricReady() = settings.biometric &&
        BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    private fun biometric() {
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = unlocked()
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.lock_title))
                .setNegativeButtonText(getString(R.string.lock_use_pin))
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .build()
        )
    }

    // The lock outlives the activity, which is recreated by theme and language changes
    private companion object {
        /** When the app last went to the background (0: not since it started). */
        var backgroundSince = 0L
        var lockedNow = false
        /** Whether the activity stopped to be recreated (a configuration change). */
        var recreating = false
    }
}
