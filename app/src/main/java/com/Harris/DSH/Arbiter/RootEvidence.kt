package com.Harris.DSH.Arbiter

import java.io.File

/**
 * 提权痕迹检测 —— 不依赖 su 授权，也不依赖 Shizuku。
 *
 * ## 要解决的问题
 *
 * 原来 `hasRoot` 是写死的 `false`，所以「设备已经提权、但用户没授权无线调试/root」时
 * 界面仍显示「待提权」——与实际情况完全不符。
 *
 * ## 判定模型（用户明确定义）
 *
 * ```
 * Bootloader 上锁 + 内核正在跑提权态  → 越狱（jailbreak）
 * Bootloader 已解锁 + 内核正在跑提权态 → 永久（permanent，显示「已解锁」）
 * 无提权痕迹                          → 待提权
 * ```
 *
 * ## 为什么「上锁 + 有提权痕迹」= 越狱
 *
 * 正常上锁设备不可能加载第三方内核模块（KernelSU/Magisk），
 * 一旦出现这种组合，只能是用了某种越狱手段绕过了锁。
 *
 * ## 伪回锁（用户提到的难点）
 *
 * 常见手法：
 *  - Magisk/KSU 模块用 `resetprop` 把 `ro.boot.flash.locked` 改回 `1`
 *  - 直接改 `ro.boot.verifiedbootstate` 伪装成 `green`
 *  - 改 `ro.boot.warranty_bit`
 *
 * 对策：**不信单一 prop，做交叉验证**。
 *  - `ro.boot.*` 是 bootloader 传给内核的，被改过往往和「其它痕迹」矛盾
 *  - 检查 `ro.debuggable`、`init.svc.*`、模块痕迹
 *  - 上锁却开着 `ro.debuggable=1` → 高度可疑
 */
object RootEvidence {

    /** Bootloader 状态。 */
    enum class Bootloader {
        /** 检测不到（信息不足）。 */
        Unknown,
        /** 确实上锁。 */
        Locked,
        /** 已解锁。 */
        Unlocked,
        /** 伪回锁：prop 声称上锁，但存在矛盾痕迹。 */
        Spoofed,
    }

    /** 提权状态。 */
    enum class Privilege {
        /** 无提权痕迹。 */
        NotRooted,
        /** 越狱：BL 上锁但提权态在跑。 */
        Jailbreak,
        /** 永久：BL 已解锁且提权态在跑。 */
        Permanent,
    }

    data class Result(
        val bootloader: Bootloader,
        val privilege: Privilege,
        /** 判定依据（UI 可展示，便于用户核对）。 */
        val evidence: List<String>,
    ) {
        /** 是否已提权（越狱或永久都算）。 */
        val isRooted: Boolean get() = privilege != Privilege.NotRooted

        /** 给主页状态用的短标签。 */
        val label: String
            get() = when (privilege) {
                Privilege.NotRooted -> "待提权"
                Privilege.Jailbreak -> "已越狱"
                Privilege.Permanent -> "已解锁"
            }

        /** 详细说明。 */
        val detail: String
            get() = when (privilege) {
                Privilege.NotRooted -> "内核正常 · 尚未获取 root"
                Privilege.Jailbreak -> "Bootloader 上锁 · 运行在越狱态"
                Privilege.Permanent -> "Bootloader 已解锁 · 永久提权"
            }
    }

    /**
     * 执行检测。
     *
     * 全部使用 App 权限可读的信号，**不需要 root、不需要 Shizuku**。
     *
     * ⚠️ 不能用 `pm path` 查包——那是 shell 命令，App 进程执行会被拒。
     * 必须走 [android.content.pm.PackageManager]。
     */
    fun detect(context: android.content.Context? = null): Result {
        val ev = mutableListOf<String>()

        // ---- 1. bootloader 相关 prop ----
        val flashLocked = prop("ro.boot.flash.locked")      // 1=锁 0=解锁
        val vbState = prop("ro.boot.verifiedbootstate")     // green/yellow/orange
        val warranty = prop("ro.boot.warranty_bit")         // 小米：0=未失效 1=已失效
        val debuggable = prop("ro.debuggable")
        val secure = prop("ro.secure")

        if (flashLocked.isNotBlank()) ev += "ro.boot.flash.locked=$flashLocked"
        if (vbState.isNotBlank()) ev += "ro.boot.verifiedbootstate=$vbState"
        if (warranty.isNotBlank()) ev += "ro.boot.warranty_bit=$warranty"

        // ---- 2. 提权痕迹（不依赖 su）----
        val traces = mutableListOf<String>()

        // 2a. 管理器已安装（最有价值的信号：用户装了 KSU/Magisk 管理器）
        //     必须用 PackageManager，不能用 pm 命令（App 进程无 shell 权限）
        val managerPkgs = listOf(
            "me.weishu.kernelsu", "com.sukisu.ultra", "com.sukisu.nova",
            "com.rifsxd.ksunext", "io.milksu.manager", "com.xecpro.kernel",
            "com.sevenk.core", "com.topjohnwu.magisk", "me.bmax.apatch",
        )
        val installed = managerPkgs.filter { isPkgInstalled(context, it) }
        if (installed.isNotEmpty()) {
            traces += "已装管理器：${installed.joinToString()}"
        }

        // 2b. /proc/modules 里是否已有内核模块（部分机型 App 可读）
        val modTrace = readModulesTrace()
        if (modTrace != null) traces += modTrace

        // 2c. 常见 su 路径
        val suPaths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su")
        val suFound = suPaths.filter { runCatching { File(it).exists() }.getOrDefault(false) }
        if (suFound.isNotEmpty()) traces += "发现 su：${suFound.joinToString()}"

        // 2d. 包管理里能看到 su 相关进程痕迹
        if (debuggable == "1" && secure == "0") {
            traces += "ro.debuggable=1 且 ro.secure=0（调试态）"
        }

        traces.forEach { ev += it }
        val hasTrace = traces.isNotEmpty()

        // ---- 3. 判定 Bootloader 状态 ----
        val propSaysLocked = flashLocked == "1" || vbState == "green"

        // 关键区分：KSU 是「LKM」还是「内建」？
        //   内建  → 内核被刷过 → BL 必然解锁过 → 现在显示"锁"就是伪回锁
        //   LKM   → 内核是原厂的，模块靠漏洞/root 加载 → BL 可以真的锁着（越狱）
        val kernelStr = prop("ro.kernel.version").ifBlank {
            runCatching {
                File("/proc/version").readText()
            }.getOrDefault("")
        }.lowercase()
        val ksuBuiltin = kernelStr.contains("-ksu") || kernelStr.contains("sukisu") ||
            kernelStr.contains("kernelsu")
        // 模块在跑但不是内建 → LKM
        val ksuLkm = (modTrace != null) && !ksuBuiltin

        // 判定：prop 说锁 + 内建 KSU ⇒ 伪回锁
        val bootloader: Bootloader = when {
            propSaysLocked && ksuBuiltin -> Bootloader.Spoofed
            propSaysLocked -> Bootloader.Locked
            flashLocked == "0" || vbState == "orange" || vbState == "yellow" -> Bootloader.Unlocked
            warranty == "1" -> Bootloader.Unlocked
            else -> Bootloader.Unknown
        }

        // ---- 4. 判定提权状态 ----
        // 伪回锁属于「永久」的一种：实际已解锁，只是伪装成锁。
        val privilege: Privilege = when {
            !hasTrace -> Privilege.NotRooted
            bootloader == Bootloader.Unlocked -> Privilege.Permanent
            bootloader == Bootloader.Spoofed -> Privilege.Permanent   // 伪回锁 = 永久
            // BL 显示锁且 KSU 走 LKM → 真锁 + 漏洞加载 = 越狱
            bootloader == Bootloader.Locked -> Privilege.Jailbreak
            else -> Privilege.Jailbreak
        }

        return Result(bootloader, privilege, ev).also { r ->
            android.util.Log.i(
                "ArbiterRoot",
                "bootloader=$bootloader privilege=$privilege " +
                    "hasTrace=$hasTrace ksuBuiltin=$ksuBuiltin ksuLkm=$ksuLkm " +
                    "traces=${traces.size} evidence=$ev"
            )
        }
    }

    // ---------------- 工具 ----------------

    /** 读 system prop（不需要 root）。 */
    private fun prop(key: String): String = runCatching {
        val p = ProcessBuilder("getprop", key).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText().trim()
        p.waitFor()
        out
    }.getOrDefault("")

    /**
     * 包是否已安装。
     *
     * 走 [android.content.pm.PackageManager]，因为 App 进程执行 `pm` 命令会被拒
     * （那是 shell 命令，需要 uid=2000）。这是之前检测一直返回「未提权」的根因。
     */
    private fun isPkgInstalled(context: android.content.Context?, pkg: String): Boolean {
        if (context == null) return false
        return runCatching {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
    }

    /** 从 /proc/modules 找内核模块痕迹。App 可能无权限，失败返回 null。 */
    private fun readModulesTrace(): String? = runCatching {
        val f = File("/proc/modules")
        if (!f.canRead()) return@runCatching null
        val text = f.readText()
        val hits = listOf("kernelsu", "kpm", "magisk", "susfs", "apatch", "skroot")
            .filter { text.contains(it, ignoreCase = true) }
        if (hits.isEmpty()) null else "内核模块：${hits.joinToString()}"
    }.getOrNull()
}
