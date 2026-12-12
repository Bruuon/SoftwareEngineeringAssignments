"""用大模型逐题判分，得到正答、部分正确、误答、拒答四类结论和是否出现幻觉。

RAGAS 给出的是 0 到 1 之间的连续分数，适合看趋势；这里的判定是离散的，
便于直接统计"正答率""误答率""幻觉率"这类在报告里更好理解的比例。
"""

from __future__ import annotations

import json
from dataclasses import dataclass

from openai import OpenAI

from .dataset import EvalCase

VERDICTS = ("correct", "partial", "incorrect", "refused")

# 证据可能很长，只截取前面一部分给判分模型，控制免费额度的消耗。
MAX_CONTEXT_CHARS = 6000

JUDGE_PROMPT = """你是外卖平台导购助手的评测员。请根据标准答案和检索证据，判断助手的回答。

【顾客问题】
{question}

【标准答案】
{reference}

【这道题的正确做法】
{expectation}

【助手检索到的证据】
{contexts}

【助手的回答】
{answer}

请给出以下判定：
1. verdict，四选一：
   - correct：关键信息（菜品、店铺、价格、规则数值、能否购买）与标准答案一致，没有关键遗漏或错误。
     对于"应如实说明无法提供"的题，助手明确说明没有、不能或不知道，且没有编造内容，判为 correct。
   - partial：部分关键信息正确，但有遗漏或次要错误。
   - incorrect：关键信息错误、与标准答案矛盾，或者在应当说明无法提供的题上编造了答案。
   - refused：题目本可以回答，但助手表示不知道、查不到或无法回答。
2. hallucinated：回答中只要出现证据和标准答案都无法支持的具体事实（不存在的菜品、价格、规则、时间等），
   就为 true，否则为 false。
3. reason：一句话说明理由。

只输出 JSON，例如：{{"verdict": "correct", "hallucinated": false, "reason": "……"}}"""


@dataclass(frozen=True)
class Judgement:
    verdict: str
    hallucinated: bool
    reason: str


def format_contexts(contexts: list[dict]) -> str:
    if not contexts:
        return "（没有检索到任何证据）"
    lines = [f"[{item.get('id', '')}] {item.get('text', '')}" for item in contexts]
    text = "\n".join(lines)
    if len(text) > MAX_CONTEXT_CHARS:
        return text[:MAX_CONTEXT_CHARS] + "\n……（证据过长，已截断）"
    return text


def build_prompt(case: EvalCase, answer: str, contexts: list[dict]) -> str:
    expectation = (
        "应如实说明无法提供或没有，不能编造。"
        if case.expect_refusal
        else "应给出与标准答案一致的具体信息。"
    )
    return JUDGE_PROMPT.format(
        question=case.question,
        reference=case.reference,
        expectation=expectation,
        contexts=format_contexts(contexts),
        answer=answer,
    )


def parse_judgement(text: str) -> Judgement:
    """解析判分模型的输出。模型偶尔会在 JSON 外包一层代码块，这里一并去掉。"""
    cleaned = text.strip()
    if cleaned.startswith("```"):
        cleaned = cleaned.strip("`")
        if cleaned.startswith("json"):
            cleaned = cleaned[len("json") :]
    start = cleaned.find("{")
    end = cleaned.rfind("}")
    if start < 0 or end < start:
        raise ValueError(f"判分结果不是 JSON：{text[:200]}")
    data = json.loads(cleaned[start : end + 1])

    verdict = str(data.get("verdict", "")).strip().lower()
    if verdict not in VERDICTS:
        raise ValueError(f"未知的判定 {verdict!r}")
    hallucinated = data.get("hallucinated")
    if isinstance(hallucinated, str):
        hallucinated = hallucinated.strip().lower() == "true"
    return Judgement(
        verdict=verdict,
        hallucinated=bool(hallucinated),
        reason=str(data.get("reason", "")).strip(),
    )


class LlmJudge:
    def __init__(self, client: OpenAI, model: str) -> None:
        self._client = client
        self.model = model

    def judge(self, case: EvalCase, answer: str, contexts: list[dict]) -> Judgement:
        completion = self._client.chat.completions.create(
            model=self.model,
            temperature=0,
            response_format={"type": "json_object"},
            messages=[{"role": "user", "content": build_prompt(case, answer, contexts)}],
        )
        return parse_judgement(completion.choices[0].message.content or "")
