package com.example.data

import kotlinx.coroutines.delay

/**
 * AI 攻略解析接口：后续启用 Firebase AI Logic 后可直接替换实现，无需改动 UI 流程。
 */
interface GuideAiRepository {
    val isLiveAiEnabled: Boolean
    suspend fun parseGuide(
        sourceType: GuideSourceType,
        textContent: String,
        imageUri: String?,
        city: String,
    ): GuideParseResult

    suspend fun searchPoiCandidates(query: String, city: String): List<PoiCandidate>
}

data class PoiCandidate(
    val id: String,
    val name: String,
    val addressHint: String,
    val mapX: Float,
    val mapY: Float,
)

/**
 * Firebase 未启用时的占位实现，界面会明确提示当前为示例解析结果。
 */
class SampleGuideAiRepository : GuideAiRepository {
    override val isLiveAiEnabled: Boolean = false

    override suspend fun parseGuide(
        sourceType: GuideSourceType,
        textContent: String,
        imageUri: String?,
        city: String,
    ): GuideParseResult {
        delay(850)
        val hasRiverKeywords = textContent.contains("拱宸桥") || textContent.contains("坝子桥") ||
            textContent.contains("五柳巷") || sourceType == GuideSourceType.IMAGE
        val points = if (hasRiverKeywords) {
            listOf(
                GuidePointCandidate(
                    id = "gp_1",
                    name = "坝子桥轮渡站",
                    note = "水上巴士上船点",
                    isMatched = true,
                    matchedLabel = "$city · 拱墅区运河沿岸",
                    mapX = 0.16f,
                    mapY = 0.25f,
                ),
                GuidePointCandidate(
                    id = "gp_2",
                    name = "梅花碑轮渡站",
                    note = "乘船约 40 分钟后下船",
                    isMatched = true,
                    matchedLabel = "$city · 上城区环城东路",
                    mapX = 0.34f,
                    mapY = 0.41f,
                ),
                GuidePointCandidate(
                    id = "gp_3",
                    name = "五柳巷历史街区",
                    note = "下船后沿着河边开始步行",
                    isMatched = true,
                    matchedLabel = "$city · 五柳巷街区",
                    mapX = 0.50f,
                    mapY = 0.52f,
                ),
                GuidePointCandidate(
                    id = "gp_4",
                    name = "十五奎巷",
                    note = "饭后穿老街石板路",
                    isMatched = true,
                    matchedLabel = "$city · 吴山脚下老巷",
                    mapX = 0.64f,
                    mapY = 0.62f,
                ),
                GuidePointCandidate(
                    id = "gp_5",
                    name = "晓霞弄",
                    note = "光影安静，适合慢慢拍",
                    isMatched = false,
                    matchedLabel = null,
                    mapX = 0.72f,
                    mapY = 0.68f,
                ),
                GuidePointCandidate(
                    id = "gp_6",
                    name = "河坊街",
                    note = "路线收尾地点",
                    isMatched = true,
                    matchedLabel = "$city · 上城区河坊街",
                    mapX = 0.84f,
                    mapY = 0.76f,
                ),
                GuidePointCandidate(
                    id = "gp_7",
                    name = "街角手冲咖啡",
                    note = "评论区补充，是否加入由你决定",
                    isMatched = true,
                    isEnabled = false,
                    matchedLabel = "$city · 中山南路附近",
                    mapX = 0.56f,
                    mapY = 0.57f,
                ),
            )
        } else {
            val extractedNames = textContent
                .split("→", "->", "，", ",", "、", "。", "\n")
                .map { it.trim() }
                .filter { it.length in 2..16 }
                .distinct()
                .take(6)
            if (extractedNames.size >= 2) {
                extractedNames.mapIndexed { idx, raw ->
                    GuidePointCandidate(
                        id = "gp_u_$idx",
                        name = raw,
                        note = "按原文顺序提取，请核对地点",
                        isMatched = idx != extractedNames.lastIndex / 2,
                        matchedLabel = if (idx != extractedNames.lastIndex / 2) "$city · 候选位置已匹配" else null,
                        mapX = 0.16f + idx * (0.68f / (extractedNames.size - 1).coerceAtLeast(1)),
                        mapY = 0.24f + (idx % 3) * 0.18f,
                    )
                }
            } else {
                emptyList()
            }
        }

        val title = if (hasRiverKeywords) "水上巴士串起老杭州" else "$city 攻略漫游计划"
        val summary = if (hasRiverKeywords) {
            "坐一程水上巴士，再沿五柳巷与老街慢慢走。"
        } else {
            "根据输入文本初步整理的参考点位顺序，请核对后保存。"
        }
        return GuideParseResult(
            title = title,
            summary = summary,
            points = points,
            isSampleMode = true,
            noticeMessage = "当前未启用 Firebase AI Logic，以下为示例解析结果。启用 Firebase 后可接入 Gemini 实时识别文字与截图。",
        )
    }

    override suspend fun searchPoiCandidates(query: String, city: String): List<PoiCandidate> {
        val catalog = listOf(
            PoiCandidate("poi_1", "晓霞弄", "$city · 上城区南宋皇城遗址旁", 0.72f, 0.68f),
            PoiCandidate("poi_2", "拱宸桥东广场", "$city · 拱墅区运河文化广场", 0.18f, 0.24f),
            PoiCandidate("poi_3", "桥西直街", "$city · 拱墅区京杭大运河西岸", 0.34f, 0.39f),
            PoiCandidate("poi_4", "柳浪闻莺公园", "$city · 西湖东南岸南山路", 0.56f, 0.58f),
            PoiCandidate("poi_5", "五柳巷历史街区", "$city · 上城区东河沿岸", 0.48f, 0.51f),
            PoiCandidate("poi_6", "河坊街西入口", "$city · 上城区吴山广场东", 0.82f, 0.74f),
            PoiCandidate("poi_7", "运河公园草坪", "$city · 拱墅区小河直街旁", 0.42f, 0.34f),
        )
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return catalog
        return catalog.filter {
            it.name.contains(trimmed, ignoreCase = true) ||
                it.addressHint.contains(trimmed, ignoreCase = true)
        }.ifEmpty {
            listOf(
                PoiCandidate("poi_custom", trimmed, "$city · 已手动确认该地点位置", 0.62f, 0.56f)
            )
        }
    }
}
