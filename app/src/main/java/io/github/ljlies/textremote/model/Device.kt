// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.model

import kotlinx.serialization.Serializable

/** The kinds of device the app has a control screen for. Each model of one is a driver. */
@Serializable
enum class DeviceType { ALARM, THERMOSTAT }

/**
 * A device the app controls by SMS, as configured on this phone.
 *
 * [values] holds what is known of the device's state and settings, under the keys its driver
 * defines (see the driver's setting groups); [updated] records when each setting group, or the
 * device's status ([STATUS]), was last reported by the device itself.
 */
@Serializable
data class Device(
    val id: String,
    val type: DeviceType,
    /** The driver's id. */
    val model: String,
    val name: String,
    val phone: String,
    /** The code some devices want at the start of each command; empty if none. */
    val pin: String = "",
    /** Which SIM sends the commands; -1 for the phone's default. */
    val subscriptionId: Int = -1,
    val values: Map<String, String> = emptyMap(),
    val updated: Map<String, Long> = emptyMap(),
    /**
     * Settings messages some devices send to be edited and sent back (by the command that asks
     * for them), so a change can be sent without asking for them again.
     */
    val templates: Map<String, String> = emptyMap(),
    /** Changes waiting for the device's template, by the command that asks for it. */
    val pendingWrites: Map<String, Map<String, String>> = emptyMap(),
    /** Alerts up to this time were dismissed from the device's screen. */
    val alertsSeen: Long = 0,
) {
    companion object {
        /** Key in [updated] for the device's status (armed, temperature...). */
        const val STATUS = "status"
    }
}

@Serializable
enum class SendStatus { NONE, SENDING, SENT, DELIVERED, FAILED }

/** One SMS to or from a device. */
@Serializable
data class LogEntry(
    val id: Long,
    val deviceId: String,
    val time: Long,
    val incoming: Boolean,
    val text: String,
    val status: SendStatus = SendStatus.NONE,
    /**
     * Outgoing: the driver's command it carried, matched against the replies. Incoming: the
     * command it answered.
     */
    val command: String? = null,
    /** Outgoing: whether the device has replied to it. */
    val replied: Boolean = false,
    /** Incoming: a message the device sent on its own (an alarm, a power failure...). */
    val event: Boolean = false,
    /** Incoming, in debug builds: how it was interpreted. */
    val trace: String? = null,
)
