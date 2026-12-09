#!/usr/bin/env python3
"""P8：把原生构建接进 CI，并修 finit_module 的 modversions 开关（幂等）。

三件事：
  1) 生成 native/ksu_symbols.inc
     这份表就是 assets/chains/98260/gki/ko-symbols-6.12.69.conf 的 C 版本（250 条，
     符号名与地址逐一比对过，完全一致）。生成而不是入库，避免两份真相。
     必须按符号名排序 —— exploit-app.c 对这张表做二分查找。

  2) arbkold.c：finit_module 的 flags 补上 IGNORE_MODVERSIONS
     现在只跳了 vermagic，__versions 的 CRC 校验仍然执行，
     跨小版本会卡在 “disagrees about version of symbol module_layout”。

  3) build.yml：构建前用 NDK 把两个 .so 从源码编出来，覆盖 jniLibs。
     设为 continue-on-error：编失败也不阻断出包（退回仓库里的旧 .so），
     但结果会出现在 ci-logs 的诊断里。
"""

import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
CONF = ROOT / "app/src/main/assets/chains/98260/gki/ko-symbols-6.12.69.conf"
OUT_INC = ROOT / "native/ksu_symbols.inc"
ARBKOLD = ROOT / "native/arbkold.c"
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
    entries.sort(key=lambda x: x[0].encode())   # C strcmp 顺序 = 字节序，二分查找要求有序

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


# ---------- 2) arbkold flags ----------
OLD_FLAG = """    result = (int)syscall(SYS_finit_module, fd, "",
                          MODULE_INIT_IGNORE_VERMAGIC);
    printf("KO_FINIT_MODULE result=%d errno=%d flags=IGNORE_VERMAGIC\n", result,"""

NEW_FLAG = """    // 两个开关都要开：
    //   IGNORE_VERMAGIC    — KO 编译时的 6.12.76 与设备 6.12.69 不同
    //   IGNORE_MODVERSIONS — 否则 __versions 的 CRC 校验仍会执行，
    //                        跨小版本会卡在 “disagrees about version of symbol module_layout”
    // 安全性前提：GKI 承诺同一 KMI 内符号 ABI 与结构体布局稳定。
    result = (int)syscall(SYS_finit_module, fd, "",
                          MODULE_INIT_IGNORE_MODVERSIONS | MODULE_INIT_IGNORE_VERMAGIC);
    printf("KO_FINIT_MODULE result=%d errno=%d flags=IGNORE_MODVERSIONS|IGNORE_VERMAGIC\n", result,"""


# ---------- 3) build.yml 插入原生构建 ----------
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
          } 2>&1 | tee ../ci-logs/native.log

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

t = ARBKOLD.read_text(encoding="utf-8")
if "IGNORE_MODVERSIONS | MODULE_INIT_IGNORE_VERMAGIC" in t:
    print("跳过 native/arbkold.c（已应用）")
else:
    if t.count(OLD_FLAG) != 1:
        print("::error::arbkold.c 锚点不匹配")
        sys.exit(1)
    ARBKOLD.write_text(t.replace(OLD_FLAG, NEW_FLAG), encoding="utf-8")
    print("已修改 native/arbkold.c")

patch_build_yml()
print("完成")
