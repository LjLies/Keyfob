// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.text.format.DateUtils
import android.view.View
import android.widget.RemoteViews
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import io.github.ljlies.textremote.App
import io.github.ljlies.textremote.Links
import io.github.ljlies.textremote.R
import io.github.ljlies.textremote.driver.AlarmCommands
import io.github.ljlies.textremote.driver.ThermostatCommands
import io.github.ljlies.textremote.model.Device
import io.github.ljlies.textremote.model.DeviceType
import io.github.ljlies.textremote.ui.TextRemoteTheme
import io.github.ljlies.textremote.ui.WidgetConfigScreen
import io.github.ljlies.textremote.ui.alarmStateLabel
import io.github.ljlies.textremote.ui.temperature

/** Which device each widget controls. */
object Widgets {
    private fun prefs(context: Context) = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    fun deviceOf(context: Context, widgetId: Int): String? = prefs(context).getString("$widgetId", null)

    fun assign(context: Context, widgetId: Int, deviceId: String) =
        prefs(context).edit().putString("$widgetId", deviceId).apply()

    fun forget(context: Context, widgetIds: IntArray) =
        prefs(context).edit().apply { widgetIds.forEach { remove("$it") } }.apply()

    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        for (cls in listOf(AlarmWidget::class.java, ThermostatWidget::class.java)) {
            val ids = manager.getAppWidgetIds(ComponentName(context, cls))
            ids.forEach { update(context, manager, it) }
        }
    }

    fun update(context: Context, manager: AppWidgetManager, widgetId: Int) {
        val device = App.repo(context).device(deviceOf(context, widgetId))
        val provider = manager.getAppWidgetInfo(widgetId)?.provider?.className
        val views = when {
            device == null -> empty(context, widgetId)
            device.type == DeviceType.ALARM && provider == AlarmWidget::class.java.name -> alarm(context, device, widgetId)
            device.type == DeviceType.THERMOSTAT && provider == ThermostatWidget::class.java.name -> thermostat(context, device, widgetId)
            else -> empty(context, widgetId)
        }
        manager.updateAppWidget(widgetId, views)
    }

    private fun open(context: Context, device: Device, widgetId: Int, command: String?, slot: Int) =
        PendingIntent.getActivity(context, widgetId * 16 + slot, Links.device(context, device.id, command),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun updated(context: Context, device: Device): String {
        val t = device.updated[Device.STATUS] ?: return context.getString(R.string.state_never)
        return DateUtils.getRelativeTimeSpanString(t, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
    }

    private fun empty(context: Context, widgetId: Int) = RemoteViews(context.packageName, R.layout.widget_empty).apply {
        val configure = android.content.Intent(context, WidgetConfigActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            .setData(android.net.Uri.parse("textremote://widget/$widgetId"))
        setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, widgetId * 16 + 15, configure,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    }

    private fun alarm(context: Context, device: Device, widgetId: Int) =
        RemoteViews(context.packageName, R.layout.widget_alarm).apply {
            val state = device.values[AlarmCommands.STATE]
            setTextViewText(R.id.name, device.name)
            setTextViewText(R.id.state, context.getString(alarmStateLabel(state)))
            setTextViewText(R.id.updated, updated(context, device))
            setImageViewResource(R.id.state_icon, when (state) {
                AlarmCommands.ARMED -> R.drawable.ic_lock
                AlarmCommands.HOME_ARMED -> R.drawable.ic_home
                AlarmCommands.DISARMED -> R.drawable.ic_lock_open
                else -> R.drawable.ic_help
            })
            setOnClickPendingIntent(R.id.widget_root, open(context, device, widgetId, null, 0))
            setOnClickPendingIntent(R.id.arm, open(context, device, widgetId, AlarmCommands.ARM, 1))
            setOnClickPendingIntent(R.id.home, open(context, device, widgetId, AlarmCommands.HOME, 2))
            setOnClickPendingIntent(R.id.disarm, open(context, device, widgetId, AlarmCommands.DISARM, 3))
        }

    private fun thermostat(context: Context, device: Device, widgetId: Int) =
        RemoteViews(context.packageName, R.layout.widget_thermostat).apply {
            val v = device.values
            val on = v[ThermostatCommands.POWER] == "on"
            setTextViewText(R.id.name, device.name)
            setTextViewText(R.id.inside, v[ThermostatCommands.INSIDE]?.let { temperature(it) } ?: "–")
            setTextViewText(R.id.state, when (v[ThermostatCommands.POWER]) {
                "on" -> context.getString(R.string.thermo_widget_on, v[ThermostatCommands.SET]?.let { temperature(it) } ?: "–")
                "off" -> context.getString(R.string.thermo_off)
                else -> context.getString(R.string.state_unknown)
            })
            setTextViewText(R.id.updated, updated(context, device))
            setViewVisibility(R.id.flame, if (v[ThermostatCommands.RELAY] == "on") View.VISIBLE else View.GONE)
            setTextViewText(R.id.power_label, context.getString(if (on) R.string.thermo_turn_off else R.string.thermo_turn_on))
            setOnClickPendingIntent(R.id.widget_root, open(context, device, widgetId, null, 0))
            setOnClickPendingIntent(R.id.power, open(context, device, widgetId,
                if (on) ThermostatCommands.OFF else ThermostatCommands.ON, 1))
            setOnClickPendingIntent(R.id.refresh, open(context, device, widgetId, ThermostatCommands.INFO, 2))
        }
}

open class DeviceWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { Widgets.update(context, manager, it) }
    }

    override fun onDeleted(context: Context, ids: IntArray) = Widgets.forget(context, ids)
}

class AlarmWidget : DeviceWidget()
class ThermostatWidget : DeviceWidget()

/** Asks which device a new widget controls. */
class WidgetConfigActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(RESULT_CANCELED, android.content.Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val manager = AppWidgetManager.getInstance(this)
        val type = if (manager.getAppWidgetInfo(widgetId)?.provider?.className == ThermostatWidget::class.java.name)
            DeviceType.THERMOSTAT else DeviceType.ALARM
        val devices = App.repo(this).devices.value.filter { it.type == type }
        setContent {
            TextRemoteTheme {
                WidgetConfigScreen(type, devices, onPick = { device ->
                    Widgets.assign(this, widgetId, device.id)
                    Widgets.update(this, manager, widgetId)
                    setResult(RESULT_OK, android.content.Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                    finish()
                }, onCancel = { finish() })
            }
        }
    }
}
