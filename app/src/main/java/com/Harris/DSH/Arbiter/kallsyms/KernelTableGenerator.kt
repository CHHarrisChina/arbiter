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
 * 之前这张表只能由 PC 上的脚本生成，App 里 [KallsymsParser] 虽然写好了，
 * 却**没有接线**：选择 boot.img 只读了 header 元信息，从没真正解析过符号。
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
 * ## 采用策略：解析永远允许，采用才校验
 *
 * - 文件名里的 release 取自**镜像里**的 `Linux version` 串，不是设备 uname
 * - 镜像 release == 设备内核 → 正常命名，提权流程会采用
 * - 不一致 → 仍然写出（供查看/导出），但文件名带 `_mismatch`，
 *   precheck 只认表头 release == 设备内核的表，所以不会被误用
 *
 * ## 安全约束
 *
 * - 解析失败返回 [Report.ok] = false，**绝不返回半成品表**（错表会 panic 内核）
 * - 写表时过滤非 C 标识符的编译器局部符号（`.compoundliteral*`、`__pi_$d.*`），
 *   与仓库里既有的表保持一致
 * - 与内置表比对时只比 C 标识符，额外/缺失分开报告
 */
object KernelTableGenerator {

    data class Report(
        val ok: Boolean,
        val message: String,
        /** 解析出的符号数（ok 时有效）。 */
        val symbolCount: Int = 0,
        /** 被丢弃的越界/不可打印项。 */
        val dropped: Int = 0,
        /** 被过滤掉的非 C 标识符符号数。 */
        val skippedNonIdent: Int = 0,
        /** 写出的表文件（ok 时有效）。 */
        val file: File? = null,
        /** 镜像里读到的完整内核 release 串。 */
        val imageRelease: String? = null,
        /** 设备当前内核（调用方传入）。 */
        val deviceRelease: String = "",
        /** 镜像 release 是否与设备内核一致；不一致时表不会被提权流程采用。 */
        val adopted: Boolean = true,
        /** 是否与内置表做过比对（仅当采用且 assets 里有同名表时）。 */
        val comparedWithBuiltin: Boolean = false,
        /** 与内置表地址不一致的符号数。 */
        val mismatch: Int = 0,
        /** 内置表独有的符号数（正常应为 0）。 */
        val onlyInBuiltin: Int = 0,
        /** 内置表的符号数，便于对照。 */
        val builtinCount: Int = 0,
    )

    /** C 标识符：仓库里既有的表只收这类名字。 */
    private val IDENT = Regex("[A-Za-z_][A-Za-z0-9_]*")

    /**
     * 解析 boot.img 并生成完整符号表。
     *
     * @param kernelRelease 设备当前完整内核串（uname -r），用于判断是否采用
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

        // 镜像自己的 release（不是设备 uname）—— 采用策略的依据
        val imageRelease = ImageInspector.findKernelRelease(kernel)
        val deviceRelease = kernelRelease.trim()
        val adopted = imageRelease == null || imageRelease == deviceRelease
        val headerRelease = imageRelease ?: deviceRelease

        val model = OffsetTableFilter.modelTag()
        val deviceTag = OffsetTableFilter.releaseTag(deviceRelease)
        val imageTag = OffsetTableFilter.releaseTag(headerRelease)
        val fileName = if (adopted) {
            OffsetTableFilter.fullTableName(model, deviceTag)
        } else {
            // 与设备内核不一致：另存，避免被提权流程当成当前内核的表
            "full_${model}_${imageTag}_mismatch.conf"
        }
        val dir = OffsetTableFilter.srcDir(ctx)
        val out = File(dir, fileName)

        onProgress("写入 ${out.name}…")
        var written = 0
        var skipped = 0
        out.bufferedWriter(Charsets.UTF_8).use { w ->
            w.write("# format: 1\n")
            w.write("# kernel_release: $headerRelease\n")
            w.write("# device_kernel: $deviceRelease\n")
            w.write(
                "# generated: app/kallsyms (symbols=${parsed.symbols.size}, " +
                    "dropped=${parsed.dropped})\n"
            )
            for (s in parsed.symbols) {
                if (!IDENT.matches(s.name)) {
                    skipped++
                    continue
                }
                w.write(s.name)
                w.write(" ")
                w.write("0x")
                w.write(java.lang.Long.toHexString(s.addr))
                w.write("\n")
                written++
            }
        }

        // 与内置表比对：只比 C 标识符；额外/缺失分开报
        var compared = false
        var mismatch = 0
        var onlyInBuiltin = 0
        var builtinCount = 0
        if (adopted) {
            runCatching {
                ctx.assets.open("offsets-src/$fileName")
                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrNull()?.let { builtinText ->
                val a = OffsetTableFilter.parseFull(builtinText)
                    .filterKeys { IDENT.matches(it) }
                val b = OffsetTableFilter.parseFull(out.readText())
                builtinCount = a.size
                compared = true
                for ((name, addr) in a) {
                    val mine = b[name]
                    if (mine == null) onlyInBuiltin++
                    else if (mine != addr) mismatch++
                }
            }
        }

        onProgress("完成")
        val head = when {
            !adopted ->
                "镜像内核与设备不一致，已写出 ${out.name}（不会被提权流程采用）"
            else ->
                "已生成完整符号表：$written 个符号" +
                    if (skipped > 0) "（过滤 $skipped 个编译器局部符号）" else ""
        }
        return Report(
            ok = true,
            message = head,
            symbolCount = written,
            dropped = parsed.dropped,
            skippedNonIdent = skipped,
            file = out,
            imageRelease = imageRelease,
            deviceRelease = deviceRelease,
            adopted = adopted,
            comparedWithBuiltin = compared,
            mismatch = mismatch,
            onlyInBuiltin = onlyInBuiltin,
            builtinCount = builtinCount,
        )
    }
}
