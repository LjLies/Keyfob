// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ljlies.textremote.R
import kotlinx.coroutines.delay

/**
 * A PIN pad. [onPin] says whether the PIN is right (the pad clears and shakes off a wrong one);
 * [onBiometric], if given, offers the fingerprint (and is tried once at first).
 */
@Composable
fun LockScreen(
    title: String,
    onPin: (String) -> Boolean,
    onBiometric: (() -> Unit)?,
    blockedUntil: Long = 0,
    onCancel: (() -> Unit)? = null,
    minLength: Int = 4,
    submitLabel: String? = null,
) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val now = rememberNow(1000)
    val blocked = blockedUntil > now
    LaunchedEffect(Unit) { onBiometric?.invoke() }
    LaunchedEffect(wrong) { if (wrong) { delay(1500); wrong = false } }

    fun submit() {
        if (pin.length < minLength) return
        if (!onPin(pin)) wrong = true
        pin = ""
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.size(72.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Lock, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.height(16.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(16.dp))
            Text(
                when {
                    blocked -> stringResource(R.string.lock_blocked, ((blockedUntil - now) / 1000 + 1).toInt())
                    wrong -> stringResource(R.string.lock_wrong)
                    else -> "●".repeat(pin.length).ifEmpty { " " }
                },
                style = MaterialTheme.typography.headlineMedium,
                color = if (wrong || blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.height(48.dp),
            )
            Spacer(Modifier.height(16.dp))
            val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("bio", "0", "del"))
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    row.forEach { key ->
                        Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
                            when (key) {
                                "del" -> IconButton(onClick = { pin = pin.dropLast(1) }, modifier = Modifier.size(76.dp)) {
                                    Icon(Icons.AutoMirrored.Filled.Backspace, stringResource(R.string.lock_delete))
                                }
                                "bio" -> if (onBiometric != null) IconButton(onClick = onBiometric, modifier = Modifier.size(76.dp)) {
                                    Icon(Icons.Default.Fingerprint, stringResource(R.string.lock_biometric), Modifier.size(36.dp))
                                }
                                else -> FilledTonalButton(
                                    onClick = {
                                        if (!blocked && pin.length < 8) {
                                            pin += key
                                            // Without a submit button, a full-length PIN goes by itself
                                            if (submitLabel == null && pin.length >= minLength) {
                                                if (onPin(pin)) pin = "" else if (pin.length == 8) { wrong = true; pin = "" }
                                            }
                                        }
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.size(76.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                                ) { Text(key, style = MaterialTheme.typography.headlineSmall) }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (onCancel != null) androidx.compose.material3.TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
                if (submitLabel != null) androidx.compose.material3.Button(onClick = ::submit, enabled = pin.length >= minLength) {
                    Text(submitLabel)
                }
            }
        }
    }
}
