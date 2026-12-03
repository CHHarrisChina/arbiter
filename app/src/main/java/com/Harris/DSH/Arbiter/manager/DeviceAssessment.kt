package com.Harris.DSH.Arbiter.manager

/**
 * 设备可提权性评估 —— 决定 UI 上显示哪一种状态。
 *
 * ## 四种状态（用户明确定义）
 *
 * ```
 * ✅ 可用           漏洞存在 + 未修复 + 有偏移表        → 可以直接点「开始提权」
 * 🟡 可用·未适配     漏洞存在 + 未修复 + 没偏移表        → 引导用户导入 boot.img 自己生成
 * ⚪ 不支持·新机型   漏洞已被修复                       → 死状态，不给任何入口
 * ⚪ 不支持·老机型   内核太老，漏洞代码根本不存在         → 死状态，不给任何入口
 * ```
 *
 * ## 为什么判断不能只看一个信号
 *
 * 三个看似权威的信号**跨品牌都会失真**：
 *
 * | 信号 | 失效场景 |
 * |---|---|
 * | 系统版本 | vivo/iQOO 系统大版本升级但**内核冻结**（OriginOS 7 仍是 6.1） |
 * | 安全补丁日期 | 小米会**提前 backport**（43499 在 9/1 就封，早于官方 6.12.86） |
 * | 内核版本号 | 同 KMI 内小版本更新不代表打过补丁，反之亦然 |
 *
 * 所以判据必须是「官方修复点 + 品牌行为 + 实测记录」三层叠加，缺一层就会误判。
 */
object DeviceAssessment {

    /**
     * 内核支持的两层模型（用户明确要求分开）。
     *
     * ## 为什么必须分成两个概念
     *
     * **即使同一 KMI，不同机型的精确符号也不一样。**
     * 实测证据：304 和 317 两个版本都是 `6.12.58`，但内核镜像不同——
     * 一个是 `g0c0700dd830c`，一个是 `gd19ecb6b52e9`，符号表完全不同。
     *
     * 所以存在两种「支持」：
     *
     * | 层级 | 判据 | 含义 | 风险 |
     * |---|---|---|---|
     * | **支持内核** | KMI 在漏洞影响范围内 | 漏洞代码存在，原理上可打 | 符号可能对不上 |
     * | **适配内核** | 精确 `uname -r` 有表 | 符号精确匹配 | 无 |
     *
     * UI 必须分开显示，用户才知道自己处于哪种状态：
     * ```
     * 支持内核   android16-6.12          ✅ 支持
     * 适配内核   6.12.69-android16-6-...  ⚠️ 未适配（可导入 boot.img 生成）
     * ```
     */
    data class KernelCoverage(
        /** KMI，例如 `android16-6.12`。 */
        val kmi: String,
        /** 精确 release，例如 `6.12.69-android16-6-g586bfab1b9c5-abogki536749445-4k`。 */
        val release: String,
        /** 第一层：该 KMI 是否在漏洞影响范围内。 */
        val kmiSupported: Boolean,
        /** 第二层：是否有该精确 release 的偏移表。 */
        val exactAdapted: Boolean,
        /** 该精确表是内置的还是用户导入的（仅用于展示）。 */
        val exactSource: TableSource = TableSource.None,
    ) {
        /** 两层都满足才算真正可用。 */
        val fullyReady: Boolean get() = kmiSupported && exactAdapted
    }

    enum class TableSource {
        /** 没有精确表。 */
        None,
        /** 随 App 内置。 */
        Builtin,
        /** 用户导入 boot.img 生成。 */
        UserGenerated,
    }

    /**
     * 计算双层覆盖状态。
     *
     * @param release        `uname -r` 全文
     * @param hasExactTable  本地是否已有该精确 release 的表
     * @param source         该表的来源
     */
    fun coverage(
        release: String,
        hasExactTable: Boolean,
        source: TableSource = TableSource.None,
    ): KernelCoverage {
        val kmi = KsudDetector.kmiFromRelease(release)
        return KernelCoverage(
            kmi = kmi ?: "未知",
            release = release,
            kmiSupported = kmi != null && KsudDetector.hasVulnerabilityCode(kmi),
            exactAdapted = hasExactTable,
            exactSource = if (hasExactTable) source else TableSource.None,
        )
    }

    /** 四种 UI 状态。 */
    enum class Status {
        /** 可用，且有偏移表。 */
        Ready,

        /** 漏洞在，但本工具还没适配这台设备的内核（缺偏移表）→ 引导用户自己生成。 */
        NeedsAdaptation,

        /** 不支持：内核已被补丁修好。 */
        UnsupportedPatched,

        /** 不支持：内核太老，漏洞代码不存在。 */
        UnsupportedTooOld,

        /** 信息不足，无法判断（例如 uname 解析失败）。 */
        Unknown,
    }

    /** 评估输入。 */
    data class Input(
        /** `uname -r` 全文。 */
        val kernelRelease: String,
        /** 厂商标识：xiaomi / vivo / oppo / unknown。 */
        val vendor: String,
        /** 系统版本（如 OS4.0.6.0.XAACNXM），仅用于 UI 展示与记录。 */
        val otaVersion: String? = null,
        /** 安全补丁级别，仅用于展示与记录。 */
        val patchLevel: String? = null,
        /** 本机是否已有匹配该内核的偏移表。 */
        val hasOffsetTable: Boolean,
    )

    /** 评估结果，含给 UI 直接用的文案。 */
    data class Verdict(
        val status: Status,
        /** KMI，解析失败时为 null。 */
        val kmi: String?,
        /** 一句话结论，显示在卡片标题。 */
        val title: String,
        /** 补充说明，显示在标题下方（可空）。 */
        val detail: String? = null,
        /** 是否允许点击「开始提权」。 */
        val canRun: Boolean = false,
        /** 是否应该显示「导入 boot.img 生成表」入口。 */
        val canSelfAdapt: Boolean = false,
    )

    /**
     * 评估。
     *
     * 判据顺序（任一命中即返回，后面的不再看）：
     * 1. 解析 KMI 失败 → Unknown
     * 2. KMI 不在漏洞覆盖范围 → UnsupportedTooOld
     * 3. 查官方修复点：内核 >= 修复版本 → UnsupportedPatched
     * 4. 查品牌记录：该品牌已实测封堵 → UnsupportedPatched
     * 5. 漏洞在 → 有表 = Ready，没表 = NeedsAdaptation
     */
    fun assess(input: Input): Verdict {
        val kmi = KsudDetector.kmiFromRelease(input.kernelRelease)
            ?: return Verdict(
                status = Status.Unknown,
                kmi = null,
                title = "无法识别内核版本",
                detail = "内核串：${input.kernelRelease}",
            )

        // ① 漏洞代码是否存在
        if (!KsudDetector.hasVulnerabilityCode(kmi)) {
            return Verdict(
                status = Status.UnsupportedTooOld,
                kmi = kmi,
                title = "不支持 · 内核过旧",
                detail = "当前内核 $kmi 早于 android13-5.10，其中没有该漏洞的代码，无从触发。",
            )
        }

        // ② 官方修复点
        val fixedIn = OFFICIAL_FIXED_IN[kmi]
        if (fixedIn != null && compareKernel(input.kernelRelease, fixedIn) >= 0) {
            return Verdict(
                status = Status.UnsupportedPatched,
                kmi = kmi,
                title = "不支持 · 已修复",
                detail = "当前内核 ${shortRelease(input.kernelRelease)} 已达到官方修复点 $fixedIn。",
            )
        }

        // ③ 品牌实测记录（优先级最高，能压过官方的乐观结论）
        val brand = VENDOR_RECORDS[input.vendor]?.firstOrNull { it.kmi == kmi }
        if (brand?.status == RecordStatus.FIXED) {
            return Verdict(
                status = Status.UnsupportedPatched,
                kmi = kmi,
                title = "不支持 · 已修复",
                detail = "该品牌已在此内核上封堵（${brand.evidence}）。",
            )
        }
        if (brand?.status == RecordStatus.VULNERABLE) {
            // 实测仍可利用：直接进入适配判断，跳过理论推断
            return adaptationVerdict(kmi, input, extra = "实测记录：${brand.evidence}")
        }

        // ④ 品牌内核冻结：官方说得修了，但实际可能没修 → 不能乐观
        val profile = VENDOR_PROFILES[input.vendor]
        if (profile?.kernelStrategy == KernelStrategy.FROZEN && fixedIn != null) {
            return Verdict(
                status = Status.Unknown,
                kmi = kmi,
                title = "状态待确认",
                detail = "该品牌内核长期冻结，系统更新不代表已打补丁；" +
                    "官方修复点是 $fixedIn，但本机不一定已合入。建议实测确认。",
            )
        }

        // ⑤ 漏洞在
        return adaptationVerdict(kmi, input, extra = null)
    }

    private fun adaptationVerdict(kmi: String, input: Input, extra: String?): Verdict =
        if (input.hasOffsetTable) {
            Verdict(
                status = Status.Ready,
                kmi = kmi,
                title = "可用",
                detail = extra ?: "内核 $kmi 在漏洞覆盖范围内，已具备本机偏移表。",
                canRun = true,
            )
        } else {
            Verdict(
                status = Status.NeedsAdaptation,
                kmi = kmi,
                title = "可用 · 尚未适配",
                detail = buildString {
                    append(extra ?: "内核 $kmi 存在该漏洞。")
                    append("\n本工具还没有这台设备的偏移表，可导入本机 boot.img 现场生成。")
                },
                canRun = false,
                canSelfAdapt = true,
            )
        }

    // ── 数据 ────────────────────────────────────────────────────────────

    /** 官方 LTS 修复点（内核 major.minor → 修复版本）。缺失表示该 KMI 尚未拿到数据。 */
    private val OFFICIAL_FIXED_IN: Map<String, String> = mapOf(
        "android16-6.12" to "6.12.112",
    )

    private enum class RecordStatus { FIXED, VULNERABLE }

    private enum class KernelStrategy {
        /** 内核随系统版本一起升级（小米）。 */
        FOLLOW_SYSTEM,

        /** 系统升级但内核长期不动（vivo/iQOO）。 */
        FROZEN,

        /** 不确定。 */
        MIXED,
    }

    private data class VendorRecord(
        val kmi: String,
        val status: RecordStatus,
        val evidence: String,
    )

    private data class VendorProfile(
        val kernelStrategy: KernelStrategy,
        val backportStyle: String,
    )

    private val VENDOR_PROFILES: Map<String, VendorProfile> = mapOf(
        "xiaomi" to VendorProfile(KernelStrategy.FOLLOW_SYSTEM, "AGGRESSIVE"),
        "redmi" to VendorProfile(KernelStrategy.FOLLOW_SYSTEM, "AGGRESSIVE"),
        "vivo" to VendorProfile(KernelStrategy.FROZEN, "SLOW"),
        "iqoo" to VendorProfile(KernelStrategy.FROZEN, "SLOW"),
        "oppo" to VendorProfile(KernelStrategy.MIXED, "UNKNOWN"),
        "oneplus" to VendorProfile(KernelStrategy.MIXED, "UNKNOWN"),
        "realme" to VendorProfile(KernelStrategy.MIXED, "UNKNOWN"),
    )

    /**
     * 品牌实测记录。
     *
     * 这些都来自真实测试，**优先级高于任何理论推断**。
     * 台账里记过的教训：同一补丁日期可能分批推送，所以判断必须记录完整 OTA 版本号。
     */
    private val VENDOR_RECORDS: Map<String, List<VendorRecord>> = mapOf(
        "xiaomi" to listOf(
            // 43499：官方 6.12.86 才修，但小米在 OS4.0.6（内核 6.12.69）就已 backport 封堵
            VendorRecord("android16-6.12", RecordStatus.FIXED,
                "小米提前 backport，OS4.0.6 / 内核 6.12.69 已封，早于官方 6.12.86"),
        ),
        "vivo" to listOf(
            // iQOO Neo 9S Pro+：OriginOS 7（最新系统）仍可用
            VendorRecord("android14-6.1", RecordStatus.VULNERABLE,
                "iQOO Neo 9S Pro+ / OriginOS 7 / 内核 6.1，实测仍可利用（系统很新但内核未更新）"),
        ),
    )

    // ── 工具 ────────────────────────────────────────────────────────────

    /** 只保留内核版本主体（去掉 -android16-6-g... 后缀），用于文案。 */
    private fun shortRelease(release: String) = release.substringBefore("-android").ifEmpty { release }

    /**
     * 比较两个内核版本（只比 `MAJOR.MINOR.PATCH` 数值）。
     *
     * @return <0 表示 a 更旧；0 相等；>0 更新
     */
    internal fun compareKernel(a: String, b: String): Int {
        fun nums(s: String): List<Int> =
            s.takeWhile { it.isDigit() || it == '.' }
                .split('.')
                .mapNotNull { it.toIntOrNull() }

        val x = nums(a)
        val y = nums(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val xi = x.getOrElse(i) { 0 }
            val yi = y.getOrElse(i) { 0 }
            if (xi != yi) return xi - yi
        }
        return 0
    }
}
