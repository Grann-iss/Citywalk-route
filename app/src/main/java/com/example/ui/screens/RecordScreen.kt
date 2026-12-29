package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.CitywalkUiState
import com.example.ui.components.*
import com.example.ui.theme.*
import java.util.Locale

@Composable
fun RecordScreen(
    state: CitywalkUiState,
    onOpenPicker: () -> Unit,
    onCancelReference: () -> Unit,
    onSetDirection: (RouteDirection) -> Unit,
    onNavigateToStart: () -> Unit,
    onStartRecording: () -> Unit,
    onPauseRecording: () -> Unit,
    onResumeRecording: () -> Unit,
    onToggleExpanded: () -> Unit,
    onOpenNoteDrawer: () -> Unit,
    onOpenEndDrawer: () -> Unit,
    onLocateClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isActiveOrPaused = state.recordStage == RecordStage.RECORDING || state.recordStage == RecordStage.PAUSED

    Box(modifier = modifier.fillMaxSize()) {
        HealingMapCanvas(
            referenceNodes = state.selectedReference?.nodes.orEmpty(),
            showActualTrace = isActiveOrPaused,
            actualProgress = (state.elapsedSeconds / 60f).coerceIn(0.25f, 1f),
            isPaused = state.recordStage == RecordStage.PAUSED,
            showPositionDot = true,
            showLabels = true,
            reverseReference = state.selectedDirection == RouteDirection.REVERSE,
            modifier = Modifier.fillMaxSize(),
        )

        // 右侧悬浮定位按钮
        MapFloatingLocateButton(
            onClick = onLocateClick,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp, bottom = 120.dp),
        )

        // 顶部状态轻提示
        if (isActiveOrPaused) {
            Surface(
                color = PureWhite.copy(alpha = 0.94f),
                shape = RoundedCornerShape(99.dp),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (state.recordStage == RecordStage.PAUSED) AmberInk else Moss),
                    )
                    Text(
                        text = if (state.recordStage == RecordStage.PAUSED) "记录已暂停 · 暂停期间不计距离" else "正在记录你的实际轨迹",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (state.recordStage == RecordStage.PAUSED) AmberInk else MossDark,
                    )
                }
            }
        }

        // 底部面板
        Surface(
            color = PureWhite,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            shadowElevation = 10.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isActiveOrPaused) Modifier.navigationBarsPadding() else Modifier
                    )
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp, bottom = 20.dp),
            ) {
                // 面板拖拽条
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .clickable(enabled = state.recordStage == RecordStage.RECORDING) { onToggleExpanded() },
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(HairlineStrong),
                    )
                }

                when (state.recordStage) {
                    RecordStage.FREE -> FreeRecordPanel(
                        onOpenPicker = onOpenPicker,
                        onStartRecording = onStartRecording,
                    )
                    RecordStage.FOLLOWING -> FollowingRecordPanel(
                        reference = state.selectedReference,
                        direction = state.selectedDirection,
                        onChangeRoute = onOpenPicker,
                        onCancelReference = onCancelReference,
                        onSetDirection = onSetDirection,
                        onNavigateToStart = onNavigateToStart,
                        onStartRecording = onStartRecording,
                    )
                    RecordStage.RECORDING -> ActiveRecordPanel(
                        state = state,
                        onToggleExpanded = onToggleExpanded,
                        onNoteClick = onOpenNoteDrawer,
                        onPauseClick = onPauseRecording,
                        onEndClick = onOpenEndDrawer,
                    )
                    RecordStage.PAUSED -> PausedRecordPanel(
                        state = state,
                        onResume = onResumeRecording,
                        onNoteClick = onOpenNoteDrawer,
                        onEndClick = onOpenEndDrawer,
                    )
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun FreeRecordPanel(
    onOpenPicker: () -> Unit,
    onStartRecording: () -> Unit,
) {
    Text("记录一次城市漫游", style = MaterialTheme.typography.headlineSmall)
    Spacer(modifier = Modifier.height(12.dp))
    Surface(
        color = SurfaceSoft,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .testTag("record_pick_reference_button")
            .clickable(onClick = onOpenPicker),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.AltRoute, contentDescription = null, tint = Moss, modifier = Modifier.size(18.dp))
                Text("选择一条路线作为参考（可选）", fontSize = 13.sp, color = Muted, fontWeight = FontWeight.Medium)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = LightText)
        }
    }
    Spacer(modifier = Modifier.height(14.dp))
    MatchaButton(
        text = "开始记录",
        onClick = onStartRecording,
        testTag = "record_start_button",
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "开始后将记录实际轨迹，结束后可逐段选择出行方式整理",
        fontSize = 11.sp,
        color = LightText,
    )
}

@Composable
private fun FollowingRecordPanel(
    reference: SelectableRouteOption?,
    direction: RouteDirection,
    onChangeRoute: () -> Unit,
    onCancelReference: () -> Unit,
    onSetDirection: (RouteDirection) -> Unit,
    onNavigateToStart: () -> Unit,
    onStartRecording: () -> Unit,
) {
    if (reference == null) {
        FreeRecordPanel(onOpenPicker = onChangeRoute, onStartRecording = onStartRecording)
        return
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("已选参考路线", style = MaterialTheme.typography.titleLarge)
        Text(
            text = "取消参考",
            fontSize = 12.sp,
            color = Muted,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("record_cancel_reference")
                .clickable(onClick = onCancelReference)
                .padding(horizontal = 6.dp),
        )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Surface(
        color = MatchaSoft,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onChangeRoute),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(14.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(reference.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MossDark)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${reference.meta} · ${if (direction == RouteDirection.REVERSE) "反向走" else reference.pathText}",
                    fontSize = 11.sp,
                    color = Moss,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text("修改 ›", fontSize = 12.sp, color = MossDark, fontWeight = FontWeight.SemiBold)
        }
    }
    Spacer(modifier = Modifier.height(10.dp))

    // 正向 / 反向切换
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        RouteDirection.entries.forEach { dir ->
            val selected = dir == direction
            Surface(
                color = if (selected) Matcha else SurfaceSoft,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .testTag("direction_${dir.name.lowercase()}")
                    .clickable { onSetDirection(dir) },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = dir.label,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) OnMatcha else Muted,
                    )
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(10.dp))

    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        SoftGreenButton(
            text = "去起点",
            onClick = onNavigateToStart,
            testTag = "record_navigate_start",
            modifier = Modifier.weight(0.42f),
        )
        MatchaButton(
            text = "开始跟随并记录",
            onClick = onStartRecording,
            testTag = "record_start_follow_button",
            modifier = Modifier.weight(0.58f),
        )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "参考路线不会限制你的实际走法，结束后会单独保存实际轨迹",
        fontSize = 11.sp,
        color = LightText,
    )
}

@Composable
private fun ActiveRecordPanel(
    state: CitywalkUiState,
    onToggleExpanded: () -> Unit,
    onNoteClick: () -> Unit,
    onPauseClick: () -> Unit,
    onEndClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(Moss))
            Text("记录中", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Moss)
        }
        Text(
            text = if (state.recordPanelExpanded) "收起 ↓" else "途中记录(${state.activeNotes.size}) ↑",
            fontSize = 12.sp,
            color = Muted,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable(onClick = onToggleExpanded)
                .padding(horizontal = 4.dp),
        )
    }
    Spacer(modifier = Modifier.height(10.dp))

    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
    ) {
        Column {
            Text(
                text = formatDuration(state.elapsedSeconds),
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = Ink,
            )
            Text("已用时间", fontSize = 11.sp, color = LightText)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "${String.format(Locale.US, "%.2f", state.recordedDistanceKm)} km",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Ink,
            )
            Text(
                text = "当前速度 ${String.format(Locale.US, "%.1f", state.currentSpeedKmh)} km/h",
                fontSize = 11.sp,
                color = LightText,
            )
        }
    }

    if (state.recordPanelExpanded) {
        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        Spacer(modifier = Modifier.height(10.dp))
        Text("最近的途中记录", style = MaterialTheme.typography.titleSmall)
        Spacer(modifier = Modifier.height(6.dp))
        if (state.activeNotes.isEmpty()) {
            Text("还没记下什么，点击「记一下」留住街角风景。", style = MaterialTheme.typography.bodySmall)
        } else {
            state.activeNotes.takeLast(2).reversed().forEach { note ->
                Surface(
                    color = SurfaceSoft,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(10.dp),
                    ) {
                        if (note.photoUri != null) {
                            AsyncImage(
                                model = note.photoUri,
                                contentDescription = "记录照片",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                            )
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(MatchaSoft),
                            ) {
                                Icon(Icons.Rounded.EditNote, contentDescription = null, tint = MossDark, modifier = Modifier.size(20.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(note.text, fontSize = 13.sp, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${note.timeLabel} · ${note.place}", fontSize = 11.sp, color = LightText)
                        }
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    Row(
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        RecordRoundAction(
            icon = Icons.Rounded.Edit,
            label = "记一下",
            onClick = onNoteClick,
            testTag = "record_note_button",
        )
        Surface(
            color = Matcha,
            shape = CircleShape,
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .testTag("record_pause_button")
                .clickable(onClick = onPauseClick),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Pause, contentDescription = "暂停", tint = OnMatcha, modifier = Modifier.size(28.dp))
            }
        }
        RecordRoundAction(
            icon = Icons.Rounded.Stop,
            label = "结束",
            onClick = onEndClick,
            testTag = "record_end_button",
        )
    }
}

@Composable
private fun PausedRecordPanel(
    state: CitywalkUiState,
    onResume: () -> Unit,
    onNoteClick: () -> Unit,
    onEndClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(AmberInk))
            Text("记录已暂停", style = MaterialTheme.typography.titleLarge, color = AmberInk)
        }
        StatusBadge(
            text = "已记 ${state.activeNotes.size} 条",
            containerColor = AmberSoft,
            contentColor = AmberInk,
        )
    }
    Spacer(modifier = Modifier.height(10.dp))
    Row(
        horizontalArrangement = Arrangement.SpaceAround,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceSoft)
            .padding(vertical = 14.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(formatDuration(state.elapsedSeconds), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("累计时间", fontSize = 11.sp, color = Muted)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${String.format(Locale.US, "%.2f", state.recordedDistanceKm)} km", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("累计距离", fontSize = 11.sp, color = Muted)
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "暂停期间不会继续累计时长与移动距离，仍可随时记一下。",
        fontSize = 11.sp,
        color = LightText,
    )
    Spacer(modifier = Modifier.height(12.dp))
    MatchaButton(
        text = "继续记录",
        onClick = onResume,
        testTag = "record_resume_button",
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(6.dp))
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        TextButton(
            onClick = onNoteClick,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("pause_note_button"),
        ) {
            Text("记一下", color = MossDark, fontWeight = FontWeight.SemiBold)
        }
        TextButton(
            onClick = onEndClick,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("pause_end_button"),
        ) {
            Text("结束本次记录", color = Muted, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun RecordRoundAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .testTag(testTag)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Icon(icon, contentDescription = label, tint = MossDark, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.height(3.dp))
        Text(label, fontSize = 12.sp, color = Ink, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WayNoteDrawer(
    onDismiss: () -> Unit,
    onSave: (text: String, photoUri: String?, includeLocation: Boolean) -> Unit,
) {
    var noteText by remember { mutableStateOf("") }
    var includeLocation by remember { mutableStateOf(true) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) photoUri = uri }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PureWhite) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
        ) {
            Text("记录此刻", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(4.dp))
            Text("留住刚刚看到的街景或心情", style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(
                    color = if (photoUri != null) MatchaSoft else SurfaceSoft,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    ) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null, tint = MossDark, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (photoUri != null) "已选照片" else "选照片", fontSize = 12.sp, color = Ink)
                    }
                }
                Surface(
                    color = if (includeLocation) MatchaSoft else SurfaceSoft,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { includeLocation = !includeLocation },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    ) {
                        Icon(Icons.Rounded.Place, contentDescription = null, tint = if (includeLocation) MossDark else Muted, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (includeLocation) "已标记地点" else "不标位置", fontSize = 12.sp, color = Ink)
                    }
                }
            }

            if (photoUri != null) {
                Spacer(modifier = Modifier.height(10.dp))
                AsyncImage(
                    model = photoUri,
                    contentDescription = "已选照片预览",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                placeholder = { Text("这里有什么值得记住的？", fontSize = 13.sp, color = LightText) },
                minLines = 3,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceSoft,
                    unfocusedContainerColor = SurfaceSoft,
                    focusedBorderColor = Matcha,
                    unfocusedBorderColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(14.dp))
            MatchaButton(
                text = "保存途中记录",
                onClick = { onSave(noteText, photoUri?.toString(), includeLocation) },
                testTag = "save_way_note_button",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EndConfirmDrawer(
    elapsedSeconds: Int,
    distanceKm: Double,
    noteCount: Int,
    isFromPaused: Boolean,
    onFinishToTidy: () -> Unit,
    onSaveDraft: () -> Unit,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PureWhite) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("结束本次记录？", style = MaterialTheme.typography.headlineSmall)
                StatusBadge(
                    text = if (isFromPaused) "当前已暂停" else "记录中",
                    containerColor = if (isFromPaused) AmberSoft else MatchaSoft,
                    contentColor = if (isFromPaused) AmberInk else MossDark,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text("你的城市漫游已经留下这些足迹，结束前可选择整理或暂存。", style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                horizontalArrangement = Arrangement.SpaceAround,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SurfaceWarmCard)
                    .padding(vertical = 14.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(formatDuration(elapsedSeconds), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("记录时间", fontSize = 11.sp, color = Muted)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${String.format(Locale.US, "%.2f", distanceKm)} km", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("实际距离", fontSize = 11.sp, color = Muted)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$noteCount 条", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("途中记录", fontSize = 11.sp, color = Muted)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            MatchaButton(
                text = "结束并整理",
                onClick = onFinishToTidy,
                testTag = "end_to_tidy_button",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            SoftGreenButton(
                text = "暂存待整理",
                onClick = onSaveDraft,
                testTag = "end_save_draft_button",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(4.dp))
            TextButton(
                onClick = onContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("end_continue_button"),
            ) {
                Text(
                    text = if (isFromPaused) "继续记录（恢复计时）" else "继续记录",
                    color = MossDark,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
