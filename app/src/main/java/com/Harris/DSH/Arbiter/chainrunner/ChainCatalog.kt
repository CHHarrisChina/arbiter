package com.Harris.DSH.Arbiter.chainrunner

import androidx.compose.ui.graphics.Color

/**
 * 链目录：**通用链** 与 **特殊链驱动** 两类提权链的权威定义。
 *
 * ## ⭐ 两种性质，绝不混同（2026-12-05 用户定稿）
 *
 * | 类别 | 适用设备 | KO 来源 | 偏移表 |
 * |---|---|---|---|
 * | **通用链** | **任意标准安卓设备**（不分天玑/骁龙） | 管理器标准 GKI 模块 | 外置表，按精确内核匹配 |
 * | **特殊链驱动** | 自研 SoC：玄戒 O1、海思麒麟 | 该链专属魔改 KO | 不可用通用方式推导 |
 *
 * **通用链不带任何机型代号。** 它绑定的是「漏洞 × 内核版本」，
 * 不是「某台机器」。所以 id 用完整 CVE 编号（`cve-2026-98260`），
 * 不能用 `prague` 这类小米给 K90 Max 的内部代号——
 * 那等于宣称「只适用于那一台」，与通用化直接矛盾。
 *
 * ## 为什么 CVE 必须带年份
 *
 * 漏洞编号会跨年份重复：2025 年有 98260，2026 年有 98260，
 * 2027 年可能还有。只写 `cve-98260` 迟早撞车。
 *
 * ## 当前状态
 *
 * | id | 类别 | 状态 |
 * |---|---|---|
 * | `cve-2026-98260` | 通用 | ✅ 可用（已改造完成） |
 * | `cve-2026-99491` | 通用 | 🔨 改造中 |
 * | `xring-98260` | 特殊（玄戒 O1） | 🔨 开发中 |
 * | `xring-99491` | 特殊（玄戒 O1） | 🔨 开发中 |
 *
 * ## 精确匹配的重要性
 *
 * **同一 KMI 下不同机型的精确符号不同。**
 * 实测：304 和 317 都是 `6.12.58`，但一个是 `g0c0700dd830c`、一个是 `gd19ecb6b52e9`，
 * 符号表完全不同。所以匹配必须是「精确 release 字符串全等」，不能用 KMI 前缀。
 */
object ChainCatalog {

    /** 链的类别。决定 KO 从哪取、能不能用通用镜像解析。 */
    enum class Scope {
        /** 通用链：标准安卓设备，用管理器标准 KO + 外置偏移表。 */
        Generic,

        /** 特殊链驱动：自研 SoC，整包黑盒搬运 + 专属魔改 KO。 */
        Dedicated,
    }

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
        /**
         * 链 id，同时是资产目录名与 `dedicated/` 子目录名。
         *
         * 通用链：`cve-2026-98260`（完整 CVE，避免跨年份重复）
         * 特殊链：`xring-98260` / `kirin-99491`（芯片 + 编号）
         */
        val id: String,
        /** CVE 编号。 */
        val cve: String,
        /** 类别：通用 / 特殊链驱动。 */
        val scope: Scope,
        /** 平台标识：标准设备用 `gki`；特殊链用芯片名。 */
        val platform: String,
        /** 展示用名称。通用链是「标准安卓设备」，不是某个机型。 */
        val deviceLabel: String,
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
         * 自研 SoC 的链为 false —— 符号布局不可用通用方式推导。
         */
        val allowImageParser: Boolean = true,
        /** 一句话说明（UI 展示用）。 */
        val note: String = "",
    )

    /** 通用链是否用得到 `files/ko/dedicated/` —— 永远不需要。 */
    fun needsDedicatedKo(chain: Chain): Boolean = chain.scope == Scope.Dedicated

    /**
     * 全部链。
     *
     * ⚠️ 99491 的两条与玄戒的两条都标 [Status.InDevelopment]。
     */
    val CHAINS: List<Chain> = listOf(
        Chain(
            id = "cve-2026-98260",
            cve = "CVE-2026-98260",
            scope = Scope.Generic,
            platform = "gki",
            deviceLabel = "标准安卓设备",
            platformLabel = "任意 SoC · 通用链",
            baseStatus = Status.Available,
            // 内置表覆盖的唯一精确内核（K90 Max 6.12.69，作为已验证基线）
            exactReleases = listOf(
                "6.12.69-android16-6-g586bfab1b9c5-abogki536749445-4k"
            ),
            allowImageParser = true,
            note = "posix_cpu_timer 红黑树 UAF · 已可复现 · 通用链",
        ),
        Chain(
            id = "cve-2026-99491",
            cve = "CVE-2026-99491",
            scope = Scope.Generic,
            platform = "gki",
            deviceLabel = "标准安卓设备",
            platformLabel = "任意 SoC · 通用链",
            baseStatus = Status.InDevelopment,
            exactReleases = emptyList(),
            allowImageParser = true,
            note = "uhid/wacom 设备对 · 通用化改造中",
        ),
        Chain(
            id = "xring-98260",
            cve = "CVE-2026-98260",
            scope = Scope.Dedicated,
            platform = "xring",
            deviceLabel = "玄戒 O1",
            platformLabel = "小米自研 SoC · 独立链驱动",
            baseStatus = Status.InDevelopment,
            exactReleases = emptyList(),
            // 自研 SoC：不允许走通用镜像解析
            allowImageParser = false,
            note = "茶叶链移植中 · 自研 SoC 需专用符号布局",
        ),
        Chain(
            id = "xring-99491",
            cve = "CVE-2026-99491",
            scope = Scope.Dedicated,
            platform = "xring",
            deviceLabel = "玄戒 O1",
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

    /** 只取通用链。 */
    fun genericChains(): List<Chain> = CHAINS.filter { it.scope == Scope.Generic }

    /** 只取特殊链驱动。 */
    fun dedicatedChains(): List<Chain> = CHAINS.filter { it.scope == Scope.Dedicated }

    /** 按 id 查。 */
    fun find(id: String): Chain? = CHAINS.firstOrNull { it.id == id }

    /**
     * 由 (CVE, 平台) 反查链 id。
     *
     * 调用方（UI、预检）手里通常只有 `cve` 和 `platform`，不该自己去拼字符串——
     * 之前各处手拼 `"$platform-" + cve.substringAfterLast('-')`，
     * 所以 prague 一旦改名就要满代码找。集中在目录里，改一处即可。
     */
    fun idFor(cve: String, platform: String): String? =
        CHAINS.firstOrNull { it.cve == cve && it.platform == platform }?.id

    /** 平台标识：通用链固定 `gki`；特殊链是芯片名。 */
    const val PLATFORM_GENERIC: String = "gki"

    /** 平台标识：玄戒 O1（小米自研 SoC）。 */
    const val PLATFORM_XRING: String = "xring"

    /** 平台标识：海思麒麟。 */
    const val PLATFORM_KIRIN: String = "kirin"

    /**
     * 由「是否走特殊链驱动」推平台标识。
     *
     * 标准安卓设备一律 `gki` —— 不分天玑还是骁龙。
     */
    fun platformFor(dedicated: Boolean): String =
        if (dedicated) PLATFORM_XRING else PLATFORM_GENERIC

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
