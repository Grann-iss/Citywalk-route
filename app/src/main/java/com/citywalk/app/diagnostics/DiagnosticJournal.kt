package com.citywalk.app.diagnostics

import android.content.Context
import android.os.Process
import android.os.SystemClock
import com.citywalk.app.BuildConfig
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Disposable debug-only event journal. It never participates in route transactions. */
class DiagnosticJournal(context: Context) {
    private val root = File(context.filesDir, "diagnostics").apply { if (BuildConfig.DIAGNOSTICS_ENABLED) mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<Command>(capacity = 512)
    private val dropped = AtomicLong(0)
    @Volatile var writerError: String? = null
        private set

    init { if (BuildConfig.DIAGNOSTICS_ENABLED) scope.launch { consume() } }

    fun attach(routeId: String) { send(Command.Attach(routeId)) }
    fun detach() { send(Command.Detach) }
    fun event(type: String, provider: String? = null, accuracy: Float? = null,
              callbackId: Long? = null, detail: String? = null) {
        if (!BuildConfig.DIAGNOSTICS_ENABLED) return
        send(Command.Event(System.currentTimeMillis(), SystemClock.elapsedRealtimeNanos(),
            Process.myPid(), type, provider, accuracy, callbackId, detail))
    }

    private fun send(command: Command) {
        if (BuildConfig.DIAGNOSTICS_ENABLED && queue.trySend(command).isFailure) dropped.incrementAndGet()
    }

    suspend fun lines(routeId: String): List<String> {
        if (!BuildConfig.DIAGNOSTICS_ENABLED) return emptyList()
        val barrier = CompletableDeferred<Unit>()
        queue.send(Command.Flush(barrier))
        barrier.await()
        val file = file(routeId)
        return if (file.exists()) file.readLines() else emptyList()
    }

    private fun file(routeId: String) = File(root, "${routeId.filter { it.isLetterOrDigit() || it == '-' }}.jsonl")

    private suspend fun consume() {
        var writer: BufferedWriter? = null
        val pending = ArrayDeque<Command.Event>()
        var lastFlush = SystemClock.elapsedRealtime()
        fun write(value: Command.Event) {
            val json = JSONObject()
                .put("wallMs", value.wallMs).put("elapsedNanos", value.elapsedNanos)
                .put("pid", value.pid).put("type", value.type)
            value.provider?.let { json.put("provider", it) }
            value.accuracy?.let { json.put("accuracyM", it) }
            value.callbackId?.let { json.put("callbackId", it) }
            value.detail?.let { json.put("detail", it) }
            writer?.append(json.toString())?.append('\n')
            if (value.type != "location_callback" && value.type != "room_write_ok" ||
                SystemClock.elapsedRealtime() - lastFlush >= 10_000) {
                writer?.flush(); lastFlush = SystemClock.elapsedRealtime()
            }
        }
        for (command in queue) try {
            when (command) {
                is Command.Attach -> {
                    writer?.flush(); writer?.close()
                    writer = FileOutputStream(file(command.routeId), true).bufferedWriter(Charsets.UTF_8)
                    pending.forEach(::write); pending.clear()
                    val skipped = dropped.getAndSet(0)
                    if (skipped > 0) write(Command.Event(System.currentTimeMillis(), SystemClock.elapsedRealtimeNanos(),
                        Process.myPid(), "diagnostic_events_dropped", detail = skipped.toString()))
                    writer?.flush()
                }
                Command.Detach -> { writer?.flush(); writer?.close(); writer = null }
                is Command.Event -> if (writer != null) write(command) else {
                    if (pending.size >= 100) pending.removeFirst()
                    pending.addLast(command)
                }
                is Command.Flush -> {
                    val skipped = dropped.getAndSet(0)
                    if (skipped > 0 && writer != null) write(Command.Event(System.currentTimeMillis(),
                        SystemClock.elapsedRealtimeNanos(), Process.myPid(),
                        "diagnostic_events_dropped", detail = skipped.toString()))
                    writer?.flush(); command.done.complete(Unit)
                }
            }
        } catch (error: Exception) {
            writerError = error.javaClass.simpleName
            if (command is Command.Flush) command.done.complete(Unit)
            writer?.runCatching { close() }; writer = null
        }
    }

    private sealed interface Command {
        data class Attach(val routeId: String) : Command
        data object Detach : Command
        data class Flush(val done: CompletableDeferred<Unit>) : Command
        data class Event(val wallMs: Long, val elapsedNanos: Long, val pid: Int, val type: String,
                         val provider: String? = null, val accuracy: Float? = null,
                         val callbackId: Long? = null, val detail: String? = null) : Command
    }
}
