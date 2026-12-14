# BandPilot 1.1.0 安装与首次使用

> [!WARNING]
> **BandPilot 可能动了一些人的蛋糕。** 项目可能因不可抗力因素随时下架或停更，请及时保存安装包与源码副本。
>
> 1.1.0 的 AT 写入 / 驻留时序尚未在真机上验证；频段锁定依赖机型、root 与基带通道。请确认随时可以点「恢复默认」，再进行测试。

## 文件

| 文件 | 说明 |
| --- | --- |
| [`dist/BandPilot-1.1.0-glass-android14plus.apk`](../dist/BandPilot-1.1.0-glass-android14plus.apk) | 安装包，minSdk 34 / Android 14 及以上 |
| [`dist/BandPilot-1.1.0-glass-android14plus.apk.sha256`](../dist/BandPilot-1.1.0-glass-android14plus.apk.sha256) | APK 校验和 |
| [`dist/adb_install.bat`](../dist/adb_install.bat) | 插 USB 后双击：空间诊断 + root 兜底安装 |
| [`ios/`](../ios/) | iOS 工程源码，在 Mac 上构建未签名 IPA |
| [GitHub Release](https://github.com/wangruxiang162-arch/BandPilot/releases/tag/v1.1.0) | 发布页与可下载附件 |

## 环境要求

- **查看、推荐与测速**：Android 14 及以上；授予「电话状态」和「精确位置」，并打开系统定位总开关（否则读不到小区列表）。
- **频段级强锁**：需要 root，且机型向 AP 暴露了可用的 AT 串口（通常为 Quectel `QNWPREFCFG` / 旧式 `QCFG`）。
- **没有 AT 通道时**：应用会按策略切换通用制式（仅 NR / NR+LTE / 全制式），并明确提示「锁不到具体频段」。
- **iOS**：可以查看同源运营商频段数据、解码 Field Test 读数和记录测速；iOS 平台不向 AP 暴露频段锁定接口，因此不提供锁频。

## 校验

PowerShell：

```powershell
Get-FileHash .\BandPilot-1.1.0-glass-android14plus.apk -Algorithm SHA256
```

Linux / macOS：

```bash
sha256sum BandPilot-1.1.0-glass-android14plus.apk
```

结果应与 `.sha256` 文件一致：

```text
391783df8659cf2d4989e9eb7bba63d3adb3115f05e62b9628c8a9d04efa59c9
```

## 首次启动

1. 安装 APK，授予「电话状态 / 精确位置」权限，并打开系统定位。
2. 概览页 Hero 卡会显示识别出的运营商、当前策略下的最优频段与锁定集合。未识别或双卡不符时，点运营商名称可在 31 家中手动指定；第一项「自动识别」可恢复。
3. 选择策略：**峰值 / 均衡（默认）/ 覆盖**。卡片会实时给出组合方案。
4. 点「强锁最优频段」：
   - 显示「通道就绪：AT 串口频段级强锁」→ 执行真正的频段级写入、回读校验、驻留确认与失败回退；
   - 显示「本机无 AT 通道」→ 只切换制式，并明确标注。
5. 想了解当前哪条频段真的快：工具页「主动扫描测速」（需 AT）逐频段测速，或「被动观测 90 秒」移动中采样。结果会写入本机实测库，参与后续推荐加权。
6. 频段页点按任意一行可单独强锁该频段（NR 会带上 LTE 锚点）；顶部可过滤 NR / LTE。
7. 换地方变慢或想还原：点「恢复默认」，清除全部锁定并恢复自动选网。

## 签名与升级

- versionCode 4 / versionName 1.1.0。
- 签名证书：`CN=BandPilot, OU=Personal, O=BandPilot, L=Shenzhen, ST=Guangdong, C=CN`。
- 证书 SHA-256：`0ee6c8e49203e7dcc6ac5b91bae243fa336c26e155f82583dcccde5aa730bf44`。
- 与 1.0.0 / 1.0.2 使用同一把签名密钥，可直接覆盖安装并保留数据（策略、实测库、上次强锁记录）。
- 公开源码仓库**不包含**签名私钥。自行构建的可安装测试包会回退为 debug 签名；如果要发布可覆盖官方版的升级包，请使用自己的签名密钥并妥善备份。

## 版本历史

- **1.0.0**：首个可安装版本。
- **1.0.1**：「操作」卡片按钮文字重影；修复时引入启动闪退。
- **1.0.2**：修掉启动闪退，补上数据集 / 界面 / 刷新三道兜底与 Robolectric 启动冒烟测试。
- **1.1.0（当前）**：强锁逻辑重构；三策略 + 组合强锁 + 实测持久化 + AT 回读 / 降级 / 恢复闭环；酷安风玻璃质感 UI；四页结构与深浅双主题。

## 注意事项

- 强锁到没有部署的频段可能短暂掉到无服务。1.1.0 内置驻留检测与自动恢复，但极端环境下仍可能无信号数秒。
- 通用制式通道的「仅 NR」会失去 CS 回落，语音可能不通；需要语音时选「均衡」或「覆盖」。
- 运营商部署评级是参考基线，会随现网变化；本机实测数字才是结论。
- 部分厂商系统、基带或安全策略会限制 AT 节点 / `su` 调用；这不是单靠 App 能绕过的能力边界。

## 安装报错：`Requested internal only, but not enough space`

这不是安装包损坏，也不是签名不匹配，而是 `/data`（内部存储）剩余空间不足。安装时要写入 APK、解压 dex、再做 dexopt，峰值占用约 40 MB，系统还要求保留最低空闲空间。

处理顺序：

1. 设置 → 存储，清出 1 GB 以上空间；
2. 用系统自带文件管理点击 APK 安装，不要用强制 internal-only 的第三方 root 安装器；
3. 电脑开启 USB 调试，双击 [`dist/adb_install.bat`](../dist/adb_install.bat)。
