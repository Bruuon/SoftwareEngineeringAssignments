# AI 导购点餐助手设计与实现说明

## 从哪里进入

顾客登录后可以从页头的「点餐助手」进入独立页面，也可以在浏览店铺时打开右下角的「点餐助手」。独立页地址是 `/customer/assistant`。在店铺详情页打开抽屉时，助手会携带当前店铺编号，顾客可以直接问「这家店有什么不辣的菜」。

助手能查询菜单、购物车和红包，估算应付金额并给出推荐卡片。顾客点击卡片才会加购或领券。结算页由顾客选择地址、红包和支付方式，提交订单时交易服务重新校验价格、库存与优惠资格。

## 配置百炼

导购只向百炼北京地域的 `qwen4-max` 发送文本和工具定义。这个模型可以根据顾客的问题查询菜单，再用查询结果回答。模型和地域固定在服务端，旧配置中的 `DASHSCOPE_MODEL` 和 `DASHSCOPE_BASE_URL` 不再生效。

使用新账号前，在百炼北京地域的「免费额度」页面确认该模型仍有余额，并为它开启「免费额度用完即停」。保持开关开启。额度由百炼按账号管理，额度用尽或过期时服务会提示导购已暂停。导购不会尝试其他模型。

在仓库根目录的本地 `.env` 文件中设置 `DASHSCOPE_API_KEY`。留空时服务仍可启动，顾客提问时页面会提示配置密钥。首次运行时执行 `docker compose up -d --build`。已有部署请沿用原 Compose 项目名和数据卷。单独更换密钥后执行 `docker compose up -d --no-deps --force-recreate elm-agent-service`。

在 IntelliJ 或终端直接运行时，为 Java 进程设置相同的密钥环境变量，并确保它能访问 Nacos、网关和下游服务。单次模型调用默认超时 30 秒，可通过 `DASHSCOPE_TIMEOUT_SECONDS` 调整。

## 服务与对象怎样协作

一次对话可能多次等待模型返回，再读取多个微服务的数据。将这部分工作放到独立的 `elm-agent-service`，可以单独设置模型连接、并发资源和超时，订单服务的支付事务也无需等待推理。网关发布 `/api/v1/agent/**`。网关验证登录凭据，助手接口检查顾客角色，Feign 调用沿用请求身份。查询购物车与红包时，下游依据顾客身份确定数据归属。

| 工具名称 | 数据来源与用途 |
| --- | --- |
| `search_shops_and_menu` | 从店铺服务读取营业店铺、在售菜品、套餐及口味。按关键词、忌口、预算和配送费筛选，通用检索限制每次送给模型的结果数量 |
| `list_available_coupons` | 从红包服务取得当前顾客的未使用红包与尚可领取的模板，将模板的金额从分换算为元 |
| `simulate_best_deal` | 按真实单价和数量计算小计、起送差额、配送费及可用优惠。比较原组合和额外添加一道同店商品的方案，优先返回达到起送价、预计实付较低的方案 |
| `inspect_current_cart` | 读取当前顾客按店铺分组的购物车，可限定某家店查看商品和距离起送价的差额 |
| `propose_quick_actions` | 将推荐内容组织为菜品、组合、领券或店铺跳转卡片。实际加购和领券由前端在顾客确认后调用原业务接口 |
| `lookup_platform_rules` | 按主题查询起送与结算、红包使用与膨胀补发、积分抵扣、钱包及订单取消规则 |

菜单检索先排除闭店、下架、售罄、超预算和命中忌口的商品，并按需过滤收配送费的店铺。关键词在各字段内单独匹配，优先级依次为菜品或套餐名称完全相同、名称包含关键词、描述或口味命中、仅店名命中。店铺按店内最佳匹配排序，同分或关键词为空时沿用原有顺序。最多返回 12 家店，每店最多 20 件商品。跳转卡片和检索证据按返回顺序生成。

开启 `includeContexts` 时，同一轮内工具名、证据编号和文本均相同的证据只返回一次。如果同一商品的价格发生变化，两条证据都会保留。工具调用记录和运行指标仍按实际调用次数统计。

通用规则依据交易服务的 `Checkout`、`OrderCheckoutService` 和红包服务的 `FreeDeliveryRule`、`CategoryRule`、`DiscountRule`。

每个主题对应一条完整规则，门槛、计算方法和上限放在同一条中。模型从工具声明的十五个主题中选择，工具按主题精确查表，当前规模无需向量模型。比如“买饮料能凑主食券门槛吗”查询 `category_coupon`，只有指定品类计入门槛。“33.33 元打八折能省多少”查询 `discount_coupon`，达到门槛且未触及封顶时，优惠 6.666 元向下取整到 6.66 元。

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
    AvailableCouponsTool ..|> AgentTool
    BestDealSimulatorTool ..|> AgentTool
    InspectCartTool ..|> AgentTool
    QuickActionsTool ..|> AgentTool
    PlatformRulesTool ..|> AgentTool
    class LlmChatPort {
        <<interface>>
        complete(messages, tools)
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

模型协议的联调使用本机模拟服务。测试让模型先返回报价工具调用，助手按菜单计算出 39 元，再将结果传回模拟服务生成回答。真实百炼账号的联网推理仍需在部署时配置有效密钥后验证。
