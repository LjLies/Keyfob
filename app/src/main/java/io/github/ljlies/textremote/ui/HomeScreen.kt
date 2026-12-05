// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.ljlies.textremote.R
import io.github.ljlies.textremote.data.Repository
import io.github.ljlies.textremote.driver.AlarmCommands
import io.github.ljlies.textremote.driver.ThermostatCommands
import io.github.ljlies.textremote.model.Device
import io.github.ljlies.textremote.model.DeviceType
import io.github.ljlies.textremote.model.LogEntry

@Composable
fun HomeScreen(devices: List<Device>, log: List<LogEntry>, nav: Nav, permissions: PermissionState, repo: Repository) {
    var choosing by remember { mutableStateOf(false) }
    val now = rememberNow()
    Scaffold(
        topBar = {
            Bar(stringResource(R.string.app_name), onBack = null) {
                IconButton(onClick = { nav.push(Nav.APP_SETTINGS) }) {
                    Icon(Icons.Default.Settings, stringResource(R.string.app_settings))
                }
            }
        },
        floatingActionButton = {
            if (devices.isNotEmpty()) ExtendedFloatingActionButton(
                onClick = { choosing = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(stringResource(R.string.add_device)) },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!permissions.sms || !permissions.notifications) item { PermissionCard(permissions) }
            if (devices.isEmpty()) item { Welcome(onAdd = { nav.push(Nav.new(it)) }) }
            items(devices, key = { it.id }) { d ->
                DeviceCard(d, waiting = repo.awaiting(d.id, log) != null, now = now, nav = nav)
            }
        }
    }
    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text(stringResource(R.string.add_device)) },
        text = {
            Column {
                TypeOption(Icons.Default.Shield, R.string.type_alarm, R.string.type_alarm_desc) { choosing = false; nav.push(Nav.new(DeviceType.ALARM)) }
                TypeOption(Icons.Default.Thermostat, R.string.type_thermostat, R.string.type_thermostat_desc) { choosing = false; nav.push(Nav.new(DeviceType.THERMOSTAT)) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { choosing = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun TypeOption(icon: ImageVector, title: Int, desc: Int, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(desc)) },
        leadingContent = { Icon(icon, null) },
        colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        modifier = Modifier.clickableRow(onClick),
    )
}

@Composable
private fun PermissionCard(permissions: PermissionState) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Sms, null)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.permissions_title), style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(if (!permissions.sms) R.string.permissions_sms else R.string.permissions_notifications))
            Button(onClick = permissions.request, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.allow)) }
        }
    }
}

@Composable
private fun Welcome(onAdd: (DeviceType) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(96.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Sms, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(stringResource(R.string.welcome_text), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Button(onClick = { onAdd(DeviceType.ALARM) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Shield, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.add_alarm))
        }
        OutlinedButton(onClick = { onAdd(DeviceType.THERMOSTAT) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Thermostat, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.add_thermostat))
        }
    }
}

/** The icon and colors of a device's current state. */
data class Look(val icon: ImageVector, val container: Color, val content: Color)

@Composable
fun lookOf(device: Device): Look {
    val s = LocalStatusColors.current
    val c = MaterialTheme.colorScheme
    return when (device.type) {
        DeviceType.ALARM -> when (device.values[AlarmCommands.STATE]) {
            AlarmCommands.ARMED -> Look(Icons.Default.Lock, s.armed, s.onArmed)
            AlarmCommands.HOME_ARMED -> Look(Icons.Default.Home, s.home, s.onHome)
            AlarmCommands.DISARMED -> Look(Icons.Default.LockOpen, s.disarmed, s.onDisarmed)
            else -> Look(Icons.Default.QuestionMark, c.surfaceVariant, c.onSurfaceVariant)
        }
        DeviceType.THERMOSTAT -> when {
            device.values[ThermostatCommands.POWER] != "on" -> Look(Icons.Default.Thermostat, c.surfaceVariant, c.onSurfaceVariant)
            device.values[ThermostatCommands.MODE] == "cool" -> Look(Icons.Default.Thermostat, s.cool, s.onCool)
            else -> Look(Icons.Default.Thermostat, s.heat, s.onHeat)
        }
    }
}

@Composable
fun summaryOf(device: Device): String {
    val v = device.values
    return when (device.type) {
        DeviceType.ALARM -> stringResource(alarmStateLabel(v[AlarmCommands.STATE]))
        DeviceType.THERMOSTAT -> {
            val inside = v[ThermostatCommands.INSIDE]?.let { temperature(it) }
            val state = when (v[ThermostatCommands.POWER]) {
                "on" -> stringResource(R.string.thermo_on_set, v[ThermostatCommands.SET]?.let { temperature(it) } ?: "–")
                "off" -> stringResource(R.string.thermo_off)
                else -> stringResource(R.string.state_unknown)
            }
            listOfNotNull(inside, state).joinToString(" · ")
        }
    }
}

/** A device: tapping opens it, long-pressing offers the rest (home screen, settings...). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun DeviceCard(device: Device, waiting: Boolean, now: Long, nav: Nav) {
    val look = lookOf(device)
    var menu by remember { mutableStateOf(false) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.clip(MaterialTheme.shapes.large).combinedClickable(
            onClick = { nav.push(Nav.device(device.id)) },
            onLongClick = {
                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                menu = true
            },
            onLongClickLabel = stringResource(R.string.more),
        ),
    ) {
        Box { DeviceActions(device, nav, menu, messages = true) { menu = false } }
        Row(Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).background(look.container, CircleShape), contentAlignment = Alignment.Center) {
                Icon(look.icon, null, tint = look.content, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(device.name, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                Text(summaryOf(device), style = MaterialTheme.typography.bodyLarge)
                Text(
                    device.updated[Device.STATUS]?.let { stringResource(R.string.updated_ago, relativeTime(it, now)) }
                        ?: stringResource(R.string.state_never),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (waiting) Icon(Icons.Default.HourglassTop, stringResource(R.string.waiting_reply), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

fun Modifier.clickableRow(onClick: () -> Unit) = this.clickable(onClick = onClick)
