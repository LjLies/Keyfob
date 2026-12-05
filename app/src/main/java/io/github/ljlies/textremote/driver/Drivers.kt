// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.driver

import io.github.ljlies.textremote.model.Device
import io.github.ljlies.textremote.model.DeviceType

/** The supported models. A new model is a new [Driver] listed here. */
object Drivers {
    val all: List<Driver> = listOf(EminentEM8610, ChuangoG5, VemerThermoGsm)

    fun of(type: DeviceType) = all.filter { it.type == type }

    fun get(id: String): Driver? = all.firstOrNull { it.id == id }

    fun of(device: Device): Driver = get(device.model) ?: all.first { it.type == device.type }
}
