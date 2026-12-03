package com.Harris.DSH.Arbiter

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import top.yukonga.miuix.kmp.blur.Backdrop

/**
 * 三主题统一弹窗容器。
 *
 * ## 解决的问题
 *
 * 之前 [ExploitFailDialog] 直接用 `c.cardSolid` 铺纯色背景 + 固定黑色遮罩，于是：
 *  - **液态玻璃**主题下，弹窗是一块死白方块，和周围流动的玻璃卡片完全割裂；
 *  - **纸质**主题下，没有阴影抬升，看不出是「压在桌面上的一张纸」；
 *  - 三种主题共用同一套出现方式（直接显示、无动画），切主题时弹窗毫无变化。
 *
 * 这里统一收口：材质走 [ThemeSurface]，节奏走 [MotionSpecs]，圆角走 [dialogCornerRadius]。
 * 于是**同一个弹窗在三种主题下自动呈现三种质感 + 三种节奏**，不用每个弹窗各写一遍。
 *
 * ## 三主题的差异
 *
 * | 主题 | 材质（ThemeSurface） | 动效 |
 * |---|---|---|
 * | Minimal | Miuix 玻璃面板 | 上滑 12dp + 缩放 0.96→1，260ms |
 * | LiquidGlass | Kyant 真实折射 | 上滑 20dp + 缩放 0.90→1，480ms 长尾 |
 * | Paper | 纯色 + 阴影 | 上滑 28dp，**不缩放**，300ms 单向减速 |
 *
 * @param backdrop 由调用方传入（与 ArbCard 一致），玻璃主题下用它采样背景
 */
@Composable
fun ThemeDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    backdrop: Backdrop,
    c: ArbColors,
    modifier: Modifier = Modifier,
    /** 点遮罩是否可关闭。 */
    dismissOnScrim: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = LocalThemeStyle.current
    val motion = MotionSpecs.of(style)

    // 0 → 1 进度，统一驱动遮罩透明度、位移、缩放
    val progress = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            progress.animateTo(1f, tween(motion.longMs, easing = motion.enterEasing))
        } else {
            progress.animateTo(0f, tween(motion.longMs * 2 / 3, easing = motion.exitEasing))
        }
    }

    // 完全关闭后不渲染，避免透明层继续拦截触摸
    if (!visible && progress.value <= 0.001f) return

    val p = progress.value

    // 遮罩颜色/浓度按主题区分：玻璃要浅一点（自身会透），纸张要能看见"桌面"
    val scrimBase = if (style == AppThemeStyle.LiquidGlass) Color(0xFF05080F) else Color.Black
    val scrimMax = when (style) {
        AppThemeStyle.Minimal -> 0.42f
        AppThemeStyle.LiquidGlass -> 0.34f
        AppThemeStyle.Paper -> 0.30f
    }

    val shape = RoundedCornerShape(dialogCornerRadius(style))

    Box(
        Modifier
            .fillMaxSize()
            .background(scrimBase.copy(alpha = scrimMax * p))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { if (dismissOnScrim) onDismiss() },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .graphicsLayer {
                    alpha = p
                    val s = lerp(motion.enterScaleFrom, 1f, p)
                    scaleX = s
                    scaleY = s
                    translationY = lerp(motion.enterSlideDp.dp.toPx(), 0f, p)
                }
                .padding(horizontal = 34.dp)
                .then(modifier)
                // 吃掉内部点击，否则会穿透到遮罩触发 dismiss
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { },
        ) {
            ThemeSurface(style, backdrop, c, shape) {
                Column(
                    Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                    content = content,
                )
            }
        }
    }
}

/**
 * 轻量浮层：不做遮罩、不抢焦点，适合 toast / 提示条。
 *
 * 与 [ThemeDialog] 共用动效规范，但只有淡入淡出，避免小提示也做大幅位移。
 */
@Composable
fun ThemeOverlay(
    visible: Boolean,
    content: @Composable () -> Unit,
) {
    val motion = currentMotion()
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (visible) motion.mediumMs else motion.shortMs,
            easing = if (visible) motion.enterEasing else motion.exitEasing,
        ),
        label = "ThemeOverlayAlpha",
    )

    if (alpha <= 0.001f && !visible) return
    Box(Modifier.alpha(alpha)) { content() }
}
