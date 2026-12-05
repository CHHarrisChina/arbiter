package com.Harris.DSH.Arbiter.chainrunner

import android.content.Context
import com.Harris.DSH.Arbiter.manager.StaticManagerCatalog
import java.io.File

/**
 * KO 资产的分层存放 —— **两类 KO 绝不能混**。
 *
 * ## 为什么必须分区
 *
 * | 类别 | 来源 | 适用范围 | 换链之后 |
 * |---|---|---|---|
 * | **通用 KO** | 管理器自己用 DDK 编的标准内核模块 | (管理器 × KMI) | 仍然可用 |
 * | **专用链 KO** | 针对自研 SoC 特殊链魔改的 | 只对那条链成立 | 直接作废 |
 *
 * ## ⭐ 关键认知：标准 KO 与「链」无关（2026-12-05 用户定稿）
 *
 * 一份 `SukiSU-Nova` 的官方 KO，本质是**标准 GKI 内核模块**，
 * 在 98260、64560、43499、以及将来的 99491 这些**通用链**上都能用。
 *
 * 它绑定的只有两个维度：**管理器 × KMI**。
 *
 * 真正需要独立存放的，是**非标准设备**（玄戒 O1、海思麒麟）的特殊提权链，
 * 那些链自带魔改内核，符号布局不走 AOSP 惯例，必须单独打包。
 *
 * 所以 `dedicated/` 下**不存在** `cve-2026-98260` 这类通用链目录。
 *
 * ## 布局
 *
 * ```
 * files/ko/
 *   generic/<管理器包名>/<管理器名>-<版本>-<KMI>.ko     ← 标准 KO，通用链共用
 *   dedicated/<特殊链id>/<魔改名>-<KMI>.ko             ← 只给玄戒 / 麒麟
 * ```
 *
 * 文件名必须带管理器名：五家管理器的主 KO 模块名都叫 `kernelsu`，
 * 文件若也统一叫 `kernelsu.ko`，脱离目录就完全分不清；而且 MapleSU 的
 * 模块名其实是 `maplesu_ultra_bridge`，叫 `kernelsu.ko` 名不副实。
 *
 * ## ⚠️ 千万不要混淆的两个「文件名」
 *
 * | 层 | 路径 | 可否改动 |
 * |---|---|---|
 * | **资产层**（本对象管的） | `files/ko/generic/...` | 可改，命名规范见上 |
 * | **投放层**（给管理器的） | `/data/adb/ksu/kmi-modules/<KMI>_kernelsu.ko` | **绝对不能改** |
 *
 * 投放层的名字由管理器 userspace 写死（XEC 的 libxeccli.so、Nova 的
 * libluhetuvuni.so 都按 `<KMI>_kernelsu.ko` 找）。改了就动态路线全废。
 * 两者的映射见 [KoRouteExecutor.KO_DIR] 与 [ChainEngine]。
 */
object KoStore {

    /** 盘上根目录：`files/ko` */
    fun root(ctx: Context): File = File(ctx.filesDir, "ko").apply { mkdirs() }

    /* ---------------- 通用：按 管理器 × KMI 分区 ---------------- */

    /** 某管理器的资产目录：`files/ko/generic/<包名>/` */
    fun genericManagerDir(ctx: Context, pkg: String): File =
        File(root(ctx), "generic/$pkg").apply { mkdirs() }

    /**
     * 某管理器在指定 KMI 下的 KO 落地路径。
     *
     * 返回 null 表示该管理器不在静态支持清单里 —— 不猜、不回退。
     */
    fun genericKo(ctx: Context, pkg: String, kmi: String): File? {
        val s = StaticManagerCatalog.find(pkg) ?: return null
        return File(genericManagerDir(ctx, pkg), StaticManagerCatalog.koFileName(s, kmi))
    }

    /** 已就位的某管理器的 KO 文件列表。 */
    fun genericKoFiles(ctx: Context, pkg: String): List<File> =
        runCatching {
            genericManagerDir(ctx, pkg).listFiles()
                ?.filter { it.isFile && it.name.endsWith(".ko", true) }
                ?.sortedBy { it.name } ?: emptyList()
        }.getOrDefault(emptyList())

    /** 本机沙盒里已经铺好了哪些 KMI（按管理器）。 */
    fun availableKmis(ctx: Context, pkg: String): List<String> {
        val s = StaticManagerCatalog.find(pkg) ?: return emptyList()
        val dir = genericManagerDir(ctx, pkg)
        return StaticManagerCatalog.KO_KMIS.filter { kmi ->
            File(dir, StaticManagerCatalog.koFileName(s, kmi)).isFile
        }
    }

    /* ---------------- 专用链：只给自研 SoC ---------------- */

    /**
     * 特殊链的专属目录：`files/ko/dedicated/<chainId>/`
     *
     * `chainId` 只允许非标准设备的链，如 `xring-98260` / `kirin-99491`。
     * 通用链（`cve-2026-98260` 等）**不应**出现在这里。
     */
    fun dedicatedDir(ctx: Context, chainId: String): File =
        File(root(ctx), "dedicated/$chainId").apply { mkdirs() }

    fun dedicatedKo(ctx: Context, chainId: String, fileName: String): File =
        File(dedicatedDir(ctx, chainId), fileName)

    /* ---------------- 从 assets 部署 ---------------- */

    /**
     * 把某个管理器的 8 档 KO 全部播种到私有目录。
     *
     * 8 个 KMI 一次全铺下去：磁盘上约 5 MB，换来的是「换设备不用重新打包」。
     * 已存在且非空就跳过 —— 这个目录会被 root 读取，不要每次启动都重写。
     *
     * @return 播种成功的 KMI 个数
     */
    fun seedGenericFromAssets(ctx: Context, pkg: String): Int {
        val s = StaticManagerCatalog.find(pkg) ?: return 0
        var n = 0
        for (kmi in StaticManagerCatalog.KO_KMIS) {
            val asset = StaticManagerCatalog.koAssetPath(s, kmi)
            val dest = File(genericManagerDir(ctx, pkg), StaticManagerCatalog.koFileName(s, kmi))
            val ok = runCatching {
                if (!dest.exists() || dest.length() == 0L) {
                    ctx.assets.open(asset).use { input ->
                        dest.outputStream().use { out -> input.copyTo(out) }
                    }
                }
                runCatching { dest.setReadable(true, false) }
                dest.exists() && dest.length() > 0
            }.getOrDefault(false)
            if (ok) n++
        }
        return n
    }

    /**
     * 把 assets 里**所有**管理器的通用 KO 一次性铺到私有沙盒。
     *
     * 在 App 启动时就调，而不是等到走静态路线才调 —— 用户打开「静态支持」列表
     * 就该看到本机沙盒里真实躺着哪些档，而不是等选了才铺。
     *
     * @return 铺好的 (管理器包名 → KMI 个数) 映射
     */
    fun seedAllGenericFromAssets(ctx: Context): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        for (s in StaticManagerCatalog.SUPPORTS) {
            val n = seedGenericFromAssets(ctx, s.pkg)
            if (n > 0) out[s.pkg] = n
        }
        return out
    }

    /** 沙盒里当前实际就位的通用 KO 概览（供 UI 显示真实状态）。 */
    fun genericInventory(ctx: Context): Map<String, List<String>> {
        val out = LinkedHashMap<String, List<String>>()
        for (s in StaticManagerCatalog.SUPPORTS) {
            val kmis = availableKmis(ctx, s.pkg)
            if (kmis.isNotEmpty()) out[s.pkg] = kmis
        }
        return out
    }

    /**
     * 把打包装进 APK 的 KO 解到指定位置。
     *
     * 已存在且非空就跳过 —— 这个目录会被 root 读过，不要每次启动都重写。
     */
    fun install(ctx: Context, assetPath: String, dest: File): File? = runCatching {
        if (!dest.exists() || dest.length() == 0L) {
            dest.parentFile?.mkdirs()
            ctx.assets.open(assetPath).use { input ->
                dest.outputStream().use { out -> input.copyTo(out) }
            }
        }
        runCatching { dest.setReadable(true, false) }
        dest
    }.getOrNull()

    /* ---------------- 盘点 ---------------- */

    /** 已就位的 KO 清单，供 UI 展示「这台机器上现在有什么」。 */
    fun inventory(ctx: Context): List<File> =
        runCatching {
            root(ctx).walkTopDown().filter { it.isFile && it.name.endsWith(".ko") }.toList()
        }.getOrDefault(emptyList())
}
