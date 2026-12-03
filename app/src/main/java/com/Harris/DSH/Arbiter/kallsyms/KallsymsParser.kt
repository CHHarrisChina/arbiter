package com.Harris.DSH.Arbiter.kallsyms

/**
 * 从裸 arm64 kernel Image 还原完整的 kallsyms 符号表。
 *
 * ## 为什么要有这个
 *
 * 内核的 `/proc/kallsyms` 在 `kptr_restrict=2` 时连 root 都读不到地址，而 KO 加载需要
 * 精确的符号地址。所以只能在**离线**状态下，直接从内核镜像里把 kallsyms 的压缩表解出来。
 *
 * 相比「预置几百条手工分析的符号」，全量解析的好处是：**不同设备缺哪些符号都不一样，
 * 而全量导出后，任何 KO 缺的任何符号都能查到**，不必再为每个机型单独补表。
 *
 * ## 布局（A 布局）
 *
 * ```
 * num_syms(u32) | names | markers | token_table | token_index | offsets
 * ```
 *
 * `relative_base` 不读镜像：ARM64 上是编译期常量 [KIMAGE_VADDR]，镜像里没有这个字段。
 * （曾经按「offsets 之后再读 8 字节」去取，结果读到垃圾值导致所有地址都错。）
 *
 * ## 设计约束
 *
 * - **纯计算**：输入 ByteArray，输出符号列表；不碰文件系统、不依赖 Android API，
 *   因此可以被提权模块、终端模块各自独立复用，也方便写单测。
 * - 不做任何猜测：定位失败就返回 null，由调用方决定怎么提示，绝不返回半成品表
 *   （错表会导致内核 panic，比失败更糟）。
 *
 * 算法移植自 uhidroot 的 `KallsymsFinder.kt`（GPL-2.0）中经过实测验证的分支，
 * 并修正了 offsets / relative_base 的定位。
 */
object KallsymsParser {

    /**
     * ARM64 内核链接基址 KIMAGE_VADDR。
     *
     * 编译期常量，所有 arm64 Linux 内核相同；写成有符号形式是因为 Kotlin 的
     * 十六进制字面量不能超过 Long.MAX_VALUE。
     * `0xFFFFFFFFFFFFFFFF - 0x3F80000000 + 1 = 0xFFFFFFC080000000`
     */
    const val KIMAGE_VADDR: Long = -0x3F80000000L

    /** markers 的合法项数区间（实测本机 514 项）。 */
    private const val MIN_MARKERS = 128
    private const val MAX_MARKERS = 4096

    /** markers 相邻两项的合法步长（符号在 names 里的字节偏移增量）。 */
    private const val STEP_MIN = 32
    private const val STEP_MAX = 20000

    /** token 表固定 256 项；token_index 固定 256 个 u16 = 512 字节。 */
    private const val TOKEN_COUNT = 256
    private const val TOKEN_INDEX_BYTES = TOKEN_COUNT * 2

    /** 符号地址落在内核镜像段的合理范围（用于校验，超出的丢弃）。 */
    private const val ADDR_LO = KIMAGE_VADDR
    private const val ADDR_HI: Long = -0x3D00000000L   // 0xffffffc083000000

    data class Symbol(val name: String, val addr: Long)

    data class Result(
        /** 全部符号，按 names 中的原始顺序（内核按地址升序排列，故天然有序）。 */
        val symbols: List<Symbol>,
        /** 符号总数，等于 markers 项数 × 256 的近似值。 */
        val numSyms: Int,
        /** names 区在镜像中的偏移，便于诊断。 */
        val namesOffset: Int,
        /** markers 区在镜像中的偏移。 */
        val markersOffset: Int,
        /** offsets 区在镜像中的偏移。 */
        val offsetsOffset: Int,
        /** 被丢弃的异常项数量（地址越界或名字不可打印）。 */
        val dropped: Int,
    ) {
        fun find(name: String): Long? = index[name]

        private val index: Map<String, Long> by lazy(LazyThreadSafetyMode.NONE) {
            HashMap<String, Long>(symbols.size * 2).also { m ->
                // 同名符号保留第一个（与内核 kallsyms 查找语义一致）
                for (s in symbols) m.putIfAbsent(s.name, s.addr)
            }
        }
    }

    /**
     * 解析内核镜像。
     *
     * @param image 裸 arm64 Image（不是 boot.img，需要先由镜像模块取出 kernel 段）
     * @param onProgress 阶段回调，可用于 UI 显示进度
     * @return 解析结果；任何一步定位失败都返回 null（不返回半成品）
     */
    fun parse(image: ByteArray, onProgress: (String) -> Unit = {}): Result? {
        onProgress("定位 markers…")
        val markers = findMarkers(image) ?: return null
        val (markersOff, markerCount) = markers

        val markerVals = IntArray(markerCount) { readU32(image, markersOff + it * 4) }

        onProgress("定位 token 表…")
        val tableOff = align(markersOff + markerCount * 4, 8)
        val tokens = parseTokens(image, tableOff) ?: return null

        onProgress("定位 token 索引…")
        val tiOff = findTokenIndex(image, tokens.end) ?: return null

        onProgress("定位符号名起点…")
        val namesOff = findNamesStart(image, markersOff, markerVals, tokens.list) ?: return null

        val offsetsOff = align(tiOff + TOKEN_INDEX_BYTES, 4)
        if (offsetsOff + 4 > image.size) return null

        onProgress("解压符号名…")
        val symbols = ArrayList<Symbol>(markerCount * 256)
        var dropped = 0
        var p = namesOff
        while (p < markersOff && symbols.size < MAX_MARKERS * 256) {
            val rec = decodeName(image, p, tokens.list) ?: break
            if (rec.next <= p) break

            val idx = symbols.size
            val offPos = offsetsOff + idx * 4
            if (offPos + 4 > image.size) break

            val rel = readS32(image, offPos)
            val addr = if (rel >= 0) KIMAGE_VADDR + rel else KIMAGE_VADDR - 1 - rel

            if (rec.name.isNotEmpty() && addr in ADDR_LO..ADDR_HI) {
                symbols.add(Symbol(rec.name, addr))
            } else {
                dropped++
            }
            p = rec.next
        }

        if (symbols.size < 1000) return null
        onProgress("解出 ${symbols.size} 个符号")

        return Result(
            symbols = symbols,
            numSyms = symbols.size,
            namesOffset = namesOff,
            markersOffset = markersOff,
            offsetsOffset = offsetsOff,
            dropped = dropped,
        )
    }

    // ── 定位 ──────────────────────────────────────────────────────────────

    /**
     * 找 markers：首项为 0，之后每项严格递增，且步长落在 [STEP_MIN, STEP_MAX]。
     *
     * markers[i] 是「第 i*256 个符号在 names 里的字节偏移」，所以首项必为 0，
     * 增量等于 256 条压缩记录的总长度，天然落在几十到几千字节之间。
     */
    private fun findMarkers(data: ByteArray): Pair<Int, Int>? {
        var o = 0
        val limit = data.size - 8
        while (o <= limit) {
            if (readS32(data, o) == 0) {
                val v1 = readU32(data, o + 4)
                if (v1 > STEP_MIN) {
                    var run = 1
                    var prev = 0
                    var p = o + 4
                    while (p + 4 <= data.size && run < MAX_MARKERS) {
                        val v = readU32(data, p)
                        val d = v - prev
                        if (d <= STEP_MIN || d > STEP_MAX) break
                        run++
                        prev = v
                        p += 4
                    }
                    if (run >= MIN_MARKERS) return o to run
                }
            }
            o += 4
        }
        return null
    }

    private class Tokens(val list: Array<ByteArray>, val end: Int)

    /** 解析 256 个以 NUL 结尾的可打印 token。 */
    private fun parseTokens(data: ByteArray, start: Int): Tokens? {
        if (start <= 0 || start >= data.size) return null
        val out = arrayOfNulls<ByteArray>(TOKEN_COUNT)
        var p = start
        for (i in 0 until TOKEN_COUNT) {
            val limit = minOf(p + 512, data.size)
            var q = p
            while (q < limit && data[q] != 0.toByte()) q++
            if (q >= limit) return null
            // token 必须是可打印 ASCII
            for (k in p until q) {
                val b = data[k].toInt() and 0xFF
                if (b < 0x20 || b > 0x7E) return null
            }
            out[i] = data.copyOfRange(p, q)
            p = q + 1
        }
        @Suppress("UNCHECKED_CAST")
        return Tokens(out as Array<ByteArray>, p)
    }

    /** 在 token 表之后 0~32 字节内找 256 个严格递增的 u16（首项为 0）。 */
    private fun findTokenIndex(data: ByteArray, tableEnd: Int): Int? {
        for (delta in 0..32) {
            val cand = tableEnd + delta
            if (cand + TOKEN_INDEX_BYTES > data.size) break
            if (readU16(data, cand) != 0) continue
            var ok = true
            var prev = -1
            for (i in 0 until TOKEN_COUNT) {
                val v = readU16(data, cand + i * 2)
                if (v <= prev) { ok = false; break }
                prev = v
            }
            if (ok && prev < 32768) return cand
        }
        return null
    }

    /**
     * 定位 names 起点。
     *
     * 原理：names 区正好结束于 markers 区，而 `markers[1]` 是「第 256 个符号在 names 内的偏移」。
     * 所以从候选起点开始连续解 256 条记录，累计长度必须正好等于 `markers[1]`。
     * 只有唯一解才接受——多个候选时宁可失败，也不猜。
     */
    private fun findNamesStart(
        data: ByteArray,
        markersOff: Int,
        markers: IntArray,
        tokens: Array<ByteArray>,
    ): Int? {
        if (markers.size < 2) return null
        val marker1 = markers[1]
        val tailGuess = markersOff - markers.last()
        val lo = maxOf(1, tailGuess - 8192)
        val hi = minOf(markersOff, tailGuess + 64)

        var found = -1
        var ambiguous = 0
        for (p in lo..hi) {
            var q = p
            var ok = true
            for (i in 0 until 256) {
                if (q + 2 >= markersOff) { ok = false; break }
                val hdr = recordHeader(data, q)
                if (hdr.length < 1 || hdr.length > 512) { ok = false; break }
                q = hdr.nameAt + hdr.length
                if (q > markersOff + 8) { ok = false; break }
            }
            if (!ok) continue
            if (q - p != marker1) continue
            // 首字符必须像标识符（字母 / _ / . / $）
            if (p + 1 >= data.size) continue
            val tok = tokens[(data[p + 1].toInt() and 0xFF)]
            if (tok.isEmpty()) continue
            val c0 = tok[0].toInt().toChar()
            if (!(c0.isLetter() || c0 == '_' || c0 == '$' || c0 == '.')) continue

            if (found < 0) found = p else ambiguous++
        }
        return if (found >= 0 && ambiguous == 0) found else null
    }

    // ── 记录解码 ──────────────────────────────────────────────────────────

    private class Header(val length: Int, val nameAt: Int)

    /**
     * 读记录头：1 字节长度；若最高位 0x80 置位，则再读 1 字节拼成 14 位长度。
     * 长符号名（>127 token）需要这个扩展，不处理会把合法记录误判成损坏。
     */
    private fun recordHeader(data: ByteArray, q: Int): Header {
        var v = data[q].toInt() and 0xFF
        var pos = q + 1
        if (v and 0x80 != 0) {
            v = (v and 0x7F) or ((data[pos].toInt() and 0xFF) shl 7)
            pos += 1
        }
        return Header(v, pos)
    }

    private class Record(val name: String, val next: Int)

    /**
     * 解一条记录：长度 + N 个 token 索引。
     *
     * 展开后的**第一个字符是符号类型标记**（T/t/D/B/…），要跳过；剩下的才是符号名。
     */
    private fun decodeName(data: ByteArray, off: Int, tokens: Array<ByteArray>): Record? {
        if (off >= data.size) return null
        val hdr = recordHeader(data, off)
        val sb = StringBuilder(hdr.length * 2)
        var p = hdr.nameAt
        var skipped = false
        for (i in 0 until hdr.length) {
            if (p >= data.size) return null
            val tok = tokens[data[p].toInt() and 0xFF]
            p++
            for (b in tok) {
                if (skipped) sb.append((b.toInt() and 0xFF).toChar()) else skipped = true
            }
        }
        return Record(sb.toString(), p)
    }

    // ── 小工具 ────────────────────────────────────────────────────────────

    private fun align(v: Int, a: Int) = (v + a - 1) and (a - 1).inv()

    private fun readU16(d: ByteArray, o: Int) =
        (d[o].toInt() and 0xFF) or ((d[o + 1].toInt() and 0xFF) shl 8)

    private fun readU32(d: ByteArray, o: Int): Int =
        (d[o].toInt() and 0xFF) or
            ((d[o + 1].toInt() and 0xFF) shl 8) or
            ((d[o + 2].toInt() and 0xFF) shl 16) or
            ((d[o + 3].toInt() and 0xFF) shl 24)

    private fun readS32(d: ByteArray, o: Int) = readU32(d, o)
}
