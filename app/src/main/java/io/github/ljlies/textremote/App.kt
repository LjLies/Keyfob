// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import io.github.ljlies.textremote.data.AppSettings
import io.github.ljlies.textremote.data.Repository
import io.github.ljlies.textremote.model.Device
import io.github.ljlies.textremote.model.DeviceType
import io.github.ljlies.textremote.model.LogEntry
import io.github.ljlies.textremote.sms.SmsSender
import io.github.ljlies.textremote.widget.Widgets

class App : Application() {
    val repo: Repository by lazy {
        Repository.create(this, SmsSender(this), object : Repository.Listener {
            override fun devicesChanged(devices: List<Device>) {
                Widgets.updateAll(this@App)
                Shortcuts.update(this@App, devices)
            }

            override fun event(device: Device, entry: LogEntry) = Notifications.alert(this@App, device, entry)
        })
    }

    val settings by lazy { AppSettings(this) }

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
    }

    companion object {
        fun repo(context: Context) = (context.applicationContext as App).repo
        fun settings(context: Context) = (context.applicationContext as App).settings
    }
}

/** Intents opening a device's screen, from shortcuts, widgets and notifications. */
object Links {
    const val EXTRA_DEVICE = "device"
    /** A command to send (after confirming), from a widget button. */
    const val EXTRA_COMMAND = "command"

    fun device(context: Context, id: String, command: String? = null): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse("textremote://device/$id${command?.let { "/$it" } ?: ""}"))
            .setClass(context, MainActivity::class.java)
            .putExtra(EXTRA_DEVICE, id)
            .apply { if (command != null) putExtra(EXTRA_COMMAND, command) }
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
}

object Notifications {
    private const val ALERTS = "alerts"

    fun createChannels(context: Context) {
        val channel = NotificationChannel(ALERTS, context.getString(R.string.channel_alerts), NotificationManager.IMPORTANCE_HIGH)
            .apply { description = context.getString(R.string.channel_alerts_desc) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun alert(context: Context, device: Device, entry: LogEntry) {
        if (context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= 33
        ) return
        val open = PendingIntent.getActivity(context, device.id.hashCode(), Links.device(context, device.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        // On the lock screen, only that there's a message
        val public = NotificationCompat.Builder(context, ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(device.name)
            .setContentText(context.getString(R.string.alert_public))
            .build()
        val n = NotificationCompat.Builder(context, ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(device.name)
            .setContentText(entry.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(entry.text))
            .setWhen(entry.time)
            .setShowWhen(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(entry.id.toInt(), n)
    }
}

/** Home-screen shortcuts to each device: in the app icon's menu, and pinned ones. */
object Shortcuts {
    fun info(context: Context, device: Device, rank: Int = 0): ShortcutInfoCompat =
        ShortcutInfoCompat.Builder(context, device.id)
            .setShortLabel(device.name.ifBlank { context.getString(R.string.app_name) }.take(25))
            .setLongLabel(device.name.ifBlank { context.getString(R.string.app_name) })
            .setIcon(IconCompat.createWithResource(context, icon(device.type)))
            .setIntent(Links.device(context, device.id))
            .setRank(rank)
            .build()

    fun icon(type: DeviceType) = when (type) {
        DeviceType.ALARM -> R.mipmap.ic_shortcut_alarm
        DeviceType.THERMOSTAT -> R.mipmap.ic_shortcut_thermostat
    }

    fun canPin(context: Context) = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    fun pin(context: Context, device: Device) =
        ShortcutManagerCompat.requestPinShortcut(context, info(context, device), null)

    fun update(context: Context, devices: List<Device>) {
        try {
            val max = ShortcutManagerCompat.getMaxShortcutCountPerActivity(context).coerceAtMost(4)
            val infos = devices.take(max).mapIndexed { i, d -> info(context, d, i) }
            ShortcutManagerCompat.setDynamicShortcuts(context, infos)
            // Pinned ones follow renames, and stop working for deleted devices
            val pinned = ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED)
            val ids = devices.associateBy { it.id }
            pinned.filter { it.id in ids }.takeIf { it.isNotEmpty() }?.let { list ->
                ShortcutManagerCompat.updateShortcuts(context, list.map { info(context, ids.getValue(it.id)) })
            }
            val gone = pinned.map { it.id }.filter { it !in ids }
            if (gone.isNotEmpty()) ShortcutManagerCompat.disableShortcuts(context, gone, context.getString(R.string.shortcut_gone))
        } catch (e: Exception) {
            android.util.Log.w("TextRemote", "Shortcuts not updated", e)
        }
    }
}
