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
        if (!com.hamondev.shevery.api.SheveryPrivilege.pingBinder()) return false
        // 区分两件事：
        //   isGranted() 返回 false  → 确实未授权，尊重它；
        //   isGranted() 抛异常      → 多半是 15.x 改了/删了这个方法，
        //                            不能因此把整家筛掉，交给 open() 去验证。
        runCatching { com.hamondev.shevery.api.SheveryPrivilege.isGranted() }
            .getOrDefault(true)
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
        // 走 Shizuku.newProcess（private 方法，必须 getDeclaredMethod + setAccessible）。
        // 不用 UserService：实测 Shizuku Next 上 bindUserService 提交后回调永不触发，
        // :user_service 进程从头到尾没被拉起过。
        val c = Class.forName("rikka.shizuku.Shizuku")
        val m = c.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        )
        m.isAccessible = true
        val proc = m.invoke(null, cmd.toTypedArray(), null, null) as? Process
            ?: return null

        PrivilegedShell.Handle(
            input = proc.inputStream,
            output = proc.outputStream,
            awaitExit = { runCatching { proc.waitFor() }.getOrDefault(-1) },
            close = {
                runCatching { proc.destroy() }
                runCatching { if (proc.isAlive) proc.destroyForcibly() }
            },
        )
    }.getOrNull()
}
