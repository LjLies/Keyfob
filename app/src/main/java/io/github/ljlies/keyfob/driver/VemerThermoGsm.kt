// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.keyfob.driver

import io.github.ljlies.keyfob.R
import io.github.ljlies.keyfob.driver.ThermostatCommands.CLOCK
import io.github.ljlies.keyfob.driver.ThermostatCommands.CONTACT
import io.github.ljlies.keyfob.driver.ThermostatCommands.INSIDE
import io.github.ljlies.keyfob.driver.ThermostatCommands.MAINS
import io.github.ljlies.keyfob.driver.ThermostatCommands.MODE
import io.github.ljlies.keyfob.driver.ThermostatCommands.NIGHT
import io.github.ljlies.keyfob.driver.ThermostatCommands.OUTSIDE
import io.github.ljlies.keyfob.driver.ThermostatCommands.POWER
import io.github.ljlies.keyfob.driver.ThermostatCommands.RELAY
import io.github.ljlies.keyfob.driver.ThermostatCommands.SET
import io.github.ljlies.keyfob.driver.ThermostatCommands.SIGNAL
import io.github.ljlies.keyfob.model.Device
import io.github.ljlies.keyfob.model.DeviceType
import java.util.Locale

/**
 * Vemer Thermo GSM thermostat.
 *
 * Commands are words in the language set on the thermostat itself (Italian, English or
 * Spanish): the Italian and English ones are here, from its manuals. Each can start with the
 * thermostat's 4-digit password, which is required from numbers that aren't in its phonebook.
 * Replies repeat the command with "=" and the current state:
 * "TERMO=ACCESO (SET=20.0 C, TINT=18.9 C, TEXT=5.0 C)", "TERMO=ON (...)".
 *
 * The language is chosen when setting the thermostat up, and corrected from its replies: "TERMO
 * INFO" is the same in both, so the first update tells which one it speaks.
 */
object VemerThermoGsm : Driver {
    override val id = "vemer_thermo_gsm"
    override val type = DeviceType.THERMOSTAT
    override val modelName = "Vemer Thermo GSM"
    override val pinLabel = R.string.vemer_pin
    override val pinHelp = R.string.vemer_pin_help
    override val setupNote = R.string.vemer_setup_note

    const val LANGUAGE = "lang"
    const val NIGHT_DELTA = "nightDelta"
    const val NIGHT_START = "nightStart"
    const val NIGHT_END = "nightEnd"
    const val FROST = "frost"
    const val FROST_TEMP = "frostTemp"
    const val SIM = "simNumber"

    /** The words of the commands, in one of the thermostat's languages. */
    private class Words(
        val on: String, val off: String, val heat: String, val cool: String,
        val night: String, val clock: String, val disabled: String,
        val phonebook: String, val empty: String,
        val sendAlarm: String, val setAlarm: String, val textAlarmExternal: String,
        val min: String, val max: String, val external: String, val power: String,
        val contact: String, val open: String, val closed: String,
        val forward: String, val none: String, val number: String,
    )

    private val ITALIAN = Words(
        on = "ACCESO", off = "SPENTO", heat = "RISCALDAMENTO", cool = "CONDIZIONAMENTO",
        night = "NOTTE", clock = "OROLOGIO", disabled = "DISABILITATO",
        phonebook = "RUBRICA", empty = "VUOTO",
        sendAlarm = "INVIO ALLARME", setAlarm = "IMPOSTA ALLARME", textAlarmExternal = "TESTO ALLARME ESTERNO",
        min = "MINIMA", max = "MASSIMA", external = "ESTERNO", power = "ALIMENTAZIONE",
        contact = "CONTATTO", open = "APERTO", closed = "CHIUSO",
        forward = "INOLTRA", none = "NESSUNO", number = "NUMERO",
    )

    private val ENGLISH = Words(
        on = "ON", off = "OFF", heat = "HEATING", cool = "COOLING",
        night = "NIGHT", clock = "CLOCK", disabled = "DISABLED",
        phonebook = "PHONEBOOK", empty = "EMPTY",
        sendAlarm = "SEND ALARM", setAlarm = "SET ALARM", textAlarmExternal = "TEXT ALARM EXTERNAL",
        min = "MINIMUM", max = "MAXIMUM", external = "EXTERNAL", power = "POWER",
        contact = "CONTACT", open = "OPEN", closed = "CLOSED",
        forward = "FORWARD", none = "NONE", number = "NUMBER",
    )

    private fun words(device: Device) = if (device.values[LANGUAGE] == "en") ENGLISH else ITALIAN

    private val CELSIUS = R.string.unit_celsius

    private val PROBES = listOf(Option("INT", R.string.vemer_probe_int), Option("EXT", R.string.vemer_probe_ext))

    /** The alarm sources, with the value key of their recipients. */
    private enum class Source(val key: String) {
        MIN("rcptMin"), MAX("rcptMax"), EXTERNAL("rcptExt"), POWER("rcptPower");

        fun word(w: Words) = when (this) { MIN -> w.min; MAX -> w.max; EXTERNAL -> w.external; POWER -> w.power }
    }

    override val setupFields = listOf(
        ChoiceField(LANGUAGE, R.string.vemer_language, listOf(
            Option("it", R.string.lang_it), Option("en", R.string.lang_en),
        )),
    )

    override val groups = listOf(
        SettingGroup("mode", R.string.thermo_mode, R.string.vemer_mode_summary, warning = R.string.vemer_mode_warning, fields = listOf(
            ChoiceField(MODE, R.string.thermo_mode, listOf(
                Option("heat", R.string.thermo_heating), Option("cool", R.string.thermo_cooling),
            )),
        )),
        SettingGroup("phonebook", R.string.vemer_phonebook, R.string.vemer_phonebook_summary,
            (1..5).map { PhoneField("ph$it", R.string.number_n) }),
        SettingGroup("night", R.string.vemer_night, R.string.vemer_night_summary, fields = listOf(
            SwitchField(NIGHT, R.string.vemer_night_on),
            NumberField(NIGHT_DELTA, R.string.vemer_night_delta, 1.0, 5.0, 0.5, 1, CELSIUS),
            TimeField(NIGHT_START, R.string.vemer_night_start),
            TimeField(NIGHT_END, R.string.vemer_night_end),
        )),
        SettingGroup("frost", R.string.vemer_frost, R.string.vemer_frost_summary, tentativeRead = true, fields = listOf(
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
                Option("open", R.string.vemer_contact_open), Option("closed", R.string.vemer_contact_closed),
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
        SettingGroup("forward", R.string.vemer_forward, R.string.vemer_forward_summary, tentativeRead = true, fields = listOf(
            ChoiceField("forward", R.string.vemer_forward_to,
                listOf(Option("none", R.string.vemer_forward_none)) +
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

    private val ACTIONS = setOf(
        ThermostatCommands.INFO, ThermostatCommands.ON, ThermostatCommands.OFF, ThermostatCommands.HEAT,
        ThermostatCommands.COOL, ThermostatCommands.NIGHT_ON, ThermostatCommands.NIGHT_OFF,
        ThermostatCommands.SETPOINT, "clock",
    )

    override fun supports(key: String) = key in ACTIONS

    override fun label(command: String): CommandLabel? {
        val title = { id: String -> groups.first { it.id == id }.title }
        val read = CommandLabel.Kind.READ
        val write = CommandLabel.Kind.WRITE
        return when {
            command == ThermostatCommands.INFO -> CommandLabel(R.string.thermo_refresh)
            command == ThermostatCommands.ON -> CommandLabel(R.string.thermo_turn_on)
            command == ThermostatCommands.OFF -> CommandLabel(R.string.thermo_turn_off)
            command == ThermostatCommands.HEAT -> CommandLabel(R.string.thermo_heating)
            command == ThermostatCommands.COOL -> CommandLabel(R.string.thermo_cooling)
            command == ThermostatCommands.SETPOINT -> CommandLabel(R.string.thermo_target, write)
            command == ThermostatCommands.NIGHT_ON || command == ThermostatCommands.NIGHT_OFF || command == "night" ->
                CommandLabel(title("night"), write)
            command == "clock" -> CommandLabel(R.string.vemer_clock)
            command == "readPhonebook" -> CommandLabel(title("phonebook"), read)
            command == "readNight" -> CommandLabel(title("night"), read)
            command == "readFrost" -> CommandLabel(title("frost"), read)
            command == "readForward" -> CommandLabel(title("forward"), read)
            command == "phonebook" -> CommandLabel(title("phonebook"), write)
            command == "readMin" || command == "readMax" -> CommandLabel(title("tempAlarms"), read)
            command == "setMin" || command == "setMax" -> CommandLabel(title("tempAlarms"), write)
            command == "readContact" -> CommandLabel(title("contact"), read)
            command == "setContact" || command == "contactText" -> CommandLabel(title("contact"), write)
            command.startsWith("readRcpt") -> CommandLabel(title("recipients"), read)
            command.startsWith("rcpt") -> CommandLabel(title("recipients"), write)
            command == "frost" -> CommandLabel(title("frost"), write)
            command == "forward" -> CommandLabel(title("forward"), write)
            command == "sim" -> CommandLabel(title("sim"), write)
            command.startsWith("password") -> CommandLabel(title("password"), write)
            else -> null
        }
    }

    private fun out(device: Device, text: String, command: String) =
        Outgoing(if (device.pin.isNotBlank()) "${device.pin.trim()} $text" else text, command)

    override fun command(device: Device, key: String, arg: String?): Outgoing? {
        val w = words(device)
        val text = when (key) {
            // TSET alone replies with the target temperature, which the info leaves out while the
            // thermostat is off
            // (NOTTE can't be added: "TERMO INFO TSET NOTTE" and "TERMO INFO NOTTE TSET" got no reply)
            ThermostatCommands.INFO -> "TERMO INFO TSET"
            // With the target temperature, as Vemer's own app does: turning on also sets the
            // target the app shows ("TERMO ACCESO 21.0")
            ThermostatCommands.ON -> listOfNotNull("TERMO ${w.on}",
                (arg ?: device.values[SET])?.toDoubleOrNull()?.let { decimal(it.coerceIn(2.0, 50.0)) }).joinToString(" ")
            // With a target, setting it after: "TSET 18.5 TERMO SPENTO" set it but didn't turn it off
            // (a command with a value seems to end the message), "TERMO INFO TSET" works
            ThermostatCommands.OFF -> listOfNotNull("TERMO ${w.off}",
                arg?.toDoubleOrNull()?.let { "TSET ${decimal(it.coerceIn(2.0, 50.0))}" }).joinToString(" ")
            ThermostatCommands.HEAT -> "TERMO ${w.heat}"
            ThermostatCommands.COOL -> "TERMO ${w.cool}"
            ThermostatCommands.NIGHT_ON -> "${w.night} ON"
            ThermostatCommands.NIGHT_OFF -> "${w.night} OFF"
            "clock" -> w.clock
            ThermostatCommands.SETPOINT -> {
                val t = arg?.toDoubleOrNull() ?: return null
                "TSET ${decimal(t.coerceIn(2.0, 50.0))}"
            }
            else -> return null
        }
        return out(device, text, key)
    }

    override fun read(device: Device, group: SettingGroup): List<Outgoing> {
        val w = words(device)
        return when (group.id) {
            "phonebook" -> listOf(out(device, w.phonebook, "readPhonebook"))
            "tempAlarms" -> listOf(
                out(device, "${w.setAlarm} ${w.min}", "readMin"),
                out(device, "${w.setAlarm} ${w.max}", "readMax"),
            )
            "contact" -> listOf(out(device, "${w.setAlarm} ${w.contact}", "readContact"))
            "recipients" -> Source.entries.map {
                out(device, "${w.sendAlarm} ${it.word(w)}", "read" + it.key.replaceFirstChar { c -> c.uppercase() })
            }
            // Reported by the info message
            "sim", "mode" -> listOfNotNull(command(device, ThermostatCommands.INFO, null))
            // Not in the manuals, but like the documented commands without their values
            "night" -> listOf(out(device, w.night, "readNight"))
            "frost" -> listOf(out(device, "T0", "readFrost"))
            "forward" -> listOf(out(device, w.forward, "readForward"))
            // No command reads these: they're known from what was sent, and from replies that
            // mention them
            else -> emptyList()
        }
    }

    override fun write(device: Device, group: SettingGroup, values: Map<String, String>): WritePlan {
        val w = words(device)
        fun changed(vararg keys: String) = keys.any { (values[it] ?: "") != (device.values[it] ?: "") }
        fun v(key: String) = values[key] ?: ""
        fun phone(number: String) = number.filter { it.isDigit() || it == '+' }.ifEmpty { w.empty }
        val send = mutableListOf<Outgoing>()
        when (group.id) {
            "mode" -> if (changed(MODE) && v(MODE).isNotEmpty()) {
                send += out(device, "TERMO ${if (v(MODE) == "cool") w.cool else w.heat}",
                    if (v(MODE) == "cool") ThermostatCommands.COOL else ThermostatCommands.HEAT)
            }
            "phonebook" -> {
                val parts = (1..5).filter { changed("ph$it") }.joinToString(" ") { "$it ${phone(v("ph$it"))}" }
                if (parts.isNotEmpty()) send += out(device, "${w.phonebook} $parts", "phonebook")
            }
            "night" -> if (changed(NIGHT, NIGHT_DELTA, NIGHT_START, NIGHT_END)) {
                send += if (v(NIGHT) == "on") {
                    val delta = v(NIGHT_DELTA).toDoubleOrNull()
                    if (delta != null && v(NIGHT_START).isNotEmpty() && v(NIGHT_END).isNotEmpty())
                        out(device, "${w.night} ${decimal(delta, trim = true)} ${v(NIGHT_START)} ${v(NIGHT_END)}", "night")
                    else out(device, "${w.night} ON", ThermostatCommands.NIGHT_ON)
                } else out(device, "${w.night} OFF", ThermostatCommands.NIGHT_OFF)
            }
            "frost" -> if (changed(FROST, FROST_TEMP)) {
                val t = v(FROST_TEMP).toDoubleOrNull()
                send += if (v(FROST) == "on" && t != null) out(device, "T0 ${decimal(t)}", "frost")
                else out(device, "T0 ${w.disabled}", "frost")
            }
            "tempAlarms" -> {
                for ((word, p) in listOf(w.min to "min", w.max to "max")) {
                    if (!changed("${p}Probe", "${p}Threshold", "${p}Hyst", "${p}Delay")) continue
                    val probe = v("${p}Probe").ifEmpty { "INT" }
                    val threshold = v("${p}Threshold").toDoubleOrNull() ?: continue
                    val hyst = v("${p}Hyst").toDoubleOrNull() ?: 1.0
                    val delay = v("${p}Delay").toDoubleOrNull()?.toInt() ?: 0
                    send += out(device,
                        "${w.setAlarm} $word $probe ${decimal(threshold, trim = true)} ${decimal(hyst, trim = true)} $delay",
                        "set" + p.replaceFirstChar { it.uppercase() })
                }
            }
            "contact" -> {
                if (changed("contactState", "contactDelay")) {
                    val state = if (v("contactState") == "open") w.open else w.closed
                    val delay = v("contactDelay").toDoubleOrNull()?.toInt() ?: 0
                    send += out(device, "${w.setAlarm} ${w.contact} $state $delay", "setContact")
                }
                if (changed("contactText") && v("contactText").isNotBlank()) {
                    send += out(device, "${w.textAlarmExternal} ${v("contactText").take(24)}", "contactText")
                }
            }
            "recipients" -> for (source in Source.entries) {
                if (!changed(source.key)) continue
                val slots = v(source.key).split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..5 }.sorted()
                send += out(device,
                    "${w.sendAlarm} ${source.word(w)} ${if (slots.isEmpty()) w.empty else slots.joinToString(" ")}",
                    source.key)
            }
            "forward" -> if (changed("forward") && v("forward").isNotEmpty()) {
                send += out(device, "${w.forward} ${if (v("forward") == "none") w.none else v("forward")}", "forward")
            }
            "sim" -> if (changed(SIM) && v(SIM).isNotBlank()) {
                send += out(device, "TERMO ${w.number} ${phone(v(SIM))}", "sim")
            }
            "password" -> {
                val p = v("newPassword")
                if (p.length == 4 && p.all { it.isDigit() }) send += out(device, "PASSWORD $p", "password:$p")
            }
        }
        return WritePlan(send)
    }

    override fun complete(device: Device, command: String, values: Map<String, String>, template: String): Outgoing? = null

    /** "20.5", with a point whatever the phone's language; [trim]: "3" rather than "3.0". */
    internal fun decimal(value: Double, trim: Boolean = false): String {
        val s = String.format(Locale.ROOT, "%.1f", value)
        return if (trim && s.endsWith(".0")) s.dropLast(2) else s
    }

    private fun num(s: String) = s.replace(',', '.').toDoubleOrNull()?.let { decimal(it) }

    // Patterns of the replies (upper case), in both languages
    private const val NUMBER = """(-?\d+(?:[.,]\d+)?)"""
    // "TERMO=ACCESO", "TERMO=SPENTO", and in the info of one that's on, "TERMO=MANUALE(RISC)": any
    // word but SPENTO / OFF is on, except the heating/cooling replies
    private val RE_POWER = Regex("""\bTERMO\s*=\s*"?(?!RISCALDAMENTO|CONDIZIONAMENTO|HEATING|COOLING)([A-Z]+)""")
    private val RE_MODE = Regex("""\bTERMO\s*=\s*"?(RISCALDAMENTO|CONDIZIONAMENTO|HEATING|COOLING)""")
    // In the info: "TERMO=SPENTO(RISC)"
    private val RE_POWER_MODE = Regex("""\bTERMO\s*=\s*"?[A-Z]+"?\s*\((RISC|COND|HEAT|COOL)\w*\)""")
    // Also stuck to the info's time: "23:47:22TSET=18.5 C"
    // and in summer (cooling), "TERMO=ACCESO (TSET ESTIVO=20.0 C ...)"
    private val RE_SET = Regex("""(?<![A-Z])T?SET(?:\s+(ESTIVO|ESTATE|SUMMER))?\s*=\s*$NUMBER""")
    private val RE_SEASON = Regex("""\((ESTATE|INVERNO|SUMMER|WINTER)\)""")
    private val RE_INT = Regex("""\bT?INT\s*=\s*$NUMBER""")
    private val RE_EXT = Regex("""\bT?EXT\s*=\s*$NUMBER""")
    private val RE_CONTACT = Regex("""\bCONTA(?:TTO|CT)\s*=?\s*(APERTO|CHIUSO|OPEN|CLOSED)\b""")
    private val RE_RELAY = Regex("""\b(?:RELE|RELAY)\s*=\s*(ACCESO|SPENTO|ON|OFF)(?:\s*\((RISC|COND|HEAT|COOL)\w*\))?""")
    private val RE_MAINS = Regex("""\b(?:ALIMENTAZIONE|ALIM|POWER)(?:\s+ALARM)?\s*=\s*(SI|NO|YES|INTERROTTA|RIPRISTINATA|INTERRUPTED|RESTORED?)\b""")
    private val RE_GSM = Regex("""\bGSM\s*=\s*(\d+)\s*%""")
    private val RE_SIM = Regex("""\bN\.?\s*SIM\s*=\s*(\+?\d+)""")
    private val RE_NUMBER = Regex("""\bTERMO\s+NUM(?:ERO|BER)\s*=?\s*(\+?\d+)""")
    private val RE_FROST = Regex("""\b(?:ANTIGELO|ANTIFREEZE)\s*=\s*(DISABILITATO|DISABLED|$NUMBER)""")
    // In the info, stuck to the time: "23:08:11NOTTE=ON (-3.0 C INI 22:10 END 6:30)"
    private val RE_NIGHT = Regex("""(?<![A-Z])(?:NOTTE|NIGHT)\s*=\s*(ON|OFF)(?:\s*\(\s*-?\s*$NUMBER\s*°?\s*C?\s*INI\s*(\d{1,2}[:.]\d{2})\s*END\s*(\d{1,2}[:.]\d{2})\s*\))?""")
    private val RE_DATE = Regex("""\b(\d{2})[./](\d{2})[./](\d{2,4})\b""")
    private val RE_TIME = Regex("""\b(\d{1,2})[:.](\d{2})(?:[:.](\d{2}))?(?!\d)""")
    private val RE_CLOCK = Regex("""\b(?:OROLOGIO|CLOCK)\s*=\s*(.+)""")
    private val RE_FORWARD = Regex("""\b(?:INOLTRA|FORWARD)\s*=\s*([1-5]|NESSUNO|NONE)\b""")
    private val RE_BOOK = Regex("""\b([1-5])\s*=\s*(\+?\d+|VUOTO|EMPTY)""")
    private const val RCPT_VALUE = """((?:\d\s*,?\s*)+|VUOTO|NESSUNO|EMPTY|NONE)\s*$"""
    // "ALLARME ESTERNO=1, 3" in Italian, "EXTERNAL ALARM=1, 3" in English
    private val RE_RCPT_IT = Regex("""\bALLARME\s+(MINIMA|MASSIMA|ESTERNO|ALIMENTAZIONE)\s*=\s*$RCPT_VALUE""")
    private val RE_RCPT_EN = Regex("""\b(MINIMUM|MAXIMUM|EXTERNAL|POWER)\s+ALARM\s*=\s*$RCPT_VALUE""")
    private val RE_ALARM_CFG = Regex("""\b(MINIMA|MASSIMA|MINIMUM|MAXIMUM)\b\D*?\b(INT|EXT)\b\s*=?\s*$NUMBER\D+$NUMBER\D+(\d+)""")
    private val RE_CONTACT_CFG = Regex("""\bCONTA(?:TTO|CT)\b\s*=?\s*(APERTO|CHIUSO|OPEN|CLOSED)\D*(\d+)""")
    // Words only one of the languages has, to tell which the thermostat speaks
    private val ITALIAN_WORDS = Regex("""\b(ACCESO|SPENTO|RISCALDAMENTO|CONDIZIONAMENTO|RUBRICA|ALIMENTAZIONE|NOTTE|OROLOGIO|ANTIGELO|ESTATE|INVERNO|RELE|CONTATTO)\b""")
    private val ENGLISH_WORDS = Regex("""\bTERMO\s*=\s*"?(ON|OFF)\b|\b(HEATING|COOLING|PHONEBOOK|NIGHT|CLOCK|ANTIFREEZE|SUMMER|WINTER|RELAY|CONTACT)\b|\bPOWER\s*=""")

    private val EMPTY_WORDS = setOf("VUOTO", "NESSUNO", "EMPTY", "NONE")

    override fun interpret(device: Device, text: String, command: String?): Interpretation {
        val t = text.trim().uppercase()
        val values = mutableMapOf<String, String>()
        val refreshed = mutableSetOf<String>()

        when {
            ITALIAN_WORDS.containsMatchIn(t) -> values[LANGUAGE] = "it"
            ENGLISH_WORDS.containsMatchIn(t) -> values[LANGUAGE] = "en"
        }
        RE_POWER.find(t)?.let { values[POWER] = if (it.groupValues[1] in setOf("SPENTO", "OFF")) "off" else "on" }
        RE_MODE.find(t)?.let { values[MODE] = if (it.groupValues[1] in setOf("RISCALDAMENTO", "HEATING")) "heat" else "cool" }
        RE_POWER_MODE.find(t)?.let { values[MODE] = if (it.groupValues[1] in setOf("RISC", "HEAT")) "heat" else "cool" }
        RE_SEASON.find(t)?.let { values[MODE] = if (it.groupValues[1] in setOf("INVERNO", "WINTER")) "heat" else "cool" }
        RE_SET.find(t)?.let { m ->
            num(m.groupValues[2])?.let { values[SET] = it }
            if (m.groupValues[1].isNotEmpty()) values[MODE] = "cool"
        }
        RE_INT.find(t)?.let { m -> num(m.groupValues[1])?.let { values[INSIDE] = it } }
        RE_EXT.find(t)?.let { m -> num(m.groupValues[1])?.let { values[OUTSIDE] = it } }
        RE_CONTACT.find(t)?.let { values[CONTACT] = if (it.groupValues[1] in setOf("APERTO", "OPEN")) "open" else "closed" }
        RE_RELAY.find(t)?.let {
            values[RELAY] = if (it.groupValues[1] in setOf("ACCESO", "ON")) "on" else "off"
            when (it.groupValues[2]) { "RISC", "HEAT" -> values[MODE] = "heat"; "COND", "COOL" -> values[MODE] = "cool" }
        }
        // The replies to turning on and off have no relay: off, it's off; on, it heats (or cools)
        // if the room is short of the target. A guess near the target (the thermostat has a
        // differential), until the next update says.
        if (POWER in values && RELAY !in values) {
            val inside = values[INSIDE]?.toDoubleOrNull()
            val target = values[SET]?.toDoubleOrNull()
            val cooling = (values[MODE] ?: device.values[MODE]) == "cool"
            values[RELAY] = when {
                values[POWER] == "off" -> "off"
                inside == null || target == null -> null
                cooling -> if (inside > target) "on" else "off"
                else -> if (inside < target) "on" else "off"
            } ?: values[RELAY] ?: device.values[RELAY] ?: "off"
        }
        RE_MAINS.find(t)?.let { values[MAINS] = if (it.groupValues[1] in setOf("SI", "YES", "RIPRISTINATA", "RESTORE", "RESTORED")) "yes" else "no" }
        RE_GSM.find(t)?.let { values[SIGNAL] = it.groupValues[1] }
        (RE_NUMBER.find(t) ?: RE_SIM.find(t))?.let { values[SIM] = it.groupValues[1] }
        RE_FROST.find(t)?.let {
            if (it.groupValues[1] in setOf("DISABILITATO", "DISABLED")) values[FROST] = "off"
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
        RE_FORWARD.find(t)?.let {
            values["forward"] = it.groupValues[1].let { f -> if (f in EMPTY_WORDS) "none" else f }
            refreshed += "forward"
        }
        if (RE_NIGHT.containsMatchIn(t)) refreshed += "night"
        if (RE_FROST.containsMatchIn(t)) refreshed += "frost"
        if (RE_MODE.containsMatchIn(t) || RE_SEASON.containsMatchIn(t)) refreshed += "mode"

        val isInfo = RE_INT.containsMatchIn(t) && (RE_GSM.containsMatchIn(t) || RE_RELAY.containsMatchIn(t))
        if (isInfo) {
            // The info has the night setback only while it's on (NOTTE ON); the times stay unknown
            if (!RE_NIGHT.containsMatchIn(t)) values[NIGHT] = "off"
            val date = RE_DATE.find(t)
            val time = date?.let { d -> RE_TIME.findAll(t).firstOrNull { it.range.first > d.range.last } }
            if (date != null) values[CLOCK] = date.value + (time?.let { " " + it.value } ?: "")
            refreshed += Device.STATUS
            refreshed += "sim"
        }
        if (RE_POWER.containsMatchIn(t) && RE_SET.containsMatchIn(t)) refreshed += Device.STATUS

        // Phonebook
        val book = listOf("RUBRICA", "PHONEBOOK").firstOrNull { t.startsWith(it) || t.contains("$it ") && RE_BOOK.containsMatchIn(t) }
        if (book != null) {
            for (m in RE_BOOK.findAll(t.substringAfter(book))) {
                values["ph${m.groupValues[1]}"] = m.groupValues[2].let { if (it in EMPTY_WORDS) "" else it }
            }
            refreshed += "phonebook"
        }

        // Alarm recipients
        var isRecipients = false
        for (line in t.lines()) {
            val m = RE_RCPT_IT.find(line.trim()) ?: RE_RCPT_EN.find(line.trim()) ?: continue
            val key = when (m.groupValues[1]) {
                "MINIMA", "MINIMUM" -> Source.MIN
                "MASSIMA", "MAXIMUM" -> Source.MAX
                "ESTERNO", "EXTERNAL" -> Source.EXTERNAL
                else -> Source.POWER
            }.key
            values[key] = if (m.groupValues[2].trim() in EMPTY_WORDS) ""
            else Regex("""\d""").findAll(m.groupValues[2]).joinToString(",") { it.value }
            isRecipients = true
        }
        if (isRecipients && Source.entries.all { it.key in values || it.key in device.values }) refreshed += "recipients"

        // Alarm configurations, asked for with IMPOSTA ALLARME ... / SET ALARM ...
        if (command == "readMin" || command == "readMax" || command == null) {
            RE_ALARM_CFG.find(t)?.let { m ->
                val p = if (m.groupValues[1] in setOf("MINIMA", "MINIMUM")) "min" else "max"
                values["${p}Probe"] = m.groupValues[2]
                num(m.groupValues[3])?.let { values["${p}Threshold"] = it }
                num(m.groupValues[4])?.let { values["${p}Hyst"] = it }
                values["${p}Delay"] = m.groupValues[5]
                if ("minThreshold" in values || "minThreshold" in device.values) refreshed += "tempAlarms"
            }
        }
        if (command == "readContact" || command == "setContact") {
            RE_CONTACT_CFG.find(t)?.let { m ->
                values["contactState"] = if (m.groupValues[1] in setOf("APERTO", "OPEN")) "open" else "closed"
                values["contactDelay"] = m.groupValues[2]
                refreshed += "contact"
            }
        }

        val error = listOf("NON MODIFICAT", "ERRORE", "FUORI RANGE", "NON RICONOSCIUT", "NOT MODIFIED", "OUT OF RANGE", "ERROR")
            .any { it in t }
        // A message of its own: power failure, temperature or contact alarm, forwarded operator
        // messages. Recipients lists ("ALLARME ESTERNO=1, 3") are replies, not alarms.
        val event = !isRecipients && (t.contains("ALLARME") || t.contains("ALARM")) &&
            !t.startsWith("IMPOSTA") && !t.startsWith("SET ALARM") &&
            command?.startsWith("read") != true && command?.startsWith("set") != true

        // The language alone isn't news
        val learned = values.keys - LANGUAGE
        val matched = command != null && !event && (learned.isNotEmpty() || error || answers(command, t))
        val newPin = command?.takeIf { it.startsWith("password:") && matched && !error }?.substringAfter(':')
        val unknown = learned.isEmpty() && !error && !matched
        return Interpretation(
            matched = matched,
            values = if (error) values.filterKeys { it == LANGUAGE } else values,
            refreshed = refreshed,
            event = event || (command == null && unknown),
            error = error,
            newPin = newPin,
        )
    }

    /** Replies with nothing to learn from that still answer [command]. */
    private fun answers(command: String, t: String) = when {
        command.startsWith("password") -> "PASSWORD" in t
        command == "contactText" -> listOf("TESTO", "TEXT", "ESTERNO", "EXTERNAL").any { it in t }
        command == "forward" -> "INOLTRA" in t || "FORWARD" in t
        command == "setContact" || command == "readContact" -> "CONTATTO" in t || "CONTACT" in t
        command.startsWith("setM") || command.startsWith("read") -> "ALLARME" in t || "ALARM" in t
        else -> false
    }

    private fun hhmm(s: String): String {
        val (h, m) = s.replace('.', ':').split(':')
        return "${h.padStart(2, '0')}:$m"
    }
}
