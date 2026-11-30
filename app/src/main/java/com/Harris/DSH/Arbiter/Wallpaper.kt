package com.Harris.DSH.Arbiter

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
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
 */
val LocalWallpaper = compositionLocalOf<ImageBitmap?> { null }

/** 用户当前选择的壁纸。 */
sealed interface WallpaperChoice {
    /** 跟随主题默认（液态玻璃=纹理壁纸，其余=程序化渐变）。 */
    data object ThemeDefault : WallpaperChoice

    /** 选中的内置壁纸。 */
    data class Builtin(val id: String) : WallpaperChoice

    /** 从相册/文件选择的图片。 */
    data class Custom(val bitmap: ImageBitmap) : WallpaperChoice
}

/** 壁纸色系：决定它适合浅色还是深色模式。 */
enum class WallpaperTone(val label: String) {
    Light("浅色系"),
    Dark("深色系"),
}

/** 内置壁纸清单（壁纸选择器展示用）。 */
data class BuiltinWallpaper(
    val id: String,
    val label: String,
    val asset: String,
    val thumb: String,
    val tone: WallpaperTone,
)

val BUILTIN_WALLPAPERS = listOf(
    BuiltinWallpaper(
        "liquid-light", "冷白", "wallpaper/wallpaper-liquid-light.webp",
        "wallpaper/thumbs/liquid-light.webp", WallpaperTone.Light,
    ),
    BuiltinWallpaper(
        "warm-light", "暖白", "wallpaper/wallpaper-warm-light.webp",
        "wallpaper/thumbs/warm-light.webp", WallpaperTone.Light,
    ),
    BuiltinWallpaper(
        "liquid-b", "青蓝流体", "wallpaper/wallpaper-liquid-B.webp",
        "wallpaper/thumbs/liquid-b.webp", WallpaperTone.Dark,
    ),
    BuiltinWallpaper(
        "liquid-a", "深蓝流体", "wallpaper/wallpaper-liquid-A.webp",
        "wallpaper/thumbs/liquid-a.webp", WallpaperTone.Dark,
    ),
    BuiltinWallpaper(
        "liquid-c", "深蓝网格", "wallpaper/wallpaper-liquid-C.webp",
        "wallpaper/thumbs/liquid-c.webp", WallpaperTone.Dark,
    ),
)

/** 按色系筛选壁纸。 */
fun wallpapersByTone(tone: WallpaperTone): List<BuiltinWallpaper> =
    BUILTIN_WALLPAPERS.filter { it.tone == tone }

/** 按 id 查内置壁纸。 */
fun builtinWallpaperById(id: String): BuiltinWallpaper? =
    BUILTIN_WALLPAPERS.firstOrNull { it.id == id }

/** 各主题的默认壁纸资源（null 表示用程序化渐变）。 */
fun themeDefaultWallpaperAsset(style: AppThemeStyle, isDark: Boolean): String? = when (style) {
    AppThemeStyle.LiquidGlass ->
        if (isDark) "wallpaper/wallpaper-liquid-B.webp"
        else "wallpaper/wallpaper-liquid-light.webp"
    else -> null
}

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
 * 从相册 Uri 加载壁纸。
 *
 * 壁纸通常是大图（4000×3000 起），直接解码容易 OOM，
 * 这里按目标宽度做一次 2 的幂采样降级。
 */
fun loadWallpaperFromUri(context: Context, uri: Uri, targetWidth: Int = 1440): ImageBitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > targetWidth * 2) sample *= 2

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null
        bmp.asImageBitmap()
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
