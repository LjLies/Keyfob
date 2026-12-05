// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.driver

import androidx.annotation.StringRes
import io.github.ljlies.textremote.model.Device
import io.github.ljlies.textremote.model.DeviceType

/**
 * One model of device: what its SMS commands are and what its replies mean.
 *
 * The control screens are built for the device's [type]; a driver maps their actions (the
 * command keys in [AlarmCommands] and [ThermostatCommands]) to its own SMS, and describes its
 * settings as [SettingGroup]s, which the settings screen shows as forms.
 */
interface Driver {
    val id: String
    val type: DeviceType
    /** Models whose known state and settings mean the same (switching between them keeps them). */
    val family: String get() = id
    /** Brand and model, as printed on the device (not translated). */
    val modelName: String
    /** Label of the device code field when setting the device up, or null if it has none. */
    @get:StringRes val pinLabel: Int?
    @get:StringRes val pinHelp: Int?
    /** A note shown when setting the device up (how to prepare it), or null. */
    @get:StringRes val setupNote: Int?

    /**
     * How the device is set up, chosen with its name and number (e.g. the language of its
     * commands): stored in its values, not sent to it.
     */
    val setupFields: List<Field> get() = emptyList()

    val groups: List<SettingGroup>
    val maintenance: List<MaintenanceAction>

    /** What a command (as in [Outgoing.command]) is about, for the message log. */
    fun label(command: String): CommandLabel? = null

    /** Whether the control screen's action [key] exists on this model. */
    fun supports(key: String): Boolean

    /** The SMS for a control screen action, or null if the model has no such command. */
    fun command(device: Device, key: String, arg: String? = null): Outgoing?

    /** The SMS asking the device for the values of [group]. Empty if it can't be asked. */
    fun read(device: Device, group: SettingGroup): List<Outgoing>

    /**
     * The SMS asking for just [field], when reading the whole group takes several (zone names),
     * or null.
     */
    fun readField(device: Device, group: SettingGroup, field: Field): Outgoing? = null

    /**
     * What to send to change [group] to [values] (all of the group's keys, changed or not).
     * Devices whose settings are changed by editing a message they send first may need to be
     * asked for it: those commands are in [WritePlan.fetch], to be completed by [complete].
     */
    fun write(device: Device, group: SettingGroup, values: Map<String, String>): WritePlan

    /** The SMS finishing a change that waited for the template of [command]. */
    fun complete(device: Device, command: String, values: Map<String, String>, template: String): Outgoing?

    /**
     * What a message from the device means, as the reply to [command] (one the device hasn't
     * answered yet), or on its own when [command] is null. [Interpretation.matched] says whether
     * it is that command's reply.
     */
    fun interpret(device: Device, text: String, command: String?): Interpretation

    /** The message as shown in the log: the device code hidden. */
    fun mask(device: Device, text: String): String =
        if (device.pin.length >= 3) text.replace(device.pin, "•".repeat(device.pin.length)) else text
}

/** A command's name in the message log: [res] is a control action, or a setting read or changed. */
data class CommandLabel(@StringRes val res: Int, val kind: Kind = Kind.ACTION) {
    enum class Kind { ACTION, READ, WRITE }
}

/** An SMS to send, with the command it carries (matched against the reply). */
data class Outgoing(val text: String, val command: String)

data class WritePlan(
    val send: List<Outgoing> = emptyList(),
    /** Commands whose reply (a template) is needed first, with the values to fill in. */
    val fetch: Map<String, Map<String, String>> = emptyMap(),
) {
    val isEmpty get() = send.isEmpty() && fetch.isEmpty()
}

data class Interpretation(
    /** Whether the message is the reply to the command it was interpreted against. */
    val matched: Boolean = false,
    /** Values learned (or confirmed). */
    val values: Map<String, String> = emptyMap(),
    /** Setting groups (or [Device.STATUS]) now known as reported by the device. */
    val refreshed: Set<String> = emptySet(),
    /** A template for a later change: command to template text. */
    val template: Pair<String, String>? = null,
    /** Something the device reports on its own: notified. */
    val event: Boolean = false,
    /** The device refused the command. */
    val error: Boolean = false,
    /** The device's new code, now that it confirmed it. */
    val newPin: String? = null,
)

/** Control screen actions: alarm panels. */
object AlarmCommands {
    const val ARM = "arm"
    const val HOME = "home"
    const val DISARM = "disarm"
    const val STATUS = "status"
    /** The panel calls back so one can listen in and talk. */
    const val TALK = "talk"
    /** The panel calls back to record its alarm message. */
    const val MEMO = "memo"

    /** Value key of the arm state: [ARMED], [HOME_ARMED], [DISARMED]. */
    const val STATE = "state"
    const val ARMED = "armed"
    const val HOME_ARMED = "home"
    const val DISARMED = "disarmed"
}

/** Control screen actions: thermostats. */
object ThermostatCommands {
    const val INFO = "info"
    const val ON = "on"
    const val OFF = "off"
    const val HEAT = "heat"
    const val COOL = "cool"
    /** With the temperature as argument, e.g. "20.5". */
    const val SETPOINT = "setpoint"
    const val NIGHT_ON = "nightOn"
    const val NIGHT_OFF = "nightOff"

    // Value keys
    const val POWER = "power" // on / off
    const val MODE = "mode" // heat / cool
    const val SET = "set"
    const val INSIDE = "inside"
    const val OUTSIDE = "outside"
    const val CONTACT = "contact" // open / closed
    const val RELAY = "relay" // on / off
    const val MAINS = "mains" // yes / no
    const val SIGNAL = "signal" // percent
    const val CLOCK = "clock"
    const val NIGHT = "night" // on / off
}

sealed class Field(val key: String, @StringRes val label: Int)

class NumberField(
    key: String, label: Int,
    val min: Double, val max: Double, val step: Double = 1.0,
    val decimals: Int = 0,
    @StringRes val unit: Int? = null,
) : Field(key, label)

class ChoiceField(key: String, label: Int, val options: List<Option>) : Field(key, label)

class Option(val value: String, @StringRes val label: Int, val arg: Int? = null)

class TextField(
    key: String, label: Int,
    val maxLength: Int,
    val minLength: Int = 0,
    val digits: Boolean = false,
    val secret: Boolean = false,
) : Field(key, label)

class PhoneField(key: String, label: Int) : Field(key, label)

/** HH:MM. */
class TimeField(key: String, label: Int) : Field(key, label)

/** "on" or "off". */
class SwitchField(key: String, label: Int) : Field(key, label)

/** Positions in the device's own phonebook, comma-separated ("1,3"). */
class SlotsField(key: String, label: Int, val count: Int) : Field(key, label)

/** A form on the device settings screen: settings sent together. */
class SettingGroup(
    val id: String,
    @StringRes val title: Int,
    @StringRes val summary: Int? = null,
    val fields: List<Field>,
    /** Whether a change has to be confirmed (a code that could lock one out...). */
    val confirm: Boolean = false,
    /** Read with a command the device's manual doesn't document: it may not answer. */
    val tentativeRead: Boolean = false,
    /** Said when confirming a change (what can go wrong). */
    @StringRes val warning: Int? = null,
)

/** A one-off operation on the device settings screen. */
class MaintenanceAction(
    val key: String,
    @StringRes val label: Int,
    @StringRes val description: Int,
    val destructive: Boolean = false,
)
