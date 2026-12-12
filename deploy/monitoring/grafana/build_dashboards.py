"""生成 Grafana 面板 JSON。

面板直接手写 JSON 很长且难以审阅，这里用函数描述"放什么图、查什么、用什么单位"，
运行后写出 dashboards/*.json，Grafana 启动时自动加载。修改面板请改本文件后重新生成：

    python3 deploy/monitoring/grafana/build_dashboards.py

三个面板：
    版本指标趋势     以版本为横轴，对比每次优化前后的高并发与导购指标（数据来自 MySQL elm_metrics）
    高并发压测详情   某次压测期间服务端和压测端的运行指标，用来找出瓶颈（数据来自 Prometheus）
    导购运行与评测   导购助手的在线运行指标和某次评测的逐题明细
"""

from __future__ import annotations

import json
from pathlib import Path

OUTPUT_DIR = Path(__file__).resolve().parent / "dashboards"

PROMETHEUS = {"type": "prometheus", "uid": "prometheus"}
ELM_METRICS = {"type": "mysql", "uid": "elm-metrics"}

# 业务接口的请求指标排除 Prometheus 自己抓取 /actuator 产生的请求。
BUSINESS_REQUESTS = 'uri!~"/actuator.*"'
RATE = "[$__rate_interval]"


# ---------------------------------------------------------------------------
# 查询
# ---------------------------------------------------------------------------


def prom(expr: str, legend: str = "", instant: bool = False) -> dict:
    target = {
        "datasource": PROMETHEUS,
        "expr": expr,
        "legendFormat": legend,
        "range": not instant,
        "instant": instant,
    }
    if instant:
        target["format"] = "table"
    return target


def sql(raw_sql: str) -> dict:
    return {
        "datasource": ELM_METRICS,
        "format": "table",
        "rawQuery": True,
        "editorMode": "code",
        "rawSql": " ".join(raw_sql.split()),
    }


# ---------------------------------------------------------------------------
# 面板
# ---------------------------------------------------------------------------


def _with_ref_ids(targets: list[dict]) -> list[dict]:
    for index, target in enumerate(targets):
        target["refId"] = chr(ord("A") + index)
    return targets


def _thresholds(steps: list[tuple[float | None, str]] | None) -> dict:
    steps = steps or [(None, "green")]
    return {
        "mode": "absolute",
        "steps": [{"color": color, "value": value} for value, color in steps],
    }


def timeseries(
    title: str,
    targets: list[dict],
    unit: str,
    description: str,
    stacked: bool = False,
    minimum: float | None = 0,
    maximum: float | None = None,
) -> dict:
    defaults = {
        "unit": unit,
        "min": minimum,
        "custom": {
            "drawStyle": "line",
            "lineWidth": 1,
            "fillOpacity": 25 if stacked else 8,
            "showPoints": "never",
            "spanNulls": False,
            "stacking": {"mode": "normal" if stacked else "none", "group": "A"},
        },
    }
    if maximum is not None:
        defaults["max"] = maximum
    return {
        "type": "timeseries",
        "title": title,
        "description": description,
        "datasource": targets[0]["datasource"],
        "targets": _with_ref_ids(targets),
        "fieldConfig": {"defaults": defaults, "overrides": []},
        "options": {
            "legend": {"displayMode": "list", "placement": "bottom", "showLegend": True},
            "tooltip": {"mode": "multi", "sort": "desc"},
        },
    }


def stat(
    title: str,
    target: dict,
    unit: str,
    description: str,
    thresholds: list[tuple[float | None, str]] | None = None,
    decimals: int | None = None,
) -> dict:
    defaults: dict = {
        "unit": unit,
        "thresholds": _thresholds(thresholds),
        "color": {"mode": "thresholds"},
    }
    if decimals is not None:
        defaults["decimals"] = decimals
    return {
        "type": "stat",
        "title": title,
        "description": description,
        "datasource": target["datasource"],
        "targets": _with_ref_ids([target]),
        "fieldConfig": {"defaults": defaults, "overrides": []},
        "options": {
            "reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": False},
            "colorMode": "value",
            "graphMode": "area",
            "textMode": "auto",
            "justifyMode": "center",
        },
    }


def version_trend(title: str, raw_sql: str, unit: str, description: str) -> dict:
    """以版本为横轴的 ECharts 折线图。有几个版本就严格显示几个离散横轴刻度。"""
    get_option = f"""const frame = context.panel.data.series[0];
if (!frame || !frame.fields || frame.fields.length < 2) {{
  return {{
    title: {{
      text: '暂无数据',
      left: 'center',
      top: 'center',
      textStyle: {{ color: '#888', fontSize: 14 }},
    }},
  }};
}}
const xField = frame.fields.find((f) => f.name === '版本') || frame.fields[0];
const xData = Array.from(xField.values || []);
const unit = {json.dumps(unit)};
const fmt = (v) => {{
  if (v === null || v === undefined || Number.isNaN(Number(v))) return '-';
  const n = Number(v);
  if (unit === 'percentunit') {{
    const pct = n * 100;
    return (Math.abs(pct) < 1 && pct !== 0 ? pct.toFixed(2) : pct.toFixed(1)) + '%';
  }}
  if (unit === 'reqps') return (n >= 100 ? n.toFixed(0) : n.toFixed(1)) + ' req/s';
  if (unit === 'ms') return (n >= 100 ? n.toFixed(0) : n.toFixed(1)) + ' ms';
  return String(n);
}};
const axisFmt = (v) => {{
  const n = Number(v);
  if (unit === 'percentunit') {{
    const pct = Number((n * 100).toFixed(2));
    return pct + '%';
  }}
  if (unit === 'reqps') return n + ' req/s';
  if (unit === 'ms') return n + ' ms';
  return n;
}};
const series = frame.fields
  .filter((f) => f !== xField)
  .map((f) => ({{
    name: f.name,
    type: 'line',
    smooth: false,
    symbol: 'circle',
    symbolSize: 8,
    lineStyle: {{ width: 2.5 }},
    label: {{
      show: true,
      position: 'top',
      formatter: (p) => fmt(p.value),
      fontSize: 11,
    }},
    data: Array.from(f.values || []),
  }}));
return {{
  tooltip: {{
    trigger: 'axis',
    valueFormatter: (v) => fmt(v),
  }},
  legend: {{
    bottom: 0,
    type: 'scroll',
  }},
  grid: {{
    top: 28,
    left: 16,
    right: 28,
    bottom: 40,
    containLabel: true,
  }},
  xAxis: {{
    type: 'category',
    boundaryGap: true,
    data: xData,
    axisLabel: {{
      interval: 0,
    }},
  }},
  yAxis: {{
    type: 'value',
    min: 0,
    axisLabel: {{
      formatter: (v) => axisFmt(v),
    }},
  }},
  series,
}};
"""
    return {
        "type": "volkovlabs-echarts-panel",
        "pluginVersion": "7.2.2",
        "title": title,
        "description": description,
        "datasource": ELM_METRICS,
        "targets": _with_ref_ids([sql(raw_sql)]),
        "fieldConfig": {"defaults": {}, "overrides": []},
        "options": {
            "renderer": "canvas",
            "editorMode": "code",
            "getOption": get_option,
        },
    }


def table(
    title: str,
    targets: list[dict],
    description: str,
    overrides: list[dict] | None = None,
    sort_by: str | None = None,
    transformations: list[dict] | None = None,
) -> dict:
    options: dict = {"showHeader": True, "cellHeight": "sm", "footer": {"show": False}}
    if sort_by:
        options["sortBy"] = [{"displayName": sort_by, "desc": True}]
    return {
        "type": "table",
        "title": title,
        "description": description,
        "datasource": targets[0]["datasource"],
        "targets": _with_ref_ids(targets),
        "fieldConfig": {
            "defaults": {"custom": {"align": "auto", "cellOptions": {"type": "auto"}}},
            "overrides": overrides or [],
        },
        "options": options,
        "transformations": transformations or [],
    }


def barchart(title: str, raw_sql: str, unit: str, description: str, x_field: str) -> dict:
    return {
        "type": "barchart",
        "title": title,
        "description": description,
        "datasource": ELM_METRICS,
        "targets": _with_ref_ids([sql(raw_sql)]),
        "fieldConfig": {"defaults": {"unit": unit, "min": 0, "max": 1}, "overrides": []},
        "options": {
            "xField": x_field,
            "orientation": "auto",
            "groupWidth": 0.7,
            "barWidth": 0.9,
            "showValue": "auto",
            "legend": {"displayMode": "list", "placement": "bottom", "showLegend": True},
            "tooltip": {"mode": "multi"},
        },
    }


def override(field: str, properties: dict) -> dict:
    return {
        "matcher": {"id": "byName", "options": field},
        "properties": [{"id": key, "value": value} for key, value in properties.items()],
    }


def row(title: str) -> dict:
    return {"type": "row", "title": title, "collapsed": False, "panels": []}


# ---------------------------------------------------------------------------
# 布局与面板组装
# ---------------------------------------------------------------------------


class Layout:
    """按 24 列网格从左到右、从上到下排列面板。"""

    def __init__(self) -> None:
        self.panels: list[dict] = []
        self._x = 0
        self._y = 0
        self._row_height = 0

    def _new_line(self) -> None:
        self._y += self._row_height
        self._x = 0
        self._row_height = 0

    def row(self, title: str) -> None:
        if self._x:
            self._new_line()
        panel = row(title)
        panel["gridPos"] = {"x": 0, "y": self._y, "w": 24, "h": 1}
        self.panels.append(panel)
        self._y += 1

    def add(self, panel: dict, width: int, height: int) -> None:
        if self._x + width > 24:
            self._new_line()
        panel["gridPos"] = {"x": self._x, "y": self._y, "w": width, "h": height}
        self.panels.append(panel)
        self._x += width
        self._row_height = max(self._row_height, height)


def dashboard(
    uid: str,
    title: str,
    description: str,
    layout: Layout,
    variables: list[dict] | None = None,
    annotations: list[dict] | None = None,
    time_from: str = "now-6h",
    links: list[dict] | None = None,
) -> dict:
    for panel_id, panel in enumerate(layout.panels, start=1):
        panel["id"] = panel_id
    return {
        "uid": uid,
        "title": title,
        "description": description,
        "tags": ["eleme-lite", "指标量化"],
        "timezone": "browser",
        "editable": False,
        "graphTooltip": 1,
        "schemaVersion": 41,
        "version": 1,
        "refresh": "",
        "time": {"from": time_from, "to": "now"},
        "templating": {"list": variables or []},
        "annotations": {"list": annotations or []},
        "links": links or [],
        "panels": layout.panels,
    }


def query_variable(
    name: str, label: str, datasource: dict, query: str, include_all: bool = False
) -> dict:
    variable = {
        "type": "query",
        "name": name,
        "label": label,
        "datasource": datasource,
        "query": query if datasource is PROMETHEUS else " ".join(query.split()),
        "refresh": 2,
        "sort": 0,
        "multi": False,
        "includeAll": include_all,
        "current": {},
    }
    if datasource is PROMETHEUS:
        variable["query"] = {"query": query, "refId": "PrometheusVariableQueryEditor-VariableQuery"}
    if include_all:
        variable["allValue"] = ".*"
    return variable


def dashboard_link(title: str, uid: str) -> dict:
    return {
        "title": title,
        "type": "link",
        "url": f"/d/{uid}",
        "keepTime": False,
        "includeVars": False,
        "targetBlank": False,
        "icon": "dashboard",
    }


LOADTEST_ANNOTATION = {
    "name": "压测运行",
    "datasource": ELM_METRICS,
    "enable": True,
    "iconColor": "purple",
    "target": sql(
        """
        SELECT UNIX_TIMESTAMP(run.started_at) * 1000 AS time,
               UNIX_TIMESTAMP(run.finished_at) * 1000 AS timeend,
               CONCAT(release_version.version, ' · ', run.testid,
                      ' · QPS ', COALESCE(run.max_qps, '未达标')) AS text,
               release_version.version AS tags
        FROM loadtest_run AS run
        JOIN release_version ON release_version.id = run.release_id
        WHERE $__timeFilter(run.started_at)
        """
    ),
}


# ---------------------------------------------------------------------------
# 版本指标趋势
# ---------------------------------------------------------------------------


def release_trends() -> dict:
    layout = Layout()
    scenario_filter = "scenario = '$scenario'"
    dataset_filter = "category = 'all' AND dataset_sha = '$dataset'"

    layout.row("版本对照")
    layout.add(
        table(
            "版本对照表",
            [
                sql(
                    """
                    SELECT seq AS `版本序号`, version AS `版本`, description AS `这个版本做了什么`,
                           LEFT(git_commit, 8) AS `提交`,
                           DATE_FORMAT(deployed_at, '%Y-%m-%d %H:%i') AS `部署时间`
                    FROM release_sequence ORDER BY seq DESC
                    """
                )
            ],
            "折线图的横轴是版本序号，按部署时间从 1 开始编号。这张表给出序号对应的版本。",
            overrides=[
                override("版本序号", {"custom.width": 90}),
                override("版本", {"custom.width": 180}),
                override("提交", {"custom.width": 100}),
                override("部署时间", {"custom.width": 150}),
            ],
        ),
        24,
        7,
    )

    layout.row("高并发")
    layout.add(
        version_trend(
            "最高可承受吞吐",
            f"""
            SELECT CONCAT('#', seq, ' ', version) AS `版本`,
                   max_qps AS `QPS`, max_tps AS `TPS（成功下单/秒）`
            FROM release_loadtest_summary WHERE {scenario_filter} ORDER BY seq
            """,
            "reqps",
            "满足 SLO（P95 ≤ 500ms、错误率 ≤ 1%、压测端无积压）的最高一级压力下的实际吞吐。"
            "同一版本压测多次时取 QPS 处于中位数的那一次。高并发优化的目标是让指标上升。",
        ),
        12,
        9,
    )
    layout.add(
        version_trend(
            "最高可承受级别的延迟",
            f"""
            SELECT CONCAT('#', seq, ' ', version) AS `版本`,
                   p50_ms AS `P50`, p95_ms AS `P95`, p99_ms AS `P99`
            FROM release_loadtest_summary WHERE {scenario_filter} ORDER BY seq
            """,
            "ms",
            "与左图同一级压力下的请求延迟。吞吐上升的同时延迟不应明显变差。",
        ),
        12,
        9,
    )
    layout.add(
        version_trend(
            "最高可承受级别的错误率",
            f"""
            SELECT CONCAT('#', seq, ' ', version) AS `版本`,
                   error_rate AS `错误率`
            FROM release_loadtest_summary WHERE {scenario_filter} ORDER BY seq
            """,
            "percentunit",
            "非 2xx 响应占比。超过 1% 的级别不计入最高吞吐，所以这里一般低于 1%。",
        ),
        8,
        8,
    )
    layout.add(
        table(
            "各版本压测记录",
            [
                sql(
                    f"""
                    SELECT seq AS `版本序号`, version AS `版本`, runs AS `压测次数`,
                           max_qps AS `QPS`, max_tps AS `TPS`, p95_ms AS `P95(ms)`,
                           error_rate AS `错误率`, testid,
                           UNIX_TIMESTAMP(started_at) * 1000 AS start_ms,
                           UNIX_TIMESTAMP(finished_at) * 1000 AS end_ms
                    FROM release_loadtest_summary WHERE {scenario_filter} ORDER BY seq DESC
                    """
                )
            ],
            "每个版本代表性的那次压测。点击 testid 打开这次压测的服务端指标，查看瓶颈在哪里。",
            overrides=[
                override("错误率", {"unit": "percentunit"}),
                override("start_ms", {"custom.hidden": True}),
                override("end_ms", {"custom.hidden": True}),
                override(
                    "testid",
                    {
                        "links": [
                            {
                                "title": "查看这次压测的服务端指标",
                                "url": "/d/elm-loadtest-detail?var-testid=${__value.raw}"
                                "&from=${__data.fields.start_ms}&to=${__data.fields.end_ms}",
                            }
                        ]
                    },
                ),
            ],
        ),
        16,
        8,
    )

    layout.row("导购助手")
    layout.add(
        version_trend(
            "回答质量",
            f"""
            SELECT CONCAT('#', seq, ' ', version) AS `版本`,
                   MAX(CASE WHEN metric = 'accuracy' THEN value END) AS `正答率`,
                   MAX(CASE WHEN metric = 'partial_rate' THEN value END) AS `部分正确率`,
                   MAX(CASE WHEN metric = 'wrong_rate' THEN value END) AS `误答率`,
                   MAX(CASE WHEN metric = 'refusal_rate' THEN value END) AS `拒答率`,
                   MAX(CASE WHEN metric = 'hallucination_rate' THEN value END) AS `幻觉率`
            FROM release_agent_eval_summary WHERE {dataset_filter}
            GROUP BY seq, version ORDER BY seq
            """,
            "percentunit",
            "大模型对照标准答案逐题判定。正答率越高越好；误答率、幻觉率越低越好。"
            "拒答率指本可以回答却说不知道的比例，应如实说明的题答对了计入正答。",
        ),
        12,
        9,
    )
    layout.add(
        version_trend(
            "检索命中",
            f"""
            SELECT CONCAT('#', seq, ' ', version) AS `版本`,
                   MAX(CASE WHEN metric = 'hit_at_k' THEN value END) AS `Hit@5`,
                   MAX(CASE WHEN metric = 'recall_at_k' THEN value END) AS `Recall@5`,
                   MAX(CASE WHEN metric = 'mrr' THEN value END) AS `MRR`
            FROM release_agent_eval_summary WHERE {dataset_filter}
            GROUP BY seq, version ORDER BY seq
            """,
            "percentunit",
            "只看导购工具检索出的证据编号是否包含题目标注的菜品。"
            "Hit@5：前 5 条至少命中一个；Recall@5：前 5 条覆盖了多少比例的相关菜品；"
            "MRR：第一个命中排得多靠前。",
        ),
        12,
        9,
    )
    layout.add(
        version_trend(
            "RAGAS",
            f"""
            SELECT CONCAT('#', seq, ' ', version) AS `版本`,
                   MAX(CASE WHEN metric = 'faithfulness' THEN value END) AS `忠实度`,
                   MAX(CASE WHEN metric = 'answer_relevancy' THEN value END) AS `答案相关性`,
                   MAX(CASE WHEN metric = 'context_precision' THEN value END) AS `上下文精确率`,
                   MAX(CASE WHEN metric = 'context_recall' THEN value END) AS `上下文召回率`
            FROM release_agent_eval_summary WHERE {dataset_filter}
            GROUP BY seq, version ORDER BY seq
            """,
            "percentunit",
            "忠实度：回答能被检索证据支持的比例；答案相关性：回答是否切题；"
            "上下文精确率：有用的证据是否排在前面；上下文召回率：标准答案需要的信息有多少被检索到。",
        ),
        12,
        9,
    )
    layout.add(
        version_trend(
            "导购回答延迟",
            f"""
            SELECT CONCAT('#', seq, ' ', version) AS `版本`,
                   MAX(CASE WHEN metric = 'latency_p50_ms' THEN value END) AS `P50`,
                   MAX(CASE WHEN metric = 'latency_p95_ms' THEN value END) AS `P95`
            FROM release_agent_eval_summary WHERE {dataset_filter}
            GROUP BY seq, version ORDER BY seq
            """,
            "ms",
            "评测时从发出问题到拿到完整回答的耗时，包含多轮工具调用和大模型推理。",
        ),
        12,
        9,
    )
    layout.add(
        barchart(
            "最新版本各类题目表现",
            """
            SELECT CASE category
                       WHEN 'menu_fuzzy' THEN '模糊找菜'
                       WHEN 'menu_constraint' THEN '带条件找菜'
                       WHEN 'rule' THEN '平台规则'
                       WHEN 'unanswerable' THEN '应如实说明'
                   END AS `题目类别`,
                   MAX(CASE WHEN metric = 'accuracy' THEN value END) AS `正答率`,
                   MAX(CASE WHEN metric = 'hallucination_rate' THEN value END) AS `幻觉率`,
                   MAX(CASE WHEN metric = 'faithfulness' THEN value END) AS `忠实度`
            FROM release_agent_eval_summary
            WHERE category <> 'all' AND dataset_sha = '$dataset'
              AND seq = (
                  SELECT MAX(seq) FROM release_agent_eval_summary
                  WHERE dataset_sha = '$dataset'
              )
            GROUP BY category ORDER BY category
            """,
            "percentunit",
            "引入知识库检索后，平台规则类题目的正答率应明显上升。",
            "题目类别",
        ),
        24,
        8,
    )

    return dashboard(
        uid="elm-release-trends",
        title="版本指标趋势",
        description="每部署一个版本跑一轮基准测试，横轴为版本序号，对比高并发与导购助手的各项指标。",
        layout=layout,
        variables=[
            query_variable(
                "scenario",
                "压测场景",
                ELM_METRICS,
                "SELECT DISTINCT scenario FROM loadtest_run ORDER BY scenario",
            ),
            query_variable(
                "dataset",
                "评测题集",
                ELM_METRICS,
                """
                SELECT DISTINCT CONCAT(dataset, ' · ', LEFT(dataset_sha, 8)) AS __text,
                       dataset_sha AS __value
                FROM agent_eval_run
                """,
            ),
        ],
        links=[
            dashboard_link("高并发压测详情", "elm-loadtest-detail"),
            dashboard_link("导购运行与评测", "elm-agent-detail"),
        ],
    )


# ---------------------------------------------------------------------------
# 高并发压测详情
# ---------------------------------------------------------------------------


def loadtest_detail() -> dict:
    layout = Layout()
    k6 = 'testid=~"$testid"'
    gateway = "spring_cloud_gateway_requests_seconds"
    orders = (
        'http_server_requests_seconds_count{application="elm-trade-service", '
        'method="POST", uri="/api/v1/orders", status="201"}'
    )

    layout.row("切换压测记录")
    layout.add(
        table(
            "全部压测记录（点击 testid 直接切换当前页的时间窗口与压测编号）",
            [
                sql(
                    """
                    SELECT release_version.version AS `版本`,
                           run.testid AS `testid`,
                           DATE_FORMAT(run.started_at, '%Y-%m-%d %H:%i:%s') AS `开始时间`,
                           run.max_qps AS `QPS`,
                           run.max_tps AS `TPS`,
                           run.p95_ms AS `P95(ms)`,
                           run.error_rate AS `错误率`,
                           (UNIX_TIMESTAMP(run.started_at) - 15) * 1000 AS start_ms,
                           (UNIX_TIMESTAMP(run.finished_at) + 15) * 1000 AS end_ms
                    FROM loadtest_run AS run
                    JOIN release_version ON release_version.id = run.release_id
                    ORDER BY run.started_at DESC
                    """
                )
            ],
            "无需返回首页，直接点击任意一行的 testid 即可同步切换本次压测的编号与精确时间段。",
            overrides=[
                override("错误率", {"unit": "percentunit"}),
                override("start_ms", {"custom.hidden": True}),
                override("end_ms", {"custom.hidden": True}),
                override(
                    "testid",
                    {
                        "links": [
                            {
                                "title": "切换到此次压测（同步时间范围）",
                                "url": "/d/elm-loadtest-detail?var-testid=${__value.raw}"
                                "&from=${__data.fields.start_ms}&to=${__data.fields.end_ms}",
                            }
                        ]
                    },
                ),
            ],
        ),
        24,
        6,
    )

    layout.row("概览（服务端视角，经过网关的全部请求）")
    layout.add(
        stat(
            "QPS",
            prom(f"sum(rate({gateway}_count{RATE}))"),
            "reqps",
            "网关每秒处理的请求数。",
            decimals=1,
        ),
        6,
        5,
    )
    layout.add(
        stat(
            "TPS（成功下单/秒）",
            prom(f"sum(rate({orders}{RATE}))"),
            "short",
            "交易服务每秒成功创建的订单数（HTTP 201）。",
            decimals=2,
        ),
        6,
        5,
    )
    layout.add(
        stat(
            "P95 延迟",
            prom(f"histogram_quantile(0.95, sum by (le) (rate({gateway}_bucket{RATE})))"),
            "s",
            "网关视角的 95 分位延迟，包含下游服务处理时间。",
            thresholds=[(None, "green"), (0.3, "orange"), (0.5, "red")],
        ),
        6,
        5,
    )
    layout.add(
        stat(
            "错误率",
            prom(
                f'sum(rate({gateway}_count{{outcome!="SUCCESSFUL"}}{RATE})) '
                f"/ sum(rate({gateway}_count{RATE}))"
            ),
            "percentunit",
            "网关返回非 2xx 的占比。",
            thresholds=[(None, "green"), (0.005, "orange"), (0.01, "red")],
        ),
        6,
        5,
    )

    layout.row("吞吐与延迟")
    layout.add(
        timeseries(
            "各路由 QPS",
            [prom(f"sum by (routeId) (rate({gateway}_count{RATE}))", "{{routeId}}")],
            "reqps",
            "网关按路由统计的吞吐，堆叠后即总 QPS。",
            stacked=True,
        ),
        12,
        8,
    )
    layout.add(
        timeseries(
            "TPS（成功下单/秒）",
            [prom(f"sum(rate({orders}{RATE}))", "成功下单")],
            "short",
            "下单链路的业务吞吐。异步化改造后应在同样的资源下更高。",
        ),
        12,
        8,
    )
    layout.add(
        timeseries(
            "各服务 P95 延迟",
            [
                prom(
                    "histogram_quantile(0.95, sum by (le, application) "
                    f"(rate(http_server_requests_seconds_bucket{{{BUSINESS_REQUESTS}, "
                    f'application!="elm-gateway"}}{RATE})))',
                    "{{application}}",
                ),
                prom(
                    f"histogram_quantile(0.95, sum by (le) (rate({gateway}_bucket{RATE})))",
                    "网关（端到端）",
                ),
            ],
            "s",
            "服务内处理时间的 95 分位，包含服务之间的内部调用。哪条线先抬头，瓶颈就在哪个服务。",
        ),
        12,
        8,
    )
    layout.add(
        timeseries(
            "各服务错误响应",
            [
                prom(
                    "sum by (application, status) (rate(http_server_requests_seconds_count"
                    f'{{{BUSINESS_REQUESTS}, status!~"2.."}}{RATE}))',
                    "{{application}} {{status}}",
                )
            ],
            "reqps",
            "按服务和状态码拆分的非 2xx 响应。409 多为业务校验失败（如库存不足），5xx 为服务异常。",
            stacked=True,
        ),
        12,
        8,
    )
    layout.add(
        table(
            "最慢的接口（所选时间段内 P95）",
            [
                prom(
                    "topk(10, histogram_quantile(0.95, sum by (le, application, method, uri) "
                    f"(rate(http_server_requests_seconds_bucket{{{BUSINESS_REQUESTS}, "
                    'uri!="UNKNOWN"}[$__range]))))',
                    instant=True,
                )
            ],
            "优化时优先看这张表里排在前面的接口。",
            overrides=[override("Value", {"unit": "s", "displayName": "P95"})],
            sort_by="P95",
            transformations=[
                {"id": "organize", "options": {"excludeByName": {"Time": True}}},
            ],
        ),
        24,
        8,
    )

    layout.row("压测端（k6 视角）")
    layout.add(
        timeseries(
            "各压力级别的请求速率",
            [
                prom(
                    f'sum by (scenario) (rate(k6_http_reqs_total{{{k6}, name!="setup"}}{RATE}))',
                    "{{scenario}}",
                )
            ],
            "reqps",
            "k6 按级别（step_01、step_02……）发出的请求。台阶越高压力越大。",
            stacked=True,
        ),
        12,
        8,
    )
    layout.add(
        timeseries(
            "压测端看到的各接口 P95",
            [
                prom(
                    f'max by (name) (k6_http_req_duration_p95{{{k6}, name!="setup"}})',
                    "{{name}}",
                )
            ],
            "s",
            "从压测机发出到收到响应的耗时，比服务端多了网络往返。",
        ),
        12,
        8,
    )
    layout.add(
        timeseries(
            "失败请求占比",
            [
                prom(
                    f'sum(rate(k6_http_reqs_total{{{k6}, expected_response="false"}}{RATE})) '
                    f"/ sum(rate(k6_http_reqs_total{{{k6}}}{RATE}))",
                    "失败占比",
                )
            ],
            "percentunit",
            "压测端统计的非预期响应占比，超过 1% 的级别判为未通过。",
        ),
        8,
        7,
    )
    layout.add(
        timeseries(
            "并发用户数",
            [prom(f"sum(k6_vus{{{k6}}})", "活跃 VU")],
            "short",
            "为了维持目标速率而占用的虚拟用户数。服务变慢时 VU 会上升。",
        ),
        8,
        7,
    )
    layout.add(
        timeseries(
            "压测端丢弃的动作",
            [prom(f"sum(rate(k6_dropped_iterations_total{{{k6}}}{RATE}))", "丢弃/秒")],
            "short",
            "虚拟用户全部被占满、无法按计划发起的动作。出现即说明服务已经跟不上这一级压力。",
        ),
        8,
        7,
    )

    layout.row("积压与排队")
    layout.add(
        timeseries(
            "RocketMQ 消费积压",
            [prom("sum by (group, topic) (rocketmq_group_diff)", "{{group}} / {{topic}}")],
            "short",
            "已写入但尚未被消费的消息数。下单异步化后，削峰期间这里会短暂升高，随后应回落到 0。",
        ),
        12,
        8,
    )
    layout.add(
        timeseries(
            "RocketMQ 生产与消费速率",
            [
                prom("sum by (topic) (rocketmq_producer_tps)", "生产 {{topic}}"),
                prom("sum by (group) (rocketmq_consumer_tps)", "消费 {{group}}"),
            ],
            "short",
            "生产持续高于消费时积压会增长。",
        ),
        12,
        8,
    )
    layout.add(
        timeseries(
            "数据库连接池等待",
            [
                prom("sum by (application) (hikaricp_connections_pending)", "等待 {{application}}"),
                prom(
                    "sum by (application) (hikaricp_connections_active)", "使用中 {{application}}"
                ),
            ],
            "short",
            "等待获取连接的线程数。持续大于 0 说明连接池或数据库成了瓶颈。",
        ),
        12,
        8,
    )
    layout.add(
        timeseries(
            "Tomcat 忙碌线程",
            [prom("sum by (application) (tomcat_threads_busy_threads)", "{{application}}")],
            "short",
            "正在处理请求的工作线程。接近上限（默认 200）后新请求开始排队。",
        ),
        12,
        8,
    )

    layout.row("JVM")
    layout.add(
        timeseries(
            "进程 CPU",
            [prom("max by (application) (process_cpu_usage)", "{{application}}")],
            "percentunit",
            "各服务 JVM 进程的 CPU 使用率（按容器可见核数归一化）。",
            maximum=1,
        ),
        8,
        8,
    )
    layout.add(
        timeseries(
            "堆内存使用",
            [
                prom(
                    'sum by (application) (jvm_memory_used_bytes{area="heap"})',
                    "{{application}}",
                )
            ],
            "bytes",
            "各服务已用堆内存。docker-compose.yml 中业务服务的堆上限为 384MB。",
        ),
        8,
        8,
    )
    layout.add(
        timeseries(
            "GC 停顿占比",
            [
                prom(
                    f"sum by (application) (rate(jvm_gc_pause_seconds_sum{RATE}))",
                    "{{application}}",
                )
            ],
            "percentunit",
            "每秒中有多少时间花在 GC 停顿上。超过 5% 说明堆偏小或对象分配过多。",
        ),
        8,
        8,
    )

    layout.row("MySQL 与主机")
    layout.add(
        timeseries(
            "MySQL 语句速率",
            [
                prom(f"rate(mysql_global_status_queries{RATE})", "全部语句"),
                prom(f"rate(mysql_global_status_slow_queries{RATE})", "慢查询"),
            ],
            "short",
            "数据库每秒执行的语句数。引入 Redis 缓存后，同样的 QPS 下这里应下降。",
        ),
        8,
        8,
    )
    layout.add(
        timeseries(
            "MySQL 线程与行锁",
            [
                prom("mysql_global_status_threads_running", "运行中线程"),
                prom("mysql_global_status_threads_connected", "连接数"),
                prom(f"rate(mysql_global_status_innodb_row_lock_waits{RATE})", "行锁等待/秒"),
            ],
            "short",
            "行锁等待升高通常来自下单时并发扣减同一菜品的库存。",
        ),
        8,
        8,
    )
    layout.add(
        timeseries(
            "主机资源",
            [
                prom(f'1 - avg(rate(node_cpu_seconds_total{{mode="idle"}}{RATE}))', "CPU"),
                prom("1 - node_memory_MemAvailable_bytes / node_memory_MemTotal_bytes", "内存"),
            ],
            "percentunit",
            "服务器整体的 CPU 和内存使用率。CPU 先打满说明需要扩容或减少计算量。",
            maximum=1,
        ),
        8,
        8,
    )

    return dashboard(
        uid="elm-loadtest-detail",
        title="高并发压测详情",
        description=(
            "单次压测期间的服务端与压测端指标。"
            "从“版本指标趋势”点击 testid 会自动定位到那次压测的时间段。"
        ),
        layout=layout,
        variables=[
            query_variable(
                "testid",
                "压测编号",
                PROMETHEUS,
                "label_values(k6_http_reqs_total, testid)",
                include_all=True,
            )
        ],
        annotations=[LOADTEST_ANNOTATION],
        time_from="now-1h",
        links=[
            dashboard_link("版本指标趋势", "elm-release-trends"),
            dashboard_link("导购运行与评测", "elm-agent-detail"),
        ],
    )


# ---------------------------------------------------------------------------
# 导购运行与评测
# ---------------------------------------------------------------------------


def agent_detail() -> dict:
    layout = Layout()
    replies = "elm_agent_replies_seconds"
    llm = "elm_agent_llm_calls_seconds"
    tools = "elm_agent_tool_calls_seconds"
    retrieved = "elm_agent_tool_retrieved_contexts"

    layout.row("切换评测批次")
    layout.add(
        table(
            "全部导购评测记录（点击批次号同步切换时间窗口与下方明细）",
            [
                sql(
                    """
                    SELECT release_version.version AS `版本`,
                           run.run_key AS `批次号`,
                           DATE_FORMAT(run.started_at, '%Y-%m-%d %H:%i:%s') AS `开始时间`,
                           run.agent_model AS `导购模型`,
                           run.judge_model AS `裁判模型`,
                           run.case_count AS `题数`,
                           run.id AS run_id,
                           (UNIX_TIMESTAMP(run.started_at) - 60) * 1000 AS start_ms,
                           (UNIX_TIMESTAMP(run.finished_at) + 60) * 1000 AS end_ms
                    FROM agent_eval_run AS run
                    JOIN release_version ON release_version.id = run.release_id
                    ORDER BY run.id DESC
                    """
                )
            ],
            "点击任意一行的批次号，自动把上方 Prometheus 实时曲线与下方 MySQL 错题明细同步切到该批次。",
            overrides=[
                override("run_id", {"custom.hidden": True}),
                override("start_ms", {"custom.hidden": True}),
                override("end_ms", {"custom.hidden": True}),
                override(
                    "批次号",
                    {
                        "links": [
                            {
                                "title": "切换到此次评测（同步时间范围与明细）",
                                "url": "/d/elm-agent-detail?var-run=${__data.fields.run_id}"
                                "&from=${__data.fields.start_ms}&to=${__data.fields.end_ms}",
                            }
                        ]
                    },
                ),
            ],
        ),
        24,
        5,
    )

    layout.row("在线运行（Prometheus）")
    layout.add(
        stat(
            "回复次数",
            prom(f"sum(increase({replies}_count[$__range]))"),
            "short",
            "所选时间段内导购助手完成或失败的回复总数。",
            decimals=0,
        ),
        6,
        5,
    )
    layout.add(
        stat(
            "回复失败率",
            prom(
                f'sum(increase({replies}_count{{outcome="failed"}}[$__range])) '
                f"/ sum(increase({replies}_count[$__range]))"
            ),
            "percentunit",
            "包括模型超时、额度用尽和工具报错。",
            thresholds=[(None, "green"), (0.02, "orange"), (0.05, "red")],
        ),
        6,
        5,
    )
    layout.add(
        stat(
            "空检索率",
            prom(
                f"sum(increase(elm_agent_tool_empty_retrievals_total[$__range])) "
                f"/ sum(increase({retrieved}_count[$__range]))"
            ),
            "percentunit",
            "检索类工具一条证据都没找到的比例。引入 RAG 后，模糊描述的查询应明显减少空检索。",
            thresholds=[(None, "green"), (0.2, "orange"), (0.4, "red")],
        ),
        6,
        5,
    )
    layout.add(
        stat(
            "Token 消耗",
            prom("sum(increase(elm_agent_llm_tokens_total[$__range]))"),
            "short",
            "所选时间段内输入与输出 token 总数，用来估算免费额度还能撑多久。",
            decimals=0,
        ),
        6,
        5,
    )
    layout.add(
        timeseries(
            "回复延迟",
            [
                prom(f"histogram_quantile(0.5, sum by (le) (rate({replies}_bucket{RATE})))", "P50"),
                prom(
                    f"histogram_quantile(0.95, sum by (le) (rate({replies}_bucket{RATE})))", "P95"
                ),
                prom(
                    f"histogram_quantile(0.95, sum by (le) (rate({llm}_bucket{RATE})))",
                    "单次模型调用 P95",
                ),
            ],
            "s",
            "一次回复可能包含多轮“模型 → 工具 → 模型”，所以回复延迟约等于模型调用延迟乘以轮数。",
        ),
        12,
        8,
    )
    layout.add(
        timeseries(
            "回复与模型调用速率",
            [
                prom(f"sum by (outcome) (rate({replies}_count{RATE}))", "回复 {{outcome}}"),
                prom(f"sum by (outcome) (rate({llm}_count{RATE}))", "模型调用 {{outcome}}"),
            ],
            "reqps",
            "answered/success 为成功，failed/error 为失败。",
        ),
        12,
        8,
    )
    layout.add(
        timeseries(
            "工具调用",
            [prom(f"sum by (tool, outcome) (rate({tools}_count{RATE}))", "{{tool}} {{outcome}}")],
            "reqps",
            "各导购工具的调用速率和失败情况。",
            stacked=True,
        ),
        12,
        8,
    )
    layout.add(
        timeseries(
            "检索质量（在线）",
            [
                prom(
                    f"sum by (tool) (rate({retrieved}_sum{RATE})) "
                    f"/ sum by (tool) (rate({retrieved}_count{RATE}))",
                    "平均证据条数 {{tool}}",
                ),
                prom(
                    "sum(rate(elm_agent_reply_tool_steps_sum" + RATE + ")) "
                    "/ sum(rate(elm_agent_reply_tool_steps_count" + RATE + "))",
                    "每次回复的工具调用数",
                ),
            ],
            "short",
            "每次检索平均返回多少条证据，以及每次回复平均调用几次工具。"
            "工具调用数越多，回复越慢、越耗 token。",
        ),
        12,
        8,
    )
    layout.add(
        timeseries(
            "Token 速率",
            [prom("sum by (type) (rate(elm_agent_llm_tokens_total" + RATE + ")) * 60", "{{type}}")],
            "short",
            "每分钟消耗的输入（prompt）和输出（completion）token。",
            stacked=True,
        ),
        12,
        8,
    )

    layout.row("离线评测明细（MySQL）")
    run_filter = "run_id = $run"
    layout.add(
        table(
            "各类题目指标",
            [
                sql(
                    f"""
                    SELECT CASE category
                               WHEN 'all' THEN '全部'
                               WHEN 'menu_fuzzy' THEN '模糊找菜'
                               WHEN 'menu_constraint' THEN '带条件找菜'
                               WHEN 'rule' THEN '平台规则'
                               WHEN 'unanswerable' THEN '应如实说明'
                           END AS `类别`,
                           MAX(CASE WHEN metric = 'accuracy' THEN sample_count END) AS `题数`,
                           MAX(CASE WHEN metric = 'accuracy' THEN value END) AS `正答率`,
                           MAX(CASE WHEN metric = 'wrong_rate' THEN value END) AS `误答率`,
                           MAX(CASE WHEN metric = 'refusal_rate' THEN value END) AS `拒答率`,
                           MAX(CASE WHEN metric = 'hallucination_rate' THEN value END) AS `幻觉率`,
                           MAX(CASE WHEN metric = 'hit_at_k' THEN value END) AS `Hit@5`,
                           MAX(CASE WHEN metric = 'faithfulness' THEN value END) AS `忠实度`,
                           MAX(CASE WHEN metric = 'context_recall' THEN value END) AS `上下文召回率`
                    FROM agent_eval_metric WHERE {run_filter}
                    GROUP BY category
                    ORDER BY FIELD(
                        category, 'all', 'menu_fuzzy', 'menu_constraint', 'rule', 'unanswerable'
                    )
                    """
                )
            ],
            "所选评测批次按题目类别拆分的结果。",
            overrides=[
                override(name, {"unit": "percentunit", "decimals": 1})
                for name in (
                    "正答率",
                    "误答率",
                    "拒答率",
                    "幻觉率",
                    "Hit@5",
                    "忠实度",
                    "上下文召回率",
                )
            ],
        ),
        24,
        7,
    )
    layout.add(
        table(
            "逐题明细",
            [
                sql(
                    f"""
                    SELECT case_id AS `题号`, verdict AS `判定`,
                           CASE hallucinated WHEN 1 THEN '是' WHEN 0 THEN '否' END AS `幻觉`,
                           hit_at_k AS `Hit@5`, faithfulness AS `忠实度`,
                           latency_ms AS `耗时(ms)`, question AS `问题`, answer AS `回答`,
                           judge_reason AS `判分理由`, error AS `错误`
                    FROM agent_eval_case WHERE {run_filter}
                    ORDER BY
                        FIELD(verdict, 'error', 'incorrect', 'refused', 'partial', 'correct'),
                        case_id
                    """
                )
            ],
            "答错和报错的题排在最前面。把鼠标移到“回答”上可以看完整内容。",
            overrides=[
                override("题号", {"custom.width": 110}),
                override(
                    "判定",
                    {
                        "custom.width": 90,
                        "custom.cellOptions": {"type": "color-background"},
                        "mappings": [
                            {
                                "type": "value",
                                "options": {
                                    "correct": {"color": "green", "text": "正确"},
                                    "partial": {"color": "yellow", "text": "部分正确"},
                                    "incorrect": {"color": "red", "text": "错误"},
                                    "refused": {"color": "orange", "text": "拒答"},
                                    "error": {"color": "purple", "text": "报错"},
                                },
                            }
                        ],
                    },
                ),
                override("幻觉", {"custom.width": 60}),
                override("Hit@5", {"custom.width": 70}),
                override("忠实度", {"custom.width": 80, "decimals": 2}),
                override("耗时(ms)", {"custom.width": 90}),
                override("问题", {"custom.width": 220}),
                override("回答", {"custom.inspect": True}),
                override("判分理由", {"custom.inspect": True}),
            ],
        ),
        24,
        14,
    )

    return dashboard(
        uid="elm-agent-detail",
        title="导购运行与评测",
        description="导购助手的在线运行指标，以及某次离线评测按类别和逐题的明细。",
        layout=layout,
        variables=[
            query_variable(
                "run",
                "评测批次",
                ELM_METRICS,
                """
                SELECT CONCAT(release_version.version, ' · ', run.run_key) AS __text,
                       run.id AS __value
                FROM agent_eval_run AS run
                JOIN release_version ON release_version.id = run.release_id
                ORDER BY run.id DESC
                """,
            )
        ],
        time_from="now-24h",
        links=[
            dashboard_link("版本指标趋势", "elm-release-trends"),
            dashboard_link("高并发压测详情", "elm-loadtest-detail"),
        ],
    )


def main() -> None:
    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    for name, build in (
        ("elm-release-trends", release_trends),
        ("elm-loadtest-detail", loadtest_detail),
        ("elm-agent-detail", agent_detail),
    ):
        path = OUTPUT_DIR / f"{name}.json"
        path.write_text(json.dumps(build(), ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        print(f"已生成 {path.relative_to(OUTPUT_DIR.parent.parent.parent.parent)}")


if __name__ == "__main__":
    main()
