// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.sms

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.util.Log
import io.github.ljlies.textremote.App
import io.github.ljlies.textremote.data.Repository
import io.github.ljlies.textremote.model.Device
import io.github.ljlies.textremote.model.LogEntry
import io.github.ljlies.textremote.model.SendStatus

/** Sends the commands with the phone's own SMS, on the device's SIM. */
class SmsSender(private val context: Context) : Repository.Sender {
    override fun send(device: Device, entry: LogEntry) {
        val repo = App.repo(context)
        if (context.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            repo.onSendStatus(entry.id, SendStatus.FAILED)
            return
        }
        try {
            val manager = manager(device.subscriptionId)
            val parts = manager.divideMessage(entry.text)
            val sent = ArrayList<PendingIntent>()
            val delivered = ArrayList<PendingIntent>()
            parts.indices.forEach { i ->
                // Only the last part's reports count (one status for the whole message)
                val last = i == parts.lastIndex
                sent += status(entry.id, if (last) SmsStatusReceiver.SENT else SmsStatusReceiver.IGNORE, i)
                delivered += status(entry.id, if (last) SmsStatusReceiver.DELIVERED else SmsStatusReceiver.IGNORE, i)
            }
            if (parts.size == 1) manager.sendTextMessage(device.phone, null, entry.text, sent[0], delivered[0])
            else manager.sendMultipartTextMessage(device.phone, null, parts, sent, delivered)
        } catch (e: Exception) {
            Log.e("TextRemote", "SMS not sent", e)
            repo.onSendStatus(entry.id, SendStatus.FAILED)
        }
    }

    private fun manager(subscriptionId: Int): SmsManager {
        val default = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java)
        else @Suppress("DEPRECATION") SmsManager.getDefault()
        if (subscriptionId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) return default
        return if (Build.VERSION.SDK_INT >= 31) default.createForSubscriptionId(subscriptionId)
        else @Suppress("DEPRECATION") SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
    }

    private fun status(entryId: Long, kind: String, part: Int): PendingIntent {
        val intent = Intent(context, SmsStatusReceiver::class.java)
            .setAction(kind)
            .setData(android.net.Uri.parse("textremote://sms/$entryId/$part"))
            .putExtra(SmsStatusReceiver.ENTRY, entryId)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
    }
}

/** Sent and delivered reports of the commands. */
class SmsStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(ENTRY, -1)
        if (id < 0) return
        val status = when (intent.action) {
            SENT -> if (resultCode == Activity.RESULT_OK) SendStatus.SENT else SendStatus.FAILED
            DELIVERED -> if (resultCode == Activity.RESULT_OK) SendStatus.DELIVERED else return
            else -> return
        }
        App.repo(context).onSendStatus(id, status)
    }

    companion object {
        const val ENTRY = "entry"
        const val SENT = "io.github.ljlies.textremote.SENT"
        const val DELIVERED = "io.github.ljlies.textremote.DELIVERED"
        const val IGNORE = "io.github.ljlies.textremote.IGNORE"
    }
}

/** Messages from the devices (the others are left to the messaging app alone). */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        // Parts of a long message come together; several messages can too
        messages.groupBy { it.originatingAddress ?: it.displayOriginatingAddress ?: "" }.forEach { (from, parts) ->
            if (from.isEmpty()) return@forEach
            val text = parts.joinToString("") { it.messageBody ?: "" }
            // The time of arrival, on the same clock as the commands' (the network's can differ)
            App.repo(context).onSmsReceived(from, text, System.currentTimeMillis())
        }
    }
}
