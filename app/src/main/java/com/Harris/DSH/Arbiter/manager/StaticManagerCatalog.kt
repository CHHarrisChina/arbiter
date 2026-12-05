package com.Harris.DSH.Arbiter.manager

/**
 * 静态路线支持的管理器目录。
 *
 * ## 为什么静态路线要限定管理器版本
 *
 * 静态路线的本质是：**我们自己填 KO 的符号表，然后 finit_module**。
 * 不同管理器版本的 KO 在符号引用、结构布局上都可能不同，用错版本会直接内核崩溃。
 *
 * 所以照搬茶叶的做法：**每个管理器只支持一个确定版本**，
 * 版本不符就拒绝，不给"试试看"的机会。
 *
 * ## 状态说明
 *
 * | 状态 | 含义 |
 * |---|---|
 * | [Ready] | KO 已随 App 打包，且版本已核对 → 可直接走静态 |
 * | [KoMissing] | 管理器本身支持，但我们还没准备对应 KO → 不可用 |
 * | [Unknown] | 内部版或未验证，无公开仓库也无 KO |
 */
object StaticManagerCatalog {

    enum class State(val label: String) {
        /** KO 已就绪。 */
        Ready("可用"),

        /** 支持但缺 KO。 */
        KoMissing("缺 KO"),

        /** 无公开来源 / 未验证。 */
        Unknown("未验证"),
    }

    /**
     * 一个静态支持项。
     *
     * @param requiredVersion 只支持这个版本；null = 不限版本（但通常意味着未验证）
     * @param koAsset 随 App 打包的 KO 资源名；null = 还没准备
     * @param githubUrl 官方仓库发布页
     * @param mirrorUrl 网盘镜像（仓库不可用时用）
     */
    data class Support(
        val pkg: String,
        val label: String,
        val requiredVersion: String?,
        /** KMI → 随 App 打包的 KO 资源名。每个管理器最多 8 个 KMI 各一份。 */
        val koByKmi: Map<String, String> = emptyMap(),
        val githubUrl: String?,
        val mirrorUrl: String?,
        val note: String = "",
    ) {
        /** 状态由「有没有 KO」直接推导，避免和现实脱节。 */
        val state: State
            get() = when {
                koByKmi.isNotEmpty() -> State.Ready
                githubUrl != null -> State.KoMissing
                else -> State.Unknown
            }
    }

    /**
     * 标准 GKI 的 8 个 KMI（各管理器沿用的标配档位）。
     *
     * 我们的漏洞链实际只覆盖 android13-5.10 ~ android17-6.18 这 7 档，
     * android12-5.10 的 KO 照样打包（资源层覆盖全），但漏洞本身可能不支持。
     */
    val KO_KMIS: List<String> = listOf(
        "android12-5.10",
        "android13-5.10",
        "android13-5.15",
        "android14-5.15",
        "android14-6.1",
        "android15-6.6",
        "android16-6.12",
        "android17-6.18",
    )

    /** 生成某个管理器的 8 档 KO 路径映射（assets 内相对路径）。 */
    private fun koMapFor(pkg: String): Map<String, String> =
        KO_KMIS.associateWith { "ko/generic/$pkg/$it/kernelsu.ko" }

    /**
     * 支持清单。
     *
     * ⚠️ **静态路线必须同时锁管理器和版本**：KO 是某个管理器版本编出来的，
     * 装在更新的管理器上会被它的 userspace 判成「内核需要更新」——
     * 这不是我们填符号填得对不对的问题，是管理器和 KO 之间的版本契约。
     * 所以 [Support.requiredVersion] 必须精确，不符直接拒绝，不给"试试看"的机会。
     *
     * 用户会在验证仓库可用性后补充网盘镜像链接。
     */
    val SUPPORTS: List<Support> = listOf(
        Support(
            pkg = "me.weishu.kernelsu",
            label = "KernelSU",
            requiredVersion = "3.3.1",
            koByKmi = koMapFor("me.weishu.kernelsu"),
            githubUrl = "https://github.com/tiann/KernelSU/releases",
            mirrorUrl = null,
            note = "官方版 · 8 档 KMI 官方 KO 已随包，已验证符号全命中",
        ),
        Support(
            pkg = "com.rifsxd.ksunext",
            label = "KernelSU Next",
            requiredVersion = "3.4.2",
            koByKmi = koMapFor("com.rifsxd.ksunext"),
            githubUrl = "https://github.com/KernelSU-Next/KernelSU-Next/releases",
            mirrorUrl = null,
            note = "8 档 KMI 官方 KO 已随包，已验证符号全命中",
        ),
        Support(
            pkg = "com.sukisu.ultra",
            label = "SukiSU Ultra",
            requiredVersion = "4.3.0",
            koByKmi = emptyMap(),
            githubUrl = "https://github.com/SukiSU-Ultra/SukiSU-Ultra/releases",
            mirrorUrl = null,
            note = "支持但 KO 未准备",
        ),
        Support(
            pkg = "com.sukisu.nova",
            label = "SukiSU Nova",
            // KO 取自 v3.0.0 的 Release，管理器和它必须同版本
            requiredVersion = "3.0.0",
            koByKmi = koMapFor("com.sukisu.nova"),
            githubUrl = "https://github.com/SukiSU-Nova/SukiSU-Nova/releases",
            mirrorUrl = null,
            note = "8 档 KMI 官方 KO 已随包；静态 + late-load 均可",
        ),
        Support(
            pkg = "dev.maplesu.manager",
            label = "MapleSU",
            requiredVersion = "5.2.1",
            koByKmi = koMapFor("dev.maplesu.manager"),
            githubUrl = "https://github.com/FengQiuFQ/MapleSU/releases",
            mirrorUrl = null,
            // SK Root 方案，不是 KSU 分支：内核侧用 maplesu_ultra_bridge（bridge.ko）
            // 代替 kernelsu.ko。符号结构与 KSU 系一致（同样 modversions），
            // 实测 6.12 那份 UND 133 个全部能在整机表里命中。
            note = "SK Root 方案 · 8 档 bridge.ko 已随包（每档按 vermagic 映射）",
        ),
        Support(
            pkg = "com.xecpro.kernel",
            label = "XEC / Ultra",
            // KO 取自 v31457-ddce6f8a 的 Release，版本不符会被它的 userspace 拒绝
            requiredVersion = "31457",
            koByKmi = koMapFor("com.xecpro.kernel"),
            githubUrl = "https://github.com/byBOOK10086/XECKernelPro/releases",
            mirrorUrl = null,
            // late-load 对它无效：ksud 期望 KO 已在指定目录，投放不进去。
            // 已由 KsudLateLoadExecutor 的 LATE_LOAD_UNSUPPORTED 提前拦掉。
            note = "8 档 KMI 官方 KO 已随包；仅静态（late-load 无法投放 KO）",
        ),
        Support(
            pkg = "com.sevenk.core",
            label = "7kimisu",
            requiredVersion = "2.30",
            koByKmi = emptyMap(),
            githubUrl = null,
            mirrorUrl = null,
            note = "未验证",
        ),
    )

    /**
     * 取某管理器在指定 KMI 下的 KO。
     *
     * 这是静态路线最核心的一步：**必须精确命中同 KMI**，
     * 因为 KO 的 vermagic 与结构布局绑定 KMI，跨 KMI 加载会直接崩内核。
     */
    fun koFor(support: Support, kmi: String): String? = support.koByKmi[kmi]

    /**
     * 从 versionName 里抽出可比对的版本核。
     *
     * 各家格式完全不统一，直接前缀比较必然误杀：
     *
     * ```
     * SukiSU Nova     V3.0.0-R1        要抽成 3.0.0
     * KernelSU        v3.3.1           要抽成 3.3.1
     * XEC / Ultra     v31457-ddce6f8a  要抽成 31457
     * MapleSU         5.2.1-manager-…  要抽成 5.2.1
     * ```
     *
     * 规则：去掉首部的 v/V，再取第一段「数字与点」。
     */
    private fun versionCore(v: String): String {
        val t = v.trim().trimStart('v', 'V')
        return Regex("""\d+(?:\.\d+)*""").find(t)?.value ?: t
    }

    /**
     * 版本是否匹配。
     *
     * 用「版本核相等」或「互为主版本前缀」判定：
     *   3.0.0  vs V3.0.0-R1   → 3.0.0 == 3.0.0        ✅
     *   3.3.1  vs v3.3.1      → 3.3.1 == 3.3.1        ✅
     *   31457  vs v31457-dd…  → 31457 == 31457        ✅
     *   3.0.0  vs V3.1.0      → 不等且无前缀关系      ❌
     */
    fun versionMatches(installed: String?, required: String?): Boolean {
        if (required.isNullOrBlank()) return true          // 目录未锁版本
        if (installed.isNullOrBlank()) return false        // 读不到版本不能放行
        val a = versionCore(installed)
        val b = versionCore(required)
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        return a.startsWith("$b.") || b.startsWith("$a.")
    }

    /** 按包名找支持项。 */
    fun find(pkg: String): Support? = SUPPORTS.firstOrNull { it.pkg == pkg }

    /** 当前真正可用的（有 KO 的）。 */
    fun ready(): List<Support> = SUPPORTS.filter { it.state == State.Ready }

    /** 静态路线可用性判定结果。 */
    data class Availability(
        val ok: Boolean,
        /** 不可用的原因，直接给用户看；可用时为 null。 */
        val reason: String? = null,
        /** 可用时：assets 内的 KO 相对路径。 */
        val koAsset: String? = null,
    )

    /**
     * 判定「这个管理器 + 这个 KMI + 这个已装版本」能不能走静态路线。
     *
     * 三个维度都必须对上，缺一不可：
     *
     * 1. **管理器在清单里** —— 没验证过的管理器不给"试试看"的机会
     * 2. **KMI 有对应 KO** —— KO 的 vermagic 与结构布局绑定 KMI，跨 KMI 必崩内核
     * 3. **版本精确匹配** —— KO 是某个管理器版本编出来的，装到更新的管理器上，
     *    它的 userspace 会判成「内核需要更新」。这不是我们填符号的问题，
     *    是管理器和 KO 之间的版本契约，所以必须在这里拦。
     *
     * 版本比较用双向前缀匹配：各家 versionName 格式不统一
     * （有的写 `3.3.1`、有的写 `v31457-ddce6f8a`），完全相等会误杀。
     */
    fun evaluate(pkg: String, installedVersion: String?, kmi: String?): Availability {
        val s = find(pkg) ?: return Availability(false, "该管理器不在静态支持清单里")
        if (kmi.isNullOrBlank()) return Availability(false, "未识别本机 KMI")
        val ko = s.koByKmi[kmi]
            ?: return Availability(
                false,
                "该管理器没有 ${kmi} 这一档的 KO（只备了 ${s.koByKmi.size} 档）"
            )
        val need = s.requiredVersion
        if (need != null && !versionMatches(installedVersion, need))
            return Availability(
                false,
                "版本不符：KO 对应 v$need，已装 v$installedVersion。" +
                    "静态路线不能跨管理器版本（会被判成需要更新内核）"
            )
        return Availability(true, koAsset = ko)
    }
}
