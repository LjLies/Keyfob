// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.driver

import io.github.ljlies.textremote.R
import io.github.ljlies.textremote.driver.ThermostatCommands.CLOCK
import io.github.ljlies.textremote.driver.ThermostatCommands.CONTACT
import io.github.ljlies.textremote.driver.ThermostatCommands.INSIDE
import io.github.ljlies.textremote.driver.ThermostatCommands.MAINS
import io.github.ljlies.textremote.driver.ThermostatCommands.MODE
import io.github.ljlies.textremote.driver.ThermostatCommands.NIGHT
import io.github.ljlies.textremote.driver.ThermostatCommands.OUTSIDE
import io.github.ljlies.textremote.driver.ThermostatCommands.POWER
import io.github.ljlies.textremote.driver.ThermostatCommands.RELAY
import io.github.ljlies.textremote.driver.ThermostatCommands.SET
import io.github.ljlies.textremote.driver.ThermostatCommands.SIGNAL
import io.github.ljlies.textremote.model.Device
import io.github.ljlies.textremote.model.DeviceType
import java.util.Locale

/**
 * Vemer Thermo GSM thermostat.
 *
 * Commands are words in the thermostat's language, set on the thermostat itself: these are the
 * Italian ones (as in its manual and Vemer's app). Each can start with the thermostat's 4-digit
 * password, which is required from numbers that aren't in its phonebook. Replies repeat the
 * command with "=" and the current state: "TERMO=ACCESO (SET=20.0 C, TINT=18.9 C, TEXT=5.0 C)".
 */
object VemerThermoGsm : Driver {
    override val id = "vemer_thermo_gsm"
    override val type = DeviceType.THERMOSTAT
    override val modelName = "Vemer Thermo GSM"
    override val pinLabel = R.string.vemer_pin
    override val pinHelp = R.string.vemer_pin_help
    override val setupNote = R.string.vemer_setup_note

    const val NIGHT_DELTA = "nightDelta"
    const val NIGHT_START = "nightStart"
    const val NIGHT_END = "nightEnd"
    const val FROST = "frost"
    const val FROST_TEMP = "frostTemp"
    const val SIM = "simNumber"

    private val CELSIUS = R.string.unit_celsius

    private val PROBES = listOf(Option("INT", R.string.vemer_probe_int), Option("EXT", R.string.vemer_probe_ext))
    private val SOURCES = listOf("MINIMA" to "rcptMin", "MASSIMA" to "rcptMax", "ESTERNO" to "rcptExt", "ALIMENTAZIONE" to "rcptPower")

    override val groups = listOf(
        SettingGroup("phonebook", R.string.vemer_phonebook, R.string.vemer_phonebook_summary,
            (1..5).map { PhoneField("ph$it", R.string.number_n) }),
        SettingGroup("night", R.string.vemer_night, R.string.vemer_night_summary, listOf(
            SwitchField(NIGHT, R.string.vemer_night_on),
            NumberField(NIGHT_DELTA, R.string.vemer_night_delta, 1.0, 5.0, 0.5, 1, CELSIUS),
            TimeField(NIGHT_START, R.string.vemer_night_start),
            TimeField(NIGHT_END, R.string.vemer_night_end),
        )),
        SettingGroup("frost", R.string.vemer_frost, R.string.vemer_frost_summary, listOf(
            SwitchField(FROST, R.string.vemer_frost_on),
            NumberField(FROST_TEMP, R.string.vemer_frost_temp, 1.0, 10.0, 0.5, 1, CELSIUS),
        )),
        SettingGroup("tempAlarms", R.string.vemer_temp_alarms, R.string.vemer_temp_alarms_summary, listOf(
            ChoiceField("minProbe", R.string.vemer_min_probe, PROBES),
            NumberField("minThreshold", R.string.vemer_min_threshold, -20.0, 50.0, 0.5, 1, CELSIUS),
            NumberField("minHyst", R.string.vemer_hysteresis, 0.5, 10.0, 0.5, 1, CELSIUS),
            NumberField("minDelay", R.string.vemer_alarm_delay, 0.0, 240.0, 5.0, unit = R.string.unit_minutes),
            ChoiceField("maxProbe", R.string.vemer_max_probe, PROBES),
            NumberField("maxThreshold", R.string.vemer_max_threshold, -20.0, 50.0, 0.5, 1, CELSIUS),
            NumberField("maxHyst", R.string.vemer_hysteresis, 0.5, 10.0, 0.5, 1, CELSIUS),
            NumberField("maxDelay", R.string.vemer_alarm_delay, 0.0, 240.0, 5.0, unit = R.string.unit_minutes),
        )),
        SettingGroup("contact", R.string.vemer_contact, R.string.vemer_contact_summary, listOf(
            ChoiceField("contactState", R.string.vemer_contact_state, listOf(
                Option("APERTO", R.string.vemer_contact_open), Option("CHIUSO", R.string.vemer_contact_closed),
            )),
            NumberField("contactDelay", R.string.vemer_contact_delay, 0.0, 600.0, 5.0, unit = R.string.unit_seconds),
            TextField("contactText", R.string.vemer_contact_text, maxLength = 24),
        )),
        SettingGroup("recipients", R.string.vemer_recipients, R.string.vemer_recipients_summary, listOf(
            SlotsField("rcptMin", R.string.vemer_rcpt_min, 5),
            SlotsField("rcptMax", R.string.vemer_rcpt_max, 5),
            SlotsField("rcptExt", R.string.vemer_rcpt_ext, 5),
            SlotsField("rcptPower", R.string.vemer_rcpt_power, 5),
        )),
        SettingGroup("forward", R.string.vemer_forward, R.string.vemer_forward_summary, listOf(
            ChoiceField("forward", R.string.vemer_forward_to,
                listOf(Option("NESSUNO", R.string.vemer_forward_none)) +
                    (1..5).map { Option("$it", R.string.vemer_forward_n, it) }),
        )),
        SettingGroup("sim", R.string.vemer_sim, R.string.vemer_sim_summary,
            listOf(PhoneField(SIM, R.string.vemer_sim_number))),
        SettingGroup("password", R.string.vemer_password, R.string.vemer_password_summary,
            listOf(TextField("newPassword", R.string.vemer_password_new, maxLength = 4, minLength = 4, digits = true, secret = true)),
            confirm = true),
    )

    override val maintenance = listOf(
        MaintenanceAction("clock", R.string.vemer_clock, R.string.vemer_clock_desc),
    )

    private val COMMANDS = mapOf(
        ThermostatCommands.INFO to "TERMO INFO",
        ThermostatCommands.ON to "TERMO ACCESO",
        ThermostatCommands.OFF to "TERMO SPENTO",
        ThermostatCommands.HEAT to "TERMO RISCALDAMENTO",
        ThermostatCommands.COOL to "TERMO CONDIZIONAMENTO",
        ThermostatCommands.NIGHT_ON to "NOTTE ON",
        ThermostatCommands.NIGHT_OFF to "NOTTE OFF",
        "clock" to "OROLOGIO",
    )

    override fun supports(key: String) = key in COMMANDS || key == ThermostatCommands.SETPOINT

    private fun out(device: Device, text: String, command: String) =
        Outgoing(if (device.pin.isNotBlank()) "${device.pin.trim()} $text" else text, command)

    override fun command(device: Device, key: String, arg: String?): Outgoing? {
        if (key == ThermostatCommands.SETPOINT) {
            val t = arg?.toDoubleOrNull() ?: return null
            return out(device, "TSET ${decimal(t.coerceIn(2.0, 50.0))}", key)
        }
        return COMMANDS[key]?.let { out(device, it, key) }
    }

    override fun read(device: Device, group: SettingGroup): List<Outgoing> = when (group.id) {
        "phonebook" -> listOf(out(device, "RUBRICA", "phonebook"))
        "tempAlarms" -> listOf(
            out(device, "IMPOSTA ALLARME MINIMA", "readMin"),
            out(device, "IMPOSTA ALLARME MASSIMA", "readMax"),
        )
        "contact" -> listOf(out(device, "IMPOSTA ALLARME CONTATTO", "readContact"))
        "recipients" -> SOURCES.map { (word, key) -> out(device, "INVIO ALLARME $word", key) }
        // Reported by the info message
        "sim" -> listOf(out(device, "TERMO INFO", ThermostatCommands.INFO))
        // No command reads these: they're known from what was sent, and from replies that
        // mention them
        else -> emptyList()
    }

    override fun write(device: Device, group: SettingGroup, values: Map<String, String>): WritePlan {
        fun changed(vararg keys: String) = keys.any { (values[it] ?: "") != (device.values[it] ?: "") }
        fun v(key: String) = values[key] ?: ""
        val send = mutableListOf<Outgoing>()
        when (group.id) {
            "phonebook" -> {
                val parts = (1..5).filter { changed("ph$it") }
                    .joinToString(" ") { "$it ${Phone(v("ph$it"))}" }
                if (parts.isNotEmpty()) send += out(device, "RUBRICA $parts", "phonebook")
            }
            "night" -> if (changed(NIGHT, NIGHT_DELTA, NIGHT_START, NIGHT_END)) {
                send += if (v(NIGHT) == "on") {
                    val delta = v(NIGHT_DELTA).toDoubleOrNull()
                    if (delta != null && v(NIGHT_START).isNotEmpty() && v(NIGHT_END).isNotEmpty())
                        out(device, "NOTTE ${decimal(delta, trim = true)} ${v(NIGHT_START)} ${v(NIGHT_END)}", "night")
                    else out(device, "NOTTE ON", ThermostatCommands.NIGHT_ON)
                } else out(device, "NOTTE OFF", ThermostatCommands.NIGHT_OFF)
            }
            "frost" -> if (changed(FROST, FROST_TEMP)) {
                val t = v(FROST_TEMP).toDoubleOrNull()
                send += if (v(FROST) == "on" && t != null) out(device, "T0 ${decimal(t)}", "frost")
                else out(device, "T0 DISABILITATO", "frost")
            }
            "tempAlarms" -> {
                for ((word, p) in listOf("MINIMA" to "min", "MASSIMA" to "max")) {
                    if (!changed("${p}Probe", "${p}Threshold", "${p}Hyst", "${p}Delay")) continue
                    val probe = v("${p}Probe").ifEmpty { "INT" }
                    val threshold = v("${p}Threshold").toDoubleOrNull() ?: continue
                    val hyst = v("${p}Hyst").toDoubleOrNull() ?: 1.0
                    val delay = v("${p}Delay").toDoubleOrNull()?.toInt() ?: 0
                    send += out(device,
                        "IMPOSTA ALLARME $word $probe ${decimal(threshold, trim = true)} ${decimal(hyst, trim = true)} $delay",
                        "set$word")
                }
            }
            "contact" -> {
                if (changed("contactState", "contactDelay")) {
                    val state = v("contactState").ifEmpty { "CHIUSO" }
                    val delay = v("contactDelay").toDoubleOrNull()?.toInt() ?: 0
                    send += out(device, "IMPOSTA ALLARME CONTATTO $state $delay", "setContact")
                }
                if (changed("contactText") && v("contactText").isNotBlank()) {
                    send += out(device, "TESTO ALLARME ESTERNO ${v("contactText").take(24)}", "contactText")
                }
            }
            "recipients" -> for ((word, key) in SOURCES) {
                if (!changed(key)) continue
                val slots = v(key).split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..5 }.sorted()
                send += out(device, "INVIO ALLARME $word ${if (slots.isEmpty()) "VUOTO" else slots.joinToString(" ")}", key)
            }
            "forward" -> if (changed("forward") && v("forward").isNotEmpty()) {
                send += out(device, "INOLTRA ${v("forward")}", "forward")
            }
            "sim" -> if (changed(SIM) && v(SIM).isNotBlank()) {
                send += out(device, "TERMO NUMERO ${Phone(v(SIM))}", "sim")
            }
            "password" -> {
                val p = v("newPassword")
                if (p.length == 4 && p.all { it.isDigit() }) send += out(device, "PASSWORD $p", "password:$p")
            }
        }
        return WritePlan(send)
    }

    override fun complete(device: Device, command: String, values: Map<String, String>, template: String): Outgoing? = null

    @Suppress("FunctionName")
    private fun Phone(number: String): String {
        val n = number.filter { it.isDigit() || it == '+' }
        return n.ifEmpty { "VUOTO" }
    }

    /** "20.5", with a point whatever the phone's language; [trim]: "3" rather than "3.0". */
    internal fun decimal(value: Double, trim: Boolean = false): String {
        val s = String.format(Locale.ROOT, "%.1f", value)
        return if (trim && s.endsWith(".0")) s.dropLast(2) else s
    }

    private fun num(s: String) = s.replace(',', '.').toDoubleOrNull()?.let { decimal(it) }

    // Patterns of the replies (upper case)
    private val NUMBER = """(-?\d+(?:[.,]\d+)?)"""
    private val RE_POWER = Regex("""\bTERMO\s*=\s*(ACCESO|SPENTO)""")
    private val RE_MODE = Regex("""\bTERMO\s*=\s*(RISCALDAMENTO|CONDIZIONAMENTO)""")
    private val RE_SET = Regex("""\bT?SET\s*=\s*$NUMBER""")
    private val RE_SEASON = Regex("""\((ESTATE|INVERNO)\)""")
    private val RE_INT = Regex("""\bT?INT\s*=\s*$NUMBER""")
    private val RE_EXT = Regex("""\bT?EXT\s*=\s*$NUMBER""")
    private val RE_CONTACT = Regex("""\bCONTATTO\s*=\s*(APERTO|CHIUSO)""")
    private val RE_RELAY = Regex("""\bRELE\s*=\s*(ACCESO|SPENTO)(?:\s*\((RISC|COND)\w*\))?""")
    private val RE_MAINS = Regex("""\bALIMENTAZIONE\s*=\s*(SI|NO|INTERROTTA|RIPRISTINATA)""")
    private val RE_GSM = Regex("""\bGSM\s*=\s*(\d+)\s*%""")
    private val RE_SIM = Regex("""\bN\.?\s*SIM\s*=\s*(\+?\d+)""")
    private val RE_NUMBER = Regex("""\bTERMO\s+NUMERO\s*=\s*(\+?\d+)""")
    private val RE_FROST = Regex("""\bANTIGELO\s*=\s*(DISABILITATO|$NUMBER)""")
    private val RE_NIGHT = Regex("""\bNOTTE\s*=\s*(ON|OFF)(?:\s*\(\s*-?\s*$NUMBER\s*°?\s*C?\s*INI\s*(\d{1,2}[:.]\d{2})\s*END\s*(\d{1,2}[:.]\d{2})\s*\))?""")
    private val RE_DATE = Regex("""\b(\d{2})[./](\d{2})[./](\d{2,4})\b""")
    private val RE_TIME = Regex("""\b(\d{1,2})[:.](\d{2})(?:[:.](\d{2}))?\b""")
    private val RE_CLOCK = Regex("""\bOROLOGIO\s*=\s*(.+)""")
    private val RE_BOOK = Regex("""\b([1-5])\s*=\s*(\+?\d+|VUOTO)""")
    private val RE_RCPT = Regex("""\bALLARME\s+(MINIMA|MASSIMA|ESTERNO|ALIMENTAZIONE)\s*=\s*((?:\d\s*,?\s*)+|VUOTO|NESSUNO)\s*$""")
    private val RE_ALARM_CFG = Regex("""\b(MINIMA|MASSIMA)\b\D*?\b(INT|EXT)\b\s*=?\s*$NUMBER\D+$NUMBER\D+(\d+)""")
    private val RE_CONTACT_CFG = Regex("""\bCONTATTO\b\s*=?\s*(APERTO|CHIUSO)\D*(\d+)""")

    override fun interpret(device: Device, text: String, command: String?): Interpretation {
        val t = text.trim().uppercase()
        val values = mutableMapOf<String, String>()
        val refreshed = mutableSetOf<String>()

        RE_POWER.find(t)?.let { values[POWER] = if (it.groupValues[1] == "ACCESO") "on" else "off" }
        RE_MODE.find(t)?.let { values[MODE] = if (it.groupValues[1] == "RISCALDAMENTO") "heat" else "cool" }
        RE_SEASON.find(t)?.let { values[MODE] = if (it.groupValues[1] == "INVERNO") "heat" else "cool" }
        RE_SET.find(t)?.let { m -> num(m.groupValues[1])?.let { values[SET] = it } }
        RE_INT.find(t)?.let { m -> num(m.groupValues[1])?.let { values[INSIDE] = it } }
        RE_EXT.find(t)?.let { m -> num(m.groupValues[1])?.let { values[OUTSIDE] = it } }
        RE_CONTACT.find(t)?.let { values[CONTACT] = if (it.groupValues[1] == "APERTO") "open" else "closed" }
        RE_RELAY.find(t)?.let {
            values[RELAY] = if (it.groupValues[1] == "ACCESO") "on" else "off"
            when (it.groupValues[2]) { "RISC" -> values[MODE] = "heat"; "COND" -> values[MODE] = "cool" }
        }
        RE_MAINS.find(t)?.let { values[MAINS] = if (it.groupValues[1] in setOf("SI", "RIPRISTINATA")) "yes" else "no" }
        RE_GSM.find(t)?.let { values[SIGNAL] = it.groupValues[1] }
        (RE_NUMBER.find(t) ?: RE_SIM.find(t))?.let { values[SIM] = it.groupValues[1] }
        RE_FROST.find(t)?.let {
            if (it.groupValues[1] == "DISABILITATO") values[FROST] = "off"
            else { values[FROST] = "on"; num(it.groupValues[1])?.let { v -> values[FROST_TEMP] = v } }
        }
        RE_NIGHT.find(t)?.let {
            values[NIGHT] = it.groupValues[1].lowercase()
            if (it.groupValues[2].isNotEmpty()) {
                num(it.groupValues[2])?.let { v -> values[NIGHT_DELTA] = v }
                values[NIGHT_START] = hhmm(it.groupValues[3])
                values[NIGHT_END] = hhmm(it.groupValues[4])
            }
        }
        RE_CLOCK.find(t)?.let { values[CLOCK] = it.groupValues[1].trim() }

        val isInfo = RE_INT.containsMatchIn(t) && (RE_GSM.containsMatchIn(t) || RE_RELAY.containsMatchIn(t))
        if (isInfo) {
            val date = RE_DATE.find(t)
            val time = date?.let { d -> RE_TIME.findAll(t).firstOrNull { it.range.first > d.range.last } }
            if (date != null) values[CLOCK] = date.value + (time?.let { " " + it.value } ?: "")
            refreshed += Device.STATUS
            refreshed += "sim"
        }
        if (RE_POWER.containsMatchIn(t) && RE_SET.containsMatchIn(t)) refreshed += Device.STATUS

        // Phonebook
        val isBook = t.startsWith("RUBRICA") || t.contains("RUBRICA ") && RE_BOOK.containsMatchIn(t)
        if (isBook) {
            for (m in RE_BOOK.findAll(t.substringAfter("RUBRICA"))) {
                values["ph${m.groupValues[1]}"] = m.groupValues[2].let { if (it == "VUOTO") "" else it }
            }
            refreshed += "phonebook"
        }

        // Alarm recipients ("ALLARME ESTERNO=1, 3, 4")
        var isRecipients = false
        for (line in t.lines()) {
            val m = RE_RCPT.find(line.trim()) ?: continue
            val key = SOURCES.first { it.first == m.groupValues[1] }.second
            values[key] = if (m.groupValues[2].trim() in setOf("VUOTO", "NESSUNO")) ""
            else Regex("""\d""").findAll(m.groupValues[2]).joinToString(",") { it.value }
            isRecipients = true
        }
        if (isRecipients && SOURCES.all { it.second in values || it.second in device.values }) refreshed += "recipients"

        // Alarm configurations, asked for with IMPOSTA ALLARME ...
        if (command == "readMin" || command == "readMax" || command == null) {
            RE_ALARM_CFG.find(t)?.let { m ->
                val p = if (m.groupValues[1] == "MINIMA") "min" else "max"
                values["${p}Probe"] = m.groupValues[2]
                num(m.groupValues[3])?.let { values["${p}Threshold"] = it }
                num(m.groupValues[4])?.let { values["${p}Hyst"] = it }
                values["${p}Delay"] = m.groupValues[5]
                if ("minThreshold" in values || "minThreshold" in device.values) refreshed += "tempAlarms"
            }
        }
        if (command == "readContact" || command == "setContact") {
            RE_CONTACT_CFG.find(t)?.let { m ->
                values["contactState"] = m.groupValues[1]
                values["contactDelay"] = m.groupValues[2]
                refreshed += "contact"
            }
        }

        val error = "NON MODIFICAT" in t || "ERRORE" in t || "FUORI RANGE" in t || "NON RICONOSCIUT" in t
        // A message of its own: power failure, temperature or contact alarm, forwarded operator
        // messages. Recipients lists ("ALLARME ESTERNO=1, 3") are replies, not alarms.
        val event = !isRecipients && (t.contains("ALLARME") || t.contains("ALARM")) &&
            !t.startsWith("IMPOSTA") && command?.startsWith("read") != true && command?.startsWith("set") != true

        val matched = command != null && !event && (values.isNotEmpty() || error || answers(command, t))
        val newPin = command?.takeIf { it.startsWith("password:") && matched && !error }?.substringAfter(':')
        val unknown = values.isEmpty() && !error && !matched
        return Interpretation(
            matched = matched,
            values = if (error) emptyMap() else values,
            refreshed = refreshed,
            event = event || (command == null && unknown),
            error = error,
            newPin = newPin,
        )
    }

    /** Replies with nothing to learn from that still answer [command]. */
    private fun answers(command: String, t: String) = when {
        command.startsWith("password") -> "PASSWORD" in t
        command == "contactText" -> "TESTO" in t || "ESTERNO" in t
        command == "forward" -> "INOLTRA" in t
        command == "setContact" || command == "readContact" -> "CONTATTO" in t
        command.startsWith("setM") || command.startsWith("read") -> "ALLARME" in t
        else -> false
    }

    private fun hhmm(s: String): String {
        val (h, m) = s.replace('.', ':').split(':')
        return "${h.padStart(2, '0')}:$m"
    }
}
