package com.Harris.DSH.Arbiter

import android.content.Context

/* ==================================================================
 * 设备检测数据模型
 *
 * 设计原则：UI 只读「静态元数据 + 动态状态」，不硬编码动态值。
 * 接入真实逻辑时，只需替换 DeviceProbe.probe() 的实现，
 * 让 CveChecker / 内核读取填充 DeviceProfile，UI 自动刷新。
 * ================================================================== */

/** 漏洞可用状态（动态：读内核后判定） */
enum class ChainState(val label: String) {
    /** 绿：精确命中，可用。 */
    Ready("可用"),

    /** 橙：漏洞在，缺精确内核表。 */
    NotPorted("未适配"),

    /** 红：已被补丁修复。 */
    Fixed("不支持 · 已修复"),

    /** 红：内核太老，漏洞代码不存在。 */
    Unsupported("不支持"),

    /**
     * 灰：链还没并入本工具。
     *
     * 与上面四种的区别：**它不是「这台设备不行」，而是「我们还没做完」**。
     * 所以不给任何入口（不可跳镜像解析、不可选中提权），
     * 颜色用灰而不是红色，避免用户误以为自己设备不支持。
     */
    InDevelopment("开发中"),
}

/**
 * 漏洞链静态元数据 —— 编译期固定，不随设备变化。
 */
data class CveMeta(
    val id: String,
    val title: String,
    /** 支持的内核范围（如 "6.12 / 6.6"，支持主.次版本匹配） */
    val kernelRange: String,
    /** 从哪个内核版本起已修复（null = 未按内核版本修复） */
    val fixedInKernel: String? = null,
    /** 从哪个安全补丁日期起已修复（null = 未按补丁修复） */
    val fixedByPatch: String? = null,
    /** 本工具是否已适配该链 */
    val adapted: Boolean = false,
    /** 未适配但可用时，是否提供「跳转镜像解析」入口 */
    val canJump: Boolean,
    /**
     * 该链是否仍在开发中（尚未并入本工具）。
     *
     * 与 `adapted = false` 的区别：
     *  - `adapted=false` + `inDevelopment=false` → 橙「未适配」（我们做完了但没这台设备的表）
     *  - `inDevelopment=true`                    → 灰「开发中」（我们还没做完这条链）
     */
    val inDevelopment: Boolean = false,
)

/** CVE id → assets 里的链目录名 */
val CVE_CHAIN_DIR: Map<String, String> = mapOf(
    "CVE-2026-98260" to "98260",
    "CVE-2026-99491" to "99491",
)

/** 通用漏洞链元数据（静态） */
val CVE_METAS = listOf(
    // 98260：茶叶叶维护的开源链，本工具适配中
    CveMeta("CVE-2026-98260", "POSIX CPU timer UAF", "6.12 / 6.6",
        adapted = true, canJump = false),
    // 99491：茶叶叶 wacom HID UAF 链，尚未并入 → 显示「开发中」（灰）
    CveMeta("CVE-2026-99491", "wacom HID UAF", "6.6 / 6.12",
        adapted = false, canJump = false, inDevelopment = true),
)

/** 专用机型元数据（静态：APK 名 / 机型名 / 包名） */
data class DedicatedMeta(
    val apk: String,
    val name: String,
    val pkg: String,
    /** 关联的 CVE（玄戒 O1 有 98260 和 99491 两条链）。 */
    val cve: String = "",
    /** 该链在本工具里的开发状态。 */
    val state: ChainState = ChainState.InDevelopment,
    /** 一句话说明。 */
    val note: String = "",
)

/**
 * 专用机型链（非通用链）。
 *
 * 玄戒 O1 是小米自研 SoC，符号布局不走 AOSP 惯例（`violin_links_v1/v2` 两套 layout），
 * 所以**不能走通用镜像解析**——只能整包搬茶叶维护的链。
 *
 * 目前两条链（98260 / 99491）都在开发中：
 *  - 不给「跳转镜像解析」入口
 *  - 罗盘上显示为灰色「开发中」
 *  - 主页与提权页的介绍里要能看到
 */
val DEDICATED_METAS = listOf(
    DedicatedMeta(
        apk = "xring-98260",
        name = "玄戒 O1",
        pkg = "",
        cve = "CVE-2026-98260",
        state = ChainState.InDevelopment,
        note = "茶叶链移植中 · 自研 SoC 专用符号布局",
    ),
    DedicatedMeta(
        apk = "xring-99491",
        name = "玄戒 O1",
        pkg = "",
        cve = "CVE-2026-99491",
        state = ChainState.InDevelopment,
        note = "茶叶链移植中 · 尚未并入",
    ),
)

/**
 * 内核支持表条目。
 *
 * TODO(模块化)：后续这里会从 assets/kernels/<device>/ 下的 JSON 加载「精确内核表」，
 * 每条对应某个机型的具体内核串（含 -androidXX-N-gHASH 后缀）、漏洞偏移与适配状态。
 * 当前先用内核线（family）做占位，UI 已按「列表 + 抽屉」结构渲染，
 * 接入真实数据时只需替换 [SUPPORTED_KERNELS] 的加载来源，UI 不用改。
 */
data class KernelLine(
    val family: String,
    val note: String,
    /** 精确内核串（模块化后填充，如 6.12.69-android16-6-g586bfab1b9c5） */
    val exact: String? = null,
    /** 是否适配（模块化后由内核表决定） */
    val adapted: Boolean = false,
)

/** 默认支持的内核线（占位；后续改为按机型从 assets 加载精确表） */
val SUPPORTED_KERNELS = listOf(
    KernelLine("6.12.x", "Android 16/17 · 当前主力（98260 可用）"),
    KernelLine("6.6.x", "Android 15 · 部分漏洞仍有效"),
    KernelLine("6.1.x", "Android 14 · GhostLock 系列适用"),
    KernelLine("5.15.x", "Android 13 · 老机型"),
    KernelLine("5.10.x", "Android 12 · 老机型"),
    KernelLine("5.4.x", "Android 11 · 需专用包"),
    KernelLine("4.19.x", "Android 10 · GhostLock 4.19 分支"),
)

/**
 * 设备画像 —— 全部为动态值，由 [DeviceProbe.probe] 检测后填充。
 */
/**
 * 内核 root 模式：决定首页状态文案，让用户一眼看出自己是临时还是永久。
 *
 * 判断依据（无需 root 权限）：
 *  - 内核版本串内置 KSU 标识 → GKI 内核永久
 *  - 管理器是 APatch → APatch 内核补丁
 *  - 其余已授权情况 → LKM 注入（内核模块方式，重启后可能失效）
 */
enum class RootMode(val label: String, val detail: String) {
    None("待提权", "内核正常 · 尚未获取 root"),
    Temp("临时越权", "内核正常 · 临时 root（重启失效）"),
    Lkm("LKM 注入", "内核正常 · LKM 注入（模块方式）"),
    Gki("GKI 永久", "内核正常 · GKI 内核（永久）"),
    Apatch("APatch", "内核正常 · APatch 补丁（永久）"),

    /** 越狱：Bootloader 真实上锁，但提权态在跑。 */
    Jailbreak("已越狱", "Bootloader 上锁 · 运行在越狱态"),

    /** 永久：Bootloader 已解锁（含伪回锁情况）。 */
    Permanent("已解锁", "Bootloader 已解锁 · 永久提权"),
}

/** 根据内核版本与管理器判定当前 root 模式。 */
fun detectRootMode(hasRoot: Boolean, kernel: String, manager: String?): RootMode {
    if (!hasRoot) return RootMode.None
    val k = kernel.lowercase()
    if (k.contains("-ksu") || k.contains("kernelsu") || k.contains("sukisu")) {
        return RootMode.Gki
    }
    if (manager != null && manager.contains("apatch", ignoreCase = true)) {
        return RootMode.Apatch
    }
    return RootMode.Lkm
}

data class DeviceProfile(
    val model: String,
    val kernel: String,
    val arch: String,
    val androidVersion: String,
    /** 安全补丁级别（如 2026-10-01） */
    val securityPatch: String,
    /** Shizuku 是否已授权 */
    val shizukuReady: Boolean,
    /** 是否有 root 管理器已安装 */
    val managerInstalled: Boolean,
    val managerName: String?,
    /** 是否已通过 su 获得 root（用户主动请求后才有值） */
    val hasRoot: Boolean = false,
    /** root 授权来自哪个管理器（如 KernelSU / SukiSU Ultra） */
    val rootManager: String? = null,
    /** 内核 root 模式（临时 / LKM / GKI / APatch） */
    val rootMode: RootMode = RootMode.None,
    /** 漏洞链动态状态：CVE id -> ChainState */
    val chainStates: Map<String, ChainState>,
    /**
     * 提权痕迹检测结果（不依赖 su 授权）。
     * 用于主页显示「待提权 / 已越狱 / 已解锁」。
     */
    val rootEvidence: RootEvidence.Result? = null,
    /** 漏洞链动态备注：CVE id -> 说明文字 */
    val chainNotes: Map<String, String>,
    /** 专用机型匹配：APK 名 -> 是否匹配当前设备 */
    val dedicatedMatches: Map<String, Boolean>,
)

/**
 * 设备检测器（接入点）。
 *
 * 当前返回本机已知占位值（REDMI K90 Max / 6.12.69）。
 * 接入真实逻辑后，替换为：
 *   - 内核版本：`uname -r` / Build / proc 读取
 *   - 漏洞状态：CveChecker 按内核编号判定（可用 / 未适配 / 已修复）
 *   - Shizuku：检查 Shizuku binder 是否可用
 *   - 管理器：ManagerDetector.detect
 *   - 专用机型：按机型/包名匹配 DEDICATED_METAS
 */
object DeviceProbe {

    /** 启动占位：先让 UI 渲染出来，真实探测异步跑 */
    fun empty(): DeviceProfile = DeviceProfile(
        model = "-",
        kernel = "-",
        arch = "-",
        androidVersion = "-",
        securityPatch = "",
        shizukuReady = false,
        managerInstalled = false,
        managerName = null,
        hasRoot = false,
        rootManager = null,
        chainStates = CVE_METAS.associate { it.id to ChainState.Unsupported },
        chainNotes = emptyMap(),
        dedicatedMatches = DEDICATED_METAS.associate { it.apk to false },
    )

    fun probe(context: Context, suConfirmed: Boolean = false): DeviceProfile {
        val model = android.os.Build.MODEL ?: "未知机型"
        val kernel = readKernelVersion()
        val androidVer = android.os.Build.VERSION.RELEASE ?: "-"
        val spl = if (android.os.Build.VERSION.SDK_INT >= 23)
            android.os.Build.VERSION.SECURITY_PATCH ?: "" else ""

        val states = LinkedHashMap<String, ChainState>()
        val notes = LinkedHashMap<String, String>()
        for (meta in CVE_METAS) {
            val st = judge(meta, kernel, spl, context)
            states[meta.id] = st
            notes[meta.id] = noteFor(meta, st, kernel, spl)
        }

        // 管理器探测：扫描已装应用（静态清单 + 多特征动态识别）
        val managers = runCatching { ManagerDetector.detect(context) }.getOrDefault(emptyList())
        val primaryManager = managers.firstOrNull()

        // 提权痕迹检测：不依赖 su 授权 / Shizuku。
        // 之前 hasRoot 写死 false，导致「已提权但没授权」时仍显示「待提权」。
        // 必须传 context：查已装管理器要走 PackageManager，不能用 pm 命令。
        val rootEv = runCatching { RootEvidence.detect(context, suConfirmed) }.getOrNull()

        return DeviceProfile(
            model = model,
            kernel = kernel,
            arch = android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
            androidVersion = androidVer,
            securityPatch = spl,
            shizukuReady = runCatching { ShizukuExecutor.hasPermission() }.getOrDefault(false),
            managerInstalled = managers.isNotEmpty(),
            managerName = primaryManager?.label,
            hasRoot = rootEv?.isRooted ?: false,
            rootManager = primaryManager?.label,
            chainStates = states,
            chainNotes = notes,
            dedicatedMatches = probeDedicatedMatches(model),
            rootEvidence = rootEv,
        )
    }

    /**
     * 读完整内核字符串（如 6.12.69-android16-6-g586bfab1b9c5）。
     * 优先 /proc/version 的 "Linux version XXX"；其次 os.version；再次 osrelease。
     */
    private fun readKernelVersion(): String {
        // 1. /proc/version -> "Linux version <token>"
        runCatching {
            val txt = java.io.File("/proc/version").readText()
            Regex("""Linux version\s+(\S+)""").find(txt)?.let { return it.groupValues[1] }
            Regex("""(\d+\.\d+\.\d+\S*)""").find(txt)?.let { return it.value }
        }
        // 2. Java 系统属性 os.version（Android 上通常是完整内核串）
        runCatching {
            val osv = System.getProperty("os.version") ?: ""
            if (osv.isNotBlank()) return osv.trim()
        }
        // 3. /proc/sys/kernel/osrelease
        runCatching {
            val txt = java.io.File("/proc/sys/kernel/osrelease").readText()
            if (txt.isNotBlank()) return txt.trim()
        }
        return "unknown"
    }

    private fun ver(v: String): Triple<Int, Int, Int>? {
        val m = Regex("""^(\d+)\.(\d+)(?:\.(\d+))?""").find(v.trim()) ?: return null
        return Triple(
            m.groupValues[1].toIntOrNull() ?: return null,
            m.groupValues[2].toIntOrNull() ?: return null,
            m.groupValues.getOrNull(3)?.toIntOrNull() ?: 0
        )
    }

    private fun cmp(a: Triple<Int, Int, Int>, b: Triple<Int, Int, Int>): Int {
        if (a.first != b.first) return a.first - b.first
        if (a.second != b.second) return a.second - b.second
        return a.third - b.third
    }

    /** 内核是否落在 "6.12 / 6.6" 这类支持范围里（按 主.次 匹配） */
    private fun inRange(kernel: Triple<Int, Int, Int>, range: String): Boolean {
        // 支持 "6.12 / 6.6"、"5.15+" 两种写法
        if (range.endsWith("+")) {
            val min = ver(range.dropLast(1)) ?: return true
            return cmp(kernel, min) >= 0
        }
        val parts = range.split("/").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return true
        return parts.any { p ->
            val r = ver(p) ?: return@any false
            kernel.first == r.first && kernel.second == r.second
        }
    }

    /**
     * 判定漏洞状态：
     * 1) 内核 >= fixedInKernel            -> Fixed
     * 2) 安全补丁 >= fixedByPatch          -> Fixed
     * 3) 内核不在支持范围                  -> Unsupported
     * 4) 范围内 + 已适配                   -> Ready
     * 5) 范围内 + 未适配                   -> NotPorted
     */
    private fun judge(meta: CveMeta, kernelStr: String, spl: String, ctx: Context): ChainState {
        // 0. 链还没并入本工具 → 开发中（灰）。
        //    优先级最高：不能因为「内核版本对得上」就误报成可用/未适配，
        //    那样用户会以为自己设备有问题，实际是我们还没做完。
        if (meta.inDevelopment) return ChainState.InDevelopment

        val kv = ver(kernelStr)
        // 1. 内核版本修复
        if (meta.fixedInKernel != null && kv != null) {
            val fix = ver(meta.fixedInKernel)
            if (fix != null && cmp(kv, fix) >= 0) return ChainState.Fixed
        }
        // 2. 安全补丁修复
        if (!meta.fixedByPatch.isNullOrBlank() && spl.isNotBlank()) {
            // 只比 年-月-日
            val a = spl.take(10)
            val b = meta.fixedByPatch.take(10)
            if (a >= b) return ChainState.Fixed
        }
        // 3. 不在支持范围
        if (kv != null && !inRange(kv, meta.kernelRange)) {
            return ChainState.Unsupported
        }
        // 4/5. 范围内：按「是否有本机内核的精确偏移表」判断是否真正可用。
        // 表现在由 KernelTableStore 管理（files/chains/<CVE>/<platform>/），
        // 不再用旧的 ProfileManager（assets/chains/<chain>/profiles/）——
        // 那是迁移前的路径，导致表明明存在却一直显示「未适配」。
        //
        // 平台标识：标准安卓设备一律 gki（不分天玑/骁龙），
        // 这里查的是通用链，所以固定用 PLATFORM_GENERIC。
        val exact = runCatching {
            com.Harris.DSH.Arbiter.chainrunner.KernelTableStore
                .findExact(
                    ctx, meta.id,
                    com.Harris.DSH.Arbiter.chainrunner.ChainCatalog.PLATFORM_GENERIC,
                    kernelStr,
                )
        }.getOrNull()
        if (exact != null) return ChainState.Ready
        return ChainState.NotPorted
    }

    private fun noteFor(meta: CveMeta, st: ChainState, kernel: String, spl: String): String =
        when (st) {
            ChainState.Fixed -> buildString {
                append("本机已修复")
                meta.fixedInKernel?.let { append("：内核 $it 起") }
                meta.fixedByPatch?.let { append("：$it 安全补丁起") }
                if (spl.isNotBlank()) append("（当前 $spl）")
            }
            ChainState.Unsupported -> "内核 ${kernel} 不在该漏洞支持范围（${meta.kernelRange}）"
            ChainState.Ready -> "已适配本机（$kernel），推荐使用"
            ChainState.NotPorted -> "内核 $kernel 在支持范围内可用，尚未适配本工具"
            ChainState.InDevelopment -> "该链尚未并入本工具，正在开发中"
        }

    /** 专用机型匹配（占位：按机型名近似命中，接入后细化） */
    private fun probeDedicatedMatches(model: String): Map<String, Boolean> {
        return DEDICATED_METAS.associate { it.apk to false }
    }
}
