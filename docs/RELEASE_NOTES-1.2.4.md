# BandPilot 1.2.4 更新说明（完整保留原始赞赏码 · 无损开屏海报 · 5 秒倒计时 · iOS 16+）

versionCode **9** / versionName **1.2.4** / minSdk **29（Android 10+）** / targetSdk 35。
签名证书与 1.0.x / 1.1.0 / 1.2.0 / 1.2.1 / 1.2.2 / 1.2.3 完全一致（SHA-256 `0ee6c8e49203e7dcc6ac5b91bae243fa336c26e155f82583dcccde5aa730bf44`），可直接覆盖 1.2.3 安装，策略、实测库与上次强锁记录保留。

APK：[`dist/BandPilot-1.2.4-android10plus.apk`](../dist/BandPilot-1.2.4-android10plus.apk)
APK SHA-256：`a0252d63e4fd7085083a8c4b4cd3e59b18f9249ee37282403ad82957ba552809`
iOS 未签名 IPA：[`dist/BandPilot-1.2.4-unsigned.ipa`](../dist/BandPilot-1.2.4-unsigned.ipa)
IPA SHA-256：`222e891e4f422204d2cf5510d523e2cd498af2e38bf4f92131cc0820d71c00e1`

## 1. 原始赞赏码完整保留（本次重点）

1.2.4 改为直接以你提供的原始海报为底图，**不再重采样赞赏码、不删除原海报文字**：

- 赞赏码（含中间头像、右下点赞徽标、静区）原样保留；原始像素区域 `(500,508)-(760,770)` 与底图逐像素一致。
- 原海报上的「自愿赠予」文字、金色底栏「七分甜. 的赞赏码」与「自愿赞赏 · 感谢支持」全部保留。
- 海报资源从 JPEG 改为**无损 PNG**（`assets/launch_poster.png`），避免保存时对赞赏码再压缩；APK 中直接打包该 PNG。
- 只在你原图的白色留白处写入求助说明，未覆盖赞赏码或原有文字：
  - 赞赏码上方两行：「目前爷爷确诊肺癌晚期，」「需资金医治，还请各位多多支持。」
  - 赞赏码下方、「自愿赠予」与金色底栏之间：「后续若有善款将全部用于爷爷治疗。」
- 完整句子与你的表述一致：目前爷爷确诊肺癌晚期，需资金医治，还请各位多多支持，后续若有善款将全部用于爷爷治疗。
- iOS 端使用同一张无损 PNG；Xcode 优化为 CgBI 后，已解码比对：赞赏码与「自愿赠予」区域像素仍与底图逐一相同。

## 2. 开屏弹窗（沿用 1.2.3 交互）

- 5 秒倒计时按 `SystemClock.uptimeMillis()` 的绝对 deadline 计时；进度条 + 文案 +「跳过」位于海报下方独立深蓝底栏，不遮挡海报文字。
- 右上角 X、底栏「跳过」、点击海报外、返回键均可关闭；定时任务清理，后续回调仅一次。
- 淡入 + 缩放出现动效；0.92 宽度 / 0.86 高度上限，平板封顶 520dp。

## 3. 锁频探测与非 AT 回退（沿用 1.2.3）

- AT 动态枚举 `/dev` 串口（含 `smd*`、`ttyHS*`、`ttyGS*`、`ttyMT*`、`ccci_uart*`、`ttyUSB*`、`ttyACM*`、`serial/*` 等），115200 优先，无回显时尝试 921600 / 460800 / 230400 / 57600 / 9600。
- Shizuku 授权后自动重探，「刷新诊断」强制重探；Quectel 按固件实际支持的 `lte_band` / `nr5g_band` / `nsa_nr5g_band` 子命令读写并回读校验。
- 制式后端自动尝试双卡槽 0/1，并回退 `preferred_network_mode` / `mode1` / `mode2`；厂商工程模式作为频段级手选入口。
- 频段级锁定仍取决于机型是否开放 AT 或厂商工程入口；QMI/Diag 写频交由专用工具。

## 4. iOS（Apple 兼容）

- 最低 iOS 16.0；UI 使用 `ObservableObject` + `@StateObject`；版本 1.2.4（build 9）。
- GitHub Actions `Build iOS IPA`（run 49596843841）已成功构建 `BandPilot-1.2.4-unsigned.ipa`：bundle `io.bandpilot.app`、1.2.4 (9)、MinimumOSVersion 16.0、arm64、未签名；包内含 `launch_poster.png` 与可执行文件。
- 未签名 IPA 需使用自己的 Apple 开发者证书重签后安装（Sideloadly / ESign / AltStore 等）。

## 5. 验证

- Android 单元测试 **48 项全过**；`tests/verify_tables.py` 468 项通过。
- APK：versionCode 9 / versionName 1.2.4 / minSdk 29；`apksigner` 验证通过；证书 SHA-256 不变。
- 原图与最终海报 PNG 的赞赏码区、头像/点赞徽标区、「自愿赠予」文字区逐像素比对通过；APK 内 assets 与 iOS IPA 内资源均已核对。
- 真实机型上的 AT 固件时序、厂商工程 Activity 可用性仍以实际设备为准；界面会如实展示探测结果与失败原因。
