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
 *
 * ## ⭐ KO 文件命名规范（2026-12-05 定稿）
 *
 * ```
 * assets/ko/generic/<包名>/<slug>-<管理器版本>-<KMI>.ko
 * ```
 *
 * 例：`SukiSU-Nova-3.0.0-android16-6.12.ko`
 *
 * **为什么文件名必须带管理器名**：五家管理器的主 KO 都叫 `kernelsu` 模块，
 * 如果文件也统一叫 `kernelsu.ko`，一旦脱离目录就完全分不清是谁的。
 * 更糟的是 MapleSU 的模块名其实是 `maplesu_ultra_bridge`，
 * 叫 `kernelsu.ko` 属于名不副实。
 *
 * **为什么目录用包名**：包名唯一、稳定，不会因管理器改名而失效。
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
     * @param pkg 管理器包名（唯一标识，同时是资产目录名）
     * @param slug 管理器短名，用于文件名。必须文件系统安全（不含 `/ \ : * ? " < > |`）
     * @param requiredVersion 只支持这个版本；null = 不限版本（但通常意味着未验证）
     * @param githubUrl 官方仓库发布页
     * @param mirrorUrl 网盘镜像（仓库不可用时用）
     * @param koModuleName 该管理器 KO 的真实模块名，用于加载后核对，防止串包
     */
    data class Support(
        val pkg: String,
        val label: String,
        val slug: String,
        val requiredVersion: String?,
        val githubUrl: String?,
        val mirrorUrl: String?,
        /** KO 的 `.modinfo` 里 `name=` 的值；不是 kernelsu 的必须显式写出来。 */
        val koModuleName: String = "kernelsu",
        val note: String = "",
    ) {
        /** 状态由「是否有公开来源」推导；真正可用与否看资产是否在。 */
        val state: State
            get() = when {
                githubUrl != null -> State.Ready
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

    /**
     * 支持清单。
     *
     * ⚠️ **静态路线必须同时锁管理器和版本**：KO 是某个管理器版本编出来的，
     * 装在更新的管理器上会被它的 userspace 判成「内核需要更新」——
     * 这不是我们填符号填得对不对的问题，是管理器和 KO 之间的版本契约。
     * 所以 [Support.requiredVersion] 必须精确，不符直接拒绝，不给"试试看"的机会。
     */
    val SUPPORTS: List<Support> = listOf(
        Support(
            pkg = "me.weishu.kernelsu",
            label = "KernelSU",
            slug = "KernelSU",
            requiredVersion = "3.3.1",
            githubUrl = "https://github.com/tiann/KernelSU/releases",
            mirrorUrl = null,
            note = "官方版 · 8 档 KMI 官方 KO 已随包",
        ),
        Support(
            pkg = "com.rifsxd.ksunext",
            label = "KernelSU Next",
            slug = "KernelSU-Next",
            requiredVersion = "3.4.2",
            githubUrl = "https://github.com/KernelSU-Next/KernelSU-Next/releases",
            mirrorUrl = null,
            note = "8 档 KMI 官方 KO 已随包",
        ),
        Support(
            pkg = "com.sukisu.nova",
            label = "SukiSU Nova",
            slug = "SukiSU-Nova",
            // KO 取自 v3.0.0 的 Release，管理器和它必须同版本
            requiredVersion = "3.0.0",
            githubUrl = "https://github.com/SukiSU-Nova/SukiSU-Nova/releases",
            mirrorUrl = null,
            note = "8 档 KMI 官方 KO 已随包；静态 + late-load 均可",
        ),
        Support(
            pkg = "dev.maplesu.manager",
            label = "MapleSU",
            slug = "MapleSU",
            requiredVersion = "5.2.1",
            githubUrl = "https://github.com/FengQiuFQ/MapleSU/releases",
            mirrorUrl = null,
            // SK Root 方案，不是 KSU 分支：内核侧模块名是 maplesu_ultra_bridge，
            // 不是 kernelsu。文件名若不体现，串包时根本发现不了。
            koModuleName = "maplesu_ultra_bridge",
            note = "SK Root 方案 · 8 档 bridge 模块已随包（模块名 maplesu_ultra_bridge）",
        ),
        Support(
            pkg = "com.xecpro.kernel",
            label = "XEC / Ultra",
            slug = "XEC-Ultra",
            // KO 取自 v31457-ddce6f8a 的 Release，版本不符会被它的 userspace 拒绝
            requiredVersion = "31457",
            githubUrl = "https://github.com/byBOOK10086/XECKernelPro/releases",
            mirrorUrl = null,
            // late-load 对它无效：ksud 期望 KO 已在指定目录，投放不进去。
            // 已由 KsudLateLoadExecutor 的 LATE_LOAD_UNSUPPORTED 提前拦掉。
            note = "8 档 KMI 官方 KO 已随包；仅静态（late-load 无法投放 KO）",
        ),
        Support(
            pkg = "com.sevenk.core",
            label = "7kimisu",
            slug = "7Kimisu",
            // 其 LKM artifact 只发布到 2026-09-24 那一批，对应 v2.27。
            // 之后没有新的 KO 构建，所以只能锁 2.27。
            requiredVersion = "2.27",
            githubUrl = "https://github.com/hartgerinktarcila-design/7kimisu/releases",
            mirrorUrl = null,
            note = "8 档 KMI 已随包 · 锁定 v2.27（其后无新 LKM 构建）",
        ),
        Support(
            pkg = "me.yuki.fina",
            label = "FinaSU",
            slug = "FinaSU",
            requiredVersion = "1.8.2",
            githubUrl = "https://github.com/LyraVoid/FinaSU/releases",
            mirrorUrl = null,
            note = "8 档 KMI 已随包（取自 v1.8.2 kernel-bundle）",
        ),
        Support(
            pkg = "io.github.fixz.stersu",
            label = "Pseudo-SterSU",
            slug = "Pseudo-SterSU",
            // Release 停在 3.3.4；KO 取自 3.3.4 发布前 2 小时构建的那批 artifact
            requiredVersion = "3.3.4",
            githubUrl = "https://github.com/fixz232/Pseudo-SterSU/releases",
            mirrorUrl = null,
            note = "8 档 KMI 已随包 · 锁定 3.3.4（main 分支构建无版本号，已弃用）",
        ),
    )

    /**
     * 生成某管理器在指定 KMI 下的 KO 文件名（不含目录）。
     *
     * 格式：`<slug>-<版本>-<KMI>.ko`
     */
    fun koFileName(s: Support, kmi: String): String {
        val ver = s.requiredVersion?.trim().orEmpty()
        return if (ver.isEmpty()) "${s.slug}-${kmi}.ko" else "${s.slug}-${ver}-${kmi}.ko"
    }

    /** 生成某管理器在指定 KMI 下的 KO 资产相对路径。 */
    fun koAssetPath(s: Support, kmi: String): String =
        "ko/generic/${s.pkg}/${koFileName(s, kmi)}"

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

    /** 当前有公开来源的（理论上可备齐 KO 的）。 */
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
     * 2. **KMI 在支持档位里** —— KO 的 vermagic 与结构布局绑定 KMI，跨 KMI 必崩内核
     * 3. **版本精确匹配** —— KO 是某个管理器版本编出来的，装到更新的管理器上，
     *    它的 userspace 会判成「内核需要更新」。这不是我们填符号的问题，
     *    是管理器和 KO 之间的版本契约，所以必须在这里拦。
     */
    fun evaluate(pkg: String, installedVersion: String?, kmi: String?): Availability {
        val s = find(pkg) ?: return Availability(false, "该管理器不在静态支持清单里")
        if (kmi.isNullOrBlank()) return Availability(false, "未识别本机 KMI")
        if (kmi !in KO_KMIS) return Availability(false, "不支持 $kmi 这一档 KMI")
        val need = s.requiredVersion
        if (need != null && !versionMatches(installedVersion, need))
            return Availability(
                false,
                "版本不符：KO 对应 v$need，已装 v$installedVersion。" +
                    "静态路线不能跨管理器版本（会被判成需要更新内核）"
            )
        return Availability(true, koAsset = koAssetPath(s, kmi))
    }
}
