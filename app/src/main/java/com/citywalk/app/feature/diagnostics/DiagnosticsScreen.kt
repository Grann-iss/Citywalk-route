package com.citywalk.app.feature.diagnostics

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.citywalk.app.BuildConfig
import com.citywalk.app.CitywalkApp
import com.citywalk.app.data.local.RouteEntity
import com.citywalk.app.data.local.RouteMomentEntity
import com.citywalk.app.data.local.TrackPointEntity
import com.citywalk.app.diagnostics.DiagnosticJournal
import com.citywalk.app.domain.MotionStateEstimator
import com.citywalk.app.domain.ShadowTrackProcessor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray

@Composable
fun DiagnosticsScreen(route: RouteEntity, points: List<TrackPointEntity>, moments: List<RouteMomentEntity>, journal: DiagnosticJournal,
                      onClose: () -> Unit) {
    val context = LocalContext.current
    val accelerometer = (context.applicationContext as CitywalkApp).accelerometerCapture
    val scope = rememberCoroutineScope()
    var lines by remember(route.id) { mutableStateOf<List<String>>(emptyList()) }
    var refreshTick by remember(route.id) { mutableIntStateOf(0) }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var includeCoordinates by remember(route.id) { mutableStateOf(false) }
    var pendingCoordinateExport by remember(route.id) { mutableStateOf(false) }
    LaunchedEffect(route.id) {
        while (true) {
            lines = withContext(Dispatchers.IO) { journal.lines(route.id) }
            delay(5_000)
            refreshTick++
        }
    }
    val summary = remember(lines) { summarize(lines) }
    val sensorSamples = refreshTick.let { accelerometer.currentSamples }
    val sensorLastSampleMs = refreshTick.let { accelerometer.lastSampleWallMs }
    val sensorState = refreshTick.let { accelerometer.state }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            val withCoordinates = pendingCoordinateExport
            exportStatus = "正在导出…"
            exportStatus = try {
                withContext(Dispatchers.IO) {
                    accelerometer.awaitPersistence()
                    val database = (context.applicationContext as CitywalkApp).database
                    val sessions = database.recordingDao().captureSessions(route.id)
                    val windows = database.recordingDao().motionWindows(route.id)
                    val observations = database.recordingDao().liveObservations(route.id)
                    val live = com.citywalk.app.domain.LiveTrackFilter.run(points,windows,
                        com.citywalk.app.domain.SensorCompleteness.WINDOWS_WITH_STEPS,
                        database.recordingDao().trackSegments(route.id).associate { it.id to it.startReason },
                        observations.associate { it.sequence to it.windowEndNs })
                    val completeSensorWindows = windows.filter { it.sensorType != null && !it.partial }
                    val completeSeconds = completeSensorWindows.sumOf { (it.endElapsedNs - it.startElapsedNs) / 1e9 }
                    val actualSampleRateHz = if (completeSeconds > 0) completeSensorWindows.sumOf { it.sampleCount } / completeSeconds else null
                    val motionStates = MotionStateEstimator.estimate(windows)
                    val shadow = ShadowTrackProcessor.process(points, motionStates)
                    val events = journal.lines(route.id)
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        ZipOutputStream(stream).use { zip ->
                            fun entry(name: String, content: String) {
                                zip.putNextEntry(ZipEntry(name))
                                zip.write(content.toByteArray(Charsets.UTF_8))
                                zip.closeEntry()
                            }
                            entry("events.jsonl", events.joinToString("\n", postfix = if (events.isEmpty()) "" else "\n"))
                            entry("points.csv", buildString {
                                append("sequence,segmentId,source,accuracyM,recordedAtMs,receivedAtMs,elapsedRealtimeNanos,acceptedForDistance,rejectionReason,distanceFromPreviousMeters,speedMetersPerSecond,captureEpochId,receivedElapsedNanos,speedAccuracyMps")
                                if (withCoordinates) append(",latitude,longitude,coordinateSystem,altitudeMeters")
                                appendLine()
                                points.forEach { point ->
                                    val columns = listOf(point.sequence, point.trackSegmentId, point.sourceType,
                                        point.accuracyMeters ?: "", point.recordedAt, point.receivedAt,
                                        point.elapsedRealtimeNanos, point.acceptedForDistance,
                                        point.rejectionReason ?: "", point.distanceFromPreviousMeters,
                                        point.speedMetersPerSecond ?: "", point.captureEpochId ?: "",
                                        point.receivedElapsedNanos ?: "", point.speedAccuracyMps ?: "") + if (withCoordinates)
                                        listOf(point.latitude, point.longitude, point.coordinateSystem,
                                            point.altitudeMeters ?: "") else emptyList()
                                    appendLine(columns.joinToString(","))
                                }
                            })
                            entry("moments.jsonl", moments.joinToString("\n", postfix = if (moments.isEmpty()) "" else "\n") { moment ->
                                JSONObject()
                                    .put("id", moment.id)
                                    .put("sortOrder", moment.sortOrder)
                                    .put("recordedAtMs", moment.recordedAt)
                                    .put("createdAtMs", moment.createdAt)
                                    .put("content", moment.content ?: JSONObject.NULL)
                                    .put("latitude", if (withCoordinates) moment.latitude ?: JSONObject.NULL else JSONObject.NULL)
                                    .put("longitude", if (withCoordinates) moment.longitude ?: JSONObject.NULL else JSONObject.NULL)
                                    .put("coordinateSystem", if (withCoordinates) moment.coordinateSystem ?: JSONObject.NULL else JSONObject.NULL)
                                    .put("entrySource", moment.entrySource)
                                    .toString()
                            })
                            entry("live_observations.csv", "sequence,windowEndNs\n" + observations.joinToString("\n") { "${it.sequence},${it.windowEndNs}" })
                            entry("live_decisions.csv", "sequence,fromSequence,action,meters,reason,version\n" + live.edges.joinToString("\n") {
                                "${it.sequence},${it.fromSequence ?: ""},${it.action},${it.meters},${it.reason},${live.version}"
                            })
                            entry("live_transfers.csv", "fromSequence,toSequence,straightLineMeters,reason,creditedMeters\n" + live.displayTransfers.joinToString("\n") {
                                "${it.fromSequence},${it.toSequence},${it.straightLineMeters},${it.reason},0"
                            })
                            entry("motion_windows.csv", buildString {
                                appendLine("captureEpochId,startElapsedNs,endElapsedNs,sensorType,sampleCount,expectedCount,coverage,magnitudeMean,magnitudeStd,magnitudeMax,stepCount,stepAvailability,gapFlag,finalized,partial,featureVersion")
                                windows.forEach { w -> appendLine(listOf(w.captureEpochId,w.startElapsedNs,w.endElapsedNs,
                                    w.sensorType ?: "",w.sampleCount,w.expectedCount,w.coverage ?: "",w.magnitudeMean ?: "",
                                    w.magnitudeStd ?: "",w.magnitudeMax ?: "",w.stepCount ?: "",w.stepAvailability,
                                    w.gapFlag,w.finalized,w.partial,w.featureVersion).joinToString(",")) }
                            })
                            entry("motion_states.csv", buildString {
                                appendLine("captureEpochId,startElapsedNs,endElapsedNs,evidence,reason,featureVersion,stateVersion")
                                motionStates.forEach { s -> appendLine(listOf(s.captureEpochId,s.startElapsedNs,s.endElapsedNs,
                                    s.evidence,s.reason,s.featureVersion,s.stateVersion).joinToString(",")) }
                            })
                            entry("shadow_decisions.csv", buildString {
                                appendLine("sequence,trackSegmentId,baselineAccepted,baselineDistanceMeters,motionEvidence,areaStayCandidate,shadowAction,shadowEdgeKept,shadowDistanceMeters,reason,algorithmVersion")
                                shadow.forEach { d -> appendLine(listOf(d.sequence,d.trackSegmentId,d.baselineAccepted,
                                    d.baselineDistanceMeters,d.motionEvidence,d.areaStayCandidate,d.action,d.shadowEdgeKept,
                                    d.shadowDistanceMeters,d.reason,
                                    d.algorithmVersion).joinToString(",")) }
                            })
                            val accelerometerBytes = accelerometer.addToZip(route.id, zip)
                            accelerometer.addMotionSamplesToZip(route.id, sessions, zip, accelerometerBytes)
                            entry("manifest.json", JSONObject()
                                .put("schemaVersion", 2)
                                .put("routeId", route.id).put("generatedAtMs", System.currentTimeMillis())
                                .put("appVersion", BuildConfig.VERSION_NAME)
                                .put("deviceModel", Build.MODEL).put("androidApi", Build.VERSION.SDK_INT)
                                .put("coordinateExportRequested", withCoordinates)
                                .put("coordinatesIncluded", withCoordinates && (points.isNotEmpty() || moments.any { it.latitude != null && it.longitude != null }))
                                .put("trackPointCoordinatesIncluded", withCoordinates && points.isNotEmpty())
                                .put("momentCoordinatesIncluded", withCoordinates && moments.any { it.latitude != null && it.longitude != null })
                                .put("pointDistanceIncluded", true)
                                .put("pointCount", points.size)
                                .put("momentCount", moments.size)
                                .put("motionWindowCount", windows.size)
                                .put("motionActualSampleRateHz", actualSampleRateHz ?: JSONObject.NULL)
                                .put("motionStateVersion", 1)
                                .put("shadowAlgorithmVersion", 1)
                                .put("shadowMode", true)
                                .put("baselineDistanceMeters", points.sumOf { it.distanceFromPreviousMeters })
                                .put("shadowDecisionCount", shadow.size)
                                .put("shadowDistanceMeters", shadow.sumOf { it.shadowDistanceMeters })
                                .put("shadowConfig", JSONObject().put("stayLookbackMs",120000)
                                    .put("stayMinMs",60000).put("stayRadiusMeters",35)
                                    .put("lowMotionStd",0.25).put("movingStd",0.8)
                                    .put("minCoverage",0.8))
                                .put("captureSessions", JSONArray().apply { sessions.forEach { s -> put(JSONObject()
                                    .put("captureEpochId",s.id).put("bootId",s.bootId)
                                    .put("startElapsedNs",s.startElapsedNs).put("startWallMs",s.startWallMs)
                                    .put("endElapsedNs",s.endElapsedNs ?: JSONObject.NULL)
                                    .put("sensorType",s.sensorType ?: JSONObject.NULL)
                                    .put("sensorName",s.sensorName ?: JSONObject.NULL)
                                    .put("stepAvailable",s.stepAvailable)
                                    .put("stepPermissionGranted",s.stepPermissionGranted)
                                    .put("stepRegistered",s.stepRegistered)
                                    .put("failureReason",s.failureReason ?: JSONObject.NULL)) } })
                                .put("motionConfig", JSONObject().put("requestedHz",50).put("windowMs",5000)
                                    .put("latenessMs",2000).put("featureVersion",1))
                                .put("accelerometer", accelerometer.metadata(route.id)
                                    .put("csvBytes", accelerometerBytes))
                                .put("diagnosticWriterError", journal.writerError ?: JSONObject.NULL)
                                .put("note", "Screen and heartbeat events can be absent while a process is frozen.")
                                .toString(2))
                        }
                    } ?: error("cannot_open_destination")
                }
                "导出完成"
            } catch (error: Exception) { "导出失败：${error.javaClass.simpleName}" }
        }
    }
    val accepted = points.count { it.acceptedForDistance }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("定位诊断 · 测试版", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onClose) { Text("返回") }
        }
        Text("本次路线：${clock(route.startedAt)} · ${route.recordingStatus}")
        Spacer(Modifier.height(12.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                if (lines.isEmpty()) Text("本次路线没有诊断事件。旧版本路线仍可从原始点分析，不能把日志缺失视为零次回调。")
                Metric("前台服务", when (route.recordingStatus) {
                    "completed" -> "已结束"
                    "paused" -> "已暂停"
                    else -> when {
                        summary.foregroundDeclared && summary.lastHeartbeatMs != null &&
                            System.currentTimeMillis() - summary.lastHeartbeatMs < 90_000 -> "已启动且有近期心跳"
                        summary.foregroundDeclared && summary.lastHeartbeatMs == null &&
                            summary.lastForegroundMs != null && System.currentTimeMillis() - summary.lastForegroundMs < 90_000 -> "已启动，等待首个心跳"
                        else -> "状态未知（无近期心跳）"
                    }
                })
                Metric("最近前台化", summary.lastForegroundMs?.let(::clock) ?: "无")
                Metric("最近心跳", summary.lastHeartbeatMs?.let(::clock) ?: "无")
                Metric("进程 PID", summary.lastPid?.toString() ?: "无")
                Metric("原始定位回调", summary.callbacks.toString())
                Metric("Room 已落盘原始点", points.size.toString())
                Metric("本次途中记录", moments.size.toString())
                Metric("有效 / 过滤点", "$accepted / ${points.size - accepted}")
                Metric("写入成功 / 失败", "${summary.writesOk} / ${summary.writesFailed}")
                Metric("最近回调精度", summary.lastAccuracyM?.let { "约 ${it.toInt()} 米" } ?: "无")
                Metric("平均 / 最大回调间隔", if (summary.intervalCount == 0) "无"
                    else "${summary.intervalTotalMs / summary.intervalCount / 1000} / ${summary.maxIntervalMs / 1000} 秒")
                Metric("最近回调", summary.lastCallbackMs?.let(::clock) ?: "无")
                Metric("诊断写入异常", journal.writerError ?: "无")
                Metric("加速度实验", if (route.recordingStatus == "recording") sensorState else "当前未采集")
                Metric("本段传感器样本", sensorSamples.toString())
                Metric("最近传感器样本", sensorLastSampleMs.takeIf { it > 0 }?.let(::clock) ?: "无")
                Metric("本次传感器文件", if (accelerometer.hasFile(route.id)) "可导出" else "无")
                Metric("传感器写入异常", accelerometer.writerError ?: "无")
                Metric("最近运动窗口", accelerometer.lastWindow?.let { "${it.sampleCount}/${it.expectedCount} 样本 · 步伐 ${it.stepCount ?: "未知"}" } ?: "无")
                Text("回调间隔排除主动暂停；心跳是观测信号，不会唤醒被冻结的进程。", style = MaterialTheme.typography.bodySmall)
                Text("加速度为手机三轴原始值（含重力），只供离线实验；不参与步数、轨迹过滤或里程。", style = MaterialTheme.typography.bodySmall)
            }
        }
        Row {
            Checkbox(checked = includeCoordinates, onCheckedChange = { includeCoordinates = it })
            Text("包含经纬度（导出后可还原行走位置）")
        }
        exportStatus?.let { Text(it) }
        Button(onClick = {
            pendingCoordinateExport = includeCoordinates
            exporter.launch("citywalk-diagnostic-${route.startedAt}.zip")
        },
            modifier = Modifier.fillMaxWidth()) { Text("导出本次诊断 ZIP") }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(value)
    }
}

private data class Summary(
    val callbacks: Int = 0, val writesOk: Int = 0, val writesFailed: Int = 0,
    val lastHeartbeatMs: Long? = null, val lastCallbackMs: Long? = null,
    val lastAccuracyM: Double? = null, val lastPid: Int? = null,
    val foregroundDeclared: Boolean = false, val lastForegroundMs: Long? = null,
    val intervalTotalMs: Long = 0, val intervalCount: Int = 0, val maxIntervalMs: Long = 0,
)

private fun summarize(lines: List<String>): Summary {
    var callbacks = 0; var writesOk = 0; var writesFailed = 0
    var heartbeat: Long? = null; var callbackTime: Long? = null; var accuracy: Double? = null; var pid: Int? = null
    var foreground = false; var foregroundTime: Long? = null
    var previousElapsed: Long? = null; var total = 0L; var count = 0; var max = 0L
    for (line in lines) try {
        val event = JSONObject(line)
        val type = event.optString("type")
        val time = event.optLong("wallMs")
        pid = event.optInt("pid")
        when (type) {
            "recording_started", "recording_resumed", "recording_recovered" -> previousElapsed = null
            "recording_paused", "recording_finished", "service_destroyed" -> {
                previousElapsed = null; foreground = false
            }
            "foreground_started" -> { foreground = true; foregroundTime = time }
            "heartbeat" -> heartbeat = time
            "location_callback" -> {
                callbacks++; callbackTime = time
                if (event.has("accuracyM")) accuracy = event.optDouble("accuracyM")
                val elapsed = event.optLong("elapsedNanos")
                previousElapsed?.let {
                    val delta = (elapsed - it) / 1_000_000
                    if (delta > 0) { total += delta; count++; if (delta > max) max = delta }
                }
                previousElapsed = elapsed
            }
            "room_write_ok" -> writesOk++
            "room_write_failed" -> writesFailed++
        }
    } catch (_: Exception) { /* A partial line after a crash is ignored. */ }
    return Summary(callbacks, writesOk, writesFailed, heartbeat, callbackTime, accuracy, pid,
        foreground, foregroundTime, total, count, max)
}

private fun clock(ms: Long): String = SimpleDateFormat("M月d日 HH:mm:ss", Locale.CHINA).format(Date(ms))
