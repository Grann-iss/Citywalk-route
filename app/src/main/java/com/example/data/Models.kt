package com.example.data

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable

enum class MainTab(val label: String) {
    DISCOVER("发现"),
    RECORD("记录"),
    MINE("我的"),
}

enum class DiscoverTopTab(val label: String) {
    ROUTES("发现路线"),
    SHARES("用户分享"),
}

enum class DiscoverSubFilter(val label: String) {
    RECOMMEND("推荐路线"),
    NEARBY("附近热门"),
}

enum class TravelMode(val label: String) {
    WALK("徒步"),
    BIKE("骑行"),
    TRANSIT("公共交通"),
    WATER_BUS("水上巴士"),
    MIXED("混合出行"),
}

enum class RouteDirection(val label: String) {
    FORWARD("正向"),
    REVERSE("反向"),
}

enum class RecordStage {
    FREE,
    PICKER,
    FOLLOWING,
    RECORDING,
    PAUSED,
    TIDY,
}

enum class MineCategory(val label: String) {
    REFERENCE("参考路线"),
    RECORDS("实际记录"),
    MY_ROUTES("我的路线"),
    FAVORITES("收藏"),
}

enum class MyRouteVisibilityFilter(val label: String) {
    ALL("全部"),
    PUBLISHED("已发布"),
    PRIVATE("私人"),
}

enum class PickerFilter(val label: String) {
    ALL("全部"),
    REFERENCE("参考路线"),
    MY_ROUTES("我的路线"),
    FAVORITES("我的收藏"),
}

enum class GuideImportStage {
    SOURCE,
    LOADING,
    REVIEW,
    PREVIEW,
}

enum class GuideSourceType(val label: String) {
    IMAGE("图片攻略"),
    TEXT("文字攻略"),
}

enum class GuideReturnTarget {
    MINE_REFERENCE,
    RECORD_PICKER,
}

@Immutable
data class UserProfile(
    val isLoggedIn: Boolean = false,
    val displayName: String = "旅人小满",
    val preferredCity: String = "杭州",
    val walkDays: Int = 18,
)

@Immutable
data class RouteNode(
    val id: String,
    val name: String,
    val tip: String,
    val mapX: Float, // 0..1 normalized schematic coordinate
    val mapY: Float,
    val legHint: String? = null,
)

@Immutable
data class DiscoveryRoute(
    val id: String,
    val title: String,
    val subtitle: String,
    val intro: String,
    val city: String,
    val startPlace: String,
    val endPlace: String,
    val area: String,
    val distanceKm: Double,
    val durationMinutes: Int,
    val distanceFromMeKm: Double,
    val ease: String, // 轻松 / 适中
    val modeSummary: String,
    val tags: List<String>,
    val scenes: List<String>,
    val author: String,
    val walkedDate: String,
    val section: String, // 你附近可以走 / 本周值得走 / 更多实际路线
    @DrawableRes val coverRes: Int,
    val isSharePost: Boolean = false,
    val shareCaption: String = "",
    val shareAuthorMood: String = "放松",
    val nodes: List<RouteNode>,
)

@Immutable
data class PresetScene(
    val id: String,
    val label: String,
    val description: String,
    @DrawableRes val coverRes: Int,
)

@Immutable
data class CityLandmark(
    val id: String,
    val city: String,
    val name: String,
    val district: String,
    val nearbyHint: String,
)

/**
 * 参考路线（计划层）：与真实记录独立存储，明确标注来源与是否走过。
 */
@Immutable
data class ReferenceRoute(
    val id: String,
    val title: String,
    val summary: String,
    val city: String,
    val nodes: List<RouteNode>,
    val isFromGuide: Boolean = false,
    val isReady: Boolean = true,
    val distanceHint: String = "",
    val durationHint: String = "",
    val sourceRouteId: String? = null,
)

/**
 * 途经记录（记录过程中随时拍摄/写文字/标记地点）。
 */
@Immutable
data class WayNote(
    val id: String,
    val timeLabel: String,
    val place: String,
    val text: String,
    val photoUri: String? = null,
    @DrawableRes val fallbackPhotoRes: Int? = null,
    val includeLocation: Boolean = true,
)

/**
 * 节点间路段，整理阶段可逐段选择出行方式。
 */
@Immutable
data class RouteSegment(
    val id: String,
    val fromName: String,
    val toName: String,
    val travelMode: TravelMode = TravelMode.WALK,
)

/**
 * 实际漫游记录（真实轨迹层）：与参考路线隔离保存，可为待整理草稿或已整理记录。
 */
@Immutable
data class WalkRecord(
    val id: String,
    val title: String,
    val dateShort: String, // e.g. 12/26
    val dayOfWeek: String, // e.g. 周六
    val timeLabel: String, // e.g. 16:20
    val distanceKm: Double,
    val elapsedSeconds: Int,
    val mood: String,
    val summaryText: String,
    val isDraft: Boolean,
    val linkedReferenceTitle: String? = null,
    val direction: RouteDirection = RouteDirection.FORWARD,
    val notes: List<WayNote> = emptyList(),
    val segments: List<RouteSegment> = emptyList(),
    @DrawableRes val coverRes: Int? = null,
)

/**
 * 用户整理后可复用/可公开或私人保存的个人路线。
 */
@Immutable
data class UserRoute(
    val id: String,
    val sourceRecordId: String?,
    val title: String,
    val summary: String,
    val distanceKm: Double,
    val elapsedSeconds: Int,
    val isPublic: Boolean,
    val updatedDate: String,
    val modeSummary: String,
    val startPlace: String,
    val endPlace: String,
    val segments: List<RouteSegment>,
    val nodes: List<RouteNode>,
    @DrawableRes val coverRes: Int,
)

/**
 * 选择参考路线时的统一只读投影，不混淆底层数据模型。
 */
@Immutable
data class SelectableRouteOption(
    val id: String,
    val title: String,
    val source: PickerFilter,
    val sourceBadge: String,
    val meta: String,
    val pathText: String,
    val isReady: Boolean,
    val isRecent: Boolean,
    val nodes: List<RouteNode>,
    val isFromGuide: Boolean = false,
)

/**
 * AI 攻略导入的待确认地点条目。
 */
@Immutable
data class GuidePointCandidate(
    val id: String,
    val name: String,
    val note: String,
    val isMatched: Boolean,
    val isEnabled: Boolean = true,
    val matchedLabel: String? = null,
    val mapX: Float = 0.5f,
    val mapY: Float = 0.5f,
)

@Immutable
data class GuideParseResult(
    val title: String,
    val summary: String,
    val points: List<GuidePointCandidate>,
    val isSampleMode: Boolean,
    val noticeMessage: String,
)

@Immutable
data class CalendarWalkMark(
    val dayOfMonth: Int,
    val moodGlyph: String,
    val isPositive: Boolean, // controls soft green / amber / sky pill
    val tone: Int, // 0 matcha, 1 yellow, 2 sky
)

@Immutable
data class DiscoverFilterCriteria(
    val maxStartDistanceKm: Double? = null,
    val maxDurationMinutes: Int? = null,
    val distanceRange: String = "不限", // 不限 / 3公里内 / 3—6公里 / 6公里以上
    val ease: String = "不限",
    val travelMode: String = "不限",
    val featureTag: String = "不限",
) {
    val activeCount: Int
        get() = listOfNotNull(
            maxStartDistanceKm,
            maxDurationMinutes,
            distanceRange.takeIf { it != "不限" },
            ease.takeIf { it != "不限" },
            travelMode.takeIf { it != "不限" },
            featureTag.takeIf { it != "不限" },
        ).size
}
