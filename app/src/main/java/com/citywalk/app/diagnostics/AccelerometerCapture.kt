package com.citywalk.app.diagnostics

import android.content.Context
import android.Manifest
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.os.Build
import android.provider.Settings
import com.citywalk.app.BuildConfig
import com.citywalk.app.data.local.CaptureSessionEntity
import com.citywalk.app.data.local.CitywalkDatabase
import com.citywalk.app.data.local.MotionWindowEntity
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Debug-only raw sensor experiment. Its output is never read by tracking or distance logic. */
class AccelerometerCapture(private val context: Context, private val journal: DiagnosticJournal,
                           private val database: CitywalkDatabase) : SensorEventListener {
    companion object {
        const val REQUESTED_PERIOD_US = 20_000 // Keep the 50 Hz experiment until field comparison.
        private const val FLUSH_INTERVAL_NS = 5_000_000_000L
        private const val MAX_REPORT_LATENCY_US = 1_000_000
    }

    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val stepSensor = manager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
    private val root = File(context.filesDir, "accelerometer-diagnostics")
    private val thread = HandlerThread("citywalk-motion").apply { start() }
    private val handler = Handler(thread.looper)
    private val dbQueue = Channel<DbCommand>(64)
    private val dbScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dbDrops = AtomicLong(0)
    @Volatile var currentEpochId: String? = null
        private set
    private var windows: MotionWindows? = null
    private var activeEpochId: String? = null
    private var stepRegistered = false
    private var stepFile: BufferedWriter? = null
    private val windowTick = object : Runnable {
        override fun run() {
            windows?.tick(SystemClock.elapsedRealtimeNanos())?.forEach(::saveWindow)
            if (activeEpochId != null) handler.postDelayed(this, 1_000)
        }
    }
    @Volatile var lastWindow: MotionWindowEntity? = null
        private set
    private var activeRouteId: String? = null // Accessed only on the sensor thread.
    private var writer: BufferedWriter? = null // Accessed only on the sensor thread.
    private var sampleCount = 0L
    private var lastFlushNs = 0L
    @Volatile var state: String = "未开始"
        private set
    @Volatile var currentSamples: Long = 0L
        private set
    @Volatile var lastSampleWallMs: Long = 0L
        private set
    @Volatile var writerError: String? = null
        private set

    init {
        dbScope.launch {
            for (command in dbQueue) try {
                when (command) {
                    is DbCommand.Start -> database.recordingDao().insertCaptureSession(command.value)
                    is DbCommand.Window -> database.recordingDao().insertMotionWindow(command.value)
                    is DbCommand.End -> database.recordingDao().captureSession(command.id)?.let {
                        database.recordingDao().updateCaptureSession(it.copy(endElapsedNs = command.endNs))
                    }
                    is DbCommand.Barrier -> command.done.complete(Unit)
                }
            } catch (error: Exception) {
                writerError = error.javaClass.simpleName
                journal.event("motion_room_write_failed", detail = error.javaClass.simpleName)
                if (command is DbCommand.Barrier) command.done.complete(Unit)
            }
        }
    }

    private sealed interface DbCommand {
        data class Start(val value: CaptureSessionEntity) : DbCommand
        data class Window(val value: MotionWindowEntity) : DbCommand
        data class End(val id: String, val endNs: Long) : DbCommand
        data class Barrier(val done: CompletableDeferred<Unit>) : DbCommand
    }
    private fun enqueue(command: DbCommand) {
        if (dbQueue.trySend(command).isFailure) {
            dbDrops.incrementAndGet()
            journal.event("motion_queue_overflow")
        }
    }

    suspend fun awaitPersistence() {
        val done = CompletableDeferred<Unit>()
        dbQueue.send(DbCommand.Barrier(done))
        done.await()
    }

    fun start(routeId: String, forceNewEpoch: Boolean = false) {
        val epochId = UUID.randomUUID().toString()
        val ready = CountDownLatch(1)
        handler.post {
            try {
            if (activeRouteId == routeId && activeEpochId != null && !forceNewEpoch) return@post
            stopOnThread()
            try {
                activeRouteId = routeId
                activeEpochId = epochId
                currentEpochId = epochId
                writerError = null
                val startNs = SystemClock.elapsedRealtimeNanos()
                val startWall = System.currentTimeMillis()
                val stepPermission = Build.VERSION.SDK_INT < 29 ||
                    context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
                val registered = sensor != null && runCatching { manager.registerListener(this, sensor,
                    REQUESTED_PERIOD_US, MAX_REPORT_LATENCY_US, handler) }.getOrDefault(false)
                stepRegistered = stepSensor != null && stepPermission &&
                    runCatching { manager.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_NORMAL,
                        handler) }.getOrDefault(false)
                windows = MotionWindows(routeId, epochId, startNs, if (registered) sensor?.type else null,
                    stepRegistered)
                handler.postDelayed(windowTick, 1_000)
                val bootId = runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT).toString() }
                    .getOrDefault("unknown")
                enqueue(DbCommand.Start(CaptureSessionEntity(epochId, routeId, bootId, startNs, startWall,
                    sensorType = if (registered) sensor?.type else null, sensorName = if (registered) sensor?.name else null,
                    stepAvailable = stepSensor != null, stepPermissionGranted = stepPermission,
                    stepRegistered = stepRegistered,
                    failureReason = if (registered) null else "accelerometer_unavailable_or_registration_failed")))
                if (BuildConfig.DIAGNOSTICS_ENABLED) {
                    root.mkdirs()
                    val file = file(routeId)
                    val needsHeader = !file.exists() || file.length() == 0L
                    writer = FileOutputStream(file, true).bufferedWriter(Charsets.UTF_8)
                    if (needsHeader) writer?.appendLine("sensorTimestampNanos,receivedElapsedNanos,receivedAtMs,xMetersPerSecondSquared,yMetersPerSecondSquared,zMetersPerSecondSquared,accuracy")
                    val steps = stepsFile(routeId)
                    val stepHeader = !steps.exists() || steps.length() == 0L
                    stepFile = FileOutputStream(steps, true).bufferedWriter(Charsets.UTF_8)
                    if (stepHeader) stepFile?.appendLine("captureEpochId,eventElapsedNs,receivedElapsedNs,receivedAtMs")
                }
                sampleCount = 0L
                currentSamples = 0L
                lastSampleWallMs = 0L
                lastFlushNs = startNs
                if (!registered) {
                    state = "加速度不可用，GPS 继续"
                    journal.event("accelerometer_registration_failed", detail = "epoch=$epochId")
                } else {
                    state = "采集中"
                    journal.event("accelerometer_started", detail = "epoch=$epochId;periodUs=$REQUESTED_PERIOD_US;step=$stepRegistered")
                }
                journal.event("step_detector_status", detail = "available=${stepSensor != null};permission=$stepPermission;registered=$stepRegistered")
            } catch (error: Exception) {
                writerError = error.javaClass.simpleName
                state = "采集失败"
                journal.event("accelerometer_error", detail = error.javaClass.simpleName)
                stopOnThread()
            }
            } finally { ready.countDown() }
        }
        if (!ready.await(2, TimeUnit.SECONDS)) journal.event("motion_start_timeout", detail = routeId)
    }

    fun stop() {
        handler.post { stopOnThread() }
    }

    private fun stopOnThread() {
        if (activeRouteId == null && writer == null) return
        val endNs = SystemClock.elapsedRealtimeNanos()
        handler.removeCallbacks(windowTick)
        manager.unregisterListener(this)
        windows?.flush(endNs)?.forEach(::saveWindow)
        val late = windows?.lateEvents ?: 0
        activeEpochId?.let { enqueue(DbCommand.End(it, endNs)) }
        try { writer?.flush(); writer?.close(); stepFile?.flush(); stepFile?.close() }
        catch (error: Exception) { writerError = error.javaClass.simpleName; journal.event("accelerometer_error", detail = error.javaClass.simpleName) }
        writer = null
        stepFile = null
        activeRouteId = null
        activeEpochId = null
        currentEpochId = null
        windows = null
        stepRegistered = false
        if (state == "采集中") state = "已停止"
        journal.event("accelerometer_stopped", detail = "samples=$sampleCount;late=$late;queueDrops=${dbDrops.get()}")
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (activeEpochId == null) return
        try {
            val receivedElapsedNs = SystemClock.elapsedRealtimeNanos()
            val receivedAtMs = System.currentTimeMillis()
            if (event.sensor.type == Sensor.TYPE_STEP_DETECTOR) {
                windows?.step(event.timestamp, receivedElapsedNs)?.forEach(::saveWindow)
                stepFile?.append(activeEpochId)?.append(',')?.append(event.timestamp.toString())?.append(',')
                    ?.append(receivedElapsedNs.toString())?.append(',')?.append(receivedAtMs.toString())?.append('\n')
                return
            }
            if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
            val x = event.values[0]; val y = event.values[1]; val z = event.values[2]
            windows?.acceleration(event.timestamp, receivedElapsedNs, x, y, z)?.forEach(::saveWindow)
            writer?.append(event.timestamp.toString())?.append(',')
                ?.append(receivedElapsedNs.toString())?.append(',')
                ?.append(receivedAtMs.toString())?.append(',')
                ?.append(x.toString())?.append(',')
                ?.append(y.toString())?.append(',')
                ?.append(z.toString())?.append(',')
                ?.append(event.accuracy.toString())?.append('\n')
            sampleCount++
            currentSamples = sampleCount
            lastSampleWallMs = receivedAtMs
            if (receivedElapsedNs - lastFlushNs >= FLUSH_INTERVAL_NS) {
                writer?.flush()
                stepFile?.flush()
                lastFlushNs = receivedElapsedNs
            }
        } catch (error: Exception) {
            writerError = error.javaClass.simpleName
            state = "写入失败"
            journal.event("accelerometer_error", detail = error.javaClass.simpleName)
            stopOnThread()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun saveWindow(value: MotionWindowEntity) {
        lastWindow = value
        enqueue(DbCommand.Window(value))
        journal.event("motion_window_finalized", detail = "epoch=${value.captureEpochId};start=${value.startElapsedNs};samples=${value.sampleCount};steps=${value.stepCount}")
    }

    /** Called from the export IO coroutine. A barrier flushes samples already delivered to the sensor thread. */
    fun addToZip(routeId: String, zip: ZipOutputStream): Long {
        if (!BuildConfig.DIAGNOSTICS_ENABLED) return 0L
        val barrier = CountDownLatch(1)
        if (!handler.post { try { if (activeRouteId == routeId) { writer?.flush(); stepFile?.flush() } } finally { barrier.countDown() } } ||
            !barrier.await(5, TimeUnit.SECONDS)) error("accelerometer_flush_timeout")
        val source = file(routeId)
        if (!source.exists()) return 0L
        val size = source.length()
        zip.putNextEntry(ZipEntry("accelerometer.csv"))
        source.inputStream().use { input ->
            val buffer = ByteArray(8192)
            var remaining = size
            while (remaining > 0) {
                val count = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                if (count < 0) error("accelerometer_file_truncated")
                zip.write(buffer, 0, count)
                remaining -= count
            }
        }
        zip.closeEntry()
        val steps = stepsFile(routeId)
        if (steps.exists()) {
            zip.putNextEntry(ZipEntry("step_events.csv"))
            steps.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        return size
    }

    /** New explicit epoch column, alongside the unchanged legacy accelerometer.csv. */
    fun addMotionSamplesToZip(routeId: String, sessions: List<CaptureSessionEntity>, zip: ZipOutputStream,
                              snapshotBytes: Long) {
        val source = file(routeId)
        if (!BuildConfig.DIAGNOSTICS_ENABLED || !source.exists()) return
        zip.putNextEntry(ZipEntry("motion_samples.csv"))
        zip.write("captureEpochId,sensorTimestampNanos,receivedElapsedNanos,receivedAtMs,xMetersPerSecondSquared,yMetersPerSecondSquared,zMetersPerSecondSquared,accuracy\n".toByteArray())
        val limited = object : FilterInputStream(source.inputStream()) {
            var remaining = snapshotBytes
            override fun read(): Int {
                if (remaining <= 0) return -1
                val value = super.read()
                if (value >= 0) remaining--
                return value
            }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (remaining <= 0) return -1
                val count = super.read(b, off, minOf(len.toLong(), remaining).toInt())
                if (count > 0) remaining -= count
                return count
            }
        }
        limited.bufferedReader().useLines { lines ->
            lines.drop(1).forEach { line ->
                val time = line.substringBefore(',').toLongOrNull()
                val epoch = sessions.firstOrNull { s -> time != null && time >= s.startElapsedNs &&
                    (s.endElapsedNs == null || time < s.endElapsedNs) }?.id.orEmpty()
                zip.write("$epoch,$line\n".toByteArray())
            }
        }
        zip.closeEntry()
    }

    fun metadata(routeId: String): JSONObject = JSONObject()
        .put("enabled", BuildConfig.DIAGNOSTICS_ENABLED)
        .put("filePresent", BuildConfig.DIAGNOSTICS_ENABLED && file(routeId).exists())
        .put("sensorType", "TYPE_ACCELEROMETER")
        .put("unit", "m/s^2, includes gravity")
        .put("requestedPeriodUs", REQUESTED_PERIOD_US)
        .put("maxReportLatencyUs", MAX_REPORT_LATENCY_US)
        .put("sensorName", sensor?.name ?: JSONObject.NULL)
        .put("sensorVendor", sensor?.vendor ?: JSONObject.NULL)
        .put("sensorMinDelayUs", sensor?.minDelay ?: JSONObject.NULL)
        .put("stepDetectorAvailable", stepSensor != null)
        .put("stepRegistered", stepRegistered)
        .put("queueDrops", dbDrops.get())
        .put("lateEvents", windows?.lateEvents ?: 0)
        .put("writerError", writerError ?: JSONObject.NULL)

    fun hasFile(routeId: String): Boolean = BuildConfig.DIAGNOSTICS_ENABLED && file(routeId).exists()

    private fun file(routeId: String): File = File(root,
        "${routeId.filter { it.isLetterOrDigit() || it == '-' }}.csv")
    private fun stepsFile(routeId: String): File = File(root,
        "${routeId.filter { it.isLetterOrDigit() || it == '-' }}-steps.csv")
}
