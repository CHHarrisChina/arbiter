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
        /**
         * **仅特殊链驱动**（玄戒 O1 / 海思麒麟这类自研 SoC）才使用。
         *
         * 通用链**绝不使用魔改 KO** —— 标准安卓设备一律走
         * [managerPkg] + [kmi] 定位管理器的标准 KO。
         *
         * 留空表示「该特殊链还没准备专属 KO」，选到它会明确报错而不是拿错文件。
         * 名字必须自证身份：带芯片、链编号与内核版本，不能只叫 kernelsu.ko。
         */
        val koAssetName: String = "",
        val offsetsAssetName: String = "k90max-os4-406.conf",
        /** 默认走 nativeLibraryDir，避开 TMP。 */
        val location: SoLocation = SoLocation.NativeLib,
        val dynamic: Boolean = true,
        /**
         * 链 id。**通用链用完整 CVE 命名**（`cve-2026-98260`），
         * 因为漏洞编号会跨年份重复——2025/2026/2027 都可能出现 98260。
         *
         * 非标准设备的特殊链用 `<芯片>-<编号>`，如 `xring-98260` / `kirin-99491`。
         *
         * ⚠️ 通用链**不应**出现在 `files/ko/dedicated/` 下：标准 KO 是
         * 「管理器 × KMI」两个维度的产物，与链无关，所有通用链共用同一批。
         */
        val chainId: String = "cve-2026-98260",
        /**
         * 直接给出偏移表全文。
         *
         * 非空时优先于 assets 里那份固定基线 —— 这是「从多张表里挑对的那一张」的落点。
         * 挑表由 [KernelTableStore.findExact] 负责，内容由调用方喂进来；
         * 不加这个字段的话，无论挑中哪张表，实际加载的永远是 assets 里的默认表。
         */
        val offsetsText: String? = null,
        /**
         * 目标管理器包名 + 本机 KMI。
         *
         * 两者都给且走静态路线时，KO 从
         * `files/ko/generic/<包名>/<管理器名>-<版本>-<KMI>.ko` 取，
         * 也就是管理器按 KMI 编的标准版本 —— 这类 KO 覆盖同一 KMI 下的所有小版本
         * （6.12.69 / 6.12.76 通用），vermagic 由加载器跳过检查。
         *
         * 为空时回落到专用链魔改 KO（只对自研 SoC 特殊链成立）。
         */
        val managerPkg: String? = null,
        val kmi: String? = null,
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
        when (cfg.location) {
            SoLocation.NativeLib -> {
                // 直接用系统解压出来的原生库。
                // 不能先 ensureLocalCopy —— SO 在 jniLibs 里（打包成 lib/arm64-v8a/），
                // assets 里没有同名文件，那一步必然 FileNotFoundException，
                // 表现出来就是「SO 准备失败」。
                val dir = ctx.applicationInfo.nativeLibraryDir
                val candidate = File(dir, cfg.soAssetName)
                require(candidate.exists()) {
                    "nativeLibraryDir 里没有 ${cfg.soAssetName}（检查 useLegacyPackaging=true）"
                }
                candidate.absolutePath
            }

            SoLocation.ShellTmp -> {
                // 只有走 TMP 兜底时才需要本地副本
                val local = ensureLocalCopy(ctx, cfg)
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
        val chain = ChainCatalog.find(cfg.chainId)
        val isGeneric = chain == null || chain.scope == ChainCatalog.Scope.Generic

        // 特殊链（玄戒 O1 / 海思麒麟这类自研 SoC）只支持静态：
        // 它们的 KO 是该链专属的魔改版，late-load 只能触发加载、
        // 没法把文件投放到管理器期望的位置。
        // 界面已强制切静态，这里再拦一道，防止状态不同步绕过去。
        if (!isGeneric && cfg.dynamic) {
            error(
                "特殊链（${cfg.chainId}）只支持静态加载：需要专属 KO，" +
                    "late-load 无法投放，请改选「静态」"
            )
        }

        // ── 通用链：**只允许标准 KO**，绝不允许任何魔改版本 ──
        //
        // 标准 KO 是「管理器 × KMI」两个维度的产物，与链无关：
        // 同一份 SukiSU-Nova KO 在 98260、64560、43499、将来的 99491 上都能用。
        //
        // 魔改 KO 只对自研 SoC 的特殊链成立，拿它跑通用链就是跨链混用 ——
        // 后果不是「可能不支持」，而是加载后崩内核。
        if (isGeneric) {
            requireNotNull(cfg.managerPkg) {
                "通用链（${cfg.chainId}）必须指定管理器：标准 KO 按管理器区分，不能回落魔改版"
            }
            requireNotNull(cfg.kmi) {
                "通用链（${cfg.chainId}）必须识别出本机 KMI，否则无法选对 KO"
            }
            KoStore.seedGenericFromAssets(ctx, cfg.managerPkg)
            val g = KoStore.genericKo(ctx, cfg.managerPkg, cfg.kmi)
            require(g != null && g.exists() && g.length() > 0L) {
                "管理器 ${cfg.managerPkg} 的 ${cfg.kmi} 档标准 KO 缺失" +
                    "（应为 ${g?.name ?: "未登记的管理器"}）；通用链不允许改用魔改 KO"
            }
            runCatching { g.setReadable(true, false) }
            return g
        }

        // ── 特殊链驱动（玄戒 O1 / 海思麒麟）：才用该链专属魔改 KO ──
        require(cfg.koAssetName.isNotBlank()) {
            "特殊链（${cfg.chainId}）还没有准备专属魔改 KO：" +
                "通用链的标准 KO 不能替代（符号布局不同，加载后崩内核）"
        }
        val ko = KoStore.dedicatedKo(ctx, cfg.chainId, cfg.koAssetName)
        if (!ko.exists() || ko.length() == 0L) {
            // ⚠️ 从 assets 的链目录读，不是 assets 根目录。
            //     以前这里写的是 ctx.assets.open(cfg.koAssetName)，
            //     但 KO 实际在 chains/<编号>/<平台>/ 下 —— 这条回退路径一直是坏的，
            //     只是平时都走 generic 分支，所以没暴露。
            val assetPath = dedicatedKoAssetPath(cfg)
                ?: throw IllegalStateException(
                    "链 ${cfg.chainId} 不在目录里，无法定位随包 KO ${cfg.koAssetName}"
                )
            ctx.assets.open(assetPath).use { input ->
                ko.outputStream().use { out -> input.copyTo(out) }
            }
        }
        // root 要能读
        runCatching { ko.setReadable(true, false) }
        return ko
    }

    /**
     * 专用链 KO 在 assets 里的完整路径。
     *
     * 布局：`assets/chains/<编号>/<平台>/<KO 文件名>`
     * 编号由 [com.Harris.DSH.Arbiter.CVE_CHAIN_DIR] 映射（`CVE-2026-98260` → `98260`）。
     */
    private fun dedicatedKoAssetPath(cfg: Config): String? {
        val chain = ChainCatalog.find(cfg.chainId) ?: return null
        val assetDir = com.Harris.DSH.Arbiter.CVE_CHAIN_DIR[chain.cve] ?: return null
        return "chains/$assetDir/${chain.platform}/${cfg.koAssetName}"
    }

    /** 链资产目录 `chains/<编号>/<平台>`，与 [prepareKo] 用的是同一套拼法。 */
    private fun chainAssetDir(cfg: Config): String? {
        val chain = ChainCatalog.find(cfg.chainId) ?: return null
        val dir = com.Harris.DSH.Arbiter.CVE_CHAIN_DIR[chain.cve] ?: return null
        return "chains/$dir/${chain.platform}"
    }

    /**
     * 读取偏移表文本（走 env 传给 SO，不落盘）。
     *
     * ⚠️ 回落顺序里**必须先找链目录**。表实际放在
     * `assets/chains/<编号>/<平台>/` 下，不在 assets 根目录；
     * 以前直接从根目录打开，找不到就抛 FileNotFoundException。
     * 平时由 [KernelTableStore] 喂 offsetsText 所以没暴露，一旦没喂就会炸。
     */
    fun readOffsets(ctx: Context, cfg: Config): String {
        cfg.offsetsText?.let { return it }

        val candidates = buildList {
            if ('/' in cfg.offsetsAssetName) add(cfg.offsetsAssetName)      // 显式路径
            chainAssetDir(cfg)?.let { add("$it/${cfg.offsetsAssetName}") }  // 链目录（真实位置）
            add(cfg.offsetsAssetName)                                       // assets 根（历史位置）
        }.distinct()

        for (path in candidates) {
            val text = runCatching {
                ctx.assets.open(path).bufferedReader().use { it.readText() }
            }.getOrNull()
            if (!text.isNullOrBlank()) return text
        }
        error(
            "偏移表 ${cfg.offsetsAssetName} 找不到，已试过：\n" +
                candidates.joinToString("\n") { "  - $it" }
        )
    }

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
        // ── 三种通道的差异，必须同时兼容 ──
        //  · Stellar 是真 PTY：行规程逐行提交、**会回显输入**、单行受 MAX_CANON(~4096) 限制
        //  · Shevery 是 pipe：无行规程，按 \n 切分，**引号未闭合的跨行语句会被拆碎**
        //  · Shizuku 是推送式管道桥：writeStream 分块可能切在任意位置
        //
        // 所以命令不能是「一条跨行语句」，必须拆成**多条各自完整的短语句**：
        // pipe 逐行执行、PTY 逐行提交、分块写入也切不断语句边界。
        val b64 = android.util.Base64.encodeToString(
            offsetsText.toByteArray(Charsets.UTF_8),
            android.util.Base64.NO_WRAP,
        )

        val sb = StringBuilder()
        // PTY 会回显所有输入；不关掉的话这 3KB base64 会刷满日志。
        // pipe 下没有 tty，stty 会失败，用 2>/dev/null 吞掉即可。
        sb.append("stty -echo 2>/dev/null\n")

        // 分块累计：每行 ≤ 400 字节，且都是完整语句
        sb.append("ARB_B64=''\n")
        for (chunk in b64.chunked(400)) {
            sb.append("ARB_B64=\"\$ARB_B64\"'").append(chunk).append("'\n")
        }
        sb.append("export ARB_OFFSETS_TEXT=\"\$(printf %s \"\$ARB_B64\" | base64 -d)\"\n")
        sb.append("unset ARB_B64\n")

        // KO 一律由 App 层在 root shell 里注入：
        //   动态 → 管理器的 ksud late-load
        //   静态 → 独立的 libarbkold 加载器
        // SO 只负责提权到 root 并交棒。这样 SO 结尾保持纯粹 ——
        // 一旦它在 root shell 之后还执行自己的动作，late-load 路线就没法用了。
        sb.append("export ARB_SKIP_KO=1\n")
        if (!cfg.dynamic) {
            // 静态路线的 KO 路径仍然告诉 SO（日志里会打印 ksu_module_path），
            // 但 SO 不会加载它，真正的 finit_module 由 libarbkold 执行。
            sb.append("export KSU_MODULE=").append(quote(koPath)).append("\n")
        }
        if (!interactive) sb.append("export PRAGUE_NO_SHELL=1\n")
        // changed>0（受控写命中了伪造页但 boot_id 没匹配）时继续跑下一轮，
        // 而不是挂起等人工 kill。实测这种"打中了没打透"比完全落空更接近命中；
        // 代价是失败后内核可能留有半改状态，可能需要重启。
        sb.append("export ARB_ALLOW_DIRTY_RETRY=1\n")

        // 动态路线必须保持 root shell 存活：
        // SO 提权成功后 child 会 exec 一个 uid=0 的 sh -i（带 ARB_SLIDE 环境变量），
        // 我们通过 stdin 把 ksud late-load 喂给它 —— 这是接管 KO 的唯一时机，
        // 因为 SO 一退出 root 就没了。
        // 静态路线相反：SO 自己 finit_module，跑完即退，不需要交互。
        sb.append(quote(soPath)).append(" --run")
        return sb.toString()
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
        // 必须用与终端一致的通道。原来硬走 ShizukuExecutor，
        // 在 Shevery 场景（Shizuku 服务不存在）会恒为 false，把成功报成失败。
        com.Harris.DSH.Arbiter.TerminalModes
            .executorFor(com.Harris.DSH.Arbiter.TerminalMode.AdbShell)
            .exec(ChainSession.verifyCommand(), 20_000)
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
