# 需求迭代变更记录

> 作业 §四 阶段二：模拟企业需求临时变更，考察架构能否以小改动吸收。
> 每条变更记录：变更内容、触及文件、新增测试、回归结果。数字在绿灯提交后回填。

## CR-1 红包费用分摊（2026-09-15）

**变更内容**：红包优惠由"平台全额出资"改为"平台与商家分摊"——优惠 ≤ 5 元由商家全额承担；> 5 元商家承担 5 元、其余由平台承担。每笔核销需记录两方各承担多少。

**设计**：出资规则独立成 `CostSharePolicy` 策略接口，`CappedMerchantSharePolicy` 实现，封顶额走配置 `elm.coupon.cost-share.merchant-cap-yuan`（配 0 即退回平台全担）。核销代码只调 `split()`，不自己算。流水表 `coupon_logs.platform_share / merchant_share` 两列在 v1 就预留了，无需改表。

**触及文件**：主代码 4 个——新增 `policy/CostSharePolicy`、`policy/CostShare`、`policy/CappedMerchantSharePolicy` 3 个文件；**修改仅 1 个**：`CouponUsageServiceImpl.use()` +9 / −3 行。数据库零改动。

**新增测试**：`CostSharePolicyTest` 5 条 + `CouponUsageServiceImplTest.use_delegatesCostSplitToPolicy` 1 条；原有 `use_marksUsedAndWritesLog`、`CouponIT.order_withCoupon_settlesAndLogs` 两条按新规则改期望值（平台 12.00 → 平台 7.00 / 商家 5.00）。

**回归结果**：`mvn clean test` 546 条全绿。红灯报告 `test-reports/29-cr1-cost-share-red/`，绿灯 `30-cr1-cost-share-green/`。

**提交**：`06c6c90 test:` → 绿灯提交见下一条。

## CR-6 新人红包过期召回（2026-09-15）

**变更内容**：新人红包全部过期满 7 天、期间一单未下的顾客，自动补发一张"回归红包"（面额更大、有效期更短）。每人只召回一次。

**设计**：
- 新增 `CouponRecallService`，定时任务 `NewcomerRecallJob` 每天凌晨 3 点调用；另有管理员手动触发接口 `POST /api/v1/coupon-recalls` 供验收。
- "顾客是否下过单"通过端口 `CustomerActivityPort` 询问，接口定义在 coupon 模块、由 trade 模块的 `OrderHistoryAdapter` 实现——**依赖方向不变**（trade → coupon），红包模块不认识订单表。
- 候选人与防重发都靠已有的幂等键：新人券 `requestId = REGISTER:{userId}:{templateId}`，回归券 `RECALL:{userId}`。**无新表、无新列**。
- 回归模板 id、宽限天数、cron 全部走配置。

**触及文件**：主代码新增 6 个（`port/CustomerActivityPort`、`service/CouponRecallService` + impl、`job/NewcomerRecallJob`、`controller/CouponRecallController`、trade 侧 `OrderHistoryAdapter`）；**修改已有文件仅 1 个**：启动类加 `@EnableScheduling` 一行。数据库零改动。

**新增测试**：`CouponRecallServiceImplTest` 9 条、`OrderHistoryAdapterTest` 2 条、`CouponRecallControllerSliceTest` 2 条、`CouponIT` 2 条真库用例，共 15 条。

**回归结果**：`mvn clean test` 601 条全绿。红灯报告 `test-reports/33-cr6-recall-red/`，绿灯 `34-cr6-recall-green/`。

## B3 店铺起送价与配送费（2026-09-15，代队友 B 完成）

**变更内容**：店铺可配置起送价与配送费；商品总额低于起送价不可下单并提示还差多少；配送费在下单时定格进订单并计入应付；红包只抵商品金额，不抵配送费；购物车分组与顾客端店铺列表带出这两项供前端提示凑单。

**设计**：`shops` 加 `min_order_amount / delivery_fee` 两列，`orders` 加 `delivery_fee` 快照列（迁移脚本 `003`）。应付公式扩为 `amount − discount + deliveryFee`。红包快照 `OrderSnapshot` 新增 `deliveryFee` 字段但现有四种规则不读它——这是给 CR-2 免配送费券预留的作用对象。

**触及文件**：主代码修改 8 个（`Shop` 实体、`ShopUpdateDTO` / `ShopListItemDTO` / `ShopResponseDTO`、`ShopServiceImpl` 更新与两处映射、`Order` / `OrderVO` / `CartShopGroupVO`、`OrderServiceImpl` 起送校验与应付公式、`CartServiceImpl` 分组带费用、`OrderSnapshot` 加 `deliveryFee`）；无新增文件。数据库：`shops` +2 列、`orders` +1 列（迁移 `003`）。

**新增测试**：`ShopDeliveryConfigTest` 4 条、`OrderServiceImplTest` 5 条、`CartServiceImplTest` 1 条、`OrderIT` 1 条真库用例，共 11 条；`OrderControllerSliceTest` 一条改期望。

**回归结果**：`mvn clean test` 612 条全绿。红灯报告 `test-reports/35-delivery-fee-red/`，绿灯 `36-delivery-fee-green/`。

## CR-2 免配送费红包 T5（2026-09-15）

**变更内容**：新增一种红包类型，优惠作用对象从"商品金额"变为"配送费"。面额 0 表示全免，否则最多减面额；门槛仍按商品金额算（"满 20 免运费"）。

**设计**：
- 新增 `FreeDeliveryRule` 一个策略类，注册表自动收集，**四种老规则一行不动**。
- `Evaluation` 增加 `target`（ITEMS / DELIVERY），使用服务按作用对象封顶（配送费券按配送费封顶，不再被商品金额截断）。
- 交易模块**零改动**：应付公式 `amount − discount + deliveryFee` 本就与作用对象无关，`OrderServiceImplTest` 新增的免运费用例在红灯阶段即通过，证明了这一点。
- 前端通过 `CouponOptionVO.target` 知道把折扣画在哪一行。

**触及文件**：coupon 模块新增 `rule/FreeDeliveryRule` 1 个；修改 `CouponType`（加常量）、`Evaluation`（加 target）、`CouponOption` / `CouponOptionVO`（透出 target）、`CouponUsageServiceImpl`（按作用对象封顶）、`CouponTemplateServiceImpl`（T5 允许面额 0）。**四种老规则零改动。** trade 模块修改 1 处：`couponOptions()` 的快照补上配送费（下单 `create()` 已带，评估接口漏了，集成测试抓出来的）。数据库：`coupon_templates` 的 CHECK 约束放开到类型 5（迁移 `004`）——建表时把类型枚举写死进 CHECK 是个教训。

**新增测试**：`CouponRuleTest` 6 条、`CouponUsageServiceImplTest` 1 条、`CouponTemplateServiceImplTest` 1 条、`OrderServiceImplTest` 1 条（红灯阶段即绿，证明交易模块无需改动）、`CouponIT` 1 条真库用例，共 10 条。

**回归结果**：`mvn clean test` 626 条全绿。红灯报告 `test-reports/37-cr2-free-delivery-red/`，绿灯 `38-cr2-free-delivery-green/`。

**顺带修的测试缺陷**：`CouponIT.claimAndGetCode` 原用正则从响应里抠券码，`getContentAsString()` 默认 ISO-8859-1 解码，中文"免"的 UTF-8 字节含 0x85（Java 正则 `.` 视为换行）导致匹配截断。改为 UTF-8 + Jackson 解析。

## CR-4 任务制膨胀（2026-09-15）

**变更内容**：膨胀由"随机增幅"改为可在"随机 / 任务"两种模式间二选一。任务模式下，完成指定任务（如浏览 3 家店铺 +2 元、分享 +3 元、连续登录 2 天 +5 元）获得固定增幅，同一任务每张券只能用一次。上限截断、次数、有效期收紧、幂等、并发规则两种模式共用。

**设计**：
- 新增 `InflateStrategy` 策略接口，`RandomInflateStrategy`（原逻辑搬入）与 `TaskInflateStrategy` 两个实现，`InflateStrategyRegistry` 按模板的 `inflate_mode` 分发。`CouponInflateService` 只把"涨多少"委托出去，其余规则不动。
- 任务与增幅是模板上的 JSON 配置（`inflate_task_rules`），运营可配任意任务名，不写死三种。
- 流水加 `task_type` 列，既做"同任务只用一次"的判定，也留审计。
- **已知取舍**：任务是否真完成由前端上报，服务端只保证不重复计次；浏览计数、登录天数的真实核验需要账号/店铺模块配合，留作后续通过端口接入。

**触及文件**：新增 `inflate/InflateStrategy`、`RandomInflateStrategy`、`TaskInflateStrategy`、`InflateStrategyRegistry`、`constant/InflateMode`、`support/TaskRules` 6 个；修改 `CouponInflateServiceImpl`（"涨多少"改为委托策略，−随机源 +注册表）、`CouponTemplateServiceImpl`（按模式校验与存储）、`CouponController`（透传 taskType）、`CouponTemplate` / `CouponLog` 实体、`CreateTemplateDTO` / `InflateDTO` / `InflateResultVO` / `CouponVO` 各加字段。数据库：`coupon_templates` +2 列、`coupon_logs` +1 列（迁移 `005`）。膨胀的上限、次数、有效期、幂等、并发逻辑**一行未动**。

**新增测试**：`InflateStrategyTest` 8 条、`CouponInflateServiceImplTest` 5 条、`CouponTemplateServiceImplTest` 3 条、`CouponControllerSliceTest` 1 条、`CouponIT` 1 条真库用例，共 18 条；原有 16 条膨胀测试改为经由策略注册表注入随机源，断言不变。

**回归结果**：`mvn clean test` 644 条全绿。红灯报告 `test-reports/39-cr4-task-inflate-red/`，绿灯 `40-cr4-task-inflate-green/`。
