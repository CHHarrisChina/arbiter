package com.Harris.DSH.Arbiter

import java.io.File

/**
 * 提权痕迹检测 —— 不依赖 su 授权，也不依赖 Shizuku。
 *
 * ## 判定模型（用户明确定义）
 *
 * ```
 * Bootloader 真实上锁 + 内核在跑提权态  → 越狱（jailbreak）
 * Bootloader 已解锁   + 内核在跑提权态  → 永久（permanent，显示「已解锁」）
 * Bootloader 显示上锁但实际解锁过       → 伪回锁，归为「永久」
 * 无当前提权证据                        → 待提权
 * ```
 *
 * ## 证据强度（这是最容易搞错的地方）
 *
 * | 强度 | 来源 | 含义 |
 * |---|---|---|
 * | **强** | `/proc/modules` 有 ksu / `su` 可执行 | **当前确实在 root 态** |
 * | **弱** | 只是装了管理器 App | 只说明装过工具，重启后 root 可能已没了 |
 *
 * ⚠️ 用户实测踩过这个坑：刷掉临时 root 后，管理器还装着，
 * 结果 App 仍报「已越狱」。所以**判定必须只看强证据**。
 *
 * ## 伪回锁
 *
 * 常见手法：解锁后用模块/改 bootloader 让 `ro.boot.flash.locked` 回到 1。
 * 判据：prop 说上锁 **但** 内核里有内建 KSU（说明内核被刷过，必然解锁过）。
 */
object RootEvidence {

    enum class Bootloader { Unknown, Locked, Unlocked, Spoofed }
    enum class Privilege { NotRooted, Jailbreak, Permanent }

    data class Result(
        val bootloader: Bootloader,
        val privilege: Privilege,
        val evidence: List<String>,
        /** 是否只是装了管理器但当前没 root。 */
        val managerOnly: Boolean = false,
    ) {
        val isRooted: Boolean get() = privilege != Privilege.NotRooted

        val label: String
            get() = when (privilege) {
                Privilege.NotRooted -> "待提权"
                Privilege.Jailbreak -> "已越狱"
                Privilege.Permanent -> "已解锁"
            }

        val detail: String
            get() = when (privilege) {
                Privilege.NotRooted ->
                    if (managerOnly) "已装管理器 · 当前未提权（重启后可能需要重新提权）"
                    else "内核正常 · 尚未获取 root"
                Privilege.Jailbreak -> "Bootloader 上锁 · 运行在越狱态"
                Privilege.Permanent -> "Bootloader 已解锁 · 永久提权"
            }
    }

    fun detect(context: android.content.Context? = null): Result {
        val ev = mutableListOf<String>()

        // ---- 1. bootloader 相关 prop ----
        val flashLocked = prop("ro.boot.flash.locked")
        val vbState = prop("ro.boot.verifiedbootstate")
        val warranty = prop("ro.boot.warranty_bit")
        val debuggable = prop("ro.debuggable")
        val secure = prop("ro.secure")

        if (flashLocked.isNotBlank()) ev += "ro.boot.flash.locked=$flashLocked"
        if (vbState.isNotBlank()) ev += "ro.boot.verifiedbootstate=$vbState"
        if (warranty.isNotBlank()) ev += "ro.boot.warranty_bit=$warranty"

        // ---- 2. 收集证据 ----
        // 强证据：内核模块 / su 可执行
        val modTrace = readModulesTrace()
        if (modTrace != null) ev += modTrace

        val suPaths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su")
        val suFound = suPaths.filter { runCatching { File(it).exists() }.getOrDefault(false) }
        if (suFound.isNotEmpty()) ev += "发现 su：${suFound.joinToString()}"

        // 弱证据：管理器已安装
        val managerPkgs = listOf(
            "me.weishu.kernelsu", "com.sukisu.ultra", "com.sukisu.nova",
            "com.rifsxd.ksunext", "io.milksu.manager", "com.xecpro.kernel",
            "com.sevenk.core", "com.topjohnwu.magisk", "me.bmax.apatch",
        )
        val installed = managerPkgs.filter { isPkgInstalled(context, it) }
        if (installed.isNotEmpty()) ev += "已装管理器：${installed.joinToString()}"
        if (debuggable == "1" && secure == "0") ev += "ro.debuggable=1 且 ro.secure=0"

        val strongTrace = (modTrace != null) || suFound.isNotEmpty()
        val weakTrace = installed.isNotEmpty()

        // ---- 3. KSU 是内建还是 LKM ----
        val kernelStr = runCatching { File("/proc/version").readText() }
            .getOrDefault("").lowercase()
        val ksuBuiltin = kernelStr.contains("-ksu") || kernelStr.contains("sukisu") ||
            kernelStr.contains("kernelsu")

        // ---- 4. bootloader 判定 ----
        val propSaysLocked = flashLocked == "1" || vbState == "green"

        val bootloader: Bootloader = when {
            // 伪回锁：说上锁，但内核里是内建 KSU（说明内核被刷过 → 必然解锁过）
            propSaysLocked && ksuBuiltin && strongTrace -> Bootloader.Spoofed
            propSaysLocked -> Bootloader.Locked
            flashLocked == "0" || vbState == "orange" || vbState == "yellow" -> Bootloader.Unlocked
            warranty == "1" -> Bootloader.Unlocked
            else -> Bootloader.Unknown
        }

        // ---- 5. 提权判定（只看强证据）----
        val privilege: Privilege = when {
            !strongTrace -> Privilege.NotRooted
            bootloader == Bootloader.Unlocked -> Privilege.Permanent
            bootloader == Bootloader.Spoofed -> Privilege.Permanent
            else -> Privilege.Jailbreak
        }

        val managerOnly = !strongTrace && weakTrace

        return Result(bootloader, privilege, ev, managerOnly).also { r ->
            android.util.Log.i(
                "ArbiterRoot",
                "bootloader=$bootloader privilege=$privilege " +
                    "strong=$strongTrace weak=$weakTrace ksuBuiltin=$ksuBuiltin managerOnly=$managerOnly " +
                    "evidence=$ev"
            )
        }
    }

    private fun prop(key: String): String = runCatching {
        val p = ProcessBuilder("getprop", key).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText().trim()
        p.waitFor()
        out
    }.getOrDefault("")

    /** 走 PackageManager（App 进程执行 pm 命令会被拒）。 */
    private fun isPkgInstalled(context: android.content.Context?, pkg: String): Boolean {
        if (context == null) return false
        return runCatching {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
    }

    private fun readModulesTrace(): String? = runCatching {
        val f = File("/proc/modules")
        if (!f.canRead()) return@runCatching null
        val text = f.readText()
        val hits = listOf("kernelsu", "kpm", "magisk", "susfs", "apatch", "skroot")
            .filter { text.contains(it, ignoreCase = true) }
        if (hits.isEmpty()) null else "内核模块：${hits.joinToString()}"
    }.getOrNull()
}
