#!/usr/bin/env python3
"""应用 P0 修复（幂等，可重复运行）。

为什么不用 .patch：
  runner 上的 git 不支持 --ignore-cr-at-eol，而仓库里
  MainActivity.kt / chain.json 是 CRLF、其余是 LF。
  直接改文本并保留每个文件原本的换行符，比打补丁稳。

每处修改都带锚点断言；锚点对不上就失败退出，不会默默改错地方。
本版本修复了上一轮把 ChainSession 结尾引号弄丢的问题，
并且会把已经被改坏的那一行自动纠正回来。
"""

import re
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
        "                                    val awaitingArbv = java.util.concurrent.atomic.AtomicBoolean(false)",
        "                                    val awaitingArbv = java.util.concurrent.atomic.AtomicBoolean(false)\n"
        "                                    // 加载前的 /proc/modules 行数（基线）。-2 表示还没拿到。\n"
        "                                    // 判「加载成功」不看模块叫什么名字 —— 各家管理器命名不统一\n"
        "                                    // （MapleSU 是 maplesu_ultra_bridge），按名字匹配必然漏判。\n"
        "                                    val arbvBase = java.util.concurrent.atomic.AtomicInteger(-2)\n"
        "                                    val awaitingArbb = java.util.concurrent.atomic.AtomicBoolean(false)",
    ),
    (
        "                                                if (n != null) {\n"
        "                                                    arbvMod.set(n)\n"
        "                                                    awaitingArbv.set(false)\n"
        "                                                }\n"
        "                                            }",
        "                                                if (n != null) {\n"
        "                                                    arbvMod.set(n)\n"
        "                                                    awaitingArbv.set(false)\n"
        "                                                }\n"
        "                                            }\n"
        "                                            // 解析基线模块数（---ARBB--- 之后一行）\n"
        "                                            if (line.contains(\"---ARBB---\")) {\n"
        "                                                awaitingArbb.set(true)\n"
        "                                            } else if (awaitingArbb.get()) {\n"
        "                                                val b = line.trim().toIntOrNull()\n"
        "                                                if (b != null) {\n"
        "                                                    arbvBase.set(b)\n"
        "                                                    awaitingArbb.set(false)\n"
        "                                                }\n"
        "                                            }",
    ),
    (
        "                                                            kotlinx.coroutines.delay(1500)\n"
        "                                                            kl.commands(env).forEach { c ->",
        "                                                            kotlinx.coroutines.delay(1500)\n"
        "                                                            // 下发前先记一次模块总数：之后只看「有没有变多」，\n"
        "                                                            // 与模块叫什么名字无关。\n"
        "                                                            ExploitRunner.writeRaw(\n"
        "                                                                \"echo '---ARBB---'; \" +\n"
        "                                                                    \"grep -c '' /proc/modules 2>/dev/null || true\"\n"
        "                                                            )\n"
        "                                                            kotlinx.coroutines.delay(600)\n"
        "                                                            kl.commands(env).forEach { c ->",
    ),
    (
        "                                                                ExploitRunner.writeRaw(\n"
        "                                                                    \"echo '---ARBV---'; \" +\n"
        "                                                                        \"grep -cE 'kernelsu|kpm|ksu' \" +\n"
        "                                                                        \"/proc/modules 2>/dev/null || true\"\n"
        "                                                                )\n"
        "                                                                kotlinx.coroutines.delay(2000)\n"
        "                                                                val n = arbvMod.get()\n"
        "                                                                if (n > 0) { koOk = true; break }\n"
        "                                                                logWrite(\"  验证 $i/10：模块数=${if (n < 0) \"未回\" else n}\")",
        "                                                                ExploitRunner.writeRaw(\n"
        "                                                                    \"echo '---ARBV---'; \" +\n"
        "                                                                        \"grep -c '' /proc/modules 2>/dev/null || true\"\n"
        "                                                                )\n"
        "                                                                kotlinx.coroutines.delay(2000)\n"
        "                                                                val n = arbvMod.get()\n"
        "                                                                val base = arbvBase.get()\n"
        "                                                                // 比基线多出任何一条就算加载成功。\n"
        "                                                                // 不再按模块名匹配：MapleSU 的模块叫\n"
        "                                                                // maplesu_ultra_bridge，老正则永远匹配不上。\n"
        "                                                                if (base >= 0 && n > base) { koOk = true; break }\n"
        "                                                                logWrite(\n"
        "                                                                    \"  验证 $i/10：模块数=${if (n < 0) \"未回\" else n}\" +\n"
        "                                                                        \" 基线=${if (base < 0) \"未回\" else base}\"\n"
        "                                                                )",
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
#    ⚠️ 上一版这里把结尾引号弄丢了（三引号字符串以 " 结尾），
#       导致 ChainSession.kt:59 语法错。现在整行重写，
#       并且能自动修复已经被改坏的那一行。
# ─────────────────────────────────────────────────────────────
CS = "app/src/main/java/com/Harris/DSH/Arbiter/chainrunner/ChainSession.kt"

CS_LINE_OK = '    private const val MARK_KO_OK = "KO_LOAD_PASS"'
CS_DOC = (
    "    /**\n"
    "     * KO 加载成功。\n"
    "     *\n"
    "     * 不能用 `KSU_LOAD_PASS`：App 层无条件设 `ARB_SKIP_KO=1`，\n"
    "     * SO 只会打印 `KSU_LOAD_SKIP`，那条分支永远走不到。\n"
    "     * 现在的真实信号来自 libarbkold 的 `KO_LOAD_PASS`。\n"
    "     */\n"
)


def fix_chain_session():
    p, text, crlf = load(CS)
    has_good = 'MARK_KO_OK = "KO_LOAD_PASS"' in text
    has_kdoc = "KO 加载成功。" in text
    if has_good and has_kdoc:
        print("跳过 %s（已应用）" % CS)
        return

    new_text, n = re.subn(
        r"(?m)^[ \t]*private const val MARK_KO_OK = .*$", CS_LINE_OK, text
    )
    if n != 1:
        print("::error file=%s::MARK_KO_OK 行出现 %d 次（应为 1）" % (CS, n))
        sys.exit(1)
    if not has_kdoc:
        new_text = new_text.replace(CS_LINE_OK, CS_DOC + CS_LINE_OK, 1)
    save(p, new_text, crlf)
    print("已修改 %s" % CS)


# ─────────────────────────────────────────────────────────────
# 4) chain.json：judge.koSuccess
# ─────────────────────────────────────────────────────────────
CJ = "app/src/main/assets/chains/98260/gki/chain.json"

cj_old = '"koSuccess": [\n      "KSU_LOAD_PASS"\n    ]'
cj_new = '"koSuccess": [\n      "KO_LOAD_PASS"\n    ]'


apply(MA, ma_pairs, "arbvBase")
apply(CE, [(ce_old, ce_new)], "private fun chainAssetDir")
fix_chain_session()
apply(CJ, [(cj_old, cj_new)], '"KO_LOAD_PASS"')
print("完成")
