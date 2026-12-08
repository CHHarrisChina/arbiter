#!/usr/bin/env python3
"""P2：补上 Shevery 一次性执行器的初始化（幂等）。

症状：明明装的是 Shevery，终端却走 Shizuku。

原因：`SheveryShellExecutor` 靠 `connectFast(ctx)` 建立连接，
而它的 `init(ctx)` 从来没被调用（MainActivity 里全文搜不到
SheveryShellExecutor 这个符号，只调了 ShizukuExecutor.init）。
ctx 为空 → ensureConnected() 直接返回 → execFast 未连上 → 返回空串
→ 探测拿不到 ARBOK_PROBE → 当作不可用 → 回落到 Shizuku。

修法：在 onCreate 里与 ShizukuExecutor.init 并排补一行。
"""

import sys
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
MA = "app/src/main/java/com/Harris/DSH/Arbiter/MainActivity.kt"

OLD = "        runCatching { ShizukuExecutor.init(this) }"
NEW = (
    "        runCatching { ShizukuExecutor.init(this) }\n"
    "        // Shevery 的一次性执行器也需要 applicationContext：\n"
    "        // 它靠 connectFast(ctx) 建立连接，没有 ctx 就直接调 execFast，\n"
    "        // 结果是「binder 在线、已授权，但返回空」——\n"
    "        // 探测永远失败，于是终端明明想用 Shevery，却回落到 Shizuku。\n"
    "        runCatching { SheveryShellExecutor.init(this) }"
)


def main():
    p = ROOT / MA
    raw = p.read_bytes()
    crlf = b"\r\n" in raw
    text = raw.decode("utf-8")
    if crlf:
        text = text.replace("\r\n", "\n")

    if "SheveryShellExecutor.init" in text:
        print("跳过 %s（已应用）" % MA)
        return

    n = text.count(OLD)
    if n != 1:
        print("::error file=%s::锚点出现 %d 次（应为 1）" % (MA, n))
        sys.exit(1)

    text = text.replace(OLD, NEW)
    data = text.replace("\r\n", "\n")
    if crlf:
        data = data.replace("\n", "\r\n")
    p.write_bytes(data.encode("utf-8"))
    print("已修改 %s" % MA)


main()
