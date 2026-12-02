# TDD 测试报告

虚拟钱包第 48 至 53 轮的红灯与绿灯报告、提交号及全仓覆盖率见[虚拟钱包设计与实现说明](虚拟钱包设计与实现说明.md)。

本文记录原单体版本的测试及覆盖率。当前微服务的验证方式和结果见[微服务重构与代码质量说明](微服务重构与代码质量说明.md)。

数据来源：2026-09-15 最近一次 `mvn clean test` 的完整输出（归档在 `docs/test-logs/2026-09-15-mvn-clean-test.txt`）、其 surefire 报告与 JaCoCo 聚合报告。

## 一、执行流程

每个功能按"红灯 → 提交 → 绿灯 → 提交"推进：

1. 先写测试（正常 / 异常 / 边界），只补让代码能编译的占位（DTO、实体、接口、空方法）；
2. 跑一遍确认全红，把 surefire XML 归档到 `test-reports/NN-xxx-red/`；
3. 提交，commit message 前缀 `test:`；
4. 再写实现让测试转绿，归档 `NN-xxx-green/`，提交 `feat:`。

git 历史里成对的 `test:` / `feat:` 提交就是测试早于业务代码的证据。

## 二、测试统计

**后端 58 个测试类、796 条用例，0 失败 0 错误 0 跳过，全量耗时约 6 分钟。**

| 模块 | 测试类 | 用例 | 覆盖内容 |
| --- | --- | --- | --- |
| elm-common | 5 | 24 | 统一返回、分页参数、全局异常、登录过滤器、上下文 |
| elm-account | 4 | 92 | 注册登录、个人信息、商家入驻与审核治理、收货地址 |
| elm-shop | 8 | 204 | 分类、菜品与口味、套餐、店铺状态与配送配置、店铺变更审核 |
| elm-trade | 3 | 94 | 购物车、订单创建与查询、商家接单派送 |
| elm-coupon | 11 | 134 | 模板、发放、优惠规则、膨胀策略、出资分摊、过期召回 |
| elm-app | 27 | 248 | Controller 切片测试 + 真库集成测试 |

**前端 21 个测试文件、152 条用例，全部通过**（Vitest + @vue/test-utils，`npm run test`）。

集成测试（`elm-app/src/test/java/elm/it/`，5 个类）跑在真实 MySQL `eleme_lite_test` 上，完整容器 + 过滤器链全开，每条用例事务回滚：`CartIT`、`OrderIT`、`OrderRollbackIT`（明细插入失败时订单回滚、购物车不被清空）、`CouponIT`、`CouponConcurrencyIT`（20 人抢 5 张不超发、同券并发核销只成功一单、并发膨胀只涨一次）。

## 三、覆盖率

JaCoCo 聚合报告 `elm-app/target/site/jacoco-aggregate/index.html`。统计范围已排除实体、DTO、VO、常量、配置、Mapper 接口等无逻辑代码，只算真正有分支的业务代码：

| 口径（作业《八、客观量化验收标准》） | 行 | 分支 | 方法 | 目标 |
| --- | --- | --- | --- | --- |
| 核心业务接口（Controller 层） | **100%** (238/238) | **100%** (108/108) | **100%** (86/86) | 100% ✅ |
| 关键业务方法（ServiceImpl 层） | 96.5% (1744/1808) | 83.8% | 98.9% | ≥90% ✅ |
| 后端整体 | 96.5% (2261/2342) | 83.7% | 97.0% | >95% ✅ |

复核命令：`python3 docs/tools/acceptance-metrics.py`（只读 JaCoCo 与 surefire 原始报告，不做加权）。

**17 个 Controller 的行覆盖与分支覆盖全部 100%**——异常、权限、空值等边界分支逐条覆盖，作业要求的"边界场景全覆盖"已达成。Service 层核心类：`MerchantServiceImpl` 100%、`DishServiceImpl` 97.6%、`OrderServiceImpl` 95.1%、`CartServiceImpl` 94.7%、`SetmealServiceImpl` 94.4%、`ShopServiceImpl` 89.1%，红包模块方法覆盖 100%。

## 四、已知缺口

| 类 | 说明 |
| --- | --- |
| Service 层分支 83.8% | 参数组合的少数异常路径未穷举，行覆盖已 96.5% |
| `TaskRules` / `PageResult` | 供扩展预留、当前无人调用的重载方法 |

分支覆盖 83.7% 低于行覆盖，缺口集中在上述 Service 的参数组合分支。前端管理端与登录注册相关的几个视图仍以手工验收为主，没有组件测试。

## 五、报告与日志归档

| 位置 | 内容 |
| --- | --- |
| `docs/test-logs/2026-09-15-mvn-clean-test.txt` | 最近一次全量 `mvn clean test` 的完整输出（测试日志） |
| `docs/test-reports/backend-history/` | 后端主线 50 个目录（编号 01–45 的红/绿灯 surefire XML） |
| `docs/test-reports/` | M3 分类、M4 商品模块的红/绿灯与回归记录 5 个目录（文本格式） |
| `frontend/docs/test-reports/` | 前端 21 个目录（编号 01–11 的红/绿灯 Vitest 报告） |

后端编号对应迭代顺序：01–02 通用层与用户，03–12 购物车/订单/地址，13–16 配置与 SRS 对齐，17–18 集成测试，19–28 红包模板/引擎/接口/膨胀，29–43 阶段二三的需求变更（CR-1 出资分摊、套餐 CRUD、CR-6 过期召回、起送价与配送费、CR-2 免配送费券、CR-4 任务制膨胀、模板列表、CR-8 商家店铺红包），44–45 审核接口 URI 改造与接口层覆盖补齐。

已知瑕疵：后端 `01-common-red`、`02-user-red` 与前端 `01-request-response-red` 只归档了红灯，对应绿灯报告缺失；后端 `13`、`14` 两个编号各被配置与套餐两条线重复使用。
