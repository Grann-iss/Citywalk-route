package com.citywalk.app.feature.record

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import com.citywalk.app.ui.theme.Matcha
import com.citywalk.app.ui.theme.OnMatcha
import com.citywalk.app.ui.theme.SurfaceSoft
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.amap.api.maps.MapsInitializer
import com.citywalk.app.core.map.TrackMap
import com.citywalk.app.data.local.RouteEntity
import com.citywalk.app.data.local.TrackPointEntity
import com.citywalk.app.feature.record.RecordViewModel
import com.citywalk.app.feature.record.locationStatus
import com.citywalk.app.feature.diagnostics.DiagnosticsScreen
import com.citywalk.app.service.TrackingService
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

import com.citywalk.app.MainActivity
import com.citywalk.app.CitywalkApp
import com.citywalk.app.BuildConfig

private val Green = com.citywalk.app.ui.theme.Moss
private val Ink = com.citywalk.app.ui.theme.Ink

@Composable
fun RecordScreen(vm: RecordViewModel, onOpenHistory: () -> Unit, onOpenReference: () -> Unit,
                 onOrganize: (String) -> Unit, command: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val active by vm.active.collectAsState()
    val selected by vm.selected.collectAsState()
    val points by vm.points.collectAsState()
    val liveSnapshot by vm.liveTrack.collectAsState()
    val liveTrack = liveSnapshot?.takeIf { it.first == selected?.id }?.second
    val moments by vm.moments.collectAsState()
    val media by vm.media.collectAsState()
    val recent by vm.recent.collectAsState()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1_000); now = System.currentTimeMillis() } }
    var mapEnabled by rememberSaveable { mutableStateOf(context.getSharedPreferences("map", 0).getBoolean("agreed", false)) }
    var showPrivacy by remember { mutableStateOf(false) }
    var showNote by remember { mutableStateOf(false) }
    var showEnd by remember { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var finishToOrganize by rememberSaveable { mutableStateOf(true) }
    var finishTarget by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(selected?.id, selected?.recordingStatus, finishTarget) {
        val id = finishTarget
        if(id != null && selected?.id == id && selected?.recordingStatus == "completed") {
            finishTarget = null
            if (finishToOrganize) onOrganize(id) else onOpenHistory()
        }
    }
    var showDiagnostics by remember { mutableStateOf(false) }
    BackHandler(enabled = showDiagnostics) { showDiagnostics = false }
    var message by remember { mutableStateOf<String?>(null) }
    var recenterToken by remember { mutableIntStateOf(0) }
    var pendingRecenter by remember { mutableStateOf(false) }
    val activity = context as MainActivity
    val liveFix = activity.liveFix
    LaunchedEffect(liveFix?.receivedAt, pendingRecenter) {
        if (pendingRecenter && liveFix != null && System.currentTimeMillis() - liveFix.receivedAt <= 30_000) {
            recenterToken++
            pendingRecenter = false
        }
    }
    val hasLocationPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val locatePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true) { pendingRecenter = true; activity.startLocationPreview() }
        else message = "需要精确位置权限才能显示当前位置"
    }
    val motionPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        command(TrackingService.START) // A refusal disables steps, never GPS recording.
    }
    fun startWithMotionPermission() {
        if (Build.VERSION.SDK_INT >= 29 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED)
            motionPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        else command(TrackingService.START)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true) { activity.startLocationPreview(); startWithMotionPermission() }
        else message = "需要精确位置权限才能记录轨迹"
    }
    fun start() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
            startWithMotionPermission()
        else permissionLauncher.launch(buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION); add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray())
    }

    Box(Modifier.fillMaxSize().background(Color(0xFFE9EFEB))) {
        if (mapEnabled && BuildConfig.AMAP_KEY_CONFIGURED) {
            TrackMap(points, moments, liveFix, recenterToken, Modifier.fillMaxSize(), liveTrack)
        } else {
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("地图待启用", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.height(8.dp))
                Text(if (!BuildConfig.AMAP_KEY_CONFIGURED) "尚未配置高德 Android Key" else "同意高德地图隐私说明后显示底图；本地记录仍可进行")
                if (BuildConfig.AMAP_KEY_CONFIGURED) TextButton(onClick = { showPrivacy = true }) { Text("启用高德地图") }
            }
        }
        if (mapEnabled && BuildConfig.AMAP_KEY_CONFIGURED) {
            Column(Modifier.align(Alignment.TopEnd).padding(top = 64.dp, end = 16.dp),
                horizontalAlignment = Alignment.End) {
                Surface(shape = RoundedCornerShape(16.dp), color = Color.White, shadowElevation = 4.dp) {
                    Text(when {
                        !hasLocationPermission -> "未授权定位"
                        liveFix == null || pendingRecenter -> "正在定位"
                        now - liveFix.receivedAt > 30_000 -> "定位已过期"
                        liveFix.accuracyMeters == null -> "定位精度未知"
                        liveFix.accuracyMeters > 50 -> "定位较弱 · 约 ${liveFix.accuracyMeters.toInt()} m"
                        else -> "当前位置 · 约 ${liveFix.accuracyMeters.toInt()} m"
                    }, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = Ink, fontSize = 13.sp)
                }
                Spacer(Modifier.height(8.dp))
                Surface(shape = RoundedCornerShape(16.dp), color = Color.White, shadowElevation = 4.dp) {
                    Text("◎ 回到当前位置", Modifier.clickable {
                        if (hasLocationPermission) {
                            if (liveFix != null && now - liveFix.receivedAt <= 30_000) recenterToken++
                            else { pendingRecenter = true; activity.startLocationPreview() }
                        }
                        else locatePermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }.padding(horizontal = 12.dp, vertical = 10.dp), color = Green, fontSize = 14.sp)
                }
            }
        }
        Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            shadowElevation = 12.dp, color = Color.White) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().heightIn(min = 210.dp, max = 500.dp).verticalScroll(rememberScrollState()).padding(22.dp)) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(38.dp, 5.dp)
                    .background(Color(0xFFCBD4CE), RoundedCornerShape(5.dp)))
                Spacer(Modifier.height(20.dp))
                val current = active != null && active?.id == selected?.id
                when {
                    current && selected?.recordingStatus == "recording" -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("● 记录中", color = Green, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            TextButton(onClick = { expanded = !expanded }) { Text(if(expanded) "收起 ↓" else "途中记录(${moments.size}) ↑", color = Green) }
                        }
                        if(expanded) {
                            if(moments.isEmpty()) Text("还没记下什么，点击「记一下」留住街角风景。", fontSize = 12.sp)
                            moments.take(3).forEach { note -> Surface(color=SurfaceSoft, shape=RoundedCornerShape(12.dp),modifier=Modifier.fillMaxWidth().padding(vertical=3.dp)) {
                                Text(note.content ?: "照片或位置记录",Modifier.padding(12.dp),maxLines=2,overflow=TextOverflow.Ellipsis)
                            } }
                        }
                        Stats(selected!!, now, liveTrack?.distanceMeters)
                        if(liveTrack?.edges?.lastOrNull { it.reason != "network_source" }?.reason == "awaiting_consistent_fixes")
                            Text("正在确认定位恢复，轨迹稍后显示", color = Color.Gray, fontSize = 12.sp)
                        Status(selected!!, points, now)
                        if (locationStatus(selected!!, points, now).canRetry)
                            TextButton(onClick = { command(TrackingService.RETRY) }) { Text("重新尝试定位") }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            TextButton(onClick = { showNote = true }) { Text("＋ 记一下", color = Green) }
                            Button(onClick = { command(TrackingService.PAUSE) }, modifier=Modifier.size(72.dp), shape=CircleShape, colors = ButtonDefaults.buttonColors(containerColor = Matcha, contentColor=OnMatcha)) { Text("暂停") }
                            TextButton(onClick = { showEnd = true }) { Text("□ 结束", color = Ink) }
                        }
                    }
                    current && selected?.recordingStatus == "paused" -> {
                        Text("Ⅱ 记录已暂停", color = Ink, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Stats(selected!!, now, liveTrack?.distanceMeters)
                        Button(onClick = { command(TrackingService.RESUME) }, modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Matcha, contentColor = OnMatcha)) { Text("继续记录") }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(onClick = { showNote = true }) { Text("记一下") }
                            TextButton(onClick = { showEnd = true }) { Text("结束本次记录") }
                        }
                        Text("暂停期间不计入记录时长和移动距离", color = Color.Gray)
                    }
                    else -> {
                        Text("记录一次城市漫游", color = Ink, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                        Spacer(Modifier.height(12.dp))
                        Surface(color=SurfaceSoft, shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth().clickable(onClick=onOpenReference)) {
                            Text("选择一条路线作为参考（可选）  ›",Modifier.padding(16.dp),color=Green,fontSize=13.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = ::start, modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Matcha, contentColor = OnMatcha)) { Text("开始记录") }
                        Text("开始后将记录实际轨迹，结束后可回看这次漫游", color = Color.Gray, fontSize = 13.sp)
                    }
                }
                if (active != null && !current) TextButton(onClick = vm::showActive) { Text("返回当前记录") }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("途中记录 · ${moments.size} 条", modifier = Modifier.clickable { if (moments.isNotEmpty()) message = moments.joinToString("\n") { it.content ?: "照片或地点" } })
                    if (BuildConfig.DIAGNOSTICS_ENABLED && selected != null)
                        Text("诊断", color = Green, modifier = Modifier.clickable { showDiagnostics = true })
                    Text("本机记录", color = Green, modifier = Modifier.clickable { onOpenHistory() })
                }
                if (moments.isNotEmpty()) Text(moments.first().content ?: "照片或位置记录", maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.Gray)
            }
        }
    }

    if (showPrivacy) AlertDialog(onDismissRequest = { showPrivacy = false }, title = { Text("启用高德地图") },
        text = { Text("高德地图会处理设备和位置信息以加载底图、显示本机轨迹。请阅读高德地图隐私政策后决定是否启用。") },
        confirmButton = { TextButton(onClick = {
            MapsInitializer.updatePrivacyShow(context, true, true)
            MapsInitializer.updatePrivacyAgree(context, true)
            context.getSharedPreferences("map", 0).edit().putBoolean("agreed", true).apply()
            mapEnabled = true; showPrivacy = false
        }) { Text("同意并启用") } },
        dismissButton = { TextButton(onClick = { showPrivacy = false }) { Text("暂不开启") } })
    if (showNote && active != null) NoteDialog(active!!.id, vm, onClose = { showNote = false }, onMessage = { message = it })
    if (showEnd) RecordSheet(onDismissRequest = { showEnd = false }, title = { Text("结束本次记录？") },
        text = { Text("本次已记录 ${duration((selected?.activeDurationMs ?: 0) + if (selected?.recordingStatus == "recording") (now - (selected?.activeSince ?: now)).coerceAtLeast(0) else 0)}，估算距离 ${"%.2f".format(Locale.CHINA, (liveTrack?.distanceMeters ?: selected?.distanceMeters ?: 0.0) / 1000)} km。结束后轨迹和途中记录保存为待整理。") },
        confirmButton = { Column {
            TextButton(onClick = { finishToOrganize = true; finishTarget = selected?.id; command(TrackingService.FINISH); showEnd = false }) { Text("结束并整理") }
            TextButton(onClick = { finishToOrganize = false; finishTarget = selected?.id; command(TrackingService.FINISH); showEnd = false }) { Text("稍后整理") }
        } },
        dismissButton = { TextButton(onClick = { showEnd = false }) { Text("返回记录") } })
    if (message != null) AlertDialog(onDismissRequest = { message = null }, text = { Text(message!!) },
        confirmButton = { TextButton(onClick = { message = null }) { Text("知道了") } })
    if (BuildConfig.DIAGNOSTICS_ENABLED && showDiagnostics && selected != null)
        Surface(Modifier.fillMaxSize(), color = Color.White) {
            DiagnosticsScreen(selected!!, points, moments, (context.applicationContext as CitywalkApp).diagnostics,
                onClose = { showDiagnostics = false })
        }
}

@Composable
private fun Stats(route: RouteEntity, now: Long, measuredMeters: Double? = null) {
    val millis = route.activeDurationMs + if (route.recordingStatus == "recording")
        (now - (route.activeSince ?: now)).coerceAtLeast(0) else 0
    Row(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(duration(millis), fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("记录时长", color = Color.Gray)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("%.2f km".format(Locale.CHINA, (measuredMeters ?: route.distanceMeters) / 1000), fontSize = 25.sp,
                fontWeight = FontWeight.Bold, color = Ink)
            Text("实测距离 · 黄色连接不计距", color = Color.Gray, fontSize = 12.sp)
        }
    }
}

@Composable
private fun Status(route: RouteEntity, points: List<TrackPointEntity>, now: Long) {
    val status = locationStatus(route, points, now)
    Text(status.message, color = if (status.canRetry) Color(0xFFB35D32) else Color.Gray, fontSize = 12.sp)
}

@Composable
private fun NoteDialog(routeId: String, vm: RecordViewModel, onClose: () -> Unit, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    var mark by rememberSaveable { mutableStateOf(false) }
    var photoPath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCamera by rememberSaveable { mutableStateOf<String?>(null) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            try { photoPath = withContext(Dispatchers.IO) {
                val file = newPhoto(context.filesDir)
                context.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
                file.absolutePath
            } } catch (_: Exception) { onMessage("照片导入失败") }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) photoPath = pendingCamera else pendingCamera?.let { File(it).delete() }
        pendingCamera = null
    }
    RecordSheet(onDismissRequest = onClose, title = { Text("记录此刻") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(formatTime(System.currentTimeMillis()), color = Color.Gray)
            Row { TextButton(onClick = { gallery.launch("image/*") }) { Text("从相册选择") }
                TextButton(onClick = {
                    val file = newPhoto(context.filesDir); pendingCamera = file.absolutePath
                    camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", file))
                }) { Text("拍照") } }
            if (photoPath != null) {
                val bitmap = remember(photoPath) { BitmapFactory.decodeFile(photoPath)?.asImageBitmap() }
                if (bitmap != null) Image(bitmap, "已选照片", Modifier.size(96.dp))
                else Text("已添加照片")
            }
            OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("写点值得记住的事") }, minLines = 2)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = mark, onCheckedChange = { mark = it })
                Text("标记当前位置")
            }
        } },
        confirmButton = { TextButton(onClick = { scope.launch {
            val saved = vm.saveMoment(routeId, text, photoPath, mark)
            if (saved) { photoPath = null; onClose() } else onMessage("没有可保存的内容，或当前定位不可用")
        } }) { Text("保存记录") } },
        dismissButton = { TextButton(onClick = {
            photoPath?.let { File(it).delete() }; onClose()
        }) { Text("取消") } })
}

private fun newPhoto(root: File): File = File(root, "moments").apply { mkdirs() }
    .let { File(it, "${System.currentTimeMillis()}-${java.util.UUID.randomUUID()}.jpg") }
private fun duration(milliseconds: Long): String {
    val seconds = milliseconds.coerceAtLeast(0) / 1000
    return "%02d:%02d:%02d".format(Locale.CHINA, seconds / 3600, seconds / 60 % 60, seconds % 60)
}
private fun formatTime(milliseconds: Long): String = SimpleDateFormat("M月d日 HH:mm:ss", Locale.CHINA).format(Date(milliseconds))


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordSheet(onDismissRequest: () -> Unit, title: @Composable () -> Unit,
    text: @Composable () -> Unit, confirmButton: @Composable () -> Unit, dismissButton: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest=onDismissRequest, sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=Color.White) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal=24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
            title(); text()
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) { dismissButton();confirmButton() }
            Spacer(Modifier.height(24.dp))
        }
    }
}
