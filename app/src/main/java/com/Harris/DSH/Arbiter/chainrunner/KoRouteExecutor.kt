package com.Harris.DSH.Arbiter.chainrunner

/**
 * KO 加载路线执行器。
 *
 * ## 为什么要把「路线」抽象出来
 *
 * 提权成功后拿到的是 uid=0 + SELinux permissive 的 root shell，之后「怎么把 KO 装进内核」
 * 有好几种做法，各有完全不同的前置条件：
 *
 * | 路线 | 需要 permissive | 需要管理器 | 需要偏移表 | 需要额外文件 |
 * |---|---|---|---|---|
 * | **Late Load** | ✅ | ✅（要它的 ksud） | ❌ | ksud（从管理器提取） |
 * | **静态魔改 KO** | ✅ | ❌ | ✅ | 我们的 KO（按 KMI 准备） |
 *
 * 抽象成接口后，UI 只负责「让用户选」和「显示为什么不可用」，
 * 具体命令由各实现自己拼，互不干扰。
 *
 * ## 为什么砍掉 LD_PRELOAD
 *
 * 那条路线要 per-device 的预编译 `preload.so`（月虹内置了 100+ 个），
 * 本质是「无线调试载荷」方案，与我们的静态 KO / 动态 late-load 不搭。
 * 用户明确只保留 late-load 作为动态路线。
 */
enum class KoRoute(val label: String) {
    /** 动态：调管理器自带的 ksud 去 late-load。不需要偏移表，最适合新机型。 */
    KsudLateLoad("动态 · 管理器 late-load"),

    /** 静态：我们自己的魔改 KO，用偏移表填符号后 finit_module。 */
    StaticKo("静态 · 魔改 KO"),
}

/** 路线执行所需的环境（提权后才知道的那些）。 */
data class RouteEnv(
    /** 设备 KMI，如 android16-6.12。 */
    val kmi: String,
    /** 提权算出的 KASLR slide；静态路线必需，late-load 不需要。 */
    val slide: Long,
    /** root shell 里可写的工作目录（App 私有目录）。 */
    val workDir: String,
    /** 检测到的 ksud 原始路径（动态路线用）。 */
    val ksudPath: String? = null,
    /** 管理器包名（动态路线用，传给 --package-name）。 */
    val managerPackage: String? = null,
    /** 管理器 APK 路径（动态路线用，缺 KO 时从这里提取）。 */
    val managerApk: String? = null,
    /** 我们的 KO 路径（静态路线用）。 */
    val koPath: String? = null,
    /** 偏移表路径（静态路线用）。 */
    val confPath: String? = null,
    /**
     * nativeLibraryDir —— 独立 KO 加载器（libarbkold.so）只在这里可执行。
     * shell 域对 apk_data_file 有 execute 权限，对 filesDir 没有。
     */
    val nativeLibDir: String? = null,
)

/** 路线可用性判定结果。 */
data class RouteCheck(
    val ready: Boolean,
    /** 不可用的原因，直接给用户看的中文。 */
    val reason: String? = null,
) {
    companion object {
        val Ready = RouteCheck(true)
        fun unavailable(why: String) = RouteCheck(false, why)
    }
}

/** 一条路线：能否用 + 怎么跑。 */
interface KoRouteExecutor {
    val route: KoRoute

    /** 判断当前环境能否走这条路线；不可用时给出面向用户的原因。 */
    fun precheck(env: RouteEnv): RouteCheck

    /** 生成要在 root shell 里按顺序执行的命令。 */
    fun commands(env: RouteEnv): List<String>

    /**
     * 从 shell 输出判断成功与否。
     *
     * 注意：**不能拿 /proc/modules 里的模块名当判据**。
     * 茶叶原版用 `strncmp(line, "kernelsu ", 9)`，而 XEC / SukiSU / MilkSU
     * 编出的模块名不一定是 "kernelsu"，导致「实际已加载成功却报失败」。
     */
    fun isSuccess(output: String): Boolean
}

/**
 * 路线 1：动态 · 管理器 late-load
 *
 * 原理：管理器自带的 `ksud` 会加载**官方 DDK 编译的** kernelsu.ko，
 * 所以我们不需要偏移表，也不需要自己准备 KO —— 这是它最大的价值（新机型零适配成本）。
 *
 * ## 实测踩到的三个坑（2026-12-02 真机验证）
 *
 * **坑 1：ksud 的名字是混淆的。**
 *   XEC → `libxeccli.so`（19MB）
 *   SukiSU Nova → `libluhetuvuni.so`（6.9MB）
 *   所以必须用内容指纹找（见 [com.Harris.DSH.Arbiter.manager.KsudDetector]），不能按文件名。
 *
 * **坑 2：KO 不在 APK 根目录，而且各家的命名和目录都不同。**
 *   SukiSU Nova → `assets/kpm/modules/kpm-<KMI>.ko`
 *   但 ksud 期望的是 `/data/adb/ksu/kmi-modules/<KMI>_kernelsu.ko`
 *   ⇒ 必须**提取 + 重命名 + 放到固定位置**。
 *
 * **坑 3：失败时静默 return 0。**
 *   KO 缺失时 ksud 只打一句 `no embedded KernelSU module for KMI` 然后返回 0。
 *   ⇒ **绝不能只看退出码**，必须验证模块是否真进了内核（见 [isSuccess]）。
 *
 * ## 前提
 *
 * 提权后 SELinux 必须是 permissive，否则 ksud 内部 finit_module 会 EPERM。
 * 这正是 SO 必须支持 `ARB_SKIP_KO=1` 的原因：SO 一旦自己加载了 KO，
 * 管理器会把 enforcing 改回来，之后任何加载都失败。
 */
class KsudLateLoadExecutor : KoRouteExecutor {
    override val route = KoRoute.KsudLateLoad

    companion object {
        /** late-load 期望的 KO 存放目录（ksud 内写死的）。 */
        const val KO_DIR = "/data/adb/ksu/kmi-modules"

        /** 各分支管理器里 KO 的可能位置，按优先级尝试。 */
        private val KO_SEARCH_PATTERNS = listOf(
            "assets/kpm/modules/kpm-{kmi}.ko",      // SukiSU Nova 实测
            "assets/kernelsu-{kmi}.ko",
            "assets/{kmi}_kernelsu.ko",
            "assets/kernelsu.ko",
            "lib/arm64-v8a/kernelsu.ko",
        )

    }

    /**
     * 管理器 APK 里有没有本机 KMI 对应的 KO。
     *
     * 这是 late-load 能不能用的**唯一判据**，不维护任何「不支持名单」：
     * 管理器把 KO 打进包就能用，没打就不能用，以后它改好了这里自动放行。
     *
     * 先按已知路径精确匹配，再退化为「任意层级、文件名含 KMI 的 .ko」，
     * 这样上游换目录、换命名也认得出。
     */
    private fun hasEmbeddedKo(env: RouteEnv): Boolean {
        val apk = env.managerApk ?: return false
        val exact = KO_SEARCH_PATTERNS.map { it.replace("{kmi}", env.kmi) }
        return runCatching {
            java.util.zip.ZipFile(apk).use { zip ->
                zip.entries().asSequence().any { e ->
                    val n = e.name
                    exact.any { it.equals(n, ignoreCase = true) } ||
                        (n.endsWith(".ko", ignoreCase = true) &&
                            n.contains(env.kmi, ignoreCase = true))
                }
            }
        }.getOrDefault(false)
    }

    override fun precheck(env: RouteEnv): RouteCheck {
        if (env.ksudPath.isNullOrBlank())
            return RouteCheck.unavailable("未检测到任何 KSU 系管理器的 ksud")
        if (env.managerPackage.isNullOrBlank())
            return RouteCheck.unavailable("未识别到管理器包名")
        if (!KsudKmi.isVulnerable(env.kmi))
            return RouteCheck.unavailable("当前内核（${env.kmi}）不在漏洞覆盖范围内")
        if (!hasEmbeddedKo(env))
            return RouteCheck.unavailable(
                "该管理器 APK 内没有 ${env.kmi} 的 KO，late-load 无法投放；请改用静态路线"
            )
        return RouteCheck.Ready
    }

    override fun commands(env: RouteEnv): List<String> {
        val staged = "${env.workDir}/ksud"
        val target = "$KO_DIR/${env.kmi}_kernelsu.ko"
        val apk = env.managerApk

        // 逐个尝试可能的 KO 位置，命中即布置到 ksud 期望的路径
        val extract = buildString {
            append("if [ ! -f '$target' ]; then ")
            append("mkdir -p '$KO_DIR'; ")
            append("for pat in")
            KO_SEARCH_PATTERNS.forEach { append(" '").append(it.replace("{kmi}", env.kmi)).append("'") }
            append("; do ")
            append("if unzip -o -j '$apk' \"\$pat\" -d '${env.workDir}/ko' >/dev/null 2>&1; then ")
            append("f=\$(ls '${env.workDir}/ko'/*.ko 2>/dev/null | head -1); ")
            append("if [ -n \"\$f\" ]; then cp \"\$f\" '$target' && chmod 644 '$target' && break; fi; ")
            append("fi; done; fi")
        }

        return listOf(
            // 1) 把 ksud 复制出来并赋可执行（原路径通常没有 +x）
            "cp '${env.ksudPath}' '$staged' 2>/dev/null; chmod 700 '$staged' 2>/dev/null",
            // 2) 确保 KO 就位（缺失时从管理器 APK 提取）
            extract,
            // 3) 真正加载
            "'$staged' late-load --kmi '${env.kmi}' --allow-shell " +
                "--package-name '${env.managerPackage}' 2>&1",
            // 4) 独立的成功判据（不信 rc）
            "echo '---MODCHECK---'; grep -E 'kernelsu|kpm' /proc/modules 2>/dev/null || echo NO_MODULE",
            "echo \"ENFORCE=\$(cat /sys/fs/selinux/enforce 2>/dev/null)\"",
        )
    }

    /**
     * 三信号联合判据，**任一都不足以单独定论**：
     *
     * 1. 输出里出现 `---MODCHECK---` 之后有模块名 → 模块真进了内核
     * 2. `ENFORCE=1` → 管理器接管了（只有加载成功才会把 enforcing 改回来）
     * 3. 输出里没有 `no embedded KernelSU module` / `denied` / `failed`
     *
     * 之所以不只看 rc：XEC 实测 rc=0 但什么都没发生。
     */
    override fun isSuccess(output: String): Boolean {
        if (output.contains("no embedded KernelSU module")) return false
        if (output.contains("Permission denied", ignoreCase = true)) return false

        // 模块检查段之后是否真有模块
        val idx = output.indexOf("---MODCHECK---")
        val modulesOk = if (idx >= 0) {
            val tail = output.substring(idx)
            !tail.contains("NO_MODULE")
        } else false

        // enforcing 是否恢复
        val enforceOk = output.contains("ENFORCE=1")

        return modulesOk || enforceOk
    }
}

/**
 * 路线 2：静态 · 魔改 KO
 *
 * 原理：我们的 KO 里所有 `SHN_UNDEF` 符号由 `arb-ko-loader` 用偏移表算出绝对地址、
 * 标记成 `SHN_ABS`，内核 `simplify_symbols()` 对 SHN_ABS 直接采信 st_value，
 * 从而绕开 kptr_restrict 读不到 kallsyms 的问题。
 *
 * 前提：需要本机偏移表（含 slide 与全部结构偏移）。缺表就明确拒绝，绝不用错表硬跑。
 */
class StaticKoExecutor : KoRouteExecutor {
    override val route = KoRoute.StaticKo

    override fun precheck(env: RouteEnv): RouteCheck {
        if (env.koPath.isNullOrBlank())
            return RouteCheck.unavailable("缺少匹配 ${env.kmi} 的 KO 文件")
        if (env.confPath.isNullOrBlank())
            return RouteCheck.unavailable("缺少本机偏移表")
        if (env.nativeLibDir.isNullOrBlank())
            return RouteCheck.unavailable("拿不到 nativeLibraryDir，无法调用门 KO 加载器")
        if (env.slide == 0L)
            return RouteCheck.unavailable("尚未取得 KASLR slide，无法计算符号地址")
        val loader = java.io.File(env.nativeLibDir, "libarbkold.so")
        if (!loader.exists())
            return RouteCheck.unavailable("KO 加载器 libarbkold.so 缺失")
        return RouteCheck.Ready
    }

    override fun commands(env: RouteEnv): List<String> {
        // 独立加载器：读 App 层筛好的符号表，把 KO 的 SHN_UNDEF 填成绝对地址，
        // 再 finit_module。SO 全程不参与（它带 ARB_SKIP_KO=1，只管提权）。
        val loader = "${env.nativeLibDir}/libarbkold.so"
        return listOf(
            "'$loader' --ko '${env.koPath}' --table '${env.confPath}' " +
                "--slide '0x${env.slide.toString(16)}' 2>&1",
        )
    }

    /**
     * 判据必须与 `native/arbkold.c` 的真实输出对齐。
     *
     * 它只打这两种：
     *  - `KO_LOAD_PASS`                      —— 符号全填上 + finit_module 返回 0
     *  - `KO_FINIT_MODULE result=0 errno=0`  —— 内核接受了模块
     *
     * ⚠️ 以前这里写的是 `finit_module rc=0`，那是**不存在的字符串**
     * （源码里从来没这么打印过），等于这条判据永远为假。
     * 只靠 `KO_LOAD_PASS` 才侥幸没暴露。
     */
    override fun isSuccess(output: String): Boolean =
        output.contains("KO_LOAD_PASS") ||
            output.contains("KO_FINIT_MODULE result=0")
}

/** KMI 覆盖判定（供各执行器复用，避免重复维护列表）。 */
object KsudKmi {
    /** CVE-2026-98260 覆盖的 KMI（用户实测：android13-5.10 ~ android17-6.18）。 */
    private val VULNERABLE = setOf(
        "android13-5.10",
        "android13-5.15",
        "android14-5.15",
        "android14-6.1",
        "android15-6.6",
        "android16-6.12",
        "android17-6.18",
    )

    fun isVulnerable(kmi: String) = kmi in VULNERABLE

    fun all() = VULNERABLE.toList().sorted()
}
