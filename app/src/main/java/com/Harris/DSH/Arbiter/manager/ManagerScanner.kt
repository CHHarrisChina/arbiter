package com.Harris.DSH.Arbiter.manager

import android.content.Context
import com.Harris.DSH.Arbiter.ManagerDetector

/**
 * 管理器扫描 + ksud 定位。
 *
 * 与 [ManagerDetector] 的分工：
 *  - `ManagerDetector`：**谁装了**（按包名白名单 + 动态扫应用标签）；
 *  - `ManagerScanner` ：**能不能用**（在候选里找 ksud，判定是否支持 late-load）。
 *
 * 拆开的理由：前者只依赖 PackageManager，后者要读 native 库做内容指纹，
 * 失败模式和权限要求都不一样，混在一起会让错误处理变糊。
 */
class ManagerScanner(private val context: Context) {

    /**
     * 管理器的 KO 加载能力（用户明确定义的四种）。
     *
     * 分这个不是为了分类而分类，是因为**四种情况对我们的路线选择完全不同**：
     *
     * | 能力 | 能不能走动态 | 能不能走静态 | 例子 |
     * |---|---|---|---|
     * | [DynamicOnly] | ✅ | ✅ | 带 KO 的 KSU（动态优先，静态兜底） |
     * | [StaticOnly] | ❌ | ✅ | 纯内核态整合版，没有 ksud |
     * | [Both] | ✅ | ✅ | SukiSU Nova（有 kpm 模块，也能吃我们的 KO） |
     * | [DynamicNoKo] | ❌ | ✅ | **XEC**：有 ksud 但 APK 里没有 KO，late-load 必失败 |
     *
     * ⚠️ [DynamicNoKo] 最容易误判成可用：它有 ksud、`late-load --help` 也正常，
     * 但实际执行时 ksud 报 `no embedded KernelSU module for KMI` 然后静默 return 0。
     * 所以必须**扫描 APK 内是否真有 .ko** 才能定性。
     */
    enum class Capability(val label: String, val detail: String) {
        DynamicOnly("仅动态", "可用管理器自带 KO 走 late-load"),
        StaticOnly("仅静态", "无 ksud，只能用内置 KO 走 finit_module"),
        Both("动态+静态", "两种路线都可走"),
        DynamicNoKo("动态缺 KO", "有 ksud 但内部无 KO，动态路线不可用"),
    }

    /** 一次扫描的完整结果。 */
    data class ScanResult(
        /** 检测到的所有 KSU 系管理器（可能没有 ksud，比如纯内核态整合版）。 */
        val managers: List<DetectedManager>,
    ) {
        /** 有可用 ksud 的那些，按「能 late-load」排序。 */
        val usable: List<DetectedManager> get() = managers.filter { it.ksud != null }

        /** 至少有一个能走 Late Load 路线。 */
        val hasLateLoad: Boolean
            get() = managers.any {
                it.capability == Capability.DynamicOnly || it.capability == Capability.Both
            }
    }

    /**
     * 一个检测到的管理器。
     *
     * @param ksud 找到的 ksud；null 表示管理器装了但里面没有可识别的 ksud
     *             （可能是不支持 late-load 的旧版，或者干脆是内核态整合版）
     * @param embeddedKo 管理器 APK 内找到的 .ko 路径（null = 一个都没有）
     * @param capability 四种加载能力之一
     */
    data class DetectedManager(
        val packageName: String,
        val label: String,
        val version: String,
        val libDir: String?,
        val ksud: KsudDetector.Ksud?,
        /** 找不到 ksud 的原因，给 UI 用。 */
        val note: String? = null,
        /** APK 内是否有 .ko（决定能不能走动态）。 */
        val embeddedKo: String? = null,
        /** 加载能力（据 ksud + embeddedKo 推导）。 */
        val capability: Capability = Capability.StaticOnly,
    )

    /**
     * 扫描已安装的管理器并尝试定位各自的 ksud。
     *
     * 三步：
     * 1. 用 ManagerDetector 找出候选包名；
     * 2. 拿 nativeLibraryDir 交给 KsudDetector 做内容指纹；
     * 3. 扫 APK 内是否有 .ko —— 判定动态路线可行性。
     *
     * ⚠️ 全程只读文件，不执行任何东西。真正跑 late-load --help 要等提权后在 root shell 做。
     */
    fun scan(): ScanResult {
        val pm = context.packageManager
        val out = ArrayList<DetectedManager>()

        // 不按包名白名单枚举：白名单只能覆盖「作者见过的管理器」，
        // 新出的分支（MapleSU、FinaSU、StersSU 这些都是后来才有的）永远赶不上。
        // 改为交给 ManagerDetector 做多特征识别（包名关键词 + native 库 + 权限声明），
        // 它对没见过包名的管理器同样有效。
        for (m in ManagerDetector.detect(context)) {
            val pkg = m.packageName
            val label = m.label
            val info = runCatching { pm.getPackageInfo(pkg, 0) }.getOrNull() ?: continue
            val appInfo = info.applicationInfo ?: continue
            val libDir = appInfo.nativeLibraryDir
            val version = info.versionName ?: "?"

            val ksud = KsudDetector.find(pkg, label, libDir)

            // 扫 APK 内是否真有 .ko —— 判断「动态路线能不能用」的唯一硬依据。
            // XEC 是典型反例：ksud 齐全、--help 正常，但 APK 里一个 .ko 都没有。
            val embeddedKo = findEmbeddedKo(appInfo.sourceDir)

            val capability = when {
                ksud != null && embeddedKo != null -> Capability.Both
                ksud != null -> Capability.DynamicNoKo
                else -> Capability.StaticOnly
            }

            out += DetectedManager(
                packageName = pkg,
                label = label,
                version = version,
                libDir = libDir,
                ksud = ksud,
                note = when {
                    libDir.isNullOrBlank() -> "该应用没有 native 库，不可能自带 ksud"
                    ksud == null -> "库里没找到 ksud 特征文件（旧版或不支持 late-load）"
                    embeddedKo == null -> "有 ksud 但 APK 内无 KO，动态路线不可用"
                    else -> null
                },
                embeddedKo = embeddedKo,
                capability = capability,
            )
        }

        // 已安装且能找到 ksud 的排前面，其余按名字
        return ScanResult(out.sortedWith(
            compareByDescending<DetectedManager> { it.ksud != null }.thenBy { it.label }
        ))
    }

/**
     * 在 APK 里找 .ko 条目。只读 zip 目录，不解压不执行。
     *
     * @return 条目名（如 assets/kpm/modules/kpm-android16-6.12.ko），没有则 null
     */
    private fun findEmbeddedKo(apkPath: String?): String? {
        if (apkPath.isNullOrBlank()) return null
        return runCatching {
            java.util.zip.ZipFile(apkPath).use { zip ->
                zip.entries().asSequence()
                    .map { it.name }
                    .firstOrNull { it.endsWith(".ko", ignoreCase = true) }
            }
        }.getOrNull()
    }
    /** 便捷方法：直接拿到第一个可用的 ksud。 */
    fun firstUsableKsud(): KsudDetector.Ksud? = scan().usable.firstOrNull()?.ksud

    /**
     * 当前设备内核是否在 CVE-2026-98260 覆盖范围内。
     *
     * @param release `uname -r` 的结果
     */
    fun kmiOf(release: String): String? = KsudDetector.kmiFromRelease(release)

    /** 该内核是否存在漏洞代码（不在列表里 = 老机型，代码根本不存在）。 */
    fun hasVulnerability(release: String): Boolean {
        val kmi = KsudDetector.kmiFromRelease(release) ?: return false
        return KsudDetector.hasVulnerabilityCode(kmi)
    }
}
