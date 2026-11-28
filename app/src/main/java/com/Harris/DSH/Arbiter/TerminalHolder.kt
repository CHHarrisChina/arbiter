package com.Harris.DSH.Arbiter

import org.connectbot.terminal.TerminalEmulator
import org.connectbot.terminal.TerminalEmulatorFactory

/**
 * 全局终端持有者。
 *
 * 目的：切换导航页时不要重建 terminal emulator。
 * [TerminalEmulatorFactory.create] 首次调用会加载 JNI（libvterm），
 * 每次切页重建会有明显卡顿。
 */
object TerminalHolder {

    @Volatile private var emulator: TerminalEmulator? = null
    @Volatile private var session: ShellPtySession? = null
    @Volatile private var mode: TerminalMode? = null
    @Volatile private var outputSink: ((ByteArray) -> Unit)? = null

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
     * 切换会话。同一模式重复调用不会重建（切换页面时不重启 shell）。
     */
    @Synchronized
    fun switchSession(
        targetMode: TerminalMode,
        sink: (ByteArray) -> Unit,
    ) {
        outputSink = sink
        val alive = when (mode) {
            TerminalMode.AppShell, TerminalMode.Root -> session?.isAlive == true
            TerminalMode.AdbShell -> ShizukuExecutor.isStreamAlive()
            null -> false
        }
        // 同一模式且会话还活着 → 只更新输出回调，不重建
        if (mode == targetMode && alive) return

        session?.close()
        session = null
        ShizukuExecutor.stopStream()
        mode = targetMode

        when (targetMode) {
            TerminalMode.AppShell, TerminalMode.Root -> {
                val cmd = listOf(if (targetMode == TerminalMode.AppShell) "sh" else "su")
                session = ShellPtySession(
                    command = cmd,
                    onOutput = { bytes -> outputSink?.invoke(bytes) },
                ).also { it.start() }
            }

            TerminalMode.AdbShell -> {
                ShizukuExecutor.startStream(
                    sink = { bytes -> outputSink?.invoke(bytes) },
                    onExit = { code ->
                        outputSink?.invoke("\r\n[ADB 会话结束: $code]\r\n".toByteArray())
                    },
                )
            }
        }
    }

    /** 键盘输入：按当前模式路由到对应后端 */
    fun write(data: ByteArray) {
        when (mode) {
            TerminalMode.AppShell, TerminalMode.Root -> session?.write(data)
            TerminalMode.AdbShell -> ShizukuExecutor.writeStream(data)
            null -> {}
        }
    }

    /** 当前模式是否有活跃会话 */
    fun hasLiveSession(): Boolean = session?.isAlive == true || ShizukuExecutor.isStreamAlive()

    fun currentMode(): TerminalMode? = mode

    /** 主动结束会话（退出终端页时可选调用） */
    @Synchronized
    fun shutdownSession() {
        session?.close()
        session = null
        ShizukuExecutor.stopStream()
        mode = null
    }

    /** App 彻底退出时清理 */
    @Synchronized
    fun releaseAll() {
        session?.close()
        session = null
        ShizukuExecutor.stopStream()
        mode = null
        runCatching { emulator?.close() }
        emulator = null
    }
}
