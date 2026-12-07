#!/usr/bin/env python3
"""P1：特殊链强制静态（幂等）。

规则：玄戒 O1 / 海思麒麟这类自研 SoC 的特殊链，只能走静态加载 ——
它们的 KO 是该链专属的魔改版，late-load 只能触发加载、
没法把文件投放到管理器期望的位置。

两层落实：
  1. 界面：选中特殊链时强制切静态，并且「动态」按钮点了不生效；
  2. 领域层：ChainEngine.prepareKo 再拦一道，界面绕不过。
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


MA = "app/src/main/java/com/Harris/DSH/Arbiter/MainActivity.kt"
CE = "app/src/main/java/com/Harris/DSH/Arbiter/chainrunner/ChainEngine.kt"

ma_pairs = [
    (
        "                                showChainPicker = false\n"
        "                                selectedChain = meta",
        "                                showChainPicker = false\n"
        "                                selectedChain = meta\n"
        "                                // 特殊链只支持静态：选中即强制切过去。\n"
        "                                // 它的 KO 是该链专属的魔改版，late-load 投不进去。\n"
        "                                if (meta.id.startsWith(\"dedicated:\")) execDynamic = false",
    ),
    (
        "                ) { execDynamic = true }",
        "                ) {\n"
        "                    // 特殊链只支持静态，点「动态」不生效\n"
        "                    if (selectedChain?.id?.startsWith(\"dedicated:\") != true) execDynamic = true\n"
        "                }",
    ),
]

ce_pairs = [
    (
        "        val chain = ChainCatalog.find(cfg.chainId)\n"
        "        val isGeneric = chain == null || chain.scope == ChainCatalog.Scope.Generic",
        "        val chain = ChainCatalog.find(cfg.chainId)\n"
        "        val isGeneric = chain == null || chain.scope == ChainCatalog.Scope.Generic\n"
        "\n"
        "        // 特殊链（玄戒 O1 / 海思麒麟这类自研 SoC）只支持静态：\n"
        "        // 它们的 KO 是该链专属的魔改版，late-load 只能触发加载、\n"
        "        // 没法把文件投放到管理器期望的位置。\n"
        "        // 界面已强制切静态，这里再拦一道，防止状态不同步绕过去。\n"
        "        if (!isGeneric && cfg.dynamic) {\n"
        "            error(\n"
        "                \"特殊链（${cfg.chainId}）只支持静态加载：需要专属 KO，\" +\n"
        "                    \"late-load 无法投放，请改选「静态」\"\n"
        "            )\n"
        "        }",
    ),
]

apply(MA, ma_pairs, "特殊链只支持静态")
apply(CE, ce_pairs, "特殊链（${cfg.chainId}）只支持静态加载")
print("完成")
