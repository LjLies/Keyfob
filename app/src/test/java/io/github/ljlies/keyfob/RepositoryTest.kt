// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.keyfob

import io.github.ljlies.keyfob.data.Repository
import io.github.ljlies.keyfob.driver.AlarmCommands
import io.github.ljlies.keyfob.driver.ChuangoG5
import io.github.ljlies.keyfob.driver.ThermostatCommands
import io.github.ljlies.keyfob.driver.VemerThermoGsm
import io.github.ljlies.keyfob.model.Device
import io.github.ljlies.keyfob.model.DeviceType
import io.github.ljlies.keyfob.model.LogEntry
import io.github.ljlies.keyfob.model.SendStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private val sent = mutableListOf<LogEntry>()
    private val events = mutableListOf<String>()
    private var now = 1_000_000L

    private fun repo() = Repository(tmp.root, { _, e -> sent += e }, object : Repository.Listener {
        override fun event(device: Device, entry: LogEntry) { events += entry.text }
    }, clock = { now })

    private val alarm = Device("a", DeviceType.ALARM, ChuangoG5.id, "Casa", "+39 333 1111111")
    private val thermo = Device("t", DeviceType.THERMOSTAT, VemerThermoGsm.id, "Termo", "3332222222", pin = "1234")

    @Test
    fun replyUpdatesStateAndIsMatched() {
        val r = repo()
        r.saveDevice(alarm)
        r.command("a", AlarmCommands.ARM)
        assertEquals("1", sent.single().text)
        r.onSendStatus(sent.single().id, SendStatus.SENT)
        now += 20_000
        assertTrue(r.onSmsReceived("00393331111111", "System armed."))
        assertEquals(AlarmCommands.ARMED, r.device("a")!!.values[AlarmCommands.STATE])
        assertTrue(r.log.value.first { !it.incoming }.replied)
        assertTrue(events.isEmpty())
        // Messages from other numbers are not ours
        assertFalse(r.onSmsReceived("+39 333 9999999", "System armed."))
    }

    @Test
    fun unsolicitedMessageIsAnEvent() {
        val r = repo()
        r.saveDevice(alarm)
        r.onSmsReceived("3331111111", "Zone3 alarm")
        assertEquals(listOf("Zone3 alarm"), events)
        assertTrue(r.log.value.single().event)
    }

    @Test
    fun changeWaitsForTheTemplate() {
        val r = repo()
        r.saveDevice(alarm)
        val delays = ChuangoG5.groups.first { it.id == "delays" }
        assertTrue(r.writeGroup("a", delays, mapOf("entryDelay" to "30", "zoneDelay" to "")))
        // First the panel is asked for its form...
        assertEquals(listOf("11"), sent.map { it.text })
        now += 30_000
        r.onSmsReceived("3331111111", "Entry and exit delay time(0-300 sec.):\n0")
        // ...then the form is sent back, edited
        assertEquals("Entry and exit delay time(0-300 sec.):\n30", sent.last().text)
        val d = r.device("a")!!
        assertTrue(d.pendingWrites.isEmpty())
        assertEquals("30", d.values["entryDelay"])
        // The next change goes in one message
        sent.clear()
        r.writeGroup("a", delays, mapOf("entryDelay" to "45", "zoneDelay" to ""))
        assertEquals(listOf("Entry and exit delay time(0-300 sec.):\n45"), sent.map { it.text })
    }

    @Test
    fun repliesAreMatchedInOrder() {
        val r = repo()
        r.saveDevice(thermo)
        r.command("t", ThermostatCommands.SETPOINT, "21")
        r.command("t", ThermostatCommands.ON)
        assertEquals(listOf("1234 TSET 21.0", "1234 TERMO ACCESO"), sent.map { it.text })
        now += 10_000
        r.onSmsReceived("+393332222222", "TSET=21.0 °C (INVERNO)")
        r.onSmsReceived("+393332222222", "TERMO=ACCESO (SET=21.0 C, TINT=19.5 C, TEXT=4.0 C)")
        val d = r.device("t")!!
        assertEquals("21.0", d.values[ThermostatCommands.SET])
        assertEquals("on", d.values[ThermostatCommands.POWER])
        assertEquals("19.5", d.values[ThermostatCommands.INSIDE])
        assertTrue(r.log.value.filter { !it.incoming }.all { it.replied })
        assertTrue(events.isEmpty())
    }

    @Test
    fun passwordChangeUpdatesTheStoredCode() {
        val r = repo()
        r.saveDevice(thermo)
        r.writeGroup("t", VemerThermoGsm.groups.first { it.id == "password" }, mapOf("newPassword" to "4321"))
        assertEquals("1234 PASSWORD 4321", sent.single().text)
        r.onSmsReceived("3332222222", "PASSWORD=4321")
        assertEquals("4321", r.device("t")!!.pin)
        r.command("t", ThermostatCommands.INFO)
        assertEquals("4321 TERMO INFO TSET NOTTE", sent.last().text)
    }

    @Test
    fun savedAndLoaded() {
        val r = repo()
        r.saveDevice(thermo)
        r.command("t", ThermostatCommands.INFO)
        r.flush()
        val again = repo()
        assertEquals(thermo, again.device("t"))
        assertEquals(1, again.log.value.size)
        // Export and import, without codes
        val json = r.exportJson(withCodes = false)
        r.deleteDevice("t")
        assertEquals(1, r.importJson(json))
        assertEquals("", r.device("t")!!.pin)
    }

    @Test
    fun infoAndTargetAsTwoRepliesAreNoAlert() {
        val r = repo()
        r.saveDevice(thermo)
        r.command("t", ThermostatCommands.INFO)
        r.onSmsReceived("3332222222", "INT=9.7 C (REG) CONTATTO=APERTO TERMO=SPENTO(RISC) ANTIGELO=5.2 C  RELE=SPENTO ALIM=SI GSM=80% NSIM=3331234567 06/12/2026 23:27:51")
        r.onSmsReceived("3332222222", "TSET=18.5 C")
        val d = r.device("t")!!
        assertEquals("off", d.values[ThermostatCommands.POWER])
        assertEquals("18.5", d.values[ThermostatCommands.SET])
        assertTrue(events.isEmpty())
    }

    @Test
    fun italianStatusInTwoMessagesIsNoAlert() {
        val r = repo()
        r.saveDevice(alarm)
        r.command("a", AlarmCommands.STATUS)
        now += 10_000
        r.onSmsReceived("3331111111", "Sistema disattivato.")
        r.onSmsReceived("3331111111", "Ritardo entrata e uscita: 0sec\nRitardo singola zona: 8sec\nVolume sirena: 2\nDurata suono sirena: 9min\nDisattiva password: 1234")
        assertTrue(events.isEmpty())
        assertEquals(AlarmCommands.DISARMED, r.device("a")!!.values[AlarmCommands.STATE])
        assertEquals("8", r.device("a")!!.values["zoneDelay"])
        // The reply remembers what it answered, for the message log
        assertEquals(listOf("00", "00"), r.log.value.filter { it.incoming }.map { it.command })
    }

    @Test
    fun thermostatLanguageIsLearned() {
        val r = repo()
        r.saveDevice(thermo)
        r.command("t", ThermostatCommands.INFO)
        r.onSmsReceived("3332222222", "INT=20.1°C (REG)\nPOWER=YES\nGSM=100%")
        r.command("t", ThermostatCommands.ON)
        assertEquals("1234 TERMO ON", sent.last().text)
    }

    @Test
    fun zoneReplyWithFullWidthColon() {
        val r = repo()
        r.saveDevice(alarm.copy(model = io.github.ljlies.keyfob.driver.EminentEM8610.id))
        r.readGroup("a", io.github.ljlies.keyfob.driver.EminentEM8610.groups.first { it.id == "zones" }.let { g ->
            io.github.ljlies.keyfob.driver.SettingGroup(g.id, g.title, g.summary, g.fields.take(1)) })
        now += 20_000
        r.onSmsReceived("3331111111", "Nome zona 1\uFF1A\nPorta uno")
        assertTrue(events.isEmpty())
        assertEquals("Porta uno", r.device("a")!!.values["zone1"])
    }

    @Test
    fun readAgain() {
        val r = repo()
        r.saveDevice(alarm)
        r.command("a", AlarmCommands.STATUS)
        // As an older version stored it: an alert
        r.onSmsReceived("3331111111", "Sistema disattivato.")
        val reply = r.log.value.first { it.incoming }
        assertTrue(r.reinterpret(reply.id))
        assertFalse(r.log.value.first { it.id == reply.id }.event)
    }
}
