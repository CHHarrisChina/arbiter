# 发布流程

## 一、签名（仅需配置一次）

仓库 → Settings → Secrets and variables → Actions，需要两条：

| 名字 | 内容 |
|---|---|
| `ARBITER_KEYSTORE` | keystore 文件的 base64（`base64 -w0 arbiter.keystore`） |
| `ARBITER_PASSWORD` | keystore 密码（明文） |

⚠️ **别名必须是 `arbiter`**。CI 里 `apksigner` 用的是
`--ks-key-alias arbiter`；别名不对构建会在签名前报错并列出实际别名。

配置好后，构建日志会显示：

```
keystore: 1254 bytes
--- keystore 内的别名 ---
arbiter, ..., PrivateKeyEntry
SIGN=1
签名：自备私钥
```

没有配 Secret 时，构建会自动退回 Android 调试签名——能装，但**每次构建签名都不同**，
升级时必须先卸载。

## 二、定版本号

`app/build.gradle.kts` 里两个字段：

```kotlin
versionCode = 1        // 每次发版递增，不能重复
versionName = "0.1"    // 展示用，语义化版本
```

## 三、打 Release

1. Actions 跑完 → 下载 artifact `arbiter-apk`（里面是 zip，解压后是 `.apk`）
2. 仓库 → Releases → Draft a new release
3. Tag 建议 `v<versionName>`，例如 `v0.1`
4. 上传 APK，标题写版本，说明写变更
5. 确认后再 Publish

### Release 说明里建议写的东西

```
- 适用设备：标准 Android 设备，GKI 内核（内核 5.10+）
- 已测试：Redmi K90 Max / android16-6.12
- 未验证：其他机型请自行测试，失败可能导致内核 panic
- 签名：本版使用项目自备密钥签名
```

## 四、版本签名不可变

一旦对外发布，**用户装的就是这个密钥的签名**。
以后换密钥，所有用户必须卸载重装（会丢数据）。

所以：

- 发布前确认 keystore 密码记得住、有备份；
- keystore 丢了 = 无法给老用户推送更新；
- 不要把 keystore 提交进仓库（`.gitignore` 已含 `*.keystore`）。

## 五、构建产物不一致时怎么查

CI 会把每次的诊断写回 `ci-logs` 分支：

| 文件 | 内容 |
|---|---|
| `last-run.md` | 每一步的结果 + 日志尾部 |
| `patch.log` | `.ci/apply_*.py` 的执行情况 |
| `native.log` | NDK 编译两个 `.so` 的输出 |
| `build.log` | Gradle 输出 |
| `apk.log` | 产物大小与 sha256 |

把 `git fetch origin ci-logs:ci-logs` 取下来直接看即可。
