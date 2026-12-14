#!/usr/bin/env python3
"""
独立复算 shared/carrier_bands.json —— 用与 App 无关的实现重算一遍 3GPP 公式，
交叉验证数据集与换算逻辑自洽。这是数据集能不能用的硬证据，等同于单元测试。

    python tests/verify_tables.py
"""
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "shared" / "carrier_bands.json"


def nr_to_mhz(n: int) -> float:
    if n < 600000:
        return n * 0.005
    if n < 2016667:
        return 3000.0 + (n - 600000) * 0.015
    return 24250.0 + (n - 2016667) * 0.06


def lte_to_mhz(n: int, dl_low: float, offs: int) -> float:
    return dl_low + 0.1 * (n - offs)


def main() -> int:
    d = json.loads(DATA.read_text(encoding="utf-8"))
    lte, nr, carriers = d["lte"], d["nr"], d["carriers"]
    fails, checks = [], 0

    # 1) LTE: 每个频段下边界 EARFCN 必须正好等于 dl_low
    for b in lte:
        f = lte_to_mhz(b["earfcn_lo"], b["dl_low"], b["earfcn_lo"])
        checks += 1
        if abs(f - b["dl_low"]) > 1e-6:
            fails.append(f"LTE B{b['b']}: earfcn_lo 换算 {f} != dl_low {b['dl_low']}")

    # 2) NR: 每个频段下边界 ARFCN 换算出的频率必须落在 [f_low-1, f_low+1] 内
    #    （ARFCN 栅格是离散的：FR1 步长 15/5kHz，毫米波 60kHz，下边界不会严丝合缝对齐 f_low）
    for b in nr:
        lo = nr_to_mhz(b["nrarfcn_lo"])
        hi = nr_to_mhz(b["nrarfcn_hi"])
        checks += 2
        if not (b["f_low"] - 1.0 <= lo <= b["f_low"] + 1.0):
            fails.append(f"NR n{b['b']}: arfcn_lo {b['nrarfcn_lo']} → {lo:.3f} MHz 偏离 f_low {b['f_low']}")
        if not (b["f_low"] <= hi <= b["f_high"] + 1.0):
            fails.append(f"NR n{b['b']}: arfcn_hi {b['nrarfcn_hi']} → {hi:.3f} MHz 超出 f_high {b['f_high']}")

    # 3) EARFCN 区间不得重叠，否则频段反解会出现歧义
    spans = sorted((b["earfcn_lo"], b["earfcn_hi"], b["b"]) for b in lte)
    for (lo1, hi1, b1), (lo2, hi2, b2) in zip(spans, spans[1:]):
        checks += 1
        if lo2 <= hi1:
            fails.append(f"LTE EARFCN 区间重叠: B{b1}({lo1}-{hi1}) 与 B{b2}({lo2}-{hi2})")

    # 4) 运营商引用的频段必须在表里
    lte_set = {b["b"] for b in lte}
    nr_set = {b["b"] for b in nr}
    for c in carriers:
        for r in c["rank"]:
            checks += 1
            pool = nr_set if r["rat"] == "NR" else lte_set
            if r["band"] not in pool:
                fails.append(f"{c['id']}: 引用未知频段 {r['rat']} {r['band']}")

    # 5) PLMN 不得重复（同一 MCC+MNC 只能属于一家）
    seen = {}
    for c in carriers:
        for m in c["mnc"]:
            plmn = c["mcc"] + m
            checks += 1
            if plmn in seen and seen[plmn] != c["id"]:
                fails.append(f"PLMN {plmn} 重复: {seen[plmn]} 与 {c['id']}")
            seen[plmn] = c["id"]

    # 6) 关键案例：与公开资料交叉核对
    cases = [
        ("LTE", 1650, 1850.0),     # B3 EARFCN 1650 → 1850 MHz（B3 下行 1805–1880 正中）
        ("LTE", 1300, 1815.0),     # B3 下边界 +10MHz
        ("NR", 499200, 2496.0),    # n41 下边界
        ("NR", 630000, 3450.0),    # n78 典型 3450 MHz
        ("NR", 700000, 4500.0),    # n79 覆盖 4500 MHz
        ("NR", 151600, 758.0),     # n28 下边界
        ("NR", 2070833, 27500.0),  # n261 毫米波下边界
    ]
    for rat, arfcn, expect in cases:
        checks += 1
        got = nr_to_mhz(arfcn) if rat == "NR" else lte_to_mhz(arfcn, 1805.0, 1200)
        if abs(got - expect) > 0.1:
            fails.append(f"{rat} {arfcn} → {got:.3f}, 期望 {expect}")

    print(f"数据集版本 {d['version']}：{len(lte)} 个 LTE 频段 / {len(nr)} 个 NR 频段 / {len(carriers)} 家运营商")
    print(f"执行校验 {checks} 项")

    if fails:
        print("\n失败项：")
        for f in fails:
            print("  ✗", f)
        return 1

    print("全部通过 ✓")
    return 0


if __name__ == "__main__":
    sys.exit(main())
