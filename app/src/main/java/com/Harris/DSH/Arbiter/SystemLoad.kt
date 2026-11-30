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
    /** CPU 使用率 0..1；null 表示无权限读取 */
    val cpu: Float?,
    /** 内存使用率 0..1 */
    val mem: Float,
    /** 综合负载 0..1（有 CPU 时 = CPU×0.6+内存×0.4，否则退化为内存） */
    val overall: Float,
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

/**
 * 通过 shell（Shizuku/root）读取 `/proc/stat` 并计算 CPU 使用率。
 * 无权限时返回 null。
 */
private fun readCpuViaShell(): Float? {
    val line = runCatching {
        ShizukuExecutor.exec("cat /proc/stat", 3000)
            .lineSequence()
            .firstOrNull { it.startsWith("cpu ") }
    }.getOrNull() ?: return null

    val parts = line.trim().split(Regex("\\s+")).drop(1)
    if (parts.size < 4) return null
    val nums = parts.mapNotNull { it.toLongOrNull() }
    if (nums.size < 4) return null

    // user nice system idle iowait irq softirq steal
    val idle = nums[3] + (nums.getOrNull(4) ?: 0L)
    val total = nums.take(8).sum()

    val prevTotal = lastTotal
    val prevIdle = lastIdle
    lastTotal = total
    lastIdle = idle

    if (prevTotal == 0L) return null                 // 首次采样无基准
    val dTotal = total - prevTotal
    val dIdle = idle - prevIdle
    if (dTotal <= 0L) return null
    return ((dTotal - dIdle).toFloat() / dTotal).coerceIn(0f, 1f)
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
    val cpu = if (shellAvailable) readCpuViaShell() else null
    val mem = readMemPercent()
    val overall = if (cpu != null) {
        (cpu * 0.6f + mem * 0.4f).coerceIn(0f, 1f)
    } else {
        mem
    }
    return SystemLoad(cpu = cpu, mem = mem, overall = overall)
}

/**
 * 提权准备项：告诉用户「还差什么才能开始」。
 * 权重合计 1.0，进度环据此计算。
 */
data class ReadinessItem(
    val name: String,
    val ok: Boolean,
    val weight: Float,
    val hint: String,
)

/** 根据设备状态生成准备项与总进度。 */
fun readinessOf(profile: DeviceProfile): Pair<List<ReadinessItem>, Float> {
    val items = listOf(
        ReadinessItem(
            "Shizuku 通道", profile.shizukuReady, 0.35f,
            "用于写入临时文件、执行提权链"
        ),
        ReadinessItem(
            "root 授权", profile.hasRoot, 0.45f,
            "提权成功后由管理器授权"
        ),
        ReadinessItem(
            "root 管理器", profile.managerInstalled, 0.20f,
            "KernelSU / SukiSU 等，负责加载内核模块"
        ),
    )
    val progress = items.filter { it.ok }.sumOf { it.weight.toDouble() }.toFloat()
    return items to progress
}
