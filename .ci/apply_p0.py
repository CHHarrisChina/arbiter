#!/usr/bin/env python3
"""应用 P0 修复（幂等，可重复运行）。

为什么不用 .patch：
  runner 上的 git 不支持 --ignore-cr-at-eol，而仓库里
  MainActivity.kt / chain.json 是 CRLF、ChainEngine.kt / ChainSession.kt 是 LF。
  直接改文本并保留每个文件原本的换行符，比打补丁稳且可读。

每次修改前都用锚点计数做断言（必须恰好出现 1 次），
锚点对不上就失败退出，不会默默改错地方。
"""

import sys
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent


def load(rel):
    p = ROOT / rel
    raw = p.read_bytes()
    crlf = b"\r\n" in raw
    text = raw.decode("utf-8")
    if crlf:
        text = text.replace("\r\n", "\n")
    return p, text, crlf


def save(p, text, crlf):
    data = text.replace("\r\n", "\n")
    if crlf:
        data = data.replace("\n", "\r\n")
    p.write_bytes(data.encode("utf-8"))


def apply(rel, pairs, marker):
    p, text, crlf = load(rel)
    if marker in text:
        print("跳过 %s（已应用）" % rel)
        return
    for old, new in pairs:
        n = text.count(old)
        if n != 1:
            print("::error file=%s::锚点出现 %d 次（应为 1）：%r" % (rel, n, old[:70]))
            sys.exit(1)
        text = text.replace(old, new)
    save(p, text, crlf)
    print("已修改 %s" % rel)


# ─────────────────────────────────────────────────────────────
# 1) MainActivity：动态路线判定改「模块数增量」
# ─────────────────────────────────────────────────────────────
MA = "app/src/main/java/com/Harris/DSH/Arbiter/MainActivity.kt"

ma_pairs = [
    (
        """                                    val awaitingArbv = java.util.concurrent.atomic.AtomicBoolean(false)""",
        """                                    val awaitingArbv = java.util.concurrent.atomic.AtomicBoolean(false)
                                    // 加载前的 /proc/modules 行数（基线）。-2 表示还没拿到。
                                    // 判「加载成功」不看模块叫什么名字 —— 各家管理器命名不统一
                                    // （MapleSU 是 maplesu_ultra_bridge），按名字匹配必然漏判。
                                    val arbvBase = java.util.concurrent.atomic.AtomicInteger(-2)
                                    val awaitingArbb = java.util.concurrent.atomic.AtomicBoolean(false)""",
    ),
    (
        """                                                if (n != null) {
                                                    arbvMod.set(n)
                                                    awaitingArbv.set(false)
                                                }
                                            }""",
        """                                                if (n != null) {
                                                    arbvMod.set(n)
                                                    awaitingArbv.set(false)
                                                }
                                            }
                                            // 解析基线模块数（---ARBB--- 之后一行）
                                            if (line.contains("---ARBB---")) {
                                                awaitingArbb.set(true)
                                            } else if (awaitingArbb.get()) {
                                                val b = line.trim().toIntOrNull()
                                                if (b != null) {
                                                    arbvBase.set(b)
                                                    awaitingArbb.set(false)
                                                }
                                            }""",
    ),
    (
        """                                                            kotlinx.coroutines.delay(1500)
                                                            kl.commands(env).forEach { c ->""",
        """                                                            kotlinx.coroutines.delay(1500)
                                                            // 下发前先记一次模块总数：之后只看「有没有变多」，
                                                            // 与模块叫什么名字无关。
                                                            ExploitRunner.writeRaw(
                                                                "echo '---ARBB---'; " +
                                                                    "grep -c '' /proc/modules 2>/dev/null || true"
                                                            )
                                                            kotlinx.coroutines.delay(600)
                                                            kl.commands(env).forEach { c ->""",
    ),
    (
        """                                                                ExploitRunner.writeRaw(
                                                                    "echo '---ARBV---'; " +
                                                                        "grep -cE 'kernelsu|kpm|ksu' " +
                                                                        "/proc/modules 2>/dev/null || true"
                                                                )
                                                                kotlinx.coroutines.delay(2000)
                                                                val n = arbvMod.get()
                                                                if (n > 0) { koOk = true; break }
                                                                logWrite("  验证 $i/10：模块数=${if (n < 0) "未回" else n}")""",
        """                                                                ExploitRunner.writeRaw(
                                                                    "echo '---ARBV---'; " +
                                                                        "grep -c '' /proc/modules 2>/dev/null || true"
                                                                )
                                                                kotlinx.coroutines.delay(2000)
                                                                val n = arbvMod.get()
                                                                val base = arbvBase.get()
                                                                // 比基线多出任何一条就算加载成功。
                                                                // 不再按模块名匹配：MapleSU 的模块叫
                                                                // maplesu_ultra_bridge，老正则永远匹配不上。
                                                                if (base >= 0 && n > base) { koOk = true; break }
                                                                logWrite(
                                                                    "  验证 $i/10：模块数=${if (n < 0) "未回" else n}" +
                                                                        " 基线=${if (base < 0) "未回" else base}"
                                                                )""",
    ),
]

# ─────────────────────────────────────────────────────────────
# 2) ChainEngine：偏移表回落路径
# ─────────────────────────────────────────────────────────────
CE = "app/src/main/java/com/Harris/DSH/Arbiter/chainrunner/ChainEngine.kt"

ce_old = """    /** 读取偏移表文本（走 env 传给 SO，不落盘）。 */
    fun readOffsets(ctx: Context, cfg: Config): String {
        // 优先用调用方按内核精确挑出来的那份；
        // 只有没喂的时候才回落到 assets 里的固定基线表
        cfg.offsetsText?.let { return it }
        return ctx.assets.open(cfg.offsetsAssetName).bufferedReader().use { it.readText() }
    }"""

ce_new = """    /** 链资产目录 `chains/<编号>/<平台>`，与 [prepareKo] 用的是同一套拼法。 */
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
            "偏移表 ${cfg.offsetsAssetName} 找不到，已试过：\\n" +
                candidates.joinToString("\\n") { "  - $it" }
        )
    }"""

# ─────────────────────────────────────────────────────────────
# 3) ChainSession：死判据字符串
# ─────────────────────────────────────────────────────────────
CS = "app/src/main/java/com/Harris/DSH/Arbiter/chainrunner/ChainSession.kt"

cs_old = '    private const val MARK_KO_OK = "KSU_LOAD_PASS"'
cs_new = """    /**
     * KO 加载成功。
     *
     * 不能用 `KSU_LOAD_PASS`：App 层无条件设 `ARB_SKIP_KO=1`，
     * SO 只会打印 `KSU_LOAD_SKIP`，那条分支永远走不到。
     * 现在的真实信号来自 libarbkold 的 `KO_LOAD_PASS`。
     */
    private const val MARK_KO_OK = "KO_LOAD_PASS"""

# ─────────────────────────────────────────────────────────────
# 4) chain.json：judge.koSuccess
# ─────────────────────────────────────────────────────────────
CJ = "app/src/main/assets/chains/98260/gki/chain.json"

cj_old = '"koSuccess": [\n      "KSU_LOAD_PASS"\n    ]'
cj_new = '"koSuccess": [\n      "KO_LOAD_PASS"\n    ]'


def main():
    apply(MA, ma_pairs, "arbvBase")
    apply(CE, [(ce_old, ce_new)], "private fun chainAssetDir")
    apply(CS, [(cs_old, cs_new)], 'MARK_KO_OK = "KO_LOAD_PASS"')
    apply(CJ, [(cj_old, cj_new)], '"KO_LOAD_PASS"')
    print("完成")


def one():
    apply(MA, ma_pairs, "arbvBase")
    apply(CE, [(ce_old, ce_new)], "private fun chainAssetDir")
    apply(CS, [(cs_old, cs_new)], 'MARK_KO_OK = "KO_LOAD_PASS"')
    apply(CJ, [(cj_old, cj_new)], '"KO_LOAD_PASS"')
    print("完成")


one()
