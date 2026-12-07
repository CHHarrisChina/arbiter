# 许可矩阵

逐目录列出：来源、许可证、是否修改、分发形态。
与 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 配套使用。

| 路径 | 内容 | 来源 | 许可证 | 是否修改 | 分发形态 |
|---|---|---|---|---|---|
| `app/src/main/java/com/Harris/DSH/Arbiter/**` | 界面、提权链调度、管理器识别、终端通道 | 本项目原创 | **AGPL-3.0-or-later** | — | 源码 |
| `app/src/main/java/.../chainrunner/**` | 链执行、阶段判据、KO 路线、偏移表 | 本项目原创 | **AGPL-3.0-or-later** | — | 源码 |
| `app/src/main/java/.../kallsyms/**` | 内核符号解析 | 本项目原创 | **AGPL-3.0-or-later** | — | 源码 |
| `app/src/main/java/.../shell/**` | 终端通道抽象 | 本项目原创（调用 Stellar / Shevery / Shizuku API） | **AGPL-3.0-or-later** | — | 源码 |
| `native/exploit-app.c` | 提权链主程序 | ChaYeWuu 公开 PoC | Apache-2.0 → 组合作品按 AGPL-3.0 | **是**：外置偏移表、路径外置、KO 加载拆分 | 源码 + 编译进 `libchain.so` |
| `native/arbkold.c` | KO 符号填充 + `finit_module` | 本项目原创 | **AGPL-3.0-or-later** | — | 源码 + 编译进 `libarbkold.so` |
| `app/src/main/jniLibs/arm64-v8a/libchain.so` | 提权链二进制 | 由 `native/exploit-app.c` 编译 | 同上（AGPL-3.0） | — | 二进制 |
| `app/src/main/jniLibs/arm64-v8a/libarbkold.so` | KO 加载器二进制 | 由 `native/arbkold.c` 编译 | AGPL-3.0-or-later | — | 二进制 |
| `app/src/main/assets/ko/generic/**` | 8 家 × 8 档标准 KO | 各管理器官方发布 | GPL-3.0 ×7、AGPL-3.0 ×1 | 否 | 二进制 |
| `app/src/main/assets/chains/98260/**` | 链数据与偏移表 | 本项目制表；链改编自 ChaYeWuu | AGPL-3.0-or-later | 是 | 数据 |
| `app/src/main/assets/offsets-src/**` | 全量符号表与模板 | 本项目生成 | AGPL-3.0-or-later | — | 数据 |
| `app/src/main/assets/wallpaper/**` | 壁纸与缩略图 | 本项目自制 | AGPL-3.0-or-later | — | 资源 |
| `app/src/main/res/**` | 图标、字体（Sarasa Mono SC） | 字体：Sarasa Gothic 项目 | **OFL-1.1**（字体） | 否 | 资源 |
| `tools/gen-offsets-conf.py` | 偏移表生成器 | 本项目原创 | AGPL-3.0-or-later | — | 源码 |
| `docs/**` | 文档 | 本项目原创 | AGPL-3.0-or-later | — | 文档 |

## 红线

1. **不得引入 GPL-2.0-only 的代码**。它与 AGPL-3.0 不兼容。
   若将来要引入 `woshigenm` 的 99491 链，需先取得上游同意改为
   GPL-2.0-**or-later**，或仅作为独立可执行体（非组合作品）分发。
2. **新增上游前先查许可证**，并把条目补进本表与 `THIRD_PARTY_NOTICES.md`，
   否则 CI 不应对其构建。
3. **改编文件必须保留上游版权声明**并在文件头注明修改日期。
4. **二进制资产（KO、`.so`）必须能追溯到公开源码**，见 `THIRD_PARTY_NOTICES.md` 第二节。
