package com.Harris.DSH.Arbiter.kallsyms

import android.content.Context
import com.Harris.DSH.Arbiter.ImageInspector
import com.Harris.DSH.Arbiter.chainrunner.OffsetTableFilter
import java.io.File

/**
 * boot.img → 整机完整符号表（App 侧生成，不依赖 PC 脚本）。
 *
 * ## 为什么要有它
 *
 * 提权链要的偏移表是「整机全量符号表」形态（十几万条 `name 0xaddr`）。
 * 之前这张表只能由 PC 上的 `tools/gen-offsets-conf.py` 生成，App 里
 * [com.Harris.DSH.Arbiter.kallsyms.KallsymsParser] 虽然写好了，却**没有接线**：
 * 「选择 boot.img」只读了 header 元信息，从没真正解析过符号。
 *
 * 这里把链路补齐：
 *
 * ```
 * boot.img
 *   → ImageInspector.extractKernel()   取出 kernel 段（v3/v4 偏移 4096，v0~v2 按 page_size）
 *   → Lz4.maybeDecompress()            解压（legacy / frame 两种容器）
 *   → KallsymsParser.parse()           还原 kallsyms
 *   → 写 files/offsets-src/full_<model>_<release>.conf
 * ```
 *
 * 输出格式必须与 [OffsetTableFilter.parseFull] 的约定一致：
 * 每行 `name 0x<hex>`，`#` 开头为注释；地址是**未加 KASLR slide 的链接期地址**。
 *
 * ## 安全约束
 *
 * - 解析失败返回 [Report.ok] = false，**绝不返回半成品表**（错表会 panic 内核）
 * - 生成后若 assets 里有同名内置表，逐条比对并给出差异数，便于真机验证解析正确性
 */
object KernelTableGenerator {

    data class Report(
        val ok: Boolean,
        val message: String,
        /** 解析出的符号数（ok 时有效）。 */
        val symbolCount: Int = 0,
        /** 被丢弃的越界/不可打印项。 */
        val dropped: Int = 0,
        /** 写出的表文件（ok 时有效）。 */
        val file: File? = null,
        /** 是否与内置表做过比对（仅当 assets 里有同名表时）。 */
        val comparedWithBuiltin: Boolean = false,
        /** 与内置表不一致的符号条数。 */
        val mismatch: Int = 0,
        /** 内置表的符号数，便于对照。 */
        val builtinCount: Int = 0,
    )

    /**
     * 解析 boot.img 并生成完整符号表。
     *
     * @param kernelRelease 本机完整内核串（如 `6.12.69-android16-6-…`），写入表头用于溯源
     * @param onProgress 阶段回调；可能在 IO 线程调用，UI 层需自行切主线程
     */
    fun generate(
        ctx: Context,
        boot: File,
        kernelRelease: String,
        onProgress: (String) -> Unit = {},
    ): Report {
        if (!boot.exists() || boot.length() < 4096) {
            return Report(false, "文件太小或不存在：${boot.name}")
        }

        onProgress("取出内核段…")
        val kernel = ImageInspector.extractKernel(boot)
            ?: return Report(
                false,
                "取不到内核段：这多半是 init_boot.img（只有 ramdisk，没有 kernel），" +
                    "请改选 boot.img"
            )
        onProgress("内核段 ${kernel.size / 1024 / 1024} MB，开始解析 kallsyms…")

        val parsed = KallsymsParser.parse(kernel) { onProgress(it) }
            ?: return Report(
                false,
                "解析失败：镜像里没找到可用的 kallsyms 布局。" +
                    "可能不是本工具支持的内核镜像，或内核布局有大变化"
            )

        if (parsed.symbols.isEmpty()) {
            return Report(false, "解析结果为空，已放弃写入（不生成空表）")
        }

        val model = OffsetTableFilter.modelTag()
        val release = OffsetTableFilter.releaseTag(kernelRelease)
        val dir = OffsetTableFilter.srcDir(ctx)
        val out = File(dir, OffsetTableFilter.fullTableName(model, release))

        onProgress("写入 ${out.name}…")
        out.bufferedWriter(Charsets.UTF_8).use { w ->
            w.write("# format: 1\n")
            w.write("# kernel_release: $kernelRelease\n")
            w.write("# generated: app/kallsyms (symbols=${parsed.symbols.size}, dropped=${parsed.dropped})\n")
            for (s in parsed.symbols) {
                w.write(s.name)
                w.write(" ")
                w.write("0x")
                w.write(java.lang.Long.toHexString(s.addr))
                w.write("\n")
            }
        }

        // 内置表同名时逐条比对——真机上用来确认「App 解析结果 == PC 脚本结果」
        var compared = false
        var mismatch = 0
        var builtinCount = 0
        runCatching {
            ctx.assets.open("offsets-src/${out.name}").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()?.let { builtinText ->
            val a = OffsetTableFilter.parseFull(builtinText)
            val b = OffsetTableFilter.parseFull(out.readText())
            builtinCount = a.size
            compared = true
            val keys = HashSet<String>(a.size + b.size)
            keys.addAll(a.keys)
            keys.addAll(b.keys)
            for (k in keys) if (a[k] != b[k]) mismatch++
        }

        onProgress("完成")
        return Report(
            ok = true,
            message = "已生成完整符号表：${parsed.symbols.size} 个符号" +
                if (parsed.dropped > 0) "（丢弃 ${parsed.dropped} 个越界项）" else "",
            symbolCount = parsed.symbols.size,
            dropped = parsed.dropped,
            file = out,
            comparedWithBuiltin = compared,
            mismatch = mismatch,
            builtinCount = builtinCount,
        )
    }
}
