package com.Harris.DSH.Arbiter.shell

import java.io.InputStream
import java.io.OutputStream

/**
 * 统一的「特权 shell」抽象 —— 不管哪家无线调试软件，都给出同一个句柄。
 *
 * ## 为什么需要这层
 *
 * 四家软件的「怎么开一个 shell」完全不同：
 *
 * | 软件 | 开进程的方式 | 能不能交互 |
 * |---|---|---|
 * | **Stellar** | `Stellar.newPtyProcess()` | ✅ 真 PTY |
 * | **Shevery** | `SheveryPrivilege.newProcess()` | ✅ Process 流 |
 * | **Shizuku** | `bindUserService` + 自己在 Service 里起 sh | ✅（但 Shevery 存根不支持） |
 * | **Dhizuku** | 无 | ❌ 设备所有者模式，没有 shell |
 *
 * 上层不该关心这些差异，所以抽成 [PrivilegedShell]：
 * 调用方只说「给我一个能跑的 sh」，具体走哪条由 [ShellRouter] 决定。
 */
interface PrivilegedShell {

    /** 展示用名字（如 "Stellar PTY"），终端启动时提示用户走的哪条路。 */
    val label: String

    /** 当前是否可以立刻使用（binder 在线 + 已授权）。 */
    fun isAvailable(): Boolean

    /**
     * 起一个交互进程。
     *
     * @param cmd 命令与参数，如 `listOf("sh")`
     * @return 句柄；不可用时返回 null
     */
    fun open(cmd: List<String>): Handle?

    /**
     * 一个可读写的进程句柄。
     *
     * 读和写分开是有意的：终端要同时做两件事——
     * 一个线程持续读输出推给屏幕，用户输入时写 stdin。
     */
    class Handle(
        /** 子进程的输出（终端要读它）。 */
        val input: InputStream,
        /** 子进程的输入（终端要写它）。 */
        val output: OutputStream,
        /**
         * 阻塞等待进程结束并返回退出码。
         *
         * 由读线程在 [input] 读到 EOF 之后调用（此时进程已退出或即将退出）。
         * 推送式实现（Shizuku）在这里等它自己的退出回调。
         */
        val awaitExit: () -> Int,
        /** 主动结束进程。 */
        val close: () -> Unit,
        /** 调整终端尺寸（PTY 专用；非 PTY 实现为空操作）。 */
        val resize: (cols: Int, rows: Int) -> Unit = { _, _ -> },
    )
}

/**
 * 按可用性自动选择：[StellarShell] → [SheveryShell] → [ShizukuShell]。
 *
 * 优先级不是随意定的：
 *  - Stellar 有真 PTY，`vim`/`top` 这类检测终端的程序也能正常跑
 *  - Shevery 的 Process 流够日常命令，但没有窗口尺寸概念
 *  - Shizuku 要走 UserService 绑定，链路最长、失败点最多
 */
object ShellRouter {

    /** 探测顺序（同时作为 UI 上「可用来源」的展示顺序）。 */
    private val candidates: List<PrivilegedShell>
        get() = listOf(StellarShell, SheveryShell, ShizukuShell)

    /**
     * 探测结果缓存。
     *
     * `isAvailable()` 要跨进程 ping binder，而模式按钮的可用性是 Compose 每帧重算的，
     * 不缓存会导致界面卡顿（每次重组 3 次 binder 往返）。
     */
    private const val CACHE_MS = 800L
    @Volatile private var cachedAt = 0L
    @Volatile private var cached: List<PrivilegedShell> = emptyList()

    @Volatile private var ctxRef: android.content.Context? = null

    fun init(ctx: android.content.Context) {
        if (ctxRef == null) ctxRef = ctx.applicationContext
    }

    /**
     * 包是否还装着。
     *
     * Shevery 是 Shizuku 的存根，会把「别的应用的无线调试激活」视同成自己的进程 ——
     * 结果是 **APK 卸载之后 binder 依然活着**，可执行性也还在。
     * 若不加这道检查，界面会一直显示「Shevery 就绪」，而用户其实只想用 Shizuku。
     *
     * 注意必须逐个 getPackageInfo 查询：Android 11+ 的包可见性限制会让
     * getInstalledPackages() 拿不到未在 <queries> 声明的包。
     */
    private fun installed(sh: PrivilegedShell): Boolean {
        val ctx = ctxRef ?: return true
        val pkgs = when {
            sh.label.contains("Stellar", true) ->
                listOf("roro.stellar.yuehong", "roro.stellar")
            sh.label.contains("Shevery", true) -> listOf("com.hamondev.shevery")
            sh.label.contains("Shizuku", true) -> listOf("moe.shizuku.privileged.api")
            else -> return true
        }
        return pkgs.any { p ->
            runCatching {
                ctx.packageManager.getPackageInfo(p, 0)
                true
            }.getOrElse { e ->
                e !is android.content.pm.PackageManager.NameNotFoundException
            }
        }
    }

    /** 当前可用的 shell（按优先级）。 */
    fun available(): List<PrivilegedShell> {
        val now = System.currentTimeMillis()
        if (now - cachedAt < CACHE_MS) return cached
        // 排除「包已卸载但 binder 仍存活」的存根（Shevery 有这特性，会谎报就绪）。
        // Shizuku 的 newProcess 通道已打通，不再依赖存根兜底。
        val fresh = candidates.filter {
            runCatching { installed(it) && it.isAvailable() }.getOrDefault(false)
        }
        cached = fresh
        cachedAt = now
        return fresh
    }

    /** 有没有任一家可用（ADB 模式按钮亮不亮就看它）。 */
    fun hasAny(): Boolean = available().isNotEmpty()

    /** 选中的那一个，没有则 null。 */
    fun pick(): PrivilegedShell? = available().firstOrNull()

    /** 授权状态变了（用户刚点了授权）之后强制重探。 */
    fun invalidate() {
        cachedAt = 0L
    }

    /** 一次探测的完整结果，供 UI 展示「为什么某某不可用」。 */
    data class Probe(
        val chosen: PrivilegedShell?,
        val available: List<String>,
        val unavailable: List<Pair<String, String>>,
    )

    /**
     * 一次探测的完整结果，供 UI 展示「现在走的是谁 / 别人为什么不行」。
     *
     * 复用 [available] 的缓存结果，不再额外 ping —— 界面上每次重组都调它，
     * 3 家各自一次 binder 往返会把 UI 拖卡。
     */
    fun probe(): Probe {
        val ok = available()
        val bad = candidates.filter { it !in ok }.map { it.label to reason(it) }
        return Probe(ok.firstOrNull(), ok.map { it.label }, bad)
    }

    private fun reason(s: PrivilegedShell): String = when (s) {
        StellarShell -> "Stellar 不可用：未安装、未授权，或服务已失效（可在 Stellar 内重启无线调试）"
        SheveryShell -> "Shevery 不可用：未安装、未授权，或服务已失效（可在 Shevery 内重启无线调试）"
        ShizukuShell -> "未授权 Shizuku（或其兼容存根不支持 UserService）"
        else -> "不可用"
    }
}
