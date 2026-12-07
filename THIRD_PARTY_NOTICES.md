# 第三方组件与许可

本文件列出 Arbiter 随包分发或依赖的所有第三方作品、其许可证与上游地址。
修改过的文件均在文件头保留上游版权，并注明修改事实与日期。

若某一条有遗漏或错配，请提 Issue。

---

## 一、依赖库

| 组件 | 坐标 | 版本 | 上游 | 许可证 |
|---|---|---|---|---|
| Compose Multiplatform | `org.jetbrains.compose` | 随 Kotlin 2.x | JetBrains | Apache-2.0 |
| AndroidX Activity Compose | `androidx.activity:activity-compose` | 1.13.0 | Google | Apache-2.0 |
| AndroidX Core KTX | `androidx.core:core-ktx` | 1.13.1 | Google | Apache-2.0 |
| Miuix | `top.yukonga.miuix.kmp:*` | 0.9.5-rc01 | [YuKongA/miuix](https://github.com/YuKongA/miuix) | Apache-2.0 |
| Backdrop（液态玻璃） | `io.github.kyant0:backdrop` | 2.0.1 | [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) | Apache-2.0 |
| Termlib（终端） | `org.connectbot:termlib` | 0.3.15 | [connectbot/termlib](https://github.com/connectbot/termlib) | Apache-2.0 |
| Stellar API（无线调试） | `com.github.roro2239:Stellar-API` | 1.0.3 | [roro2239/Stellar](https://github.com/roro2239/Stellar) | MPL-2.0 |
| Shevery Privilege API | `com.hamondev.shevery.api:*` | 14.6.4 | [HmnDev-Tech/Shevery-API](https://github.com/HmnDev-Tech/Shevery-API) | MIT |

> Stellar 是 MPL-2.0：以库依赖形式使用，未修改其源码；若日后修改，需按 MPL-2.0 §3.2 公开修改后的文件。

---

## 二、随包分发的内核模块（KO）

`app/src/main/assets/ko/generic/` 下共 **8 家 × 8 档 KMI = 64 个**，
均取自各上游发布件，未自行编译。

| 管理器 | 包名 | 版本 | 上游 | 许可证 |
|---|---|---|---|---|
| KernelSU | `me.weishu.kernelsu` | 3.3.1 | [tiann/KernelSU](https://github.com/tiann/KernelSU) | GPL-3.0 |
| KernelSU Next | `com.rifsxd.ksunext` | 3.4.2 | [rifsxd/KernelSU-Next](https://github.com/rifsxd/KernelSU-Next) | GPL-3.0 |
| SukiSU Nova | `com.sukisu.nova` | 3.0.0 | [SukiSU-Ultra/SukiSU-Ultra](https://github.com/SukiSU-Ultra/SukiSU-Ultra) | GPL-3.0 |
| MapleSU | `dev.maplesu.manager` | 5.2.1 | [FengQiuFQ/MapleSU](https://github.com/FengQiuFQ/MapleSU) | GPL-3.0 |
| FinaSU | `me.yuki.fina` | 1.8.2 | [LyraVoid/FinaSU](https://github.com/LyraVoid/FinaSU) | GPL-3.0 |
| Pseudo-SterSU | `io.github.fixz.stersu` | 3.3.4 | [fixz232/Pseudo-SterSU](https://github.com/fixz232/Pseudo-SterSU) | GPL-3.0 |
| 7Kimisu | `com.sevenk.core` | 2.27 | [hartgerinktarcila-design/7kimisu](https://github.com/hartgerinktarcila-design/7kimisu) | GPL-3.0 |
| XEC / Ultra | `com.xecpro.kernel` | 31457 | [byBOOK10086/XECKernelPro](https://github.com/byBOOK10086/XECKernelPro) | AGPL-3.0 |

**关于 KO 与内核的关系**：这些模块作为 Linux 内核模块运行，内核本身是 GPL-2.0；
上游项目已就其模块的开源义务作出安排，本仓库原样分发，不做修改。
对应源码请到上表各仓库获取。

---

## 三、提权链

| 链 | 文件 | 上游 | 许可证 | 修改情况 |
|---|---|---|---|---|
| `cve-2026-98260`（通用） | `native/exploit-app.c` | [ChaYeWuu](https://github.com/ChaYeWuu) 公开 PoC | Apache-2.0 | 已修改：外置偏移表改造、路径外置、KO 加载拆分 |
| `cve-2026-99491` | — | woshigenm | GPL-2.0 | **当前未包含在分发中** |

> `exploit-app.c` 是从 Apache-2.0 的公开 PoC 改编而来。按 Apache-2.0 §4 保留原版权声明、
> 注明修改，并保留上游 NOTICE。因本项目整体为 AGPL-3.0，该部分在组合作品中按 AGPL-3.0 分发，
> 其 Apache-2.0 授权仍对原始部分有效。

---

## 四、协议履约说明

| 义务 | 履约方式 |
|---|---|
| AGPL-3.0 §13（网络服务须提供源码） | 本仓库即全部源码；客户端为本地运行，不提供服务端 |
| GPL-3.0 §5（修改声明） | 改编文件头部标注「改编自 …，修改于 YYYY-MM-DD」 |
| Apache-2.0 §4（保留 NOTICE） | 上游署名在本文件与前文 README 中保留 |
| MPL-2.0 §3.2（文件级开源） | Stellar 仅以依赖引入，未修改 |
| 二进制 KO 的对应源码 | 见第二节各行「上游」链接，均为公开仓库 |

---

## 五、美术资源

界面背景、壁纸与图标为本项目自制或来自上述 Apache-2.0 组件；
若使用了外部美术资源，将在本节逐个补登。
