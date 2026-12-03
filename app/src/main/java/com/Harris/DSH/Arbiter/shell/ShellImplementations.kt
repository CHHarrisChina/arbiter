package com.Harris.DSH.Arbiter.shell

import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Stellar：真 PTY。四家里唯一提供 `newPtyProcess` 的。
 *
 * 底层是真终端设备，所以 `vim` / `top` / `less` 这类检测 TTY 的程序也能正常跑，
 * 而且能响应窗口尺寸变化（[PrivilegedShell.Handle.resize]）。
 */
object StellarShell : PrivilegedShell {

    override val label = "Stellar PTY"

    override fun isAvailable(): Boolean = runCatching {
        roro.stellar.Stellar.pingBinder() && roro.stellar.Stellar.checkSelfPermission()
    }.getOrDefault(false)

    override fun open(cmd: List<String>): PrivilegedShell.Handle? = runCatching {
        val pty = roro.stellar.Stellar.newPtyProcess(cmd.toTypedArray(), null, null)
        // ptyFd 是非空返回：拿不到 PTY 主端时 API 直接抛异常，由外层 runCatching 兜住
        val fd = pty.ptyFd
        val fdObj = fd.fileDescriptor

        // PTY 主端读写是同一个 fd：读拿子进程输出，写当用户输入
        PrivilegedShell.Handle(
            input = FileInputStream(fdObj),
            output = FileOutputStream(fdObj),
            awaitExit = { runCatching { pty.waitFor() }.getOrDefault(-1) },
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
 * `SheveryPrivilege.newProcess()` 直接返回一个 `Process`，有独立的 stdin/stdout，
 * 跑日常命令完全够用，但没有终端尺寸概念，`vim` 这类会显示异常。
 */
object SheveryShell : PrivilegedShell {

    override val label = "Shevery"

    override fun isAvailable(): Boolean = runCatching {
        com.hamondev.shevery.api.SheveryPrivilege.pingBinder() &&
            com.hamondev.shevery.api.SheveryPrivilege.isGranted()
    }.getOrDefault(false)

    override fun open(cmd: List<String>): PrivilegedShell.Handle? = runCatching {
        val p = com.hamondev.shevery.api.SheveryPrivilege
            .newProcess(cmd.toTypedArray(), null, null)

        PrivilegedShell.Handle(
            input = p.inputStream,
            output = p.outputStream,
            awaitExit = { runCatching { p.waitFor() }.getOrDefault(-1) },
            close = {
                runCatching { p.destroy() }
                runCatching { if (p.isAlive) p.destroyForcibly() }
            },
        )
    }.getOrNull()
}

/**
 * Shizuku（含各家兼容存根）：走 UserService 的推送式流，用管道桥成 InputStream。
 *
 * 这条链路最长：binder → bindUserService → 独立进程里的 Service → 里面再起 sh。
 * 任何一环不完整都会失败 —— 典型如 Shevery 的存根：它响应 `pingBinder` /
 * `checkSelfPermission`，但**不实现 `bindUserService`**，所以这条路对它必然不通，
 * 应该改走 [SheveryShell]。
 */
object ShizukuShell : PrivilegedShell {

    override val label = "Shizuku"

    override fun isAvailable(): Boolean = runCatching {
        com.Harris.DSH.Arbiter.ShizukuExecutor.isBinderOnline() &&
            com.Harris.DSH.Arbiter.ShizukuExecutor.hasPermission()
    }.getOrDefault(false)

    override fun open(cmd: List<String>): PrivilegedShell.Handle? = runCatching {
        // 管道桥：UserService 的推送回调写进 pipeOut，终端从 pipeIn 顺序读
        val pipeOut = PipedOutputStream()
        val pipeIn = PipedInputStream(pipeOut, 64 * 1024)

        // 推送式没有「等进程退出」的概念，用闩锁等它自己的退出回调
        val exited = CountDownLatch(1)
        val exitCode = AtomicInteger(-1)

        val started = com.Harris.DSH.Arbiter.ShizukuExecutor.startStream(
            sink = { bytes -> runCatching { pipeOut.write(bytes) } },
            onExit = { code ->
                exitCode.set(code)
                runCatching { pipeOut.close() }
                exited.countDown()
            },
        )
        if (!started) return null

        // 传了自定义命令就先发过去（UserService 默认起的是裸 sh）
        val launch = cmd.joinToString(" ")
        if (launch.isNotBlank() && launch != "sh") {
            com.Harris.DSH.Arbiter.ShizukuExecutor.writeStream((launch + "\n").toByteArray())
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
            awaitExit = {
                // 最多等 3 秒：流断了但退出回调没来时不至于卡死读线程
                runCatching { exited.await(3, TimeUnit.SECONDS) }
                exitCode.get()
            },
            close = {
                runCatching { com.Harris.DSH.Arbiter.ShizukuExecutor.stopStream() }
                runCatching { pipeOut.close() }
                runCatching { pipeIn.close() }
            },
        )
    }.getOrNull()
}
