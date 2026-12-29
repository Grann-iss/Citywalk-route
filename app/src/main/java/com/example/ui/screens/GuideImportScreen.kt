package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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

/**
 * AI 攻略导入：独立 4 步全屏流程（来源 -> 识别加载 -> 确认地点匹配与顺序 -> 预览并保存参考路线）。
 * 不占底部导航，不包含无关的氛围标签。
 */
@Composable
fun GuideImportScreen(
    state: CitywalkUiState,
    onBack: () -> Unit,
    onSelectSourceType: (GuideSourceType) -> Unit,
    onTextChange: (String) -> Unit,
    onFillExample: () -> Unit,
    onImageSelected: (uri: String?, name: String?) -> Unit,
    onAnalyze: () -> Unit,
    onTitleChange: (String) -> Unit,
    onMovePoint: (index: Int, delta: Int) -> Unit,
    onTogglePoint: (pointId: String) -> Unit,
    onOpenPoiMatch: (GuidePointCandidate) -> Unit,
    onClosePoiMatch: () -> Unit,
    onPoiQueryChange: (String) -> Unit,
    onConfirmPoiMatch: (PoiCandidate) -> Unit,
    onAddPoint: (name: String, note: String) -> Unit,
    onProceedPreview: () -> Unit,
    onSaveReference: (useNow: Boolean) -> Unit,
) {
    BackHandler(onBack = onBack)
    var showAddPointDialog by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onImageSelected(uri.toString(), "已选攻略截图")
        }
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
            IconButton(onClick = onBack, modifier = Modifier.testTag("guide_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = Ink)
            }
            Text("从攻略导入", style = MaterialTheme.typography.titleLarge)
        }

        when (state.guideStage) {
            GuideImportStage.SOURCE -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                ) {
                    Text("把攻略变成参考路线", style = MaterialTheme.typography.headlineSmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "上传攻略截图或粘贴文字。系统只提取地点、顺序和有用提示，生成结果需要你确认后才会保存为参考路线。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    // Firebase AI Logic 状态说明
                    Surface(
                        color = MatchaSoft,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "提示：启用 Firebase AI Logic 后可接入 Gemini 实时识别文字与截图；当前以示例解析流程演示完整交互。",
                            fontSize = 11.sp,
                            color = MossDark,
                            lineHeight = 16.sp,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))

                    // 来源切换
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceSoft)
                            .padding(4.dp),
                    ) {
                        GuideSourceType.entries.forEach { src ->
                            val active = state.guideSourceType == src
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(if (active) PureWhite else Color.Transparent)
                                    .clickable { onSelectSourceType(src) },
                            ) {
                                Text(
                                    text = src.label,
                                    fontSize = 13.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) MossDark else Muted,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))

                    if (state.guideSourceType == GuideSourceType.IMAGE) {
                        Surface(
                            color = PureWhite,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 144.dp)
                                .border(1.dp, HairlineStrong, RoundedCornerShape(16.dp))
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                        ) {
                            if (state.guideImageUri != null) {
                                Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    AsyncImage(
                                        model = state.guideImageUri,
                                        contentDescription = "已选攻略截图",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp)),
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("点击更换攻略截图", fontSize = 12.sp, color = MossDark)
                                }
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(24.dp),
                                ) {
                                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = Moss, modifier = Modifier.size(32.dp))
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text("选择攻略截图", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MossDark)
                                    Text("支持相册中的图片（无需额外存储权限）", fontSize = 11.sp, color = LightText)
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = state.guideTextInput,
                            onValueChange = onTextChange,
                            placeholder = { Text("粘贴攻略正文、地点列表或评论区补充信息...", fontSize = 13.sp, color = LightText) },
                            minLines = 6,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = PureWhite,
                                unfocusedContainerColor = PureWhite,
                                focusedBorderColor = Matcha,
                                unfocusedBorderColor = HairlineStrong,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("guide_text_input"),
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = onFillExample, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("填入示例攻略", color = MossDark, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            }
                        }
                    }

                    if (state.guideError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(color = DangerSoft, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(state.guideError, fontSize = 12.sp, color = DangerInk, modifier = Modifier.padding(12.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "生成结果仅保存为「参考路线」，不会被当作真实走过的公开路线。",
                        fontSize = 11.sp,
                        color = Muted,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    MatchaButton(
                        text = "识别攻略内容",
                        onClick = onAnalyze,
                        testTag = "guide_analyze_button",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            GuideImportStage.LOADING -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        CircularProgressIndicator(color = Moss, trackColor = MatchaSoft)
                        Text("正在整理攻略地点", style = MaterialTheme.typography.titleLarge)
                        Text("提取出现顺序、提示信息与候选位置……", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            GuideImportStage.REVIEW -> {
                val enabledCount = state.guidePoints.count { it.isEnabled }
                val matchedCount = state.guidePoints.count { it.isEnabled && it.isMatched }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        StatusBadge(
                            text = if (state.guideIsSampleMode) "示例解析结果 · 请确认" else "AI 初步整理 · 请确认",
                            containerColor = AmberSoft,
                            contentColor = AmberInk,
                        )
                        if (state.guideNoticeMessage.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(state.guideNoticeMessage, fontSize = 11.sp, color = Muted, lineHeight = 16.sp)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("确认地点和顺序", style = MaterialTheme.typography.headlineSmall)
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = state.guideTitle,
                            onValueChange = onTitleChange,
                            singleLine = true,
                            label = { Text("参考路线名称") },
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = PureWhite,
                                unfocusedContainerColor = PureWhite,
                                focusedBorderColor = Matcha,
                                unfocusedBorderColor = HairlineStrong,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBadge(text = "已保留 $enabledCount 个地点")
                            StatusBadge(
                                text = "$matchedCount 个已匹配地图",
                                containerColor = if (matchedCount == enabledCount) MatchaSoft else AmberSoft,
                                contentColor = if (matchedCount == enabledCount) MossDark else AmberInk,
                            )
                        }
                    }

                    itemsIndexed(state.guidePoints, key = { _, pt -> pt.id }) { idx, pt ->
                        Surface(
                            color = PureWhite,
                            shape = RoundedCornerShape(15.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (pt.isEnabled) 1f else 0.55f)
                                .border(
                                    width = 1.dp,
                                    color = if (pt.isEnabled && !pt.isMatched) Color(0xFFE9BA87) else Hairline,
                                    shape = RoundedCornerShape(15.dp),
                                ),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(MatchaSoft),
                                ) {
                                    Text("${idx + 1}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MossDark)
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onOpenPoiMatch(pt) },
                                ) {
                                    Text(pt.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(pt.note, fontSize = 11.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (pt.isMatched) "✓ ${pt.matchedLabel ?: "地图已匹配"}" else "⚠ 待确认地图地点（点此匹配）",
                                        fontSize = 10.sp,
                                        color = if (pt.isMatched) Moss else AmberInk,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                                IconButton(onClick = { onMovePoint(idx, -1) }) {
                                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "上移", tint = Muted, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { onMovePoint(idx, 1) }) {
                                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "下移", tint = Muted, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { onTogglePoint(pt.id) }) {
                                    Icon(
                                        imageVector = if (pt.isEnabled) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                        contentDescription = if (pt.isEnabled) "暂不加入" else "加入",
                                        tint = if (pt.isEnabled) Moss else LightText,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }

                    item {
                        TextButton(
                            onClick = { showAddPointDialog = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Text("＋ 补充遗漏地点", color = MossDark, fontWeight = FontWeight.SemiBold)
                        }
                        if (state.guideError != null) {
                            Surface(color = DangerSoft, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(state.guideError, fontSize = 12.sp, color = DangerInk, modifier = Modifier.padding(12.dp))
                            }
                        }
                    }
                }
                Surface(color = PureWhite, shadowElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                        MatchaButton(
                            text = "生成参考路线",
                            onClick = onProceedPreview,
                            testTag = "guide_preview_button",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            GuideImportStage.PREVIEW -> {
                val enabled = state.guidePoints.filter { it.isEnabled }
                val previewNodes = enabled.mapIndexed { i, pt ->
                    RouteNode("pv_$i", pt.name, pt.note, pt.mapX, pt.mapY)
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        StatusBadge(text = "由攻略生成 · 尚未实际走过", containerColor = AmberSoft, contentColor = AmberInk)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(state.guideTitle, style = MaterialTheme.typography.headlineSmall)
                        Text(state.guideSummary, style = MaterialTheme.typography.bodySmall)
                        Spacer(modifier = Modifier.height(10.dp))
                        HealingMapCanvas(
                            referenceNodes = previewNodes,
                            showActualTrace = false,
                            showPositionDot = false,
                            showLabels = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(16.dp)),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBadge(text = "${enabled.size} 个地点")
                            StatusBadge(text = "全部已匹配地图")
                        }
                    }
                    item {
                        Surface(color = PureWhite, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                enabled.forEachIndexed { idx, pt ->
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.size(24.dp).clip(CircleShape).background(MatchaSoft),
                                        ) {
                                            Text("${idx + 1}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MossDark)
                                        }
                                        Text(pt.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }
                Surface(color = PureWhite, shadowElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                        MatchaButton(
                            text = "保存并作为参考去出发",
                            onClick = { onSaveReference(true) },
                            testTag = "guide_save_and_use_button",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        SoftGreenButton(
                            text = "仅保存到我的参考路线",
                            onClick = { onSaveReference(false) },
                            testTag = "guide_save_only_button",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    if (showAddPointDialog) {
        var nameInput by remember { mutableStateOf("") }
        var noteInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddPointDialog = false },
            containerColor = PureWhite,
            title = { Text("补充地点", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        singleLine = true,
                        label = { Text("地点名称") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        singleLine = true,
                        label = { Text("提示备注（可选）") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onAddPoint(nameInput, noteInput)
                        showAddPointDialog = false
                    }
                ) {
                    Text("添加", color = MossDark, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddPointDialog = false }) { Text("取消", color = Muted) }
            },
        )
    }

    if (state.poiMatchTargetPointId != null) {
        PoiMatchSheet(
            query = state.poiSearchQuery,
            candidates = state.poiCandidates,
            onDismiss = onClosePoiMatch,
            onQueryChange = onPoiQueryChange,
            onSelectCandidate = onConfirmPoiMatch,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PoiMatchSheet(
    query: String,
    candidates: List<PoiCandidate>,
    onDismiss: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectCandidate: (PoiCandidate) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PureWhite) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
        ) {
            Text("确认地图地点", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                placeholder = { Text("输入地标名称搜索") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Muted) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(10.dp))
            candidates.forEach { poi ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceSoft)
                        .clickable { onSelectCandidate(poi) }
                        .padding(12.dp),
                ) {
                    Icon(Icons.Rounded.Place, contentDescription = null, tint = Moss, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(poi.name, style = MaterialTheme.typography.titleSmall)
                        Text(poi.addressHint, style = MaterialTheme.typography.bodySmall)
                    }
                    Text("选定", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MossDark)
                }
            }
        }
    }
}
