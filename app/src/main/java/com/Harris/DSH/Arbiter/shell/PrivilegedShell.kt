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
        /** 进程结束时回调退出码。 */
        val onExit: (Int) -> Unit,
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

    /** 当前可用的 shell（按优先级）。 */
    fun available(): List<PrivilegedShell> = candidates.filter { runCatching { it.isAvailable() }.getOrDefault(false) }

    /** 选中的那一个，没有则 null。 */
    fun pick(): PrivilegedShell? = available().firstOrNull()

    /** 一次探测的完整结果，供 UI 展示「为什么某某不可用」。 */
    data class Probe(
        val chosen: PrivilegedShell?,
        val available: List<String>,
        val unavailable: List<Pair<String, String>>,
    )

    fun probe(): Probe {
        val ok = mutableListOf<String>()
        val bad = mutableListOf<Pair<String, String>>()
        for (s in candidates) {
            val a = runCatching { s.isAvailable() }.getOrDefault(false)
            if (a) ok += s.label else bad += s.label to reason(s)
        }
        return Probe(pick(), ok, bad)
    }

    private fun reason(s: PrivilegedShell): String = when (s) {
        StellarShell -> "未安装 Stellar 或未授权"
        SheveryShell -> "未安装 Shevery 或未授权"
        ShizukuShell -> "未授权 Shizuku（或其兼容存根不支持 UserService）"
        else -> "不可用"
    }
}
