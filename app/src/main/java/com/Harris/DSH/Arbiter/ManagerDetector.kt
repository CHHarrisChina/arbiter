package com.Harris.DSH.Arbiter

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

data class RootManager(
    val packageName: String,
    val label: String,
    val version: String,
    val icon: ImageBitmap?,
    val kind: String,      // 静态已知 或 动态检测
    val isStatic: Boolean
)

/** 静态已知管理器（来自 Kairos 内置清单，包名已核对） */
val STATIC_MANAGERS = mapOf(
    "me.weishu.kernelsu" to "KernelSU",
    "com.rifsxd.ksunext" to "KernelSU Next",
    "com.sukisu.nova" to "SukiSU Nova",
    "dev.maplesu.manager" to "MapleSU",
    "com.xecpro.kernel" to "XECKernelUltra",
    "io.milksu.manager" to "MilkSU",
    "com.sevenk.core" to "7kiMISU",
    "me.yuki.fina" to "FinaSU",
    "com.resukisu.resukisu" to "BakaSU",
    "io.github.fixz.stersu" to "StersSU"
)

object ManagerDetector {
    /** 动态检测：扫描已装应用，识别 root 管理器 */
    fun detect(context: Context): List<RootManager> {
        val pm = context.packageManager
        val result = ArrayList<RootManager>()
        val seen = HashSet<String>()
        // 1. 静态已知的优先
        for ((pkg, label) in STATIC_MANAGERS) {
            try {
                val info = pm.getPackageInfo(pkg, 0)
                val appInfo = info.applicationInfo ?: continue
                val icon = loadIcon(pm, appInfo)
                result.add(RootManager(pkg, appInfo.loadLabel(pm).toString().ifBlank { label },
                    info.versionName ?: "", icon, "静态", true))
                seen.add(pkg)
            } catch (_: PackageManager.NameNotFoundException) { }
        }
        // 2. 动态扫描：包名/特征识别
        val apps = try {
            pm.getInstalledPackages(0)
        } catch (_: Exception) { emptyList() }
        for (info in apps) {
            val pkg = info.packageName
            if (pkg in seen) continue
            val appInfo = info.applicationInfo ?: continue
            if (isRootManagerLike(pkg, appInfo, context)) {
                val icon = loadIcon(pm, appInfo)
                result.add(RootManager(pkg, appInfo.loadLabel(pm).toString(),
                    info.versionName ?: "", icon, "动态", false))
                seen.add(pkg)
            }
        }
        return result
    }

    /** 管理器关键词（KSU 系、APatch、SK Root、KernelPatch 等分支通用） */
    private val MANAGER_KEYWORDS = listOf(
        "kernelsu", "sukisu", "ksu", "maplesu", "fina", "milksu", "7kimisu",
        "sevenk", "xeckernel", "resukisu", "stersu", "bakasu", "apatch",
        "skroot", "kpatch", "kpm", "superuser", "magisk"
    )

    /** 非管理器：权限渠道 / 本应用 / 其它工具 */
    private val EXCLUDED_PREFIX = listOf(
        "moe.shizuku", "com.hamondev.shevery", "roro.stellar",
        "com.lhasa", "com.chayewuu", "com.harris.dsh.arbiter"
    )

    /**
     * 多特征打分识别，不依赖白名单：
     *  1. 包名关键词（+2）
     *  2. native lib 里含 ksud/ksu/skroot/apatch 等（+1）
     *  3. 声明 ACCESS_SUPERUSER 权限（+1）
     * 总分 >= 2 才判定为管理器，避免把 Shizuku/Shevery 等渠道误识别。
     */
    private fun isRootManagerLike(pkg: String, info: ApplicationInfo, context: Context): Boolean {
        val p = pkg.lowercase()
        if (EXCLUDED_PREFIX.any { p.startsWith(it) }) return false

        var score = 0
        if (MANAGER_KEYWORDS.any { p.contains(it) }) score += 2

        // native lib 特征（管理器通常带 libksud / libsu / libskroot 等）
        info.nativeLibraryDir?.let { dir ->
            val files = runCatching { java.io.File(dir).listFiles() }.getOrNull()
            if (files != null) {
                outer@ for (f in files) {
                    val n = f.name.lowercase()
                    if (n.contains("ksud") || n.contains("skroot") || n.contains("apatch") ||
                        n == "libsu.so" || n.contains("ksu_")) {
                        score += 1
                        break@outer
                    }
                }
            }
        }

        // 权限特征（requestedPermissions 在 PackageInfo 上，不在 ApplicationInfo）
        @Suppress("DEPRECATION")
        val perms: Array<String>? = runCatching {
            context.packageManager.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
                .requestedPermissions
        }.getOrNull()
        if (perms != null) {
            for (perm in perms) {
                if (perm.contains("ACCESS_SUPERUSER", ignoreCase = true)) {
                    score += 1
                    break
                }
            }
        }

        return score >= 2
    }

    private fun loadIcon(pm: PackageManager, info: ApplicationInfo): ImageBitmap? {
        return try {
            val d: Drawable = info.loadIcon(pm)
            val bmp = if (d is BitmapDrawable) d.bitmap
                      else { val b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                             val c = Canvas(b); d.setBounds(0,0,96,96); d.draw(c); b }
            bmp.asImageBitmap()
        } catch (_: Exception) { null }
    }
}
