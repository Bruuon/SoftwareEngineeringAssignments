"""版本指标库 elm_metrics 的写入。

压测和评测脚本都通过这里把结果写进 MySQL，Grafana 再从同一个库读出来画版本折线。
服务器上的 MySQL 只绑定本机地址，在自己电脑上运行时需要先开 SSH 隧道，见 benchmark/README.md。
"""

from __future__ import annotations

import json
import os
from dataclasses import dataclass
from datetime import datetime
from typing import Any
from zoneinfo import ZoneInfo

import pymysql

# 与 Grafana 数据源和 MySQL 容器的时区一致，DATETIME 列统一存北京时间。
LOCAL_ZONE = ZoneInfo("Asia/Shanghai")


@dataclass(frozen=True)
class DatabaseSettings:
    host: str
    port: int
    user: str
    password: str
    database: str = "elm_metrics"

    @classmethod
    def from_env(cls) -> "DatabaseSettings":
        return cls(
            host=os.environ.get("METRICS_DB_HOST", "127.0.0.1"),
            port=int(os.environ.get("METRICS_DB_PORT", "3307")),
            user=os.environ.get("METRICS_DB_USER", "elm_metrics"),
            password=os.environ.get("METRICS_DB_PASSWORD", "local-metrics"),
        )


def to_local_datetime(value: str | datetime) -> datetime:
    """把 ISO 时间（可带 Z 或时区）转换为不带时区的北京时间，便于写入 DATETIME 列。"""
    if isinstance(value, str):
        value = datetime.fromisoformat(value.replace("Z", "+00:00"))
    if value.tzinfo is None:
        return value
    return value.astimezone(LOCAL_ZONE).replace(tzinfo=None)


class ReleaseConflictError(RuntimeError):
    """同一个版本名已经登记过另一个提交。"""


class MetricsStore:
    def __init__(self, settings: DatabaseSettings) -> None:
        self._connection = pymysql.connect(
            host=settings.host,
            port=settings.port,
            user=settings.user,
            password=settings.password,
            database=settings.database,
            charset="utf8mb4",
            autocommit=False,
        )

    def close(self) -> None:
        self._connection.close()

    def __enter__(self) -> "MetricsStore":
        return self

    def __exit__(self, *exc_info: object) -> None:
        self.close()

    def ensure_release(
        self,
        version: str,
        git_commit: str,
        description: str | None,
        deployed_at: datetime,
    ) -> int:
        """登记版本并返回编号。版本已存在时直接复用，但不允许同名版本对应不同提交。"""
        with self._connection.cursor() as cursor:
            cursor.execute(
                "SELECT id, git_commit FROM release_version WHERE version = %s",
                (version,),
            )
            existing = cursor.fetchone()
            if existing is not None:
                release_id, recorded_commit = existing
                if recorded_commit != git_commit:
                    raise ReleaseConflictError(
                        f"版本 {version} 已登记为提交 {recorded_commit}，"
                        f"与本次的 {git_commit} 不一致，请换一个版本名"
                    )
                return int(release_id)

            cursor.execute(
                """
                INSERT INTO release_version (version, git_commit, description, deployed_at)
                VALUES (%s, %s, %s, %s)
                """,
                (version, git_commit, description, to_local_datetime(deployed_at)),
            )
            release_id = cursor.lastrowid
        self._connection.commit()
        return int(release_id)

    def record_loadtest(self, release_id: int, summary: dict[str, Any]) -> int:
        """写入一次压测的汇总。best 为空表示没有任何一级满足 SLO，对应列留空。"""
        best = summary.get("best") or {}
        with self._connection.cursor() as cursor:
            cursor.execute(
                """
                INSERT INTO loadtest_run (
                    release_id, testid, scenario, started_at, finished_at, slo,
                    max_qps, max_tps, p50_ms, p95_ms, p99_ms, error_rate, steps_json
                ) VALUES (%s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s)
                """,
                (
                    release_id,
                    summary["testid"],
                    summary["scenario"],
                    to_local_datetime(summary["started_at"]),
                    to_local_datetime(summary["finished_at"]),
                    summary["slo"],
                    best.get("qps"),
                    best.get("tps"),
                    best.get("p50_ms"),
                    best.get("p95_ms"),
                    best.get("p99_ms"),
                    best.get("error_rate"),
                    json.dumps(
                        {"parameters": summary["parameters"], "steps": summary["steps"]},
                        ensure_ascii=False,
                    ),
                ),
            )
            run_id = cursor.lastrowid
        self._connection.commit()
        return int(run_id)

    def record_agent_eval(
        self,
        release_id: int,
        run: dict[str, Any],
        metrics: list[dict[str, Any]],
        cases: list[dict[str, Any]],
    ) -> int:
        """在一个事务里写入评测批次、汇总指标和逐题明细。"""
        try:
            with self._connection.cursor() as cursor:
                cursor.execute(
                    """
                    INSERT INTO agent_eval_run (
                        release_id, run_key, dataset, dataset_sha, case_count, agent_model,
                        judge_model, embedding_model, top_k, started_at, finished_at
                    ) VALUES (%s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s)
                    """,
                    (
                        release_id,
                        run["run_key"],
                        run["dataset"],
                        run["dataset_sha"],
                        run["case_count"],
                        run.get("agent_model"),
                        run["judge_model"],
                        run.get("embedding_model"),
                        run["top_k"],
                        to_local_datetime(run["started_at"]),
                        to_local_datetime(run["finished_at"]),
                    ),
                )
                run_id = cursor.lastrowid

                cursor.executemany(
                    """
                    INSERT INTO agent_eval_metric (run_id, category, metric, value, sample_count)
                    VALUES (%s, %s, %s, %s, %s)
                    """,
                    [
                        (
                            run_id,
                            row["category"],
                            row["metric"],
                            row["value"],
                            row["sample_count"],
                        )
                        for row in metrics
                    ],
                )

                cursor.executemany(
                    """
                    INSERT INTO agent_eval_case (
                        run_id, case_id, category, question, reference, answer, verdict,
                        hallucinated, hit_at_k, recall_at_k, reciprocal_rank, faithfulness,
                        answer_relevancy, context_precision, context_recall, latency_ms,
                        retrieved_ids, judge_reason, error
                    ) VALUES (
                        %s, %s, %s, %s, %s, %s, %s, %s, %s, %s,
                        %s, %s, %s, %s, %s, %s, %s, %s, %s
                    )
                    """,
                    [
                        (
                            run_id,
                            case["case_id"],
                            case["category"],
                            case["question"],
                            case["reference"],
                            case.get("answer"),
                            case.get("verdict"),
                            case.get("hallucinated"),
                            case.get("hit_at_k"),
                            case.get("recall_at_k"),
                            case.get("reciprocal_rank"),
                            case.get("faithfulness"),
                            case.get("answer_relevancy"),
                            case.get("context_precision"),
                            case.get("context_recall"),
                            case.get("latency_ms"),
                            json.dumps(case.get("retrieved_ids", []), ensure_ascii=False),
                            case.get("judge_reason"),
                            case.get("error"),
                        )
                        for case in cases
                    ],
                )
            self._connection.commit()
        except Exception:
            self._connection.rollback()
            raise
        return int(run_id)
