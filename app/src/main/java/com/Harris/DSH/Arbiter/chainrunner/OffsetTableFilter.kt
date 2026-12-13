package com.Harris.DSH.Arbiter.chainrunner

import java.io.File

/**
 * 偏移表筛选器。
 *
 * ## 为什么要有它
 *
 * 整机内核符号表有 13 万条、约 6MB —— 这是「原料」，永远放在 `offsets-src/`。
 * 但真正要喂给 SO 和 KO 加载器的只有几十到几百条：
 *
 *  - **提权表**：SO 固定需要的那批符号（`sysctl_bootid`、`uhid_misc`、`module_direct_base` …）
 *  - **KO 表**：所选 KO 的 ELF 里所有 `SHN_UNDEF` 符号
 *
 * 6MB 无法通过环境变量传给 SO（Linux `MAX_ARG_STRLEN` = 128KB），
 * 所以必须在 App 层先筛成小表。
 *
 * ## 目录约定
 *
 * ```
 * files/offsets-src/                       原料区
 *   full_<model>_<release>.conf            整机全量符号表（BootIMG 解析器也写这里）
 *   expl-template.conf                     提权表模板（结构偏移部分来自 BTF，不在此筛）
 *
 * files/offsets-runtime/                   成品区（筛选器写出，前置检查读这里）
 *   expl_<model>_<release>.conf            提权表
 *   ko_<model>_<release>_<pkg>.conf        静态 KO 表（仅静态路线生成）
 * ```
 */
object OffsetTableFilter {

    /** 字段名 → 整机表里的原始符号名。只有符号类字段需要重算，结构偏移保持模板原值。 */
    private val LINK_MAP = mapOf(
        "link_misc_list" to "misc_list",
        "link_sysctl_bootid" to "sysctl_bootid",
        "link_uhid_misc" to "uhid_misc",
        "link_uhid_fops" to "uhid_fops",
        "link_configfs_read_iter" to "configfs_read_iter",
        "link_configfs_bin_write_iter" to "configfs_bin_write_iter",
        "link_module_direct_base" to "module_direct_base",
        "link_module_plt_base" to "module_plt_base",
        "link_memstart_addr" to "memstart_addr",
        "link_kimage_voffset" to "kimage_voffset",
        "link_kmalloc_caches" to "kmalloc_caches",
        "link_anon_pipe_buf_ops" to "anon_pipe_buf_ops",
        "link_init_task" to "init_task",
        "link_init_cred" to "init_cred",
        "link_selinux_blob_sizes" to "selinux_blob_sizes",
        "link_selinux_state" to "selinux_state",
        "link_sdata" to "_sdata",   // 整机表里的符号名带下划线
    )

    /** 三个 slide 锚点是派生值，必须由 init_task 推算，不能直接查表。 */
    private const val DERIVED_NOTE = "derived"

    // ---------------- 目录 ----------------

    fun srcDir(ctx: android.content.Context): File =
        File(ctx.filesDir, "offsets-src").apply { mkdirs() }

    fun runtimeDir(ctx: android.content.Context): File =
        File(ctx.filesDir, "offsets-runtime").apply { mkdirs() }

    /**
     * 机型代号别名：系统里的设备代号 → 我们在表名里用的可读名。
     *
     * 系统代号是厂商内部名（`prague` 是小米给 K90 Max 的代号），
     * 直接拿来做文件名，用户完全看不懂这是哪台机器。
     *
     * ⚠️ 只影响「表文件名」，不影响任何链的标识 ——
     * 通用链本身与机型无关，这里只是记录「这张表是从哪台机器扒的」。
     */
    private val DEVICE_TAG_ALIAS: Map<String, String> = mapOf(
        "prague" to "k90max",     // Redmi K90 Max（天玑 9500）
    )

    /**
     * 机型代号，用于偏移表文件名。
     *
     * 取 fingerprint 的第二段（`Redmi/prague/prague:17/…` → `prague`），
     * 再经 [DEVICE_TAG_ALIAS] 换成可读名（`k90max`）。
     */
    fun modelTag(): String = runCatching {
        val fp = android.os.Build.FINGERPRINT ?: ""
        val parts = fp.split('/')
        val raw = if (parts.size > 1) parts[1] else "unknown"
        DEVICE_TAG_ALIAS[raw] ?: raw
    }.getOrDefault("unknown")

    /** 内核版本前三段：6.12.69 */
    fun releaseTag(kernel: String): String =
        kernel.split('-').firstOrNull()?.takeIf { it.isNotBlank() } ?: "unknown"

    fun fullTableName(model: String, release: String) = "full_${model}_$release.conf"
    fun exploitTableName(model: String, release: String) = "expl_${model}_$release.conf"
    fun koTableName(model: String, release: String, pkg: String) = "ko_${model}_${release}_$pkg.conf"

    // ---------------- 原料准备 ----------------

    /**
     * 把 assets 里的完整表与模板解压到 `offsets-src/`。
     * 已存在则跳过（BootIMG 解析器写进来的新表不会被覆盖）。
     */
    fun ensureSources(ctx: android.content.Context, model: String, release: String): File? {
        val dir = srcDir(ctx)
        val full = File(dir, fullTableName(model, release))

        if (!full.exists() || full.length() < 1024) {
            // 内置基线：assets/offsets-src/full_prague_6.12.69.conf
            val assetName = "offsets-src/" + fullTableName(model, release)
            runCatching {
                ctx.assets.open(assetName).use { input ->
                    full.outputStream().use { out -> input.copyTo(out) }
                }
            }.onFailure { return null }
        }

        // 提权表模板：结构偏移来自 BTF，没法在现场算，随包提供
        val tpl = File(dir, "expl-template.conf")
        if (!tpl.exists() || tpl.length() < 64) {
            runCatching {
                ctx.assets.open("offsets-src/expl-template.conf").use { input ->
                    tpl.outputStream().use { out -> input.copyTo(out) }
                }
            }
        }
        return full.takeIf { it.exists() && it.length() > 1024 }
    }

    // ---------------- 解析 ----------------

    /** 解析整机表 → name to address（十六进制字符串原样保留）。 */
    fun parseFull(text: String): Map<String, String> {
        val map = HashMap<String, String>(160000)
        for (line in text.lineSequence()) {
            if (line.isEmpty() || line[0] == '#') continue
            val sp = line.indexOf(' ')
            if (sp <= 0) continue
            val name = line.substring(0, sp)
            val value = line.substring(sp + 1).trim()
            if (value.startsWith("0x")) map[name] = value
        }
        return map
    }

    // ---------------- ① 提权表 ----------------

    /**
     * 由完整表 + 模板生成提权表。
     *
     * 只替换符号类字段；结构偏移（`DP_*`）原样保留模板值。
     * 派生字段（`link_zero_r` / `link_cycle_c` / `link_cycle_d` 等）按
     * init_task 推算——公式与 `tools/gen-offsets-conf.py` 保持一致。
     */
    fun buildExploitTable(fullText: String, templateText: String): Pair<String, List<String>> {
        val sym = parseFull(fullText)
        val missing = mutableListOf<String>()

        // 硬失败：缺这两项说明整张表不属于当前内核。继续下去只会产出一张
        // 「数值来自别的内核、却看着正常」的表 —— 比直接报错危险得多。
        val initTask = sym["init_task"]?.toULongOrNull(16)
            ?: error("完整表缺少 init_task，拒绝生成提权表（表可能不属于当前内核）")
        val imageBase = sym["_text"]?.toULongOrNull(16)
            ?: error("完整表缺少 _text，拒绝生成提权表")

        val derived = HashMap<String, String>()
        run {
            // 常量偏移取自模板实测值（与 gen-offsets-conf.py 的派生结果一致）：
            //   link_zero_r   = init_task + 0x980   （pending 链表节点）
            //   link_cycle_c  = init_task + 0x7b8   （thread_node）
            //   link_cycle_d  = init_task + 0x1450  （thread + 0x6b0，thread 自身在 0xda0）
            derived["link_zero_r"] = "0x" + (initTask + 0x980UL).toString(16)
            derived["link_cycle_c"] = "0x" + (initTask + 0x7b8UL).toString(16)
            derived["link_cycle_d"] = "0x" + (initTask + 0x1450UL).toString(16)
            derived["direct_zero_x"] =
                "0x" + (0xffffff8000000000UL + (initTask - imageBase) + 0x978UL).toString(16)
            derived["direct_cycle_c"] = derived["direct_zero_x"]!!
            derived["link_image_base"] = imageBase.let { "0x" + it.toString(16) }
        }

        val out = StringBuilder(templateText.length + 512)
        for (line in templateText.lineSequence()) {
            val t = line.trim()
            if (t.isEmpty() || t.startsWith("#")) {
                out.append(line).append('\n'); continue
            }
            val sp = t.indexOfFirst { it == ' ' || it == '\t' }
            if (sp <= 0) { out.append(line).append('\n'); continue }

            val key = t.substring(0, sp)
            val mapped = LINK_MAP[key]
            val newValue: String? = when {
                mapped != null -> {
                    val v = sym[mapped]
                    if (v == null) missing.add("$key($mapped)")
                    v
                }
                derived.containsKey(key) -> {
                    val v = derived[key]
                    if (v == null) missing.add("$key($DERIVED_NOTE)")
                    v
                }
                else -> null      // 结构偏移：保持模板原值
            }
            if (newValue != null) out.append(key).append(' ').append(newValue).append('\n')
            else out.append(line).append('\n')
        }
        return out.toString() to missing
    }

    // ---------------- ② 静态 KO 表 ----------------

    /** 从 KO 的 ELF 里读出所有 `SHN_UNDEF` 符号名。 */
    fun readUndefinedSymbols(ko: File): List<String> {
        val bytes = ko.readBytes()
        if (bytes.size < 64) return emptyList()
        fun u16(o: Int) = (bytes[o].toInt() and 0xFF) or ((bytes[o + 1].toInt() and 0xFF) shl 8)
        fun u32(o: Int) = u16(o) or (u16(o + 2) shl 16)
        fun u64(o: Int): Long {
            var v = 0L
            for (i in 7 downTo 0) v = (v shl 8) or (bytes[o + i].toLong() and 0xFF)
            return v
        }

        if (bytes[0] != 0x7F.toByte() || bytes[1] != 'E'.code.toByte() ||
            bytes[4] != 2.toByte()     // ELFCLASS64
        ) return emptyList()

        val shoff = u64(0x28)
        val shentsize = u16(0x3A)
        val shnum = u16(0x3C)
        if (shoff <= 0 || shnum <= 0 || shentsize < 64) return emptyList()

        var symtabOff = -1L; var symtabSize = 0L; var symtabLink = 0
        for (i in 0 until shnum) {
            val base = (shoff + i.toLong() * shentsize).toInt()
            if (base + 64 > bytes.size) break
            if (u32(base + 4) == 2) {          // SHT_SYMTAB
                symtabOff = u64(base + 0x18)
                symtabSize = u64(base + 0x20)
                symtabLink = u32(base + 0x28)
                break
            }
        }
        if (symtabOff < 0 || symtabSize <= 0 || symtabLink <= 0) return emptyList()

        val strBase = (shoff + symtabLink.toLong() * shentsize).toInt()
        if (strBase + 64 > bytes.size) return emptyList()
        val strOff = u64(strBase + 0x18).toInt()

        val count = (symtabSize / 24).toInt()
        val out = LinkedHashSet<String>()
        for (i in 1 until count) {
            val base = (symtabOff + i.toLong() * 24).toInt()
            if (base + 24 > bytes.size) break
            val stName = u32(base)
            val stShndx = u16(base + 6)
            if (stShndx != 0) continue          // 只要 SHN_UNDEF
            if (stName <= 0) continue
            val start = strOff + stName
            if (start >= bytes.size) continue
            var end = start
            while (end < bytes.size && bytes[end] != 0.toByte()) end++
            if (end > start) out.add(String(bytes, start, end - start, Charsets.UTF_8))
        }
        return out.toList()
    }

    /**
     * 由完整表 + KO 需要的符号集生成 KO 表。
     *
     * @return 表文本 与 缺失符号名列表
     */
    fun buildKoTable(fullText: String, needed: List<String>): Pair<String, List<String>> {
        val sym = parseFull(fullText)
        val sb = StringBuilder(needed.size * 40)
        val missing = mutableListOf<String>()
        for (name in needed) {
            val v = sym[name]
            if (v == null) missing.add(name) else sb.append(name).append(' ').append(v).append('\n')
        }
        return sb.toString() to missing
    }

    // ---------------- ③ 成品生成 ----------------

    /** 只生成提权表。返回 (文件, 缺失符号)。 */
    fun prepareExploitOnly(
        ctx: android.content.Context,
        model: String,
        release: String,
        templateText: String,
    ): Pair<File, List<String>> {
        val full = File(srcDir(ctx), fullTableName(model, release))
            .takeIf { it.exists() && it.length() > 1024 }
            ?: error("缺少完整表 ${fullTableName(model, release)}（请先导入 BootIMG 解析结果）")
        val fullText = full.readText()
        val (explText, missing) = buildExploitTable(fullText, templateText)
        val out = File(runtimeDir(ctx), exploitTableName(model, release))
        out.writeText(explText)
        runCatching { out.setReadable(true, false) }
        return out to missing
    }

    data class KoPrep(val file: File?, val symbolCount: Int, val missing: List<String>)

    /** 只生成静态 KO 表。koFile 为 null 时返回空（动态路线不生成）。 */
    fun prepareKoOnly(
        ctx: android.content.Context,
        model: String,
        release: String,
        koFile: File?,
    ): KoPrep {
        val dir = runtimeDir(ctx)
        if (koFile == null || !koFile.exists()) {
            runCatching {
                dir.listFiles { f -> f.name.startsWith("ko_") }?.forEach { it.delete() }
            }
            return KoPrep(null, 0, emptyList())
        }
        val full = File(srcDir(ctx), fullTableName(model, release))
            .takeIf { it.exists() && it.length() > 1024 }
            ?: error("缺少完整表 ${fullTableName(model, release)}")
        val fullText = full.readText()
        val needed = readUndefinedSymbols(koFile)
        val (text, missing) = buildKoTable(fullText, needed)
        val out = File(dir, koTableName(model, release, koFile.name))
        out.writeText(text)
        runCatching { out.setReadable(true, false) }
        return KoPrep(out, needed.size, missing)
    }

    data class Prepared(
        val explFile: File,
        val koFile: File?,
        val explMissing: List<String>,
        val koMissing: List<String>,
        val koSymbolCount: Int,
    ) {
        val ok: Boolean get() = explMissing.isEmpty() && koMissing.isEmpty()
    }

    /**
     * 生成 `offsets-runtime/` 下的成品表。
     *
     * @param templateText 提权表模板（67 字段，符号部分会被完整表重算）
     * @param koFile       选静态时的 KO；动态路线传 null，则不生成 KO 表
     */
    fun prepareRuntime(
        ctx: android.content.Context,
        model: String,
        release: String,
        templateText: String,
        koFile: File?,
    ): Prepared {
        val full = File(srcDir(ctx), fullTableName(model, release))
            .takeIf { it.exists() && it.length() > 1024 }
            ?: error("缺少完整表 ${fullTableName(model, release)}")
        val fullText = full.readText()

        val (explText, explMissing) = buildExploitTable(fullText, templateText)
        val explOut = File(runtimeDir(ctx), exploitTableName(model, release))
        explOut.writeText(explText)
        runCatching { explOut.setReadable(true, false) }

        if (koFile == null) {
            // 动态路线：清掉上一轮可能残留的 KO 表，避免前置检查误判
            runCatching {
                runtimeDir(ctx).listFiles { f -> f.name.startsWith("ko_") }
                    ?.forEach { it.delete() }
            }
            return Prepared(explOut, null, explMissing, emptyList(), 0)
        }

        val needed = readUndefinedSymbols(koFile)
        val (koText, koMissing) = buildKoTable(fullText, needed)
        val koOut = File(runtimeDir(ctx), koTableName(model, release, koFile.name))
        koOut.writeText(koText)
        runCatching { koOut.setReadable(true, false) }
        return Prepared(explOut, koOut, explMissing, koMissing, needed.size)
    }
}
