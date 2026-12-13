package com.Harris.DSH.Arbiter

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 本地镜像解析：识别 boot / init_boot / vbmeta / dtbo / super / sparse 等类型，
 * 并提取 boot.img 的 header 字段与内核版本字符串。
 */
data class ImageInfo(
    val fileName: String,
    val path: String,
    val sizeBytes: Long,
    val kind: String,
    val fields: List<Pair<String, String>>,
    val kernelVersion: String? = null,
    val error: String? = null,
) {
    val ok: Boolean get() = error == null
}

object ImageInspector {

    private const val MAGIC_ANDROID = "ANDROID!"
    private const val MAGIC_AVB = "AVB0"
    private const val MAGIC_AVB_ALT = "AVBf"
    private const val MAGIC_SPARSE = 0xED26FF3A.toInt()
    private const val MAGIC_LP = 0x616C4467.toInt()      // "gDla"
    private const val MAGIC_DTBO = 0xd7b7ab1e.toInt()

    /** 解析任意镜像文件 */
    fun inspect(file: File): ImageInfo {
        if (!file.exists() || !file.canRead()) {
            return ImageInfo(file.name, file.absolutePath, 0, "未知",
                emptyList(), error = "文件不存在或不可读")
        }
        val size = file.length()
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val head = ByteArray(minOf(size, 4096L).toInt())
                raf.readFully(head)

                when {
                    startsWith(head, MAGIC_ANDROID) -> parseBoot(raf, file, size, head)
                    startsWith(head, MAGIC_AVB) || startsWith(head, MAGIC_AVB_ALT) ->
                        parseVbmeta(head, file, size)
                    leInt(head, 0) == MAGIC_SPARSE -> parseSparse(head, file, size)
                    leInt(head, 0) == MAGIC_LP -> parseSuper(head, file, size)
                    leInt(head, 0) == MAGIC_DTBO -> parseDtbo(head, file, size)
                    else -> ImageInfo(file.name, file.absolutePath, size, "未知镜像",
                        listOf("头部十六进制" to hex(head, 16)),
                        error = "无法识别的镜像格式")
                }
            }
        } catch (e: Exception) {
            ImageInfo(file.name, file.absolutePath, size, "读取失败",
                emptyList(), error = e.message ?: "读取异常")
        }
    }

    /* ---------- boot / init_boot ---------- */

    private fun parseBoot(
        raf: RandomAccessFile,
        file: File,
        size: Long,
        head: ByteArray,
    ): ImageInfo {
        val bb = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
        val kernelSize = bb.getInt(8)
        val ramdiskSize = bb.getInt(12)
        val osVersion = bb.getInt(16)
        val headerSize = bb.getInt(20)
        val headerVersion = bb.getInt(40)

        val fields = mutableListOf<Pair<String, String>>()
        fields += "格式" to "Android Boot Image (v$headerVersion)"
        fields += "header 大小" to "$headerSize 字节"
        fields += "内核大小" to fmtSize(kernelSize.toLong())
        fields += "ramdisk 大小" to fmtSize(ramdiskSize.toLong())
        fields += "OS 版本" to decodeOsVersion(osVersion)
        fields += "文件大小" to fmtSize(size)

        // 内核版本串：按正确偏移取出内核段（含 LZ4 解压）后，在整镜像里找。
        // 不能用 headerSize 当数据偏移：v3/v4 的内核从 4096 开始。
        val kernelVersion = runCatching {
            extractKernel(file)?.let { findKernelRelease(it) }
        }.getOrNull()

        if (kernelVersion != null) {
            fields += "内核版本" to kernelVersion
        }
        return ImageInfo(file.name, file.absolutePath, size, "boot.img", fields, kernelVersion)
    }

    /* ---------- 内核段提取（供符号表解析使用） ---------- */

    /**
     * 从 boot.img / init_boot.img 中取出 kernel 段（裸 arm64 Image）。
     *
     * 偏移规则按 header 版本区分，这点很容易搞错：
     *  - **v0 ~ v2**：header 占满一整页，kernel 从 `page_size`（通常 2048）开始
     *  - **v3 ~ v4**：不再按页对齐，kernel 直接跟在 `header_size` 之后
     *
     * init_boot.img 只含 ramdisk（kernel_size = 0），此时返回 null —— 调用方应提示
     * 用户改选 boot.img。
     *
     * @return kernel 段字节；不是 boot 镜像、无内核、或读取失败都返回 null
     */
    fun extractKernel(file: File): ByteArray? = runCatching {
        RandomAccessFile(file, "r").use { raf ->
            val head = ByteArray(64)
            if (raf.read(head) != head.size) return@runCatching null
            if (!startsWith(head, MAGIC_ANDROID)) return@runCatching null

            val bb = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
            val kernelSize = bb.getInt(8)
            val headerSize = bb.getInt(20)
            val pageSize = bb.getInt(36)
            val headerVersion = bb.getInt(40)

            // 合理性校验：太小的多半是 init_boot（无内核），太大的可能是读错了字段
            if (kernelSize <= 0 || kernelSize > 128 * 1024 * 1024) return@runCatching null

            // v3/v4：mkbootimg 会把 header 补齐到 4096 字节，内核从 4096 开始。
            // 用 headerSize（通常 1584）会切到全零填充 —— 实测 boot-406.img 正是如此。
            val dataOffset = if (headerVersion >= 3) {
                4096L
            } else {
                pageSize.toLong().takeIf { it > 0 } ?: 2048L
            }
            if (dataOffset <= 0 || dataOffset + kernelSize > file.length()) {
                return@runCatching null
            }

            val buf = ByteArray(kernelSize)
            raf.seek(dataOffset)
            raf.readFully(buf)
            // 内核段通常是 LZ4 压缩的。不解压的话，交给 KallsymsParser 的
            // 是一堆压缩字节，它找不到 kallsyms 布局，解析必然失败。
            Lz4.maybeDecompress(buf)
        }
    }.getOrNull()

    /** 便于 UI 判断：该文件里有没有内核段。 */
    fun hasKernel(file: File): Boolean = extractKernel(file) != null

    /* ---------- vbmeta ---------- */

    private fun parseVbmeta(head: ByteArray, file: File, size: Long): ImageInfo {
        val bb = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
        // AVB0: magic[4] + required_libavb_version_major(4) + minor(4)
        val major = if (head.size >= 12) bb.getInt(4) else 0
        val minor = if (head.size >= 16) bb.getInt(8) else 0
        val fields = listOf(
            "格式" to "AVB vbmeta",
            "libavb 版本" to "$major.$minor",
            "文件大小" to fmtSize(size),
        )
        return ImageInfo(file.name, file.absolutePath, size, "vbmeta.img", fields)
    }

    /* ---------- sparse ---------- */

    private fun parseSparse(head: ByteArray, file: File, size: Long): ImageInfo {
        val bb = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
        val major = bb.getShort(4).toInt()
        val minor = bb.getShort(6).toInt()
        val fileHdrSz = bb.getShort(8).toInt()
        val chunkHdrSz = bb.getShort(10).toInt()
        val blkSz = bb.getInt(12)
        val totalBlks = bb.getInt(16)
        val totalChunks = bb.getInt(20)
        val fields = listOf(
            "格式" to "Android Sparse Image",
            "版本" to "$major.$minor",
            "块大小" to "$blkSz 字节",
            "总块数" to "$totalBlks",
            "总块数(展开)" to fmtSize(totalBlks.toLong() * blkSz),
            "chunk 数" to "$totalChunks",
            "文件大小" to fmtSize(size),
        )
        return ImageInfo(file.name, file.absolutePath, size, "sparse 镜像", fields)
    }

    /* ---------- super (动态分区) ---------- */

    private fun parseSuper(head: ByteArray, file: File, size: Long): ImageInfo {
        val bb = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
        val major = bb.getShort(4).toInt()
        val minor = bb.getShort(6).toInt()
        val headerSize = bb.getInt(8)
        val fields = listOf(
            "格式" to "动态分区 Metadata (super)",
            "版本" to "$major.$minor",
            "header 大小" to "$headerSize 字节",
            "文件大小" to fmtSize(size),
        )
        return ImageInfo(file.name, file.absolutePath, size, "super 镜像", fields)
    }

    /* ---------- dtbo ---------- */

    private fun parseDtbo(head: ByteArray, file: File, size: Long): ImageInfo {
        val bb = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
        val totalSize = bb.getInt(4)
        val headerSize = bb.getInt(8)
        val dtEntrySize = bb.getInt(12)
        val dtEntryCount = bb.getInt(16)
        val dtEntryOffset = bb.getInt(20)
        val fields = listOf(
            "格式" to "DTBO (Device Tree Overlay)",
            "总大小" to fmtSize(totalSize.toLong()),
            "header 大小" to "$headerSize 字节",
            "DT 条目数" to "$dtEntryCount",
            "条目大小" to "$dtEntrySize 字节",
            "条目偏移" to "$dtEntryOffset",
            "文件大小" to fmtSize(size),
        )
        return ImageInfo(file.name, file.absolutePath, size, "dtbo.img", fields)
    }

    /* ---------- 工具 ---------- */

    private fun startsWith(data: ByteArray, s: String): Boolean {
        if (data.size < s.length) return false
        for (i in s.indices) if (data[i] != s[i].code.toByte()) return false
        return true
    }

    private fun leInt(data: ByteArray, off: Int): Int {
        if (data.size < off + 4) return 0
        return (data[off].toInt() and 0xFF) or
            ((data[off + 1].toInt() and 0xFF) shl 8) or
            ((data[off + 2].toInt() and 0xFF) shl 16) or
            ((data[off + 3].toInt() and 0xFF) shl 24)
    }

    private fun hex(data: ByteArray, n: Int): String =
        data.take(n).joinToString(" ") { "%02X".format(it) }

    /**
     * 在整张（已解压的）内核镜像里找 `Linux version `，返回完整 release 串。
     *
     * 必须扫全镜像：release 串位置不固定，实测小米镜像在 17~19 MB 处。
     * 先比首字节过滤，避免对 40 MB 镜像做逐字节双重循环。
     */
    fun findKernelRelease(image: ByteArray): String? {
        val marker = "Linux version ".toByteArray()
        val first = marker[0]
        val last = image.size - marker.size
        var i = 0
        while (i <= last) {
            if (image[i] == first) {
                var hit = true
                for (j in 1 until marker.size) {
                    if (image[i + j] != marker[j]) { hit = false; break }
                }
                if (hit) {
                    // release 串本身不含空格；后面的 "(kleaf@build-host) (...)" 不要
                    val sb = StringBuilder()
                    var k = i + marker.size
                    while (k < image.size && sb.length < 128) {
                        val ch = image[k].toInt() and 0xFF
                        if (ch <= 0x20 || ch > 0x7E) break
                        sb.append(ch.toChar())
                        k++
                    }
                    return sb.toString().trim()
                }
            }
            i++
        }
        return null
    }

    private fun decodeOsVersion(v: Int): String {
        if (v == 0) return "未设置"
        val a = (v ushr 25) and 0x7F
        val b = (v ushr 18) and 0x7F
        val c = (v ushr 11) and 0x7F
        val year = ((v ushr 4) and 0x7F) + 2000
        val month = v and 0xF
        return "Android $a（$year-${"%02d".format(month)}，patch ${b}.${c}）"
    }

    fun fmtSize(bytes: Long): String = when {
        bytes >= 1024L * 1024 * 1024 -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
        bytes >= 1024L * 1024 -> "%.2f MB".format(bytes / (1024.0 * 1024))
        bytes >= 1024 -> "%.1f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }
}
