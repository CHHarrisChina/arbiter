package com.Harris.DSH.Arbiter

import android.app.Service
import android.content.Intent
import android.os.IBinder
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * 以 Shizuku 的 shell 身份（uid 2000）运行的用户服务。
 *
 * 应用通过 AIDL 调到这里，这里再 fork `sh -c`，
 * 于是命令真正跑在 ADB shell 权限下。
 *
 * 除了单次 [exec]，还支持 [startStream] 持久会话，
 * 供交互式终端使用（ADB 模式）。
 */
class ShellUserService : Service() {

    override fun onBind(intent: Intent?): IBinder = binder

    // 流式会话状态
    @Volatile private var streamProcess: Process? = null
    @Volatile private var streamReader: Thread? = null
    @Volatile private var streamCallback: IShellCallback? = null
    @Volatile private var streamStopped = false

    private val binder = object : IShellService.Stub() {
        override fun exec(cmd: String): String = runCommand(cmd)

        override fun getUid(): Int = android.os.Process.myUid()

        override fun startStream(callback: IShellCallback) {
            stopStreamInternal()
            streamCallback = callback
            streamStopped = false

            val p = try {
                ProcessBuilder("sh")
                    .redirectErrorStream(true)
                    .apply {
                        environment()["TERM"] = "xterm-256color"
                        // 让 sh 知道是一个终端会话
                        environment()["PS1"] = "\\u# "
                    }
                    .start()
            } catch (e: Exception) {
                runCatching { callback.onOutput("启动会话失败: ${e.message}\r\n".toByteArray()) }
                runCatching { callback.onExit(-1) }
                return
            }

            streamProcess = p

            streamReader = Thread {
                val buf = ByteArray(8 * 1024)
                try {
                    while (!streamStopped) {
                        val n = p.inputStream.read(buf)
                        if (n <= 0) break
                        runCatching { callback.onOutput(buf.copyOf(n)) }
                    }
                } catch (_: Exception) {
                    // 会话关闭
                } finally {
                    val code = runCatching { p.waitFor() }.getOrDefault(-1)
                    if (!streamStopped) runCatching { callback.onExit(code) }
                }
            }.also {
                it.isDaemon = true
                it.name = "arbiter-user-stream"
                it.start()
            }
        }

        override fun writeStdin(data: ByteArray?) {
            val p = streamProcess ?: return
            if (data == null || data.isEmpty()) return
            try {
                p.outputStream.write(data)
                p.outputStream.flush()
            } catch (_: Exception) {
                // 进程已退出
            }
        }

        override fun isStreamAlive(): Boolean = streamProcess?.isAlive == true

        override fun stopStream() {
            stopStreamInternal()
        }
    }

    private fun stopStreamInternal() {
        streamStopped = true
        runCatching { streamProcess?.destroy() }
        streamReader?.interrupt()
        streamProcess = null
        streamReader = null
        streamCallback = null
    }

    override fun onDestroy() {
        stopStreamInternal()
        super.onDestroy()
    }

    private fun runCommand(cmd: String): String {
        return try {
            val p = ProcessBuilder("sh", "-c", cmd)
                .redirectErrorStream(true)
                .start()
            val out = BufferedReader(InputStreamReader(p.inputStream)).use { it.readText() }
            if (!p.waitFor(20, TimeUnit.SECONDS)) {
                runCatching { p.destroy() }
                return out.ifBlank { "[超时]" }
            }
            out.trim().ifBlank { "(无输出)" }
        } catch (e: Exception) {
            "执行失败: ${e.message}"
        }
    }
}
