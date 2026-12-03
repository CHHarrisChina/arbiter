package com.Harris.DSH.Arbiter.chainrunner

import android.content.Context
import com.Harris.DSH.Arbiter.ShizukuExecutor
import java.io.File
import java.security.MessageDigest

/**
 * App 层提权引擎：把「检测 → 部署 → 跑 SO → 装 KO → 验证」串成一条可用的链。
 *
 * ## 设计约束（都是真机实测得出的，不是推测）
 *
 * 1. **SO 必须跑在 uid=2000**（源码 `STAGE8_ENV_GATE_PASS uid=2000`），
 *    App 自己的 uid 起不来 ⇒ 必须有 Shizuku。
 *
 * 2. **shell 域能执行的目录只有 `shell_data_file`**，实际只有 `/data/local/tmp`。
 *    App 私有目录 shell 读不到；`nativeLibraryDir` 是 `apk_data_file`，执行权待验证。
 *    ⇒ 用 [SoLocation] 抽象，便于将来切换。
 *
 * 3. **TMP 反复写会坏**（用户实测：只有恢复出厂能救）
 *    ⇒ SO 只写一次，之后用 SHA256 比对，一致就跳过。
 *
 * 4. **偏移表走环境变量**（2.3 KB，上限 128 KB），不落盘。
 *
 * 5. **判据绝不看退出码**。XEC 实测 `rc=0` 但什么都没发生。
 *    必须验证 `/proc/modules` + `enforce`。
 */
object ChainEngine {

    /** SO 部署位置策略。 */
    enum class SoLocation {
        /**
         * App 的 `nativeLibraryDir`——**默认，且已实测可用**。
         *
         * 2026-12-03 真机验证：
         *   -rwxr-xr-x system system u:object_r:apk_data_file:s0  libchain.so
         *   shell 域能执行、能读（ELF magic 读得到，`--help` 正常输出 usage）
         *
         * 前提：build.gradle.kts 里 `packaging { jniLibs { useLegacyPackaging = true } }`。
         * ⇒ **完全不需要 /data/local/tmp**。
         */
        NativeLib,

        /** `/data/local/tmp`——旧方案，用户实测反复写会坏，仅作兜底保留。 */
        ShellTmp,
    }

    data class Config(
        val soAssetName: String = "libchain.so",
        val soSha256: String? = null,
        val koAssetName: String = "kernelsu-prague.ko",
        val offsetsAssetName: String = "offsets.conf",
        /** 默认走 nativeLibraryDir，避开 TMP。 */
        val location: SoLocation = SoLocation.NativeLib,
        val dynamic: Boolean = true,
    )

    data class Outcome(
        val success: Boolean,
        val phase: ChainPhase,
        val detail: String,
        val koLoaded: Boolean,
    )

    private const val TMP_DIR = "/data/local/tmp"
    private const val SO_NAME = "arb-chain"

    // ---------------- 路径解析 ----------------

    /**
     * 决定 SO 的最终路径，并按需部署。
     *
     * @return 可执行的绝对路径
     */
    fun prepareSo(ctx: Context, cfg: Config): Result<String> = runCatching {
        val local = ensureLocalCopy(ctx, cfg)

        when (cfg.location) {
            SoLocation.NativeLib -> {
                // 直接指向已解压的 .so（需要 extractNativeLibs=true）
                val dir = ctx.applicationInfo.nativeLibraryDir
                val candidate = File(dir, cfg.soAssetName)
                require(candidate.exists()) {
                    "nativeLibraryDir 里没有 ${cfg.soAssetName}（检查 extractNativeLibs=true）"
                }
                candidate.absolutePath
            }

            SoLocation.ShellTmp -> {
                val remote = "$TMP_DIR/$SO_NAME"
                // 只写一次：尺寸 + 哈希都一致就跳过
                if (!remoteMatches(remote, local)) {
                    pushToShell(local, remote)
                }
                remote
            }
        }
    }

    /** 把 asset 解到 App 私有目录（App 自己能读，用于算哈希和推送）。 */
    private fun ensureLocalCopy(ctx: Context, cfg: Config): File {
        val dir = File(ctx.filesDir, "chain").apply { mkdirs() }
        val local = File(dir, cfg.soAssetName)
        if (!local.exists() || local.length() == 0L) {
            ctx.assets.open(cfg.soAssetName).use { input ->
                local.outputStream().use { out -> input.copyTo(out) }
            }
        }
        // 置可执行（App 自己用）
        runCatching { local.setExecutable(true) }
        return local
    }

    /** 远端文件是否已是最新（尺寸 + SHA256）。 */
    private fun remoteMatches(remote: String, local: File): Boolean {
        val probe = ShizukuExecutor.exec(
            "[ -f '$remote' ] && echo \"\$(stat -c %s '$remote') \$(sha256sum '$remote' | cut -d' ' -f1)\" || echo '0 -'",
            15_000,
        ).trim()
        val parts = probe.split(Regex("\\s+"))
        if (parts.size < 2) return false
        val sizeOk = parts[0].toLongOrNull() == local.length()
        val hashOk = parts[1] == sha256(local)
        return sizeOk && hashOk
    }

    /**
     * 推二进制到 shell 域。
     *
     * 走 base64：`writeStdin` 直接传原始字节会被 sh 的行缓冲干扰，
     * base64 虽然体积 ×1.37，但保证字节精确。
     * 2.3 MB → 3.1 MB，Shizuku binder 传输约 2-4 秒，可接受。
     */
    private fun pushToShell(local: File, remote: String) {
        val b64 = android.util.Base64.encodeToString(
            local.readBytes(), android.util.Base64.NO_WRAP
        )
        // 分块写，避免单次 binder 事务过大
        val chunk = 256 * 1024
        var i = 0
        ShizukuExecutor.exec(": > '$remote.b64'", 10_000)
        while (i < b64.length) {
            val piece = b64.substring(i, minOf(i + chunk, b64.length))
            ShizukuExecutor.writeStream("printf '%s' '$piece' >> '$remote.b64'\n".toByteArray())
            i += chunk
        }
        ShizukuExecutor.exec(
            "base64 -d '$remote.b64' > '$remote' && chmod 700 '$remote' && rm -f '$remote.b64'",
            30_000,
        )
    }

    // ---------------- 执行 ----------------

    /**
     * 把 KO 解到 App 私有目录，返回**绝对路径**。
     *
     * 为什么不放 TMP：用户实测 TMP 反复写会坏。
     * 为什么私有目录可行：提权后是 uid=0 + permissive，
     * root 绕过 Unix DAC，permissive 不拦 SELinux ⇒ 能读到。
     *
     * 路径通过 `KSU_MODULE` 环境变量传给 SO（源码 L5442-5447 已支持）。
     */
    fun prepareKo(ctx: Context, cfg: Config): File {
        val dir = File(ctx.filesDir, "chain").apply { mkdirs() }
        val ko = File(dir, cfg.koAssetName)
        if (!ko.exists() || ko.length() == 0L) {
            ctx.assets.open(cfg.koAssetName).use { input ->
                ko.outputStream().use { out -> input.copyTo(out) }
            }
        }
        // root 要能读
        runCatching { ko.setReadable(true, false) }
        return ko
    }

    /** 读取偏移表文本（走 env 传给 SO，不落盘）。 */
    fun readOffsets(ctx: Context, cfg: Config): String =
        ctx.assets.open(cfg.offsetsAssetName).bufferedReader().use { it.readText() }

    /**
     * 生成启动 SO 的命令。
     *
     * 三个关键环境变量：
     *  - `ARB_OFFSETS_TEXT` 偏移表全文（不落盘）
     *  - `KSU_MODULE`       KO 的绝对路径（App 私有目录）
     *  - `ARB_SKIP_KO`      动态路线时置 1，保住 permissive 让 ksud 自己加载
     */
    fun launchCommand(
        soPath: String,
        offsetsText: String,
        koPath: String,
        cfg: Config,
        /**
         * true = 交互模式：**不设** PRAGUE_NO_SHELL。
         *
         * SO 提权成功后 child 会 `execl("/system/bin/sh","sh","-i")`，
         * 终端可以继续往同一个 stdin 写命令，于是那个 uid=0 的 shell 被接管。
         * 这是「终端页」和「提权链」的衔接点。
         *
         * false = 一次性模式（首页用）：跑完即退，只装 KO。
         */
        interactive: Boolean = false,
    ): String {
        val env = mutableMapOf(
            "ARB_OFFSETS_TEXT" to quote(offsetsText),
            "KSU_MODULE" to quote(koPath),
        )
        if (!interactive) env["PRAGUE_NO_SHELL"] = "1"
        if (cfg.dynamic) env["ARB_SKIP_KO"] = "1"
        val prefix = env.entries.joinToString(" ") { "${it.key}=${it.value}" }
        // 不再 cd 到 TMP：SO 用绝对路径，工作目录无所谓
        return "env $prefix '$soPath' --run"
    }

    /**
     * KO 加载：动态路线（交给管理器）。
     *
     * ksud 只从固定目录读 KO，且**不接受路径参数**，
     * 所以要先把它期望的文件放好，再调 late-load。
     */
    fun koCommandDynamic(ctx: Context, cfg: Config, kmi: String, managerPkg: String): List<String> {
        val koDir = "/data/adb/ksu/kmi-modules"
        val target = "$koDir/${kmi}_kernelsu.ko"
        // KO 从 assets 解到私有目录再推？不行——shell 读不到私有目录。
        // 只能走 base64 直接写到目标路径。
        return listOf(
            "mkdir -p '$koDir'",
            "echo '[*] KO 需由 App 写入 $target'",
            "'$TMP_DIR/ksud' late-load --kmi '$kmi' --allow-shell --package-name '$managerPkg' 2>&1",
        )
    }

    /**
     * 独立验证（不信退出码）。
     */
    fun verify(): Boolean = ChainSession.parseVerify(
        ShizukuExecutor.exec(ChainSession.verifyCommand(), 20_000)
    )

    // ---------------- 工具 ----------------

    fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun quote(s: String): String = "'" + s.replace("'", "'\\''") + "'"
}
