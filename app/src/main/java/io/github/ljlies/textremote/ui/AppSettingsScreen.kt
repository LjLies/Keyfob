// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import io.github.ljlies.textremote.BuildConfig
import io.github.ljlies.textremote.R
import io.github.ljlies.textremote.data.AppSettings
import io.github.ljlies.textremote.data.Repository

@Composable
fun AppSettingsScreen(settings: AppSettings, repo: Repository, nav: Nav) {
    val context = LocalContext.current
    var locked by remember { mutableStateOf(settings.lockEnabled) }
    var biometric by remember { mutableStateOf(settings.biometric) }
    var lockAfter by remember { mutableStateOf(settings.lockAfter) }
    var widgetsSkip by remember { mutableStateOf(settings.widgetsSkipLock) }
    var confirm by remember { mutableStateOf(settings.confirmCommands) }
    var openSingle by remember { mutableStateOf(settings.openSingleDevice) }
    var confirmAll by remember { mutableStateOf(settings.confirmAll) }
    val simple by settings.simpleModeState
    var dialog by remember { mutableStateOf<String?>(null) }
    // Setting a PIN: entered once, then again
    var newPin by remember { mutableStateOf<String?>(null) }
    var settingPin by remember { mutableStateOf(false) }
    val canBiometric = remember {
        BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
    }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        context.contentResolver.openOutputStream(uri)?.use { it.write(repo.exportJson(withCodes = true).toByteArray()) }
        Toast.makeText(context, R.string.exported, Toast.LENGTH_SHORT).show()
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val n = try {
            context.contentResolver.openInputStream(uri)?.use { repo.importJson(String(it.readBytes())) } ?: 0
        } catch (_: Exception) { -1 }
        Toast.makeText(context,
            if (n < 0) context.getString(R.string.import_failed) else context.resources.getQuantityString(R.plurals.imported, n, n),
            Toast.LENGTH_LONG).show()
    }

    if (settingPin) {
        LockScreen(
            title = stringResource(if (newPin == null) R.string.lock_new_pin else R.string.lock_repeat_pin),
            onPin = { pin ->
                val first = newPin
                when {
                    first == null -> { newPin = pin; true }
                    first == pin -> {
                        settings.setPin(pin); locked = true; settingPin = false; newPin = null; true
                    }
                    else -> { newPin = null; false }
                }
            },
            onBiometric = null,
            onCancel = { settingPin = false; newPin = null },
            submitLabel = stringResource(R.string.next),
        )
        return
    }

    Scaffold(topBar = { Bar(stringResource(R.string.app_settings), onBack = nav::pop) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
            Heading(R.string.settings_security)
            SwitchRow(R.string.settings_lock, R.string.settings_lock_desc, locked) {
                if (it) settingPin = true else { settings.setPin(null); locked = false; biometric = false }
            }
            if (locked) {
                if (canBiometric) SwitchRow(R.string.settings_biometric, R.string.settings_biometric_desc, biometric) {
                    settings.biometric = it; biometric = it
                }
                ClickRow(R.string.settings_lock_after, lockAfterLabel(lockAfter)) { dialog = "lockAfter" }
                ClickRow(R.string.settings_change_pin, null) { settingPin = true }
                SwitchRow(R.string.settings_widgets_skip, R.string.settings_widgets_skip_desc, widgetsSkip) {
                    settings.widgetsSkipLock = it; widgetsSkip = it
                }
            }

            Heading(R.string.settings_use)
            SwitchRow(R.string.settings_simple, R.string.settings_simple_desc, simple) { settings.simpleMode = it }
            SwitchRow(R.string.settings_confirm_all, R.string.settings_confirm_all_desc, confirmAll) {
                settings.confirmAll = it; confirmAll = it
            }

            Heading(R.string.settings_home_screen)
            SwitchRow(R.string.settings_confirm, R.string.settings_confirm_desc, confirm) {
                settings.confirmCommands = it; confirm = it
            }
            SwitchRow(R.string.settings_open_single, R.string.settings_open_single_desc, openSingle) {
                settings.openSingleDevice = it; openSingle = it
            }
            Text(stringResource(R.string.settings_widgets_how), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

            Heading(R.string.settings_language)
            ClickRow(R.string.settings_language, languageLabel()) { dialog = "language" }

            Heading(R.string.settings_backup)
            ClickRow(R.string.settings_export, stringResource(R.string.settings_export_desc)) { export.launch("textremote-devices.json") }
            ClickRow(R.string.settings_import, stringResource(R.string.settings_import_desc)) { import.launch(arrayOf("application/json", "*/*")) }

            Heading(R.string.settings_about)
            ClickRow(R.string.app_name, stringResource(R.string.about_version, BuildConfig.VERSION_NAME) +
                BuildConfig.BUILD_STAMP.takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty()) {}
            ClickRow(R.string.about_source, BuildConfig.SOURCE_URL) {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.SOURCE_URL)))
            }
            Text(stringResource(R.string.about_license), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
        }
    }

    when (dialog) {
        "lockAfter" -> Choice(
            title = stringResource(R.string.settings_lock_after),
            options = listOf(0, 60, 300, 1800).map { it to lockAfterLabel(it) },
            selected = lockAfter,
            onPick = { settings.lockAfter = it; lockAfter = it },
            onDismiss = { dialog = null },
        )
        "language" -> Choice(
            title = stringResource(R.string.settings_language),
            options = listOf("" to stringResource(R.string.language_system), "en" to "English", "it" to "Italiano"),
            selected = AppCompatDelegate.getApplicationLocales().toLanguageTags().take(2),
            onPick = {
                AppCompatDelegate.setApplicationLocales(
                    if (it.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(it))
            },
            onDismiss = { dialog = null },
        )
    }
}

@Composable
private fun languageLabel(): String = when (AppCompatDelegate.getApplicationLocales().toLanguageTags().take(2)) {
    "en" -> "English"
    "it" -> "Italiano"
    else -> stringResource(R.string.language_system)
}

@Composable
private fun lockAfterLabel(seconds: Int): String =
    if (seconds == 0) stringResource(R.string.lock_immediately)
    else pluralStringResource(R.plurals.lock_minutes, seconds / 60, seconds / 60)

@Composable
private fun Heading(text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp))
}

@Composable
private fun SwitchRow(title: Int, desc: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(desc)) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
        modifier = Modifier.clickableRow { onChange(!checked) },
    )
}

@Composable
private fun ClickRow(title: Int, value: String?, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = value?.let { { Text(it) } },
        modifier = Modifier.clickableRow(onClick),
    )
}

@Composable
private fun <T> Choice(title: String, options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    ListItem(
                        headlineContent = { Text(label) },
                        leadingContent = { RadioButton(selected = value == selected, onClick = null) },
        colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                        modifier = Modifier.selectable(selected = value == selected) { onPick(value); onDismiss() },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
