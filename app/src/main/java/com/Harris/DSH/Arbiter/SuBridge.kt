package com.Harris.DSH.Arbiter

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * root 授权桥。
 *
 * 两条路径：
 * 1. [hasSuBinary] —— 只检查 su 二进制是否存在，**不执行**，所以不会触发管理器授权弹窗（用于启动时判断"有没有可能拿到 root"）。
 * 2. [requestRoot] —— 主动执行 `su -c id`，会触发 KernelSU / SukiSU / Magisk / Shevery / Stellar 的授权弹窗。
 *    用户点「开始提权 / 请求 root」时才调用。
 */
object SuBridge {

    /** 常见 su 路径 */
    private val SU_PATHS = listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/system/sbin/su",
        "/vendor/bin/su",
        "/su/bin/su",
    )

    /** su 二进制是否存在（不执行，不弹窗） */
    fun hasSuBinary(): Boolean =
        SU_PATHS.any { runCatching { File(it).exists() }.getOrDefault(false) } ||
            runCatching {
                // 再用 PATH 查一次
                val p = Runtime.getRuntime().exec(arrayOf("sh", "-c", "command -v su"))
                p.waitFor(2, TimeUnit.SECONDS)
                p.inputStream.bufferedReader().readText().trim().isNotEmpty()
            }.getOrDefault(false)

    data class RootResult(
        val granted: Boolean = false,
        val denied: Boolean = false,
        val uid: Int = -1,
        val output: String = "",
        val error: String? = null,
    )

    /**
     * 主动请求 root（会弹授权框）。默认等 20 秒，超时视为未授权。
     */
    fun requestRoot(timeoutMs: Long = 20_000): RootResult {
        return try {
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
            val done = p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!done) {
                runCatching { p.destroy() }
                return RootResult(denied = true, error = "等待授权超时")
            }
            val out = p.inputStream.bufferedReader().readText().trim()
            val err = p.errorStream.bufferedReader().readText().trim()
            val granted = out.contains("uid=0")
            val uid = Regex("""uid=(\d+)""").find(out)?.groupValues?.get(1)?.toIntOrNull() ?: -1
            RootResult(
                granted = granted,
                denied = !granted,
                uid = uid,
                output = out,
                error = if (granted) null else (err.ifBlank { "未获得 root" })
            )
        } catch (e: Exception) {
            RootResult(error = e.message ?: "su 不可用")
        }
    }

    /** 执行一条 root 命令（已授权的前提下） */
    fun execRoot(cmd: String, timeoutMs: Long = 20_000): String {
        return try {
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
            val done = p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!done) {
                runCatching { p.destroy() }
                return "超时"
            }
            val out = p.inputStream.bufferedReader().readText()
            val err = p.errorStream.bufferedReader().readText()
            listOf(out, err).filter { it.isNotBlank() }.joinToString("\n").trim()
        } catch (e: Exception) {
            "执行失败: ${e.message}"
        }
    }
}
