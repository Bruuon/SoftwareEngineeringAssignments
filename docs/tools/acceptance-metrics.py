# -*- coding: utf-8 -*-
"""按作业《八、客观量化验收标准》的口径输出覆盖率指标。

数据全部来自 JaCoCo 与 surefire 的原始报告，本脚本只做筛选和求和，不做任何加权或修饰。
先执行 `mvn clean test` 生成报告，再运行本脚本。

口径说明（作业原文 → 本脚本的判定范围）：
  「核心业务接口覆盖率 100%」   → 所有 *Controller 类的行 / 分支 / 方法覆盖
  「关键业务方法覆盖率 ≥ 90%」  → 所有 *ServiceImpl 类
  「边界场景全覆盖」            → 接口层分支覆盖（异常、权限、空值等分支是否都走到）
  「测试覆盖率超 95%（加分项）」→ 后端整体
统计范围已排除 entity / dto / vo / constant / config / mapper 等无逻辑代码，
排除规则写在根 pom.xml 的 jacoco <excludes> 里。
"""

import csv
import os
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
NAMESPACE = {"maven": "http://maven.apache.org/POM/4.0.0"}
MODULES = [
    ROOT / module.text
    for module in ET.parse(ROOT / "pom.xml").findall("maven:modules/maven:module", NAMESPACE)
]


def load():
    rows = []
    for module in MODULES:
        if not (module / "src/test/java").is_dir():
            continue
        report = module / "target/site/jacoco/jacoco.csv"
        if not report.is_file():
            sys.exit(f"缺少 {report}，请先执行 mvn clean test")
        with report.open(encoding="utf-8") as source:
            rows.extend(csv.DictReader(source))
    return rows


def total(rows, pick):
    t = dict(lm=0, lc=0, bm=0, bc=0, mm=0, mc=0)
    for r in rows:
        if not pick(r):
            continue
        t["lm"] += int(r["LINE_MISSED"])
        t["lc"] += int(r["LINE_COVERED"])
        t["bm"] += int(r["BRANCH_MISSED"])
        t["bc"] += int(r["BRANCH_COVERED"])
        t["mm"] += int(r["METHOD_MISSED"])
        t["mc"] += int(r["METHOD_COVERED"])
    return t


def pct(cov, miss):
    return 100.0 * cov / (cov + miss) if cov + miss else 100.0


def report(rows, pick, label, line_target):
    t = total(rows, pick)
    lp, bp, mp = pct(t["lc"], t["lm"]), pct(t["bc"], t["bm"]), pct(t["mc"], t["mm"])
    ok = "达标" if lp >= line_target else "未达标"
    print(
        "%-14s 行 %4d/%-4d %5.1f%%   分支 %4d/%-4d %5.1f%%   方法 %3d/%-3d %5.1f%%   [目标 %d%% %s]"
        % (
            label,
            t["lc"],
            t["lc"] + t["lm"],
            lp,
            t["bc"],
            t["bc"] + t["bm"],
            bp,
            t["mc"],
            t["mc"] + t["mm"],
            mp,
            line_target,
            ok,
        )
    )
    return lp >= line_target


def tests():
    n = c = 0
    for m in MODULES:
        for p in m.glob("target/surefire-reports/TEST-*.xml"):
            with p.open(encoding="utf-8", errors="ignore") as report:
                head = report.read(3000)
            i = head.find("<testsuite")
            attrs = dict(re.findall(r'(\w+)="([^"]*)"', head[i : head.find(">", i)]))
            n += int(attrs.get("tests", 0))
            c += 1
            if int(attrs.get("failures", 0)) or int(attrs.get("errors", 0)):
                print("  !! %s 有失败用例" % os.path.basename(p))
    return c, n


def main():
    rows = load()
    c, n = tests()
    print("后端测试：%d 个测试类，%d 条用例\n" % (c, n))
    passed = [
        report(rows, lambda r: r["CLASS"].endswith("Controller"), "核心业务接口", 100),
        report(rows, lambda r: r["CLASS"].endswith("ServiceImpl"), "关键业务方法", 90),
        report(rows, lambda r: True, "后端整体", 95),
    ]
    gaps = [
        r["CLASS"]
        for r in rows
        if r["CLASS"].endswith("Controller") and (int(r["LINE_MISSED"]) or int(r["BRANCH_MISSED"]))
    ]
    print(
        "\n接口层未满分的类：%s"
        % (", ".join(gaps) if gaps else "无（行与分支均 100%，边界场景全覆盖）")
    )
    print("\n结论：%s" % ("三项指标全部达标" if all(passed) else "存在未达标项，需补测试"))


if __name__ == "__main__":
    main()
