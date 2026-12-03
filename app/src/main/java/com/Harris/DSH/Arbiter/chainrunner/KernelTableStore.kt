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
     * 首次启动时把 assets 里的所有表铺到对应 CVE 目录。
     *
     * 必须**扫描目录**而不是硬编码单个文件名：
     * 以前写死 `offsets.conf` 一份，后来往 assets 里加的表永远不会出现在 App 里，
     * 表现为「明明打包了 3 张表，内核精确表页面只有 1 张」。
     *
     * 落盘时统一加 `builtin-` 前缀，便于区分随包基线与用户导入的表。
     */
    fun seedFromAssets(ctx: Context) {
        for ((cve, assetDir) in com.Harris.DSH.Arbiter.CVE_CHAIN_DIR) {
            val platforms = runCatching { ctx.assets.list("chains/$assetDir").orEmpty() }
                .getOrDefault(emptyArray())
            for (plat in platforms) {
                val target = dirFor(ctx, cve, plat)
                val confs = runCatching {
                    ctx.assets.list("chains/$assetDir/$plat").orEmpty()
                }.getOrDefault(emptyArray())
                    .filter { it.endsWith(".conf", ignoreCase = true) }

                val seeded = mutableSetOf<String>()
                for (name in confs) {
                    val destName = "builtin-$name"
                    seeded += destName
                    val dest = File(target, destName)
                    // 总是覆盖：目标是 builtin-* 前缀，只属于随包基线，
                    // 不会碰到用户自己导入的表（那些不带这个前缀）。
                    // 用「已存在就跳过」会导致换了 APK 之后盘上仍是旧表 —— 这里踩过。
                    runCatching {
                        ctx.assets.open("chains/$assetDir/$plat/$name").use { input ->
                            dest.outputStream().use { out -> input.copyTo(out) }
                        }
                    }
                }
                // 清掉 assets 里已经没有的内置表。
                // 否则改名或删表之后，旧文件会一直留在盘上，
                // 表现就是「打包了 3 张，App 里显示 4 张」。
                runCatching {
                    target.listFiles { f -> f.name.startsWith("builtin-") }?.forEach { old ->
                        if (old.name !in seeded) old.delete()
                    }
                }
            }
        }
    }
}
