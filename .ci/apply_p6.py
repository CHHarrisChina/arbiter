#!/usr/bin/env python3
"""P6：镜像解析两处修正 + sdata 符号名（幂等）。

1) ImageInspector.extractKernel 的偏移：
   v3/v4 的内核起点是 4096（mkbootimg 把 header 补齐到 4096），
   用 header_size(1584) 会切到全零填充 —— 实测 boot-406.img 就是这样。

2) ImageInspector.extractKernel 的返回：
   内核段通常是 LZ4 压缩的，必须解压后再交给 KallsymsParser。

3) OffsetTableFilter.LINK_MAP：
   `link_sdata` 映射到 `sdata`，但整机表里叫 `_sdata`，
   映射失败后代码静默沿用模板原值（即 K90 Max 的地址），
   换设备就是错值且不报错。
"""

import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
II = "app/src/main/java/com/Harris/DSH/Arbiter/ImageInspector.kt"
OTF = "app/src/main/java/com/Harris/DSH/Arbiter/chainrunner/OffsetTableFilter.kt"


def load(rel):
    p = ROOT / rel
    raw = p.read_bytes()
    crlf = b"\r\n" in raw
    t = raw.decode("utf-8")
    if crlf:
        t = t.replace("\r\n", "\n")
    return p, t, crlf


def save(p, t, crlf):
    d = t.replace("\r\n", "\n")
    if crlf:
        d = d.replace("\n", "\r\n")
    p.write_bytes(d.encode("utf-8"))


OLD_OFF = "            val dataOffset = if (headerVersion >= 3) headerSize.toLong() else pageSize.toLong()"
NEW_OFF = (
    "            // v3/v4：mkbootimg 会把 header 补齐到 4096 字节，内核从 4096 开始。\n"
    "            // 用 headerSize（通常 1584）会切到全零填充 —— 实测 boot-406.img 正是如此。\n"
    "            val dataOffset = if (headerVersion >= 3) {\n"
    "                4096L\n"
    "            } else {\n"
    "                pageSize.toLong().takeIf { it > 0 } ?: 2048L\n"
    "            }"
)

OLD_RET = """            val buf = ByteArray(kernelSize)
            raf.seek(dataOffset)
            raf.readFully(buf)
            buf"""
NEW_RET = """            val buf = ByteArray(kernelSize)
            raf.seek(dataOffset)
            raf.readFully(buf)
            // 内核段通常是 LZ4 压缩的。不解压的话，交给 KallsymsParser 的
            // 是一堆压缩字节，它找不到 kallsyms 布局，解析必然失败。
            Lz4.maybeDecompress(buf)"""

OLD_SD = '"link_sdata" to "sdata",'
NEW_SD = '"link_sdata" to "_sdata",   // 整机表里的符号名带下划线'


def patch(rel, pairs, marker):
    p, t, crlf = load(rel)
    if marker in t:
        print("跳过 %s（已应用）" % rel)
        return
    for old, new in pairs:
        n = t.count(old)
        if n != 1:
            print("::error file=%s::锚点出现 %d 次（应为 1）：%r" % (rel, n, old[:60]))
            sys.exit(1)
        t = t.replace(old, new)
    save(p, t, crlf)
    print("已修改 %s" % rel)


patch(II, [(OLD_OFF, NEW_OFF), (OLD_RET, NEW_RET)], "Lz4.maybeDecompress")
patch(OTF, [(OLD_SD, NEW_SD)], '"link_sdata" to "_sdata"')
print("完成")
