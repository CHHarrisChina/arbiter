#!/usr/bin/env python3
"""P5：通道状态行把「不可用原因」也显示出来（幂等）。

现状：只要有一家能用，界面就只写「通道：Shizuku」，
把别家为什么被筛掉的理由吞了 —— 排查时完全看不到。

改成：能用的列在前面，不可用的带原因列在后面。
"""

import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
MA = "app/src/main/java/com/Harris/DSH/Arbiter/MainActivity.kt"

OLD = '''            val channelInfo = if (mode == TerminalMode.AdbShell) {
                val p = com.Harris.DSH.Arbiter.shell.ShellRouter.probe()
                if (p.available.isNotEmpty()) "通道：" + p.available.joinToString(" / ")
                else p.unavailable.joinToString("；") { "${it.first} ${it.second}" }
            } else ""'''

NEW = '''            val channelInfo = if (mode == TerminalMode.AdbShell) {
                val p = com.Harris.DSH.Arbiter.shell.ShellRouter.probe()
                // 能用的列前面，不可用的带原因列后面。
                // 以前只要有一家能用就不显示别家的原因，排查时看不到卡在哪。
                val okPart =
                    if (p.available.isNotEmpty()) "通道：" + p.available.joinToString(" / ") else ""
                val badPart = p.unavailable.joinToString("；") { "${it.first} ${it.second}" }
                listOf(okPart, badPart).filter { it.isNotBlank() }.joinToString("　｜　")
            } else ""'''


def main():
    p = ROOT / MA
    raw = p.read_bytes()
    crlf = b"\r\n" in raw
    text = raw.decode("utf-8")
    if crlf:
        text = text.replace("\r\n", "\n")

    if "不可用的带原因列后面" in text:
        print("跳过 %s（已应用）" % MA)
        return

    n = text.count(OLD)
    if n != 1:
        print("::error file=%s::锚点出现 %d 次（应为 1）" % (MA, n))
        raise SystemExit(1)

    text = text.replace(OLD, NEW)
    data = text.replace("\r\n", "\n")
    if crlf:
        data = data.replace("\n", "\r\n")
    p.write_bytes(data.encode("utf-8"))
    print("已修改 %s" % MA)


main()
