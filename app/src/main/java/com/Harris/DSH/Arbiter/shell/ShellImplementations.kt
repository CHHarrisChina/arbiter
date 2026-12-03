package com.Harris.DSH.Arbiter.shell

import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream

/**
 * Stellar：真 PTY。
 *
 * 唯一一家提供 `newPtyProcess` 的，底层是真终端设备，
 * `vim` / `top` / `less` 这类检测 TTY 的程序也能正常工作。
 */
object StellarShell : PrivilegedShell {

    override val label = "Stellar PTY"

    override fun isAvailable(): Boolean = runCatching {
        roro.stellar.Stellar.pingBinder() && roro.stellar.Stellar.checkSelfPermission()
    }.getOrDefault(false)

    override fun open(cmd: List<String>): PrivilegedShell.Handle? = runCatching {
        val pty = roro.stellar.Stellar.newPtyProcess(cmd.toTypedArray(), null, null)
        val fd = pty.ptyFd ?: return null
        val fdObj = fd.fileDescriptor

        // PTY 的读写都走同一个 fd：读是子进程输出，写是用户输入
        PrivilegedShell.Handle(
            input = FileInputStream(fdObj),
            output = FileOutputStream(fdObj),
            onExit = { pty.waitFor() },
            close = {
                runCatching { pty.destroy() }
                runCatching { fd.close() }
            },
            resize = { cols, rows -> runCatching { pty.resize(cols, rows) } },
        )
    }.getOrNull()
}

/**
 * Shevery：Process 流（不是 PTY）。
 *
 * `SheveryPrivilege.newProcess()` 返回一个 `Process`，有独立的 stdin/stdout，
 * 足够跑日常命令，但没有终端尺寸概念。
 */
object SheveryShell : PrivilegedShell {

    override val label = "Shevery"

    override fun isAvailable(): Boolean = runCatching {
        com.hamondev.shevery.api.SheveryPrivilege.pingBinder()
    }.getOrDefault(false) && runCatching {
        // 有 shell 能力即视为可用（权限细节交给实际 open 时报错）
        com.hamondev.shevery.api.SheveryPrivilege.requireService() != null
    }.getOrDefault(false)

    override fun open(cmd: List<String>): PrivilegedShell.Handle? = runCatching {
        val p = com.hamondev.shevery.api.SheveryPrivilege
            .newProcess(cmd.toTypedArray(), null, null) ?: return null
        PrivilegedShell.Handle(
            input = p.inputStream,
            output = p.outputStream,
            onExit = { p.waitFor() },
            close = { runCatching { p.destroy() } },
        )
    }.getOrNull()
}

/**
 * Shizuku（含兼容存根）：走 UserService 的推送式流，用管道桥成 InputStream。
 *
 * 这条链路最长：binder → bindUserService → 独立进程的 Service → 里面再起 sh。
 * 任何一环不完整（比如 Shevery 的存根不支持 bindUserService）都会失败。
 */
object ShizukuShell : PrivilegedShell {

    override val label = "Shizuku"

    override fun isAvailable(): Boolean = runCatching {
        com.Harris.DSH.Arbiter.ShizukuExecutor.isBinderOnline() &&
            com.Harris.DSH.Arbiter.ShizukuExecutor.hasPermission()
    }.getOrDefault(false)

    override fun open(cmd: List<String>): PrivilegedShell.Handle? = runCatching {
        // 管道桥：UserService 的 onOutput 回调写进 pipeOut，终端从 pipeIn 读
        val pipeOut = PipedOutputStream()
        val pipeIn = PipedInputStream(pipeOut, 64 * 1024)

        val started = com.Harris.DSH.Arbiter.ShizukuExecutor.startStream(
            sink = { bytes -> runCatching { pipeOut.write(bytes) } },
            onExit = { code ->
                runCatching { pipeOut.close() }
                _exitCode = code
            },
        )
        if (!started) return null

        // 如果传了自定义命令，先发过去
        val launch = cmd.joinToString(" ")
        if (launch != "sh") {
            com.Harris.DSH.Arbiter.ShizukuExecutor
                .writeStream((launch + "\n").toByteArray())
        }

        PrivilegedShell.Handle(
            input = pipeIn,
            output = object : OutputStream() {
                override fun write(b: Int) {
                    com.Harris.DSH.Arbiter.ShizukuExecutor.writeStream(byteArrayOf(b.toByte()))
                }

                override fun write(b: ByteArray, off: Int, len: Int) {
                    com.Harris.DSH.Arbiter.ShizukuExecutor
                        .writeStream(b.copyOfRange(off, off + len))
                }
            },
            onExit = { _exitCode },
            close = {
                runCatching { com.Harris.DSH.Arbiter.ShizukuExecutor.stopStream() }
                runCatching { pipeOut.close() }
                runCatching { pipeIn.close() }
            },
        )
    }.getOrNull()

    @Volatile
    private var _exitCode: Int = -1
}
