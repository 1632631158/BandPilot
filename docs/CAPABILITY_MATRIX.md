# 锁频通道能力矩阵

这份文档回答一个问题：**为什么同一个 App 在 A 手机上能锁频段、在 B 手机上只能锁制式。**

根因是「频段选择」发生在基带固件内部，AP（应用处理器）侧要不要开放下发通道，完全由基带厂商的固件与 OEM 的策略决定。
本 App 不去猜，而是**逐个探测**，探测结果直接决定走哪条路。

---

## 1. 三个可用后端

### 后端 A：AT 命令通道（能锁**具体频段**）

链路：`root shell` → 独占打开串口节点 → `stty` 配置 raw/波特率 → 写 AT → 读回显。

```
exec 3<>/dev/at_mdm0
stty -F /dev/at_mdm0 115200 raw -echo
printf "AT+QNWPREFCFG=\"lte_band\",1:3:8\r" >&3
dd bs=1 count=1024 <&3
```

| 命令族 | 语法 | 适用固件 |
|---|---|---|
| Quectel 新式 | `AT+QNWPREFCFG="lte_band",1:3:8` / `"nr5g_band",41:79` / `"nsa_nr5g_band",…` | Quectel 模组与部分 ODM 固件 |
| Quectel 老式 | `AT+QCFG="band",0,<lte_mask_hex>,<lte_mask_hex>` | 老版 Quectel 固件 |
| 清除 | `AT+QNWPREFCFG="lte_band",0` | — |

探测流程（`AtBackend.probe()`）：候选节点列表 → `test -e` 存在性 → 发 `AT` 校验回显 `OK` → 查 `QNWPREFCFG` / `QCFG` 支持。
**只有 probe 通过才允许 apply**，避免在用户机器上盲发命令。

候选节点（按命中率排序）：
`/dev/at_mdm0`、`/dev/smd11`、`/dev/smd7`、`/dev/smd8`、`/dev/ttyHS0`、`/dev/ttyHS1`、`/dev/ttyGS0`、`/dev/ccci_uart1`、`/dev/umts_at`、`/dev/radio_at`

### 后端 B：制式控制（**所有** Android 14+ root 机可用，但只锁 RAT）

| 目标 | RILConstants 值 | 命令 |
|---|---|---|
| 仅 NR | 23 | `cmd phone set-preferred-network-type 0 23` |
| NR + LTE | 24 | 同上 `24` |
| NR + LTE + GSM/WCDMA（推荐默认） | 27 | 同上 `27` |
| 仅 LTE | 11 | 同上 `11` |

回退链：`cmd phone`（先查 `cmd phone help` 是否含该子命令）→ `settings put global preferred_network_mode` → 读回校验。

锁不到具体频段，但能排掉慢制式 —— 例如强制 NR only 可避开拥塞的 LTE 锚点导致的掉速，
在 AT 通道不存在时这是**唯一 100% 有效**的手段。

### 后端 C：厂商工程模式（无 root 也能用，覆盖面最广）

程序不调内部接口，只把厂商自己的工程模式 Activity 拉起来，由用户在原生界面上勾选频段。实测入口：

| 厂商 | Activity | 拨号码 |
|---|---|---|
| 三星 | `com.samsung.android.app.telephonyui.hiddennetworksetting.MainActivity` | `*#2263#`（RAT Selection） |
| 三星 | `com.samsung.android.servicemode.ServiceMode` | `*#0011#` |
| 联发科 | `com.mediatek.engineermode.EngineerMode` / `.bandmode.BandMode` | `*#*#3646633#*#*` |
| 小米 | `com.android.settings.TestingSettings` | `*#*#6484#*#*` |
| OPPO / 一加 / realme | `com.oppo.engineermode.EngineerMode` 等 | `*#800#` |
| vivo | `com.vivo.engineermode.EngineerMode` | `*#*#4838#*#*` |
| 华为 / 荣耀 | `com.huawei.android.projectmenu.ProjectMenuActivity` | `*#*#2846579#*#*` |
| 紫光展锐 | `com.sprd.engineermode.EngineerMode` | `*#*#83781#*#*` |
| AOSP / Pixel | `com.android.settings.RadioInfo` | `*#*#4636#*#*` |

`VendorEngineerMode.launch()` 按"机型厂商优先 + 全表兜底"的顺序逐个尝试，命中即打开；
全部失败时把候选包名与拨号码打到日志里，用户手工执行。

---

## 2. 按基带平台的实际可达性

| 平台 | AT 通道 | 制式控制 | 工程模式 | 说明 |
|---|---|---|---|---|
| **高通 Snapdragon 8 系 / 7 系**（`sm8*`/`sm7*`/`kona`/`lahaina`/`taro`/`kalama`/`pineapple`） | 部分机型 | ✓ | ✓ RadioInfo | 多数零售旗舰**不**暴露 AT 串口；能锁频段的机型集中在开发版/工程机/部分国产定制机。真正通用的高通频段锁在 diag+QMI（`NAS Set System Selection Preference`），本 App 未内置 QMI 客户端，此路径需 QXDM/QPST 外部工具 |
| **联发科 Dimensity / Helio**（`mt*`） | 部分（`/dev/ttyHS*`、`/dev/ccci_uart1`） | ✓ | ✓ **BandMode** | MTK 的 BandMode 是最实用的路径：能逐频段勾选，root 与否都能进 |
| **三星 Exynos** | 罕见 | ✓ | ✓ **RAT Selection** | `*#2263#` 里可直接限制 band；程序只能拉起入口，选项需人工点 |
| **海思 Kirin** | 罕见 | ✓ | ✓ 项目菜单 | 项目菜单可看网络信息，频段限制能力随固件版本差异大 |
| **紫光展锐 UNISOC** | 少见 | ✓ | ✓ 工程模式 | 常见于入门机型 |
| **Apple 基带（iOS）** | — | — | — | 无下发通道（见 README §4） |

> "部分机型"的含义：`probe()` 会在你的机器上给出确定答案（可用 / 节点不存在 / 无 AT 回显 / 未识别命令族），
> App 的「锁频通道能力」卡片会原样显示这个原因，不需要你猜。

---

## 3. 为什么不用「改 QCN / 刷 MBN」这条路

这两个方法确实能改频段（NV 项 `NV_LTE_BAND_PREF`、`NV_LTE_BC_CONFIG` 等），但：

1. 需要 QCN 备份、diag 口、专用协议栈，误写会**永久破坏**射频校准数据；
2. 每次换运营商/出差都要重刷，不可自动化；
3. 不同平台 NV 编号完全不同，无法做成通用 App。

本项目的取舍：**只做可逆、可自动化的通道**（AT / 制式 / 工程模式），
把不可逆的深水区留给专业工具，并在 UI 里明确标注"未执行"的能力。

---

## 4. 频段锁定失效时的排查顺序

1. 「锁频通道能力」卡片是否显示 AT 可用？不可用 → 看原因（节点不存在 / 无回显 / 命令族不识别）。
2. 锁了但没驻留 → 该频段在此处没有基站覆盖，或运营商未部署（`observed=false`）。
   用 n79 举例：只有热点/场馆有，居民区锁上去会直接掉到无服务。
3. 锁了但更慢 → 频段有容量不等于此刻有资源。看 RSRP/SINR：SINR < 0dB 说明干扰重，
   换低频段（n28/n5/n8）通常更稳。
4. 语音不通（VoLTE 掉） → 强制 NR only 会失去 CS 回落，改 27（NR+LTE+GSM+WCDMA）。
5. 全部恢复 → 「恢复运营商默认」或 `AT+QNWPREFCFG="lte_band",0`。
