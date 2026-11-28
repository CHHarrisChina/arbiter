package com.Harris.DSH.Arbiter

import android.content.pm.PackageManager
import android.os.IBinder
import rikka.shizuku.Shizuku

/**
 * 权限级别。
 *
 * 终端提示符跟着这个走：
 *  - [AppShell] → `$`（应用自身权限，uid = 应用 uid）
 *  - [AdbShell] → `$`（ADB shell，uid 2000，通过 Shizuku / Shevery / Stellar）
 *  - [Root]     → `#`（uid 0）
 */
enum class ShellKind(val label: String) {
    AppShell("应用 shell"),
    AdbShell("ADB shell"),
    Root("Root"),
}

/**
 * 统一命令执行器。
 *
 * 三种权限来源实现同一个接口，终端只认这个接口，不关心背后是 Shizuku 还是 su。
 */
interface ShellExecutor {
    val kind: ShellKind

    /** 提示符：只有 Root 是 # */
    val prompt: String get() = if (kind == ShellKind.Root) "#" else "$"

    /** 执行一条命令，返回合并后的输出 */
    fun exec(cmd: String, timeoutMs: Long = 20_000): String
}

/* ---------------- 实现 1：应用自身 shell ---------------- */

object AppShellExecutor : ShellExecutor {
    override val kind = ShellKind.AppShell

    override fun exec(cmd: String, timeoutMs: Long): String = try {
        val p = Runtime.getRuntime().exec(arrayOf("sh", "-c", cmd))
        val done = p.waitFor(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
        if (!done) {
            runCatching { p.destroy() }
            "[超时]"
        } else {
            val out = p.inputStream.bufferedReader().readText()
            val err = p.errorStream.bufferedReader().readText()
            listOf(out, err).filter { it.isNotBlank() }.joinToString("\n").trim()
                .ifBlank { "(无输出)" }
        }
    } catch (e: Exception) {
        "执行失败: ${e.message}"
    }
}

/* ---------------- 实现 2：Root（su） ---------------- */

object RootExecutor : ShellExecutor {
    override val kind = ShellKind.Root

    override fun exec(cmd: String, timeoutMs: Long): String =
        SuBridge.execRoot(cmd, timeoutMs).ifBlank { "(无输出)" }
}

/* ---------------- 实现 3：Shizuku / Shevery / Stellar（ADB shell） ---------------- */

/**
 * 通过 Shizuku binder 执行命令（uid 2000）。
 *
 * Shevery / Stellar 只要开了 Shizuku 兼容存根，走的都是这条路径；
 * 它们自己的原生 API 后续再补实现，接口不变。
 */
object ShizukuExecutor : ShellExecutor {
    override val kind = ShellKind.AdbShell

    private var remote: IShellService? = null
    private var bound = false
    private var userServiceArgs: Shizuku.UserServiceArgs? = null

    // 检测结果缓存：binder 跨进程调用很贵，3 秒内复用
    private var cachedPerm: Boolean? = null
    private var cachedVersion: String? = null
    private var cacheAt = 0L
    private const val CACHE_MS = 3000L

    // 应用 Context（在 MainActivity 里初始化）
    private var appContext: android.content.Context? = null
    @Volatile private var bindLatch = java.util.concurrent.CountDownLatch(1)

    fun init(ctx: android.content.Context) {
        if (appContext == null) appContext = ctx.applicationContext
    }

    fun invalidateCache() {
        cachedPerm = null
        cachedVersion = null
        cacheAt = 0L
    }

    private val connection = object : android.content.ServiceConnection {
        override fun onServiceConnected(name: android.content.ComponentName?, binder: IBinder?) {
            remote = IShellService.Stub.asInterface(binder)
            runCatching { bindLatch.countDown() }
        }

        override fun onServiceDisconnected(name: android.content.ComponentName?) {
            remote = null
        }
    }

    /** 服务是否在线 */
    fun isBinderOnline(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    /** 是否已授权（带 3 秒缓存） */
    fun hasPermission(): Boolean {
        val now = System.currentTimeMillis()
        cachedPerm?.let { if (now - cacheAt < CACHE_MS) return it }
        val r = try {
            if (!isBinderOnline()) false
            else Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
        cachedPerm = r
        cacheAt = now
        return r
    }

    /** 服务版本（带缓存） */
    fun version(): String {
        cachedVersion?.let { return it }
        val r = try {
            if (isBinderOnline()) "v${Shizuku.getVersion()}" else "-"
        } catch (_: Throwable) {
            "-"
        }
        cachedVersion = r
        return r
    }

    /** 请求授权（需要 Activity 传入 requestCode） */
    fun requestPermission(requestCode: Int) {
        try {
            if (isBinderOnline() && !hasPermission()) {
                Shizuku.requestPermission(requestCode)
            }
        } catch (_: Throwable) {
        }
    }

    /** 绑定 user service（拿到 shell 执行能力） */
    fun bind(context: android.content.Context) {
        if (!hasPermission() || bound) return
        try {
            val args = Shizuku.UserServiceArgs(
                android.content.ComponentName(context.packageName, ShellUserService::class.java.name)
            )
                .daemon(false)
                .processNameSuffix("shell")
                .debuggable(false)
                .version(1)
            userServiceArgs = args
            bindLatch = java.util.concurrent.CountDownLatch(1)   // 每次绑定新建
            Shizuku.bindUserService(args, connection)
            bound = true
        } catch (_: Throwable) {
        }
    }

    /** 解除绑定 */
    fun unbind() {
        try {
            val args = userServiceArgs
            if (bound && args != null) Shizuku.unbindUserService(args, connection, true)
        } catch (_: Throwable) {
        } finally {
            remote = null
            bound = false
            userServiceArgs = null
        }
    }

    /** 确保已绑定（同步等最多 3 秒） */
    fun ensureBound(timeoutMs: Long = 3000): Boolean {
        if (remote != null) return true
        if (!hasPermission()) return false
        val ctx = appContext ?: return false
        if (!bound) {
            runCatching { bind(ctx) }
        }
        return try {
            bindLatch.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) && remote != null
        } catch (_: Exception) {
            remote != null
        }
    }

    /* ---------------- 流式会话（ADB 交互式终端） ---------------- */

    @Volatile private var streamSink: ((ByteArray) -> Unit)? = null
    @Volatile private var streamExitSink: ((Int) -> Unit)? = null

    private val streamCallback = object : com.Harris.DSH.Arbiter.IShellCallback.Stub() {
        override fun onOutput(data: ByteArray?) {
            data?.let { streamSink?.invoke(it) }
        }

        override fun onExit(code: Int) {
            streamExitSink?.invoke(code)
        }
    }

    /** 启动 ADB shell 持久会话 */
    fun startStream(
        sink: (ByteArray) -> Unit,
        onExit: (Int) -> Unit,
    ): Boolean {
        if (!isBinderOnline()) return false
        if (!hasPermission()) return false
        if (remote == null && !ensureBound()) return false
        streamSink = sink
        streamExitSink = onExit
        return runCatching {
            remote?.startStream(streamCallback)
            remote?.isStreamAlive == true
        }.getOrDefault(false)
    }

    /** 往 ADB 会话写数据 */
    fun writeStream(data: ByteArray) {
        runCatching { remote?.writeStdin(data) }
    }

    fun isStreamAlive(): Boolean =
        runCatching { remote?.isStreamAlive == true }.getOrDefault(false)

    fun stopStream() {
        runCatching { remote?.stopStream() }
        streamSink = null
        streamExitSink = null
    }

    override fun exec(cmd: String, timeoutMs: Long): String {
        if (!isBinderOnline()) return "Shizuku 服务未运行"
        if (!hasPermission()) return "Shizuku 未授权"
        if (remote == null && !ensureBound()) {
            return "Shizuku UserService 绑定超时（检查是否允许 Shizuku 启动服务）"
        }
        val svc = remote ?: return "Shizuku UserService 未连接"
        return try {
            svc.exec(cmd) ?: "(无输出)"
        } catch (e: Throwable) {
            "Shizuku 执行失败: ${e.message}"
        }
    }
}

/* ---------------- 实现 4：Stellar（独立 API，自带 PTY） ---------------- */

/**
 * Stellar 的 API 和 Shizuku 不同：
 *  - [Stellar.pingBinder] 服务在线
 *  - [Stellar.checkSelfPermission] 权限
 *  - [Stellar.newProcess] 直接拿一个远程进程
 *  - uid = 0 表示 Stellar 以 root 启动，2000 表示 ADB
 */
object StellarExecutor : ShellExecutor {
    override val kind = ShellKind.AdbShell

    private var cachedPerm: Boolean? = null
    private var cachedUid: Int = -1
    private var cacheAt = 0L
    private const val CACHE_MS = 3000L

    fun invalidateCache() {
        cachedPerm = null
        cachedUid = -1
        cacheAt = 0L
    }

    fun isBinderOnline(): Boolean = runCatching {
        roro.stellar.Stellar.pingBinder()
    }.getOrDefault(false)

    fun hasPermission(): Boolean {
        val now = System.currentTimeMillis()
        cachedPerm?.let { if (now - cacheAt < CACHE_MS) return it }
        val r = runCatching {
            if (!isBinderOnline()) false
            else roro.stellar.Stellar.checkSelfPermission()
        }.getOrDefault(false)
        cachedPerm = r
        cacheAt = now
        return r
    }

    /** Stellar 服务的 uid：0 = root，2000 = adb */
    fun serviceUid(): Int {
        if (cachedUid >= 0) return cachedUid
        val r = runCatching {
            if (isBinderOnline()) roro.stellar.Stellar.getService()?.uid ?: -1 else -1
        }.getOrDefault(-1)
        cachedUid = r
        return r
    }

    /** 当前渠道提供的权限级别 */
    fun shellKind(): ShellKind =
        if (hasPermission() && serviceUid() == 0) ShellKind.Root else ShellKind.AdbShell

    override fun exec(cmd: String, timeoutMs: Long): String {
        if (!isBinderOnline()) return "Stellar 服务未运行"
        if (!hasPermission()) return "Stellar 未授权"
        return try {
            val proc = roro.stellar.Stellar.newProcess(
                arrayOf("sh", "-c", cmd), null, null
            )
            val out = proc.inputStream.bufferedReader().readText()
            val err = proc.errorStream.bufferedReader().readText()
            proc.waitFor()
            listOf(out, err).filter { it.isNotBlank() }.joinToString("\n").trim()
                .ifBlank { "(无输出)" }
        } catch (e: Throwable) {
            "Stellar 执行失败: ${e.message}"
        }
    }
}

/* ---------------- 选择器 ---------------- */

/**
 * 按当前权限状态选执行器：
 * Root > ADB shell（Shizuku）> 应用 shell
 */
object ExecutorPicker {
    fun pick(rootGranted: Boolean): ShellExecutor = when {
        rootGranted -> RootExecutor
        ShizukuExecutor.hasPermission() -> ShizukuExecutor
        StellarExecutor.hasPermission() -> StellarExecutor
        else -> AppShellExecutor
    }

    fun currentKind(rootGranted: Boolean): ShellKind = pick(rootGranted).kind
}

/* ---------------- 终端模式 ---------------- */

/**
 * 终端的三种运行模式。
 *
 * 关键区别：
 *  - [AppShell]：应用自身 uid，执行不了 ADB 命令（pm/am/settings 全部 permission denied）
 *  - [AdbShell]：uid 2000，能执行 ADB 命令
 *  - [Root]：uid 0，全部权限
 */
enum class TerminalMode(
    val label: String,
    val desc: String,
) {
    AppShell("SH", "应用自身权限 · 无法执行 ADB 命令"),
    AdbShell("ADB", "uid 2000 · 可执行 pm / am / settings"),
    Root("ROOT", "uid 0 · 完整权限"),
}

object TerminalModes {
    fun executorFor(mode: TerminalMode): ShellExecutor = when (mode) {
        TerminalMode.AppShell -> AppShellExecutor
        TerminalMode.AdbShell -> ShizukuExecutor
        TerminalMode.Root -> RootExecutor
    }

    fun isAvailable(mode: TerminalMode, rootGranted: Boolean): Boolean = when (mode) {
        TerminalMode.AppShell -> true
        TerminalMode.AdbShell -> runCatching { ShizukuExecutor.hasPermission() }.getOrDefault(false)
        TerminalMode.Root -> rootGranted
    }

    fun unavailableReason(mode: TerminalMode, rootGranted: Boolean): String = when {
        isAvailable(mode, rootGranted) -> ""
        mode == TerminalMode.AdbShell -> "需要 Shizuku 授权"
        mode == TerminalMode.Root -> "需要 root 授权"
        else -> ""
    }
}
