package com.Harris.DSH.Arbiter

import java.io.File

/**
 * 一个可交互的 shell 会话（PTY 的轻量替代）。
 *
 * 说明：当前用 [ProcessBuilder] 的 stdin/stdout（pipe），不是真正的 TTY。
 * 对 `ls`/`cat`/`pm`/`settings`/`logcat` 这类命令完全够用；
 * 对 `vi`/`top` 这类检测 TTY 的交互程序会有差异（后续可换真 PTY）。
 *
 * 三个模式：
 *  - SH   → `sh`（应用自身权限）
 *  - ROOT → `su`（管理器授权后 uid 0）
 *  - ADB  → 走 Shizuku/Stellar（当前是"一次性命令"降级，见 TerminalTab）
 */
class ShellPtySession(
    private val command: List<String>,
    private val workDir: File? = null,
    private val onOutput: (ByteArray) -> Unit,
    private val onExit: (Int) -> Unit = {},
) {
    @Volatile private var process: Process? = null
    @Volatile private var reader: Thread? = null
    @Volatile private var closed = false

    val isAlive: Boolean get() = process?.isAlive == true

    fun start() {
        if (process != null) return
        val pb = ProcessBuilder(command).redirectErrorStream(true)
        if (workDir != null) pb.directory(workDir)
        // 确保是一个"看起来像终端"的环境
        pb.environment()["TERM"] = "xterm-256color"
        pb.environment()["LANG"] = "C.UTF-8"

        val p = pb.start()
        process = p

        reader = Thread {
            val buf = ByteArray(8 * 1024)
            try {
                while (!closed) {
                    val n = p.inputStream.read(buf)
                    if (n <= 0) break
                    onOutput(buf.copyOf(n))
                }
            } catch (_: Exception) {
                // 进程被关闭
            } finally {
                val code = runCatching { p.waitFor() }.getOrDefault(-1)
                if (!closed) onExit(code)
            }
        }.also {
            it.isDaemon = true
            it.name = "arbiter-pty"
            it.start()
        }
    }

    /** 键盘输入写进进程 stdin */
    fun write(data: ByteArray) {
        val p = process ?: return
        try {
            p.outputStream.write(data)
            p.outputStream.flush()
        } catch (_: Exception) {
            // 进程已退出
        }
    }

    /** 手动结束会话 */
    fun close() {
        closed = true
        runCatching { process?.destroy() }
        reader?.interrupt()
        process = null
        reader = null
    }
}
