package com.citywalk.app.feature.history

import android.app.Activity
import android.net.Uri
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat
import com.citywalk.app.core.map.HistoryMap
import com.citywalk.app.core.map.HistoryViewport
import com.citywalk.app.BuildConfig
import com.citywalk.app.data.HistoryData
import com.citywalk.app.data.RecordingRepository
import com.citywalk.app.data.historyData
import com.citywalk.app.data.local.RouteEntity
import com.citywalk.app.data.readDiagnosticRoute
import com.citywalk.app.domain.ReplayAlgorithm
import com.citywalk.app.domain.LiveTrackFilter
import com.citywalk.app.domain.ReplayResult
import com.citywalk.app.domain.SensorCompleteness
import com.citywalk.app.domain.TrackReplay
import com.citywalk.app.domain.slice
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val green = com.citywalk.app.ui.theme.Moss

@Composable
fun HistoryScreen(routes: List<RouteEntity>, repository: RecordingRepository, mapEnabled: Boolean,
                  onClose: () -> Unit, initialRouteId: String? = null) {
    val context = LocalContext.current
    DisposableEffect(context) {
        val activity = context as? Activity
        val controller = activity?.let { WindowInsetsControllerCompat(it.window, it.window.decorView) }
        val previous = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = true
        onDispose {
            if (controller != null && previous != null) controller.isAppearanceLightStatusBars = previous
        }
    }
    val scope = rememberCoroutineScope()
    var selectedRouteId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initialRouteId) }
    var data by remember { mutableStateOf<HistoryData?>(null) }
    var runs by remember { mutableStateOf<Map<ReplayAlgorithm, ReplayResult>>(emptyMap()) }
    var algorithm by remember { mutableStateOf(ReplayAlgorithm.A) }
    var showBaselineOverlay by remember { mutableStateOf(false) }
    var range by remember { mutableStateOf(0f..1f) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var fullScreen by remember(data) { mutableStateOf(false) }
    var showDetails by remember(data) { mutableStateOf(true) }
    var showTools by remember(data) { mutableStateOf(false) }
    var fitRequest by remember(data) { mutableStateOf(0) }
    val viewport = remember(data) { HistoryViewport() }
    BackHandler(enabled = !fullScreen) {
        if(data != null) { data = null; selectedRouteId = null; runs = emptyMap() } else onClose()
    }
    BackHandler(enabled = fullScreen) {
        if (showTools) showTools = false else fullScreen = false
    }
    LaunchedEffect(selectedRouteId) {
        val id = selectedRouteId ?: return@LaunchedEffect
        loading = true; error = null; runs = emptyMap()
        try { data = withContext(Dispatchers.IO) { repository.historyData(context, id) } }
        catch (e: Exception) { error = "本机路线读取失败：${e.javaClass.simpleName}" }
        finally { loading = false }
    }
    LaunchedEffect(data) {
        val current = data ?: return@LaunchedEffect
        loading = true; runs = emptyMap(); algorithm = ReplayAlgorithm.A; range = 0f..1f
        showBaselineOverlay = false
        try {
            runs = withContext(Dispatchers.Default) {
                buildMap {
                    put(ReplayAlgorithm.A, TrackReplay.run(current.points, current.windows,
                        current.completeness, ReplayAlgorithm.A))
                    if (current.liveWatermarks.isNotEmpty() || (BuildConfig.DIAGNOSTICS_ENABLED && current.completeness != SensorCompleteness.NONE))
                        put(ReplayAlgorithm.LIVE, LiveTrackFilter.run(current.points,current.windows,
                            current.completeness,current.segmentReasons,current.liveWatermarks))
                    if (BuildConfig.DIAGNOSTICS_ENABLED && current.completeness != SensorCompleteness.NONE) {
                        put(ReplayAlgorithm.B, TrackReplay.run(current.points, current.windows,
                            current.completeness, ReplayAlgorithm.B))
                        put(ReplayAlgorithm.C, TrackReplay.run(current.points, current.windows,
                            current.completeness, ReplayAlgorithm.C))
                        put(ReplayAlgorithm.C2, TrackReplay.run(current.points, current.windows,
                            current.completeness, ReplayAlgorithm.C2, current.segmentReasons))
                        put(ReplayAlgorithm.C3, TrackReplay.run(current.points, current.windows,
                            current.completeness, ReplayAlgorithm.C3, current.segmentReasons))
                    }
                }
            }
            if (current.liveWatermarks.isNotEmpty()) algorithm = ReplayAlgorithm.LIVE
        } catch (e: Exception) { error = "轨迹计算失败：${e.javaClass.simpleName}" }
        finally { loading = false }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            loading = true; error = null; selectedRouteId = null; data = null; runs = emptyMap()
            try { data = withContext(Dispatchers.IO) { readDiagnosticRoute(context, uri) } }
            catch (e: Exception) { error = "诊断文件读取失败：${e.message ?: e.javaClass.simpleName}" }
            finally { loading = false }
        }
    }
    Column(Modifier.fillMaxSize().background(com.citywalk.app.ui.theme.WarmWhite).statusBarsPadding().navigationBarsPadding()) {
        if (!fullScreen) Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { if (data != null) { data = null; selectedRouteId = null; runs = emptyMap() } else onClose() }) {
                Text(if (data == null) "关闭" else "‹ 路线列表")
            }
            Text(if (data == null) "本机历史路线" else "路线回看", fontSize = 20.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            if (BuildConfig.DIAGNOSTICS_ENABLED)
                TextButton(onClick = { picker.launch(arrayOf("*/*")) }) { Text("打开诊断 ZIP") }
        }
        if (loading) CircularProgressIndicator(Modifier.padding(16.dp))
        if (error != null) Text(error!!, Modifier.padding(16.dp), color = Color(0xFFB35D32))
        val selected = data
        if (selected == null) {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                if (routes.isEmpty()) item { Text("本机暂无可见记录，可打开诊断 ZIP 回看。", Modifier.padding(16.dp)) }
                items(routes, key = { it.id }) { route ->
                    Card(Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable {
                        selectedRouteId = route.id; data = null
                    }) {
                        Column(Modifier.padding(16.dp)) {
                            Text(route.title, fontWeight = FontWeight.Bold)
                            Text("${date(route.startedAt)} · ${route.recordingStatus}", color = Color.Gray)
                            if (route.activeDurationMs > 0) Text("记录 ${duration(route.activeDurationMs)}")
                            Text("基线估算 ${meters(route.distanceMeters)} · ${route.lastSequence} 点")
                        }
                    }
                }
            }
        } else {
            val first = selected.points.minOfOrNull { it.receivedAt } ?: selected.route.startedAt
            val last = selected.points.maxOfOrNull { it.receivedAt } ?: first
            val from = first + ((last - first) * range.start).toLong()
            val to = first + ((last - first) * range.endInclusive).toLong()
            val sliced = remember(runs, from, to) { runs.mapValues { (_, run) -> run.slice(selected.points, from, to) } }
            val base = sliced[ReplayAlgorithm.A]
            val shown = sliced[algorithm]
            val multiSource = algorithm == ReplayAlgorithm.C2 || algorithm == ReplayAlgorithm.C3 || algorithm == ReplayAlgorithm.LIVE
            val moments = selected.moments.filter { it.recordedAt in from..to }
            val controls: @Composable () -> Unit = {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (option in sliced.keys) {
                        Button(onClick = { algorithm = option }, enabled = algorithm != option,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE4EFE9),
                                contentColor = Color(0xFF235A46), disabledContainerColor = Color(0xFF267454),
                                disabledContentColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 9.dp)) { Text(option.name) }
                    }
                }
                if (multiSource) TextButton(onClick = { showBaselineOverlay = !showBaselineOverlay }) {
                    Text(if (showBaselineOverlay) "隐藏 A 基线" else "叠加 A 基线")
                }
                Text("${date(from)} — ${date(to)}", fontWeight = FontWeight.Medium)
                RangeSlider(value = range, onValueChange = { range = it }, valueRange = 0f..1f,
                    modifier = Modifier.padding(horizontal = 24.dp))
                TextButton(onClick = { range = 0f..1f; fitRequest++ }) { Text("查看全程") }
            }
            LazyColumn(Modifier.fillMaxSize(), userScrollEnabled = !fullScreen) {
                if (!fullScreen) item(key = "detail") {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Text(selected.route.title, fontWeight = FontWeight.Bold, fontSize = 21.sp)
                        Text("${selected.source} · ${date(selected.route.startedAt)}", color = Color.Gray)
                        selected.durationMs?.let { Text("记录时长 ${duration(it)}") }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(shown?.let { "$algorithm  ${meters(it.distanceMeters)}" }.orEmpty(),
                                color = green, fontWeight = FontWeight.Bold)
                            TextButton(onClick = { showDetails = !showDetails }) {
                                Text(if (showDetails) "收起详情" else "展开详情")
                            }
                        }
                        if (showDetails) {
                        Text("数据：${when (selected.completeness) {
                            SensorCompleteness.NONE -> "仅 GPS"
                            SensorCompleteness.RAW_ACCEL_ONLY -> "原始加速度离线归窗"
                            SensorCompleteness.WINDOWS_NO_STEPS -> "运动窗口，未确认计步覆盖"
                            SensorCompleteness.WINDOWS_WITH_STEPS -> "运动窗口与计步"
                        }}")
                        Spacer(Modifier.height(10.dp))
                        Text(if (sliced.size == 1) "当前路线使用基础 GPS 过滤 A"
                            else "A 基础过滤 · B 原 P3 · C 多源优化 · C2 运动证据 · C3 混合出行 · LIVE 实时过滤（实验）", fontSize = 12.sp, color = Color.Gray)
                        controls()
                        if (selected.moments.isNotEmpty()) {
                            Text("按途中记录选片段", fontWeight = FontWeight.Bold)
                            val orderedMoments = selected.moments.sortedBy { it.recordedAt }
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                                orderedMoments.forEachIndexed { i, note ->
                                    val next = orderedMoments.getOrNull(i + 1)?.recordedAt ?: last
                                    TextButton(onClick = {
                                        val span = (last - first).coerceAtLeast(1)
                                        range = ((note.recordedAt - first).toFloat() / span).coerceIn(0f, 1f)..
                                            ((next - first).toFloat() / span).coerceIn(0f, 1f)
                                    }) { Text(clock(note.recordedAt) + "  " + (note.content?.take(9) ?: "途中记录"), maxLines = 1) }
                                }
                            }
                        }
                        if (shown != null && base != null) {
                            ReplayAlgorithm.entries.filter { it in sliced }.chunked(2).forEach { row ->
                                Row(Modifier.fillMaxWidth()) {
                                    row.forEach { option ->
                                        Text("${option.name} ${meters(sliced.getValue(option).distanceMeters)}",
                                            Modifier.weight(1f), fontSize = 17.sp,
                                            fontWeight = FontWeight.Bold, color = green)
                                    }
                                }
                            }
                            Text(when {
                                algorithm == ReplayAlgorithm.LIVE -> "绿色实线为可信轨迹；黄色实线仅连接已确认端点，不代表实际路径、不计距。短绿色补接也不计实测距离。"
                                multiSource -> "绿色实线为 $algorithm 保留轨迹，白色箭头表示方向。灰色虚线仅表示位置转移，不计距。蓝色标记为停留参考点。"
                                algorithm == ReplayAlgorithm.A -> "绿色实线为 GPS 基线，白色箭头表示方向。"
                                else -> "灰色为 A 轨迹，绿色为当前算法，断点和抑制段不连线。"
                            },
                                color = Color.Gray, fontSize = 12.sp)
                            if (algorithm == ReplayAlgorithm.LIVE && selected.liveWatermarks.isEmpty())
                                Text("旧数据缺少窗口到达记录，回放采用保守时序近似。",color=Color.Gray,fontSize=12.sp)
                            if (multiSource)
                                Text("停留候选 ${shown.stayCandidates.size} 段，确认 ${shown.stayCandidates.count { it.confirmed }} 段；位置转移 ${shown.displayTransfers.size} 段",
                                    color = Color.Gray, fontSize = 12.sp)
                        }
                        }
                    }
                }
                item(key = "map") {
                    if (mapEnabled && base != null && shown != null) {
                        val displayBase = when {
                            algorithm == ReplayAlgorithm.A -> shown.edges
                            multiSource && !showBaselineOverlay -> emptyList()
                            else -> base.edges
                        }
                        val size = if (fullScreen) Modifier.fillParentMaxSize() else Modifier.fillMaxWidth().height(380.dp)
                        Box(size) {
                            HistoryMap(selected.points, displayBase, shown.edges, shown.displayTransfers,
                                shown.stayCandidates, moments,
                                "${selected.route.id}-${algorithm.name}-$from-$to-${shown.version}-$showBaselineOverlay-$fitRequest",
                                viewport, Modifier.fillMaxSize())
                            Surface(Modifier.align(Alignment.TopEnd).padding(10.dp),
                                shape = MaterialTheme.shapes.large, shadowElevation = 3.dp, color = Color.White) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (fullScreen) {
                                        TextButton(onClick = { showTools = !showTools }) {
                                            Text(if (showTools) "收起" else "$algorithm · 筛选")
                                        }
                                        TextButton(onClick = { fitRequest++ }) { Text("适配路线") }
                                    }
                                    if (!fullScreen) TextButton(onClick = { fitRequest++ }) { Text("适配路线") }
                                    TextButton(onClick = { showTools = false; fullScreen = !fullScreen }) {
                                        Text(if (fullScreen) "退出全屏" else "全屏")
                                    }
                                }
                            }
                            if (fullScreen && showTools) {
                                Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = 280.dp),
                                    color = Color.White, shadowElevation = 6.dp) {
                                    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                                        Text("$algorithm  ${meters(shown.distanceMeters)}", color = green,
                                            fontWeight = FontWeight.Bold)
                                        controls()
                                    }
                                }
                            }
                        }
                    } else Text("地图未启用；距离与途中记录仍可查看。", Modifier.padding(16.dp))
                }
                if (!fullScreen && showDetails && multiSource && shown != null && shown.stayCandidates.isNotEmpty()) {
                    item { Text("停留候选记录", Modifier.padding(16.dp), fontWeight = FontWeight.Bold) }
                    val pointTimes = selected.points.associate { it.sequence to it.receivedAt }
                    items(shown.stayCandidates) { candidate ->
                        val start = pointTimes[candidate.startSequence]
                        val end = pointTimes[candidate.endSequence]
                        Text("${start?.let(::date) ?: candidate.startSequence} — ${end?.let(::date) ?: candidate.endSequence} · ${if (candidate.confirmed) "已确认抑制" else "证据不足，未抑制"}",
                            Modifier.padding(horizontal = 16.dp, vertical = 5.dp), fontSize = 12.sp)
                    }
                }
                if (!fullScreen && moments.isNotEmpty()) {
                    item { Text("途中记录", Modifier.padding(16.dp), fontWeight = FontWeight.Bold) }
                    items(moments, key = { it.id }) { note ->
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text(date(note.recordedAt), color = Color.Gray, fontSize = 12.sp)
                            note.content?.let { Text(it) }
                            selected.media.filter { it.momentId == note.id }.forEach { item ->
                                val bitmap = remember(item.localPath) {
                                    runCatching { BitmapFactory.decodeFile(item.localPath,
                                        BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() }.getOrNull()
                                }
                                if (bitmap != null) Image(bitmap, "途中照片", Modifier.fillMaxWidth().height(180.dp))
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

private fun date(ms: Long) = SimpleDateFormat("M月d日 HH:mm:ss", Locale.CHINA).format(Date(ms))
private fun clock(ms: Long) = SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(ms))
private fun duration(ms: Long): String {
    val sec = ms / 1000
    return "%02d:%02d:%02d".format(Locale.CHINA, sec / 3600, sec / 60 % 60, sec % 60)
}
private fun meters(value: Double) = "%.2f km".format(Locale.CHINA, value / 1000)
