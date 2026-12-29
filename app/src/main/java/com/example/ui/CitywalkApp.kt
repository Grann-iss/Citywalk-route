package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.GuideReturnTarget
import com.example.data.MainTab
import com.example.data.RecordStage
import com.example.ui.components.AuthPromptSheet
import com.example.ui.components.CitywalkBottomNavBar
import com.example.ui.components.ToastBanner
import com.example.ui.screens.*

@Composable
fun CitywalkApp(
    viewModel: CitywalkViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Non-Discover tab back returns to Discover cleanly
    BackHandler(
        enabled = state.currentTab != MainTab.DISCOVER &&
            !state.showGuideImport &&
            state.detailDiscoveryRoute == null &&
            state.detailReferenceRoute == null &&
            !state.showDiscoverSearchSheet &&
            !state.showDiscoverMap &&
            !state.showCityCollection &&
            state.recordStage != RecordStage.PICKER &&
            state.recordStage != RecordStage.TIDY,
    ) {
        viewModel.selectTab(MainTab.DISCOVER)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 主视图（保留 3 栏：发现 / 记录 / 我的）
        when (state.currentTab) {
            MainTab.DISCOVER -> DiscoverScreen(
                state = state,
                onSelectTopTab = viewModel::setDiscoverTopTab,
                onSelectSubFilter = viewModel::setDiscoverSubFilter,
                onOpenSearch = { viewModel.openDiscoverSearch(true) },
                onOpenCityPicker = { viewModel.openCityPicker(true) },
                onOpenMap = { viewModel.openDiscoverMap(true) },
                onOpenCityCollection = { viewModel.openCityCollection(true) },
                onOpenScenePicker = { viewModel.openScenePicker(true) },
                onSelectScene = viewModel::selectScene,
                onSelectFeedTheme = viewModel::selectFeedTheme,
                onOpenRouteDetail = viewModel::openDiscoveryDetail,
                onToggleFavorite = viewModel::toggleFavorite,
                modifier = Modifier.padding(bottom = if (state.isBottomNavVisible) 64.dp else 0.dp),
            )

            MainTab.RECORD -> RecordScreen(
                state = state,
                onOpenPicker = viewModel::openRoutePicker,
                onCancelReference = viewModel::cancelReferenceToFree,
                onSetDirection = viewModel::setRouteDirection,
                onNavigateToStart = viewModel::notifyNavigateToStart,
                onStartRecording = viewModel::startRecording,
                onPauseRecording = viewModel::pauseRecording,
                onResumeRecording = viewModel::resumeRecording,
                onToggleExpanded = viewModel::toggleRecordPanelExpanded,
                onOpenNoteDrawer = { viewModel.openNoteDrawer(true) },
                onOpenEndDrawer = { viewModel.openEndDrawer(true) },
                onLocateClick = { viewModel.notifyLocated() },
                modifier = Modifier.padding(bottom = if (state.isBottomNavVisible) 64.dp else 0.dp),
            )

            MainTab.MINE -> MineScreen(
                state = state,
                onOpenCityPicker = { viewModel.openCityPicker(true) },
                onOpenSettings = { viewModel.openSettingsSheet(true) },
                onOpenFullCalendar = { viewModel.openFullCalendar(true) },
                onResumeDraft = viewModel::resumeTidyDraft,
                onUseReference = viewModel::useReferenceRouteToDepart,
                onOpenReferenceDetail = viewModel::openReferenceDetail,
                onSelectCategory = viewModel::setMineCategory,
                onSelectMyRouteFilter = viewModel::setMyRouteFilter,
                onOpenGuideImport = { viewModel.openGuideImport(GuideReturnTarget.MINE_REFERENCE) },
                onToggleUserRouteVisibility = viewModel::toggleUserRouteVisibility,
                onRenameUserRoute = viewModel::renameUserRoute,
                onDeleteUserRoute = viewModel::deleteUserRoute,
                onRenameReferenceRoute = viewModel::renameReferenceRoute,
                onDeleteReferenceRoute = viewModel::deleteReferenceRoute,
                onDeleteWalkRecord = viewModel::deleteWalkRecord,
                onOpenDiscoveryDetail = viewModel::openDiscoveryDetail,
                onToggleFavorite = viewModel::toggleFavorite,
                modifier = Modifier.padding(bottom = if (state.isBottomNavVisible) 64.dp else 0.dp),
            )
        }

        // 底部导航（记录中、暂停、整理、选择参考路线、AI导入时自动隐藏）
        if (state.isBottomNavVisible) {
            CitywalkBottomNavBar(
                currentTab = state.currentTab,
                onSelectTab = viewModel::selectTab,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        // 发现页全屏二级层：城市主题路线合集
        if (state.showCityCollection) {
            CityThemeCollectionScreen(
                city = state.selectedCity,
                routes = state.discoveryRoutes,
                favoriteIds = state.favoriteRouteIds,
                onBack = { viewModel.openCityCollection(false) },
                onOpenRouteDetail = viewModel::openDiscoveryDetail,
                onToggleFavorite = viewModel::toggleFavorite,
            )
        }

        // 发现页全屏二级层：搜索与筛选
        if (state.showDiscoverSearchSheet) {
            DiscoverSearchScreen(
                state = state,
                onBack = { viewModel.openDiscoverSearch(false) },
                onQueryChange = viewModel::updateDiscoverSearch,
                onOpenFilters = { viewModel.openDiscoverFilter(true) },
                onSwitchToMap = {
                    viewModel.openDiscoverSearch(false)
                    viewModel.openDiscoverMap(true)
                },
                onClearContext = viewModel::clearDiscoverContextFilters,
                onOpenRouteDetail = viewModel::openDiscoveryDetail,
                onToggleFavorite = viewModel::toggleFavorite,
            )
        }

        // 发现页地图浏览
        if (state.showDiscoverMap) {
            DiscoverMapScreen(
                routes = state.filteredDiscoveryRoutes.ifEmpty { state.discoveryRoutes },
                selectedRouteId = state.mapSelectedRouteId,
                onBack = { viewModel.openDiscoverMap(false) },
                onSelectPin = viewModel::selectMapPin,
                onOpenDetail = viewModel::openDiscoveryDetail,
            )
        }

        // 记录二级层：选择参考路线
        if (state.currentTab == MainTab.RECORD && state.recordStage == RecordStage.PICKER) {
            RoutePickerScreen(
                state = state,
                onBack = viewModel::closeRoutePicker,
                onQueryChange = viewModel::updatePickerQuery,
                onSelectFilter = viewModel::setPickerFilter,
                onSelectOption = viewModel::selectReferenceOption,
                onOpenGuideImport = { viewModel.openGuideImport(GuideReturnTarget.RECORD_PICKER) },
            )
        }

        // 记录二级层：结束整理页
        if (state.currentTab == MainTab.RECORD && state.recordStage == RecordStage.TIDY) {
            TidyRouteScreen(
                state = state,
                onRequestBack = { viewModel.openTidyBackConfirm(true) },
                onTitleChange = viewModel::updateTidyTitle,
                onMoodChange = viewModel::updateTidyMood,
                onSegmentModeChange = viewModel::updateSegmentMode,
                onUpdateNote = { id, place, text -> viewModel.updateTidyNote(id, place, text) },
                onSavePrivate = { viewModel.commitTidyRoute(isPublic = false) },
                onPublishPublic = { viewModel.commitTidyRoute(isPublic = true) },
                onDismissBackConfirm = { viewModel.openTidyBackConfirm(false) },
                onSaveDraftAndExit = viewModel::saveTidyAsDraftAndExit,
                onDiscardAndExit = viewModel::discardTidyChanges,
            )
        }

        // 路线详情（区分真实走过与参考路线）
        if (state.detailDiscoveryRoute != null || state.detailReferenceRoute != null) {
            val dr = state.detailDiscoveryRoute
            val rr = state.detailReferenceRoute
            RouteDetailScreen(
                discoveryRoute = dr,
                referenceRoute = rr,
                isFavorite = dr != null && state.favoriteRouteIds.contains(dr.id),
                onBack = {
                    viewModel.openDiscoveryDetail(null)
                    viewModel.openReferenceDetail(null)
                },
                onToggleFavorite = { dr?.let { viewModel.toggleFavorite(it.id) } },
                onStartFollowing = {
                    when {
                        dr != null -> viewModel.useDiscoveryRouteAsReference(dr)
                        rr != null -> viewModel.useReferenceRouteToDepart(rr)
                    }
                },
            )
        }

        // 独立 4 步 AI 攻略导入全屏流程
        if (state.showGuideImport) {
            GuideImportScreen(
                state = state,
                onBack = viewModel::handleGuideBack,
                onSelectSourceType = viewModel::setGuideSourceType,
                onTextChange = viewModel::updateGuideTextInput,
                onFillExample = viewModel::fillGuideExampleText,
                onImageSelected = viewModel::setGuideImage,
                onAnalyze = viewModel::analyzeGuide,
                onTitleChange = viewModel::updateGuideTitle,
                onMovePoint = viewModel::moveGuidePoint,
                onTogglePoint = viewModel::toggleGuidePointEnabled,
                onOpenPoiMatch = viewModel::openPoiMatchSheet,
                onClosePoiMatch = viewModel::closePoiMatchSheet,
                onPoiQueryChange = viewModel::updatePoiSearchQuery,
                onConfirmPoiMatch = viewModel::confirmPoiMatch,
                onAddPoint = viewModel::addGuidePoint,
                onProceedPreview = viewModel::proceedToGuidePreview,
                onSaveReference = viewModel::saveGuideAsReference,
            )
        }

        // 轻量弹层们
        if (state.showCityPicker) {
            CityPickerSheet(
                cities = state.supportedCities,
                selectedCity = state.selectedCity,
                onDismiss = { viewModel.openCityPicker(false) },
                onSelect = viewModel::selectCity,
            )
        }
        if (state.showScenePicker) {
            ScenePickerSheet(
                scenes = state.presetScenes,
                onDismiss = { viewModel.openScenePicker(false) },
                onSelect = viewModel::selectScene,
            )
        }
        if (state.showDiscoverFilterSheet) {
            DiscoverFilterSheet(
                current = state.filterCriteria,
                onDismiss = { viewModel.openDiscoverFilter(false) },
                onApply = viewModel::applyDiscoverFilter,
            )
        }
        if (state.showNoteDrawer) {
            WayNoteDrawer(
                onDismiss = { viewModel.openNoteDrawer(false) },
                onSave = viewModel::saveWayNote,
            )
        }
        if (state.showEndDrawer) {
            EndConfirmDrawer(
                elapsedSeconds = state.elapsedSeconds,
                distanceKm = state.recordedDistanceKm,
                noteCount = state.activeNotes.size,
                isFromPaused = state.recordStage == RecordStage.PAUSED,
                onFinishToTidy = viewModel::finishToTidy,
                onSaveDraft = viewModel::saveAsDraftFromEnd,
                onContinue = viewModel::continueRecordingFromEndDrawer,
                onDismiss = { viewModel.openEndDrawer(false) },
            )
        }
        if (state.showFullCalendar) {
            FullCalendarSheet(
                marks = state.calendarMarks,
                onDismiss = { viewModel.openFullCalendar(false) },
            )
        }
        if (state.showSettingsSheet) {
            SettingsSheet(
                user = state.user,
                onDismiss = { viewModel.openSettingsSheet(false) },
                onOpenCityPicker = { viewModel.openCityPicker(true) },
                onSignOut = viewModel::signOut,
            )
        }
        if (state.showAuthSheet) {
            AuthPromptSheet(
                reason = state.authPromptReason,
                defaultNickname = state.user.displayName,
                onDismiss = viewModel::dismissAuthSheet,
                onConfirmDemoLogin = viewModel::completeDemoLogin,
            )
        }

        // 顶部 Toast
        ToastBanner(
            message = state.toastMessage,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp),
        )
    }
}
