// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ljlies.textremote.R
import io.github.ljlies.textremote.model.Device
import io.github.ljlies.textremote.model.DeviceType

/** Choosing the device a new home-screen widget controls. */
@Composable
fun WidgetConfigScreen(type: DeviceType, devices: List<Device>, onPick: (Device) -> Unit, onCancel: () -> Unit) {
    Scaffold(topBar = { Bar(stringResource(R.string.widget_choose), onBack = onCancel) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            if (devices.isEmpty()) Text(
                stringResource(if (type == DeviceType.ALARM) R.string.widget_none_alarm else R.string.widget_none_thermostat),
                modifier = Modifier.padding(24.dp), style = MaterialTheme.typography.bodyLarge,
            )
            devices.forEach { d ->
                val look = lookOf(d)
                ListItem(
                    headlineContent = { Text(d.name) },
                    supportingContent = { Text(summaryOf(d)) },
                    leadingContent = {
                        Box(Modifier.size(44.dp).background(look.container, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(look.icon, null, tint = look.content)
                        }
                    },
                    modifier = Modifier.clickableRow { onPick(d) },
                )
            }
        }
    }
}
