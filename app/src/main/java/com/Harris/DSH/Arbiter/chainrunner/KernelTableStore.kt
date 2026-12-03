package com.Harris.DSH.Arbiter.chainrunner

import android.content.Context
import java.io.File

/**
 * 内核偏移表仓库 —— 按「漏洞 × 平台」隔离的目录 + 动态扫描。
 *
 * ## 为什么要按 CVE 分目录
 *
 * 用户明确要求：**不同漏洞的偏移表不能混在一起**。
 * 因为不同 CVE 的利用完全独立，98260 的表拿去跑 99491 只会得到错地址然后 panic。
 * 目录隔离是最直接的防线：
 *
 * ```
 * files/chains/CVE-2026-98260/prague/6.12.69-...conf
 * files/chains/CVE-2026-98260/violin/...
 * files/chains/CVE-2026-99491/prague/...
 * files/chains/CVE-2026-99491/violin/...
 * ```
 *
 * ## 为什么动态扫描而不是写死清单
 *
 * 用户要求「以后加内核表不用改 UI」。所以：
 * - 目录里有哪些 `.conf`，UI 就显示哪些
 * - 文件名即内核 release（或带后缀），解析后与 `uname -r` 精确比对
 * - 新增表 = 丢一个文件进去，重启即生效
 *
 * ## 精确匹配原则
 *
 * 表头 `# kernel_release:` 必须与设备 `uname -r` **逐字符相同**。
 * 同一 KMI 下不同机型的符号不同（实测 6.12.58 都有两种内核），所以绝不能用前缀匹配。
 */
object KernelTableStore {

    /** 仓库根目录（App 私有，shell 域读不到，但 SO 由 App 以 root 环境喂路径）。 */
    private const val ROOT = "chains"

    /** 一张可用的偏移表。 */
    data class Table(
        /** 归属的 CVE。 */
        val cve: String,
        /** 归属的平台（prague / violin）。 */
        val platform: String,
        /** 文件名。 */
        val fileName: String,
        /** 文件绝对路径。 */
        val path: String,
        /** 从表头解析出的 kernel_release（可能为空 = 格式不对）。 */
        val release: String,
        /** 文件大小（字节）。 */
        val sizeBytes: Long,
        /** 表里有多少个字段（粗略统计，用于 UI 展示）。 */
        val fieldCount: Int,
    ) {
        /** 是否是内置的那份（随 App 打包的基线）。 */
        val isBuiltin: Boolean get() = fileName.startsWith("builtin-")
    }

    /** 某个 CVE + 平台下的目录。 */
    fun dirFor(ctx: Context, cve: String, platform: String): File =
        File(File(ctx.filesDir, ROOT), "$cve/$platform").apply { mkdirs() }

    /**
     * 扫描某个 CVE + 平台下的所有表。
     *
     * @return 按文件名排序；解析失败的也会返回（release 为空），UI 可提示无效
     */
    fun list(ctx: Context, cve: String, platform: String): List<Table> {
        val dir = dirFor(ctx, cve, platform)
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".conf", true) }
            ?: return emptyList()

        return files.sortedBy { it.name }.map { f ->
            val text = runCatching { f.readText() }.getOrDefault("")
            Table(
                cve = cve,
                platform = platform,
                fileName = f.name,
                path = f.absolutePath,
                release = parseRelease(text),
                sizeBytes = f.length(),
                fieldCount = text.lineSequence()
                    .count { it.isNotBlank() && !it.trimStart().startsWith("#") && it.contains(" 0x") },
            )
        }
    }

    /** 扫描全部（用于总览）。 */
    fun listAll(ctx: Context): Map<Pair<String, String>, List<Table>> {
        val out = LinkedHashMap<Pair<String, String>, List<Table>>()
        for (chain in ChainCatalog.CHAINS) {
            out[chain.cve to chain.platform] = list(ctx, chain.cve, chain.platform)
        }
        return out
    }

    /**
     * 找与本机内核**精确匹配**的表。
     *
     * @param release `uname -r` 全文
     * @return 命中的表；没有则 null
     */
    fun findExact(ctx: Context, cve: String, platform: String, release: String): Table? =
        list(ctx, cve, platform).firstOrNull { it.release.isNotEmpty() && it.release == release }

    /** 把一份表写入目录（用于导入 boot.img 生成后落盘）。 */
    fun save(ctx: Context, cve: String, platform: String, fileName: String, content: String): File {
        val dir = dirFor(ctx, cve, platform)
        val f = File(dir, fileName)
        f.writeText(content)
        return f
    }

    /** 删除一份表。 */
    fun delete(ctx: Context, cve: String, platform: String, fileName: String): Boolean =
        File(dirFor(ctx, cve, platform), fileName).delete()

    /** 从表文本解析 `# kernel_release: xxx`。 */
    private fun parseRelease(text: String): String {
        val line = text.lineSequence().firstOrNull {
            it.trimStart().startsWith("# kernel_release:")
        } ?: return ""
        return line.substringAfter(':').trim()
    }

    /**
     * 首次启动时把 assets 里的基线表铺到对应 CVE 目录。
     *
     * 目前 assets 里只有 98260/prague 的表，其余 CVE 目录为空（等生成或导入）。
     */
    fun seedFromAssets(ctx: Context) {
        // 98260 / prague：随 App 打包的那份
        val target = dirFor(ctx, "CVE-2026-98260", "prague")
        if (target.listFiles { f -> f.name.endsWith(".conf") }?.isEmpty() != false) {
            runCatching {
                ctx.assets.open("chains/98260/prague/offsets.conf").use { input ->
                    File(target, "builtin-6.12.69-android16-6.conf").outputStream().use {
                        input.copyTo(it)
                    }
                }
            }
        }
    }
}
