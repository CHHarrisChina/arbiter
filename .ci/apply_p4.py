#!/usr/bin/env python3
"""P4：Shevery 15.x 的授权查询兼容（幂等）。

症状：Shevery 已装且授权，但 ShellRouter 把它筛掉，终端回落 Shizuku。
已知：包名正确，版本 15.0.r1102，而依赖的 API 坐标是 14.6.4。

两道门里：
  ① 包是否装着 —— 已确认通过
  ② `pingBinder() && isGranted()` —— 15.x 可能改了/删了 isGranted，
     调用抛异常后 runCatching 吞成 false，于是整家被筛掉。

修法：区分「明确说没授权」和「根本查不了」：
  - isGranted 返回 false  → 尊重它（确实未授权）
  - isGranted 抛异常      → 当作已授权，交给 open() 去验证真实能力
"""

import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
SI = "app/src/main/java/com/Harris/DSH/Arbiter/shell/ShellImplementations.kt"

OLD = """    override fun isAvailable(): Boolean = runCatching {
        com.hamondev.shevery.api.SheveryPrivilege.pingBinder() &&
            com.hamondev.shevery.api.SheveryPrivilege.isGranted()
    }.getOrDefault(false)"""

NEW = """    override fun isAvailable(): Boolean = runCatching {
        if (!com.hamondev.shevery.api.SheveryPrivilege.pingBinder()) return false
        // 区分两件事：
        //   isGranted() 返回 false  → 确实未授权，尊重它；
        //   isGranted() 抛异常      → 多半是 15.x 改了/删了这个方法，
        //                            不能因此把整家筛掉，交给 open() 去验证。
        runCatching { com.hamondev.shevery.api.SheveryPrivilege.isGranted() }
            .getOrDefault(true)
    }.getOrDefault(false)"""


def main():
    p = ROOT / SI
    raw = p.read_bytes()
    crlf = b"\r\n" in raw
    text = raw.decode("utf-8")
    if crlf:
        text = text.replace("\r\n", "\n")

    if "15.x 改了/删了这个方法" in text:
        print("跳过 %s（已应用）" % SI)
        return

    n = text.count(OLD)
    if n != 1:
        print("::error file=%s::锚点出现 %d 次（应为 1）" % (SI, n))
        raise SystemExit(1)

    text = text.replace(OLD, NEW)
    data = text.replace("\r\n", "\n")
    if crlf:
        data = data.replace("\n", "\r\n")
    p.write_bytes(data.encode("utf-8"))
    print("已修改 %s" % SI)


main()
