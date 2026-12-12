#!/usr/bin/env bash
# 对已部署的版本跑一轮完整基准测试，结果写入版本指标库，Grafana 的版本折线随之多一个点。
#
# 用法：
#   benchmark/run-release.sh <版本名> "<这个版本做了什么>"
#
# 常用环境变量（完整说明见 benchmark/README.md）：
#   BASE_URL              本机访问系统的地址，评测脚本用，默认 http://localhost:8080
#   K6_BASE_URL           k6 容器访问系统的地址，默认与 BASE_URL 相同
#   K6_NETWORK            k6 容器加入的 Docker 网络，本机验证时填 Compose 网络名
#   PROMETHEUS_RW_URL     k6 推送压测端指标的地址
#   RUNS                  压测重复次数，版本汇总取中位数那次，默认 3
#   DEPLOY_CMD            可选，先执行这条部署命令再测试
#   SKIP_AGENT_EVAL=1     跳过导购评测（例如没有配置百炼密钥时）
#   METRICS_DB_*          版本指标库连接参数，见 elm_benchmark/store.py

set -euo pipefail

if [ $# -lt 2 ]; then
    echo "用法：$0 <版本名> \"<这个版本做了什么>\"" >&2
    exit 1
fi

VERSION="$1"
DESCRIPTION="$2"

BENCHMARK_DIR="$(cd "$(dirname "$0")" && pwd)"
REPO_DIR="$(dirname "$BENCHMARK_DIR")"
RESULTS_DIR="$BENCHMARK_DIR/results"

BASE_URL="${BASE_URL:-http://localhost:8080}"
K6_BASE_URL="${K6_BASE_URL:-$BASE_URL}"
PROMETHEUS_RW_URL="${PROMETHEUS_RW_URL:-http://host.docker.internal:9090/api/v1/write}"
RUNS="${RUNS:-3}"
COOLDOWN_SECONDS="${COOLDOWN_SECONDS:-30}"
K6_IMAGE="${K6_IMAGE:-grafana/k6:1.3.0}"

if [ -x "$BENCHMARK_DIR/.venv/bin/python" ]; then
    PYTHON="$BENCHMARK_DIR/.venv/bin/python"
else
    PYTHON="python3"
fi

benchmark() {
    (cd "$BENCHMARK_DIR" && "$PYTHON" -m elm_benchmark "$@")
}

# 等待系统通过对外入口可访问：未登录访问店铺列表返回 401 说明 nginx、网关都已就绪。
wait_until_ready() {
    local deadline=$((SECONDS + 300))
    local status
    while [ $SECONDS -lt $deadline ]; do
        status=$(curl -s -o /dev/null -w '%{http_code}' "$BASE_URL/api/v1/shops" || true)
        if [ "$status" = "401" ] || [ "$status" = "200" ]; then
            return 0
        fi
        sleep 5
    done
    echo "系统在 5 分钟内没有就绪：$BASE_URL/api/v1/shops 返回 $status" >&2
    exit 1
}

run_k6() {
    local testid="$1"
    local result_file="$2"
    local network_args=()
    if [ -n "${K6_NETWORK:-}" ]; then
        network_args=(--network "$K6_NETWORK")
    else
        # Linux 上的 Docker 默认没有 host.docker.internal，手动指向宿主机。
        network_args=(--add-host host.docker.internal:host-gateway)
    fi

    docker run --rm "${network_args[@]}" \
        -u "$(id -u):$(id -g)" \
        -v "$BENCHMARK_DIR/k6:/scripts:ro" \
        -v "$RESULTS_DIR:/results" \
        -e BASE_URL="$K6_BASE_URL" \
        -e TESTID="$testid" \
        -e RESULT_FILE="/results/$(basename "$result_file")" \
        -e STEPS="${STEPS:-}" \
        -e STEP_SECONDS="${STEP_SECONDS:-}" \
        -e USER_COUNT="${USER_COUNT:-}" \
        -e K6_PROMETHEUS_RW_SERVER_URL="$PROMETHEUS_RW_URL" \
        -e K6_PROMETHEUS_RW_TREND_STATS="p(95),p(99),avg" \
        "$K6_IMAGE" run --quiet \
        -o experimental-prometheus-rw \
        --tag testid="$testid" \
        --tag release="$VERSION" \
        /scripts/release-benchmark.js
}

mkdir -p "$RESULTS_DIR"
COMMIT="$(git -C "$REPO_DIR" rev-parse HEAD)"
if [ -n "$(git -C "$REPO_DIR" status --porcelain)" ]; then
    echo "提醒：工作区有未提交的改动，版本 $VERSION 仍按提交 ${COMMIT:0:8} 登记。" >&2
fi

if [ -n "${DEPLOY_CMD:-}" ]; then
    echo "==> 部署：$DEPLOY_CMD"
    bash -c "$DEPLOY_CMD"
fi

echo "==> 等待系统就绪：$BASE_URL"
wait_until_ready

RELEASE_ID="$(benchmark release \
    --version "$VERSION" \
    --commit "$COMMIT" \
    --description "$DESCRIPTION")"
echo "==> 版本 $VERSION 登记编号 $RELEASE_ID"

summaries=()
for run in $(seq 1 "$RUNS"); do
    testid="${VERSION}-run${run}-$(date +%Y%m%d%H%M%S)"
    result_file="$RESULTS_DIR/${testid}.json"
    echo "==> 第 $run/$RUNS 次压测：$testid"
    run_k6 "$testid" "$result_file"
    summaries+=("$result_file")
    if [ "$run" -lt "$RUNS" ]; then
        # 让上一轮的连接、GC 和数据库缓冲平稳下来，减少相邻两次之间的干扰。
        sleep "$COOLDOWN_SECONDS"
    fi
done
benchmark loadtest --release-id "$RELEASE_ID" "${summaries[@]}"

if [ "${SKIP_AGENT_EVAL:-0}" = "1" ]; then
    echo "==> 已按 SKIP_AGENT_EVAL=1 跳过导购评测"
else
    echo "==> 导购评测"
    benchmark agent-eval --release-id "$RELEASE_ID" --base-url "$BASE_URL"
fi

echo "==> 完成。在 Grafana 的“版本指标趋势”面板查看 ${VERSION}。"
