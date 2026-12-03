package com.Harris.DSH.Arbiter.shell

/**
 * 本地进程 —— 不经过任何无线调试软件。
 *
 * 两条用途：
 *  - **SH**：`sh`，应用自身 uid，能读自己的私有目录
 *  - **ROOT**：`su`，管理器授权后 uid 0
 *
 * 为什么也要包成 [PrivilegedShell.Handle]：
 * 终端只要一种「可读可写的进程」，本地和远程就不该有两条代码路径。
 * 之前 [com.Harris.DSH.Arbiter.TerminalHolder] 里 SH/ROOT 走 ShellPtySession、
 * ADB 走 ShizukuExecutor，两套读写逻辑各写一遍，ADB 那条还写错了。
 */
object LocalShell {

    /**
     * 起一个本地交互进程。
     *
     * `redirectErrorStream(true)` 是必须的：交互式 shell 把报错打到自己 stderr，
     * 不合并的话终端屏幕上永远看不到「command not found」这类信息。
     */
    fun open(cmd: List<String>): PrivilegedShell.Handle? = runCatching {
        val pb = ProcessBuilder(cmd).redirectErrorStream(true)
        val env = pb.environment()
        env["TERM"] = "xterm-256color"
        env["LANG"] = "C.UTF-8"
        env["CLICOLOR"] = "1"

        val p = pb.start()

        PrivilegedShell.Handle(
            input = p.inputStream,
            output = p.outputStream,
            awaitExit = { runCatching { p.waitFor() }.getOrDefault(-1) },
            close = {
                runCatching { p.destroy() }
                // destroy 只发 TERM，守护型进程会无视它
                runCatching { if (p.isAlive) p.destroyForcibly() }
            },
        )
    }.getOrNull()
}
