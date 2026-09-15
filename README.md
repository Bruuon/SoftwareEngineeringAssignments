# eleme-lite

轻量级多商家外卖服务平台（仿饿了么）——软件工程中级实践课程项目。Spring Boot + MyBatis-Plus 多模块后端，Vue 3 前端，全程 TDD 测试优先开发。

## 文档索引

| 文档 | 内容 |
| --- | --- |
| [部署文档](docs/部署文档.md) | 环境准备、数据库初始化、前后端部署与验证 |
| [项目说明文档](docs/项目说明文档.md) | 技术栈、模块结构、功能清单、本地启动与测试命令、接口约定 |
| [数据库设计文档](docs/数据库设计文档.md) | 17 张表清单、命名规范、关键设计决策、迁移脚本 |
| [TDD 测试报告](docs/TDD测试报告.md) | 测试统计、覆盖率、集成测试、报告归档索引 |
| [需求迭代变更记录](docs/需求迭代变更记录.md) | 阶段二、三每次需求变更的设计与影响面 |
| [团队分工与开发日志](docs/团队分工与开发日志.md) | 分工、贡献统计、开发时间线 |
| [软件需求规格说明书](docs/轻量级多商家外卖服务平台——软件需求规格说明书.pdf) | SRS 全文（源文件 `docs/elm.tex`） |
| [database-design.md](docs/database-design.md) | 数据库设计详版（V0.5，2026-09-07 基线，不含红包域） |

## 快速开始

```bash
# 1. 建库并执行 elm-app/src/main/resources/sql/schema.sql 与 seed.sql
#    集成测试另需 eleme_lite_test 库
# 2. 后端
mvn clean install -DskipTests
mvn -pl elm-app spring-boot:run -DDB_PASSWORD=你的密码     # http://localhost:8080
# 3. 前端
cd frontend && npm install && npm run dev                   # http://localhost:5173
# 4. 测试
mvn clean test -DDB_PASSWORD=你的密码                       # 后端
cd frontend && npm run test                                 # 前端
```

## 模块结构

```
elm-common   通用层：统一返回、全局异常、枚举、登录过滤器
elm-account  账号域：顾客、商家、管理员、收货地址
elm-shop     店铺域：店铺、分类、菜品、套餐
elm-coupon   红包域：模板、发放、优惠引擎、膨胀、召回
elm-trade    交易域：购物车、订单、商家接单
elm-app      启动与装配、管理员接口、集成测试
frontend     Vue 3 前端：顾客端 / 商家端 / 管理端
```
