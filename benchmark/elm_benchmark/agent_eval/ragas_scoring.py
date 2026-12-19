"""RAGAS 打分：忠实度、答案相关性、上下文精确率、上下文召回率。

    faithfulness       回答中的陈述有多少能被检索证据支持，越低说明越容易编造
    answer_relevancy   回答是否切题
    context_precision  检索到的证据里有用的是否排在前面（对照标准答案）
    context_recall     标准答案需要的信息有多少被检索到了

没有检索到任何证据的题目只计算答案相关性，其余三项需要证据，记为空值，不按 0 分处理。
"""

from __future__ import annotations

import math
import os
from dataclasses import dataclass

from langchain_openai import ChatOpenAI, OpenAIEmbeddings
from ragas import EvaluationDataset, RunConfig, evaluate
from ragas.dataset_schema import SingleTurnSample
from ragas.embeddings import LangchainEmbeddingsWrapper
from ragas.llms import LangchainLLMWrapper
from ragas.metrics import (
    Faithfulness,
    LLMContextPrecisionWithReference,
    LLMContextRecall,
    ResponseRelevancy,
)

# RAGAS 输出列名 → 本项目统一使用的指标名
COLUMN_TO_METRIC = {
    "faithfulness": "faithfulness",
    "answer_relevancy": "answer_relevancy",
    "llm_context_precision_with_reference": "context_precision",
    "context_recall": "context_recall",
}


@dataclass(frozen=True)
class RagasInput:
    case_id: str
    question: str
    answer: str
    contexts: list[str]
    reference: str


@dataclass(frozen=True)
class ModelSettings:
    base_url: str
    api_key: str
    judge_model: str
    embedding_model: str


class RagasScorer:
    def __init__(self, settings: ModelSettings) -> None:
        self._llm = LangchainLLMWrapper(
            ChatOpenAI(
                model=settings.judge_model,
                base_url=settings.base_url,
                api_key=settings.api_key,
                temperature=0,
                timeout=45,
                max_retries=2,
            )
        )
        # 百炼的向量接口只接受文本，关闭按 token 切分长度的检查。
        self._embeddings = LangchainEmbeddingsWrapper(
            OpenAIEmbeddings(
                model=settings.embedding_model,
                base_url=settings.base_url,
                api_key=settings.api_key,
                check_embedding_ctx_length=False,
                timeout=45,
                max_retries=2,
            )
        )
        max_workers = max(1, int(os.environ.get("RAGAS_MAX_WORKERS", "8")))
        self._run_config = RunConfig(max_workers=max_workers, timeout=90, max_retries=2)

    def score(self, inputs: list[RagasInput]) -> dict[str, dict[str, float | None]]:
        with_contexts = [item for item in inputs if item.contexts]
        without_contexts = [item for item in inputs if not item.contexts]

        scores: dict[str, dict[str, float | None]] = {
            item.case_id: {name: None for name in COLUMN_TO_METRIC.values()} for item in inputs
        }
        if with_contexts:
            self._merge(
                scores,
                with_contexts,
                [
                    Faithfulness(),
                    ResponseRelevancy(strictness=1),
                    LLMContextPrecisionWithReference(),
                    LLMContextRecall(),
                ],
            )
        if without_contexts:
            self._merge(scores, without_contexts, [ResponseRelevancy(strictness=1)])
        return scores

    def _merge(self, scores, items: list[RagasInput], metrics: list) -> None:
        dataset = EvaluationDataset(
            samples=[
                SingleTurnSample(
                    user_input=item.question,
                    response=item.answer,
                    retrieved_contexts=item.contexts or None,
                    reference=item.reference,
                )
                for item in items
            ]
        )
        result = evaluate(
            dataset,
            metrics=metrics,
            llm=self._llm,
            embeddings=self._embeddings,
            run_config=self._run_config,
            show_progress=False,
        )
        frame = result.to_pandas()
        for position, item in enumerate(items):
            for column, metric in COLUMN_TO_METRIC.items():
                if column in frame.columns:
                    scores[item.case_id][metric] = _finite(frame.iloc[position][column])


def _finite(value) -> float | None:
    """RAGAS 在单题打分失败时返回 NaN，统一转换为空值，汇总时跳过。"""
    if value is None:
        return None
    number = float(value)
    return None if math.isnan(number) else number
