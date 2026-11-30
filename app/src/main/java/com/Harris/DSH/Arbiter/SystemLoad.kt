package com.Harris.DSH.Arbiter

import java.io.File

/**
 * 系统负载（CPU + 内存综合）。
 *
 * 为什么需要它：提权链里的漏洞利用都有**时序竞争**（timer UAF、uhid 堆喷等），
 * 系统负载高时调度抖动变大，命中率会明显下降。
 * 所以在开始提权前，应该让用户看到当前负载，并建议降到一个安全阈值以下。
 *
 * 数据来源（普通应用即可读取，无需 root）：
 *  - `/proc/loadavg`    1 分钟平均负载（需要除以 CPU 核心数归一化）
 *  - `/proc/meminfo`    已用内存比例
 */
data class SystemLoad(
    /** CPU 负载 0..1（1 分钟平均 / 核心数） */
    val cpu: Float,
    /** 内存使用率 0..1 */
    val mem: Float,
    /** 综合负载 0..1（CPU 0.6 + 内存 0.4） */
    val overall: Float,
) {
    /** 负载等级：低 / 中 / 高 */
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
    Low("空闲"),
    Medium("中等"),
    High("偏高"),
}

/** 读取当前系统负载。 */
fun readSystemLoad(): SystemLoad {
    val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

    // /proc/loadavg: "0.85 0.62 0.48 1/1234 5678"
    val load1 = runCatching {
        File("/proc/loadavg").readText().trim()
            .split(Regex("\\s+"))
            .firstOrNull()
            ?.toFloatOrNull() ?: 0f
    }.getOrDefault(0f)
    val cpu = (load1 / cores).coerceIn(0f, 1f)

    // /proc/meminfo: "MemTotal:  12345678 kB"
    val mem = runCatching {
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

    val overall = (cpu * 0.6f + mem * 0.4f).coerceIn(0f, 1f)
    return SystemLoad(cpu = cpu, mem = mem, overall = overall)
}

/**
 * 提权准备项：告诉用户「还差什么才能开始」。
 * 权重合计 1.0，进度条据此计算。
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
