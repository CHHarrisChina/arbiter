package com.Harris.DSH.Arbiter

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.max

/**
 * 壁纸模块（独立于主题）。
 *
 * 壁纸 = 背景，主题 = UI 元件风格。二者解耦：
 *  - 主题带「默认壁纸」，用户可覆盖成任意图。
 *  - 切换主题不影响用户自定义壁纸，反之亦然。
 *
 * LocalWallpaper 为 null 表示「使用主题默认背景」（程序化渐变）。
 */
val LocalWallpaper = compositionLocalOf<ImageBitmap?> { null }

/** 内置壁纸清单（壁纸选择器展示用）。 */
data class BuiltinWallpaper(val id: String, val label: String, val asset: String)

val BUILTIN_WALLPAPERS = listOf(
    BuiltinWallpaper("liquid-b", "青蓝流体", "wallpaper/wallpaper-liquid-B.webp"),
    BuiltinWallpaper("liquid-a", "深蓝流体", "wallpaper/wallpaper-liquid-A.webp"),
    BuiltinWallpaper("liquid-c", "深蓝网格", "wallpaper/wallpaper-liquid-C.webp"),
)

/** 从 assets 加载内置壁纸位图。 */
fun loadBuiltinWallpaper(context: Context, asset: String): ImageBitmap? {
    return try {
        context.assets.open(asset).use { stream ->
            BitmapFactory.decodeStream(stream)?.asImageBitmap()
        }
    } catch (_: Exception) {
        null
    }
}

/**
 * 以 centerCrop 方式把壁纸铺满整个绘制区域。
 * 壁纸保持宽高比，超出部分裁掉，不留白边。
 */
fun DrawScope.drawWallpaperCover(bmp: ImageBitmap, width: Float, height: Float) {
    val scale = max(width / bmp.width, height / bmp.height)
    val dw = bmp.width * scale
    val dh = bmp.height * scale
    val dx = (width - dw) / 2f
    val dy = (height - dh) / 2f
    drawImage(
        image = bmp,
        dstOffset = IntOffset(dx.toInt(), dy.toInt()),
        dstSize = IntSize(dw.toInt(), dh.toInt()),
    )
}
