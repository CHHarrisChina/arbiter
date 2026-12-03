package com.Harris.DSH.Arbiter

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.dp

/**
 * 三主题动效语言。
 *
 * ## 为什么必须分开定义
 *
 * 三套主题不只是换颜色，它们的**物理感完全不同**：
 *
 * | 主题 | 隐喻 | 动效性格 |
 * |---|---|---|
 * | **Minimal**（MIUI 风格） | 系统 UI，克制高效 | 短促、干脆、几乎无回弹 |
 * | **LiquidGlass** | 流动的玻璃、有粘性 | 舒展、跟随、弹性回弹 |
 * | **Paper** | 实体纸张、有重量 | 利落、单向减速、像被抽出来 |
 *
 * 如果三者共用一套 200ms / FastOutSlowIn，那么换成玻璃或纸张主题时，
 * 卡片会「滑得太生硬」或「弹得不配重」，视觉上和材质完全割裂。
 *
 * ## 怎么用
 *
 * ```kotlin
 * val motion = LocalMotion.current
 * AnimatedVisibility(
 *     visible = show,
 *     enter = motion.dialogEnter(),
 *     exit = motion.dialogExit(),
 * ) { ... }
 * ```
 */
data class MotionSpec(
    /** 微交互：按压缩放、开关切换。 */
    val shortMs: Int,
    /** 常规：卡片展开、选项切换。 */
    val mediumMs: Int,
    /** 大动作：弹窗进出、页面切换。 */
    val longMs: Int,

    /** 进入缓动。 */
    val enterEasing: Easing,
    /** 退出缓动（通常比进入更快、更直接）。 */
    val exitEasing: Easing,

    /** 进入时的起始缩放。 */
    val enterScaleFrom: Float,
    /** 进入时的起始垂直位移（dp）。 */
    val enterSlideDp: Float,

    /** 遮罩淡入时长。 */
    val scrimMs: Int,

    /** 弹窗是否需要模糊扩散（玻璃主题专用）。 */
    val dialogBlur: Boolean,
    /** 弹窗是否有阴影加深（纸质主题专用）。 */
    val dialogShadowLift: Boolean,
)

/** 当前动效规范，App 顶层按主题提供。 */
val LocalMotion = androidx.compose.runtime.compositionLocalOf { MotionSpecs.minimal }

object MotionSpecs {

    /**
     * 极简 / MIUI 风格。
     *
     * 参考 Miuix 的节奏：进入 180ms、退出 120ms，位移为主、缩放很轻（0.96→1）。
     * 用 FastOutSlowIn 保证「起手快、收尾稳」，但不加弹跳——系统 UI 不该抢注意力。
     */
    val minimal = MotionSpec(
        shortMs = 110,
        mediumMs = 180,
        longMs = 260,
        enterEasing = FastOutSlowInEasing,
        exitEasing = FastOutLinearInEasing,
        enterScaleFrom = 0.96f,
        enterSlideDp = 12f,
        scrimMs = 160,
        dialogBlur = false,
        dialogShadowLift = false,
    )

    /**
     * 液态玻璃。
     *
     * 玻璃是「有粘性、会跟随」的材质，所以：时长更长（320~480ms）、
     * 用低阻尼 spring 产生轻微回弹、进入时带模糊扩散，模拟折射需要时间聚焦。
     */
    val liquidGlass = MotionSpec(
        shortMs = 160,
        mediumMs = 320,
        longMs = 480,
        enterEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f),   // 强 ease-out，尾巴长
        exitEasing = CubicBezierEasing(0.4f, 0.0f, 0.8f, 0.6f),
        enterScaleFrom = 0.90f,
        enterSlideDp = 20f,
        scrimMs = 260,
        dialogBlur = true,
        dialogShadowLift = false,
    )

    /**
     * 纸张拟物。
     *
     * 纸没有弹性，但**有重量**：所以用单向减速（LinearOutSlowIn），绝不 overshoot；
     * 进入时从下方「抽」出来，同时阴影加深，制造被拿起来的实体感。
     */
    val paper = MotionSpec(
        shortMs = 100,
        mediumMs = 200,
        longMs = 300,
        enterEasing = LinearOutSlowInEasing,
        exitEasing = FastOutLinearInEasing,
        enterScaleFrom = 1.0f,          // 纸不缩放，只做位移
        enterSlideDp = 28f,             // 位移更大，强调"抽出"
        scrimMs = 200,
        dialogBlur = false,
        dialogShadowLift = true,
    )

    fun of(style: AppThemeStyle): MotionSpec = when (style) {
        AppThemeStyle.Minimal -> minimal
        AppThemeStyle.LiquidGlass -> liquidGlass
        AppThemeStyle.Paper -> paper
    }
}

/**
 * 三主题共用的 spring 参数。
 *
 * 玻璃主题用低阻尼（有回弹），其余用临界阻尼（不回弹）。
 * 之所以单独抽出来，是因为 `spring()` 的参数不能跨主题共用同一个常量。
 */
object MotionSpring {
    /** 无回弹（极简 / 纸张）。 */
    fun stiff(style: AppThemeStyle) = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = when (style) {
            AppThemeStyle.Paper -> Spring.StiffnessMediumLow     // 纸更慢、更稳
            else -> Spring.StiffnessMedium
        },
    )

    /** 有轻微回弹（玻璃）。 */
    fun bouncy() = spring<Float>(
        dampingRatio = 0.72f,          // < 1 才有回弹，0.72 是「刚好能察觉」的量
        stiffness = Spring.StiffnessMediumLow,
    )

    fun of(style: AppThemeStyle) =
        if (style == AppThemeStyle.LiquidGlass) bouncy() else stiff(style)
}

/** 按主题取动效规范。 */
@androidx.compose.runtime.Composable
fun currentMotion(): MotionSpec = MotionSpecs.of(LocalThemeStyle.current)

// ============================================================================
// 规范 → 实际过渡构造器
// ============================================================================
//
// 这一层是「动效语言」和「Compose 动画系统」之间的桥。
// 没有它，MotionSpec 只是一堆常量，各处只能继续手写 tween(200, FastOutSlowIn)，
// 于是三主题的差异就消失了。
//
// 所有构造器都只读 MotionSpec 的字段，不引入新的魔法数字。


/**
 * 弹窗进出。
 *
 * 三主题差异最明显的地方：
 *  - 极简：轻缩放 + 短位移，克制
 *  - 玻璃：深缩放（0.90）+ 长位移 + 长尾缓动，像从玻璃里浮出来
 *  - 纸张：**不缩放**、大位移（28dp），像从下面抽出来
 */
fun MotionSpec.dialogEnter(): EnterTransition =
    fadeIn(tween(mediumMs, easing = enterEasing)) +
        scaleIn(tween(longMs, easing = enterEasing), initialScale = enterScaleFrom) +
        slideInVertically(tween(longMs, easing = enterEasing)) { it / 8 + (enterSlideDp * 3).toInt() }

fun MotionSpec.dialogExit(): ExitTransition =
    fadeOut(tween(shortMs, easing = exitEasing)) +
        scaleOut(tween(shortMs, easing = exitEasing), targetScale = 0.98f) +
        slideOutVertically(tween(shortMs, easing = exitEasing)) { it / 10 }

/** 页面切换（整页滑入）。 */
fun MotionSpec.pageEnter(): EnterTransition =
    fadeIn(tween(longMs, easing = enterEasing)) +
        slideInVertically(tween(longMs, easing = enterEasing)) { it / 12 }

fun MotionSpec.pageExit(): ExitTransition =
    fadeOut(tween(mediumMs, easing = exitEasing)) +
        slideOutVertically(tween(mediumMs, easing = exitEasing)) { -it / 16 }

/** 卡片 / 选项展开（高度动画 + 淡入）。 */
fun MotionSpec.expandEnter(): EnterTransition =
    expandVertically(tween(mediumMs, easing = enterEasing)) +
        fadeIn(tween(mediumMs, easing = enterEasing))

fun MotionSpec.expandExit(): ExitTransition =
    shrinkVertically(tween(shortMs, easing = exitEasing)) +
        fadeOut(tween(shortMs, easing = exitEasing))

/**
 * 列表项交错进入。
 *
 * 玻璃主题的位移和时长都更大，交错感更强；纸张只做极短位移，
 * 因为纸上的东西「本来就在那里」，不该飞来飞去。
 */
fun MotionSpec.itemEnter(index: Int): EnterTransition {
    val stagger = when (enterSlideDp) {
        in 24f..Float.MAX_VALUE -> 40      // 纸张：慢一点、间隔大
        in 16f..23.9f -> 30                // 玻璃
        else -> 18                         // 极简：几乎不交错
    }
    val delay = (index.coerceAtMost(8)) * stagger
    return fadeIn(tween(mediumMs, delayMillis = delay, easing = enterEasing)) +
        slideInVertically(tween(mediumMs, delayMillis = delay, easing = enterEasing)) {
            (enterSlideDp * 2).toInt()
        }
}

/** 状态切换（开关、选中态）。用 spring，玻璃有回弹、其余不回弹。 */
@androidx.compose.runtime.Composable
fun currentSpring(): androidx.compose.animation.core.SpringSpec<Float> =
    MotionSpring.of(LocalThemeStyle.current)

/** 三主题下弹窗圆角的差异（纸更方，玻璃更圆）。 */
fun dialogCornerRadius(style: AppThemeStyle) = when (style) {
    AppThemeStyle.Minimal -> 24.dp
    AppThemeStyle.LiquidGlass -> 28.dp
    AppThemeStyle.Paper -> 16.dp
}
