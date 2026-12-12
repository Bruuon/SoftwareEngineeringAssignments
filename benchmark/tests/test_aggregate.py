import pytest
from elm_benchmark.agent_eval.aggregate import percentile, summarize


def metric(rows, category, name):
    matches = [row for row in rows if row["category"] == category and row["metric"] == name]
    assert len(matches) == 1, f"{category}/{name} 应恰好出现一次"
    return matches[0]


CASES = [
    {
        "category": "menu_fuzzy",
        "verdict": "correct",
        "hallucinated": False,
        "hit_at_k": 1.0,
        "faithfulness": 0.9,
        "latency_ms": 1000,
    },
    {
        "category": "menu_fuzzy",
        "verdict": "incorrect",
        "hallucinated": True,
        "hit_at_k": 0.0,
        "faithfulness": None,
        "latency_ms": 3000,
    },
    {"category": "rule", "verdict": "refused", "hallucinated": False, "latency_ms": 2000},
    {"category": "rule", "verdict": "error", "latency_ms": None},
]


def test_rates_use_all_cases_including_system_errors_as_denominator():
    rows = summarize(CASES)

    assert metric(rows, "all", "accuracy")["value"] == 0.25
    assert metric(rows, "all", "wrong_rate")["value"] == 0.25
    assert metric(rows, "all", "refusal_rate")["value"] == 0.25
    assert metric(rows, "all", "failure_rate")["value"] == 0.25
    assert metric(rows, "all", "accuracy")["sample_count"] == 4


def test_hallucination_rate_only_counts_judged_answers():
    row = metric(summarize(CASES), "all", "hallucination_rate")

    assert row["value"] == pytest.approx(1 / 3)
    assert row["sample_count"] == 3


def test_means_skip_missing_values_and_categories_are_split():
    rows = summarize(CASES)

    assert metric(rows, "menu_fuzzy", "hit_at_k")["value"] == 0.5
    assert metric(rows, "all", "faithfulness")["value"] == 0.9
    assert metric(rows, "all", "faithfulness")["sample_count"] == 1
    assert not [row for row in rows if row["category"] == "rule" and row["metric"] == "hit_at_k"]


def test_latency_excludes_failed_calls():
    row = metric(summarize(CASES), "all", "latency_p95_ms")

    assert row["value"] == 3000
    assert row["sample_count"] == 3


def test_percentile_uses_nearest_rank():
    values = list(range(1, 101))

    assert percentile(values, 0.95) == 95
    assert percentile([7], 0.5) == 7
