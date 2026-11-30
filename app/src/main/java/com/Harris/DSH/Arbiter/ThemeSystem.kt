package com.Harris.DSH.Arbiter

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.EdgeLightSource
import top.yukonga.miuix.kmp.material.GlassColorBlendMode
import top.yukonga.miuix.kmp.material.GlassColorLayer
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterial
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.rememberTiltLightState
import com.kyant.backdrop.Backdrop as KyantBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

/**
 * 主题风格。
 *
 * 三种风格对应三套完全不同的视觉范式，后续主题商店按此字段对单个风格做
 * 针对化的模块适配：
 *  - Minimal      极简（Miuix，明亮纯色 + 玻璃）
 *  - LiquidGlass  液态玻璃（Kyant0 backdrop，透明折射）
 *  - Paper        纸张拟物（纯 Compose，纸色 + 阴影 + 层叠）
 */
enum class AppThemeStyle(val label: String, val desc: String) {
    Minimal("极简", "明亮纯色 · 小米风格"),
    LiquidGlass("液态玻璃", "透明折射 · iOS 风格"),
    Paper("纸张拟物", "纸色纹理 · 卡片层叠"),
}

/** 当前主题风格，App 顶层提供，组件内部读取。 */
val LocalThemeStyle = compositionLocalOf { AppThemeStyle.Minimal }

/**
 * 液态玻璃主题专用的 Kyant0 背景采样层。
 * App 顶层在液态玻璃主题下提供，卡片表面据此绘制真实折射。
 */
val LocalKyantBackdrop = compositionLocalOf<KyantBackdrop?> { null }

/**
 * 液态玻璃主题的底栏材质。
 *
 * 官方 puredThinGlass 的模糊半径是 20dp，会把壁纸纹理糊成一片，
 * 底栏看起来像「一层薄雾」，和卡片（Kyant0 低模糊 + 折射）质感对不上。
 * 这里改成低模糊（保留纹理）+ 淡白提亮（保证边界存在感），和卡片观感统一。
 */
object BarGlass {
    val Light: GlassMaterial = GlassMaterial(
        blurRadius = 6.dp,
        first = GlassColorLayer(Color(0x0CFFFFFF), GlassColorBlendMode.PlusLighter),
        second = GlassColorLayer(Color(0x2EFFFFFF), GlassColorBlendMode.SoftLight),
        third = null,
    )

    val Dark: GlassMaterial = GlassMaterial(
        blurRadius = 6.dp,
        first = GlassColorLayer(Color(0x0AFFFFFF), GlassColorBlendMode.PlusLighter),
        second = GlassColorLayer(Color(0x14FFFFFF), GlassColorBlendMode.SoftLight),
        third = null,
    )

    fun forTheme(isDark: Boolean): GlassMaterial = if (isDark) Dark else Light
}

/* ---------------- 颜色：三套主题 ---------------- */

/**
 * 极简主题（复用现有配色）：青绿强调色，明亮浅底 / 深色蓝黑底。
 */
private fun minimalColors(isDark: Boolean): ArbColors = arbColors(isDark)

/**
 * 液态玻璃主题：青蓝强调色，背景更冷、更深，衬托玻璃的折射与彩边。
 */
private fun glassColors(isDark: Boolean): ArbColors = if (isDark) {
    ArbColors(true, Color(0xFFEAF2FB), Color(0xFF8FA6C0),
        Color(0x66101A28), Color(0xFF0E1A2E), Color(0xFF080D17), Color(0xFF5BC8FF))
} else {
    ArbColors(false, Color(0xFF14202E), Color(0xFF5E7188),
        Color(0xCCFFFFFF), Color(0xFFF0F6FC), Color(0xFFEAF1F8), Color(0xFF0E86D8))
}

/**
 * 纸张拟物主题：暖纸色底、暖橙强调色、深棕黑文字，卡片纯白带阴影。
 */
private fun paperColors(isDark: Boolean): ArbColors = if (isDark) {
    ArbColors(true, Color(0xFFE8E0D2), Color(0xFF9C8F7C),
        Color(0x66000000), Color(0xFF2A241E), Color(0xFF1E1A15), Color(0xFFD98E32))
} else {
    ArbColors(false, Color(0xFF3A3228), Color(0xFF8A7D6A),
        Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFFF2ECE0), Color(0xFFB8791F))
}

/** 按主题 + 深浅色取颜色。 */
@Composable
fun themeColors(style: AppThemeStyle, isDark: Boolean): ArbColors = when (style) {
    AppThemeStyle.Minimal -> minimalColors(isDark)
    AppThemeStyle.LiquidGlass -> glassColors(isDark)
    AppThemeStyle.Paper -> paperColors(isDark)
}

/** 品牌强调色（按钮 / 高亮 / 选中态）。 */
@Composable
fun themeAccent(style: AppThemeStyle, isDark: Boolean): Color = when (style) {
    AppThemeStyle.Minimal -> if (isDark) ACCENT_DARK else ACCENT_LIGHT
    AppThemeStyle.LiquidGlass -> if (isDark) Color(0xFF5BC8FF) else Color(0xFF0E86D8)
    AppThemeStyle.Paper -> if (isDark) Color(0xFFD98E32) else Color(0xFFB8791F)
}

/* ---------------- 表面渲染：三套主题 ---------------- */

/**
 * 卡片表面：按主题分发。
 *
 *  - Paper        纯色卡片（clip + 背景 + 柔和阴影），无玻璃。
 *  - Minimal      Miuix glassPanel（低模糊、克制）。
 *  - LiquidGlass  Kyant0 drawBackdrop（vibrancy + 轻模糊 + lens 折射，真实折射感）。
 *
 * 组件（ArbCard / CollapsibleCard 等）统一走这里，切换主题即切换表面。
 */
@Composable
fun ThemeSurface(
    style: AppThemeStyle,
    backdrop: Backdrop,
    c: ArbColors,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    when (style) {
        AppThemeStyle.Paper -> {
            Box(
                modifier
                    .shadow(
                        elevation = 6.dp,
                        shape = shape,
                        ambientColor = Color(0x22000000),
                        spotColor = Color(0x33000000),
                    )
                    .clip(shape)
                    .background(c.cardSolid),
            ) { content() }
        }

        AppThemeStyle.LiquidGlass -> {
            val kyant = LocalKyantBackdrop.current
            if (kyant != null) {
                // 真实折射：先提亮饱和，再轻模糊（保持透明），最后 lens 弯折边缘。
                // onDrawSurface 叠一层极淡白，避免玻璃区域比背景暗。
                Box(
                    modifier.drawBackdrop(
                        backdrop = kyant,
                        shape = { shape },
                        effects = {
                            vibrancy()
                            blur(3.dp.toPx())
                            lens(16.dp.toPx(), 32.dp.toPx())
                        },
                        onDrawSurface = {
                            drawRect(Color.White.copy(alpha = if (c.isDark) 0.03f else 0.10f))
                        },
                    ),
                ) { content() }
            } else {
                MiuixGlassSurface(backdrop, c, shape, modifier) { content() }
            }
        }

        AppThemeStyle.Minimal -> {
            MiuixGlassSurface(backdrop, c, shape, modifier) { content() }
        }
    }
}

/** Miuix 玻璃表面（极简主题使用）。 */
@Composable
private fun MiuixGlassSurface(
    backdrop: Backdrop,
    c: ArbColors,
    shape: RoundedCornerShape,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val edgeStroke = remember(c.isDark) { GlassEdgeStrokes.forTheme(c.isDark) }
    val flowLight by rememberTiltLightState(
        base = EdgeLightSource(0.5f, 0.5f, 0.55f, intensity = 0.5f),
        sensitivity = 0.15f,
    )
    Box(
        modifier
            .clip(shape)
            .glassPanel(
                backdrop = backdrop,
                shape = GlassShape(24.dp),
                style = AppGlassStyle,
                material = AppGlass.forTheme(c.isDark),
                stroke = { edgeStroke.copy(primary = flowLight) },
                shadow = null,
                shading = true,
                fallback = Modifier.clip(shape),
            ),
    ) { content() }
}
