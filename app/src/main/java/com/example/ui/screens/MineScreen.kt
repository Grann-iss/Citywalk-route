package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.*
import com.example.ui.CitywalkUiState
import com.example.ui.components.*
import com.example.ui.theme.*
import java.util.Locale

private data class RenameDialogTarget(
    val id: String,
    val currentTitle: String,
    val isReference: Boolean,
)

@Composable
fun MineScreen(
    state: CitywalkUiState,
    onOpenCityPicker: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFullCalendar: () -> Unit,
    onResumeDraft: (WalkRecord) -> Unit,
    onUseReference: (ReferenceRoute) -> Unit,
    onOpenReferenceDetail: (ReferenceRoute) -> Unit,
    onSelectCategory: (MineCategory) -> Unit,
    onSelectMyRouteFilter: (MyRouteVisibilityFilter) -> Unit,
    onOpenGuideImport: () -> Unit,
    onToggleUserRouteVisibility: (String) -> Unit,
    onRenameUserRoute: (String, String) -> Unit,
    onDeleteUserRoute: (String) -> Unit,
    onRenameReferenceRoute: (String, String) -> Unit,
    onDeleteReferenceRoute: (String) -> Unit,
    onDeleteWalkRecord: (String) -> Unit,
    onOpenDiscoveryDetail: (DiscoveryRoute) -> Unit,
    onToggleFavorite: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var renameTarget by remember { mutableStateOf<RenameDialogTarget?>(null) }

    val draft = state.pendingDraftRecord
    val pendingRef = state.pendingReferenceRoute
    val completedRecords = state.walkRecords.filter { !it.isDraft }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(PureWhite)
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        // 1. 顶部：头像、昵称、常用城市和设置
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MatchaSoft),
                    ) {
                        Text(
                            text = state.user.displayName.take(1),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = MossDark,
                        )
                    }
                    Column {
                        Text(
                            text = state.user.displayName,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Ink,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onOpenCityPicker)
                                .padding(vertical = 2.dp),
                        ) {
                            Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = Moss, modifier = Modifier.size(13.dp))
                            Text(
                                text = "常用城市 · ${state.user.preferredCity}",
                                fontSize = 11.sp,
                                color = Muted,
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("mine_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "设置",
                        tint = Muted,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        // 2. 紧凑数据概览 + 缩略小日历（点开看整月）
        item {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    color = SurfaceWarmCard,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
                    ) {
                        MineCompactStat("${state.user.walkDays}", "天", "累计天数")
                        Box(modifier = Modifier.width(1.dp).height(24.dp).background(HairlineStrong))
                        MineCompactStat(String.format(Locale.US, "%.1f", state.totalDistanceKm), "km", "累计距离")
                        Box(modifier = Modifier.width(1.dp).height(24.dp).background(HairlineStrong))
                        MineCompactStat("${state.userRoutes.size}", "条", "整理路线")
                    }
                }

                // 缩略小日历（点击查看整月）
                Surface(
                    color = SurfaceSoft,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .testTag("mine_mini_calendar")
                        .clickable(onClick = onOpenFullCalendar),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = Moss, modifier = Modifier.size(16.dp))
                                Text("2026年12月 · 点亮 ${state.calendarMarks.size} 次漫步", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                            }
                            Text("整月 ›", fontSize = 11.sp, color = MossDark, fontWeight = FontWeight.Medium)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        val weekDays = listOf(21 to "一", 22 to "二", 23 to "三", 24 to "四", 25 to "五", 26 to "六", 27 to "日")
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            weekDays.forEach { (day, label) ->
                                val mark = state.calendarMarks.firstOrNull { it.dayOfMonth == day }
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(label, fontSize = 10.sp, color = LightText)
                                    val bg = when (mark?.tone) {
                                        0 -> Matcha
                                        1 -> MoodYellow
                                        2 -> MoodSky
                                        else -> Color.Transparent
                                    }
                                    val fg = when (mark?.tone) {
                                        0 -> OnMatcha
                                        1 -> MoodYellowInk
                                        2 -> MoodSkyInk
                                        else -> Muted
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(bg),
                                    ) {
                                        Text(
                                            text = mark?.moodGlyph ?: "$day",
                                            fontSize = if (mark != null) 11.sp else 11.sp,
                                            fontWeight = if (mark != null) FontWeight.Bold else FontWeight.Normal,
                                            color = fg,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        // 3. 条件待办卡片：有待整理或待出发时醒目显示，无待办自动收起
        if (draft != null || pendingRef != null) {
            item {
                val isDraftFirst = draft != null
                Surface(
                    color = if (isDraftFirst) AmberSoft else MatchaSoft,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .testTag("mine_todo_card")
                        .clickable {
                            if (isDraftFirst) onResumeDraft(draft!!) else onUseReference(pendingRef!!)
                        },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            StatusBadge(
                                text = if (isDraftFirst) "待整理记录" else "待出发参考路线",
                                containerColor = PureWhite.copy(alpha = 0.85f),
                                contentColor = if (isDraftFirst) AmberInk else MossDark,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isDraftFirst) draft!!.title else pendingRef!!.title,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (isDraftFirst) {
                                    "轨迹已暂存 · ${String.format(Locale.US, "%.1f", draft!!.distanceKm)} km"
                                } else {
                                    "${pendingRef!!.nodes.size} 个地点 · 由攻略生成，尚未走过"
                                },
                                fontSize = 11.sp,
                                color = if (isDraftFirst) AmberInk else Moss,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = if (isDraftFirst) Color(0xFFF5D89B) else Matcha,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(
                                text = if (isDraftFirst) "继续整理" else "继续出发",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isDraftFirst) AmberInk else OnMatcha,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        // 4. 一排分类标签切换（统一浏览参考路线 / 实际记录 / 我的路线 / 收藏）
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(MineCategory.entries) { category ->
                    val count = when (category) {
                        MineCategory.REFERENCE -> state.referenceRoutes.size
                        MineCategory.RECORDS -> state.walkRecords.size
                        MineCategory.MY_ROUTES -> state.userRoutes.size
                        MineCategory.FAVORITES -> state.favoriteRouteIds.size
                    }
                    SoftPillChip(
                        text = "${category.label} $count",
                        selected = state.mineCategory == category,
                        onClick = { onSelectCategory(category) },
                        modifier = Modifier.testTag("mine_cat_${category.name.lowercase()}"),
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        // 分类内容区
        when (state.mineCategory) {
            MineCategory.REFERENCE -> {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    ) {
                        Column {
                            Text(
                                text = "参考路线",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Ink,
                            )
                            Text(
                                text = "出发前的计划清单，与实际走过的记录分开保存",
                                fontSize = 11.sp,
                                color = LightText,
                            )
                        }
                        TextButton(
                            onClick = onOpenGuideImport,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("mine_guide_import_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = MossDark,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "攻略导入",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MossDark,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                if (state.referenceRoutes.isEmpty()) {
                    item { EmptyCategoryHint("还没有参考路线，可以从攻略导入或从发现页出发。") }
                } else {
                    items(state.referenceRoutes, key = { "ref_${it.id}" }) { ref ->
                        Surface(
                            color = SurfaceSoft,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 5.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onOpenReferenceDetail(ref) },
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(ref.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    StatusBadge(
                                        text = if (ref.isFromGuide) "攻略生成" else "参考计划",
                                        containerColor = AmberSoft,
                                        contentColor = AmberInk,
                                    )
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text("${ref.summary} · ${ref.nodes.size} 个地点", style = MaterialTheme.typography.bodySmall)
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TextButton(onClick = { onUseReference(ref) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text("去出发", color = MossDark, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                    TextButton(
                                        onClick = { renameTarget = RenameDialogTarget(ref.id, ref.title, isReference = true) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("编辑", color = Muted, fontSize = 12.sp)
                                    }
                                    TextButton(
                                        onClick = { onDeleteReferenceRoute(ref.id) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("删除", color = DangerInk, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            MineCategory.RECORDS -> {
                if (state.walkRecords.isEmpty()) {
                    item { EmptyCategoryHint("还没有实际漫游记录，去「记录」出发走一段吧。") }
                } else {
                    items(state.walkRecords, key = { "rec_${it.id}" }) { rec ->
                        Surface(
                            color = SurfaceSoft,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 5.dp)
                                .fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(rec.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    StatusBadge(
                                        text = if (rec.isDraft) "待整理" else "已整理",
                                        containerColor = if (rec.isDraft) AmberSoft else MatchaSoft,
                                        contentColor = if (rec.isDraft) AmberInk else MossDark,
                                    )
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    "${rec.dateShort} ${rec.timeLabel} · ${String.format(Locale.US, "%.1f", rec.distanceKm)} km · ${formatDuration(rec.elapsedSeconds)}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (rec.isDraft) {
                                        TextButton(onClick = { onResumeDraft(rec) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                            Text("继续整理", color = MossDark, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                    TextButton(onClick = { onDeleteWalkRecord(rec.id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text("删除", color = DangerInk, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            MineCategory.MY_ROUTES -> {
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        MyRouteVisibilityFilter.entries.forEach { vf ->
                            SoftPillChip(
                                text = vf.label,
                                selected = state.myRouteFilter == vf,
                                onClick = { onSelectMyRouteFilter(vf) },
                            )
                        }
                    }
                }
                val filteredRoutes = state.userRoutes.filter {
                    when (state.myRouteFilter) {
                        MyRouteVisibilityFilter.ALL -> true
                        MyRouteVisibilityFilter.PUBLISHED -> it.isPublic
                        MyRouteVisibilityFilter.PRIVATE -> !it.isPublic
                    }
                }
                if (filteredRoutes.isEmpty()) {
                    item { EmptyCategoryHint("当前筛选下还没有整理后的路线。") }
                } else {
                    items(filteredRoutes, key = { "ur_${it.id}" }) { ur ->
                        Surface(
                            color = SurfaceSoft,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 5.dp)
                                .fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    RoutePhoto(
                                        resId = ur.coverRes,
                                        contentDescription = ur.title,
                                        cornerRadius = 10.dp,
                                        modifier = Modifier.size(56.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(ur.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                            StatusBadge(
                                                text = if (ur.isPublic) "公开" else "私人",
                                                containerColor = if (ur.isPublic) MatchaSoft else HairlineStrong,
                                                contentColor = if (ur.isPublic) MossDark else Muted,
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text("${String.format(Locale.US, "%.1f", ur.distanceKm)} km · ${ur.modeSummary} · ${ur.updatedDate}", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    TextButton(onClick = { onToggleUserRouteVisibility(ur.id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Icon(
                                            imageVector = if (ur.isPublic) Icons.Outlined.Lock else Icons.Outlined.Public,
                                            contentDescription = null,
                                            tint = MossDark,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(if (ur.isPublic) "设为私人" else "设为公开", color = MossDark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    TextButton(
                                        onClick = { renameTarget = RenameDialogTarget(ur.id, ur.title, isReference = false) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("编辑", color = Muted, fontSize = 12.sp)
                                    }
                                    TextButton(onClick = { onDeleteUserRoute(ur.id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text("删除", color = DangerInk, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            MineCategory.FAVORITES -> {
                val favRoutes = state.discoveryRoutes.filter { state.favoriteRouteIds.contains(it.id) }
                if (favRoutes.isEmpty()) {
                    item { EmptyCategoryHint("还没有收藏路线，去「发现」点亮爱心吧。") }
                } else {
                    items(favRoutes, key = { "fav_${it.id}" }) { route ->
                        Surface(
                            color = SurfaceSoft,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 5.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onOpenDiscoveryDetail(route) },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(12.dp),
                            ) {
                                RoutePhoto(
                                    resId = route.coverRes,
                                    contentDescription = route.title,
                                    cornerRadius = 10.dp,
                                    modifier = Modifier.size(60.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(route.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${String.format(Locale.US, "%.1f", route.distanceKm)} km · ${route.modeSummary}", style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { onToggleFavorite(route.id) }) {
                                    Icon(Icons.Rounded.Favorite, contentDescription = "取消收藏", tint = Moss)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. 下方保留「足迹手账」时间线：只展示实际走过的路线，突出照片和记录内容
        item {
            Spacer(modifier = Modifier.height(24.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Text("足迹手账", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("留住每一次吹风与照片", fontSize = 11.sp, color = LightText)
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        if (completedRecords.isEmpty()) {
            item { EmptyCategoryHint("完成第一次实际漫游整理后，手账会出现在这里。") }
        } else {
            items(completedRecords, key = { "journal_${it.id}" }) { record ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(modifier = Modifier.width(60.dp)) {
                        Text(record.dateShort, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Moss)
                        Text(record.dayOfWeek, fontSize = 10.sp, color = LightText)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(record.timeLabel, fontSize = 10.sp, color = LightText)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(record.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
                            StatusBadge(text = record.mood)
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(record.summaryText, fontSize = 12.sp, color = Muted, lineHeight = 18.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        RoutePhoto(
                            resId = record.coverRes ?: R.drawable.img_hero_canal,
                            contentDescription = record.title,
                            uriString = record.notes.firstOrNull { it.photoUri != null }?.photoUri,
                            cornerRadius = 12.dp,
                            modifier = Modifier
                                .width(168.dp)
                                .height(106.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = Hairline, thickness = 1.dp)
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        var draftTitle by remember(target.id) { mutableStateOf(target.currentTitle) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = PureWhite,
            title = { Text("修改名称", style = MaterialTheme.typography.titleLarge) },
            text = {
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (target.isReference) onRenameReferenceRoute(target.id, draftTitle)
                        else onRenameUserRoute(target.id, draftTitle)
                        renameTarget = null
                    }
                ) {
                    Text("保存", color = MossDark, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("取消", color = Muted)
                }
            },
        )
    }
}

@Composable
private fun MineCompactStat(value: String, unit: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(unit, fontSize = 11.sp, color = Muted, modifier = Modifier.padding(bottom = 2.dp))
        }
        Text(label, fontSize = 10.sp, color = LightText)
    }
}

@Composable
private fun EmptyCategoryHint(text: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        Icon(Icons.Outlined.FavoriteBorder, contentDescription = null, tint = LightText, modifier = Modifier.size(28.dp))
        Spacer(modifier = Modifier.height(6.dp))
        Text(text, fontSize = 12.sp, color = LightText, textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullCalendarSheet(
    marks: List<CalendarWalkMark>,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PureWhite) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("2026年12月 漫步日历", style = MaterialTheme.typography.headlineSmall)
                StatusBadge(text = "共 ${marks.size} 次")
            }
            Spacer(modifier = Modifier.height(14.dp))
            val headers = listOf("日", "一", "二", "三", "四", "五", "六")
            Row(modifier = Modifier.fillMaxWidth()) {
                headers.forEach { h ->
                    Text(h, fontSize = 11.sp, color = LightText, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            // Dec 2026 starts on Tuesday (offset = 2)
            val cells = List(2) { null } + (1..31).toList()
            cells.chunked(7).forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (i in 0 until 7) {
                        val day = week.getOrNull(i)
                        val mark = if (day != null) marks.firstOrNull { it.dayOfMonth == day } else null
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).height(34.dp)) {
                            if (day != null) {
                                val bg = when (mark?.tone) {
                                    0 -> Matcha
                                    1 -> MoodYellow
                                    2 -> MoodSky
                                    else -> Color.Transparent
                                }
                                val fg = when (mark?.tone) {
                                    0 -> OnMatcha
                                    1 -> MoodYellowInk
                                    2 -> MoodSkyInk
                                    else -> Muted
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(30.dp).clip(CircleShape).background(bg),
                                ) {
                                    Text(
                                        text = mark?.moodGlyph ?: "$day",
                                        fontSize = 11.sp,
                                        fontWeight = if (mark != null) FontWeight.Bold else FontWeight.Normal,
                                        color = fg,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    user: UserProfile,
    onDismiss: () -> Unit,
    onOpenCityPicker: () -> Unit,
    onSignOut: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PureWhite) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("基础设置", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = SurfaceSoft,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onDismiss()
                        onOpenCityPicker()
                    },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                ) {
                    Text("常用城市", style = MaterialTheme.typography.titleMedium)
                    Text("${user.preferredCity} ›", style = MaterialTheme.typography.bodySmall, color = MossDark)
                }
            }
            Surface(color = SurfaceSoft, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("当前版本状态", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text("前端交互预览版（未连接云端数据库，待核对导入样本字段后接入真实后端）。", style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            TextButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text("退出当前体验账号", color = DangerInk, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
