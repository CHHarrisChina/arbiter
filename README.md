# Arbiter

[English](README.en.md) | **简体中文**

Android 临时提权工具：用公开的 CVE 链把一台未修复的设备提到 root，再把标准的内核模块（KO）注入，交给已安装的 root 管理器接管。

> **仅限**在**你本人拥有或已获明确授权**的设备上、用于**合法**目的。任何违法违规使用造成的后果，均由使用者本人承担。提权链基于内核 UAF，**失败会造成内核 panic**，使用前请读完本文末尾的告警。

## 它做什么

```
检测设备  →  选链（罗盘）  →  跑 SO 提权  →  拿到 root + permissive
                                              ↓
                              动态：管理器自带 ksud late-load
                              静态：内置标准 KO，由 libarbkold 填符号后 finit_module
                                              ↓
                                       管理器接管，root 持久化
```

两条激活路线：

| 路线 | 需要 | KO 来源 |
|---|---|---|
| **动态 · late-load** | 已装管理器 + 其自带 ksud | 管理器自己的 |
| **静态 · 标准 KO** | 本机偏移表 | 随包携带的 8 家 × 8 档 KO |

> XEC / Ultra 只能走静态：它的 ksud 期望 KO 已在指定目录，late-load 无法投放。

## 支持的设备

> **当前要求：Android 12 及以上（GKI 内核 5.10+）**
>
> 这个下限来自 root 管理器：随包内置的 8 家管理器 KO 只覆盖
> `android12-5.10` 到 `android17-6.18` 这八档 KMI。
> **4.x 内核（非 GKI）暂不支持**，后续可能补上。

- **通用链**：标准 Android 设备（高通 / 联发科），GKI 内核且漏洞未修复
- **特殊链**：自研 SoC（玄戒 O1、海思麒麟）—— 需要该链专属 KO，**仅支持静态**

偏移表由本机 `boot.img` 解析生成，不需要预置机型表。

## 结构

```
app/src/main/java/com/Harris/DSH/Arbiter/
  chainrunner/   提权链：执行、会话、阶段判据、KO 路线、偏移表
  manager/       管理器识别、ksud 探测、静态支持清单
  kallsyms/      内核符号表解析
  shell/         终端通道抽象（Stellar / Shevery / Shizuku / su）
  ui/            界面与弹窗
native/          提权链主程序与 KO 加载器（C，静态编译）
assets/          偏移表、标准 KO、链数据
```

## 构建

需要 **JDK 21**、Android SDK（compileSdk 37）、**NDK 29**。

```sh
gradle assembleDebug
```

原生部分（产物为 `app/src/main/jniLibs/arm64-v8a/` 下的两个 `.so`）：

```sh
CC=<NDK>/toolchains/llvm/prebuilt/<host>/bin/aarch64-linux-android33-clang
cd native
$CC -O2 -static -I. exploit-app.c -o ../app/src/main/jniLibs/arm64-v8a/libchain.so
$CC -O2 -static       arbkold.c   -o ../app/src/main/jniLibs/arm64-v8a/libarbkold.so
```

⚠️ **不加 `-lpthread`**（Android 的 pthread 在 libc 里）、**必须 `-static`**、**固定 `-O2`**。

`native/ksu_symbols.inc` 由 CI 从 `assets/chains/98260/gki/ko-symbols-6.12.69.conf` 生成，不入库。

## 从镜像生成偏移表

```sh
python3 tools/gen-offsets-conf.py <boot.img> [输出.conf]
```

管线：`boot.img → LZ4 解压 → 内核 Image → kallsyms 解析 → .BTF 解析 → 完整表`。

## 测试铁律

1. 设备 `uptime ≥ 420s`（建议 600s），刚重启失败率 >95%
2. **每次运行后必须重启**，无论成败
3. panic 重启后要**再手动重启一次**，然后等满 600s
4. **禁止自动重试脚本**，反复触发 UAF 会损伤内存
5. 取消提权后必须重启，否则系统会异常
6. 刚重启处于 Direct Boot，安装 APK 会失败 —— 先解锁

## 合规与免责声明

本工具**仅限**在**使用者本人拥有或已获明确授权**的设备上，用于**合法、正当**的用途（如自有设备的安全研究、调试与维护）。

- 禁止将本工具用于任何违反适用法律、法规或侵害他人合法权益的行为。
- 使用者应自行确认其使用行为合法，并自行承担使用本工具的全部风险与后果。
- 因使用者违法违规使用本工具所造成的任何直接或间接后果，均由使用者本人承担；作者及贡献者不承担任何责任。
- 本软件按「现状」提供，不附带任何明示或暗示的担保。

## 许可

本项目原创代码：**AGPL-3.0-or-later**（见 [LICENSE](LICENSE)）。
上游组件各自许可，逐项列出在 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)，
逐目录矩阵见 [LICENSE-MATRIX.md](LICENSE-MATRIX.md)。

本项目基于 [tiann/KernelSU](https://github.com/tiann/KernelSU) 生态开发，
提权链改编自 [ChaYeWuu](https://github.com/ChaYeWuu) 的公开 PoC（Apache-2.0）。
上游署名与版权声明均予保留。
