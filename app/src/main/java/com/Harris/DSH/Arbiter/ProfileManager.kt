package com.Harris.DSH.Arbiter

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * 内核偏移表（.conf）管理。
 *
 * 目录约定：`assets/chains/<chain>/profiles/<release>.conf`
 *  - 精确匹配：文件名与 `uname -r` 完全一致
 *  - 模板：`6.12-template.conf`（版本号主题匹配）
 *  - 全部列出：供用户手动选
 *
 * 后续新增机型 = 往 profiles 目录丢一份 .conf，不用改代码。
 */
data class KernelProfile(
    val release: String,
    val path: String,
    val isTemplate: Boolean,
    val vulnType: String? = null,
    val source: String? = null,
)

enum class MatchKind { Exact, Template, None }

data class ProfileMatch(
    val profile: KernelProfile?,
    val kind: MatchKind,
    val note: String,
)

object ProfileManager {

    /** 某条链的所有偏移表 */
    fun list(ctx: Context, chain: String): List<KernelProfile> {
        val dir = "chains/$chain/profiles"
        val names = runCatching { ctx.assets.list(dir)?.toList() ?: emptyList() }
            .getOrDefault(emptyList())
        return names
            .filter { it.endsWith(".conf") }
            .map { fileName ->
                val release = fileName.removeSuffix(".conf")
                KernelProfile(
                    release = release,
                    path = "$dir/$fileName",
                    isTemplate = release.contains("template"),
                )
            }
            .sortedBy { it.release }
    }

    /**
     * 按当前内核匹配。
     * 顺序：精确 → 主.次版本模板 → 无
     */
    fun match(ctx: Context, chain: String, kernel: String): ProfileMatch {
        val all = list(ctx, chain)
        if (all.isEmpty()) {
            return ProfileMatch(null, MatchKind.None, "该链没有偏移表目录")
        }

        // 1. 精确匹配
        all.firstOrNull { !it.isTemplate && it.release == kernel }?.let {
            return ProfileMatch(it, MatchKind.Exact, "精确匹配本机内核")
        }

        // 2. 主.次版本模板（如 6.12-template）
        val majorMinor = Regex("""^(\d+)\.(\d+)""").find(kernel)?.value
        if (majorMinor != null) {
            all.firstOrNull { it.isTemplate && it.release.startsWith("$majorMinor-template") }?.let {
                return ProfileMatch(it, MatchKind.Template, "仅匹配到 $majorMinor 模板，需挖偏移")
            }
        }

        // 3. 同主次版本的非模板（提供参考，但不是本机）
        val sameLine = all.filter {
            !it.isTemplate && majorMinor != null && it.release.startsWith("$majorMinor.")
        }
        if (sameLine.isNotEmpty()) {
            return ProfileMatch(
                null, MatchKind.None,
                "有 ${sameLine.size} 份 $majorMinor 系偏移表，但都不是本机构建，需自行挖"
            )
        }

        return ProfileMatch(null, MatchKind.None, "无本机内核偏移表，需挖")
    }

    /** 读取一份 .conf 的内容（用于展示/预览） */
    fun read(ctx: Context, profile: KernelProfile): String = runCatching {
        ctx.assets.open(profile.path).use { input ->
            BufferedReader(InputStreamReader(input)).readText()
        }
    }.getOrDefault("")

    /** 该链是否"可直接跑"（存在精确匹配） */
    fun isRunnable(ctx: Context, chain: String, kernel: String): Boolean =
        match(ctx, chain, kernel).kind == MatchKind.Exact

    /** 已覆盖的全部内核版本（给 UI 列表用） */
    fun allReleases(ctx: Context, chain: String): List<String> =
        list(ctx, chain).filter { !it.isTemplate }.map { it.release }
}
