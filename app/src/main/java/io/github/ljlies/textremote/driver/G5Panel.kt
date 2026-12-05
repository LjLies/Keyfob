// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.driver

import io.github.ljlies.textremote.R
import io.github.ljlies.textremote.driver.AlarmCommands.ARMED
import io.github.ljlies.textremote.driver.AlarmCommands.DISARMED
import io.github.ljlies.textremote.driver.AlarmCommands.HOME_ARMED
import io.github.ljlies.textremote.driver.AlarmCommands.STATE
import io.github.ljlies.textremote.model.Device
import io.github.ljlies.textremote.model.DeviceType

/** Chuango G5 (GSM), as in Chuango's manual: all four RFID tag names in one message. */
object ChuangoG5 : G5Panel("chuango_g5", "Chuango G5 (GSM)", perTagRfid = false, languages = G5_LANGUAGES)

/**
 * Eminent EM8610 (e-Alarm), Chuango's G5 sold by Eminent: one message per RFID tag name ("101"…
 * "104"), and only English, Dutch and Italian (Eminent's manual).
 */
object EminentEM8610 : G5Panel("eminent_em8610", "Eminent EM8610 (e-Alarm)", perTagRfid = true,
    languages = G5_LANGUAGES.filter { it.value in setOf("0001", "0039", "0031") })

/** Panel languages: the code sent to set them (the country's calling code). */
private val G5_LANGUAGES = listOf(
    Option("0001", R.string.lang_en), Option("0039", R.string.lang_it),
    Option("0049", R.string.lang_de), Option("0033", R.string.lang_fr),
    Option("0034", R.string.lang_es), Option("0031", R.string.lang_nl),
    Option("0351", R.string.lang_pt), Option("0045", R.string.lang_da),
    Option("0046", R.string.lang_sv), Option("0047", R.string.lang_no),
    Option("0048", R.string.lang_pl), Option("0036", R.string.lang_hu),
    Option("0030", R.string.lang_el), Option("0007", R.string.lang_ru),
)

/**
 * The Chuango G5 GSM alarm panel and its versions.
 *
 * Commands are numbers ("1" arms, "0" disarms...), accepted from any phone. Settings are read
 * by sending their number ("11"): the panel replies with a message to edit and send back, worded
 * in the panel's language (the commands aren't). Unsolicited messages are alarms (the zone's
 * name), tamper, low battery and power failure notices.
 */
open class G5Panel(
    final override val id: String,
    final override val modelName: String,
    private val perTagRfid: Boolean,
    private val languages: List<Option>,
) : Driver {
    final override val type = DeviceType.ALARM
    final override val family = "chuango_g5"
    override val pinLabel: Int? = null
    override val pinHelp: Int? = null
    override val setupNote = R.string.g5_setup_note

    private val SECONDS = R.string.unit_seconds
    private val MINUTES = R.string.unit_minutes

    /** Each settings command, with the value keys of its template's slots in order. */
    private val SLOTS: Map<String, List<String>> = buildMap {
        put("5", (1..5).map { "tel$it" })
        put("6", (1..5).map { "sms$it" })
        put("7", listOf("rfidSms"))
        put("8", listOf("speedDial"))
        for (z in 1..9) put("9$z", listOf("zone$z"))
        if (perTagRfid) for (t in 1..4) put("10$t", listOf("rfid$t"))
        else put("10", (1..4).map { "rfid$it" })
        put("11", listOf("entryDelay"))
        put("12", listOf("sirenVolume", "sirenTime"))
        put("13", listOf("password"))
        put("14", listOf("zoneDelay"))
    }

    override val groups = listOf(
        SettingGroup("tel", R.string.g5_tel, R.string.g5_tel_summary,
            (1..5).map { PhoneField("tel$it", R.string.number_n) }),
        SettingGroup("sms", R.string.g5_sms, R.string.g5_sms_summary,
            (1..5).map { PhoneField("sms$it", R.string.number_n) }),
        SettingGroup("zones", R.string.g5_zones, R.string.g5_zones_summary,
            (1..9).map { TextField("zone$it", R.string.zone_n, maxLength = 30) }),
        SettingGroup("delays", R.string.g5_delays, R.string.g5_delays_summary, listOf(
            NumberField("entryDelay", R.string.g5_entry_delay, 0.0, 300.0, 5.0, unit = SECONDS),
            NumberField("zoneDelay", R.string.g5_zone_delay, 0.0, 300.0, 5.0, unit = SECONDS),
        )),
        SettingGroup("siren", R.string.g5_siren, null, listOf(
            ChoiceField("sirenVolume", R.string.g5_siren_volume, listOf(
                Option("0", R.string.g5_volume_mute), Option("1", R.string.g5_volume_low),
                Option("2", R.string.g5_volume_high),
            )),
            NumberField("sirenTime", R.string.g5_siren_time, 1.0, 9.0, 1.0, unit = MINUTES),
        )),
        SettingGroup("rfid", R.string.g5_rfid, R.string.g5_rfid_summary, listOf(
            PhoneField("rfidSms", R.string.g5_rfid_sms),
        ) + (1..4).map { TextField("rfid$it", R.string.g5_rfid_n, maxLength = 30) }),
        SettingGroup("speedDial", R.string.g5_speed_dial, R.string.g5_speed_dial_summary,
            listOf(PhoneField("speedDial", R.string.g5_speed_dial_number))),
        SettingGroup("password", R.string.g5_password, R.string.g5_password_summary,
            listOf(TextField("password", R.string.g5_password_code, maxLength = 6, minLength = 4, digits = true, secret = true)),
            confirm = true),
        SettingGroup("language", R.string.g5_language, R.string.g5_language_summary,
            listOf(ChoiceField("language", R.string.g5_language, languages))),
    )

    /** The commands reading each group. */
    private val READS = mapOf(
        "tel" to listOf("5"), "sms" to listOf("6"), "zones" to (1..9).map { "9$it" },
        "delays" to listOf("11", "14"), "siren" to listOf("12"),
        "rfid" to listOf("7") + if (perTagRfid) (1..4).map { "10$it" } else listOf("10"),
        "speedDial" to listOf("8"), "password" to listOf("13"),
    )

    override val maintenance = listOf(
        MaintenanceAction("delSensors", R.string.g5_del_sensors, R.string.g5_del_sensors_desc, destructive = true),
        MaintenanceAction("delTags", R.string.g5_del_tags, R.string.g5_del_tags_desc, destructive = true),
        MaintenanceAction("delRemotes", R.string.g5_del_remotes, R.string.g5_del_remotes_desc, destructive = true),
        MaintenanceAction("reset", R.string.g5_reset, R.string.g5_reset_desc, destructive = true),
    )

    private val COMMANDS = mapOf(
        AlarmCommands.ARM to "1", AlarmCommands.DISARM to "0", AlarmCommands.HOME to "2",
        AlarmCommands.STATUS to "00", AlarmCommands.TALK to "3", AlarmCommands.MEMO to "4",
        "delSensors" to "21", "delTags" to "22", "delRemotes" to "23", "reset" to "0000",
    )

    override fun supports(key: String) = key in COMMANDS

    override fun label(command: String): CommandLabel? {
        val title = { id: String -> groups.first { it.id == id }.title }
        val action = mapOf(
            "1" to R.string.alarm_arm, "0" to R.string.alarm_disarm, "2" to R.string.alarm_home,
            "00" to R.string.alarm_status, "3" to R.string.alarm_talk, "4" to R.string.alarm_memo,
            "21" to R.string.g5_del_sensors, "22" to R.string.g5_del_tags, "23" to R.string.g5_del_remotes,
            "0000" to R.string.g5_reset, "lang" to R.string.g5_language,
        )
        action[command]?.let { return CommandLabel(it) }
        if (command.startsWith("set") && command.drop(3) in SLOTS) {
            return CommandLabel(title(groupOf(command.drop(3))), CommandLabel.Kind.WRITE)
        }
        if (command in SLOTS) return CommandLabel(title(groupOf(command)), CommandLabel.Kind.READ)
        return null
    }

    override fun command(device: Device, key: String, arg: String?): Outgoing? =
        COMMANDS[key]?.let { Outgoing(it, it) }

    override fun read(device: Device, group: SettingGroup): List<Outgoing> =
        READS[group.id].orEmpty().map { Outgoing(it, it) }

    /** Zone names (and tag names, one per message) can be read one at a time. */
    override fun readField(device: Device, group: SettingGroup, field: Field): Outgoing? {
        val cmd = READS[group.id].orEmpty().firstOrNull { SLOTS[it] == listOf(field.key) } ?: return null
        return if (READS.getValue(group.id).size > 2) Outgoing(cmd, cmd) else null
    }

    override fun write(device: Device, group: SettingGroup, values: Map<String, String>): WritePlan {
        if (group.id == "language") {
            val code = values["language"] ?: return WritePlan()
            return WritePlan(send = listOf(Outgoing(code, "lang")))
        }
        val send = mutableListOf<Outgoing>()
        val fetch = mutableMapOf<String, Map<String, String>>()
        for (cmd in READS[group.id].orEmpty()) {
            val keys = SLOTS[cmd] ?: continue
            if (keys.none { (values[it] ?: "") != (device.values[it] ?: "") }) continue
            val mine = keys.associateWith { values[it] ?: device.values[it] ?: "" }
            val template = templateFor(device, cmd)
            if (template != null) send += Outgoing(fill(cmd, template, mine), "set$cmd")
            else fetch[cmd] = mine
        }
        return WritePlan(send, fetch)
    }

    override fun complete(device: Device, command: String, values: Map<String, String>, template: String): Outgoing? =
        if (command in SLOTS) Outgoing(fill(command, template, values), "set$command") else null

    private fun fill(cmd: String, template: String, values: Map<String, String>): String =
        Template(template).fill(SLOTS.getValue(cmd).map { values[it] ?: "" })

    /**
     * The panel's template for [cmd]; for a zone name, also made from another zone's (they only
     * differ by the zone number).
     */
    internal fun templateFor(device: Device, cmd: String): String? {
        device.templates[cmd]?.let { return it }
        // A tag's message is another tag's with its number: "…tag RFID:\n1." → "…\n2."
        if (cmd.length == 3 && cmd.startsWith("10")) {
            for (other in '1'..'4') {
                val t = device.templates["10$other"] ?: continue
                val i = t.lastIndexOf("$other.")
                if (i >= 0) return t.substring(0, i) + cmd[2] + "." 
            }
            return null
        }
        if (cmd.length != 2 || cmd[0] != '9') return null
        // The same message, with the zone number in its label changed (the value is replaced
        // when filling it in)
        val zone = cmd[1]
        for (other in '1'..'9') {
            val t = device.templates["9$other"] ?: continue
            val i = t.indexOf(other)
            val colon = t.indexOfFirst { Template.isColon(it) }
            if (i < 0 || (colon >= 0 && i > colon)) continue
            return t.substring(0, i) + zone + t.substring(i + 1)
        }
        return null
    }

    override fun interpret(device: Device, text: String, command: String?): Interpretation {
        val body = Template.clean(text).trim()
        // Looked at with plain colons (the panel can use others); templates keep its own
        val lines = Template.plainColons(body).lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return Interpretation()

        // Status: the arm state, then the main settings
        // (its first line has no colon, unlike the templates, whose labels can contain the same words)
        if ((command == "00" || command == null) && lines.size >= 4 && ':' !in lines[0] &&
            armState(lines[0]) != null
        ) {
            return status(lines[0], lines.drop(1)).copy(matched = command == "00")
        }
        // The panel can also send the status as two messages: the arm state ("Sistema
        // disattivato."), then the settings ("Ritardo entrata e uscita: 0sec"...)
        if ((command == "00" || command == null) && isStatusDetails(lines)) {
            return status(null, lines).copy(matched = command == "00")
        }

        // A settings template
        if (command != null && command in SLOTS && body.any { Template.isColon(it) } && sameZone(command, lines[0])) {
            val keys = SLOTS.getValue(command)
            val slots = Template(body).slots
            if (slots.size >= keys.size) {
                return Interpretation(
                    matched = true,
                    values = keys.zip(slots).toMap(),
                    refreshed = setOf(groupOf(command)),
                    template = command to body,
                )
            }
        }
        if (command == null) guessTemplate(body)?.let { return interpret(device, text, it) }

        // "System armed." and the like
        if (lines.size == 1 && (command != null || !ALERT.containsMatchIn(lines[0]))) {
            armState(lines[0])?.let { state ->
                val answers = command in setOf("0", "1", "2", "00") || command == null
                return Interpretation(
                    matched = answers && command != null,
                    values = mapOf(STATE to state),
                    refreshed = setOf(Device.STATUS),
                )
            }
        }

        // Confirmations of settings, language, deletions (not replies to reading them)
        val changes = command != null && (command.startsWith("set") || command in setOf("lang", "21", "22", "23", "0000"))
        if (changes && CONFIRM.containsMatchIn(body)) {
            return Interpretation(matched = true)
        }
        // "3" and "4" are answered with a call, not an SMS; anything else is the panel's own
        return Interpretation(event = true)
    }

    private fun groupOf(command: String) =
        READS.entries.firstOrNull { command in it.value }?.key ?: command

    /**
     * Recognizes a template sent without being asked (e.g. asked for from another app, or a
     * command that wasn't waiting any more).
     */
    private fun guessTemplate(body: String): String? {
        val first = Template.plainColons(body.lineSequence().first().trim())
        return when {
            first.uppercase() == "TEL:" -> "5"
            first.uppercase() == "SMS:" -> "6"
            else -> zoneOf(first)?.let { "9$it" }
        }
    }

    /**
     * "Nome zona 1:", "Zone1 name:": a zone name's message, with its zone. Only with the colon:
     * an alarm from a zone with its default name is "Allarme zona 1".
     */
    private val ZONE_LABEL = Regex("""^[^:]*?\b(?:zon[ea])\s*([1-9])(?!\d)[^:\d]*:""", RegexOption.IGNORE_CASE)

    /** The zone of a zone name's message, from its first line (with plain colons). */
    private fun zoneOf(firstLine: String): String? = ZONE_LABEL.find(firstLine)?.groupValues?.get(1)

    /** Whether a zone name's message is for [command]'s zone (always true for the rest). */
    private fun sameZone(command: String, firstLine: String): Boolean {
        if (command.length != 2 || command[0] != '9') return true
        val zone = zoneOf(firstLine) ?: return true
        return zone == command.substring(1)
    }

    /** Lines like "Volume sirena: 2", "Ritardo singola zona: 8sec": the second half of a status. */
    private fun isStatusDetails(lines: List<String>): Boolean =
        lines.size >= 3 && lines.all { STATUS_LINE.matches(it) } &&
            lines.count { l -> STATUS_WORDS.any { it in l.lowercase() } } >= 3

    private val STATUS_LINE = Regex("""[^:]+:\s*\S*\d\S*""")
    private val STATUS_WORDS = listOf("delay", "ritardo", "volume", "siren", "password", "codice")

    private fun status(armLine: String?, rest: List<String>): Interpretation {
        val values = mutableMapOf<String, String>()
        armLine?.let { line -> armState(line)?.let { values[STATE] = it } }
        val positional = listOf("entryDelay", "zoneDelay", "sirenVolume", "sirenTime", "password")
        rest.forEachIndexed { i, line ->
            val colon = line.lastIndexOf(':')
            val raw = if (colon >= 0) line.substring(colon + 1).trim() else line
            val l = line.lowercase()
            val key = when {
                "password" in l || "codice" in l || "code" in l -> "password"
                "volume" in l -> "sirenVolume"
                "single" in l || "singola" in l || "zona" in l && "ritardo" in l && "entrata" !in l -> "zoneDelay"
                "entry" in l || "exit" in l || "entrata" in l || "uscita" in l -> "entryDelay"
                "ring" in l || "durata" in l || "suono" in l -> "sirenTime"
                else -> positional.getOrNull(i)
            } ?: return@forEachIndexed
            val value = if (key == "password") raw.filter { it.isDigit() }
            else Regex("""\d+""").find(raw)?.value
            if (!value.isNullOrEmpty()) values[key] = value
        }
        val refreshed = setOf("delays", "siren", "password") + if (armLine != null) setOf(Device.STATUS) else emptySet()
        return Interpretation(values = values, refreshed = refreshed)
    }

    /** The arm state a line reports, in English or Italian (and a few other languages). */
    internal fun armState(line: String): String? {
        val l = line.lowercase()
        return when {
            listOf("disarm", "disinser", "disattiv", "unscharf", "désarm", "desarm", "uitgeschakeld")
                .any { it in l } -> DISARMED
            listOf("home", "stay", "casa", "parzial", "perimetr", "intern").any { it in l } -> HOME_ARMED
            listOf("armed", "inserit", "attivat", "armat", "scharf", "armé", "ingeschakeld").any { it in l } -> ARMED
            else -> null
        }
    }

    /** Words of alarm messages, which can contain zone names like "Casa". */
    private val ALERT = Regex("alarm|allarm|sos|tamper|manomis|battery|batteria|power|alimentaz", RegexOption.IGNORE_CASE)

    private val CONFIRM = Regex("success|riuscit|successo|impostat|eseguit|ripristinat|restored|erfolgreich|réussi|geslaagd|hersteld|ok\\b", RegexOption.IGNORE_CASE)
}
