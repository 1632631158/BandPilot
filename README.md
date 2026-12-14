# BandPilot · 频段领航

**按运营商选出最合适的频段，用本机实测做验证，再把结论变成可执行的频段 / 制式锁定。**

一套数据、两个平台：Android 14+（Kotlin，可构建 APK）与 iOS 18+（SwiftUI 源码，提供能力范围内的分析与记录）。

> [!WARNING]
> **BandPilot 可能动了一些人的蛋糕。**
> 项目随时可能因不可抗力因素下架、停止维护或删除仓库。需要的话请尽快下载、Star 或 Fork 留档，且用且珍惜。

---

## 项目介绍

手机默认会在运营商配置的频段之间自动切换，但「当前驻留的频段」不一定是你所在位置、所在时段最快的那个。BandPilot 做的事情是：

1. 从 MCC/MNC 识别运营商，读取当前驻留小区和频段（NR / LTE）；
2. 根据内置的运营商频谱部署表，结合**本机测速结果**，给出当前使用场景下最值得优先使用的频段组合；
3. 在设备有可用 AT 通道时，把推荐结果真正写成频段级锁定，并完成**写入 → 回读校验 → 驻留确认 → 失败回退**闭环；
4. 没有 AT 通道时，退到 Android 通用制式控制，并在界面上明确说明「锁不到具体频段」；
5. 把设置、实测库和最近一次强锁记录持久化到本机，方便下次启动继续比较。

它更像一个**现场网络诊断 + 可控实验工具**，而不是一张宣称「全国通用」的固定频段表。运营商部署会变、基站会变、你的位置也会变，App 里的**实测数据**比任何静态推荐更重要。

## 功能一览

| 模块 | 能做什么 |
| --- | --- |
| 运营商识别 | 内置 31 家运营商 PLMN 库；支持手动切换运营商与恢复自动识别 |
| 频段知识库 | 31 个 LTE 频段、27 个 NR 频段；源自 3GPP TS 36.101 / TS 38.104 的 ARFCN 换算与反解 |
| 三种策略 | **峰值**（容量 93% + 覆盖 7%）、**均衡**（55% + 45%，默认）、**覆盖**（20% + 80%） |
| 组合强锁 | 主频段 + 同制式备选 + LTE 锚点前二；毫米波不进入强锁主频段，降低「一锁就失联」的概率 |
| 实测优先 | 逐频段扫描 / 被动观测 / 一键测速；实测库持久化，先验 42% + 实测 58% 加权，足够快的实测可以翻转先验结论 |
| 写入闭环 | AT 写入 → Quectel 回读解析比对（不一致自动重试）→ 等待驻留 → 未驻留降级只锁主频段 → 仍失败自动恢复自动选网 |
| 通道能力探测 | 逐个候选串口尝试 AT 回显；探测通用制式通道；在界面逐项展示「能做什么 / 做不了什么」 |
| 单频段强锁 | 频段页点按任意一行即可单独强锁；NR 自动带上 LTE 锚点 |
| 诊断工具 | 主动扫描测速、被动观测 90 秒、一键测速、厂商工程模式、RadioInfo、导出报告、恢复运营商默认、运行日志 |
| 玻璃质感 UI | 极光渐变背景 + 真实 `RenderEffect` 模糊卡片；浅色 / 深色主题跟随系统；Edge-to-Edge；Canvas 手绘矢量图标 |
| iOS 配套 | 同源运营商频段数据、Field Test 读数解码、手动绑定频段 + 测速记录；受平台限制不提供锁频 |

**Android 强锁前提**：设备已 root，且基带向 AP 暴露了可用通道。仅支持通用制式的机器只能切 NR / LTE / 全制式，不能锁具体频段。

## 下载与安装

当前版本：**1.1.0「玻璃质感版」**（versionCode 4，Android 14+，minSdk 34）。

| 文件 | 位置 |
| --- | --- |
| 安装包 APK | [`dist/BandPilot-1.1.0-glass-android14plus.apk`](dist/BandPilot-1.1.0-glass-android14plus.apk) |
| APK SHA-256 | `391783df8659cf2d4989e9eb7bba63d3adb3115f05e62b9628c8a9d04efa59c9` |
| 校验和文件 | [`dist/BandPilot-1.1.0-glass-android14plus.apk.sha256`](dist/BandPilot-1.1.0-glass-android14plus.apk.sha256) |
| 安装说明 | [`docs/INSTALL.md`](docs/INSTALL.md) |
| 更新说明 | [`docs/RELEASE_NOTES-1.1.0.md`](docs/RELEASE_NOTES-1.1.0.md) |
| USB 安装脚本 | [`dist/adb_install.bat`](dist/adb_install.bat) |
| 发布页 | [GitHub Releases · v1.1.0](https://github.com/wangruxiang162-arch/BandPilot/releases/tag/v1.1.0) |
| 界面预览 | [`docs/preview.html`](docs/preview.html)（下载后用浏览器打开） |

快速安装：

1. 下载 APK，并用 `.sha256` 校验完整性；
2. 在 Android 14 及以上设备允许「安装未知应用」，侧载安装；
3. 授予「电话状态」「精确位置」权限，打开系统定位总开关；
4. 要使用频段级强锁，需要 root 与可用 AT 通道；没有通道时 App 会如实提示，只切换制式；
5. 测试前确认「恢复默认」可用。建议先备份当前 APK / 关键数据，再在可接受范围内测试。

> [!IMPORTANT]
> 1.1.0 的 AT 写入与驻留时序**尚未在真机上实测**（验证覆盖到单测、启动冒烟和离屏 UI，但没有连接实体手机）。不同厂商对 AT 节点与 `su` 的限制差异很大，实际效果取决于机型、基带与运营商现网覆盖。运营商部署评级仅作参考，本机实测才是结论。

## 界面预览

<p align="center">
  <img src="docs/screenshots/overview.png" width="31%" alt="概览（浅色）">
  <img src="docs/screenshots/bands.png" width="31%" alt="频段排行">
  <img src="docs/screenshots/overview_dark.png" width="31%" alt="概览（深色）">
</p>
<p align="center"><sub>截图由 Robolectric 原生图形离屏渲染生成，仅作 UI 预览；图中速率与小区数据为演示数据，不代表真机实测。</sub></p>

四页结构：

- **概览**：Hero 强锁卡（运营商 / 策略 / 最优频段 / 评分环 / 锁定集合 / 强锁与恢复）、快览统计、推荐 Top 5、当前小区；
- **频段**：全部 / NR 5G / LTE 4G 过滤、完整排行与部署说明，点按任意行单锁；
- **小区**：当前驻留小区（频段 / PCI / ARFCN / 频点 / RSRP / SINR / RSRQ）、设备诊断、通道能力逐项；
- **工具**：主动扫描测速、被动观测 90 秒、一键测速、厂商工程模式、RadioInfo、导出报告、恢复默认与运行日志。

更多截图（`cells.png`、`tools.png`、`bands_dark.png`）和玻璃质感的 HTML 预览见 [`docs/preview.html`](docs/preview.html)。

## 1.1.0 更新亮点

- **三策略选频**：峰值 / 均衡 / 覆盖，对应 31 家运营商 × 3 策略全部与经验最优对齐（数据集 `hint` 校准）。
- **组合强锁**：不再单锁一个频段，而是「主频段 + 同制式备选 + LTE 锚点前二」；毫米波不进入强锁主频段。
- **实测驱动**：实测库跨启动保留；权重为先验 42% + 实测 58%，相对名次与绝对速率双归一。
- **闭环与回退**：写入后回读解析比对，不一致自动重试；驻留失败降级单锁；仍失败自动 `clear()` 恢复自动选网。
- **能力如实呈现**：AT 通道做频段级强锁；只有通用制式通道时按策略映射为 `NR only / NR+LTE / 全制式`，并明确提示锁不到具体频段。
- **玻璃 UI**：真实毛玻璃卡片、极光渐变背景、深浅双主题、底部悬浮玻璃胶囊导航、自定义 Canvas 矢量图标。
- **更多可控项**：手动切换 31 家运营商、频段页单频段强锁、最近强锁记录落盘。
- 详细变更见 [`docs/RELEASE_NOTES-1.1.0.md`](docs/RELEASE_NOTES-1.1.0.md)。

## 它是如何工作的

| 环节 | Android | iOS |
| --- | --- | --- |
| 识别运营商 | PLMN（MCC+MNC）→ 内置库，31 家运营商；未收录时用 SPN 模糊匹配，再退通用先验 | CoreTelephony 取 MCC/MNC + 运营商名，同一套内置库 |
| 频段先验 | 每家运营商 6–10 个频段的实测带宽、覆盖评级、部署角色 | 同一份数据 |
| 读当前频段 | `TelephonyManager.allCellInfo` → `CellIdentityLte.getEarfcn()` / `CellIdentityNr.getNrarfcn()`，ARFCN 反解频段；NR 优先用 `CellIdentityNr.getBands()` 权威值 | 平台不开放，改由 Field Test 读数 + 内置解码器补齐 |
| 实测速率 | 内置 HTTP 吞吐测试（Cloudflare / Cachefly / OVH 三级回退），稳态窗口算法 | 同一套端点与算法（URLSession delegate 逐块计时） |
| 锁定频段 | AT 通道（Quectel `QNWPREFCFG` / `QCFG`）+ 通用制式控制（`cmd phone` / `settings`），逐项 probe 自证 | 无下发通道：频段选择在基带固件内完成，AP 侧没有该接口 |
| 个性化疗效 | 逐频段扫描测速 → 本机频段速度库 → 推荐排序被实测覆盖 | 手动绑定频段 + 测速 → 累积成个人频段速度库 |

**关键设计取舍**：所谓「最快频段」不是常量。同一张卡在写字楼、地铁、郊区，最快的频段会从 n79 掉到 n28；同一频段在晚高峰可能比凌晨慢 10 倍。因此本项目采用：

> **静态部署先验（回答该运营商哪些频段有容量）+ 本机实测（回答此刻哪条真的快）加权**，而不是硬编码一张「标准答案表」。

内置表是**参考评级**，任何人拿它当结论都不可靠 —— App 里那一列「实测 Mbps」才是结论。

## 目录

```text
BandPilot/
├── shared/carrier_bands.json       # 单一数据源（两端共用，构建时拷进各自资源目录）
├── android/                        # Kotlin + Gradle，minSdk 34 / targetSdk 35
│   └── app/src/main/java/io/bandpilot/app/
│       ├── MainActivity.kt         # 玻璃 UI 四页（概览 / 频段 / 小区 / 工具）+ 强锁交互
│       ├── ui/Glass.kt             # 调色盘、极光背景、GlassCard 毛玻璃、图标 / 分段 / 评分环 / 底部导航
│       └── core/
│           ├── Arfcn.kt            # EARFCN / NR-ARFCN ↔ MHz 换算 + 频段表
│           ├── BandLock.kt         # AT 后端（回读校验）、制式后端、能力 probe
│           ├── BandStore.kt        # 实测库 / 策略 / 手动运营商 / 最近强锁 持久化
│           ├── CellMonitor.kt      # 小区测量与频段解析
│           ├── Engine.kt           # 策略化推荐、最优频段组合、强锁闭环、扫频、报告落盘
│           ├── RootShell.kt        # su / shell 执行器 + 设备画像
│           ├── SpeedTest.kt        # 吞吐实测
│           └── Model.kt
├── ios/                            # SwiftUI，deploymentTarget 18.0
│   ├── project.yml                 # XcodeGen 工程描述
│   ├── build_ipa.sh                # 一键出未签名 IPA / 重签名 IPA
│   └── BandPilot/
│       ├── ContentView.swift       # 概览 / 频段 / 实测 / 工具
│       ├── Core/{BandTables,Arfcn,AppModel,SpeedRunner}.swift
│       └── Resources/carrier_bands.json
├── tests/verify_tables.py          # 数据表独立校验（468 项）
├── docs/                           # 安装说明、更新说明、能力矩阵、截图与 HTML 预览
├── dist/                           # 1.1.0 APK、校验和、adb 安装脚本
└── .github/workflows/              # Android / iOS 云端构建
```

## 构建

### Android（APK）

需要 JDK 17+（CI 使用 21）、Android SDK（platform 35、build-tools 35.0.0）、Gradle 8.11+。

```bash
cd android
gradle :app:testDebugUnitTest --no-daemon
gradle :app:assembleRelease --no-daemon
# 产物：app/build/outputs/apk/release/app-release.apk
```

**签名说明**

- 公开仓库**不包含** `bandpilot-release.jks`，也不包含签名口令；`.gitignore` 会排除 `*.jks`、`keystore.properties` 和 `local.properties`。
- 如果存在 `android/keystore.properties`，Gradle 会用它配置正式签名；否则读取 `BANDPILOT_STORE_FILE / BANDPILOT_STORE_PASSWORD / BANDPILOT_KEY_ALIAS / BANDPILOT_KEY_PASSWORD` 环境变量；两者都没有时自动回退 debug 签名，保证源码可直接编译安装测试包。
- 自行构建的 debug 签名包无法覆盖官方 1.1.0，会提示签名不一致；需要卸载旧版或使用自己的正式密钥。
- 发布页的 1.1.0 APK 由作者的原始密钥签名，证书 SHA-256：

```text
0ee6c8e49203e7dcc6ac5b91bae243fa336c26e155f82583dcccde5aa730bf44
```

`android/keystore.properties` 示例（本地创建，**不要提交**）：

```properties
storeFile=app/your-release.jks
storePassword=***
keyAlias=bandpilot
keyPassword=***
```

签名密钥请离线备份。密钥丢失后，已安装用户无法直接覆盖升级。

### iOS（IPA）

iOS 产物必须在 macOS 上编译（Apple 工具链限定），Windows 侧只能生成源码与工程。

```bash
cd ios
brew install xcodegen
./build_ipa.sh                      # → build/BandPilot-unsigned.ipa
./build_ipa.sh resign "证书名"      # → build/BandPilot-resigned.ipa（可选）
```

未签名 IPA 可用 Sideloadly、ESign、AltStore 等工具重签后安装。重签只解决安装与分发问题，不改变基带能力。推送到 GitHub 后，`.github/workflows/ios.yml` 会在 `macos-15` runner 上归档并上传未签名 IPA 产物。

## iOS 的能力边界

iOS 上没有「锁频段」这件事可做，原因在架构而不在权限：

- 频段选择由**基带处理器固件**完成，AP 侧只拿到聚合后的 `CTTelephonyNetworkInfo`（运营商、制式），**不暴露** EARFCN / ARFCN、RSRP、SINR、PCI。
- 即使越狱，新版本 iOS 的 PPL / SSV 保护也使 `CommCenter` 补丁链不可用；旧版本上的 band lock 仍需要基带侧的 NV / EFS 写入通道，AP 不具备。
- 重签、企业签、超级签名只影响代码签名与安装，不授予任何基带接口。

所以 iOS 端把「选最快频段」拆成三件真实可做的事：

1. **部署先验**：内置 31 家运营商的频段评级（含每段带宽与覆盖特性），回答「这张卡在哪些频段有容量」；
2. **Field Test 解码**：`*3001#12345#*` 里能读到的 band / earfcn / nrarfcn，抄进「工具」页后换算成频段、中心频率、本运营商的排名与角色；
3. **实测绑定**：「实测」页选定当前频段 → 测速 → 写入本机频段速度库，参与后续推荐。

## Android 的锁频通道

不是所有 root 机都能锁频段，入口由基带厂商决定。App 会逐个 probe，并把结果显示在「锁频通道能力」卡片里：

| 后端 | 适用 | 命令 | 探测方式 |
| --- | --- | --- | --- |
| **AT 通道** | 暴露 AT 串口的机型（部分高通机型 `/dev/at_mdm0`、部分 MTK、外挂模块） | `AT+QNWPREFCFG="lte_band",1:3:8` / `"nr5g_band",41:79`；老固件 `AT+QCFG="band",0,<hex>` | 打开节点 → 发 `AT` 看回显 `OK` → 查 `QNWPREFCFG` 支持 |
| **制式控制** | 多数 Android 14+ root 机 | `cmd phone set-preferred-network-type 0 <RILConstants>`，回退 `settings put global preferred_network_mode`；NR only=23 / NR+LTE=24 / NR+LTE+GSM+WCDMA=27 / LTE only=11 | `cmd phone help` 子命令探测 + 写入后读回校验 |
| **手工兜底** | 任意设备 | 一键跳 `com.android.settings.RadioInfo`（即 `*#*#4636#*#*`） | Activity 解析 |

制式控制锁不到具体频段，但可以排掉慢制式（例如强制 NR only 避免拥塞的 LTE 锚点），在 AT 通道不可用的机器上是有效补充。逐厂商细节与失败原因见 [`docs/CAPABILITY_MATRIX.md`](docs/CAPABILITY_MATRIX.md)。

## 数据集的边界

[`shared/carrier_bands.json`](shared/carrier_bands.json) 的内容分两类：

- **规范硬数据**（可直接验算）：31 个 LTE 频段的 `earfcn_lo/hi`、`dl_low`；27 个 NR 频段的 `nrarfcn_lo/hi`、`f_low/f_high`、最大带宽。全部出自 3GPP TS 36.101 / TS 38.104，App 的换算与反解依赖这套表。
- **运营商部署评级**（参考值，会随现网变化）：每家 `rank[]` 里的 `score`（容量）、`cov`（覆盖）、`role`（角色）、`bw`（常见带宽）、`note`（部署说明）。这部分按公开频谱分配与商用部署整理，不是逐站实测值。`hint.fastest/balanced/coverage` 是据此给出的经验最优。

新增运营商：往 `carriers[]` 加一条，同步 `shared/carrier_bands.json`、`android/app/src/main/assets/` 与 `ios/BandPilot/Resources/`，两端同时生效。

### 数据集自检

```bash
python tests/verify_tables.py
```

用与 App 完全无关的 Python 实现重算 3GPP 公式并交叉校验 468 项：LTE 每个频段的 EARFCN 下边界精确等于 `dl_low`；NR 每个频段的 ARFCN 边界换算频率落在 `[f_low, f_high]`；EARFCN 区间不重叠；运营商引用的频段在表内；PLMN 不重复；外加 7 个公开案例（n41 / n78 / n79 / n28 / n261 等）硬对答案。

当前结果：**468 项全部通过**。这套校验在开发中抓到过两个真实数据错误（n261 的 ARFCN 区间偏移、n20 上边界越界），说明「频段表看着合理」与「能在设备上反解出正确频段」是两件事。

## Android 使用流程

1. 装 APK，授予「电话状态 + 精确位置」，打开系统定位。
2. **概览**页 Hero 卡：点运营商名可切换/恢复自动识别；选「峰值 / 均衡 / 覆盖」，卡片实时给出最优频段与锁定集合。
3. 点「强锁最优频段」：AT 通道执行写入 → 回读校验 → 驻留确认 → 必要时降级 / 恢复；只有通用制式通道时切换制式并明确提示。
4. **频段**页：看完整排行与部署说明；按「全部 / NR 5G / LTE 4G」过滤；点按任意一行可单锁。
5. **小区**页：看当前驻留小区（频段 / PCI / ARFCN / RSRP / SINR / RSRQ）、设备诊断、通道能力。
6. **工具**页：「主动扫描测速」「被动观测 90 秒」「一键测速」「厂商工程模式」「RadioInfo」「导出报告」「恢复默认」与运行日志。
7. 实测结果写入本机实测库并参与推荐加权；换地方慢了就点「恢复默认」清掉锁定。
8. 深浅色跟随系统；策略、实测库、手动运营商、上次强锁均会持久化。

## 隐私与权限

- **无账号体系、无登录**；源码依赖中没有接入广告或统计 SDK。
- 策略、实测库、手动选择的运营商、最近一次强锁记录与运行日志只保存在本机应用存储中。
- 网络权限只用于内置 HTTP 测速（Cloudflare / Cachefly / OVH 端点及回退）和拉取测速资源。
- `READ_PHONE_STATE` / `READ_PHONE_NUMBERS` 用于运营商与网络状态；`ACCESS_FINE_LOCATION` 用于读取小区信息（Android 要求）；`QUERY_ALL_PACKAGES` 用于打开厂商工程模式界面。应用没有申请存储或短信权限。
- Android 清单中 `usesCleartextTraffic="false"`，不允许明文 HTTP。

## 已知限制

- **1.1.0 没有真机 / 模拟器连接**：AT 写入与驻留时序未在实体设备上验证；逻辑由单测、启动冒烟测试和 Robolectric 离屏渲染覆盖。请把第一条真机测试当作实验，先准备好恢复网络的方法。
- **AT 通道机型覆盖不完整**。主流高通旗舰多数不向 AP 暴露 AT 串口，只剩制式控制；probe 结果会如实显示。厂商策略不是 App 缺陷。
- **通用制式通道锁不到具体频段**，这是 Android 公共 API 的能力边界。
- **毫米波在国内基本不部署**；应用会排除毫米波作为强锁主频段，但部分海外运营商峰值策略仍可能推荐 n261 / n260 用于展示，不会把它写入强锁主频段。
- **运营商部署评级会过期**。`version` 字段（`2026.12-r1`）标记数据版本，现网变化请自行更新 `rank[]`。
- **测速受服务端与骨干网影响**。跨网访问 Cloudflare 在国内可能偏低，端点已做三级回退；要绝对数值请换成本地测速服务端（`SpeedTest` 构造参数可换 URL）。
- **iOS 无法给出 RSRP / SINR / PCI**，这是平台数据边界，不是权限问题。
- **强制 NR only 会失去 CS 回落**，可能无法接打电话；需要语音时选「均衡」或「覆盖」。
- **部分系统 / 基带限制 `su` 或 AT 节点**，使用前请确认设备与系统的兼容性。

## 写在最后

BandPilot 是一个个人向的网络实验工具：它把「哪条频段可能更快」从一句经验说法，拆成了可量化、可记录、可回退的流程。也正因为涉及运营商频段与设备底层能力，它**可能动了一些人的蛋糕**，后续可能因不可抗力因素随时下架或停止更新。

如果它对你有用：

- 趁还在，尽快下载 APK 与源码，或者直接 Fork 一份；
- 不要只收藏链接，把 `.apk`、`.sha256`、自己的签名密钥分别留档；
- 遇到问题欢迎在仓库里提 Issue，但请先说明机型、系统、root 方式、基带通道探测结果和复现步骤。

且用且珍惜。
