package com.Harris.DSH.Arbiter.manager

import java.io.File
import java.io.RandomAccessFile

/**
 * ksud 检测器 —— 用**内容指纹**识别各分支管理器的 ksud，不看文件名。
 *
 * ## 为什么不能按文件名找
 *
 * 各分支把 ksud 伪装成了完全不同的名字，实测：
 *
 * | 管理器 | ksud 的真实文件 |
 * |---|---|
 * | 官方 KernelSU | `libksud.so` |
 * | **XEC** | **`libxeccli.so`**（19 MB，还塞了 busybox 等） |
 * | KSUN / 杂鱼等分支 | 又是别的名字 |
 *
 * GhostKey 只认固定路径/包名，所以「官方一脉能检测到，XEC 检测不到」。
 * 月虹改成扫所有 .so + 内容指纹，XEC 就能认出来了。本类沿用这个思路。
 *
 * ## 三层验证（缺一不可）
 *
 * 1. **主标记**：`"Load kernelsu.ko and execute late-load stage scripts"`
 *    —— 用 Boyer-Moore-Horspool 跳表加速，先快速定位候选；
 * 2. **四个标记齐全**：避免主标记偶然出现在无关文件里；
 * 3. **跑 `late-load --help`**：确认输出含 `--kmi` / `--allow-shell` / `--package-name`。
 *
 * ⚠️ 第 3 步不能省。XEC 的 `libxeccli.so` 里 `--kmi` 这个**字面量出现 0 次**
 * （clap 在运行时拼参数名），但 `--help` 输出里确实有。只靠 strings 会漏判。
 */
object KsudDetector {

    /** 四个特征串，必须全部命中。 */
    private val BINARY_MARKERS = listOf(
        "Load kernelsu.ko and execute late-load stage scripts",
        "Pass allow_shell=1 when loading kernelsu.ko",
        "Specify kernel KMI version instead of auto-detection",
        "manager package name",
    )

    /** `late-load --help` 必须包含的参数名。 */
    private val HELP_OPTIONS = listOf("--kmi", "--allow-shell", "--package-name")

    /** 小于这个尺寸的文件不可能是 ksud（官方 400KB 起，XEC 19MB）。 */
    private const val MIN_LIB_SIZE = 32L * 1024

    /** 单文件扫描上限，防止误扫超大文件卡住。 */
    private const val MAX_SCAN_SIZE = 32L * 1024 * 1024

    data class Ksud(
        /** 所属管理器包名。 */
        val packageName: String,
        /** 管理器显示名。 */
        val label: String,
        /** ksud 文件绝对路径（通常位于 nativeLibraryDir）。 */
        val path: String,
        val size: Long,
    ) {
        /** 复制到 App 私有目录后的名字，避免原路径带随机后缀变化。 */
        val stagedName: String get() = "ksud"
    }

    /**
     * 在候选目录里找 ksud。
     *
     * @param packageName 管理器包名
     * @param label 管理器显示名
     * @param nativeLibDir 该管理器的 nativeLibraryDir（由 PackageManager 提供）
     * @return 找到的 ksud；没有则 null
     */
    fun find(
        packageName: String,
        label: String,
        nativeLibDir: String?,
    ): Ksud? {
        if (nativeLibDir.isNullOrBlank()) return null
        val dir = File(nativeLibDir)
        if (!dir.isDirectory) return null

        // 候选：所有足够大的文件（有的分支不用 .so 后缀，这里不按扩展名过滤）
        val candidates = dir.listFiles()
            ?.filter { it.isFile && it.length() >= MIN_LIB_SIZE }
            ?.sortedByDescending { it.length() }      // 大的更可能是 ksud（XEC 那个 19MB）
            ?: return null
        if (candidates.isEmpty()) return null

        // 逐个做内容指纹，命中的第一个即可（按大小降序，通常第一次就中）
        val hit = candidates.firstOrNull { hasMarkers(it) } ?: return null

        return Ksud(packageName, label, hit.absolutePath, hit.length())
    }

    /**
     * 四串齐全才算通过。
     *
     * 先查主标记（BMH 加速），没有就直接排除，避免对每个文件都跑四次全文搜索。
     */
    private fun hasMarkers(file: File): Boolean = runCatching {
        val primary = BINARY_MARKERS.first().toByteArray(Charsets.US_ASCII)
        val data = readHead(file) ?: return@runCatching false

        if (indexOf(data, primary) < 0) return@runCatching false

        BINARY_MARKERS.forEach { m ->
            if (indexOf(data, m.toByteArray(Charsets.US_ASCII)) < 0) return@runCatching false
        }
        true
    }.getOrDefault(false)

    /** 读文件头部（最多 MAX_SCAN_SIZE），避免把 19MB 全读进内存多次。 */
    private fun readHead(file: File): ByteArray? = runCatching {
        val len = minOf(file.length(), MAX_SCAN_SIZE).toInt()
        if (len <= 0) return@runCatching null
        ByteArray(len).also { buf ->
            RandomAccessFile(file, "r").use { it.readFully(buf) }
        }
    }.getOrNull()

    /**
     * Boyer-Moore-Horspool 搜索。
     *
     * 对 19 MB 的文件用朴素搜索会明显卡顿，而 BMH 建一次跳表就能跳着扫。
     */
    private fun indexOf(hay: ByteArray, needle: ByteArray): Int {
        if (needle.isEmpty() || hay.size < needle.size) return -1

        val skip = IntArray(256) { needle.size }
        for (i in 0 until needle.size - 1) {
            skip[needle[i].toInt() and 0xFF] = needle.size - 1 - i
        }

        var i = 0
        val last = needle.size - 1
        while (i <= hay.size - needle.size) {
            var j = last
            while (j >= 0 && hay[i + j] == needle[j]) j--
            if (j < 0) return i
            i += skip[hay[i + last].toInt() and 0xFF]
        }
        return -1
    }

    /**
     * 生成「验证 ksud 是否支持 late-load」的命令序列。
     *
     * ⚠️ **必须在提权后的 root shell 里执行**，不能在 App 进程里跑，原因有二：
     * 1. `/data/app/.../lib/` 下的 .so 通常没有 `+x`，App 无法直接 exec；
     * 2. App 域的 SELinux 策略不允许执行磁盘上的任意文件。
     *
     * 所以在 App 侧只做「读文件 + 内容指纹」（纯读，安全），
     * 真正跑 `--help` 放到 shell 里。这也顺带避免了误执行未知二进制。
     *
     * @param workDir root shell 中可写的目录（App 私有目录，提权后 uid=0 可写）
     */
    fun buildVerifyCommands(ksud: Ksud, workDir: String): List<String> {
        val staged = "$workDir/${ksud.stagedName}"
        return listOf(
            "cp '${ksud.path}' '$staged' 2>/dev/null || true",
            "chmod 700 '$staged' 2>/dev/null || true",
            // 输出里含 --kmi / --allow-shell / --package-name 才算通过
            "timeout 2 '$staged' late-load --help 2>&1 | head -30",
        )
    }

    /** 从 `--help` 的输出文本判断是否支持 late-load 的三个参数。 */
    fun parseHelpOutput(output: String): Boolean =
        HELP_OPTIONS.all { output.contains(it) }

    /**
     * 从 `uname -r` 解析 KMI。
     *
     * 规则（KernelSU 官方）：`w.x-zzz-k` 是 KMI，**SubLevel 不算**。
     * ```
     * 6.12.69-android16-6-g586bfab1b9c5-...  →  android16-6.12
     * 6.1.75-android14-11-g...              →  android14-6.1
     * ```
     * 同 KMI 的 KO 通用，跨 KMI 绝不通用（vermagic + 符号 CRC + 结构布局三重不兼容）。
     */
    fun kmiFromRelease(release: String): String? {
        val android = Regex("""android(\d+)""").find(release)?.groupValues?.get(1)
            ?: return null
        val majorMinor = Regex("""^(\d+)\.(\d+)""").find(release) ?: return null
        val major = majorMinor.groupValues[1]
        val minor = majorMinor.groupValues[2]
        return "android$android-$major.$minor"
    }

    /**
     * CVE-2026-98260 覆盖的 KMI 白名单。
     *
     * 用户实测确认：**android13-5.10 ~ android17-6.18 全覆盖**；
     * 低于 android13（含 android12-5.10）的内核里没有这棵 posix-CPU-timer rbtree，
     * 即「漏洞代码根本不存在」，不是"修好了"而是"无从触发"。
     *
     * 注意区分：KMI 里的 android 号是**内核发布时代**，不是设备当前系统版本。
     * 例如 `android13-5.10` 是 Android 13 时代的 5.10 内核。
     */
    val VULNERABLE_KMIS = listOf(
        "android13-5.10",
        "android13-5.15",
        "android14-5.15",
        "android14-6.1",
        "android15-6.6",
        "android16-6.12",
        "android17-6.18",
    )

    /** 该 KMI 是否存在 98260 的漏洞代码。 */
    fun hasVulnerabilityCode(kmi: String): Boolean = kmi in VULNERABLE_KMIS
}
