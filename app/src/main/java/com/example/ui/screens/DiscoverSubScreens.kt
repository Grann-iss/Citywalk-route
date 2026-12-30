package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.FavoriteBorder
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
fun DiscoverSearchScreen(
    state: CitywalkUiState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onOpenFilters: () -> Unit,
    onSwitchToMap: () -> Unit,
    onClearContext: () -> Unit,
    onOpenRouteDetail: (DiscoveryRoute) -> Unit,
    onToggleFavorite: (String) -> Unit,
) {
    BackHandler(onBack = onBack)
    val results = state.filteredDiscoveryRoutes
    val activeScene = state.presetScenes.firstOrNull { it.id == state.selectedSceneId }
    val activeLandmark = state.landmarks.firstOrNull { it.id == state.selectedLandmarkId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureWhite)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("search_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = Ink)
            }
            Text("搜索与筛选", style = MaterialTheme.typography.titleLarge)
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = state.discoverSearchQuery,
                onValueChange = onQueryChange,
                singleLine = true,
                placeholder = { Text("搜索路线、地点或片区", fontSize = 13.sp, color = LightText) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Muted) },
                trailingIcon = {
                    if (state.discoverSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "清空", tint = Muted)
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceSoft,
                    unfocusedContainerColor = SurfaceSoft,
                    focusedBorderColor = Matcha,
                    unfocusedBorderColor = Color.Transparent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_input"),
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (activeScene != null || activeLandmark != null || state.filterCriteria.activeCount > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    activeScene?.let { StatusBadge(text = "场景：${it.label}") }
                    activeLandmark?.let { StatusBadge(text = "地点：${it.name}附近") }
                    if (state.filterCriteria.activeCount > 0) {
                        StatusBadge(text = "已选 ${state.filterCriteria.activeCount} 项筛选")
                    }
                    Text(
                        text = "重置",
                        fontSize = 12.sp,
                        color = Moss,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onClearContext)
                            .padding(horizontal = 6.dp),
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "找到 ${results.size} 条实际路线", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftPillChip(text = "筛选", selected = state.filterCriteria.activeCount > 0, onClick = onOpenFilters)
                    SoftPillChip(text = "地图", selected = false, onClick = onSwitchToMap)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (results.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.SearchOff, contentDescription = null, tint = LightText, modifier = Modifier.size(36.dp))
                    Text("没有匹配的路线", style = MaterialTheme.typography.titleMedium, color = Muted)
                    Text("试试清空筛选或更换地点关键词", style = MaterialTheme.typography.bodySmall)
                    SoftGreenButton(text = "重置筛选条件", onClick = onClearContext)
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(results, key = { it.id }) { route ->
                    DiscoveryRouteCard(
                        route = route,
                        isFavorite = state.favoriteRouteIds.contains(route.id),
                        onOpenDetail = { onOpenRouteDetail(route) },
                        onToggleFavorite = { onToggleFavorite(route.id) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverFilterSheet(
    current: DiscoverFilterCriteria,
    onDismiss: () -> Unit,
    onApply: (DiscoverFilterCriteria) -> Unit,
) {
    var draft by remember(current) { mutableStateOf(current) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("筛选路线", style = MaterialTheme.typography.headlineSmall)

            FilterChipGroup(
                label = "距离当前位置",
                options = listOf("不限", "2公里内", "3公里内", "5公里内"),
                selected = when (draft.maxStartDistanceKm) {
                    2.0 -> "2公里内"
                    3.0 -> "3公里内"
                    5.0 -> "5公里内"
                    else -> "不限"
                },
                onSelect = { opt ->
                    draft = draft.copy(
                        maxStartDistanceKm = when (opt) {
                            "2公里内" -> 2.0
                            "3公里内" -> 3.0
                            "5公里内" -> 5.0
                            else -> null
                        }
                    )
                },
            )
            FilterChipGroup(
                label = "路线总时长",
                options = listOf("不限", "1小时内", "2小时内", "半日"),
                selected = when (draft.maxDurationMinutes) {
                    60 -> "1小时内"
                    120 -> "2小时内"
                    300 -> "半日"
                    else -> "不限"
                },
                onSelect = { opt ->
                    draft = draft.copy(
                        maxDurationMinutes = when (opt) {
                            "1小时内" -> 60
                            "2小时内" -> 120
                            "半日" -> 300
                            else -> null
                        }
                    )
                },
            )
            FilterChipGroup(
                label = "路线距离",
                options = listOf("不限", "3公里内", "3—6公里", "6公里以上"),
                selected = draft.distanceRange,
                onSelect = { draft = draft.copy(distanceRange = it) },
            )
            FilterChipGroup(
                label = "出行方式",
                options = listOf("不限", "徒步", "骑行", "水上巴士", "混合出行"),
                selected = draft.travelMode,
                onSelect = { draft = draft.copy(travelMode = it) },
            )
            FilterChipGroup(
                label = "路线特点",
                options = listOf("不限", "沿河", "老街", "吃喝", "风景", "绿道", "湖边"),
                selected = draft.featureTag,
                onSelect = { draft = draft.copy(featureTag = it) },
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SoftGreenButton(
                    text = "清除",
                    onClick = { draft = DiscoverFilterCriteria() },
                    modifier = Modifier.weight(1f),
                )
                MatchaButton(
                    text = "查看结果",
                    onClick = { onApply(draft) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun FilterChipGroup(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = Muted)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(options) { opt ->
                SoftPillChip(text = opt, selected = selected == opt, onClick = { onSelect(opt) })
            }
        }
    }
}

@Composable
fun DiscoverMapScreen(
    routes: List<DiscoveryRoute>,
    selectedRouteId: String?,
    onBack: () -> Unit,
    onSelectPin: (String) -> Unit,
    onOpenDetail: (DiscoveryRoute) -> Unit,
) {
    BackHandler(onBack = onBack)
    val selectedRoute = routes.firstOrNull { it.id == selectedRouteId } ?: routes.firstOrNull()
    val pinPositions = listOf(0.26f to 0.34f, 0.50f to 0.44f, 0.72f to 0.30f, 0.40f to 0.58f, 0.68f to 0.52f)

    Box(modifier = Modifier.fillMaxSize()) {
        HealingMapCanvas(
            referenceNodes = selectedRoute?.nodes.orEmpty(),
            showActualTrace = false,
            showPositionDot = true,
            showLabels = true,
            modifier = Modifier.fillMaxSize(),
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            routes.take(5).forEachIndexed { idx, route ->
                val (fx, fy) = pinPositions[idx]
                val isSelected = selectedRoute?.id == route.id
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset(x = maxWidth * fx - 24.dp, y = maxHeight * fy - 24.dp)
                        .size(48.dp)
                        .clickable { onSelectPin(route.id) },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(if (isSelected) 36.dp else 30.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) Moss else Matcha)
                            .border(2.5.dp, PureWhite, CircleShape),
                    ) {
                        Text(
                            text = "${idx + 1}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) PureWhite else OnMatcha,
                        )
                    }
                }
            }
        }

        // 返回按钮
        Surface(
            color = PureWhite,
            shape = RoundedCornerShape(14.dp),
            shadowElevation = 3.dp,
            modifier = Modifier
                .statusBarsPadding()
                .padding(16.dp)
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onBack),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = Ink)
            }
        }

        // 底部预览卡
        selectedRoute?.let { route ->
            Surface(
                color = PureWhite,
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        RoutePhoto(
                            resId = route.coverRes,
                            contentDescription = route.title,
                            cornerRadius = 12.dp,
                            modifier = Modifier.size(64.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(route.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                "${String.format(Locale.US, "%.1f", route.distanceKm)} km · ${formatDurationReadable(route.durationMinutes)} · ${route.modeSummary}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text("起点：${route.startPlace}", fontSize = 11.sp, color = Moss)
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    MatchaButton(
                        text = "查看详情",
                        onClick = { onOpenDetail(route) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CityPickerSheet(
    cities: List<String>,
    selectedCity: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PureWhite) {
        Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 26.dp)) {
            Text("选择城市", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(4.dp))
            Text("切换后将优先展示该城市附近的路线与地标", style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(14.dp))
            cities.forEach { city ->
                val selected = city == selectedCity
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) MatchaSoft else Color.Transparent)
                        .clickable { onSelect(city) }
                        .padding(horizontal = 14.dp),
                ) {
                    Text(city, fontSize = 15.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = Ink)
                    if (selected) Icon(Icons.Rounded.Check, contentDescription = "当前城市", tint = MossDark)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScenePickerSheet(
    scenes: List<PresetScene>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PureWhite) {
        Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 26.dp)) {
            Text("场景出发", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(4.dp))
            Text("选择预设的漫步场景，直接匹配已有路线", style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(14.dp))
            scenes.forEach { scene ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceSoft)
                        .clickable { onSelect(scene.id) }
                        .padding(10.dp),
                ) {
                    RoutePhoto(
                        resId = scene.coverRes,
                        contentDescription = scene.label,
                        cornerRadius = 10.dp,
                        modifier = Modifier.size(56.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(scene.label, style = MaterialTheme.typography.titleMedium)
                        Text(scene.description, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = LightText)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LandmarkPickerSheet(
    city: String,
    landmarks: List<CityLandmark>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PureWhite) {
        Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 26.dp)) {
            Text("地点出发 · $city", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(4.dp))
            Text("选择城市内地标或片区，查看附近已有路线（不自动生成新路线）", style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(14.dp))
            landmarks.forEach { lm ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceSoft)
                        .clickable { onSelect(lm.id) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Rounded.Place, contentDescription = null, tint = Moss, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(lm.name, style = MaterialTheme.typography.titleMedium)
                        Text("${lm.district} · ${lm.nearbyHint}", style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = LightText)
                }
            }
        }
    }
}

@Composable
fun RouteDetailScreen(
    discoveryRoute: DiscoveryRoute?,
    referenceRoute: ReferenceRoute?,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onStartFollowing: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val isRealWalked = discoveryRoute != null
    val title = discoveryRoute?.title ?: referenceRoute?.title.orEmpty()
    val intro = discoveryRoute?.intro ?: referenceRoute?.summary.orEmpty()
    val nodes = discoveryRoute?.nodes ?: referenceRoute?.nodes.orEmpty()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureWhite),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 104.dp),
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(248.dp),
                ) {
                    if (discoveryRoute != null) {
                        RoutePhoto(
                            resId = discoveryRoute.coverRes,
                            contentDescription = title,
                            cornerRadius = 0.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        HealingMapCanvas(
                            referenceNodes = nodes,
                            showActualTrace = false,
                            showPositionDot = false,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Surface(
                        color = PureWhite.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(16.dp)
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onBack),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = Ink)
                        }
                    }
                }
            }

            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    StatusBadge(
                        text = if (isRealWalked) "发布者真实走过" else "由攻略生成 · 尚未实际走过",
                        containerColor = if (isRealWalked) MatchaSoft else AmberSoft,
                        contentColor = if (isRealWalked) MossDark else AmberInk,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(text = title, style = MaterialTheme.typography.headlineSmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = intro, style = MaterialTheme.typography.bodyMedium, color = Muted)

                    if (discoveryRoute != null) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Surface(
                            color = SurfaceWarmCard,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
                            ) {
                                StatCell("${String.format(Locale.US, "%.1f", discoveryRoute.distanceKm)} km", "实际距离")
                                StatCell(formatDurationReadable(discoveryRoute.durationMinutes), "实际用时")
                                StatCell(discoveryRoute.modeSummary, "出行方式")
                                StatCell(discoveryRoute.ease, "轻松程度")
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "起点：${discoveryRoute.startPlace} · 距当前位置 ${String.format(Locale.US, "%.1f", discoveryRoute.distanceFromMeKm)} km",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                    Text("轨迹与途经地点", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(10.dp))
                    HealingMapCanvas(
                        referenceNodes = nodes,
                        showActualTrace = isRealWalked,
                        showPositionDot = false,
                        showLabels = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(164.dp)
                            .clip(RoundedCornerShape(16.dp)),
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    nodes.forEachIndexed { idx, node ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.width(24.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Matcha),
                                )
                                if (idx != nodes.lastIndex) {
                                    Box(
                                        modifier = Modifier
                                            .width(2.dp)
                                            .height(48.dp)
                                            .background(MatchaSoft),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.padding(bottom = 14.dp)) {
                                Text("${idx + 1}. ${node.name}", style = MaterialTheme.typography.titleMedium)
                                if (node.tip.isNotBlank()) {
                                    Text(node.tip, style = MaterialTheme.typography.bodySmall)
                                }
                                if (!node.legHint.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text("下一段：${node.legHint}", fontSize = 11.sp, color = Moss)
                                }
                            }
                        }
                    }

                    if (discoveryRoute != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = SurfaceSoft,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "出发前提醒：按自己的节奏走即可，沿途店铺营业时间与水上巴士班次请以当天为准。\n由 ${discoveryRoute.author} 分享 · ${discoveryRoute.walkedDate} 实际走过",
                                fontSize = 11.sp,
                                color = Muted,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }
            }
        }

        // 底部固定操作栏
        Surface(
            color = PureWhite,
            shadowElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                if (isRealWalked) {
                    Surface(
                        color = MatchaSoft,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .testTag("detail_favorite_button")
                            .clickable(onClick = onToggleFavorite),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 14.dp),
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = "收藏",
                                tint = MossDark,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (isFavorite) "已收藏" else "收藏",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MossDark,
                            )
                        }
                    }
                }
                MatchaButton(
                    text = "参考这条路线出发",
                    onClick = onStartFollowing,
                    testTag = "detail_follow_button",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun CityThemeCollectionScreen(
    city: String,
    routes: List<DiscoveryRoute>,
    favoriteIds: Set<String>,
    onBack: () -> Unit,
    onOpenRouteDetail: (DiscoveryRoute) -> Unit,
    onToggleFavorite: (String) -> Unit,
) {
    BackHandler(onBack = onBack)
    val themeGroups = listOf(
        Triple("沿河", "沿河慢行", "顺着水岸、桥洞与树荫走一段"),
        Triple("老街", "老街寻光", "拐进安静石板巷与老城烟火"),
        Triple("吃喝", "街角吃喝", "把咖啡与小食自然揉进散步节奏"),
        Triple("风景", "城市风景", "挑一个光线最好的下午看风景"),
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PureWhite)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(216.dp),
            ) {
                RoutePhoto(
                    resId = com.citywalk.app.R.drawable.img_hero_canal,
                    contentDescription = "$city 城市主题路线合集",
                    cornerRadius = 0.dp,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.24f), Color.Black.copy(alpha = 0.62f)),
                            )
                        ),
                )
                Surface(
                    color = PureWhite.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(16.dp)
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .testTag("collection_back_button")
                        .clickable(onClick = onBack),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = Ink)
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                ) {
                    Text(
                        text = "CITYWALK COLLECTION · $city",
                        fontSize = 10.sp,
                        letterSpacing = 1.8.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PureWhite.copy(alpha = 0.88f),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "让脚步重新认识这座城市",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = PureWhite,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "按主题整理的精选路线合集，点开可查看详情与途经地点",
                        fontSize = 12.sp,
                        color = PureWhite.copy(alpha = 0.9f),
                    )
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        themeGroups.forEach { (tag, title, subtitle) ->
            val groupRoutes = routes.filter { it.tags.contains(tag) }
            if (groupRoutes.isNotEmpty()) {
                item(key = "col_header_$tag") {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text(text = title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = subtitle, fontSize = 11.sp, color = LightText)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
                item(key = "col_row_$tag") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(groupRoutes, key = { "col_${tag}_${it.id}" }) { route ->
                            CollectionRouteCard(
                                route = route,
                                isFavorite = favoriteIds.contains(route.id),
                                onOpenDetail = { onOpenRouteDetail(route) },
                                onToggleFavorite = { onToggleFavorite(route.id) },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                }
            }
        }
    }
}

@Composable
private fun CollectionRouteCard(
    route: DiscoveryRoute,
    isFavorite: Boolean,
    onOpenDetail: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    Surface(
        color = WarmWhite,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .width(236.dp)
            .clip(RoundedCornerShape(16.dp))
            .testTag("collection_route_${route.id}")
            .clickable(onClick = onOpenDetail),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp),
            ) {
                RoutePhoto(
                    resId = route.coverRes,
                    contentDescription = route.title,
                    cornerRadius = 16.dp,
                    modifier = Modifier.fillMaxSize(),
                )
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(PureWhite.copy(alpha = 0.88f)),
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (isFavorite) "取消收藏" else "收藏",
                            tint = if (isFavorite) Moss else Muted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = route.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${String.format(Locale.US, "%.1f", route.distanceKm)} km · ${formatDurationReadable(route.durationMinutes)} · ${route.modeSummary}",
                    fontSize = 11.sp,
                    color = Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${route.startPlace} → ${route.endPlace}",
                    fontSize = 11.sp,
                    color = MossDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun StatCell(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = label, fontSize = 10.sp, color = Muted)
    }
}
