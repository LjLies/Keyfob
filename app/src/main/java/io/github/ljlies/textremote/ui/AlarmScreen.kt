// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.ljlies.textremote.R
import io.github.ljlies.textremote.data.Repository
import io.github.ljlies.textremote.driver.AlarmCommands
import io.github.ljlies.textremote.driver.Drivers
import io.github.ljlies.textremote.model.Device
import io.github.ljlies.textremote.model.LogEntry

@Composable
fun AlarmScreen(device: Device, log: List<LogEntry>, nav: Nav, repo: Repository) {
    val driver = Drivers.of(device)
    val now = rememberNow()
    val state = device.values[AlarmCommands.STATE]
    val look = lookOf(device)
    val s = LocalStatusColors.current
    val gate = LocalGate.current
    val callWarning = stringResource(R.string.alarm_call_confirm)
    // Every command through the gate: confirmed if asked to, or if it takes more than one SMS
    @Composable
    fun send(key: String, label: Int, warning: String? = null): () -> Unit {
        val what = stringResource(label)
        return { gate.run(device.name, what, warning = warning) { repo.command(device.id, key) } }
    }
    val arm = send(AlarmCommands.ARM, R.string.alarm_arm)
    val home = send(AlarmCommands.HOME, R.string.alarm_home)
    val disarm = send(AlarmCommands.DISARM, R.string.alarm_disarm)
    val status = send(AlarmCommands.STATUS, R.string.alarm_status)
    val talk = send(AlarmCommands.TALK, R.string.alarm_talk, callWarning)
    val memo = send(AlarmCommands.MEMO, R.string.alarm_memo, callWarning)

    Scaffold(topBar = { Bar(device.name, onBack = nav::pop) { DeviceMenu(device, nav) } }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            RecentAlert(device, log, now, repo)

            // The state, as last reported
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(72.dp).background(look.container, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(look.icon, null, tint = look.content, modifier = Modifier.size(36.dp))
                    }
                    Spacer(Modifier.size(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(alarmStateLabel(state)), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Medium)
                        Text(
                            device.updated[Device.STATUS]?.let { stringResource(R.string.updated_ago, relativeTime(it, now)) }
                                ?: stringResource(R.string.state_never),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (driver.supports(AlarmCommands.STATUS)) OutlinedButton(
                    onClick = status,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.alarm_status))
                }
            }

            SendState(log, device.id, now)

            // The three commands: the last reported state's filled, the others outlined
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(Icons.Default.Lock, R.string.alarm_arm, s.armedStrong, s.onArmedStrong,
                    state == AlarmCommands.ARMED, Modifier.weight(1f), arm)
                if (driver.supports(AlarmCommands.HOME)) BigButton(Icons.Default.Home, R.string.alarm_home, s.homeStrong,
                    s.onHomeStrong, state == AlarmCommands.HOME_ARMED, Modifier.weight(1f), home)
                BigButton(Icons.Default.LockOpen, R.string.alarm_disarm, s.disarmedStrong, s.onDisarmedStrong,
                    state == AlarmCommands.DISARMED, Modifier.weight(1f), disarm)
            }
            Text(stringResource(R.string.alarm_home_hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (driver.supports(AlarmCommands.TALK) || driver.supports(AlarmCommands.MEMO)) {
                SectionCard(title = stringResource(R.string.alarm_calls)) {
                    if (driver.supports(AlarmCommands.TALK)) ListItem(
                        headlineContent = { Text(stringResource(R.string.alarm_talk)) },
                        supportingContent = { Text(stringResource(R.string.alarm_talk_desc)) },
                        leadingContent = { Icon(Icons.Default.Call, null) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickableRow(talk),
                    )
                    if (driver.supports(AlarmCommands.MEMO)) ListItem(
                        headlineContent = { Text(stringResource(R.string.alarm_memo)) },
                        supportingContent = { Text(stringResource(R.string.alarm_memo_desc)) },
                        leadingContent = { Icon(Icons.Default.Mic, null) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickableRow(memo),
                    )
                }
            }

            LastMessage(log, device.id, now) { nav.push(Nav.messages(device.id)) }
        }
    }

}

/**
 * One of the state buttons: filled with [strong] when [current] (the last reported state),
 * otherwise outlined in it on the background.
 */
@Composable
fun BigButton(
    icon: ImageVector, label: Int, strong: Color, onStrong: Color, current: Boolean,
    modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(104.dp),
        shape = MaterialTheme.shapes.large,
        colors = if (current) ButtonDefaults.buttonColors(containerColor = strong, contentColor = onStrong)
        else ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = strong),
        border = if (current) null else androidx.compose.foundation.BorderStroke(2.dp, strong),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(32.dp))
            Spacer(Modifier.height(6.dp))
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
    }
}

/** The device screens' overflow menu. */
@Composable
fun DeviceMenu(device: Device, nav: Nav) {
    var open by remember { mutableStateOf(false) }
    androidx.compose.material3.IconButton(onClick = { nav.push(Nav.messages(device.id)) }) {
        Icon(Icons.Default.Sms, stringResource(R.string.messages))
    }
    androidx.compose.material3.IconButton(onClick = { open = true }) {
        Icon(Icons.Default.MoreVert, stringResource(R.string.more))
    }
    DeviceActions(device, nav, open, messages = false) { open = false }
}

/**
 * What can be done with a device besides its controls: in its screen's menu, and long-pressing
 * it in the list. In simple mode, only what doesn't change it.
 */
@Composable
fun DeviceActions(device: Device, nav: Nav, open: Boolean, messages: Boolean, onDismiss: () -> Unit) {
    val context = rememberContext()
    val simple = LocalSimpleMode.current
    androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = onDismiss) {
        @Composable
        fun item(label: Int, action: () -> Unit) = androidx.compose.material3.DropdownMenuItem(
            text = { Text(stringResource(label)) },
            onClick = { onDismiss(); action() },
        )
        if (messages) item(R.string.messages) { nav.push(Nav.messages(device.id)) }
        if (io.github.ljlies.textremote.Shortcuts.canPin(context)) item(R.string.add_to_home) {
            io.github.ljlies.textremote.Shortcuts.pin(context, device)
        }
        if (!simple) {
            item(R.string.device_settings) { nav.push(Nav.settings(device.id)) }
            item(R.string.edit_device) { nav.push(Nav.edit(device.id)) }
        }
    }
}
