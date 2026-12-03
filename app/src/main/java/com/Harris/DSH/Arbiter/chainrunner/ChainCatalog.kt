package com.Harris.DSH.Arbiter.chainrunner

import androidx.compose.ui.graphics.Color

/**
 * 链目录：四条链的权威定义 + 支持状态 + 精确内核匹配。
 *
 * ## 四条链（用户明确定义，严禁混淆）
 *
 * 「平台 × 漏洞」两个正交维度的交叉：
 *
 * | 编号 | 漏洞 | 平台 | 设备 | 当前状态 |
 * |---|---|---|---|---|
 * | L1 | 98260 | prague | Redmi K90 Max | ✅ 可用 |
 * | L2 | 98260 | violin | 玄戒 O1 | 🔨 开发中 |
 * | L3 | 99491 | prague | Redmi K90 Max | 🔨 开发中 |
 * | L4 | 99491 | violin | 玄戒 O1 | 🔨 开发中 |
 *
 * ## 状态色（用户明确定义，不得混用）
 *
 * ```
 * 绿  可用         精确命中，可以直接提权
 * 橙  未适配       漏洞存在但没有精确内核表，需导入 boot.img
 * 红  不支持       漏洞已封 / 内核太老，死状态
 * 灰  开发中       链还没接进来，不给任何入口
 * ```
 *
 * ## 精确匹配的重要性
 *
 * **同一 KMI 下不同机型的精确符号不同。**
 * 实测：304 和 317 都是 `6.12.58`，但一个是 `g0c0700dd830c`、一个是 `gd19ecb6b52e9`，
 * 符号表完全不同。所以匹配必须是「精确 release 字符串全等」，不能用 KMI 前缀。
 */
object ChainCatalog {

    /** 链状态。颜色语义由用户定义，不能互换。 */
    enum class Status {
        /** 绿：精确命中，可用。 */
        Available,

        /** 橙：漏洞在，但缺精确内核表。 */
        NeedsAdapt,

        /** 红：不支持（已封 / 太老）。 */
        Unsupported,

        /** 灰：链还在开发，不给入口。 */
        InDevelopment,
    }

    /** 状态对应的颜色。 */
    fun statusColor(status: Status, isDark: Boolean): Color = when (status) {
        Status.Available -> if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)      // 绿
        Status.NeedsAdapt -> if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)     // 橙
        Status.Unsupported -> if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)    // 红
        Status.InDevelopment -> if (isDark) Color(0xFF9CA3AF) else Color(0xFF6B7280)  // 灰
    }

    /** 状态文案。 */
    fun statusLabel(status: Status): String = when (status) {
        Status.Available -> "可用"
        Status.NeedsAdapt -> "未适配"
        Status.Unsupported -> "不支持"
        Status.InDevelopment -> "开发中"
    }

    /** 一条链的完整定义。 */
    data class Chain(
        /** 编号 L1~L4。 */
        val id: String,
        /** CVE 编号。 */
        val cve: String,
        /** 平台标识：prague / violin。 */
        val platform: String,
        /** 展示用设备名。 */
        val deviceName: String,
        /** 展示用平台说明。 */
        val platformLabel: String,
        /** 内置状态（不含「本机是否精确命中」这一运行时判断）。 */
        val baseStatus: Status,
        /**
         * 该链**精确支持**的内核 release 全集。
         * 只有与本机 `uname -r` 全等才自动选中。
         */
        val exactReleases: List<String> = emptyList(),
        /**
         * 是否允许「导入 boot.img 生成表」。
         * 玄戒 O1 两条链为 false——自研 SoC 的符号布局不可用通用方式推导。
         */
        val allowImageParser: Boolean = true,
        /** 一句话说明（UI 展示用）。 */
        val note: String = "",
    )

    /**
     * 四条链。
     *
     * ⚠️ L2/L3/L4 都标 [Status.InDevelopment]，因为对应链尚未并入本工具。
     * 99491 的两条链（L3/L4）也是开发中。
     */
    val CHAINS: List<Chain> = listOf(
        Chain(
            id = "L1",
            cve = "CVE-2026-98260",
            platform = "prague",
            deviceName = "Redmi K90 Max",
            platformLabel = "天玑 9500 · 通用安卓",
            baseStatus = Status.Available,
            // 内置表覆盖的唯一精确内核（6.12.69）
            exactReleases = listOf(
                "6.12.69-android16-6-g586bfab1b9c5-abogki536749445-4k"
            ),
            allowImageParser = true,
            note = "posix_cpu_timer 红黑树 UAF · 已可复现",
        ),
        Chain(
            id = "L2",
            cve = "CVE-2026-98260",
            platform = "violin",
            deviceName = "玄戒 O1",
            platformLabel = "小米自研 SoC · 独立链驱动",
            baseStatus = Status.InDevelopment,
            exactReleases = emptyList(),
            // 自研 SoC：不允许走通用镜像解析
            allowImageParser = false,
            note = "茶叶链移植中 · 自研 SoC 需专用符号布局",
        ),
        Chain(
            id = "L3",
            cve = "CVE-2026-99491",
            platform = "prague",
            deviceName = "Redmi K90 Max",
            platformLabel = "天玑 9500 · 通用安卓",
            baseStatus = Status.InDevelopment,
            exactReleases = emptyList(),
            allowImageParser = true,
            note = "uhid/wacom 设备对 · 链未并入",
        ),
        Chain(
            id = "L4",
            cve = "CVE-2026-99491",
            platform = "violin",
            deviceName = "玄戒 O1",
            platformLabel = "小米自研 SoC · 独立链驱动",
            baseStatus = Status.InDevelopment,
            exactReleases = emptyList(),
            allowImageParser = false,
            note = "茶叶链移植中 · 链未并入",
        ),
    )

    /** 按漏洞分组（UI 上按漏洞查看用）。 */
    fun byCve(): Map<String, List<Chain>> =
        CHAINS.groupBy { it.cve }

    /** 按平台分组。 */
    fun byPlatform(): Map<String, List<Chain>> =
        CHAINS.groupBy { it.platform }

    /**
     * 计算某条链在本机的实际状态。
     *
     * **核心逻辑（用户明确要求）**：
     * 从该链支持的精确内核字符串里对比，**精确命中当前字符串才自动选中**；
     * 没命中就显示「未适配」。
     *
     * @param chain          链定义
     * @param currentRelease 本机 `uname -r` 全文
     * @return 实际状态（InDevelopment 优先级最高，不参与匹配）
     */
    fun effectiveStatus(chain: Chain, currentRelease: String): Status {
        // 开发中的链不做任何匹配，直接返回灰
        if (chain.baseStatus == Status.InDevelopment) return Status.InDevelopment
        if (chain.baseStatus == Status.Unsupported) return Status.Unsupported

        // 精确字符串全等才算命中——不能用 KMI 前缀
        val hit = chain.exactReleases.any { it == currentRelease }
        return if (hit) Status.Available else Status.NeedsAdapt
    }

    /** 找出本机精确命中的链。 */
    fun matchedChains(currentRelease: String): List<Chain> =
        CHAINS.filter { effectiveStatus(it, currentRelease) == Status.Available }

    /** 某条链里是否有针对本机的精确表。 */
    fun hasExactTable(chain: Chain, currentRelease: String): Boolean =
        chain.exactReleases.any { it == currentRelease }
}
