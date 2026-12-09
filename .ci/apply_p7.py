#!/usr/bin/env python3
"""P7：静态路线两张表在「选路线」阶段一起生成（幂等）。

原本：选路线只筛提权表，KO 表拖到「开始提权」后的前置检查才筛。
后果：点提权后才解析 KO + 筛符号，慢；而且失败时用户已经进入执行流程。

改成：静态路线下，两张表都在覆盖层里生成完才开链选择器。
任何一张失败都在这一步报出来，不拖到后面。
"""

import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
MA = "app/src/main/java/com/Harris/DSH/Arbiter/MainActivity.kt"

OLD = """                                com.Harris.DSH.Arbiter.chainrunner.OffsetTableFilter
                                    .prepareExploitOnly(
                                        ctx, model, release,
                                        java.io.File(tpl.path).readText(),
                                    )
                            }"""

NEW = """                                com.Harris.DSH.Arbiter.chainrunner.OffsetTableFilter
                                    .prepareExploitOnly(
                                        ctx, model, release,
                                        java.io.File(tpl.path).readText(),
                                    )
                                // 静态路线：KO 表也在这一步筛好，别拖到「开始提权」之后。
                                // 这样两张表任何一张生成失败，都会在覆盖层里当场报出来，
                                // 而不是等用户点了提权才发现。
                                if (!execDynamic) {
                                    val pkg = execManager
                                    val kmi = localKmi
                                    if (pkg != null && kmi != null) {
                                        val ko = com.Harris.DSH.Arbiter.chainrunner.KoStore
                                            .genericKo(ctx, pkg, kmi)
                                        if (ko == null || !ko.exists()) {
                                            error("管理器 $pkg 在 $kmi 档没有 KO")
                                        }
                                        val prep = com.Harris.DSH.Arbiter.chainrunner
                                            .OffsetTableFilter.prepareKoOnly(ctx, model, release, ko)
                                        if (prep.missing.isNotEmpty()) {
                                            error(
                                                "KO 表缺 ${prep.missing.size} 个符号：" +
                                                    prep.missing.take(3).joinToString()
                                            )
                                        }
                                    }
                                }
                            }"""

OLD_MSG = """                            tableReady = true
                            tablePrepMsg = "提权表已就绪"""

NEW_MSG = """                            tableReady = true
                            tablePrepMsg =
                                if (execDynamic) "提权表已就绪" else "提权表 + KO 表已就绪"""


def main():
    p = ROOT / MA
    raw = p.read_bytes()
    crlf = b"\r\n" in raw
    t = raw.decode("utf-8")
    if crlf:
        t = t.replace("\r\n", "\n")

    if "KO 表也在这一步筛好" in t:
        print("跳过 %s（已应用）" % MA)
        return

    for old, new, tag in ((OLD, NEW, "gen"), (OLD_MSG, NEW_MSG, "msg")):
        n = t.count(old)
        if n != 1:
            print("::error file=%s::锚点[%s]出现 %d 次（应为 1）" % (MA, tag, n))
            sys.exit(1)
        t = t.replace(old, new)

    d = t.replace("\r\n", "\n")
    if crlf:
        d = d.replace("\n", "\r\n")
    p.write_bytes(d.encode("utf-8"))
    print("已修改 %s" % MA)


main()
