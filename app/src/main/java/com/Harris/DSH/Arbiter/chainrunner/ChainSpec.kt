package com.Harris.DSH.Arbiter.chainrunner

/**
 * ChainRunner manifest 数据类。
 *
 * 对应 assets/chains/<cve>/<platform>/chain.json。
 * 一条链 = 一个 ChainSpec，描述「漏洞 × 平台 × 管理器」的完整参数。
 *
 * 设计依据见 docs/chainrunner-design.md 与 docs/chain-research.md。
 */

/** 设备分级（通用性的本质 = GKI 内核）。 */
enum class DeviceClass {
    /** 骁龙/天玑 + GKI，可通用（动态符号解析）。 */
    Generic,

    /** 华为海思，非 GKI，专用链。 */
    Kirin,

    /** 小米玄戒 O1（影子表）。 */
    XringO1,

    /** 小米玄戒 O3（bootstrap）。 */
    LhasaO3,
}

/** KO 加载方式（三平台技术线）。 */
enum class KoLoadMode {
    /** 6.12：ksu_patch_text 直改 sys_call_table，SO 填符号。 */
    DirectPatch,

    /** 6.18：kprobe invoke_syscall 建影子表。 */
    ShadowTable,

    /** O3：KSU bootstrap loader（BTF + struct load_info）。 */
    Bootstrap,
}

/** slide（KASLR 基址）泄露方式。 */
enum class SlideSource {
    /** 98260：rb_erase 受控写 sysctl_bootid，需 1-2 写死锚点。 */
    RbEraseControlledWrite,

    /** 98499：wacom OOB read 直接泄露 slide + heap base，天然不写死。 */
    OobRead,
}

/** 符号解析方式。 */
enum class SymResolution {
    /** 离线符号表（茶叶 ksu_symbols.inc / woshigenm ko-syms）。 */
    Static,

    /** 窗口期（UID0+permissive）动态读 kallsyms + BTF。 */
    Dynamic,
}

/** SO → KO 偏移传递方式。 */
enum class KoInject {
    /** 运行时把 link+slide 写回 KO 的 st_value（SHN_UNDEF → SHN_ABS）。 */
    SymbolPatch,

    /** insmod 参数（module_param）。 */
    ModuleParam,
}

/**
 * 漏洞触发所需的执行环境。
 *
 * 不同漏洞对 SELinux 域 / 设备节点 / 部署路径的要求不同：
 *  - AppShell：app 自身 shell（untrusted_app 域），旧链（43499/43284）可触发
 *  - AdbShell：Shizuku/Shevery 的 shell uid 2000（shell 域），新链（98260/99491）需要
 *
 * 后续加新漏洞时，必须明确声明它属于哪种环境。
 */
enum class ExecEnv {
    /** app 自身 shell，无需 Shizuku/Shevery 授权（旧链 43499 ghostlock / 43284 dirtyfrag）。 */
    AppShell,

    /** Shizuku/Shevery 的 shell uid 2000（新链 98260 timer UAF / 99491 wacom UAF）。 */
    AdbShell,
}

/** 标定配置（boot.img 标定引擎，fork uhidroot）。 */
data class CalibrationSpec(
    val enabled: Boolean,
    val profileTemplate: String?,
)

/** exploit 二进制配置。 */
data class ExploitSpec(
    val binary: String,
    val deployPath: String,
)

/** KO 配置。 */
data class KoSpec(
    val inject: KoInject,
    val symTable: String?,
)

/** 单个管理器的 KO 映射。 */
data class ManagerSpec(
    val ko: String,
    val version: String?,
)

/** 判据配置。 */
data class JudgeSpec(
    val success: List<String>,
    val fail: List<String> = emptyList(),
)

/**
 * 一条提权链的完整 manifest。
 */
data class ChainSpec(
    val format: Int,
    val chainId: String,
    val cve: String,
    val platform: String,
    val trigger: String,
    val deviceClass: DeviceClass,
    val koLoad: KoLoadMode,
    val slideSource: SlideSource,
    val symResolution: SymResolution,
    val execEnv: ExecEnv,
    val calibration: CalibrationSpec,
    val exploit: ExploitSpec,
    val ko: KoSpec,
    val managers: Map<String, ManagerSpec>,
    val env: Map<String, String>,
    val judge: JudgeSpec,
)
