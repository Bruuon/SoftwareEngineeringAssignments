"""对真实 MySQL 验证写库和版本汇总视图。需要本机已按 benchmark/README.md 启动监控环境，否则跳过。"""

import uuid
from datetime import datetime, timedelta, timezone

import pymysql
import pytest
from elm_benchmark.store import DatabaseSettings, MetricsStore, ReleaseConflictError


@pytest.fixture
def store():
    try:
        store = MetricsStore(DatabaseSettings.from_env())
    except pymysql.err.OperationalError as unavailable:
        pytest.skip(f"版本指标库不可用：{unavailable}")
    created: list[int] = []
    store.created_releases = created
    yield store
    # 只删除本测试创建的版本及其结果。
    with store._connection.cursor() as cursor:
        for release_id in created:
            cursor.execute(
                "DELETE FROM agent_eval_case WHERE run_id IN "
                "(SELECT id FROM agent_eval_run WHERE release_id = %s)",
                (release_id,),
            )
            cursor.execute(
                "DELETE FROM agent_eval_metric WHERE run_id IN "
                "(SELECT id FROM agent_eval_run WHERE release_id = %s)",
                (release_id,),
            )
            cursor.execute("DELETE FROM agent_eval_run WHERE release_id = %s", (release_id,))
            cursor.execute("DELETE FROM loadtest_run WHERE release_id = %s", (release_id,))
            cursor.execute("DELETE FROM release_version WHERE id = %s", (release_id,))
    store._connection.commit()
    store.close()


def new_release(store, deployed_at=None):
    version = f"test-{uuid.uuid4().hex[:8]}"
    release_id = store.ensure_release(
        version,
        "a" * 40,
        "单元测试",
        deployed_at or datetime.now(timezone.utc),
    )
    store.created_releases.append(release_id)
    return version, release_id


def loadtest_summary(qps):
    return {
        "testid": f"test-{uuid.uuid4().hex[:12]}",
        "scenario": "mixed-order20",
        "started_at": "2026-12-08T14:00:00.000Z",
        "finished_at": "2026-12-08T14:05:00.000Z",
        "slo": "p95<=500ms",
        "parameters": {"steps": [10, 20]},
        "steps": [],
        "best": {
            "qps": qps,
            "tps": qps / 10,
            "p50_ms": 10,
            "p95_ms": qps,
            "p99_ms": 99,
            "error_rate": 0,
        },
    }


def query(store, sql, params):
    with store._connection.cursor(pymysql.cursors.DictCursor) as cursor:
        cursor.execute(sql, params)
        return cursor.fetchall()


def test_same_version_is_reused_but_a_different_commit_is_rejected(store):
    version, release_id = new_release(store)

    again = store.ensure_release(version, "a" * 40, None, datetime.now(timezone.utc))

    assert again == release_id
    with pytest.raises(ReleaseConflictError):
        store.ensure_release(version, "b" * 40, None, datetime.now(timezone.utc))


def test_version_summary_uses_the_median_run_as_a_whole(store):
    version, release_id = new_release(store)
    for qps in (10, 30, 20):
        store.record_loadtest(release_id, loadtest_summary(qps))

    rows = query(
        store,
        "SELECT runs, max_qps, p95_ms FROM release_loadtest_summary WHERE version = %s",
        (version,),
    )

    assert len(rows) == 1
    assert rows[0]["runs"] == 3
    assert float(rows[0]["max_qps"]) == 20
    assert float(rows[0]["p95_ms"]) == 20, "延迟应来自同一次运行"


def test_run_without_any_passing_step_is_stored_with_empty_metrics(store):
    version, release_id = new_release(store)
    summary = loadtest_summary(0)
    summary["best"] = None

    store.record_loadtest(release_id, summary)

    rows = query(
        store, "SELECT max_qps FROM release_loadtest_summary WHERE version = %s", (version,)
    )
    assert rows[0]["max_qps"] is None


def test_versions_are_numbered_by_deployment_time(store):
    now = datetime.now(timezone.utc) + timedelta(days=365)
    later_version, _ = new_release(store, now + timedelta(hours=1))
    earlier_version, _ = new_release(store, now)

    rows = query(
        store,
        "SELECT version, seq FROM release_sequence WHERE version IN (%s, %s) ORDER BY seq",
        (later_version, earlier_version),
    )

    assert [row["version"] for row in rows] == [earlier_version, later_version]


def test_agent_summary_reads_the_latest_evaluation_of_each_version(store):
    version, release_id = new_release(store)
    for run_key, accuracy, started in (
        ("old", 0.2, "2026-12-08T10:00:00Z"),
        ("new", 0.6, "2026-12-08T11:00:00Z"),
    ):
        store.record_agent_eval(
            release_id,
            {
                "run_key": f"{version}-{run_key}",
                "dataset": "agent-eval-v1.jsonl",
                "dataset_sha": "0" * 64,
                "case_count": 1,
                "judge_model": "qwen-plus",
                "top_k": 5,
                "started_at": started,
                "finished_at": started,
            },
            [{"category": "all", "metric": "accuracy", "value": accuracy, "sample_count": 1}],
            [
                {
                    "case_id": "fuzzy-01",
                    "category": "menu_fuzzy",
                    "question": "想吃点清淡的",
                    "reference": "番茄鸡蛋面",
                    "answer": "番茄鸡蛋面",
                    "verdict": "correct",
                    "retrieved_ids": ["dish:900003"],
                }
            ],
        )

    rows = query(
        store,
        "SELECT value FROM release_agent_eval_summary WHERE version = %s AND metric = 'accuracy'",
        (version,),
    )

    assert [row["value"] for row in rows] == [0.6]
