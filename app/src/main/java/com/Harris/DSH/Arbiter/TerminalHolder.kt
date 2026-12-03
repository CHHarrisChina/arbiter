package com.Harris.DSH.Arbiter

import com.Harris.DSH.Arbiter.shell.LocalShell
import com.Harris.DSH.Arbiter.shell.PrivilegedShell
import com.Harris.DSH.Arbiter.shell.ShellRouter
import org.connectbot.terminal.TerminalEmulator
import org.connectbot.terminal.TerminalEmulatorFactory

/**
 * 全局终端持有者。
 *
 * 两个目的：
 *  1. 切换导航页时不要重建 terminal emulator（`TerminalEmulatorFactory.create`
 *     首次会加载 JNI `libvterm`，每次重建有明显卡顿）
 *  2. **会话本身也不重建** —— 用户在设置页转一圈回来，shell 还是原来那个，
 *     历史输出和当前目录都还在
 *
 * ## 三种模式只有一条代码路径
 *
 * 以前 SH/ROOT 走 [ShellPtySession]、ADB 走 `ShizukuExecutor`，两套读写逻辑各写一遍，
 * 结果 ADB 那条对 Shevery 必然失败（Shevery 的 Shizuku 存根不支持 `bindUserService`）。
 *
 * 现在全部收敛成 [PrivilegedShell.Handle]：
 *
 * | 模式 | 后端 |
 * |---|---|
 * | SH | [LocalShell] `sh -i`（应用自身 uid） |
 * | ROOT | [LocalShell] `su`（管理器授权后 uid 0） |
 * | ADB | [ShellRouter.pick] → Stellar PTY / Shevery / Shizuku |
 *
 * 于是「不论哪家无线调试软件」这一条自然成立：谁能用就用谁。
 */
object TerminalHolder {

    @Volatile private var emulator: TerminalEmulator? = null

    @Volatile private var handle: PrivilegedShell.Handle? = null
    @Volatile private var reader: Thread? = null
    @Volatile private var mode: TerminalMode? = null
    @Volatile private var outputSink: ((ByteArray) -> Unit)? = null
    @Volatile private var alive = false

    /** 当前会话实际走的后端名（"Stellar PTY" / "Shevery" / "本地 sh" …），供 UI 显示。 */
    @Volatile var providerLabel: String = ""
        private set

    /**
     * 一次启动尝试的结果。
     *
     * 带 [reason] 是因为「ADB 会话启动失败」这句老提示毫无用处：
     * 用户不知道是没装、没授权、还是装了但不支持。现在直接说清哪家为什么不行。
     */
    data class StartResult(
        val ok: Boolean,
        val provider: String,
        val reason: String?,
        /** true = 沿用了上一个没死的会话（没有真的重新启动） */
        val reused: Boolean = false,
    )

    /** JNI 预热（在 Application/MainActivity 启动时后台调用） */
    fun warmUp() {
        runCatching { System.loadLibrary("jni_cb_term") }
    }

    /** 取（或首次创建）emulator */
    fun ensureEmulator(): TerminalEmulator? {
        emulator?.let { return it }
        synchronized(this) {
            emulator?.let { return it }
            val e = runCatching {
                TerminalEmulatorFactory.create(
                    initialRows = 40,
                    initialCols = 100,
                    onKeyboardInput = { bytes -> write(bytes) },
                    onBell = {},
                    onResize = {},
                )
            }.getOrNull()
            emulator = e
            return e
        }
    }

    /**
     * 切换会话。同一模式且会话还活着时不会重建（只更新输出回调）。
     *
     * @param sink 子进程输出该往哪送（通常是 `emulator.writeInput`）
     */
    @Synchronized
    fun switchSession(
        targetMode: TerminalMode,
        sink: (ByteArray) -> Unit,
    ): StartResult {
        outputSink = sink

        // 同模式且活着 → 只换 sink，保留现场
        if (mode == targetMode && alive && handle != null) {
            return StartResult(true, providerLabel, null, reused = true)
        }

        closeInternal()

        val opened: Pair<PrivilegedShell.Handle, String>? = when (targetMode) {
            TerminalMode.AppShell ->
                LocalShell.open(listOf("sh", "-i"))?.let { it to "本地 sh" }

            TerminalMode.Root ->
                LocalShell.open(listOf("su"))?.let { it to "su" }

            TerminalMode.AdbShell -> {
                val shell = ShellRouter.pick()
                if (shell == null) null
                else shell.open(listOf("sh", "-i"))?.let { it to shell.label }
            }
        }

        mode = targetMode

        if (opened == null) {
            providerLabel = ""
            return StartResult(false, "", failureReason(targetMode))
        }

        val (h, label) = opened
        handle = h
        providerLabel = label
        alive = true
        startReader(h)
        return StartResult(true, label, null)
    }

    /** 键盘输入：写进当前会话的 stdin */
    fun write(data: ByteArray) {
        val h = handle ?: return
        runCatching {
            h.output.write(data)
            h.output.flush()
        }
    }

    /** 终端尺寸变化（只有真 PTY 会真的生效） */
    fun resize(cols: Int, rows: Int) {
        runCatching { handle?.resize(cols, rows) }
    }

    /** 当前模式是否有活跃会话 */
    fun hasLiveSession(): Boolean = alive && handle != null

    fun currentMode(): TerminalMode? = mode

    /** 主动结束会话（退出终端页时可选调用） */
    @Synchronized
    fun shutdownSession() {
        closeInternal()
        mode = null
        providerLabel = ""
    }

    /** App 彻底退出时清理 */
    @Synchronized
    fun releaseAll() {
        closeInternal()
        mode = null
        providerLabel = ""
        runCatching { emulator?.close() }
        emulator = null
    }

    /* ---------------- 内部 ---------------- */

    /**
     * 读线程：把子进程输出持续推给屏幕，读到 EOF 说明进程结束了。
     *
     * 退出码必须在 EOF **之后**取，否则会阻塞在进程还活着的时候。
     */
    private fun startReader(h: PrivilegedShell.Handle) {
        reader = Thread {
            val buf = ByteArray(8 * 1024)
            // 本地 sh 用 `sh -i` 启动以拿到提示符，但管道不是 tty，
            // mksh 会固定吐两条警告。它们不是错误，只是启动噪声，
            // 直接给用户看会以为终端坏了 —— 只在前几个 chunk 里过滤掉。
            var filterBudget = 6
            try {
                while (alive) {
                    val n = h.input.read(buf)
                    if (n <= 0) break
                    var chunk = buf.copyOf(n)
                    if (filterBudget > 0 && mode == TerminalMode.AppShell) {
                        filterBudget--
                        chunk = stripTtyNoise(chunk)
                    }
                    if (chunk.isEmpty()) continue
                    outputSink?.invoke(chunk)
                }
            } catch (_: Throwable) {
                // 会话被主动关闭，read 会抛 IOException，属正常
            } finally {
                if (alive) {
                    alive = false
                    val code = runCatching { h.awaitExit() }.getOrDefault(-1)
                    emit("\r\n\u001b[90m[会话结束: $code]\u001b[0m\r\n")
                }
            }
        }.also {
            it.isDaemon = true
            it.name = "arbiter-term-reader"
            it.start()
        }
    }

    /**
     * 回显用户输入的命令。
     *
     * Stellar 是真 PTY，shell 自己会回显；本地 sh 和 Shevery 都是 pipe，
     * 没有行规程就没有 echo，不回显的话屏幕上只有结果、看不到自己发了什么。
     */
    fun echoCommand(cmd: String) {
        if (providerLabel.contains("Stellar", ignoreCase = true)) return
        emit("\r\n\u001b[36m\$ $cmd\u001b[0m\r\n")
    }

    /** 去掉本地 shell 在无 tty 环境下的启动噪声。 */
    private fun stripTtyNoise(raw: ByteArray): ByteArray {
        var s = String(raw, Charsets.UTF_8)
        for (noise in TTY_NOISE) {
            s = s.replace("$noise\r\n", "").replace("$noise\n", "").replace(noise, "")
        }
        return s.toByteArray(Charsets.UTF_8)
    }

    private val TTY_NOISE = listOf(
        "sh: can't find tty fd: No such device or address",
        "sh: warning: won't have full job control",
    )

    private fun emit(text: String) {
        outputSink?.invoke(text.toByteArray())
    }

    /**
     * 关掉当前会话。
     *
     * 先把 [alive] 置 false 再 close：读线程的 finally 会看到 false 从而不打印
     * 「会话结束」，避免主动切换模式时屏幕上冒出一行误导信息。
     */
    private fun closeInternal() {
        alive = false
        val h = handle
        handle = null
        reader?.interrupt()
        reader = null
        runCatching { h?.close() }
    }

    /** 启动失败的准确原因 —— 不再用「检查 Shizuku / Stellar 是否授权」这种笼统说法。 */
    private fun failureReason(m: TerminalMode): String = when (m) {
        TerminalMode.AppShell -> "本地 sh 启动失败"

        TerminalMode.Root -> "su 启动失败（检查管理器是否已授权）"

        TerminalMode.AdbShell -> {
            val p = ShellRouter.probe()
            when {
                p.available.isEmpty() ->
                    p.unavailable.joinToString("；") { "${it.first}：${it.second}" }
                        .ifBlank { "未检测到任何无线调试通道" }

                else ->
                    "已检测到 ${p.available.joinToString(" / ")}，但无法启动 sh"
            }
        }
    }
}
