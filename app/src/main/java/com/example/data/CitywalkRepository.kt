package com.example.data

import com.citywalk.app.R

/**
 * 城市漫游数据仓库接口。
 * 待收到已有导入路线样本后，可在此接口下接入真实 API / 数据库字段映射。
 */
interface CitywalkRepository {
    val supportedCities: List<String>
    val presetScenes: List<PresetScene>
    val landmarks: List<CityLandmark>
    val discoveryRoutes: List<DiscoveryRoute>
    val initialReferenceRoutes: List<ReferenceRoute>
    val initialWalkRecords: List<WalkRecord>
    val initialUserRoutes: List<UserRoute>
    val initialFavoriteIds: Set<String>
    val calendarMarks: List<CalendarWalkMark>
}

class InMemoryCitywalkRepository : CitywalkRepository {
    override val supportedCities = listOf("杭州", "上海", "苏州", "成都")

    override val presetScenes = listOf(
        PresetScene("sunset", "看晚霞", "傍晚湖边与水岸光影", R.drawable.img_route_lake),
        PresetScene("after_rain", "雨后散步", "湿润树荫与安静河畔", R.drawable.img_hero_canal),
        PresetScene("weekend_half", "周末半日", "慢逛街巷留出半天", R.drawable.img_route_oldstreet),
        PresetScene("night_walk", "夜游", "晚风街灯与街角微光", R.drawable.img_route_coffee),
    )

    override val landmarks = listOf(
        CityLandmark("lm_gongchen", "杭州", "拱宸桥", "拱墅区", "运河起点与桥西直街片区"),
        CityLandmark("lm_hubin", "杭州", "西湖湖滨", "上城区", "湖畔步道与日落长廊"),
        CityLandmark("lm_wuliu", "杭州", "五柳巷", "上城区", "临河老街与独立咖啡馆"),
        CityLandmark("lm_nanshan", "杭州", "南山路", "西湖区", "梧桐树影与晚风街区"),
        CityLandmark("lm_hefang", "杭州", "十五奎巷", "上城区", "南宋老巷与城市烟火"),
        CityLandmark("lm_canal_park", "杭州", "运河公园", "拱墅区", "开阔草坪与轻量绿道"),
    )

    override val discoveryRoutes = listOf(
        DiscoveryRoute(
            id = "canal",
            title = "水上巴士串起老杭州",
            subtitle = "看水流过桥洞和老屋檐",
            intro = "沿着运河慢慢走，再坐一程水上巴士看老城。不需要赶路，留给街角小店和水面微风。",
            city = "杭州",
            startPlace = "拱宸桥",
            endPlace = "武林门",
            area = "拱墅区 · 运河沿岸",
            distanceKm = 5.8,
            durationMinutes = 200,
            distanceFromMeKm = 2.1,
            ease = "轻松",
            modeSummary = "徒步＋水上巴士",
            tags = listOf("沿河", "老街", "吃喝", "风景"),
            scenes = listOf("周末半日", "雨后散步"),
            author = "阿木",
            walkedDate = "2026.10.18",
            section = "本周值得走",
            coverRes = R.drawable.img_hero_canal,
            isSharePost = true,
            shareCaption = "在林荫步道里慢慢走，呼吸草木与水面吹来的风。",
            shareAuthorMood = "放松",
            nodes = listOf(
                RouteNode("n1", "拱宸桥", "清晨光线最柔和，适合拍桥影", 0.16f, 0.24f, "0.9 km · 18 分钟 · 徒步"),
                RouteNode("n2", "桥西直街", "逛逛手工陶瓷店与旧书铺", 0.34f, 0.38f, "1.4 km · 40 分钟 · 徒步"),
                RouteNode("n3", "水上巴士码头", "吹着风坐一程慢船看两岸日常", 0.61f, 0.45f, "水上巴士 · 约 40 分钟"),
                RouteNode("n4", "武林门", "下船后再走一小段轻松收尾", 0.84f, 0.56f, null),
            ),
        ),
        DiscoveryRoute(
            id = "lake",
            title = "湖滨到南山路的傍晚",
            subtitle = "等一场橘子汽水色的晚霞",
            intro = "从湖边走进树荫，在天色变暗前抵达南山路。全程平缓，最适合傍晚四点半出发。",
            city = "杭州",
            startPlace = "西湖湖滨",
            endPlace = "南山路",
            area = "上城区 · 西湖东岸",
            distanceKm = 3.4,
            durationMinutes = 72,
            distanceFromMeKm = 1.4,
            ease = "轻松",
            modeSummary = "徒步",
            tags = listOf("风景", "沿河", "湖边", "日落"),
            scenes = listOf("看晚霞", "夜游"),
            author = "小林",
            walkedDate = "2026.10.22",
            section = "你附近可以走",
            coverRes = R.drawable.img_route_lake,
            isSharePost = true,
            shareCaption = "湖边的傍晚是最肆意的拥抱，水面像洒了一层碎金子。",
            shareAuthorMood = "开心",
            nodes = listOf(
                RouteNode("l1", "西湖湖滨", "沿着水岸长廊慢慢走", 0.20f, 0.30f, "1.1 km · 23 分钟 · 徒步"),
                RouteNode("l2", "柳浪闻莺", "树荫浓密，听风吹过树叶", 0.50f, 0.52f, "1.5 km · 34 分钟 · 徒步"),
                RouteNode("l3", "南山路", "天黑前亮起温暖的街灯", 0.80f, 0.66f, null),
            ),
        ),
        DiscoveryRoute(
            id = "coffee",
            title = "梧桐街区咖啡散步",
            subtitle = "把周末午后泡在香气里",
            intro = "穿过安静的五柳巷和梧桐街角，挑一家窗边有树影的咖啡馆坐二十分钟。",
            city = "杭州",
            startPlace = "五柳巷",
            endPlace = "河坊街",
            area = "上城区 · 东河沿岸",
            distanceKm = 2.8,
            durationMinutes = 50,
            distanceFromMeKm = 1.8,
            ease = "轻松",
            modeSummary = "徒步",
            tags = listOf("吃喝", "老街", "咖啡"),
            scenes = listOf("雨后散步", "周末半日"),
            author = "向林",
            walkedDate = "2026.11.09",
            section = "你附近可以走",
            coverRes = R.drawable.img_route_coffee,
            isSharePost = true,
            shareCaption = "梧桐树影下的冰拿铁，把周末节奏调慢一倍。",
            shareAuthorMood = "惬意",
            nodes = listOf(
                RouteNode("c1", "五柳巷", "安静的小巷和临河茶座", 0.22f, 0.28f, "0.8 km · 15 分钟 · 徒步"),
                RouteNode("c2", "街角独立咖啡馆", "点一杯拿铁坐在窗边发呆", 0.54f, 0.46f, "1.2 km · 22 分钟 · 徒步"),
                RouteNode("c3", "河坊街", "带着烟火气收尾", 0.82f, 0.64f, null),
            ),
        ),
        DiscoveryRoute(
            id = "oldstreet",
            title = "老城石板小巷慢走",
            subtitle = "听见城市慢下来的呼吸",
            intro = "抬头就是老屋瓦片与斑驳阳光，没有商业喧嚣，适合带着相机随意拐进支巷。",
            city = "杭州",
            startPlace = "十五奎巷",
            endPlace = "晓霞弄",
            area = "上城区 · 吴山南麓",
            distanceKm = 3.1,
            durationMinutes = 70,
            distanceFromMeKm = 2.6,
            ease = "轻松",
            modeSummary = "徒步",
            tags = listOf("老街", "风景", "拍照"),
            scenes = listOf("看晚霞", "夜游", "周末半日"),
            author = "牧星",
            walkedDate = "2026.11.16",
            section = "更多实际路线",
            coverRes = R.drawable.img_route_oldstreet,
            isSharePost = true,
            shareCaption = "并肩走过老街的石板路，阳光落在白墙上的样子好温柔。",
            shareAuthorMood = "安静",
            nodes = listOf(
                RouteNode("o1", "十五奎巷", "从市井早点摊开始", 0.24f, 0.34f, "1.5 km · 35 分钟 · 徒步"),
                RouteNode("o2", "晓霞弄", "斑驳光影适合胶片感抓拍", 0.60f, 0.54f, "1.6 km · 35 分钟 · 徒步"),
                RouteNode("o3", "大马弄口", "看看老居民楼的日常烟火", 0.84f, 0.68f, null),
            ),
        ),
        DiscoveryRoute(
            id = "bike_greenway",
            title = "城北绿道轻骑一圈",
            subtitle = "沿河道与绿地兜风小环线",
            intro = "视野开阔、几乎无坡道的运河绿道，骑一圈刚好出一点薄汗，吹吹傍晚的风。",
            city = "杭州",
            startPlace = "运河公园",
            endPlace = "拱宸桥",
            area = "拱墅区 · 运河公园",
            distanceKm = 8.5,
            durationMinutes = 45,
            distanceFromMeKm = 3.2,
            ease = "适中",
            modeSummary = "骑行",
            tags = listOf("沿河", "风景", "绿道", "骑行"),
            scenes = listOf("看晚霞", "雨后散步"),
            author = "鹿鹿",
            walkedDate = "2026.10.15",
            section = "更多实际路线",
            coverRes = R.drawable.img_hero_canal,
            isSharePost = false,
            nodes = listOf(
                RouteNode("b1", "运河公园", "从东侧绿地入口出发", 0.18f, 0.38f, "3.1 km · 16 分钟 · 骑行"),
                RouteNode("b2", "河畔慢行绿道", "这一段视野非常开阔", 0.52f, 0.26f, "3.4 km · 17 分钟 · 骑行"),
                RouteNode("b3", "拱宸桥", "在桥头停下喝口水看船", 0.82f, 0.44f, null),
            ),
        ),
    )

    override val initialReferenceRoutes = listOf(
        ReferenceRoute(
            id = "ref_guide_1",
            title = "周末运河慢步草稿",
            summary = "由攻略整理 · 尚未实际走过",
            city = "杭州",
            isFromGuide = true,
            isReady = true,
            distanceHint = "4.2 km 预估",
            durationHint = "约 1.5 小时",
            nodes = listOf(
                RouteNode("rn1", "拱宸桥", "从桥东侧开始看晨光", 0.18f, 0.24f),
                RouteNode("rn2", "桥西直街", "慢逛手作陶瓷铺", 0.44f, 0.42f),
                RouteNode("rn3", "运河公园", "草坪坐一会吹风", 0.78f, 0.60f),
            ),
        ),
    )

    override val initialWalkRecords = listOf(
        WalkRecord(
            id = "rec_draft_1",
            title = "城西傍晚随走（待整理）",
            dateShort = "12/27",
            dayOfWeek = "周日",
            timeLabel = "08:50",
            distanceKm = 2.1,
            elapsedSeconds = 1860,
            mood = "轻松",
            summaryText = "实际轨迹已暂存，可补选分段出行方式并保存为路线。",
            isDraft = true,
            notes = listOf(
                WayNote("dn1", "09:08", "桥西直街", "早上人很少，河边树叶还带着露水", fallbackPhotoRes = R.drawable.img_hero_canal),
                WayNote("dn2", "09:22", "运河公园", "长椅晒太阳非常舒服"),
            ),
            segments = listOf(
                RouteSegment("ds1", "拱宸桥", "桥西直街", TravelMode.WALK),
                RouteSegment("ds2", "桥西直街", "运河公园", TravelMode.WALK),
            ),
            coverRes = R.drawable.img_hero_canal,
        ),
        WalkRecord(
            id = "rec_done_1",
            title = "湖滨落日慢走",
            dateShort = "12/26",
            dayOfWeek = "周六",
            timeLabel = "16:20",
            distanceKm = 3.4,
            elapsedSeconds = 4320,
            mood = "开心",
            summaryText = "傍晚的风吹在脸上特别舒服，湖面像洒了一层碎金子。",
            isDraft = false,
            linkedReferenceTitle = "湖滨到南山路的傍晚",
            notes = listOf(
                WayNote("wn1", "16:50", "西湖湖滨", "赶上了最温柔的橘子色晚霞", fallbackPhotoRes = R.drawable.img_route_lake),
            ),
            segments = listOf(
                RouteSegment("ws1", "西湖湖滨", "柳浪闻莺", TravelMode.WALK),
                RouteSegment("ws2", "柳浪闻莺", "南山路", TravelMode.WALK),
            ),
            coverRes = R.drawable.img_route_lake,
        ),
        WalkRecord(
            id = "rec_done_2",
            title = "梧桐街区咖啡",
            dateShort = "12/20",
            dayOfWeek = "周日",
            timeLabel = "14:05",
            distanceKm = 2.8,
            elapsedSeconds = 3000,
            mood = "放松",
            summaryText = "阳光透过树叶落在纸杯上，今天什么也没赶，只是慢慢走。",
            isDraft = false,
            notes = listOf(
                WayNote("wn2", "14:32", "五柳巷", "坐在院子里喝了一杯冰拿铁", fallbackPhotoRes = R.drawable.img_route_coffee),
            ),
            segments = listOf(
                RouteSegment("ws3", "五柳巷", "独立咖啡馆", TravelMode.WALK),
                RouteSegment("ws4", "独立咖啡馆", "河坊街", TravelMode.WALK),
            ),
            coverRes = R.drawable.img_route_coffee,
        ),
    )

    override val initialUserRoutes = listOf(
        UserRoute(
            id = "ur_1",
            sourceRecordId = "rec_done_1",
            title = "湖滨落日慢走",
            summary = "从湖滨一路走到南山路，晚风刚刚好。",
            distanceKm = 3.4,
            elapsedSeconds = 4320,
            isPublic = true,
            updatedDate = "12/26",
            modeSummary = "徒步",
            startPlace = "西湖湖滨",
            endPlace = "南山路",
            segments = listOf(
                RouteSegment("us1", "西湖湖滨", "柳浪闻莺", TravelMode.WALK),
                RouteSegment("us2", "柳浪闻莺", "南山路", TravelMode.WALK),
            ),
            nodes = listOf(
                RouteNode("un1", "西湖湖滨", "起点看晚霞", 0.2f, 0.3f),
                RouteNode("un2", "柳浪闻莺", "树荫休息", 0.5f, 0.5f),
                RouteNode("un3", "南山路", "街灯收尾", 0.8f, 0.68f),
            ),
            coverRes = R.drawable.img_route_lake,
        ),
        UserRoute(
            id = "ur_2",
            sourceRecordId = "rec_done_2",
            title = "梧桐街区咖啡",
            summary = "私人收藏的安静咖啡散步路线。",
            distanceKm = 2.8,
            elapsedSeconds = 3000,
            isPublic = false,
            updatedDate = "12/20",
            modeSummary = "徒步",
            startPlace = "五柳巷",
            endPlace = "河坊街",
            segments = listOf(
                RouteSegment("us3", "五柳巷", "独立咖啡馆", TravelMode.WALK),
                RouteSegment("us4", "独立咖啡馆", "河坊街", TravelMode.WALK),
            ),
            nodes = listOf(
                RouteNode("un4", "五柳巷", "安静临河小巷", 0.22f, 0.30f),
                RouteNode("un5", "独立咖啡馆", "窗边冰拿铁", 0.54f, 0.48f),
                RouteNode("un6", "河坊街", "傍晚逛吃", 0.80f, 0.64f),
            ),
            coverRes = R.drawable.img_route_coffee,
        ),
    )

    override val initialFavoriteIds = setOf("canal", "coffee")

    override val calendarMarks = listOf(
        CalendarWalkMark(3, "☺", true, 0),
        CalendarWalkMark(6, "◡", true, 1),
        CalendarWalkMark(9, "˘", true, 2),
        CalendarWalkMark(12, "☺", true, 0),
        CalendarWalkMark(15, "◡", true, 1),
        CalendarWalkMark(20, "☺", true, 0),
        CalendarWalkMark(26, "☺", true, 0),
        CalendarWalkMark(27, "˘", true, 2),
    )
}
