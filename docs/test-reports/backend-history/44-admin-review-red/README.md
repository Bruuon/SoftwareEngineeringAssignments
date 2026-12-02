# 44 管理员审核接口改为 /review + 接口层覆盖补齐（红灯）

## 红灯部分：审核接口 URI 改造

`AdminControllerSliceTest` 5 条失败，全部是 404——测试按新契约 `POST /api/v1/admin/merchants/{id}/review`、`POST /api/v1/admin/shops/{id}/review` 编写，此时 Controller 还是旧的 `POST /admin/merchants/{id}`、`POST /admin/shops/{id}`：

- `reviewMerchant_passesApproveStatus` expected 200 but was 404
- `reviewMerchant_passesRejectReason` expected 200 but was 404
- `reviewMerchant_returns403WhenNotAdmin` expected 403 but was 404
- `reviewShop_passesStatusAndReason` expected 200 but was 404
- `reviewShop_returns403WhenNotAdmin` expected 403 but was 404

改造理由：审核是状态变更而非创建资源，对资源本身 POST 看不出意图；作业接口规范明确允许业务动作用动作型子资源 POST。

## 补覆盖部分：不存在红灯

`ShopControllerSliceTest`（11 条）、`ShopBrowseControllerSliceTest`（4 条）、`MerchantOrderControllerSliceTest`（7 条）与 `MerchantServiceTest` 新增的 13 条分支用例，针对的都是已经实现并通过 Service 层测试的代码，是回补接口层与分支覆盖，因此写完即绿，本目录中它们的报告为绿色。这一点如实记录，不伪造红灯。

补的是 JaCoCo 报告里的四个低覆盖类：`ShopController` 3.7%、`AdminController` 4.8%、`MerchantOrderController` 7.1%、`ShopBrowseController` 20%，以及 `MerchantServiceImpl` 72.3%（`auditMerchant`、`getMerchantInfo` 整段未覆盖）。
