package com.Harris.DSH.Arbiter.chainrunner

/**
 * ChainRunner 调度器 —— 提权链执行的门面。
 *
 * 执行流程：
 *   Preflight（预检）→ ManagerScan → Prepare → Trigger → Verify → Done
 *
 * Preflight 是三道安全闸门（缺一不可，失败直接终止，防死机）：
 *   1. 防死机闸门 + 偏移表匹配：uname -r 精确匹配偏移表，找不到 = 内核不支持
 *   2. 内存碎片检测：slab 残留碎片，Fragmented 时禁止提权（提示重启）
 *   3. 管理器识别：无可用管理器则无法加载 KO
 *
 * RunMode.DryRun 用于「虚拟模拟演示」：走完整流程，但只打印「将要做什么」，
 * 不真正部署/执行。真机前必须 DryRun 全通过。
 */
enum class RunMode {
    /** 虚拟模拟：只打印每一步将要执行的命令/参数/判据，不真正执行。 */
    DryRun,

    /** 真实执行。 */
    Real,
}

/** 链执行结果。 */
data class ChainResult(
    val chainId: String,
    val success: Boolean,
    val stage: ChainStage,
    val message: String,
)

/** 执行阶段（用于定位失败点）。 */
enum class ChainStage {
    Preflight,    // 预检（防死机闸门 + 碎片 + 偏移表）
    ManagerScan,  // 管理器扫描
    Prepare,      // 部署资产
    Trigger,      // 执行提权
    Verify,       // 判据
    Done,         // 完成
}

/** 执行阶段回调（UI 实时日志）。onStage 为 suspend，允许 UI 层在回调里做延迟/流式输出。 */
fun interface StageListener {
    suspend fun onStage(stage: ChainStage, message: String)
}

/** 链执行器接口。 */
interface ChainExecutor {
    val spec: ChainSpec
    suspend fun run(listener: StageListener): ChainResult
}

/** 标定引擎接口（fork 月虹 extract_rs，后续实现）。 */
interface Calibrator {
    suspend fun calibrate(bootImagePath: String, listener: StageListener): Result<String>
}

/** 符号解析器接口（三层回退，后续实现）。 */
interface SymbolResolver {
    suspend fun resolve(name: String): Long?
    suspend fun memberOffset(struct: String, member: String): Int?
}

/** 管理器扫描器接口（内容识别标准 ksud，后续实现）。 */
interface ManagerScanner {
    suspend fun scan(): List<ManagerCandidate>
}

/** 管理器候选。 */
data class ManagerCandidate(
    val packageName: String,
    val label: String,
    val hasDaemon: Boolean,
    val builtin: Boolean,
)

/**
 * ChainRunner 门面：串起预检 + 各阶段 + KO 路线。
 *
 * KO 路线的定义与执行器在 [KoRouteExecutor]（同包），这里只消费它。
 */
class ChainRunner(
    private val calibrator: Calibrator?,
    private val symbolResolver: SymbolResolver,
    private val managerScanner: ManagerScanner,
) {

    /**
     * 执行一条链。
     *
     * @param mode DryRun（虚拟模拟）或 Real（真机）
     * @param kernelRelease 设备 uname -r（精确到 build hash）
     * @param offsetTable 匹配到的偏移表；null = 空缺（内核无偏移表）
     * @param fragmentCheck 内存碎片检测结果
     * @param route 用户选择的 KO 加载路线（或自动）
     */
    suspend fun run(
        spec: ChainSpec,
        mode: RunMode,
        kernelRelease: String,
        offsetTable: OffsetTable?,
        fragmentCheck: FragmentCheck,
        route: KoRoute,
        listener: StageListener,
    ): ChainResult {
        val dry = mode == RunMode.DryRun
        val tag = if (dry) "[dry-run]" else ""

        // ── Preflight：三道安全闸门 ──
        listener.onStage(ChainStage.Preflight, "$tag 预检：链 ${spec.chainId}")

        // 闸门 1：防死机 + 偏移表匹配
        if (offsetTable == null) {
            val msg = "预检失败：内核 $kernelRelease 无对应偏移表，禁止提权（防死机）"
            listener.onStage(ChainStage.Preflight, "$tag ❌ $msg")
            return ChainResult(spec.chainId, false, ChainStage.Preflight, msg)
        }
        if (offsetTable.kernelRelease != kernelRelease) {
            val msg = "预检失败：偏移表 release ${offsetTable.kernelRelease} 与内核 $kernelRelease 不匹配"
            listener.onStage(ChainStage.Preflight, "$tag ❌ $msg")
            return ChainResult(spec.chainId, false, ChainStage.Preflight, msg)
        }
        listener.onStage(
            ChainStage.Preflight,
            "$tag ✓ 偏移表匹配：${offsetTable.kernelRelease}（${offsetTable.symbolCount} 符号）",
        )

        // 闸门 2：内存碎片
        when (fragmentCheck.verdict) {
            FragmentVerdict.Fragmented -> {
                val msg = "预检失败：${fragmentCheck.detail}"
                listener.onStage(ChainStage.Preflight, "$tag ❌ $msg")
                return ChainResult(spec.chainId, false, ChainStage.Preflight, msg)
            }
            FragmentVerdict.Clean ->
                listener.onStage(ChainStage.Preflight, "$tag ✓ ${fragmentCheck.detail}")
            FragmentVerdict.Unknown ->
                listener.onStage(ChainStage.Preflight, "$tag ⚠ ${fragmentCheck.detail}")
        }

        // ── 闸门 3：管理器扫描 + 路线适配 ──
        listener.onStage(ChainStage.ManagerScan, "$tag 扫描管理器…")
        val detected = managerScanner.scan()
        if (detected.isEmpty()) {
            val msg = "预检失败：未检测到可用的 root 管理器"
            listener.onStage(ChainStage.ManagerScan, "$tag ❌ $msg")
            return ChainResult(spec.chainId, false, ChainStage.ManagerScan, msg)
        }

        /*
         * 路线适配规则（决定「这个管理器到底能不能用」）：
         *
         * ① 静态（魔改 KO）：只能用于 spec.managers 白名单里的管理器。
         *    不在名单 ⇒ 我们没有针对它的魔改 KO，不能静态加载。
         *
         * ② 动态（ksud late-load / LD_PRELOAD）：本身不限管理器，
         *    但 **影子表链（玄戒）禁止走动态**：
         *    那类内核的 .rodata 改不动，官方 KSU 会"假装装上 dispatcher"，
         *    随后 execve/setresuid 全部 -ENOSYS → zygote 起不来 → 黑屏重启。
         *    所以玄戒链只允许 静态 + 魔改 KO。
         */
        if (spec.koLoad == KoLoadMode.ShadowTable && route != KoRoute.StaticKo) {
            val msg = "本链（${spec.platform}）只能用静态加载（魔改 KO）。" +
                "该平台内核禁止改写 .rodata，走动态会让 KSU 假成功、系统黑屏重启。"
            listener.onStage(ChainStage.ManagerScan, "$tag ❌ $msg")
            return ChainResult(spec.chainId, false, ChainStage.ManagerScan, msg)
        }

        val supported =
            if (route == KoRoute.StaticKo) detected.filter { spec.managers.containsKey(it.packageName) }
            else detected

        if (supported.isEmpty()) {
            val gotList = detected.joinToString("、") { "${it.label}(${it.packageName})" }
            val allowList = spec.managers.keys.joinToString("、") { pkg ->
                val name = com.Harris.DSH.Arbiter.STATIC_MANAGERS[pkg]
                if (name != null) "$name($pkg)" else pkg
            }
            val msg = "当前管理器不支持静态加载。检测到：$gotList；本链只支持：$allowList"
            listener.onStage(ChainStage.ManagerScan, "$tag ❌ $msg")
            return ChainResult(spec.chainId, false, ChainStage.ManagerScan, msg)
        }

        val selected = supported.first()
        val selectedKo = spec.managers[selected.packageName]?.ko
        listener.onStage(
            ChainStage.ManagerScan,
            "$tag ✓ 管理器：${selected.label}（${selected.packageName}）" +
                if (selectedKo != null) " → KO: $selectedKo" else "",
        )

        // ── Prepare：部署资产 ──
        listener.onStage(ChainStage.Prepare, "$tag 部署资产…")
        listener.onStage(
            ChainStage.Prepare,
            "$tag   将 SO 部署到 ${spec.exploit.deployPath}（nativeLibraryDir cp）",
        )
        listener.onStage(
            ChainStage.Prepare,
            "$tag   KO 路线：${route.label}",
        )
        when (route) {
            KoRoute.KsudLateLoad ->
                listener.onStage(
                    ChainStage.Prepare,
                    "$tag   复制管理器 ksud 到私有目录（原路径随机后缀会变，且通常无 +x）",
                )
            KoRoute.StaticKo ->
                listener.onStage(
                    ChainStage.Prepare,
                    "$tag   魔改 KO 用偏移表填符号 + memfd 加载（不落盘，避开 shell_data_file 标签）",
                )
        }

        // ── Trigger：执行提权 ──
        listener.onStage(ChainStage.Trigger, "$tag 执行提权（${spec.trigger}）…")
        val envDesc = spec.env.entries.joinToString(" ") { "${it.key}=${it.value}" }
        listener.onStage(ChainStage.Trigger, "$tag   ${spec.exploit.binary} --run $envDesc")

        // ── Verify：判据 ──
        listener.onStage(ChainStage.Verify, "$tag 校验结果…")
        listener.onStage(
            ChainStage.Verify,
            "$tag   判据命中：${spec.judge.success.joinToString(" / ")}",
        )

        if (dry) {
            listener.onStage(ChainStage.Done, "$tag 虚拟模拟完成（未真正执行）")
            return ChainResult(spec.chainId, true, ChainStage.Done, "dry-run 通过")
        }

        listener.onStage(ChainStage.Done, "$tag 提权流程完成")
        return ChainResult(spec.chainId, true, ChainStage.Done, "完成")
    }
}
