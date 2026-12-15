# BandPilot 1.2.0 更新说明（Android 10+ / Shizuku / 全芯片通道 / 下发基站 / 启动海报）

versionCode **5** / versionName **1.2.0** / minSdk **29（Android 10）** / targetSdk 35。
签名证书与 1.0.x / 1.1.0 一致（SHA-256 `0ee6c8e49203e7dcc6ac5b91bae243fa336c26e155f82583dcccde5aa730bf44`），可直接覆盖安装。

APK：[`dist/BandPilot-1.2.0-android10plus.apk`](../dist/BandPilot-1.2.0-android10plus.apk)
SHA-256：`e609085dc4c1d0f21659d50c83f05c4d01cc1bb3fe340e51bcff2f47c2aa1d1c`

> [!WARNING]
> BandPilot 可能动了一些人的蛋糕；项目可能因不可抗力因素随时下架、停更或删库，请及时下载、Star、Fork 留档，且用且珍惜。

## 1. 授权与系统兼容

- **Android 10（API 29）及以上**：minSdk 34 → 29；毛玻璃在 Android 12+ 使用真实 `RenderEffect` 模糊，Android 10/11 自动降级为半透明玻璃层，布局与配色保持不变。
- **Shizuku ADB 调试授权**：合并 `ShizukuProvider`（authority `io.bandpilot.app.shizuku`）并内置 `ShizukuBridge`。特权命令顺序：**root(su) 优先 → Shizuku(shell) 次之 → 无特权如实报错**；`cmd phone` / `settings` / `am start` / AT 串口均支持 Shizuku。
  - 检测到 Shizuku 服务且未授权时自动请求一次授权（在启动海报关闭之后，避免弹窗重叠），授权成功自动刷新通道能力。
  - 顶栏权限胶囊：`root ✓` / `ADB ✓` / `未授权`；小区页「设备与诊断」显示特权通道详情。

## 2. 芯片 / 机型 / 基带识别（`core/DeviceCatalog.kt`）

- 多源读取 `ro.soc.model` / `ro.soc.manufacturer` / `ro.board.platform` / `ro.hardware` / `ro.chipname` / `/proc/cpuinfo`，映射到营销型号：
  - 高通骁龙（8 Elite、8 Gen 3/2/1、888、870、778G、695、680…）
  - 联发科天玑/Helio（9400、9300、9200、9000、8300、8200、8100、G99、G88、P35…）
  - 三星 Exynos（2400、2200、1480、1380、1280、990、9820、9810…）
  - 海思麒麟（9020、9010、9000S、9000、990、980、970、810、650…）
  - 紫光展锐（T820/T770/T760/T740/T618/T616/T612/T606/T310、SC9863A、UDX710…）
  - Google Tensor G1–G5；**Apple A10–A18 Pro（目录/基带对照用，iOS 无 Android 运行环境与锁频通道）**
- 营销机型名读取 `ro.product.marketname` / `vendor.marketname` / `oplus.marketname` 等；基带厂商由 SoC + `gsm.version.baseband` 前缀（MPSS/MOLY/SHANNON/BALONG…）双路推断。

## 3. 通道矩阵与 AT 优化（`core/BandLock.kt`、`core/RootShell.kt`、`core/VendorEngineerMode.kt`）

| 芯片/厂商 | 通道 | 说明 |
| --- | --- | --- |
| Quectel 新式 | `AT+QNWPREFCFG` lte_band / nr5g_band / nsa_nr5g_band | 回读校验 + 自动重试 |
| Quectel 老式 | `AT+QCFG="band"` | 仅 LTE 位图 |
| 华为 Balong / Kirin | `AT^SYSCFGEX="03",3FFFFFFF,1,2,<lte掩码>,,` | 仅 LTE 频段；NR 请求明确拒绝；可回读校验 |
| 紫光展锐 Unisoc | `AT+SPLBAND=1,…`(LTE) / `=2,…`(NR) / `=3`(NR 回读) | 按公开位图映射；未收录频段拒绝写入 |
| 联发科 MTK | 工程模式 BandSelect / BandMode / NetworkSetting | 普通跳转失败时用 root/Shizuku `am start` |
| 三星 Exynos | 隐藏网络设置 RAT Selection（*#2263#）/ ServiceMode | 同上 |
| 海思 | 项目菜单（*#*#2846579#*#*） | 同上 |
| 高通 / Google | 通用制式控制 + RadioInfo + Diag/QMI 节点探测 | `/dev/diag`、`/dev/qmi` 仅探测展示 |

- 串口候选按芯片厂商排序（`ccci_uart*`/`ttyC*`、`umts_at`、`ttyGS*`、`ttyHS*`、`at_mdm0`、`smd*` 等），逐个验证 `AT` 回显后再识别命令族，**拒绝盲写**。
- 通用制式后端适配 Android 10/11：`cmd phone set-preferred-network-type` 失败自动回退 `settings put global preferred_network_mode`，并读回 `preferred_network_mode` / `preferred_network_mode1` 校验。
- AT 命令族不支持 NR 时，强锁与扫描自动降级为 LTE 方案。

## 4. 下发基站信息查询与展示（`core/CellMonitor.kt`、小区页）

- 读取 `CellInfo` 全量字段：服务/邻区、`isRegistered`、MCC/MNC、TAC/LAC、CI/NCI、PCI/PSC、ARFCN、频点、LTE 信道带宽、RSRP/RSRQ/SINR/RSSI、LTE CQI/Timing Advance、NR CSI-RSRP/CSI-RSRQ/CSI-SINR（高版本字段逐个 `SDK_INT` 判断 + `runCatching` 保护）。
- 小区页新增「**下发基站信息**」玻璃卡片（沿用既有玻璃卡片风格）：服务小区标识、频点带宽、信号质量、NR CSI-RS、网络状态（数据/语音/连接状态/漫游）、邻区摘要、SIM 卡槽（含 eSIM），以及 AT 可用时的 **AT 直读**（Quectel `AT+QENG="servingcell"` / `AT+QNWINFO` / `AT+CEREG?`，华为 `AT^HCSQ?`，展锐 `AT+SPLBAND=3` 等原文可复制）。
- 当前小区列表补充「服务中」标记、TAC/CI 元信息。

## 5. 运营商识别（`core/CarrierResolver.kt`）

- 多源优先级：**SIM PLMN > 网络 PLMN > 服务小区 PLMN > SPN/运营商名/运营商配置 ID 模糊匹配 > 通用先验**；给出依据、置信度。
- 正确处理 3 位 MNC（如 310160）与缺前导零 MNC；SIM 与服务网络不一致时标注漫游/副卡；内置常见虚商品牌（小米移动、京东通信、阿里通信、蜗牛移动、分享通信、天音移动…）并标注「虚拟运营商」。

## 6. 自动匹配更优强锁方案（`core/Engine.kt`）

- `autoStrategy`：综合终端 5G 能力（系统能力位图 → 现网 NR 观测 → 芯片目录 5G 标记）、NR 频段/RSRP、LTE 信号与实测速率自动选择 峰值/均衡/覆盖：
  - 位于 n79 等峰值频段且 RSRP ≥ -88dBm → 峰值；在 n41/n78 等均衡频段 → 均衡；NR 很弱（< -102dBm）或仅 LTE → 覆盖；实测命中峰值频段且 ≥180Mbps → 峰值。
- **4G 终端适配**：确认终端不支持 5G 时自动切换为 LTE 主锁方案（不写 NR 锁定集合），制式映射 LTE_ONLY。
- 默认智能匹配；手动点选策略即持久化为手动模式，**长按策略条**可恢复自动匹配（仅说明文案变化，UI 结构不变）。

## 7. 启动首页海报弹窗（`ui/LaunchPoster.kt`）

- 新增 `assets/launch_poster.jpg`：启动首页居中圆角海报，**最多展示 2.8 秒自动关闭（≤3 秒）**，右上角「X」按钮点击立即关闭；点弹窗外/返回键可提前关闭。
- 权限弹窗处理完后才展示海报；海报关闭后再请求 Shizuku 授权，避免弹窗重叠。**除该弹窗外，所有现有页面 UI 结构保持不变。**

## 8. 验证与边界

- `tests/verify_tables.py`：468 项通过。
- 单元测试 **35 项全过**：`DeviceCatalogTest`(8)、`CarrierResolverTest`(5)、`AtParseTest`(9)、`PlannerTest`(9)、`LaunchPosterTest`(2)、`LaunchSmokeTest`(1)、`Android10SmokeTest`(1，Robolectric API 29 真跑启动/海报/四页/measure-layout)。
- **未连接真机/模拟器**：Shizuku 远程执行、各芯片厂商真机 AT 节点权限与时序、厂商工程 Activity 拉起未在实体设备验证；均以回读校验 + 驻留检测 + 失败自动恢复兜底。Apple A 系列仅用于目录/基带对照与通道建议。
