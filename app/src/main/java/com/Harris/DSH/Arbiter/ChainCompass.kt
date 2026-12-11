package com.Harris.DSH.Arbiter

import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* ============================================================================
 * 提权罗盘 —— 轨道式漏洞链选择器
 *
 * ## 设计约束（改之前先读）
 *
 * 1. **状态色不能用主题强调色**。
 *    曾经 `Ready` 用 `c.accent`，结果 Paper 主题的 accent 是橙色，
 *    「可用」看起来像警告。可用 = 固定绿 [GREEN]，其余按 ChainState 固定取色。
 *
 * 2. **公转只能由「连续时间」驱动**，不能用 `infiniteRepeatable(Restart)`。
 *    Restart 在周期末从 1 瞬间跳回 0，肉眼就是「闪回开头」。
 *    这里用 sin/cos 这类连续周期函数，任意两帧之间没有断点。
 *
 * 3. **时间只在 layout / draw 阶段读**。
 *    在 Composable body 里读会让每帧触发整棵罗盘重组，120Hz 下必掉帧。
 *    节点位置走 `Modifier.offset { }`（layout），轨道光效走 `Canvas`（draw）。
 *
 * 4. **确认按钮不能用 `Animatable + LaunchedEffect` 写在 if 块里**。
 *    块重建时协程被取消，入场动画永远停在 0，表现就是「按钮在那儿但点不动」。
 *    用 `animateFloatAsState`，它会跟着重组继续推进。
 *
 * ## 交互
 *
 *  - 节点沿轨道公转（各轨道速度、方向、半径抖动都不同）
 *  - 可用节点拖入核心 → 进度环填充（约 650ms）→ 浮现「确定」→ 点它选中
 *  - 不可用节点拖入核心 → 红色光纹 + 震动 → 弹回
 *  - 轻点可用节点 → 下方展开详情卡，卡上有「执行提权」
 * ========================================================================== */

/** 可用状态的固定绿。任何主题下都是这个色。 */
private val GREEN = Color(0xFF34C759)

/** 未适配的亮黄：橙黄掺白会发土，纯亮黄在玻璃底上更通透。 */
private val AMBER = Color(0xFFFFD84D)

/**
 * 一条轨道的全部参数。
 *
 * 抽成数据类是为了「同一份参数既用来画轨道、又用来摆节点」——
 * 以前半径写在 Canvas 里、速度写在节点调用处，改一个地方要同步改两处。
 */
private data class OrbitSpec(
    val id: String,
    /** 基准半径（dp，相对 430dp 设计稿，实际会按屏幕缩放） */
    val radiusDp: Float,
    /** 公转角速度（度/秒）。负值 = 逆时针 */
    val speedDeg: Float,
    /** 同圈节点半径错开幅度（dp） */
    val jitterDp: Float,
    /** 轨道虚线：[实, 空] */
    val dash: Pair<Float, Float>,
    val strokeDp: Float,
    val trackAlpha: Float,
    /** 轨道上那道旋转亮弧的扫过角度 */
    val trailSweep: Float,
    val trailAlpha: Float,
)

/** 摆在轨道上的一个节点。 */
private data class Entry(
    val meta: CveMeta,
    val state: ChainState,
    val orbit: OrbitSpec,
    val index: Int,
    val count: Int,
    /** 能不能被选中（只有 Ready 可以） */
    val selectable: Boolean,
    /** 是否属于「专用机型」副轨道 */
    val dedicated: Boolean,
)

/** 交互阶段。用密封接口而不是几个 boolean，避免出现「既在确认又在拒绝」这种非法组合。 */
private sealed interface Phase {
    data object Idle : Phase
    /** 节点已拖入核心，进度环在填充 */
    data class Armed(val entry: Entry) : Phase
    /** 拖入了不可用节点：红色光纹 + 震动 */
    data class Rejected(val entry: Entry) : Phase
}

/* ---------------- 轨道定义 ---------------- */

private val ORBIT_READY = OrbitSpec(
    id = "ready", radiusDp = 82f, speedDeg = 11f, jitterDp = 12f,
    dash = 5f to 7f, strokeDp = 1.4f, trackAlpha = 0.20f,
    trailSweep = 70f, trailAlpha = 0.55f,
)

private val ORBIT_NOT_PORTED = OrbitSpec(
    id = "not_ported", radiusDp = 110f, speedDeg = -8f, jitterDp = 16f,
    dash = 5f to 8f, strokeDp = 1.1f, trackAlpha = 0.14f,
    trailSweep = 50f, trailAlpha = 0.28f,
)

private val ORBIT_DEAD = OrbitSpec(
    id = "dead", radiusDp = 138f, speedDeg = 5f, jitterDp = 16f,
    dash = 4f to 9f, strokeDp = 0.9f, trackAlpha = 0.09f,
    trailSweep = 40f, trailAlpha = 0.16f,
)

/**
 * 专用机型副轨道（玄戒 O1）。
 *
 * 与上面三条刻意做出差别，一眼能看出「这是另一类东西」：
 * 半径最大、速度极慢且反向、不抖动。
 * 慢 + 反向 = 沉重、外来的感觉，契合「独立链驱动」的定位。
 */
private val ORBIT_DEDICATED = OrbitSpec(
    id = "dedicated", radiusDp = 164f, speedDeg = -3.6f, jitterDp = 0f,
    dash = 3f to 10f, strokeDp = 0.9f, trackAlpha = 0.11f,
    trailSweep = 28f, trailAlpha = 0.14f,
)

/* ---------------- 主组件 ---------------- */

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
    val density = LocalDensity.current
    val cfg = LocalConfiguration.current
    val style = LocalThemeStyle.current
    val liquid = style == AppThemeStyle.LiquidGlass
    val motion = currentMotion()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    /* ---- 分组 ---- */
    val ready = remember(metas, states) { metas.filter { states[it.id] == ChainState.Ready } }
    val notPorted = remember(metas, states) { metas.filter { states[it.id] == ChainState.NotPorted } }
    // 死状态与开发中合并到同一条轨道，统一均分角度 —— 分成两组各自从 0 开始会重叠
    val deadAndDev = remember(metas, states) {
        metas.filter {
            when (states[it.id]) {
                ChainState.Fixed, ChainState.Unsupported, ChainState.InDevelopment -> true
                else -> false
            }
        }
    }

    // 专用机型链复用 CveMeta，id 加前缀避免与 CVE 链冲突
    val dedicatedAsCve = remember(dedicated) {
        dedicated.map { d ->
            CveMeta(
                id = "dedicated:${d.apk}",
                title = "XRING-${d.cve.substringAfterLast('-')}",
                kernelRange = "自研 SoC",
                adapted = false,
                canJump = false,
                inDevelopment = d.state == ChainState.InDevelopment,
            )
        }
    }

    val entries = remember(ready, notPorted, deadAndDev, dedicatedAsCve, states) {
        buildList {
            ready.forEachIndexed { i, m ->
                add(Entry(m, ChainState.Ready, ORBIT_READY, i, ready.size, selectable = true, dedicated = false))
            }
            notPorted.forEachIndexed { i, m ->
                add(Entry(m, ChainState.NotPorted, ORBIT_NOT_PORTED, i, notPorted.size, selectable = false, dedicated = false))
            }
            deadAndDev.forEachIndexed { i, m ->
                val st = states[m.id] ?: ChainState.Unsupported
                add(Entry(m, st, ORBIT_DEAD, i, deadAndDev.size, selectable = false, dedicated = false))
            }
            dedicatedAsCve.forEachIndexed { i, m ->
                val st = dedicated.getOrNull(i)?.state ?: ChainState.InDevelopment
                add(Entry(m, st, ORBIT_DEDICATED, i, dedicatedAsCve.size, selectable = false, dedicated = true))
            }
        }
    }

    /* ---- 连续时间（只在 layout/draw 读） ---- */
    val timeSec = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) {
                    // 限制单帧推进量：息屏恢复 / 切后台回来不会一次跳几百毫秒
                    val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.08f)
                    timeSec.floatValue += dt
                }
                last = now
            }
        }
    }

    /* ---- 交互状态 ---- */
    var phase by remember { mutableStateOf<Phase>(Phase.Idle) }
    var selected by remember { mutableStateOf<CveMeta?>(null) }
    // 入场动画：节点依次从核心飞出，避免整盘「啪」一下全出现
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(60)
        entered = true
    }
    // 拖拽中距离核心的半径，供 Canvas 画吸附高亮（只在 draw 读，不触发重组）
    val hoverDist = remember { mutableFloatStateOf(Float.MAX_VALUE) }
    val armProgress = remember { Animatable(0f) }
    val rejectPulse = remember { Animatable(0f) }

    val armedEntry = (phase as? Phase.Armed)?.entry
    val rejectedEntry = (phase as? Phase.Rejected)?.entry

    // 进度环：进入 Armed 就从 0 填到 1
    LaunchedEffect(armedEntry?.meta?.id) {
        if (armedEntry != null) {
            armProgress.snapTo(0f)
            armProgress.animateTo(1f, tween(650, easing = motion.enterEasing))
        } else {
            armProgress.snapTo(0f)
        }
    }

    // 拒绝：红纹扩散 + 震动，然后自动回到 Idle
    LaunchedEffect(rejectedEntry?.meta?.id) {
        if (rejectedEntry != null) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            rejectPulse.snapTo(0f)
            rejectPulse.animateTo(1f, tween(420))
            phase = Phase.Idle
        }
    }

    fun armOrReject(entry: Entry) {
        hoverDist.floatValue = Float.MAX_VALUE
        if (entry.selectable) {
            phase = Phase.Armed(entry)
        } else {
            phase = Phase.Rejected(entry)
        }
    }

    fun resetArm() {
        if (phase is Phase.Armed || phase is Phase.Rejected) phase = Phase.Idle
    }

    /* ---- 尺寸自适应 ---- */
    // 基准 430dp（设计稿）；不超过屏幕高度 52%，不小于 250dp。
    // 圈内所有半径按同一系数缩放，否则小屏上最外圈 164dp 会被裁掉。
    val baseDp = 430f
    val compassDp = minOf(baseDp, cfg.screenHeightDp * 0.52f).coerceAtLeast(250f)
    val scale = compassDp / baseDp

    val nodeR = with(density) { (26f * scale).dp.toPx() }
    val coreR = with(density) { (44f * scale).dp.toPx() }
    val coreSize = (96f * scale).dp
    val nodeW = (60f * scale).dp
    val nodeH = (56f * scale).dp

    fun radiusPx(spec: OrbitSpec): Float =
        with(density) { (spec.radiusDp * scale).dp.toPx() }

    /**
     * 节点在轨道上的角度（弧度）。
     *
     * 主题决定节奏：玻璃最快（有活力），纸张最慢（稳重），极简居中。
     * 这不是随手加的 —— 三套主题的动效时长本来就不一样，轨道跟着走才一致。
     */
    val speedScale = when (style) {
        AppThemeStyle.LiquidGlass -> 1f
        AppThemeStyle.Minimal -> 0.85f
        AppThemeStyle.Paper -> 0.68f
    }

    // 绘制用常量全部提前算好。
    // 原来在 Canvas 的 draw 里每帧 new 出 4 个 PathEffect + 一组 Pair，
    // 120Hz 下每秒几百次分配，GC 一抖就掉帧。
    val orbitTints = remember(c) {
        listOf(
            ORBIT_READY to GREEN,
            ORBIT_NOT_PORTED to AMBER,
            ORBIT_DEAD to c.sub,
            ORBIT_DEDICATED to c.sub,
        )
    }
    val dashEffects = remember(density) {
        listOf(ORBIT_READY, ORBIT_NOT_PORTED, ORBIT_DEAD, ORBIT_DEDICATED).associate { spec ->
            spec.id to PathEffect.dashPathEffect(
                with(density) {
                    floatArrayOf(spec.dash.first.dp.toPx(), spec.dash.second.dp.toPx())
                }
            )
        }
    }

    Box(
        modifier.fillMaxWidth().height(compassDp.dp),
        contentAlignment = Alignment.Center,
    ) {
        /* ---------- 静态轨道层：不读时间，只在尺寸/主题变化时重绘 ---------- */
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            orbitTints.forEach { (spec, base) ->
                val r = (spec.radiusDp * scale).dp.toPx()
                drawCircle(
                    base.copy(alpha = spec.trackAlpha),
                    radius = r,
                    center = center,
                    style = Stroke(
                        spec.strokeDp.dp.toPx(),
                        pathEffect = dashEffects[spec.id],
                    ),
                )
            }
        }

        /* ---------- 动效层：每帧重绘，只画弧与光效 ---------- */
        Canvas(Modifier.fillMaxSize()) {
            val t = timeSec.floatValue
            val center = Offset(size.width / 2f, size.height / 2f)
            val breathe = (0.5 + 0.5 * sin(t * 2.0 * PI / 3.2)).toFloat()
            val corePulse = (0.5 - 0.5 * cos(t * 2.0 * PI / 2.6)).toFloat()

            orbitTints.forEach { (spec, base) ->
                // 用 dp.toPx() 而不是乘 density：lambda 里外层的 `density`（Density 对象）
                // 会遮住 DrawScope 的密度值，直接乘会类型不匹配
                val r = (spec.radiusDp * scale).dp.toPx()

                // 旋转亮弧：方向与该轨道公转方向一致
                val orbitDeg = (t * spec.speedDeg * speedScale) % 360f
                val sweep = spec.trailSweep
                drawArc(
                    color = base.copy(alpha = spec.trailAlpha * (0.7f + 0.3f * breathe)),
                    startAngle = orbitDeg,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(center.x - r, center.y - r),
                    size = Size(r * 2, r * 2),
                    style = Stroke(
                        (spec.strokeDp * 1.9f).dp.toPx(),
                        cap = StrokeCap.Round,
                    ),
                )
            }

            // 拖拽吸附高亮：节点进到核心吸附范围内就亮一圈
            val hd = hoverDist.floatValue
            val snapR = coreR + nodeR * 0.7f
            if (hd <= snapR) {
                val k = (1f - (hd / snapR).coerceIn(0f, 1f))
                drawCircle(
                    GREEN.copy(alpha = 0.12f + 0.20f * k),
                    radius = coreR + 10.dp.toPx(),
                    center = center,
                    style = Stroke(2.dp.toPx()),
                )
            }

            // 拒绝光纹
            if (rejectedEntry != null) {
                val rr = coreR + 30.dp.toPx() * rejectPulse.value
                drawCircle(
                    RED.copy(alpha = (1f - rejectPulse.value) * 0.7f),
                    radius = rr,
                    center = center,
                    style = Stroke(3.dp.toPx()),
                )
            }

            // 核心常态呼吸
            if (armedEntry == null) {
                drawCircle(
                    c.accent.copy(alpha = (1f - corePulse) * 0.30f),
                    radius = coreR + 16.dp.toPx() * corePulse,
                    center = center,
                    style = Stroke(2.dp.toPx()),
                )
                drawCircle(
                    (if (ready.isEmpty()) c.sub else GREEN).copy(alpha = 0.08f),
                    radius = coreR + 6.dp.toPx(),
                    center = center,
                )
            }
        }

        /* ---------- 节点层 ---------- */
        entries.forEach { entry ->
            CompassNode(
                entry = entry,
                timeSec = timeSec,
                c = c,
                liquid = liquid,
                style = style,
                speedScale = speedScale,
                ringPx = radiusPx(entry.orbit),
                nodeW = nodeW,
                nodeH = nodeH,
                coreR = coreR,
                nodeR = nodeR,
                pinned = armedEntry?.meta?.id == entry.meta.id,
                entered = entered,
                // 进入确认态后，其余节点退到背景，视线聚到中心
                dimmed = armedEntry != null && armedEntry.meta.id != entry.meta.id,
                onTap = {
                    selected = if (selected?.id == entry.meta.id) null else entry.meta
                },
                onHover = { d -> hoverDist.floatValue = d },
                onDrop = { dist, moved ->
                    val snapR = coreR + nodeR * 0.7f
                    when {
                        dist < snapR -> armOrReject(entry)
                        moved < 14f && entry.selectable -> {
                            selected = if (selected?.id == entry.meta.id) null else entry.meta
                        }
                    }
                },
                modifier = Modifier.align(Alignment.Center),
            )
        }

        /* ---------- 中心层 ---------- */
        if (armedEntry != null) {
            // 抽成独立组件：进度环每帧变化，如果在这里读 armProgress.value，
            // 整个 ChainCompass 会跟着每帧重组（120Hz 下必然掉帧）
            ArmedCore(
                entry = armedEntry,
                progress = armProgress,
                scale = scale,
                style = style,
                coreSize = coreSize,
                onConfirm = { m ->
                    phase = Phase.Idle
                    selected = null
                    onSelect(m)
                },
            )
        } else {
            CompassCore(
                kernelRelease = kernelRelease,
                readyCount = ready.size,
                scale = scale,
                c = c,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }

    /* ---------- 详情卡 ---------- */
    val sel = selected
    if (sel != null) {
        Spacer(Modifier.height(10.dp))
        ChainDetail(
            meta = sel,
            note = notes[sel.id] ?: "",
            state = states[sel.id] ?: ChainState.InDevelopment,
            c = c,
            onExecute = {
                resetArm()
                onSelect(sel)
            },
        )
    }
}

/** 节点上显示的短代号。`CVE-2026-98260` → `98260`；专用链 → `O1-98260`。 */
private fun shortCode(meta: CveMeta): String = when {
    meta.id.startsWith("dedicated:") -> {
        // 玄戒两条链的 title 形如 XRING-98260，取尾部数字避免节点里溢出
        val tail = meta.title.substringAfterLast('-')
        if (tail.isBlank() || tail == meta.title) "O1" else "O1-$tail"
    }
    else -> meta.id.removePrefix("CVE-2026-")
}

/** 该状态的固定显示色。**不跟随主题**，见文件头约束 1。 */
private fun stateColor(state: ChainState, c: ArbColors): Color = when (state) {
    ChainState.Ready -> GREEN
    ChainState.NotPorted -> AMBER
    ChainState.InDevelopment -> c.sub
    ChainState.Fixed, ChainState.Unsupported -> RED
}

/** 该状态的透明度。未适配也要看得清，只有「已修复/不支持/开发中」才明显淡出。 */
private fun stateAlpha(state: ChainState): Float = when (state) {
    ChainState.Ready -> 1f
    ChainState.NotPorted -> 0.85f
    else -> 0.45f
}

/* ---------------- 节点 ---------------- */

@Composable
private fun CompassNode(
    entry: Entry,
    timeSec: MutableFloatState,
    c: ArbColors,
    liquid: Boolean,
    style: AppThemeStyle,
    speedScale: Float,
    ringPx: Float,
    nodeW: androidx.compose.ui.unit.Dp,
    nodeH: androidx.compose.ui.unit.Dp,
    coreR: Float,
    nodeR: Float,
    pinned: Boolean,
    entered: Boolean,
    dimmed: Boolean,
    onTap: () -> Unit,
    onHover: (Float) -> Unit,
    onDrop: (dist: Float, moved: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val color = stateColor(entry.state, c)
    val alpha = stateAlpha(entry.state)

    val nodeWpx = with(density) { nodeW.toPx() }
    val nodeHpx = with(density) { nodeH.toPx() }

    // 同圈节点半径错开：不再整齐排在同一个圆上
    val jitterPx = with(density) { entry.orbit.jitterDp.dp.toPx() }
    val effRing = ringPx + radiusOffsetOf(entry.index) * jitterPx

    // 同圈节点速度微调，公转会慢慢错开，更有层次
    val effSpeed = entry.orbit.speedDeg * speedScale * (1f + jitterOf(entry.index))

    // 当前角度 = 起始角 + 时间 × 角速度（转成弧度）
    // phaseOffset 用于拖拽松手后接续公转，保证位置连续不跳变
    var phaseOffset by remember { mutableStateOf(0f) }

    fun angleNow(): Float =
        baseAngleOf(entry.index, entry.count) +
            (timeSec.floatValue - phaseOffset) * effSpeed * (PI.toFloat() / 180f)

    var dragX by remember { mutableStateOf(0f) }
    var dragY by remember { mutableStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var frozenAngle by remember { mutableStateOf(0f) }

    // 拖拽跟手用 tween(0)，松手弹回用主题弹簧
    val releaseSpec = when (style) {
        AppThemeStyle.LiquidGlass -> spring<Float>(dampingRatio = 0.55f, stiffness = 420f)
        AppThemeStyle.Paper -> spring<Float>(dampingRatio = 0.92f, stiffness = 620f)
        AppThemeStyle.Minimal -> spring<Float>(dampingRatio = 0.80f, stiffness = 540f)
    }
    val animX by animateFloatAsState(
        targetValue = dragX,
        animationSpec = if (dragging) tween(0) else releaseSpec,
        label = "dragX",
    )
    val animY by animateFloatAsState(
        targetValue = dragY,
        animationSpec = if (dragging) tween(0) else releaseSpec,
        label = "dragY",
    )

    // 松手 / 被拒时挤压一下：玻璃捏得更狠，纸张几乎不形变
    val squash = remember { Animatable(0f) }
    val squashPeak = when (style) {
        AppThemeStyle.LiquidGlass -> 0.60f
        AppThemeStyle.Paper -> 0.28f
        AppThemeStyle.Minimal -> 0.44f
    }
    val squashBack = when (style) {
        AppThemeStyle.LiquidGlass -> spring<Float>(dampingRatio = 0.26f, stiffness = 300f)
        AppThemeStyle.Paper -> spring<Float>(dampingRatio = 0.95f, stiffness = 700f)
        AppThemeStyle.Minimal -> spring<Float>(dampingRatio = 0.42f, stiffness = 380f)
    }
    val scope = rememberCoroutineScope()

    // 入场：按索引错开，节点依次从核心弹到轨道上
    val motion = currentMotion()
    val enter by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(
            durationMillis = motion.mediumMs,
            delayMillis = entry.index * 55,
            easing = motion.enterEasing,
        ),
        label = "enterNode",
    )

    fun bounce() {
        scope.launch {
            squash.animateTo(squashPeak, tween(80))
            squash.animateTo(0f, squashBack)
        }
    }

    Box(
        modifier = modifier
            .size(nodeW, nodeH)
            .graphicsLayer {
                // 位置放在 draw 阶段算：读 timeSec 只触发重绘，不触发 measure/layout。
                // 原来用 Modifier.offset{}（layout 阶段），10 个节点每帧全量布局，
                // 120Hz 下这就是掉到 30/60fps 的主因。
                if (pinned) {
                    // 父容器已经 align(Center)，这里是正中
                    translationX = 0f
                    translationY = 0f
                } else {
                    val ang = if (dragging) frozenAngle else angleNow()
                    translationX = effRing * cos(ang) + animX - nodeWpx / 2f
                    translationY = effRing * sin(ang) + animY - nodeHpx / 2f
                }
                // 入场淡入 + 轻微放大；确认态下其余节点退到背景，视线聚到中心
                // 注意 this.alpha：外层有个同名 val（状态色透明度），不加限定会被当成赋值
                this.alpha = enter * (if (dimmed) 0.32f else 1f)
                val grow = 0.86f + 0.14f * enter
                scaleX = (1f + squash.value * 0.40f) * grow
                scaleY = (1f - squash.value * 0.40f) * grow
            }
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color.White.copy(alpha = 0.50f * alpha),
                        0.55f to Color.White.copy(alpha = 0.20f * alpha),
                        1f to Color.White.copy(alpha = 0.36f * alpha),
                    ),
                ),
            )
            .background(color.copy(alpha = 0.08f * alpha))
            .border(1.dp, Color.White.copy(alpha = 0.92f * alpha), CircleShape)
            .then(
                if (entry.state == ChainState.Ready || entry.state == ChainState.NotPorted) {
                    Modifier.pointerInput(entry.meta.id) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            dragging = true
                            frozenAngle = angleNow()
                            var totalX = 0f
                            var totalY = 0f

                            drag(down.id) { change ->
                                change.consume()
                                val delta = change.position - change.previousPosition
                                totalX += delta.x
                                totalY += delta.y
                                dragX = totalX
                                dragY = totalY
                                // 上报到核心的距离，供 Canvas 画吸附高亮
                                val cx = effRing * cos(frozenAngle) + totalX
                                val cy = effRing * sin(frozenAngle) + totalY
                                onHover(sqrt(cx * cx + cy * cy))
                            }

                            dragging = false
                            val cx = effRing * cos(frozenAngle) + totalX
                            val cy = effRing * sin(frozenAngle) + totalY
                            val dist = sqrt(cx * cx + cy * cy)
                            val moved = sqrt(totalX * totalX + totalY * totalY)

                            onDrop(dist, moved)

                            // 松手后从冻结位置继续公转：重算相位，位置连续
                            val degPerSec = effSpeed
                            if (degPerSec != 0f) {
                                phaseOffset = timeSec.floatValue -
                                    (frozenAngle - baseAngleOf(entry.index, entry.count)) /
                                    (degPerSec * (PI.toFloat() / 180f))
                            }
                            dragX = 0f
                            dragY = 0f
                            bounce()
                        }
                    }
                } else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        // 顶部弧形反光：气泡感，不喧宾夺主
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = (5f * (nodeHpx / 56f)).dp)
                .width(nodeW * 0.55f)
                .height(nodeH * 0.11f)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.62f * alpha)),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                shortCode(entry.meta),
                color = c.text.copy(alpha = alpha),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
            Text(
                entry.state.label,
                color = color.copy(alpha = alpha),
                fontSize = 7.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        }
    }
}

/* ---------------- 确认核心（进度环 → 确定） ---------------- */

/**
 * 节点已进入核心时的中心区：进度环填充 → 满后变成可点的「确定」。
 *
 * 进度只在**这个组件内部**读，重组范围被限制在这里。
 * 如果放在 ChainCompass 的 body 里读，整个罗盘每帧重组一次。
 */
@Composable
private fun ArmedCore(
    entry: Entry,
    progress: Animatable<Float, *>,
    scale: Float,
    style: AppThemeStyle,
    coreSize: androidx.compose.ui.unit.Dp,
    onConfirm: (CveMeta) -> Unit,
) {
    val p = progress.value
    val readyToGo = p >= 0.999f

    val appear by animateFloatAsState(
        targetValue = 1f,
        animationSpec = MotionSpring.of(style),
        label = "confirmAppear",
    )
    val pressSrc = remember { MutableInteractionSource() }
    val pressed by pressSrc.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 950f),
        label = "pressScale",
    )

    Box(Modifier.size(coreSize), contentAlignment = Alignment.Center) {
        // 进度环：从正上方开始顺时针填充
        Canvas(Modifier.fillMaxSize()) {
            val rr = size.minDimension / 2f - 2.dp.toPx()
            drawCircle(
                Color.White.copy(alpha = 0.22f),
                radius = rr,
                center = center,
                style = Stroke(3.dp.toPx()),
            )
            drawArc(
                color = GREEN,
                startAngle = -90f,
                sweepAngle = 360f * p,
                useCenter = false,
                topLeft = Offset(center.x - rr, center.y - rr),
                size = Size(rr * 2, rr * 2),
                style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
            )
        }

        Box(
            Modifier
                .size(coreSize - 12.dp)
                .graphicsLayer {
                    val s = appear * pressScale
                    scaleX = s
                    scaleY = s
                }
                .clip(CircleShape)
                .background(if (readyToGo) GREEN else GREEN.copy(alpha = 0.42f))
                .border(
                    1.dp,
                    Color.White.copy(alpha = if (readyToGo) 0.85f else 0.35f),
                    CircleShape,
                )
                .clickable(
                    enabled = readyToGo,
                    interactionSource = pressSrc,
                    indication = null,
                ) { onConfirm(entry.meta) },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (readyToGo) "确定" else "${(p * 100).roundToInt()}%",
                    color = Color.White,
                    fontSize = if (readyToGo) (17f * scale).sp else (14f * scale).sp,
                    fontWeight = FontWeight.Black,
                )
                if (readyToGo) {
                    Text(
                        shortCode(entry.meta),
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = (8.5f * scale).sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/* ---------------- 中心核心 ---------------- */

@Composable
private fun CompassCore(
    kernelRelease: String,
    readyCount: Int,
    scale: Float,
    c: ArbColors,
    modifier: Modifier = Modifier,
) {
    // 没有可用链时用中性灰：绿色只代表「真的可用」
    val coreColor = if (readyCount > 0) GREEN else c.sub
    val coreSize = (96f * scale).dp

    Box(
        modifier
            .size(coreSize)
            .clip(CircleShape)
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
        Box(
            Modifier
                .size(coreSize * 0.77f)
                .clip(CircleShape)
                .border(1.dp, coreColor.copy(alpha = 0.22f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (readyCount > 0) "$readyCount" else "—",
                    color = coreColor,
                    fontSize = (28f * scale).sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    "可用链",
                    color = c.sub,
                    fontSize = (9f * scale).sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    kernelRelease.take(14),
                    color = c.sub.copy(alpha = 0.7f),
                    fontSize = (6.5f * scale).sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}

/* ---------------- 详情卡 ---------------- */

@Composable
private fun ChainDetail(
    meta: CveMeta,
    note: String,
    state: ChainState,
    c: ArbColors,
    onExecute: () -> Unit,
) {
    val color = stateColor(state, c)
    val executable = state == ChainState.Ready

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                if (meta.id.startsWith("dedicated:")) meta.title else meta.id,
                color = c.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                "${meta.title} · ${meta.kernelRange}",
                color = c.sub,
                fontSize = 11.sp,
                fontFamily = KernelFont,
                maxLines = 2,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                state.label,
                color = color,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
        if (note.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                note,
                color = c.sub.copy(alpha = 0.85f),
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
        ArbButton(
            if (executable) "执行提权 →" else state.label,
            if (executable) GREEN else c.sub,
            Modifier.fillMaxWidth().height(46.dp),
        ) {
            if (executable) onExecute()
        }
    }
}

/* ---------------- 轨道数学 ---------------- */

/** 起始角：按数量均分整圆，从正上方（-90°）开始。 */
private fun baseAngleOf(index: Int, count: Int): Float {
    if (count <= 0) return 0f
    return (index.toFloat() / count) * 2f * PI.toFloat() - PI.toFloat() / 2f
}

/** 同圈节点的速度微调系数（约 ±6%），黄金比例散开。 */
private fun jitterOf(index: Int): Float {
    val f = (index * 0.618f) % 1f
    return (f - 0.5f) * 0.12f
}

/** 同圈节点的半径错开系数（-1..1）。 */
private fun radiusOffsetOf(index: Int): Float {
    val f = (index * 0.618f) % 1f
    return (f - 0.5f) * 2f
}
