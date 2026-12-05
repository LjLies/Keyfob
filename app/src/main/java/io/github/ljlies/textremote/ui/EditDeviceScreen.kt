// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.telephony.SubscriptionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.ljlies.textremote.R
import io.github.ljlies.textremote.data.Repository
import io.github.ljlies.textremote.driver.Drivers
import io.github.ljlies.textremote.model.Device
import io.github.ljlies.textremote.model.DeviceType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditDeviceScreen(existing: Device?, newType: DeviceType?, nav: Nav, repo: Repository, permissions: PermissionState) {
    val type = existing?.type ?: newType ?: DeviceType.ALARM
    val context = LocalContext.current
    val drivers = Drivers.of(type)
    var model by rememberSaveable { mutableStateOf(existing?.model ?: drivers.first().id) }
    val driver = Drivers.get(model) ?: drivers.first()
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var phone by rememberSaveable { mutableStateOf(existing?.phone ?: "") }
    var pin by rememberSaveable { mutableStateOf(existing?.pin ?: "") }
    var showPin by rememberSaveable { mutableStateOf(false) }
    var sim by rememberSaveable { mutableStateOf(existing?.subscriptionId ?: -1) }
    // The model's own setup choices (e.g. the language of its commands), kept in its values
    val options = remember { androidx.compose.runtime.mutableStateMapOf<String, String>().apply {
        existing?.values?.let { v -> driver.setupFields.forEach { f -> v[f.key]?.let { put(f.key, it) } } }
    } }
    var deleting by remember { mutableStateOf(false) }
    var tried by remember { mutableStateOf(false) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.data?.let { uri ->
            context.contentResolver.query(uri, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use { c ->
                if (c.moveToFirst()) phone = c.getString(0) ?: phone
            }
        }
    }

    val defaultName = stringResource(if (type == DeviceType.ALARM) R.string.type_alarm else R.string.type_thermostat)
    val phoneOk = phone.count { it.isDigit() } >= 5
    fun save() {
        tried = true
        if (!phoneOk) return
        val id = existing?.id ?: repo.newId()
        val d = (existing ?: Device(id, type, model, "", "")).copy(
            model = model, name = name.trim().ifEmpty { defaultName }, phone = phone.trim(), pin = pin.trim(), subscriptionId = sim,
        ).let { it.copy(values = it.values + driver.setupFields.associate { f ->
            f.key to (options[f.key] ?: (f as? io.github.ljlies.textremote.driver.ChoiceField)?.options?.first()?.value ?: "")
        }) }
        repo.saveDevice(d)
        if (existing == null) nav.replace(Nav.device(id)) else nav.pop()
    }

    // Leaving with changes asks first
    var leaving by remember { mutableStateOf(false) }
    val edited = name != (existing?.name ?: "") || phone != (existing?.phone ?: "") || pin != (existing?.pin ?: "") ||
        sim != (existing?.subscriptionId ?: -1) || model != (existing?.model ?: drivers.first().id) ||
        options.any { (k, v) -> v != (existing?.values?.get(k) ?: "") }
    val back = { if (edited) leaving = true else nav.pop() }
    androidx.activity.compose.BackHandler(onBack = back)

    Scaffold(topBar = {
        Bar(stringResource(if (existing == null) R.string.add_device else R.string.edit_device), onBack = back) {
            if (existing != null) IconButton(onClick = { deleting = true }) { Icon(Icons.Default.Delete, stringResource(R.string.delete)) }
            TextButton(onClick = ::save) { Text(stringResource(R.string.save)) }
        }
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Model
            if (drivers.size > 1) {
                var open by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
                    OutlinedTextField(
                        value = driver.modelName, onValueChange = {}, readOnly = true,
                        label = { Text(stringResource(R.string.model)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                    )
                    androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.exposedDropdownSize()) {
                        drivers.forEach { d ->
                            DropdownMenuItem(text = { Text(d.modelName) }, onClick = { model = d.id; open = false })
                        }
                    }
                }
            } else OutlinedTextField(
                value = driver.modelName, onValueChange = {}, readOnly = true, enabled = false,
                label = { Text(stringResource(R.string.model)) }, modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text(stringResource(R.string.device_name)) },
                placeholder = { Text(defaultName) },
                supportingText = { Text(stringResource(R.string.device_name_help)) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = phone, onValueChange = { phone = it },
                label = { Text(stringResource(R.string.device_phone)) },
                supportingText = { Text(stringResource(if (tried && !phoneOk) R.string.device_phone_missing else R.string.device_phone_help)) },
                isError = tried && !phoneOk,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                trailingIcon = {
                    IconButton(onClick = {
                        try {
                            pick.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
                        } catch (_: Exception) {}
                    }) { Icon(Icons.Default.Contacts, stringResource(R.string.pick_contact)) }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            driver.pinLabel?.let { label ->
                OutlinedTextField(
                    value = pin, onValueChange = { v -> pin = v.filter { it.isDigit() }.take(8) },
                    label = { Text(stringResource(label)) },
                    supportingText = driver.pinHelp?.let { { Text(stringResource(it)) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPin = !showPin }) {
                            Icon(if (showPin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                stringResource(if (showPin) R.string.hide else R.string.show))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            driver.setupFields.forEach { field ->
                val shown = existing ?: Device("", type, model, "", "")
                FieldEditor(shown, field, options[field.key]
                    ?: (field as? io.github.ljlies.textremote.driver.ChoiceField)?.options?.first()?.value ?: "") { options[field.key] = it }
                if (field.key == io.github.ljlies.textremote.driver.VemerThermoGsm.LANGUAGE) Text(
                    stringResource(R.string.vemer_language_help), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp),
                )
            }

            SimChoice(context, sim) { sim = it }

            driver.setupNote?.let { note ->
                SectionCard(title = stringResource(R.string.setup_title)) {
                    Text(stringResource(note), style = MaterialTheme.typography.bodyMedium)
                }
            }

            Button(onClick = ::save, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.save)) }
        }
    }

    if (leaving) Confirm(
        title = stringResource(R.string.discard_title),
        text = null,
        confirm = stringResource(R.string.discard),
        destructive = true,
        onConfirm = { nav.pop() },
        onDismiss = { leaving = false },
    )

    if (deleting && existing != null) Confirm(
        title = stringResource(R.string.delete_device_title, existing.name),
        text = stringResource(R.string.delete_device_text),
        confirm = stringResource(R.string.delete),
        destructive = true,
        onConfirm = { repo.deleteDevice(existing.id); nav.reset() },
        onDismiss = { deleting = false },
    )
}

/** Which SIM sends the commands, on phones with more than one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SimChoice(context: Context, sim: Int, onChange: (Int) -> Unit) {
    var granted by remember {
        mutableStateOf(context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val subscriptions = remember(granted) {
        if (!granted) null
        else try {
            @Suppress("MissingPermission")
            context.getSystemService(SubscriptionManager::class.java).activeSubscriptionInfoList.orEmpty()
                .map { it.subscriptionId to "${it.displayName} (SIM ${it.simSlotIndex + 1})" }
        } catch (_: Exception) { emptyList() }
    }
    if (subscriptions == null) {
        // Only worth asking where there could be two SIMs
        val tm = context.getSystemService(android.telephony.TelephonyManager::class.java)
        val modems = if (android.os.Build.VERSION.SDK_INT >= 30) tm?.activeModemCount else @Suppress("DEPRECATION") tm?.phoneCount
        if ((modems ?: 1) > 1) Row {
            TextButton(onClick = { ask.launch(Manifest.permission.READ_PHONE_STATE) }) { Text(stringResource(R.string.choose_sim)) }
        }
        return
    }
    if (subscriptions.size < 2) return
    var open by remember { mutableStateOf(false) }
    val options = listOf(-1 to stringResource(R.string.sim_default)) + subscriptions
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = options.firstOrNull { it.first == sim }?.second ?: options.first().second,
            onValueChange = {}, readOnly = true,
            label = { Text(stringResource(R.string.sim)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.exposedDropdownSize()) {
            options.forEach { (id, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { onChange(id); open = false })
            }
        }
    }
}
