#!/usr/bin/env python3
"""P8：把原生构建接进 CI（幂等）。

本脚本只做两件事，arbkold.c 的修改已交给 apply_p9.py
（那个用正则，不依赖排版）：

  1) 生成 native/ksu_symbols.inc
     它就是 assets/chains/98260/gki/ko-symbols-6.12.69.conf 的 C 版本
     （250 条，符号名与地址逐一比对过，完全一致）。
     必须按符号名字节序排序 —— exploit-app.c 对这张表做二分查找。

  2) build.yml：构建前用 NDK 把两个 .so 从源码编出来，覆盖 jniLibs。
"""

import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
CONF = ROOT / "app/src/main/assets/chains/98260/gki/ko-symbols-6.12.69.conf"
OUT_INC = ROOT / "native/ksu_symbols.inc"
BUILD = ROOT / ".github/workflows/build.yml"


def read_text(p):
    raw = p.read_bytes()
    crlf = b"\r\n" in raw
    t = raw.decode("utf-8")
    return (t.replace("\r\n", "\n") if crlf else t), crlf


def write_text(p, t, crlf):
    d = t.replace("\r\n", "\n")
    if crlf:
        d = d.replace("\n", "\r\n")
    p.write_bytes(d.encode("utf-8"))


# ---------- 1) 生成 ksu_symbols.inc ----------
def gen_inc():
    if OUT_INC.exists() and OUT_INC.stat().st_size > 1024:
        print("跳过 native/ksu_symbols.inc（已存在）")
        return
    entries = []
    for line in read_text(CONF)[0].splitlines():
        a = line.split()
        if len(a) >= 2 and a[1].startswith("0x"):
            try:
                entries.append((a[0], int(a[1], 16)))
            except ValueError:
                pass
    if not entries:
        print("::error::ko-symbols 表为空，无法生成 ksu_symbols.inc")
        sys.exit(1)
    entries.sort(key=lambda x: x[0].encode())

    lines = [
        "/* 本文件由 .ci/apply_p8.py 从",
        " * app/src/main/assets/chains/98260/gki/ko-symbols-6.12.69.conf 生成，请勿手改。",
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
    lines += ["};", "", "#define KSU_SYMBOL_COUNT (sizeof(ksu_symbols) / sizeof(ksu_symbols[0]))", ""]
    OUT_INC.write_text("\n".join(lines), encoding="utf-8")
    print("已生成 native/ksu_symbols.inc（%d 条）" % len(entries))


# ---------- 2) build.yml 插入原生构建 ----------
NATIVE_STEP = """      # 原生：从源码编译 libchain.so / libarbkold.so，覆盖 jniLibs 里手工编的旧产物。
      # 源码改了这里会自动重建，避免「二进制与源码脱节」。
      - name: 构建原生（NDK）
        id: native
        continue-on-error: true
        run: |
          set -euo pipefail
          NDK="$ANDROID_HOME/ndk/29.0.14206865"
          if [ ! -d "$NDK" ]; then
            sdkmanager --install "ndk;29.0.14206865" >/dev/null 2>&1 || true
          fi
          CC="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android33-clang"
          {
            echo "CC=$CC"
            if [ -x "$CC" ]; then
              "$CC" --version | head -1
              cd native
              "$CC" -O2 -static -I. exploit-app.c -o /tmp/libchain.so
              "$CC" -O2 -static arbkold.c -o /tmp/libarbkold.so
              ls -l /tmp/libchain.so /tmp/libarbkold.so
              cp /tmp/libchain.so "$OLDPWD/app/src/main/jniLibs/arm64-v8a/libchain.so"
              cp /tmp/libarbkold.so "$OLDPWD/app/src/main/jniLibs/arm64-v8a/libarbkold.so"
              echo "已用源码产物覆盖 jniLibs"
            else
              echo "NDK 编译器不存在，跳过原生构建"
            fi
          } 2>&1 | tee ci-logs/native.log

"""


def patch_build_yml():
    p = pathlib.Path(BUILD)
    t, crlf = read_text(p)
    if "构建原生（NDK）" in t:
        print("跳过 .github/workflows/build.yml（已应用）")
        return
    anchor = "      - name: 准备签名"
    n = t.count(anchor)
    if n != 1:
        print("::error::build.yml 锚点出现 %d 次" % n)
        sys.exit(1)
    t = t.replace(anchor, NATIVE_STEP + anchor)
    diag = '            echo "| 准备签名 | ${{ steps.signing.outcome }} |"'
    if diag in t:
        t = t.replace(diag, '            echo "| 构建原生 | ${{ steps.native.outcome }} |"\n' + diag)
    write_text(p, t, crlf)
    print("已修改 .github/workflows/build.yml")


gen_inc()
patch_build_yml()
print("完成")
