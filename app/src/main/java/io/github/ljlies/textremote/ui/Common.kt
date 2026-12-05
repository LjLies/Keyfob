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
import androidx.compose.material.icons.filled.Close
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

/**
 * Messages the device sent on its own (alarms...), on top of its screen until dismissed with a
 * swipe or the close button: the latest, and how many before it.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun RecentAlert(device: io.github.ljlies.textremote.model.Device, log: List<LogEntry>, now: Long, repo: Repository) {
    val unseen = log.filter { it.deviceId == device.id && it.incoming && it.event && it.time > device.alertsSeen }
    val last = unseen.maxByOrNull { it.time } ?: return
    val swipe = androidx.compose.material3.rememberSwipeToDismissBoxState()
    androidx.compose.runtime.LaunchedEffect(swipe.currentValue) {
        if (swipe.currentValue != androidx.compose.material3.SwipeToDismissBoxValue.Settled) repo.dismissAlerts(device.id)
    }
    androidx.compose.material3.SwipeToDismissBox(state = swipe, backgroundContent = {}) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.NotificationsActive, null)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(last.text, style = MaterialTheme.typography.titleMedium)
                    val earlier = unseen.size - 1
                    Text(
                        relativeTime(last.time, now) + if (earlier > 0)
                            " · " + androidx.compose.ui.res.pluralStringResource(R.plurals.alerts_earlier, earlier, earlier) else "",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                androidx.compose.material3.IconButton(onClick = { repo.dismissAlerts(device.id) }) {
                    Icon(androidx.compose.material.icons.Icons.Default.Close, stringResource(R.string.dismiss))
                }
            }
        }
    }
}

/**
 * Where commands are sent from the screens: straight away, or after a confirmation saying what
 * they do and how many SMS they take. Commands are confirmed when every command should be
 * ([confirmAll]), when they take more than one SMS, or when [Gate.run] is told so (calls back,
 * advanced changes).
 */
class Gate(private val confirmAll: () -> Boolean) {
    class Request(val title: String, val what: String, val sms: Int, val warning: String?, val action: () -> Unit)

    var pending by androidx.compose.runtime.mutableStateOf<Request?>(null)
        private set

    fun run(title: String, what: String, sms: Int = 1, warning: String? = null, always: Boolean = false, action: () -> Unit) {
        if (sms <= 0) return
        if (always || warning != null || sms > 1 || confirmAll()) pending = Request(title, what, sms, warning, action)
        else action()
    }

    fun dismiss() { pending = null }
}

/** Whether only the everyday controls are shown (the app's simple mode). */
val LocalSimpleMode = androidx.compose.runtime.compositionLocalOf { false }

val LocalGate = androidx.compose.runtime.staticCompositionLocalOf { Gate { false } }

/** The gate's confirmation, when one is waiting. */
@Composable
fun GateDialog(gate: Gate) {
    val r = gate.pending ?: return
    val text = listOfNotNull(
        r.what,
        r.warning,
        androidx.compose.ui.res.pluralStringResource(R.plurals.confirm_sms, r.sms, r.sms),
    ).joinToString("\n\n")
    Confirm(
        title = r.title,
        text = text,
        confirm = stringResource(R.string.send),
        onConfirm = r.action,
        onDismiss = gate::dismiss,
    )
}
