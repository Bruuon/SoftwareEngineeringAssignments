# 指标量化：版本基准测试

每部署一个版本，就用同一套压测和同一套评测题跑一轮，结果写入 MySQL 的 `elm_metrics` 库。Grafana 的“版本指标趋势”面板以版本为横轴画折线，后续每次高并发优化和导购（RAG）优化都和这条线比较：QPS、TPS、正答率、Hit@5 等应上升，延迟、误答率、幻觉率应下降。

Prometheus 在这里的作用是**留存每次压测期间的服务端指标**。某个版本的折线掉下来时，从版本面板点进那次压测，查看是哪个服务、哪类资源先到了瓶颈。

## 组成

| 位置 | 作用 |
| --- | --- |
| `docker-compose.monitoring.yml` | Prometheus、Grafana、node-exporter、mysqld-exporter、rocketmq-exporter，叠加在主 Compose 上启动 |
| `deploy/monitoring/` | Prometheus 抓取配置、Grafana 数据源和三个面板（面板由 `grafana/build_dashboards.py` 生成） |
| `deploy/mysql/init/06-metrics.sql`、`07-metrics-users.sh` | 版本指标库的表、汇总视图和三个账号 |
| `benchmark/k6/release-benchmark.js` | 阶梯加压的压测脚本 |
| `benchmark/datasets/agent-eval-v1.jsonl` | 导购评测题集，30 题 |
| `benchmark/elm_benchmark/` | 结果入库、导购评测（判分、检索指标、RAGAS） |
| `benchmark/run-release.sh` | 一条命令跑完一个版本：登记版本 → 多次压测 → 导购评测 → 写库 |

## 指标定义

### 高并发

压测按固定阶梯逐级加压（默认每秒 10、20、40、80、120、160 个顾客动作，每级 30 秒）。每个动作 80% 概率是浏览店铺菜单（4 个请求），20% 概率是加购、下单、取消订单（3 个请求，取消会回补库存）。

| 指标 | 含义 |
| --- | --- |
| 最高可承受 QPS | 满足 SLO 的级别中，每秒完成的请求数最高的一级 |
| TPS | 同一级每秒成功创建的订单数 |
| P50 / P95 / P99 | 同一级的请求延迟 |
| 错误率 | 同一级非 2xx 响应的占比 |
| SLO | P95 ≤ 500ms、错误率 ≤ 1%、实际发起的动作不少于计划的 95%（否则说明服务已经跟不上，请求在压测端排队） |

每个版本默认压测 3 次，版本汇总取 QPS 处于中位数的那一次（整次取用，保证 QPS 和延迟来自同一次运行），降低网络抖动的影响。

压测期间 Prometheus 同时采集服务端指标，“高并发压测详情”面板中可以看到：各路由 QPS、各服务 P95、错误响应、最慢接口、RocketMQ 消费积压、数据库连接池等待、Tomcat 忙碌线程、JVM、MySQL 语句速率和行锁、主机 CPU 与内存。

### 导购助手

评测脚本用演示顾客账号通过对外入口逐题提问，请求中带 `includeContexts: true`，导购服务会在响应中附带本次工具检索到的证据（编号和文本）。

| 指标 | 含义 |
| --- | --- |
| 正答率 / 部分正确率 / 误答率 / 拒答率 | 大模型对照标准答案逐题判定，分母是全部题目（接口报错的题也算在内） |
| 幻觉率 | 回答中出现证据和标准答案都无法支持的具体事实的比例 |
| Hit@5 / Recall@5 / MRR | 只看检索出的证据编号是否包含题目标注的菜品，衡量“找得对不对” |
| 忠实度、答案相关性、上下文精确率、上下文召回率 | RAGAS 打分，0 到 1 |
| 回答延迟 P50 / P95 | 从提问到拿到完整回答的耗时 |

题目分四类：模糊找菜、带条件找菜、平台规则、应如实说明。题集内容变化后哈希会变，面板按题集哈希筛选，不同题集的结果不放在同一条折线上。

导购服务同时向 Prometheus 上报在线运行指标：回复耗时和失败数、大模型调用耗时和 token、各工具调用次数和失败数、检索类工具返回的证据条数和空检索次数。

## 在服务器上部署

1. 复制 `.env.example` 为 `.env`，替换所有密码，并填入 `DASHSCOPE_API_KEY`。
2. 与业务一起启动监控：

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.monitoring.yml up -d --build
   ```

3. 浏览器打开 `http://服务器地址:3000`，用 `.env` 中的 Grafana 账号登录。首页就是“版本指标趋势”。

只有 Grafana 端口对外开放。Prometheus 和 MySQL 只绑定服务器本机地址，压测和评测脚本从自己电脑通过 SSH 隧道写入：

```bash
ssh -N -L 9090:127.0.0.1:9090 -L 3307:127.0.0.1:3307 用户@服务器地址
```

数据卷在加入监控之前就已经初始化过时，MySQL 不会再执行初始化脚本，需要在 MySQL 容器中补建指标库和账号：

```bash
docker compose exec mysql sh -c 'MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysql -uroot < /docker-entrypoint-initdb.d/06-metrics.sql'
docker compose exec mysql bash /docker-entrypoint-initdb.d/07-metrics-users.sh
```

## 跑一个版本

压测从自己电脑发起，不和被测服务抢 CPU。需要 Docker（用于运行 k6）和 Python 3.12。

```bash
cd benchmark
python3.12 -m venv .venv
.venv/bin/pip install -r requirements.txt
cd ..

# 保持上面的 SSH 隧道开着
export BASE_URL=http://服务器地址:8080
export METRICS_DB_PASSWORD=与服务器 .env 一致
export DASHSCOPE_API_KEY=判分用的百炼密钥
benchmark/run-release.sh v1-baseline "12 月 9 日基线：微服务、钱包、导购助手"
```

版本名和提交一一对应：同一个版本名再次运行会追加压测记录；用同一个版本名登记另一个提交会被拒绝。

常用环境变量：

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `RUNS` | 3 | 每个版本压测次数 |
| `STEPS` | `10,20,40,80,120,160` | 每级每秒的顾客动作数。最高一级仍然全部通过时，应加大这里的数值，否则测不出上限 |
| `STEP_SECONDS` | 30 | 每级持续秒数 |
| `USER_COUNT` | 100 | 压测账号数，首次运行时自动注册 |
| `SKIP_AGENT_EVAL` | 0 | 设为 1 跳过导购评测 |
| `DEPLOY_CMD` | 空 | 先执行这条命令部署，再开始测试 |
| `PROMETHEUS_RW_URL` | `http://host.docker.internal:9090/api/v1/write` | k6 推送压测端指标的地址（经 SSH 隧道） |

**同一阶段的所有版本必须使用相同的压测参数**，否则折线没有可比性。确定基线参数后不要再改；确实需要调整时，新开一个版本序列并在说明中写明。

单独运行某一部分：

```bash
cd benchmark
.venv/bin/python -m elm_benchmark agent-eval --base-url http://服务器地址:8080   # 只生成本地报告，不写库
.venv/bin/python -m elm_benchmark agent-eval --release-id 1 --skip-ragas         # 只判分和计算检索指标
.venv/bin/python -m pytest                                                          # 评测逻辑与写库测试
```

## 本机验证

```bash
WEB_PORT=8090 docker compose -p elm-metrics-dev \
    -f docker-compose.yml -f docker-compose.monitoring.yml up -d --build

BASE_URL=http://localhost:8090 \
K6_BASE_URL=http://web \
K6_NETWORK=elm-metrics-dev_default \
PROMETHEUS_RW_URL=http://prometheus:9090/api/v1/write \
RUNS=1 STEPS=10,20,40 STEP_SECONDS=15 USER_COUNT=40 SKIP_AGENT_EVAL=1 \
benchmark/run-release.sh local-test-1 "本机验证"
```

本机的 MySQL 映射在 `127.0.0.1:3307`，Grafana 在 `http://localhost:3000`。

## 给导购（RAG）优化的约定

评测通过证据编号计算 Hit@K，新的检索工具需要：

1. 实现 `AgentTool.retrieval()` 并返回 `true`，这样空检索率和证据条数会进入在线指标。
2. 在 `ToolExecutionResult` 中按排名顺序返回 `RetrievedContext`。菜品沿用 `dish:<菜品编号>`、`setmeal:<套餐编号>`；知识库切块使用稳定的编号，例如 `rule:<文档名>#<序号>`，同一段内容在重新切分前编号不变。
3. 知识库建好后，可以给平台规则题补上 `relevant_ids`。修改题集会产生新的哈希，修改后需要在当前版本上重新跑一次评测作为新的起点。

## 修改面板

面板 JSON 由脚本生成，Grafana 中的修改不会保存。修改 `deploy/monitoring/grafana/build_dashboards.py` 后重新生成并重启 Grafana：

```bash
python3 deploy/monitoring/grafana/build_dashboards.py
docker compose -f docker-compose.yml -f docker-compose.monitoring.yml restart grafana
```
