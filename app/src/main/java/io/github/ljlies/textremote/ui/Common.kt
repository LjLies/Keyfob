// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.ui

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.ljlies.textremote.R
import io.github.ljlies.textremote.data.Repository
import io.github.ljlies.textremote.driver.AlarmCommands
import io.github.ljlies.textremote.model.LogEntry
import io.github.ljlies.textremote.model.SendStatus
import kotlinx.coroutines.delay
import java.text.NumberFormat

@StringRes
fun alarmStateLabel(state: String?) = when (state) {
    AlarmCommands.ARMED -> R.string.alarm_state_armed
    AlarmCommands.HOME_ARMED -> R.string.alarm_state_home
    AlarmCommands.DISARMED -> R.string.alarm_state_disarmed
    else -> R.string.state_unknown
}

/** "20.5°" in the phone's language (20,5° in Italian). */
fun temperature(value: String, unit: Boolean = false): String {
    val v = value.toDoubleOrNull() ?: return value
    val f = NumberFormat.getNumberInstance().apply { minimumFractionDigits = 1; maximumFractionDigits = 1 }
    return f.format(v) + if (unit) " °C" else "°"
}

fun relativeTime(time: Long, now: Long = System.currentTimeMillis()): String =
    if (now - time < DateUtils.MINUTE_IN_MILLIS) DateUtils.getRelativeTimeSpanString(time, now, DateUtils.SECOND_IN_MILLIS).toString()
    else DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS).toString()

/** The current time, ticking every [period] ms: for "5 minutes ago" and waiting indicators. */
@Composable
fun rememberNow(period: Long = 15_000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(period) {
        while (true) {
            delay(period)
            now = System.currentTimeMillis()
        }
    }
    return now
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Bar(title: String, onBack: (() -> Unit)?, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
    )
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

/**
 * Under the controls: the command still waiting for the device's reply, or the last one that
 * couldn't be sent.
 */
@Composable
fun SendState(log: List<LogEntry>, deviceId: String, now: Long, modifier: Modifier = Modifier) {
    val mine = log.filter { it.deviceId == deviceId && !it.incoming }
    val last = mine.maxByOrNull { it.time } ?: return
    val age = now - last.time
    when {
        last.status == SendStatus.FAILED && age < 10 * 60_000 -> Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.ErrorOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.send_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        !last.replied && age < Repository.AWAIT_SHOWN -> Column(modifier) {
            Text(
                stringResource(
                    when (last.status) {
                        SendStatus.SENDING -> R.string.sending
                        SendStatus.DELIVERED -> R.string.waiting_delivered
                        else -> R.string.waiting_reply
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.size(6.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        !last.replied && age < 30 * 60_000 -> Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Schedule, null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.no_reply_yet, relativeTime(last.time, now)),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The device's latest message, as it wrote it. */
@Composable
fun LastMessage(log: List<LogEntry>, deviceId: String, now: Long, onOpen: () -> Unit) {
    val last = log.filter { it.deviceId == deviceId && it.incoming }.maxByOrNull { it.time } ?: return
    SectionCard(title = stringResource(R.string.last_message)) {
        Text(relativeTime(last.time, now), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(last.text, style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onOpen, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.all_messages)) }
    }
}

@Composable
fun Confirm(
    title: String,
    text: String?,
    confirm: String,
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = text?.let { { Text(it) } },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onConfirm() }) {
                Text(confirm, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A message the device sent on its own (an alarm...) in the last day, on top of its screen. */
@Composable
fun RecentAlert(log: List<LogEntry>, deviceId: String, now: Long) {
    val last = log.filter { it.deviceId == deviceId && it.incoming && it.event && now - it.time < DateUtils.DAY_IN_MILLIS }
        .maxByOrNull { it.time } ?: return
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.NotificationsActive, null)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(last.text, style = MaterialTheme.typography.titleMedium)
                Text(relativeTime(last.time, now), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
