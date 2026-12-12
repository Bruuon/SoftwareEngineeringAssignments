import pytest
from elm_benchmark.agent_eval.retrieval import (
    hit_at_k,
    ranked_ids,
    recall_at_k,
    reciprocal_rank,
)


def test_ranking_keeps_first_occurrence_and_skips_whole_tool_results():
    contexts = [
        {"id": "dish:3"},
        {"id": "tool:inspect_current_cart"},
        {"id": "dish:1"},
        {"id": "dish:3"},
        {"id": "setmeal:9"},
    ]

    assert ranked_ids(contexts) == ["dish:3", "dish:1", "setmeal:9"]


def test_hit_at_k_only_looks_at_top_k():
    ranking = ["dish:1", "dish:2", "dish:3"]

    assert hit_at_k(ranking, ["dish:3"], k=3) == 1.0
    assert hit_at_k(ranking, ["dish:3"], k=2) == 0.0


def test_recall_at_k_counts_each_relevant_item_once():
    ranking = ["dish:1", "dish:2", "dish:9"]

    assert recall_at_k(ranking, ["dish:1", "dish:9", "dish:7", "dish:1"], k=3) == pytest.approx(
        2 / 3
    )


def test_recall_requires_labelled_items():
    with pytest.raises(ValueError):
        recall_at_k(["dish:1"], [], k=5)


def test_reciprocal_rank_uses_first_relevant_position():
    assert reciprocal_rank(["dish:5", "dish:2", "dish:1"], ["dish:1", "dish:2"]) == 0.5
    assert reciprocal_rank(["dish:5"], ["dish:1"]) == 0.0
