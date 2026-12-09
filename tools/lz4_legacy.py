#!/usr/bin/env python3
"""从 Android boot.img 提取内核 Image（并解压）。

仓库里 `tools/gen-offsets-conf.py` 一直写着 `from lz4_legacy import extract_kernel`，
但这个模块从未提交，导致该工具在干净环境下跑不起来。这里补齐。

接口与调用方约定一致：
    extract_kernel(boot) -> (kernel_bytes, info)
`boot` 既可以是路径，也可以是已读出的字节。

实测（boot-406.img, header v4）：
    内核在偏移 4096（mkbootimg 把 header 补齐到 4096，不是 header_size=1584）
    内核段为 LZ4 legacy，解压后 41,576,960 字节，与官方 kernel-406.img 逐字节相同
"""

import struct

LZ4_LEGACY = bytes.fromhex("02214c18")
LZ4_FRAME = bytes.fromhex("04224d18")


def _lz4_block(src):
    dst = bytearray()
    i, n = 0, len(src)
    while i < n:
        tok = src[i]
        i += 1
        lit = tok >> 4
        if lit == 15:
            while True:
                b = src[i]
                i += 1
                lit += b
                if b != 255:
                    break
        dst += src[i:i + lit]
        i += lit
        if i >= n:
            break
        off = src[i] | (src[i + 1] << 8)
        i += 2
        ml = tok & 0x0F
        if ml == 15:
            while True:
                b = src[i]
                i += 1
                ml += b
                if b != 255:
                    break
        ml += 4
        start = len(dst) - off
        for k in range(ml):
            dst.append(dst[start + k])
    return bytes(dst)


def _lz4_legacy(buf):
    i, out = 4, bytearray()
    while i + 4 <= len(buf):
        sz, = struct.unpack_from("<I", buf, i)
        i += 4
        if sz == 0 or sz == 0x184C2102:
            break
        out += _lz4_block(buf[i:i + sz])
        i += sz
    return bytes(out)


def _lz4_frame(buf):
    i = 4
    flg = buf[i]
    i += 2
    if flg & 0x08:
        i += 8
    if flg & 0x01:
        i += 4
    i += 1
    out = bytearray()
    while i + 4 <= len(buf):
        sz, = struct.unpack_from("<I", buf, i)
        i += 4
        if sz == 0:
            break
        if sz & 0x80000000:
            sz &= 0x7FFFFFFF
            out += buf[i:i + sz]
        else:
            out += _lz4_block(buf[i:i + sz])
        i += sz
        if flg & 0x10:
            i += 4
    return bytes(out)


def extract_kernel(boot):
    """返回 (kernel_bytes, info)。boot 为路径或 bytes。"""
    if isinstance(boot, (bytes, bytearray)):
        data = bytes(boot)
    else:
        with open(boot, "rb") as fh:
            data = fh.read()

    if data[:8] != b"ANDROID!":
        raise RuntimeError("不是 Android boot 镜像")

    kernel_size, = struct.unpack_from("<I", data, 8)
    page_size, = struct.unpack_from("<I", data, 36)
    header_version, = struct.unpack_from("<I", data, 40)

    # v3/v4：mkbootimg 把 header 补齐到 4096，内核从这里开始。
    if header_version >= 3:
        off = 4096
    else:
        off = page_size or 2048

    seg = data[off:off + kernel_size]
    if not seg:
        raise RuntimeError("内核段为空")

    if seg[:4] == LZ4_LEGACY:
        seg = _lz4_legacy(seg)
        kind = "lz4-legacy"
    elif seg[:4] == LZ4_FRAME:
        seg = _lz4_frame(seg)
        kind = "lz4-frame"
    else:
        kind = "raw"

    return seg, "header v%d, kernel@%d, %s" % (header_version, off, kind)
