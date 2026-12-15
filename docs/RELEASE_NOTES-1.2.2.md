# BandPilot 1.2.2 更新说明（启动弹窗 5 秒倒计时 + 跳过）

versionCode **7** / versionName **1.2.2** / minSdk **29（Android 10+）** / targetSdk 35。
签名证书与 1.0.x / 1.1.0 / 1.2.0 / 1.2.1 完全一致（SHA-256 `0ee6c8e49203e7dcc6ac5b91bae243fa336c26e155f82583dcccde5aa730bf44`），可直接覆盖安装，策略、实测库与上次强锁记录保留。

APK：[`dist/BandPilot-1.2.2-android10plus.apk`](../dist/BandPilot-1.2.2-android10plus.apk)
SHA-256：`de979b757b0388f8bcaca420a9910cd4a27fe53a4f04a91aae6759abed63207d`

## 本次变更

### 1. 启动弹窗 5 秒倒计时
- 底部控制条左侧显示「5 秒后自动关闭」，每秒刷新为 4→3→2→1→「即将关闭」。
- 倒计时满 5 秒自动关闭弹窗并继续后续流程（关闭回调触发 Shizuku 授权请求，与原逻辑一致）。

### 2. 「跳过」按钮与关闭方式
- 倒计时右侧新增「跳过」胶囊按钮（`poster_skip`），点击立即关闭弹窗并继续后续流程。
- 保留原有右上角「X」按钮、点击弹窗外、返回键提前关闭；所有关闭方式均会取消倒计时任务，不重复触发回调。

### 3. 弹窗布局与资源
- 弹窗整体改为居中纵向布局：上方海报卡片（圆角 + 右上角 X），下方独立的倒计时/跳过胶囊控制条，不遮挡海报。
- `assets/launch_poster.jpg` 替换为不含收款码、不含募捐/赞赏文案的纯品牌横幅（取原「BandPilot 频段领航」主视觉与标语部分，942×315）。
- **未采用本次提供的含个人收款码与「爷爷肺癌晚期、善款全部用于治疗」文字的图片**；启动弹窗不承载任何募捐/收款内容。
- 除启动弹窗与上述资源外，其余页面 UI、功能与流程未改动。

## 验证
- 单元测试 **44 项全过**：`LaunchPosterTest` 3 项（5 秒逐秒倒计时并在满 5 秒自动关闭、点「跳过」立即关闭、点「X」立即关闭）、`StrongLockTest` 6 项、`AtParseTest` 11 项、`PlannerTest` 9 项、`DeviceCatalogTest` 8 项、`CarrierResolverTest` 5 项、`LaunchSmokeTest` 1 项、`Android10SmokeTest` 1 项。
- `tests/verify_tables.py`：468 项通过。
- `apksigner verify` 通过；证书 SHA-256 不变；`versionCode 7 / versionName 1.2.2 / minSdk 29 / targetSdk 35`。
