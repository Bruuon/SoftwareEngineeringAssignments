-- 版本指标库：每部署一个版本，压测和导购评测的结果都记在这里。
-- Grafana 以版本为横轴画折线，用来对比每次优化前后的变化。
-- 业务服务不读写这个库，只有基准测试脚本写入、Grafana 读取。

CREATE DATABASE IF NOT EXISTS elm_metrics
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE elm_metrics;

-- 部署过的版本。seq 按部署先后递增，是折线图的横轴顺序。
CREATE TABLE IF NOT EXISTS release_version (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    version VARCHAR(64) NOT NULL COMMENT '版本名，例如 v1-baseline',
    git_commit VARCHAR(40) NOT NULL COMMENT '部署时的提交哈希',
    description VARCHAR(255) NULL COMMENT '这个版本做了什么优化',
    deployed_at DATETIME NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_release_version (version)
) COMMENT = '部署版本';

-- 一次压测。同一版本通常跑多次，版本汇总取中位数那次。
CREATE TABLE IF NOT EXISTS loadtest_run (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    release_id BIGINT NOT NULL,
    testid VARCHAR(64) NOT NULL COMMENT '与 Prometheus 中 k6 指标的 testid 标签一致',
    scenario VARCHAR(32) NOT NULL COMMENT 'mixed 混合 / browse 只读 / order 下单',
    started_at DATETIME(3) NOT NULL,
    finished_at DATETIME(3) NOT NULL,
    slo VARCHAR(128) NOT NULL COMMENT '判定某一级压力是否撑住的标准',
    max_qps DECIMAL(10, 2) NULL COMMENT '满足 SLO 的最高一级的实际请求吞吐',
    max_tps DECIMAL(10, 2) NULL COMMENT '同一级每秒成功下单数',
    p50_ms DECIMAL(10, 2) NULL,
    p95_ms DECIMAL(10, 2) NULL,
    p99_ms DECIMAL(10, 2) NULL,
    error_rate DECIMAL(8, 6) NULL,
    steps_json JSON NOT NULL COMMENT '每一级压力的明细',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_loadtest_testid (testid),
    KEY idx_loadtest_release (release_id, scenario),
    CONSTRAINT fk_loadtest_release FOREIGN KEY (release_id) REFERENCES release_version (id)
) COMMENT = '压测结果';

-- 一次导购评测。
CREATE TABLE IF NOT EXISTS agent_eval_run (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    release_id BIGINT NOT NULL,
    run_key VARCHAR(64) NOT NULL,
    dataset VARCHAR(64) NOT NULL COMMENT '评测集文件名',
    dataset_sha VARCHAR(64) NOT NULL COMMENT '评测集内容哈希，题目变了就不能直接比较',
    case_count INT NOT NULL,
    agent_model VARCHAR(64) NULL,
    judge_model VARCHAR(64) NOT NULL,
    embedding_model VARCHAR(64) NULL,
    top_k INT NOT NULL COMMENT 'Hit@K 和 Recall@K 中的 K',
    started_at DATETIME(3) NOT NULL,
    finished_at DATETIME(3) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_agent_eval_run (run_key),
    KEY idx_agent_eval_release (release_id),
    CONSTRAINT fk_agent_eval_release FOREIGN KEY (release_id) REFERENCES release_version (id)
) COMMENT = '导购评测批次';

-- 评测汇总指标。category 为 all 表示全部题目，其余为题目类别。
-- 新增指标只需写入新的 metric 名，不用改表。
CREATE TABLE IF NOT EXISTS agent_eval_metric (
    run_id BIGINT NOT NULL,
    category VARCHAR(32) NOT NULL,
    metric VARCHAR(48) NOT NULL,
    value DOUBLE NULL,
    sample_count INT NOT NULL COMMENT '参与计算的题目数',
    PRIMARY KEY (run_id, category, metric),
    CONSTRAINT fk_agent_metric_run FOREIGN KEY (run_id) REFERENCES agent_eval_run (id)
) COMMENT = '导购评测汇总指标';

-- 每道题的明细，用来查看某个指标变差的具体原因。
CREATE TABLE IF NOT EXISTS agent_eval_case (
    run_id BIGINT NOT NULL,
    case_id VARCHAR(32) NOT NULL,
    category VARCHAR(32) NOT NULL,
    question TEXT NOT NULL,
    reference TEXT NOT NULL,
    answer TEXT NULL,
    verdict VARCHAR(16) NULL COMMENT 'correct / partial / incorrect / refused / error',
    hallucinated TINYINT NULL,
    hit_at_k DOUBLE NULL,
    recall_at_k DOUBLE NULL,
    reciprocal_rank DOUBLE NULL,
    faithfulness DOUBLE NULL,
    answer_relevancy DOUBLE NULL,
    context_precision DOUBLE NULL,
    context_recall DOUBLE NULL,
    latency_ms INT NULL,
    retrieved_ids JSON NULL,
    judge_reason TEXT NULL,
    error TEXT NULL,
    PRIMARY KEY (run_id, case_id),
    CONSTRAINT fk_agent_case_run FOREIGN KEY (run_id) REFERENCES agent_eval_run (id)
) COMMENT = '导购评测逐题明细';

-- 版本顺序：按部署时间编号，作为折线横轴。
CREATE OR REPLACE VIEW release_sequence AS
SELECT
    id AS release_id,
    ROW_NUMBER() OVER (ORDER BY deployed_at, id) AS seq,
    version,
    git_commit,
    description,
    deployed_at
FROM release_version;

-- 每个版本、每种场景取 max_qps 处于中位数的那次压测，代表这个版本。
-- 取整次压测而不是分别取各列中位数，保证 QPS、延迟、错误率来自同一次运行。
CREATE OR REPLACE VIEW release_loadtest_summary AS
WITH ranked AS (
    SELECT
        run.*,
        ROW_NUMBER() OVER (
            PARTITION BY run.release_id, run.scenario
            ORDER BY run.max_qps, run.id
        ) AS position,
        COUNT(*) OVER (PARTITION BY run.release_id, run.scenario) AS runs
    FROM loadtest_run AS run
)
SELECT
    sequence.seq,
    sequence.version,
    sequence.deployed_at,
    ranked.release_id,
    ranked.scenario,
    ranked.runs,
    ranked.testid,
    ranked.max_qps,
    ranked.max_tps,
    ranked.p50_ms,
    ranked.p95_ms,
    ranked.p99_ms,
    ranked.error_rate,
    ranked.started_at,
    ranked.finished_at
FROM ranked
JOIN release_sequence AS sequence ON sequence.release_id = ranked.release_id
WHERE ranked.position = CEIL(ranked.runs / 2);

-- 每个版本取最近一次评测的汇总指标。
CREATE OR REPLACE VIEW release_agent_eval_summary AS
WITH latest AS (
    SELECT
        run.*,
        ROW_NUMBER() OVER (PARTITION BY run.release_id ORDER BY run.started_at DESC, run.id DESC)
            AS position
    FROM agent_eval_run AS run
)
SELECT
    sequence.seq,
    sequence.version,
    sequence.deployed_at,
    latest.release_id,
    latest.id AS run_id,
    latest.dataset_sha,
    metric.category,
    metric.metric,
    metric.value,
    metric.sample_count
FROM latest
JOIN release_sequence AS sequence ON sequence.release_id = latest.release_id
JOIN agent_eval_metric AS metric ON metric.run_id = latest.id
WHERE latest.position = 1;
