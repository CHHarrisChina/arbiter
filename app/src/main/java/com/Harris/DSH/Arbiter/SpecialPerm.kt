package com.Harris.DSH.Arbiter

import android.content.Context

/**
 * 特殊权限接口。
 *
 * 分两大类：
 *  - 无线调试（ADB shell，uid 2000）
 *  - Root（uid 0）
 *
 * 三种渠道：Shizuku / Shevery / Stellar，各自独立 API。
 * Root 还分「管理器直授」和「转接授权」两条路径。
 */
enum class PermCategory(val label: String) {
    WirelessDebug("无线调试"),
    Root("Root"),
}

/** 权限渠道（三种独立 API） */
enum class PermChannel(
    val label: String,
    val pkg: String?,
    val note: String,
) {
    Shizuku("Shizuku", "moe.shizuku.privileged.api", "标准 Shizuku API"),
    Shevery("Shevery", "com.hamondev.shevery", "Rust 自研 API，与 Shizuku 并存"),
    Stellar("Stellar", "roro.stellar.manager", "独立 API，uid 区分 Root/ADB"),
}

/** Root 的获取路径（覆盖主流方式） */
enum class RootPath(val label: String, val note: String) {
    /** 管理器直接授权 su */
    ManagerDirect("管理器直授", "KernelSU / SukiSU / Magisk / APatch 弹窗授权 su"),

    /** Sui：Magisk/Zygisk 模块，root 注入后提供 Shizuku API */
    Sui("Sui 转接", "Magisk/Zygisk 模块，root 注入后提供 Shizuku API"),

    /** Stellar 以 root 启动，uid=0 */
    StellarRoot("Stellar root 模式", "Stellar 以 root 启动，Stellar.uid = 0"),

    /** Shevery 以 root 启动，uid=0 */
    SheveryRoot("Shevery root 模式", "Shevery 以 root 启动，uid = 0"),

    /** 通过本工具的漏洞链提权 */
    ChainEscalation("漏洞链提权", "通过本工具漏洞链（98260 等）提权到 root"),
}

/** 一条权限状态 */
data class PermEntry(
    val category: PermCategory,
    val channel: PermChannel,
    val installed: Boolean,
    val granted: Boolean,
    /** 附加说明（版本 / uid / 未安装原因等） */
    val detail: String,
)

/** Root 路径状态 */
data class RootEntry(
    val path: RootPath,
    val available: Boolean,
    val granted: Boolean,
    val detail: String,
)

/** 特殊权限整体状态 */
data class SpecialPermState(
    val wireless: List<PermEntry>,
    val root: List<RootEntry>,
    /** 本工具漏洞链提权是否已成功（由调用方传入） */
    val chainEscalated: Boolean = false,
) {
    val installedChannels: Int get() = wireless.count { it.installed }
    val grantedChannels: Int get() = wireless.count { it.granted }
}

object PermProbe {

    /** 启动占位 */
    fun empty(): SpecialPermState = SpecialPermState(
        wireless = PermChannel.entries.map {
            PermEntry(PermCategory.WirelessDebug, it, false, false, "检测中…")
        },
        root = RootPath.entries.map {
            RootEntry(it, false, false, "检测中…")
        },
    )

    fun probe(ctx: Context): SpecialPermState {
        val wireless = PermChannel.entries.map { ch ->
            val installed = ch.pkg?.let { isInstalled(ctx, it) } ?: false
            val detail = when {
                !installed && ch == PermChannel.Shevery ->
                    "未安装（可与其他实现并存安装）"
                !installed -> "未安装"
                else -> "已安装"
            }
            // Shizuku 走真实 binder 检测；Shevery 新版本用自身 PRIVILEGED_API 权限，走原生检查
            val granted = when (ch) {
                PermChannel.Shizuku ->
                    runCatching { ShizukuExecutor.hasPermission() }.getOrDefault(false)
                PermChannel.Shevery ->
                    runCatching { SheveryExecutor.hasPermission(ctx) }.getOrDefault(false)
                else -> false
            }
            val realDetail = when {
                !installed -> detail
                ch == PermChannel.Shizuku ->
                    if (granted) "已授权 ${ShizukuExecutor.version()}" else "已安装，未授权"
                ch == PermChannel.Shevery ->
                    if (granted) "已授权（原生 API）" else "已安装，未授权"
                else -> detail
            }

            PermEntry(
                category = PermCategory.WirelessDebug,
                channel = ch,
                installed = installed,
                granted = granted,
                detail = realDetail,
            )
        }

        val suExists = SuBridge.hasSuBinary()
        val shizukuInstalled = wireless.any { it.channel == PermChannel.Shizuku && it.installed }
        val stellarInstalled = wireless.any { it.channel == PermChannel.Stellar && it.installed }
        val sheveryInstalled = wireless.any { it.channel == PermChannel.Shevery && it.installed }

        val root = listOf(
            RootEntry(
                path = RootPath.ManagerDirect,
                available = suExists,
                granted = false,
                detail = if (suExists) "su 可用，点提权请求授权" else "未检测到 su"
            ),
            RootEntry(
                path = RootPath.Sui,
                available = suExists && shizukuInstalled,
                granted = false,
                detail = "已 root 且 Shizuku 服务可用时生效"
            ),
            RootEntry(
                path = RootPath.StellarRoot,
                available = stellarInstalled,
                granted = false,
                detail = if (stellarInstalled) "Stellar 已安装，root 启动后 uid=0" else "Stellar 未安装"
            ),
            RootEntry(
                path = RootPath.SheveryRoot,
                available = sheveryInstalled,
                granted = false,
                detail = if (sheveryInstalled) "Shevery 已安装，root 启动后 uid=0" else "Shevery 未安装"
            ),
            RootEntry(
                path = RootPath.ChainEscalation,
                available = true,
                granted = false,
                detail = "本工具漏洞链提权（98260 已适配）"
            ),
        )

        return SpecialPermState(wireless, root)
    }

    private fun isInstalled(ctx: Context, pkg: String): Boolean = try {
        ctx.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (_: Exception) {
        false
    }
}
