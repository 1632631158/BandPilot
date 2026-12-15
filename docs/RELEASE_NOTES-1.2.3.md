# BandPilot 1.2.3 更新说明（求助赞赏弹窗 · 5 秒倒计时 · 锁频探测增强 · iOS 16+）

versionCode **8** / versionName **1.2.3** / minSdk **29（Android 10+）** / targetSdk 35。
签名证书与 1.0.x / 1.1.0 / 1.2.0 / 1.2.1 / 1.2.2 完全一致（SHA-256 `0ee6c8e49203e7dcc6ac5b91bae243fa336c26e155f82583dcccde5aa730bf44`），可直接覆盖 1.2.2 安装，策略、实测库与上次强锁记录保留。

APK：[`dist/BandPilot-1.2.3-android10plus.apk`](../dist/BandPilot-1.2.3-android10plus.apk)
SHA-256：`afdbb515a694575ab2a241a4fd4c38a73a376874b344b602281067e3c0b77478`
iOS 未签名包：[`dist/BandPilot-1.2.3-unsigned.ipa`](../dist/BandPilot-1.2.3-unsigned.ipa)
IPA SHA-256：`dac662e1e16d6cede25348898aa60b7f01a2f5577d85e4ee72a80c8632d39be2`
该 IPA 已在 GitHub Actions 的 `macos-15` runner 上实际构建成功（run 49593520324），Mach-O 架构与 Info.plist 已核对：`io.bandpilot.app` / 1.2.3 (8) / MinimumOSVersion 16.0。未签名 IPA 需使用自己的 Apple 开发者证书重签后安装。

## 1. 启动弹窗重做（5 秒倒计时）

- **5 秒倒计时**：控制栏显示「5 秒后自动关闭」，逐秒刷新为 4 → 3 → 2 → 1；按 `SystemClock.uptimeMillis()` 的绝对 deadline 计时，不随刷新抖动，满 5 秒才自动关闭。
- **独立底栏**：倒计时进度条 + 文案 + 「跳过」放在海报下方的独立深蓝底栏内，不再覆盖海报底部的感谢语和说明文字。
- **关闭方式**：右上角「X」、底栏「跳过」、点击海报外、返回键均可提前关闭；所有关闭路径都会移除定时任务，后续回调只触发一次。
- **出现动效**：轻微淡入 + 缩放；进度条随时间缩短。

## 2. 赞赏码与爷爷治疗求助（已按提供素材完整加入）

- 重新生成 `assets/launch_poster.jpg`（1260×2219），保留原赞赏码（可正常识别）与海报主视觉。
- 在赞赏码**周围**新增并居中排版求助文字：
  - 上方：「目前爷爷确诊肺癌晚期，」「需资金医治，还请各位多多支持。」
  - 下方：「后续若有善款」「将全部用于爷爷治疗。」
- 海报原有红框说明「本人爷爷目前已被诊断为肺癌晚期，现需资金医治，若有任何善款都将全力用于医治」、赞赏码署名「七分甜. 的赞赏码」及作者说明保持不变。
- iOS 端使用同一张海报与同一组文案，弹窗交互一致。

## 3. 为什么以前只能走 AT —— 这次怎么改

**根因**：频段选择发生在基带固件内，Android 应用层没有公开 API。AP 侧能不能下发「只驻留 B3/n41」这类命令，取决于基带厂商有没有向 AP 暴露通道：
- 模组/部分工程机暴露串口 → 可用 AT 做频段级锁定；
- 多数零售手机只开放 Android 的 RAT 控制（NR/LTE/全制式）→ 只能切制式；
- 厂商工程模式提供手工勾选入口（MTK BandMode、三星 RAT Selection 等）。

1.2.3 把所有可自动化的识别与回退链路补齐，尽量在**有通道的机器上一次成功**：

### AT 探测与识别增强
- **动态枚举串口**：在固定候选表之外读取 `/dev` 与 `/dev/serial`，纳入 `at*`、`smd*`、`ttyHS*`、`ttyGS*`、`ttyC*`、`ttyMT*`、`ccci_uart*`、`umts_at*`、`radio_at*`、`ttyACM*`、`ttyUSB*`、`ttyWWAN*`、`hsu*` 等；MTK 新增 `ttyMT*` 优先候选。
- **波特率兜底**：先以 115200 快速扫描；串口有回显但命令族未识别或 115200 无回显时，对高概率串口依次尝试 921600 / 460800 / 230400 / 57600 / 9600。
- **特权变化自动重探**：探测结果按「root / Shizuku / 无特权」缓存。Shizuku 授权成功后不再沿用旧的「无 AT」缓存；「刷新诊断」也会强制重新枚举串口与波特率。
- **Quectel 能力细分**：分别识别 `lte_band` / `nr5g_band` / `nsa_nr5g_band` 是否被固件支持，只写实际存在的命令，并按实际支持的 NR 子命令回读校验，不在不支持的固件上盲写。
- **失败归因**：节点打不开 / 被独占、无 AT 回显、有回显但未识别命令族分别记录，继续拒绝盲写。

### AT 之外的路径
- **通用制式后端（root / Shizuku）**：`cmd phone set-preferred-network-type` 自动尝试双卡槽 0/1，失败回退写 `preferred_network_mode` / `mode1` / `mode2` 并回读任一一致值。可锁 NR only / NR+LTE / LTE only，属于制式级而非频段级。
- **厂商工程模式（非 root / root 均可尝试）**：拉起 MTK BandSelect/BandMode、三星 `*#2263#` RAT Selection、华为/荣耀项目菜单、展锐工程模式、RadioInfo 等，由用户在原生界面选择频段；`startActivity` 被拒时用 root/Shizuku `am start` 兜底。
- **高通 Diag/QMI**：仅探测展示，不作为写入通道。QMI/Diag 写频段需要专用协议栈与 NV 知识，误写有破坏射频校准数据的风险，本项目不把它包装成「通用一键锁频」。

**结论**：有 AT 或厂商频段级入口的机型，路径已全部接入并增强识别；没有暴露通道的零售机，Android 应用层只能做到制式级 + 工程模式手选。所谓「必须成功」没有跨全机型的技术基础，任何声称全机型通用的 APK 都值得警惕。界面会把实际识别到哪条通道、写入了什么、回读到了什么如实展示。

## 4. iOS 端（Apple 兼容）

- 启动页新增同款 5 秒倒计时/跳过/关闭弹窗，使用同一张求助海报。
- 部署目标从 iOS 18.0 下调至 **iOS 16.0**；`AppModel` 从 `@Observable` 改为 `ObservableObject`，以兼容 iOS 16 设备。
- Xcode 工程版本 1.2.3（build 8）；SwiftUI 4 个标签页（概览/频段/实测/工具）与既有逻辑保留。
- 构建：`ios/build_ipa.sh` 或 GitHub Actions `Build iOS IPA`（macos-15 + XcodeGen）产出未签名 `BandPilot-1.2.3-unsigned.ipa`。本次已由 CI 构建成功并下载归档到 `dist/`（SHA-256 `dac662e1e16d6cede25348898aa60b7f01a2f5577d85e4ee72a80c8632d39be2`）；包内含 `Payload/BandPilot.app/BandPilot` 可执行文件、`Info.plist`、`carrier_bands.json` 与 `launch_poster.jpg`。未签名包需使用自己的 Apple 开发者证书重签后安装（Sideloadly / ESign / AltStore 等）。
- iOS 仍不提供基带锁频；这是 Apple 平台接口边界，与 Android 的 AT/制式差异无关。

## 5. 验证

- Android 单元测试 **48 项全过**：`LaunchPosterTest` 5 项（5 秒倒计时与进度、跳过、X、点击外部、回调仅一次）、`AtParseTest` 13 项（含动态串口解析）、`StrongLockTest` 6 项、`PlannerTest` 9 项、`DeviceCatalogTest` 8 项、`CarrierResolverTest` 5 项、两个启动/Android 10 冒烟各 1 项。
- `tests/verify_tables.py`：468 项通过。
- APK：`versionCode 8 / versionName 1.2.3 / minSdk 29`，`apksigner` 验证通过，签名证书 SHA-256 不变。
- 启动弹窗已用 Robolectric 原生图形离屏渲染检查（见 `docs/screenshots/poster-1.2.3.png`）。
- 真机边界：构建环境未连接 Android 真机/模拟器，AT 各厂商固件的真机时序、工程模式 Activity 可用性未逐项验证；如出现异常可随时点「恢复默认」回退。
