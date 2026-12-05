package com.Harris.DSH.Arbiter.chainrunner

import android.content.Context
import java.io.File

/**
 * KO 资产的分层存放 —— **两类 KO 绝不能混**。
 *
 * ## 为什么必须分区
 *
 * | 类别 | 来源 | 适用范围 | 换链之后 |
 * |---|---|---|---|
 * | **通用 KO** | 管理器自己用 DDK 编的 | (管理器包名 × KMI) | 仍然可用 |
 * | **专用链 KO** | 针对某条链魔改的 | 只对那条链成立 | 直接作废 |
 *
 * 拿玄戒的魔改 KO 去给通用管理器加载，或者拿官方 kernelsu.ko 去跑茶叶的链，
 * 都不是「可能不支持」，而是**加载后崩内核**。
 * 所以盘上必须是两个平行空间，任何查找路径都不允许跨区回退。
 *
 * ## 布局
 *
 * ```
 * files/ko/
 *   generic/<pkg>/<kmi>/kernelsu.ko      ← 通用管理器 KO（可按需下载/导入）
 *   dedicated/<chainId>/<file>.ko        ← 专用链魔改 KO（随 App 打包）
 * ```
 *
 * `chainId` 统一用「平台-CVE」（`prague-98260` / `violin-99491`），
 * 与 [ChainCatalog] 的 id 对齐，不再引入第二套命名。
 *
 * ## 什么时候用哪个
 *
 * - 走**动态路线**（管理器 late-load）：不需要这里的任何东西，ksud 自带 KO
 * - 走**静态路线 + 通用链**：用 [genericKo]，由用户提供对应 KMI 的官方 KO
 * - 走**静态路线 + 专用链**（茶叶 L1/L3、玄戒 L2/L4）：用 [dedicatedKo]
 */
object KoStore {

    /** 盘上根目录：`files/ko` */
    fun root(ctx: Context): File = File(ctx.filesDir, "ko").apply { mkdirs() }

    /* ---------------- 通用：按 管理器 × KMI 分区 ---------------- */

    fun genericDir(ctx: Context, pkg: String, kmi: String): File =
        File(root(ctx), "generic/$pkg/$kmi").apply { mkdirs() }

    /** 通用 KO 的落地文件。同名固定为 `kernelsu.ko`，避免同名混淆。 */
    /* ---------------- 通用：扁平存放，文件名即元数据 ---------------- */

    /**
     * 静态 KO 的命名规范：`<前缀>-<管理器版本>-<KMI>.ko`
     *
     * 例：`kernelsu-3.3.1-android16-6.12.ko`
     *
     * ## 为什么用文件名而不是目录分层
     *
     * 版本 × KMI 是 8 × N 的组合（官方 KSU 3 个版本就是 24 个文件），
     * 目录会变成 `pkg/version/kmi/file` 四层深，而且同一版本下的 KMI
     * 目录里全是同名 `kernelsu.ko`，找起来完全看不出版本差异。
     *
     * 用文件名编码后：
     *  - 目录扁平，一眼能看全这台设备上有哪些档
     *  - 用户手动丢文件进来也不容易放错位置
     *  - App 层按 (前缀, 已装版本, 本机 KMI) 拼名字查找，找不到就明确拒绝，
     *    **不会跨版本回退**（跨版本必被管理器拒绝：提示需要更新内核）
     *
     * 前缀由 [StaticManagerCatalog.Support] 显式给出，不从包名猜。
     */
    fun staticKoName(prefix: String, version: String, kmi: String): String =
        "$prefix-${version.trim()}-${kmi.trim()}.ko"

    /** 通用 KO 的扁平目录：`files/ko/generic/` */
    fun genericDir(ctx: Context): File = File(root(ctx), "generic").apply { mkdirs() }

    /**
     * 按 (前缀, 版本, KMI) 精确查找静态 KO。
     *
     * 三者必须完全匹配 —— 少任何一维都不回退，宁可拒绝也不拿错的 KO 去加载。
     */
    fun staticKo(ctx: Context, prefix: String, version: String, kmi: String): File? =
        File(genericDir(ctx), staticKoName(prefix, version, kmi)).takeIf { it.isFile }

    fun genericKo(ctx: Context, pkg: String, kmi: String): File =
        File(genericDir(ctx, pkg, kmi), "kernelsu.ko")

    /* ---------------- 专用链：一条链一个独立目录 ---------------- */

    fun dedicatedDir(ctx: Context, chainId: String): File =
        File(root(ctx), "dedicated/$chainId").apply { mkdirs() }

    fun dedicatedKo(ctx: Context, chainId: String, fileName: String): File =
        File(dedicatedDir(ctx, chainId), fileName)

    /* ---------------- 从 assets 部署 ---------------- */

    /**
     * 把打包在 `assets/ko/generic/<pkg>/<kmi>/kernelsu.ko` 的通用 KO 播种到私有目录。
     *
     * 8 个 KMI 一次全铺下去：磁盘上只有 5 MB 左右，换来的是「换设备不用重新打包」。
     * 已存在且非空就跳过——这个目录 root 会读，不要每次启动都重写。
     *
     * @return 播种成功的 KMI 个数
     */
    fun seedGenericFromAssets(ctx: Context, pkg: String): Int {
        var n = 0
        val kmis = runCatching {
            ctx.assets.list("ko/generic/$pkg")?.toList() ?: emptyList()
        }.getOrDefault(emptyList())
        for (kmi in kmis) {
            val asset = "ko/generic/$pkg/$kmi/kernelsu.ko"
            val dest = genericKo(ctx, pkg, kmi)
            val ok = runCatching {
                if (!dest.exists() || dest.length() == 0L) {
                    dest.parentFile?.mkdirs()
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

    /** 本机私有目录里已经铺好了哪些 KMI。 */
    fun availableKmis(ctx: Context, pkg: String): List<String> =
        runCatching {
            File(root(ctx), "generic/$pkg").listFiles()
                ?.filter { it.isDirectory && File(it, "kernelsu.ko").isFile }
                ?.map { it.name }?.sorted() ?: emptyList()
        }.getOrDefault(emptyList())

    /**
     * 把 assets 里**所有**管理器的通用 KO 一次性铺到私有沙盒。
     *
     * 在 App 启动时就调，而不是等到走静态路线才调 —— 用户打开「静态支持」列表
     * 就该看到本机沙盒里真实躺着哪些档，而不是等选了才铺。
     *
     * 布局（两类绝不混放）：
     * ```
     * files/ko/generic/<管理器包名>/<kmi>/kernelsu.ko     通用：按管理器 × KMI
     * files/ko/dedicated/<chainId>/<file>.ko              专用：按链 id
     * ```
     *
     * @return 铺好的 (管理器包名 → KMI 个数) 映射
     */
    fun seedAllGenericFromAssets(ctx: Context): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        val pkgs = runCatching { ctx.assets.list("ko/generic")?.toList() }.getOrNull()
            ?: return out
        for (pkg in pkgs.sorted()) {
            val n = seedGenericFromAssets(ctx, pkg)
            if (n > 0) out[pkg] = n
        }
        return out
    }

    /** 沙盒里当前实际就位的通用 KO 概览（供 UI 显示真实状态）。 */
    fun genericInventory(ctx: Context): Map<String, List<String>> = runCatching {
        val genericRoot = File(root(ctx), "generic")
        genericRoot.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name }
            ?.associate { pkg ->
                pkg.name to (pkg.listFiles()
                    ?.filter { p -> p.isDirectory && File(p, "kernelsu.ko").isFile }
                    ?.map { it.name }?.sorted() ?: emptyList())
            } ?: emptyMap()
    }.getOrDefault(emptyMap())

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
