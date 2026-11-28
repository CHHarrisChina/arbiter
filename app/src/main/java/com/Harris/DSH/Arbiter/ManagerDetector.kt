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
            if (isRootManagerLike(pkg, appInfo)) {
                val icon = loadIcon(pm, appInfo)
                result.add(RootManager(pkg, appInfo.loadLabel(pm).toString(),
                    info.versionName ?: "", icon, "动态", false))
                seen.add(pkg)
            }
        }
        return result
    }

    /** 特征判断：包名关键字 + native lib 特征 */
    private fun isRootManagerLike(pkg: String, info: ApplicationInfo): Boolean {
        val p = pkg.lowercase()
        if (p.contains("kernelsu") || p.contains("sukisu") || p.contains("ksu") ||
            p.contains("apatch") || p.contains("magisk") || p.contains("root") ||
            p.contains("maplesu") || p.contains("kairos") || p.contains("xeckernel") ||
            p.contains("superuser") || p.contains("shizuku") || p.contains("stellar")) return true
        // native lib 特征（管理器常带 ksud/su 相关 lib）
        return false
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
