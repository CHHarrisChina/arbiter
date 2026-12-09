#!/usr/bin/env python3
"""P11：签名前先校验 keystore 别名（幂等）。

apksigner 写死了 `--ks-key-alias arbiter`。若实际别名不是它，签名会失败，
而且报错信息不好懂（"No key with alias 'arbiter' found"）。

这里在解码后立刻用 keytool 列出别名：
  - 只打印别名和证书摘要，**不打印密码、不打印私钥**；
  - 别名不存在则 ::error 并列出实际可用的别名。
"""

import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
B = ROOT / ".github/workflows/build.yml"

OLD = """          echo "keystore: $(wc -c < app/arbiter.keystore) bytes" | tee ci-logs/signing.log
          if [ -s app/arbiter.keystore ]; then
            echo "SIGN=1" >> "$GITHUB_ENV"""

NEW = """          echo "keystore: $(wc -c < app/arbiter.keystore) bytes" | tee ci-logs/signing.log
          if [ -s app/arbiter.keystore ]; then
            # 别名必须与 apksigner 的 --ks-key-alias 一致（写死为 arbiter）。
            # 这里只列出别名，不碰密码与私钥。
            {
              echo "--- keystore 内的别名 ---"
              keytool -list -keystore app/arbiter.keystore \\
                -storepass "$ARBITER_PASSWORD" -storetype PKCS12 2>&1 | head -20 || true
            } | tee -a ci-logs/signing.log
            if ! keytool -list -keystore app/arbiter.keystore \\
                   -storepass "$ARBITER_PASSWORD" -storetype PKCS12 2>/dev/null \\
                   | grep -q "^arbiter"; then
              echo "::error title=keystore 别名不匹配::apksigner 使用 --ks-key-alias arbiter，但 keystore 里没有这个别名；请看上方别名列表，告诉开发者改成对应的名字"
              exit 1
            fi
            echo "SIGN=1" >> "$GITHUB_ENV"""


def main():
    raw = B.read_bytes()
    crlf = b"\r\n" in raw
    t = raw.decode("utf-8")
    if crlf:
        t = t.replace("\r\n", "\n")

    if "keystore 内的别名" in t:
        print("跳过 build.yml（已应用）")
        return

    n = t.count(OLD)
    if n != 1:
        print("::error::build.yml 锚点出现 %d 次（应为 1）" % n)
        sys.exit(1)

    t = t.replace(OLD, NEW)
    d = t.replace("\r\n", "\n")
    if crlf:
        d = d.replace("\n", "\r\n")
    B.write_bytes(d.encode("utf-8"))
    print("已修改 build.yml")


main()
