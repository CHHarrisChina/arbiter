#!/usr/bin/env python3
"""P3：把 targetSdk 从 35 提到 37（幂等）。

MT 管理器等工具显示的「支持最高安卓 X」看的就是 targetSdk：
  targetSdk 35 → 显示最高 Android 15
  targetSdk 37 → 显示最高 Android 17

compileSdk 已经是 37.2，所以这只是把声明对齐。
"""

import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
GB = "app/build.gradle.kts"

OLD = "        targetSdk = 35"
NEW = (
    "        // 与 compileSdk 对齐；MT 等工具显示的「支持最高安卓 X」看的就是这个值。\n"
    "        targetSdk = 37"
)


def main():
    p = ROOT / GB
    raw = p.read_bytes()
    crlf = b"\r\n" in raw
    text = raw.decode("utf-8")
    if crlf:
        text = text.replace("\r\n", "\n")

    if "targetSdk = 37" in text:
        print("跳过 %s（已应用）" % GB)
        return

    n = text.count(OLD)
    if n != 1:
        print("::error file=%s::锚点出现 %d 次（应为 1）" % (GB, n))
        raise SystemExit(1)

    text = text.replace(OLD, NEW)
    data = text.replace("\r\n", "\n")
    if crlf:
        data = data.replace("\n", "\r\n")
    p.write_bytes(data.encode("utf-8"))
    print("已修改 %s" % GB)


main()
