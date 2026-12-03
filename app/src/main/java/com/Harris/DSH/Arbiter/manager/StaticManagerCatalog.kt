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
     * 支持清单。
     *
     * ⚠️ **目前只有 KernelSU 官方版有 KO**（`kernelsu-prague.ko`，版本 3.3.1）。
     * 其余条目的 KO 都还没准备，所以状态是「缺 KO」——这是真实情况，不粉饰。
     *
     * 用户会在验证仓库可用性后补充网盘镜像链接。
     */
    val SUPPORTS: List<Support> = listOf(
        Support(
            pkg = "me.weishu.kernelsu",
            label = "KernelSU",
            requiredVersion = "3.3.1",
            // 目前只编了 android16-6.12 这一份；其余 KMI 需要各自 DDK 编译
            koByKmi = mapOf("android16-6.12" to "kernelsu-prague.ko"),
            githubUrl = "https://github.com/tiann/KernelSU/releases",
            mirrorUrl = null,
            note = "官方版 · KO 已随 App 打包，已验证可加载",
        ),
        Support(
            pkg = "com.rifsxd.ksunext",
            label = "KernelSU Next",
            requiredVersion = "3.4.2",
            koByKmi = emptyMap(),
            githubUrl = "https://github.com/KernelSU-Next/KernelSU-Next/releases",
            mirrorUrl = null,
            note = "支持但 KO 未准备",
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
            requiredVersion = "4.3.0",
            koByKmi = emptyMap(),
            githubUrl = "https://github.com/SukiSU-Ultra/SukiSU-Ultra/releases",
            mirrorUrl = null,
            note = "支持但 KO 未准备",
        ),
        Support(
            pkg = "dev.maplesu.manager",
            label = "MapleSU",
            requiredVersion = null,
            koByKmi = emptyMap(),
            githubUrl = null,
            mirrorUrl = null,
            note = "未验证，无公开仓库记录",
        ),
        Support(
            pkg = "com.xecpro.kernel",
            label = "XEC",
            requiredVersion = null,
            koByKmi = emptyMap(),
            githubUrl = null,
            mirrorUrl = null,
            note = "内部版 · 无公开来源，且 APK 内不含 KO",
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

    /** 按包名找支持项。 */
    fun find(pkg: String): Support? = SUPPORTS.firstOrNull { it.pkg == pkg }

    /** 当前真正可用的（有 KO 的）。 */
    fun ready(): List<Support> = SUPPORTS.filter { it.state == State.Ready }
}
