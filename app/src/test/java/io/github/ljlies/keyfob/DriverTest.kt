// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.keyfob

import io.github.ljlies.keyfob.driver.AlarmCommands
import io.github.ljlies.keyfob.driver.ChuangoG5
import io.github.ljlies.keyfob.driver.EminentEM8610
import io.github.ljlies.keyfob.driver.Template
import io.github.ljlies.keyfob.driver.ThermostatCommands
import io.github.ljlies.keyfob.driver.VemerThermoGsm
import io.github.ljlies.keyfob.model.Device
import io.github.ljlies.keyfob.model.DeviceType
import io.github.ljlies.keyfob.model.Phone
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
        assertEquals("Zone4 name: Zone 1 alarm", ChuangoG5.templateFor(d, "94"))
        val zones = ChuangoG5.groups.first { it.id == "zones" }
        val plan = ChuangoG5.write(d, zones, mapOf("zone4" to "Garage"))
        assertEquals(listOf("Zone4 name: Garage"), plan.send.map { it.text })
    }

    @Test
    fun vemerCommandsCarryThePassword() {
        assertEquals("1234 TERMO INFO TSET", VemerThermoGsm.command(thermo, ThermostatCommands.INFO)!!.text)
        assertEquals("1234 TSET 20.5", VemerThermoGsm.command(thermo, ThermostatCommands.SETPOINT, "20.5")!!.text)
        assertEquals("TERMO ACCESO", VemerThermoGsm.command(thermo.copy(pin = ""), ThermostatCommands.ON)!!.text)
        assertEquals("TERMO SPENTO TSET 19.5", VemerThermoGsm.command(thermo.copy(pin = ""), ThermostatCommands.OFF, "19.5")!!.text)
        assertEquals("TERMO SPENTO", VemerThermoGsm.command(thermo.copy(pin = ""), ThermostatCommands.OFF)!!.text)
        // Turning on sends the known target with it
        val withTarget = thermo.copy(pin = "", values = mapOf(ThermostatCommands.SET to "20.5"))
        assertEquals("TERMO ACCESO 20.5", VemerThermoGsm.command(withTarget, ThermostatCommands.ON)!!.text)
        assertEquals("TERMO ON 20.5", VemerThermoGsm.command(
            withTarget.copy(values = withTarget.values + (VemerThermoGsm.LANGUAGE to "en")), ThermostatCommands.ON)!!.text)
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
    fun vemerInfoFromARealThermostat() {
        // An Italian Thermo GSM, switched off, asked "TERMO INFO TSET" (SIM number changed)
        val info = "INT=9.7 C (REG) CONTATTO=APERTO TERMO=SPENTO(RISC) ANTIGELO=5.2 C  RELE=SPENTO ALIM=SI " +
            "GSM=80% NSIM=3331234567 06/12/2026 23:27:51"
        for (text in listOf(info, info.replace("  ", "\n").replace(" ", "\n"), "$info TSET=18.5 C")) {
            val r = VemerThermoGsm.interpret(thermo, text, ThermostatCommands.INFO)
            assertTrue(r.matched)
            assertEquals("9.7", r.values[ThermostatCommands.INSIDE])
            assertEquals("open", r.values[ThermostatCommands.CONTACT])
            assertEquals("off", r.values[ThermostatCommands.POWER])
            assertEquals("heat", r.values[ThermostatCommands.MODE])
            assertEquals("on", r.values[VemerThermoGsm.FROST])
            assertEquals("5.2", r.values[VemerThermoGsm.FROST_TEMP])
            assertEquals("off", r.values[ThermostatCommands.RELAY])
            assertEquals("yes", r.values[ThermostatCommands.MAINS])
            assertEquals("80", r.values[ThermostatCommands.SIGNAL])
            assertEquals("3331234567", r.values[VemerThermoGsm.SIM])
            assertEquals("06/12/2026 23:27:51", r.values[ThermostatCommands.CLOCK])
            assertEquals("it", r.values[VemerThermoGsm.LANGUAGE])
            assertTrue(Device.STATUS in r.refreshed)
        }
        // As it really comes, the target stuck to the time
        val both = VemerThermoGsm.interpret(thermo, "${info}TSET=18.5 C ", ThermostatCommands.INFO)
        assertEquals("18.5", both.values[ThermostatCommands.SET])
        assertEquals("06/12/2026 23:27:51", both.values[ThermostatCommands.CLOCK])
        assertEquals("18.5", VemerThermoGsm.interpret(thermo, "$info TSET=18.5 C", ThermostatCommands.INFO).values[ThermostatCommands.SET])
        // Switched on, the info has the target, and the state isn't ACCESO
        val on = VemerThermoGsm.interpret(thermo,
            "INT=19.8 C (REG) EXT=80.0 C  TERMO=MANUALE(RISC) TSET=20.0 C  RELE=ACCESO ALIM=SI GSM=40% " +
                "NSIM=3331234567 26/12/2023 23:08:11", ThermostatCommands.INFO)
        assertEquals("on", on.values[ThermostatCommands.POWER])
        assertEquals("heat", on.values[ThermostatCommands.MODE])
        assertEquals("20.0", on.values[ThermostatCommands.SET])
        assertEquals("80.0", on.values[ThermostatCommands.OUTSIDE])
        assertEquals("on", on.values[ThermostatCommands.RELAY])
        // Turned on with a target: "TERMO ACCESO 21.0"
        val onAt = VemerThermoGsm.interpret(thermo, "TERMO=ACCESO\n(TSET=21.0 C INT=11.5 C )", ThermostatCommands.ON)
        assertTrue(onAt.matched)
        assertEquals("on", onAt.values[ThermostatCommands.POWER])
        assertEquals("21.0", onAt.values[ThermostatCommands.SET])
        assertEquals("11.5", onAt.values[ThermostatCommands.INSIDE])
        // Night setback stuck to the time, as Vemer's app reads it
        val night = VemerThermoGsm.interpret(thermo,
            "INT=19.8 C (REG) CONTATTO=CHIUSO TERMO=MANUALE(RISC) TSET=20.0 C  RELE=ACCESO ALIM=SI GSM=40% " +
                "NSIM=3331234567 26/12/2023 23:08:11NOTTE=ON (-3.0 C INI 22:10 END 6:30)", ThermostatCommands.INFO)
        assertEquals("on", night.values[ThermostatCommands.NIGHT])
        assertEquals("3.0", night.values[VemerThermoGsm.NIGHT_DELTA])
        assertEquals("22:10", night.values[VemerThermoGsm.NIGHT_START])
        assertEquals("06:30", night.values[VemerThermoGsm.NIGHT_END])
        assertEquals("26/12/2023 23:08:11", night.values[ThermostatCommands.CLOCK])
        // Turned on in summer
        val summer = VemerThermoGsm.interpret(thermo, "TERMO=ACCESO (TSET ESTIVO=24.0 C INT=26.5 C)", ThermostatCommands.ON)
        assertEquals("24.0", summer.values[ThermostatCommands.SET])
        assertEquals("cool", summer.values[ThermostatCommands.MODE])
        // Turning on and off tell the relay only by the temperatures
        val offNow = VemerThermoGsm.interpret(thermo, "TERMO=SPENTO (ANTIGELO=5.2 C INT=8.9 C )", ThermostatCommands.OFF)
        assertEquals("off", offNow.values[ThermostatCommands.RELAY])
        assertEquals("on", onAt.values[ThermostatCommands.RELAY])
        assertEquals("off", VemerThermoGsm.interpret(thermo, "TERMO=ACCESO\n(TSET=18.0 C INT=19.5 C )", ThermostatCommands.ON)
            .values[ThermostatCommands.RELAY])
        // Night setback: off in the info when it isn't there, and NOTTE alone gives it all
        assertEquals("off", VemerThermoGsm.interpret(thermo, info, ThermostatCommands.INFO).values[ThermostatCommands.NIGHT])
        val nightRead = VemerThermoGsm.interpret(thermo, "NOTTE=OFF (-1.0 C INI 00:00 END 07:10)", "readNight")
        assertTrue(nightRead.matched)
        assertEquals("off", nightRead.values[ThermostatCommands.NIGHT])
        assertEquals("1.0", nightRead.values[VemerThermoGsm.NIGHT_DELTA])
        assertEquals("00:00", nightRead.values[VemerThermoGsm.NIGHT_START])
        assertEquals("07:10", nightRead.values[VemerThermoGsm.NIGHT_END])
        // Heating/cooling replies aren't the power state
        assertEquals(null, VemerThermoGsm.interpret(thermo, "TERMO=RISCALDAMENTO", ThermostatCommands.HEAT).values[ThermostatCommands.POWER])
        assertEquals("18.5", VemerThermoGsm.interpret(thermo, "TSET=18.5 C", ThermostatCommands.INFO).values[ThermostatCommands.SET])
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

    @Test
    fun g5ItalianReplies() {
        // As sent by a real panel set to Italian
        assertEquals(AlarmCommands.ARMED, ChuangoG5.interpret(g5, "Sistema attivato.", "1").values[AlarmCommands.STATE])
        assertEquals(AlarmCommands.DISARMED, ChuangoG5.interpret(g5, "Sistema disattivato.", "0").values[AlarmCommands.STATE])
        // The status can come as two messages: the state, then the settings
        val first = ChuangoG5.interpret(g5, "Sistema disattivato.", "00")
        assertTrue(first.matched)
        assertEquals(AlarmCommands.DISARMED, first.values[AlarmCommands.STATE])
        val second = ChuangoG5.interpret(g5,
            "Ritardo entrata e uscita: 0sec\nRitardo singola zona: 8sec\nVolume sirena: 2\nDurata suono sirena: 9min\nDisattiva password: 1234", null)
        assertFalse(second.event)
        assertEquals("0", second.values["entryDelay"])
        assertEquals("8", second.values["zoneDelay"])
        assertEquals("2", second.values["sirenVolume"])
        assertEquals("9", second.values["sirenTime"])
        assertEquals("1234", second.values["password"])
        // Or as one
        val whole = ChuangoG5.interpret(g5,
            "Sistema attivato.\nRitardo entrata e uscita: 0sec\nRitardo singola zona: 8sec\nVolume sirena: 2\nDurata suono sirena: 9min", "00")
        assertEquals(AlarmCommands.ARMED, whole.values[AlarmCommands.STATE])
        assertEquals("8", whole.values["zoneDelay"])
    }

    @Test
    fun logLabels() {
        assertEquals(R.string.alarm_arm, ChuangoG5.label("1")!!.res)
        assertEquals(io.github.ljlies.keyfob.driver.CommandLabel.Kind.READ, ChuangoG5.label("11")!!.kind)
        assertEquals(R.string.g5_delays, ChuangoG5.label("set14")!!.res)
        assertEquals(R.string.g5_zones, ChuangoG5.label("94")!!.res)
        assertEquals(R.string.vemer_recipients, VemerThermoGsm.label("readRcptExt")!!.res)
        assertEquals(R.string.thermo_target, VemerThermoGsm.label(ThermostatCommands.SETPOINT)!!.res)
    }

    @Test
    fun vemerEnglish() {
        val en = thermo.copy(values = mapOf(VemerThermoGsm.LANGUAGE to "en"))
        assertEquals("1234 TERMO ON", VemerThermoGsm.command(en, ThermostatCommands.ON)!!.text)
        assertEquals("1234 TERMO COOLING", VemerThermoGsm.command(en, ThermostatCommands.COOL)!!.text)
        assertEquals("1234 NIGHT OFF", VemerThermoGsm.command(en, ThermostatCommands.NIGHT_OFF)!!.text)
        assertEquals("1234 CLOCK", VemerThermoGsm.command(en, "clock")!!.text)
        val recipients = VemerThermoGsm.groups.first { it.id == "recipients" }
        assertEquals(listOf("1234 SEND ALARM EXTERNAL 1 3"),
            VemerThermoGsm.write(en, recipients, mapOf("rcptExt" to "3,1")).send.map { it.text })
        val contact = VemerThermoGsm.groups.first { it.id == "contact" }
        assertEquals(listOf("1234 SET ALARM CONTACT OPEN 10"),
            VemerThermoGsm.write(en, contact, mapOf("contactState" to "open", "contactDelay" to "10")).send.map { it.text })
        val book = VemerThermoGsm.groups.first { it.id == "phonebook" }
        assertEquals(listOf("1234 PHONEBOOK 2 EMPTY"),
            VemerThermoGsm.write(en.copy(values = en.values + ("ph2" to "333")), book, mapOf("ph2" to "")).send.map { it.text })

        // Replies, as in the English manual
        val on = VemerThermoGsm.interpret(thermo, "TERMO=\"ON\" (SET=20.0 C, TINT=18.9 C, TEXT=5.0 C)", ThermostatCommands.ON)
        assertTrue(on.matched)
        assertEquals("on", on.values[ThermostatCommands.POWER])
        assertEquals("en", on.values[VemerThermoGsm.LANGUAGE])
        val off = VemerThermoGsm.interpret(thermo, "TERMO=OFF (ANTIFREEZE=DISABLED)", ThermostatCommands.OFF)
        assertEquals("off", off.values[ThermostatCommands.POWER])
        assertEquals("off", off.values[VemerThermoGsm.FROST])
        assertEquals("cool", VemerThermoGsm.interpret(thermo, "TERMO=COOLING", ThermostatCommands.COOL).values[ThermostatCommands.MODE])
        assertEquals("cool", VemerThermoGsm.interpret(thermo, "TSET=18.0 °C (SUMMER)", ThermostatCommands.SETPOINT).values[ThermostatCommands.MODE])
        val info = VemerThermoGsm.interpret(thermo, "INT=20.1°C (REG)\nCONTACT OPEN\nPOWER=YES\nGSM=100%\nN SIM=3331234567\n01.07.10\n14:55:23", ThermostatCommands.INFO)
        assertEquals("open", info.values[ThermostatCommands.CONTACT])
        assertEquals("yes", info.values[ThermostatCommands.MAINS])
        assertEquals("en", info.values[VemerThermoGsm.LANGUAGE])
        val night = VemerThermoGsm.interpret(thermo, "NIGHT=ON (-3C INI 22:10 END 6:30)", "night")
        assertEquals("22:10", night.values[VemerThermoGsm.NIGHT_START])
        val rc = VemerThermoGsm.interpret(thermo, "EXTERNAL ALARM=1, 3, 4", "readRcptExt")
        assertFalse(rc.event)
        assertEquals("1,3,4", rc.values["rcptExt"])
        assertEquals("", VemerThermoGsm.interpret(thermo, "PHONEBOOK 1= 2221234567 2=EMPTY 3=EMPTY\n4=EMPTY 5= 3001234567", "readPhonebook").values["ph2"])
        val cut = VemerThermoGsm.interpret(thermo, "POWER ALARM=INTERRUPTED (01/07/14 14:31)", null)
        assertTrue(cut.event)
        assertEquals("no", cut.values[ThermostatCommands.MAINS])
        assertEquals("yes", VemerThermoGsm.interpret(thermo, "END POWER ALARM=RESTORE (01/07/14 15:00)", null).values[ThermostatCommands.MAINS])
        assertEquals("3331234567", VemerThermoGsm.interpret(thermo, "TERMO NUMBER 3331234567", "sim").values[VemerThermoGsm.SIM])
    }

    @Test
    fun em8610() {
        val em = g5.copy(model = EminentEM8610.id)
        // Each RFID tag's name is its own message ("101"…"104")
        val rfid = EminentEM8610.groups.first { it.id == "rfid" }
        assertEquals(listOf("7", "101", "102", "103", "104"), EminentEM8610.read(em, rfid).map { it.text })
        val r = EminentEM8610.interpret(em, "Modifica avviso SMS tag RFID:\n1.", "101")
        assertTrue(r.matched)
        val learned = em.copy(templates = mapOf(r.template!!))
        assertEquals(listOf("Modifica avviso SMS tag RFID:\n2.Jan"),
            EminentEM8610.write(learned, rfid, mapOf("rfid2" to "Jan")).send.map { it.text })
        // One zone at a time
        val zones = EminentEM8610.groups.first { it.id == "zones" }
        assertEquals("93", EminentEM8610.readField(em, zones, zones.fields[2])!!.text)
        assertEquals("7", EminentEM8610.readField(em, rfid, rfid.fields[0])!!.text)
        // Italian, from Eminent's manual
        val zone = EminentEM8610.interpret(em, "Nome zona 1: Allarme zona 1", "91")
        assertEquals("Allarme zona 1", zone.values["zone1"])
        assertEquals("Nome zona 4: Allarme zona 1", EminentEM8610.templateFor(em.copy(templates = mapOf(zone.template!!)), "94"))
        assertEquals(AlarmCommands.HOME_ARMED, EminentEM8610.interpret(em, "Sistema in modalità Home.", "2").values[AlarmCommands.STATE])
        assertTrue(EminentEM8610.interpret(em, "Modifica nome zona riuscita.", "set91").matched)
        assertTrue(EminentEM8610.interpret(em, "Sono state ripristinate le impostazioni predefinite del sistema.", "0000").matched)
        val status = EminentEM8610.interpret(em, "Sistema disattivato.\nRitardo ingresso e uscita: 0 sec\nRitardo singola zona: 30 sec\nVolume sirena: 2\nDurata suono sirena: 5 min\nPassword disattivazione: 1234", "00")
        assertEquals("0", status.values["entryDelay"])
        assertEquals("30", status.values["zoneDelay"])
        assertEquals("5", status.values["sirenTime"])
        assertEquals("1234", status.values["password"])
        assertTrue(EminentEM8610.interpret(em, "Batteria scarica", null).event)
        // Only English, Italian and Dutch
        val language = EminentEM8610.groups.first { it.id == "language" }.fields.single() as io.github.ljlies.keyfob.driver.ChoiceField
        assertEquals(setOf("0001", "0039", "0031"), language.options.map { it.value }.toSet())
    }

    @Test
    fun vemerTentativeReads() {
        val night = VemerThermoGsm.groups.first { it.id == "night" }
        assertEquals(listOf("1234 NOTTE"), VemerThermoGsm.read(thermo, night).map { it.text })
        val r = VemerThermoGsm.interpret(thermo, "NOTTE=OFF (-3C INI 22:10 END 6:30)", "readNight")
        assertTrue(r.matched)
        assertTrue("night" in r.refreshed)
        val mode = VemerThermoGsm.groups.first { it.id == "mode" }
        assertEquals(listOf("1234 TERMO RISCALDAMENTO"),
            VemerThermoGsm.write(thermo.copy(values = mapOf("mode" to "cool")), mode, mapOf("mode" to "heat")).send.map { it.text })
    }

    @Test
    fun em8610FullWidthColon() {
        // As a real EM8610 in Italian sends it: a full-width colon, and the name on its own line
        val em = g5.copy(model = EminentEM8610.id)
        val reply = "Nome zona 1\uFF1A\nPorta principale"
        val r = EminentEM8610.interpret(em, reply, "91")
        assertTrue(r.matched)
        assertFalse(r.event)
        assertEquals("Porta principale", r.values["zone1"])
        // Sent back as it came, with the new name (as typed by hand, this worked)
        val learned = em.copy(templates = mapOf(r.template!!), values = r.values)
        val zones = EminentEM8610.groups.first { it.id == "zones" }
        assertEquals(listOf("Nome zona 1\uFF1A\nPorta uno"),
            EminentEM8610.write(learned, zones, mapOf("zone1" to "Porta uno")).send.map { it.text })
        // Another zone's, made from it
        assertEquals(listOf("Nome zona 3\uFF1A\nGarage"),
            EminentEM8610.write(learned, zones, mapOf("zone1" to "Porta principale", "zone3" to "Garage")).send.map { it.text })
        // Not another zone's reply
        assertFalse(EminentEM8610.interpret(em, "Nome zona 2\uFF1A\nCucina", "91").matched)
        // Unasked (sent from another app): a zone name, not an alert
        val unasked = EminentEM8610.interpret(em, "Nome zona 1\uFF1A\nPorta uno", null)
        assertFalse(unasked.event)
        assertEquals("Porta uno", unasked.values["zone1"])
        // A change's confirmation doesn't answer a read
        assertFalse(EminentEM8610.interpret(em, "Modifica nome zona riuscita.", "91").matched)
        assertTrue(EminentEM8610.interpret(em, "Modifica nome zona riuscita.", "set91").matched)
        // Status lines with full-width colons
        val status = EminentEM8610.interpret(em, "Ritardo entrata e uscita\uFF1A 0sec\nRitardo singola zona\uFF1A 8sec\nVolume sirena\uFF1A 2\nDurata suono sirena\uFF1A 9min\nDisattiva password\uFF1A 1234", null)
        assertFalse(status.event)
        assertEquals("8", status.values["zoneDelay"])
    }

    @Test
    fun anyColonWillDo() {
        val em = g5.copy(model = EminentEM8610.id)
        // Unicode's colon lookalikes, and invisible characters around
        for (colon in listOf(":", "\uFF1A", "\uFE55", "\uFE13", "\u2236", "\uA789", "\u02D0")) {
            val r = EminentEM8610.interpret(em, "\uFEFFNome zona 1$colon\r\nPorta uno\u200B", "91")
            assertTrue("U+%04X".format(colon[0].code), r.matched)
            assertEquals("Porta uno", r.values["zone1"])
            assertEquals("Nome zona 1$colon\nPorta due",
                EminentEM8610.write(em.copy(templates = mapOf(r.template!!), values = r.values),
                    EminentEM8610.groups.first { it.id == "zones" }, mapOf("zone1" to "Porta due")).send.single().text)
        }
        // An alarm from a zone with its default name stays an alarm
        assertTrue(EminentEM8610.interpret(em, "Allarme zona 1", null).event)
        assertTrue(EminentEM8610.interpret(em, "Allarme zona 1", "91").let { !it.matched })
    }
}
