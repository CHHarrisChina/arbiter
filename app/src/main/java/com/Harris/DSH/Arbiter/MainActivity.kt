package com.Harris.DSH.Arbiter

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop as rememberKyantLayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop as kyantLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.glass.EditSubtitle
import top.yukonga.miuix.kmp.icon.glass.HomeOutline
import top.yukonga.miuix.kmp.icon.glass.SettingsOutline
import top.yukonga.miuix.kmp.icon.glass.Theme
import top.yukonga.miuix.kmp.material.GlassColorBlendMode
import top.yukonga.miuix.kmp.material.GlassColorLayer
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassMaterial
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassStyle
import top.yukonga.miuix.kmp.material.GlassStyles
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.EdgeLightSource
import top.yukonga.miuix.kmp.material.rememberTiltLightState
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import java.io.File

/* ---------------- 常量 ---------------- */

val ACCENT_LIGHT = Color(0xFF00A98F)
val ACCENT_DARK = Color(0xFF5EEAD4)
val ACCENT2 = Color(0xFF7C4DFF)
val RED = Color(0xFFE5524F)
val WARN = Color(0xFFD08A00)
val BLUE = Color(0xFF2F7CF6)

private val BG_DEEP = Color(0xFF070B14)

/** 按内容给输出行分级（用于彩色日志） */
fun classifyLine(line: String): LogKind {
    val l = line.lowercase()
    return when {
        l.contains("permission denial") || l.contains("denied")
            || l.contains("error") || l.contains("failed")
            || l.contains("not found") || l.contains("exception")
            || l.contains("cannot") || l.contains("no such file") -> LogKind.Err
        l.contains("warning") || l.contains("warn:") -> LogKind.Warn
        else -> LogKind.Ok
    }
}

/** 终端快捷命令（常用 ADB / shell 命令） */
val QuickCommands = listOf(
    "id", "uname -r", "pm list packages -3", "dumpsys battery",
    "logcat -d -t 200", "getprop ro.build.version.release",
    "settings list secure", "df -h", "top -n 1 -b | head -20",
)

/** Shizuku 权限请求码 */
/** 主题商店 / 主题包入口：功能未上线，预览版隐藏；正式调试时改 true */
private const val SHOW_THEME_STORE: Boolean = false

private const val SHIZUKU_PERM_REQUEST = 1001

/* ---------------- 两套文字系统 ----------------
 * 内核字体：等宽 ASCII（数字/字母/符号），不含中文，用于显示内核版本号。
 * 终端字体：等宽全字符（英文 + 中文 + 符号，输入法级字库），用于终端日志与输入。
 */
val KernelFont = FontFamily.Monospace
val TerminalFont = FontFamily(
    Font(R.font.sarasa_mono_sc_regular, FontWeight.Normal),
    Font(R.font.sarasa_mono_sc_bold, FontWeight.Bold),
)

/* ---------------- 数据模型 ---------------- */

enum class ThemeMode(val label: String) {
    Light("浅色"), Dark("深色"), System("跟随系统")
}

/* ---------------- 日志 ---------------- */

enum class LogKind { Info, Cmd, Ok, Warn, Err }

data class LogEntry(val text: String, val kind: LogKind)

/* ---------------- 玻璃材质（极低 tint，接近原生纯透明） ---------------- */

/**
 * 官方 puredThinGlass 浅色材质带两层白色（0x99FFFFFF SoftLight + 0x66FFFFFF HardLight），
 * 叠在浅色背景上就会整体发白。这里自定义成近乎无色的材质：
 * 只保留极淡的压暗层和一层几乎看不见的白，让玻璃主要靠「模糊 + 边缘光」体现。
 */
/* ---------------- 玻璃光学样式（tint 归零，纯透明） ---------------- */

/**
 * 官方 style 的 inner.tint = Color(0.9,0.9,0.9) + tintStrength = 1.0，
 * 这是玻璃体本身染上灰白的根源（material 只管颜色层，管不到它）。
 * 这里把 tint 强度、colorMix、blend 提亮全部归零，只保留折射/反射/边缘光，
 * 玻璃才会真正透出背景色。
 */
val AppGlassStyle: GlassStyle by lazy {
    val base = GlassStyles.CommonMediumRegularHighLight
    base.copy(
        blend = base.blend.copy(
            amount = 0.0f,
            saturation = 1.0f,
            brightness = 0.10f,   // 提亮玻璃色
        ),
        inner = base.inner.copy(
            tint = Color.Transparent,
            tintStrength = 0.0f,
            colorWhite = 0.0f,
            colorMix = 0.0f,
        ),
        // 背景层：饱和度为 0 会变灰 → 设 1 保色；unShade=1 会折叠成 tint（tint 透明就变黑）→ 必须 0；
        // 提亮用 brightness 而不是 unShade。
        background = base.background.copy(
            saturation = 1.0f,
            brightness = 0.16f,   // 背景层再提亮，避免灰暗
            unShade = 0.0f,
        ),
        // 折射强（玻璃扭曲感）
        refract = base.refract.copy(ior = 7.0f),
        // 不模糊：参考实现是纯折射 + 高光，模糊会把背景平均成雾
        blur = base.blur.copy(small = 0f, big = 0f),
        // 边缘受光带加宽（折射带更宽）
        edge = base.edge.copy(width = 120f, thickness = 160f, reflectOffset = 850f),
        // 流光反射：从极低拉回到正常
        light = base.light.copy(intensity = 1.4f, oppositeIntensity = 0.8f),
        reflect = base.reflect.copy(lighten = 1.1f, strength = 1.0f),
    )
}

object AppGlass {
    /**
     * 柔光玻璃：模糊半径很小（10dp），背景轮廓仍可辨认，
     * 配合 shading 的折射才有「光滑玻璃」而不是「磨砂」。
     * 无颜色层（白色 0），透明由背景色决定。
     */
    val Light: GlassMaterial = GlassMaterial(
        blurRadius = 0.dp,
        first = GlassColorLayer(Color(0x00000000), GlassColorBlendMode.SrcOver),
        second = null,
        third = null,
    )

    val Dark: GlassMaterial = GlassMaterial(
        blurRadius = 0.dp,
        first = GlassColorLayer(Color(0x0A000000), GlassColorBlendMode.PlusDarker),
        second = null,
        third = null,
    )

    fun forTheme(isDark: Boolean): GlassMaterial = if (isDark) Dark else Light
}

/* ---------------- 背景绘制（视觉层与玻璃采样共用同一套） ---------------- */

/**
 * 绘制软件背景，按主题风格分发。
 *  - Minimal      淡蓝渐变（明亮简洁）
 *  - LiquidGlass  冷蓝渐变 + 更明显光斑（玻璃折射需要纹理起伏）
 *  - Paper        暖纸色，近纯色（纸张无玻璃，不需要折射纹理）
 */
fun DrawScope.drawAppBackground(style: AppThemeStyle, isDark: Boolean, width: Float, height: Float) {
    val brush = when (style) {
        AppThemeStyle.Minimal -> if (isDark) Brush.verticalGradient(
            0.0f to Color(0xFF0A1018), 0.18f to Color(0xFF16203A),
            0.45f to Color(0xFF221B38), 0.72f to Color(0xFF10282E), 1.0f to Color(0xFF0B121A),
        ) else Brush.verticalGradient(
            0.0f to Color(0xFFE4EBF5), 0.25f to Color(0xFFE1E9F4),
            0.5f to Color(0xFFE3E9F3), 0.75f to Color(0xFFE2E9F4), 1.0f to Color(0xFFE4EBF5),
        )
        AppThemeStyle.LiquidGlass -> if (isDark) Brush.verticalGradient(
            0.0f to Color(0xFF050A14), 0.30f to Color(0xFF0A1E38),
            0.60f to Color(0xFF0E2A44), 1.0f to Color(0xFF081220),
        ) else Brush.verticalGradient(
            0.0f to Color(0xFFDCE9F8), 0.35f to Color(0xFFC8DFF2),
            0.70f to Color(0xFFBBD4EE), 1.0f to Color(0xFFD3E3F5),
        )
        AppThemeStyle.Paper -> if (isDark) Brush.verticalGradient(
            0.0f to Color(0xFF211D18), 0.5f to Color(0xFF231F19), 1.0f to Color(0xFF1F1B16),
        ) else Brush.verticalGradient(
            0.0f to Color(0xFFF4EEE2), 0.5f to Color(0xFFF1EADC), 1.0f to Color(0xFFF3EDE0),
        )
    }
    drawRect(brush = brush, size = androidx.compose.ui.geometry.Size(width, height))

    // 光斑：液态玻璃最明显（衬托折射），极简次之，纸张最淡（近纯色）
    val spots = when (style) {
        AppThemeStyle.Paper -> listOf(
            floatArrayOf(0.5f, 0.4f, 0.55f) to (if (isDark) 0x10FFFFFF else 0x0E000000),
        )
        AppThemeStyle.LiquidGlass -> if (isDark) listOf(
            floatArrayOf(0.25f, 0.22f, 0.5f) to 0x2E3A6EFF,
            floatArrayOf(0.75f, 0.65f, 0.5f) to 0x2448A8E8,
            floatArrayOf(0.5f, 0.85f, 0.5f) to 0x1E2A5EC0,
        ) else listOf(
            floatArrayOf(0.25f, 0.25f, 0.5f) to 0x2EA8C8F0,
            floatArrayOf(0.72f, 0.60f, 0.5f) to 0x28C0E0F8,
            floatArrayOf(0.4f, 0.8f, 0.5f) to 0x2090C0E8,
        )
        AppThemeStyle.Minimal -> if (isDark) listOf(
            floatArrayOf(0.12f, 0.10f, 0.42f) to 0x26FFFFFF,
            floatArrayOf(0.82f, 0.28f, 0.35f) to 0x1EA0C8FF,
            floatArrayOf(0.30f, 0.55f, 0.45f) to 0x1E5080C0,
            floatArrayOf(0.70f, 0.78f, 0.38f) to 0x22FFFFFF,
            floatArrayOf(0.20f, 0.92f, 0.40f) to 0x1A38A0B0,
        ) else listOf(
            floatArrayOf(0.30f, 0.30f, 0.50f) to 0x14A8C4E8,
            floatArrayOf(0.72f, 0.62f, 0.45f) to 0x14C0D8F0,
            floatArrayOf(0.30f, 0.80f, 0.50f) to 0x12A8D0E8,
        )
    }
    for ((spec, colorInt) in spots) {
        val cx = width * spec[0]
        val cy = height * spec[1]
        val r = minOf(width, height) * spec[2]
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(colorInt), Color(0x00FFFFFF and colorInt)),
                center = androidx.compose.ui.geometry.Offset(cx, cy),
                radius = r,
            ),
            radius = r,
            center = androidx.compose.ui.geometry.Offset(cx, cy),
        )
    }
}

/* ---------------- 玻璃采样源 ---------------- */

/**
 * 软件自有的玻璃采样背景。
 *
 * 不采集屏幕内容（避免把相邻玻璃框/滚动内容串样进来），
 * 而是直接绘制软件自己的背景渐变作为玻璃的模糊来源。
 * 这样玻璃里看到的永远是干净的背景，不会出现白边和别人的圆角曲线。
 */
@Stable
class AppGlassBackdrop(
    private val style: AppThemeStyle,
    private val isDark: Boolean,
    private val screenWidth: Float,
    private val screenHeight: Float,
) : Backdrop {
    /** 需要坐标：让玻璃取到「背景在自己位置的那一块」，而不是每个卡片都从头画一遍 */
    override val isCoordinatesDependent: Boolean = true

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Float,
    ) {
        val pos = try {
            coordinates?.positionInWindow() ?: androidx.compose.ui.geometry.Offset.Zero
        } catch (_: Exception) {
            androidx.compose.ui.geometry.Offset.Zero
        }
        translate(-pos.x, -pos.y) {
            // 与视觉背景完全一致（渐变 + 光斑），卡片取到自己位置那一块
            drawAppBackground(style, isDark, screenWidth, screenHeight)
        }
    }
}

/* ---------------- 调色板 ---------------- */

data class ArbColors(
    val isDark: Boolean,
    val text: Color,
    val sub: Color,
    val cardFallback: Color,
    val cardSolid: Color,
    val bg: Color,
    val accent: Color,
)

fun arbColors(isDark: Boolean): ArbColors = if (isDark) {
    ArbColors(true, Color(0xFFE8EEFC), Color(0xFF93A1B8),
        Color(0x66101A28), Color(0xFF111B29), BG_DEEP, ACCENT_DARK)
} else {
    ArbColors(false, Color(0xFF161B26), Color(0xFF6B7587),
        Color(0xCCFFFFFF), Color(0xFFF3F7FD), Color(0xFFF7F8FA), ACCENT_LIGHT)
}

/* ---------------- Activity ---------------- */

class MainActivity : ComponentActivity() {

    /**
     * Shevery 原生权限（`PRIVILEGED_API`）的授权回调。
     * Shizuku 的 legacy 路径由 `addRequestPermissionResultListener` 处理。
     */
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == SHIZUKU_PERM_REQUEST) {
            ShizukuExecutor.invalidateCache()
            // 授权状态变了，路由器必须重新探测，否则 ADB 模式按钮还是灰的
            com.Harris.DSH.Arbiter.shell.ShellRouter.invalidate()
            if (ShizukuExecutor.hasPermission()) {
                runCatching { ShizukuExecutor.bind(this) }
            }
            // Shevery 授权后要重新拉一次 binder，否则 newProcess 仍然失败
            Thread {
                runCatching { com.hamondev.shevery.api.SheveryPrivilege.connectFast(this) }
            }.start()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 初始化 Shizuku 执行器（懒绑定需要 applicationContext）
        // 初始 Shizuku 执行器（懒绑定需要 applicationContext）
        runCatching { ShizukuExecutor.init(this) }
        // Shevery 的一次性执行器也需要 applicationContext：
        // 它靠 connectFast(ctx) 建立连接，没有 ctx 就直接调 execFast，
        // 结果是「binder 在线、已授权，但返回空」——
        // 探测永远失败，于是终端明明想用 Shevery，却回落到 Shizuku。
        runCatching { SheveryShellExecutor.init(this) }
        // 把 assets 里的通用 KO 一次性铺到私有沙盒（按 管理器 × KMI 分区）。
        // 必须在启动时做：用户打开「静态支持」列表就该看到沙盒里真实躺着哪些档，
        // 而不是等选了管理器、走到 prepareKo 才铺。
        Thread {
            runCatching { com.Harris.DSH.Arbiter.chainrunner.KoStore.seedAllGenericFromAssets(this) }
        }.start()
        // ShellRouter 需要 context 才能确认「包是否还装着」
        runCatching { com.Harris.DSH.Arbiter.shell.ShellRouter.init(this) }
        // 首次启动：把 assets 里的基线偏移表铺到 files/chains/<CVE>/<platform>/
        // 之后新增表只需丢文件进目录，UI 自动扫描显示，不用改代码
        Thread {
            runCatching {
                com.Harris.DSH.Arbiter.chainrunner.KernelTableStore.seedFromAssets(this)
            }
        }.start()
        // 初始化 Shevery 官方 API：binder 拉取放到后台线程——
        // 没授权时 Shevery binder 可能半死，主线程调用 connectFast 会阻塞导致灰屏。
        Thread {
            runCatching { com.hamondev.shevery.api.SheveryPrivilege.connectFast(this) }
        }.start()
        // 终端预热：加载 JNI + 预建 emulator，避免首次切到终端页时卡顿
        Thread {
            runCatching { TerminalHolder.warmUp() }
            runCatching { TerminalHolder.ensureEmulator() }
        }.start()
        // Shizuku 监听：放到后台线程注册，避免拖慢首帧
        Thread {
            runCatching {
                rikka.shizuku.Shizuku.addBinderReceivedListenerSticky {
                    runCatching {
                        if (ShizukuExecutor.hasPermission()) ShizukuExecutor.bind(this)
                    }
                }
                rikka.shizuku.Shizuku.addRequestPermissionResultListener { _, grantResult ->
                    if (grantResult == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        ShizukuExecutor.invalidateCache()
                        runCatching { ShizukuExecutor.bind(this) }
                    }
                }
            }
        }.start()

        // 高刷新率偏好：现代手机普遍 120Hz。
        // 用 preferredRefreshRate（兼容性最好）提示系统在动效期间保持高帧率；
        // Compose 动画本身已跟随屏幕刷新率，这里只是让系统不被省电策略压到 60Hz。
        runCatching {
            window.attributes = window.attributes.apply { preferredRefreshRate = 120f }
        }

        // 状态栏/导航栏完全透明，背景铺满，避免系统 scrim 形成分界线
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = androidx.activity.SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        // 关键：禁用系统给状态栏/导航栏自动加的对比度遮罩（那条横线）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        // 让内容真正铺到系统栏下方，避免状态栏边界出现分割
        window.setFlags(
            android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        )
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        setContent {
            DisposableEffect(Unit) {
                onDispose { runCatching { TerminalHolder.releaseAll() } }
            }
            var themeMode by remember { mutableStateOf(ThemeMode.Light) }
            var themeStyle by remember { mutableStateOf(AppThemeStyle.Minimal) }
            // 壁纸独立于主题：默认跟随主题，也可选内置或从相册自定义
            var wallpaperChoice by remember { mutableStateOf<WallpaperChoice>(WallpaperChoice.ThemeDefault) }
            var animationsOn by remember { mutableStateOf(true) }
            val sysDark = isSystemInDarkTheme()
            val isDark = when (themeMode) {
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
                ThemeMode.System -> sysDark
            }
            val accent = themeAccent(themeStyle, isDark)
            val scheme = if (isDark) darkColorScheme(primary = accent)
            else lightColorScheme(primary = accent)
            MiuixTheme(colors = scheme) {
                // 动效规范跟着主题走：三套主题的时长/缓动/缩放/位移全不同，
                // 子组件通过 currentMotion() 取，不再各自手写 tween(200, FastOutSlowIn)。
                CompositionLocalProvider(
                    LocalThemeStyle provides themeStyle,
                    LocalMotion provides MotionSpecs.of(themeStyle),
                ) {
                    AppRoot(
                        isDark = isDark,
                        themeMode = themeMode,
                        onThemeMode = { themeMode = it },
                        themeStyle = themeStyle,
                        onThemeStyle = { themeStyle = it },
                        wallpaperChoice = wallpaperChoice,
                        onWallpaperChoice = { wallpaperChoice = it },
                        animationsOn = animationsOn,
                        onAnimationsToggle = { animationsOn = !animationsOn },
                    )
                }
            }
        }
    }
}

/* ---------------- 根布局 ---------------- */

@Composable
fun AppRoot(
    isDark: Boolean,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    themeStyle: AppThemeStyle,
    onThemeStyle: (AppThemeStyle) -> Unit,
    wallpaperChoice: WallpaperChoice,
    onWallpaperChoice: (WallpaperChoice) -> Unit,
    animationsOn: Boolean,
    onAnimationsToggle: () -> Unit,
) {
    var tab by remember { mutableStateOf(0) }
    var show by remember { mutableStateOf(false) }
    var openImageTool by remember { mutableStateOf(false) }
    var showKernelDetail by remember { mutableStateOf(false) }
    var showSpecialPerm by remember { mutableStateOf(false) }
    var showWallpaperPicker by remember { mutableStateOf(false) }
    // 用 Miuix 原生的 layerBackdrop：记录背景层，玻璃按坐标原样重放并模糊，
    // 不手动 translate/绘制（那样会有坐标和缩放误差）
    val backdrop = rememberLayerBackdrop()
    // 液态玻璃主题专用：Kyant0 独立采样层（与 Miuix 机制互不干扰）
    val kyantBackdrop = rememberKyantLayerBackdrop()
    // 主题切换时颜色平滑过渡：直接切会「闪」一下，三种材质完全不同时尤其明显。
    // 用主题自己的长时长 + 进入缓动，让换肤像材质渐变而不是替换。
    val targetColors = themeColors(themeStyle, isDark)
    val colorSpec = tween<Color>(
        durationMillis = if (animationsOn) currentMotion().longMs else 0,
        easing = currentMotion().enterEasing,
    )
    val c = ArbColors(
        isDark = targetColors.isDark,
        text = animateColorAsState(targetColors.text, colorSpec, label = "c.text").value,
        sub = animateColorAsState(targetColors.sub, colorSpec, label = "c.sub").value,
        cardFallback = animateColorAsState(targetColors.cardFallback, colorSpec, label = "c.cf").value,
        cardSolid = animateColorAsState(targetColors.cardSolid, colorSpec, label = "c.cs").value,
        bg = animateColorAsState(targetColors.bg, colorSpec, label = "c.bg").value,
        accent = animateColorAsState(targetColors.accent, colorSpec, label = "c.accent").value,
    )
    val ctx = LocalContext.current
    // 壁纸解析：用户自定义 > 选中的内置 > 主题默认。
    // 液态玻璃主题默认配纹理壁纸（折射可见），并跟随深浅色。
    val wallpaper = remember(wallpaperChoice, themeStyle, isDark) {
        when (wallpaperChoice) {
            is WallpaperChoice.Builtin -> {
                val bw = builtinWallpaperById(wallpaperChoice.id)
                if (bw != null) loadBuiltinWallpaper(ctx, bw.asset) else null
            }
            is WallpaperChoice.Custom -> wallpaperChoice.bitmap
            WallpaperChoice.ThemeDefault -> {
                val asset = themeDefaultWallpaperAsset(themeStyle, isDark)
                if (asset != null) loadBuiltinWallpaper(ctx, asset) else null
            }
        }
    }
    // 特殊权限状态：先占位，异步探测（避免启动卡 UI）
    var permState by remember { mutableStateOf(PermProbe.empty()) }
    var profile by remember { mutableStateOf(DeviceProbe.empty()) }
    val logs = remember { mutableStateListOf<LogEntry>() }
    val scope = rememberCoroutineScope()
    // 启动后异步跑真实探测，UI 先渲染
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            // 终端会话预热：先建好 shell 会话，切到终端页时无需等待
            runCatching {
                val em = TerminalHolder.ensureEmulator()
                if (em != null) {
                    TerminalHolder.switchSession(TerminalMode.AppShell) { bytes ->
                        em.writeInput(bytes)
                    }
                }
            }
            // 这里 rootGranted 还没声明，直接读缓存 —— 已授权过就是 true
            val p = runCatching {
                DeviceProbe.probe(ctx, SuBridge.lastGranted(ctx))
            }.getOrNull()
            val ps = runCatching { PermProbe.probe(ctx) }.getOrNull()
            withContext(Dispatchers.Main.immediate) {
                if (p != null) profile = p
                if (ps != null) permState = ps
            }
        }
    }
    // root 授权状态（用户主动请求后才有值）。
    // 初值取上次缓存的授权结果 —— 启动时主动调 su 会弹管理器授权框，不能那么做。
    var rootGranted by remember { mutableStateOf(SuBridge.lastGranted(ctx)) }
    // 系统负载：CPU 需要 Shizuku/root 通道（app 被 SELinux 禁止读 /proc/stat）
    var systemLoad by remember { mutableStateOf(readSystemLoad(shellAvailable = false)) }
    LaunchedEffect(Unit) {
        while (true) {
            // 权限检测含 binder 调用（pingBinder），必须在 IO 线程——
            // 无线调试软件死亡时 binder 调用会挂起，放主线程会卡死整个 UI（灰色界面）。
            val shell = withContext(Dispatchers.IO) {
                ShizukuExecutor.invalidateCache()
                runCatching { ShizukuExecutor.hasPermission() }.getOrDefault(false)
            }
            systemLoad = withContext(Dispatchers.IO) { readSystemLoad(shell) }
            // 权限状态变化时同步刷新 profile（首页「已授权/未授权」跟着变）
            if (profile.shizukuReady != shell) {
                profile = profile.copy(shizukuReady = shell)
            }
            kotlinx.coroutines.delay(3000)
        }
    }
    var autoRootOnBoot by remember { mutableStateOf(false) }
    var terminalMode by remember { mutableStateOf(TerminalMode.AppShell) }
    // 提权方式选择器（流水线第一步：点「开始提权」→ 弹罗盘选链）
    var showChainPicker by remember { mutableStateOf(false) }
    // 未授权无线调试时的提示（不跳转，只告知）
    var pendingShizukuPrompt by remember { mutableStateOf(false) }
    // 点「开始提权」后的完整流程：鉴权 → 免责 → 选路线 → 罗盘选链 → 执行
    var showDisclaimer by remember { mutableStateOf(false) }
    // 免责是否已同意（本次会话内只问一次）
    var disclaimerAccepted by remember { mutableStateOf(false) }
    // 路线选择弹窗
    var showRoutePicker by remember { mutableStateOf(false) }
    // 偏移表生成状态：选完管理器后独立跑，不塞进提权流程
    // （6MB 全量表解压 + 筛要约 1~2 秒，必须有进度反馈）
    var tablePreparing by remember { mutableStateOf(false) }
    var tablePrepMsg by remember { mutableStateOf("") }
    var tableReady by remember { mutableStateOf(false) }
    // KO 加载路线：true = 动态（管理器 late-load），false = 静态（SO 自己 finit_module）
    var execDynamic by remember { mutableStateOf(true) }
    // 本次提权指定的管理器包名。设备上可能装了多个管理器，
    // 后续 App 层执行 KO 加载 / late-load 时只能有一个，必须由用户明确。
    var execManager by remember { mutableStateOf<String?>(null) }

    // ── 两阶段流程 ──
    // 第一次（选链）只做前置检查，第二次点「开始提权」才真正跑 SO。
    // 这样用户能先看清「表对不对、通道通不通、SO/KO 在不在」，再决定要不要动内核。
    var selectedChain by remember { mutableStateOf<CveMeta?>(null) }
    // true = 这次罗盘回调要真正执行（由「开始提权」置位）
    var executeMode by remember { mutableStateOf(false) }
    var preflightDone by remember { mutableStateOf(false) }
    var preflightOk by remember { mutableStateOf(false) }
    // doSelect 定义在罗盘调用处（更后面），按钮需要通过它二次触发
    var doSelectRef: ((CveMeta) -> Unit)? = null
    // 确认后要执行的链
    var pendingChain by remember { mutableStateOf<CveMeta?>(null) }
    // 是否正在执行提权链（驱动首页「正在提权中 / 提权成功 / 管理器已加载」文案）
    var exploiting by remember { mutableStateOf(false) }
    // 提权执行 UI 状态 + 日志流
    var exploitState by remember { mutableStateOf(ExploitUiState.Idle) }
    var exploitLog by remember { mutableStateOf(listOf<String>()) }
    // 失败弹窗 + 成功动效
    var exploitFailReason by remember { mutableStateOf<ExploitFailReason?>(null) }
    var showSuccessEffect by remember { mutableStateOf(false) }
    // 取消提权后的重启提示。
    // UAF 跑到一半被中断时，内核里可能留着半改的 timer 对象/链表指针，
    // 用户实测这会让系统「什么软件都打不开」，只有重启能恢复。
    var showRebootHint by remember { mutableStateOf(false) }
    // 成功动效短暂展示后自动消失
    LaunchedEffect(showSuccessEffect) {
        if (showSuccessEffect) {
            kotlinx.coroutines.delay(2200)
            showSuccessEffect = false
        }
    }
    // 特殊权限刷新中
    var permRefreshing by remember { mutableStateOf(false) }
    val effectiveProfile = remember(profile, rootGranted) {
        // 关键：hasRoot 不能直接用 rootGranted。
        // rootGranted 是「用户是否授权了 su」，不是「设备有没有 root」。
        // 真实依据是 RootEvidence（读 prop + 已装管理器 + 内核模块），不依赖授权。
        val ev = profile.rootEvidence
        val realRoot = ev?.isRooted ?: rootGranted
        profile.copy(
            hasRoot = realRoot,
            rootManager = profile.managerName,
            rootMode = when {
                ev == null -> detectRootMode(realRoot, profile.kernel, profile.managerName)
                ev.privilege == RootEvidence.Privilege.Jailbreak -> RootMode.Jailbreak
                ev.privilege == RootEvidence.Privilege.Permanent -> RootMode.Permanent
                else -> RootMode.None
            },
        )
    }
    LaunchedEffect(Unit) {
        show = true
        if (logs.isEmpty()) {
            logs += LogEntry("[arbiter] 终端就绪 · uid=$(android.os.Process.myUid())", LogKind.Info)
            logs += LogEntry("[arbiter] 输入命令后回车执行，输出会记录到本面板", LogKind.Info)
        }
    }

    // 侧滑/返回键：先退出选择器/详情 -> 再回首页 -> 都没有才退出 App
    BackHandler(
        enabled = showKernelDetail || showSpecialPerm || showWallpaperPicker ||
            showChainPicker || showRoutePicker || showDisclaimer || tab != 0
    ) {
        when {
            showDisclaimer -> showDisclaimer = false
            showRoutePicker -> showRoutePicker = false
            showChainPicker -> showChainPicker = false
            showKernelDetail -> showKernelDetail = false
            showSpecialPerm -> showSpecialPerm = false
            showWallpaperPicker -> showWallpaperPicker = false
            tab != 0 -> tab = 0
        }
    }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        /* 背景层：渐变 + 柔和光斑，同时记录给玻璃采样。
           液态玻璃主题走 Kyant0 的采样层，其余走 Miuix。 */
        /* 背景层：渐变/壁纸，同时记录给玻璃采样。
           两套采样层都记录：卡片走 Kyant0，底栏与其它 Miuix 玻璃组件走 Miuix。 */
        // 背景必须参与过渡：直接读 themeStyle 会瞬间跳变，
        // 结果就是「卡片在渐变、背景硬切」，整体观感仍是硬切。
        Crossfade(
            targetState = themeStyle,
            animationSpec = tween(
                durationMillis = if (animationsOn) currentMotion().longMs else 0,
                easing = currentMotion().enterEasing,
            ),
            label = "bgCrossfade",
        ) { bgStyle ->
            Canvas(
                Modifier.fillMaxSize()
                    .kyantLayerBackdrop(kyantBackdrop)
                    .layerBackdrop(backdrop)
            ) {
                // 壁纸只在当前主题下有效（玻璃主题才有壁纸），过渡期间旧层仍需画自己的背景
                val wp = if (bgStyle == themeStyle) wallpaper else null
                if (wp != null) {
                    drawWallpaperCover(wp, size.width, size.height)
                } else {
                    drawAppBackground(bgStyle, isDark, size.width, size.height)
                }
            }
        }

        CompositionLocalProvider(
            LocalKyantBackdrop provides if (themeStyle == AppThemeStyle.LiquidGlass) kyantBackdrop else null
        ) {

        /* 内容层：不避让任何系统栏/底栏，内容一直铺到屏幕底，底栏悬浮其上 */
        Box(Modifier.fillMaxSize()) {
            // 三主题动效语言（极简/玻璃/纸张各自的时长与缓动）
            val motion = currentMotion()
            AnimatedContent(
                targetState = Triple(showKernelDetail, showSpecialPerm, showWallpaperPicker),
                transitionSpec = {
                    if (!animationsOn) {
                        fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                    } else if (targetState.first || targetState.second) {
                        // 进入子页：按主题「浮入」（极简轻缩放 / 玻璃长位移 / 纸张抽出）
                        motion.pageEnter() togetherWith motion.dialogExit()
                    } else {
                        // 返回首页
                        motion.pageEnter() togetherWith motion.pageExit()
                    }
                },
                modifier = Modifier.fillMaxSize(),
                label = "kernelPage",
            ) { (isKernel, isPerm, isWallpaper) ->
                when {
                    isKernel -> KernelDetailPage(profile, backdrop, c) { showKernelDetail = false }
                    isPerm -> SpecialPermPage(
                        backdrop, c, permState,
                        refreshing = permRefreshing,
                        onRefresh = {
                            scope.launch {
                                permRefreshing = true
                                withContext(Dispatchers.IO) {
                                    // 清权限缓存 + 重新探测（权限取消后能立即恢复）
                                    ShizukuExecutor.invalidateCache()
                                    StellarExecutor.invalidateCache()
                                    val ps = runCatching { PermProbe.probe(ctx) }.getOrNull()
                                    val p = runCatching {
                                        DeviceProbe.probe(ctx, rootGranted)
                                    }.getOrNull()
                                    withContext(Dispatchers.Main.immediate) {
                                        if (ps != null) permState = ps
                                        if (p != null) profile = p
                                    }
                                }
                                permRefreshing = false
                            }
                        },
                    ) { showSpecialPerm = false }
                    isWallpaper -> WallpaperPickerPage(
                        backdrop, c, wallpaperChoice, onWallpaperChoice
                    ) { showWallpaperPicker = false }
                    else -> {
            // 终端页常驻组合：TerminalView 是 AndroidView，随 tab 切换销毁重建会明显卡顿。
            // 这里让终端页始终留在组合树里，只用透明度/层级切换可见性，View 只创建一次。
            val terminalVisible = tab == 2
            val terminalAlpha by animateFloatAsState(
                targetValue = if (terminalVisible) 1f else 0f,
                animationSpec = tween(if (animationsOn) 170 else 1),
                label = "terminalAlpha",
            )
            Box(Modifier.fillMaxSize()) {
                /* 常驻终端层：不可见时透明，并吞掉落到它身上的触摸，避免误触 */
                Box(
                    Modifier.fillMaxSize()
                        .zIndex(if (terminalVisible) 2f else 0f)
                        .graphicsLayer { alpha = terminalAlpha }
                        .then(
                            if (terminalVisible) Modifier
                            else Modifier.pointerInput(Unit) {
                                awaitPointerEventScope { while (true) { awaitPointerEvent() } }
                            }
                        )
                ) {
                    TerminalTab(
                        backdrop, c, logs,
                        openImageTool = openImageTool,
                        onImageToolConsumed = { openImageTool = false },
                        rootGranted = rootGranted,
                        mode = terminalMode,
                        onModeChange = { terminalMode = it },
                        onRequestRoot = {
                            scope.launch {
                                logs += LogEntry("[root] 请求 su 授权（终端）…", LogKind.Info)
                                val r = withContext(Dispatchers.IO) { SuBridge.requestRoot() }
                                // 记下授权结果，下次启动直接用，不必再弹一次授权框
                                SuBridge.rememberGranted(ctx, r.granted)
                                if (r.granted) {
                                    rootGranted = true
                                    logs += LogEntry("[root] 终端已切换到 root · #", LogKind.Ok)
                                } else {
                                    logs += LogEntry("[root] 未获得 root：${r.error}", LogKind.Err)
                                }
                            }
                        }
                    )
                }

                /* 其他页面 */
                AnimatedContent(
                    targetState = if (terminalVisible) -1 else tab,
                    transitionSpec = {
                        if (!animationsOn) {
                            fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                        } else {
                            // 纯淡入淡出 + 禁用尺寸动画。
                            // AnimatedContent 默认会用 spring 动画化容器尺寸，而两页高度差极大
                            // （首页是整页竖向滚动），逐帧重新测量就是「切页卡一下」的根源。
                            (
                                fadeIn(tween(170, easing = FastOutSlowInEasing)) togetherWith
                                    fadeOut(tween(110, easing = LinearEasing))
                            ).using(null)
                        }
                    },
                    modifier = Modifier.fillMaxSize().zIndex(if (terminalVisible) 0f else 1f),
                    label = "tab"
                ) { t ->
                    when (t) {
                        0 -> HomeTab(
                            backdrop, c, effectiveProfile, systemLoad,
                            rootGranted = rootGranted,
                            exploiting = exploiting,
                            exploitState = exploitState,
                            exploitLog = exploitLog,
                            onOpenKernel = { showKernelDetail = true },
                            // 「开始提权」：两阶段
                            //   还没选链 → 鉴权 → 免责 → 路线 → 罗盘（只做前置检查）
                            //   已经选链 → 直接执行
                            onStartExploit = {
                                // 正在跑就忽略：SO 同一时刻只能有一个实例，
                                // 重复点击会让两个进程同时 spray 同一个 cache。
                                if (exploitState == ExploitUiState.Running) {
                                    // 明确告诉用户为什么没反应，而不是静默吞掉
                                    exploitLog = exploitLog + "⚠ 已有提权在进行中，忽略本次点击"
                                } else {
                                    val picked = selectedChain
                                    when {
                                        !com.Harris.DSH.Arbiter.shell.ShellRouter.hasAny() ->
                                            // 刚进软件直接点提权、还没授权无线调试 ——
                                            // 这是用户最常撞的第一个坎。用失败弹窗说清
                                            // 「缺什么 + 具体怎么补」，替代原来那句笼统的授权提示。
                                            exploitFailReason = ExploitFailReason.NoChannel

                                        picked != null -> {
                                            executeMode = true
                                            doSelectRef?.invoke(picked)
                                        }

                                        !disclaimerAccepted -> showDisclaimer = true

                                        else -> showRoutePicker = true
                                    }
                                }
                            },
                            onRequestShizuku = {
                                // 跳转 Shizuku 授权申请
                                (ctx as? android.app.Activity)?.let {
                                    ShizukuExecutor.requestPermission(it, SHIZUKU_PERM_REQUEST)
                                }
                            },
                            onRequestRoot = {
                                // 流水线第一步：弹出提权方式选择器（罗盘），选链后再执行
                                showChainPicker = true
                            },
                            onCancelExploit = {
                                // 真正终止 SO：只改 UI 状态会让进程继续挂在后台。
                                // stage0 的 hold_cred_unknown() 是 for(;;) pause()，
                                // 不 kill 就永远活着 —— 再点一次会开第二个 SO 撞在一起。
                                runCatching { ExploitRunner.stop() }
                                exploitState = ExploitUiState.Idle
                                exploitLog = emptyList()
                                exploitFailReason = null
                                showSuccessEffect = false
                                exploiting = false
                                // 中断 UAF 会留下脏状态，必须提示重启
                                showRebootHint = true
                            },
                            onBackFromExploit = {
                                // 提权完成返回：回 Idle，刷新状态
                                runCatching { ExploitRunner.stop() }
                                exploitState = ExploitUiState.Idle
                                exploiting = false
                            },
                            selectedChain = selectedChain,
                            routeText = if (execDynamic) "动态 late-load" else "静态 finit_module",
                            managerText = execManager?.let { pk ->
                                com.Harris.DSH.Arbiter.manager.StaticManagerCatalog.find(pk)?.label ?: pk
                            } ?: "未指定管理器",
                            preflightDone = preflightDone,
                            preflightOk = preflightOk,
                            onEditSelection = {
                                // 点配置条 = 重新打开罗盘换链（路线可回到首页重新选）
                                showChainPicker = true
                            },
                        )
                        1 -> ExploitTab(
                            backdrop, c, effectiveProfile, permState,
                            onOpenSpecialPerm = {
                                permState = PermProbe.probe(ctx)
                                showSpecialPerm = true
                            },
                            onJumpImageTool = { openImageTool = true; tab = 2 }
                        )
                        3 -> SettingsTab(
                            backdrop, c, themeMode, onThemeMode, themeStyle, onThemeStyle,
                            wallpaperChoice, onWallpaperChoice,
                            onOpenWallpaperPicker = { showWallpaperPicker = true },
                            animationsOn, onAnimationsToggle,
                            autoRootOnBoot = autoRootOnBoot,
                            onAutoRootToggle = { autoRootOnBoot = !autoRootOnBoot },
                            onRecheck = {
                                // 清掉通道探测缓存与 ShellRouter 缓存，再重新探一遍 ——
                                // 用户刚在管理器 / 无线调试软件里授权完，不该逼他重启 App
                                com.Harris.DSH.Arbiter.TerminalModes.invalidateProbe()
                                com.Harris.DSH.Arbiter.shell.ShellRouter.invalidate()
                                scope.launch {
                                    val np = withContext(Dispatchers.IO) {
                                        runCatching {
                                            DeviceProbe.probe(ctx, rootGranted)
                                        }.getOrNull()
                                    }
                                    val nps = withContext(Dispatchers.IO) {
                                        runCatching { PermProbe.probe(ctx) }.getOrNull()
                                    }
                                    if (np != null) profile = np
                                    if (nps != null) permState = nps
                                }
                            },
                        )
                        else -> Box(Modifier.fillMaxSize())
                    }
                }
            }
                    }
                }
            }
        }

        /* 玻璃底栏：只在一级界面（首页/提权/终端/设置）显示，
           任何次级页面（内核详情、特殊权限、背景壁纸等）都隐藏 */
        AnimatedVisibility(
            visible = !showKernelDetail && !showSpecialPerm && !showWallpaperPicker && !showChainPicker,
            enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 3 },
            exit = fadeOut(tween(140)) + slideOutVertically(tween(180)) { it / 3 },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            GlassBottomBar(
                tab = tab, backdrop = backdrop, isDark = isDark,
                onClick = { showKernelDetail = false; tab = it }
            )
        }

        /* 提权方式选择器（流水线第一步：点「开始提权」→ 罗盘选链） */
        AnimatedVisibility(
            visible = showChainPicker,
            // 走主题动效：极简 180ms/缩放.96、玻璃 480ms/缩放.90、纸张 300ms/不缩放
            enter = currentMotion().dialogEnter(),
            exit = currentMotion().dialogExit(),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .zIndex(10f)
                    // 遮罩按主题区分浓度与底色（玻璃偏冷、纸张更透，露出"桌面"）
                    .background(
                        if (themeStyle == AppThemeStyle.LiquidGlass)
                            Color(0xFF05080F).copy(alpha = 0.34f)
                        else if (themeStyle == AppThemeStyle.Paper)
                            Color.Black.copy(alpha = 0.30f)
                        else
                            Color.Black.copy(alpha = 0.42f)
                    )
                    .clickable { showChainPicker = false },
                contentAlignment = Alignment.Center,
            ) {
                // 面板材质交给 ThemeSurface：极简=Miuix 玻璃 / 玻璃=Kyant 真折射 / 纸张=纯色+阴影
                ThemeSurface(
                    themeStyle, backdrop, c, RoundedCornerShape(26.dp),
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                ) {
                    Box(
                        Modifier
                            .clickable(enabled = true, onClick = {})
                            .padding(horizontal = 14.dp, vertical = 16.dp)
                    ) {
                    Column {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("选择提权方式", color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(2.dp))
                                Text("可用链已按优先级排列 · 拖动节点到中心", color = c.sub, fontSize = 10.5.sp)
                            }
                            Box(
                                Modifier.size(30.dp).clip(CircleShape)
                                    .background(c.sub.copy(alpha = 0.12f))
                                    .clickable { showChainPicker = false },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("✕", color = c.sub, fontSize = 14.sp)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        // 选链/执行回调：提到 ChainCompass 之前定义，
                        // 这样「开始提权」按钮也能复用它（第二次点击才真正执行）
                        val doSelect: (CveMeta) -> Unit = select@ { meta ->
                                showChainPicker = false
                                selectedChain = meta
                                // 特殊链只支持静态：选中即强制切过去。
                                // 它的 KO 是该链专属的魔改版，late-load 投不进去。
                                if (meta.id.startsWith("dedicated:")) execDynamic = false

                                if (!executeMode) {
                                    // ── 第一阶段：前置检查。不启动 SO，不碰内核状态 ──
                                    scope.launch {
                                        tab = 0
                                        exploitState = ExploitUiState.Idle
                                        exploitLog = emptyList()
                                        preflightDone = false
                                        preflightOk = false
                                        val p: (String) -> Unit = { exploitLog = exploitLog + it }

                                        p("→ 目标链：${meta.id}")
                                        p("→ 本机内核：${effectiveProfile.kernel}")
                                        p(
                                            "→ 路线：" + (if (execDynamic) "动态 · 管理器 late-load"
                                            else "静态 · SO finit_module")
                                        )
                                        p("→ 管理器：${execManager ?: "未指定（KO 可能需要手工加载）"}")

                                        val isDed = meta.id.startsWith("dedicated:")
                                        val cveId = if (isDed)
                                            DEDICATED_METAS.firstOrNull { "dedicated:${it.apk}" == meta.id }?.cve
                                                ?: meta.id
                                        else meta.id
                                        // 标准安卓设备一律 gki；只有自研 SoC 特殊链用芯片名
                                        val plat = com.Harris.DSH.Arbiter.chainrunner
                                            .ChainCatalog.platformFor(isDed)

                                        val tbl = runCatching {
                                            com.Harris.DSH.Arbiter.chainrunner.KernelTableStore
                                                .findExact(ctx, cveId, plat, effectiveProfile.kernel)
                                        }.getOrNull()
                                        if (tbl == null) {
                                            p("❌ 没有与内核精确匹配的偏移表")
                                            exploitFailReason = ExploitFailReason.NoTable
                                            p("   清单见「内核识别」→ 精确内核表")
                                            preflightDone = true
                                            return@launch
                                        }
                                        p("✅ 偏移表：${tbl.fileName}（${tbl.fieldCount} 字段）")

                                        // direct_bootid_parent 无法从镜像推导（依赖 sysctl_bootid 的
                                        // rb_node 布局），必须按 release 实测提供。缺它的表 SO 会直接
                                        // 拒绝运行（OFFSETS_FAIL reason=missing_field），所以在这一步就拦住。
                                        val tblText = runCatching {
                                            java.io.File(tbl.path).readText()
                                        }.getOrNull().orEmpty()
                                        if (!tblText.contains("direct_bootid_parent")) {
                                            p("❌ 该表缺 direct_bootid_parent")
                                            exploitFailReason = ExploitFailReason.TableIncomplete
                                            p("   这个字段依赖 sysctl_bootid 的 rb_node 布局，无法从镜像推导")
                                            p("   当前 release：${tbl.release}")
                                            p("   换用已实测过该字段的表（本机那份 406 已补全）")
                                            preflightDone = true
                                            return@launch
                                        }

                                        val sh = com.Harris.DSH.Arbiter.shell.ShellRouter.pick()
                                        if (sh == null) {
                                            p("❌ 没有可用的无线调试通道")
                                            exploitFailReason = ExploitFailReason.NoChannel
                                            preflightDone = true
                                            return@launch
                                        }
                                        p("✅ 通道：${sh.label}")

                                        val pfCfg = com.Harris.DSH.Arbiter.chainrunner.ChainEngine.Config(
                                            dynamic = execDynamic,
                                            // 链 id 由目录反查，不在这里手拼字符串
                                            chainId = com.Harris.DSH.Arbiter.chainrunner.ChainCatalog
                                                .idFor(cveId, plat)
                                                ?: "$plat-" + cveId.substringAfterLast('-'),
                                            // 把挑中的那张表的内容带进来，否则永远加载默认基线表
                                            offsetsText = runCatching {
                                                java.io.File(tbl.path).readText()
                                            }.getOrNull(),
                                            // 静态路线按 KMI 取管理器的官方 KO（同 KMI 跨小版本通用）
                                            managerPkg = execManager,
                                            kmi = runCatching {
                                                com.Harris.DSH.Arbiter.manager.KsudDetector
                                                    .kmiFromRelease(effectiveProfile.kernel)
                                            }.getOrNull(),
                                        )
                                        val soP = com.Harris.DSH.Arbiter.chainrunner.ChainEngine
                                            .prepareSo(ctx, pfCfg).getOrElse { e ->
                                                p("❌ SO 准备失败：${e.message}")
                                                exploitFailReason = ExploitFailReason.AssetFail
                                                preflightDone = true
                                                return@launch
                                            }
                                        p("✅ SO：$soP")

                                        if (execDynamic) {
                                            // 动态路线由管理器的 ksud 自己加载 KO，
                                            // 我们在本机准备一份既没用、也不能替代管理器那份
                                            p("✅ KO：动态路线由管理器 late-load，不使用本机 KO")
                                        } else {
                                            val koR = runCatching {
                                                com.Harris.DSH.Arbiter.chainrunner.ChainEngine
                                                    .prepareKo(ctx, pfCfg)
                                            }.getOrElse { e ->
                                                p("❌ KO 解压失败：${e.message}")
                                                exploitFailReason = ExploitFailReason.AssetFail
                                                preflightDone = true
                                                return@launch
                                            }
                                            p("✅ KO：${koR.name}（${koR.length()} 字节）")
                                            p("   路径：ko/dedicated/${pfCfg.chainId}/${koR.name}")

                                            // 静态路线才需要 KO 符号表：扫 KO 的 SHN_UNDEF，
                                            // 从整机全量表里筛出它需要的那些地址。
                                            val koPrep = runCatching {
                                                com.Harris.DSH.Arbiter.chainrunner.OffsetTableFilter
                                                    .prepareKoOnly(
                                                        ctx,
                                                        com.Harris.DSH.Arbiter.chainrunner
                                                            .OffsetTableFilter.modelTag(),
                                                        com.Harris.DSH.Arbiter.chainrunner
                                                            .OffsetTableFilter.releaseTag(pfCfg.let {
                                                                effectiveProfile.kernel
                                                            }),
                                                        koR,
                                                    )
                                            }.getOrElse { e ->
                                                p("❌ KO 表生成失败：${e.message}")
                                                preflightDone = true
                                                return@launch
                                            }
                                            p("✅ KO 表：${koPrep.file?.name ?: "无"}" +
                                                "（${koPrep.symbolCount} 符号，缺 ${koPrep.missing.size}）")
                                            if (koPrep.missing.isNotEmpty()) {
                                                p("   ⚠ 缺失示例：${koPrep.missing.take(3).joinToString()}")
                                            }

                                            // KO 与版本强绑定：新版管理器会校验模块版本，
                                            // 版本不符会被直接拒绝（提示需要更新内核），所以提前拦。
                                            val mgrPkg = execManager
                                            if (mgrPkg != null) {
                                                val need = com.Harris.DSH.Arbiter.manager
                                                    .StaticManagerCatalog.find(mgrPkg)?.requiredVersion
                                                val actual = runCatching {
                                                    ctx.packageManager
                                                        .getPackageInfo(mgrPkg, 0).versionName
                                                }.getOrNull()
                                                // 不能用 startsWith：versionName 常带 v 前缀
                                                // （v31459-ddce6f8a），前缀比较会直接判不符。
                                                if (!need.isNullOrBlank() && actual != null &&
                                                    !com.Harris.DSH.Arbiter.manager
                                                        .StaticManagerCatalog
                                                        .versionMatches(actual, need)
                                                ) {
                                                    p("❌ 管理器版本不符：KO 要求 v$need，已装 v$actual")
                                                    exploitFailReason = ExploitFailReason.VersionMismatch
                                                    p("   版本不符会被管理器拒绝（提示需要更新内核）")
                                                    preflightDone = true
                                                    return@launch
                                                }
                                                p("✅ 管理器版本：v${actual ?: "未知"}（KO 要求 v${need ?: "不限"}）")
                                            }
                                        }
                                        p("")
                                        // 表已在「选完管理器」那一步生成好了，这里只验证。
                                        // 再生成一次会把 6MB 解压 + 筛选的耗时重复算进这里。
                                        val tblModel = com.Harris.DSH.Arbiter.chainrunner
                                            .OffsetTableFilter.modelTag()
                                        val tblRelease = com.Harris.DSH.Arbiter.chainrunner
                                            .OffsetTableFilter.releaseTag(effectiveProfile.kernel)
                                        val explFile = java.io.File(
                                            com.Harris.DSH.Arbiter.chainrunner
                                                .OffsetTableFilter.runtimeDir(ctx),
                                            com.Harris.DSH.Arbiter.chainrunner
                                                .OffsetTableFilter
                                                .exploitTableName(tblModel, tblRelease),
                                        )
                                        if (!explFile.exists() || explFile.length() < 64L) {
                                            p("❌ 提权表未就绪（${explFile.name}）")
                                            p("   请回到「选择加载方式」重新选一次管理器，触发表生成")
                                            preflightDone = true
                                            return@launch
                                        }
                                        p("✅ 提权表：${explFile.name}（${explFile.length()} 字节）")
                                        // 严格校验：表头 release 必须等于当前内核，
                                        // 否则说明这张表是别的系统版本生成的，拒绝使用。
                                        val explRelease = runCatching {
                                            explFile.useLines { lines ->
                                                lines.firstOrNull {
                                                    it.startsWith("# kernel_release:")
                                                }
                                            }?.substringAfter(':')?.trim()
                                        }.getOrNull()
                                        if (explRelease != null &&
                                            explRelease != effectiveProfile.kernel
                                        ) {
                                            p("❌ 提权表属于内核：$explRelease")
                                            p("   与本机 ${effectiveProfile.kernel} 不一致，拒绝使用")
                                            exploitFailReason =
                                                ExploitFailReason.TableIncomplete
                                            preflightDone = true
                                            return@launch
                                        }
                                        // 静态路线还要验 KO 表。
                                        // KO 表按所选管理器的真实文件名生成 —— 通用链只用
                                        // 标准 KO，与链无关，所以这里用管理器的 KO 文件名。
                                        if (!execDynamic) {
                                            val koFileNameForTbl = runCatching {
                                                val s = com.Harris.DSH.Arbiter.manager
                                                    .StaticManagerCatalog.find(execManager ?: "")
                                                val kmiNow = com.Harris.DSH.Arbiter.manager
                                                    .KsudDetector
                                                    .kmiFromRelease(effectiveProfile.kernel)
                                                if (s != null && !kmiNow.isNullOrBlank())
                                                    com.Harris.DSH.Arbiter.manager
                                                        .StaticManagerCatalog
                                                        .koFileName(s, kmiNow)
                                                else null
                                            }.getOrNull()
                                            if (koFileNameForTbl == null) {
                                                p("⚠ 未确定 KO 文件名（需先选管理器），KO 表校验跳过")
                                            } else {
                                                val koTblCheck = java.io.File(
                                                    com.Harris.DSH.Arbiter.chainrunner
                                                        .OffsetTableFilter.runtimeDir(ctx),
                                                    com.Harris.DSH.Arbiter.chainrunner
                                                        .OffsetTableFilter.koTableName(
                                                            tblModel, tblRelease, koFileNameForTbl
                                                        ),
                                                )
                                                p(
                                                    if (koTblCheck.exists())
                                                        "✅ KO 表：${koTblCheck.name}（${koTblCheck.length()} 字节）"
                                                    else "⚠ KO 表尚未生成（静态加载会失败，需重新选管理器）"
                                                )
                                            }
                                        }
                                        //
                                        // 实测对比：成功那轮 drain 走 SLAB_DRAIN_PASS（active 864）
                                        // 平稳降下来；失败那轮走 SLAB_DRAIN_SLOW，
                                        // first=8896 一路只降到 min=1088，之后 stage1 建桥必然失败，
                                        // 而 bridge 不可重入 —— 重跑 stage0 也救不回来，只能重启。
                                        //
                                        // 放在 App 层而不是 SO 里：只读 /proc/slabinfo 一条命令，
                                        // 不动链的逻辑，四条链通用（GKI 的 slab 行为一致）。
                                        val slabLine = com.Harris.DSH.Arbiter.SessionExec
                                            .run("grep posix_timers_cache /proc/slabinfo", 3000)
                                        val fields = slabLine?.lineSequence()
                                            ?.firstOrNull { it.startsWith("posix_timers_cache") }
                                            ?.trim()?.split(Regex("\\s+"))
                                        if (fields != null && fields.size >= 3) {
                                            val act = fields[1].toIntOrNull() ?: 0
                                            val tot = fields[2].toIntOrNull() ?: 0
                                            val verdict = when {
                                                tot < 300 ->
                                                    "⚠ 偏小 —— drain 可能从「挤出空闲」退化成「从零扩建」，命中率低"
                                                tot > 1400 ->
                                                    "⚠ 偏大 —— 可能存在堆积残留，drain 易走慢路径，建议重启后再试"
                                                else -> "正常"
                                            }
                                            p("→ slab 水位：posix_timers active=$act total=$tot（$verdict）")
                                            p("   阈值是经验值：<300 会退化，>1400 容易踩 SLAB_DRAIN_SLOW")
                                        } else {
                                            p("→ slab 水位：读取失败（不阻断，继续）")
                                        }
                                        p("✅ 前置检查通过 —— 再点「开始提权」执行")
                                        preflightOk = true
                                        preflightDone = true
                                    }
                                    return@select
                                }

                                // ── 第二阶段：真正执行（用户第二次点了「开始提权」）──
                                executeMode = false
                                pendingChain = meta
                                scope.launch {
                                    // 回到首页：日志卡在那里（exploitState 非 Idle 时自动顶掉提权链卡片）。
                                    // 不切回来的话用户看不到 SO 的任何输出。
                                    tab = 0
                                    exploitState = ExploitUiState.Running
                                    // 保留前置检查的日志，执行日志接在后面
                                    exploitLog = exploitLog + "──── 开始执行 ────"

                                    // 每次提权都留一份日志到私有沙盒 files/exploit-logs/，
                                    // 事后可回溯（用户要求）。头几行写清楚这次的环境。
                                    val logFile = runCatching {
                                        val dir = java.io.File(ctx.filesDir, "exploit-logs").apply { mkdirs() }
                                        val ts = java.text.SimpleDateFormat(
                                            "yyyyMMdd-HHmmss", java.util.Locale.US
                                        ).format(java.util.Date())
                                        java.io.File(dir, "exploit-$ts.log")
                                    }.getOrNull()
                                    val logStream = logFile?.let { f ->
                                        runCatching { java.io.FileOutputStream(f, false) }.getOrNull()
                                    }

                                    // 必须 fd.sync()，不能用 bufferedWriter()+flush()。
                                    // flush() 只把 Java 缓冲推给 OS page cache，而内核 panic 重启时
                                    // page cache 里的脏页全部丢弃 —— 实测日志文件变成 5452 字节的全 0x00，
                                    // 现场一个字节都没留下，等于白跑一轮。sync() 才真正落盘。
                                    val logWrite: (String) -> Unit = write@{ s ->
                                        val st = logStream ?: return@write
                                        runCatching {
                                            st.write((s + "\n").toByteArray(Charsets.UTF_8))
                                            st.flush()
                                            st.fd.sync()
                                        }
                                    }

                                    logWrite("# Arbiter 提权日志")
                                    logWrite("# 时间：${java.util.Date()}")
                                    logWrite("# 链：${meta.id}")
                                    logWrite("# 内核：${effectiveProfile.kernel}")
                                    logWrite(
                                        "# 通道：${com.Harris.DSH.Arbiter.shell.ShellRouter.pick()?.label ?: "无"}" +
                                            " · 路线：${if (execDynamic) "动态 late-load" else "静态 finit_module"}" +
                                            " · 管理器：${execManager ?: "未指定"}"
                                    )
                                    logWrite("# " + "-".repeat(50))

                                    val log = { s: String ->
                                        exploitLog = exploitLog + s
                                        logWrite(s)
                                    }
                                    if (logFile != null) logWrite("# 日志文件：${logFile.absolutePath}")

                                    // ---- 1. 精确挑表（全等匹配，不用前缀）----
                                    val isDedicated = meta.id.startsWith("dedicated:")
                                    val cve = if (isDedicated)
                                        DEDICATED_METAS.firstOrNull { "dedicated:${it.apk}" == meta.id }?.cve ?: meta.id
                                    else meta.id
                                    // 平台标识：标准安卓设备一律 gki（不分天玑/骁龙），
                                    // 只有自研 SoC 的特殊链才用芯片名。
                                    val platform = com.Harris.DSH.Arbiter.chainrunner
                                        .ChainCatalog.platformFor(isDedicated)
                                    log("→ 目标链：$cve · $platform")
                                    log("→ 本机内核：${effectiveProfile.kernel}")

                                    val table = com.Harris.DSH.Arbiter.chainrunner.KernelTableStore
                                        .findExact(ctx, cve, platform, effectiveProfile.kernel)
                                    if (table == null) {
                                        log("❌ 没有与内核精确匹配的偏移表")
                                        log("   清单见「内核识别」→ 精确内核表")
                                        exploiting = false
                                        exploitState = ExploitUiState.Idle
                                        exploitFailReason = ExploitFailReason.NoTable
                                        return@launch
                                    }
                                    log("✅ 精确命中：${table.fileName}（${table.fieldCount} 字段）")

                                    // ---- 2. 无线调试通道（SO 必须 uid=2000）----
                                    // 用 ShellRouter 判定：Stellar / Shevery / Shizuku 任一家可用即可。
                                    // 不能只看 Shizuku —— Shevery 场景下 Shizuku 服务根本不存在。
                                    val shell = com.Harris.DSH.Arbiter.shell.ShellRouter.pick()
                                    if (shell == null) {
                                        val why = com.Harris.DSH.Arbiter.shell.ShellRouter.probe()
                                            .unavailable.joinToString("；") { "${it.first}：${it.second}" }
                                        log("❌ 没有可用的无线调试通道：$why")
                                        exploitState = ExploitUiState.Idle
                                        exploitFailReason = ExploitFailReason.NoChannel
                                        return@launch
                                    }
                                    log("✅ 通道就绪：${shell.label}")

                                    // ---- 3. 准备资产（SO 走 nativeLibraryDir，不落 TMP）----
                                    // 路线由用户上一步选定：
                                    //   dynamic=true  → 加 ARB_SKIP_KO=1，SO 不加载 KO，留给管理器 late-load
                                    //   dynamic=false → SO 用偏移表填符号后自己 finit_module
                                    val cfg = com.Harris.DSH.Arbiter.chainrunner.ChainEngine.Config(
                                        dynamic = execDynamic,
                                        // 链 id 由目录反查，不在这里手拼字符串
                                        chainId = com.Harris.DSH.Arbiter.chainrunner.ChainCatalog
                                            .idFor(cve, platform)
                                            ?: "$platform-" + cve.substringAfterLast('-'),
                                        // 静态路线按 KMI 取管理器的官方 KO
                                        managerPkg = execManager,
                                        kmi = runCatching {
                                            com.Harris.DSH.Arbiter.manager.KsudDetector
                                                .kmiFromRelease(effectiveProfile.kernel)
                                        }.getOrNull(),
                                        // 优先用筛选器生成的提权表（offsets-runtime/）。
                                        // 那张表是用整机全量符号表重算过符号地址的，
                                        // 模板里可能存在别的内核版本残留值。
                                        offsetsText = runCatching {
                                            val rtModel = com.Harris.DSH.Arbiter.chainrunner
                                                .OffsetTableFilter.modelTag()
                                            val rtRel = com.Harris.DSH.Arbiter.chainrunner
                                                .OffsetTableFilter.releaseTag(
                                                    effectiveProfile.kernel
                                                )
                                            val rt = java.io.File(
                                                com.Harris.DSH.Arbiter.chainrunner
                                                    .OffsetTableFilter.runtimeDir(ctx),
                                                com.Harris.DSH.Arbiter.chainrunner
                                                    .OffsetTableFilter
                                                    .exploitTableName(rtModel, rtRel),
                                            )
                                            if (rt.exists() && rt.length() > 64) {
                                                log("✅ 提权表：${rt.name}（${rt.length()} 字节）")
                                                rt.readText()
                                            } else {
                                                log("⚠ 无筛选后的提权表，回落到模板 ${table.fileName}")
                                                java.io.File(table.path).readText()
                                            }
                                        }.getOrNull(),
                                    )
                                    val soPath = com.Harris.DSH.Arbiter.chainrunner.ChainEngine
                                        .prepareSo(ctx, cfg).getOrElse { e ->
                                            log("❌ SO 部署失败：${e.message}")
                                            exploitState = ExploitUiState.Idle
                                            exploitFailReason = ExploitFailReason.ExploitFail
                                            return@launch
                                        }
                                    log("✅ SO：$soPath")
                                    // 动态路线不准备本机 KO：ksud 会加载它自己的那份，
                                    // 这里只给一个不会被读到的占位路径（SO 带 ARB_SKIP_KO=1）。
                                    // 占位放在独立的占位目录，不要塞进 dedicated/ ——
                                    // 那是自研 SoC 特殊链的空间，通用链不该出现在里面。
                                    val koFile = if (execDynamic) {
                                        java.io.File(ctx.filesDir, "ko/_unused/no-ko-dynamic")
                                    } else {
                                        com.Harris.DSH.Arbiter.chainrunner.ChainEngine.prepareKo(ctx, cfg)
                                    }
                                    log(
                                        if (execDynamic) "✅ KO：动态路线，跳过本机 KO"
                                        else "✅ KO：${koFile.name}"
                                    )
                                    val offsets = com.Harris.DSH.Arbiter.chainrunner.ChainEngine
                                        .readOffsets(ctx, cfg)

                                    // ---- 4. 跑链（日志流式推到首页下方日志区）----
                                    val cmd = com.Harris.DSH.Arbiter.chainrunner.ChainEngine
                                        // 两条路线都必须留 root shell：
                                        //   SO 恒带 ARB_SKIP_KO=1，只负责提权，KO 全由 App 注入。
                                        //   动态 → 喂 ksud late-load
                                        //   静态 → 喂 libarbkold 加载器
                                        // 原来静态走非交互模式（PRAGUE_NO_SHELL=1），
                                        // SO 打印完结论就退出，root 立刻消失，App 根本没机会注入 ——
                                        // 那正是静态链条断掉的原因。
                                        .launchCommand(
                                            soPath, offsets, koFile.absolutePath, cfg,
                                            interactive = true,
                                        )
                                    log("→ 启动提权链…（命令 ${cmd.length} 字节）")
                                    // 命令体几乎全是 base64，打全了会把日志淹掉，
                                    // 这里只保留结构前缀，够判断拼接是否正确即可。
                                    val cmdLines = cmd.lines()
                                    log("   命令结构：${cmdLines.size} 行 · 首行 ${cmdLines.first().take(40)}")
                                    // 统计 SO 实际吐了多少行：用于区分「真的没输出」和「输出被缓冲吞了」
                                    var soLines = 0
                                    // 本次提权是否已有结论。
                                    // 交互模式下 late-load 由我们主动收尾，之后会 stop() 关会话，
                                    // 那会触发 onExit —— 不加这个标志会把结论重复算一遍。
                                    var soFinished = false
                                    // SO 是否明确报了「未命中」（而不是 KO 加载失败）。
                                    // 两者补救动作不同：未命中要重启后重试，KO 失败要换路线。
                                    var soMiss = false
                                    // HOOVER_OFF 看门狗。
                                    // SO 在 changed>0 却挂起时（hold_cred_unknown → for(;;) pause()）
                                    // 会先打 HOOVER_OFF，然后永远不再输出。App 层干等 onExit
                                    // 会一直卡在「正在提权」，所以这里放个定时器兜住。
                                    var hooverWatchdog: kotlinx.coroutines.Job? = null
                                    // SO 在 root shell 里导出的 KASLR slide。
                                    // 静态路线的 KO 加载器必须用它把表里的基址变成实际地址。
                                    val detectedSlide = java.util.concurrent.atomic.AtomicLong(0L)
                                    var staticLoadSent = false
                                    // root shell 自报的模块数（late-load 验证用）。
                                    // 不能用新通道去查：此刻 Shevery 正被 SO 的 root shell 占着，
                                    // execFast 新开一次交易拿不到干净输出，会误判成「未加载」。
                                    val arbvMod = java.util.concurrent.atomic.AtomicInteger(-1)
                                    val awaitingArbv = java.util.concurrent.atomic.AtomicBoolean(false)
                                    // 加载前的 /proc/modules 行数（基线）。-2 表示还没拿到。
                                    // 判「加载成功」不看模块叫什么名字 —— 各家管理器命名不统一
                                    // （MapleSU 是 maplesu_ultra_bridge），按名字匹配必然漏判。
                                    val arbvBase = java.util.concurrent.atomic.AtomicInteger(-2)
                                    val awaitingArbb = java.util.concurrent.atomic.AtomicBoolean(false)
                                    /**
                                     * 静态路线：libarbkold 自己报的成功信号。
                                     *
                                     * 与 `native/arbkold.c` 的真实输出对齐：
                                     *  - `KO_LOAD_PASS`                      —— 符号全填上 + finit_module 成功
                                     *  - `KO_FINIT_MODULE result=0 errno=0`  —— 内核接受了模块
                                     *
                                     * 判据与 [com.Harris.DSH.Arbiter.chainrunner.StaticKoExecutor.isSuccess]
                                     * 保持一致（那边是接口契约，这边是实际接线）。
                                     */
                                    val arbkoldOk = java.util.concurrent.atomic.AtomicBoolean(false)
                                    // 动态路线：一旦看到 root shell 就绪，立刻把 late-load 喂进去。
                                    // SO 的 child 在 ROOT_CHILD_HOLD_PASS 之后 exec sh -i，
                                    // 此时 stdin 归我们接管；SO 一退出 root 就没了，所以必须抢在这个窗口。
                                    var lateLoadSent = false
                                    val started = ExploitRunner.start(
                                        onLine = { line ->
                                            soLines++
                                            // 识别 miss 类输出，用于把失败归到「未命中」而不是「KO 失败」
                                            if (line.contains("BOOTID_WRITE_MISS") ||
                                                line.contains("ATTEMPT_MISS") ||
                                                line.contains("RESULT_FAIL") ||
                                                line.contains("MISS_NOT_PROVEN")
                                            ) {
                                                soMiss = true
                                            }
                                            exploitLog = exploitLog + line

                                            // 有进展就撤销看门狗
                                            if (line.contains("ATTEMPT_BEGIN") ||
                                                line.contains("BOOTID_WRITE_PASS") ||
                                                line.contains("ROOT_CHILD_HOLD_PASS") ||
                                                line.contains("RESULT_")
                                            ) {
                                                hooverWatchdog?.cancel()
                                                hooverWatchdog = null
                                            }
                                            // HOOVER_OFF 之后若再无输出，说明内核把进程挂起了
                                            // （SO 走 hold_cred_unknown → for(;;) pause()）
                                            if (line.contains("HOOVER_OFF")) {
                                                hooverWatchdog?.cancel()
                                                hooverWatchdog = scope.launch {
                                                    kotlinx.coroutines.delay(8000)
                                                    if (soFinished) return@launch
                                                    soFinished = true
                                                    exploiting = false
                                                    exploitState = ExploitUiState.Done
                                                    exploitLog = exploitLog +
                                                        "❌ HOOVER_OFF 后 8 秒无任何输出 —— 内核侧已挂起"
                                                    exploitLog = exploitLog +
                                                        "   本轮判定失败；切勿直接重试，需重启设备"
                                                    logWrite("❌ HOOVER_OFF 后无输出，判定失败（疑似 hold）")
                                                    exploitFailReason = ExploitFailReason.Stage0Hold
                                                    // 真正终止 SO（否则它会一直 for(;;) pause 占着）
                                                    runCatching { ExploitRunner.stop() }
                                                }
                                            }
                                            // 解析 root shell 自报的模块数
                                            if (line.contains("---ARBV---")) {
                                                awaitingArbv.set(true)
                                            } else if (awaitingArbv.get()) {
                                                val n = line.trim().toIntOrNull()
                                                if (n != null) {
                                                    arbvMod.set(n)
                                                    awaitingArbv.set(false)
                                                }
                                            }
                                            // 解析基线模块数（---ARBB--- 之后一行）
                                            if (line.contains("---ARBB---")) {
                                                awaitingArbb.set(true)
                                            } else if (awaitingArbb.get()) {
                                                val b = line.trim().toIntOrNull()
                                                if (b != null) {
                                                    arbvBase.set(b)
                                                    awaitingArbb.set(false)
                                                }
                                            }
                                            // 静态路线：libarbkold 自报的成功信号。
                                            // 这是最直接的证据——它填完符号并 finit_module 后才会打。
                                            if (line.contains("KO_LOAD_PASS") ||
                                                line.contains("KO_FINIT_MODULE result=0")
                                            ) {
                                                arbkoldOk.set(true)
                                            }
                                            logWrite(line)

                                            // 抓 SO 导出的 KASLR slide（静态路线的 KO 加载器要用）
                                            if (line.contains("ARB_SLIDE=")) {
                                                Regex("ARB_SLIDE=(0x[0-9a-fA-F]+)")
                                                    .find(line)
                                                    ?.groupValues?.get(1)
                                                    ?.toULongOrNull(16)
                                                    ?.let { detectedSlide.set(it.toLong()) }
                                            }

                                            // ---- 静态路线：root shell 起来后调独立 KO 加载器 ----
                                            // libarbkold 读 App 层筛好的符号表，把 KO 的 SHN_UNDEF
                                            // 填成 SHN_ABS + (表地址 + slide)，再 finit_module。
                                            // SO 全程不参与 KO（它带 ARB_SKIP_KO=1）。
                                            if (!execDynamic && !staticLoadSent &&
                                                detectedSlide.get() != 0L &&
                                                (line.contains("interactive root child") ||
                                                    line.contains("ARB_SLIDE="))
                                            ) {
                                                staticLoadSent = true
                                                scope.launch {
                                                    kotlinx.coroutines.delay(1200)
                                                    val mTag = com.Harris.DSH.Arbiter.chainrunner
                                                        .OffsetTableFilter.modelTag()
                                                    val rTag = com.Harris.DSH.Arbiter.chainrunner
                                                        .OffsetTableFilter.releaseTag(
                                                            effectiveProfile.kernel
                                                        )
                                                    val koTbl = java.io.File(
                                                        com.Harris.DSH.Arbiter.chainrunner
                                                            .OffsetTableFilter.runtimeDir(ctx),
                                                        com.Harris.DSH.Arbiter.chainrunner
                                                            .OffsetTableFilter.koTableName(
                                                                mTag, rTag, koFile.name
                                                            ),
                                                    )
                                                    val loader = java.io.File(
                                                        ctx.applicationInfo.nativeLibraryDir,
                                                        "libarbkold.so",
                                                    )
                                                    if (!(koTbl.exists() && koTbl.length() > 0L) ||
                                                        !loader.exists()
                                                    ) {
                                                        exploitLog = exploitLog +
                                                            "❌ 静态加载前置缺失：" +
                                                            "表=${koTbl.exists()} loader=${loader.exists()}"
                                                        logWrite("❌ 静态加载前置缺失")
                                                        return@launch
                                                    }
                                                    val slideHex = detectedSlide.get()
                                                        .toULong().toString(16)
                                                    val c1 = "'${loader.absolutePath}' " +
                                                        "--ko '${koFile.absolutePath}' " +
                                                        "--table '${koTbl.absolutePath}' " +
                                                        "--slide '0x$slideHex' 2>&1"
                                                    exploitLog = exploitLog +
                                                        "→ 调用 KO 加载器（slide=0x$slideHex）"
                                                    logWrite("→ 静态 KO 加载开始")
                                                    ExploitRunner.writeRaw(c1)

                                                    // ── 静态路线必须自己收尾 ──
                                                    //
                                                    // 不能指望 onExit：静态路线 interactive=true，
                                                    // SO 的 child 是 `sh -i`，root shell 一直活着，
                                                    // SO 进程根本不退出 —— onExit 永远等不到。
                                                    // 之前就是因此卡在「提权中」不弹窗。
                                                    //
                                                    // 两条证据任一成立即算成功：
                                                    //  1. libarbkold 自己报 KO_LOAD_PASS 或
                                                    //     KO_FINIT_MODULE result=0
                                                    //  2. root shell 自己数 /proc/modules 得到 >0
                                                    //     （不能用新通道 verify()：此刻 Shevery 被
                                                    //      SO 的 root shell 占着，新开交易拿不到干净输出）
                                                    var koOk = arbkoldOk.get()
                                                    for (i in 1..12) {
                                                        if (koOk) break
                                                        kotlinx.coroutines.delay(1500)
                                                        if (arbkoldOk.get()) { koOk = true; break }
                                                        ExploitRunner.writeRaw(
                                                            "echo '---ARBV---'; " +
                                                                "grep -cE 'kernelsu|kpm|ksu|maplesu' " +
                                                                "/proc/modules 2>/dev/null || true"
                                                        )
                                                        kotlinx.coroutines.delay(1500)
                                                        val n = arbvMod.get()
                                                        if (n > 0) { koOk = true; break }
                                                        logWrite(
                                                            "  静态 KO 验证 $i/12：" +
                                                                "arbkold=${arbkoldOk.get()} " +
                                                                "模块数=${if (n < 0) "未回" else n}"
                                                        )
                                                    }
                                                    // 兜底：root shell 全程没回话时才用独立通道试一次
                                                    if (!koOk) {
                                                        koOk = runCatching {
                                                            com.Harris.DSH.Arbiter.chainrunner
                                                                .ChainEngine.verify()
                                                        }.getOrDefault(false)
                                                        logWrite("  兜底独立通道验证：${if (koOk) "通过" else "未通过"}")
                                                    }

                                                    soFinished = true
                                                    if (koOk) {
                                                        exploitLog = exploitLog +
                                                            "✅ KO 已加载（静态 finit_module 成功）"
                                                        logWrite("✅ KO 已加载（静态）")
                                                        rootGranted = true
                                                        SuBridge.rememberGranted(ctx, true)
                                                        exploiting = true
                                                        exploitState = ExploitUiState.Done
                                                        showSuccessEffect = true
                                                    } else {
                                                        exploitLog = exploitLog +
                                                            "❌ KO 未加载（libarbkold 与 /proc/modules 均未确认）"
                                                        exploitLog = exploitLog +
                                                            "   看上面加载器输出：常见是 KSU_SYM_MISS 或符号表缺字段"
                                                        logWrite("❌ 静态 KO 未加载")
                                                        exploiting = false
                                                        exploitState = ExploitUiState.Done
                                                        exploitFailReason = ExploitFailReason.KoFail
                                                    }
                                                    // 关掉 root shell，否则它会一直挂着占通道
                                                    runCatching { ExploitRunner.stop() }
                                                    // 刷新设备状态，首页三态才会变成「已越狱」
                                                    val sp = withContext(Dispatchers.IO) {
                                                        runCatching { DeviceProbe.probe(ctx, true) }.getOrNull()
                                                    }
                                                    val spm = withContext(Dispatchers.IO) {
                                                        runCatching { PermProbe.probe(ctx) }.getOrNull()
                                                    }
                                                    if (sp != null) profile = sp
                                                    if (spm != null) permState = spm
                                                }
                                            }

                                            // shell 提示符出现 = sh -i 已接管 stdin
                                            if (execDynamic && !lateLoadSent &&
                                                (line.contains("interactive root child") ||
                                                    line.contains("ARB_SLIDE=") ||
                                                    line.trimEnd().endsWith("$ ") ||
                                                    line.trimEnd().endsWith("# "))
                                            ) {
                                                lateLoadSent = true
                                                val kmiStr = runCatching {
                                                    com.Harris.DSH.Arbiter.manager.KsudDetector
                                                        .kmiFromRelease(effectiveProfile.kernel)
                                                }.getOrNull()
                                                val pkg = execManager ?: "com.sukisu.nova"
                                                if (kmiStr != null) {
                                                    val kl = com.Harris.DSH.Arbiter.chainrunner
                                                        .KsudLateLoadExecutor()
                                                    // ksud 藏在管理器的 nativeLibraryDir 里，
                                                    // 名字各家不同（libxeccli.so / libluhetuvuni.so），
                                                    // 必须用内容指纹找，不能按文件名。
                                                    val mgrInfo = runCatching {
                                                        ctx.packageManager.getApplicationInfo(pkg, 0)
                                                    }.getOrNull()
                                                    val ksud = runCatching {
                                                        com.Harris.DSH.Arbiter.manager.KsudDetector
                                                            .find(pkg, pkg, mgrInfo?.nativeLibraryDir)
                                                    }.getOrNull()
                                                    val env = com.Harris.DSH.Arbiter.chainrunner.RouteEnv(
                                                        kmi = kmiStr,
                                                        slide = 0L,
                                                        workDir = ctx.filesDir.absolutePath,
                                                        ksudPath = ksud?.path,
                                                        managerPackage = pkg,
                                                        managerApk = mgrInfo?.sourceDir,
                                                    )
                                                    val check = kl.precheck(env)
                                                    if (check.ready) {
                                                        exploitLog = exploitLog +
                                                            "→ 提取 ksud 并执行 late-load…"
                                                        logWrite("→ late-load 开始")
                                                        // 必须延迟：这两行是 printf 出来的，
                                                        // 此刻 child 还没执行到 execl("/system/bin/sh")，
                                                        // stdin 暂无读者。等它真正变成 sh 再喂命令。
                                                        scope.launch {
                                                            kotlinx.coroutines.delay(1500)
                                                            // 下发前先记一次模块总数：之后只看「有没有变多」，
                                                            // 与模块叫什么名字无关。
                                                            ExploitRunner.writeRaw(
                                                                "echo '---ARBB---'; " +
                                                                    "grep -c '' /proc/modules 2>/dev/null || true"
                                                            )
                                                            kotlinx.coroutines.delay(600)
                                                            kl.commands(env).forEach { c ->
                                                                ExploitRunner.writeRaw(c)
                                                                kotlinx.coroutines.delay(300)
                                                            }
                                                            exploitLog = exploitLog +
                                                                "→ late-load 已下发，等待模块就绪…"
                                                            logWrite("→ late-load 已下发，轮询验证")

                                                            // 轮询验证：让 root shell 自己数模块。
                                                            //
                                                            // 不能用 ChainEngine.verify() 开新通道去查 ——
                                                            // 此刻 Shevery 正被 SO 的 root shell 占着，
                                                            // execFast 新开一次交易拿不到干净输出，
                                                            // 结果就是「模块明明加载了却报未确认」。
                                                            var koOk = false
                                                            for (i in 1..10) {
                                                                ExploitRunner.writeRaw(
                                                                    "echo '---ARBV---'; " +
                                                                        "grep -c '' /proc/modules 2>/dev/null || true"
                                                                )
                                                                kotlinx.coroutines.delay(2000)
                                                                val n = arbvMod.get()
                                                                val base = arbvBase.get()
                                                                // 比基线多出任何一条就算加载成功。
                                                                // 不再按模块名匹配：MapleSU 的模块叫
                                                                // maplesu_ultra_bridge，老正则永远匹配不上。
                                                                if (base >= 0 && n > base) { koOk = true; break }
                                                                logWrite(
                                                                    "  验证 $i/10：模块数=${if (n < 0) "未回" else n}" +
                                                                        " 基线=${if (base < 0) "未回" else base}"
                                                                )
                                                            }
                                                            // 兜底：root shell 没报上来时，再用独立通道试一次
                                                            if (!koOk) {
                                                                koOk = runCatching {
                                                                    com.Harris.DSH.Arbiter.chainrunner
                                                                        .ChainEngine.verify()
                                                                }.getOrDefault(false)
                                                                logWrite("  兜底独立通道验证：${if (koOk) "通过" else "未通过"}")
                                                            }

                                                            soFinished = true
                                                            if (koOk) {
                                                                exploitLog = exploitLog +
                                                                    "✅ KO 已加载（late-load 成功）"
                                                                logWrite("✅ KO 已加载（late-load 成功）")
                                                                // su 此刻必然可用（内核里已有 KSU），
                                                                // 回写授权状态，首页三态才会显示「已授权」
                                                                rootGranted = true
                                                                SuBridge.rememberGranted(ctx, true)
                                                                exploiting = true
                                                                exploitState = ExploitUiState.Done
                                                                showSuccessEffect = true
                                                            } else {
                                                                exploitLog = exploitLog +
                                                                    "⚠ late-load 已下发，但内核侧未确认" +
                                                                    "（ksud 加载可能仍在异步进行，稍后看管理器状态）"
                                                                logWrite("⚠ 内核侧未确认")
                                                                exploitState = ExploitUiState.Done
                                                            }

                                                            // 收尾：关掉会话，否则 root shell 一直挂着
                                                            runCatching { ExploitRunner.stop() }

                                                            // 重新探测设备状态。
                                                            // 不刷新的话「是否越狱 / 永久」还是提权前的旧值，
                                                            // 用户必须重启 App 才能看到，等于检测失效。
                                                            val np = withContext(Dispatchers.IO) {
                                                                runCatching {
                                                                    DeviceProbe.probe(ctx, true)
                                                                }.getOrNull()
                                                            }
                                                            val nps = withContext(Dispatchers.IO) {
                                                                runCatching {
                                                                    PermProbe.probe(ctx)
                                                                }.getOrNull()
                                                            }
                                                            if (np != null) profile = np
                                                            if (nps != null) permState = nps
                                                            exploitLog = exploitLog + "→ 设备状态已刷新"
                                                        }
                                                    } else {
                                                        exploitLog = exploitLog +
                                                            "⚠ late-load 不可用：${check.reason}"
                                                    }
                                                } else {
                                                    exploitLog = exploitLog + "⚠ 无法识别 KMI，跳过 late-load"
                                                }
                                            }
                                        },
                                        onExit = { code ->
                                            scope.launch {
                                                // 交互模式下由 late-load 分支主动收尾并给出结论，
                                                // 之后 stop() 触发的这次 onExit 不应再重复判定
                                                if (soFinished) return@launch
                                                soFinished = true
                                                exploitLog = exploitLog + "→ 进程退出 code=$code"

                                                // ── 第一层：命令到底有没有送进 shell ──
                                                // code=-1 且零输出 = 命令没被执行（env 报错 / 拼接坏了），
                                                // 这和「执行了但提权失败」是两回事，不能塞进同一个失败框
                                                if (code == -1 && soLines == 0) {
                                                    exploitLog = exploitLog + "❌ 提权命令未能执行 —— 这不是提权失败"
                                                    exploitLog = exploitLog + "   shell 没有启动 SO，请对照上面「命令头」检查拼接"
                                                    exploiting = false
                                                    exploitState = ExploitUiState.Done
                                                    exploitFailReason = ExploitFailReason.ExploitFail
                                                    logWrite("# 结论：命令未执行 code=-1")
                                                    logWrite("# " + "-".repeat(50))
                                                    return@launch
                                                }

                                                if (code == 0 && soLines == 0) {
                                                    exploitLog = exploitLog + "⚠ SO 退出码 0，但整条链一行输出都没有"
                                                    exploitLog = exploitLog + "   最常见原因：stdout 不是 tty，被管道全缓冲（攒满 4KB 才 flush）"
                                                    exploitLog = exploitLog + "   用 PTY 通道（Stellar）跑不会有这个问题；pipe 通道（Shevery）可能吞掉输出"
                                                }

                                                // ── 第二层：内核侧独立验证，不信退出码 ──
                                                // 三条强信号任一成立：模块计数>0 / su 真能出 uid=0 / shell 域变 ksu
                                                val loaded = com.Harris.DSH.Arbiter.chainrunner.ChainEngine.verify()

                                                when {
                                                    loaded -> {
                                                        exploitLog = exploitLog + "✅ KO 已加载（内核侧确认：模块/su uid=0/ksu 域 任一命中）"
                                                        exploiting = true
                                                        exploitState = ExploitUiState.Done
                                                        showSuccessEffect = true
                                                    }

                                                    // 动态路线：SO 按设计跳过 KO，root 已拿到，剩下该由管理器接手
                                                    execDynamic && code == 0 -> {
                                                        exploitLog = exploitLog + "⚠ SO 成功退出，但 KO 尚未进内核（动态路线）"
                                                        exploitLog = exploitLog + "   SO 带 ARB_SKIP_KO=1，KO 应由管理器的 ksud late-load"
                                                        exploitLog = exploitLog + "   去终端页的 ROOT 会话执行："
                                                        exploitLog = exploitLog + "   ksud late-load --kmi <KMI> --allow-shell --package-name <管理器包名>"
                                                        exploiting = false
                                                        exploitState = ExploitUiState.Done
                                                    }

                                                    else -> {
                                                        exploiting = false
                                                        exploitState = ExploitUiState.Done
                                                        if (soMiss) {
                                                            // SO 自己报了未命中 —— 这是时序竞争失败，
                                                            // 不是 KO 问题。补救动作是重启后重试。
                                                            exploitLog = exploitLog +
                                                                "❌ 未命中：本轮时序竞争失败，B 未被挡住"
                                                            exploitLog = exploitLog +
                                                                "   切勿直接重试 —— 内核可能残留半改写的链表指针"
                                                            exploitFailReason = ExploitFailReason.Miss
                                                        } else {
                                                            exploitLog = exploitLog +
                                                                "❌ KO 未加载（内核侧三项全未命中）"
                                                            exploitLog = exploitLog +
                                                                "   退出码 code=$code 仅供参考，判据是模块/su/ksu域"
                                                            exploitFailReason = ExploitFailReason.KoFail
                                                        }
                                                    }
                                                }
                                                // 本次提权结束，落盘收尾
                                                logWrite("# " + "-".repeat(50))
                                                logWrite("# 结束 code=$code")
                                            }
                                        },
                                    )
                                    if (!started) log("❌ 无法建立 shell 会话")
                                    else ExploitRunner.exec(cmd)
                                }
                        }

                        // 供「开始提权」按钮二次触发
                        doSelectRef = doSelect

                        ChainCompass(
                            metas = CVE_METAS,
                            states = effectiveProfile.chainStates,
                            notes = effectiveProfile.chainNotes,
                            dedicated = DEDICATED_METAS,
                            kernelRelease = effectiveProfile.kernel,
                            c = c,
                            onSelect = doSelect,
                        )
                    }
                    }
                }
            }
        }

        /* 提权失败弹窗（覆盖层）：展示失败原因 + 重试/补救 */
        /* 未授权无线调试：不跳转，明确告知怎么授权。
           之前只设了状态没有 UI，用户看到的就是「按钮点不动」。 */
        /* 取消提权后的重启提示 */
        if (showRebootHint) {
            ThemeDialog(
                visible = true,
                onDismiss = { showRebootHint = false },
                backdrop = backdrop,
                c = c,
            ) {
                Text("建议立即重启", color = c.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Text(
                    "提权过程中断时，内核里可能残留半改写的定时器对象和链表指针。\n\n" +
                        "继续使用可能出现：应用无法启动、系统卡顿、无故重启。\n\n" +
                        "重启一次即可彻底复原。不要直接再次提权 —— " +
                        "脏状态上跑 UAF 会显著提高内核崩溃概率。",
                    color = c.sub,
                    fontSize = 11.5.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(16.dp))
                ArbButton("知道了", c.accent, Modifier.fillMaxWidth().height(46.dp)) {
                    showRebootHint = false
                }
            }
        }

        /* 免责声明：首次点「开始提权」必须明确同意 */
        if (showDisclaimer) {
            ThemeDialog(
                visible = true,
                onDismiss = { showDisclaimer = false },
                backdrop = backdrop,
                c = c,
            ) {
                Text("开始前请确认", color = c.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Text(
                    "本工具通过内核漏洞获取 root 权限。这类操作有真实风险：\n\n" +
                        "· 提权失败可能导致内核 panic 并自动重启\n" +
                        "· 反复触发漏洞有损伤内存的可能，所以本工具不会自动重试\n" +
                        "· 成功加载内核模块后，设备状态与 root 管理器深度绑定\n" +
                        "· 系统更新、恢复出厂、刷机都可能让权限失效\n\n" +
                        "请确认你了解上述后果，并自行承担风险。",
                    color = c.sub,
                    fontSize = 11.5.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.weight(1f).height(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (c.isDark) Color(0x14FFFFFF) else Color(0x0F1E3A5F))
                            .clickable { showDisclaimer = false },
                        contentAlignment = Alignment.Center,
                    ) { Text("取消", color = c.sub, fontSize = 13.sp) }

                    ArbButton("我已了解，继续", c.accent, Modifier.weight(1.5f).height(46.dp)) {
                        disclaimerAccepted = true
                        showDisclaimer = false
                        showRoutePicker = true
                    }
                }
            }
        }

        /* 路线选择：动态（管理器 late-load）/ 静态（SO finit_module） */
        if (showRoutePicker) {
            // 扫描已安装管理器：设备上同时装多个是常态，而一次提权只能有一个
            // 管理器接管 KO，所以必须让用户明确指定，不能替他猜。
            var managers by remember { mutableStateOf<List<RootManager>>(emptyList()) }
            var scanning by remember { mutableStateOf(true) }
            var localKmi by remember { mutableStateOf<String?>(null) }
            // 标准 KMI 全集：用来画「这个管理器覆盖了几档」，
            // 而不是只回答「本机能不能用」—— 新管理器常常只编了 4~6 档
            val allKmis = remember {
                runCatching {
                    com.Harris.DSH.Arbiter.chainrunner.KsudKmi.all()
                }.getOrDefault(emptyList())
            }
            LaunchedEffect(Unit) {
                managers = withContext(Dispatchers.IO) {
                    runCatching { ManagerDetector.detect(ctx) }.getOrDefault(emptyList())
                }
                localKmi = runCatching {
                    com.Harris.DSH.Arbiter.manager.KsudDetector.kmiFromRelease(
                        System.getProperty("os.version").orEmpty()
                    )
                }.getOrNull()
                if (execManager == null && managers.isNotEmpty()) {
                    execManager = managers.first().packageName
                }
                scanning = false
            }
            ThemeDialog(
                visible = true,
                onDismiss = { showRoutePicker = false },
                backdrop = backdrop,
                c = c,
            ) {
                Text("选择加载方式", color = c.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "决定内核模块怎么进内核。不确定就保持「动态」。",
                    color = c.sub, fontSize = 11.sp,
                )
                Spacer(Modifier.height(14.dp))

                // 动态路线能不能选，取决于「所选管理器的 APK 里有没有 KO」。
                // 这是运行时探测出来的（ManagerScanner 扫 APK），不靠写死的名单。
                val mgrCaps = remember {
                    runCatching {
                        com.Harris.DSH.Arbiter.manager.ManagerScanner(ctx).scan()
                            .managers.associate { it.packageName to it.capability }
                    }.getOrDefault(emptyMap())
                }
                val selCap = execManager?.let { mgrCaps[it] }
                val dynamicBlocked = execManager != null && when (selCap) {
                    com.Harris.DSH.Arbiter.manager.ManagerScanner.Capability.Both,
                    com.Harris.DSH.Arbiter.manager.ManagerScanner.Capability.DynamicOnly -> false
                    else -> true
                }
                val dynamicNote = when {
                    !dynamicBlocked -> null
                    selCap == null -> "读不到该管理器的包信息（未安装或不可见）"
                    selCap == com.Harris.DSH.Arbiter.manager.ManagerScanner.Capability.StaticOnly ->
                        "该管理器没有 ksud，无法执行 late-load；请改用「静态 · 自带 KO」"
                    else -> "该管理器 APK 内没有本机 KMI 的 KO，late-load 无法投放；请改用「静态 · 自带 KO」"
                }

                // 关键：先选了「动态」、之后才挑到不支持动态的管理器时，
                // 光禁用选项不够 —— 选中状态还留在动态上，执行时才发现走不通。
                // 这里直接切回静态，保证「选中的路线」永远是可执行的。
                LaunchedEffect(dynamicBlocked) {
                    if (dynamicBlocked && execDynamic) execDynamic = false
                }

                RouteOption(
                    c = c,
                    title = "动态 · 管理器 late-load",
                    badge = "推荐",
                    desc = "调用管理器自带的 ksud 加载官方 KO。不需要偏移表，换机型零适配成本。",
                    selected = execDynamic && !dynamicBlocked,
                    enabled = !dynamicBlocked,
                    disabledNote = dynamicNote,
                ) {
                    // 特殊链只支持静态；管理器不支持动态时同样不生效
                    if (selectedChain?.id?.startsWith("dedicated:") != true && !dynamicBlocked) {
                        execDynamic = true
                    }
                }

                Spacer(Modifier.height(10.dp))

                RouteOption(
                    c = c,
                    title = "静态 · 自带 KO",
                    badge = null,
                    desc = "由独立的 KO 加载器（libarbkold）读偏移表填符号后 finit_module，" +
                        "SO 全程不参与。要求内核表精确匹配，可控性最高。",
                    selected = !execDynamic,
                ) { execDynamic = false }

                Spacer(Modifier.height(14.dp))

                /* 目标管理器 */
                Text("目标管理器", color = c.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text(
                    "提权后由它接管 KO 加载。装了多个时只能选一个。",
                    color = c.sub, fontSize = 9.5.sp, lineHeight = 14.sp,
                )
                Spacer(Modifier.height(8.dp))

                when {
                    scanning -> Text(
                        "正在扫描已安装的管理器…",
                        color = c.sub, fontSize = 10.5.sp,
                    )

                    managers.isEmpty() -> Text(
                        "没有检测到已安装的 root 管理器。静态路线需要先装一个，动态路线需要它的 ksud。",
                        color = WARN, fontSize = 10.5.sp, lineHeight = 15.sp,
                    )

                    else -> managers.forEach { m ->
                        // 静态能力必须按「本机 KMI 有没有对应 KO」判定。
                        // 光看它在不在静态管理器名单里是不够的 —— 名单里有名字 ≠ 有 KO，
                        // SukiSU Nova / Next 这类目前就是「收录但缺 KO」。
                        val sup = com.Harris.DSH.Arbiter.manager.StaticManagerCatalog.find(m.packageName)
                        // 本机 KMI 那一档的 KO 是否真的躺在沙盒里（不是「名义上支持」）
                        val kmiForSup = localKmi
                        val staticKo = if (sup != null && kmiForSup != null)
                            com.Harris.DSH.Arbiter.chainrunner.KoStore
                                .genericKo(ctx, sup.pkg, kmiForSup)
                                ?.takeIf { it.exists() && it.length() > 0 }
                                ?.name
                        else null
                        // KO 与管理器版本**强绑定**：新版管理器会校验内核模块版本，
                        // 拿旧版 KO 去加载会被直接拒绝并提示「需要更新内核」。
                        // 所以只认 requiredVersion 精确相同的版本，不宽松放行。
                        val needVer = sup?.requiredVersion
                        // 统一走 versionMatches：各家 versionName 格式差异极大
                        // （V3.0.0-R1 / v3.3.1 / v31457-ddce6f8a），
                        // 直接前缀比较会把 Nova 这种带修订后缀的判成不符。
                        val versionOk = com.Harris.DSH.Arbiter.manager.StaticManagerCatalog
                            .versionMatches(m.version, needVer)
                        ManagerPickRow(
                            m = m,
                            c = c,
                            selected = execManager == m.packageName,
                            staticKo = staticKo,
                            staticKnown = sup != null,
                            // 动态路线由管理器的 ksud 自己加载 KO，
                            // 我们这侧的「KO 版本要求」与它无关，不该在动态下提示。
                            requiredVersion = if (execDynamic) null else needVer,
                            versionOk = versionOk,
                            coveredKmis = sup?.let {
                                com.Harris.DSH.Arbiter.chainrunner.KoStore
                                    .availableKmis(ctx, it.pkg).toSet()
                            }.orEmpty(),
                            allKmis = allKmis,
                            localKmi = localKmi,
                        ) { execManager = m.packageName }
                        Spacer(Modifier.height(6.dp))
                    }
                }

                // 选了静态路线、但选中的管理器在本机 KMI 下没有 KO：这一步就该拦住。
                // 放行的话后面必然在 finit_module 阶段失败，用户还以为是漏洞链不行。
                val selSup = execManager?.let {
                    com.Harris.DSH.Arbiter.manager.StaticManagerCatalog.find(it)
                }
                val kmiForSel = localKmi
                val selStaticKo = if (selSup != null && kmiForSel != null)
                    com.Harris.DSH.Arbiter.chainrunner.KoStore
                        .genericKo(ctx, selSup.pkg, kmiForSel)
                        ?.takeIf { it.exists() && it.length() > 0 }
                        ?.name
                else null
                val selMgr = managers.firstOrNull { it.packageName == execManager }
                val selNeedVer = selSup?.requiredVersion
                val selVersionOk = com.Harris.DSH.Arbiter.manager.StaticManagerCatalog
                    .versionMatches(selMgr?.version, selNeedVer)
                val staticBlocked = !execDynamic && execManager != null &&
                    (selStaticKo == null || !selVersionOk)

                if (staticBlocked) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (selStaticKo == null) {
                            "静态路线要求该管理器在本机 KMI（${localKmi ?: "未识别"}）下有 KO，" +
                                "当前没有。装官版 KernelSU，或者改选动态路线。"
                        } else {
                            "该 KO 只适用于管理器 v${selNeedVer}，当前装的是 " +
                                "v${selMgr?.version ?: "未知"}。版本不符会被管理器拒绝" +
                                "（提示需要更新内核），请换成对应版本或改走动态路线。"
                        },
                        color = RED, fontSize = 10.sp, lineHeight = 15.sp,
                    )
                }

                Spacer(Modifier.height(8.dp))
                ArbButton(
                    when {
                        staticBlocked -> "静态 KO 缺失"
                        managers.isEmpty() -> "仍然继续，去选链"
                        else -> "下一步：选择链"
                    },
                    if (staticBlocked) c.sub else c.accent,
                    Modifier.fillMaxWidth().height(46.dp),
                ) {
                    if (staticBlocked) return@ArbButton
                    showRoutePicker = false
                    preflightDone = false
                    preflightOk = false
                    // 选完管理器就生成偏移表 —— 独立于提权流程，
                    // 等到前置检查再生成会把 6MB 解压 + 筛选的耗时算进「开始提权」的等待里。
                    tablePreparing = true
                    tableReady = false
                    tablePrepMsg = "解压整机全量符号表…"
                    scope.launch {
                        val model = com.Harris.DSH.Arbiter.chainrunner
                            .OffsetTableFilter.modelTag()
                        val release = com.Harris.DSH.Arbiter.chainrunner
                            .OffsetTableFilter.releaseTag(effectiveProfile.kernel)
                        val res = withContext(Dispatchers.IO) {
                            runCatching {
                                com.Harris.DSH.Arbiter.chainrunner.OffsetTableFilter
                                    .ensureSources(ctx, model, release)
                                    ?: error("全量符号表解压失败")
                                // 模板：优先按本机内核精确匹配，找不到就用第一张
                                val all = com.Harris.DSH.Arbiter.chainrunner.KernelTableStore
                                    .listAll(ctx).values.flatten()
                                // 模板必须与内核精确匹配：DP_* 结构偏移按内核版本来的，
                                // 拿别的机型的表会生成「结构偏移错」的提权表（可能直接崩内核）。
                                val tpl = all.firstOrNull {
                                    effectiveProfile.kernel.startsWith(it.release)
                                } ?: error(
                                    "没有与内核 ${effectiveProfile.kernel} 匹配的模板表，" +
                                        "拒绝用其他机型的结构偏移"
                                )
                                val (_, explMissing) =
                                    com.Harris.DSH.Arbiter.chainrunner.OffsetTableFilter
                                        .prepareExploitOnly(
                                            ctx, model, release,
                                            java.io.File(tpl.path).readText(),
                                        )
                                if (explMissing.isNotEmpty()) {
                                    error(
                                        "提权表缺 ${explMissing.size} 个关键符号：" +
                                            explMissing.take(3).joinToString()
                                    )
                                }
                                // 静态路线：KO 表也在这一步筛好，别拖到「开始提权」之后。
                                // 这样两张表任何一张生成失败，都会在覆盖层里当场报出来，
                                // 而不是等用户点了提权才发现。
                                if (!execDynamic) {
                                    val pkg = execManager
                                    val kmi = localKmi
                                    if (pkg != null && kmi != null) {
                                        val ko = com.Harris.DSH.Arbiter.chainrunner.KoStore
                                            .genericKo(ctx, pkg, kmi)
                                        if (ko == null || !ko.exists()) {
                                            error("管理器 $pkg 在 $kmi 档没有 KO")
                                        }
                                        val prep = com.Harris.DSH.Arbiter.chainrunner
                                            .OffsetTableFilter.prepareKoOnly(ctx, model, release, ko)
                                        if (prep.missing.isNotEmpty()) {
                                            error(
                                                "KO 表缺 ${prep.missing.size} 个符号：" +
                                                    prep.missing.take(3).joinToString()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        tablePreparing = false
                        if (res.isSuccess) {
                            tableReady = true
                            tablePrepMsg =
                                if (execDynamic) "提权表已就绪" else "提权表 + KO 表已就绪"
                            showChainPicker = true
                        } else {
                            tablePrepMsg = "生成失败：${res.exceptionOrNull()?.message}"
                        }
                    }
                }
            }
        }

        /* 偏移表生成中：独立覆盖层，生成完才继续下一步。
           6MB 全量表解压 + 筛选约 1~2 秒，不给反馈会被当成卡死。 */
        if (tablePreparing) {
            ThemeDialog(
                visible = true,
                onDismiss = { /* 生成中不允许关闭 */ },
                backdrop = backdrop,
                c = c,
            ) {
                Text(
                    "正在准备偏移表",
                    color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "整机全量符号表按本机内核筛选，生成提权表与 KO 表。只需一次。",
                    color = c.sub, fontSize = 11.sp, lineHeight = 16.sp,
                )
                Spacer(Modifier.height(16.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(34.dp),
                        color = c.accent,
                        strokeWidth = 3.dp,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    tablePrepMsg,
                    color = c.sub, fontSize = 11.5.sp,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }

        if (pendingShizukuPrompt) {
            ThemeDialog(
                visible = true,
                onDismiss = { pendingShizukuPrompt = false },
                backdrop = backdrop,
                c = c,
            ) {
                Text("需要无线调试授权", color = c.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Text(
                    "提权链需要以 shell 身份（uid 2000）运行，所以必须先开启无线调试并授权。",
                    color = c.sub, fontSize = 12.sp, lineHeight = 18.sp,
                )
                Spacer(Modifier.height(10.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(c.accent.copy(alpha = 0.08f))
                        .padding(12.dp)
                ) {
                    Text("步骤", color = c.sub, fontSize = 10.5.sp)
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "1. 设置 → 开发者选项 → 无线调试（开启）\n" +
                        "2. 返回 Arbiter，点下方「去授权」\n" +
                        "3. 授权后状态会自动刷新",
                        color = c.text, fontSize = 11.5.sp, lineHeight = 18.sp,
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ArbButton("知道了", c.accent, Modifier.fillMaxWidth().height(44.dp)) {
                        pendingShizukuPrompt = false
                    }
                }
            }
        }

        exploitFailReason?.let { reason ->
            ExploitFailDialog(
                reason = reason,
                backdrop = backdrop,
                c = c,
                onBack = {
                    exploitFailReason = null
                    exploitState = ExploitUiState.Idle
                },
            )
        }

        /* 提权成功动效（覆盖层）：短暂展示后自动消失 */
        AnimatedVisibility(
            visible = showSuccessEffect,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(320)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            ExploitSuccessEffect(
                    visible = true,
                    c = c,
                    // 必须跟着用户实际选的管理器走：提权用的是哪家，就跳哪家。
                    // 原来取的是「扫描到的第一个」，未必是用户选的那个 —— 跳错应用。
                    managerPackage = execManager ?: runCatching {
                        if (profile.managerInstalled) {
                            com.Harris.DSH.Arbiter.manager.ManagerScanner(ctx).scan()
                                .managers.firstOrNull()?.packageName
                        } else null
                    }.getOrNull(),
                    managerLabel = execManager?.let { pk ->
                        com.Harris.DSH.Arbiter.manager.StaticManagerCatalog.find(pk)?.label ?: pk
                    } ?: profile.managerName,
                    detail = "内核 ${profile.kernel}",
                )
        }
        }
    }
}

/* ---------------- 通用组件 ---------------- */

/**
 * 路线选择卡片：标题 + 徽标 + 说明，整块可点。
 *
 * 用整块可点而不是小圆点，因为这里只有两个选项，
 * 让用户点哪都能选中，比要求精确点中单选圈可靠。
 */
@Composable
fun RouteOption(
    c: ArbColors,
    title: String,
    badge: String?,
    desc: String,
    selected: Boolean,
    /** 不可用时置灰并拦掉点击，同时用 [disabledNote] 说明原因。 */
    enabled: Boolean = true,
    disabledNote: String? = null,
    onClick: () -> Unit,
) {
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) c.accent.copy(alpha = 0.12f)
                else if (c.isDark) Color(0x14FFFFFF) else Color(0x0A1E3A5F)
            )
            .border(
                1.dp,
                if (selected) c.accent.copy(alpha = 0.55f) else c.sub.copy(alpha = 0.20f),
                RoundedCornerShape(16.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(14.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    color = if (enabled) c.text else c.sub.copy(alpha = 0.55f),
                    fontSize = 13.sp, fontWeight = FontWeight.Bold,
                )
                if (badge != null) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(8.dp))
                            .background(c.accent.copy(alpha = 0.16f))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(badge, color = c.accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(18.dp).clip(CircleShape)
                        .background(if (selected) c.accent else c.sub.copy(alpha = 0.18f))
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                desc,
                color = if (enabled) c.sub else c.sub.copy(alpha = 0.45f),
                fontSize = 10.5.sp, lineHeight = 16.sp,
            )
            if (!enabled && disabledNote != null) {
                Spacer(Modifier.height(6.dp))
                Text(disabledNote, color = WARN, fontSize = 10.sp, lineHeight = 15.sp)
            }
        }
    }
}

/**
 * 管理器选择行。
 *
 * 设备上同时装多个管理器很常见（SukiSU / XEC / KernelSU Next…），
 * 而一次提权只能由其中一个接管 KO，所以必须显式选，不能替用户猜。
 */
@Composable
fun ManagerPickRow(
    m: RootManager,
    c: ArbColors,
    selected: Boolean,
    /** 本机 KMI 对应的 KO 资源名；非空才表示静态路线真的能用 */
    staticKo: String?,
    /** 是否被静态支持目录收录（收录也可能缺 KO） */
    staticKnown: Boolean,
    /** 静态 KO 支持的管理器版本；null = 不限 */
    requiredVersion: String?,
    /** 已装版本是否与 KO 要求的版本一致 */
    versionOk: Boolean,
    /** 该管理器实际提供 KO 的 KMI 集合 */
    coveredKmis: Set<String>,
    /** 标准 KMI 全集，用来表达覆盖率 */
    allKmis: List<String>,
    /** 本机 KMI，会在覆盖条上高亮 */
    localKmi: String?,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) c.accent.copy(alpha = 0.12f)
                else if (c.isDark) Color(0x10FFFFFF) else Color(0x0A1E3A5F)
            )
            .border(
                1.dp,
                if (selected) c.accent.copy(alpha = 0.55f) else c.sub.copy(alpha = 0.18f),
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(26.dp).clip(RoundedCornerShape(8.dp))
                .background(c.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                m.label.take(1).uppercase(),
                color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                m.label, color = c.text, fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                buildString {
                    append(m.packageName)
                    if (m.version.isNotBlank()) append(" · v").append(m.version)
                },
                color = c.sub, fontSize = 9.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // 能力标注：说的是「真的有没有 KO」，不是「在不在名单里」
            Text(
                when {
                    staticKo != null && !versionOk ->
                        "KO 版本不符：需 v$requiredVersion，已装 v${m.version}"
                    staticKo != null -> "静态 KO 就绪 · $staticKo"
                    staticKnown -> "仅动态（本机没有对应 KO）"
                    else -> "未收录静态支持"
                },
                color = when {
                    staticKo != null && !versionOk -> RED
                    staticKo != null -> Color(0xFF34C759)
                    staticKnown -> WARN
                    else -> c.sub.copy(alpha = 0.7f)
                },
                fontSize = 9.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // 覆盖率：一格一个标准 KMI，绿 = 有 KO，描边 = 本机这一档
            if (allKmis.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                KmiCoverageBar(
                    covered = coveredKmis,
                    all = allKmis,
                    localKmi = localKmi,
                    c = c,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.size(16.dp).clip(CircleShape)
                .background(if (selected) c.accent else c.sub.copy(alpha = 0.18f))
        )
    }
}

/**
 * KMI 覆盖率指示条。
 *
 * 一格一个标准 KMI：绿色 = 该管理器提供了这一档的 KO，描边 = 本机这一档。
 * 之所以要画出来：新出的管理器常常只编了 4~6 档，
 * 光看「支持 / 不支持」会让人以为它满 8 档都能用。
 */
@Composable
fun KmiCoverageBar(
    covered: Set<String>,
    all: List<String>,
    localKmi: String?,
    c: ArbColors,
) {
    val okGreen = Color(0xFF34C759)
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(30)
        shown = true
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        all.forEachIndexed { i, kmi ->
            val hit = kmi in covered
            val isLocal = kmi == localKmi
            val a by animateFloatAsState(
                targetValue = if (shown) 1f else 0f,
                animationSpec = tween(180, delayMillis = i * 22),
                label = "kmiCell$i",
            )
            Box(
                Modifier
                    .graphicsLayer { this.alpha = a }
                    .height(7.dp)
                    .width(11.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (hit) okGreen else c.sub.copy(alpha = 0.20f))
                    .then(
                        if (isLocal) {
                            Modifier.border(1.dp, c.text.copy(alpha = 0.75f), RoundedCornerShape(2.dp))
                        } else Modifier
                    )
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            "${covered.size}/${all.size} KMI",
            color = if (covered.isNotEmpty()) okGreen else c.sub.copy(alpha = 0.7f),
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        if (localKmi != null) {
            Spacer(Modifier.width(5.dp))
            Text(
                if (localKmi in covered) "本机命中" else "本机未覆盖",
                color = if (localKmi in covered) okGreen else RED,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun ArbCard(
    backdrop: Backdrop,
    c: ArbColors,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val style = LocalThemeStyle.current
    val shape = RoundedCornerShape(24.dp)
    ThemeSurface(style, backdrop, c, shape, modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
            content = content
        )
    }
}

/** 可折叠区块 */
@Composable
fun CollapsibleCard(
    backdrop: Backdrop,
    c: ArbColors,
    title: String,
    subtitle: String,
    initiallyExpanded: Boolean = false,
    forceExpand: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    LaunchedEffect(forceExpand) { if (forceExpand) expanded = true }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(260, easing = FastOutSlowInEasing)
    )
    val shape = RoundedCornerShape(24.dp)
    val style = LocalThemeStyle.current

    ThemeSurface(style, backdrop, c, shape, Modifier.fillMaxWidth()) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable { expanded = !expanded }
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(2.dp))
                    Text(subtitle, color = c.sub, fontSize = 10.5.sp)
                }
                Text(
                    "▾", color = c.sub, fontSize = 14.sp,
                    modifier = Modifier.rotate(rotation)
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                    expandVertically(
                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                        expandFrom = Alignment.Top
                    ),
                exit = fadeOut(tween(130, easing = FastOutSlowInEasing)) +
                    shrinkVertically(
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                        shrinkTowards = Alignment.Top
                    )
            ) {
                Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 20.dp)) {
                    Divider(c)
                    Spacer(Modifier.height(10.dp))
                    content()
                }
            }
        }
    }
}

@Composable
fun ArbButton(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // 按压反馈走渲染层（graphicsLayer）：缩放不触发重组/布局，
    // spring 刚度高、响应快，120Hz 下每帧都能跟上手指。
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 3000f),
        label = "arbButtonScale",
    )
    // 禁用态不做成"灰色死块"：保留品牌色但整体压暗，让用户知道它是"还没到时间"而非"坏了"
    val btnAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.38f,
        animationSpec = tween(220),
        label = "arbButtonAlpha",
    )
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = btnAlpha
            }
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(accent.copy(alpha = 0.18f), ACCENT2.copy(alpha = 0.16f))
                )
            )
            .border(
                1.dp,
                Brush.horizontalGradient(
                    listOf(accent.copy(alpha = 0.55f), ACCENT2.copy(alpha = 0.45f))
                ),
                RoundedCornerShape(18.dp)
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun StateTag(state: ChainState, c: ArbColors) {
    // 四色语义由用户明确定义，不得混用：
    //   绿 可用 / 橙 未适配 / 红 不支持 / 灰 开发中
    // 注意：Ready 不能用主题强调色——强调色在不同主题下是青绿/青蓝/橙，
    // 会让「可用」在纸张主题里变成橙色，与「未适配」混淆。
    val GREEN_OK = Color(0xFF34C759)
    val GRAY_DEV = Color(0xFF8E8E93)
    val color = when (state) {
        ChainState.Ready -> GREEN_OK
        ChainState.NotPorted -> WARN          // 橙
        ChainState.Fixed -> RED               // 红：已修复 = 不支持
        ChainState.Unsupported -> RED         // 红
        ChainState.InDevelopment -> GRAY_DEV  // 灰
    }
    Box(
        Modifier.clip(RoundedCornerShape(9.dp))
            .background(color.copy(alpha = 0.13f))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(state.label, color = color, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun Divider(c: ArbColors) {
    Box(
        Modifier.fillMaxWidth().height(1.dp)
            .background(if (c.isDark) Color(0x1AFFFFFF) else Color(0x111E3A5F))
    )
}

/* ---------------- 首页 ---------------- */

/**
 * 设备型号的可读名称 —— 全部从系统读，不维护对照表。
 *
 * 踩过的坑：`Build.MODEL` 在小米这类设备上**就是内部编号**（`2604FRK1EC`），
 * 拼 `MANUFACTURER + MODEL` 会得到「Xiaomi 2604FRK1EC」，看着像乱码。
 * 真正的市场名在 `ro.product.marketname`（Android 14+ 暴露为 `Build.MARKETING_NAME`）。
 *
 * 优先级：
 *  1. `Build.MARKETING_NAME`（API 34+）
 *  2. 系统属性 `ro.product.marketname` / `ro.product.odm.marketname`
 *  3. `BRAND + MODEL`，但 MODEL 若是纯编号就只用 BRAND
 *  4. 设备代号（`Build.DEVICE`）
 */
fun deviceModelName(): String {
    // 1) Android 14+ 的市场名
    runCatching {
        val f = android.os.Build::class.java.getField("MARKETING_NAME")
        val v = f.get(null) as? String
        if (!v.isNullOrBlank()) return tidyName(v)
    }

    // 2) 老系统直接读属性
    for (k in listOf("ro.product.marketname", "ro.product.odm.marketname")) {
        readSystemProp(k)?.let { if (it.isNotBlank()) return tidyName(it) }
    }

    // 3) 品牌 + 型号；型号是内部编号时只用品牌，否则会出现「Xiaomi 2604FRK1EC」
    val brand = android.os.Build.BRAND.orEmpty().trim()
    val model = android.os.Build.MODEL.orEmpty().trim()
    val modelLooksLikeCode = model.isNotEmpty() && model.matches(Regex("^[A-Z0-9._-]+$"))
    val composed = when {
        model.isBlank() || modelLooksLikeCode -> brand
        brand.isBlank() -> model
        else -> "$brand $model"
    }.trim()
    if (composed.isNotEmpty()) return tidyName(composed)

    // 4) 最后退回设备代号
    return android.os.Build.DEVICE.orEmpty().trim()
}

/** 读系统属性（`android.os.SystemProperties` 是隐藏 API，反射调用，失败返回 null）。 */
private fun readSystemProp(key: String): String? = runCatching {
    val c = Class.forName("android.os.SystemProperties")
    val m = c.getMethod("get", String::class.java)
    (m.invoke(null, key) as? String)?.trim()
}.getOrNull()

/** 去掉括注、合并多余空格。 */
private fun tidyName(s: String): String =
    s.replace(Regex("[（(].*?[)）]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

/**
 * 首页那行要显示的内容：机型名 +（编号）。
 *
 * 机型名拿不到时只显示编号，不编造。
 */
fun deviceDisplayName(code: String): String {
    if (code.isBlank()) return "未知设备"
    val name = runCatching { deviceModelName() }.getOrDefault("")
    return when {
        name.isBlank() -> code
        name.equals(code, ignoreCase = true) -> code
        else -> "$name（$code）"
    }
}

/**
 * 首页入场动画是否已经播过。
 *
 * 只在进程内首次进入首页时播一次：切回来重播的话，首帧要同时启动十几个
 * animateFloatAsState / animateDpAsState，肉眼就是「切页卡一下」。
 */
private var homeEnteredOnce = false

@Composable
fun HomeTab(
    backdrop: Backdrop,
    c: ArbColors,
    profile: DeviceProfile,
    systemLoad: SystemLoad,
    /** 管理器是否已给本 App 授权 root（决定首页 root 胶囊的三态） */
    rootGranted: Boolean = false,
    exploiting: Boolean = false,
    exploitState: ExploitUiState = ExploitUiState.Idle,
    exploitLog: List<String> = emptyList(),
    onOpenKernel: () -> Unit = {},
    onRequestRoot: () -> Unit = {},
    onRequestShizuku: () -> Unit = {},
    onCancelExploit: () -> Unit = {},
    onBackFromExploit: () -> Unit = {},
  /** 首页「开始提权」：先查授权，再开轮盘。与 onRequestRoot（终端 su 请求）区分。 */
  onStartExploit: () -> Unit = {},
  onOpenChainPicker: () -> Unit = {},
  // 两阶段流程：已选配置 + 前置检查结果
  selectedChain: CveMeta? = null,
  routeText: String = "",
  managerText: String = "",
  preflightDone: Boolean = false,
  preflightOk: Boolean = false,
  onEditSelection: () -> Unit = {},
) {
    // 设备预热门禁：未到硬门槛（8 分钟）禁止开始提权，避免点了之后内核 panic。
    // 每秒刷新一次，倒计时才能走。
    var warmup by remember { mutableStateOf(readWarmup()) }
    LaunchedEffect(Unit) {
        while (true) {
            // 2.5 秒而不是 1 秒：WarmupInfo 里含 uptimeSec，每秒变一次就会让
            // 整个首页重组一次；切页动画正好撞上就掉一帧。倒计时文案跳 2.5 秒无感。
            kotlinx.coroutines.delay(2500)
            warmup = readWarmup()
        }
    }

    // 入场动画：整页元素依次淡入上浮，避免「啪」一下全出现
    var entered by remember { mutableStateOf(homeEnteredOnce) }
    LaunchedEffect(Unit) {
        if (!homeEnteredOnce) {
            kotlinx.coroutines.delay(40)
            entered = true
            homeEnteredOnce = true
        }
    }
    val readyCount = profile.chainStates.values.count { it == ChainState.Ready }
    val notPorted = profile.chainStates.values.count { it == ChainState.NotPorted }
    val fixedCount = profile.chainStates.values.count { it == ChainState.Fixed }
    // 提权准备进度：Shizuku 0.35 + root 提权 0.45 + 管理器 0.20
    val (readinessItems, readiness) = readinessOf(profile, inProgress = exploiting)

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, bottom = 116.dp)
    ) {
        /* ── Hero：状态仪表盘 ── */
        AnimatedVisibility(
            visible = entered,
            enter = fadeIn(tween(280)) + slideInVertically(tween(320)) { it / 10 },
        ) {
            ArbCard(backdrop, c) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Arbiter",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.text,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text("设备 · ${deviceDisplayName(profile.model)}", color = c.sub, fontSize = 11.sp)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            profile.rootMode.label,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (profile.hasRoot) c.accent else c.text,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            profile.rootMode.detail,
                            color = c.sub,
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    // 已提权时不再显示准备度百分比：显示 65% 与「已越狱」矛盾
                    StatusRing(
                        progress = if (profile.hasRoot) 1f else readiness,
                        centerText = if (profile.hasRoot) "\u221E" else "${(readiness * 100).toInt()}%",
                        centerSub = if (profile.hasRoot) profile.rootMode.label else "准备",
                        c = c,
                        infinite = profile.hasRoot,
                    )
                }

                Spacer(Modifier.height(14.dp))

                // 指标胶囊：横向滚动，不占纵向空间
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        MetricChip(
                            "Shizuku",
                            if (profile.shizukuReady) "已授权" else "未授权",
                            profile.shizukuReady, c
                        )
                    }
                    item {
                        // root 授权三态：这个胶囊判断的是「管理器有没有给本 App 授权 root」，
                        // 不是「设备有没有 root」。所以没授权时不能亮绿。
                        val okGreen = Color(0xFF34C759)
                        // root 授权四态（设备态 → 授权态，逐级递进）：
                        //   1 未安装管理器：PackageManager 里找不到任何白名单包
                        //   2 已安装未激活：装了，但内核态 root 没生效（管理器没接管）
                        //   3 已激活未授权：root 生效了，但本 App 还没拿到 su 授权
                        //   4 已授权：可正常用全功能终端
                        // 「已安装」看 managerInstalled，「已激活」看 hasRoot —— 两者不能混。
                        val (rootText, rootTint) = when {
                            !profile.managerInstalled && !profile.hasRoot ->
                                "未安装管理器" to RED
                            profile.managerInstalled && !profile.hasRoot ->
                                "${profile.managerName ?: "管理器"} · 未激活" to RED
                            !rootGranted ->
                                "${profile.managerName ?: profile.rootManager ?: "管理器"} · 未授权" to WARN
                            else ->
                                "${profile.rootManager ?: profile.managerName ?: "管理器"} · 已授权" to okGreen
                        }
                        MetricChip(
                            "root",
                            rootText,
                            rootGranted,
                            c,
                            tint = rootTint,
                        )
                    }
                    item {
                        MetricChip(
                            "安全补丁",
                            profile.securityPatch.ifBlank { "未知" },
                            true, c
                        )
                    }
                    item {
                        MetricChip(
                            "漏洞链",
                            "$readyCount 可用 · $notPorted 待适配",
                            readyCount > 0, c
                        )
                    }
                    item {
                        MetricChip(
                            "架构",
                            profile.arch,
                            true, c
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // 提权准备明细：解释环上百分比的构成，未授权项可点击前往
                ReadinessDetail(readinessItems, c, onRequestShizuku)

                Spacer(Modifier.height(14.dp))

                // 系统负载：提权前参考（时序竞争类漏洞对负载敏感）
                LoadBar(systemLoad, c)

                Spacer(Modifier.height(12.dp))

                // 内核识别入口（点击进详情）
                KernelClickRow(profile, c, onOpenKernel)

                // 已选提权配置：点这一行重新打开罗盘，可换链 / 换路线
                if (selectedChain != null) {
                    Spacer(Modifier.height(12.dp))
                    SelectedConfigBar(
                        c = c,
                        chain = selectedChain,
                        route = routeText,
                        manager = managerText,
                        preflightDone = preflightDone,
                        preflightOk = preflightOk,
                        onClick = onEditSelection,
                    )
                }

                Spacer(Modifier.height(14.dp))
                if (profile.hasRoot) {
                    // 已提权：不能只剩一个静态提示，否则轮盘（查看提权链）就进不去了。
                    // 保留一个入口按钮，用户仍能查看各链状态。
                    Box(
                        Modifier.fillMaxWidth().height(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.accent.copy(alpha = 0.12f))
                            .border(1.dp, c.accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "已获取 root · ${profile.rootMode.label}",
                            color = c.accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    /* 预热未达标时：卡片解释原因 + 倒计时环，按钮置灰但保留品牌色 */
                    WarmupGateCard(warmup, c)
                    // 无条件留间距：之前是条件性的，条件不满足时预热框会和按钮贴在一起
                    Spacer(Modifier.height(12.dp))
                    val busy = exploitState == ExploitUiState.Running
                    ArbButton(
                        label = when {
                            busy -> "正在提权…"
                            !warmup.canStart -> "还需预热 ${warmup.remainingText()}"
                            selectedChain != null && preflightDone && preflightOk -> "开始提权（执行）"
                            selectedChain != null -> "重新检查"
                            else -> "开始提权"
                        },
                        accent = c.accent,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        // 运行中禁用，避免重复触发导致两个 SO 抢同一个内核对象
                        enabled = warmup.canStart && !busy,
                    ) {
                        onStartExploit()
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        /* ── 第二个元件：提权链 ↔ 提权日志（提权中/完成时切换） ── */
        AnimatedContent(
            // 前置检查完成就把「提权链介绍」换成「日志卡」——
            // 用户选完路线后应该立刻看到检查结果，而不是还盯着一串链名
            targetState = exploitState == ExploitUiState.Idle && !preflightDone,
            transitionSpec = {
                // 同样禁用尺寸动画：链列表和日志卡高度差很大，
                // 默认的 spring 尺寸动画会逐帧测量，表现就是「顶替时动效掉帧」
                (fadeIn(tween(240)) togetherWith fadeOut(tween(160))).using(null)
            },
            label = "exploitLog",
        ) { showChains ->
            if (showChains) {
                // 正常：提权链
                ArbCard(backdrop, c) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("提权链", color = c.sub, fontSize = 13.sp)
                        Text(
                            "$readyCount 可用 · $fixedCount 已修复",
                            color = if (readyCount > 0) c.accent else c.sub,
                            fontSize = 10.5.sp
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    // 首页链列表的进场动画开关
                    var revealHome by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { revealHome = true }
                    // 提权页：完整展示（带状态、可跳转），与首页的轻量列表区分开
                    // 首页轻量链列表：只列存在的链，不显示状态（状态在「提权」页看）
                    val allChains = buildList {
                        CVE_METAS.forEach { add(it.id.substringAfterLast("-") to it.title) }
                        DEDICATED_METAS.forEach {
                            add("XRING-" + it.cve.substringAfterLast("-") to "玄戒 O1")
                        }
                    }
                    allChains.forEachIndexed { i, (code, desc) ->
                        val a by animateFloatAsState(
                            if (revealHome) 1f else 0f,
                            tween(currentMotion().mediumMs, delayMillis = i * 55, easing = currentMotion().enterEasing),
                            label = "homeChainA$i",
                        )
                        val dy by animateDpAsState(
                            if (revealHome) 0.dp else 10.dp,
                            tween(currentMotion().mediumMs, delayMillis = i * 55, easing = currentMotion().enterEasing),
                            label = "homeChainD$i",
                        )
                        Row(
                            Modifier.fillMaxWidth()
                                .graphicsLayer { alpha = a }
                                .offset(y = dy)
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(5.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.5f)))
                            Spacer(Modifier.width(9.dp))
                            Text(code, color = c.text, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.weight(1f))
                            Text(
                                desc, color = c.sub.copy(alpha = 0.75f), fontSize = 10.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else {
                ExploitLogCard(
                    logs = exploitLog,
                    c = c,
                    state = exploitState,
                    onCancel = onCancelExploit,
                    onBack = onBackFromExploit,
                )
            }
        }
    }
}

/**
 * 已选提权配置条。
 *
 * 把「这次要用哪条链 / 哪条路线 / 哪个管理器」摆在首页最显眼的位置，
 * 因为这三项决定后面能不能成功，执行前必须能一眼复核。
 * 整条可点 → 重新打开罗盘换链；重新选链会重跑前置检查。
 */
@Composable
fun SelectedConfigBar(
    c: ArbColors,
    chain: CveMeta,
    route: String,
    manager: String,
    preflightDone: Boolean,
    preflightOk: Boolean,
    onClick: () -> Unit,
) {
    val okGreen = Color(0xFF34C759)
    val statusColor = when {
        !preflightDone -> c.sub
        preflightOk -> okGreen
        else -> RED
    }
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(statusColor.copy(alpha = 0.10f))
            .border(1.dp, statusColor.copy(alpha = 0.40f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(statusColor))
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (chain.id.startsWith("dedicated:")) chain.title else chain.id,
                color = c.text, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "$route · $manager",
                color = c.sub, fontSize = 9.5.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                when {
                    !preflightDone -> "前置检查进行中…"
                    preflightOk -> "前置检查通过"
                    else -> "前置检查未通过"
                },
                color = statusColor, fontSize = 9.5.sp, fontWeight = FontWeight.Medium,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text("更换 ›", color = c.accent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun WarmupGateCard(warmup: WarmupInfo, c: ArbColors) {
    val blocked = !warmup.canStart
    val tone = when (warmup.level) {
        WarmupLevel.Ready -> c.accent
        WarmupLevel.SuggestWait -> WARN
        WarmupLevel.TooEarly -> RED
        WarmupLevel.Unknown -> c.sub
    }
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(tone.copy(alpha = 0.10f))
            .border(1.dp, tone.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
                val mins = (warmup.remainingSec + 59) / 60
                Text(
                    if (blocked) "${mins}′" else "OK",
                    color = tone,
                    fontSize = if (blocked) 14.sp else 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    warmup.title,
                    color = tone,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    warmup.detail,
                    color = c.sub,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
        }
    }

@Composable
fun StatusRing(
    progress: Float,
    centerText: String,
    centerSub: String,
    c: ArbColors,
    size: androidx.compose.ui.unit.Dp = 78.dp,
    /** true = 已提权，中心显示彩色无穷符号。 */
    infinite: Boolean = false,
) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 900f),
        label = "statusRing",
    )
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 6.dp.toPx()
            val inset = stroke / 2
            val arenaSize = androidx.compose.ui.geometry.Size(
                this.size.width - stroke, this.size.height - stroke
            )
            // 底弧
            drawArc(
                color = c.sub.copy(alpha = 0.16f),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = arenaSize,
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = stroke,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                ),
            )
            // 进度弧：渐变从主色到次色
            if (animated > 0.001f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(c.accent, ACCENT2, c.accent),
                        center = center,
                    ),
                    startAngle = 135f,
                    sweepAngle = 270f * animated,
                    useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                    size = arenaSize,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = stroke,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    ),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (infinite) {
                // 已提权：彩色无穷符号，比百分比更有存在感
                Text(
                    centerText,
                    style = androidx.compose.ui.text.TextStyle(
                        brush = androidx.compose.ui.graphics.Brush.linearGradient(
                            listOf(
                                Color(0xFF5EEAD4), Color(0xFF5BC8FF),
                                Color(0xFFA78BFA), Color(0xFFF472B6), Color(0xFF5EEAD4),
                            )
                        ),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            } else {
                Text(
                    centerText,
                    color = c.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(centerSub, color = c.sub, fontSize = 8.5.sp)
        }
    }
}

/** 提权准备明细：解释环上百分比的构成；Shizuku 未授权时可点击前往授权 */
@Composable
fun ReadinessDetail(
    items: List<ReadinessItem>,
    c: ArbColors,
    onRequestShizuku: () -> Unit,
) {
    val missing = items.filter { !it.ok }
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (c.isDark) Color(0x0EFFFFFF) else Color(0x081E3A5F))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        items.forEachIndexed { i, item ->
            if (i > 0) Spacer(Modifier.height(7.dp))
            val tappable = !item.ok && item.name.startsWith("Shizuku")
            Row(
                Modifier.fillMaxWidth()
                    .then(
                        if (tappable) Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onRequestShizuku() }
                        else Modifier
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(6.dp).clip(RoundedCornerShape(3.dp))
                        .background(if (item.ok) c.accent else c.sub.copy(alpha = 0.3f))
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    item.name,
                    color = if (item.ok) c.text else c.sub,
                    fontSize = 11.sp
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "${(item.weight * 100).toInt()}%",
                    color = c.sub.copy(alpha = 0.7f), fontSize = 9.5.sp
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    item.statusLabel,
                    color = when {
                        item.ok -> c.accent
                        item.inProgress -> WARN
                        else -> c.sub
                    },
                    fontSize = 9.5.sp,
                    fontWeight = if (item.ok) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
        if (missing.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                "缺少 ${missing.size} 项 · 百分比 = 已完成项权重之和",
                color = c.sub.copy(alpha = 0.65f), fontSize = 9.sp
            )
        }
    }
}

/** 系统负载条 + 提权建议 */
@Composable
fun LoadBar(load: SystemLoad, c: ArbColors) {
    val color = when (load.level) {
        LoadLevel.Low -> c.accent
        LoadLevel.Medium -> WARN
        LoadLevel.High -> RED
    }
    val anim by animateFloatAsState(
        targetValue = load.overall.coerceIn(0f, 1f),
        animationSpec = tween(700),
        label = "loadBar",
    )
    Column {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("系统负载", color = c.sub, fontSize = 9.5.sp)
                Spacer(Modifier.width(6.dp))
                Text(
                    load.cpu?.let { "CPU ${(it * 100).toInt()}%" }
                        ?: "CPU ${load.cpuNote ?: "需授权"}",
                    color = if (load.cpuAvailable) c.sub.copy(alpha = 0.6f) else WARN.copy(alpha = 0.75f),
                    fontSize = 8.5.sp
                )
                Spacer(Modifier.width(6.dp))
                Text("· 内存 ${(load.mem * 100).toInt()}%", color = c.sub.copy(alpha = 0.6f), fontSize = 8.5.sp)
            }
            Text(
                "${load.percentText} · ${load.level.label}",
                color = color, fontSize = 10.sp, fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier.fillMaxWidth().height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(c.sub.copy(alpha = 0.14f))
        ) {
            Box(
                Modifier.fillMaxWidth(anim.coerceIn(0.02f, 1f)).fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.65f), color)))
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            if (load.readyForExploit) "负载适合，可以直接开始提权"
            else "负载偏高，建议降到 45% 以下再提权（时序竞争类漏洞对负载敏感）",
            color = if (load.readyForExploit) c.sub else WARN,
            fontSize = 9.5.sp,
            lineHeight = 13.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (load.cpuAvailable) "综合 = CPU×60% + 内存×40%"
            else "当前仅统计内存 · 授权 Shizuku 后可读取 CPU",
            color = c.sub.copy(alpha = 0.5f),
            fontSize = 8.5.sp,
        )
    }
}

/** 横向滚动指标胶囊 */
@Composable
fun MetricChip(
    title: String,
    value: String,
    ok: Boolean,
    c: ArbColors,
    /** 覆盖状态色（用于三态场景，如 root 授权：红/橙/绿）。为 null 时按 ok 二态取色。 */
    tint: Color? = null,
) {
    val dotColor = tint ?: if (ok) c.accent else WARN
    val textColor = if (tint != null) c.text else if (ok) c.text else WARN
    Row(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (c.isDark) Color(0x12FFFFFF) else Color(0x0C1E3A5F))
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(6.dp).clip(RoundedCornerShape(3.dp))
                .background(dotColor)
        )
        Spacer(Modifier.width(7.dp))
        Column {
            Text(title, color = c.sub, fontSize = 9.sp)
            Spacer(Modifier.height(2.dp))
            Text(
                value,
                color = textColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

/** 环境检测指标格 */
@Composable
fun MetricTile(
    title: String,
    value: String,
    ok: Boolean,
    c: ArbColors,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (c.isDark) Color(0x10FFFFFF) else Color(0x0A1E3A5F))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(6.dp).clip(RoundedCornerShape(3.dp))
                    .background(if (ok) c.accent else WARN)
            )
            Spacer(Modifier.width(6.dp))
            Text(title, color = c.sub, fontSize = 9.5.sp)
        }
        Spacer(Modifier.height(5.dp))
        Text(
            value,
            color = if (ok) c.text else WARN,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            lineHeight = 15.sp,
        )
    }
}

/** root 模式徽章 */
@Composable
fun RootModeBadge(mode: RootMode, c: ArbColors) {
    val color = when (mode) {
        RootMode.None -> c.sub
        RootMode.Temp -> WARN
        RootMode.Lkm -> c.accent
        RootMode.Gki -> c.accent
        RootMode.Apatch -> c.accent
        RootMode.Jailbreak -> WARN
        RootMode.Permanent -> c.accent
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.13f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            when (mode) {
                RootMode.None -> "未提权"
                RootMode.Temp -> "临时"
                RootMode.Lkm -> "LKM"
                RootMode.Gki -> "GKI 永久"
                RootMode.Apatch -> "APatch"
                RootMode.Jailbreak -> "已越狱"
                RootMode.Permanent -> "已解锁"
            },
            color = color, fontSize = 10.sp, fontWeight = FontWeight.SemiBold
        )
    }
}

/** 内核行：简短版本 + 点击进详情（避免长内核串挤压布局） */
@Composable
fun KernelClickRow(profile: DeviceProfile, c: ArbColors, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(6.dp).clip(RoundedCornerShape(3.dp))
                .background(c.accent.copy(alpha = 0.8f))
        )
        Spacer(Modifier.width(9.dp))
        Text("内核识别", color = c.text, fontSize = 13.5.sp)
        Spacer(Modifier.weight(1f))
        Text(
            shortKernel(profile.kernel),
            color = c.accent, fontSize = 12.5.sp,
            fontFamily = KernelFont, maxLines = 1
        )
        Spacer(Modifier.width(7.dp))
        Text("›", color = c.sub, fontSize = 15.sp)
    }
}

/**
 * 内核短显示：版本号 + 后续真实字符几个 + 省略号（如 6.12.69-and…）。
 * 版本号本身动态来自设备，不写死。
 */
fun shortKernel(full: String): String {
    val v = Regex("""^(\d+\.\d+\.\d+)""").find(full)?.value
    if (v == null) return if (full.length > 14) full.take(14) + "…" else full
    val rest = full.removePrefix(v)
    if (rest.isEmpty()) return v
    return v + rest.take(5) + "…"
}

@Composable
fun CheckRow(label: String, value: String, ok: Boolean, c: ArbColors) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(6.dp).clip(RoundedCornerShape(3.dp))
                    .background((if (ok) c.accent else WARN).copy(alpha = 0.8f))
            )
            Spacer(Modifier.width(9.dp))
            Text(label, color = c.text, fontSize = 13.5.sp)
        }
        Text(
            value,
            color = if (ok) c.accent else WARN,
            fontSize = 12.sp,
            fontFamily = KernelFont,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun InfoRow(name: String, value: String, valueColor: Color, textColor: Color) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(6.dp).clip(RoundedCornerShape(3.dp))
                    .background(valueColor.copy(alpha = 0.75f))
            )
            Spacer(Modifier.width(9.dp))
            Text(name, color = textColor, fontSize = 14.5.sp)
        }
        Text(value, color = valueColor, fontSize = 13.5.sp)
    }
}

@Composable
fun ChainRow(
    meta: CveMeta,
    state: ChainState,
    note: String,
    c: ArbColors,
    onJump: (() -> Unit)?
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (meta.id.startsWith("dedicated:")) meta.title else meta.id, color = c.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text("${meta.title} · ${meta.kernelRange}", color = c.sub, fontSize = 11.5.sp, fontFamily = KernelFont)
            }
            StateTag(state, c)
        }
        if (note.isNotBlank()) {
            Spacer(Modifier.height(5.dp))
            Text(note, color = c.sub.copy(alpha = 0.85f), fontSize = 10.5.sp, lineHeight = 15.sp)
        }
        // 只有「内核范围内可用但未适配」才提供镜像解析跳转；
        // 已修复/不支持/已适配都不显示
        if (state == ChainState.NotPorted && onJump != null) {
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.clip(RoundedCornerShape(10.dp))
                    .background(c.accent.copy(alpha = 0.12f))
                    .border(1.dp, c.accent.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .clickable { onJump() }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("跳转镜像解析 · 确认内核偏移 →", color = c.accent, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/* ---------------- 提权 ---------------- */

@Composable
fun ExploitTab(
    backdrop: Backdrop,
    c: ArbColors,
    profile: DeviceProfile,
    permState: SpecialPermState,
    onOpenSpecialPerm: () -> Unit,
    onJumpImageTool: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, bottom = 116.dp)
    ) {
        /* 特殊权限接口（提权软件最核心的入口，放最上面） */
        ArbCard(backdrop, c) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .clickable { onOpenSpecialPerm() },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("特殊权限接口", color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "无线调试 ${permState.installedChannels} 个渠道 · Root ${permState.root.size} 条路径",
                        color = c.sub, fontSize = 11.sp
                    )
                }
                Text("›", color = c.accent, fontSize = 20.sp)
            }
            Spacer(Modifier.height(10.dp))
            Divider(c)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                PermChannel.entries.forEach { ch ->
                    val installed = permState.wireless.any { it.channel == ch && it.installed }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(6.dp).clip(RoundedCornerShape(3.dp))
                                .background(if (installed) c.accent else c.sub.copy(alpha = 0.4f))
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(ch.label, color = if (installed) c.text else c.sub, fontSize = 10.5.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        /* 提权链概览（首页专用）：只列存在的链，不显示状态 —— 状态在「提权」页看。
           这样首页信息更轻，两个页面也不重复。 */
        ArbCard(backdrop, c) {
            val motion = currentMotion()
            var reveal by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { reveal = true }

            // (主标识, 副说明)
            Text("提权链", color = c.sub, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            Text("完整状态 · 未适配的链可跳转镜像解析", color = c.sub.copy(alpha = 0.6f), fontSize = 10.sp)
            Spacer(Modifier.height(10.dp))

            // 提权页：完整列表（带状态标签、可跳转），与首页的轻量概览区分
            CVE_METAS.forEachIndexed { i, meta ->
                if (i > 0) Divider(c)
                ChainRow(
                    meta,
                    profile.chainStates[meta.id] ?: ChainState.Unsupported,
                    profile.chainNotes[meta.id] ?: "",
                    c, onJump = onJumpImageTool,
                )
            }
            // 专用机型链：开发中，无跳转入口（自研 SoC 不走通用镜像解析）
            DEDICATED_METAS.forEach { d ->
                Divider(c)
                ChainRow(
                    CveMeta(
                        id = "dedicated:${d.apk}",
                        title = "XRING-${d.cve.substringAfterLast('-')}",
                        kernelRange = "自研 SoC",
                        adapted = false,
                        canJump = false,
                        inDevelopment = true,
                    ),
                    d.state,
                    "${d.name} · ${d.note}",
                    c, onJump = null,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        /* 管理器：折叠（动态 + 静态清单） */
        ManagerSection(backdrop, c)
    }
}

@Composable
fun ManagerSection(backdrop: Backdrop, c: ArbColors) {
    val ctx = LocalContext.current
    // 枚举所有已安装应用很慢，异步跑
    var managers by remember { mutableStateOf<List<RootManager>>(emptyList()) }
    // 能力分类：动态 / 静态 / 两者 / 动态缺 KO（XEC 那类）
    var caps by remember {
        mutableStateOf<Map<String, com.Harris.DSH.Arbiter.manager.ManagerScanner.Capability>>(emptyMap())
    }
    LaunchedEffect(Unit) {
        managers = withContext(Dispatchers.IO) { ManagerDetector.detect(ctx) }
        caps = withContext(Dispatchers.IO) {
            runCatching {
                com.Harris.DSH.Arbiter.manager.ManagerScanner(ctx).scan()
                    .managers.associate { it.packageName to it.capability }
            }.getOrDefault(emptyMap())
        }
    }
    val installed = managers.map { it.packageName }.toSet()
    val notInstalled = STATIC_MANAGERS.entries.filter { it.key !in installed }

    CollapsibleCard(
        backdrop = backdrop,
        c = c,
        title = "管理器",
        subtitle = "已装 ${managers.size} · 静态支持 ${STATIC_MANAGERS.size} 个（点击展开）",
        initiallyExpanded = managers.isNotEmpty()
    ) {
        if (managers.isEmpty()) {
            Text("未检测到已安装的 root 管理器", color = c.sub, fontSize = 12.sp)
        } else {
            Text("已安装", color = c.sub, fontSize = 10.5.sp)
            Spacer(Modifier.height(8.dp))
            // 2 列卡片墙（不用整行长条）
            managers.chunked(2).forEach { pair ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { m ->
                        ManagerCard(m, c, caps[m.packageName], Modifier.weight(1f))
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        if (notInstalled.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Divider(c)
            Spacer(Modifier.height(10.dp))
            StaticSupportList(c, installed)
        }
    }
}

/**
 * 静态管理器支持清单。
 *
 * 展开后显示「本机 KMI 有没有对应的 KO」—— 这才是用户真正要判断的事。
 * 原来的横向胶囊只能放下一个名字，把最关键的 KO 状态藏起来了。
 */
@Composable
fun StaticSupportList(c: ArbColors, installed: Set<String>) {
    val ctx = LocalContext.current
    val kernelRelease = remember {
        runCatching { System.getProperty("os.version") }.getOrNull().orEmpty()
    }
    val kmi = remember(kernelRelease) {
        runCatching { com.Harris.DSH.Arbiter.manager.KsudDetector.kmiFromRelease(kernelRelease) }
            .getOrNull()
    }
    var openPkg by remember { mutableStateOf<String?>(null) }

    val items = remember(installed) {
        com.Harris.DSH.Arbiter.manager.StaticManagerCatalog.SUPPORTS
            .filter { it.pkg !in installed }
    }

    if (items.isEmpty()) {
        Text("所有支持的管理器都已安装", color = c.sub, fontSize = 11.sp)
        return
    }

    val okGreen = Color(0xFF34C759)

    Column(Modifier.fillMaxWidth()) {
        Text("可安装 · 静态支持", color = c.sub, fontSize = 10.5.sp)
        Spacer(Modifier.height(4.dp))
        Text(
            if (kmi != null) "本机 KMI：$kmi" else "未能识别本机 KMI",
            color = c.sub.copy(alpha = 0.75f), fontSize = 9.5.sp, fontFamily = KernelFont,
        )
        Spacer(Modifier.height(8.dp))

        items.forEach { sup ->
            val isOpen = openPkg == sup.pkg
            val state = sup.state
            val statusColor = when (state) {
                com.Harris.DSH.Arbiter.manager.StaticManagerCatalog.State.Ready -> okGreen
                com.Harris.DSH.Arbiter.manager.StaticManagerCatalog.State.KoMissing -> WARN
                else -> c.sub
            }
            // 本机这个 KMI 有没有 KO（查沙盒里真实存在的文件）
            val localKo = if (kmi != null)
                com.Harris.DSH.Arbiter.chainrunner.KoStore
                    .genericKo(ctx, sup.pkg, kmi)
                    ?.takeIf { it.exists() && it.length() > 0 }
                    ?.name
            else null

            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (c.isDark) Color(0x12FFFFFF) else Color(0x0A1E3A5F))
                    .border(1.dp, c.sub.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                    .clickable { openPkg = if (isOpen) null else sup.pkg }
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(statusColor))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        sup.label, color = c.text, fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        state.label, color = statusColor,
                        fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                    )
                }

                if (isOpen) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "版本：${sup.requiredVersion ?: "不限（未验证）"}",
                        color = c.sub, fontSize = 10.5.sp, fontFamily = KernelFont,
                    )
                    if (sup.note.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            sup.note, color = c.sub.copy(alpha = 0.85f),
                            fontSize = 10.5.sp, lineHeight = 15.sp,
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    val haveKmis = com.Harris.DSH.Arbiter.chainrunner.KoStore
                        .availableKmis(ctx, sup.pkg)
                    Text(
                        when {
                            localKo != null -> "本机 KO：$localKo"
                            haveKmis.isEmpty() -> "本机 KO：这个管理器还没有任何 KO"
                            else -> "本机 KO：没有 $kmi 对应的版本（已有 ${haveKmis.size} 个 KMI）"
                        },
                        color = if (localKo != null) okGreen else WARN,
                        fontSize = 10.5.sp, lineHeight = 15.sp,
                    )

                    if (sup.githubUrl != null || sup.mirrorUrl != null) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            sup.githubUrl?.let { url -> SmallLink("GitHub", c) { openUrl(ctx, url) } }
                            sup.mirrorUrl?.let { url -> SmallLink("镜像", c) { openUrl(ctx, url) } }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SmallLink(label: String, c: ArbColors, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(9.dp))
            .background(c.accent.copy(alpha = 0.13f))
            .border(1.dp, c.accent.copy(alpha = 0.35f), RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(label, color = c.accent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
    }
}

private fun openUrl(ctx: android.content.Context, url: String) {
    runCatching {
        ctx.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/** 管理器卡片（2 列墙用） */
@Composable
fun ManagerCard(m: RootManager, c: ArbColors, capability: com.Harris.DSH.Arbiter.manager.ManagerScanner.Capability? = null, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (c.isDark) Color(0x1A101827) else Color(0x55FFFFFF))
            .border(1.dp, c.accent.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (m.icon != null) {
                Image(
                    bitmap = m.icon, contentDescription = null,
                    modifier = Modifier.size(32.dp).clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    Modifier.size(32.dp).clip(RoundedCornerShape(10.dp))
                        .background(c.accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) { Text("?", color = c.accent, fontSize = 13.sp) }
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    m.label, color = c.text, fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "v${m.version.ifBlank { "?" }}", color = c.sub, fontSize = 9.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                // 能力标签：动态 / 静态 / 两者 / 动态缺 KO
                if (capability != null) {
                    Spacer(Modifier.height(3.dp))
                    val (tagColor, tagText) = when (capability) {
                        com.Harris.DSH.Arbiter.manager.ManagerScanner.Capability.Both ->
                            c.accent to "动态+静态"
                        com.Harris.DSH.Arbiter.manager.ManagerScanner.Capability.DynamicOnly ->
                            c.accent to "仅动态"
                        com.Harris.DSH.Arbiter.manager.ManagerScanner.Capability.StaticOnly ->
                            c.sub to "仅静态"
                        com.Harris.DSH.Arbiter.manager.ManagerScanner.Capability.DynamicNoKo ->
                            WARN to "动态缺 KO"
                    }
                    Box(
                        Modifier.clip(RoundedCornerShape(6.dp))
                            .background(tagColor.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(tagText, color = tagColor, fontSize = 8.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(5.dp).clip(RoundedCornerShape(2.5.dp))
                    .background(c.accent)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                if (m.isStatic) "静态支持" else "动态识别",
                color = c.sub, fontSize = 9.sp
            )
        }
    }
}

/** 未安装管理器的胶囊标签 */
@Composable
fun InstallChip(label: String, c: ArbColors) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.sub.copy(alpha = 0.07f))
            .border(1.dp, c.sub.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, color = c.sub, fontSize = 10.sp)
    }
}

@Composable
fun DedicatedRow(meta: DedicatedMeta, matched: Boolean, c: ArbColors) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(meta.name, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(3.dp))
            Text("${meta.apk} · ${meta.pkg}", color = c.sub, fontSize = 10.5.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier.clip(RoundedCornerShape(9.dp))
                .background((if (matched) c.accent else c.sub).copy(alpha = 0.13f))
                .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Text(
                if (matched) "当前机型" else "未匹配",
                color = if (matched) c.accent else c.sub, fontSize = 10.5.sp
            )
        }
    }
}

@Composable
fun ManagerRow(m: RootManager, c: ArbColors) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (c.isDark) Color(0x1F101827) else Color(0x66FFFFFF))
            .border(1.dp, if (c.isDark) Color(0x2E223148) else Color(0x33FFFFFF), RoundedCornerShape(18.dp)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (m.icon != null) {
            Image(
                bitmap = m.icon, contentDescription = null,
                modifier = Modifier.padding(start = 12.dp).size(40.dp).clip(RoundedCornerShape(13.dp))
            )
        } else {
            Box(
                Modifier.padding(start = 12.dp).size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(c.accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) { Text("?", color = c.accent, fontSize = 15.sp) }
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(m.label, color = c.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                if (m.isStatic) "已安装 v${m.version.ifBlank { "?" }}" else "动态识别 v${m.version.ifBlank { "?" }}",
                color = c.sub, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            Modifier.height(56.dp).width(70.dp)
                .clip(RoundedCornerShape(0.dp, 18.dp, 18.dp, 0.dp))
                .background(Brush.horizontalGradient(listOf(c.accent.copy(alpha = 0.16f), ACCENT2.copy(alpha = 0.16f)))),
            contentAlignment = Alignment.Center
        ) { Text("打开", color = c.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
fun StaticManagerRow(pkg: String, label: String, installed: Boolean, c: ArbColors) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(pkg, color = c.sub, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (installed) {
            Box(
                Modifier.clip(RoundedCornerShape(9.dp))
                    .background(c.accent.copy(alpha = 0.13f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) { Text("已安装", color = c.accent, fontSize = 10.5.sp) }
        } else {
            Box(
                Modifier.clip(RoundedCornerShape(9.dp))
                    .background(if (c.isDark) Color(0x1FFFFFFF) else Color(0x0F1E3A5F))
                    .border(1.dp, c.accent.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                    .clickable { }
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) { Text("安装", color = c.accent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

/* ---------------- 终端（日志 + 输入 + 镜像解析 + 导出） ---------------- */

/* ---------------- 真终端（termlib） ---------------- */

@Composable
fun RealTerminal(
    c: ArbColors,
    mode: TerminalMode,
    rootGranted: Boolean,
    modifier: Modifier = Modifier,
) {
    val emulator = remember { TerminalHolder.ensureEmulator() }

    if (emulator == null) {
        Text("终端初始化失败", color = RED, fontSize = 12.sp)
        return
    }

    LaunchedEffect(mode, rootGranted) {
        val r = TerminalHolder.switchSession(mode) { bytes -> emulator.writeInput(bytes) }

        // 真的重建了会话才清屏；沿用旧会话时保留现场，否则切页回来历史会消失
        if (!r.reused) emulator.writeInput("\u001b[2J\u001b[H".toByteArray())

        if (r.ok) {
            val label = when (mode) {
                TerminalMode.AppShell -> "SH"
                TerminalMode.AdbShell -> "ADB (uid 2000)"
                TerminalMode.Root -> "ROOT"
            }
            emulator.writeInput(
                "\u001b[36m[Arbiter] $label · ${r.provider} 就绪\u001b[0m\r\n".toByteArray()
            )
        } else {
            // 精确说明哪一家、为什么不行，不再笼统提示「检查是否授权」
            emulator.writeInput("\u001b[31m[启动失败] ${r.reason}\u001b[0m\r\n".toByteArray())
        }
    }

    org.connectbot.terminal.Terminal(
        terminalEmulator = emulator,
        modifier = modifier.fillMaxSize(),
        backgroundColor = Color.Transparent,
        foregroundColor = Color(0xFFD8E2F0),
        selectionBackgroundColor = Color(0x553B82F6),
    )
}

@Composable
fun TerminalTab(
    backdrop: Backdrop,
    c: ArbColors,
    logs: MutableList<LogEntry>,
    openImageTool: Boolean,
    onImageToolConsumed: () -> Unit,
    rootGranted: Boolean = false,
    onRequestRoot: () -> Unit = {},
    mode: TerminalMode = TerminalMode.AppShell,
    onModeChange: (TerminalMode) -> Unit = {},
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var exportMsg by remember { mutableStateOf<String?>(null) }
    // 命令历史（最近 50 条，最新的在最前）
    val history = remember { mutableStateListOf<String>() }
    var showHistory by remember { mutableStateOf(false) }
    // true = 真终端，false = 日志列表
    var terminalView by remember { mutableStateOf(true) }

    LaunchedEffect(openImageTool) { if (openImageTool) onImageToolConsumed() }

    /**
     * 统一的命令入口。
     *
     * 真终端挂着会话时把命令**写进 PTY** —— 这才是多轮交互：
     * `cd /data/local/tmp` 之后下一条命令还在那个目录，`export` 也真的生效。
     *
     * 只有日志视图、或者会话根本没起来时，才退回「一次性执行」。
     * 之前这里无条件走 `executor.exec(cmd)`，每敲一条都开新进程，
     * 所以 `cd` 无效、环境变量不保留，本质不是终端。
     */
    fun runCommand(cmd: String) {
        val trimmed = cmd.trim()
        if (trimmed.isEmpty()) return

        history.remove(trimmed)
        history.add(0, trimmed)
        if (history.size > 50) history.removeAt(history.lastIndex)

        if (terminalView && TerminalHolder.hasLiveSession()) {
            // 注意用 \n 不是 \r：只有 Stellar 那条是真 PTY（有行规程，CR 会被转成 NL），
            // 本地 sh 和 Shevery 都是 pipe，没有行规程 —— 写 \r 根本不触发行结束，
            // 命令会一直堆在缓冲区里不执行。
            TerminalHolder.echoCommand(trimmed)
            TerminalHolder.write((trimmed + "\n").toByteArray())
            return
        }

        if (running) return
        val executor = TerminalModes.executorFor(mode)
        logs += LogEntry("${executor.prompt} $trimmed", LogKind.Cmd)
        running = true
        scope.launch {
            val out = withContext(Dispatchers.IO) { executor.exec(trimmed) }
            out.lines().forEach { line ->
                if (line.isNotBlank()) logs += LogEntry(line, classifyLine(line))
            }
            if (out.isBlank()) logs += LogEntry("(无输出)", LogKind.Info)
            running = false
        }
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding()
            // 键盘弹起时整页上移。没有这行时软键盘会盖住底部输入框，
            // 用户完全看不到自己在输入什么（edge-to-edge 下键盘不会自动推窗口）。
            .imePadding()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp)
    ) {
        /* 镜像解析工具（折叠，默认展开） */
        CollapsibleCard(
            backdrop = backdrop, c = c,
            title = "本地镜像解析",
            subtitle = "识别 boot / init_boot / vbmeta / dtbo / super / sparse",
            initiallyExpanded = false,
            forceExpand = openImageTool
        ) {
            ImageToolContent(c)
        }

        Spacer(Modifier.height(10.dp))

        /* 视图切换：真终端 / 日志 */
        Row(
            Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(true to "终端", false to "日志").forEach { (isTerm, label) ->
                val active = terminalView == isTerm
                Box(
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) c.accent.copy(alpha = 0.16f) else Color.Transparent)
                        .border(
                            1.dp,
                            if (active) c.accent.copy(alpha = 0.5f) else c.sub.copy(alpha = 0.2f),
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { terminalView = isTerm }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        color = if (active) c.accent else c.sub,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        Box(Modifier.fillMaxWidth().weight(1f)) {
        Crossfade(
            targetState = terminalView,
            animationSpec = androidx.compose.animation.core.tween(220),
            label = "termview"
        ) { isTerm ->
        if (isTerm) {
            /* 真终端 */
            Box(
                Modifier.fillMaxSize()
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (c.isDark) Color(0xFF0B1220) else Color(0xFF0F172A))
            ) {
                RealTerminal(c, mode, rootGranted, Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp))
            }
        } else {
        /* 日志区 */
        Box(
            Modifier.fillMaxSize()
                .clip(RoundedCornerShape(20.dp))
                .background(if (c.isDark) Color(0xCC0B1220) else Color(0xE60F172A))
                .border(1.dp, if (c.isDark) Color(0x2E223148) else Color(0x33FFFFFF), RoundedCornerShape(20.dp))
        ) {
            if (logs.isEmpty()) {
                Text("终端输出会显示在这里", color = Color(0xFF6E7C93), fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.Center))
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    // 只渲染最近 300 条，避免长日志卡顿
                    val visible = if (logs.size > 300) logs.takeLast(300) else logs
                    visible.forEach { e ->
                        Text(
                            e.text,
                            color = when (e.kind) {
                                LogKind.Cmd -> Color(0xFF5EEAD4)    // 青：命令
                                LogKind.Ok -> Color(0xFF4ADE80)     // 绿：成功
                                LogKind.Warn -> Color(0xFFFACC15)   // 黄：警告
                                LogKind.Err -> Color(0xFFFF7B7B)    // 红：错误
                                LogKind.Info -> Color(0xFF9FB3D1)   // 灰蓝：信息
                            },
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            fontFamily = TerminalFont
                        )
                    }
                }
            }
        }
        }   // 闭合 if (isTerm)
        }   // 闭合 Crossfade
        }   // 闭合外层 Box

        Spacer(Modifier.height(10.dp))

        /* 模式切换：SH / ADB / ROOT */
        Row(
            Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TerminalMode.entries.forEach { m ->
                val available = TerminalModes.isAvailable(m, rootGranted)
                val selected = m == mode
                Box(
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            when {
                                selected -> c.accent.copy(alpha = 0.18f)
                                else -> if (c.isDark) Color(0x14FFFFFF) else Color(0x0A1E3A5F)
                            }
                        )
                        .border(
                            1.dp,
                            when {
                                selected -> c.accent.copy(alpha = 0.55f)
                                else -> c.sub.copy(alpha = 0.22f)
                            },
                            RoundedCornerShape(11.dp)
                        )
                        .clickable {
                            if (available) {
                                onModeChange(m)
                            } else {
                                when (m) {
                                    TerminalMode.AdbShell ->
                                        (ctx as? android.app.Activity)?.let {
                                            ShizukuExecutor.requestPermission(it, SHIZUKU_PERM_REQUEST)
                                        }
                                    TerminalMode.Root -> onRequestRoot()
                                    else -> {}
                                }
                            }
                        }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        m.label,
                        color = when {
                            !available -> c.sub.copy(alpha = 0.35f)
                            selected -> c.accent
                            else -> c.text
                        },
                        fontSize = 11.5.sp,
                        fontFamily = TerminalFont,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        /* 当前模式说明 + 未授权提示 */
        Row(
            Modifier.fillMaxWidth().padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val reason = TerminalModes.unavailableReason(mode, rootGranted)
            val channelInfo = if (mode == TerminalMode.AdbShell) {
                val p = com.Harris.DSH.Arbiter.shell.ShellRouter.probe()
                // 能用的列前面，不可用的带原因列后面。
                // 以前只要有一家能用就不显示别家的原因，排查时看不到卡在哪。
                val okPart =
                    if (p.available.isNotEmpty()) "通道：" + p.available.joinToString(" / ") else ""
                val badPart = p.unavailable.joinToString("；") { "${it.first} ${it.second}" }
                listOf(okPart, badPart).filter { it.isNotBlank() }.joinToString("　｜　")
            } else ""
            Box(
                Modifier.size(6.dp).clip(RoundedCornerShape(3.dp))
                    .background(if (reason.isEmpty()) c.accent else WARN)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                when {
                    reason.isNotEmpty() -> "$reason · 点模式按钮授权"
                    channelInfo.isNotEmpty() -> channelInfo
                    else -> mode.desc
                },
                color = if (reason.isEmpty()) c.sub else WARN,
                fontSize = 10.sp,
                maxLines = 2
            )
        }

        /* 快捷命令 chips（横向滚动） */
        Row(
            Modifier.fillMaxWidth().padding(bottom = 6.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QuickCommands.forEach { cmd ->
                Box(
                    Modifier.clip(RoundedCornerShape(9.dp))
                        .background(if (c.isDark) Color(0x14FFFFFF) else Color(0x0D1E3A5F))
                        .border(1.dp, c.sub.copy(alpha = 0.18f), RoundedCornerShape(9.dp))
                        .clickable { runCommand(cmd) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        cmd, color = c.sub, fontSize = 9.5.sp,
                        fontFamily = TerminalFont, maxLines = 1
                    )
                }
            }
        }

        /* 历史切换 */
        if (history.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "历史 ${history.size}",
                    color = c.sub, fontSize = 9.5.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable { showHistory = !showHistory }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (showHistory) "收起" else "展开",
                    color = c.accent, fontSize = 9.5.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable { showHistory = !showHistory }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
            if (showHistory) {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 120.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 6.dp)
                ) {
                    history.take(20).forEach { h ->
                        Text(
                            h, color = c.sub, fontSize = 9.5.sp,
                            fontFamily = TerminalFont, maxLines = 1,
                            modifier = Modifier.fillMaxWidth()
                                .clickable { input = h }
                                .padding(vertical = 3.dp)
                        )
                    }
                }
            }
        }

        /* 终端控制键：只有在真终端视图下才有意义 */
        if (terminalView) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 6.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TerminalKey(c, "^C") { TerminalHolder.write(byteArrayOf(0x03)) }
                TerminalKey(c, "Tab") { TerminalHolder.write(byteArrayOf(0x09)) }
                TerminalKey(c, "↑") { TerminalHolder.write(byteArrayOf(0x1B, 0x5B, 0x41)) }
                TerminalKey(c, "↓") { TerminalHolder.write(byteArrayOf(0x1B, 0x5B, 0x42)) }
                TerminalKey(c, "Ctrl+D") { TerminalHolder.write(byteArrayOf(0x04)) }
                TerminalKey(c, "清屏") { TerminalHolder.write("\u001b[2J\u001b[H".toByteArray()) }
            }
        }

        /* 输入区 */
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.weight(1f).height(50.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (c.isDark) Color(0x22101827) else Color(0x66FFFFFF))
                    .border(1.dp, if (c.isDark) Color(0x2E223148) else Color(0x33FFFFFF), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextFieldCmd(
                    input = input,
                    onInput = { input = it },
                    c = c,
                    rootGranted = rootGranted,
                    onSend = {
                        if (input.isNotBlank()) {
                            val cmd = input
                            input = ""
                            runCommand(cmd)
                        }
                    },
                )
            }
            Spacer(Modifier.width(8.dp))
            ArbButton(
                when {
                    running -> "…"
                    terminalView -> "发送"
                    else -> "运行"
                },
                c.accent,
            ) {
                if (input.isNotBlank()) {
                    val cmd = input
                    input = ""
                    runCommand(cmd)
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        /* 操作栏：清空 / 导出到公共目录 */
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .background(if (c.isDark) Color(0x1FFFFFFF) else Color(0x0F1E3A5F))
                    .clickable { logs.clear(); exportMsg = null }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text("清空日志", color = c.sub, fontSize = 11.5.sp) }

            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .background(c.accent.copy(alpha = 0.14f))
                    .border(1.dp, c.accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .clickable {
                        scope.launch {
                            val path = withContext(Dispatchers.IO) { exportLogToDownloads(ctx, logs) }
                            exportMsg = path?.let { "已导出：$it" } ?: "导出失败"
                        }
                    }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text("导出到公共目录", color = c.accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
        }

        if (exportMsg != null) {
            Spacer(Modifier.height(6.dp))
            Text(exportMsg!!, color = c.sub, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * 终端专用按键。
 *
 * 这些不是锦上添花 —— 真终端里没有 ^C 就没法中断卡死的命令，
 * 没有 Tab 就补全不了路径，没有方向键就翻不了历史。
 */
@Composable
fun TerminalKey(c: ArbColors, label: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(9.dp))
            .background(if (c.isDark) Color(0x1AFFFFFF) else Color(0x0F1E3A5F))
            .border(1.dp, c.sub.copy(alpha = 0.22f), RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(label, color = c.text, fontSize = 10.sp, fontFamily = TerminalFont)
    }
}

@Composable
fun BasicTextFieldCmd(
    input: String,
    onInput: (String) -> Unit,
    c: ArbColors,
    rootGranted: Boolean = false,
    onSend: () -> Unit = {},
) {
    androidx.compose.foundation.text.BasicTextField(
        value = input,
        onValueChange = onInput,
        singleLine = true,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            imeAction = androidx.compose.ui.text.input.ImeAction.Send
        ),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { onSend() }),
        textStyle = androidx.compose.ui.text.TextStyle(
            color = c.text, fontSize = 12.5.sp,
            fontFamily = TerminalFont
        ),
        decorationBox = { inner ->
            if (input.isEmpty()) {
                Text(
                    if (rootGranted) "输入 root 命令…" else "输入命令…",
                    color = c.sub, fontSize = 12.5.sp
                )
            }
            inner()
        },
        modifier = Modifier.fillMaxWidth()
    )
}

/* ---------------- 镜像解析 UI ---------------- */

@Composable
fun ImageToolContent(c: ArbColors) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<ImageInfo?>(null) }
    var loading by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        loading = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val tmp = File(ctx.cacheDir, "picked_image.bin")
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        tmp.outputStream().use { out -> input.copyTo(out) }
                    }
                    ImageInspector.inspect(tmp)
                }.getOrElse { e ->
                    ImageInfo("读取失败", "", 0, "未知", emptyList(), error = e.message)
                }
            }
            info = result
            loading = false
        }
    }

    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ArbButton(if (loading) "解析中…" else "选择镜像文件", c.accent) {
                picker.launch(arrayOf("*/*"))
            }
        }
        Spacer(Modifier.height(10.dp))

        val cur = info
        if (cur == null) {
            Text(
                "支持 boot.img / init_boot.img / vbmeta / dtbo / super / sparse，" +
                    "可读取内核版本与头信息，用于确认漏洞偏移是否匹配。",
                color = c.sub, fontSize = 11.sp, lineHeight = 16.sp
            )
        } else if (!cur.ok) {
            Text("解析失败：${cur.error}", color = RED, fontSize = 11.5.sp)
            Text("${cur.fileName} · ${ImageInspector.fmtSize(cur.sizeBytes)}", color = c.sub, fontSize = 10.5.sp)
        } else {
            Text("${cur.kind} · ${cur.fileName}", color = c.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(ImageInspector.fmtSize(cur.sizeBytes), color = c.sub, fontSize = 10.5.sp)
            Spacer(Modifier.height(8.dp))
            cur.fields.forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    // 比例分配而非写死宽度：窄屏上长 key 不会把 value 挤成豆腐块
                    Text(k, color = c.sub, fontSize = 10.5.sp,
                        modifier = Modifier.weight(0.38f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(v, color = c.text, fontSize = 10.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        fontFamily = KernelFont, modifier = Modifier.weight(0.62f))
                }
            }
            if (cur.kernelVersion != null) {
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp))
                        .background(c.accent.copy(alpha = 0.10f))
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text("内核串：${cur.kernelVersion}", color = c.accent, fontSize = 10.sp, maxLines = 3, fontFamily = KernelFont)
                }
            }
        }
    }
}

/* ---------------- 特殊权限接口页 ---------------- */

@Composable
fun SpecialPermPage(
    backdrop: Backdrop,
    c: ArbColors,
    state: SpecialPermState,
    refreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onBack: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, bottom = 116.dp)
    ) {
        Row(
            Modifier.clip(RoundedCornerShape(10.dp)).clickable { onBack() }
                .padding(vertical = 6.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("‹", color = c.accent, fontSize = 20.sp)
            Spacer(Modifier.width(6.dp))
            Text("返回", color = c.accent, fontSize = 14.sp)
        }
        Spacer(Modifier.height(8.dp))

        /* 概览 */
        ArbCard(backdrop, c) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("特殊权限接口", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "无线调试 ${state.installedChannels} 个渠道可用 · Root 2 条路径",
                        color = c.sub, fontSize = 11.5.sp
                    )
                }
                Spacer(Modifier.width(10.dp))
                // 主动刷新权限状态（权限被取消后可手动重检）
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp))
                        .background(c.accent.copy(alpha = 0.12f))
                        .border(1.dp, c.accent.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .clickable(enabled = !refreshing) { onRefresh() }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (refreshing) "刷新中…" else "刷新",
                        color = c.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        /* 无线调试 */
        CollapsibleCard(
            backdrop = backdrop, c = c,
            title = "无线调试",
            subtitle = "ADB shell 权限（uid 2000）· ${state.wireless.size} 个渠道",
            initiallyExpanded = true
        ) {
            state.wireless.forEachIndexed { i, e ->
                if (i > 0) Divider(c)
                PermRow(e, c)
            }
        }

        Spacer(Modifier.height(16.dp))

        /* Root */
        CollapsibleCard(
            backdrop = backdrop, c = c,
            title = "Root",
            subtitle = "uid 0 权限 · ${state.root.size} 条路径",
            initiallyExpanded = true
        ) {
            state.root.forEachIndexed { i, r ->
                if (i > 0) Divider(c)
                RootPathRow(r, c)
            }
        }
    }
}

@Composable
fun PermRow(entry: PermEntry, c: ArbColors, reserved: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    entry.channel.label, color = c.text, fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                if (reserved) {
                    Spacer(Modifier.width(6.dp))
                    Text("预留", color = WARN, fontSize = 9.5.sp)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(entry.channel.note, color = c.sub, fontSize = 10.sp)
            Spacer(Modifier.height(1.dp))
            Text(entry.detail, color = c.sub.copy(alpha = 0.85f), fontSize = 10.sp)
        }
        val (label, color) = when {
            entry.granted -> "已授权" to c.accent
            entry.installed -> "已安装" to BLUE
            else -> "未安装" to c.sub
        }
        Box(
            Modifier.clip(RoundedCornerShape(9.dp))
                .background(color.copy(alpha = 0.14f))
                .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Text(label, color = color, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun RootPathRow(r: RootEntry, c: ArbColors) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(r.path.label, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(r.path.note, color = c.sub, fontSize = 10.sp)
            Spacer(Modifier.height(1.dp))
            Text(r.detail, color = c.sub.copy(alpha = 0.85f), fontSize = 10.sp)
        }
        val (label, color) = when {
            r.granted -> "已授权" to c.accent
            r.available -> "可用" to BLUE
            else -> "不可用" to c.sub
        }
        Box(
            Modifier.clip(RoundedCornerShape(9.dp))
                .background(color.copy(alpha = 0.14f))
                .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Text(label, color = color, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/* ---------------- 设置 ---------------- */

@Composable
fun SettingsTab(
    backdrop: Backdrop,
    c: ArbColors,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    themeStyle: AppThemeStyle,
    onThemeStyle: (AppThemeStyle) -> Unit,
    wallpaperChoice: WallpaperChoice,
    onWallpaperChoice: (WallpaperChoice) -> Unit,
    onOpenWallpaperPicker: () -> Unit,
    animationsOn: Boolean,
    onAnimationsToggle: () -> Unit,
    autoRootOnBoot: Boolean = false,
    onAutoRootToggle: () -> Unit = {},
    /** 重新探测通道与 root 状态（授权完无线调试后手动刷新，不必重启 App） */
    onRecheck: () -> Unit = {},
) {
    var themeMsg by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, bottom = 116.dp)
    ) {

        ArbCard(backdrop, c) {
            Text("主题", color = c.sub, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            ThemeModeRow(c, themeMode, onThemeMode)
            Spacer(Modifier.height(12.dp))
            ThemeStyleRow(c, themeStyle, onThemeStyle)
        }
        Spacer(Modifier.height(16.dp))

        /* 背景壁纸（入口，详细选择在独立页面） */
        ArbCard(backdrop, c) {
            Text("主题外观", color = c.sub, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onOpenWallpaperPicker() }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("背景壁纸", color = c.text, fontSize = 14.5.sp)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        when (val w = wallpaperChoice) {
                            is WallpaperChoice.Builtin ->
                                builtinWallpaperById(w.id)?.label ?: "内置壁纸"
                            is WallpaperChoice.Custom -> "自定义图片"
                            WallpaperChoice.ThemeDefault -> "跟随主题"
                        },
                        color = c.sub, fontSize = 10.5.sp
                    )
                }
                Text("›", color = c.accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(16.dp))

        /* 主题包 / 主题商店：功能未上线，预览版先隐藏。
         * 正式调试主题商店时把 SHOW_THEME_STORE 改回 true 即可恢复整块 UI。 */
        if (SHOW_THEME_STORE) {
            /* 主题包（预留：后续接 .arb 解析） */
            ArbCard(backdrop, c) {
                Text("主题包", color = c.sub, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "导入 .arb 主题包，扩展更多风格与配色",
                    color = c.sub.copy(alpha = 0.8f), fontSize = 10.5.sp
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallActionButton("导入主题包", c) {
                        themeMsg = "主题包导入即将支持"
                    }
                    SmallActionButton("管理已安装", c) {
                        themeMsg = "已安装主题管理即将支持"
                    }
                }
                themeMsg?.let { msg ->
                    Spacer(Modifier.height(10.dp))
                    Text(msg, color = c.accent, fontSize = 10.5.sp)
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        ArbCard(backdrop, c) {
            Text("动效", color = c.sub, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            ToggleRow("界面动效", "切换页面、卡片入场、按钮按压动画", animationsOn, c, onAnimationsToggle)
        }
        Spacer(Modifier.height(16.dp))
        ArbCard(backdrop, c) {
            Text("提权", color = c.sub, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            ToggleRow(
                "开机自动 root",
                "开机后在后台尝试提权（需要已授权管理器）",
                autoRootOnBoot, c, onAutoRootToggle
            )
            Divider(c)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("重新检测设备状态", color = c.text, fontSize = 13.sp)
                    Spacer(Modifier.height(2.dp))
                    Text("授权无线调试后无需重启 App", color = c.sub, fontSize = 10.sp)
                }
                SmallActionButton("检测", c) { onRecheck() }
            }
            Divider(c)
            SettingRow("时序参数覆盖", "默认", c.sub, c.text)
            SettingRow("清理临时文件", "即将支持", c.sub.copy(alpha = 0.7f), c.sub)
            SettingRow("权限引导", "即将支持", c.sub.copy(alpha = 0.7f), c.sub)
            SettingRow("关于 Arbiter", appVersionName(), c.sub, c.text)
        }
    }
}

@Composable
fun ThemeModeRow(c: ArbColors, current: ThemeMode, onChange: (ThemeMode) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (c.isDark) Color(0x1F101827) else Color(0x66FFFFFF))
            .border(1.dp, if (c.isDark) Color(0x2E223148) else Color(0x33FFFFFF), RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ThemeMode.entries.forEach { mode ->
            val selected = mode == current
            val bg by animateColorAsState(
                targetValue = if (selected) c.accent.copy(alpha = 0.16f) else Color.Transparent,
                animationSpec = tween(150),
                label = "themeModeBg",
            )
            val fg by animateColorAsState(
                targetValue = if (selected) c.accent else c.sub,
                animationSpec = tween(150),
                label = "themeModeFg",
            )
            Box(
                Modifier.weight(1f)
                    .clip(RoundedCornerShape(13.dp))
                    .background(bg)
                    .clickable { onChange(mode) }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    mode.label,
                    color = fg,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
fun ThemeStyleRow(c: ArbColors, current: AppThemeStyle, onChange: (AppThemeStyle) -> Unit) {
    val style = LocalThemeStyle.current
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AppThemeStyle.entries.forEach { style2 ->
            val selected = style2 == current
            val bg by animateColorAsState(
                targetValue = if (selected) c.accent.copy(alpha = 0.16f) else Color.Transparent,
                animationSpec = tween(150),
                label = "styleBg",
            )
            val bd by animateColorAsState(
                targetValue = if (selected) c.accent.copy(alpha = 0.5f) else c.sub.copy(alpha = 0.18f),
                animationSpec = tween(150),
                label = "styleBorder",
            )
            val fg by animateColorAsState(
                targetValue = if (selected) c.accent else c.text,
                animationSpec = tween(150),
                label = "styleFg",
            )
            // 材质暗示：让同一个「选中」在三种主题下有不同质感
            //   玻璃 → 内高光（选中项像一块被点亮的玻璃）
            //   纸张 → 微阴影（选中项像贴在纸上的标签）
            //   极简 → 保持扁平，只靠描边
            val matMod = when (style) {
                AppThemeStyle.LiquidGlass ->
                    if (selected) Modifier.border(
                        1.dp, Color.White.copy(alpha = if (c.isDark) 0.22f else 0.55f),
                        RoundedCornerShape(14.dp)
                    ) else Modifier
                AppThemeStyle.Paper ->
                    if (selected) Modifier.shadow(
                        3.dp, RoundedCornerShape(14.dp),
                        ambientColor = Color(0x22000000), spotColor = Color(0x33000000)
                    ) else Modifier
                AppThemeStyle.Minimal -> Modifier
            }
            Column(
                Modifier.weight(1f)
                    .then(matMod)
                    .clip(RoundedCornerShape(14.dp))
                    .background(bg)
                    .border(1.dp, bd, RoundedCornerShape(14.dp))
                    .clickable { onChange(style2) }
                    .padding(vertical = 11.dp, horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    style2.label,
                    color = fg,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    style2.desc,
                    color = c.sub.copy(alpha = 0.85f),
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

/** 壁纸卡片（缩略图预览 + 选中角标） */
@Composable
fun WallpaperCard(
    item: BuiltinWallpaper,
    c: ArbColors,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val ctx = LocalContext.current
    // 缩略图异步解码：进入页面时先出占位色块，避免 5 张图同步解码阻塞进入动画
    val thumb by produceState<ImageBitmap?>(initialValue = null, item.id) {
        value = withContext(Dispatchers.IO) {
            runCatching { loadBuiltinWallpaper(ctx, item.thumb) }.getOrNull()
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val bd by animateColorAsState(
            targetValue = if (selected) c.accent else c.sub.copy(alpha = 0.15f),
            animationSpec = tween(160),
            label = "wpCardBorder",
        )
        // 选中略微放大，非选中略缩，形成层次感；缩放走渲染层
        val cardScale by animateFloatAsState(
            targetValue = if (selected) 1f else 0.96f,
            animationSpec = spring(dampingRatio = 0.7f, stiffness = 2200f),
            label = "wpCardScale",
        )
        Box(
            Modifier
                .width(84.dp)
                .height(140.dp)
                .graphicsLayer {
                    scaleX = cardScale
                    scaleY = cardScale
                }
                .clip(RoundedCornerShape(14.dp))
                .background(c.cardSolid)
                .border(2.dp, bd, RoundedCornerShape(14.dp))
                .clickable { onClick() }
        ) {
            val bmp = thumb
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = item.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (selected) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(18.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(c.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "✓",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            item.label,
            color = if (selected) c.accent else c.sub,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

/** 「跟随主题」选项（横条） */
@Composable
fun FollowThemeRow(c: ArbColors, selected: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(
        targetValue = if (selected) c.accent.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = tween(160),
        label = "followBg",
    )
    val bd by animateColorAsState(
        targetValue = if (selected) c.accent.copy(alpha = 0.5f) else c.sub.copy(alpha = 0.15f),
        animationSpec = tween(160),
        label = "followBorder",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) c.accent else c.text,
        animationSpec = tween(160),
        label = "followFg",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, bd, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "跟随主题",
                color = fg,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "随主题与深浅色自动切换",
                color = c.sub.copy(alpha = 0.8f),
                fontSize = 9.5.sp
            )
        }
        if (selected) {
            Text("✓", color = c.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** 小操作按钮 */
@Composable
fun SmallActionButton(label: String, c: ArbColors, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 2800f),
        label = "smallActionScale",
    )
    Box(
        Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(10.dp))
            .background(c.accent.copy(alpha = 0.12f))
            .border(1.dp, c.accent.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(label, color = c.accent, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
    }
}

/* ---------------- 壁纸选择页 ---------------- */

@Composable
fun WallpaperPickerPage(
    backdrop: Backdrop,
    c: ArbColors,
    wallpaperChoice: WallpaperChoice,
    onWallpaperChoice: (WallpaperChoice) -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    var msg by remember { mutableStateOf<String?>(null) }
    val pickImage = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val bmp = loadWallpaperFromUri(ctx, uri)
            if (bmp != null) {
                onWallpaperChoice(WallpaperChoice.Custom(bmp))
                msg = "已应用自定义壁纸"
            } else {
                msg = "图片读取失败"
            }
        }
    }
    val selectedId = (wallpaperChoice as? WallpaperChoice.Builtin)?.id

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, bottom = 116.dp)
    ) {
        Row(
            Modifier.clip(RoundedCornerShape(10.dp)).clickable { onBack() }
                .padding(vertical = 6.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("‹", color = c.accent, fontSize = 20.sp)
            Spacer(Modifier.width(6.dp))
            Text("返回", color = c.accent, fontSize = 14.sp)
        }
        Spacer(Modifier.height(8.dp))

        ArbCard(backdrop, c) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("背景壁纸", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (c.isDark) "当前 · 深色" else "当前 · 浅色",
                    color = c.sub.copy(alpha = 0.7f), fontSize = 10.sp
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "背景与主题独立，按色系挑选更协调",
                color = c.sub, fontSize = 11.5.sp
            )
            Spacer(Modifier.height(14.dp))
            FollowThemeRow(c, wallpaperChoice is WallpaperChoice.ThemeDefault) {
                onWallpaperChoice(WallpaperChoice.ThemeDefault)
            }
        }

        Spacer(Modifier.height(16.dp))

        // 浅色系
        ArbCard(backdrop, c) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("浅色系", color = c.sub, fontSize = 13.sp)
                Text("推荐浅色模式", color = c.sub.copy(alpha = 0.5f), fontSize = 9.5.sp)
            }
            Spacer(Modifier.height(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(wallpapersByTone(WallpaperTone.Light)) { bw ->
                    WallpaperCard(bw, c, selectedId == bw.id) {
                        onWallpaperChoice(WallpaperChoice.Builtin(bw.id))
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // 深色系
        ArbCard(backdrop, c) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("深色系", color = c.sub, fontSize = 13.sp)
                Text("推荐深色模式", color = c.sub.copy(alpha = 0.5f), fontSize = 9.5.sp)
            }
            Spacer(Modifier.height(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(wallpapersByTone(WallpaperTone.Dark)) { bw ->
                    WallpaperCard(bw, c, selectedId == bw.id) {
                        onWallpaperChoice(WallpaperChoice.Builtin(bw.id))
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        ArbCard(backdrop, c) {
            Text("自定义", color = c.sub, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallActionButton("从相册选择", c) {
                    pickImage.launch(
                        androidx.activity.result.PickVisualMediaRequest(
                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                        )
                    )
                }
                SmallActionButton("恢复默认", c) {
                    onWallpaperChoice(WallpaperChoice.ThemeDefault)
                    msg = "已恢复主题默认背景"
                }
            }
            msg?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = c.accent, fontSize = 10.5.sp)
            }
        }
    }
}

@Composable
fun ToggleRow(name: String, desc: String, checked: Boolean, c: ArbColors, onToggle: () -> Unit) {
    // 滑块位移与轨道配色都做平滑过渡：
    // 位移走 graphicsLayer（渲染层，不触发重组），配色用 animateColorAsState。
    val thumb by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 2200f),
        label = "toggleThumb",
    )
    val track by animateColorAsState(
        targetValue = if (checked) c.accent.copy(alpha = 0.75f) else c.sub.copy(alpha = 0.28f),
        animationSpec = tween(170),
        label = "toggleTrack",
    )
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onToggle() }
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, color = c.text, fontSize = 14.5.sp)
            Spacer(Modifier.height(2.dp))
            Text(desc, color = c.sub, fontSize = 10.5.sp)
        }
        Box(
            Modifier.width(46.dp).height(26.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(track)
                .padding(3.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        // 最大行程 = 46 - 20 - 3*2 = 20dp
                        translationX = thumb * 20.dp.toPx()
                    }
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White)
            )
        }
    }
}

/**
 * 当前 App 的 versionName。
 *
 * 设置页以前把版本号写死成 "1.0"，改 build.gradle 的 versionName 之后界面不会跟着变 ——
 * 发布预览版时就会出现「关于里写 1.0、实际装的是 0.1」这种自相矛盾。
 */
@Suppress("DEPRECATION")
@Composable
private fun appVersionName(): String {
    val ctx = LocalContext.current
    return remember {
        runCatching {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "dev"
    }
}

@Composable
fun SettingRow(name: String, value: String, color: Color, textColor: Color) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, color = textColor, fontSize = 14.5.sp)
        Text(value, color = color, fontSize = 13.sp)
    }
}

/* ---------------- 内核详情页 ---------------- */

@Composable
fun KernelDetailPage(
    profile: DeviceProfile,
    backdrop: Backdrop,
    c: ArbColors,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var bootInfo by remember { mutableStateOf<ImageInfo?>(null) }
    var bootLoading by remember { mutableStateOf(false) }
    var bootStage by remember { mutableStateOf("") }
    var bootReport by remember {
        mutableStateOf<com.Harris.DSH.Arbiter.kallsyms.KernelTableGenerator.Report?>(null)
    }

    val bootPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        bootLoading = true
        bootReport = null
        bootStage = "读取文件…"
        scope.launch {
            val tmp = File(ctx.cacheDir, "kernel_boot.img")
            bootInfo = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        tmp.outputStream().use { out -> input.copyTo(out) }
                    }
                    ImageInspector.inspect(tmp)
                }.getOrElse { e ->
                    ImageInfo("读取失败", "", 0, "未知", emptyList(), error = e.message)
                }
            }
            val bi = bootInfo
            if (bi != null && bi.ok) {
                // 真正解析内核并生成整机符号表（之前只读 header，等于没接上）
                bootReport = withContext(Dispatchers.IO) {
                    runCatching {
                        com.Harris.DSH.Arbiter.kallsyms.KernelTableGenerator.generate(
                            ctx, tmp, profile.kernel,
                        ) { msg -> bootStage = msg }
                    }.getOrElse { e ->
                        com.Harris.DSH.Arbiter.kallsyms.KernelTableGenerator.Report(
                            false, "生成失败：${e.message ?: "未知异常"}"
                        )
                    }
                }
            }
            bootStage = ""
            bootLoading = false
        }
    }


    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp)
    ) {
        Row(
            Modifier.clip(RoundedCornerShape(10.dp)).clickable { onBack() }
                .padding(vertical = 6.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("‹", color = c.accent, fontSize = 20.sp)
            Spacer(Modifier.width(6.dp))
            Text("返回", color = c.accent, fontSize = 14.sp)
        }
        Spacer(Modifier.height(8.dp))

        /* 本机内核 */
        ArbCard(backdrop, c) {
            Text("本机内核", color = c.sub, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                profile.kernel, color = c.text, fontSize = 12.5.sp,
                fontFamily = KernelFont, lineHeight = 19.sp
            )
            Spacer(Modifier.height(10.dp))
            Divider(c)
            Spacer(Modifier.height(8.dp))
            KV("Android", profile.androidVersion, c)
            KV("架构", profile.arch, c)
            KV("安全补丁", profile.securityPatch.ifBlank { "未知" }, c)
            Spacer(Modifier.height(10.dp))
            Divider(c)
            Spacer(Modifier.height(8.dp))
            // 两层支持模型：KMI 级支持 ≠ 精确符号级适配
            // 同一 KMI 下不同机型的精确符号不同（实测 6.12.58 都有两种内核）
            val cov = remember(profile.kernel) {
                com.Harris.DSH.Arbiter.manager.DeviceAssessment.coverage(
                    release = profile.kernel,
                    // 内置表是为 6.12.69 生成的；其余 release 需要用户导入 boot.img
                    hasExactTable = profile.kernel.contains("6.12.69"),
                    source = com.Harris.DSH.Arbiter.manager.DeviceAssessment.TableSource.Builtin,
                )
            }
            KV("支持内核", "${cov.kmi}  ${if (cov.kmiSupported) "✅ 支持" else "❌ 不在影响范围"}", c)
            KV(
                "适配内核",
                when {
                    !cov.kmiSupported -> "—（本机不在支持范围）"
                    cov.exactAdapted -> "✅ 已适配（${if (cov.exactSource == com.Harris.DSH.Arbiter.manager.DeviceAssessment.TableSource.Builtin) "内置表" else "自导入"}）"
                    else -> "⚠️ 未适配 · 可导入 boot.img 生成"
                },
                c
            )
        }

        Spacer(Modifier.height(16.dp))

        /* 精确内核表（仅通用链）
           - 只列 allowImageParser=true 的链：玄戒 O1 的表写死在 SO 内，不归这里管
           - 不显示平台代号（prague 是 K90 Max 的内部名，对用户无意义）
           - 单行收起，点击展开 */
        val allTableGroups = remember(profile.kernel) {
            runCatching {
                com.Harris.DSH.Arbiter.chainrunner.KernelTableStore.listAll(ctx)
            }.getOrDefault(emptyMap())
        }
        val genericGroups = allTableGroups.filterKeys { (cve, platform) ->
            com.Harris.DSH.Arbiter.chainrunner.ChainCatalog.CHAINS.any {
                it.cve == cve && it.platform == platform && it.allowImageParser
            }
        }
        val totalTables = genericGroups.values.sumOf { it.size }
        val matchedTables = genericGroups.values.flatten().count { it.release == profile.kernel }

        CollapsibleCard(
            backdrop = backdrop, c = c,
            title = "精确内核表",
            subtitle = "$totalTables 张 · $matchedTables 匹配本机 · 点击展开",
            initiallyExpanded = false,
        ) {
            genericGroups.forEach { (key, tables) ->
                val cve = key.first
                Text(cve, color = c.sub, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                if (tables.isEmpty()) {
                    Text(
                        "无表 · 可用下方「内核镜像解析」导入 boot.img 生成",
                        color = c.sub.copy(alpha = 0.65f), fontSize = 10.5.sp, lineHeight = 15.sp,
                    )
                } else {
                    tables.forEachIndexed { i, t ->
                        if (i > 0) Divider(c)
                        val exact = t.release.isNotEmpty() && t.release == profile.kernel
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    t.release.ifBlank { t.fileName },
                                    color = if (exact) c.accent else c.text,
                                    fontSize = 11.5.sp, fontFamily = KernelFont,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "${t.fieldCount} 字段 · ${t.sizeBytes / 1024} KB"
                                        + if (t.isBuiltin) " · 内置" else "",
                                    color = c.sub.copy(alpha = 0.7f), fontSize = 9.sp,
                                )
                            }
                            if (exact) {
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    Modifier.clip(RoundedCornerShape(7.dp))
                                        .background(c.accent.copy(alpha = 0.15f))
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text("本机", color = c.accent, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }

        Spacer(Modifier.height(16.dp))

        /*
         * 本机内核解析：只负责「boot.img / init_boot.img → 完整符号表」这一件事。
         * 不再提供「导入偏移 JSON」——现在是全量符号表（十几万条），
         * 用户不可能自己准备这种文件；表由本机解析生成或从表库下载，都走内部机制。
         * 其他镜像格式（payload.bin 等）归终端页的「本地镜像解析」，与本卡片互不依赖。
         */
        ArbCard(backdrop, c) {
            Text("本机内核解析", color = c.sub, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                "解析 boot.img / init_boot.img，生成该内核的完整符号表；其他镜像格式请用终端页的「本地镜像解析」。",
                color = c.sub, fontSize = 10.5.sp, lineHeight = 15.sp
            )
            Spacer(Modifier.height(12.dp))
            ArbButton(
                if (bootLoading) "解析中…" else "选择 boot.img",
                c.accent, Modifier.fillMaxWidth()
            ) { bootPicker.launch(arrayOf("*/*")) }
            if (bootLoading && bootStage.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(bootStage, color = c.sub, fontSize = 10.sp)
            }
            Spacer(Modifier.height(10.dp))

            val bi = bootInfo
            if (bi != null) {
                if (bi.ok) {
                    Text(
                        "${bi.kind} · ${ImageInspector.fmtSize(bi.sizeBytes)}",
                        color = c.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    bi.fields.forEach { (k, v) -> KV(k, v, c) }
                    bi.kernelVersion?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "内核串：$it", color = c.accent, fontSize = 10.sp,
                            fontFamily = KernelFont, lineHeight = 15.sp
                        )
                    }
                } else {
                    Text("解析失败：${bi.error}", color = RED, fontSize = 11.sp)
                }
                Spacer(Modifier.height(10.dp))
            }

            // 完整符号表生成结果：成功时给出符号数，并与内置表逐条比对（真机验证用）
            bootReport?.let { r ->
                Divider(c)
                Spacer(Modifier.height(8.dp))
                Text(
                    (if (r.ok) "✅ " else "❌ ") + r.message,
                    color = if (r.ok) Color(0xFF34C759) else RED,
                    fontSize = 11.5.sp, lineHeight = 16.sp,
                )
                if (r.ok) {
                    r.file?.let {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "已写入：${it.name}（${ImageInspector.fmtSize(it.length())}）",
                            color = c.text, fontSize = 10.sp,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "镜像内核：${r.imageRelease ?: "未找到"}",
                        color = c.sub, fontSize = 10.sp, lineHeight = 15.sp,
                    )
                    Text(
                        "本机内核：${r.deviceRelease}",
                        color = c.sub, fontSize = 10.sp, lineHeight = 15.sp,
                    )
                    Spacer(Modifier.height(3.dp))
                    if (!r.adopted) {
                        Text(
                            "⚠ 两者不一致：这张表只供查看/导出，提权流程不会采用",
                            color = Color(0xFFE5A54F), fontSize = 10.sp, lineHeight = 15.sp,
                        )
                    } else {
                        Text(
                            when {
                                r.comparedWithBuiltin && r.mismatch == 0 && r.onlyInBuiltin == 0 ->
                                    "与内置表逐条一致（内置 ${r.builtinCount} 条）——解析验证通过"
                                r.comparedWithBuiltin ->
                                    "⚠ 与内置表：地址差 ${r.mismatch} 条，内置表独有 ${r.onlyInBuiltin} 条"
                                else -> "已按镜像 release 保存；提权流程会采用这张表"
                            },
                            color = if (r.comparedWithBuiltin &&
                                (r.mismatch > 0 || r.onlyInBuiltin > 0)
                            ) Color(0xFFE5A54F) else c.sub,
                            fontSize = 10.sp, lineHeight = 15.sp,
                        )
                    }
                    if (r.dropped > 0 || r.skippedNonIdent > 0) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "丢弃越界 ${r.dropped} 项；过滤编译器局部符号 ${r.skippedNonIdent} 项",
                            color = c.sub, fontSize = 10.sp,
                        )
                    }
                }
            }

        }
    }
}

@Composable
fun KV(label: String, value: String, c: ArbColors) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        // 比例分配：88dp 写死在窄屏上会把 value 挤成一条缝
        Text(label, color = c.sub, fontSize = 10.5.sp,
            modifier = Modifier.weight(0.38f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            value, color = c.text, fontSize = 10.5.sp, fontFamily = KernelFont,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(0.62f)
        )
    }
}

/* ---------------- 玻璃底栏 ---------------- */

@Composable
fun GlassBottomBar(
    tab: Int,
    backdrop: Backdrop,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: (Int) -> Unit
) {
    val view = androidx.compose.ui.platform.LocalView.current
    Box(modifier.fillMaxWidth().navigationBarsPadding()) {
        GlassNavigationBar(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            items = listOf(
                GlassNavigationItem(icon = MiuixIcons.Glass.HomeOutline, label = "首页"),
                GlassNavigationItem(icon = MiuixIcons.Glass.Theme, label = "提权"),
                GlassNavigationItem(icon = MiuixIcons.Glass.EditSubtitle, label = "终端"),
                GlassNavigationItem(icon = MiuixIcons.Glass.SettingsOutline, label = "设置"),
            ),
            selectedIndex = tab,
            onSelect = { index ->
                // 触觉反馈：切换目的地时轻震一下，弥补封闭组件没有按压态的问题
                if (index != tab) {
                    runCatching {
                        view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                    }
                }
                onClick(index)
            },
            backdrop = backdrop,
            // 底栏比内容卡片更亮、更有存在感，否则和背景糊在一起看不清。
            // 液态玻璃主题下用 BarGlass（低模糊，保留壁纸纹理），与卡片质感统一。
            style = AppGlassStyle,
            material = if (LocalThemeStyle.current == AppThemeStyle.LiquidGlass)
                BarGlass.forTheme(isDark)
            else GlassMaterials.puredThinGlass(isDark),
            // 极淡描边勾轮廓（不刺眼）
            stroke = GlassEdgeStrokes.forTheme(isDark),
            shadow = null,
            // 选中指示器：比内容区更明显
            indicatorColor = if (isDark) Color(0x33FFFFFF) else Color(0x3DFFFFFF),
            indicatorPressedColor = if (isDark) Color(0x4DFFFFFF) else Color(0x5CFFFFFF),
        )
    }
}

/* ---------------- 命令执行 & 日志导出 ---------------- */

fun runShell(cmd: String): String = try {
    val p = Runtime.getRuntime().exec(arrayOf("sh", "-c", cmd))
    val out = p.inputStream.bufferedReader().readText()
    val err = p.errorStream.bufferedReader().readText()
    p.waitFor()
    listOf(out, err).filter { it.isNotBlank() }.joinToString("\n").trim()
} catch (e: Exception) {
    "执行失败: ${e.message}"
}

/** 导出日志到公共 Download/DSH-Go（MediaStore，无需存储权限） */
fun exportLogToDownloads(ctx: Context, logs: List<LogEntry>): String? {
    return try {
        val name = "arbiter_log_${System.currentTimeMillis()}.txt"
        val body = buildString {
            appendLine("# Arbiter 终端日志")
            appendLine("# 导出时间: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())}")
            appendLine()
            logs.forEach { appendLine(it.text) }
        }.toByteArray()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/DSH-Go")
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return null
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(body) }
            "Download/DSH-Go/$name"
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "DSH-Go")
            if (!dir.exists()) dir.mkdirs()
            val f = File(dir, name)
            f.writeBytes(body)
            f.absolutePath
        }
    } catch (e: Exception) {
        null
    }
}
