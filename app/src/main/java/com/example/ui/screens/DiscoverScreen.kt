package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.citywalk.app.R
import com.example.data.*
import com.example.ui.CitywalkUiState
import com.example.ui.components.RoutePhoto
import com.example.ui.components.SoftPillChip
import com.example.ui.components.StatusBadge
import com.example.ui.components.formatDurationReadable
import com.example.ui.theme.*
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DiscoverScreen(
    state: CitywalkUiState,
    onSelectTopTab: (DiscoverTopTab) -> Unit,
    onSelectSubFilter: (DiscoverSubFilter) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenCityPicker: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenCityCollection: () -> Unit,
    onOpenScenePicker: () -> Unit,
    onSelectScene: (String) -> Unit,
    onSelectFeedTheme: (String) -> Unit,
    onOpenRouteDetail: (DiscoveryRoute) -> Unit,
    onToggleFavorite: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(PureWhite)
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        // 顶部栏：双文字 Tab + 胶囊搜索框 + 地图浏览
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        DiscoverTopTab.entries.forEach { tab ->
                            val active = state.discoverTopTab == tab
                            Text(
                                text = tab.label,
                                fontSize = if (active) 20.sp else 15.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) Ink else LightText,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .testTag("discover_tab_${tab.name.lowercase()}")
                                    .clickable { onSelectTopTab(tab) }
                                    .padding(vertical = 4.dp),
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(99.dp))
                                .background(SurfaceSoft)
                                .testTag("discover_city_button")
                                .clickable(onClick = onOpenCityPicker)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = "切换城市",
                                    tint = Moss,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = state.selectedCity,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Ink,
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenMap,
                            modifier = Modifier.testTag("discover_map_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Map,
                                contentDescription = "地图浏览",
                                tint = MossDark,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                // 细长胶囊搜索框
                Surface(
                    color = SurfaceSoft,
                    shape = RoundedCornerShape(99.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("discover_search_entry")
                        .clickable(onClick = onOpenSearch),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "搜索",
                            tint = Muted,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (state.discoverSearchQuery.isBlank()) "搜索路线、地点或片区" else state.discoverSearchQuery,
                            fontSize = 13.sp,
                            color = if (state.discoverSearchQuery.isBlank()) LightText else Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // 次级牛油果绿筛选胶囊（保留模板样式）
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DiscoverSubFilter.entries.forEach { sf ->
                        val active = state.discoverSubFilter == sf
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (active) Matcha else Color.Transparent)
                                .testTag("discover_sub_${sf.name.lowercase()}")
                                .clickable { onSelectSubFilter(sf) }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = sf.label,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) OnMatcha else Muted,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        if (state.discoverTopTab == DiscoverTopTab.ROUTES) {
            // 通栏氛围 Banner：点击进入城市主题路线合集页
            item {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .height(142.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .testTag("discover_hero_banner")
                        .clickable(onClick = onOpenCityCollection),
                ) {
                    RoutePhoto(
                        resId = R.drawable.img_hero_canal,
                        contentDescription = "城市漫步合集封面",
                        cornerRadius = 16.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.58f)),
                                    startY = 76f,
                                )
                            )
                            .padding(16.dp),
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "CITYWALK · ${state.selectedCity}",
                                    fontSize = 10.sp,
                                    letterSpacing = 2.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PureWhite.copy(alpha = 0.88f),
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "让脚步重新认识这座城市",
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PureWhite,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "浏览城市主题路线合集，挑一段慢慢走",
                                    fontSize = 11.sp,
                                    color = PureWhite.copy(alpha = 0.88f),
                                )
                            }
                            Surface(
                                color = PureWhite.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(99.dp),
                                modifier = Modifier.padding(start = 8.dp),
                            ) {
                                Text(
                                    text = "专题 ›",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = PureWhite,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // 为你推荐：横向画册流（无边框）
            item {
                SectionHeaderRow(
                    title = "为你推荐",
                    subtitle = "以下可能是你喜欢的漫步角落",
                    trailing = "滑动 ›",
                )
                Spacer(modifier = Modifier.height(8.dp))
                val galleryRoutes = if (state.discoverSubFilter == DiscoverSubFilter.NEARBY) {
                    state.discoveryRoutes.sortedBy { it.distanceFromMeKm }
                } else {
                    state.discoveryRoutes
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(galleryRoutes, key = { "gallery_${it.id}" }) { route ->
                        Column(
                            modifier = Modifier
                                .width(124.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenRouteDetail(route) },
                        ) {
                            RoutePhoto(
                                resId = route.coverRes,
                                contentDescription = route.title,
                                cornerRadius = 12.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(94.dp),
                            )
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = route.title,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${String.format(Locale.US, "%.1f", route.distanceKm)} km · ${route.subtitle}",
                                fontSize = 10.sp,
                                color = LightText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // 固定场景模块：回答「我现在想怎么逛」
            item {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Column {
                        Text(text = "现在想怎么逛", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(text = "选一个当下心情对应的预设场景", fontSize = 11.sp, color = LightText)
                    }
                    Text(
                        text = "全部场景 ›",
                        fontSize = 11.sp,
                        color = Muted,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(6.dp))
                            .testTag("scene_all_button")
                            .clickable(onClick = onOpenScenePicker)
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    state.presetScenes.take(4).forEach { scene ->
                        SceneEntryTile(
                            scene = scene,
                            onClick = { onSelectScene(scene.id) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // 主题筛选与路线信息流：吸顶在首屏可见，回答「路线有什么特点」
            stickyHeader(key = "sticky_feed_themes") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PureWhite.copy(alpha = 0.98f))
                        .padding(top = 4.dp, bottom = 10.dp),
                ) {
                    SectionHeaderRow(
                        title = "按主题逛路线",
                        subtitle = "轻点标签直接筛选下方推荐内容",
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val themeTabs = listOf("全部", "沿河", "老街", "吃喝", "风景")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(themeTabs, key = { "theme_$it" }) { theme ->
                            SoftPillChip(
                                text = theme,
                                selected = state.selectedFeedTheme == theme,
                                onClick = { onSelectFeedTheme(theme) },
                                testTag = "feed_theme_$theme",
                            )
                        }
                    }
                }
            }

            val baseFeedRoutes = if (state.discoverSubFilter == DiscoverSubFilter.NEARBY) {
                state.discoveryRoutes.sortedBy { it.distanceFromMeKm }
            } else {
                state.discoveryRoutes
            }
            if (state.selectedFeedTheme == "全部") {
                val sections = listOf("你附近可以走", "本周值得走", "更多实际路线")
                sections.forEach { sectionTitle ->
                    val list = baseFeedRoutes.filter { it.section == sectionTitle }
                    if (list.isNotEmpty()) {
                        item(key = "sec_$sectionTitle") {
                            SectionHeaderRow(
                                title = sectionTitle,
                                subtitle = if (sectionTitle == "你附近可以走") "从你身边出发" else null,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                        items(list, key = { "card_${sectionTitle}_${it.id}" }) { route ->
                            DiscoveryRouteCard(
                                route = route,
                                isFavorite = state.favoriteRouteIds.contains(route.id),
                                onOpenDetail = { onOpenRouteDetail(route) },
                                onToggleFavorite = { onToggleFavorite(route.id) },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        }
                        item { Spacer(modifier = Modifier.height(12.dp)) }
                    }
                }
            } else {
                val themedList = baseFeedRoutes.filter { it.tags.contains(state.selectedFeedTheme) }
                if (themedList.isEmpty()) {
                    item(key = "theme_empty") {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 32.dp),
                        ) {
                            Text(
                                text = "暂时还没有「${state.selectedFeedTheme}」主题路线",
                                fontSize = 13.sp,
                                color = Muted,
                            )
                        }
                    }
                } else {
                    item(key = "sec_theme_${state.selectedFeedTheme}") {
                        SectionHeaderRow(
                            title = "${state.selectedFeedTheme}主题",
                            subtitle = "共 ${themedList.size} 条真实走过路线",
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    items(themedList, key = { "themed_${state.selectedFeedTheme}_${it.id}" }) { route ->
                        DiscoveryRouteCard(
                            route = route,
                            isFavorite = state.favoriteRouteIds.contains(route.id),
                            onOpenDetail = { onOpenRouteDetail(route) },
                            onToggleFavorite = { onToggleFavorite(route.id) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                    item { Spacer(modifier = Modifier.height(12.dp)) }
                }
            }
        } else if (state.discoveryRoutes.none { it.isSharePost }) {
            item {
                Text("用户分享尚未接入", modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            // 用户分享 Tab：保留模板头像排 + 双列图文瀑布流，点击直达真实走过路线详情
            item {
                val shareAuthors = listOf("听风", "追云", "牧星", "枕野", "向林")
                val avatarColors = listOf(MatchaSoft, Color(0xFFFFF4D6), Color(0xFFDCEEF8), SurfaceWarmCard, Color(0xFFEDE7F6))
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(vertical = 8.dp),
                    ) {
                        items(shareAuthors.size) { idx ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape)
                                        .background(avatarColors[idx]),
                                ) {
                                    Text(
                                        text = shareAuthors[idx].take(1),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MossDark,
                                    )
                                }
                                Text(
                                    text = shareAuthors[idx],
                                    fontSize = 11.sp,
                                    color = Muted,
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = Hairline, thickness = 1.dp)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "今日热门",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "点开任意分享，即可查看真实走过的完整路线",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            item {
                val shares = state.discoveryRoutes.filter { it.isSharePost }
                val leftCol = shares.filterIndexed { i, _ -> i % 2 == 0 }
                val rightCol = shares.filterIndexed { i, _ -> i % 2 == 1 }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        leftCol.forEachIndexed { idx, post ->
                            ShareMasonryCard(
                                route = post,
                                imageHeight = if (idx % 2 == 0) 190.dp else 148.dp,
                                onClick = { onOpenRouteDetail(post) },
                            )
                        }
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        rightCol.forEachIndexed { idx, post ->
                            ShareMasonryCard(
                                route = post,
                                imageHeight = if (idx % 2 == 0) 150.dp else 192.dp,
                                onClick = { onOpenRouteDetail(post) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    subtitle: String? = null,
    trailing: String? = null,
) {
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Column {
            Text(text = title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
            if (!subtitle.isNullOrBlank()) {
                Text(text = subtitle, fontSize = 11.sp, color = LightText)
            }
        }
        if (!trailing.isNullOrBlank()) {
            Text(text = trailing, fontSize = 11.sp, color = Muted)
        }
    }
}

@Composable
private fun SceneEntryTile(
    scene: PresetScene,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = SurfaceWarmCard,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(12.dp))
            .testTag("scene_tile_${scene.id}")
            .clickable(onClick = onClick),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(6.dp),
        ) {
            RoutePhoto(
                resId = scene.coverRes,
                contentDescription = scene.label,
                cornerRadius = 9.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
            )
            Text(
                text = scene.label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun DiscoveryRouteCard(
    route: DiscoveryRoute,
    isFavorite: Boolean,
    onOpenDetail: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = WarmWhite,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenDetail),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(142.dp),
            ) {
                RoutePhoto(
                    resId = route.coverRes,
                    contentDescription = route.title,
                    cornerRadius = 16.dp,
                    modifier = Modifier.fillMaxSize(),
                )
                StatusBadge(
                    text = "真实走过",
                    containerColor = PureWhite.copy(alpha = 0.94f),
                    contentColor = MossDark,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                )
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .testTag("fav_btn_${route.id}"),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(PureWhite.copy(alpha = 0.88f)),
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (isFavorite) "取消收藏" else "收藏",
                            tint = if (isFavorite) Moss else Muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(
                    text = route.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${String.format(Locale.US, "%.1f", route.distanceKm)} km · 实际${formatDurationReadable(route.durationMinutes)} · ${route.modeSummary}",
                    fontSize = 12.sp,
                    color = Muted,
                )
                Text(
                    text = "起点：${route.startPlace} · 距我 ${String.format(Locale.US, "%.1f", route.distanceFromMeKm)} km",
                    fontSize = 11.sp,
                    color = LightText,
                )
                Spacer(modifier = Modifier.height(7.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    route.tags.take(3).forEach { tag ->
                        StatusBadge(
                            text = tag,
                            containerColor = MatchaSoft,
                            contentColor = MossDark,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareMasonryCard(
    route: DiscoveryRoute,
    imageHeight: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        RoutePhoto(
            resId = route.coverRes,
            contentDescription = route.title,
            cornerRadius = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(imageHeight),
        )
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = route.shareCaption.ifBlank { route.subtitle },
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = Ink,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(MatchaSoft),
            ) {
                Text(text = route.author.take(1), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MossDark)
            }
            Text(text = route.author, fontSize = 11.sp, color = Muted)
            Text(text = "· ${route.shareAuthorMood}", fontSize = 10.sp, color = LightText)
        }
    }
}
