"""把逐题结果汇总为指标，分别按全部题目（category=all）和每个类别统计。

比例类指标的分母是该组的全部题目数，系统报错的题也算在内，不会因为接口失败而虚高正答率。
均值类指标只对有值的题目求平均，sample_count 记录实际参与的题数。
"""

from __future__ import annotations

import math
from collections.abc import Iterable
from typing import Any

ALL = "all"

# 比例类指标：指标名 → 计数条件
RATE_METRICS = {
    "accuracy": lambda case: case.get("verdict") == "correct",
    "partial_rate": lambda case: case.get("verdict") == "partial",
    "wrong_rate": lambda case: case.get("verdict") == "incorrect",
    "refusal_rate": lambda case: case.get("verdict") == "refused",
    "failure_rate": lambda case: case.get("verdict") == "error",
}

# 均值类指标：指标名 → 逐题结果中的字段名
MEAN_METRICS = {
    "hit_at_k": "hit_at_k",
    "recall_at_k": "recall_at_k",
    "mrr": "reciprocal_rank",
    "faithfulness": "faithfulness",
    "answer_relevancy": "answer_relevancy",
    "context_precision": "context_precision",
    "context_recall": "context_recall",
}


def percentile(values: list[float], fraction: float) -> float:
    """最近秩法求分位数，与压测报告中 P95 的含义一致。"""
    ordered = sorted(values)
    rank = max(1, math.ceil(fraction * len(ordered)))
    return ordered[rank - 1]


def _group_metrics(category: str, cases: list[dict[str, Any]]) -> list[dict[str, Any]]:
    rows: list[dict[str, Any]] = []
    total = len(cases)

    def add(metric: str, value: float, sample_count: int) -> None:
        rows.append(
            {
                "category": category,
                "metric": metric,
                "value": value,
                "sample_count": sample_count,
            }
        )

    for metric, matches in RATE_METRICS.items():
        add(metric, sum(1 for case in cases if matches(case)) / total, total)

    judged = [case for case in cases if case.get("hallucinated") is not None]
    if judged:
        hallucinated = sum(1 for case in judged if case["hallucinated"])
        add("hallucination_rate", hallucinated / len(judged), len(judged))

    for metric, field in MEAN_METRICS.items():
        values = [case[field] for case in cases if case.get(field) is not None]
        if values:
            add(metric, sum(values) / len(values), len(values))

    latencies = [
        case["latency_ms"]
        for case in cases
        if case.get("latency_ms") is not None and case.get("verdict") != "error"
    ]
    if latencies:
        add("latency_p50_ms", percentile(latencies, 0.50), len(latencies))
        add("latency_p95_ms", percentile(latencies, 0.95), len(latencies))

    return rows


def summarize(cases: Iterable[dict[str, Any]]) -> list[dict[str, Any]]:
    cases = list(cases)
    if not cases:
        return []
    rows = _group_metrics(ALL, cases)
    for category in sorted({case["category"] for case in cases}):
        rows.extend(
            _group_metrics(category, [case for case in cases if case["category"] == category])
        )
    return rows
