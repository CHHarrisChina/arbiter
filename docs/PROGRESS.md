# Arbiter 进度文档

> 最后更新：2026-12-04 19:55
> 本文件是给人看的进度快照；工程事实以 `AGENTS.md` 为准（该文件较长，正在精简）。

---

## 〇、2026-12-04 晚：偏移表架构重做（重要）

### 问题

之前做了两张表，**都不完整**：

| 表 | 内容 | 缺什么 |
|---|---|---|
| `offsets-6.12.69.conf` | 250 条 KO 符号 | 没有 `sysctl_bootid` / `uhid_misc` / `uhid_fops` / `module_direct_base` |
| `offsets-6.12.69-full.conf` | 67 字段利用偏移 | 只有字段名，没有原始符号名 |

而且表**没打进 APK**（`.gitignore` 把 assets 整个排除了，`offsets-src/` 也没有例外规则）。

### 新方案：整机全量表 + App 层筛选

用户要求：**一张 13 万符号的完整表原样放进去**，SO 与 KO 各自解析时只取自己认识的字段。

技术约束：6MB 无法通过环境变量传给 SO（Linux `MAX_ARG_STRLEN` = 128KB），所以必须在 App 层先筛。

```
assets/offsets-src/full_prague_6.12.69.conf   整机全量表（130324 条，5.9MB）
assets/offsets-src/expl-template.conf         提权表模板（67 字段，结构偏移来自 BTF）

files/offsets-src/                            原料区（BootIMG 解析器也写这里）
  full_<model>_<release>.conf
  expl-template.conf

files/offsets-runtime/                        成品区（筛选器写出，前置检查读这里）
  expl_<model>_<release>.conf                 提权表
  ko_<model>_<release>_<pkg>.conf             静态 KO 表（动态路线不生成）
```

命名里的 `model` 取指纹第二段（`prague`），`release` 取 `uname -r` 前三段（`6.12.69`）。

### 筛选器 `OffsetTableFilter`

| 方法 | 职责 |
|---|---|
| `ensureSources` | 首次运行把 assets 的 6MB 表解压到 `offsets-src/`（已存在则跳过，不覆盖 BootIMG 解析器写的新表） |
| `prepareExploitOnly` | 模板里的 `link_*` / `direct_*` 用全量表重算；派生值按 `init_task` 推算 |
| `prepareKoOnly` | 扫 KO 的 `SHN_UNDEF`（Kotlin 解析 ELF64），逐个查全量表 |

派生公式（已用模板实测值反推核对）：

```
link_zero_r      = init_task + 0x980
link_cycle_c     = init_task + 0x7b8
link_cycle_d     = init_task + 0x1450      ← 注意不是 +0x6b0（thread 自身有 0xda0 偏移）
link_image_base  = _text
direct_zero_x    = 0xffffff8000000000 + (init_task - _text) + 0x978
direct_cycle_c   = direct_zero_x
```

### 已验证

用全量表重算后与模板已有值逐条对比：

```
符号字段：一致 16 / 不一致 0
派生值：  direct_zero_x ✔  link_cycle_c ✔  link_cycle_d ✔  link_zero_r ✔
KO 符号： 需要 225 / 命中 225 / 缺 0
```

### 待办

- [ ] UI 顺序改成「先选路线 → 再选管理器 → 生成表（带动效）→ 前置检查」
- [ ] 生成表期间的加载动效（6MB 解压 + 筛要约 1~2 秒，不能让用户空等）
- [ ] 真机验证：前置检查的两行输出、`offsets-runtime/` 下的成品表
- [ ] **静态流程接线**：目前静态仍走「SO 内部 finit_module」，
      按设计应改成「SO 恒带 ARB_SKIP_KO=1 → App 在 root shell 里调 libarbkold」
- [ ] App 解析 `ARB_SLIDE=0x...`（loader 需要它，现在没人解析）

---

## 〇·二、2026-12-04 深夜：drain 收紧 + 独立 KO 加载器

### SO：`SLAB_DRAIN_SLOW` 从「放行」改为「defer」

对比茶叶 v1.0.4 发现，我们的 `slab_drain` 兜底分支直接 `return 0` 放行：

```
drain_ceiling = attempt_base + SLAB_DRAIN_MARGIN(512)
18:07 实测：baseline 320 → attempt_base 576 → ceiling 1088 → active=1088 恰好放行
```

放行时 B 片根本没回 buddy，spray 是空抢，reap 在 `rb_next` 踩 SLUB freepointer。

茶叶源码注释为自己辩护过「真正决定要不要 reap 的是片数判据」，
但**那条片数判据（SLICE_KEEP/DROP）我们早验证过不可靠**——17:52 KEEP、18:07 DROP，两条都崩。

改成 `return -1` 后走 `drain < 0` 分支，已核对源码确认是安全的：

```
retire_victims_safe()   先占位清零 freelist 再 waitpid，不留悬空节点
return 0               ATTEMPT_DEFER，下一轮继续
```

**不放弃整条链**，代价只是少一次可能命中的机会；收益是不崩（崩一次要重启 + 等 uptime）。

产物 `prague-drainstrict` 2302360 B（较旧版 -64 B）。

### 茶叶 v1.0.4 的核心修法我们已经有

`hoover_worker`（贴身吸页）——每个在线核两个线程，用 pcp LIFO 语义做 send/recv 乒乓，
让「分配在场率接近全程」。参数完全一致（`HOOVER_HIGH_WATER 16` / `MAX_THREADS 32`），
调用点也一致（`run_race` 之后、`force_rcu` 之前）。

茶叶提交历史显示他们**也连崩了 5 次才修好**（注释原文：「11-01 的 5 连崩证明 e 态还开着」）。
所以 panic 是这条链的常态，不是我们独有的实现问题。

### 独立 KO 加载器 `arbkold`

链主程序在 stage8 之后要把 root shell 交给 App，SO 不能再执行自己的动作，
否则 late-load 路线失效。所以静态加载拆成独立可执行文件：

```
jniLibs/arm64-v8a/libarbkold.so         2144696 B（AArch64 EXEC）
        ↓ useLegacyPackaging 解压（只有 nativeLibraryDir 可执行，filesDir 不行）
nativeLibraryDir/libarbkold.so --ko <KO> --table <筛后的符号表> --slide <0x...>
```

内部：读表 → 把 KO 的 `SHN_UNDEF` 填成 `SHN_ABS + (表地址 + slide)` → memfd + `finit_module`。

**表里是未加 slide 的基址，所以必须显式传 slide**（取自提权输出的 `ARB_SLIDE`）。

`StaticKoExecutor` 已改为调用它；`precheck` 补上 `nativeLibDir` 与 loader 存在性检查
（原来指向从未存在过的 `${workDir}/arb-ko-loader`，且完全没检查）。

### 链源码纳入仓库

之前 `exploit-app.c` 只在 `G:\Arbiter\` 资料盘，仓库里只有编译产物。现在：

```
native/exploit-app.c   297 KB
native/arbkold.c         9 KB
```

---

## 〇·三、2026-12-05 凌晨：管理器 KO 接入（8 KMI × 多家）

### 关键实证：同 KMI 符号集不变、地址全变

用本地三份整机符号表（304 / 317 / 406，同为 6.12.x）对比：

| 符号 | 304 | 317 | 406 |
|---|---|---|---|
| `init_task` | 0x824cdb00 | 0x824edb00 | 0x8256d900 |
| `sysctl_bootid` | 0x82778f08 | 0x8279a008 | 0x8282c1d8 |
| `uhid_misc` | 0x8262b838 | 0x8264b9f8 | 0x826db4d8 |

**符号名完全相同，地址全都不同。** 而 KO 需要的 259 个符号在三个版本里全部命中（零缺失）。

⇒ **结论：1 个 KO（per KMI）+ N 张表（per release）即可覆盖，不需要每个精确内核编一个 KO。**

### 成品 KO 清单（Release 直接提供，无需 DDK）

| 管理器 | 包名 | 成品 | UND 符号 | 表覆盖 |
|---|---|---|---|---|
| **SukiSU Nova** | `com.sukisu.nova` | ✅ 8 KMI | 259 | 259/259 |
| **XEC / Ultra** | `com.xecpro.kernel` | ✅ 8 KMI | 276 | 276/276 |
| **KernelSU 官方** | `me.weishu.kernelsu` | ✅ 8 KMI | 225 | 225/225 |
| **KernelSU Next** | `com.rifsxd.ksunext` | ✅ 8 KMI | 227 | 227/227 |
| **MapleSU** | `dev.maplesu.manager` | ✅ 8 KMI | 133 | 133/133 |
| 7kimisu | `com.sevenk.core` | ❌ 无 | — | 需 DDK |
| MikSU | — | ❌ 无 | — | 需 DDK |
| FinaSU | — | ❌ 无 | — | 需 DDK |
| Pseudo-SterSU | — | ❌ 无 | — | 需 DDK |

**5 家 × 8 档 = 40 个 KO，已全部打进 APK（26.8 MB，APK 合计 88.9 MB）。**

### MapleSU 的真实结构（SK Root，非 KSU 分支）

```
模块名   maplesu_ultra_bridge
文件名   bridge.ko（不是 kernelsu.ko）
license  GPL
vermagic 6.12.76-4k SMP preempt mod_unload modversions  ← 与 Nova/XEC 一字不差
UND 符号 133 个 → 全量表 133/133 命中

材料包里 6 个 bridge.ko，按 vermagic 覆盖 8 档：
  5.10.252  → android12-5.10 / android13-5.10
  5.15.202  → android13-5.15 / android14-5.15
  6.1.166   → android14-6.1
  6.6.127   → android15-6.6
  6.12.76   → android16-6.12
  6.18.21   → android17-6.18   （带 maplesu-policy-ci 标记）
```

**结论：它就是换名字的 KSU 风格模块，libarbkold 不用改就能加载。**

### 4 家暂缺 KO 的原因（2026-12-05 决定暂缓）

它们的 KO 由 GitHub Actions 用 `ghcr.io/ylarod/ddk-min` 镜像编译：

```
镜像 tag = <kmi>-<ddk_release>，ddk_release 是工具链日期（当前 20260828）
单个镜像 1.5~2.8 GB，8 个 KMI 合计约 15 GB，层之间几乎不复用
```

**实测带宽 50~60 KB/s**（代理与直连都是这个量级），15 GB 需 80+ 小时，**暂不做**。

等带宽条件改善后：逐个 `docker pull` + 用各家 `kernel/` 源码编，产出 4 家 × 8 档 = 32 个 KO。

### XEC 只能静态（用户实测确认）

> XEC 的 ko 文件有，但仍只能静态支持，因为 late-load 路线没有办法把 ko 文件放到它指定的位置。

而且**它随版本更新内核也变**，旧 KO 不能给新管理器用。

所以 `KsudLateLoadExecutor.precheck` 加了黑名单，提前拦住，不等提权完才发现：

```kotlin
private val LATE_LOAD_UNSUPPORTED = setOf("com.xecpro.kernel")
```

### 官方 KO 的 vermagic 与目标不一致

```
Nova / XEC 的 android16-6.12 KO:  vermagic=6.12.76-4k SMP preempt mod_unload modversions
本机内核:                         6.12.69-android16-6-...
```

同一 KMI 的小版本差异。用 `finit_module` 的 flags 跳过检查：

```c
finit_module(fd, "", MODULE_INIT_IGNORE_VERMAGIC)
```

不去改 KO 里的 vermagic 字符串——目标 release 比原始串长，段内放不下。
符号已填成 `SHN_ABS`，不依赖内核解析，所以只跳 vermagic、保留 modversions 作额外保险。

---

## 一、当前能做什么

| 能力 | 状态 | 说明 |
|---|---|---|
| **提权（L1: K90 Max + CVE-2026-98260）** | ✅ 可用，成功率不稳 | 完整跑通 stage0 → stage1 → cred → permissive → root shell |
| **动态 late-load** | ✅ 已验证 | 部署 KO 到管理器目录 + ksud late-load，管理器接管后 `uid=0 context=u:r:ksu:s0` |
| **静态 KO 注入** | ❌ 未实现 | SO 已有 `--load-ko` 入口，**源码改完但未编译**；App 层还没接 |
| **终端 SH / ADB / ROOT** | ✅ 可用 | ADB 走 uid=2000（Shizuku 通道），SH 走本进程，ROOT 走 su |
| **root 三态检测** | ✅ 可用 | 待提权 / 已越狱 / 永久，判据见下 |
| **CPU / 内存负载** | ✅ 可用 | 走会话流读 `/proc/stat`、`/proc/meminfo` |
| **UI** | ✅ 可用 | 三主题（极简 / 液态玻璃 / 纸张）、提权罗盘、成功动效、失败弹窗 |

---

## 二、2026-12-04 完成的工作

### 1. 打通 Shizuku 通道（最重要的突破）

原来一直用 `Class.getMethod("newProcess", ...)` 反射，**只能取到 public 方法**，所以永远拿不到 `Shizuku.newProcess`（它是 private），只能退回 `bindUserService` —— 而后者在 Shizuku Next 1.9.0 上提交后**回调永不触发**，`:user_service` 进程从头到尾没被拉起过。

改为 `getDeclaredMethod(...)` + `isAccessible = true` 后立即成功：

```
newProcess ok out=ARBOK_SZ
```

同时确认了关键事实：**三家无线调试软件共用 Shizuku 那套 binder 接口**（Shevery 是 Shizuku 存根，Stellar 提供兼容层），所以统一走 `Shizuku.newProcess` 即可覆盖，不必分别写适配。

### 2. 检测与 CPU 负载改走会话流

新增 `SessionExec`：`open(["sh"])` → 写命令 → 读输出（结束标记 + 超时）→ 关闭。

不走 `execFast`（Shevery 返回空）/ `bindUserService`（Shizuku 不回调）。

### 3. 失败原因细分 + 真实触发点

`PreflightFail` 一句话覆盖六种失败，拆成：

`NoTable` / `TableIncomplete` / `NoChannel` / `AssetFail` / `VersionMismatch` / `Stage0Hold`

每条都有独立触发点和补救文案。**去掉了「重试」按钮**——UAF 失败后内核有残留，重试会把 miss 变成 panic。

### 4. HOOVER_OFF 看门狗

SO 在 `changed>0` 却挂起时（`hold_cred_unknown` → `for(;;) pause()`）会先打 `HOOVER_OFF`，然后永远不再输出。

App 层加 8 秒看门狗：`HOOVER_OFF` 后 8 秒无任何后续输出 → 判本轮失败、终止 SO、弹失败弹窗。

判据是「之后没有后续输出」而非「出现了 HOOVER_OFF」——正常流程每轮结束都会打它。

### 5. slab 水位预警

前置检查多一行：

```
→ slab 水位：posix_timers active=N total=N（正常 / ⚠ 偏小 / ⚠ 偏大）
```

阈值是经验值：`<300` 会退化，`>1400` 易踩慢路径。只提示不阻断。

---

## 三、关键工程结论

### 提权的两条分水岭

对比成功（00:58）与失败（17:20）日志：

```
成功：SLAB_DRAIN_PASS  wait_ms=1239  active=864  平稳下降
失败：SLAB_DRAIN_SLOW  active=1088   first=8896  min=1088（降不下）
```

**失败那轮 stage1 建桥必然失败，而 bridge 不可重入——重跑 stage0 也救不回来，只能重启。**

### `BRIDGE_RESET_FAIL errno=29` 不是失败标志

成功那轮同样出现（count=1、call=1 fd=-1）。它是正常重试路径的一部分。

### `su` 在 App 进程里不可用

```
Cannot run program "su": error=13, Permission denied
```

`untrusted_app` 域没有执行 su 的权限。所以 root 状态检测**100% 依赖 uid=2000 通道**，`SuBridge.requestRoot()` 只对「终端 ROOT 模式」有效。

### Shevery 卸载后 binder 仍存活

它把「别的应用的无线调试激活」视同成自己的进程，所以 APK 删了 `pingBinder()` 仍返回 true，会谎报「Shevery 就绪」。

修法：`available()` 增加包安装检查 + manifest 补 `<queries>` 声明（Android 11+ 包可见性，漏了会把 Shizuku 误判成未安装）。

---

## 四、已知问题

| 问题 | 严重度 | 备注 |
|---|---|---|
| **stage0 成功率约 33%** | 高 | 失败即 panic，没有「安全失败」 |
| **stage1 建桥不可重入** | 高 | 一次失败就全废，只能重启 |
| **静态 KO 路线未实现** | 中 | SO `--load-ko` 源码已改，未编译 |
| **late-load 检测未真机验证** | 中 | 代码已写（root shell 自报 `---ARBV---`），没跑过 |
| **成功动效从未验证** | 低 | 只在预览里看过 |
| `AGENTS.md` 超指令预算 | 中 | 69KB > 65KB 上限，每次加载被截断 |
| **动态/静态未拆成独立选项** | 中 | 目前是同一管理器的两种模式 |
| **late-load 可行性未前置检测** | 中 | XEC 的 APK 里没有 KO，应该在选择界面就置灰 |

---

## 五、下一步（优先级排序）

1. **编译 SO 的 `--load-ko` 入口**，App 层解析 `ARB_SLIDE`，接上静态注入
2. **路线选择拆成「管理器 × 动态/静态」两个独立选项**
3. **late-load 可行性前置检测**（扫 APK 内嵌 KO，扫不到就置灰）
4. 真机验证 late-load 检测逻辑 + 成功动效
5. 精简 `AGENTS.md`（删掉第八节历史分析，能省 20KB）

---

## 六、环境速查

```
设备      Redmi K90 Max (prague)  序列号 AUBUNNY9QWOB6DNV
系统      Android 17 / HyperOS 4.0.6.0.XAACNXM
内核      6.12.69-android16-6-g586bfab1b9c5-abogki536749445-4k
KMI       android16-6.12
已装       SukiSU Nova (com.sukisu.nova)、Shizuku Next 1.9.0_Next

JDK       <工作区>/tools/jdk-21.0.13.1+2
Gradle    <工作区>/tools/gradle-9.9.2
构建      gradle --offline --project-prop=kotlin.incremental=false :app:assembleDebug
SO 编译   NDK 29.0.14206865 的 aarch64-linux-android33-clang -O2 -static（不加 -lpthread）
```

### 真机测试三条铁律

1. **`uptime` 是硬门槛**（≥420s，建议 600s），但**不是充分条件**——还要看 slab 水位
2. **每次运行后必须重启**，失败也一样；panic 重启后要再手动重启一次
3. **禁止自动重试**——反复触发 UAF 有损伤内存的风险
