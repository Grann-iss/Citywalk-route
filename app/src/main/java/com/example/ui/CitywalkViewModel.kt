package com.example.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
data class CitywalkUiState(
    val user: UserProfile = UserProfile(),
    val showAuthSheet: Boolean = false,
    val authPromptReason: String = "登录后可保存收藏、开始记录并管理个人路线。",
    val currentTab: MainTab = MainTab.DISCOVER,
    val toastMessage: String? = null,

    // Discover
    val selectedCity: String = "杭州",
    val supportedCities: List<String> = emptyList(),
    val discoverTopTab: DiscoverTopTab = DiscoverTopTab.ROUTES,
    val discoverSubFilter: DiscoverSubFilter = DiscoverSubFilter.RECOMMEND,
    val discoverSearchQuery: String = "",
    val quickFilter: String = "附近",
    val filterCriteria: DiscoverFilterCriteria = DiscoverFilterCriteria(),
    val selectedSceneId: String? = null,
    val selectedLandmarkId: String? = null,
    val showDiscoverSearchSheet: Boolean = false,
    val showDiscoverFilterSheet: Boolean = false,
    val showDiscoverMap: Boolean = false,
    val showCityCollection: Boolean = false,
    val selectedFeedTheme: String = "全部",
    val showCityPicker: Boolean = false,
    val showScenePicker: Boolean = false,
    val showLandmarkPicker: Boolean = false,
    val mapSelectedRouteId: String? = null,
    val detailDiscoveryRoute: DiscoveryRoute? = null,
    val detailReferenceRoute: ReferenceRoute? = null,
    val presetScenes: List<PresetScene> = emptyList(),
    val landmarks: List<CityLandmark> = emptyList(),
    val discoveryRoutes: List<DiscoveryRoute> = emptyList(),
    val favoriteRouteIds: Set<String> = emptySet(),

    // Record & Tidy
    val recordStage: RecordStage = RecordStage.FREE,
    val selectedReference: SelectableRouteOption? = null,
    val selectedDirection: RouteDirection = RouteDirection.FORWARD,
    val recordPanelExpanded: Boolean = false,
    val elapsedSeconds: Int = 0,
    val recordedDistanceKm: Double = 0.0,
    val currentSpeedKmh: Double = 0.0,
    val activeNotes: List<WayNote> = emptyList(),
    val pickerFilter: PickerFilter = PickerFilter.ALL,
    val pickerQuery: String = "",
    val recentRouteIds: List<String> = listOf("ref_guide_1", "canal"),
    val showNoteDrawer: Boolean = false,
    val showEndDrawer: Boolean = false,
    val showTidyBackConfirm: Boolean = false,
    val editingRecordId: String? = null, // non-null when tidying an existing draft
    val tidyTitle: String = "",
    val tidyMood: String = "轻松",
    val tidyNotes: List<WayNote> = emptyList(),
    val tidySegments: List<RouteSegment> = emptyList(),
    val tidyCoverRes: Int = R.drawable.img_hero_canal,

    // Mine
    val mineCategory: MineCategory = MineCategory.REFERENCE,
    val myRouteFilter: MyRouteVisibilityFilter = MyRouteVisibilityFilter.ALL,
    val showFullCalendar: Boolean = false,
    val showSettingsSheet: Boolean = false,
    val referenceRoutes: List<ReferenceRoute> = emptyList(),
    val walkRecords: List<WalkRecord> = emptyList(),
    val userRoutes: List<UserRoute> = emptyList(),
    val calendarMarks: List<CalendarWalkMark> = emptyList(),

    // AI Guide Import (Independent 4-step flow)
    val showGuideImport: Boolean = false,
    val guideReturnTarget: GuideReturnTarget = GuideReturnTarget.MINE_REFERENCE,
    val guideStage: GuideImportStage = GuideImportStage.SOURCE,
    val guideSourceType: GuideSourceType = GuideSourceType.TEXT,
    val guideTextInput: String = "",
    val guideImageUri: String? = null,
    val guideImageName: String? = null,
    val guideTitle: String = "",
    val guideSummary: String = "",
    val guidePoints: List<GuidePointCandidate> = emptyList(),
    val guideIsSampleMode: Boolean = true,
    val guideNoticeMessage: String = "",
    val guideError: String? = null,
    val poiMatchTargetPointId: String? = null,
    val poiSearchQuery: String = "",
    val poiCandidates: List<PoiCandidate> = emptyList(),
) {
    val isBottomNavVisible: Boolean
        get() = !showGuideImport &&
            recordStage != RecordStage.RECORDING &&
            recordStage != RecordStage.PAUSED &&
            recordStage != RecordStage.TIDY &&
            recordStage != RecordStage.PICKER

    val pendingDraftRecord: WalkRecord?
        get() = walkRecords.firstOrNull { it.isDraft }

    val pendingReferenceRoute: ReferenceRoute?
        get() = referenceRoutes.firstOrNull { it.isReady }

    val totalDistanceKm: Double
        get() = walkRecords.filter { !it.isDraft }.sumOf { it.distanceKm } + 36.4

    val filteredDiscoveryRoutes: List<DiscoveryRoute>
        get() = discoveryRoutes.filter { route ->
            val q = discoverSearchQuery.trim()
            val matchesCity = route.city == selectedCity || selectedCity == "杭州"
            val matchesQuery = q.isEmpty() || listOf(
                route.title, route.subtitle, route.startPlace, route.endPlace, route.area, route.tags.joinToString(" ")
            ).any { it.contains(q, ignoreCase = true) }
            val matchesScene = selectedSceneId == null || run {
                val sceneLabel = presetScenes.firstOrNull { it.id == selectedSceneId }?.label
                sceneLabel == null || route.scenes.contains(sceneLabel)
            }
            val matchesLandmark = selectedLandmarkId == null || run {
                val landmarkName = landmarks.firstOrNull { it.id == selectedLandmarkId }?.name
                landmarkName == null || route.startPlace == landmarkName ||
                    route.endPlace == landmarkName || route.nodes.any { it.name.contains(landmarkName) }
            }
            val matchesQuick = when (quickFilter) {
                "1小时内" -> route.durationMinutes <= 60
                "轻松走" -> route.ease == "轻松"
                "有吃喝" -> route.tags.any { it == "吃喝" || it == "咖啡" }
                else -> true
            }
            val f = filterCriteria
            val matchesStartDist = f.maxStartDistanceKm == null || route.distanceFromMeKm <= f.maxStartDistanceKm
            val matchesDuration = f.maxDurationMinutes == null || route.durationMinutes <= f.maxDurationMinutes
            val matchesRange = when (f.distanceRange) {
                "3公里内" -> route.distanceKm <= 3.0
                "3—6公里" -> route.distanceKm in 3.0..6.0
                "6公里以上" -> route.distanceKm > 6.0
                else -> true
            }
            val matchesEase = f.ease == "不限" || route.ease == f.ease
            val matchesMode = f.travelMode == "不限" ||
                route.modeSummary.contains(f.travelMode) ||
                (f.travelMode == "混合出行" && route.modeSummary.contains("＋"))
            val matchesTag = f.featureTag == "不限" || route.tags.contains(f.featureTag)

            matchesCity && matchesQuery && matchesScene && matchesLandmark &&
                matchesQuick && matchesStartDist && matchesDuration &&
                matchesRange && matchesEase && matchesMode && matchesTag
        }.let { list ->
            if (discoverSubFilter == DiscoverSubFilter.NEARBY) {
                list.sortedBy { it.distanceFromMeKm }
            } else {
                list
            }
        }

    val selectableRouteOptions: List<SelectableRouteOption>
        get() {
            val refs = referenceRoutes.map { ref ->
                SelectableRouteOption(
                    id = ref.id,
                    title = ref.title,
                    source = PickerFilter.REFERENCE,
                    sourceBadge = if (ref.isFromGuide) "攻略参考" else "参考路线",
                    meta = listOf(ref.distanceHint, ref.durationHint).filter { it.isNotBlank() }.joinToString(" · ")
                        .ifBlank { "${ref.nodes.size} 个地点" },
                    pathText = if (ref.nodes.size >= 2) "${ref.nodes.first().name} → ${ref.nodes.last().name}" else ref.summary,
                    isReady = ref.isReady,
                    isRecent = recentRouteIds.contains(ref.id),
                    nodes = ref.nodes,
                    isFromGuide = ref.isFromGuide,
                )
            }
            val myRoutes = userRoutes.map { ur ->
                SelectableRouteOption(
                    id = ur.id,
                    title = ur.title,
                    source = PickerFilter.MY_ROUTES,
                    sourceBadge = if (ur.isPublic) "我的已发布" else "我的私人",
                    meta = "${ur.modeSummary} · ${String.format(Locale.US, "%.1f", ur.distanceKm)} km",
                    pathText = "${ur.startPlace} → ${ur.endPlace}",
                    isReady = true,
                    isRecent = recentRouteIds.contains(ur.id),
                    nodes = ur.nodes,
                )
            }
            val favs = discoveryRoutes.filter { favoriteRouteIds.contains(it.id) }.map { dr ->
                SelectableRouteOption(
                    id = dr.id,
                    title = dr.title,
                    source = PickerFilter.FAVORITES,
                    sourceBadge = "我的收藏",
                    meta = "${dr.modeSummary} · ${String.format(Locale.US, "%.1f", dr.distanceKm)} km",
                    pathText = "${dr.startPlace} → ${dr.endPlace}",
                    isReady = true,
                    isRecent = recentRouteIds.contains(dr.id),
                    nodes = dr.nodes,
                )
            }
            return (refs + myRoutes + favs).distinctBy { it.id }
        }
}

class CitywalkViewModel(
    private val repository: CitywalkRepository = InMemoryCitywalkRepository(),
    private val guideAiRepository: GuideAiRepository = SampleGuideAiRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CitywalkUiState(
            supportedCities = repository.supportedCities,
            presetScenes = repository.presetScenes,
            landmarks = repository.landmarks,
            discoveryRoutes = repository.discoveryRoutes,
            favoriteRouteIds = repository.initialFavoriteIds,
            referenceRoutes = repository.initialReferenceRoutes,
            walkRecords = repository.initialWalkRecords,
            userRoutes = repository.initialUserRoutes,
            calendarMarks = repository.calendarMarks,
        )
    )
    val uiState: StateFlow<CitywalkUiState> = _uiState.asStateFlow()

    private var pendingAuthAction: (() -> Unit)? = null
    private var timerJob: Job? = null
    private var toastJob: Job? = null
    private var guideParseJob: Job? = null

    private fun showToast(message: String) {
        toastJob?.cancel()
        _uiState.update { it.copy(toastMessage = message) }
        toastJob = viewModelScope.launch {
            delay(2200)
            _uiState.update { if (it.toastMessage == message) it.copy(toastMessage = null) else it }
        }
    }

    private fun requireAuth(reason: String, action: () -> Unit) {
        if (_uiState.value.user.isLoggedIn) {
            action()
        } else {
            pendingAuthAction = action
            _uiState.update { it.copy(showAuthSheet = true, authPromptReason = reason) }
        }
    }

    fun dismissAuthSheet() {
        pendingAuthAction = null
        _uiState.update { it.copy(showAuthSheet = false) }
    }

    fun completeDemoLogin(nickname: String = "旅人小满") {
        val cleanName = nickname.trim().ifEmpty { "旅人小满" }
        _uiState.update {
            it.copy(
                user = it.user.copy(isLoggedIn = true, displayName = cleanName),
                showAuthSheet = false,
            )
        }
        val action = pendingAuthAction
        pendingAuthAction = null
        showToast("已登录 · 欢迎回来，$cleanName")
        action?.invoke()
    }

    fun signOut() {
        stopTimer()
        _uiState.update {
            it.copy(
                user = it.user.copy(isLoggedIn = false),
                showSettingsSheet = false,
                currentTab = MainTab.DISCOVER,
                recordStage = if (it.recordStage == RecordStage.RECORDING || it.recordStage == RecordStage.PAUSED) {
                    RecordStage.FREE
                } else {
                    it.recordStage
                },
            )
        }
        showToast("已退出登录")
    }

    fun selectTab(tab: MainTab) {
        if (tab == MainTab.MINE && !_uiState.value.user.isLoggedIn) {
            requireAuth("登录后可查看你的参考路线、实际记录、收藏和足迹手账。") {
                _uiState.update { it.copy(currentTab = MainTab.MINE) }
            }
            return
        }
        _uiState.update { it.copy(currentTab = tab) }
    }

    // --- Discover ---
    fun setDiscoverTopTab(tab: DiscoverTopTab) {
        _uiState.update { it.copy(discoverTopTab = tab) }
    }

    fun setDiscoverSubFilter(filter: DiscoverSubFilter) {
        _uiState.update { it.copy(discoverSubFilter = filter) }
    }

    fun updateDiscoverSearch(query: String) {
        _uiState.update { it.copy(discoverSearchQuery = query) }
    }

    fun setQuickFilter(label: String) {
        if (label == "更多筛选") {
            _uiState.update { it.copy(showDiscoverFilterSheet = true) }
            return
        }
        _uiState.update {
            it.copy(
                quickFilter = label,
                showDiscoverSearchSheet = true,
            )
        }
    }

    fun setQuickFilterInline(label: String) {
        _uiState.update { it.copy(quickFilter = label) }
    }

    fun openDiscoverSearch(open: Boolean) {
        _uiState.update { it.copy(showDiscoverSearchSheet = open) }
    }

    fun openDiscoverFilter(open: Boolean) {
        _uiState.update { it.copy(showDiscoverFilterSheet = open) }
    }

    fun applyDiscoverFilter(criteria: DiscoverFilterCriteria) {
        _uiState.update {
            it.copy(
                filterCriteria = criteria,
                showDiscoverFilterSheet = false,
                showDiscoverSearchSheet = true,
            )
        }
    }

    fun openDiscoverMap(open: Boolean) {
        _uiState.update { it.copy(showDiscoverMap = open, mapSelectedRouteId = null) }
    }

    fun openCityCollection(open: Boolean) {
        _uiState.update { it.copy(showCityCollection = open) }
    }

    fun selectFeedTheme(theme: String) {
        _uiState.update { it.copy(selectedFeedTheme = theme) }
    }

    fun selectMapPin(routeId: String?) {
        _uiState.update { it.copy(mapSelectedRouteId = routeId) }
    }

    fun openCityPicker(open: Boolean) {
        _uiState.update { it.copy(showCityPicker = open) }
    }

    fun selectCity(city: String) {
        _uiState.update {
            it.copy(
                selectedCity = city,
                user = it.user.copy(preferredCity = city),
                selectedLandmarkId = null,
                showCityPicker = false,
            )
        }
        showToast("已切换至 $city")
    }

    fun openScenePicker(open: Boolean) {
        _uiState.update { it.copy(showScenePicker = open) }
    }

    fun selectScene(sceneId: String?) {
        val label = _uiState.value.presetScenes.firstOrNull { it.id == sceneId }?.label
        _uiState.update {
            it.copy(
                selectedSceneId = sceneId,
                selectedLandmarkId = null,
                showScenePicker = false,
                showDiscoverSearchSheet = sceneId != null,
            )
        }
        if (label != null) showToast("已筛选场景：$label")
    }

    fun openLandmarkPicker(open: Boolean) {
        _uiState.update { it.copy(showLandmarkPicker = open) }
    }

    fun selectLandmark(landmarkId: String?) {
        val name = _uiState.value.landmarks.firstOrNull { it.id == landmarkId }?.name
        _uiState.update {
            it.copy(
                selectedLandmarkId = landmarkId,
                selectedSceneId = null,
                showLandmarkPicker = false,
                showDiscoverSearchSheet = landmarkId != null,
            )
        }
        if (name != null) showToast("已定位至：$name 附近路线")
    }

    fun clearDiscoverContextFilters() {
        _uiState.update {
            it.copy(
                discoverSearchQuery = "",
                selectedSceneId = null,
                selectedLandmarkId = null,
                quickFilter = "附近",
                filterCriteria = DiscoverFilterCriteria(),
            )
        }
    }

    fun openDiscoveryDetail(route: DiscoveryRoute?) {
        _uiState.update { it.copy(detailDiscoveryRoute = route, detailReferenceRoute = null) }
    }

    fun openReferenceDetail(ref: ReferenceRoute?) {
        _uiState.update { it.copy(detailReferenceRoute = ref, detailDiscoveryRoute = null) }
    }

    fun toggleFavorite(routeId: String) {
        requireAuth("登录后可收藏喜欢的路线，方便随时出发。") {
            _uiState.update { state ->
                val updated = state.favoriteRouteIds.toMutableSet()
                val added = if (updated.contains(routeId)) {
                    updated.remove(routeId); false
                } else {
                    updated.add(routeId); true
                }
                state.copy(favoriteRouteIds = updated).also {
                    showToast(if (added) "已加入我的收藏" else "已取消收藏")
                }
            }
        }
    }

    fun useDiscoveryRouteAsReference(route: DiscoveryRoute) {
        val option = SelectableRouteOption(
            id = route.id,
            title = route.title,
            source = PickerFilter.FAVORITES,
            sourceBadge = "发现路线",
            meta = "${route.modeSummary} · ${String.format(Locale.US, "%.1f", route.distanceKm)} km",
            pathText = "${route.startPlace} → ${route.endPlace}",
            isReady = true,
            isRecent = true,
            nodes = route.nodes,
        )
        _uiState.update {
            it.copy(
                detailDiscoveryRoute = null,
                showDiscoverMap = false,
                showDiscoverSearchSheet = false,
                showCityCollection = false,
                selectedReference = option,
                selectedDirection = RouteDirection.FORWARD,
                recordStage = RecordStage.FOLLOWING,
                currentTab = MainTab.RECORD,
                recentRouteIds = (listOf(route.id) + it.recentRouteIds).distinct().take(6),
            )
        }
        showToast("已设为本次参考路线")
    }

    fun useReferenceRouteToDepart(ref: ReferenceRoute) {
        val option = SelectableRouteOption(
            id = ref.id,
            title = ref.title,
            source = PickerFilter.REFERENCE,
            sourceBadge = if (ref.isFromGuide) "攻略参考" else "参考路线",
            meta = listOf(ref.distanceHint, ref.durationHint).filter { it.isNotBlank() }
                .joinToString(" · ").ifBlank { "${ref.nodes.size} 个地点" },
            pathText = if (ref.nodes.size >= 2) "${ref.nodes.first().name} → ${ref.nodes.last().name}" else ref.summary,
            isReady = ref.isReady,
            isRecent = true,
            nodes = ref.nodes,
            isFromGuide = ref.isFromGuide,
        )
        _uiState.update {
            it.copy(
                detailReferenceRoute = null,
                selectedReference = option,
                selectedDirection = RouteDirection.FORWARD,
                recordStage = RecordStage.FOLLOWING,
                currentTab = MainTab.RECORD,
                recentRouteIds = (listOf(ref.id) + it.recentRouteIds).distinct().take(6),
            )
        }
        showToast("已切换至参考路线出发")
    }

    // --- Record Flow ---
    fun openRoutePicker() {
        _uiState.update { it.copy(recordStage = RecordStage.PICKER, pickerQuery = "", pickerFilter = PickerFilter.ALL) }
    }

    fun closeRoutePicker() {
        _uiState.update {
            it.copy(recordStage = if (it.selectedReference != null) RecordStage.FOLLOWING else RecordStage.FREE)
        }
    }

    fun setPickerFilter(filter: PickerFilter) {
        _uiState.update { it.copy(pickerFilter = filter) }
    }

    fun updatePickerQuery(query: String) {
        _uiState.update { it.copy(pickerQuery = query) }
    }

    fun selectReferenceOption(option: SelectableRouteOption) {
        if (!option.isReady) {
            showToast("这条参考计划尚未完善，无法作为参考路线")
            return
        }
        _uiState.update {
            it.copy(
                selectedReference = option,
                selectedDirection = RouteDirection.FORWARD,
                recordStage = RecordStage.FOLLOWING,
                recentRouteIds = (listOf(option.id) + it.recentRouteIds).distinct().take(6),
            )
        }
        showToast("已选择参考路线")
    }

    fun cancelReferenceToFree() {
        _uiState.update {
            it.copy(
                selectedReference = null,
                selectedDirection = RouteDirection.FORWARD,
                recordStage = RecordStage.FREE,
            )
        }
        showToast("已切回自由记录")
    }

    fun setRouteDirection(direction: RouteDirection) {
        _uiState.update { it.copy(selectedDirection = direction) }
    }

    fun notifyLocated() {
        showToast("已回到当前位置")
    }

    fun notifyNavigateToStart() {
        val ref = _uiState.value.selectedReference ?: return
        val startNode = if (_uiState.value.selectedDirection == RouteDirection.FORWARD) {
            ref.nodes.firstOrNull()?.name ?: ref.pathText
        } else {
            ref.nodes.lastOrNull()?.name ?: ref.pathText
        }
        showToast("示意：打开地图导航至起点「$startNode」")
    }

    fun startRecording() {
        requireAuth("登录后可开始记录实际轨迹并保存到足迹手账。") {
            _uiState.update {
                it.copy(
                    recordStage = RecordStage.RECORDING,
                    recordPanelExpanded = false,
                    elapsedSeconds = 0,
                    recordedDistanceKm = 0.0,
                    currentSpeedKmh = 3.8,
                    activeNotes = emptyList(),
                    editingRecordId = null,
                )
            }
            startTimer()
        }
    }

    fun pauseRecording() {
        stopTimer()
        _uiState.update { it.copy(recordStage = RecordStage.PAUSED, currentSpeedKmh = 0.0) }
    }

    fun resumeRecording() {
        _uiState.update { it.copy(recordStage = RecordStage.RECORDING, currentSpeedKmh = 3.9) }
        startTimer()
    }

    fun toggleRecordPanelExpanded() {
        _uiState.update { it.copy(recordPanelExpanded = !it.recordPanelExpanded) }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000)
                _uiState.update { state ->
                    if (state.recordStage != RecordStage.RECORDING) return@update state
                    val nextSec = state.elapsedSeconds + 1
                    val nextDist = state.recordedDistanceKm + 0.0012 // ~4.3 km/h gentle walk simulation
                    state.copy(
                        elapsedSeconds = nextSec,
                        recordedDistanceKm = nextDist,
                        currentSpeedKmh = 3.6 + (nextSec % 5) * 0.15,
                    )
                }
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    fun openNoteDrawer(open: Boolean) {
        _uiState.update { it.copy(showNoteDrawer = open) }
    }

    fun saveWayNote(text: String, photoUri: String?, includeLocation: Boolean) {
        if (text.isBlank() && photoUri == null && !includeLocation) {
            showToast("请至少添加文字、照片或标记地点")
            return
        }
        val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val refNodes = _uiState.value.selectedReference?.nodes.orEmpty()
        val placeName = if (includeLocation) {
            refNodes.getOrNull(_uiState.value.activeNotes.size % refNodes.size.coerceAtLeast(1))?.name
                ?: "湖墅南路附近"
        } else {
            "未标记位置"
        }
        val note = WayNote(
            id = "wn_${System.currentTimeMillis()}",
            timeLabel = timeStr,
            place = placeName,
            text = text.trim().ifEmpty { "记录了此刻的街景" },
            photoUri = photoUri,
            includeLocation = includeLocation,
        )
        _uiState.update {
            it.copy(
                activeNotes = it.activeNotes + note,
                showNoteDrawer = false,
            )
        }
        showToast("已记录途中时刻")
    }

    fun openEndDrawer(open: Boolean) {
        if (open) {
            // 弹出结束确认期间暂停计时，确保展示数值与确认结果一致
            stopTimer()
            _uiState.update { it.copy(showEndDrawer = true) }
        } else {
            _uiState.update { it.copy(showEndDrawer = false) }
            if (_uiState.value.recordStage == RecordStage.RECORDING) {
                startTimer()
            }
        }
    }

    fun continueRecordingFromEndDrawer() {
        _uiState.update {
            it.copy(
                showEndDrawer = false,
                recordStage = RecordStage.RECORDING,
                currentSpeedKmh = if (it.currentSpeedKmh <= 0.0) 3.8 else it.currentSpeedKmh,
            )
        }
        startTimer()
    }

    fun finishToTidy() {
        stopTimer()
        val state = _uiState.value
        val nodes = orderedNodesForCurrentSession(state)
        val segments = buildSegmentsFromNodes(nodes)
        val defaultTitle = state.selectedReference?.title?.let { "漫游 · $it" } ?: "沿运河的这次漫游"
        val coverRes = state.discoveryRoutes.firstOrNull { it.id == state.selectedReference?.id }?.coverRes
            ?: R.drawable.img_hero_canal
        _uiState.update {
            it.copy(
                showEndDrawer = false,
                recordStage = RecordStage.TIDY,
                editingRecordId = null,
                tidyTitle = defaultTitle,
                tidyMood = "轻松",
                tidyNotes = it.activeNotes,
                tidySegments = segments,
                tidyCoverRes = coverRes,
            )
        }
    }

    private fun orderedNodesForCurrentSession(state: CitywalkUiState): List<RouteNode> {
        val refNodes = state.selectedReference?.nodes
        if (!refNodes.isNullOrEmpty() && refNodes.size >= 2) {
            return if (state.selectedDirection == RouteDirection.REVERSE) refNodes.reversed() else refNodes
        }
        return listOf(
            RouteNode("sn_1", "拱宸桥", "", 0.18f, 0.25f),
            RouteNode("sn_2", "桥西直街", "", 0.48f, 0.48f),
            RouteNode("sn_3", "运河公园", "", 0.80f, 0.66f),
        )
    }

    private fun buildSegmentsFromNodes(nodes: List<RouteNode>): List<RouteSegment> {
        if (nodes.size < 2) {
            return listOf(RouteSegment("seg_0", "起点", "终点", TravelMode.WALK))
        }
        return nodes.zipWithNext().mapIndexed { index, (from, to) ->
            RouteSegment(
                id = "seg_${index}_${from.id}_${to.id}",
                fromName = from.name,
                toName = to.name,
                travelMode = TravelMode.WALK,
            )
        }
    }

    fun saveAsDraftFromEnd() {
        stopTimer()
        val state = _uiState.value
        val now = Date()
        val draft = WalkRecord(
            id = "rec_${System.currentTimeMillis()}",
            title = state.selectedReference?.title?.let { "$it（待整理）" } ?: "一次自由漫游（待整理）",
            dateShort = SimpleDateFormat("MM/dd", Locale.getDefault()).format(now),
            dayOfWeek = SimpleDateFormat("EEE", Locale.SIMPLIFIED_CHINESE).format(now),
            timeLabel = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now),
            distanceKm = state.recordedDistanceKm.coerceAtLeast(0.4),
            elapsedSeconds = state.elapsedSeconds.coerceAtLeast(60),
            mood = "轻松",
            summaryText = "实际轨迹与途中记录已暂存，可随时在「我的」继续整理。",
            isDraft = true,
            linkedReferenceTitle = state.selectedReference?.title,
            direction = state.selectedDirection,
            notes = state.activeNotes,
            segments = buildSegmentsFromNodes(orderedNodesForCurrentSession(state)),
            coverRes = R.drawable.img_hero_canal,
        )
        _uiState.update {
            it.copy(
                showEndDrawer = false,
                walkRecords = listOf(draft) + it.walkRecords,
                recordStage = if (it.selectedReference != null) RecordStage.FOLLOWING else RecordStage.FREE,
                currentTab = MainTab.MINE,
                mineCategory = MineCategory.RECORDS,
            )
        }
        showToast("已暂存到待整理记录")
    }

    fun resumeTidyDraft(record: WalkRecord) {
        _uiState.update {
            it.copy(
                editingRecordId = record.id,
                tidyTitle = record.title.removeSuffix("（待整理）"),
                tidyMood = record.mood,
                tidyNotes = record.notes,
                tidySegments = record.segments.ifEmpty {
                    listOf(RouteSegment("seg_d1", "起点", "终点", TravelMode.WALK))
                },
                tidyCoverRes = record.coverRes ?: R.drawable.img_hero_canal,
                elapsedSeconds = record.elapsedSeconds,
                recordedDistanceKm = record.distanceKm,
                recordStage = RecordStage.TIDY,
                currentTab = MainTab.RECORD,
            )
        }
    }

    fun updateTidyTitle(title: String) {
        _uiState.update { it.copy(tidyTitle = title) }
    }

    fun updateTidyMood(mood: String) {
        _uiState.update { it.copy(tidyMood = mood) }
    }

    fun updateSegmentMode(segmentId: String, mode: TravelMode) {
        _uiState.update { state ->
            state.copy(
                tidySegments = state.tidySegments.map {
                    if (it.id == segmentId) it.copy(travelMode = mode) else it
                }
            )
        }
    }

    fun updateTidyNote(noteId: String, place: String, text: String, photoUri: String? = null) {
        _uiState.update { state ->
            state.copy(
                tidyNotes = state.tidyNotes.map {
                    if (it.id == noteId) it.copy(
                        place = place,
                        text = text,
                        photoUri = photoUri ?: it.photoUri,
                    ) else it
                }
            )
        }
    }

    fun openTidyBackConfirm(open: Boolean) {
        _uiState.update { it.copy(showTidyBackConfirm = open) }
    }

    fun saveTidyAsDraftAndExit() {
        val state = _uiState.value
        val existingId = state.editingRecordId
        val updatedRecords = if (existingId != null) {
            state.walkRecords.map {
                if (it.id == existingId) it.copy(
                    title = state.tidyTitle.trim().ifEmpty { "待整理漫游" },
                    mood = state.tidyMood,
                    notes = state.tidyNotes,
                    segments = state.tidySegments,
                    isDraft = true,
                ) else it
            }
        } else {
            val now = Date()
            listOf(
                WalkRecord(
                    id = "rec_${System.currentTimeMillis()}",
                    title = state.tidyTitle.trim().ifEmpty { "待整理漫游" },
                    dateShort = SimpleDateFormat("MM/dd", Locale.getDefault()).format(now),
                    dayOfWeek = SimpleDateFormat("EEE", Locale.SIMPLIFIED_CHINESE).format(now),
                    timeLabel = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now),
                    distanceKm = state.recordedDistanceKm.coerceAtLeast(0.4),
                    elapsedSeconds = state.elapsedSeconds.coerceAtLeast(60),
                    mood = state.tidyMood,
                    summaryText = "已暂存整理草稿，可随时继续完成。",
                    isDraft = true,
                    notes = state.tidyNotes,
                    segments = state.tidySegments,
                    coverRes = state.tidyCoverRes,
                )
            ) + state.walkRecords
        }
        _uiState.update {
            it.copy(
                showTidyBackConfirm = false,
                walkRecords = updatedRecords,
                editingRecordId = null,
                recordStage = if (it.selectedReference != null) RecordStage.FOLLOWING else RecordStage.FREE,
                currentTab = MainTab.MINE,
                mineCategory = MineCategory.RECORDS,
            )
        }
        showToast("已暂存待整理")
    }

    fun discardTidyChanges() {
        _uiState.update {
            it.copy(
                showTidyBackConfirm = false,
                editingRecordId = null,
                recordStage = if (it.selectedReference != null) RecordStage.FOLLOWING else RecordStage.FREE,
            )
        }
    }

    fun commitTidyRoute(isPublic: Boolean) {
        val state = _uiState.value
        val title = state.tidyTitle.trim().ifEmpty { "本次城市漫游" }
        val dist = state.recordedDistanceKm.coerceAtLeast(0.6)
        val sec = state.elapsedSeconds.coerceAtLeast(180)
        val now = Date()
        val dateShort = SimpleDateFormat("MM/dd", Locale.getDefault()).format(now)
        val dayOfWeek = SimpleDateFormat("EEE", Locale.SIMPLIFIED_CHINESE).format(now)
        val timeLabel = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
        val distinctModes = state.tidySegments.map { it.travelMode.label }.distinct()
        val modeSummary = distinctModes.joinToString("＋").ifEmpty { "徒步" }
        val summaryText = state.tidyNotes.firstOrNull()?.text
            ?: "沿着真实轨迹慢慢走完了这段路线，心情很轻盈。"

        val recordId = state.editingRecordId ?: "rec_${System.currentTimeMillis()}"
        val updatedRecords = if (state.editingRecordId != null) {
            state.walkRecords.map {
                if (it.id == recordId) it.copy(
                    title = title,
                    mood = state.tidyMood,
                    summaryText = summaryText,
                    isDraft = false,
                    notes = state.tidyNotes,
                    segments = state.tidySegments,
                ) else it
            }
        } else {
            listOf(
                WalkRecord(
                    id = recordId,
                    title = title,
                    dateShort = dateShort,
                    dayOfWeek = dayOfWeek,
                    timeLabel = timeLabel,
                    distanceKm = dist,
                    elapsedSeconds = sec,
                    mood = state.tidyMood,
                    summaryText = summaryText,
                    isDraft = false,
                    linkedReferenceTitle = state.selectedReference?.title,
                    direction = state.selectedDirection,
                    notes = state.tidyNotes,
                    segments = state.tidySegments,
                    coverRes = state.tidyCoverRes,
                )
            ) + state.walkRecords
        }

        val startPlace = state.tidySegments.firstOrNull()?.fromName ?: "起点"
        val endPlace = state.tidySegments.lastOrNull()?.toName ?: "终点"
        val newNodes = buildList {
            state.tidySegments.forEachIndexed { i, seg ->
                add(RouteNode("un_${recordId}_$i", seg.fromName, "", 0.18f + i * 0.25f, 0.28f + (i % 2) * 0.22f))
                if (i == state.tidySegments.lastIndex) {
                    add(RouteNode("un_${recordId}_end", seg.toName, "", 0.82f, 0.64f))
                }
            }
        }
        val newUserRoute = UserRoute(
            id = "ur_${System.currentTimeMillis()}",
            sourceRecordId = recordId,
            title = title,
            summary = summaryText,
            distanceKm = dist,
            elapsedSeconds = sec,
            isPublic = isPublic,
            updatedDate = dateShort,
            modeSummary = modeSummary,
            startPlace = startPlace,
            endPlace = endPlace,
            segments = state.tidySegments,
            nodes = newNodes,
            coverRes = state.tidyCoverRes,
        )

        // Sync to Discover shares only when user explicitly publishes
        val updatedDiscovery = if (isPublic) {
            listOf(
                DiscoveryRoute(
                    id = newUserRoute.id,
                    title = title,
                    subtitle = summaryText,
                    intro = "由 ${state.user.displayName} 真实走过并公开发布的城市漫游路线。",
                    city = state.selectedCity,
                    startPlace = startPlace,
                    endPlace = endPlace,
                    area = state.selectedCity,
                    distanceKm = dist,
                    durationMinutes = (sec / 60).coerceAtLeast(5),
                    distanceFromMeKm = 0.3,
                    ease = "轻松",
                    modeSummary = modeSummary,
                    tags = listOf("真实走过", distinctModes.firstOrNull() ?: "徒步"),
                    scenes = listOf("周末半日"),
                    author = state.user.displayName,
                    walkedDate = SimpleDateFormat("yyyy.MM.dd", Locale.getDefault()).format(now),
                    section = "你附近可以走",
                    coverRes = state.tidyCoverRes,
                    isSharePost = true,
                    shareCaption = summaryText,
                    shareAuthorMood = state.tidyMood,
                    nodes = newNodes,
                )
            ) + state.discoveryRoutes
        } else {
            state.discoveryRoutes
        }

        _uiState.update {
            it.copy(
                walkRecords = updatedRecords,
                userRoutes = listOf(newUserRoute) + it.userRoutes,
                discoveryRoutes = updatedDiscovery,
                editingRecordId = null,
                recordStage = if (it.selectedReference != null) RecordStage.FOLLOWING else RecordStage.FREE,
                currentTab = MainTab.MINE,
                mineCategory = MineCategory.MY_ROUTES,
                myRouteFilter = if (isPublic) MyRouteVisibilityFilter.PUBLISHED else MyRouteVisibilityFilter.PRIVATE,
            )
        }
        showToast(if (isPublic) "已公开发布到发现与我的路线" else "已保存为私人路线")
    }

    // --- Mine ---
    fun setMineCategory(category: MineCategory) {
        _uiState.update { it.copy(mineCategory = category) }
    }

    fun setMyRouteFilter(filter: MyRouteVisibilityFilter) {
        _uiState.update { it.copy(myRouteFilter = filter) }
    }

    fun openFullCalendar(open: Boolean) {
        _uiState.update { it.copy(showFullCalendar = open) }
    }

    fun openSettingsSheet(open: Boolean) {
        _uiState.update { it.copy(showSettingsSheet = open) }
    }

    fun toggleUserRouteVisibility(routeId: String) {
        _uiState.update { state ->
            val target = state.userRoutes.firstOrNull { it.id == routeId } ?: return@update state
            val nextPublic = !target.isPublic
            showToast(if (nextPublic) "已切换为公开路线" else "已设为仅自己可见（私人）")
            state.copy(
                userRoutes = state.userRoutes.map {
                    if (it.id == routeId) it.copy(isPublic = nextPublic) else it
                }
            )
        }
    }

    fun renameUserRoute(routeId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        _uiState.update { state ->
            state.copy(
                userRoutes = state.userRoutes.map {
                    if (it.id == routeId) it.copy(title = clean) else it
                }
            )
        }
        showToast("路线名称已更新")
    }

    fun deleteUserRoute(routeId: String) {
        _uiState.update { state ->
            state.copy(userRoutes = state.userRoutes.filterNot { it.id == routeId })
        }
        showToast("已删除该路线")
    }

    fun renameReferenceRoute(refId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        _uiState.update { state ->
            state.copy(
                referenceRoutes = state.referenceRoutes.map {
                    if (it.id == refId) it.copy(title = clean) else it
                }
            )
        }
        showToast("参考路线名称已更新")
    }

    fun deleteReferenceRoute(refId: String) {
        _uiState.update { state ->
            state.copy(
                referenceRoutes = state.referenceRoutes.filterNot { it.id == refId },
                selectedReference = state.selectedReference?.takeIf { it.id != refId },
            )
        }
        showToast("已删除参考路线")
    }

    fun deleteWalkRecord(recordId: String) {
        _uiState.update { state ->
            state.copy(walkRecords = state.walkRecords.filterNot { it.id == recordId })
        }
        showToast("已删除该漫游记录")
    }

    // --- AI Guide Import (Independent 4-step flow) ---
    fun openGuideImport(returnTarget: GuideReturnTarget) {
        requireAuth("登录后可将攻略整理并保存到你的参考路线。") {
            _uiState.update {
                it.copy(
                    showGuideImport = true,
                    guideReturnTarget = returnTarget,
                    guideStage = GuideImportStage.SOURCE,
                    guideSourceType = GuideSourceType.TEXT,
                    guideTextInput = "",
                    guideImageUri = null,
                    guideImageName = null,
                    guideError = null,
                    poiMatchTargetPointId = null,
                )
            }
        }
    }

    fun closeGuideImport() {
        guideParseJob?.cancel()
        _uiState.update { it.copy(showGuideImport = false, poiMatchTargetPointId = null) }
    }

    fun handleGuideBack() {
        when (_uiState.value.guideStage) {
            GuideImportStage.SOURCE -> closeGuideImport()
            GuideImportStage.LOADING -> {
                guideParseJob?.cancel()
                _uiState.update { it.copy(guideStage = GuideImportStage.SOURCE) }
            }
            GuideImportStage.REVIEW -> _uiState.update { it.copy(guideStage = GuideImportStage.SOURCE) }
            GuideImportStage.PREVIEW -> _uiState.update { it.copy(guideStage = GuideImportStage.REVIEW) }
        }
    }

    fun setGuideSourceType(type: GuideSourceType) {
        _uiState.update { it.copy(guideSourceType = type, guideError = null) }
    }

    fun updateGuideTextInput(text: String) {
        _uiState.update { it.copy(guideTextInput = text, guideError = null) }
    }

    fun fillGuideExampleText() {
        _uiState.update {
            it.copy(
                guideSourceType = GuideSourceType.TEXT,
                guideTextInput = "坝子桥坐水上巴士到梅花碑，下船后走五柳巷，再逛十五奎巷、晓霞弄和河坊街，途中可以去街角手冲咖啡坐一会。",
                guideError = null,
            )
        }
    }

    fun setGuideImage(uri: String?, name: String?) {
        _uiState.update { it.copy(guideImageUri = uri, guideImageName = name, guideError = null) }
    }

    fun analyzeGuide() {
        val state = _uiState.value
        if (state.guideSourceType == GuideSourceType.IMAGE && state.guideImageUri == null) {
            _uiState.update { it.copy(guideError = "请先选择一张攻略截图。") }
            return
        }
        if (state.guideSourceType == GuideSourceType.TEXT && state.guideTextInput.isBlank()) {
            _uiState.update { it.copy(guideError = "请先粘贴文字攻略内容。") }
            return
        }
        guideParseJob?.cancel()
        _uiState.update { it.copy(guideStage = GuideImportStage.LOADING, guideError = null) }
        guideParseJob = viewModelScope.launch {
            val result = guideAiRepository.parseGuide(
                sourceType = state.guideSourceType,
                textContent = state.guideTextInput,
                imageUri = state.guideImageUri,
                city = state.selectedCity,
            )
            if (result.points.isEmpty()) {
                _uiState.update {
                    it.copy(
                        guideStage = GuideImportStage.SOURCE,
                        guideError = "未能识别出足够地点，请尝试补充更多地名或填入示例。",
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        guideStage = GuideImportStage.REVIEW,
                        guideTitle = result.title,
                        guideSummary = result.summary,
                        guidePoints = result.points,
                        guideIsSampleMode = result.isSampleMode,
                        guideNoticeMessage = result.noticeMessage,
                    )
                }
            }
        }
    }

    fun updateGuideTitle(title: String) {
        _uiState.update { it.copy(guideTitle = title) }
    }

    fun moveGuidePoint(index: Int, delta: Int) {
        _uiState.update { state ->
            val target = index + delta
            if (target !in state.guidePoints.indices) return@update state
            val list = state.guidePoints.toMutableList()
            val item = list.removeAt(index)
            list.add(target, item)
            state.copy(guidePoints = list)
        }
    }

    fun toggleGuidePointEnabled(pointId: String) {
        _uiState.update { state ->
            state.copy(
                guidePoints = state.guidePoints.map {
                    if (it.id == pointId) it.copy(isEnabled = !it.isEnabled) else it
                }
            )
        }
    }

    fun openPoiMatchSheet(point: GuidePointCandidate) {
        viewModelScope.launch {
            val candidates = guideAiRepository.searchPoiCandidates(point.name, _uiState.value.selectedCity)
            _uiState.update {
                it.copy(
                    poiMatchTargetPointId = point.id,
                    poiSearchQuery = point.name,
                    poiCandidates = candidates,
                )
            }
        }
    }

    fun closePoiMatchSheet() {
        _uiState.update { it.copy(poiMatchTargetPointId = null) }
    }

    fun updatePoiSearchQuery(query: String) {
        _uiState.update { it.copy(poiSearchQuery = query) }
        viewModelScope.launch {
            val candidates = guideAiRepository.searchPoiCandidates(query, _uiState.value.selectedCity)
            _uiState.update { it.copy(poiCandidates = candidates) }
        }
    }

    fun confirmPoiMatch(candidate: PoiCandidate) {
        val targetId = _uiState.value.poiMatchTargetPointId ?: return
        _uiState.update { state ->
            state.copy(
                poiMatchTargetPointId = null,
                guidePoints = state.guidePoints.map {
                    if (it.id == targetId) it.copy(
                        name = candidate.name,
                        isMatched = true,
                        matchedLabel = candidate.addressHint,
                        mapX = candidate.mapX,
                        mapY = candidate.mapY,
                    ) else it
                },
                guideError = null,
            )
        }
        showToast("已确认地点：${candidate.name}")
    }

    fun addGuidePoint(name: String, note: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val newPt = GuidePointCandidate(
            id = "gp_manual_${System.currentTimeMillis()}",
            name = clean,
            note = note.trim().ifEmpty { "手动补充，请点击确认地图匹配" },
            isMatched = false,
            isEnabled = true,
            mapX = 0.5f,
            mapY = 0.5f,
        )
        _uiState.update { it.copy(guidePoints = it.guidePoints + newPt, guideError = null) }
    }

    fun proceedToGuidePreview() {
        val enabled = _uiState.value.guidePoints.filter { it.isEnabled }
        if (enabled.size < 2) {
            _uiState.update { it.copy(guideError = "至少保留两个地点才能生成参考路线。") }
            return
        }
        if (enabled.any { !it.isMatched }) {
            _uiState.update { it.copy(guideError = "还有启用中的地点未完成地图匹配，请点开确认。") }
            return
        }
        _uiState.update { it.copy(guideStage = GuideImportStage.PREVIEW, guideError = null) }
    }

    fun saveGuideAsReference(useNow: Boolean) {
        val state = _uiState.value
        val enabled = state.guidePoints.filter { it.isEnabled }
        val nodes = enabled.mapIndexed { idx, pt ->
            RouteNode(
                id = "gn_${System.currentTimeMillis()}_$idx",
                name = pt.name,
                tip = pt.note,
                mapX = pt.mapX,
                mapY = pt.mapY,
            )
        }
        val newRef = ReferenceRoute(
            id = "ref_${System.currentTimeMillis()}",
            title = state.guideTitle.trim().ifEmpty { "攻略整理的参考路线" },
            summary = "由攻略生成 · 尚未实际走过",
            city = state.selectedCity,
            nodes = nodes,
            isFromGuide = true,
            isReady = true,
            distanceHint = "${nodes.size} 个地点",
            durationHint = "出发后记录实际用时",
        )
        if (useNow) {
            val option = SelectableRouteOption(
                id = newRef.id,
                title = newRef.title,
                source = PickerFilter.REFERENCE,
                sourceBadge = "攻略参考",
                meta = "${nodes.size} 个地点 · 由攻略生成",
                pathText = "${nodes.first().name} → ${nodes.last().name}",
                isReady = true,
                isRecent = true,
                nodes = nodes,
                isFromGuide = true,
            )
            _uiState.update {
                it.copy(
                    referenceRoutes = listOf(newRef) + it.referenceRoutes,
                    showGuideImport = false,
                    selectedReference = option,
                    selectedDirection = RouteDirection.FORWARD,
                    recordStage = RecordStage.FOLLOWING,
                    currentTab = MainTab.RECORD,
                    recentRouteIds = (listOf(newRef.id) + it.recentRouteIds).distinct().take(6),
                )
            }
            showToast("已保存参考路线，准备出发")
        } else {
            _uiState.update {
                it.copy(
                    referenceRoutes = listOf(newRef) + it.referenceRoutes,
                    showGuideImport = false,
                    currentTab = if (it.guideReturnTarget == GuideReturnTarget.RECORD_PICKER) MainTab.RECORD else MainTab.MINE,
                    recordStage = if (it.guideReturnTarget == GuideReturnTarget.RECORD_PICKER) RecordStage.PICKER else it.recordStage,
                    mineCategory = MineCategory.REFERENCE,
                )
            }
            showToast("已保存到参考路线")
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopTimer()
    }
}
