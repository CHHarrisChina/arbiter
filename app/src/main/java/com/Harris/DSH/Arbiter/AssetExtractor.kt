package com.Harris.DSH.Arbiter

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * 提权链资产管理。
 *
 * 从 `assets/chains/<chain>/` 递归解出到 App 私有目录：
 *   `/data/data/<pkg>/files/chains/<chain>/`
 *
 * 为什么用私有目录而不是 /data/local/tmp：
 *  - App 对自己的目录有完整 DAC 权限，零依赖（不需要 ADB/shell 权限）
 *  - 不受“/tmp 被 chown 成 root 后 shell 写不了”的影响
 *  - root 读私有文件毫无阻碍
 *
 * 权限：
 *  - 可执行二进制 → 0755（shell / root 能执行）
 *  - KO / 数据文件 → 0644（root 能读；shell 也能读但不必须）
 */
data class ChainAssets(
    val chain: String,
    val rootDir: File,
    val binaries: List<File>,
    val kos: List<File>,
    val others: List<File>,
) {
    /** 主二进制（文件名含 exploit 的优先） */
    val primaryBinary: File?
        get() = binaries.firstOrNull { it.name.contains("exploit", true) }
            ?: binaries.firstOrNull()

    fun listAll(): List<File> = binaries + kos + others
}

object AssetExtractor {

    private const val ASSET_ROOT = "chains"

    /**
     * 把某条链解出到私有目录。已存在则先清空（保证文件是最新的）。
     */
    fun extract(ctx: Context, chain: String): ChainAssets {
        val dest = File(ctx.filesDir, "$ASSET_ROOT/$chain")
        if (dest.exists()) dest.deleteRecursively()
        dest.mkdirs()

        val binaries = mutableListOf<File>()
        val kos = mutableListOf<File>()
        val others = mutableListOf<File>()

        walk(ctx, "$ASSET_ROOT/$chain", dest, binaries, kos, others)

        // 权限：二进制 0755，其他 0644
        binaries.forEach { runCatching { it.setExecutable(true, false) } }
        (kos + others).forEach {
            runCatching {
                it.setReadable(true, false)
                it.setWritable(false, false)
            }
        }

        return ChainAssets(chain, dest, binaries, kos, others)
    }

    /** 递归拷贝 assets 目录 */
    private fun walk(
        ctx: Context,
        assetPath: String,
        destDir: File,
        binaries: MutableList<File>,
        kos: MutableList<File>,
        others: MutableList<File>,
    ) {
        val children = runCatching { ctx.assets.list(assetPath)?.toList() ?: emptyList() }
            .getOrDefault(emptyList())

        if (children.isEmpty()) {
            // 单个文件
            copyFile(ctx, assetPath, File(destDir, assetPath.substringAfterLast('/')), binaries, kos, others)
            return
        }

        for (name in children) {
            val childAsset = "$assetPath/$name"
            val childDest = File(destDir, name)
            val grandchildren = runCatching { ctx.assets.list(childAsset)?.toList() ?: emptyList() }
                .getOrDefault(emptyList())

            if (grandchildren.isEmpty()) {
                copyFile(ctx, childAsset, childDest, binaries, kos, others)
            } else {
                childDest.mkdirs()
                walk(ctx, childAsset, childDest, binaries, kos, others)
            }
        }
    }

    private fun copyFile(
        ctx: Context,
        assetPath: String,
        target: File,
        binaries: MutableList<File>,
        kos: MutableList<File>,
        others: MutableList<File>,
    ) {
        if (target.exists()) target.delete()
        runCatching {
            ctx.assets.open(assetPath).use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            when {
                target.name.endsWith(".ko", true) -> kos.add(target)
                isExecutableLike(target.name) -> binaries.add(target)
                else -> others.add(target)
            }
        }
    }

    /** 文件名像可执行二进制（无扩展名，或者含 exploit / ghostkey 等） */
    private fun isExecutableLike(name: String): Boolean {
        val lower = name.lowercase()
        if (lower.contains("exploit") || lower.contains("ghostlock") ||
            lower.contains("fast_") || lower.contains("timer4") ||
            lower.contains("ic-timer") || lower.contains("ace6t") ||
            lower.contains("athens")
        ) return true
        // 无点号 = 通常是二进制
        return !name.contains('.')
    }

    /** sha256（用于校验，可选） */
    fun sha256(file: File): String = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("")

    /** 清理某条链的临时文件 */
    fun clean(ctx: Context, chain: String) {
        runCatching {
            File(ctx.filesDir, "$ASSET_ROOT/$chain").deleteRecursively()
        }
    }

    /** 清理全部 */
    fun cleanAll(ctx: Context) {
        runCatching {
            File(ctx.filesDir, ASSET_ROOT).deleteRecursively()
        }
    }
}
