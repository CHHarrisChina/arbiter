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

    /**
     * @param suConfirmed 是否确认过能拿到 su root（由 [SuBridge] 的结果或提权成功回写）。
     *
     * 为什么要这个参数：强证据原本只走「uu=2000 通道读 /proc/modules」，
     * 但那条通道本身可能不可用（Shizuku 版本差异、服务未绑定、被 SO 占用等），
     * 一抖就把「明明已越狱」判成「待提权」。
     * 而「su -c id 能拿到 uid=0」本身就是内核里有 root 机制的铁证，
     * 比间接读模块列表更直接，所以把它并进强证据。
     */
    fun detect(
        context: android.content.Context? = null,
        suConfirmed: Boolean = false,
    ): Result {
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
        //
        // ⚠️ App 自身（untrusted_app 域）读 /proc/modules 会被 SELinux 直接拒绝，
        // File("/system/bin/su").exists() 也永远是 false —— KernelSU 的 su
        // 不是文件系统对象，而是 init 阶段的 execve 钩子，App 的挂载命名空间里根本没有它。
        // 所以这两条路在 App 身份下必然全灭，重启、刷新都没用。
        //
        // 但 uid=2000 的 shell 域两者都能用，而 App 手里正好有无线调试通道
        // （Shevery / Stellar / Shizuku，ShellRouter 自动选）。所以改成用 shell 身份查。
        val shellProbe = probeViaShell()
        if (shellProbe != null) {
            if (shellProbe.modCount > 0) ev += "内核模块：ksu(${shellProbe.modCount})"
            if (shellProbe.enforcing >= 0) ev += "enforce=${shellProbe.enforcing}"
            if (shellProbe.kernelRelease.isNotBlank()) ev += "内核：${shellProbe.kernelRelease.take(40)}"
            if (shellProbe.suUid == 0) ev += "shell 域 su 可用（uid=0）"
        } else {
            ev += "shell 通道未取到数据"
        }

        // 兜底：通道彻底不可用时（Shizuku 版本差异 / 服务未绑定 / 被 SO 占用），
        // 直接问一次 su。已被管理器授权时它会静默返回，不会弹窗；
        // 只有确实没授权才会弹 —— 而那正是用户需要知道的状态。
        val probeUsable = shellProbe != null &&
            (shellProbe.modCount > 0 || shellProbe.suUid == 0)
        val suFallback = if (!suConfirmed && !probeUsable) {
            val r = runCatching { SuBridge.requestRoot(timeoutMs = 2500) }.getOrNull()
            android.util.Log.i(
                "ArbiterRoot",
                "suFallback granted=${r?.granted} uid=${r?.uid} err=${r?.error} " +
                    "out=${r?.output?.take(80)}"
            )
            r?.granted == true
        } else false
        if (suFallback) ev += "su 探测通过（通道不可用，直接问 su）"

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

        val strongTrace = (shellProbe?.modCount ?: 0) > 0 || modTrace != null ||
            suFound.isNotEmpty() || suConfirmed || suFallback
        if (suConfirmed) ev += "su 已授权（uid=0 可获取）"
        val weakTrace = installed.isNotEmpty()

        // ---- 3. KSU 是内建还是 LKM ----
        // 内建 = 内核镜像被刷过/打过补丁（版本串里带 ksu 标记）→ 永久
        // LKM  = 运行时 late-load，镜像原样 → 越狱（重启就没了）
        val kernelStr = (shellProbe?.kernelRelease ?: "").ifBlank {
            runCatching { File("/proc/version").readText() }.getOrDefault("")
        }.lowercase()
        val ksuBuiltin = kernelStr.contains("-ksu") || kernelStr.contains("sukisu") ||
            kernelStr.contains("kernelsu")
        if (ksuBuiltin) ev += "内核已内建 KSU（镜像被改）"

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
        // 用户定义的判据：
        //   内核无 KO 加载            → 没提权
        //   有 KO + 镜像没被改        → 越狱（运行时加载，重启即失效）
        //   有 KO + 镜像被改/刷过     → 永久
        val privilege: Privilege = when {
            !strongTrace -> Privilege.NotRooted
            ksuBuiltin -> Privilege.Permanent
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

    /**
     * 用 uid=2000 的 shell 身份做检测。
     *
     * App 自己是 untrusted_app 域：`/proc/modules`、`/proc/version` 全部 Permission denied，
     * 而 `File("/system/bin/su").exists()` 在 KernelSU 上必然是 false
     * （su 是 execve 钩子，不在文件系统里）。三条强证据通道在 App 身份下全灭。
     *
     * shell 域（u:r:shell:s0）两条都能读，所以走无线调试通道代跑一次。
     * 没有任何可用通道时返回 null，调用方回退到弱证据。
     */
    private fun probeViaShell(): ShellProbe? = runCatching {
        android.util.Log.i(
            "ArbiterRoot",
            "通道选择=${runCatching { com.Harris.DSH.Arbiter.shell.ShellRouter.pick()?.label }
                .getOrNull() ?: "无"}"
        )
        // 顺带查 su：shell 域能拿到 uid=0 就说明 su 机制已可用，
        // 这条比读 /proc/modules 更直接（模块可能还没加载，但 su 已经能应答）
        val cmd = "echo M:; grep -cE 'kernelsu|kpm|susfs|apatch' /proc/modules 2>/dev/null; " +
            "echo V:; cat /proc/version 2>/dev/null; " +
            "echo E:; cat /sys/fs/selinux/enforce 2>/dev/null; " +
            "echo U:; su -c id 2>/dev/null || echo none"
        val out = SessionExec.run(cmd, 5000)
        android.util.Log.i("ArbiterRoot", "shellProbe raw=${out?.take(300)?.replace("\n", "\\n")}")
        if (out.isNullOrBlank() || out == "(无输出)" ||
            out.contains("失败") || out.contains("未授权")
        ) return null

        val mod = Regex("M:\\s*\\n?\\s*(\\d+)").find(out)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val ver = out.substringAfter("V:", "").substringBefore("E:").trim()
        val enf = Regex("E:\\s*\\n?\\s*(\\d+)").find(out)?.groupValues?.get(1)?.toIntOrNull() ?: -1
        val suUid = Regex("uid=(\\d+)").find(out.substringAfter("U:", ""))?.groupValues?.get(1)
            ?.toIntOrNull() ?: -1
        ShellProbe(mod, ver, enf, suUid)
    }.getOrNull()

    private data class ShellProbe(
        val modCount: Int,
        val kernelRelease: String,
        val enforcing: Int,
        val suUid: Int = -1,
    )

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
