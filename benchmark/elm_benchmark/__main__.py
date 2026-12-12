"""命令行入口，供 run-release.sh 调用，也可以单独使用。

python -m elm_benchmark release    --version v1-baseline --commit <hash> --description "..."
python -m elm_benchmark loadtest   --release-id 1 results/xxx.json [...]
python -m elm_benchmark agent-eval --release-id 1 --base-url http://服务器
"""

from __future__ import annotations

import argparse
import json
import os
import sys
from datetime import datetime, timezone
from pathlib import Path

from .store import DatabaseSettings, MetricsStore

BENCHMARK_DIR = Path(__file__).resolve().parent.parent
DEFAULT_DATASET = BENCHMARK_DIR / "datasets" / "agent-eval-v1.jsonl"
DEFAULT_RESULTS = BENCHMARK_DIR / "results"
DASHSCOPE_BASE_URL = "https://dashscope.aliyuncs.com/compatible-mode/v1"


def register_release(args: argparse.Namespace) -> None:
    deployed_at = (
        datetime.fromisoformat(args.deployed_at) if args.deployed_at else datetime.now(timezone.utc)
    )
    with MetricsStore(DatabaseSettings.from_env()) as store:
        release_id = store.ensure_release(args.version, args.commit, args.description, deployed_at)
    # 只输出编号，方便脚本用 $(...) 接收。
    print(release_id)


def record_loadtests(args: argparse.Namespace) -> None:
    with MetricsStore(DatabaseSettings.from_env()) as store:
        for path in args.summaries:
            summary = json.loads(Path(path).read_text(encoding="utf-8"))
            run_id = store.record_loadtest(args.release_id, summary)
            best = summary.get("best") or {}
            print(
                f"已记录压测 {summary['testid']}（编号 {run_id}）："
                f"QPS {best.get('qps', '无')}，TPS {best.get('tps', '无')}，"
                f"P95 {best.get('p95_ms', '无')} ms"
            )


def run_agent_eval(args: argparse.Namespace) -> None:
    # 评测依赖较重，只在这个子命令里导入。
    from openai import OpenAI

    from .agent_eval.client import AgentClient
    from .agent_eval.dataset import load_dataset
    from .agent_eval.judge import LlmJudge
    from .agent_eval.ragas_scoring import ModelSettings, RagasScorer
    from .agent_eval.runner import EvalOptions, run_evaluation

    api_key = os.environ.get("DASHSCOPE_API_KEY", "").strip()
    if not api_key:
        sys.exit("请先设置环境变量 DASHSCOPE_API_KEY，判分和 RAGAS 都要调用百炼模型")

    dataset = load_dataset(Path(args.dataset))
    judge = LlmJudge(OpenAI(base_url=DASHSCOPE_BASE_URL, api_key=api_key), args.judge_model)
    scorer = None
    if not args.skip_ragas:
        scorer = RagasScorer(
            ModelSettings(
                base_url=DASHSCOPE_BASE_URL,
                api_key=api_key,
                judge_model=args.judge_model,
                embedding_model=args.embedding_model,
            )
        )

    outcome = run_evaluation(
        client=AgentClient(args.base_url),
        judge=judge,
        scorer=scorer,
        dataset=dataset,
        options=EvalOptions(phone=args.phone, password=args.password, top_k=args.top_k),
        embedding_model=args.embedding_model,
    )

    args.results_dir.mkdir(parents=True, exist_ok=True)
    report = args.results_dir / f"agent-eval-{outcome.run['run_key']}.json"
    report.write_text(
        json.dumps(
            {"run": outcome.run, "metrics": outcome.metrics, "cases": outcome.cases},
            ensure_ascii=False,
            indent=2,
            default=str,
        ),
        encoding="utf-8",
    )
    print(f"评测明细已写入 {report}")

    overall = {row["metric"]: row["value"] for row in outcome.metrics if row["category"] == "all"}
    for metric in (
        "accuracy",
        "wrong_rate",
        "refusal_rate",
        "hallucination_rate",
        "hit_at_k",
        "faithfulness",
        "answer_relevancy",
    ):
        if metric in overall:
            print(f"  {metric}: {overall[metric]:.3f}")

    if args.release_id is not None:
        with MetricsStore(DatabaseSettings.from_env()) as store:
            run_id = store.record_agent_eval(
                args.release_id, outcome.run, outcome.metrics, outcome.cases
            )
        print(f"已写入版本指标库，评测编号 {run_id}")


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(prog="elm_benchmark", description="版本基准测试工具")
    commands = parser.add_subparsers(dest="command", required=True)

    release = commands.add_parser("release", help="登记部署版本，输出版本编号")
    release.add_argument("--version", required=True)
    release.add_argument("--commit", required=True)
    release.add_argument("--description")
    release.add_argument("--deployed-at", help="ISO 时间，默认当前时间")
    release.set_defaults(handler=register_release)

    loadtest = commands.add_parser("loadtest", help="把 k6 压测汇总写入版本指标库")
    loadtest.add_argument("--release-id", type=int, required=True)
    loadtest.add_argument("summaries", nargs="+", help="k6 输出的汇总 JSON 文件")
    loadtest.set_defaults(handler=record_loadtests)

    agent_eval = commands.add_parser("agent-eval", help="运行导购评测")
    agent_eval.add_argument(
        "--release-id",
        type=int,
        help="写入哪个版本；不填只生成本地报告，不写数据库",
    )
    agent_eval.add_argument(
        "--base-url", default=os.environ.get("BASE_URL", "http://localhost:8080")
    )
    agent_eval.add_argument("--dataset", default=str(DEFAULT_DATASET))
    agent_eval.add_argument("--results-dir", type=Path, default=DEFAULT_RESULTS)
    agent_eval.add_argument("--phone", default=os.environ.get("AGENT_EVAL_PHONE", "13900000001"))
    agent_eval.add_argument("--password", default=os.environ.get("AGENT_EVAL_PASSWORD", "123456"))
    agent_eval.add_argument("--top-k", type=int, default=5)
    agent_eval.add_argument("--judge-model", default=os.environ.get("JUDGE_MODEL", "qwen-plus"))
    agent_eval.add_argument(
        "--embedding-model",
        default=os.environ.get("EMBEDDING_MODEL", "text-embedding-v4"),
    )
    agent_eval.add_argument("--skip-ragas", action="store_true", help="只做判分和检索指标")
    agent_eval.set_defaults(handler=run_agent_eval)
    return parser


def main() -> None:
    args = build_parser().parse_args()
    args.handler(args)


if __name__ == "__main__":
    main()
