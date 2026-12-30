package com.citywalk.app.data

import android.content.Context
import android.net.Uri
import com.citywalk.app.data.local.CaptureSessionEntity
import com.citywalk.app.data.local.MediaEntity
import com.citywalk.app.data.local.MotionWindowEntity
import com.citywalk.app.data.local.RouteEntity
import com.citywalk.app.data.local.RouteMomentEntity
import com.citywalk.app.data.local.TrackPointEntity
import com.citywalk.app.diagnostics.MotionWindows
import com.citywalk.app.domain.SensorCompleteness
import java.io.File
import java.util.UUID
import java.util.zip.ZipFile
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import org.json.JSONObject

data class HistoryData(val route: RouteEntity, val points: List<TrackPointEntity>,
                       val windows: List<MotionWindowEntity>, val moments: List<RouteMomentEntity>,
                       val media: List<MediaEntity>, val completeness: SensorCompleteness,
                       val source: String, val durationMs: Long?,
                       val segmentReasons: Map<String, String> = emptyMap(),
                       val liveWatermarks: Map<Long,Long> = emptyMap())

suspend fun RecordingRepository.historyData(context: Context, id: String): HistoryData? {
    val route = route(id).first() ?: return null
    val points = points(id).first()
    val moments = moments(id).first()
    val media = media(id).first()
    val sessions = captureSessions(id)
    val segmentReasons = trackSegments(id).associate { it.id to it.startReason }
    var windows = motionWindows(id)
    var derivedRaw = false
    if (windows.isEmpty()) {
        val raw = File(context.filesDir, "accelerometer-diagnostics/${id.filter { it.isLetterOrDigit() || it == '-' }}.csv")
        if (raw.exists()) {
            derivedRaw = true
            windows = raw.bufferedReader().use { reader -> extractRawWindows(reader, id, sessions) }
        }
    }
    val complete = completeness(windows, sessions, derivedRaw)
    return HistoryData(route, alignLegacy(points, windows), windows, moments, media, complete,
        "本机记录", route.activeDurationMs, segmentReasons, liveObservations(id).associate { it.sequence to it.windowEndNs })
}

/** Reads an external archive without modifying it or importing rows into Room. */
fun readDiagnosticRoute(context: Context, uri: Uri): HistoryData {
    val temp = File.createTempFile("citywalk-replay-", ".zip", context.cacheDir)
    try {
        context.contentResolver.openInputStream(uri)?.use { input -> temp.outputStream().use { input.copyTo(it) } }
            ?: error("无法读取诊断文件")
        ZipFile(temp).use { zip ->
            fun lines(name: String): List<String> = zip.getEntry(name)?.let { entry ->
                zip.getInputStream(entry).bufferedReader().use { it.readLines() }
            }.orEmpty()
            val manifest = lines("manifest.json").joinToString("\n").takeIf { it.isNotBlank() }?.let(::JSONObject)
            val pointRows = csvRows(lines("points.csv"))
            require(pointRows.isNotEmpty()) { "诊断文件没有轨迹点" }
            require(pointRows.first()["latitude"].orEmpty().isNotBlank()) { "诊断文件未包含坐标" }
            val id = manifest?.optString("routeId")?.takeIf { it.isNotBlank() }
                ?: "zip-${UUID.randomUUID()}"
            val points = pointRows.map { r ->
                val seq = r.long("sequence") ?: error("缺少点序")
                TrackPointEntity("zip-$seq", id, r["segmentId"].orEmpty().ifBlank { "zip-segment" },
                    seq, r.double("latitude") ?: error("缺少纬度"),
                    r.double("longitude") ?: error("缺少经度"), r["coordinateSystem"].orEmpty().ifBlank { "WGS84" },
                    r["source"].orEmpty(), r.float("accuracyM"), r.float("speedMetersPerSecond"),
                    r.double("altitudeMeters"), r.long("recordedAtMs") ?: 0L,
                    r.long("receivedAtMs") ?: 0L, r.long("elapsedRealtimeNanos") ?: 0L,
                    r["acceptedForDistance"] == "true", r["rejectionReason"]?.ifBlank { null },
                    r.double("distanceFromPreviousMeters") ?: 0.0, r["captureEpochId"]?.ifBlank { null },
                    r.long("receivedElapsedNanos"), r.float("speedAccuracyMps"))
            }.sortedBy { it.sequence }
            val segmentStarts = points.groupBy { it.trackSegmentId }.mapValues { (_, rows) ->
                rows.minOf { it.receivedAt }
            }
            val segmentEvents = lines("events.jsonl").mapNotNull { line ->
                runCatching { JSONObject(line) }.getOrNull()?.takeIf { it.optString("type") == "track_segment_started" }
                    ?.let { it.optLong("wallMs") to it.optString("detail") }
            }
            val firstSegment = points.first().trackSegmentId
            val segmentReasons = segmentStarts.mapNotNull { (segmentId, start) ->
                if (segmentId == firstSegment) segmentId to "start"
                else segmentEvents.minByOrNull { abs(it.first - start) }?.takeIf {
                    abs(it.first - start) <= 15_000 && it.second.isNotBlank()
                }?.let { segmentId to it.second }
            }.toMap()
            val sessions = mutableListOf<CaptureSessionEntity>()
            manifest?.optJSONArray("captureSessions")?.let { array ->
                for (i in 0 until array.length()) {
                    val s = array.getJSONObject(i)
                    sessions += CaptureSessionEntity(s.optString("captureEpochId").ifBlank { s.optString("id") }, id,
                        s.optString("bootId"), s.optLong("startElapsedNs"), s.optLong("startWallMs"),
                        s.optLong("endElapsedNs").takeIf { it > 0 }, s.optInt("sensorType").takeIf { it > 0 },
                        s.optString("sensorName"), s.optBoolean("stepAvailable"),
                        s.optBoolean("stepPermissionGranted"), s.optBoolean("stepRegistered"))
                }
            }
            var windows = csvRows(lines("motion_windows.csv")).map { r ->
                val epoch = r["captureEpochId"].orEmpty()
                val start = r.long("startElapsedNs") ?: 0L
                MotionWindowEntity("$epoch-$start", id, epoch, start, r.long("endElapsedNs") ?: 0L,
                    r.int("sensorType"), r.int("sampleCount") ?: 0, r.int("expectedCount") ?: 0,
                    r.double("coverage"), r.double("magnitudeMean"), r.double("magnitudeStd"),
                    r.double("magnitudeMax"), r.int("stepCount"), r["stepAvailability"].orEmpty(),
                    r["gapFlag"] == "true", r["finalized"] != "false", r["partial"] == "true",
                    r.int("featureVersion") ?: 1)
            }
            val rawOnly = windows.isEmpty() && (zip.getEntry("motion_samples.csv") != null || zip.getEntry("accelerometer.csv") != null)
            if (rawOnly) {
                val entry = zip.getEntry("motion_samples.csv") ?: zip.getEntry("accelerometer.csv")
                windows = zip.getInputStream(entry).bufferedReader().use { extractRawWindows(it, id, sessions) }
            }
            val moments = lines("moments.jsonl").mapNotNull { line ->
                runCatching { JSONObject(line) }.getOrNull()?.let { j ->
                    RouteMomentEntity(j.optString("id").ifBlank { UUID.randomUUID().toString() }, id,
                        j.optString("content").ifBlank { null }, j.optLong("recordedAtMs"),
                        j.optLong("createdAtMs"), j.optDouble("latitude").takeIf { it.isFinite() },
                        j.optDouble("longitude").takeIf { it.isFinite() }, j.optString("coordinateSystem").ifBlank { null },
                        j.optString("entrySource").ifBlank { "recording" }, j.optInt("sortOrder"))
                }
            }.sortedBy { it.recordedAt }
            val start = points.minOf { it.receivedAt }
            val end = points.maxOf { it.receivedAt }
            val duration = sessions.sumOf { s -> ((s.endElapsedNs ?: s.startElapsedNs) - s.startElapsedNs).coerceAtLeast(0) / 1_000_000 }
                .takeIf { it > 0 }
            val route = RouteEntity(id, "诊断回放", recordingStatus = "completed", startedAt = start,
                endedAt = end, activeDurationMs = duration ?: 0L,
                distanceMeters = points.sumOf { it.distanceFromPreviousMeters }, lastSequence = points.last().sequence)
            return HistoryData(route, alignLegacy(points, windows), windows, moments, emptyList(),
                completeness(windows, sessions, rawOnly), "诊断 ZIP", duration, segmentReasons,
                csvRows(lines("live_observations.csv")).associate { (it.long("sequence") ?: 0L) to (it.long("windowEndNs") ?: 0L) })
        }
    } finally { temp.delete() }
}

private fun completeness(windows: List<MotionWindowEntity>, sessions: List<CaptureSessionEntity>, rawOnly: Boolean): SensorCompleteness =
    when {
        windows.isEmpty() -> SensorCompleteness.NONE
        rawOnly -> SensorCompleteness.RAW_ACCEL_ONLY
        windows.any { it.stepCount != null && it.stepAvailability == "REGISTERED" } -> SensorCompleteness.WINDOWS_WITH_STEPS
        else -> SensorCompleteness.WINDOWS_NO_STEPS
    }

private fun alignLegacy(points: List<TrackPointEntity>, windows: List<MotionWindowEntity>): List<TrackPointEntity> {
    val synthetic = windows.firstOrNull()?.captureEpochId?.takeIf { it.startsWith("raw-") } ?: return points
    val first = windows.minOf { it.startElapsedNs }
    val last = windows.maxOf { it.endElapsedNs }
    return points.map { p -> if (p.captureEpochId == null && p.elapsedRealtimeNanos in first..last)
        p.copy(captureEpochId = synthetic) else p }
}

private fun extractRawWindows(reader: java.io.BufferedReader, routeId: String,
                              sessions: List<CaptureSessionEntity>): List<MotionWindowEntity> {
    val header = reader.readLine()?.split(',') ?: return emptyList()
    fun column(name: String) = header.indexOf(name)
    val timeCol = column("sensorTimestampNanos")
    val receivedCol = column("receivedElapsedNanos")
    val epochCol = column("captureEpochId")
    val xCol = column("xMetersPerSecondSquared")
    val yCol = column("yMetersPerSecondSquared")
    val zCol = column("zMetersPerSecondSquared")
    if (timeCol < 0 || xCol < 0 || yCol < 0 || zCol < 0) return emptyList()
    val reducers = mutableMapOf<String, MotionWindows>()
    val output = mutableListOf<MotionWindowEntity>()
    val lastNs = mutableMapOf<String, Long>()
    reader.forEachLine { line ->
        val v = line.split(',')
        val t = v.getOrNull(timeCol)?.toLongOrNull() ?: return@forEachLine
        val epoch = v.getOrNull(epochCol)?.ifBlank { null }
            ?: sessions.firstOrNull { t >= it.startElapsedNs && (it.endElapsedNs == null || t < it.endElapsedNs) }?.id
            ?: "raw-$routeId"
        val reducer = reducers.getOrPut(epoch) {
            MotionWindows(routeId, epoch, sessions.firstOrNull { it.id == epoch }?.startElapsedNs ?: t,
                1, false)
        }
        output += reducer.acceleration(t, v.getOrNull(receivedCol)?.toLongOrNull() ?: t,
            v.getOrNull(xCol)?.toFloatOrNull() ?: return@forEachLine,
            v.getOrNull(yCol)?.toFloatOrNull() ?: return@forEachLine,
            v.getOrNull(zCol)?.toFloatOrNull() ?: return@forEachLine)
        lastNs[epoch] = t
    }
    reducers.forEach { (epoch, reducer) -> output += reducer.flush(lastNs.getValue(epoch) + 1) }
    return output.sortedWith(compareBy({ it.captureEpochId }, { it.startElapsedNs }))
}

private fun csvRows(lines: List<String>): List<Map<String, String>> {
    if (lines.isEmpty()) return emptyList()
    val header = lines.first().removePrefix("\uFEFF").split(',')
    return lines.drop(1).filter { it.isNotBlank() }.map { line ->
        header.zip(line.split(',', limit = header.size)).toMap()
    }
}
private fun Map<String, String>.long(name: String) = get(name)?.toLongOrNull()
private fun Map<String, String>.int(name: String) = get(name)?.toIntOrNull()
private fun Map<String, String>.double(name: String) = get(name)?.toDoubleOrNull()
private fun Map<String, String>.float(name: String) = get(name)?.toFloatOrNull()
