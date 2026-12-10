// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.keyfob.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.ljlies.keyfob.R
import io.github.ljlies.keyfob.data.Repository
import io.github.ljlies.keyfob.driver.Drivers
import io.github.ljlies.keyfob.driver.ThermostatCommands as T
import io.github.ljlies.keyfob.driver.VemerThermoGsm
import io.github.ljlies.keyfob.model.Device
import io.github.ljlies.keyfob.model.LogEntry
import java.util.Locale
import kotlin.math.roundToInt

/** After this, whether the thermostat is heating is too old to tell. */
private const val STALE_RELAY = 30 * 60_000L

@Composable
fun ThermostatScreen(device: Device, log: List<LogEntry>, nav: Nav, repo: Repository) {
    val driver = Drivers.of(device)
    val now = rememberNow()
    val v = device.values
    val s = LocalStatusColors.current
    val cooling = v[T.MODE] == "cool"
    val on = v[T.POWER] == "on"
    val gate = LocalGate.current
    val simple = LocalSimpleMode.current
    val advanced = stringResource(R.string.thermo_night_warning)
    @Composable
    fun send(key: String, label: Int, arg: String? = null, warning: String? = null): () -> Unit {
        val what = stringResource(label)
        return { gate.run(device.name, what, warning = warning) { repo.command(device.id, key, arg) } }
    }
    val refresh = send(T.INFO, R.string.thermo_refresh)
    // The target on screen: the thermostat's, or the one being chosen with − and +. Null while
    // neither is known.
    val current = v[T.SET]?.toDoubleOrNull()
    var chosen by rememberSaveable(device.id, current) { mutableStateOf<Double?>(current) }
    // Turning on sends the target on screen with it (see the driver), so what's seen is what's set
    val turnOnAt = stringResource(R.string.thermo_turn_on_at, temperature(oneDecimal(chosen ?: 0.0)))
    val plainOn = send(T.ON, R.string.thermo_turn_on)
    val turnOn: () -> Unit = {
        val c = chosen
        if (c == null) plainOn()
        else gate.run(device.name, turnOnAt) { repo.command(device.id, T.ON, oneDecimal(c)) }
    }
    val turnOff = send(T.OFF, R.string.thermo_turn_off)
    val nightOn = send(T.NIGHT_ON, R.string.thermo_night_turn_on, warning = advanced)
    val nightOff = send(T.NIGHT_OFF, R.string.thermo_night_turn_off, warning = advanced)

    Scaffold(topBar = { Bar(device.name, onBack = nav::pop) { DeviceMenu(device, nav) } }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            RecentAlert(device, log, now, repo)

            // Room temperature
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.thermo_room), style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(v[T.INSIDE]?.let { temperature(it) } ?: "–", style = MaterialTheme.typography.displayLarge)
                    }
                    // What the thermostat's own display shows: the flame (or snowflake) while the
                    // relay is on, the power symbol while off
                    // Whether it's heating changes by itself: after a while, only the mode is shown
                    val working = v[T.RELAY] == "on"
                    val stale = (device.updated[Device.STATUS] ?: 0L) < now - STALE_RELAY
                    val state = when (v[T.POWER]) {
                        "on" -> when {
                            stale -> if (cooling) R.string.thermo_on_cooling_mode else R.string.thermo_on_heating_mode
                            cooling -> if (working) R.string.thermo_on_cooling else R.string.thermo_on_not_cooling
                            else -> if (working) R.string.thermo_on_heating else R.string.thermo_on_not_heating
                        }
                        "off" -> R.string.thermo_is_off
                        else -> null
                    }
                    if (state != null) Column(horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.widthIn(max = 150.dp)) {
                        Icon(
                            when {
                                !on -> Icons.Default.PowerSettingsNew
                                cooling -> Icons.Default.AcUnit
                                else -> Icons.Default.LocalFireDepartment
                            }, null,
                            tint = when {
                                !on -> MaterialTheme.colorScheme.onSurfaceVariant
                                stale -> (if (cooling) s.onCool else s.onHeat).copy(alpha = 0.4f)
                                !working -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                cooling -> s.onCool
                                else -> s.onHeat
                            },
                            modifier = Modifier.size(36.dp),
                        )
                        Text(stringResource(state), style = MaterialTheme.typography.labelMedium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        device.updated[Device.STATUS]?.let { stringResource(R.string.updated_ago, relativeTime(it, now)) }
                            ?: stringResource(R.string.state_never),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = refresh) {
                        Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.thermo_refresh))
                    }
                }
            }

            SendState(log, device.id, now)

            // On / off and the target, together, like on a thermostat
            PowerAndTarget(device, repo, current, chosen, { chosen = it }, turnOn, turnOff)

            // Night setback: not an everyday control, and not in simple mode (heating or cooling
            // is only in the device settings)
            if (driver.supports(T.NIGHT_ON) && !simple) SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Bedtime, null)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.vemer_night), style = MaterialTheme.typography.titleMedium)
                        Text(nightSummary(device), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = v[T.NIGHT] == "on", onCheckedChange = { if (it) nightOn() else nightOff() })
                }
                Row(Modifier.align(Alignment.End)) {
                    // The update doesn't give the times: NOTTE alone does
                    if (v[VemerThermoGsm.NIGHT_START] == null) {
                        val what = stringResource(R.string.read) + ": " + stringResource(R.string.vemer_night)
                        TextButton(onClick = {
                            gate.run(device.name, what) { repo.readGroup(device.id, driver.groups.first { it.id == "night" }) }
                        }) { Text(stringResource(R.string.read)) }
                    }
                    TextButton(onClick = { nav.push(Nav.settings(device.id)) }) {
                        Text(stringResource(R.string.thermo_night_change))
                    }
                }
            }

            // What else the last info reported
            Details(device)

            LastMessage(log, device.id, now) { nav.push(Nav.messages(device.id)) }
        }
    }
}

@Composable
private fun nightSummary(device: Device): String {
    val v = device.values
    val delta = v[VemerThermoGsm.NIGHT_DELTA]
    val start = v[VemerThermoGsm.NIGHT_START]
    val end = v[VemerThermoGsm.NIGHT_END]
    val times = if (delta != null && start != null && end != null)
        stringResource(R.string.thermo_night_times, temperature(delta), start, end) else null
    return when (v[T.NIGHT]) {
        "on" -> times ?: stringResource(R.string.thermo_night_active)
        "off" -> stringResource(R.string.thermo_night_inactive) + (times?.let { " · $it" } ?: "")
        else -> times ?: stringResource(R.string.state_unknown)
    }
}

/** The target temperature, changed with − and + and sent with one SMS. */
private fun oneDecimal(t: Double) = String.format(Locale.ROOT, "%.1f", t)

@Composable
private fun PowerAndTarget(
    device: Device, repo: Repository, current: Double?, chosen: Double?, choose: (Double?) -> Unit,
    turnOn: () -> Unit, turnOff: () -> Unit,
) {
    val power = device.values[T.POWER]
    val changed = chosen != null && (current == null || (chosen * 10).roundToInt() != (current * 10).roundToInt())
    val gate = LocalGate.current
    val shown = chosen?.let { temperature(oneDecimal(it)) }
    // From an unknown target, − and + start at 20°
    fun step(by: Double) = choose(chosen?.let { (((it + by) * 2).roundToInt() / 2.0).coerceIn(5.0, 35.0) } ?: 20.0)
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.PowerSettingsNew, null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.thermo_power), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(when (power) {
                    "on" -> R.string.thermo_on
                    "off" -> R.string.thermo_off_frost
                    else -> R.string.state_unknown
                }), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(stringResource(R.string.thermo_target), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            RepeatingButton({ step(-0.5) }) { Icon(Icons.Default.Remove, stringResource(R.string.thermo_lower)) }
            Text(
                shown ?: "–",
                style = MaterialTheme.typography.displayMedium,
                fontWeight = if (changed) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    changed -> MaterialTheme.colorScheme.primary
                    // Off: the thermostat isn't using it now
                    power == "off" -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    else -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            RepeatingButton({ step(0.5) }) { Icon(Icons.Default.Add, stringResource(R.string.thermo_raise)) }
        }
        // One line above the switch, always there so the switch doesn't move: a hint, or once the
        // target is changed, what the switch now does with it.
        val setTo = shown?.let { stringResource(R.string.thermo_set_and, it) } ?: ""
        val hint = when {
            chosen == null -> stringResource(R.string.thermo_target_unknown)
            power == "off" -> stringResource(R.string.thermo_target_off, shown!!)
            else -> stringResource(R.string.thermo_target_hint)
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
            if (changed) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$setTo…", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { choose(current) }) {
                    Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.undo))
                }
            }
            else Hint(hint)
        }
        // Once the target is changed, the switch is the choice of what to do with it: both set it
        val offLabel = stringResource(when {
            !changed -> R.string.thermo_off
            power == "off" -> R.string.thermo_keep_off
            else -> R.string.thermo_turn_off
        })
        val onLabel = stringResource(when {
            !changed -> R.string.thermo_on
            power == "on" -> R.string.thermo_keep_on
            else -> R.string.thermo_turn_on
        })
        fun confirm(label: String) = "$setTo ${label.replaceFirstChar { it.lowercase() }}"
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(selected = power == "off", shape = SegmentedButtonDefaults.itemShape(0, 2), onClick = {
                if (!changed) turnOff()
                else gate.run(device.name, confirm(offLabel)) {
                    if (power == "off") repo.command(device.id, T.SETPOINT, oneDecimal(chosen!!))
                    else repo.command(device.id, T.OFF, oneDecimal(chosen!!))
                }
            }) { Text(offLabel) }
            SegmentedButton(selected = power == "on", shape = SegmentedButtonDefaults.itemShape(1, 2), onClick = {
                if (!changed) turnOn()
                else gate.run(device.name, confirm(onLabel)) {
                    if (power == "on") repo.command(device.id, T.SETPOINT, oneDecimal(chosen!!))
                    else repo.command(device.id, T.ON, oneDecimal(chosen!!))
                }
            }) { Text(onLabel) }
        }
    }
}

/** A button that, held down, repeats its action. */
@Composable
private fun RepeatingButton(action: () -> Unit, content: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val latest by rememberUpdatedState(action)
    var repeated by remember { mutableStateOf(false) }
    LaunchedEffect(pressed) {
        if (!pressed) return@LaunchedEffect
        repeated = false
        delay(400)
        while (true) {
            repeated = true
            latest()
            delay(120)
        }
    }
    FilledTonalIconButton(
        // A plain tap steps once; after repeating, letting go doesn't step again
        onClick = { if (!repeated) latest(); repeated = false },
        interactionSource = interaction,
        modifier = Modifier.size(56.dp),
    ) { content() }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Details(device: Device) {
    val v = device.values
    val rows = buildList {
        v[T.MODE]?.let { add(stringResource(R.string.thermo_mode) to stringResource(if (it == "cool") R.string.thermo_cooling else R.string.thermo_heating)) }
        v[T.OUTSIDE]?.let { add(stringResource(R.string.thermo_outside) to temperature(it)) }
        v[T.CONTACT]?.let { add(stringResource(R.string.thermo_contact) to stringResource(if (it == "open") R.string.vemer_contact_open else R.string.vemer_contact_closed)) }
        v[T.MAINS]?.let { add(stringResource(R.string.thermo_mains) to stringResource(if (it == "yes") R.string.thermo_mains_ok else R.string.thermo_mains_out)) }
        v[T.SIGNAL]?.let { add(stringResource(R.string.thermo_signal) to "$it%") }
        v[T.CLOCK]?.let { add(stringResource(R.string.thermo_clock) to it) }
    }
    if (rows.isEmpty()) return
    SectionCard(title = stringResource(R.string.thermo_details)) {
        rows.forEach { (label, value) ->
            Row {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
