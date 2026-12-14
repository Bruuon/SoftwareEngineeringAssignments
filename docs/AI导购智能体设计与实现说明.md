# AI 导购点餐助手设计与实现说明

## 从哪里进入

顾客登录后可以从页头的「点餐助手」进入独立页面，也可以在浏览店铺时打开右下角的「点餐助手」。独立页地址是 `/customer/assistant`。在店铺详情页打开抽屉时，助手会携带当前店铺编号，顾客可以直接问「这家店有什么不辣的菜」。

助手能查询菜单、购物车和红包，估算应付金额并给出推荐卡片。顾客点击卡片才会加购或领券。结算页由顾客选择地址、红包和支付方式，提交订单时交易服务重新校验价格、库存与优惠资格。

## 配置百炼

导购推理向百炼北京地域的 `qwen4-max` 发送对话文本和工具定义，菜单与平台规则的语义向量检索调用同地域的 `text-embedding-v4`（默认 1024 维，可通过 `DASHSCOPE_EMBEDDING_MODEL` 与 `DASHSCOPE_EMBEDDING_DIMENSIONS` 调整）。对话模型和地域固定在服务端，旧配置中的 `DASHSCOPE_MODEL` 和 `DASHSCOPE_BASE_URL` 不再生效。

使用新账号前，在百炼北京地域的「免费额度」页面确认 `qwen4-max` 与 `text-embedding-v4` 仍有余额，并为它们开启「免费额度用完即停」。保持开关开启。额度由百炼按账号管理，额度用尽或过期时服务会提示导购已暂停。导购不会自动尝试其他付费模型。

在仓库根目录的本地 `.env` 文件中设置 `DASHSCOPE_API_KEY`。留空时服务仍可启动，顾客提问时页面会提示配置密钥。首次运行时执行 `docker compose up -d --build`。已有部署请沿用原 Compose 项目名和数据卷。单独更换密钥后执行 `docker compose up -d --no-deps --force-recreate elm-agent-service`。

在 IntelliJ 或终端直接运行时，为 Java 进程设置相同的密钥环境变量，并确保它能访问 Nacos、网关和下游服务。单次模型调用默认超时 30 秒，可通过 `DASHSCOPE_TIMEOUT_SECONDS` 调整。

## 服务与对象怎样协作

一次对话可能多次等待模型返回，再读取多个微服务的数据。将这部分工作放到独立的 `elm-agent-service`，可以单独设置模型连接、并发资源和超时，订单服务的支付事务也无需等待推理。网关发布 `/api/v1/agent/**`。网关验证登录凭据，助手接口检查顾客角色，Feign 调用沿用请求身份。查询购物车与红包时，下游依据顾客身份确定数据归属。

| 工具名称 | 数据来源与用途 |
| --- | --- |
| `search_shops_and_menu` | 从店铺服务读取营业店铺、在售菜品、套餐（含套餐内包含的菜品明细）及口味。先按营业状态、预算、免配送费和硬性忌口筛选，再使用百炼文本向量模型计算商品语义相似度，按全局相关度返回最匹配的商品 |
| `list_available_coupons` | 从红包服务取得当前顾客的未使用红包与尚可领取的模板，将模板的金额从分换算为元 |
| `simulate_best_deal` | 按真实单价和数量计算小计、起送差额、配送费及可用优惠。比较原组合和额外添加一道同店商品的方案，优先返回达到起送价、预计实付较低的方案 |
| `inspect_current_cart` | 读取当前顾客按店铺分组的购物车，可限定某家店查看商品和距离起送价的差额 |
| `propose_quick_actions` | 将推荐内容组织为菜品、组合、领券或店铺跳转卡片。实际加购和领券由前端在顾客确认后调用原业务接口 |
| `lookup_platform_rules` | 对结构化平台规则文档进行标题层级切分与向量语义检索（同时兼容按主题标识精确查询），覆盖起送与结算、红包使用与膨胀补发、积分抵扣、钱包及订单取消规则 |

## 文档语义切分与文本向量模型选型

### 1. 平台规则文档的结构化切分方案

平台通用规则集中在 `elm-agent-service/src/main/resources/knowledge/platform-rules.md` 维护，由 `MarkdownRuleChunker` 在服务启动时解析切分为独立的 `RuleChunk` 知识切片。为了避免传统固定字数硬切把费率数字（如 `0.05%`、`33.33 元`）拦腰截断，或把不同规则（如充值赠金与提现收回赠金）混进同一段导致向量语义互相干扰，切分器采取三项措施：

1. **按 Markdown 标题层级严格隔离不同规则**：以二级标题 `## 章节名` 和三级标题 `### 子主题 [topic]` 为硬边界，不同小节绝不合并到同一个切片内。
2. **超长段落按中文自然句末切分并保留相邻一句重叠**：单节正文在默认阈值（220 字）以内时保持为一条完整切片（编号形如 `rule:wallet_overdraft`）；当规则正文超过长度上限时，只在中文句号、分号、问号、感叹号或换行处断开，生成 `rule:<topic>#1`、`rule:<topic>#2` 等子切片，并自动把前一片末尾的 1 个完整句子带入下一片开头，防止“达到门槛后按面额抵扣”这类句子丢失前提条件。
3. **向向量化文本注入章节标题路径**：每个切片在送入文本向量模型前，自动在正文前拼接章节层级路径（例如 `【虚拟钱包与透支规则 > VIP 透支额度与计息还款】正文`），让短句在向量空间中也带有明确的业务归属；返回给大模型和离线评测的证据正文仍保持干净原文。

### 2. 百炼文本向量模型实测对比与选型

基于项目真实的 20 道营业菜单商品（含菜名、分类名、店铺简介、食材描述、套餐包含菜品及可选口味）和 15 类平台规则切片，我们对阿里云百炼平台免费额度内的文本向量模型 `text-embedding-v4` 与 `text-embedding-v3` 进行了实测对比（衡量前 5 条结果里是否包含相关商品的命中比例、前 5 条覆盖全部相关商品的召回比例、第一条相关商品排名的倒数均值，以及平台规则问题的首位命中比例）：

| 候选文本向量模型 | 向量维度 | 菜单模糊提问前 5 条命中比例 | 菜单模糊提问前 5 条召回比例 | 菜单第一条相关结果排名倒数均值 | 平台规则首位命中比例 | 正负样本相似度区分情况 |
| --- | --- | --- | --- | --- | --- | --- |
| `text-embedding-v4`（选定） | 1024 维 | **100.0%** (10/10) | **88.3%** | **0.758 – 0.800** | **100.0%** (15/15) | 规则正样本最低相似度约 `0.646`，未收录问题（如配送时长）最高仅 `0.480`，间隔清晰 |
| `text-embedding-v4` | 512 维 | 90.0% – 100.0% | 80.0% – 81.7% | 0.795 – 0.800 | 100.0% (15/15) | 压缩到 512 维后多目标菜品召回比例下降（如“想吃面条”漏召回黑椒牛柳意面） |
| `text-embedding-v3` | 1024 维 | 80.0% (8/10) | 75.0% | 0.662 | 100.0% (15/15) | 模糊口语场景（如“当小零食的鸡肉”“减脂高蛋白”）区分度明显弱于 v4 |
| `text-embedding-v3` | 512 维 | 80.0% (8/10) | 75.0% | 0.650 | 100.0% (15/15) | 背景相似度偏高（无关问句达 `0.580`），更容易混入无关结果 |

根据实测数据，服务端默认选定 **`text-embedding-v4`（1024 维）**，并在工程实现中加入三项稳定性保障：

- **自动分批请求**：百炼 `/compatible-mode/v1/embeddings` 接口单次请求最多只允许传入 10 条文本（超过 10 条会返回参数错误），`DashScopeEmbeddingClient` 自动按每批最多 10 条拆分请求并按原始顺序拼回结果。
- **紧凑 Base64 浮点传输**：请求指定 `encoding_format="base64"`，将单批 1024 维向量的响应体积压缩至约十余千字节并在本地按小端 32 位浮点数解码归一化，避免长 JSON 浮点文本在大批量传输时发生连接截断。
- **内存向量缓存与无密钥降级**：规则切片向量在首次查询时编码一次并常驻内存；菜单商品向量按“店铺编号 + 商品类型 + 商品编号”缓存，仅当商品描述、套餐明细或口味发生变更时才重新计算该商品向量，后续查询只需编码 1 条用户问题。未配置百炼密钥或网络临时异常时，两个检索工具均自动回退到词面匹配，不影响离线单元测试与基础查询。

### 3. 菜单与规则的检索流程

菜单检索先排除闭店、下架、售罄、超预算和命中忌口的商品，并按需过滤收配送费的店铺。开启向量检索且顾客给出搜索描述时，`SearchMenuTool` 计算问题向量与候选商品语义文本（菜名、分类、店铺特色、描述、套餐包含菜品、可选口味）的余弦相似度，过滤低于阈值（`0.30`）的无关项，按跨店全局相似度从高到低取前 8 道商品生成检索证据，并将命中店铺按店内最高相似度排序生成跳转卡片；未传搜索词或未配置向量服务时，按名称精确命中、名称包含、描述或分类及套餐明细命中、店名命中的优先级排序，最多返回 12 家店、每店最多 20 件商品。

开启 `includeContexts` 时，同一轮内工具名、证据编号和文本均相同的证据只返回一次。如果同一商品的价格发生变化，两条证据都会保留。工具调用记录和运行指标仍按实际调用次数统计。

通用规则依据交易服务的 `Checkout`、`OrderCheckoutService` 和红包服务的 `FreeDeliveryRule`、`CategoryRule`、`DiscountRule`。`lookup_platform_rules` 同时支持传入自然语言 `query`（按余弦相似度检索大于等于 `0.50` 的前 K 条规则切片，未收录问题如骑手配送时长因低于阈值直接返回 `found=false`）和传入枚举 `topic` 精确查表。

钱包充值赠金、提现手续费、透支利率和付款顺序分别对应 `wallet_recharge`、`wallet_withdrawal`、`wallet_overdraft` 和 `wallet_payment`。金额及费率来自 `deploy/mysql/init/05-wallet.sql` 的初始配置，实际规则由 `WalletRuleServiceImpl` 读取，扣款和计息逻辑见 `VirtualWallet`。助手无法读取个人余额或实时费率。

取消订单的条件和退回流程见 `OrderServiceImpl.cancel`。例如“钱包先扣什么？下单后还能取消吗？”需要分别查询 `wallet_payment` 和 `order_cancel`，沿用已有的多次工具调用，每次只传一个 `topic`。红包膨胀和新人券过期补发分别依据 `CouponInflateServiceImpl` 和 `CouponRecallServiceImpl`，任务增幅、回归模板及等待期以配置为准。

独立评测集 `benchmark/datasets/agent-rules-v1.jsonl` 包含 15 道单主题题、2 道组合题和 1 道个人余额拒答题。在 `benchmark` 目录运行现有 `agent-eval` 命令时追加 `--dataset datasets/agent-rules-v1.jsonl`。组合题检查召回率是否覆盖两个证据编号，拒答题检查是否明确说明能力限制。原 30 题基线保持不变。

例如，顾客问“用了红包还能用积分吗”，助手先查询 `coupon_and_points`，说明红包优惠先计算，剩余应付金额可再申请积分抵扣。具体抵扣金额以结算为准。评测请求设置 `includeContexts=true` 时，命中规则会返回 `rule:coupon_and_points` 这样的编号和规则原文。未收录的问题返回 `found=false`，不生成检索证据。

例如同店牛肉饭每份 18 元，两份共 36 元，配送费 3 元。单独使用免配送费券应付 36 元，使用满 30 减 5 券应付 34 元，使用无封顶的八折优惠应付 31.80 元。若另有可领的满 35 减 10 券，助手会给出 29 元的预计实付和领券入口。推荐只涉及当前候选商品、当前可用规则和本次查询到的库存。

```mermaid
classDiagram
    AgentController --> AgentServiceImpl
    AgentController --> ConversationStore
    AgentServiceImpl --> ConversationStore
    AgentServiceImpl --> AgentToolRegistry
    AgentServiceImpl --> LlmChatPort
    DashScopeOpenAiClient ..|> LlmChatPort
    AgentToolRegistry --> AgentTool
    SearchMenuTool ..|> AgentTool
    SearchMenuTool --> EmbeddingPort
    AvailableCouponsTool ..|> AgentTool
    BestDealSimulatorTool ..|> AgentTool
    InspectCartTool ..|> AgentTool
    QuickActionsTool ..|> AgentTool
    PlatformRulesTool ..|> AgentTool
    PlatformRulesTool --> EmbeddingPort
    PlatformRulesTool --> MarkdownRuleChunker
    DashScopeEmbeddingClient ..|> EmbeddingPort
    class LlmChatPort {
        <<interface>>
        complete(messages, tools)
    }
    class EmbeddingPort {
        <<interface>>
        embed(texts)
    }
    class AgentTool {
        <<interface>>
        name()
        description()
        parametersSchema()
        execute(arguments)
    }
```

`LlmChatPort` 将模型调用协议与业务编排分开，`DashScopeOpenAiClient` 负责请求序列化、工具定义、认证和错误转换。每个工具实现同一接口并作为 Spring 组件注册。编排服务通过注册表查找模型请求的工具，根据调用编号回填结果，再向模型请求下一步。这种逐步读取数据、观察结果、继续推理的过程常称为 ReAct。

```mermaid
sequenceDiagram
    actor C as 顾客
    participant UI as 顾客页面
    participant A as 导购服务
    participant M as 百炼模型
    participant B as 店铺、红包或交易服务
    C->>UI: 提问，可关联当前店铺
    UI->>A: 发送会话编号、问题和店铺编号
    A->>M: 发送系统说明、历史、问题及可用工具
    loop 至多五轮工具调用
        M-->>A: 返回工具名称、参数及调用编号
        A->>B: 使用顾客身份查询
        B-->>A: 返回菜单、红包或购物车数据
        A->>M: 回填对应工具结果
    end
    M-->>A: 给出回答
    A-->>UI: 回复、工具足迹和行动卡片
    C->>UI: 确认加购或领券
    UI->>B: 经网关提交实际操作
```

## 会话与接口

| 请求 | 作用 |
| --- | --- |
| `GET /api/v1/agent/status` | 获取配置状态、模型名称和四条建议问题 |
| `POST /api/v1/agent/sessions/{sessionId}/messages` | 提交 `message` 和可选的 `currentShopId`，返回回答、工具足迹和卡片 |
| `GET /api/v1/agent/sessions/{sessionId}/messages` | 查看当前顾客的这段对话 |
| `DELETE /api/v1/agent/sessions/{sessionId}` | 清除当前顾客的这段对话 |

会话按顾客编号和会话编号共同区分。历史从服务进程内存迁移到 Redis，同一 Redis 逻辑库内最多保存 1,000 段 Agent 会话，每段默认保留最近 16 条消息。超过容量后淘汰最久未使用的会话。一轮问答和历史裁剪一起写入，重新启动 Agent 后可以读取历史并续聊。同一 Agent 实例内仍对同一会话的回复和清空操作串行处理。

端到端核对时，使用同一顾客和会话发送一轮消息，再执行 `docker compose restart elm-agent-service`。重新打开对话应能看到历史，发送追问时模型应收到上一轮问答。存储集成测试可以接入本机专用的测试 Redis，设置 `AGENT_TEST_REDIS_PORT` 后执行 `mvn -pl elm-agent-service -am test`。测试不需要百炼密钥。

## 验证结果

导购功能上线阶段的全仓回归包括 98 个后端测试类、968 条用例，全部通过，零跳过。按项目验收脚本统计，所有控制器行、分支、方法覆盖率均为 100%，业务实现类行覆盖率为 96.4%，后端整体行覆盖率为 96.0%。前端 232 条测试全部通过，生产构建成功。

| 轮次 | 主要验证内容 | 通过报告 |
| --- | --- | --- |
| 54 | 营业菜单、实际库存和口味，红包金额与适用店铺，购物车差额，真实价格和用券结果 | [后端工具测试](test-reports/backend-history/54-agent-tools-and-ports-green/) |
| 55 | 百炼协议、真实 HTTP 往返、会话隔离与容量、连续调用和轮数限制 | [后端模型与会话测试](test-reports/backend-history/55-agent-orchestrator-dashscope-green/) |
| 56 | 网关路由、身份校验、请求验证、空密钥启动及 409 响应 | [后端接口测试](test-reports/backend-history/56-agent-api-gateway-green/) |
| 57 | 顾客双入口、店铺上下文、历史、按顾客操作加购或领券、原有页面回归 | [前端全量测试](../frontend/docs/test-reports/57-frontend-agent-assistant-green/TEST-vitest.xml) |
| 58 | 评测请求附带检索证据且不写入会话历史，回复、模型调用、token、工具调用和空检索计入运行指标 | [后端指标与证据测试](test-reports/backend-history/58-agent-metrics-evidence-green/) |
| 68 | 规则文档按标题层级与中文句界重叠切分、百炼文本向量分批请求与 Base64 解码、菜单及规则向量检索与缓存降级 | [后端文档切分与向量检索测试](test-reports/backend-history/68-agent-rag-chunking-embedding-green/) |

模型协议的联调使用本机模拟服务。测试让模型先返回报价工具调用，助手按菜单计算出 39 元，再将结果传回模拟服务生成回答。真实百炼账号的联网推理仍需在部署时配置有效密钥后验证。
