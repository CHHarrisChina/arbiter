#!/usr/bin/env python3
"""从 ko-symbols 表生成 native/ksu_symbols.inc。

`native/exploit-app.c` 里 `#include "ksu_symbols.inc"`，这是一张
「250 个 UND 符号的链接地址」表，烧在 SO 内部作为兜底。

它等价于 `assets/chains/98260/gki/ko-symbols-6.12.69.conf` 的 C 版本
（符号名与地址逐一比对过，完全一致），所以从那份 conf 生成，不重复入库。

⚠️ 必须按符号名字节序排序 —— exploit-app.c 对这张表做二分查找。

用法：
    python3 tools/gen_ksu_symbols.py [conf] [输出]
"""

import sys
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
CONF = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else \
    ROOT / "app/src/main/assets/chains/98260/gki/ko-symbols-6.12.69.conf"
OUT = pathlib.Path(sys.argv[2]) if len(sys.argv) > 2 else ROOT / "native/ksu_symbols.inc"


def main() -> int:
    if not CONF.is_file():
        print("找不到符号表: %s" % CONF, file=sys.stderr)
        return 1

    entries = []
    for line in CONF.read_text(encoding="utf-8", errors="replace").splitlines():
        a = line.split()
        if len(a) >= 2 and a[1].startswith("0x"):
            try:
                entries.append((a[0], int(a[1], 16)))
            except ValueError:
                pass

    if not entries:
        print("符号表为空: %s" % CONF, file=sys.stderr)
        return 1

    entries.sort(key=lambda x: x[0].encode())   # C strcmp 顺序 = 字节序

    lines = [
        "/* 本文件由 tools/gen_ksu_symbols.py 生成，请勿手改。",
        " * 来源: %s" % CONF.relative_to(ROOT),
        " * 运行时加上 kernel_slide 后写回 st_value。 */",
        "struct ksu_symbol {",
        "    const char *name;",
        "    uint64_t link;",
        "};",
        "",
        "static const struct ksu_symbol ksu_symbols[] = {",
    ]
    for name, addr in entries:
        lines.append('    {"%s", UINT64_C(0x%x)},' % (name, addr))
    lines += [
        "};",
        "",
        "#define KSU_SYMBOL_COUNT (sizeof(ksu_symbols) / sizeof(ksu_symbols[0]))",
        "",
    ]

    OUT.write_text("\n".join(lines), encoding="utf-8")
    print("已生成 %s（%d 条）" % (OUT, len(entries)))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
