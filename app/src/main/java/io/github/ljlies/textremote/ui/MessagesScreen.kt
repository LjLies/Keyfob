// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.ui

import android.text.format.DateUtils
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ljlies.textremote.R
import io.github.ljlies.textremote.data.Repository
import io.github.ljlies.textremote.driver.Drivers
import io.github.ljlies.textremote.model.Device
import io.github.ljlies.textremote.model.LogEntry
import io.github.ljlies.textremote.model.SendStatus

/** The messages exchanged with a device, and a box to send one by hand. */
@Composable
fun MessagesScreen(device: Device, log: List<LogEntry>, nav: Nav, repo: Repository) {
    val driver = Drivers.of(device)
    val mine = remember(log, device.id) { log.filter { it.deviceId == device.id }.sortedByDescending { it.time } }
    var text by rememberSaveable { mutableStateOf("") }
    var clearing by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }

    Scaffold(topBar = {
        Bar(stringResource(R.string.messages_of, device.name), onBack = nav::pop) {
            if (mine.isNotEmpty()) IconButton(onClick = { clearing = true }) { Icon(Icons.Default.DeleteSweep, stringResource(R.string.clear_messages)) }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            if (mine.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.no_messages), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                reverseLayout = true,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(mine, key = { it.id }) { e ->
                    Bubble(e, driver.mask(device, e.text), logLabel(driver, e), onReinterpret = { repo.reinterpret(e.id) })
                }
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    placeholder = { Text(stringResource(R.string.raw_hint)) },
                    modifier = Modifier.weight(1f),
                    maxLines = 4,
                )
                IconButton(enabled = text.isNotBlank(), onClick = { sending = true }) {
                    Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.send))
                }
            }
        }
    }
    if (sending) Confirm(
        title = stringResource(R.string.raw_confirm_title),
        text = stringResource(R.string.raw_confirm_text, text.trim()),
        confirm = stringResource(R.string.send),
        onConfirm = { repo.sendRaw(device.id, text.trim()); text = "" },
        onDismiss = { sending = false },
    )
    if (clearing) Confirm(
        title = stringResource(R.string.clear_messages),
        text = null,
        confirm = stringResource(R.string.delete),
        destructive = true,
        onConfirm = { repo.clearLog(device.id) },
        onDismiss = { clearing = false },
    )
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Bubble(e: LogEntry, text: String, label: String?, onReinterpret: () -> Unit) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    var characters by remember { mutableStateOf(false) }
    if (characters) CharactersDialog(text, e.trace) { characters = false }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (e.incoming) Arrangement.Start else Arrangement.End) {
        Surface(
            color = when {
                e.event -> c.errorContainer
                e.incoming -> c.surfaceContainerHigh
                else -> c.primaryContainer
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.widthIn(max = 300.dp).clip(MaterialTheme.shapes.medium)
                .combinedClickable(onClick = {}, onLongClick = { menu = true }),
        ) {
            // Long press: copy it, see exactly what it's made of, read it again
            androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.copy)) }, onClick = {
                    menu = false
                    val clip = context.getSystemService(android.content.ClipboardManager::class.java)
                    clip.setPrimaryClip(android.content.ClipData.newPlainText(null, text))
                })
                androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.show_characters)) }, onClick = {
                    menu = false; characters = true
                })
                if (e.incoming) androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.reinterpret)) }, onClick = {
                    menu = false; onReinterpret()
                })
            }
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (label != null && !e.event) Text(
                    if (e.incoming) "↩ $label" else label,
                    style = MaterialTheme.typography.labelMedium, color = c.primary,
                )
                if (e.event) Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.NotificationsActive, null, Modifier.size(16.dp), tint = c.onErrorContainer)
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.alert), style = MaterialTheme.typography.labelMedium, color = c.onErrorContainer)
                }
                Text(text, style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.align(Alignment.End)) {
                    Text(
                        DateUtils.formatDateTime(context, e.time, DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH),
                        style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant,
                    )
                    if (!e.incoming) {
                        Spacer(Modifier.size(4.dp))
                        val (icon, desc) = when (e.status) {
                            SendStatus.SENDING -> Icons.Default.Schedule to R.string.sending
                            SendStatus.SENT -> Icons.Default.Check to R.string.status_sent
                            SendStatus.DELIVERED -> Icons.Default.DoneAll to R.string.status_delivered
                            SendStatus.FAILED -> Icons.Default.ErrorOutline to R.string.send_failed
                            SendStatus.NONE -> Icons.Default.Check to R.string.status_sent
                        }
                        Icon(icon, stringResource(desc), Modifier.size(14.dp),
                            tint = if (e.status == SendStatus.FAILED) c.error else c.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** What a message is about ("Arm", "Change: Siren"...), or null if not known. */
@Composable
private fun logLabel(driver: io.github.ljlies.textremote.driver.Driver, e: LogEntry): String? {
    val command = e.command ?: return null
    if (command == Repository.RAW) return stringResource(R.string.log_raw)
    val l = driver.label(command) ?: return null
    val name = stringResource(l.res)
    return when (l.kind) {
        io.github.ljlies.textremote.driver.CommandLabel.Kind.ACTION -> name
        io.github.ljlies.textremote.driver.CommandLabel.Kind.READ -> stringResource(R.string.log_read, name)
        io.github.ljlies.textremote.driver.CommandLabel.Kind.WRITE -> stringResource(R.string.log_write, name)
    }
}

/**
 * A message's characters as they are: anything but plain printable ASCII shown as its Unicode
 * code point (for telling lookalike characters and invisible ones apart).
 */
@Composable
private fun CharactersDialog(text: String, trace: String?, onDismiss: () -> Unit) {
    val shown = buildString {
        for (ch in text) {
            when {
                ch == '\n' -> append("⏎\n")
                ch.code in 0x20..0x7e -> append(ch)
                else -> append("[U+%04X]".format(ch.code))
            }
        }
        // Debug builds: how it was interpreted
        if (trace != null) append("\n\n").append(trace)
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.show_characters)) },
        text = {
            androidx.compose.foundation.text.selection.SelectionContainer(Modifier.verticalScroll(rememberScrollState())) {
                Text(shown, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}
