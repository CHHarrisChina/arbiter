#!/usr/bin/env python3
"""P10（已退役）：AGENTS.md 已从仓库移除，本脚本只做存在性检查。

原本它会把 AGENTS.md 里的序列号、设备指纹、本机路径换成占位符。
但开发者笔记本来就不该进开源仓库，所以改为直接删除该文件；
本地保留一份即可。

保留这个脚本是为了：如果 AGENTS.md 又出现在仓库里（比如误提交），
这里会报一个警告，而不是静默放过。
"""

import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
P = ROOT / "AGENTS.md"

if not P.exists():
    print("AGENTS.md 不在仓库里（预期）")
    raise SystemExit(0)

# 文件居然在 —— 检查有没有敏感串，有就失败，提醒不要提交
t = P.read_text(encoding="utf-8")
bad = [s for s in ("AUBUNNY9QWOB6DNV", "2604FRK1EC", "C:\\Users\\", "G:\\Arbiter") if s in t]
if bad:
    raise SystemExit("::error::AGENTS.md 含本机信息（%s），开源前必须删除或清理" % bad)
print("AGENTS.md 存在但未发现敏感串")
