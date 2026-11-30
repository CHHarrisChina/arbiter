package com.Harris.DSH.Arbiter.chainrunner

/**
 * ChainRunner 调度器骨架。
 *
 * 执行流程（对应 docs/chainrunner-design.md）：
 *   设备识别 → 链选择 → 标定 → 管理器扫描 → Prepare → Trigger → Verify
 *
 * 每个阶段是独立接口，可替换实现：
 *  - 标定层：fork uhidroot（KallsymsFinder + Btf）
 *  - 符号层：三层回退（kallsyms / BTF / 离线表）
 *  - 管理器层：扫 libksud + 内容扫描兜底
 *
 * 现成链原则：专用链（kirin/o1/o3）跳过标定，原样调度现成 SO/KO。
 */

/** 链执行结果。 */
data class ChainResult(
    val chainId: String,
    val success: Boolean,
    val stage: ChainStage,
    val message: String,
)

/** 执行阶段（用于定位失败点）。 */
enum class ChainStage {
    Detect,       // 设备识别
    Select,       // 链选择
    Calibrate,    // 标定
    ManagerScan,  // 管理器扫描
    Prepare,      // 部署
    Trigger,      // 执行
    Verify,       // 判据
    Done,         // 完成
}

/** 执行阶段回调（UI 实时日志）。 */
fun interface StageListener {
    fun onStage(stage: ChainStage, message: String)
}

/**
 * 链执行器：一条链的完整执行流程。
 */
interface ChainExecutor {
    val spec: ChainSpec

    suspend fun run(listener: StageListener): ChainResult
}

/**
 * 标定引擎接口（fork uhidroot）。
 *
 * 从 boot.img 动态算漏洞利用参数（profile.json）：
 *  - KallsymsFinder：还原符号表（链接地址）
 *  - Btf：结构体偏移
 *  - 反汇编：cred 分配点
 */
interface Calibrator {
    /** 从 boot.img 标定出 profile（JSON 字符串）。 */
    suspend fun calibrate(bootImagePath: String, listener: StageListener): Result<String>
}

/**
 * 符号解析器接口（三层回退）。
 *
 * 提权成功后（permissive 窗口）：
 *  1. /proc/kallsyms → 函数地址（kptr_restrict ≤ 1）
 *  2. /sys/kernel/btf/vmlinux → 结构体偏移 + 全局变量
 *  3. 离线符号表 → 兜底
 */
interface SymbolResolver {
    /** 解析单个符号的绝对地址。 */
    suspend fun resolve(name: String): Long?

    /** 解析结构体成员偏移。 */
    suspend fun memberOffset(struct: String, member: String): Int?
}

/**
 * 管理器扫描器接口（动态支持）。
 *
 * 扫 libksud.so / libapd.so（快路径）→ 内容扫描兜底（混淆 ksud）。
 */
interface ManagerScanner {
    /** 扫描出候选管理器，按优先级排序。 */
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
 * ChainRunner 门面：串起整个流程。
 */
class ChainRunner(
    private val calibrator: Calibrator?,
    private val symbolResolver: SymbolResolver,
    private val managerScanner: ManagerScanner,
) {
    suspend fun run(spec: ChainSpec, listener: StageListener): ChainResult {
        // 骨架：各阶段待实现
        listener.onStage(ChainStage.Detect, "识别设备…")
        // TODO: 设备识别 → deviceClass

        listener.onStage(ChainStage.Select, "选择链 ${spec.chainId}")
        // TODO: 校验 spec.deviceClass 与设备匹配

        if (spec.calibration.enabled) {
            listener.onStage(ChainStage.Calibrate, "标定内核…")
            // TODO: calibrator.calibrate(bootImagePath)
        }

        listener.onStage(ChainStage.ManagerScan, "扫描管理器…")
        // TODO: managerScanner.scan() → 选定管理器 → 确定 KO

        listener.onStage(ChainStage.Prepare, "部署资产…")
        // TODO: 部署 SO/KO 到 /data/local/tmp

        listener.onStage(ChainStage.Trigger, "执行提权…")
        // TODO: 执行 SO（环境变量 + 参数）

        listener.onStage(ChainStage.Verify, "校验结果…")
        // TODO: 判据匹配（KSU_LOAD_PASS）

        listener.onStage(ChainStage.Done, "完成")
        return ChainResult(spec.chainId, success = false, ChainStage.Done, "骨架未实现")
    }
}
