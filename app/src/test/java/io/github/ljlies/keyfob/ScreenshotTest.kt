// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.keyfob

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.github.ljlies.keyfob.data.AppSettings
import io.github.ljlies.keyfob.data.Repository
import io.github.ljlies.keyfob.driver.AlarmCommands
import io.github.ljlies.keyfob.driver.ChuangoG5
import io.github.ljlies.keyfob.driver.ThermostatCommands
import io.github.ljlies.keyfob.driver.VemerThermoGsm
import io.github.ljlies.keyfob.model.Device
import io.github.ljlies.keyfob.model.DeviceType
import io.github.ljlies.keyfob.ui.AlarmScreen
import io.github.ljlies.keyfob.ui.AppSettingsScreen
import io.github.ljlies.keyfob.ui.DeviceSettingsScreen
import io.github.ljlies.keyfob.ui.EditDeviceScreen
import io.github.ljlies.keyfob.ui.HomeScreen
import io.github.ljlies.keyfob.ui.LockScreen
import io.github.ljlies.keyfob.ui.MessagesScreen
import io.github.ljlies.keyfob.ui.Nav
import io.github.ljlies.keyfob.ui.PermissionState
import io.github.ljlies.keyfob.ui.KeyfobTheme
import io.github.ljlies.keyfob.ui.ThermostatScreen
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders the screens to PNGs for a look; only when -Pscreenshots=DIR is given. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class ScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val tmp = TemporaryFolder()

    private var now = System.currentTimeMillis()

    private val repo by lazy {
        Repository(tmp.root, { _, _ -> }, clock = { now }).apply {
            saveDevice(Device("a", DeviceType.ALARM, ChuangoG5.id, "Casa", "+39 333 1111111"))
            saveDevice(Device("t", DeviceType.THERMOSTAT, VemerThermoGsm.id, "Termostato montagna", "+39 333 2222222", pin = "1234"))
            now -= 3 * 60 * 60_000
            command("a", AlarmCommands.ARM)
            onSmsReceived("3331111111", "Sistema attivato.")
            command("a", AlarmCommands.STATUS)
            onSmsReceived("3331111111", "Sistema attivato.")
            onSmsReceived("3331111111", "Ritardo entrata e uscita: 30sec\nRitardo singola zona: 30sec\nVolume sirena: 2\nDurata suono sirena: 3min\nDisattiva password: 1234")
            writeGroup("a", ChuangoG5.groups.first { it.id == "siren" }, mapOf("sirenVolume" to "1", "sirenTime" to "3"))
            now += 3 * 60 * 60_000 - 5 * 60_000
            command("t", ThermostatCommands.INFO)
            onSmsReceived("3332222222", "INT=18.9°C (REG)\nEXT=4.5°C\nRELE=ACCESO (RISC)\nALIMENTAZIONE=SI\nGSM=80%\nN SIM=3332222222\n05.12.26\n14:55:23")
            onSmsReceived("3332222222", "TERMO=ACCESO (SET=20.0 C, TINT=18.9 C, TEXT=4.5 C)")
            onSmsReceived("3332222222", "NOTTE=ON (-3C INI 22:30 END 6:30)")
            now += 4 * 60_000
            onSmsReceived("3331111111", "Zone2 alarm")
            now += 60_000
        }
    }

    private fun shoot(name: String, dark: Boolean = false, click: String? = null, then: () -> Unit = {},
                      clickDescription: String? = null, content: @Composable () -> Unit) {
        val dir = System.getProperty("screenshots")
        assumeTrue(dir != null)
        compose.mainClock.autoAdvance = click != null || clickDescription != null
        compose.setContent { KeyfobTheme(dark = dark) { content() } }
        compose.mainClock.advanceTimeBy(500)
        if (clickDescription != null) {
            compose.onNodeWithContentDescription(clickDescription).performClick()
            compose.waitForIdle()
        }
        if (click != null) {
            compose.onNodeWithText(click, useUnmergedTree = true).performClick()
            compose.waitForIdle()
            then()
            compose.waitForIdle()
        }
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(dir!!).mkdirs()
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val perms = PermissionState(true, true) {}
    private fun nav() = Nav(listOf(Nav.HOME, "x"))

    @Test fun home() = shoot("home") { HomeScreen(repo.devices.value, repo.log.value, nav(), perms, repo) }

    @Test fun homeEmpty() = shoot("home-empty") {
        HomeScreen(emptyList(), emptyList(), nav(), PermissionState(false, false) {}, repo)
    }

    @Test fun alarm() = shoot("alarm") { AlarmScreen(repo.device("a")!!, repo.log.value, nav(), repo) }

    @Test fun alarmDark() = shoot("alarm-dark", dark = true) { AlarmScreen(repo.device("a")!!, repo.log.value, nav(), repo) }

    @Test fun thermostat() = shoot("thermostat") { ThermostatScreen(repo.device("t")!!, repo.log.value, nav(), repo) }

    @Test @Config(qualifiers = "it-w411dp-h891dp-xhdpi")
    fun thermostatIt() = shoot("thermostat-it") { ThermostatScreen(repo.device("t")!!, repo.log.value, nav(), repo) }

    // Off, with the target being changed, on a small phone
    private fun thermostatOff() = repo.device("t")!!.let {
        it.copy(values = it.values + (ThermostatCommands.POWER to "off") + (ThermostatCommands.SET to "18.5") +
            (ThermostatCommands.RELAY to "off"))
    }

    @Test @Config(qualifiers = "it-w360dp-h800dp-xhdpi")
    fun thermostatOffChangedIt() = shoot("thermostat-off-changed-it", clickDescription = "Alza") {
        ThermostatScreen(thermostatOff(), emptyList(), nav(), repo)
    }

    @Test @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun thermostatOffChanged() = shoot("thermostat-off-changed", clickDescription = "Raise") {
        ThermostatScreen(thermostatOff(), emptyList(), nav(), repo)
    }

    @Test @Config(qualifiers = "it-w360dp-h800dp-xhdpi")
    fun thermostatIdleIt() = shoot("thermostat-idle-it") {
        ThermostatScreen(repo.device("t")!!.let { it.copy(values = it.values + (ThermostatCommands.RELAY to "off")) },
            emptyList(), nav(), repo)
    }

    @Test @Config(qualifiers = "it-w360dp-h800dp-xhdpi")
    fun thermostatOffIt() = shoot("thermostat-off-it") { ThermostatScreen(thermostatOff(), emptyList(), nav(), repo) }

    @Test @Config(qualifiers = "it-w360dp-h800dp-xhdpi")
    fun thermostatOnChangedIt() = shoot("thermostat-on-changed-it", clickDescription = "Abbassa") {
        ThermostatScreen(repo.device("t")!!, emptyList(), nav(), repo)
    }

    @Test @Config(qualifiers = "it-w360dp-h800dp-xhdpi")
    fun thermostatUnknownIt() = shoot("thermostat-unknown-it") {
        ThermostatScreen(repo.device("t")!!.let { it.copy(values = it.values - ThermostatCommands.SET) }, emptyList(), nav(), repo)
    }

    @Test fun alarmSettings() = shoot("alarm-settings", click = "Siren") {
        DeviceSettingsScreen(repo.device("a")!!, repo.log.value, nav(), repo)
    }

    @Test @Config(qualifiers = "it-w411dp-h891dp-xhdpi")
    fun thermostatSettingsIt() = shoot("thermostat-settings-it", click = "Riduzione notturna") {
        DeviceSettingsScreen(repo.device("t")!!, repo.log.value, nav(), repo)
    }

    @Test fun edit() = shoot("edit") { EditDeviceScreen(repo.device("t"), null, nav(), repo, perms) }

    @Test fun messages() = shoot("messages") { MessagesScreen(repo.device("t")!!, repo.log.value, nav(), repo) }

    @Test fun alarmMessages() = shoot("alarm-messages") { MessagesScreen(repo.device("a")!!, repo.log.value, nav(), repo) }

    @Test fun addDialog() = shoot("add-dialog", dark = true, click = "Add device") {
        HomeScreen(repo.devices.value, repo.log.value, nav(), perms, repo)
    }

    @Test fun editNew() = shoot("edit-new") { EditDeviceScreen(null, DeviceType.THERMOSTAT, nav(), repo, perms) }

    @Test @Config(qualifiers = "it-w411dp-h891dp-xhdpi")
    fun homeIt() = shoot("home-it") { HomeScreen(repo.devices.value, repo.log.value, nav(), perms, repo) }

    @Test @Config(qualifiers = "it-w411dp-h891dp-xhdpi")
    fun alarmIt() = shoot("alarm-it") { AlarmScreen(repo.device("a")!!, repo.log.value, nav(), repo) }

    @Test @Config(qualifiers = "it-w411dp-h891dp-xhdpi")
    fun alarmMessagesIt() = shoot("alarm-messages-it") { MessagesScreen(repo.device("a")!!, repo.log.value, nav(), repo) }

    @Test @Config(qualifiers = "it-w411dp-h891dp-xhdpi")
    fun alarmDarkIt() = shoot("alarm-dark-it", dark = true) { AlarmScreen(repo.device("a")!!, repo.log.value, nav(), repo) }

    @Test fun thermostatSettings() = shoot("thermostat-settings", click = "Night setback") {
        DeviceSettingsScreen(repo.device("t")!!, repo.log.value, nav(), repo)
    }

    @Test fun homeDark() = shoot("home-dark", dark = true) { HomeScreen(repo.devices.value, repo.log.value, nav(), perms, repo) }

    /** A form with an edit: Undo, Read and Send in Italian (the longest labels). */
    @Test @Config(qualifiers = "it-w411dp-h1800dp-xhdpi")
    fun zonesEditedIt() = shoot("zones-edited-it", click = "Nomi delle zone", then = {
        compose.onNodeWithText("Zona 2").performTextInput("Cucina")
    }) {
        val d = repo.device("a")!!
        DeviceSettingsScreen(d.copy(values = d.values + ("zone1" to "Porta principale")), repo.log.value, nav(), repo)
    }

    @Test fun lock() = shoot("lock") { LockScreen("Keyfob is locked", { false }, onBiometric = {}, submitLabel = "Unlock") }

    @Test fun appSettings() = shoot("app-settings") {
        AppSettingsScreen(AppSettings(RuntimeEnvironment.getApplication()), repo, nav())
    }
}
