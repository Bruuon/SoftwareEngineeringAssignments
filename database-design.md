# 轻量级多商家外卖服务平台数据库设计说明

文档状态：数据库设计初稿

需求基线：SRS V1.2

决策状态：由组长兼后端业务与数据库负责人确定为当前开发基线，后续提交小组评审；如需求变化，通过版本记录调整。

说明：本文档不表示已经全体组员确认。本版本中标注为【当前版本已确定】的内容，作为当前开发和测试设计的基线。

## 1. 文档说明

本文档用于记录“轻量级多商家外卖服务平台”的数据库设计初稿，作为小组讨论、后续 TDD 任务拆分、接口设计和数据库实现的依据。

本文档不是建表脚本，不包含 SQL，不包含 Java 代码，不直接实现 Entity、Mapper、Service、Controller、测试或配置。后续如果需求、接口或测试设计发生变化，应先更新本文档和对应测试设计，再修改实现。

当前项目后端计划采用 Spring Boot、MyBatis/MyBatis-Plus、MySQL，接口统一使用 `/api/v1`，后端分层为：

```text

Controller -> Service -> Mapper/Dao -> MySQL

```

数据库设计应服务于课程项目的核心闭环：顾客注册登录、商家注册审核、店铺创建审核、店铺经营、商品浏览、购物车、下单、虚拟支付和订单履约。

## 2. 数据库设计范围

【当前版本已确定】当前核心数据库包含 13 张表，用于覆盖 SRS 中的主要业务对象。

| Java 实体 | 数据库表 | 作用 | 当前状态 |
| --- | --- | --- | --- |
| `User` | `users` | 顾客账号 | 当前开发基线 |
| `Merchant` | `merchants` | 商家账号及审核信息 | 当前开发基线 |
| `Admin` | `admins` | 平台管理员账号 | 当前开发基线 |
| `Shop` | `shops` | 店铺及经营状态 | 当前开发基线 |
| `Category` | `categories` | 店铺内菜品或套餐分类 | 当前开发基线 |
| `Dish` | `dishes` | 菜品 | 当前开发基线 |
| `DishFlavor` | `dish_flavors` | 菜品口味 | 当前开发基线 |
| `Setmeal` | `setmeals` | 套餐 | 当前开发基线 |
| `SetmealDish` | `setmeal_dishes` | 套餐与菜品关联 | 当前开发基线 |
| `AddressBook` | `address_books` | 顾客收货地址 | 当前开发基线 |
| `ShoppingCartItem` | `shopping_cart_items` | 顾客购物车条目 | 当前开发基线 |
| `Order` | `orders` | 订单 | 当前开发基线 |
| `OrderDetail` | `order_details` | 订单明细 | 当前开发基线 |

【当前版本已确定】SRS 中“菜品”和“商品”表示同一业务概念。后端实体统一使用 `Dish`，数据库表统一使用 `dishes`，不创建 `Product` 实体和 `products` 表。

【当前版本已确定】订单实体使用 Java 类名 `Order`、数据库表名 `orders`，不将 Java 实体命名为 `Orders`。

## 3. 数据库命名规范

【当前版本已确定】命名规范如下：

| 对象 | 命名方式 | 示例 |
| --- | --- | --- |
| Java 实体 | 单数、大驼峰 | `User`, `Merchant`, `OrderDetail` |
| 数据库表 | 复数、小写下划线 | `users`, `shopping_cart_items` |
| 数据库字段 | 小写下划线 | `created_at`, `merchant_id` |
| Java 属性 | 小驼峰 | `createdAt`, `merchantId` |
| 主键字段 | 统一使用 `id` | `users.id` |
| 外键字段 | 关联对象单数加 `_id` | `user_id`, `shop_id` |

设计理由：

- 表名使用复数，便于表达一张表存储多条业务记录。

- Java 实体使用单数，便于表达一个对象实例。

- 数据库字段使用小写下划线，与 MyBatis-Plus 的驼峰映射习惯一致。

- 主键统一为 `id`，降低 Mapper 和通用查询封装复杂度。

## 4. 核心业务实体

SRS 已确定的核心对象包括顾客、商家、平台管理员、店铺、分类、菜品/商品、套餐、库存、购物车、订单、订单明细与收货地址。

| 实体 | SRS 含义 | 数据库设计说明 |
| --- | --- | --- |
| `User` | 顾客，平台需求侧用户 | 存储手机号、登录密码、虚拟支付密码、个人资料和账号状态 |
| `Merchant` | 商家，平台供给侧经营主体 | 存储商家手机号、登录密码、审核状态、账号状态和审核信息 |
| `Admin` | 平台管理员 | 存储平台初始化账号，用于审核商家和店铺 |
| `Shop` | 商家在平台中的经营单元 | 归属于一个商家，承载分类、菜品、套餐和订单 |
| `Category` | 店铺内分类 | 一个分类仅属于一个店铺，用 `type` 区分菜品分类和套餐分类 |
| `Dish` | 菜品/商品 | 店铺内可销售单品，包含价格、库存、分类、图片和上下架状态 |
| `DishFlavor` | 菜品口味 | 一个菜品可配置多条口味选项 |
| `Setmeal` | 套餐 | 由多个菜品按份数组合形成，不维护独立库存 |
| `SetmealDish` | 套餐和菜品关联 | 记录套餐包含哪些菜品以及份数 |
| `AddressBook` | 顾客收货地址 | 顾客可维护多条收货地址 |
| `ShoppingCartItem` | 购物车条目 | 顾客加入购物车的菜品或套餐，按店铺组织 |
| `Order` | 订单 | 顾客在指定店铺提交购买请求后形成 |
| `OrderDetail` | 订单明细 | 记录订单中的菜品或套餐快照 |

## 5. 实体关系

【当前版本已确定】核心关系如下：

```text

User 1:N AddressBook

User 1:N ShoppingCartItem

User 1:N Order

Merchant 1:N Shop

Shop 1:N Category

Shop 1:N Order

Category 1:N Dish

Category 1:N Setmeal

Dish 1:N DishFlavor

Setmeal N:M Dish

Setmeal 与 Dish 通过 SetmealDish 建立关联

Order 1:N OrderDetail

```

商家数据的间接归属关系如下：

```text

Category -> Shop -> Merchant

Dish -> Category/Shop -> Merchant

Setmeal -> Category/Shop -> Merchant

Order -> Shop -> Merchant

```

【当前版本已确定】`dishes` 和 `setmeals` 直接保存 `shop_id`，同时保存 `category_id`。这样可以简化店铺菜单查询和商家数据隔离校验。

Service 层必须保证：

```text

dishes.shop_id 必须与 dishes.category_id 所属店铺一致

setmeals.shop_id 必须与 setmeals.category_id 所属店铺一致

```

分类、菜品、套餐名称均采用同店铺内唯一，而不是平台全局唯一。

## 6. 公共字段规范

主要业务表原则上包含以下公共字段：

```text

id

created_at

updated_at

```

【当前版本已确定】全项目主键使用：

```text

MySQL BIGINT AUTO_INCREMENT

Java Long

MyBatis-Plus IdType.AUTO

```

不使用 MyBatis-Plus `ASSIGN_ID`，不使用雪花 ID。这样更适合课程项目的手工查看、调试和演示。

通用类型规范：

| 业务含义 | 数据库类型 | Java 类型 | 设计理由 |
| --- | --- | --- | --- |
| 主键 | `BIGINT AUTO_INCREMENT` | `Long` | 课程项目直观，便于调试 |
| 金额、价格 | `DECIMAL(10, 2)` | `BigDecimal` | 避免 `FLOAT`、`DOUBLE` 精度误差 |
| 登录密码 | `VARCHAR(100)` | `String` | 保存加密结果，不保存明文 |
| 虚拟支付密码 | `VARCHAR(100)` | `String` | 保存加密结果，不按 6 位明文设计 |
| 图片地址、资源 URL | `VARCHAR(255)` | `String` | 适合保存本地路径或后续对象存储 URL |
| 创建、更新时间 | `DATETIME` | `LocalDateTime` | 与 MySQL 和 Java 时间类型匹配 |
| 状态字段 | `TINYINT` | `Integer` | 状态码简单，便于查询和判断 |

【当前版本已确定】公共审计字段按业务需要设置：

- 创建时间、更新时间由后端自动填充。

- 需要区分操作者时，同时保存操作者 ID 和角色。

- 不要求每张表机械添加完全相同的 `created_by`、`updated_by`。

- 商家和店铺审核优先使用 `reviewed_by`、`reviewed_at`。

- 不依赖前端传入创建人、更新人和审核人。

## 7. 状态字段设计

### 7.1 顾客账号状态

【当前版本已确定】顾客账号状态：

```text

0 = 禁用

1 = 启用

```

顾客不删除账号记录。账号被平台限制时，通过 `status = 0` 表达禁用。

### 7.2 商家状态

【当前版本已确定】商家审核状态和账号状态使用两个独立字段。

```text

audit_status:

0 = 待审核

1 = 审核通过

2 = 审核拒绝

account_status:

0 = 禁用

1 = 启用

```

状态流转：

```text

注册：

audit_status = 0

account_status = 0

审核通过：

audit_status = 1

account_status = 1

审核拒绝：

audit_status = 2

account_status = 0

审核通过后被平台停用：

audit_status 保持 1

account_status 改为 0

```

商家审核拒绝后允许修改资料并重新提交。重新提交时修改原记录，不重复创建商家记录；`audit_status` 恢复为 `0`，`account_status` 保持 `0`，`reject_reason`、`reviewed_by`、`reviewed_at` 清空，等待管理员再次审核。

设计理由：审核结果和后续账号治理是两个不同概念。审核通过表示商家资质曾经被平台认可；账号禁用表示当前不允许登录或经营。

### 7.3 店铺状态

【当前版本已确定】店铺使用三个相互独立的状态字段。

```text

audit_status:

0 = 待审核

1 = 审核通过

2 = 审核拒绝

business_status:

0 = 休息中

1 = 营业中

2 = 临时闭店

3 = 已关店

platform_status:

0 = 平台停用

1 = 平台启用

```

新建店铺默认状态：

```text

audit_status = 0

business_status = 0

platform_status = 1

```

店铺审核通过后初始处于休息中：

```text

audit_status = 1

business_status = 0

platform_status = 1

```

商家需要主动将店铺切换为营业中。店铺能够接收新订单必须同时满足：

```text

audit_status = 1

business_status = 1

platform_status = 1

```

已关店为不可恢复的终态。已关店不能重新变为营业中、休息中或临时闭店；不使用数据库触发器实现，后续由 `ShopService` 校验状态流转，并通过测试覆盖。

店铺审核拒绝后允许商家修改资料并重新提交。重新提交时修改原店铺记录，不创建重复记录；`audit_status` 恢复为 `0`，`business_status` 保持 `0`，审核相关信息清空，等待管理员重新审核。

设计理由：审核状态、商家经营状态和平台治理状态是三个不同维度。分开后，状态表达更清楚，也便于 Service 层集中校验。

### 7.4 菜品和套餐状态

【当前版本已确定】菜品和套餐状态：

```text

0 = 下架

1 = 上架

```

菜品和套餐处于下架状态时，顾客端不允许加入购物车或下单。

### 7.5 订单状态

【当前版本已确定】订单状态严格按照 SRS：

```text

1 = 待付款

2 = 待派送

3 = 已派送

4 = 已完成

5 = 已取消

```

合法状态流转：

```text

创建订单：待付款

待付款 -> 待派送：虚拟支付成功

待付款 -> 已取消：顾客支付前取消

待派送 -> 已派送：商家执行派送

已派送 -> 已完成：订单完成

```

订单状态流转时同步维护对应时间字段：

- 创建订单时写入 `created_at`，表示下单时间。

- 虚拟支付成功进入待派送时写入 `paid_at`，并记录 `payment_method`。

- 商家执行派送进入已派送时写入 `dispatched_at`。

- 订单完成进入已完成时写入 `completed_at`。

- 顾客支付前取消进入已取消时写入 `cancelled_at`，`cancel_reason` 允许为空。

其他跨状态修改均应在 Service 层拒绝，并由测试覆盖。

## 8. 数据表设计

本节只描述字段设计，不生成建表 SQL。

### 8.1 `users`

用途：保存顾客账号、个人信息和虚拟支付密码。

【当前版本已确定】顾客使用手机号和密码登录；`users.phone` 只在 `users` 表内唯一。同一手机号允许同时注册顾客和商家，登录时通过 `role` 区分身份。

| 字段名 | 类型 | 是否允许为空 | 默认值 | 键/索引 | 业务含义 | 设计理由 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT AUTO_INCREMENT` | 否 | 无 | 主键 | 顾客 ID | 统一主键策略，Java 使用 `Long` |
| `phone` | `VARCHAR(20)` | 否 | 无 | 唯一索引 | 顾客手机号 | 顾客表内唯一，用于登录和联系 |
| `password` | `VARCHAR(100)` | 否 | 无 | 无 | 登录密码加密结果 | 不保存明文密码 |
| `nickname` | `VARCHAR(50)` | 否 | 无 | 无 | 昵称 | SRS 规定顾客注册需提交昵称，属于注册必填字段 |
| `gender` | `TINYINT` | 是 | 无 | 无 | 性别 | 建议 `0=未知, 1=男, 2=女`，用于轻量级个人资料 |
| `avatar` | `VARCHAR(255)` | 是 | 无 | 无 | 头像地址 | 支持本地图片路径或 URL |
| `payment_password` | `VARCHAR(100)` | 是 | 无 | 无 | 虚拟支付密码加密结果 | 允许注册后单独设置；不能设计为 `CHAR(6)` |
| `status` | `TINYINT` | 否 | `1` | 普通索引 | 账号状态 | 表达启用或禁用，不删除顾客记录 |
| `created_at` | `DATETIME` | 否 | 当前时间 | 无 | 创建时间 | 由后端自动填充 |
| `updated_at` | `DATETIME` | 否 | 当前时间 | 无 | 更新时间 | 由后端自动填充 |

### 8.2 `merchants`

用途：保存商家账号、审核信息和账号状态。

【当前版本已确定】商家使用手机号和密码登录，`merchants` 表不设计单独的 `account` 或 `username` 字段。统一登录请求中的字段可以命名为 `account`，但 Service 根据 `role` 查询不同表；当 `role` 为商家时，使用该请求字段匹配 `merchants.phone`。

| 字段名 | 类型 | 是否允许为空 | 默认值 | 键/索引 | 业务含义 | 设计理由 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT AUTO_INCREMENT` | 否 | 无 | 主键 | 商家 ID | 统一主键策略，供店铺关联 |
| `phone` | `VARCHAR(20)` | 否 | 无 | 唯一索引 | 商家手机号 | 商家表内唯一，用于登录和联系 |
| `password` | `VARCHAR(100)` | 否 | 无 | 无 | 登录密码加密结果 | 不保存明文密码 |
| `merchant_name` | `VARCHAR(100)` | 否 | 无 | 普通索引 | 商家名称 | 商家经营主体的展示和管理名称 |
| `contact_name` | `VARCHAR(50)` | 否 | 无 | 无 | 联系人姓名 | 平台审核和沟通使用 |
| `audit_status` | `TINYINT` | 否 | `0` | 普通索引 | 审核状态 | 注册后默认待审核 |
| `account_status` | `TINYINT` | 否 | `0` | 普通索引 | 账号状态 | 审核通过前不可登录 |
| `reject_reason` | `VARCHAR(255)` | 是 | 无 | 无 | 审核拒绝原因 | 只在拒绝审核等情况下使用，重新提交时清空 |
| `reviewed_by` | `BIGINT` | 是 | 无 | 普通索引 | 审核管理员 ID | 关联 `admins.id` |
| `reviewed_at` | `DATETIME` | 是 | 无 | 无 | 审核时间 | 记录平台审核动作，重新提交时清空 |
| `created_at` | `DATETIME` | 否 | 当前时间 | 无 | 创建时间 | 记录商家提交注册时间 |
| `updated_at` | `DATETIME` | 否 | 当前时间 | 无 | 更新时间 | 记录商家信息或审核状态变化 |

说明：

- 商家注册后默认 `audit_status = 0`，`account_status = 0`。

- 审核通过后才允许登录。

- 审核拒绝后重新提交修改原记录，不重复创建商家记录。

- SRS 没有明确要求资质编号、营业执照等字段，当前版本不增加。

### 8.3 `admins`

用途：保存平台管理员账号。

【当前版本已确定】管理员使用平台分配的账号和密码登录，不开放公开注册。

| 字段名 | 类型 | 是否允许为空 | 默认值 | 键/索引 | 业务含义 | 设计理由 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT AUTO_INCREMENT` | 否 | 无 | 主键 | 管理员 ID | 统一主键策略，供审核记录关联 |
| `account` | `VARCHAR(50)` | 否 | 无 | 唯一索引 | 管理员登录账号 | 管理员由平台分配账号 |
| `password` | `VARCHAR(100)` | 否 | 无 | 无 | 登录密码加密结果 | 不保存明文密码 |
| `name` | `VARCHAR(50)` | 否 | 无 | 无 | 管理员姓名 | 后台展示和审核记录使用 |
| `status` | `TINYINT` | 否 | `1` | 普通索引 | 账号状态 | 管理员禁用时不删除账号 |
| `created_at` | `DATETIME` | 否 | 当前时间 | 无 | 创建时间 | 记录初始化或新增时间 |
| `updated_at` | `DATETIME` | 否 | 当前时间 | 无 | 更新时间 | 记录账号状态或资料变化 |

说明：

- 管理员账号通过初始化数据建立。

- 管理员不需要商家审核字段。

- 管理员初始化数据的具体维护方式在后续实现阶段确定。

### 8.4 其他表设计范围

以下表当前只做范围说明，字段细节可在后续模块设计中继续细化，但不得与本文档的当前开发基线冲突。

| 表名 | 初步关键字段 | 说明 |
| --- | --- | --- |
| `shops` | `id`, `merchant_id`, `shop_name`, `address`, `phone`, `audit_status`, `business_status`, `platform_status`, `reject_reason`, `reviewed_by`, `reviewed_at`, `created_at`, `updated_at` | 店铺归属于商家，审核状态、经营状态、平台状态分离 |
| `categories` | `id`, `shop_id`, `type`, `name`, `sort`, `is_deleted`, `created_at`, `updated_at` | 分类属于店铺，`type` 区分菜品分类和套餐分类，使用逻辑删除 |
| `dishes` | `id`, `shop_id`, `category_id`, `name`, `price`, `stock`, `image`, `description`, `status`, `is_deleted`, `created_at`, `updated_at` | 菜品直接保存 `shop_id`，并与分类所属店铺保持一致 |
| `dish_flavors` | `id`, `dish_id`, `name`, `value`, `created_at`, `updated_at` | 口味属于菜品 |
| `setmeals` | `id`, `shop_id`, `category_id`, `name`, `price`, `image`, `description`, `status`, `is_deleted`, `created_at`, `updated_at` | 套餐直接保存 `shop_id`，不维护独立库存 |
| `setmeal_dishes` | `id`, `setmeal_id`, `dish_id`, `copies`, `sort`, `created_at`, `updated_at` | 套餐与菜品的当前组成关系，支付扣减库存时按 `copies` 计算 |
| `address_books` | `id`, `user_id`, `consignee`, `phone`, `address_detail`, `label`, `is_default`, `created_at`, `updated_at` | 顾客地址，允许物理删除，订单依靠快照保留历史数据 |
| `shopping_cart_items` | `id`, `user_id`, `shop_id`, `dish_id`, `setmeal_id`, `item_type`, `dish_flavor`, `quantity`, `created_at`, `updated_at` | 条目属于用户和店铺，菜品/套餐二选一，菜品条目保存顾客选择的口味 |
| `orders` | `id`, `order_no`, `user_id`, `shop_id`, `address_book_id`, `status`, `amount`, `payment_method`, `paid_at`, `dispatched_at`, `completed_at`, `cancelled_at`, `cancel_reason`, `remark`, `consignee`, `phone`, `address_detail`, `created_at`, `updated_at` | 保存下单时地址快照和订单状态时间 |
| `order_details` | `id`, `order_id`, `dish_id`, `setmeal_id`, `item_type`, `item_name`, `item_image`, `dish_flavor`, `unit_price`, `quantity`, `amount` | 保存商品和已选口味快照，不只依赖商品 ID |

`address_books` 与 `orders.address_book_id` 的关系说明：

- `address_books` 允许物理删除。

- `orders` 保存 `consignee`、`phone`、`address_detail` 地址快照。

- `orders.address_book_id` 允许为空。

- `orders.address_book_id` 只表示下单时地址来源，不建立物理外键。

- 删除地址不影响历史订单。

- 不使用地址删除级联删除订单。

`shopping_cart_items` 约束说明：

- `dish_flavor` 类型为 `VARCHAR(255)`，允许为空。

- 菜品加入购物车时保存顾客选择的口味。

- 同一菜品但口味不同，视为不同购物车条目。

- 相同用户、相同店铺、相同菜品、相同口味时数量累加。

- 套餐条目的 `dish_flavor` 为空。

- `dish_id` 与 `setmeal_id` 必须二选一，不能同时为空，不能同时有值。

- `quantity` 必须大于 0。

- `item_type` 用于明确区分 `DISH` 和 `SETMEAL`。

- `item_type` 必须与 `dish_id`、`setmeal_id` 的实际取值一致。

- 上述规则后续由数据库 `CHECK`（若使用的 MySQL 版本可靠支持）和 Service 校验共同保证，Service 测试必须覆盖。

`address_books` 默认地址约束说明：

- 每名顾客只能有一个默认地址。

- 设置新默认地址时，应在同一事务中取消该顾客原默认地址，再设置目标地址。

- 删除默认地址后，按照 SRS 将该顾客剩余地址中最新创建的一条设为默认地址；没有剩余地址时不再设置。

- MySQL 难以用普通唯一约束直接表达“每名顾客至多一条 `is_default = 1`”，因此该规则集中在 Service 层实现并通过测试覆盖。

`setmeal_dishes` 约束说明：

- `setmeal_dishes` 是当前套餐组成关系，不是历史订单快照。

- 菜品名称通过 `dish_id` 查询。

- 套餐销售价格来自 `setmeals.price`。

- `copies` 必须大于 0。

- 同一个套餐中同一菜品只能出现一次。

- 建议唯一约束为 `setmeal_id + dish_id`。

`orders` 字段说明：

- `order_no` 建立唯一索引。

- `created_at` 表示下单时间。

- `payment_method` 为虚拟支付方式。

- `paid_at` 仅在支付成功后填写。

- `dispatched_at` 仅在进入已派送后填写。

- `completed_at` 仅在进入已完成后填写。

- `cancelled_at` 仅在进入已取消后填写。

- `cancel_reason` 允许为空。

- `amount` 使用 `DECIMAL(10, 2)`，必须大于等于 0。

- 不增加真实支付流水表。

`order_details` 约束说明：

- `dish_id` 与 `setmeal_id` 必须二选一，并与 `item_type` 一致。

- 菜品明细将顾客下单时选择的口味写入 `dish_flavor`；套餐明细的该字段为空。

- `quantity` 必须大于 0，`unit_price` 和 `amount` 必须大于等于 0。

- 明细金额由后端按照 `unit_price * quantity` 计算，不接受前端直接指定。

## 9. 约束与索引设计

本节只提出约束和索引设计，不生成 SQL。

【当前版本已确定】唯一约束：

- `users.phone` 唯一，保证顾客手机号在顾客表内不重复。

- `merchants.phone` 唯一，保证商家手机号在商家表内不重复。

- `admins.account` 唯一，保证管理员账号不重复。

- `orders.order_no` 唯一，保证订单号不重复。

- 同店铺分类名称唯一：`categories.shop_id + categories.name + categories.type`。

- 同店铺菜品名称唯一：`dishes.shop_id + dishes.name`。

- 同店铺套餐名称唯一：`setmeals.shop_id + setmeals.name`。

- 同一个套餐中同一菜品只能出现一次：`setmeal_dishes.setmeal_id + setmeal_dishes.dish_id`。

同一手机号允许同时注册顾客和商家，因此不设置跨 `users` 和 `merchants` 的全局手机号唯一约束。

逻辑删除与名称唯一规则：

- 分类、菜品和套餐使用逻辑删除。

- 同店铺内分类名称唯一。

- 同店铺内菜品名称唯一。

- 同店铺内套餐名称唯一。

- 逻辑删除后仍保留原名称占用。

- 不允许直接创建同店铺同名记录。

- 如确实需要恢复，应恢复原逻辑删除记录。

- 该简化规则用于避免三周项目引入复杂的软删除唯一索引方案。

分类删除策略：

- `categories` 使用 `is_deleted` 逻辑删除。

- 删除前由 Service 检查是否关联未删除菜品或套餐。

- 有关联未删除菜品或套餐时拒绝删除。

- 删除成功时将 `is_deleted` 更新为 `1`。

- 分类列表排除已逻辑删除记录。

- 逻辑删除后名称继续占用，如需使用同名分类应恢复原记录。

- Java 属性使用 `isDeleted` 并添加 `@TableLogic`。

- 这是为统一老师的业务逻辑删除要求与 M3 测试契约。

建议围绕主要查询场景建立索引：

| 表 | 索引或约束 | 查询场景 | 说明 |
| --- | --- | --- | --- |
| `shopping_cart_items` | 联合索引：`user_id + shop_id` | 查询当前顾客某店铺购物车 | 支持一次只结算一个店铺 |
| `orders` | 联合索引：`user_id + status + created_at` | 顾客按状态查看自己的订单列表 | 支持按时间倒序分页 |
| `orders` | 联合索引：`shop_id + status + created_at` | 商家按店铺和状态处理订单 | 支持商家端订单管理 |
| `categories` | 联合唯一约束：`shop_id + name + type` | 店铺内分类维护 | 分类名只在同店铺同类型内唯一 |
| `categories` | 联合索引：`shop_id + type + is_deleted + sort` | 店铺分类列表 | 排除已逻辑删除分类并按排序值展示 |
| `dishes` | 联合索引：`shop_id + category_id + status` | 店铺菜单按分类查询上架菜品 | 不为低区分度状态字段单独机械建索引 |
| `dishes` | 联合唯一约束：`shop_id + name` | 店铺内菜品维护 | 逻辑删除后仍保留原名称占用 |
| `setmeals` | 联合索引：`shop_id + category_id + status` | 店铺菜单按分类查询上架套餐 | 不为低区分度状态字段单独机械建索引 |
| `setmeals` | 联合唯一约束：`shop_id + name` | 店铺内套餐维护 | 逻辑删除后仍保留原名称占用 |
| `setmeal_dishes` | 联合唯一约束：`setmeal_id + dish_id` | 套餐组成维护 | 防止同一套餐重复添加同一菜品 |

必要的外键字段索引仍可保留，例如 `shops.merchant_id`、`dish_flavors.dish_id`、`order_details.order_id`。但不为每个低区分度的状态字段机械建立独立索引。

【当前版本已确定】数据库使用物理外键，但不得使用级联删除历史业务数据。

- 使用 `RESTRICT` 或 `NO ACTION`。

- 不对用户、商家、店铺、订单和订单明细使用 `ON DELETE CASCADE`。

- 外键只保证引用对象存在。

- 商家数据隔离和资源归属仍必须在 Service 层校验。

- 地址引用是物理外键策略的例外：`orders.address_book_id` 允许为空，只表示下单时地址来源，不建立物理外键。

- `address_books` 允许物理删除，删除地址不影响历史订单。

- 不使用地址删除级联删除订单。

数据库唯一约束和物理外键用于保证基本数据完整性，但核心权限、状态流转和资源归属仍由 Service 层处理，并由测试覆盖。

## 10. 数据隔离设计

【当前版本已确定】商家数据隔离是多商家平台的核心约束。

设计原则：

- 当前商家身份不能由前端请求体中的 `merchantId` 决定。

- `merchantId` 应从认证状态中获得，例如登录态、Token 或安全上下文。

- 商家操作店铺时，必须校验 `shops.merchant_id` 是否等于当前商家 ID。

- 商家操作分类、菜品、套餐和订单时，必须沿 `shop_id` 校验最终归属。

- 商家 A 不得读取或修改商家 B 的数据。

- 数据库索引应支持按 `merchant_id`、`shop_id` 限定查询。

- 核心归属校验在 Service 层实现，并由测试覆盖。

典型校验链路：

```text

操作 Shop:

shop.merchant_id == currentMerchantId

操作 Category:

category.shop_id -> shops.id -> shops.merchant_id == currentMerchantId

操作 Dish:

dish.shop_id -> shops.id -> shops.merchant_id == currentMerchantId

并且 dish.category_id 所属 shop_id == dish.shop_id

操作 Setmeal:

setmeal.shop_id -> shops.id -> shops.merchant_id == currentMerchantId

并且 setmeal.category_id 所属 shop_id == setmeal.shop_id

操作 Order:

order.shop_id -> shops.id -> shops.merchant_id == currentMerchantId

```

由于 `dishes` 和 `setmeals` 已直接保存 `shop_id`，商家侧查询可优先按 `shop_id` 限定范围，再由 Service 校验分类归属一致性。

## 11. 订单与库存一致性设计

### 11.1 订单快照

【当前版本已确定】订单不能只引用可变的地址和商品记录。

`orders` 后续至少保存下单时的收货信息快照：

```text

consignee

phone

address_detail

```

`order_details` 后续至少保存商品快照：

```text

item_type

item_name

item_image

unit_price

quantity

amount

```

设计理由：

- 用户修改或删除地址后，历史订单仍能显示下单时地址。

- 商家修改商品名称、图片或价格后，历史订单内容不应变化。

- 商品逻辑删除后，不影响历史订单查询。

- 订单明细不能只依赖 `dish_id` 或 `setmeal_id`。

### 11.2 库存与订单一致性

【当前版本已确定】库存处理严格按照 SRS 描述：

1. 提交订单时校验库存。

2. 提交订单时不正式扣减库存。

3. 创建状态为“待付款”的订单。

4. 支付前再次校验库存。

5. 支付成功时，在同一事务中扣减库存并更新订单状态。

6. 库存不足时支付失败，订单继续保持待付款。

7. 重复支付不得重复扣减库存。

8. 本项目不实现库存预占、超时释放和分布式库存方案。

【当前版本已确定】套餐不维护独立库存。

- 套餐可销售数量由组成菜品及份数动态计算。

- 支付成功时按照 `setmeal_dishes` 中的菜品数量扣减对应菜品库存。

- 同一订单中某菜品可能既被单独购买，也可能被一个或多个套餐引用；两次库存校验和支付扣减前，必须先按 `dish_id` 汇总该订单对每种菜品的总需求量，不能逐条独立校验后再扣减。

- 提交订单时首次校验。

- 支付前再次校验。

- 支付成功时正式扣减。

- 正式扣减应采用带“库存不少于本次需求量”条件的更新，并根据受影响行数判断是否成功，确保库存不会变成负数；不因此扩展为企业级库存预占方案。

- 不实现库存预占和超时释放。

该决定与 SRS 当前概念模型一致，避免套餐库存和菜品库存两套数据互相打架。

### 11.3 创建订单的数据来源

【当前版本已确定】创建订单以后端查询到的购物车数据为准。

- 请求只提交 `shopId`、`addressId`、`remark` 等必要信息。

- `userId` 从认证状态取得。

- 后端按 `userId` 和 `shopId` 查询购物车。

- 后端重新查询商品状态、价格和库存。

- 后端计算订单金额。

- 不信任前端传入的价格、库存和订单总金额。

- 一次只结算一个店铺。

- 成功创建订单后只清除该店铺的已结算购物车条目。

设计理由：该方案符合 SRS 的购物车结算流程，也能避免前端篡改价格、数量或订单总额。

## 12. 关键设计决策

以下内容均为【当前版本已确定】，作为当前开发基线，后续提交小组评审。

| 决策点 | 当前版本设计决定 | 为什么 |
| --- | --- | --- |
| 账号模型 | `users`、`merchants`、`admins` 三类账号分别存储 | 三类账号注册、审核、治理规则不同，拆表更直观 |
| 跨角色手机号 | 同一手机号允许同时注册顾客和商家 | 顾客身份和商家身份业务含义不同，登录时通过 `role` 区分 |
| 顾客登录 | 顾客使用手机号和密码登录 | 符合移动端用户习惯 |
| 商家登录 | 商家使用手机号和密码登录 | `merchants` 不再设计单独 `account` 或 `username` 字段 |
| 管理员登录 | 管理员使用平台分配的账号和密码登录 | 管理员不开放公开注册 |
| 统一登录接口 | 统一登录请求字段可命名为 `account`，Service 根据 `role` 查询不同表 | 统一入口不等于必须共用一张账号表 |
| 主键策略 | `BIGINT AUTO_INCREMENT`、Java `Long`、MyBatis-Plus `IdType.AUTO` | 课程项目直观，便于调试，不使用 `ASSIGN_ID` 或雪花 ID |
| Java 订单实体命名 | 使用 `Order`，数据库表使用 `orders` | 保持实体单数、表名复数的规则 |
| 菜品/商品命名 | 统一使用 `Dish` 和 `dishes` | SRS 中两者为同一概念，避免重复建模 |
| 商家审核和账号禁用 | `audit_status` 与 `account_status` 分离 | 区分注册审核结果和后续账号治理 |
| 商家审核拒绝后重新提交 | 修改原记录并重置审核字段 | 避免重复商家记录 |
| 店铺状态 | `audit_status`、`business_status`、`platform_status` 三字段分离 | 区分审核、经营和平台治理 |
| 店铺审核通过后状态 | 初始为休息中，商家主动切换营业中 | 避免审核通过后自动接单 |
| 已关店 | 不可恢复终态 | 防止已关店数据被误恢复经营 |
| 套餐库存 | 不维护独立库存，按组成菜品动态计算 | 避免维护两套库存 |
| 创建订单数据来源 | 以后端购物车和商品查询结果为准 | 不信任前端价格、库存和总金额 |
| 外键策略 | 使用物理外键，禁止级联删除历史数据 | 保证引用存在，同时保护历史交易 |
| 菜品/套餐归属 | `dishes`、`setmeals` 直接保存 `shop_id` | 简化店铺菜单查询和商家数据隔离 |
| 价格金额类型 | 使用 `DECIMAL(10, 2)` / `BigDecimal` | 避免浮点精度问题 |
| 删除策略 | 按业务对象选择；分类、菜品和套餐使用 `is_deleted` | 统一老师的业务逻辑删除要求与 M3 测试契约 |
| 审计字段 | 按业务需要设置，不要求每表完全相同 | 避免课程项目过度复杂 |

## 13. 设计风险与后续验证

1. 当前决定由组长兼数据库负责人先确定，后续需要与测试、架构和前端成员评审。

2. 如果接口测试已经使用其他字段或状态，需要先修改需求/测试设计，再修改实现。

3. 套餐动态库存会增加支付逻辑测试场景，尤其是套餐内多个菜品、份数扣减、库存不足和重复支付。

4. 物理外键可能影响测试数据清理，需要按照依赖顺序清理。

5. 三种店铺状态字段必须在 Service 中集中判断，不能在不同 Controller 中重复散落。

6. 后续需求变化必须先更新设计文档和测试，再修改代码。

## 14. 暂不实现的内容

以下内容不在当前数据库范围内：

```text

真实支付流水

微信或支付宝支付

退款与售后

商家结算和平台分账

骑手与实时配送

优惠券、满减、积分和会员

库存预占

超时库存释放

分布式锁

分库分表

复杂权限表和角色权限系统

数据库触发器

存储过程

```

【当前版本已确定】逻辑删除按业务对象选择，不为所有表机械增加 `is_deleted`：

| 表或业务对象 | 删除策略 |
| --- | --- |
| 用户 | 通过账号状态禁用 |
| 商家 | 通过账号状态禁用 |
| 管理员 | 通过账号状态禁用 |
| 店铺 | 通过经营状态关店 |
| 菜品 | 逻辑删除 |
| 套餐 | 逻辑删除 |
| 分类 | 逻辑删除，删除前由 Service 检查是否关联未删除菜品或套餐 |
| 地址 | 物理删除，订单依靠快照保留历史数据 |
| 购物车条目 | 物理删除 |
| 订单、订单明细 | 不删除 |

分类、菜品和套餐名称唯一规则：

- 分类、菜品和套餐使用逻辑删除。

- 删除分类前，Service 检查是否关联未删除菜品或套餐；有关联时拒绝删除。

- 分类删除成功时，将 `categories.is_deleted` 更新为 `1`。

- 分类列表排除已逻辑删除记录。

- Java 分类实体属性使用 `isDeleted` 并添加 `@TableLogic`。

- 该规则用于统一老师的业务逻辑删除要求与 M3 测试契约。

- 同店铺内分类名称唯一。

- 同店铺内菜品名称唯一。

- 同店铺内套餐名称唯一。

- 逻辑删除后仍保留原名称占用。

- 不允许直接创建同店铺同名记录。

- 如确实需要恢复，应恢复原逻辑删除记录。

- 该简化规则用于避免三周项目引入复杂的软删除唯一索引方案。

## 15. 版本记录

| 版本 | 日期 | 修改人 | 修改内容 | 状态 |
| --- | --- | --- | --- | --- |
| V0.1 | 2026-09-05 | 项目组 | 创建数据库设计初稿 | 初稿 |
| V0.2 | 2026-09-05 | 组长/后端业务与数据库负责人 | 确定账号、状态、库存、订单和外键等当前开发基线 | 待小组评审 |
| V0.3 | 2026-09-05 | 组长/后端业务与数据库负责人 | 修复 Markdown 格式并完善购物车口味、订单字段、地址引用、套餐关联和索引设计 | 待小组评审 |
| V0.4 | 2026-09-05 | 组长/后端业务与数据库负责人 | 补充默认地址事务规则、订单口味快照和套餐库存汇总校验 | 待小组评审 |
| V0.5 | 2026-09-07 | 组长/后端业务与数据库负责人 | 将分类删除策略调整为 `is_deleted` 逻辑删除并同步索引设计 | 待小组评审 |
