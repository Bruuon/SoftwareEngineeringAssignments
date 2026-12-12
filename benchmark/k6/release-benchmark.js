// 版本基准压测：按固定的压力阶梯逐级加压，找出满足 SLO 的最高吞吐。
//
// 每一级是一个独立的 k6 场景（constant-arrival-rate），按顺序执行。
// 每次迭代模拟一个顾客动作：浏览店铺菜单，或者加购后下单再取消（取消会回补库存，压测不会耗尽库存）。
// 结束后把每一级的 QPS、TPS、延迟和错误率写入 RESULT_FILE，由 record_loadtest 写进版本指标库。
//
// 所有参数都有默认值，同一版本多次运行、不同版本之间运行都应使用相同参数，结果才可比较。

import http from "k6/http";
import exec from "k6/execution";
import { check, fail } from "k6";
import { Counter } from "k6/metrics";

const BASE_URL = (__ENV.BASE_URL || "http://localhost:8080").replace(/\/+$/, "");
const API = `${BASE_URL}/api/v1`;

// 每一级每秒发起的顾客动作数，不是每秒请求数。浏览动作含 4 个请求，下单动作含 3 个请求。
const STEPS = (__ENV.STEPS || "10,20,40,80,120,160")
    .split(",")
    .map((value) => Number(value.trim()))
    .filter((value) => value > 0);
const STEP_SECONDS = Number(__ENV.STEP_SECONDS || 30);
const WARMUP_SECONDS = Number(__ENV.WARMUP_SECONDS || 15);
const ORDER_PERCENT = Number(__ENV.ORDER_PERCENT || 20);
const USER_COUNT = Number(__ENV.USER_COUNT || 100);
const PHONE_PREFIX = __ENV.PHONE_PREFIX || "1770000";
const PASSWORD = __ENV.PERF_PASSWORD || "perf123456";
const BROWSE_SHOPS = (__ENV.BROWSE_SHOPS || "900001,900002,900004").split(",").map(Number);
const ORDER_SHOP_ID = Number(__ENV.ORDER_SHOP_ID || 900001);
const ORDER_DISH_ID = Number(__ENV.ORDER_DISH_ID || 900002);
const SLO_P95_MS = Number(__ENV.SLO_P95_MS || 500);
const SLO_ERROR_RATE = Number(__ENV.SLO_ERROR_RATE || 0.01);
// 实际发起的动作数低于目标的这个比例，说明压测端已经排不上队，这一级视为没有撑住。
const SLO_DELIVERY_RATIO = 0.95;
const RESULT_FILE = __ENV.RESULT_FILE || "results/loadtest-summary.json";
const SCENARIO_NAME = __ENV.SCENARIO_NAME || `mixed-order${ORDER_PERCENT}`;

const ordersCreated = new Counter("orders_created");

function stepName(index) {
    return `step_${String(index + 1).padStart(2, "0")}`;
}

function buildScenarios() {
    const scenarios = {
        warmup: {
            executor: "constant-arrival-rate",
            rate: STEPS[0],
            timeUnit: "1s",
            duration: `${WARMUP_SECONDS}s`,
            preAllocatedVUs: Math.min(USER_COUNT, STEPS[0]),
            maxVUs: USER_COUNT,
            gracefulStop: "5s",
        },
    };
    STEPS.forEach((rate, index) => {
        scenarios[stepName(index)] = {
            executor: "constant-arrival-rate",
            rate,
            timeUnit: "1s",
            duration: `${STEP_SECONDS}s`,
            startTime: `${WARMUP_SECONDS + 5 + index * (STEP_SECONDS + 5)}s`,
            preAllocatedVUs: Math.min(USER_COUNT, rate),
            maxVUs: USER_COUNT,
            gracefulStop: "5s",
        };
    });
    return scenarios;
}

// 为每一级注册子指标阈值。阈值本身不判定成败（永远满足），只是让汇总里出现按级拆分的统计。
function buildThresholds() {
    const thresholds = {};
    STEPS.forEach((_, index) => {
        const tag = `{scenario:${stepName(index)}}`;
        thresholds[`http_req_duration${tag}`] = ["max>=0"];
        thresholds[`http_req_failed${tag}`] = ["rate>=0"];
        thresholds[`http_reqs${tag}`] = ["count>=0"];
        thresholds[`iterations${tag}`] = ["count>=0"];
        thresholds[`dropped_iterations${tag}`] = ["count>=0"];
        thresholds[`orders_created${tag}`] = ["count>=0"];
    });
    return thresholds;
}

export const options = {
    scenarios: buildScenarios(),
    thresholds: buildThresholds(),
    summaryTrendStats: ["avg", "med", "p(95)", "p(99)", "max"],
    setupTimeout: "3m",
    discardResponseBodies: false,
};

// 登录凭证通过 cookies 参数传入并覆盖 VU 自带的 cookie 罐，
// 否则准备阶段依次登录多个账号时，罐里残留的上一个账号的凭证会一起发出去。
function jsonHeaders(token) {
    const params = { headers: { "Content-Type": "application/json" } };
    if (token) {
        params.cookies = { ELM_AUTH: { value: token, replace: true } };
    }
    return params;
}

function post(path, body, token, extraParams = {}) {
    const params = Object.assign(jsonHeaders(token), extraParams);
    return http.post(`${API}${path}`, JSON.stringify(body), params);
}

function get(path, token, extraParams = {}) {
    const params = Object.assign(jsonHeaders(token), extraParams);
    return http.get(`${API}${path}`, params);
}

function succeeded(response) {
    return response.status >= 200 && response.status < 300;
}

function requireOk(response, action) {
    if (!succeeded(response)) {
        fail(`${action} 失败：HTTP ${response.status} ${response.body}`);
    }
    return response.json("data");
}

// 准备压测账号：首次运行注册，之后直接复用。每个账号准备一个收货地址并清空下单店铺的购物车。
function prepareUser(index) {
    const phone = `${PHONE_PREFIX}${String(index).padStart(11 - PHONE_PREFIX.length, "0")}`;
    const setupTag = { tags: { name: "setup" } };
    const registered = post(
        "/users",
        { phone, password: PASSWORD, nickname: `压测用户${index}` },
        null,
        { ...setupTag, responseCallback: http.expectedStatuses({ min: 200, max: 299 }, 409) },
    );
    // 409 表示账号在之前的压测中已经注册过，直接复用。
    if (!succeeded(registered) && registered.status !== 409) {
        fail(`注册 ${phone} 失败：HTTP ${registered.status} ${registered.body}`);
    }

    const login = post(
        "/auth/login",
        { role: "CUSTOMER", account: phone, password: PASSWORD },
        null,
        setupTag,
    );
    requireOk(login, `登录 ${phone}`);
    const token = login.cookies.ELM_AUTH && login.cookies.ELM_AUTH[0].value;
    if (!token) {
        fail(`登录 ${phone} 没有返回 ELM_AUTH`);
    }

    let addresses = requireOk(get("/addresses", token, setupTag), "查询地址");
    if (!addresses || addresses.length === 0) {
        requireOk(
            post(
                "/addresses",
                {
                    consignee: `压测用户${index}`,
                    phone,
                    region: "演示市演示区",
                    addressDetail: "压测路 1 号",
                    label: "公司",
                    isDefault: 1,
                },
                token,
                setupTag,
            ),
            "新增地址",
        );
        addresses = requireOk(get("/addresses", token, setupTag), "查询地址");
    }

    http.del(`${API}/cart-items?shopId=${ORDER_SHOP_ID}`, null, {
        ...jsonHeaders(token),
        ...setupTag,
    });
    return { phone, token, addressId: addresses[0].id };
}

export function setup() {
    const users = [];
    for (let index = 0; index < USER_COUNT; index++) {
        users.push(prepareUser(index));
    }
    return { users, startedAt: new Date().toISOString() };
}

function browse(user) {
    const shopId = BROWSE_SHOPS[Math.floor(Math.random() * BROWSE_SHOPS.length)];
    // 与顾客打开店铺页时前端发出的请求一致：店铺列表、店铺详情、菜品分类、菜品列表。
    const pages = [
        ["/shops?page=1&pageSize=10", "GET /shops"],
        [`/shops/${shopId}`, "GET /shops/{id}"],
        [`/shops/${shopId}/categories?type=1`, "GET /shops/{id}/categories"],
        [`/shops/${shopId}/products?page=1&pageSize=20`, "GET /shops/{id}/products"],
    ];
    const responses = http.batch(
        pages.map(([path, name]) => [
            "GET",
            `${API}${path}`,
            null,
            { ...jsonHeaders(user.token), tags: { name } },
        ]),
    );
    check(responses, {
        "浏览请求全部成功": (all) => all.every(succeeded),
    });
}

function placeAndCancelOrder(user) {
    const added = post(
        "/cart-items",
        { itemType: 1, productId: ORDER_DISH_ID, quantity: 1 },
        user.token,
        { tags: { name: "POST /cart-items" } },
    );
    if (!check(added, { "加购成功": succeeded })) {
        return;
    }

    const created = post(
        "/orders",
        { shopId: ORDER_SHOP_ID, paymentMethod: 1, addressId: user.addressId, remark: "压测订单" },
        user.token,
        { tags: { name: "POST /orders" } },
    );
    if (!check(created, { "下单成功": succeeded })) {
        // 下单失败时清掉购物车，避免下一次迭代的数量越加越多。
        http.del(`${API}/cart-items?shopId=${ORDER_SHOP_ID}`, null, {
            ...jsonHeaders(user.token),
            tags: { name: "DELETE /cart-items" },
        });
        return;
    }
    ordersCreated.add(1);

    const orderId = created.json("data.id");
    const cancelled = post(`/orders/${orderId}/cancel`, { reason: "压测自动取消" }, user.token, {
        tags: { name: "POST /orders/{id}/cancel" },
    });
    check(cancelled, { "取消成功": succeeded });
}

export default function (data) {
    // 同一级内每个 VU 编号连续且不超过账号数，取模后不会有两个 VU 同时操作同一个购物车。
    const user = data.users[(exec.vu.idInTest - 1) % data.users.length];
    if (Math.random() * 100 < ORDER_PERCENT) {
        placeAndCancelOrder(user);
    } else {
        browse(user);
    }
}

function metricValue(data, name, scenario, stat) {
    const metric = data.metrics[`${name}{scenario:${scenario}}`];
    if (!metric || metric.values[stat] === undefined) {
        return 0;
    }
    return metric.values[stat];
}

function round(value, digits = 2) {
    const factor = 10 ** digits;
    return Math.round(value * factor) / factor;
}

function summarizeSteps(data) {
    return STEPS.map((targetRate, index) => {
        const scenario = stepName(index);
        const requests = metricValue(data, "http_reqs", scenario, "count");
        const iterations = metricValue(data, "iterations", scenario, "count");
        const dropped = metricValue(data, "dropped_iterations", scenario, "count");
        const orders = metricValue(data, "orders_created", scenario, "count");
        const errorRate = metricValue(data, "http_req_failed", scenario, "rate");
        const p95 = metricValue(data, "http_req_duration", scenario, "p(95)");
        const planned = targetRate * STEP_SECONDS;
        const delivered = planned > 0 ? iterations / planned : 0;
        const passed =
            requests > 0 &&
            p95 <= SLO_P95_MS &&
            errorRate <= SLO_ERROR_RATE &&
            delivered >= SLO_DELIVERY_RATIO;
        return {
            step: index + 1,
            target_actions_per_second: targetRate,
            qps: round(requests / STEP_SECONDS),
            tps: round(orders / STEP_SECONDS),
            p50_ms: round(metricValue(data, "http_req_duration", scenario, "med")),
            p95_ms: round(p95),
            p99_ms: round(metricValue(data, "http_req_duration", scenario, "p(99)")),
            error_rate: round(errorRate, 6),
            delivered_ratio: round(delivered, 4),
            dropped_iterations: dropped,
            passed,
        };
    });
}

export function handleSummary(data) {
    const steps = summarizeSteps(data);
    // 取通过 SLO 的级别里 QPS 最高的一级。一级都没通过时记为空值，折线上会断开，提醒这一版有问题。
    const best = steps
        .filter((step) => step.passed)
        .reduce((top, step) => (top === null || step.qps > top.qps ? step : top), null);
    const summary = {
        testid: __ENV.TESTID || null,
        scenario: SCENARIO_NAME,
        base_url: BASE_URL,
        started_at: data.setup_data ? data.setup_data.startedAt : null,
        finished_at: new Date().toISOString(),
        slo: [
            `p95<=${SLO_P95_MS}ms`,
            `error<=${SLO_ERROR_RATE * 100}%`,
            `delivered>=${SLO_DELIVERY_RATIO * 100}%`,
        ].join(", "),
        parameters: {
            steps: STEPS,
            step_seconds: STEP_SECONDS,
            warmup_seconds: WARMUP_SECONDS,
            order_percent: ORDER_PERCENT,
            user_count: USER_COUNT,
            order_shop_id: ORDER_SHOP_ID,
            order_dish_id: ORDER_DISH_ID,
        },
        best,
        steps,
    };

    const lines = [
        "",
        `压测场景 ${SCENARIO_NAME}，SLO：${summary.slo}`,
        "级别  目标动作/秒      QPS      TPS   P95(ms)   P99(ms)   错误率   结果",
    ];
    for (const step of steps) {
        lines.push(
            [
                String(step.step).padStart(4),
                String(step.target_actions_per_second).padStart(12),
                String(step.qps).padStart(8),
                String(step.tps).padStart(8),
                String(step.p95_ms).padStart(9),
                String(step.p99_ms).padStart(9),
                `${round(step.error_rate * 100, 2)}%`.padStart(8),
                step.passed ? "  通过" : "  未通过",
            ].join(" "),
        );
    }
    lines.push(best ? `最高可承受 QPS：${best.qps}（第 ${best.step} 级）` : "没有任何一级满足 SLO");
    lines.push("");

    return {
        stdout: lines.join("\n"),
        [RESULT_FILE]: JSON.stringify(summary, null, 2),
    };
}
