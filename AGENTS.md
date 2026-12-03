# Arbiter 项目状态基线（抗上下文压缩）

> **每次新会话或压缩后，先读本文件，不要凭记忆推断。**
> 本文件由人工维护，是项目事实的唯一可靠来源。与对话记忆冲突时，以本文件 + 磁盘文档为准。
> 最后更新：2026-12-03

---

## ⭐ 零、路径基线（先看这条，否则会找错地方）

**所有相对路径都相对「工作区根」，不是 `G:\Arbiter`。**

工作区根 = `C:\Users\Administrator\Documents\deepseek-harness\default-workspace`

| 用途 | 真实路径 |
|---|---|
| App 源码（**活仓库**） | `<工作区>/arbiter/repo/` ← 有 `.git`，只改这里 |
| 源码副本 | `<工作区>/arbiter/source-latest/` ← **非 git 仓库，不要改** |
| 文档 | `<工作区>/arbiter/docs/` |
| 链源码 / 自研实验 / 反编译产物 | `G:\Arbiter\...`（**资料盘，不放 App 代码**） |

⚠️ 曾经把 `arbiter/repo/` 误当成 `G:\Arbiter\arbiter\repo`，得出「文件全没了」的错误结论。
`G:\Arbiter\arbiter` 从来就不存在。

工具链：`<工作区>/tools/jdk-21.0.13.1+2`、`<工作区>/tools/gradle-9.9.2`。

---

## 一、项目是什么

**Arbiter** —— 安卓一键提权工具（App），用自己的 UI 封装多条已有的提权链。

| 项 | 值 |
|---|---|
| 包名 | `com.Harris.DSH.Arbiter` |
| 源码 | `arbiter/repo/`（39 个 .kt；MainActivity 约 4200 行） |
| 文档 | `arbiter/docs/`（11 份 .md） |
| 许可证 | GPL-2.0-only（自研部分） |
| UI | Compose Multiplatform + Miuix 液态玻璃，三主题（极简/液态玻璃/纸张），120Hz |
| 特色 | 「提权罗盘」径向选择器 |

**移植链的许可证**：Tea 4 链 Apache-2.0；woshigenm 98260/98499 MIT、99491 GPL-2.0；uhidroot GPL-2.0；月虹 yuehong MPL-2.0。

---

## 一·五、⭐ 四条链的准确定义（严禁混淆）

**用户明确定义，四条链是「平台 × CVE」两个维度的交叉，互不通用。**

| 编号 | 链 | 平台 | 设备 | CVE | 仓库 | 入口文件 |
|---|---|---|---|---|---|---|
| **L1** | **K90 Max 98260** | `prague` | Redmi K90 Max（2604FRK1EC） | CVE-2026-98260 | `chains-src/repos/prague-CVE-2026-98260-OS4.0` | `src/exploit-app.c` |
| **L2** | **玄戒 O1 98260** | `violin` | Xiaomi violin（25053RP5CC） | CVE-2026-98260 | `chains-src/repos/xring-CVE-2026-98260-OS4.0` | `native/exploit-98260.c` |
| **L3** | **K90 Max 99491** | `prague` | Redmi K90 Max（2604FRK1EC） | CVE-2026-99491 | `chains-src/repos/prague-CVE-2026-99491` | `src/exploit-prague-99491.c` |
| **L4** | **玄戒 O1 99491** | `violin` | Xiaomi violin（25053RP5CC） | CVE-2026-99491 | `chains-src/repos/XRING-CVE-2026-99491` | `native/xr99491.c` |

**两个正交维度：**

- **平台**：`prague`（Redmi K90 Max，天玑 9500，内核 6.12）↔ `violin`（玄戒 O1，内核 6.18.21-abogki553682993）
  - prague 指纹前缀：`Redmi/prague/prague:`
  - violin 的 link layout 使用 `violin_links_v1` / `violin_links_v2` 结构体
- **漏洞**：`98260`（posix_timer rbtree 受控写）↔ `99491`（uhid/wacom 造设备对 + 悬空对象）
  - 两者触发层毫无共通，共享的只有后半段（提权改 cred + KO 加载）

**禁止事项：**

1. **不得用 L1 的结论推断 L2/L3/L4**。L1 的偏移、profile 常量、link layout 只对 prague+98260 成立。
2. **不得用 L1 的源码"通吃"**。`exploit-app.c` 只实现 L1。
3. **跨平台实测会直接暴露**：把 L2 的二进制在 prague 上跑，会得到 `TARGET_PROFILE_GATE_FAIL`（已实测）；反之同理。
4. **四条链的 LICENSE 相同**（11345B，Apache-2.0），但**技术实现完全独立**。

**已验证状态：**

| 链 | 状态 | 证据 |
|---|---|---|
| L1 | ✅ **可复现** | `exploit-app.c` + `-O2 -static` 编译产物 SHA256 = `tea-orig-exploit` = `AB4E76D2…4B77CAA1`；`--stage0only` 首轮命中 |
| L2 | ⚠️ 仅编译验证 | native 可编译（2,310,544B），但在 prague 上 `TARGET_PROFILE_GATE_FAIL`（预期内） |
| L3 | ❓ 未验证 | 需确认设备是否有 wacom 驱动 / `/dev/uhid` 可达 |
| L4 | ❓ 未验证 | 玄戒 O1 平台，不在本机 |

---

## 一·六、⭐ 通用链战略（用户明确定义，优先级高于一切技术细节）

### 两条路线，性质完全不同

| 路线 | 目标设备 | 芯片 | 策略 | 理由 |
|---|---|---|---|---|
| **通用链** | 骁龙 / 天玑 的**通用安卓设备** | 高通 / 联发科 | **自研**（从 L1 抽象） | 标准 GKI 内核、符号布局遵循 AOSP、KASLR 与 link layout 可预测 → 适合外置偏移表 + 运行时解析 |
| **独立链驱动** | **玄戒 O1、海思麒麟** | 小米自研 / 海思 | **直接搬别人现成的链**，整包黑盒运行 | 自研 SoC + 深度定制内核（如玄戒的 `violin_links_v1/v2` 两套 layout），做通用不划算 |

### 通用链的基座是 L1（K90 Max 98260）

- K90 Max 是**骁龙/天玑通用安卓设备**的代表，**不是自研芯片**
- 所以 L1 可以被抽象成通用链，覆盖其它标准 GKI 设备
- 通用化的手段：**外置偏移表 + 内核镜像解析**，而不是给每台设备写死

### 明确不做的事（红线）

1. **不追求「一套代码通吃四条链」**。L1 改造的成果只服务通用链。
2. **不为玄戒 O1 / 海思麒麟 做通用化**。它们在软件里是**独立链驱动项**（黑盒搬运），不是通用链的分支。
3. **不把 L2 / L4 的技术假设带进 L1**。玄戒 O1 是自研芯片路线，两者不该互相污染。

### 这个划分与既有架构文档吻合

`arbiter/docs/chain-architecture.md` 里的两种接入模式正好对应：

| 架构文档 | 本战略 |
|---|---|
| **模块模式**（拆阶段、可替换、外置 profile） | = **通用链**（L1 抽象） |
| **黑盒模式**（原样跑整包、只做日志与判据） | = **独立链驱动**（玄戒 / 麒麟） |

### 现状教训（必须记住）

- 之前的纯自研实现 `G:\Arbiter\chain-native\stage0.c`（55KB）**改到面目全非且 18 轮不命中**，已冻结
- 正确起点是 **L1 的原始源码** `prague-CVE-2026-98260-OS4.0/src/exploit-app.c`（可复现构建、首轮命中）
- **自研 = 在 L1 原始源码上做外置化改造，不是在实验代码上继续打补丁**

---

## 二、当前进度（2026-12-03）

**阶段结论：SO 提权链已经不是卡点了。**
第八节「stage0 抢页」是 2026-12-02 的**历史分析**；第九节记录了同日的完整链路打通
（`prague-final --run` 一次通过：stage0 → stage1 → physical → cred → KO）；
12-03 又用 SukiSU Nova 真机验证了 late-load 路线。
**只读前八节会误判成「stage0 还失败」，别再白调一轮抢页参数。**

```
✅ 已打通（真机实测）
   - SO 全链：stage0 抢页 → stage1 任意读写 → 物理读写 → 改 cred → permissive → KO
   - 两条 KO 路线：finit_module（静态，rc=0）与 ksud late-load（动态，管理器接管）
   - 绕开 /data/local/tmp：SO 走 nativeLibraryDir，KO 走私有目录 + KSU_MODULE，表走 env

✅ 软件层（2026-12-03）
   - 终端：SH / ADB / ROOT 三模式统一走 PrivilegedShell.Handle（只有一条读写路径）
     · ADB 由 ShellRouter 自动路由 Stellar(PTY) → Shevery(Process) → Shizuku(UserService)
     · 命令写进 PTY（多轮交互，cd / export 生效），控制键 ^C / Tab / ↑ ↓ / Ctrl+D / 清屏
   - 罗盘：整文件重构（OrbitSpec 数据化 + Phase 状态机 + 进度环确认 + 三主题节奏）
   - 提权流程：鉴权 → 免责 → 选路线 → 罗盘 → 执行
   - 静态管理器支持列表（显示本机 KMI 是否有对应 KO）

⏳ 待真机验证（设备未连接时无法测）
   - Shevery 授权后 ADB 模式 `id` 是否为 uid=2000
   - `cd /data/local/tmp` 之后 `pwd` 是否保留（证明多轮）
   - `^C` 能否中断 `sleep 100`
   - Stellar PTY 下 `top` 排版是否正常
   - 动态路线的 KO 加载：SO 退出后 root 已消失，需交互式 shell 或管理器自动加载

⏳ 未完成
   - 动态路线自动化：目前只做到「SO 跳过 KO + 提示用户手动 late-load」
   - Route 2（LD_PRELOAD）按用户决定不做
```

---

## 三、设备基线

### 🔴 铁律：设备必须跑满 10 分钟才能测（2026-12-02 用户指出 + 数据验证）

**补充铁律 1（2026-12-02 实测确认）：无论成功还是失败，每次运行后都必须重启设备。**

**反例（差点误判）**：某次运行在 `pipe_cache_gate` 失败，日志里出现：
```
STAGE0_BOOTID_RESTORE_PASS reads=3 boot_id=a3afe707-...
KERNEL_STATE_RESTORE_PASS dirty=0
```
看起来「状态已复原、可以重跑」，于是直接重跑 —— 结果 **stage0 走到 TIMER_HOLD 就内核 panic，设备自动重启**
（boot_id 从 `a3afe707` 变成 `056028b3`，uptime 归零）。

**原因**：`dirty=0` 只表示**代码层面**的记录复原了，
内核里真正留下的残留并没有清：
- `posix_timers_cache` 里 freed object 的 freelist 状态
- 被 discard 的 slab 页在 buddy 里的位置
- RCU 待回收节点、`boot_id` 之外的其它被改写位置

⇒ **重启是唯一可靠的清理手段。不要相信任何"状态已复原"的日志。**

**补充铁律 2（2026-12-02 用户经验）：内核 panic 重启后，必须再主动重启一次。**

panic 触发的重启**不一定会把内存清干净**（掉电时序、内存保留区、某些固件行为都可能残留脏页）。
所以完整流程是：

```
panic → 设备自动重启 → 【再手动 adb reboot 一次】→ 等 uptime ≥ 600s → 才可测
```

**只 panic 重启一次就开测，提权成功率没有保证。** 这是用户长期实测得出的结论。

**补充铁律 3（2026-12-02 用户补充）：等待阈值可降到 7 分钟（420 秒），且【禁止自动重试】。**

- **时间**：不必死守 10 分钟。实测 2~5 分钟时系统启动仍慢、服务没起全；
  **7 分钟左右是系统服务大范围启用元件的时间**，此时可以开始尝试。
- **禁止自动重试**：不要写"失败→自动重启→自动再跑"的循环脚本。
  **反复触发 UAF 有损伤内存的风险**，务必人工judge每次结果后再决定是否再来一次。

**补充铁律 4（2026-12-04）：`uptime` 和 `active` 是两个独立变量，别混为一谈。**

我自己犯过一次这个错，记下来防止重犯：

| 变量 | 含义 | 判据 |
|---|---|---|
| **`uptime` 短** | 系统服务没起全、调度器行为异常 | **失败率 >95%**，必须先等 |
| **`active` 低** | 只是 cache 里常驻对象少 | **不等于不能命中** |

成功案例里见过 `SLAB_BASELINE active=256 total=256` 照样命中（`path=slice_keep`）——
但那是**机器跑了很久之后的低功耗态**，不是刚启动。

所以：「active 低也能命中」不能推出「刚重启也能跑」。
**先看 uptime，再看 active。**

**补充铁律 5（2026-12-04 用户实测）：取消提权后必须重启。**

UAF 跑到一半被中断，内核里会残留半改写的定时器对象和链表指针。
用户实测表现：**什么软件都打不开**，只有重启能恢复。

App 层已加提示弹窗；**不要在同一台机器上连续尝试，中间必须重启。**

**补充铁律 6（2026-12-04）：设备重启后处于 Direct Boot，安装 APK 会失败。**

症状：`INSTALL_FAILED_USER_RESTRICTED: Install canceled by user`
真实原因：**用户还没输密码解锁**，加密存储未挂载，系统拒绝安装。

⇒ 遇到这个错误先问用户「解锁了没有」，不要反复重试、也不要去改开发者选项。

**茶叶方的实测反馈：设备刚启动 5～10 分钟内，提权失败率 >95%。**

本机数据完全吻合：

| 运行 | 设备已运行 | SLAB_BASELINE | 结果 |
|---|---|---|---|
| 12:31 原版 | **84 分钟** | active=512（17 片） | ✅ 成功 |
| 14:0x 16064 | **115 分钟** | active=544（17 片） | ✅ 成功 |
| 14:2x 16064+check | 约 2 分钟 | active=224（7 片） | 💥 panic |
| 14:4x refill | 约 2 分钟 | active=224（7 片） | 💥 panic |
| 14:3x 原版 | 约 2 分钟 | active=160（5 片） | ✅（运气） |
| 14:4x 7872 | 约 2 分钟 | active=256（8 片） | ✅（运气） |

**结论（2026-12-04 修正）：`uptime` 是主判据，`active` 只能作参考。**

早期我把 `active` 当成唯一判据，是错的 —— 见上面「补充铁律 4」。
正确的判断顺序：

1. **先看 `uptime ≥ 420s`（建议 600s）** —— 这是硬门槛，不满足则失败率 >95%
2. 再看 `posix_timers_cache` 的 `total`（不是 active）：
   - `total` 太小（<300）说明 cache 从没被撑起来过，
     `drain_timer_freelist()` 会从「挤出空闲 slab」退化成「从零扩建」，
     结果是 `SLAB_SLICE_DROP` 只掉 1~2 片，B 片根本没 discard
   - `total` 到 800+ 时 drain 行为才是设计预期的样子
3. 提升 `total` 的办法：**让设备跑起真实负载**（播视频、开几个应用），
   而不是单纯干等 —— 定时器活动多了 cache 才会涨

**教训**：`active=224/7片` 那次（刚重启 10 分钟）与 `active=256/8片` 成功那次
数值几乎一样，但一个是「刚启动没起全」、一个是「跑久后的低功耗态」。
**光看数字分不出来，必须结合 uptime 一起看。**

**所以每次真机测试前，先确认 `cat /proc/sys/kernel/random/boot_id` 对应的 uptime ≥ 600 秒。**
用 `G:\Arbiter\chain-native\wait10m-run.ps1 -WaitSec 600 -Bin <binary>` 自动等待。
**不要重启完就立刻跑——这是之前连续 panic 的真正原因。**

### ⚠️ 报告纪律

**成功必须单独、明确地报，不能埋在日志里。**
每次成功要明确写出：`BOOTID_WRITE_PASS`、`q0`、`slide`、`kernel_base`、以及当时的 uptime 和基线。

---

| 项 | 值 |
|---|---|
| 设备 | Redmi K90 Max（prague），天玑 9500，`2604FRK1EC` |
| adb 序列号 | `AUBUNNY9QWOB6DNV` |
| 系统 | Android 17 / HyperOS 4.0.6.0.XAACNXM |
| 指纹 | `Redmi/prague/prague:17/CP2A.260605.016/OS4.0.6.0.XAACNXM:user/release-keys` |
| 内核 | `6.12.69-android16-6-g586bfab1b9c5-abogki536749445-4k` |
| KMI | android16-6.12 |
| 安全补丁 | 2026-10-01 |
| 执行域 | uid=2000(shell)，SELinux `u:r:shell:s0` |

**只有这一台设备可用于真机验证。**

**链可用性台账**见 `arbiter/docs/chain-ledger.md`：98260 ✅ 可用、99491 ⚠️ 理论、43499/43284 ❌ 已封（2026-09-01）、64560 ❌ 已封（10 月 OTA）。

---

## 四、三条 KO 加载路线（最终设计）

### 🔓 有 root 后新开的能力：运行时 BTF 可读（2026-12-03 实测）

**拿到真 root（`u:r:ksu:s0`）后测了三样，结论很关键：**

| 资源 | 结果 | 说明 |
|---|---|---|
| `/proc/kallsyms` | ❌ 地址全 0 | `kptr_restrict=2`，**连 root 也读不到地址**（但符号名可读） |
| `/sys/kernel/btf/vmlinux` | ✅ **可读，6.75 MB，magic 0xeb9f 正确** | 含全部结构体定义 |
| `/system/bin/bpftool` | ✅ **存在，v5.16.0** | 可直接 dump BTF |

**⇒ 结构偏移可以运行时现场取，不必再手工分析 boot.img 的 `.BTF` 段。**
**⇒ 但符号地址（22 个 `LINK_*` + 250 个 KO 符号）仍必须从 boot.img 离线解析。**

读取方式（**只读，无副作用**）：
```sh
su -c 'bpftool btf dump file /sys/kernel/btf/vmlinux format raw' > /data/local/tmp/btf-raw.txt
# 16 MB / 398646 行，含 11136 个结构
```

**⚠️ 拉取二进制要用 `adb pull`（先 `su -c cp` 到 tmp），
不能用 `adb shell ... > file` —— PowerShell 会按文本转码并加 UTF-16 BOM，文件就废了。**

### ⭐ BTF 交叉验证结果（2026-12-03，对我们 47 字段表）

| 项 | 结果 |
|---|---|
| 完全一致 | **15 项**（k_itimer、miscdevice 4 项、configfs_buffer 5 项、file_operations 4 项） |
| 设计性差异 | **2 项**（见下） |
| 表中缺失 | **14 项**（全是 `DP_CRED_*`，SO 里仍硬编码） |

**2 处差异都不是错误**：
- `fake_misc_record_stride`：BTF `sizeof=0x50`，我们用 `0x58` —— **故意多留 8 字节更安全**，已实测可用，不要改
- `cfg_record_bytes`：BTF `sizeof=0x80`，我们用 `0x68` —— 这只是**缓冲区长度**，实际只写到 0x20，够用

**21 个硬编码值已用 BTF 逐一核对，全部 100% 一致**（可与下表对照）：
```
DP_TASK_COMM_OFF 0x910 / TASKS 0x638 / PID 0x708 / TGID 0x70c
GROUP_LEADER 0x748 / REAL_CRED 0x8f8 / CRED 0x900 / task_struct size 0x1440
DP_CRED_SIZE 0xb8 / IDS 0x8 / SECUREBITS 0x28 / CAP_INH 0x30 / CAP_PRM 0x38
CAP_EFF 0x40 / CAP_BSET 0x48 / CAP_AMB 0x50 / SECURITY 0x80
USER 0x88 / USER_NS 0x90 / UCOUNTS 0x98 / GROUP_INFO 0xa0
```

### 📌 待办：把这 21 个也外置（同内核恒定，安全）

**不该外置的**（同机型也会变，属于「漏洞利用知识」或运行时探测）：
`DP_TASK_COMM_LEN`、`DP_TASK_SCAN_LIMIT`、`DP_TASK_STABLE_READS`、
`DP_TASK_SCAN_PASSES`、`DP_TASK_SCAN_RETRIES`、`race_cpu_base/limit`、
`timer_count`、`spray_*` —— **这些留在代码里**。

**产物**：`G:\Arbiter\chain-native\btf\{vmlinux.btf, btf-raw.txt}`　对比脚本 `compare-btf-conf.py`

### 📌 外置表已扩到 67 字段（2026-12-03 完成）

**`struct kernel_offsets`：47 → 67 字段，SO 现在零内核布局硬编码。**

| 类别 | 数量 | 来源 |
|---|---|---|
| slide 锚点 | 3 | kallsyms |
| 受控写锚点 | 3 | kallsyms |
| `LINK_*` 全局符号 | 19 | kallsyms |
| KASLR 约束 | 3 | 编译常量 |
| `k_itimer` / `miscdevice` / `configfs_buffer` / `file_operations` | 19 | BTF |
| **`task_struct` 字段** | **7** | **BTF（2026-12-03 新增）** |
| **`cred` 字段** | **14** | **BTF（2026-12-03 新增）** |

**3 类处理方式（按是否可用于编译期区分）**：

| 类型 | 处理 | 例子 |
|---|---|---|
| 纯偏移（20 个） | 直接 `(g_off.xxx)` | `DP_TASK_COMM_OFF`、`DP_CRED_IDS_OFF` |
| **数组大小（2 个）** | **保持编译期常量 + 加载时校验** | `DP_CRED_SIZE=0xb8`、`DP_TASK_SCAN_SIZE=0x2e8` |
| 静态初始化（1 处） | 改运行时 `init_cred_field_patches()` | cred 补丁表 |

**为什么后两类不能纯外置**：`DP_CRED_SIZE` 被用作 `unsigned char reads[N][DP_CRED_SIZE]` 的维度、
`DP_TASK_SCAN_SIZE` 被用作 `unsigned char region[DP_TASK_SCAN_SIZE]`，**必须是编译期常量**。
所以改成**加载时校验**，不符即 `exit(3)`（`cred_size_mismatch` / `task_scan_size_mismatch`）。

**新增校验**：21 个字段各一个 `NEED32`，缺任一即 `missing_field` 拒绝运行。

**产物**：`prague-ext3`（2,302,360 B）、`offsets-6.12.69-full.conf`（64 条）

**踩过的坑**：`cred_field_patches` 原是静态数组 `{DP_CRED_IDS_OFF, ...}`，
改运行期值后报 `initializer element is not a compile-time constant`，
**必须改成 `init_cred_field_patches()` 且在 `external_offsets_load()` 之后调用**——
第一次漏了调用，数组会全 0 导致 cred 补丁静默失效。

### 🔗 镜像解析必须能生成这 67 字段（联动点）——✅ 已完成（2026-12-03）

**`tools/gen-offsets-conf.py`：boot.img → 完整 67 字段 conf，全自动，不需要 root。**

实测结果（boot-406.img → 对比手工表）：

```
自动生成 67 项，手工表 68 项
共同 67：一致 67，不一致 0  ✅
仅手工表有 1 项：direct_bootid_parent
```

**管线**：
```
boot.img（64MB）
  → lz4_legacy.py         LZ4 legacy 解压      → kernel Image 39.65MB
  → kallsyms_dump 算法    解析符号             → 126,541 个符号地址
  → 纯 Python BTF 解析     .BTF 段 @0x19e82e4  → 168,481 个 type
  → 字段映射 + 派生        合并                 → 67 字段 conf
```

**关键验证：Image 内 BTF 与运行时 `/sys/kernel/btf/vmlinux` 的 SHA256 完全相同**
（`37d2c7e7bc5ec219db6148d4a874d9cfc05216db3d7b860adfafc567576b5f35`）
⇒ 离线解析与运行时读取等价，不需要 root。

**字段来源分工**：

| 来源 | 数量 | 方式 |
|---|---|---|
| kallsyms 直接取 | 22 | `uhid_misc`、`uhid_fops`、`module_direct_base` 都有符号 |
| BTF 结构偏移 | 38 | `cred`/`task_struct`/`k_itimer`/`miscdevice`/`configfs_buffer`/`file_operations` |
| init_task 派生 | 3 | `link_zero_r`=+0x980（pending）、`link_cycle_c`=+0x7b8（thread_node）、`link_cycle_d`=+thread+0x6b0 |
| 物理别名派生 | 2 | `direct_zero_x`=`direct_cycle_c`=`LINEAR_MAP+(init_task-KIMAGE_VADDR)+0x978` |
| 常量 | 1 | `misc_minor_max=0xfffff` |
| **需手工** | **1** | `direct_bootid_parent`（依赖 sysctl_bootid 的 rb_node 布局，属漏洞利用知识） |

**两个 OVERRIDE（BTF 值不用，用实测经验值）**：
- `cfg_record_bytes` = 0x68（BTF sizeof 是 0x80，但我们只写到 0x20）
- `fake_misc_record_stride` = 0x58（BTF sizeof 是 0x50，故意多留 8 字节，已实测可用）

**踩过的坑**：
1. `find_markers` 返回 **list** `[(off,count),...]`，要取 `[0]`
2. `find_token_index` 返回 **tuple** `(off, idx)`，要取 `[0]`
3. BTF 的 `str_base` 必须在 `_parse_types()` **之前**赋值（解析类型名要用）
4. 文件名带连字符不能 `import`，用 `importlib.util.spec_from_file_location`

### 🏆🏆🏆 Late Load 路线跑通（2026-12-03 11:11，SukiSU Nova，真机实测）


### 🏆🏆🏆 Late Load 路线跑通（2026-12-03 11:11，SukiSU Nova，真机实测）

**两条路线至此全部验证通过。**

```
SO 提权（ARB_SKIP_KO=1，保住 permissive）
  ↓  stage0 / stage1 / stage8 全通过（stage1 重试 8 次后 MISC_BRIDGE_RW_PASS）
root shell：uid=0 + enforce=0 + caps=0x1ffffffffff
  ↓  部署 KO 到 /data/adb/ksu/kmi-modules/android16-6.12_kernelsu.ko（200472 字节，成功）
  ↓  ksud late-load --kmi android16-6.12 --allow-shell --package-name com.sukisu.nova
管理器接管
```

**决定性证据：**
```bash
$ su -c 'id'
uid=0(root) gid=0(root) groups=0(root) context=u:r:ksu:s0     ← 真 KSU 域，不是半 root

$ grep kernelsu /proc/modules
kernelsu 544768 2 - Live 0x0000000000000000 (O)               ← 模块驻留

$ cat /sys/fs/selinux/enforce
1                                                             ← 管理器接管，调回 enforcing
```

**关键发现：加载的模块是 544768 字节，既不是我们放的 kpm.ko（200472），
也不是 kernelsu-prague.ko（404928）** ⇒ SukiSU Nova 内部还有一份自己的 kernelsu.ko
（可能在 `libluhetuvuni.so` 6.9MB 里）。
**我们「部署 KO 到固定目录」这个动作触发了它自己完成加载。**

⚠️ **日志里 `NO_MODULE` / `enforce_after=0` 是检查时机太早（加载异步），不是失败。**
判据必须延后重查，不能只看脚本末尾的即时状态。

**本轮同时证明：**
1. `ARB_SKIP_KO=1` 后 permissive 能保持到 shell（不会被提前恢复）
2. root shell 有完整 caps（含 CAP_SYS_MODULE）
3. `/data/adb/ksu/kmi-modules/` 在 uid=0 下可写、可建目录
4. stage1 的 `BRIDGE_RESET_FAIL ×8` 后会继续重试并成功 —— **不要一看到 reset fail 就判定失败**

**当时设备状态**：uptime 53439s（14.8 小时）、`posix_timers_cache` active=256/8 片、
boot_id 未污染（`4e6766cd`）、低负载。

### 🎯 彻底绕开 /data/local/tmp（2026-12-03 实测验证）

**用户实测 TMP 反复写会坏，所以三条路径全部改道：**

| 内容 | 存放位置 | 传递方式 | 验证状态 |
|---|---|---|---|
| **SO** | `nativeLibraryDir/libchain.so` | 绝对路径直接执行 | ✅ **实测可执行** |
| **KO** | App 私有目录 `filesDir/chain/` | env `KSU_MODULE` | ✅ uid=0 可读 |
| **偏移表** | 不落盘 | env `ARB_OFFSETS_TEXT` | ✅ 已在用 |

**SO 可执行性的决定性证据：**
```
$ ls -lZ .../lib/arm64/libchain.so
-rwxr-xr-x 1 system system u:object_r:apk_data_file:s0  2302360 libchain.so

$ .../lib/arm64/libchain.so
ENTRY_GATE argc=1 mode=none pid=6973
usage: .../libchain.so --preflight | --probe-task | --stageb | --stage0only |
       --bridgeonly | --pipeonly | --physonly | --run          ← 真的执行起来了

$ head -c 4 .../libchain.so | od -An -tx1
 7f 45 4c 46                                                  ← 可读
```

**⇒ shell 域对 `apk_data_file` 有 execute + read 权限，`/data/local/tmp` 完全不需要。**

**必需配置（AGP 8+ 不接受 manifest 里的 extractNativeLibs）：**
```kotlin
// app/build.gradle.kts
android {
    packaging {
        jniLibs {
            useLegacyPackaging = true   // ← 让 .so 解压到 nativeLibraryDir
        }
    }
}
```

**KO 路径本来就设计成可配置**（源码 L5442-5447）：
```c
/* App 把 .ko 解压到私有目录，路径由 KSU_MODULE 传进来。 */
static const char *ksu_module_path(void) {
    const char *path = getenv("KSU_MODULE");
    return path && *path ? path : KSU_MODULE_PATH;
}
```

**为什么 App 私有目录可行**：提权后是 uid=0 + permissive，
root 绕过 Unix DAC，permissive 不拦 SELinux ⇒ 读得到。

**产出的 APK 内容**（77.67 MB）：
```
lib/arm64-v8a/libchain.so                        2248.4 KB
assets/chains/98260/prague/kernelsu-prague.ko     395.4 KB
assets/chains/98260/prague/offsets.conf             2.3 KB
```

**新增 App 层模块**：
- `chainrunner/ChainEngine.kt` —— 路径解析 / SO 准备 / KO 解压 / 启动命令生成 / 独立验证
- `chainrunner/ChainSession.kt` —— 阶段判据（`ROOT_CHILD_HOLD_PASS` 等）、验证命令、重试语义

### 🗂️ KO 资产必须分区存放（2026-12-03 用户明确要求）

**通用 KO** 与 **专用链魔改 KO** 性质不同，盘上必须是两个平行空间，**任何查找路径都不允许跨区回退**。

| 类别 | 来源 | 适用范围 | 换链之后 |
|---|---|---|---|
| **通用 KO** | 管理器自己用 DDK 编的 | 管理器包名 × KMI | 仍然可用 |
| **专用链 KO** | 针对某条链魔改的 | 只对那条链成立 | 直接作废 |

```
files/ko/
  generic/<pkg>/<kmi>/kernelsu.ko      ← 通用（可从各管理器 release 下载后导入）
  dedicated/<chainId>/<file>.ko        ← 专用（随 App 打包）
```

`chainId` 统一为「平台-CVE」，与 ChainCatalog 对齐：`prague-98260` / `prague-99491` / `violin-98260` / `violin-99491`。
**四条链各自独立目录，不得合并，也不得共用一个 KO。**

实现：`chainrunner/KoStore.kt`；`ChainEngine.Config.chainId` 决定落到哪个专用目录。

⚠️ 混用的后果不是「可能不支持」，而是**加载后崩内核**（KCFI 类型字 / 结构体布局全不符）。

**待办**：
- [ ] 目前只有 `prague-98260` 一份 KO（从茶叶链扒出来的）
- [ ] 另外三条链的魔改 KO 需要各自准备
- [ ] `generic/` 区目前**完全为空** —— 需要按管理器 × KMI 从各自 release 下载后导入

### ⚠️ 管理器差异：KO 位置和名字各家都不同

| 管理器 | ksud 真身 | KO 位置 | KO 名字 |
|---|---|---|---|
| 官方 KSU | `libksud.so` | APK 内嵌 | `kernelsu.ko` |
| **XEC** | **`libxeccli.so`（19MB）** | **APK 里一个都没有** | 期望 `/data/adb/ksu/kmi-modules/android16-6.12_kernelsu.ko` |
| **SukiSU Nova** | **`libluhetuvuni.so`（6.9MB）** | `assets/kpm/modules/kpm-<KMI>.ko`（8 个，DDK 编译） | 同上，但实际加载的是它内置的第三份 |

**⇒ 必须用内容指纹找 ksud（4 个特征串 + `late-load --help` 验证），不能按文件名。**

### 🔴🔴 铁律一：KO 必须在所有 exploit 阶段【之后】加载

**茶叶原版的真实顺序（已从源码逐行核对，`exploit-app.c` L5896-5940）：**

```c
STAGE8_CHILD_TASK_CRED_FINAL_PASS      // 子进程 cred 验证通过
selinux_state = 0; kernel_write(...)   // 置 permissive
STAGE8_PERMISSIVE_PASS
printf("\033[1;32m[+]\033[0m ROOT_CHILD_HOLD_PASS child=%d uid=0 ...")   // ← 【冒绿字】
fflush(NULL);
{ int ksu = load_kernelsu_module(); }  // ← 绿字之后【立刻】加载 KO
atomic_store(&shared->child_shell_go, 1);
waitpid_exact(child, ...)              // 然后才是 root shell
```

**⚠️ 用户说的「stage1 命中后立刻死机」，真实事件是「冒绿字之后 KO 加载死机」。**
两件事在日志上几乎连着，看起来像 stage1 一命中就死，实际死在 `load_kernelsu_module()`。

**已验证：stage1 本身没问题。** `--bridgeonly` 实测：
```
BOOTID_WRITE_PASS slide=0x1751a00000
MISC_BRIDGE_OPEN_PASS fd=12071 observed=0xffffffd7d2e4ae48
MISC_BRIDGE_RW_PASS   marker=0x6e6562757365635f     ← 写入读回一致
BRIDGE_ONLY_EXIT
```
全程无 KO 参与，一次通过。**(由用户维护的经验 + 本次实测双重确认)**

**NDK 编译的 KO 死机点在三步之后：**
| 环节 | NDK KO 表现 |
|---|---|
| `ksu_patch_module` 填符号 | 能过 |
| `finit_module` | 可能返回 0（看似成功） |
| **模块 init 执行** | **崩** —— 结构体布局不对 / KCFI 类型字不对 |

玄戒文档记录：不加 `-fsanitize-cfi-icall-experimental-normalize-integers` 时
`ksu_init` 类型字是 `0x36b1c5a6`，内核期望 `0x6fbb3035` → `brk #0x8228`。

茶叶在 L5924 的注释：「加载失败不 hold：此刻内核状态已按预期改完，留着 root shell 让用户手工重试更有利。」
—— 他预期的是"加载失败"，而 NDK KO 是"加载后崩溃"，留 shell 救不了。

### 用户背景：他本人维护 XEC 的这条链

- 茶叶工具稳定后不再更新；**新管理器版本与新管理器由用户和另一位网友（用户名是表情包）维护**
- **用户重点负责 XEC**（`com.xecpro.kernel`，本机装的就是它）
- 经验：早期 XEC 的 late-load「很逆天」（即 Route 1 对 XEC 不可靠）
- NDK 编译 KO 导致「绿字后立刻死机」曾持续相当久

⇒ **优先做 Route 3（静态魔改 KO），Route 1 对 XEC 不可靠。**

### 🔴 铁律二：**禁止用 NDK 编译 KO**（用户实测：加载即死机）

用户历史实践：用 NDK 编译的 `.ko`，在「从 0 到 1」这一步（加载 KO）**直接死机**。

**原因（推断，与内核模块 ABI 有关）**：
- NDK 是用户态交叉工具链，**不是内核编译工具链**；
- 内核模块必须与目标内核的 `vermagic`、`CONFIG_MODVERSIONS`、结构体布局、
  编译器版本/优化假设完全匹配，否则加载后第一次调用就崩；
- `vermagic` 只校验主版本，**错的 KO 能被加载进去，然后在运行时炸**——
  这正是"加载成功但立刻死机"的表现。

**因此只允许两条路子：**

| 方式 | 说明 |
|---|---|
| **DDK（Driver Development Kit）** | 用 Android 官方的内核模块编译工具链，对目标内核 build 出 KO |
| **月虹的动态加载方式** | 不自己编 KO，用管理器自带 / 预编译产物 + 动态选择 |

⚠️ **绝不能**拿 NDK 编出来的 KO 去试，那不是"可能不支持"，是"必然死机"。

---

| 路线 | 归属 | 机制 |
|---|---|---|
| **Route 1** | 月虹动态① | `ksud late-load --kmi <KMI> --allow-shell --package-name <pkg>`（`yhroot_ksu_activate.sh`），KO 来自管理器自带的 ksud |
| **Route 2** | 月虹动态② | `LD_PRELOAD` 预置 `preload.so`，per-device（`BundledPayloadCatalog.kt` + `bundled_payloads.json`） |
| **Route 3** | 茶叶静态 | SO 填符号表 → `finit_module`，用自己的 modded KO |

**Fallback 规则（用户明确定死）**：
- 三条路线都在；1+2 走动态逻辑，3 走静态逻辑
- 用户可选优先级，或自动
- **动态失败 → 自动验证 route 3**
- **只选了 route 3 且失败 → 不再回头重试动态**

**静态 KO 约束**：
- 按 kernel-major 构建（6.12 / 6.6 / 6.18 互不通用）
- 同 major 构建（6.12.58 ↔ 6.12.69）仅在 **KO 具备动态符号填充** 时可互换
- 动态填充 = SO 先提供偏移表，KO 自己补缺失符号
- 难点：缺失符号的**数量与位置跨设备会变**（以前只做过固定缺失）
- **route 3 不得依赖任何管理器的机制**（XEC/SukiSU/7kimisu 可能改过官方 `symbol_resolver.c`）；可参考，不可依赖

---

## 五、外置偏移表：完整清单（不是 250 条）

| 类别 | 数量 | 来源 | 说明 |
|---|---|---|---|
| `LINK_*` | **22 个** | kallsyms | 利用偏移 link 地址（`sysctl_bootid`、`misc_list`、`init_task`、`selinux_state`…） |
| slide 反推锚点 | **3 个** | kallsyms + BTF | `LINK_ZERO_R` / `LINK_CYCLE_D` / `LINK_CYCLE_C` |
| KO 符号 | **231～250 条** | kallsyms | **数量随支持的管理器方案数变**（官方 KSU 231，加 Next/SukiSU/7kimisu 到 250） |
| `DP_*` 结构偏移 | **52 个** | BTF | cred / task_struct / page 字段偏移 |
| CPU 绑定 | 2 个 | 运行时探测 | `race_cpu_base` / `race_cpu_limit` |
| `FAKE_*` | 若干 | BTF 推导 | 可并入 `DP_*` |

**现有格式**：纯文本 CONF（`offsets-6.12.69.conf`），机制在 `G:\Arbiter\chain-native\offsets_external.{c,h}`：
- **112 个 `ARB_FIELD` 字段，`seen[4]` 位图（256 位，上限由编译期断言 `arb_seen_check` 守住）**
- 文件头 `# kernel_release:` 用于精确匹配（不一致即拒绝加载，防死机）
- 缺项**硬失败**：`require_seen()` → `missing required field '%s'`，不静默回落
- 值域校验：slide 三锚点必须互异、`kaslr_align` 必须 2 的幂、`kaslr_slide_min < end`
- **纯文本够用**，加字段只需加一行 `ARB_FIELD()`

**⭐ 参数三分类（2026-12-02 完成，详见 `G:\Arbiter\chain-native\OFFSETS_CLASSIFICATION.md`）**：

| 类别 | 判据 | 归属 | 数量 |
|---|---|---|---|
| ① 镜像可解析 | kallsyms / BTF / ELF header 能给出 | **外置表** | 112 字段 + 250 KO 符号 |
| ② 只能内置 | 漏洞利用知识 / 调优 / 派生值 | **SO 写死** | 21 |
| ③ 运行时读取 | `getpagesize` / `sysconf` / `/proc` | 不进表也不写死 | ~6 |

**红线：① 和 ② 不得共存**。不存在「赋值用外置、判断用硬编码」的灰色地带——原代码里 `direct_bootid_parent == PRAGUE_DIRECT_BOOTID_PARENT` 这类值比较，在换设备时会导致 `use_delete_cpus` 静默算错。

**机制待办**：
- [ ] 按 profile 区分必填集（现在 `group_check()` 是固定集合）
- [ ] 一键生成完整 conf（串起 `btf_query.py` + `ksu_sym_audit.py` + `btf_recheck.py`）

### 三条铁律（来自茶叶 AI 的避坑指南 `G:\我自己的工具\文档文件\reply-so-external-table.md`）

1. **slide 锚点不能拆开**——只校验「范围 + 2MB 对齐」，**错表也可能猜出合法 slide**，然后全程在错地址上跑，炸点跟表看起来无关。
2. **符号表条数 = 支持的管理器方案数**，不是固定值。**少一条就是 `KSU_SYM_MISS`，模块加载失败。**
3. **CPU 绑定硬编码换设备必挂**——`race_cpu_limit=4, base=2`，核数不够直接 `RACE_CPU_LIMIT_GATE_FAIL`。

### 编译硬约束

| 约束 | 原因 |
|---|---|
| **不加 `-lpthread`** | Android 的 pthread 在 libc 里，加了反而链接失败 |
| **必须 `-static`** | 动态链接器介入后 `clone`/`execve` 行为边界变了 |
| **固定 `-O2`** | 时序窗口依赖优化等级（指令数变了，race 胜负手就变） |

### 防死机三道闸

1. `uname -r` 精确匹配
2. 偏移表 `kernel_release` 匹配
3. KO KMI 匹配（vermagic 只查主版本，错 KO = 直接内核恐慌）

### ⚠ 镜像/BTF 获取的真实边界（2026-12-02 实测）

| 资源 | uid=2000(shell) | 证据 |
|---|---|---|
| `/sys/kernel/btf/vmlinux` | ❌ Permission denied | 用户提醒 + 实测 |
| `/proc/kallsyms` | ❌ Permission denied | 实测 |
| `/dev/block/sdc37`（boot_a） | ❌ Permission denied | `brw------- root root` |
| `/dev/block/by-name/init_boot_a` | ❌ Permission denied | 实测 |

**结论：**
- **不能**「App 自动从设备抓镜像」——块设备权限 600 root，且 BTF/kallsyms 均被 SELinux 拒；
- **不能**运行时解析 BTF——BTF 只在**内核 Image 的 `.BTF` 段**里，需从文件离线解析；
- **能**：用户提供 `boot.img` → App 有文件读权限 → 解 kernel 段 → 读 `.BTF` → **全程不需要 root**。

**因此「auto img 解析」的准确定位 = 用户给文件、App 自动解析**，不是 App 自己找镜像。
这也是茶叶/月虹都选「预编译表 + 手工分析」的原因：没有 root 拿不到镜像，是死结。

**表的三条来源（对应三种自动化程度）：**

| 来源 | 自动化 | 前提 |
|---|---|---|
| 内置（预先分析） | 全自动 | 覆盖主流机型 |
| 用户导入 boot.img 本地解析 | 半自动 | 用户能拿到固件包 |
| 在线下载 | 全自动 | 我们维护服务器 |

> 月虹的 100+ 个 `libksu_*.so` 相当于把「在线表」直接打进 APK——它用体积换自动化。

### ⚠ `/data/local/tmp` 是危险区（用户实测）

- Shell 域（`u:r:shell:s0`）**只有 `/data/local/tmp` 可执行**，SO 自身躲不掉，但**只推一次**并校验 SHA256。
- **该目录会坏**：茶叶原版往 TMP 反复推 KO 时出现过推送失败，**只有恢复出厂设置能解决**。
- **因此：任何每次运行都要传的数据，禁止落 TMP。**
  - 偏移表 → **stdin**（length-prefixed blob）
  - KO → **stdin + `memfd_create` + `finit_module(fd)`**（不落盘）
- App 私有目录（`/data/data/...`）SO 在 shell 域**读不到**，所以「SO 自己去表库里挑」这条路在独立可执行形态下不可行——选表必须在软件层做，然后把内容喂进来。

### 偏移表与 SO 的衔接（待实现）

**传内容，不传路径。** 容器格式（照 GhostKey 的 `kernel_table_load_from_stdin`）：

```
[4B table_len][table 文本][4B ko_len][KO 二进制]
```

- **二进制安全**：若通道是 pty（`ShellPtySession.kt`），行规程会破坏二进制 → 走 **base64**（体积 ×1.33，代价可接受）。
- **校验源必须是 SO 自己**：SO 调 `uname()` 取 release，与表头 `# kernel_release:` 逐字比对；`expected_release` **不接受外部传入**（软件层可能选错表，错表 = 内核 panic）。
- 新增接口：`arb_stream_read()` / `arb_offsets_load_mem()`（从内存解析，不接路径）。

---

## 六、媒体/资料位置

| 内容 | 路径 |
|---|---|
| **L1** 源码（prague 98260，自带 main，可直接编译成 native） | `G:\Arbiter\chains-src\repos\prague-CVE-2026-98260-OS4.0\src\exploit-app.c`（268KB，6646 行） |
| **L2** 源码（violin 98260，**独立工程，不是 L1 的 native 版**） | `G:\Arbiter\chains-src\repos\xring-CVE-2026-98260-OS4.0\native\exploit-98260.c`（387KB，9094 行） |
| **L3** 源码（prague 99491，uhid/wacom） | `G:\Arbiter\chains-src\repos\prague-CVE-2026-99491\src\exploit-prague-99491.c` |
| **L4** 源码（violin 99491） | `G:\Arbiter\chains-src\repos\XRING-CVE-2026-99491\native\xr99491.c` |
| 茶叶源码（stage0 全部实现，58KB） | `G:\Arbiter\chain-native\B-茶叶源码.zip` → `src/race_98260.inc` + `src/tea-stage0-key-functions.c` |
| **茶叶成功日志（黄金基线）** | 同 zip 的 `logs/tea-success.log`，也在 `G:\Arbiter\chain-native\tea-stage0only.log` |
| 茶叶成品二进制 | `G:\Arbiter\chain-native\tea-orig-exploit`（2.2MB，**未 strip**，5820 符号，ELF aarch64 静态） |
| 成品 SO | `G:\Arbiter\chains-src\janus-99491-prague\lib\arm64-v8a\libexploit.so`（2.17MB，Type=**EXEC** 不是真 SO） |
| 自研工作目录 | `G:\Arbiter\chain-native\`（stage0.c 等，全部实验代码） |
| 月虹项目 | `G:\Arbiter\chains-src\repos\yuehong-privilege-assistant`（含 `third_party/ghostkey`、`extract_rs` Rust 解析器） |
| 源码仓库群 | `G:\Arbiter\chains-src\repos\`（10 个 repo） |
| 上下文 dump | `arbiter/tools/_ctx_dump/`（103KB + 204KB + 若干） |

---

## 七、关键结论（已验证，不必重查）

1. **⭐⭐ `send(8192)` 的数据区不进 slab，走 page allocator，order = 2（16KB）。**（V1 实测 2026-12-02，修正了茶叶 AI 的 order-3 结论）
   - `KMALLOC_SHIFT_HIGH = PAGE_SHIFT + 1 = 13` ⇒ **kmalloc 常规 cache 上限 = 8192**
   - `__alloc_skb(8192)`：`align(8192) + align(320) = 8512 > 8192` ⇒ 走 `kmalloc_large()` ⇒ 直接 `alloc_pages()`
   - `get_order(8512)` = 3 页 ⇒ **order-2（16384 B）**
   - **V1 实测证据**：192 次 `send(8192)` 后 `skbuff_head_cache` +200，**`kmalloc-8k` 460→460 完全不变，`kmalloc-16k` 在本内核根本不存在**，所有 cache 的 `num_slabs` 全部不变
   - ⚠️ 茶叶 AI 的「`kmalloc-16k` / order-3」结论错误：它没考虑 `KMALLOC_SHIFT_HIGH` 上限，推出的 cache 不存在
   - B 片 = `posix_timers_cache` = **order-1（8KB）**；order-1 → order-2 **只需 1 次 buddy 合并**（比 order-3 的 3 次容易得多）
   - ⚠️ 我此前「8192 → order-1」的推导也错：**错在没先确认 `data_len` 是否 > 0**（`8192 < SKB_MAX_ALLOC` 时 `data_len=0`，`alloc_skb_with_frags` 的 `while (data_len)` 一次都不进）
   - **⭐ 由此得到一个未验证的改进方向**：现在 spray 发 8192，只覆盖 order-2 块的**前半**；若 B 片落在 offset 8192 就永远盖不到（50% 浪费）。改发 **16064 字节**（= `SKB_MAX_ALLOC`）：`16064+320=16384` ⇒ `get_order=2` **order 不变**，但数据覆盖 0~16063，**B 片在哪个半区都能盖到 +0x78**。待验证。
2. **OS4.0.6.0 与官方 PoC 假设的 OS4.0.0.14 内核符号完全一致**：`init_task=0xffffffc08256d900`、`selinux_state=0xffffffc082809bc8` 逐字节相同。因为两者用同一份 GKI 镜像，小米只改系统分区。**所以官方 PoC 的偏移在本机有效。**
3. **成品二进制无法打补丁**：搜 `0xffffff800269f0d8` 8 字节立即数 = 0 次，搜 `movz #0xf0d8` / `movk #0xff80,lsl32` = 0 次。常量不以立即数形式存在，定位不到。
4. **skbuff 壳会抢占 order-1 页**：spray 18000 次 send 时 `skbuff_head_cache` 从 269 涨到 832 片（+563），`alloc_skb` 在 frag 分配之前执行。
5. **⚠️「页在 105ms 归还」这条已被本机实测否定**：官方源码注释说约 105ms，但本机原版 `--stage0only` 等了 **10516ms** 才放行、**仍然命中**，说明 B 片 discard 后会一直留在那里。**「必须早喷、晚了就没」的推断不成立。** 别再用这条做决策。
6. **实测可用观测通道**：`/proc/meminfo`、`/proc/zoneinfo`（含 pagesets count/high/batch、Normal zone `pages free`）、`/proc/slabinfo`。**不可读**：`/proc/buddyinfo`、`/proc/pagetypeinfo`、`/sys/kernel/slab/*`（SELinux 拒绝）。
7. **GhostKey 从未在本机成功过**（用户实测 7~8 次全失败），根因是它依赖 tracefs 泄露 KASLR；本机 tracefs 受限。它的 `struct kernel_offsets` 外置表架构值得借鉴，但**不能作为主线**。

---

## 八、历史分析：stage0 抢页（2026-12-02 第六轮答复后重新定性）

> ⚠️ **本节是历史分析，不是当前状态。**
> 同日 16:2x 已在同一台设备上跑通完整链路（见第九节），2026-12-03 又实测了 late-load 路线。
> 保留本节是因为里面的 order 模型修正（`send(8192)` 走 page allocator order-2）依然有效，
> 但**不要再按这里的「卡点」去调抢占参数**。

**现象**：18 轮全部 `touched=0`，`boot_id` 未改写，且不 panic。

**⭐ 新定性（V1 实测后修正）**：不是「抢不到」，而是**分配档位不匹配 + 覆盖范围不足**。
- spray 实际走 **page allocator order-2（16KB）**（V1 实测：`kmalloc-8k` 不变、无 `kmalloc-16k`、`skbuff_head_cache` +200）
- B 片是 `posix_timers_cache` 的 **order-1（8KB）** ⇒ 两者不同档，`pcp->lists` 不互借
- 唯一通路：B 片 `discard_slab → __free_pages → free_area[1]` 后靠 buddy **合并 1 次升到 order-2**（比原来以为的 3 次容易）
- **而且**：spray 只发 8192 字节，order-2 块是 16384 ⇒ **只覆盖前半**，B 片若在 offset 8192 则永远盖不到（50% 浪费）
- 喷更多次没用（18000 vs 60000 都一样）⇒ 瓶颈不在数量，在「档位 + 覆盖」

**关键证据（两边日志并排，茶叶 AI 的对比）**：

| 项 | 参考实现（命中） | 我们（miss） |
|---|---|---|
| force_rcu 前片数 | 42 | 35 |
| drain 后片数 | 26 | 19 |
| `SLAB_SLICE_DROP` | 42→26（掉16） | 35→19（掉16） |
| drain 放行时刻 | **2398 ms** | **1640 ms** |
| spray 次数 | 18000 | 60000 |
| `TIMER_HOLD gained` | **288**（9片） | **184**（≈5.75片） |

**两边掉片数完全一样（都是 16）** ⇒ **B 片在两边都 discard 了**，「B 片没 discard」这条嫌疑排除。

**真正的差异是时间**：参考实现 drain 用 2398ms，我们 1640ms，差 **758ms** —— 可能就是 B 片完成「pcp → buddy → 合并到 order-2」所需时间。**放行越早，合并越没发生，order-2 分配就从别处拿页。**

**`touched=0` 的含义也要修正**：`arb_spray_scan()` 检查的是**收回来的 fragment 副本**，所以它**只能回答「spray 有没有覆盖 B 片」，不能回答「B 片后来怎么了」**。B 片另有一条出路：被 `drain_timer_freelist()` 的 SIGEV_NONE 占位 `kmem_cache_zalloc` 拿到并清零 → `+0x78=0` → `rb_erase` 读 `parent==NULL` → 走 `if (parent)` 跳过分支 → **无害收敛，不 panic 也不改写**。这正是「不崩但也没中」的解释。

**另一处必须修的问题**：`checked=60000` 与 `ARB_SPRAY_REPEATS=3`（6000×3=18000）对不上，说明**发送循环次数与 scan 读取长度不一致** → 字节流错位 → `touched` 读数不可信。**必须先对齐，否则所有读数作废。**

**茶叶 AI 给出的验证顺序**：
- **V1（10分钟）**：探针从 `kmalloc-8k` 换成 **`kmalloc-16k`**，跑 192 次 `send(8192)` 看 `active_objs` 是否涨 ≈192。涨 ⇒ 走 slab，page frag 假设坐实。
- **V2（半天）**：drain 放行后再固定等 **800ms** 才喷（对齐 2398ms），同时采 drain PASS 时刻与 spray 之后的 `slabs` 和 `free_area[1]`/`free_area[3]`。
- **V3（半天）**：`ARB_NO_SPRAY=1` 时补读 `slabs`（此前只验证了「不 panic」，没读片数）。

**茶叶成功日志的关键数值（黄金基线，用于对照）**：
```
SLAB_BASELINE active=704 total=832
RCU_FORCE elapsed_us=78944
SLAB_DRAIN_PASS active=672 total=832 ceiling=1216 wait_ms=2398
SLAB_SLICE_DROP before=42 after=26
TIMER_HOLD stage=pre_reap held=288 gained=288
HOOVER_OFF sends=13299444
BOOTID_WRITE_PASS attempt=1 q0=0xffffff800269f0d8 q1=0xffffffe8b1b6e280 slide=0x282f600000
```

**参考实现本机复现基线（2026-12-02，原版 `--stage0only` 首轮命中）**：
```
SLAB_BASELINE active=512 total=672
RCU_FORCE attempt=1 elapsed_us=77424
SLAB_DRAIN_PASS attempt=1 active=608 total=768 ceiling=1024 wait_ms=10516
SLAB_SLICE_DROP attempt=1 before=36 after=24
TIMER_HOLD stage=pre_reap held=288 active=768 total=768 gained=288
BOOTID_WRITE_PASS attempt=1 q0=0xffffff800269f0d8 q1=0xffffffebf776e280 slide=0x2b75200000
```
> 注意：本机这次 drain 等了 **10516ms** 仍命中 ⇒ **不存在「等太久页会被抢走」的问题**，B 片会一直留在那里。此前「105ms 归还所以必须早喷」的推断不成立。

---

## 九、下一步计划

### 📋 2026-12-04 待办（用户明确的架构决策，明天先做这个）

**当前状态：提权链已完整跑通**（2026-12-04 00:58 实测，late-load 成功，
`uid=0 context=u:r:ksu:s0` + `kernelsu 544768 Live` + `enforce=1`）。
静态路线**尚不可用**，原因见下。

#### ① 静态注入必须由 App 层完成，不能交给 SO

用户明确：**SO 尾部那套自主加载已经砍掉**，目的是让动态/静态都能支持。
所以 SO 永远带 `ARB_SKIP_KO=1`，只负责「提权到 root + permissive」，KO 由 App 层在 root shell 里注入。

现状缺陷（明天要修）：

| 缺什么 | 具体问题 |
|---|---|
| **加载器** | `StaticKoExecutor.commands()` 调 `${workDir}/arb-ko-loader`，**这个文件不存在**。包里只有 libchain.so / KO / 偏移表。`precheck` 也不检查 loader，会直接执行不存在的文件 |
| **slide 传递** | SO 用 `ARB_SLIDE=0x...` 环境变量把 slide 传给 root shell，**App 层从没解析过**，`env.slide` 恒为 0，`precheck` 直接拒 |

**方案**：给 SO 加独立入口，复用已有的 `ksu_patch_module` + `finit_module`：

```
libchain.so --run              提权（永远 ARB_SKIP_KO=1）
libchain.so --load-ko <path>   静态注入：填符号 + finit_module，不碰提权
```

需要改 SO 源码 + 重编译（用户确认「App 层加载 KO 的能力编译时验证过，可行」）。

#### ② 动态 / 静态是**两个独立选项**，不是同一管理器的两种模式

用户明确：同一个管理器如果两边都支持，选择界面要**分别列出两条**，不能合并成一个。

带一个 KO 执行器模块即可。

#### ③ late-load 可行性检测必须前置到软件层

用户明确要求：动态选项在**选择界面就判断并置灰/不可选**，提示「该管理器不支持动态加载」，
而不是等 SO 提权完、到 App 层加载时才发现没有 KO 文件。

已知案例：**XEC 的 APK 里一个 KO 都没有**，无法动态支持。

现状缺陷：`KsudLateLoadExecutor.precheck()` 只检查
`ksudPath` / `managerPackage` / `KsudKmi.isVulnerable(kmi)`，
**没检查管理器是否真的有内嵌 KO** —— 这是漏洞。
`KO_SEARCH_PATTERNS` 已有路径模板，扫不到就该判不可用。

#### ④ 明天先测静态支持

流程：从各管理器 release 取 KO（或自己 DDK 编）→ 按
`<前缀>-<版本>-<KMI>.ko` 命名放进 `files/ko/generic/` → 选静态路线 → 验证注入。

本机：KMI `android16-6.12`，内核 `6.12.69-...g586bfab1b9c5`，偏移表命中
`builtin-k90max-os4-406.conf`。静态 KO 版本必须与已装管理器版本一致（强校验已实现）。

#### ⑤ 成功率现状（2026-12-04 凌晨实测，供明天参考）

6 次尝试 2 次成功（≈33%）。失败模式只有一种：`changed=1` → `STAGE0_MISS_NOT_PROVEN`。
成功的两次都是 `ATTEMPT_DEFER`（attempt=1 无 discard）→ attempt=2 命中。

**这是 UAF 抢页的固有概率性，没有「安全失败」选项**（失败即 panic）。
所以通用支持的定位应是「失败后能恢复」，不是追求单次高成功率。

### 🏆🏆🏆 完整链路打通（2026-12-02 16:2x，本机实测，全程未死机）

**`prague-final --run` + `PRAGUE_NO_SHELL=1`，一次通过，uptime 2218 秒全程未重启。**

```
OFFSETS_LOADED           外置偏移表加载（10 字段全部来自表）
SLAB_BASELINE            active=556 total=736
BOOTID_WRITE_PASS        q0=0xffffff800269f0d8 q1=0xffffffd7d3f6e280 slide=0x1751a00000   ← stage0
STAGE0_GATE_PASS         kernel_base=0xffffffd7d1a00000
MISC_BRIDGE_OPEN_PASS    fd=12071 observed=0xffffffd7d2e4ae48
MISC_BRIDGE_RW_PASS      marker=0x6e6562757365635f                                    ← stage1 任意读写
PHYS_LAYOUT_PASS         memstart=0x80000000 kimage_voffset=0xffffffd751a00000
PHYS_READ/WRITE_PASS     物理页读写 + PHYS_RESTORE_PASS 复原
PHYS_IMAGE_READ_PASS     virtual=...d3f6e210 physical=0x8256e210 comm=swapper/0      ← 能读内核数据
STAGE8_ENV_GATE_PASS     uid=2000 context=u:r:shell:s0
STAGE8_DIRECT_SELINUX_PASS  phase=parent-open 1→0 / parent-close 0→1
[+] ROOT_CHILD_HOLD_PASS uid=0 context=shell selinux_permissive=1                     ← 【冒绿字】
KSU_PATCH_SYMBOLS        （符号填充成功，无 missing）
KSU_LOAD_PASS            rc=0 loaded=1 module=/data/local/tmp/kernelsu-prague.ko       ← ★ KO 加载成功
[+] 提权成功！KernelSU 已加载。
=== exit=0 ===
```

**内核侧确认（独立验证）：**
```
$ grep kernelsu /proc/modules
kernelsu 221184 0 - Live 0x0000000000000000 (O)      ← 模块真实驻留
```

**这一轮同时证明了四件事：**
1. **外置偏移表**可用于完整链路（不是只能跑 stage0）
2. **`prague-final` 二进制完整可用**（stage0 → stage1 → physical → stage8 → KO）
3. **KO 用对（DDK 编译）就能加载成功** —— 印证用户「换 DDK 就好了」的经验
4. **全程不死机**：uptime 从 1907s 到 2218s，boot_id 未变

**正确的验证姿势**：`PRAGUE_NO_SHELL=1` + `--run`。
原因（源码 L5741-5756）：App 场景没有 tty，`sh -i` 会永久阻塞在 read，主进程 waitpid 永不返回。
置该变量后 child 打印结论即退出，而 **parent 仍会先加载 KO 再放行 child**，所以完整链路照样走完。

脚本：`G:\Arbiter\chain-native\run-full-chain.sh`　日志：`run-full-chain.log`

---

### ✅✅✅ 里程碑：外置偏移表真正接入 + UAF 跑通（2026-12-02 15:29）

**这一版 = 原版载荷(8192) + 偏移值全来自外置表。**

```
OFFSETS_LOADED release=6.12.69-android16-6-g586bfab1b9c5-abogki536749445-4k
               zero_r=0xffffffc08256e280   image_base=0xffffffc080000000
               bootid=0xffffffc08282c1d8   direct_parent=0xffffff800269f0d8
               direct_child=0xffffff800256e278

attempt=1: SLICE_DROP 29→17, held=154  → 未命中，但【没有崩】
attempt=2: SLICE_DROP 37→21, held=314  → BOOTID_WRITE_PASS
           q0=0xffffff800269f0d8  q1=0xffffffef0a16e280  slide=0x2e87c00000
```

#### ⭐ 最重要的发现：原版载荷 miss 时不崩，会重试

`attempt=1` 没命中却活着，程序继续 `attempt=2` 并命中。
而 16064 / 7872 版本 miss 时**直接踩 freelist 崩掉**，没有第二次机会。

**这才是「原版 4/4 vs 我的改动 2/6」的真正原因**——不是命中率，是**未命中时的存活能力**。

按版本统计（2026-12-02 全部真机测试）：

| 版本 | 次数 | 成功 | 成功率 | miss 是否崩 |
|---|---|---|---|---|
| **茶叶原版 8192** | **4** | **4** | **100%** | 否 |
| 16064（order-2 全覆盖） | 3 | 1 | 33% | **崩** |
| 7872（order-1） | 3 | 1 | 33% | **崩** |

⚠️ **「order-1 不需合并所以更稳」这个推断已被实测推翻。** 直接拿 order-1 也可能拿到别的页，
B 片仍留在链表里没被覆盖 → 崩。**载荷已回退到 8192。**

#### 外置偏移表接入方案（已实现并验证）

| 项 | 实现 |
|---|---|
| 结构体 | `struct kernel_offsets g_off`，10 个字段 |
| 宏 | `LINK_*` / `KASLR_*` 全部改为 `(g_off.xxx)`，调用处零改动 |
| 加载 | `external_offsets_load()`，从 `ARB_OFFSETS_TEXT` 读，main 里在 `configure_standalone` 之前 |
| **无表** | `OFFSETS_FAIL reason=no_table` → **exit(3)，拒绝运行**，不回落硬编码 |
| 表头不符 | `OFFSETS_FAIL reason=release_mismatch declared=... actual=...` |
| 缺字段 | 逐个报 `OFFSETS_FAIL reason=missing_field key=<名字>`，最后 `count=N` |
| 锚点重复 | `OFFSETS_FAIL reason=anchors_not_distinct` |
| 值域 | `kaslr_align` 必须 2 的幂、`slide_min < slide_end` |

**同时修掉了一处致命隐患**：原代码用 `direct_bootid_parent == PRAGUE_DIRECT_BOOTID_PARENT`
这种**值比较**来决定 `use_delete_cpus`。外置表生效后表值 ≠ 硬编码常量，比较恒为假，
会静默走错分支。已改为 `g_profile == STANDALONE_PROFILE_PRAGUE`（枚举前移到文件前部）。

产物：`G:\Arbiter\chains-src\repos\prague-CVE-2026-98260-OS4.0\src\prague-final`（2,298,336 B）
测试脚本：`G:\Arbiter\chain-native\run-ext-table.sh`（内嵌表，不落额外文件）

#### 七次成功汇总

| # | 版本 | uptime | attempt | slide |
|---|---|---|---|---|
| 1 | 原版 | 84 分钟 | 1 | `0x2b75200000` |
| 2 | 16064 | 115 分钟 | 1 | `0x17afc00000` |
| 3 | 原版 | 2 分钟 | 1 | `0x10e4a00000` |
| 4 | 7872 | 2 分钟 | 1 | `0x2414600000` |
| 5 | 原版 | 606 秒 | 1 | `0x2e9ea00000` |
| 6 | 原版 | 606 秒 | 1 | `0x2c22c00000` |
| **7** | **外置表+8192** | **620 秒** | **2** | **`0x2e87c00000`** |

---

### ⭐⭐⭐ 突破：载荷改 order-1（7872 字节）（已被推翻，见上）

**核心洞察**：`send` 的分配阶 = `get_order(align(payload) + align(320))`

| payload | size | order | 拿 B 片需要 |
|---|---|---|---|
| 8192（原版） | 8512 | **2** | 必须先与 buddy **合并** ← 概率来源 |
| 16064 | 16384 | **2** | 同上，且覆盖更全 |
| **7872（新）** | **8192** | **1** | **和 B 片同阶，直接拿，不需要合并** ✓ |

7872 + 320 = 8192 = 正好 2 页 ⇒ **order-1**，与 `posix_timers_cache` 的 B 片同阶。
代价：只能覆盖 32 个槽里的 30 个（93.75%），换掉「必须合并」这个赌运气环节。

**实测（2026-12-02，同一台设备）**：

| 版本 | 片数判据 | 结果 |
|---|---|---|
| 茶叶原版 8192（order-2） | KEEP 14→15 | ✅ 命中 |
| 16064（order-2，覆盖全） | DROP 28→16 | 💥 **panic** ×2 |
| **7872（order-1）** | **DROP 29→17** | ✅ **命中且不崩** `slide=0x2414600000` |

**关键**：7872 这次走的正是之前必崩的 `SLAB_SLICE_DROP` 路径（片数 29→17），
`TIMER_HOLD held=142`（比之前崩的 151/156 还低），**却没有 panic**。
⇒ 说明安全与否不取决于 TIMER_HOLD 抢到多少，而取决于 **spray 能否拿到 B 片**；
order-1 让它直接拿到，不再依赖合并。

产物：`G:\Arbiter\chains-src\repos\prague-CVE-2026-98260-OS4.0\src\prague-ord1`

**待办**：多次复测确认稳定性（每次命中会污染 boot_id，必须重启才能再测）。

---

### ⚠️⚠️ 重大修正（2026-12-02，三次真机实测对照）

**`SLAB_SLICE_KEEP` / `SLAB_SLICE_DROP` 判据不可靠，无法判断 B 片真实状态。**

`read_timer_slabs()` 读的是**总片数**。B 片被 discard（-1）的同时 TIMER_HOLD 新建一片（+1），总数持平 → 显示 KEEP，但 B 片其实已经回 buddy。
反之 DROP 也可能 B 片没动。**两条路径都是运气。**

**三次实测对照（同一台设备、同一天）**：

| 版本 | 片数判据 | 结果 |
|---|---|---|
| 茶叶原版（8192，未改动） | `KEEP 14→15` | ✅ 命中 `path=slice_keep` |
| 我的 16064（无 check） | `DROP 34→24` | ✅ 命中 |
| 我的 16064 + offsets check | `DROP 28→16` | 💥 **panic** |
| 我的 16064 + check + refill | `DROP 28→16` | 💥 **panic** |

**崩溃性质（两次都是同因）**：
```
Unable to handle kernel paging request at virtual address 00000000000010d6
Unable to handle kernel paging request at virtual address 0042fe3a44080994
MtkDump: kpanic, crash_module = BSP-Other, BUG: KASAN
```
机制：`k_itimer` 的 `it.cpu.node` 在 +0x78，`node->rb_right` 在 +0x80，而 **+0x80 正是 SLUB freepointer 槽位**（`s->offset = ALIGN_DOWN(256/2,8) = 0x80`）。
B 片被 discard 后该位置留着 freelist 垃圾，reap 的 `rb_erase` 读 `node->rb_right` 就当指针解引用 → panic。

**原版注释已列出的三种状态**（`drain_timer_freelist` 上方）：
- (a) 对象未被 RCU 释放 → +0x80 仍是入树时的 rb_right → 可跳（安全）
- (b) 对象被 TIMER_HOLD 占住并**清零** → +0x80 = 0 → 安全
- (c) **已被 RCU 释放、躺 freelist → +0x80 是 swab(ptr)^random → 必崩** ← 我们两次都是这个

**关键**：TIMER_HOLD 用 `timer_create(SIGEV_NONE)` → 内核 `kmem_cache_zalloc` → **清零**。
所以占住的槽位 +0x80 必为 0，安全但**不会**保留伪造内容。
反过来说：**能被占位清零说明那片还在 cache 里；能被 spray 覆盖说明那片已经回 buddy。两者互斥。**

**由此得到的结论：**

1. **这条链本质是概率性的，而且失败会直接内核崩溃**（不是 miss，是死机）。
2. **原版同样有此问题**，只是运气好；茶叶 AI 也说过「第一次就命中是一次观测，不能当成稳定命中率」。
3. **当前形态不能当可交付功能**——用户点一下就有概率死机，不可接受。
4. 提高成功率必须从「确保 B 片被覆盖」入手，**调参（改载荷大小 / 喷更多次 / 加补喷）已被证明无效**：
   - 16064 载荷：单次命中过，但不稳定
   - reap 前补喷（`SPRAY_REFILL`）：两次都崩，**已验证无效，代码待回退**

---

**✅ 阶段 B 第一个改动已验证通过（2026-12-02）**

改动内容：spray 载荷从 `ORDER1_SIZE`(8192) 改为 **`SPRAY_SEND_SIZE`(16064)**，仍走 order-2。
理由：order-2 块是 16384B，原版只发 8192 只覆盖前半；16064 覆盖 0~16063，两个半区都能盖到 +0x78。

改动点（共 7 处，只动尺寸不动控制流）：
```
FAKE_CPU_TIMER_SLOTS      ORDER1_SIZE → SPRAY_SEND_SIZE
spray_worker 的 send 长度  ORDER1_SIZE → SPRAY_SEND_SIZE
build_fake_fragment 参数+memset
scan_reclaimed_fragments 的 malloc/receive_exact/scan_segment 偏移
fake_fragment 缓冲区 + 两个函数签名
```
**保持不变**：`misc_fragments`（stage1）、`hoover_worker` 的 send、`(value & (ORDER1_SIZE-1))` 地址对齐检查。

**实测结果**：`--stage0only` **首轮命中**
```
SLAB_BASELINE active=544 total=544
RCU_FORCE elapsed_us=150662
SLAB_DRAIN_PASS active=552 total=768 ceiling=1056 wait_ms=2014
SLAB_SLICE_DROP before=34 after=24
TIMER_HOLD gained=307
BOOTID_WRITE_PASS q0=0xffffff800269f0d8 q1=0xffffffd83216e280 slide=0x17afc00000
```
产物：`G:\Arbiter\chains-src\repos\prague-CVE-2026-98260-OS4.0\src\prague-send16064`

⚠️ **注意：原版(8192)在本机同样首轮命中**，所以单次命中不能证明 16064 优于 8192。
要证明改进，需多次对照（每次命中会污染 boot_id，**必须重启才能再测**）。

---

**阶段 A 已完成（2026-12-02）**：L1 的正确源码就是 `prague-CVE-2026-98260-OS4.0/src/exploit-app.c`，命令 `aarch64-linux-android33-clang -O2 -static -I. exploit-app.c -o prague-98260`，产物 SHA256 = `AB4E76D2743021D66FB9B017E36B8502C22FFB95AF97A1BE037530CE4B77CAA1`，与 `tea-orig-exploit` **逐字节一致**；`--stage0only` **首轮命中**。**不需要"重组 58KB 片段"。**

**当前真实状态**：
- L1 可复现构建 + 黄金基线已建立（见第八节实测值）
- `G:\Arbiter\chain-native\stage0.c`（55KB 实验代码）**18 轮 miss**，已冻结，**不再作为主线**
- 同一台设备、同一环境下原版首轮命中 → **问题在自研实现，不在环境**

**阶段 B（未开始）**：在 `exploit-app.c` 上做外置化。每改一处 → 编译 → 比对 SHA（确认无意外改动）→ 跑 `--stage0only` → 对比日志。

**验收标准**：任何改造后 `--stage0only` 仍能首轮命中，且 `SLAB_BASELINE / RCU_FORCE / SLAB_DRAIN_PASS / SLAB_SLICE_DROP / TIMER_HOLD` 与第八节基线量级一致。

**改造边界**：外置化只动 L1，不得引入对 L2/L3/L4 的假设。

---

## 九·五、自研成果盘点（回答「是否完全不可用」）

**结论：不是不可用。错的是「页怎么被抢到」这一个模型，不是整条链。**

| 模块 | 状态 | 说明 |
|---|---|---|
| 触发层（判据 A/B/C、GATE `blocked=1`） | ✅ **可用** | 茶叶 AI 只建议改进判据表达（`D`/`Z` 三态，别把「B 已 Z 且 tid 消失」误判成作废），没说无效 |
| `drain_timer_freelist` / `TIMER_HOLD` | ✅ **可用** | 机制正确；`gained` 184 vs 288 的差异恰恰是诊断信息 |
| 诊断工具（`diag_slab`、V7/V7b 观测） | ✅ **可用** | 正是它测出 `skbuff_head_cache` +563 片 |
| **外置偏移表机制**（112 字段，`seen[4]`） | ✅ **完全可用** | 与 stage0 无关，独立成立 |
| KO memfd 加载（绕开 TMP） | ✅ **可用** | 正确做法 |
| slide 反推（`arb_slide_from_pointer`） | ✅ **可用** | 逻辑来自 L1，值已验证一致 |
| **spray 的 order 模型** | ❌ **必须推翻** | 以为在喷 order-1，实际是 page allocator **order-2**（V1 实测） |
| 基于错误模型做的参数实验 | ❌ **无意义** | hoover 开关、order-3 载荷、喷 60000 次，全部建立在这个错误前提上 |

**要改的是「spray 用什么原语、什么时机」，其余保留。**

---

## 十、工作纪律

1. **改代码前先读本文件和对应 disk 文档**，不凭对话记忆。
2. **不凭印象给结论**——要么引源码行号，要么给实测数据。
3. **改参数来源，不改控制流**。计划改动超过 10 处时，先停下来确认。
4. **不在成品二进制上打补丁**（已验证不可行）。
5. 用户偏好：简体中文、具体技术、不要空话；不喜欢「几个 UI 图形就完事」式的敷衍。
