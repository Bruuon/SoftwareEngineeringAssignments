"""导购评测流程：逐题提问 → 计算检索指标 → 大模型判分 → RAGAS 打分 → 汇总。"""

from __future__ import annotations

import time
from dataclasses import dataclass
from datetime import datetime, timezone
from typing import Any, Protocol

from .aggregate import summarize
from .client import AgentCallError, AgentClient
from .dataset import Dataset, EvalCase
from .judge import Judgement
from .ragas_scoring import RagasInput
from .retrieval import hit_at_k, ranked_ids, recall_at_k, reciprocal_rank


class Judge(Protocol):
    model: str

    def judge(self, case: EvalCase, answer: str, contexts: list[dict]) -> Judgement: ...


class Scorer(Protocol):
    def score(self, inputs: list[RagasInput]) -> dict[str, dict[str, float | None]]: ...


@dataclass(frozen=True)
class EvalOptions:
    phone: str
    password: str
    top_k: int = 5
    # 每道题之间停顿一下，避免触发免费额度的限流。
    pause_seconds: float = 1.0
    judge_attempts: int = 3


@dataclass
class EvalOutcome:
    run: dict[str, Any]
    cases: list[dict[str, Any]]
    metrics: list[dict[str, Any]]


def _now() -> datetime:
    return datetime.now(timezone.utc)


def _judge_with_retry(
    judge: Judge, case: EvalCase, answer: str, contexts: list[dict], attempts: int
):
    last_error: Exception | None = None
    for attempt in range(attempts):
        try:
            return judge.judge(case, answer, contexts)
        except Exception as failure:  # 判分模型偶发超时或输出格式错误，重试后仍失败再中止
            last_error = failure
            time.sleep(2**attempt)
    raise RuntimeError(f"题目 {case.id} 判分失败：{last_error}") from last_error


def evaluate_case(
    client: AgentClient,
    judge: Judge,
    case: EvalCase,
    run_key: str,
    options: EvalOptions,
) -> tuple[dict[str, Any], list[str]]:
    """回答并判定一道题。返回逐题结果和检索到的证据文本（供 RAGAS 使用）。"""
    result: dict[str, Any] = {
        "case_id": case.id,
        "category": case.category,
        "question": case.question,
        "reference": case.reference,
    }
    session_id = f"eval-{run_key}-{case.id}"
    try:
        reply = client.ask(session_id, case.question, case.current_shop_id)
    except AgentCallError as failure:
        result.update(verdict="error", error=str(failure), retrieved_ids=[])
        return result, []
    finally:
        try:
            client.clear(session_id)
        except AgentCallError:
            pass

    ranking = ranked_ids(reply.contexts)
    result.update(answer=reply.answer, latency_ms=reply.latency_ms, retrieved_ids=ranking)
    if case.relevant_ids:
        result.update(
            hit_at_k=hit_at_k(ranking, case.relevant_ids, options.top_k),
            recall_at_k=recall_at_k(ranking, case.relevant_ids, options.top_k),
            reciprocal_rank=reciprocal_rank(ranking, case.relevant_ids),
        )

    judgement = _judge_with_retry(judge, case, reply.answer, reply.contexts, options.judge_attempts)
    result.update(
        verdict=judgement.verdict,
        hallucinated=judgement.hallucinated,
        judge_reason=judgement.reason,
    )
    context_texts = [str(item.get("text", "")) for item in reply.contexts if item.get("text")]
    return result, context_texts


def run_evaluation(
    client: AgentClient,
    judge: Judge,
    scorer: Scorer | None,
    dataset: Dataset,
    options: EvalOptions,
    embedding_model: str | None,
    log=print,
) -> EvalOutcome:
    started_at = _now()
    run_key = started_at.strftime("%Y%m%d%H%M%S")

    client.login(options.phone, options.password)
    status = client.status()
    if not status.get("configured"):
        raise RuntimeError("导购助手尚未配置 DASHSCOPE_API_KEY，评测没有意义，请先在服务端配置")

    cases: list[dict[str, Any]] = []
    ragas_inputs: list[RagasInput] = []
    for index, case in enumerate(dataset.cases, start=1):
        result, context_texts = evaluate_case(client, judge, case, run_key, options)
        cases.append(result)
        log(
            f"[{index}/{len(dataset.cases)}] {case.id} {result['verdict']}"
            f" 检索 {len(result.get('retrieved_ids', []))} 条"
        )
        if result["verdict"] != "error":
            ragas_inputs.append(
                RagasInput(
                    case_id=case.id,
                    question=case.question,
                    answer=result["answer"],
                    contexts=context_texts,
                    reference=case.reference,
                )
            )
        time.sleep(options.pause_seconds)

    if scorer is not None and ragas_inputs:
        log(f"RAGAS 打分 {len(ragas_inputs)} 题")
        scores = scorer.score(ragas_inputs)
        for result in cases:
            result.update(scores.get(result["case_id"], {}))

    run = {
        "run_key": run_key,
        "dataset": dataset.name,
        "dataset_sha": dataset.sha256,
        "case_count": len(dataset.cases),
        "agent_model": status.get("model"),
        "judge_model": judge.model,
        "embedding_model": embedding_model if scorer is not None else None,
        "top_k": options.top_k,
        "started_at": started_at,
        "finished_at": _now(),
    }
    return EvalOutcome(run=run, cases=cases, metrics=summarize(cases))
