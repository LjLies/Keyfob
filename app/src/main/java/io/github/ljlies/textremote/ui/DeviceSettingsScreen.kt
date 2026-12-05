// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.ui

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.ljlies.textremote.R
import io.github.ljlies.textremote.data.Repository
import io.github.ljlies.textremote.driver.ChoiceField
import io.github.ljlies.textremote.driver.Drivers
import io.github.ljlies.textremote.driver.Field
import io.github.ljlies.textremote.driver.MaintenanceAction
import io.github.ljlies.textremote.driver.NumberField
import io.github.ljlies.textremote.driver.PhoneField
import io.github.ljlies.textremote.driver.SettingGroup
import io.github.ljlies.textremote.driver.SlotsField
import io.github.ljlies.textremote.driver.SwitchField
import io.github.ljlies.textremote.driver.TextField
import io.github.ljlies.textremote.driver.TimeField
import io.github.ljlies.textremote.model.Device
import io.github.ljlies.textremote.model.LogEntry
import java.util.Locale

@Composable
fun DeviceSettingsScreen(device: Device, log: List<LogEntry>, nav: Nav, repo: Repository) {
    val driver = Drivers.of(device)
    val now = rememberNow()
    var maintenance by remember { mutableStateOf<MaintenanceAction?>(null) }
    Scaffold(topBar = { Bar(stringResource(R.string.device_settings), onBack = nav::pop) }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                    Row(Modifier.padding(16.dp)) {
                        Icon(Icons.Default.WarningAmber, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.device_settings_intro, device.name), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                }
            }
            item { SendState(log, device.id, now) }
            items(driver.groups, key = { it.id }) { group -> GroupCard(device, group, repo, now) }
            if (driver.maintenance.isNotEmpty()) item {
                SectionCard(title = stringResource(R.string.maintenance)) {
                    driver.maintenance.forEach { action ->
                        Column {
                            Text(stringResource(action.label), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(action.description), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = { maintenance = action }, modifier = Modifier.align(Alignment.End)) {
                                Text(stringResource(R.string.run), color = if (action.destructive) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
    maintenance?.let { action ->
        Confirm(
            title = stringResource(action.label),
            text = stringResource(action.description),
            confirm = stringResource(R.string.send),
            destructive = action.destructive,
            onConfirm = { repo.command(device.id, action.key) },
            onDismiss = { maintenance = null },
        )
    }
}

@Composable
private fun GroupCard(device: Device, group: SettingGroup, repo: Repository, now: Long) {
    val driver = Drivers.of(device)
    var expanded by rememberSaveable(group.id) { mutableStateOf(false) }
    val reads = remember(device, group) { driver.read(device, group).size }
    val known = group.fields.associate { it.key to (device.values[it.key] ?: "") }
    // The form starts from what's known, and follows the device's replies until edited
    val edits = remember(group.id) { mutableStateMapOf<String, String>() }
    val values = known + edits
    val changed = edits.any { (k, v) -> v != known[k] }
    val valid = group.fields.all { valid(it, values[it.key] ?: "") }
    var confirming by remember { mutableStateOf(false) }
    val gate = LocalGate.current
    val title = stringResource(group.title)
    val readWhat = stringResource(R.string.log_read, title)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.animateContentSize(),
    ) {
        // The whole header opens and closes the form (its ripple fills the card's top)
        Row(
            Modifier.fillMaxWidth().clickableRow { expanded = !expanded }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(group.title), style = MaterialTheme.typography.titleMedium)
                group.summary?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
        }
        if (expanded) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                device.updated[group.id]?.let { stringResource(R.string.read_ago, relativeTime(it, now)) }
                    ?: stringResource(if (reads > 0) R.string.not_read else R.string.not_readable),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (group.tentativeRead) Text(stringResource(R.string.tentative_read), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            group.fields.forEach { field ->
                val single = driver.readField(device, group, field)
                if (single == null) FieldEditor(device, field, values[field.key] ?: "") { edits[field.key] = it }
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { FieldEditor(device, field, values[field.key] ?: "") { edits[field.key] = it } }
                    // Just this one, when the whole group takes many SMS
                    val label = labelOf(field)
                    val what = stringResource(R.string.log_read, label)
                    IconButton(onClick = {
                        gate.run(device.name, what) { edits.remove(field.key); repo.readField(device.id, group, field) }
                    }) { Icon(Icons.Default.Download, what) }
                }
            }
            // Undo on the left, as an icon; Read and Send on the right, wrapping when too long
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (changed) IconButton(onClick = { edits.clear() }) {
                    Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.undo))
                }
                FlowRow(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (reads > 0) OutlinedButton(onClick = {
                        gate.run(device.name, readWhat, sms = reads) { edits.clear(); repo.readGroup(device.id, group) }
                    }) {
                        // The SMS count is in the confirmation; "all" when the fields have their own
                        val singles = group.fields.any { driver.readField(device, group, it) != null }
                        Text(stringResource(if (singles) R.string.read_all else R.string.read), maxLines = 1)
                    }
                    Button(enabled = changed && valid, onClick = { confirming = true }) {
                        Text(stringResource(R.string.send), maxLines = 1)
                    }
                }
            }
        }
    }
    if (confirming) {
        // What changes, and what it costs, before anything is sent
        val plan = remember(values) { driver.write(device, group, values) }
        val sms = plan.send.size + plan.fetch.size * 2
        val lines = group.fields.filter { (values[it.key] ?: "") != (known[it.key] ?: "") }
            .map { "${labelOf(it)}: ${shown(it, known[it.key] ?: "")} → ${shown(it, values[it.key] ?: "")}" }
        val text = buildList {
            addAll(lines)
            add("")
            add(pluralStringResource(R.plurals.confirm_sms, sms, sms))
            if (plan.fetch.isNotEmpty()) add(stringResource(R.string.confirm_fetch))
            group.warning?.let { add(stringResource(it)) }
            if (group.confirm) add(stringResource(R.string.confirm_code_change))
        }.joinToString("\n")
        Confirm(
            title = stringResource(group.title),
            text = text,
            confirm = stringResource(R.string.send),
            onConfirm = { if (repo.writeGroup(device.id, group, values)) edits.clear() },
            onDismiss = { confirming = false },
        )
    }
}

private fun valid(field: Field, value: String): Boolean = when (field) {
    is NumberField -> value.isEmpty() || value.replace(',', '.').toDoubleOrNull()?.let { it in field.min..field.max } == true
    is TextField -> value.isEmpty() || (value.length in field.minLength..field.maxLength && (!field.digits || value.all { it.isDigit() }))
    is PhoneField -> value.isEmpty() || value.all { it.isDigit() || it in "+ " }
    is TimeField -> value.isEmpty() || Regex("""\d{2}:\d{2}""").matches(value)
    else -> true
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FieldEditor(device: Device, field: Field, value: String, onChange: (String) -> Unit) {
    val context = LocalContext.current
    val label = labelOf(field)
    when (field) {
        is NumberField -> OutlinedTextField(
            value = value, onValueChange = { onChange(it.replace(',', '.')) },
            label = { Text(label) },
            suffix = field.unit?.let { { Text(stringResource(it)) } },
            supportingText = {
                Text(stringResource(R.string.range, fmt(field.min, field.decimals), fmt(field.max, field.decimals)))
            },
            isError = !valid(field, value),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = if (field.min < 0) KeyboardType.Text else KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        is TextField -> OutlinedTextField(
            value = value, onValueChange = { v -> onChange((if (field.digits) v.filter { it.isDigit() } else v).take(field.maxLength)) },
            label = { Text(label) },
            supportingText = { Text("${value.length}/${field.maxLength}") },
            isError = !valid(field, value),
            singleLine = true,
            visualTransformation = if (field.secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (field.digits) KeyboardType.NumberPassword else KeyboardType.Text),
            modifier = Modifier.fillMaxWidth(),
        )
        is PhoneField -> OutlinedTextField(
            value = value, onValueChange = onChange,
            label = { Text(label) },
            placeholder = { Text(stringResource(R.string.empty_slot)) },
            isError = !valid(field, value),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth(),
        )
        is ChoiceField -> {
            var open by remember { mutableStateOf(false) }
            val options = field.options.map { o ->
                o.value to (o.arg?.let { stringResource(o.label, it) } ?: stringResource(o.label))
            }
            ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
                OutlinedTextField(
                    value = options.firstOrNull { it.first.equals(value, ignoreCase = true) }?.second ?: value,
                    onValueChange = {}, readOnly = true,
                    label = { Text(label) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                )
                androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.exposedDropdownSize()) {
                    options.forEach { (v, l) -> DropdownMenuItem(text = { Text(l) }, onClick = { onChange(v); open = false }) }
                }
            }
        }
        is SwitchField -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(checked = value == "on", onCheckedChange = { onChange(if (it) "on" else "off") })
        }
        is TimeField -> OutlinedTextField(
            value = value, onValueChange = {}, readOnly = true,
            label = { Text(label) },
            trailingIcon = {
                IconButton(onClick = {
                    val (h, m) = value.split(':').mapNotNull { it.toIntOrNull() }.let { (it.getOrNull(0) ?: 22) to (it.getOrNull(1) ?: 0) }
                    TimePickerDialog(context, { _, hh, mm -> onChange(String.format(Locale.ROOT, "%02d:%02d", hh, mm)) },
                        h, m, DateFormat.is24HourFormat(context)).show()
                }) { Icon(Icons.Default.Schedule, stringResource(R.string.choose_time)) }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        is SlotsField -> Column {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            val chosen = value.split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..field.count).forEach { n ->
                    val number = device.values["ph$n"]?.takeIf { it.isNotEmpty() }
                    FilterChip(
                        selected = n in chosen,
                        onClick = {
                            val next = if (n in chosen) chosen - n else chosen + n
                            onChange(next.sorted().joinToString(","))
                        },
                        label = { Text(if (number != null) "$n · …${number.takeLast(4)}" else "$n") },
                    )
                }
            }
            Spacer(Modifier.width(1.dp))
        }
    }
}

/** A value as shown in a confirmation: an option's name, a hidden code, "Empty". */
@Composable
private fun shown(field: Field, value: String): String = when {
    value.isEmpty() -> stringResource(R.string.empty_slot)
    field is TextField && field.secret -> "•".repeat(value.length)
    field is SwitchField -> stringResource(if (value == "on") R.string.on else R.string.off)
    field is ChoiceField -> field.options.firstOrNull { it.value.equals(value, ignoreCase = true) }
        ?.let { o -> o.arg?.let { stringResource(o.label, it) } ?: stringResource(o.label) } ?: value
    field is NumberField -> value + (field.unit?.let { " " + stringResource(it) } ?: "")
    else -> value
}

@Composable
fun labelOf(field: Field): String {
    // Numbered fields ("Number 3", "Zone 2") take their number from the key
    val n = field.key.takeLastWhile { it.isDigit() }.toIntOrNull()
    return if (n != null && field.label in NUMBERED) stringResource(field.label, n) else stringResource(field.label)
}

private val NUMBERED = setOf(R.string.number_n, R.string.zone_n, R.string.g5_rfid_n)

private fun fmt(v: Double, decimals: Int) =
    if (decimals == 0) v.toInt().toString() else String.format(Locale.getDefault(), "%.${decimals}f", v)
