"""检索指标：Hit@K、Recall@K、倒数排名。

只看导购工具真正检索出来的证据编号（例如 dish:900001、setmeal:900004），
不看最终回答里提到了什么，所以衡量的是"找得对不对"，与"答得对不对"分开。
"""

from __future__ import annotations

from collections.abc import Iterable, Sequence

# 非检索类工具把整份结果当作一条证据，编号形如 tool:inspect_current_cart，不参与排名。
WHOLE_RESULT_PREFIX = "tool:"


def ranked_ids(contexts: Iterable[dict]) -> list[str]:
    """按出现顺序去重，得到检索结果的排名列表。"""
    seen: set[str] = set()
    ranking: list[str] = []
    for context in contexts:
        context_id = str(context.get("id", ""))
        if not context_id or context_id.startswith(WHOLE_RESULT_PREFIX):
            continue
        if context_id in seen:
            continue
        seen.add(context_id)
        ranking.append(context_id)
    return ranking


def hit_at_k(ranking: Sequence[str], relevant: Sequence[str], k: int) -> float:
    """前 K 条里至少有一条相关证据记为 1，否则为 0。"""
    top = set(ranking[:k])
    return 1.0 if any(item in top for item in relevant) else 0.0


def recall_at_k(ranking: Sequence[str], relevant: Sequence[str], k: int) -> float:
    """前 K 条覆盖了多少比例的相关证据。"""
    if not relevant:
        raise ValueError("没有标注相关证据的题目不计算召回率")
    top = set(ranking[:k])
    found = sum(1 for item in set(relevant) if item in top)
    return found / len(set(relevant))


def reciprocal_rank(ranking: Sequence[str], relevant: Sequence[str]) -> float:
    """第一条相关证据排在第 n 位时得 1/n，没有检索到为 0。多题取平均即 MRR。"""
    wanted = set(relevant)
    for position, item in enumerate(ranking, start=1):
        if item in wanted:
            return 1.0 / position
    return 0.0
