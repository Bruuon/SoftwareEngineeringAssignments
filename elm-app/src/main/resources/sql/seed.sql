-- eleme-lite 演示数据
-- 使用方式：先导入 schema.sql，再导入本文件。
-- 演示密码统一为非敏感测试密码：123456
-- 顾客账号：role=CUSTOMER，phone/account=13900000001
-- 商家账号：role=MERCHANT，phone/account=13900000002
-- 管理员账号：account=demo_admin；如管理员登录暂未开放，该账号仅用于审核外键完整性。
-- 密码字段均为项目当前 BCryptPasswordEncoder 生成的 BCrypt 哈希，不是明文密码。
-- 本脚本使用固定高位 ID 和 INSERT ... ON DUPLICATE KEY UPDATE，支持重复执行。
-- 本脚本不删除数据，不关闭外键检查，不预置购物车、订单、优惠券或套餐数据。
SET NAMES utf8mb4;

START TRANSACTION;

INSERT INTO admins (
    id,
    account,
    password,
    name,
    status
) VALUES (
    900001,
    'demo_admin',
    '$2a$10$zMKF7/kZD1ouq/fvbxfpHuQheKpDv44WEDUtrVW7yjStLIqpLhtI.',
    '演示管理员',
    1
) ON DUPLICATE KEY UPDATE
    account = VALUES(account),
    password = VALUES(password),
    name = VALUES(name),
    status = VALUES(status),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO users (
    id,
    phone,
    password,
    nickname,
    gender,
    avatar,
    payment_password,
    status
) VALUES (
    900001,
    '13900000001',
    '$2a$10$zMKF7/kZD1ouq/fvbxfpHuQheKpDv44WEDUtrVW7yjStLIqpLhtI.',
    '演示顾客',
    0,
    NULL,
    NULL,
    1
) ON DUPLICATE KEY UPDATE
    phone = VALUES(phone),
    password = VALUES(password),
    nickname = VALUES(nickname),
    gender = VALUES(gender),
    avatar = VALUES(avatar),
    payment_password = VALUES(payment_password),
    status = VALUES(status),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO merchants (
    id,
    phone,
    password,
    merchant_name,
    contact_name,
    audit_status,
    account_status,
    reject_reason,
    reviewed_by,
    reviewed_at
) VALUES (
    900001,
    '13900000002',
    '$2a$10$zMKF7/kZD1ouq/fvbxfpHuQheKpDv44WEDUtrVW7yjStLIqpLhtI.',
    '演示商家',
    '演示联系人',
    1,
    1,
    NULL,
    900001,
    CURRENT_TIMESTAMP
) ON DUPLICATE KEY UPDATE
    phone = VALUES(phone),
    password = VALUES(password),
    merchant_name = VALUES(merchant_name),
    contact_name = VALUES(contact_name),
    audit_status = VALUES(audit_status),
    account_status = VALUES(account_status),
    reject_reason = VALUES(reject_reason),
    reviewed_by = VALUES(reviewed_by),
    reviewed_at = VALUES(reviewed_at),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO shops (
    id,
    merchant_id,
    shop_name,
    address,
    phone,
    description,
    logo,
    audit_status,
    business_status,
    platform_status,
    reject_reason,
    reviewed_by,
    reviewed_at,
    closed_at
) VALUES (
    900001,
    900001,
    '演示轻食店',
    '演示市演示区幸福路100号',
    '13900000002',
    '用于交付演示的营业店铺',
    '/images/shops/demo-shop.png',
    1,
    1,
    1,
    NULL,
    900001,
    CURRENT_TIMESTAMP,
    NULL
) ON DUPLICATE KEY UPDATE
    merchant_id = VALUES(merchant_id),
    shop_name = VALUES(shop_name),
    address = VALUES(address),
    phone = VALUES(phone),
    description = VALUES(description),
    logo = VALUES(logo),
    audit_status = VALUES(audit_status),
    business_status = VALUES(business_status),
    platform_status = VALUES(platform_status),
    reject_reason = VALUES(reject_reason),
    reviewed_by = VALUES(reviewed_by),
    reviewed_at = VALUES(reviewed_at),
    closed_at = VALUES(closed_at),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO categories (
    id,
    shop_id,
    type,
    name,
    sort,
    is_deleted
) VALUES
    (900001, 900001, 1, '热销推荐', 1, 0),
    (900002, 900001, 1, '主食精选', 2, 0),
    (900003, 900001, 1, '饮品小食', 3, 0)
ON DUPLICATE KEY UPDATE
    shop_id = VALUES(shop_id),
    type = VALUES(type),
    name = VALUES(name),
    sort = VALUES(sort),
    is_deleted = VALUES(is_deleted),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO dishes (
    id,
    shop_id,
    category_id,
    name,
    price,
    stock,
    image,
    description,
    status,
    is_deleted
) VALUES
    (900001, 900001, 900001, '招牌牛肉饭', 18.00, 100, '/images/dishes/beef-rice.png', '米饭搭配牛肉和时蔬', 1, 0),
    (900002, 900001, 900001, '香煎鸡腿饭', 22.00, 80, '/images/dishes/chicken-rice.png', '鸡腿肉搭配米饭和青菜', 1, 0),
    (900003, 900001, 900002, '番茄鸡蛋面', 16.00, 90, '/images/dishes/tomato-noodles.png', '番茄汤底搭配鸡蛋面', 1, 0),
    (900004, 900001, 900002, '黑椒牛柳意面', 26.00, 60, '/images/dishes/beef-pasta.png', '黑椒牛柳搭配意面', 1, 0),
    (900005, 900001, 900003, '柠檬红茶', 8.00, 120, '/images/dishes/lemon-tea.png', '清爽柠檬风味红茶', 1, 0),
    (900006, 900001, 900003, '蒜香鸡翅', 12.00, 70, '/images/dishes/chicken-wings.png', '蒜香风味小食', 1, 0)
ON DUPLICATE KEY UPDATE
    shop_id = VALUES(shop_id),
    category_id = VALUES(category_id),
    name = VALUES(name),
    price = VALUES(price),
    stock = VALUES(stock),
    image = VALUES(image),
    description = VALUES(description),
    status = VALUES(status),
    is_deleted = VALUES(is_deleted),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO dish_flavors (
    id,
    dish_id,
    name,
    value
) VALUES
    (900001, 900001, '辣度', '["不辣","微辣","中辣"]'),
    (900002, 900001, '米饭份量', '["正常","加饭"]'),
    (900003, 900003, '口味', '["清淡","正常","加酸"]'),
    (900004, 900005, '温度', '["常温","少冰","去冰"]')
ON DUPLICATE KEY UPDATE
    dish_id = VALUES(dish_id),
    name = VALUES(name),
    value = VALUES(value),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO address_books (
    id,
    user_id,
    consignee,
    phone,
    region,
    address_detail,
    label,
    is_default
) VALUES (
    900001,
    900001,
    '演示顾客',
    '13900000001',
    '演示市演示区',
    '幸福路100号1单元101室',
    '公司',
    1
) ON DUPLICATE KEY UPDATE
    user_id = VALUES(user_id),
    consignee = VALUES(consignee),
    phone = VALUES(phone),
    region = VALUES(region),
    address_detail = VALUES(address_detail),
    label = VALUES(label),
    is_default = VALUES(is_default),
    updated_at = CURRENT_TIMESTAMP;

COMMIT;
