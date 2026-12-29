package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.MainTab
import com.example.data.RouteNode
import com.example.ui.theme.*
import java.util.Locale

fun formatDuration(totalSeconds: Int): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
}

fun formatDurationReadable(minutes: Int): String {
    return if (minutes < 60) {
        "${minutes}分钟"
    } else {
        val h = minutes / 60
        val m = minutes % 60
        if (m == 0) "${h}小时" else "${h}小时${m}分"
    }
}

@Composable
fun RoutePhoto(
    @DrawableRes resId: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    uriString: String? = null,
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(resId) else null
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFFE5EDDC), Color(0xFFD3DFC8))
                )
            )
    ) {
        AsyncImage(
            model = uriString ?: resId,
            contentDescription = contentDescription,
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * 治愈系浅色定制地图画布：运河 (#CCE0E4)、公园 (#DDEBD5)、奶油白道路、
 * 虚线参考路径 (#6B8E23)、实线实际轨迹 (#5C8A2F) 与呼吸定位点。
 */
@Composable
fun HealingMapCanvas(
    modifier: Modifier = Modifier,
    referenceNodes: List<RouteNode> = emptyList(),
    showActualTrace: Boolean = false,
    actualProgress: Float = 0.65f,
    isPaused: Boolean = false,
    showPositionDot: Boolean = true,
    showLabels: Boolean = true,
    reverseReference: Boolean = false,
) {
    val pulseTransition = rememberInfiniteTransition(label = "pos_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_scale",
    )

    val orderedRef = remember(referenceNodes, reverseReference) {
        if (reverseReference) referenceNodes.reversed() else referenceNodes
    }

    Box(modifier = modifier.background(MapBackground)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // 柔和薄荷绿公园色块
            val park1 = Path().apply {
                moveTo(w * 0.05f, h * 0.24f)
                lineTo(w * 0.30f, h * 0.27f)
                lineTo(w * 0.23f, h * 0.42f)
                lineTo(w * 0.02f, h * 0.38f)
                close()
            }
            val park2 = Path().apply {
                moveTo(w * 0.64f, h * 0.37f)
                lineTo(w * 0.92f, h * 0.40f)
                lineTo(w * 0.84f, h * 0.56f)
                lineTo(w * 0.58f, h * 0.52f)
                close()
            }
            drawPath(park1, color = MapPark)
            drawPath(park2, color = MapPark)

            // 浅灰蓝运河
            val riverPath = Path().apply {
                moveTo(-w * 0.06f, h * 0.14f)
                cubicTo(w * 0.20f, h * 0.19f, w * 0.36f, h * 0.09f, w * 0.58f, h * 0.13f)
                cubicTo(w * 0.78f, h * 0.17f, w * 0.90f, h * 0.18f, w * 1.08f, h * 0.12f)
            }
            drawPath(riverPath, color = MapRiver, style = Stroke(width = w * 0.07f, cap = StrokeCap.Round))

            // 奶油白主干道
            val roadStroke = Stroke(width = w * 0.052f, cap = StrokeCap.Round)
            val outlineStroke = Stroke(width = w * 0.058f, cap = StrokeCap.Round)
            val roads = listOf(
                Offset(-w * 0.05f, h * 0.06f) to Offset(w * 1.05f, h * 0.24f),
                Offset(-w * 0.08f, h * 0.29f) to Offset(w * 1.08f, h * 0.46f),
                Offset(-w * 0.08f, h * 0.51f) to Offset(w * 1.08f, h * 0.68f),
                Offset(-w * 0.08f, h * 0.74f) to Offset(w * 1.08f, h * 0.90f),
                Offset(w * 0.16f, -h * 0.04f) to Offset(-w * 0.08f, h * 1.04f),
                Offset(w * 0.50f, -h * 0.04f) to Offset(w * 0.22f, h * 1.04f),
                Offset(w * 0.84f, -h * 0.04f) to Offset(w * 0.55f, h * 1.04f),
            )
            roads.forEach { (start, end) ->
                drawLine(MapRoadOutline, start, end, strokeWidth = outlineStroke.width)
                drawLine(MapRoad, start, end, strokeWidth = roadStroke.width)
            }

            // 参考路线（虚线）
            if (orderedRef.size >= 2) {
                val refPath = Path().apply {
                    moveTo(orderedRef.first().mapX * w, orderedRef.first().mapY * h)
                    for (i in 1 until orderedRef.size) {
                        val prev = orderedRef[i - 1]
                        val curr = orderedRef[i]
                        val cx = ((prev.mapX + curr.mapX) / 2f) * w
                        val cy = (prev.mapY * h + curr.mapY * h) / 2f - h * 0.03f
                        quadraticTo(cx, cy, curr.mapX * w, curr.mapY * h)
                    }
                }
                drawPath(
                    path = refPath,
                    color = MapRefTrack.copy(alpha = 0.55f),
                    style = Stroke(
                        width = 4.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 16f), 0f),
                    ),
                )
                orderedRef.forEachIndexed { idx, node ->
                    val center = Offset(node.mapX * w, node.mapY * h)
                    val isEnd = idx == 0 || idx == orderedRef.lastIndex
                    drawCircle(
                        color = if (idx == orderedRef.lastIndex) Moss else PureWhite,
                        radius = if (isEnd) 7.dp.toPx() else 5.dp.toPx(),
                        center = center,
                    )
                    drawCircle(
                        color = if (idx == orderedRef.lastIndex) PureWhite else Moss,
                        radius = if (isEnd) 7.dp.toPx() else 5.dp.toPx(),
                        center = center,
                        style = Stroke(width = 2.6.dp.toPx()),
                    )
                }
            }

            // 实际漫游轨迹（深抹茶绿实线）
            if (showActualTrace) {
                val p0 = Offset(w * 0.18f, h * 0.25f)
                val p1 = Offset(w * 0.36f, h * 0.36f)
                val p2 = Offset(w * 0.48f, h * 0.46f)
                val p3 = Offset(w * 0.64f, h * 0.50f)
                val actualPath = Path().apply {
                    moveTo(p0.x, p0.y)
                    quadraticTo(w * 0.25f, h * 0.28f, p1.x, p1.y)
                    quadraticTo(w * 0.42f, h * 0.43f, p2.x, p2.y)
                    if (actualProgress > 0.4f) {
                        quadraticTo(w * 0.55f, h * 0.49f, p3.x, p3.y)
                    }
                }
                drawPath(
                    path = actualPath,
                    color = MapActualTrack,
                    style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                )
                drawCircle(color = PureWhite, radius = 6.dp.toPx(), center = p0)
                drawCircle(color = MapActualTrack, radius = 6.dp.toPx(), center = p0, style = Stroke(3.dp.toPx()))
                drawCircle(color = PureWhite, radius = 4.5.dp.toPx(), center = p2)
                drawCircle(color = MapActualTrack, radius = 4.5.dp.toPx(), center = p2, style = Stroke(2.5.dp.toPx()))
            }

            // 当前定位蓝/绿呼吸圆点
            if (showPositionDot) {
                val dotCenter = if (showActualTrace) Offset(w * 0.64f, h * 0.50f) else Offset(w * 0.52f, h * 0.40f)
                drawCircle(
                    color = MapActualTrack.copy(alpha = if (isPaused) 0.12f else 0.22f),
                    radius = 15.dp.toPx() * if (isPaused) 1f else pulseScale,
                    center = dotCenter,
                )
                drawCircle(color = PureWhite, radius = 7.dp.toPx(), center = dotCenter)
                drawCircle(color = MapActualTrack, radius = 4.8.dp.toPx(), center = dotCenter)
            }
        }

        if (showLabels) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                MapPlaceTag(
                    text = "拱宸桥",
                    modifier = Modifier.offset(x = maxWidth * 0.10f, y = maxHeight * 0.20f),
                )
                Text(
                    text = "大运河",
                    fontSize = 11.sp,
                    color = MapRiverLabel,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.offset(x = maxWidth * 0.48f, y = maxHeight * 0.11f),
                )
                MapPlaceTag(
                    text = "桥西直街",
                    modifier = Modifier.offset(x = maxWidth * 0.68f, y = maxHeight * 0.30f),
                )
            }
        }

        if (isPaused) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x52DCE4DA))
            )
        }
    }
}

@Composable
private fun MapPlaceTag(text: String, modifier: Modifier = Modifier) {
    Surface(
        color = PureWhite.copy(alpha = 0.88f),
        shape = RoundedCornerShape(99.dp),
        modifier = modifier,
    ) {
        Text(
            text = text,
            color = MapLabelInk,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun CitywalkBottomNavBar(
    currentTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = PureWhite.copy(alpha = 0.98f),
        shadowElevation = 0.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            HorizontalDivider(thickness = 1.dp, color = Hairline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(64.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                MainTab.entries.forEach { tab ->
                    val selected = tab == currentTab
                    val icon = when (tab) {
                        MainTab.DISCOVER -> if (selected) Icons.Rounded.Explore else Icons.Outlined.Explore
                        MainTab.RECORD -> if (selected) Icons.Rounded.Route else Icons.Outlined.Route
                        MainTab.MINE -> if (selected) Icons.Rounded.Person else Icons.Outlined.Person
                    }
                    val tint = if (selected) Moss else LightText
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("nav_${tab.name.lowercase()}")
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = false, radius = 32.dp),
                                onClick = { onSelectTab(tab) },
                            ),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (selected) MatchaSoft else Color.Transparent)
                                .padding(horizontal = 16.dp, vertical = 3.dp),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = tab.label,
                                tint = tint,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = tint,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MatchaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    testTag: String = "",
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Matcha,
            contentColor = OnMatcha,
            disabledContainerColor = HairlineStrong,
            disabledContentColor = LightText,
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SoftGreenButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "",
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MatchaSoft,
            contentColor = MossDark,
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SoftPillChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "",
    leadingContent: @Composable (() -> Unit)? = null,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .clip(RoundedCornerShape(99.dp))
            .background(if (selected) Matcha else SurfaceSoft)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            leadingContent?.invoke()
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) OnMatcha else Muted,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun StatusBadge(
    text: String,
    containerColor: Color = MatchaSoft,
    contentColor: Color = MossDark,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(99.dp),
        modifier = modifier,
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun ToastBanner(
    message: String?,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(180)),
        modifier = modifier,
    ) {
        Surface(
            color = Ink.copy(alpha = 0.92f),
            shape = RoundedCornerShape(99.dp),
        ) {
            Text(
                text = message.orEmpty(),
                color = PureWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthPromptSheet(
    reason: String,
    defaultNickname: String,
    onDismiss: () -> Unit,
    onConfirmDemoLogin: (String) -> Unit,
) {
    var nickname by remember { mutableStateOf(defaultNickname) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "登录「走一段」",
                    style = MaterialTheme.typography.headlineSmall,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = Muted)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = reason, style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(16.dp))
            Surface(
                color = MatchaSoft,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "当前为前端体验模式，未接入云端账号服务。可先输入昵称体验完整的收藏、记录与发布流程。",
                    fontSize = 11.sp,
                    color = MossDark,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(12.dp),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            OutlinedTextField(
                value = nickname,
                onValueChange = { nickname = it },
                singleLine = true,
                label = { Text("体验昵称") },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Moss,
                    unfocusedBorderColor = HairlineStrong,
                    focusedContainerColor = SurfaceSoft,
                    unfocusedContainerColor = SurfaceSoft,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auth_nickname_input"),
            )
            Spacer(modifier = Modifier.height(18.dp))
            MatchaButton(
                text = "继续体验并登录",
                onClick = { onConfirmDemoLogin(nickname) },
                testTag = "auth_confirm_button",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun MapFloatingLocateButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = PureWhite,
        shape = RoundedCornerShape(14.dp),
        shadowElevation = 3.dp,
        modifier = modifier
            .size(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, Hairline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.MyLocation,
                contentDescription = "回到当前位置",
                tint = MossDark,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
