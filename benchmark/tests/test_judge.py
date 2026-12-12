import pytest
from elm_benchmark.agent_eval.dataset import EvalCase
from elm_benchmark.agent_eval.judge import build_prompt, format_contexts, parse_judgement


def test_parses_plain_json():
    judgement = parse_judgement('{"verdict": "correct", "hallucinated": false, "reason": "一致"}')

    assert judgement.verdict == "correct"
    assert judgement.hallucinated is False
    assert judgement.reason == "一致"


def test_parses_json_wrapped_in_code_fence_and_string_boolean():
    text = '```json\n{"verdict": "Incorrect", "hallucinated": "true", "reason": "编造价格"}\n```'

    judgement = parse_judgement(text)

    assert judgement.verdict == "incorrect"
    assert judgement.hallucinated is True


@pytest.mark.parametrize("text", ["没有判定", '{"verdict": "maybe"}'])
def test_rejects_unusable_output(text):
    with pytest.raises(ValueError):
        parse_judgement(text)


def test_prompt_tells_judge_when_refusal_is_the_right_answer():
    case = EvalCase(
        id="refuse-01",
        category="unanswerable",
        question="有寿司吗？",
        reference="没有寿司",
        expect_refusal=True,
    )

    prompt = build_prompt(case, "没有", [])

    assert "应如实说明无法提供" in prompt
    assert "没有检索到任何证据" in prompt


def test_long_contexts_are_truncated():
    contexts = [{"id": f"dish:{index}", "text": "很长的描述" * 200} for index in range(20)]

    assert format_contexts(contexts).endswith("（证据过长，已截断）")
