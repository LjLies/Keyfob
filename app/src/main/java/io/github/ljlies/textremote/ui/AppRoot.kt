// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ljlies.textremote.R
import io.github.ljlies.textremote.data.AppSettings
import io.github.ljlies.textremote.data.Repository
import io.github.ljlies.textremote.model.DeviceType

/** A device to open, and a command to send on it (from a widget button). */
data class OpenRequest(val deviceId: String, val command: String?)

/** The screens, as a stack of routes ("device/<id>"...), kept across rotations. */
class Nav(initial: List<String>) {
    var stack by mutableStateOf(initial)
        private set

    val top get() = stack.last()

    fun push(route: String) { stack = stack + route }
    fun pop() { if (stack.size > 1) stack = stack.dropLast(1) }
    fun replace(route: String) { stack = stack.dropLast(1) + route }
    fun reset(vararg routes: String) { stack = listOf(HOME) + routes }

    companion object {
        const val HOME = "home"
        fun device(id: String) = "device/$id"
        fun edit(id: String) = "edit/$id"
        fun new(type: DeviceType) = "new/${type.name}"
        fun settings(id: String) = "settings/$id"
        fun messages(id: String) = "messages/$id"
        const val APP_SETTINGS = "app"
    }
}

@Composable
fun AppRoot(
    repo: Repository,
    settings: AppSettings,
    open: OpenRequest?,
    onOpened: () -> Unit,
    permissions: PermissionState,
) {
    val devices by repo.devices.collectAsStateWithLifecycle()
    val log by repo.log.collectAsStateWithLifecycle()
    var saved by rememberSaveable {
        // Straight into the only device, when there's one
        val only = devices.singleOrNull()
        mutableStateOf(if (only != null && settings.openSingleDevice) listOf(Nav.HOME, Nav.device(only.id)) else listOf(Nav.HOME))
    }
    val nav = remember { Nav(saved) }
    LaunchedEffect(nav.stack) { saved = nav.stack }

    // A command from a widget, to confirm (or send straight away)
    var widgetCommand by remember { mutableStateOf<OpenRequest?>(null) }
    LaunchedEffect(open) {
        if (open == null) return@LaunchedEffect
        if (repo.device(open.deviceId) != null) {
            nav.reset(Nav.device(open.deviceId))
            if (open.command != null) {
                if (settings.confirmCommands || settings.confirmAll) widgetCommand = open
                else repo.command(open.deviceId, open.command)
            }
        }
        onOpened()
    }

    BackHandler(enabled = nav.stack.size > 1) { nav.pop() }

    val gate = remember { Gate { settings.confirmAll } }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalGate provides gate,
        LocalSimpleMode provides settings.simpleModeState.value,
    ) { Screen(nav, devices, log, permissions, repo, settings) }
    GateDialog(gate)

    widgetCommand?.let { request ->
        val device = devices.firstOrNull { it.id == request.deviceId }
        val command = request.command
        if (device == null || command == null) widgetCommand = null
        else Confirm(
            title = device.name,
            text = stringResource(R.string.confirm_send, stringResource(commandLabel(command))),
            confirm = stringResource(R.string.send),
            onConfirm = { repo.command(device.id, command) },
            onDismiss = { widgetCommand = null },
        )
    }
}

@Composable
private fun Screen(
    nav: Nav, devices: List<io.github.ljlies.textremote.model.Device>, log: List<io.github.ljlies.textremote.model.LogEntry>,
    permissions: PermissionState, repo: Repository, settings: AppSettings,
) {
    val route = nav.top
    val arg = route.substringAfter('/', "")
    when {
        route == Nav.HOME -> HomeScreen(devices, log, nav, permissions, repo)
        route.startsWith("device/") -> {
            val device = devices.firstOrNull { it.id == arg }
            if (device == null) LaunchedEffect(arg) { nav.reset() }
            else when (device.type) {
                DeviceType.ALARM -> AlarmScreen(device, log, nav, repo)
                DeviceType.THERMOSTAT -> ThermostatScreen(device, log, nav, repo)
            }
        }
        route.startsWith("edit/") -> EditDeviceScreen(devices.firstOrNull { it.id == arg }, null, nav, repo, permissions)
        route.startsWith("new/") -> EditDeviceScreen(null, DeviceType.valueOf(arg), nav, repo, permissions)
        route.startsWith("settings/") -> devices.firstOrNull { it.id == arg }?.let { DeviceSettingsScreen(it, log, nav, repo) }
        route.startsWith("messages/") -> devices.firstOrNull { it.id == arg }?.let { MessagesScreen(it, log, nav, repo) }
        route == Nav.APP_SETTINGS -> AppSettingsScreen(settings, repo, nav)
    }
}


/** The name of a control-screen action, for confirmations. */
fun commandLabel(command: String) = when (command) {
    io.github.ljlies.textremote.driver.AlarmCommands.ARM -> R.string.alarm_arm
    io.github.ljlies.textremote.driver.AlarmCommands.HOME -> R.string.alarm_home
    io.github.ljlies.textremote.driver.AlarmCommands.DISARM -> R.string.alarm_disarm
    io.github.ljlies.textremote.driver.AlarmCommands.STATUS -> R.string.alarm_status
    io.github.ljlies.textremote.driver.ThermostatCommands.ON -> R.string.thermo_turn_on
    io.github.ljlies.textremote.driver.ThermostatCommands.OFF -> R.string.thermo_turn_off
    io.github.ljlies.textremote.driver.ThermostatCommands.INFO -> R.string.thermo_refresh
    else -> R.string.command
}

/** Whether the app may send and receive SMS and notify, and a way to ask. */
class PermissionState(
    val sms: Boolean,
    val notifications: Boolean,
    val request: () -> Unit,
)

@Composable
fun rememberContext() = LocalContext.current
