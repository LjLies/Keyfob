// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ljlies.textremote.data

import android.content.Context
import android.util.AtomicFile
import io.github.ljlies.textremote.driver.Drivers
import io.github.ljlies.textremote.driver.Outgoing
import io.github.ljlies.textremote.driver.SettingGroup
import io.github.ljlies.textremote.model.Device
import io.github.ljlies.textremote.model.LogEntry
import io.github.ljlies.textremote.model.Phone
import io.github.ljlies.textremote.model.SendStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

/**
 * The devices and their messages: what the screens show, and where SMS go out and come in.
 *
 * Everything is kept in memory and saved to JSON files in the app's private storage (the
 * devices' codes included: the app's storage isn't readable by other apps, and the app lock
 * guards the screens).
 */
class Repository(
    private val dir: File,
    private val sender: Sender,
    private val listener: Listener = object : Listener {},
    private val clock: () -> Long = System::currentTimeMillis,
    /** Whether received messages keep a record of how they were interpreted (debug builds). */
    private val trace: Boolean = false,
) {
    /** Sends an SMS for [entry]; reports back with [onSendStatus]. */
    fun interface Sender {
        fun send(device: Device, entry: LogEntry)
    }

    interface Listener {
        /** A device's state or settings changed (widgets, shortcuts). */
        fun devicesChanged(devices: List<Device>) {}
        /** A device sent a message on its own. */
        fun event(device: Device, entry: LogEntry) {}
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val io = Executors.newSingleThreadExecutor()
    private val lock = Any()

    private val _devices = MutableStateFlow(load(DEVICES, Device.serializer()))
    val devices: StateFlow<List<Device>> = _devices.asStateFlow()

    private val _log = MutableStateFlow(load(LOG, LogEntry.serializer()))
    val log: StateFlow<List<LogEntry>> = _log.asStateFlow()

    private fun <T> load(name: String, serializer: kotlinx.serialization.KSerializer<T>): List<T> = try {
        val f = AtomicFile(File(dir, name))
        if (!f.baseFile.exists()) emptyList()
        else json.decodeFromString(ListSerializer(serializer), String(f.readFully()))
    } catch (e: Exception) {
        android.util.Log.e("TextRemote", "Can't read $name", e)
        emptyList()
    }

    private fun <T> save(name: String, serializer: kotlinx.serialization.KSerializer<T>, items: List<T>) {
        io.execute {
            synchronized(this) {
                val f = AtomicFile(File(dir, name))
                val out = f.startWrite()
                try {
                    out.write(json.encodeToString(ListSerializer(serializer), items).toByteArray())
                    f.finishWrite(out)
                } catch (e: Exception) {
                    f.failWrite(out)
                    android.util.Log.e("TextRemote", "Can't write $name", e)
                }
            }
        }
    }

    /** Waits for pending writes (tests). */
    fun flush() {
        io.submit {}.get()
    }

    private var lastId = _log.value.maxOfOrNull { it.id } ?: 0L

    private fun nextId(): Long = synchronized(lock) {
        lastId = maxOf(lastId + 1, clock() * 1000)
        lastId
    }

    fun device(id: String?): Device? = _devices.value.firstOrNull { it.id == id }

    fun newId(): String = UUID.randomUUID().toString()

    private fun setDevices(list: List<Device>) {
        _devices.value = list
        save(DEVICES, Device.serializer(), list)
        listener.devicesChanged(list)
    }

    private fun setLog(list: List<LogEntry>) {
        // Keep the latest messages of each device
        val trimmed = list.groupBy { it.deviceId }.values
            .flatMap { it.sortedBy { e -> e.time }.takeLast(LOG_PER_DEVICE) }
            .sortedBy { it.time }
        _log.value = trimmed
        save(LOG, LogEntry.serializer(), trimmed)
    }

    private fun update(id: String, change: (Device) -> Device) = synchronized(lock) {
        val list = _devices.value
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return@synchronized null
        val updated = change(list[i])
        setDevices(list.toMutableList().also { it[i] = updated })
        updated
    }

    /** Adds or replaces a device's configuration (its known state is kept). */
    fun saveDevice(device: Device) = synchronized(lock) {
        val list = _devices.value
        val i = list.indexOfFirst { it.id == device.id }
        if (i < 0) setDevices(list + device)
        else {
            val old = list[i]
            // A different model's state and templates mean nothing
            val kept = if (Drivers.get(old.model)?.family == Drivers.get(device.model)?.family) device else device.copy(values = emptyMap(), updated = emptyMap(), templates = emptyMap(), pendingWrites = emptyMap())
            setDevices(list.toMutableList().also { it[i] = kept })
        }
    }

    /** The device's alerts so far were seen: its screen stops showing them. */
    fun dismissAlerts(id: String) {
        val latest = _log.value.filter { it.deviceId == id && it.event }.maxOfOrNull { it.time } ?: return
        update(id) { it.copy(alertsSeen = latest) }
    }

    fun deleteDevice(id: String) = synchronized(lock) {
        setDevices(_devices.value.filter { it.id != id })
        setLog(_log.value.filter { it.deviceId != id })
    }

    fun moveDevice(id: String, by: Int) = synchronized(lock) {
        val list = _devices.value.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + by
        if (i < 0 || j !in list.indices) return@synchronized
        list.add(j, list.removeAt(i))
        setDevices(list)
    }

    /** Replaces all devices (an import). */
    fun replaceAll(devices: List<Device>) = synchronized(lock) {
        setDevices(devices)
        setLog(_log.value.filter { e -> devices.any { it.id == e.deviceId } })
    }

    /** The devices as JSON, for setting up another phone. */
    fun exportJson(withCodes: Boolean): String =
        json.encodeToString(ListSerializer(Device.serializer()), _devices.value.map {
            it.copy(pin = if (withCodes) it.pin else "", pendingWrites = emptyMap())
        })

    /** Adds the devices in [text] (replacing those with the same id); returns how many. */
    fun importJson(text: String): Int = synchronized(lock) {
        val incoming = json.decodeFromString(ListSerializer(Device.serializer()), text)
            .filter { Drivers.get(it.model) != null }
        val ids = incoming.map { it.id }.toSet()
        setDevices(_devices.value.filter { it.id !in ids } + incoming)
        incoming.size
    }

    fun clearLog(deviceId: String) = synchronized(lock) {
        setLog(_log.value.filter { it.deviceId != deviceId })
    }

    // Sending

    /** Runs a control-screen action; false if the model has no such command. */
    fun command(deviceId: String, key: String, arg: String? = null): Boolean {
        val device = device(deviceId) ?: return false
        val out = Drivers.of(device).command(device, key, arg) ?: return false
        send(device, listOf(out))
        return true
    }

    /** Sends a message typed by hand. */
    fun sendRaw(deviceId: String, text: String) {
        val device = device(deviceId) ?: return
        send(device, listOf(Outgoing(text, RAW)))
    }

    fun readGroup(deviceId: String, group: SettingGroup) {
        val device = device(deviceId) ?: return
        send(device, Drivers.of(device).read(device, group))
    }

    fun readField(deviceId: String, group: SettingGroup, field: io.github.ljlies.textremote.driver.Field) {
        val device = device(deviceId) ?: return
        Drivers.of(device).readField(device, group, field)?.let { send(device, listOf(it)) }
    }

    /** Sends a group's new [values]; false if nothing changed. */
    fun writeGroup(deviceId: String, group: SettingGroup, values: Map<String, String>): Boolean {
        val device = device(deviceId) ?: return false
        val driver = Drivers.of(device)
        val plan = driver.write(device, group, values)
        if (plan.isEmpty) return false
        // What was sent is the best knowledge of the settings until the device says otherwise
        val shown = group.fields.map { it.key }.filter { it in values && !it.startsWith("new") }
        val updated = update(deviceId) { d ->
            d.copy(
                values = d.values + shown.associateWith { values.getValue(it) },
                pendingWrites = d.pendingWrites + plan.fetch,
                // A new panel language: its templates are worded differently
                templates = if (group.id == "language") emptyMap() else d.templates,
            )
        } ?: return false
        val fetches = plan.fetch.keys.map { cmd ->
            driver.read(updated, group).firstOrNull { it.command == cmd } ?: Outgoing(cmd, cmd)
        }
        send(updated, plan.send + fetches)
        return true
    }

    private fun send(device: Device, messages: List<Outgoing>) {
        if (messages.isEmpty()) return
        val now = clock()
        val entries = messages.mapIndexed { i, m ->
            LogEntry(id = nextId(), deviceId = device.id, time = now + i,
                incoming = false, text = m.text, status = SendStatus.SENDING, command = m.command)
        }
        synchronized(lock) { setLog(_log.value + entries) }
        entries.forEach { sender.send(device, it) }
    }

    fun onSendStatus(entryId: Long, status: SendStatus) = synchronized(lock) {
        val list = _log.value
        val i = list.indexOfFirst { it.id == entryId }
        if (i < 0) return@synchronized
        // Delivered is final: a late "sent" doesn't undo it
        if (list[i].status == SendStatus.DELIVERED && status == SendStatus.SENT) return@synchronized
        setLog(list.toMutableList().also { it[i] = it[i].copy(status = status) })
    }

    // Receiving

    /** Whether [from] is one of the devices. */
    fun deviceFor(from: String): Device? = _devices.value.firstOrNull { Phone.same(it.phone, from) }

    /**
     * A message from a device: matched to the oldest command still waiting for a reply (devices
     * answer in order), interpreted, and stored. Returns false if [from] isn't a device.
     */
    fun onSmsReceived(from: String, text: String, time: Long = clock()): Boolean {
        val pendingFollowUps = mutableListOf<Pair<Device, Outgoing>>()
        val result = synchronized(lock) {
            val device = deviceFor(from) ?: return false
            val driver = Drivers.of(device)
            val waiting = _log.value.filter {
                it.deviceId == device.id && !it.incoming && !it.replied && it.command != null &&
                    it.command != RAW && it.status != SendStatus.FAILED && time - it.time in -60_000..REPLY_WINDOW
            }.sortedBy { it.time }
            var answered: LogEntry? = null
            var meaning = driver.interpret(device, text, null)
            val notes = if (trace) StringBuilder() else null
            notes?.appendLine("model ${device.model}, received ${time}")
            notes?.appendLine("sent in the last 20 min:")
            _log.value.filter { it.deviceId == device.id && !it.incoming && time - it.time in -60_000..20 * 60_000 }.forEach {
                notes?.appendLine("  ${it.command} \"${it.text.replace("\n", "⏎")}\" ${it.status} replied=${it.replied} ${(time - it.time) / 1000}s ago")
            }
            notes?.appendLine("unasked → ${describe(meaning)}")
            for (w in waiting) {
                val m = driver.interpret(device, text, w.command)
                notes?.appendLine("as reply to ${w.command} → ${describe(m)}")
                if (m.matched) { answered = w; meaning = m; break }
            }
            // A reply to a raw message: the oldest one waiting
            if (answered == null) {
                val raw = _log.value.filter {
                    it.deviceId == device.id && !it.incoming && !it.replied && it.command == RAW && time - it.time in 0..REPLY_WINDOW
                }.minByOrNull { it.time }
                if (raw != null) { answered = raw; meaning = meaning.copy(event = false) }
            }

            var updated = device.copy(
                values = device.values + meaning.values,
                updated = device.updated + meaning.refreshed.associateWith { time },
                pin = meaning.newPin ?: device.pin,
            )
            meaning.template?.let { (cmd, t) ->
                updated = updated.copy(templates = updated.templates + (cmd to t))
                // A change was waiting for this template
                updated.pendingWrites[cmd]?.let { values ->
                    driver.complete(updated, cmd, values, t)?.let { pendingFollowUps += updated to it }
                    updated = updated.copy(
                        pendingWrites = updated.pendingWrites - cmd,
                        values = updated.values + values,
                    )
                }
            }
            update(device.id) { updated }

            // The rest of a reply in several messages answers the same command
            val continued = if (answered == null && !meaning.event) _log.value.lastOrNull {
                it.deviceId == device.id && it.incoming && it.command != null && time - it.time in 0..120_000
            }?.command else null
            val entry = LogEntry(id = nextId(), deviceId = device.id, time = time, incoming = true,
                text = text, event = meaning.event && answered == null, command = answered?.command ?: continued,
                trace = notes?.toString())
            setLog(_log.value.map { if (it.id == answered?.id) it.copy(replied = true) else it } + entry)
            updated to entry
        }
        pendingFollowUps.forEach { (d, o) -> send(d, listOf(o)) }
        if (result.second.event) listener.event(result.first, result.second)
        return true
    }

    private fun describe(m: io.github.ljlies.textremote.driver.Interpretation) =
        "matched=${m.matched} event=${m.event} error=${m.error} values=${m.values} template=${m.template?.first}"

    /**
     * Reads a received message again (after an update that understands it better): as the reply
     * to a command sent shortly before it, or as a message of the device's own. Returns whether
     * it now answers a command.
     */
    fun reinterpret(entryId: Long): Boolean = synchronized(lock) {
        val entry = _log.value.firstOrNull { it.id == entryId && it.incoming } ?: return false
        val device = device(entry.deviceId) ?: return false
        val driver = Drivers.of(device)
        val before = _log.value.filter {
            it.deviceId == device.id && !it.incoming && it.command != null && it.command != RAW &&
                entry.time - it.time in -60_000..REPLY_WINDOW
        }.sortedByDescending { it.time }
        var answered: LogEntry? = null
        var meaning = driver.interpret(device, entry.text, null)
        val notes = if (trace) StringBuilder("read again\nunasked → ${describe(meaning)}\n") else null
        for (o in before) {
            val m = driver.interpret(device, entry.text, o.command)
            notes?.appendLine("as reply to ${o.command} → ${describe(m)}")
            if (m.matched) { answered = o; meaning = m; break }
        }
        var updated = device.copy(
            values = device.values + meaning.values,
            updated = device.updated + meaning.refreshed.associateWith { entry.time },
        )
        meaning.template?.let { (cmd, t) -> updated = updated.copy(templates = updated.templates + (cmd to t)) }
        update(device.id) { updated }
        setLog(_log.value.map {
            when (it.id) {
                entry.id -> it.copy(event = meaning.event && answered == null, command = answered?.command,
                    trace = notes?.toString() ?: it.trace)
                answered?.id -> it.copy(replied = true)
                else -> it
            }
        })
        answered != null
    }

    /** The oldest message to [deviceId] still waiting for a reply, if recent. */
    fun awaiting(deviceId: String, log: List<LogEntry> = _log.value): LogEntry? {
        val now = clock()
        return log.filter {
            it.deviceId == deviceId && !it.incoming && !it.replied && it.status != SendStatus.FAILED &&
                now - it.time < AWAIT_SHOWN
        }.minByOrNull { it.time }
    }

    companion object {
        const val DEVICES = "devices.json"
        const val LOG = "log.json"
        const val RAW = "raw"
        const val LOG_PER_DEVICE = 300
        /** How long after a command a message counts as its reply. */
        const val REPLY_WINDOW = 15 * 60_000L
        /** How long the screens show a command as waiting for its reply. */
        const val AWAIT_SHOWN = 5 * 60_000L

        fun create(context: Context, sender: Sender, listener: Listener) =
            Repository(context.filesDir, sender, listener, trace = io.github.ljlies.textremote.BuildConfig.DEBUG)
    }
}
