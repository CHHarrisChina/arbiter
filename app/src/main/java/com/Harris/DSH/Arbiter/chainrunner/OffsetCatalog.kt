package com.Harris.DSH.Arbiter.chainrunner

import android.content.Context

/**
 * 偏移表目录：内置（assets）+ 用户导入（filesDir）的多层仓库。
 *
 * 核心原则：偏移表是「外置资产」，可以空缺。
 *  - resolve(release) 精确匹配，找不到返回 null（空缺），软件正常运行。
 *  - 调用方（ChainRunner）拿到 null 时，禁止提权并提示「导入 boot.img 生成偏移表」。
 *
 * 匹配只做「精确 uname -r」，不做 KMI 前缀回退——同主版本不同 build 的符号地址不同，
 * 回退会套用错误偏移导致 KASLR 解算失败（甚至 panic）。
 */
class OffsetCatalog(private val context: Context) {

    /** 内置偏移表目录（assets/chains/<cve>/offsets/）。 */
    private val assetDirs: MutableMap<String, String> = mutableMapOf()

    /** 用户导入偏移表（filesDir/offsets/，用户层优先）。 */
    private val userDir = java.io.File(context.filesDir, "offsets")

    /**
     * 注册一个内置偏移表目录（链的 assets 路径）。
     * 如 cve "CVE-2026-98260" → "chains/98260/offsets"。
     */
    fun registerAssetDir(cveId: String, assetPath: String) {
        assetDirs[cveId] = assetPath
    }

    /**
     * 精确匹配偏移表：用户导入优先，内置兜底。无匹配返回 null（空缺）。
     */
    fun resolve(release: String): OffsetTable? {
        // 1. 用户导入
        resolveFromDir(userDir, release)?.let { return it }
        // 2. 内置
        for ((_, assetPath) in assetDirs) {
            resolveFromAssets(assetPath, release)?.let { return it }
        }
        return null
    }

    /** 已知的全部 release（用于 UI 展示「已支持的内核」）。 */
    fun knownReleases(): List<String> {
        val result = linkedSetOf<String>()
        // 用户层
        listOffsetFiles(userDir).forEach { file ->
            runCatching { OffsetTableParser.parse(file.readText()) }
                .getOrNull()?.kernelRelease?.let { result.add(it) }
        }
        // 内置层
        for ((_, assetPath) in assetDirs) {
            val index = readAssetIndex(assetPath)
            result.addAll(index.keys)
        }
        return result.toList()
    }

    /** 从 filesDir 目录解析偏移表。 */
    private fun resolveFromDir(dir: java.io.File, release: String): OffsetTable? {
        if (!dir.isDirectory) return null
        listOffsetFiles(dir).forEach { file ->
            val table = runCatching { OffsetTableParser.parse(file.readText()) }.getOrNull()
            if (table != null && table.kernelRelease == release) return table
        }
        return null
    }

    /** 从 assets 目录读 index.conf 并精确匹配。 */
    private fun resolveFromAssets(assetPath: String, release: String): OffsetTable? {
        val index = readAssetIndex(assetPath)
        val file = index[release] ?: return null
        val text = readAssetText("$assetPath/$file") ?: return null
        val table = runCatching { OffsetTableParser.parse(text) }.getOrNull() ?: return null
        return if (table.kernelRelease == release) table else null
    }

    /** 读 index.conf：release → file 映射。行格式 `<release> <file>`，`#` 注释。 */
    private fun readAssetIndex(assetPath: String): Map<String, String> {
        val text = readAssetText("$assetPath/index.conf") ?: return emptyMap()
        val map = linkedMapOf<String, String>()
        text.lineSequence().forEach { raw ->
            val line = raw.substringBefore('#').trim()
            if (line.isEmpty()) return@forEach
            val parts = line.split(Regex("\\s+"))
            if (parts.size >= 2) map[parts[0]] = parts[1]
        }
        return map
    }

    private fun readAssetText(path: String): String? = runCatching {
        context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrNull()

    private fun listOffsetFiles(dir: java.io.File): List<java.io.File> =
        dir.listFiles { f -> f.isFile && f.name.endsWith(".conf") }?.toList() ?: emptyList()
}
