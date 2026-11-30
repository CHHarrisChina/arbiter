package com.Harris.DSH.Arbiter.chainrunner

/**
 * 内核偏移表：符号名 → link 地址的映射。
 *
 * 纯文本 .conf 格式（SO 用 fscanf 也能读，Kotlin 侧用于校验/预览）：
 * ```
 * # format: 1
 * # kernel_release: 6.12.69-android16-6-g586bfab1b9c5-abogki536749445-4k
 * # symbol_count: 227
 * init_cred 0xffffffc08120d390
 * commit_creds 0xffffffc08011be80
 * ...
 * ```
 *
 * 设计要点：
 *  - 偏移表是「外置资产」，空缺时软件正常运行，只是当前内核无法提权。
 *  - kernel_release 必须精确匹配 uname -r（防读错表、防死机）。
 *  - symbol_count 校验条数（防截断/损坏）。
 */
data class OffsetTable(
    /** 精确内核版本串（uname -r），用于匹配。 */
    val kernelRelease: String,
    /** 符号名 → link 地址（未加 KASLR slide，运行时 +slide 才是绝对地址）。 */
    val symbols: Map<String, Long>,
) {
    val symbolCount: Int get() = symbols.size
}

/** 偏移表解析失败。 */
class OffsetTableParseException(message: String) : Exception(message)

/**
 * 偏移表解析器（纯文本 .conf）。
 *
 * 与 SO 侧（C 语言 fscanf）保持一致：`#` 开头是注释/表头，数据行是 `name 0xlink`。
 */
object OffsetTableParser {

    private const val FORMAT = 1

    fun parse(text: String): OffsetTable {
        var release: String? = null
        var declaredCount: Int? = null
        var format: Int? = null
        val symbols = linkedMapOf<String, Long>()

        text.lineSequence().forEachIndexed { idx, raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEachIndexed

            if (line.startsWith("#")) {
                when {
                    line.startsWith("# format:") ->
                        format = line.substringAfter(":").trim().toIntOrNull()
                    line.startsWith("# kernel_release:") ->
                        release = line.substringAfter(":").trim()
                    line.startsWith("# symbol_count:") ->
                        declaredCount = line.substringAfter(":").trim().toIntOrNull()
                }
                return@forEachIndexed
            }

            // 数据行：name 0xlink（内核地址是 64 位无符号，超出 Long 范围，用 parseUnsignedLong 存位模式）
            val parts = line.split(Regex("\\s+"))
            if (parts.size >= 2) {
                val name = parts[0]
                val addrStr = parts[1].removePrefix("0x").removePrefix("0X")
                val addr = runCatching {
                    java.lang.Long.parseUnsignedLong(addrStr, 16)
                }.getOrNull()
                if (addr != null) {
                    symbols[name] = addr
                } else {
                    throw OffsetTableParseException("第 ${idx + 1} 行地址非法：$line")
                }
            }
        }

        // 表头校验
        if (format != null && format != FORMAT) {
            throw OffsetTableParseException("偏移表 format 不支持：$format（需 $FORMAT）")
        }
        val rel = release
            ?: throw OffsetTableParseException("偏移表缺少 kernel_release 表头")
        if (rel.isBlank()) {
            throw OffsetTableParseException("偏移表 kernel_release 为空")
        }
        // 符号数校验
        declaredCount?.let { expect ->
            if (symbols.size != expect) {
                throw OffsetTableParseException(
                    "偏移表符号数不符：声明 $expect，实际 ${symbols.size}",
                )
            }
        }

        return OffsetTable(rel, symbols)
    }

    /** 序列化为 .conf 文本（供部署/导出，与 SO 侧格式一致）。 */
    fun serialize(table: OffsetTable): String = buildString {
        appendLine("# format: $FORMAT")
        appendLine("# kernel_release: ${table.kernelRelease}")
        appendLine("# symbol_count: ${table.symbolCount}")
        table.symbols.forEach { (name, addr) ->
            appendLine("$name 0x${java.lang.Long.toHexString(addr)}")
        }
    }
}
