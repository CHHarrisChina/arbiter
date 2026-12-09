#!/usr/bin/env python3
"""P10：开源前清理 AGENTS.md 里的本机信息（幂等）。

要去掉的三类：
  - adb 序列号、设备指纹、机型编号 —— 属于个人信息，不该随仓库公开
  - Windows 绝对路径（C:\\Users\\...）—— 换台机器就是死链
  - 资料盘路径（G:\\Arbiter\\...，27 处）—— 同上

替换成占位符，知识一点不丢；真实值自己留在本地文件里。
"""

import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parent.parent
P = ROOT / "AGENTS.md"

t = P.read_text(encoding="utf-8")
before = t
counts = {}

subs = [
    (r"AUBUNNY9QWOB6DNV", "<设备序列号>", "adb序列号"),
    (r"Redmi/prague/prague:[^\s`\"]*", "<设备指纹>", "设备指纹"),
    (r"\b2604FRK1EC\b", "<机型编号>", "机型编号"),
    (r"C:\\Users\\[A-Za-z0-9_]+\\Documents\\deepseek-harness\\default-workspace",
     "<工作区>", "Windows 工作区路径"),
    (r"C:\\Users\\[A-Za-z0-9_]+", "<用户目录>", "Windows 用户目录"),
    (r"G:\\Arbiter", "<资料盘>", "资料盘路径"),
]

for rx, rep, name in subs:
    t, n = re.subn(rx, rep, t)
    counts[name] = counts.get(name, 0) + n

for name, n in counts.items():
    print("  %s: %d 处" % (name, n))

if t == before:
    print("无需修改")
else:
    P.write_text(t, encoding="utf-8")
    print("已修改 AGENTS.md，%d -> %d 字节" % (len(before.encode()), len(t.encode())))

# 回读校验：不应再有原始敏感串
check = P.read_text(encoding="utf-8")
left = []
for probe in ("AUBUNNY9QWOB6DNV", "2604FRK1EC", "C:\\Users\\", "G:\\Arbiter"):
    if probe in check:
        left.append(probe)
if left:
    raise SystemExit("::error::仍有残留: %s" % left)
print("校验通过：无残留敏感串")
