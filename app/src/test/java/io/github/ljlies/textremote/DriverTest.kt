// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote

import io.github.ljlies.textremote.driver.AlarmCommands
import io.github.ljlies.textremote.driver.ChuangoG5
import io.github.ljlies.textremote.driver.Template
import io.github.ljlies.textremote.driver.ThermostatCommands
import io.github.ljlies.textremote.driver.VemerThermoGsm
import io.github.ljlies.textremote.model.Device
import io.github.ljlies.textremote.model.DeviceType
import io.github.ljlies.textremote.model.Phone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Replies as printed in the devices' manuals. */
class DriverTest {
    private val g5 = Device("a", DeviceType.ALARM, ChuangoG5.id, "Casa", "+39 333 0000000")
    private val thermo = Device("t", DeviceType.THERMOSTAT, VemerThermoGsm.id, "Termo", "3331234567", pin = "1234")

    @Test
    fun phoneNumbersMatchWithOrWithoutPrefix() {
        assertTrue(Phone.same("+39 333 1234567", "3331234567"))
        assertTrue(Phone.same("0039 333-123-4567", "+393331234567"))
        assertFalse(Phone.same("3331234567", "3331234568"))
        assertFalse(Phone.same("", "3331234567"))
    }

    @Test
    fun templateSlots() {
        assertEquals(listOf("0"), Template("Entry and exit delay time\n(0-300 sec.):\n0").slots.takeLast(1))
        val siren = Template("Siren volume(0 Mute,\n1 Low, 2 High):\n2\nSiren ringing time(1-9min):\n5")
        assertEquals(listOf("2", "5"), siren.slots)
        assertEquals("Siren volume(0 Mute,\n1 Low, 2 High):\n0\nSiren ringing time(1-9min):\n3", siren.fill(listOf("0", "3")))
        val tel = Template("TEL:\n1.\n2.\n3.\n4.\n5.")
        assertEquals(listOf("", "", "", "", ""), tel.slots)
        assertEquals("TEL:\n1.0031612\n2.\n3.\n4.\n5.", tel.fill(listOf("0031612", "", "", "", "")))
        val zone = Template("Zone1 name: Zone 1 alarm")
        assertEquals(listOf("Zone 1 alarm"), zone.slots)
        assertEquals("Zone1 name: Entrance door sensor", zone.fill(listOf("Entrance door sensor")))
        // A label with its value missing
        assertEquals(listOf(""), Template("Disarm password(4-6 digits):\n").slots.takeLast(1))
    }

    @Test
    fun g5Status() {
        val r = ChuangoG5.interpret(g5, "System armed\nEntry and exit delay time: 0sec\nSingle zone delay time: 30sec\nSiren volume: 2\nSiren ringing time: 5min\nDisarm password: 1234", "00")
        assertTrue(r.matched)
        assertEquals(AlarmCommands.ARMED, r.values[AlarmCommands.STATE])
        assertEquals("0", r.values["entryDelay"])
        assertEquals("30", r.values["zoneDelay"])
        assertEquals("2", r.values["sirenVolume"])
        assertEquals("5", r.values["sirenTime"])
        assertEquals("1234", r.values["password"])
    }

    @Test
    fun g5ArmReplies() {
        assertEquals(AlarmCommands.DISARMED, ChuangoG5.interpret(g5, "System disarmed.", "0").values[AlarmCommands.STATE])
        assertEquals(AlarmCommands.ARMED, ChuangoG5.interpret(g5, "System armed.", "1").values[AlarmCommands.STATE])
        assertEquals(AlarmCommands.HOME_ARMED, ChuangoG5.interpret(g5, "System in home mode.", "2").values[AlarmCommands.STATE])
        assertTrue(ChuangoG5.interpret(g5, "System armed.", "1").matched)
    }

    @Test
    fun g5AlarmIsAnEvent() {
        val r = ChuangoG5.interpret(g5, "Zone1 alarm", null)
        assertTrue(r.event)
        assertFalse(r.matched)
        // A zone named "Casa" (home in Italian) is still an alarm, not home mode
        assertTrue(ChuangoG5.interpret(g5, "Allarme Casa", null).event)
    }

    @Test
    fun g5ReadAndWriteWithTemplate() {
        val r = ChuangoG5.interpret(g5, "Entry and exit delay time(0-300 sec.):\n0", "11")
        assertTrue(r.matched)
        assertEquals("0", r.values["entryDelay"])
        val learned = g5.copy(values = r.values, templates = mapOf(r.template!!))
        val delays = ChuangoG5.groups.first { it.id == "delays" }
        val plan = ChuangoG5.write(learned, delays, mapOf("entryDelay" to "30", "zoneDelay" to ""))
        assertEquals(listOf("Entry and exit delay time(0-300 sec.):\n30"), plan.send.map { it.text })
        assertTrue(plan.fetch.isEmpty())
        // Without a template the panel is asked for it first
        val fresh = ChuangoG5.write(g5, delays, mapOf("entryDelay" to "30", "zoneDelay" to ""))
        assertTrue(fresh.send.isEmpty())
        assertEquals(setOf("11"), fresh.fetch.keys)
        assertEquals("Entry and exit delay time(0-300 sec.):\n30",
            ChuangoG5.complete(g5, "11", fresh.fetch.getValue("11"), "Entry and exit delay time(0-300 sec.):\n0")!!.text)
        assertTrue(ChuangoG5.interpret(learned, "Set delay time successfully.", "set11").matched)
    }

    @Test
    fun g5ZoneTemplateFromAnotherZone() {
        val d = g5.copy(templates = mapOf("91" to "Zone1 name: Zone 1 alarm"))
        assertEquals("Zone4 name:", ChuangoG5.templateFor(d, "94"))
        val zones = ChuangoG5.groups.first { it.id == "zones" }
        val plan = ChuangoG5.write(d, zones, mapOf("zone4" to "Garage"))
        assertEquals(listOf("Zone4 name: Garage"), plan.send.map { it.text })
    }

    @Test
    fun vemerCommandsCarryThePassword() {
        assertEquals("1234 TERMO INFO", VemerThermoGsm.command(thermo, ThermostatCommands.INFO)!!.text)
        assertEquals("1234 TSET 20.5", VemerThermoGsm.command(thermo, ThermostatCommands.SETPOINT, "20.5")!!.text)
        assertEquals("TERMO ACCESO", VemerThermoGsm.command(thermo.copy(pin = ""), ThermostatCommands.ON)!!.text)
    }

    @Test
    fun vemerStatus() {
        val r = VemerThermoGsm.interpret(thermo, "TERMO=ACCESO (SET=20.0 C, TINT=18.9 C, TEXT=5.0 C)", ThermostatCommands.ON)
        assertTrue(r.matched)
        assertEquals("on", r.values[ThermostatCommands.POWER])
        assertEquals("20.0", r.values[ThermostatCommands.SET])
        assertEquals("18.9", r.values[ThermostatCommands.INSIDE])
        assertEquals("5.0", r.values[ThermostatCommands.OUTSIDE])
        val off = VemerThermoGsm.interpret(thermo, "TERMO=SPENTO (ANTIGELO=DISABILITATO)", ThermostatCommands.OFF)
        assertEquals("off", off.values[ThermostatCommands.POWER])
        assertEquals("off", off.values[VemerThermoGsm.FROST])
        val set = VemerThermoGsm.interpret(thermo, "TSET=18.0 °C (ESTATE)", ThermostatCommands.SETPOINT)
        assertEquals("18.0", set.values[ThermostatCommands.SET])
        assertEquals("cool", set.values[ThermostatCommands.MODE])
    }

    @Test
    fun vemerInfo() {
        val r = VemerThermoGsm.interpret(thermo,
            "INT=20.1°C (REG)\nCONTATTO=APERTO\nRELE=ACCESO (RISC)\nALIMENTAZIONE=SI\nGSM=100%\nN SIM=3331234567\n01.07.10\n14:55:23",
            ThermostatCommands.INFO)
        assertTrue(r.matched)
        assertEquals("20.1", r.values[ThermostatCommands.INSIDE])
        assertEquals("open", r.values[ThermostatCommands.CONTACT])
        assertEquals("on", r.values[ThermostatCommands.RELAY])
        assertEquals("heat", r.values[ThermostatCommands.MODE])
        assertEquals("yes", r.values[ThermostatCommands.MAINS])
        assertEquals("100", r.values[ThermostatCommands.SIGNAL])
        assertEquals("3331234567", r.values[VemerThermoGsm.SIM])
        assertEquals("01.07.10 14:55:23", r.values[ThermostatCommands.CLOCK])
        assertTrue(Device.STATUS in r.refreshed)
        val ext = VemerThermoGsm.interpret(thermo, "INT=20.1°C\nEXT=-10.3°C (REG)\nRELE=SPENTO\nGSM=80%", ThermostatCommands.INFO)
        assertEquals("-10.3", ext.values[ThermostatCommands.OUTSIDE])
    }

    @Test
    fun vemerNightAndFrost() {
        val n = VemerThermoGsm.interpret(thermo, "NOTTE=ON (-3C INI 22:10 END 6:30)", "night")
        assertEquals("on", n.values[ThermostatCommands.NIGHT])
        assertEquals("3.0", n.values[VemerThermoGsm.NIGHT_DELTA])
        assertEquals("22:10", n.values[VemerThermoGsm.NIGHT_START])
        assertEquals("06:30", n.values[VemerThermoGsm.NIGHT_END])
        val f = VemerThermoGsm.interpret(thermo, "T0 ANTIGELO=05.5 °C", "frost")
        assertEquals("on", f.values[VemerThermoGsm.FROST])
        assertEquals("5.5", f.values[VemerThermoGsm.FROST_TEMP])
        val night = VemerThermoGsm.groups.first { it.id == "night" }
        val plan = VemerThermoGsm.write(thermo, night, mapOf(
            ThermostatCommands.NIGHT to "on", VemerThermoGsm.NIGHT_DELTA to "3.0",
            VemerThermoGsm.NIGHT_START to "22:10", VemerThermoGsm.NIGHT_END to "06:30"))
        assertEquals(listOf("1234 NOTTE 3 22:10 06:30"), plan.send.map { it.text })
    }

    @Test
    fun vemerPhonebookAndRecipients() {
        val r = VemerThermoGsm.interpret(thermo, "RUBRICA 1= 2221234567 2=VUOTO 3=VUOTO\n4=VUOTO 5= 3001234567", "phonebook")
        assertEquals("2221234567", r.values["ph1"])
        assertEquals("", r.values["ph2"])
        assertEquals("3001234567", r.values["ph5"])
        val book = VemerThermoGsm.groups.first { it.id == "phonebook" }
        val plan = VemerThermoGsm.write(thermo.copy(values = r.values), book, r.values + ("ph2" to "+393921234567"))
        assertEquals(listOf("1234 RUBRICA 2 +393921234567"), plan.send.map { it.text })
        val rc = VemerThermoGsm.interpret(thermo, "ALLARME ESTERNO=1, 3, 4", "rcptExt")
        assertTrue(rc.matched)
        assertFalse(rc.event)
        assertEquals("1,3,4", rc.values["rcptExt"])
        val recipients = VemerThermoGsm.groups.first { it.id == "recipients" }
        assertEquals(listOf("1234 INVIO ALLARME ALIMENTAZIONE VUOTO"),
            VemerThermoGsm.write(thermo.copy(values = mapOf("rcptPower" to "1")), recipients, mapOf("rcptPower" to "")).send.map { it.text })
    }

    @Test
    fun vemerAlarmsAreEvents() {
        val r = VemerThermoGsm.interpret(thermo, "ALLARME ALIMENTAZIONE=INTERROTTA (01/07/14 14:31)", null)
        assertTrue(r.event)
        assertEquals("no", r.values[ThermostatCommands.MAINS])
        assertTrue(VemerThermoGsm.interpret(thermo, "FINE ALLARME ALIMENTAZIONE=RIPRISTINATA (01/07/14 15:00)", null).event)
        val err = VemerThermoGsm.interpret(thermo, "T0=NON MODIFICATA FUORI RANGE", "frost")
        assertTrue(err.error)
        assertNull(err.newPin)
    }

    @Test
    fun vemerPasswordChange() {
        val group = VemerThermoGsm.groups.first { it.id == "password" }
        val out = VemerThermoGsm.write(thermo, group, mapOf("newPassword" to "5678")).send.single()
        assertEquals("1234 PASSWORD 5678", out.text)
        assertEquals("5678", VemerThermoGsm.interpret(thermo, "PASSWORD=5678", out.command).newPin)
    }
}
