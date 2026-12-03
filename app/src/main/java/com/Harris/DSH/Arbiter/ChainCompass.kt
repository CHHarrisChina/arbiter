package com.Harris.DSH.Arbiter

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop as KyantBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val GREEN = Color(0xFF34C759)

/**
 * 提权罗盘 —— 可拖拽的轨道式漏洞链选择器（弹层内使用）。
 *
 * 交互：
 *  - 节点沿轨道公转（不同轨道速度/方向不同）
 *  - 内圈（可用）：拖入核心 → 绿色光纹 → 停留几秒 → 核心浮现「确定」按钮 → 点确定选中
 *  - 外圈（未适配/不支持/已修复）：拖入核心 → 红色光纹 + 震动 → 弹回轨道
 *  - 轻点可用节点也可直接选中（快速操作）
 */
@Composable
fun ChainCompass(
    metas: List<CveMeta>,
    states: Map<String, ChainState>,
    notes: Map<String, String>,
    dedicated: List<DedicatedMeta>,
    kernelRelease: String,
    c: ArbColors,
    onSelect: (CveMeta) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ready = metas.filter { states[it.id] == ChainState.Ready }
    val notPorted = metas.filter { states[it.id] == ChainState.NotPorted }
    val dead = metas.filter {
        val s = states[it.id]
        s == ChainState.Fixed || s == ChainState.Unsupported
    }
    // 开发中的 CVE 链（如 99491）：仍要出现在轮盘上，但显示灰色。
    // 之前漏了这个分支，所以 99491 直接消失了。
    val devCves = metas.filter { states[it.id] == ChainState.InDevelopment }

    // 专用机型链（玄戒 O1）：单独走最外圈副轨道。
    // 把它转成 CveMeta 复用 CompassNode，id 加前缀避免与 CVE 链冲突。
    val dedicatedAsCve = dedicated.map { d ->
        com.Harris.DSH.Arbiter.CveMeta(
            id = "dedicated:${d.apk}",
            title = "XING-${d.cve.substringAfterLast('-')}",
            kernelRange = "自研 SoC",
            adapted = false,
            canJump = false,
            inDevelopment = d.state == ChainState.InDevelopment,
        )
    }

    var selected by remember { mutableStateOf<CveMeta?>(null) }
    val density = LocalDensity.current
    val liquid = LocalThemeStyle.current == AppThemeStyle.LiquidGlass
    val haptic = LocalHapticFeedback.current

    // 全部动效由「连续时间」驱动，而不是 RepeatMode 动画。
    // RepeatMode.Restart 在周期末会从 1 瞬间跳回 0 —— 那就是肉眼看到的「闪回开头」。
    // 这里用 sin/cos 平滑周期函数，任意两帧之间都连续，数学上不存在断点。
    //
    // 关键：timeSec 只在 layout(offset lambda) / draw(Canvas lambda) 阶段读取，
    // 不在 Composable body 里读 —— 否则每帧都会触发整棵罗盘的 composition 重组，
    // 在 120Hz 下极易掉帧，渲染出来就是「跳一下」。
    val timeSec = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    // 限制单帧最大推进量：息屏/后台恢复时不会一次跳几百毫秒造成视觉跳跃
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceAtMost(0.08f)
                    timeSec.floatValue += dt
                }
                lastNanos = now
            }
        }
    }

    // 停留确认 / 拒绝光纹状态
    var hovering by remember { mutableStateOf(false) }
    var hoveringMeta by remember { mutableStateOf<CveMeta?>(null) }
    var confirmVisible by remember { mutableStateOf(false) }
    var reject by remember { mutableStateOf(false) }
    val ripple = remember { Animatable(0f) }
    var rippleColor by remember { mutableStateOf(GREEN) }

    // 停留：绿色光纹扩散 → 停 2 秒 → 出现「确定」
    LaunchedEffect(hovering) {
        if (hovering) {
            confirmVisible = false
            rippleColor = GREEN
            ripple.snapTo(0f)
            ripple.animateTo(1f, tween(900))
            delay(2000)
            confirmVisible = true
        }
    }

    // 拒绝：红色光纹 + 震动
    LaunchedEffect(reject) {
        if (reject) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            rippleColor = RED
            ripple.snapTo(0f)
            ripple.animateTo(1f, tween(450))
            delay(500)
            reject = false
        }
    }

    Column(modifier.fillMaxWidth()) {
        // 罗盘尺寸自适应：
        //   基准 430dp（设计稿），但不超过屏幕高度的 52%，也不小于 250dp。
        //   圈内所有半径按同一比例缩放，否则小屏上 152dp 的外环会被裁掉。
        val cfg = LocalConfiguration.current
        val baseDp = 430.dp
        val maxByScreen = (cfg.screenHeightDp * 0.52f).dp
        val compassSize = minOf(baseDp, maxByScreen).coerceAtLeast(250.dp)
        val s = compassSize / baseDp          // 缩放系数

        Box(
            Modifier.fillMaxWidth().height(compassSize),
            contentAlignment = Alignment.Center,
        ) {
            val ringReady = with(density) { (82.dp * s).toPx() }
            val ringNot = with(density) { (110.dp * s).toPx() }
            val ringDead = with(density) { (138.dp * s).toPx() }
            // 副轨道：专用机型链（玄戒 O1）走最外圈，半径明显大于其它三条
            val ringDedicated = with(density) { (164.dp * s).toPx() }
            val nodeR = with(density) { (26.dp * s).toPx() }
            val coreRadius = with(density) { (44.dp * s).toPx() }
            Canvas(Modifier.fillMaxSize()) {
                // 在 draw 阶段读时间：只触发重绘，不触发 composition 重组
                val t = timeSec.floatValue
                val glow = (0.5 + 0.5 * sin(t * 2.0 * PI / 3.2)).toFloat()
                val pulse = (0.5 - 0.5 * cos(t * 2.0 * PI / 2.6)).toFloat()
                val orbit = ((t * 30.0) % 360.0).toFloat()
                val center = Offset(size.width / 2f, size.height / 2f)
                val track = c.sub.copy(alpha = 0.20f)
                // 虚线轨道：比实线更精致，也更像仪表的刻度环
                val dash = PathEffect.dashPathEffect(
                    floatArrayOf(5.dp.toPx(), 7.dp.toPx()),
                )
                drawCircle(track, ringReady, center, style = Stroke(1.4.dp.toPx(), pathEffect = dash))
                drawCircle(track.copy(alpha = 0.14f), ringNot, center, style = Stroke(1.1.dp.toPx(), pathEffect = dash))
                drawCircle(track.copy(alpha = 0.09f), ringDead, center, style = Stroke(0.9.dp.toPx(), pathEffect = dash))
                // 副轨道（玄戒 O1）：之前漏画，所以「轨道没区别」——只有球在动，看不见圈
                drawCircle(
                    c.sub.copy(alpha = 0.11f), ringDedicated, center,
                    style = Stroke(0.9.dp.toPx(), pathEffect = dash)
                )

                drawArc(
                    color = c.accent.copy(alpha = 0.55f * glow),
                    startAngle = orbit,
                    sweepAngle = 70f,
                    useCenter = false,
                    topLeft = Offset(center.x - ringReady, center.y - ringReady),
                    size = androidx.compose.ui.geometry.Size(ringReady * 2, ringReady * 2),
                    style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    color = WARN.copy(alpha = 0.28f),
                    startAngle = -orbit * 0.7f + 90f,
                    sweepAngle = 50f,
                    useCenter = false,
                    topLeft = Offset(center.x - ringNot, center.y - ringNot),
                    size = androidx.compose.ui.geometry.Size(ringNot * 2, ringNot * 2),
                    style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    color = c.sub.copy(alpha = 0.16f),
                    startAngle = orbit * 0.5f + 180f,
                    sweepAngle = 40f,
                    useCenter = false,
                    topLeft = Offset(center.x - ringDead, center.y - ringDead),
                    size = androidx.compose.ui.geometry.Size(ringDead * 2, ringDead * 2),
                    style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round),
                )

                // 停留/拒绝光纹：从核心向外扩散
                if (hovering || reject) {
                    val rr = coreRadius + (30.dp.toPx()) * ripple.value
                    drawCircle(
                        rippleColor.copy(alpha = (1f - ripple.value) * 0.7f),
                        radius = rr,
                        center = center,
                        style = Stroke(3.dp.toPx()),
                    )
                }

                val rippleR = coreRadius + (16.dp.toPx()) * pulse
                drawCircle(
                    c.accent.copy(alpha = (1f - pulse) * 0.35f),
                    radius = rippleR,
                    center = center,
                    style = Stroke(2.dp.toPx()),
                )
                drawCircle(c.accent.copy(alpha = 0.10f), coreRadius + 6.dp.toPx(), center)
            }

            ready.forEachIndexed { i, meta ->
                CompassNode(
                    meta, ChainState.Ready, timeSec, c, liquid,
                    ring = ringReady,
                    baseAngle = angleOf(i, ready.size),
                    orbitSpeed = 1f,
                    speedJitter = jitterOf(i),
                    radiusOffset = with(density) { (radiusOffsetOf(i) * 12).dp.toPx() },
                    nodeR = nodeR,
                    coreRadius = coreRadius,
                    pinned = hovering && hoveringMeta?.id == meta.id,
                    onTap = { selected = meta },
                    onCenterDrop = { hovering = true; hoveringMeta = meta },
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            notPorted.forEachIndexed { i, meta ->
                CompassNode(
                    meta, ChainState.NotPorted, timeSec, c, liquid,
                    ring = ringNot,
                    baseAngle = angleOf(i, notPorted.size),
                    orbitSpeed = -0.7f,
                    speedJitter = jitterOf(i),
                    radiusOffset = with(density) { (radiusOffsetOf(i) * 16).dp.toPx() },
                    nodeR = nodeR,
                    coreRadius = coreRadius,
                    pinned = false,
                    onTap = {},
                    onCenterDrop = { reject = true },
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            dead.forEachIndexed { i, meta ->
                val st = states[meta.id] ?: ChainState.Unsupported
                CompassNode(
                    meta, st, timeSec, c, liquid,
                    ring = ringDead,
                    baseAngle = angleOf(i, dead.size),
                    orbitSpeed = 0.5f,
                    speedJitter = jitterOf(i),
                    radiusOffset = with(density) { (radiusOffsetOf(i) * 16).dp.toPx() },
                    nodeR = nodeR,
                    coreRadius = coreRadius,
                    pinned = false,
                    onTap = {},
                    onCenterDrop = { reject = true },
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            // 开发中的 CVE 链（99491）：留在轮盘上，灰色显示，不可选。
            // 位置沿用死状态轨道，避免多出一条轨道把布局撑开。
            devCves.forEachIndexed { i, meta ->
                CompassNode(
                    meta, ChainState.InDevelopment, timeSec, c, liquid,
                    ring = ringDead,
                    baseAngle = angleOf(i, devCves.size) + 180f,   // 与死状态错开，不重叠
                    orbitSpeed = 0.5f,
                    speedJitter = jitterOf(i + 3),
                    radiusOffset = with(density) { (radiusOffsetOf(i) * 16).dp.toPx() },
                    nodeR = nodeR,
                    coreRadius = coreRadius,
                    pinned = false,
                    onTap = {},
                    onCenterDrop = { reject = true },
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            // 专用机型链（玄戒 O1 ×2）：最外圈副轨道。
            // 与上面三条轨道刻意做出差别，一眼能看出「这是另一类东西」：
            //   半径 188dp（其余最大 152dp）
            //   速度 0.32f 且反向（其余 1.0 / -0.7 / 0.5）
            //   极慢 + 反向 = 「沉重的、外来的」感觉，契合独立链驱动定位
            dedicatedAsCve.forEachIndexed { i, meta ->
                CompassNode(
                    meta, ChainState.InDevelopment, timeSec, c, liquid,
                    ring = ringDedicated,
                    baseAngle = angleOf(i, dedicatedAsCve.size) + 90f,
                    orbitSpeed = -0.32f,
                    speedJitter = 0f,          // 副轨道不抖动，更稳、更"沉"
                    radiusOffset = 0f,
                    nodeR = nodeR * 0.92f,     // 略小一点，与外圈搭配更协调
                    coreRadius = coreRadius,
                    pinned = false,
                    onTap = {},
                    onCenterDrop = { reject = true },
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            // 中心核心；确认时变成「确定」按钮
            if (confirmVisible && hoveringMeta != null) {
                // 确定按钮：弹性入场 + 持续呼吸光晕 + 按压回弹
                // 原来它只是一个静态方块，点下去毫无反馈
                // 用 animateFloatAsState 而不是 Animatable + LaunchedEffect：
                // 后者写在 if 块里，块重建时协程会被取消，appear 永远停在 0，
                // 表现就是「按钮存在但完全点不动」。
                val appear by animateFloatAsState(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.52f, stiffness = 380f),
                    label = "confirmAppear",
                )
                val breath = rememberInfiniteTransition(label = "confirmBreath")
                val glow by breath.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        tween(1650, easing = FastOutSlowInEasing),
                        RepeatMode.Reverse,
                    ),
                    label = "glow",
                )
                val pressSrc = remember { MutableInteractionSource() }
                val pressed by pressSrc.collectIsPressedAsState()
                val pressScale by animateFloatAsState(
                    targetValue = if (pressed) 0.90f else 1f,
                    animationSpec = spring(dampingRatio = 0.45f, stiffness = 950f),
                    label = "pressScale",
                )
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .graphicsLayer {
                            val s = appear * pressScale
                            scaleX = s
                            scaleY = s
                            alpha = appear.coerceIn(0f, 1f)
                        }
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(GREEN)
                        .shadow(
                            (12 + 16 * glow).dp, CircleShape,
                            ambientColor = GREEN, spotColor = GREEN,
                        )
                        .clickable(interactionSource = pressSrc, indication = null) {
                            val m = hoveringMeta
                            hovering = false
                            hoveringMeta = null
                            confirmVisible = false
                            if (m != null) onSelect(m)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    // 内圈呼吸描边：让按钮「活着」，而不是一块静止的绿
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(7.dp)
                            .clip(CircleShape)
                            .border(
                                (1.2f + 1.0f * glow).dp,
                                Color.White.copy(alpha = 0.30f + 0.40f * glow),
                                CircleShape,
                            )
                    )
                    Text("确定", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black)
                }
            } else {
                CompassCore(kernelRelease, ready.size, c, Modifier.align(Alignment.Center))
            }
        }

        val sel = selected
        if (sel != null && states[sel.id] == ChainState.Ready) {
            Spacer(Modifier.height(10.dp))
            ChainDetail(sel, notes[sel.id] ?: "", c, onSelect)
        }

        // 已删除 DedicatedSection：玄戒 O1 已经作为副轨道气泡出现在轮盘上，
        // 下方再列一遍是冗余展示，用户明确要求去掉。
    }
}

private fun angleOf(index: Int, count: Int): Float {
    if (count <= 0) return 0f
    return (index.toFloat() / count) * 2f * PI.toFloat() - PI.toFloat() / 2f
}

/** 同圈节点的速度微调：黄金比例散开，范围约 ±6%，让节点公转慢慢错开，更有层次 */
private fun jitterOf(index: Int): Float {
    val f = (index * 0.618f) % 1f
    return (f - 0.5f) * 0.12f
}

/** 同圈节点的轨道半径错开系数（-1..1），调用处再乘一个 dp 幅度，让节点不在同一个圆上 */
private fun radiusOffsetOf(index: Int): Float {
    val f = (index * 0.618f) % 1f
    return (f - 0.5f) * 2f
}

/**
 * 罗盘节点：沿轨道公转；可拖拽。拖入核心松手 → onCenterDrop；轻点 → onTap。
 * pinned=true 时钉在核心中心（停留确认中）。
 */
@Composable
private fun CompassNode(
    meta: CveMeta,
    state: ChainState,
    timeSec: MutableFloatState,
    c: ArbColors,
    liquid: Boolean,
    ring: Float,
    baseAngle: Float,
    orbitSpeed: Float,
    speedJitter: Float = 0f,
    radiusOffset: Float = 0f,
    nodeR: Float,
    coreRadius: Float,
    pinned: Boolean,
    onTap: () -> Unit,
    onCenterDrop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = when (state) {
        ChainState.Ready -> c.accent
        // 亮黄（不是橙）：橙黄掺白会发土，纯亮黄在玻璃底上更通透
        ChainState.NotPorted -> Color(0xFFFFD84D)
        else -> c.sub
    }
    // 未适配也要清晰可见（0.85），只有「已修复/不支持」才明显淡出
    val alpha = when (state) {
        ChainState.Ready -> 1f
        ChainState.NotPorted -> 0.85f
        else -> 0.45f
    }

    val density = LocalDensity.current
    val nodeW = with(density) { 58.dp.toPx() }
    val nodeH = with(density) { 54.dp.toPx() }
    // 每个节点独立的轨道半径：同圈节点错开，不再是同一个圆上的点
    val effRing = ring + radiusOffset

    var dragTargetX by remember { mutableStateOf(0f) }
    var dragTargetY by remember { mutableStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    // 拖拽时冻结的角度（按下瞬间算出）
    var dragBaseAngle by remember { mutableStateOf(0f) }
    // 相位偏移：松手时调整，让节点角度从「冻结位置」平滑继续公转，而不是跳到当前时间对应位置
    var phaseOffset by remember { mutableStateOf(0f) }
    // 有效速度：同圈节点速度略不同，公转会慢慢错开，更生动
    val effSpeed = orbitSpeed * (1f + speedJitter)

    // 当前角度（不含拖拽偏移）
    fun angleNow(): Float =
        baseAngle + (timeSec.floatValue - phaseOffset) * 30f * effSpeed * PI.toFloat() / 180f

    // 拖拽中 tween(0) 立即跟手；松手切 spring 弹回。
    // 弹回力度跟主题走：玻璃「有粘性」所以回弹更明显，极简/纸张干脆收住。
    val motion = currentMotion()
    val themeStyle = LocalThemeStyle.current
    val releaseSpec = when (themeStyle) {
        AppThemeStyle.LiquidGlass -> spring<Float>(dampingRatio = 0.55f, stiffness = 420f)
        AppThemeStyle.Paper -> spring<Float>(dampingRatio = 0.92f, stiffness = 620f)
        AppThemeStyle.Minimal -> spring<Float>(dampingRatio = 0.80f, stiffness = 540f)
    }
    val dragX by animateFloatAsState(
        targetValue = dragTargetX,
        animationSpec = if (dragging) tween(0) else releaseSpec,
        label = "dragX",
    )
    val dragY by animateFloatAsState(
        targetValue = dragTargetY,
        animationSpec = if (dragging) tween(0) else releaseSpec,
        label = "dragY",
    )

    // Q 弹形变：松手弹回 / 被红圈拒绝时挤压一下再回弹。
    // 挤压幅度与回弹时长按主题区分：
    //   玻璃 —— 捏得更狠（0.62）、回弹更久，像软胶
    //   纸张 —— 轻微挤压（0.30）、快速收住，像硬卡纸
    //   极简 —— 居中且短促
    val squash = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val squashPeak = when (themeStyle) {
        AppThemeStyle.LiquidGlass -> 0.62f
        AppThemeStyle.Paper -> 0.30f
        AppThemeStyle.Minimal -> 0.46f
    }
    val squashIn = when (themeStyle) {
        AppThemeStyle.LiquidGlass -> 90
        AppThemeStyle.Paper -> 55
        AppThemeStyle.Minimal -> 70
    }
    val squashBack = when (themeStyle) {
        AppThemeStyle.LiquidGlass ->
            spring<Float>(dampingRatio = 0.26f, stiffness = 300f)   // 明显回弹
        AppThemeStyle.Paper ->
            spring<Float>(dampingRatio = 0.95f, stiffness = 700f)   // 不回弹，硬收
        AppThemeStyle.Minimal ->
            spring<Float>(dampingRatio = 0.42f, stiffness = 380f)
    }
    val bounce: () -> Unit = {
        scope.launch {
            squash.animateTo(squashPeak, tween(squashIn, easing = motion.enterEasing))
            squash.animateTo(0f, squashBack)
        }
    }

    Box(
        modifier = modifier
            // 位置在 layout 阶段计算，读 timeSec 只触发 layout，不触发 composition
            .offset {
                val dx: Int
                val dy: Int
                if (pinned) {
                    dx = (-nodeW / 2f).roundToInt()
                    dy = (-nodeH / 2f).roundToInt()
                } else {
                    val ang = if (dragging) dragBaseAngle else angleNow()
                    dx = (effRing * cos(ang) + dragX - nodeW / 2f).roundToInt()
                    dy = (effRing * sin(ang) + dragY - nodeH / 2f).roundToInt()
                }
                IntOffset(dx, dy)
            }
            // 圆形（58×54 仅差 4dp）：宽高接近，视觉是圆不是胶囊
            .width(58.dp)
            .height(54.dp)
            .graphicsLayer {
                scaleX = 1f + squash.value * 0.40f
                scaleY = 1f - squash.value * 0.40f
            }
            .clip(CircleShape)
            // 通透玻璃：白 alpha 压低，让弹层下半透明的背景透上来（有折射感的前提）
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color.White.copy(alpha = 0.50f * alpha),
                        0.55f to Color.White.copy(alpha = 0.20f * alpha),
                        1f to Color.White.copy(alpha = 0.36f * alpha),
                    ),
                ),
            )
            // 状态色只留一丝，用来分辨类别，不破坏玻璃的通透
            .background(color.copy(alpha = 0.08f * alpha))
            // 细高光边（液态玻璃的典型描边）
            .border(1.dp, Color.White.copy(alpha = 0.92f * alpha), CircleShape)
            .then(
                if (state == ChainState.Ready || state == ChainState.NotPorted) {
                    Modifier
                        .pointerInput(meta.id) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                // 按下瞬间冻结当前角度，节点不会跳
                                dragging = true
                                dragBaseAngle = angleNow()
                                var totalX = 0f
                                var totalY = 0f
                                drag(down.id) { change ->
                                    change.consume()
                                    val delta = change.position - change.previousPosition
                                    totalX += delta.x
                                    totalY += delta.y
                                    dragTargetX = totalX
                                    dragTargetY = totalY
                                }
                                // 松手判定
                                dragging = false
                                val cx = effRing * cos(dragBaseAngle) + totalX
                                val cy = effRing * sin(dragBaseAngle) + totalY
                                val dist = sqrt(cx * cx + cy * cy)
                                val isTap = sqrt(totalX * totalX + totalY * totalY) < 12f
                                val hitR = coreRadius + nodeR * 0.7f
                                if (dist < hitR) {
                                    onCenterDrop()
                                } else if (isTap) {
                                    onTap()
                                }
                                // 松手后让角度从「冻结位置」继续公转（调整相位偏移），位置连续不跳变
                                phaseOffset = timeSec.floatValue -
                                    (dragBaseAngle - baseAngle) / (30f * effSpeed * PI.toFloat() / 180f)
                                dragTargetX = 0f
                                dragTargetY = 0f
                                bounce()
                            }
                        }
                } else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        // 气泡感辅助：顶部一道弧形反光（不喧宾夺主）
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 5.dp)
                .width(32.dp)
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.62f * alpha)),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (meta.id.startsWith("dedicated:")) meta.title else meta.id.removePrefix("CVE-2026-"),
                color = c.text.copy(alpha = alpha),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                if (state == ChainState.Ready) "可用" else state.label,
                color = color.copy(alpha = alpha),
                fontSize = 7.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun CompassCore(
    kernelRelease: String,
    readyCount: Int,
    c: ArbColors,
    modifier: Modifier = Modifier,
) {
    // 状态色：0 可用时用中性灰（不该绿），有可用链时才用主题强调色
    val coreColor = if (readyCount > 0) c.accent else c.sub

    Box(
        modifier
            .size(96.dp)
            .clip(CircleShape)
            // 通透玻璃：与节点同一套材质
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color.White.copy(alpha = 0.54f),
                        0.55f to Color.White.copy(alpha = 0.24f),
                        1f to Color.White.copy(alpha = 0.38f),
                    ),
                ),
            )
            .background(coreColor.copy(alpha = 0.09f))
            .border(1.2.dp, Color.White.copy(alpha = 0.92f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        // 内层细圈：玻璃内壁
        Box(
            Modifier
                .size(74.dp)
                .clip(CircleShape)
                .border(1.dp, coreColor.copy(alpha = 0.22f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (readyCount > 0) "$readyCount" else "—",
                    color = coreColor,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Black,
                )
                Text("可用链", color = c.sub, fontSize = 9.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(2.dp))
                Text(
                    kernelRelease.take(14),
                    color = c.sub.copy(alpha = 0.7f),
                    fontSize = 6.sp,
                )
            }
        }
    }
}

@Composable
private fun ChainDetail(
    meta: CveMeta,
    note: String,
    c: ArbColors,
    onSelect: (CveMeta) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.accent.copy(alpha = 0.10f))
            .border(1.dp, c.accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Text(
            if (meta.id.startsWith("dedicated:")) meta.title else meta.id,
            color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(3.dp))
        Text("${meta.title} · ${meta.kernelRange}", color = c.sub, fontSize = 11.sp, fontFamily = KernelFont)
        if (note.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(note, color = c.sub.copy(alpha = 0.85f), fontSize = 10.5.sp, lineHeight = 15.sp)
        }
        Spacer(Modifier.height(10.dp))
        ArbButton("执行提权 →", c.accent, Modifier.fillMaxWidth().height(46.dp)) {
            onSelect(meta)
        }
    }
}

