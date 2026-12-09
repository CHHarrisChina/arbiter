package com.Harris.DSH.Arbiter

/**
 * LZ4 解压（legacy 与 frame 两种容器）。
 *
 * ## 为什么需要
 *
 * Android 的 boot.img 里，内核段几乎总是 LZ4 压缩的。
 * [ImageInspector.extractKernel] 以前把压缩字节原样交给
 * [com.Harris.DSH.Arbiter.kallsyms.KallsymsParser]，
 * 后者找不到 kallsyms 布局 → 解析必然失败。
 *
 * 实测 boot-406.img：内核在偏移 4096，头四字节 `02214c18`（legacy），
 * 解压后 41,576,960 字节，与官方 kernel-406.img 逐字节相同。
 *
 * ## 实现说明
 *
 * 只做解压，不做 CRC 校验 —— 数据错的话上层解析会失败，
 * 这比在这里做静默容错更安全（错表会导致内核 panic）。
 */
object Lz4 {

    private val MAGIC_LEGACY = byteArrayOf(0x02, 0x21, 0x4C, 0x18)
    private val MAGIC_FRAME = byteArrayOf(0x04, 0x22, 0x4D, 0x18)

    private const val MAX_BLOCK = 8 * 1024 * 1024

    /**
     * 是 LZ4 就解压，不是就原样返回。
     *
     * 任何异常都退回原始数据 —— 宁可让上层解析失败并报错，
     * 也不要在这里吞掉异常后返回半成品。
     */
    fun maybeDecompress(data: ByteArray): ByteArray {
        if (data.size < 8) return data
        return runCatching {
            when {
                data.startsWith(MAGIC_LEGACY) -> legacy(data)
                data.startsWith(MAGIC_FRAME) -> frame(data)
                else -> data
            }
        }.getOrDefault(data)
    }

    private fun ByteArray.startsWith(m: ByteArray): Boolean {
        if (size < m.size) return false
        for (i in m.indices) if (this[i] != m[i]) return false
        return true
    }

    /** legacy 容器：magic 之后是若干 [u32 长度][块数据]，遇 0 或再次遇 magic 结束。 */
    private fun legacy(buf: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream(buf.size * 2)
        var i = 4
        while (i + 4 <= buf.size) {
            val sz = readU32(buf, i)
            i += 4
            if (sz == 0 || sz == 0x184C2102) break
            if (sz < 0 || i + sz > buf.size) break
            out.write(decompressBlock(buf, i, sz, MAX_BLOCK))
            i += sz
        }
        return out.toByteArray()
    }

    /** frame 容器：解析 FLG/BD 后逐块解，块头最高位为 1 表示该块未压缩。 */
    private fun frame(buf: ByteArray): ByteArray {
        var i = 4
        if (i + 2 > buf.size) return buf
        val flg = buf[i].toInt() and 0xFF
        i += 2
        if (flg and 0x08 != 0) i += 8
        if (flg and 0x01 != 0) i += 4
        i += 1

        val out = java.io.ByteArrayOutputStream(buf.size * 2)
        while (i + 4 <= buf.size) {
            var sz = readU32(buf, i)
            i += 4
            if (sz == 0) break
            val uncompressed = (sz and 0x80000000.toInt()) != 0
            sz = sz and 0x7FFFFFFF
            if (sz < 0 || i + sz > buf.size) break
            if (uncompressed) {
                out.write(buf, i, sz)
            } else {
                out.write(decompressBlock(buf, i, sz, MAX_BLOCK))
            }
            i += sz
            if (flg and 0x10 != 0) i += 4
        }
        return out.toByteArray()
    }

    private fun readU32(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)

    /** 标准 LZ4 block 解码。 */
    private fun decompressBlock(src: ByteArray, srcOff: Int, srcLen: Int, maxOut: Int): ByteArray {
        val out = ByteArray(maxOut)
        var op = 0
        var i = srcOff
        val end = srcOff + srcLen

        while (i < end) {
            val token = src[i].toInt() and 0xFF
            i++

            var lit = token ushr 4
            if (lit == 15) {
                while (true) {
                    val b = src[i].toInt() and 0xFF; i++
                    lit += b
                    if (b != 255) break
                }
            }
            if (i + lit > end || op + lit > maxOut) break
            System.arraycopy(src, i, out, op, lit)
            i += lit; op += lit

            if (i >= end) break
            if (i + 2 > end) break

            val offset = (src[i].toInt() and 0xFF) or ((src[i + 1].toInt() and 0xFF) shl 8)
            i += 2
            if (offset == 0 || offset > op) break

            var ml = token and 0x0F
            if (ml == 15) {
                while (true) {
                    val b = src[i].toInt() and 0xFF; i++
                    ml += b
                    if (b != 255) break
                }
            }
            ml += 4
            if (op + ml > maxOut) break

            var p = op - offset
            repeat(ml) { out[op++] = out[p++] }
        }
        return out.copyOf(op)
    }
}
