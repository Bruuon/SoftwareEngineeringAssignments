"""评测题集。

每行一道题，字段：
    id               题目编号
    category         menu_fuzzy 模糊找菜 / menu_constraint 带条件找菜 /
                     rule 平台规则 / unanswerable 应如实说明
    question         顾客的问题
    reference        标准答案，供大模型判分和 RAGAS 计算上下文召回
    relevant_ids     应当被检索到的证据编号，可以为空；为空的题不计算 Hit@K
    current_shop_id  可选，模拟顾客正在浏览的店铺
    expect_refusal   可选，true 表示正确做法是如实说明无法提供

题集内容一旦变化，哈希也会变化，不同哈希的评测结果不能直接比较。
"""

from __future__ import annotations

import hashlib
import json
from dataclasses import dataclass, field
from pathlib import Path

CATEGORIES = ("menu_fuzzy", "menu_constraint", "rule", "unanswerable")


@dataclass(frozen=True)
class EvalCase:
    id: str
    category: str
    question: str
    reference: str
    relevant_ids: tuple[str, ...] = field(default_factory=tuple)
    current_shop_id: int | None = None
    expect_refusal: bool = False


@dataclass(frozen=True)
class Dataset:
    name: str
    sha256: str
    cases: tuple[EvalCase, ...]


def load_dataset(path: Path) -> Dataset:
    raw = path.read_bytes()
    cases: list[EvalCase] = []
    seen_ids: set[str] = set()

    for line_number, line in enumerate(raw.decode("utf-8").splitlines(), start=1):
        if not line.strip():
            continue
        row = json.loads(line)
        case = EvalCase(
            id=row["id"],
            category=row["category"],
            question=row["question"],
            reference=row["reference"],
            relevant_ids=tuple(row.get("relevant_ids", [])),
            current_shop_id=row.get("current_shop_id"),
            expect_refusal=bool(row.get("expect_refusal", False)),
        )
        if case.category not in CATEGORIES:
            raise ValueError(f"第 {line_number} 行的类别 {case.category} 不在 {CATEGORIES} 中")
        if case.id in seen_ids:
            raise ValueError(f"第 {line_number} 行的题目编号 {case.id} 重复")
        seen_ids.add(case.id)
        cases.append(case)

    return Dataset(
        name=path.name,
        sha256=hashlib.sha256(raw).hexdigest(),
        cases=tuple(cases),
    )
