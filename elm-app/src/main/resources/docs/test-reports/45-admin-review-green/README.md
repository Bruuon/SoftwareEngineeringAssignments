# 45 管理员审核接口改为 /review + 接口层覆盖补齐（绿灯）

`mvn clean test` 全绿：**54 个测试类、754 条用例，0 失败 0 错误 0 跳过**（完整输出见 `docs/test-logs/2026-09-15-mvn-clean-test.txt`）。

## 改动

**接口**：`POST /api/v1/admin/merchants/{id}` → `POST /api/v1/admin/merchants/{id}/review`，`POST /api/v1/admin/shops/{id}` → `POST /api/v1/admin/shops/{id}/review`。前端 `MerchantAuditView.vue`（2 处）与 `ShopAuditView.vue`（1 处）同步改调用。Service 层零改动。

**新增测试类 4 个、补充用例若干**：

| 测试类 | 条数 | 覆盖目标 |
| --- | --- | --- |
| `AdminControllerSliceTest` | 14 | 商家/店铺列表与审核、账号停用启用、越权与 404 |
| `ShopControllerSliceTest` | 11 | 建店、改店、店铺列表、临时闭店、恢复营业及其越权分支 |
| `MerchantOrderControllerSliceTest` | 7 | 本店订单列表、派送、完成及其越权分支 |
| `ShopBrowseControllerSliceTest` | 4 | 顾客店铺列表与详情、店铺不可见返回 404 |
| `UserControllerSliceTest` | 2 | 过滤器被绕过时 Controller 的兜底 401 |
| `MerchantServiceTest` | +13 | `auditMerchant` 全分支、`getMerchantInfo`、启停的空参与不存在分支 |
| `CategoryControllerTest` | +6 | 分类修改与删除接口（此前无接口层测试） |
| `ProductControllerTest` | +1 | 商家访问别人店铺商品列表时降级为顾客视角 |

## 覆盖率变化（JaCoCo 聚合）

| 指标 | 改前 | 改后 |
| --- | --- | --- |
| 行 | 92.7% | 96.3% |
| 分支 | 79.7% | 83.7% |
| 指令 | 92.4% | 95.8% |

补齐的五个类：`ShopController` 3.7% → 100%、`AdminController` 4.8% → 100%、`MerchantOrderController` 7.1% → 100%、`ShopBrowseController` 20% → 100%、`MerchantServiceImpl` 72.3% → 100%。顺带发现并补齐 `CategoryController` 41.2% → 100%、`UserController` 69.2% → 100%、`ProductController` 92% → 100%。

除 `CouponTemplateController`（97.0%）外，全部 Controller 行覆盖 100%。
