package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.CitywalkUiState
import com.example.ui.components.*
import com.example.ui.theme.*
import java.util.Locale

@Composable
fun RoutePickerScreen(
    state: CitywalkUiState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectFilter: (PickerFilter) -> Unit,
    onSelectOption: (SelectableRouteOption) -> Unit,
    onOpenGuideImport: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val allOptions = state.selectableRouteOptions
    val recentOptions = allOptions.filter { it.isRecent && it.isReady }.take(2)
    val filtered = allOptions.filter { opt ->
        val matchesTab = state.pickerFilter == PickerFilter.ALL || opt.source == state.pickerFilter
        val q = state.pickerQuery.trim()
        val matchesQuery = q.isEmpty() || opt.title.contains(q, ignoreCase = true) || opt.pathText.contains(q, ignoreCase = true)
        matchesTab && matchesQuery
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WarmWhite)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回记录", tint = Ink)
            }
            Text("选择参考路线", style = MaterialTheme.typography.titleLarge)
        }

        Column(modifier = Modifier.weight(1f).padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = state.pickerQuery,
                onValueChange = onQueryChange,
                singleLine = true,
                placeholder = { Text("搜索路线或地点", fontSize = 13.sp, color = LightText) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Muted) },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = PureWhite,
                    unfocusedContainerColor = PureWhite,
                    focusedBorderColor = Matcha,
                    unfocusedBorderColor = HairlineStrong,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (recentOptions.isNotEmpty() && state.pickerQuery.isBlank()) {
                Text("最近使用", style = MaterialTheme.typography.titleSmall, color = Muted)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    recentOptions.forEach { opt ->
                        Surface(
                            color = MatchaSoft,
                            shape = RoundedCornerShape(13.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(13.dp))
                                .clickable { onSelectOption(opt) },
                        ) {
                            Column(modifier = Modifier.padding(11.dp)) {
                                Text(opt.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MossDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(opt.sourceBadge, fontSize = 10.sp, color = Moss)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PickerFilter.entries) { filter ->
                    SoftPillChip(
                        text = filter.label,
                        selected = state.pickerFilter == filter,
                        onClick = { onSelectFilter(filter) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                items(filtered, key = { "${it.source}_${it.id}" }) { opt ->
                    Surface(
                        color = PureWhite,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectOption(opt) },
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(opt.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                StatusBadge(
                                    text = opt.sourceBadge,
                                    containerColor = if (opt.isFromGuide) AmberSoft else MatchaSoft,
                                    contentColor = if (opt.isFromGuide) AmberInk else MossDark,
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("${opt.meta} · ${opt.pathText}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        // 底部独立 AI 攻略导入入口（已按确认移除「手动添加」）
        Surface(color = PureWhite, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                SoftGreenButton(
                    text = "＋ 从攻略导入参考路线",
                    onClick = onOpenGuideImport,
                    testTag = "picker_guide_import_button",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
fun TidyRouteScreen(
    state: CitywalkUiState,
    onRequestBack: () -> Unit,
    onTitleChange: (String) -> Unit,
    onMoodChange: (String) -> Unit,
    onSegmentModeChange: (segmentId: String, TravelMode) -> Unit,
    onUpdateNote: (noteId: String, place: String, text: String) -> Unit,
    onSavePrivate: () -> Unit,
    onPublishPublic: () -> Unit,
    onDismissBackConfirm: () -> Unit,
    onSaveDraftAndExit: () -> Unit,
    onDiscardAndExit: () -> Unit,
) {
    BackHandler(onBack = onRequestBack)
    val moods = listOf("轻松", "开心", "放松", "安静", "充实")
    val segmentModes = listOf(TravelMode.WALK, TravelMode.BIKE, TravelMode.TRANSIT, TravelMode.WATER_BUS)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WarmWhite)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            IconButton(onClick = onRequestBack, modifier = Modifier.testTag("tidy_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = Ink)
            }
            Text("整理这次路线", style = MaterialTheme.typography.titleLarge)
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text("按实际轨迹整理沿途发现，再决定是否公开发布。", style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.height(10.dp))
                HealingMapCanvas(
                    showActualTrace = true,
                    actualProgress = 1f,
                    showPositionDot = false,
                    showLabels = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(16.dp)),
                )
                Spacer(modifier = Modifier.height(10.dp))
                val avgSpeed = if (state.elapsedSeconds > 0) {
                    state.recordedDistanceKm / (state.elapsedSeconds / 3600.0)
                } else 0.0
                Row(
                    horizontalArrangement = Arrangement.SpaceAround,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PureWhite)
                        .padding(vertical = 12.dp),
                ) {
                    TidyStatItem(formatDuration(state.elapsedSeconds), "总时间")
                    TidyStatItem("${String.format(Locale.US, "%.2f", state.recordedDistanceKm.coerceAtLeast(0.4))} km", "总距离")
                    TidyStatItem("${String.format(Locale.US, "%.1f", avgSpeed.coerceIn(0.0, 25.0))} km/h", "平均速度")
                }
            }

            item {
                Text("路线名称", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = state.tidyTitle,
                    onValueChange = onTitleChange,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = PureWhite,
                        unfocusedContainerColor = PureWhite,
                        focusedBorderColor = Matcha,
                        unfocusedBorderColor = HairlineStrong,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("tidy_title_input"),
                )
            }

            item {
                Text("这次漫游心情", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(moods) { m ->
                        SoftPillChip(text = m, selected = state.tidyMood == m, onClick = { onMoodChange(m) })
                    }
                }
            }

            // 按途中节点自动分段，逐段选择出行方式
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("分段出行方式", style = MaterialTheme.typography.titleMedium)
                    Text("已按途中节点自动分段，请为每一段选择主要方式", style = MaterialTheme.typography.bodySmall)
                    state.tidySegments.forEachIndexed { idx, seg ->
                        Surface(
                            color = PureWhite,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusBadge(text = "第 ${idx + 1} 段")
                                    Text(
                                        text = "${seg.fromName} → ${seg.toName}",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(segmentModes) { mode ->
                                        SoftPillChip(
                                            text = mode.label,
                                            selected = seg.travelMode == mode,
                                            onClick = { onSegmentModeChange(seg.id, mode) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("途中记录（${state.tidyNotes.size}）", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                if (state.tidyNotes.isEmpty()) {
                    Text("本次尚未添加途中记录。", style = MaterialTheme.typography.bodySmall)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.tidyNotes.forEach { note ->
                            var placeDraft by remember(note.id) { mutableStateOf(note.place) }
                            var textDraft by remember(note.id) { mutableStateOf(note.text) }
                            Surface(color = PureWhite, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("${note.timeLabel} · 可微调地点与文字", fontSize = 11.sp, color = LightText)
                                    OutlinedTextField(
                                        value = placeDraft,
                                        onValueChange = {
                                            placeDraft = it
                                            onUpdateNote(note.id, placeDraft, textDraft)
                                        },
                                        singleLine = true,
                                        label = { Text("地点", fontSize = 11.sp) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    OutlinedTextField(
                                        value = textDraft,
                                        onValueChange = {
                                            textDraft = it
                                            onUpdateNote(note.id, placeDraft, textDraft)
                                        },
                                        minLines = 2,
                                        label = { Text("记录文字", fontSize = 11.sp) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        // 底部保存操作栏
        Surface(color = PureWhite, shadowElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                SoftGreenButton(
                    text = "保存为私人",
                    onClick = onSavePrivate,
                    testTag = "tidy_save_private_button",
                    modifier = Modifier.weight(1f),
                )
                MatchaButton(
                    text = "公开发布",
                    onClick = onPublishPublic,
                    testTag = "tidy_publish_button",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    // 返回保护弹框
    if (state.showTidyBackConfirm) {
        AlertDialog(
            onDismissRequest = onDismissBackConfirm,
            containerColor = PureWhite,
            title = { Text("离开整理页面？", style = MaterialTheme.typography.titleLarge) },
            text = { Text("你可以先把这次实际轨迹暂存到「待整理」，避免丢失刚刚编辑的内容。", style = MaterialTheme.typography.bodySmall) },
            confirmButton = {
                TextButton(onClick = onSaveDraftAndExit) {
                    Text("暂存待整理", color = MossDark, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = onDiscardAndExit) {
                        Text("放弃", color = DangerInk)
                    }
                    TextButton(onClick = onDismissBackConfirm) {
                        Text("继续编辑", color = Muted)
                    }
                }
            },
        )
    }
}

@Composable
private fun TidyStatItem(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(modifier = Modifier.height(2.dp))
        Text(label, fontSize = 11.sp, color = Muted)
    }
}
