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

/* ---------------- Shevery 原生 API 适配 ---------------- */

/**
 * Shevery（`com.hamondev.shevery`）从 14.x 起移除了 legacy 的
 * `moe.shizuku.manager.permission.API_V23`，改为自有的运行时权限
 * `com.hamondev.shevery.permission.PRIVILEGED_API`。
 *
 * binder 仍通过兼容的 Shizuku ContentProvider authority 发放，所以命令执行
 * 复用 [ShizukuExecutor] 的 UserService 通道；这里只负责「安装检测 + 权限检查 +
 * 运行时授权」这层差异。
 */
object SheveryExecutor {
    const val PACKAGE = "com.hamondev.shevery"
    const val PERMISSION = "com.hamondev.shevery.permission.PRIVILEGED_API"

    fun isInstalled(ctx: android.content.Context?): Boolean {
        if (ctx == null) return false
        return runCatching {
            ctx.packageManager.getPackageInfo(PACKAGE, 0)
            true
        }.getOrDefault(false)
    }

    fun hasPermission(ctx: android.content.Context?): Boolean {
        if (ctx == null) return false
        return runCatching {
            ctx.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }
}

/**
 * Shevery 的一次性执行器。
 *
 * 走官方 `execFast`：单次 Parcel 交易、有界输出、带退出码，
 * **不需要绑定 UserService**（Shevery 的 Shizuku 存根不实现 `bindUserService`）。
 */
object SheveryShellExecutor : ShellExecutor {
    override val kind = ShellKind.AdbShell

    @Volatile private var dumped = false
    @Volatile private var connected = false
    @Volatile private var ctxRef: android.content.Context? = null

    fun init(ctx: android.content.Context) {
        if (ctxRef == null) ctxRef = ctx.applicationContext
    }

    /** Shevery 需要先 connectFast 建立连接，否则 execFast 会返回空结果。 */
    private fun ensureConnected() {
        if (connected) return
        val ctx = ctxRef ?: return
        runCatching {
            com.hamondev.shevery.api.SheveryPrivilege.connectFast(ctx)
            connected = true
            android.util.Log.i("ArbiterShell", "shevery connectFast 成功")
        }.onFailure {
            android.util.Log.e("ArbiterShell", "shevery connectFast 失败: ${it.message}")
        }
    }

    /** 一次性把 Shevery 的可用 API 打出来，便于按真实签名适配。 */
    private fun dumpApiOnce() {
        if (dumped) return
        dumped = true
        runCatching {
            val c = Class.forName("com.hamondev.shevery.api.SheveryPrivilege")
            val names = c.methods.filter { it.declaringClass == c }
                .map { m -> "${m.name}(${m.parameterTypes.joinToString(",") { it.simpleName }})" }
                .sorted()
            android.util.Log.i("ArbiterShell", "Shevery API: $names")
        }.onFailure {
            android.util.Log.e("ArbiterShell", "Shevery API 反射失败: ${it.message}")
        }
    }

    override fun exec(cmd: String, timeoutMs: Long): String = try {
        dumpApiOnce()
        ensureConnected()
        val res = com.hamondev.shevery.api.SheveryPrivilege
            .execFast(arrayOf("sh", "-c", cmd), null, null, timeoutMs)
        android.util.Log.i(
            "ArbiterShell",
            "shevery execFast timedOut=${res.timedOut} out=${res.outputText.take(120)}"
        )
        if (res.timedOut) "[超时]"
        else res.outputText.trim().ifBlank { "(无输出)" }
    } catch (e: Throwable) {
        android.util.Log.e("ArbiterShell", "shevery 异常: ${e.javaClass.simpleName}:${e.message}", e)
        "Shevery 执行失败: ${e.message}"
    }
}

/* ---------------- 统一执行入口：走会话流，不走一次性 API ---------------- */

/**
 * 用「会话流」执行一条一次性命令。
 *
 * 为什么不复用 [TerminalModes.executorFor] 那套一次性执行器：
 *  - `SheveryShellExecutor` 走 `execFast`，实测返回空串（binder 在线、已授权，
 *    但拿不到任何输出）
 *  - `ShizukuExecutor` 走 `bindUserService`，实测回调永不触发
 *     （`:user_service` 进程从头到尾没被拉起过）
 *
 * 而三家的 `open()` 会话流都是能跑通的 —— 提权和终端一直走这条。
 * 所以检测 / CPU 负载这类"要跑一条命令拿结果"的场景，统一走这里。
 */
object SessionExec {

    private const val MARK = "__ARB_DONE__"

    /**
     * @return 命令输出（已去掉命令回显与结束标记）；拿不到会话时返回 null
     */
    fun run(cmd: String, timeoutMs: Long = 4000): String? {
        val sh = com.Harris.DSH.Arbiter.shell.ShellRouter.pick()
        if (sh == null) {
            android.util.Log.w("ArbiterShell", "SessionExec 无可选通道")
            return null
        }
        val h = runCatching { sh.open(listOf("sh")) }.getOrNull()
        if (h == null) {
            android.util.Log.w("ArbiterShell", "SessionExec open 失败 channel=${sh.label}")
            return null
        }
        return try {
            h.output.write(("$cmd\n").toByteArray())
            h.output.write(("echo $MARK\n").toByteArray())
            h.output.flush()

            val sb = StringBuilder()
            val buf = ByteArray(8192)
            val deadline = android.os.SystemClock.elapsedRealtime() + timeoutMs
            var done = false
            while (android.os.SystemClock.elapsedRealtime() < deadline) {
                val avail = runCatching { h.input.available() }.getOrDefault(0)
                if (avail > 0) {
                    val n = runCatching { h.input.read(buf) }.getOrDefault(-1)
                    if (n > 0) {
                        sb.append(String(buf, 0, n, Charsets.UTF_8))
                        if (sb.contains(MARK)) { done = true; break }
                    }
                } else {
                    Thread.sleep(25)
                }
            }
            val raw = sb.toString()
            android.util.Log.i(
                "ArbiterShell",
                "SessionExec(${sh.label}) done=$done raw=${raw.take(160).replace("\n", "\\n")}"
            )
            if (!done) null
            else raw.substringBefore(MARK)
                // 去掉 PTY 回显：第一行通常是命令本身
                .lineSequence()
                .filterNot { it.contains(cmd.take(24)) && it.contains("echo") }
                .joinToString("\n")
                .trim()
                .ifBlank { "" }
        } catch (e: Throwable) {
            android.util.Log.e("ArbiterShell", "SessionExec 异常: ${e.message}", e)
            null
        } finally {
            runCatching { h.close() }
        }
    }
}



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
            android.util.Log.i(
                "ArbiterShell",
                "onServiceConnected name=$name binder=${binder != null}"
            )
            remote = IShellService.Stub.asInterface(binder)
            runCatching { bindLatch.countDown() }
        }

        override fun onServiceDisconnected(name: android.content.ComponentName?) {
            android.util.Log.w("ArbiterShell", "onServiceDisconnected name=$name")
            remote = null
        }

        // API 26+：绑定彻底失败时会走这里，之前完全没接，失败就像石沉大海
        override fun onBindingDied(name: android.content.ComponentName?) {
            android.util.Log.e("ArbiterShell", "onBindingDied name=$name")
            remote = null
            runCatching { bindLatch.countDown() }   // 让等待方立刻返回，不要干等
        }

        override fun onNullBinding(name: android.content.ComponentName?) {
            android.util.Log.e("ArbiterShell", "onNullBinding name=$name")
            remote = null
            runCatching { bindLatch.countDown() }
        }
    }

    /** 服务是否在线 */
    fun isBinderOnline(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    /**
     * 是否已授权（带 3 秒缓存）。
     *
     * 两条路径：
     *  - 原生 Shizuku：检查 legacy `API_V23` 权限；
     *  - Shevery：新版本已移除 API_V23，只声明 `PRIVILEGED_API`，binder 仍通过
     *    兼容 provider 发放，所以这里补上 Shevery 的权限检查。
     */
    fun hasPermission(): Boolean {
        val now = System.currentTimeMillis()
        cachedPerm?.let { if (now - cacheAt < CACHE_MS) return it }
        val r = try {
            if (!isBinderOnline()) false
            else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) true
            else SheveryExecutor.hasPermission(appContext)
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

    /**
     * 请求授权。
     *
     * Shevery 已安装时走原生运行时权限（`PRIVILEGED_API`），否则走 Shizuku 的
     * `RequestPermissionActivity`。
     */
    fun requestPermission(activity: android.app.Activity, requestCode: Int) {
        try {
            if (hasPermission()) return

            // ⚠️ 顺序很重要：不能先判 isBinderOnline()。
            // 未授权时 binder 本来就拿不到，先判会导致直接 return ——
            // 用户点了「ADB」没有任何反应，正是这个原因。
            if (SheveryExecutor.isInstalled(activity.applicationContext)) {
                activity.requestPermissions(arrayOf(SheveryExecutor.PERMISSION), requestCode)
                return
            }

            if (!isBinderOnline()) return
            Shizuku.requestPermission(requestCode)
        } catch (_: Throwable) {
        }
    }

    /** 绑定 user service（拿到 shell 执行能力） */
    fun bind(context: android.content.Context) {
        if (!hasPermission() || remote != null) return
        try {
            val args = Shizuku.UserServiceArgs(
                android.content.ComponentName(context.packageName, ShellUserService::class.java.name)
            )
                .daemon(false)
                // 必须和 manifest 的 android:process 后缀一致
                .processNameSuffix("user_service")
                // 官方示例是 BuildConfig.DEBUG；debug 版 APK 传 false 会让
                // Shizuku 用错误的 app_process 参数拉起服务，导致绑定无声失败
                .debuggable((context.applicationInfo.flags and
                    android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0)
                .version(1)
            userServiceArgs = args
            bindLatch = java.util.concurrent.CountDownLatch(1)   // 每次绑定新建
            android.util.Log.i(
                "ArbiterShell",
                "bindUserService 开始: pkg=${context.packageName} " +
                    "cls=${ShellUserService::class.java.name} ver=1"
            )
            Shizuku.bindUserService(args, connection)
            bound = true
            android.util.Log.i("ArbiterShell", "bindUserService 已提交，等待回调")
        } catch (e: Throwable) {
            // 原来这里是空 catch，异常全被吞掉，完全看不出为什么绑不上
            android.util.Log.e("ArbiterShell", "bindUserService 抛异常: ${e.message}", e)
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
    @Volatile private var bindingWorker: Thread? = null

    fun ensureBound(timeoutMs: Long = 1500): Boolean {
        if (remote != null) return true
        val perm = hasPermission()
        val ctx = appContext
        android.util.Log.i(
            "ArbiterShell",
            "ensureBound perm=$perm ctx=${ctx != null} worker=${bindingWorker?.isAlive}"
        )
        if (!perm) return false
        if (ctx == null) return false

        // 后台绑定：Shizuku 首次要 fork 进程 + 加载 dex，可能要好几秒。
        // 绝不能让 UI 陪着等 —— 这里只等很短时间，绑不上就先返回，
        // 后台线程继续等回调，成功之后下一次探测自然就用上了。
        val worker = bindingWorker
        if (worker == null || !worker.isAlive) {
            bindingWorker = Thread {
                // Shizuku 的 bindUserService 内部要注册 ServiceConnection，
                // 后台线程没有 Looper，回调可能根本不会派发 —— 放到主线程提交
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    android.util.Log.i("ArbiterShell", "主线程提交 bind()")
                    val r = runCatching { bind(ctx) }
                    android.util.Log.i(
                        "ArbiterShell",
                        "bind 提交结果 success=${r.isSuccess} " +
                            "err=${r.exceptionOrNull()?.message}"
                    )
                }
            }.apply { isDaemon = true; name = "arb-shizuku-bind"; start() }
        }

        return try {
            bindLatch.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) &&
                remote != null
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
        // 逐段打日志：ADB 会话失败时必须能定位到具体哪一步
        if (!isBinderOnline()) {
            android.util.Log.w("ArbiterShell", "startStream FAIL: binder 未在线（Shizuku 服务没运行）")
            return false
        }
        if (!hasPermission()) {
            android.util.Log.w("ArbiterShell", "startStream FAIL: 未授权（Shizuku 权限没给）")
            return false
        }
        if (remote == null) {
            android.util.Log.i("ArbiterShell", "startStream: remote 为空，尝试绑定 UserService…")
            val ok = ensureBound()
            android.util.Log.i("ArbiterShell", "startStream: ensureBound=$ok remote=${remote != null}")
            if (!ok && remote == null) {
                android.util.Log.w("ArbiterShell", "startStream FAIL: UserService 绑定失败")
                return false
            }
        }
        streamSink = sink
        streamExitSink = onExit
        return runCatching {
            val svc = remote ?: return false
            svc.startStream(streamCallback)
            // ⚠️ 不能立即检查 isStreamAlive：UserService 内部是 ProcessBuilder 起进程，
            // 绑定返回时进程往往还没活，立刻判断会误报「会话启动失败」。
            // 这里轮询等待最多 800ms，只要期间活过一次就算成功。
            var waited = 0L
            while (waited < 800) {
                if (runCatching { svc.isStreamAlive }.getOrDefault(false)) return true
                Thread.sleep(40)
                waited += 40
            }
            // 最后再问一次：即使没活，只要 startStream 没抛异常也算启动指令已下达
            val alive = runCatching { svc.isStreamAlive }.getOrDefault(false)
            android.util.Log.w("ArbiterShell", "startStream FAIL: 轮询 800ms 后仍未活 alive=$alive")
            alive
        }.getOrElse { e ->
            android.util.Log.e("ArbiterShell", "startStream 异常: ${e.message}", e)
            false
        }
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

    private fun viaNewProcess(cmd: String, timeoutMs: Long): String? = runCatching {
        val c = Class.forName("rikka.shizuku.Shizuku")
        // 关键：newProcess 是 private，getMethod 取不到，必须 getDeclaredMethod + setAccessible
        val m = c.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        )
        m.isAccessible = true
        val proc = m.invoke(null, arrayOf("sh", "-c", cmd), null, null) as? Process
            ?: return@runCatching null
        val out = runCatching {
            proc.inputStream.bufferedReader().readText()
        }.getOrElse { "" }
        runCatching { proc.destroy() }
        android.util.Log.i("ArbiterShell", "newProcess ok out=${out.take(80)}")
        out
    }.getOrNull()

    override fun exec(cmd: String, timeoutMs: Long): String {
        // 诊断：确认设备端的 API 能力，UserService 需要 version >= 11
        runCatching {
            android.util.Log.i(
                "ArbiterShell",
                "shizuku ver=${Shizuku.getVersion()} uid=${Shizuku.getUid()} " +
                    "perm=${Shizuku.checkSelfPermission()} preV11=${Shizuku.isPreV11()} " +
                    "binder=${isBinderOnline()}"
            )
        }
        if (!isBinderOnline()) return "Shizuku 服务未运行"
        if (!hasPermission()) return "Shizuku 未授权"
        if (remote == null) {
            // 优先 newProcess：它走 IShizukuService.newProcess，不经过 UserService，
            // 不受绑定失败影响（实测 UserService 绑定时回调永不触发）
            viaNewProcess(cmd, timeoutMs)?.let { return it.trim().ifBlank { "(无输出)" } }
        }
        if (remote == null && !ensureBound()) {
            viaNewProcess(cmd, timeoutMs)?.let { return it.trim().ifBlank { "(无输出)" } }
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
    /** 探测用的标记串：能原样回来才算这条通道真的能执行命令。 */
    private const val PROBE = "ARBOK_PROBE"

    @Volatile private var probedAt = 0L
    @Volatile private var probed: ShellExecutor? = null

    /** 最近一次探测通过的通道名（供终端 UI 显示"XX 就绪"用，避免谎报）。 */
    @Volatile private var probedName: String? = null
    fun probedChannelName(): String? = probedName

    /**
     * 一次性命令的执行器。
     *
     * **必须和终端走同一条通道**，否则会出现「终端里 `id` 是 uid=2000、
     * 提权流程却提示没授权」这种自相矛盾的状态。
     *
     * ⚠️ 不能只看 `isAvailable()`。它只验证「binder 在线 + 已授权」，
     * 但真机上完全可能出现「检查通过、execFast 返回空」的情况
     * （实测 Shizuku Next 环境下 Shevery 就是这样，导致 root 检测永远读到 (无输出)）。
     * 所以这里改成**发一条 echo 实测**，能原样拿回标记的通道才算可用，
     * 否则自动往下一个候选回退。结果缓存 6 秒，避免每帧都跨进程探测。
     */
    fun executorFor(mode: TerminalMode): ShellExecutor = when (mode) {
        TerminalMode.AppShell -> AppShellExecutor
        TerminalMode.AdbShell -> pickAdbExecutor()
        TerminalMode.Root -> RootExecutor
    }

    /** 按 Stellar → Shevery → Shizuku 顺序挑第一条**实测可用**的通道。 */
    private fun pickAdbExecutor(): ShellExecutor {
        val now = android.os.SystemClock.elapsedRealtime()
        probed?.let { if (now - probedAt < 6000L) return it }

        val candidates = listOf(
            StellarExecutor to runCatching {
                com.Harris.DSH.Arbiter.shell.StellarShell.isAvailable()
            }.getOrDefault(false),
            SheveryShellExecutor to runCatching {
                com.Harris.DSH.Arbiter.shell.SheveryShell.isAvailable()
            }.getOrDefault(false),
            ShizukuExecutor to runCatching {
                com.Harris.DSH.Arbiter.shell.ShizukuShell.isAvailable()
            }.getOrDefault(false),
        )

        for ((exec, declared) in candidates) {
            if (!declared) continue
            val name = exec.javaClass.simpleName
            val r = runCatching { exec.exec("echo $PROBE", 1800) }.getOrNull()
            if (r != null && r.contains(PROBE)) {
                android.util.Log.i("ArbiterRoot", "通道探测通过：$name")
                probed = exec
                probedAt = now
                probedName = name
                return exec
            }
            android.util.Log.i(
                "ArbiterRoot",
                "通道探测失败：$name -> ${r?.take(60)}"
            )
        }

        // 全都探测失败：仍返回 Shizuku 兜底（调用方会拿到错误串，evidence 里能看出来）
        android.util.Log.w("ArbiterRoot", "所有 uid=2000 通道探测均失败")
        probed = null
        probedAt = now
        probedName = null
        return ShizukuExecutor
    }

    /** 强制下次重新探测（通道状态可能刚变化，比如用户刚授权完）。 */
    fun invalidateProbe() {
        probed = null
        probedAt = 0L
    }

    fun isAvailable(mode: TerminalMode, rootGranted: Boolean): Boolean = when (mode) {
        TerminalMode.AppShell -> true
        // 任意一家无线调试软件只要给到 uid 2000 就算可用（Stellar / Shevery / Shizuku）
        TerminalMode.AdbShell -> com.Harris.DSH.Arbiter.shell.ShellRouter.hasAny()
        TerminalMode.Root -> rootGranted
    }

    fun unavailableReason(mode: TerminalMode, rootGranted: Boolean): String = when {
        isAvailable(mode, rootGranted) -> ""
        mode == TerminalMode.AdbShell -> "需要无线调试授权（Stellar / Shevery / Shizuku 任一家）"
        mode == TerminalMode.Root -> "需要 root 授权"
        else -> ""
    }
}
