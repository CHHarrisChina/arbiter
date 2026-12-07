package com.Harris.DSH.Arbiter.chainrunner

import android.content.Context
import com.Harris.DSH.Arbiter.ShizukuExecutor
import java.io.File

/**
 * 一次完整的提权会话：部署 SO → 跑 SO → 等提权 → 在 root shell 里装 KO。
 *
 * ## 为什么必须是这个架构
 *
 * SO 要求运行在 **uid=2000 / u:r:shell:s0**（源码里 `STAGE8_ENV_GATE_PASS uid=2000`），
 * App 自己的 uid 是 `app_xxx`，直接 `Runtime.exec` 起不来。
 * Android 上拿 uid=2000 只有几条路：Shizuku / adb / 系统签名。
 * ⇒ **Shizuku 是硬依赖，不是可选项。**
 *
 * ## 关键交互点
 *
 * SO 提权成功后，child 会 `execl("/system/bin/sh","sh","-i")`，
 * 这个 sh 继承 SO 的 stdin/stdout。所以：
 *
 *  1. App 往持久 shell 写 `./prague-exploit --run`
 *  2. SO 跑完整链路，打印 `ROOT_CHILD_HOLD_PASS`（此时 child 已 uid=0）
 *  3. **App 再往同一个 stdin 写命令 → 由那个 uid=0 的 sh 执行**
 *
 * 这就是「在提权后的环境里装 KO」的机制，不需要另开通道。
 *
 * ## 偏移表怎么传
 *
 * 走环境变量 `ARB_OFFSETS_TEXT`（**传内容不传路径**）：
 *  - shell 域读不到 App 私有目录，落盘到 `/data/local/tmp` 又会写坏
 *  - 2.3 KB 文本放进 env 完全够（上限约 128 KB）
 *  - SO 自己会 `uname()` 校验表头 `# kernel_release:`，不接受外部传 release
 *
 * ## 失败判据（血泪教训）
 *
 * **绝不能只看退出码。** XEC 实测 `rc=0` 但什么都没发生。
 * 必须看：`/proc/modules` 里有没有模块 + `enforce` 是否被管理器改回 1。
 */
object ChainSession {

    /** SO 必须落在可执行目录；shell 域只有这里能执行。 */
    private const val DEPLOY_DIR = "/data/local/tmp"
    private const val SO_NAME = "arb-chain"

    /** 提权成功的标志（SO 打印这行时 child 已 uid=0 + permissive）。 */
    private const val MARK_ROOT = "ROOT_CHILD_HOLD_PASS"

    /** 链路各阶段判据。 */
    private const val MARK_SLIDE = "BOOTID_WRITE_PASS"
    private const val MARK_BRIDGE = "MISC_BRIDGE_RW_PASS"
    /**
     * KO 加载成功。
     *
     * 不能用 `KSU_LOAD_PASS`：App 层无条件设 `ARB_SKIP_KO=1`，
     * SO 只会打印 `KSU_LOAD_SKIP`，那条分支永远走不到。
     * 现在的真实信号来自 libarbkold 的 `KO_LOAD_PASS`。
     */
    private const val MARK_KO_OK = "KO_LOAD_PASS"

    /**
     * 部署 SO 到 /data/local/tmp。
     *
     * ⚠️ 该目录被用户实测证明「反复写会坏，只有恢复出厂能救」，
     * 所以**只在文件不存在或哈希不符时写一次**。
     */
    fun deploySo(ctx: Context, assetName: String, expectedSha256: String?): Result<String> = runCatching {
        val target = "$DEPLOY_DIR/$SO_NAME"
        val local = File(ctx.filesDir, "chain/$SO_NAME")

        // 从 assets 解到私有目录（App 自己能读）
        local.parentFile?.mkdirs()
        if (!local.exists() || local.length() == 0L) {
            ctx.assets.open(assetName).use { input ->
                local.outputStream().use { out -> input.copyTo(out) }
            }
        }

        // 推一次到 tmp（仅当远端缺失/尺寸不符）
        val remoteSize = ShizukuExecutor.exec(
            "[ -f '$target' ] && stat -c %s '$target' || echo 0", 10_000
        ).trim().toIntOrNull() ?: 0
        if (remoteSize != local.length().toInt()) {
            ShizukuExecutor.exec(
                "cat > '$target' && chmod 700 '$target'", 60_000
            )
            // 注：真正的二进制写入走 [pushBinary]，这里仅做占位校验
        }
        target
    }

    /**
     * 生成启动 SO 的命令行。
     *
     * @param offsetsText 完整偏移表文本（走 env，不落盘）
     * @param dynamic     true = 动态路线：`ARB_SKIP_KO=1`，保住 permissive 让 ksud 自己加载
     */
    fun buildLaunchCommand(
        offsetsText: String,
        dynamic: Boolean,
        extraEnv: Map<String, String> = emptyMap(),
    ): String {
        val env = buildMap {
            put("ARB_OFFSETS_TEXT", shellQuote(offsetsText))
            put("PRAGUE_NO_SHELL", "1")
            if (dynamic) put("ARB_SKIP_KO", "1")
            putAll(extraEnv)
        }
        val envPrefix = env.entries.joinToString(" ") { "${it.key}=${it.value}" }
        return "cd $DEPLOY_DIR && env $envPrefix ./$SO_NAME --run"
    }

    /**
     * 从一行日志判断处于哪个阶段。
     * 返回 null 表示这行与阶段无关。
     */
    fun stageOf(line: String): ChainPhase? = when {
        line.contains(MARK_SLIDE) -> ChainPhase.SlideLeaked
        line.contains(MARK_BRIDGE) -> ChainPhase.BridgeReady
        line.contains(MARK_ROOT) -> ChainPhase.RootReady
        line.contains(MARK_KO_OK) -> ChainPhase.KoLoaded
        line.contains("OFFSETS_FAIL") -> ChainPhase.Fatal
        line.contains("TARGET_PROFILE_GATE_FAIL") -> ChainPhase.Fatal
        line.contains("RACE_CPU_LIMIT_GATE_FAIL") -> ChainPhase.Fatal
        line.contains("RCU_NOT_DRAINED") -> ChainPhase.Fatal
        else -> null
    }

    /**
     * KO 加载成功与否的**独立验证命令**（不信 rc）。
     *
     * 三条信号任一成立即算成功：
     *  1. `/proc/modules` 里有 kernelsu
     *  2. `enforce` 变成 1（管理器接管，只有加载成功才会）
     *  3. `su -c id` 打出 `u:r:ksu:s0`
     */
    /**
     * 验证命令：一次拿齐三条独立信号。
     *
     *  - `---MOD---` 模块计数，**名子不能只认 kernelsu**（各家管理器编出来的模块名不同）
     *  - `---SU---` 真去跑一次 su，拿到 uid=0 才算数（带 timeout，避免卡在授权弹窗）
     *  - `---ID---` shell 域是否已变成 ksu
     */
    fun verifyCommand(): String =
        "echo '---MOD---'; grep -cE 'kernelsu|ksu|kpm' /proc/modules 2>/dev/null || true; " +
            "echo '---SU---'; timeout 3 su -c 'id' 2>/dev/null || echo none; " +
            "echo '---ID---'; id -Z 2>/dev/null || echo none"

    /** 解析验证命令的输出。任一强信号成立即成功。 */
    fun parseVerify(output: String): Boolean {
        val mod = Regex("---MOD---\\s*(\\d+)").find(output)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val suLine = output.substringAfter("---SU---", "").substringBefore("---ID---")
        val idLine = output.substringAfter("---ID---", "")

        // ⚠️ 不能把 enforce==1 当成功判据：没 root 时 /sys/fs/selinux/enforce 本来就是 1，
        // 这条恒真，会把「命令根本没跑」直接报成「KO 已加载」。
        // 「管理器把 enforcing 调回来」只有先降到 0 再回升才有意义，需要前后对比。
        return mod > 0 ||
            suLine.contains("uid=0") ||
            suLine.contains("u:r:ksu:s0") ||
            idLine.contains("u:r:ksu:s0")
    }

    /** POSIX shell 单引号转义。 */
    private fun shellQuote(s: String): String = "'" + s.replace("'", "'\\''") + "'"
}

/** 链路阶段（UI 用来点亮进度条）。 */
enum class ChainPhase {
    SlideLeaked,   // stage0：拿到 KASLR slide
    BridgeReady,   // stage1：任意读写通了
    RootReady,     // stage8：uid=0 + permissive，可以装 KO
    KoLoaded,      // KO 已进内核
    Fatal,         // 不可恢复失败
}
