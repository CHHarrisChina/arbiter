package com.Harris.DSH.Arbiter

import java.io.File

/**
 * 系统负载（CPU + 内存综合）。
 *
 * 为什么需要它：提权链里的漏洞利用都有**时序竞争**（timer UAF、uhid 堆喷等），
 * 系统负载高时调度抖动变大，命中率会明显下降。
 * 所以在开始提权前，应该让用户看到当前负载，并建议降到一个安全阈值以下。
 *
 * 数据来源：
 *  - CPU：`/proc/stat`（**普通 app 被 SELinux 禁止读取**，需要 Shizuku/root 通道）
 *  - 内存：`/proc/meminfo`（普通 app 可读）
 *
 * 注意不要用 `/proc/loadavg`——那是运行队列长度（可远超核心数），
 * 不是 CPU 使用率，除以核心数会得到荒谬的数值。
 */
data class SystemLoad(
    /** CPU 使用率 0..1；null 表示无权限或读取失败 */
    val cpu: Float?,
    /** 内存使用率 0..1 */
    val mem: Float,
    /** 综合负载 0..1（有 CPU 时 = CPU×0.6+内存×0.4，否则退化为内存） */
    val overall: Float,
    /** CPU 读取状态说明（null 表示正常拿到数值） */
    val cpuNote: String? = null,
) {
    val cpuAvailable: Boolean get() = cpu != null

    val level: LoadLevel
        get() = when {
            overall < 0.45f -> LoadLevel.Low
            overall < 0.75f -> LoadLevel.Medium
            else -> LoadLevel.High
        }

    /** 是否适合开始提权（阈值 45%） */
    val readyForExploit: Boolean get() = overall < 0.45f

    val percentText: String get() = "${(overall * 100).toInt()}%"
}

enum class LoadLevel(val label: String) {
    Low("低"),
    Medium("中"),
    High("高"),
}

/** 上一次 /proc/stat 采样（用于算 CPU 增量）。 */
private var lastTotal = 0L
private var lastIdle = 0L

/** 解析 /proc/stat 的 cpu 行为 (total, idle)。 */
private fun parseCpuLine(line: String): Pair<Long, Long>? {
    val parts = line.trim().split(Regex("\\s+")).drop(1)
    if (parts.size < 4) return null
    val nums = parts.mapNotNull { it.toLongOrNull() }
    if (nums.size < 4) return null
    // user nice system idle iowait irq softirq steal
    val idle = nums[3] + (nums.getOrNull(4) ?: 0L)
    val total = nums.take(8).sum()
    return total to idle
}

/**
 * 反射调用 `Shizuku.newProcess` 执行命令。
 *
 * 该方法标注了 `@RestrictTo`，编译期不可直接引用，但运行期存在。
 * 相比 UserService：不依赖我们自己的 AIDL 服务绑定，
 * Shevery / Stellar 这类只保证 binder 兼容的通道也能用。
 */
private fun execViaNewProcess(cmd: String): String? {
    return runCatching {
        val shizukuClass = Class.forName("rikka.shizuku.Shizuku")
        val method = shizukuClass.getMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        )
        val proc = method.invoke(null, arrayOf("sh", "-c", cmd), null, null) ?: return null
        val pc = proc.javaClass
        val input = pc.getMethod("getInputStream").invoke(proc) as? java.io.InputStream
            ?: return null
        val text = input.bufferedReader().use { it.readText() }
        runCatching { pc.getMethod("destroy").invoke(proc) }
        text
    }.getOrNull()
}

/**
 * 通过 Shevery 官方 API 执行命令（execFast）。
 *
 * 这是 Shevery 推荐的通道：单次 Parcel 交易、有界输出、超时可控，
 * 不依赖我们自己的 UserService 绑定（Shevery 存根不支持那个）。
 */
private fun execViaShevery(cmd: Array<String>): String? {
    return runCatching {
        if (!com.hamondev.shevery.api.SheveryPrivilege.isGranted()) return null
        if (!com.hamondev.shevery.api.SheveryPrivilege.hasCapability(
                com.hamondev.shevery.api.SheveryApiConstants.CAP_SHELL_EXEC
            )
        ) return null
        val res = com.hamondev.shevery.api.SheveryPrivilege.execFast(cmd)
        if (res.timedOut || res.exitCode != 0) return null
        res.outputText
    }.getOrNull()
}

/** 依次尝试 Shevery execFast → 反射 newProcess → UserService，返回原始输出。 */
private fun readStatRaw(): String? {
    // 0. 会话流（三家原生 open() 都能跑通；一次性 API 在 Shevery/Shizuku 上都不可靠）
    SessionExec.run("cat /proc/stat", 3500)?.let { if (it.contains("cpu ")) return it }

    // 1. Shevery 官方 API（最优先：单次交易、无需绑定 UserService）
    execViaShevery(arrayOf("cat", "/proc/stat"))?.let { if (it.contains("cpu ")) return it }

    // 2. 反射 Shizuku.newProcess
    val viaNew = execViaNewProcess("cat /proc/stat")
    if (viaNew != null && viaNew.contains("cpu ")) return viaNew

    // 3. UserService（原生 Shizuku 才可用）
    val viaSvc = runCatching { ShizukuExecutor.exec("cat /proc/stat", 3000) }.getOrNull()
    if (viaSvc != null && viaSvc.contains("cpu ")) return viaSvc
    return null
}

/**
 * 通过 shell 通道读取 `/proc/stat` 并计算 CPU 使用率。
 *
 * 失败时返回原因（用于界面提示），成功时 reason 为 null。
 */
private fun readCpuViaShellWithReason(): Pair<Float?, String?> {
    val raw = readStatRaw() ?: return null to "通道不可用"

    val line = raw.lineSequence().firstOrNull { it.startsWith("cpu ") }
        ?: return null to raw.trim().take(28)

    val parsed = parseCpuLine(line) ?: return null to "解析失败"
    val (total, idle) = parsed

    if (lastTotal == 0L) {
        // 首次采样：稍后再读一次，用差值算即时占用率
        runCatching { Thread.sleep(150) }
        val raw2 = readStatRaw() ?: return null to "二次采样失败"
        val line2 = raw2.lineSequence().firstOrNull { it.startsWith("cpu ") }
        val parsed2 = line2?.let { parseCpuLine(it) } ?: return null to "二次采样失败"
        lastTotal = parsed2.first
        lastIdle = parsed2.second
        val dTotal = parsed2.first - total
        val dIdle = parsed2.second - idle
        if (dTotal <= 0L) return null to "采样间隔过短"
        return ((dTotal - dIdle).toFloat() / dTotal).coerceIn(0f, 1f) to null
    }

    val dTotal = total - lastTotal
    val dIdle = idle - lastIdle
    lastTotal = total
    lastIdle = idle
    if (dTotal <= 0L) return null to "采样间隔过短"
    return ((dTotal - dIdle).toFloat() / dTotal).coerceIn(0f, 1f) to null
}

/** 从 /proc/meminfo 计算内存使用率（普通 app 可读）。 */
private fun readMemPercent(): Float {
    return runCatching {
        val lines = File("/proc/meminfo").readLines()
        fun kb(key: String): Long = lines
            .firstOrNull { it.startsWith(key) }
            ?.substringAfter(':')?.trim()
            ?.split(Regex("\\s+"))?.firstOrNull()
            ?.toLongOrNull() ?: 0L
        val total = kb("MemTotal")
        val avail = kb("MemAvailable")
        if (total > 0L) ((total - avail).toFloat() / total).coerceIn(0f, 1f) else 0f
    }.getOrDefault(0f)
}

/**
 * 读取当前系统负载。
 *
 * @param shellAvailable Shizuku/root 通道是否可用；不可用时 CPU 为 null，
 *                       综合负载退化为只看内存。
 */
fun readSystemLoad(shellAvailable: Boolean): SystemLoad {
    var note: String? = null
    val cpu = if (shellAvailable) {
        val (value, reason) = readCpuViaShellWithReason()
        note = reason
        value
    } else null
    val mem = readMemPercent()
    val overall = if (cpu != null) {
        (cpu * 0.6f + mem * 0.4f).coerceIn(0f, 1f)
    } else {
        mem
    }
    if (note == null && cpu == null && !shellAvailable) note = "需授权"
    return SystemLoad(cpu = cpu, mem = mem, overall = overall, cpuNote = note)
}

/**
 * 提权准备项：告诉用户「还差什么才能开始」。
 * 权重合计 1.0，进度环据此计算。
 *
 * 注意文案语义：这是提权工具自身的流程，不是「向 root 管理器申请权限」。
 *  - 未完成：待提权
 *  - 进行中：正在提权中
 *  - 完成：okLabel（提权成功 / 管理器已加载 / 已授权）
 */
data class ReadinessItem(
    val name: String,
    val ok: Boolean,
    val weight: Float,
    val hint: String,
    /** 完成时的文案 */
    val okLabel: String,
    /** 未完成时的文案 */
    val pendingLabel: String,
    /** 是否正在提权（流程进行中） */
    val inProgress: Boolean = false,
) {
    /** 当前应展示的状态文案 */
    val statusLabel: String
        get() = when {
            ok -> okLabel
            inProgress -> "正在提权中"
            else -> pendingLabel
        }
}

/** 根据设备状态生成准备项与总进度。 */
fun readinessOf(profile: DeviceProfile, inProgress: Boolean = false): Pair<List<ReadinessItem>, Float> {
    // 提权状态文案：区分「已越狱 / 已解锁」，而不是一律「提权成功」。
    // 依据是 RootEvidence（不依赖 su 授权），所以「已提权但没授权无线调试」时
    // 也能正确显示，不会再误报「待提权」。
    val ev = profile.rootEvidence
    val rootOk = profile.hasRoot
    val rootOkLabel = when (ev?.privilege) {
        RootEvidence.Privilege.Jailbreak -> "已越狱"
        RootEvidence.Privilege.Permanent -> "已解锁"
        else -> "提权成功"
    }
    val rootDetail = when (ev?.privilege) {
        RootEvidence.Privilege.Jailbreak -> "Bootloader 上锁 · 运行在越狱态"
        RootEvidence.Privilege.Permanent -> "Bootloader 已解锁 · 永久提权"
        else -> "由提权链获取 uid 0"
    }

    val items = listOf(
        ReadinessItem(
            "Shizuku 通道", profile.shizukuReady, 0.35f,
            "用于写入临时文件、执行提权链",
            okLabel = "已授权", pendingLabel = "待授权",
        ),
        ReadinessItem(
            "root 提权", rootOk, 0.45f,
            rootDetail,
            okLabel = rootOkLabel, pendingLabel = "待提权",
            inProgress = inProgress && !rootOk,
        ),
        ReadinessItem(
            // 「已安装」和「已加载」是两件事：
            //   已安装 = APK 装着（弱证据，重启后可能没 root）
            //   已加载 = 内核模块在跑（强证据，RootEvidence 已确认）
            // 之前统一写「管理器已加载」，导致刷掉 root 后仍显示已加载，与事实不符。
            "root 管理器", (ev?.isRooted == true) && profile.managerInstalled, 0.20f,
            if (ev?.isRooted == true) "内核模块已加载，管理器可接管授权"
            else "APK 已安装，但内核模块未加载（重启后可能已失效）",
            okLabel = "已加载",
            pendingLabel = if (profile.managerInstalled) "已安装·未加载" else "未安装",
            inProgress = inProgress && rootOk && !profile.managerInstalled,
        ),
    )
    val progress = items.filter { it.ok }.sumOf { it.weight.toDouble() }.toFloat()
    return items to progress
}

/* ==================== 设备预热门禁 ====================
 *
 * 为什么需要：这条链依赖「B 片被 discard 后正好被 spray 覆盖」。设备刚开机时
 * SLUB/buddy 的碎片状态还在剧烈变化，覆盖窗口几乎抓不住，而抓不住的后果不是
 * 「没命中」而是**内核 panic**（reap 时 rb_erase 读到 SLUB freepointer）。
 *
 * 实测数据（同一台 prague）：
 *   uptime 约 2 分钟   → 3 次尝试，2 次 panic
 *   uptime 606~620 秒  → 3 次尝试，3 次命中
 * 茶叶方的反馈同样是「刚启动 5~10 分钟内失败率 >95%」。
 *
 * 所以这不是「建议」，是硬门槛：没到时间就拒绝运行，而不是让用户点了之后死机。
 */

/** 硬门槛：低于这个秒数直接拒绝运行 */
const val WARMUP_HARD_MIN_SEC = 480L      // 8 分钟
/** 建议值：达到它最稳（8~10 分钟之间允许运行，但会提示） */
const val WARMUP_PREFERRED_SEC = 600L     // 10 分钟

enum class WarmupLevel {
    /** uptime 读不到，无法判断；不阻塞，但要说明 */
    Unknown,
    /** 未到硬门槛：禁止运行 */
    TooEarly,
    /** 已过硬门槛但未到建议值：允许运行，提示更稳 */
    SuggestWait,
    /** 已充分预热 */
    Ready,
}

data class WarmupInfo(
    val uptimeSec: Long,
    val known: Boolean = true,
) {
    val level: WarmupLevel
        get() = when {
            !known -> WarmupLevel.Unknown
            uptimeSec < WARMUP_HARD_MIN_SEC -> WarmupLevel.TooEarly
            uptimeSec < WARMUP_PREFERRED_SEC -> WarmupLevel.SuggestWait
            else -> WarmupLevel.Ready
        }

    /** 是否允许开始提权 */
    val canStart: Boolean get() = level != WarmupLevel.TooEarly

    /** 距离硬门槛还差多少秒 */
    val remainingSec: Long get() = (WARMUP_HARD_MIN_SEC - uptimeSec).coerceAtLeast(0L)

    /** 距离建议值还差多少秒 */
    val remainingToBestSec: Long get() = (WARMUP_PREFERRED_SEC - uptimeSec).coerceAtLeast(0L)

    /** 预热进度 0..1（按建议值算，用于画倒计时环） */
    val progress: Float
        get() = if (!known) 1f
        else (uptimeSec.toFloat() / WARMUP_PREFERRED_SEC.toFloat()).coerceIn(0f, 1f)

    /** 剩余时间的可读文案，例如「3 分 20 秒」 */
    fun remainingText(sec: Long = remainingSec): String {
        if (sec <= 0L) return "0 秒"
        val m = sec / 60
        val s = sec % 60
        return when {
            m <= 0L -> "$s 秒"
            s == 0L -> "$m 分钟"
            else -> "$m 分 $s 秒"
        }
    }

    /** 门禁卡片的标题 */
    val title: String
        get() = when (level) {
            WarmupLevel.TooEarly -> "设备还在预热"
            WarmupLevel.SuggestWait -> "可以开始了，但再等等更稳"
            WarmupLevel.Ready -> "设备已预热"
            WarmupLevel.Unknown -> "无法读取开机时长"
        }

    /** 门禁卡片的正文 */
    val detail: String
        get() = when (level) {
            WarmupLevel.TooEarly ->
                "刚开机时内存碎片还在变化，此时提权容易失败并导致重启。" +
                    "请再等 ${remainingText()}。"
            WarmupLevel.SuggestWait ->
                "建议再等 ${remainingText(remainingToBestSec)}，成功率会更高。现在也可以开始。"
            WarmupLevel.Ready -> "开机 ${remainingText(uptimeSec)}，状态已稳定。"
            WarmupLevel.Unknown ->
                "读不到 /proc/uptime，无法判断预热状态。若刚开机，建议先静置 10 分钟。"
        }
}

/** 读取开机时长（秒）。失败返回 null。 */
fun readUptimeSeconds(): Long? {
    // 1) 首选 Android API：elapsedRealtime() = 开机以来的毫秒数（含深睡眠），
    //    语义与 /proc/uptime 一致（uptime 同样包含睡眠时间），且不需要任何权限。
    //    实测本机 SELinux 禁止 app 读 /proc/uptime（Permission denied），
    //    所以这里不能依赖文件读取。
    runCatching {
        return android.os.SystemClock.elapsedRealtime() / 1000L
    }
    // 2) 兜底：直接读文件（部分机型允许）
    runCatching {
        val text = File("/proc/uptime").readText()
        val first = text.trim().substringBefore(' ')
        first.toDoubleOrNull()?.let { return it.toLong() }
    }
    // 3) 最后才走 shell 通道（需要 Shizuku/root，启动早期通常还没授权）
    runCatching {
        val viaShevery = execViaShevery(arrayOf("cat", "/proc/uptime"))
        val first = viaShevery?.trim()?.substringBefore(' ')
        first?.toDoubleOrNull()?.let { return it.toLong() }
    }
    runCatching {
        val viaNew = execViaNewProcess("cat /proc/uptime")
        val first = viaNew?.trim()?.substringBefore(' ')
        first?.toDoubleOrNull()?.let { return it.toLong() }
    }
    return null
}

/** 读取预热状态。读不到时不阻塞（按 Unknown 处理）。 */
fun readWarmup(): WarmupInfo {
    val up = readUptimeSeconds()
    return if (up == null) WarmupInfo(0L, known = false) else WarmupInfo(up, known = true)
}
