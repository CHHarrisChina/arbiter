#!/usr/bin/env python3
"""P9：用正则改 arbkold.c 的 finit_module 开关（幂等，不依赖排版）。

上一版 apply_p8 用整段文本匹配，因为换行/空格差异没命中。
这里只匹配两个不会歧义的片段：
  1) `MODULE_INIT_IGNORE_VERMAGIC)` ── 只会出现在 syscall 调用里（#define 那行没有括号）
  2) 字符串 `flags=IGNORE_VERMAGIC` ── 只出现在日志打印里
"""

import re
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
P = ROOT / "native/arbkold.c"

t = P.read_text(encoding="utf-8")
changed = False

# 1) 调用点：补上 MODVERSIONS
new_t, n1 = re.subn(r"MODULE_INIT_IGNORE_VERMAGIC\s*\)",
                    "MODULE_INIT_IGNORE_MODVERSIONS | MODULE_INIT_IGNORE_VERMAGIC)",
                    t)
if n1:
    t = new_t
    changed = True
print("调用点替换:", n1)

# 2) 日志字符串
if "flags=IGNORE_MODVERSIONS|IGNORE_VERMAGIC" in t:
    print("日志字符串已是新值")
else:
    new_t, n2 = re.subn(r"flags=IGNORE_VERMAGIC", "flags=IGNORE_MODVERSIONS|IGNORE_VERMAGIC", t)
    if n2:
        t = new_t
        changed = True
    print("日志字符串替换:", n2)

if changed:
    P.write_text(t, encoding="utf-8")
    print("已修改 native/arbkold.c")
else:
    print("无需修改")

# 校验
check = P.read_text(encoding="utf-8")
ok_call = "MODULE_INIT_IGNORE_MODVERSIONS | MODULE_INIT_IGNORE_VERMAGIC" in check
ok_log = "flags=IGNORE_MODVERSIONS|IGNORE_VERMAGIC" in check
print("校验 调用点:", ok_call, " 日志:", ok_log)
if not (ok_call and ok_log):
    raise SystemExit("::error::arbkold.c 修改未生效")
