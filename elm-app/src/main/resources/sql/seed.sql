-- eleme-lite 演示数据
-- 使用方式：先导入 schema.sql，再导入本文件。
-- 演示密码统一为非敏感测试密码：123456
-- 顾客账号：13900000001（演示顾客，带购物车/订单/红包）、13900000003（新顾客，空账号）
-- 商家账号：13900000002（演示商家，3 家店）、13900000004（第二商家，2 家店）、13900000005（待审核商家）
-- 管理员账号：account=demo_admin；如管理员登录暂未开放，该账号仅用于审核外键完整性。
-- 密码字段均为项目当前 BCryptPasswordEncoder 生成的 BCrypt 哈希，不是明文密码。
-- 本脚本使用固定高位 ID 和 INSERT ... ON DUPLICATE KEY UPDATE，支持重复执行。
-- 本脚本不删除数据，不关闭外键检查。预置了套餐、购物车、各状态订单、红包模板与已领红包，重启后各页面都有数据。
-- 红包模板 900002 是新人礼包，application.yml 里 elm.coupon.new-user-pack.template-ids 指向它。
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
) VALUES
    (900001, '13900000001', '$2a$10$zMKF7/kZD1ouq/fvbxfpHuQheKpDv44WEDUtrVW7yjStLIqpLhtI.', '演示顾客', 0, NULL, NULL, 1),
    (900002, '13900000003', '$2a$10$zMKF7/kZD1ouq/fvbxfpHuQheKpDv44WEDUtrVW7yjStLIqpLhtI.', '新顾客', 1, NULL, NULL, 1)
ON DUPLICATE KEY UPDATE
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
) VALUES
    (900001, '13900000002', '$2a$10$zMKF7/kZD1ouq/fvbxfpHuQheKpDv44WEDUtrVW7yjStLIqpLhtI.', '演示商家', '演示联系人', 1, 1, NULL, 900001, CURRENT_TIMESTAMP),
    (900002, '13900000004', '$2a$10$zMKF7/kZD1ouq/fvbxfpHuQheKpDv44WEDUtrVW7yjStLIqpLhtI.', '川味餐饮公司', '李老板', 1, 1, NULL, 900001, CURRENT_TIMESTAMP),
    (900003, '13900000005', '$2a$10$zMKF7/kZD1ouq/fvbxfpHuQheKpDv44WEDUtrVW7yjStLIqpLhtI.', '待审核商家', '王申请', 0, 1, NULL, NULL, NULL)
ON DUPLICATE KEY UPDATE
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
    id, merchant_id, shop_name, address, phone, description, logo,
    min_order_amount, delivery_fee,
    audit_status, business_status, platform_status, reject_reason, reviewed_by, reviewed_at, closed_at
) VALUES
    (900001, 900001, '演示轻食店',   '演示市演示区幸福路100号', '13900000002', '用于交付演示的营业店铺',     '/images/shops/demo-shop.png', 20.00, 3.00, 1, 1, 1, NULL, 900001, CURRENT_TIMESTAMP, NULL),
    (900002, 900001, '演示烧烤夜宵', '演示市演示区幸福路102号', '13900000002', '晚间营业的烧烤店，起送价较高', NULL, 40.00, 5.00, 1, 1, 1, NULL, 900001, CURRENT_TIMESTAMP, NULL),
    (900003, 900001, '演示早餐铺',   '演示市演示区幸福路88号',  '13900000002', '临时闭店中，用于演示打烊不能下单', NULL, 0.00, 2.00, 1, 2, 1, NULL, 900001, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    (900004, 900002, '川香小馆',     '演示市新城区人民路8号',   '13900000004', '免配送费的川菜馆',           NULL, 30.00, 0.00, 1, 1, 1, NULL, 900001, CURRENT_TIMESTAMP, NULL),
    (900005, 900002, '川香二店',     '演示市新城区人民路66号',  '13900000004', '刚提交、等待管理员审核的新店', NULL, 0.00, 0.00, 0, 0, 1, NULL, NULL, NULL, NULL)
ON DUPLICATE KEY UPDATE
    merchant_id = VALUES(merchant_id),
    shop_name = VALUES(shop_name),
    address = VALUES(address),
    phone = VALUES(phone),
    description = VALUES(description),
    logo = VALUES(logo),
    min_order_amount = VALUES(min_order_amount),
    delivery_fee = VALUES(delivery_fee),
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
    (900003, 900001, 1, '饮品小食', 3, 0),
    (900004, 900001, 2, '超值套餐', 4, 0),
    (900005, 900002, 1, '烤串', 1, 0),
    (900006, 900002, 1, '酒水', 2, 0),
    (900007, 900002, 2, '夜宵套餐', 3, 0),
    (900008, 900003, 1, '包子粥品', 1, 0),
    (900009, 900004, 1, '招牌川菜', 1, 0),
    (900010, 900004, 1, '主食', 2, 0),
    (900011, 900004, 2, '双人套餐', 3, 0),
    (900012, 900003, 2, '早餐套餐', 2, 0),
    (900013, 900005, 1, '招牌川菜', 1, 0),
    (900014, 900005, 2, '双人套餐', 2, 0)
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
    (900006, 900001, 900003, '蒜香鸡翅', 12.00, 70, '/images/dishes/chicken-wings.png', '蒜香风味小食', 1, 0),
    (900007, 900001, 900002, '咖喱鸡排饭', 24.00, 0, NULL, '已售罄，用于演示库存不足', 1, 0),
    (900008, 900001, 900003, '芝士蛋糕', 15.00, 30, NULL, '已下架，用于演示停售', 0, 0),
    (900009, 900002, 900005, '羊肉串（10串）', 30.00, 200, NULL, '新疆羊肉现烤', 1, 0),
    (900010, 900002, 900005, '烤茄子', 12.00, 50, NULL, '蒜蓉烤茄子', 1, 0),
    (900011, 900002, 900005, '烤韭菜', 8.00, 60, NULL, '孜然烤韭菜', 1, 0),
    (900012, 900002, 900006, '冰镇啤酒', 6.00, 300, NULL, '500ml 罐装', 1, 0),
    (900013, 900002, 900006, '酸梅汤', 5.00, 100, NULL, '解腻酸梅汤', 1, 0),
    (900014, 900003, 900008, '鲜肉包', 3.00, 100, NULL, '手工鲜肉包', 1, 0),
    (900015, 900003, 900008, '小米粥', 4.00, 100, NULL, '暖胃小米粥', 1, 0),
    (900016, 900004, 900009, '麻婆豆腐', 18.00, 80, '/images/dishes/mapo-tofu.png', '麻辣鲜香', 1, 0),
    (900017, 900004, 900009, '回锅肉', 32.00, 60, NULL, '经典川味', 1, 0),
    (900018, 900004, 900009, '水煮牛肉', 45.00, 40, NULL, '麻辣过瘾', 1, 0),
    (900019, 900004, 900010, '米饭', 2.00, 500, NULL, '东北大米', 1, 0),
    (900020, 900004, 900010, '担担面', 16.00, 90, NULL, '芝麻酱香', 1, 0),
    (900021, 900005, 900013, '宫保鸡丁', 28.00, 50, NULL, '甜辣下饭', 1, 0),
    (900022, 900005, 900013, '鱼香肉丝', 26.00, 50, NULL, '经典鱼香', 1, 0)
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
    (900004, 900005, '温度', '["常温","少冰","去冰"]'),
    (900005, 900009, '辣度', '["微辣","中辣","特辣"]'),
    (900006, 900016, '辣度', '["微辣","中辣","特辣"]'),
    (900007, 900018, '辣度', '["中辣","特辣"]')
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
) VALUES
    (900001, 900001, '演示顾客', '13900000001', '演示市演示区', '幸福路100号1单元101室', '公司', 1),
    (900002, 900001, '演示顾客', '13900000001', '演示市新城区', '人民路20号3栋502', '家', 0),
    (900003, 900002, '新顾客',   '13900000003', '演示市演示区', '幸福路200号', '学校', 1)
ON DUPLICATE KEY UPDATE
    user_id = VALUES(user_id),
    consignee = VALUES(consignee),
    phone = VALUES(phone),
    region = VALUES(region),
    address_detail = VALUES(address_detail),
    label = VALUES(label),
    is_default = VALUES(is_default),
    updated_at = CURRENT_TIMESTAMP;

-- 套餐（无独立库存，能否成单看所含菜品）
INSERT INTO setmeals (
    id, shop_id, category_id, name, price, image, description, status, is_deleted
) VALUES
    (900001, 900001, 900004, '牛肉饭双人餐', 39.90, NULL, '两份招牌牛肉饭配两杯柠檬红茶', 1, 0),
    (900002, 900001, 900004, '单人工作餐',   23.00, NULL, '番茄鸡蛋面配蒜香鸡翅',       1, 0),
    (900003, 900002, 900007, '深夜撸串套餐', 49.00, NULL, '羊肉串、烤韭菜、两罐啤酒',   1, 0),
    (900004, 900004, 900011, '川味双人餐',   68.00, NULL, '回锅肉、麻婆豆腐、两碗米饭', 1, 0),
    (900005, 900004, 900011, '停售的旧套餐', 50.00, NULL, '已停售，顾客端不可见',       0, 0),
    (900006, 900003, 900012, '早餐组合',     6.00,  NULL, '两个鲜肉包配一碗小米粥',     1, 0)
ON DUPLICATE KEY UPDATE
    shop_id = VALUES(shop_id),
    category_id = VALUES(category_id),
    name = VALUES(name),
    price = VALUES(price),
    image = VALUES(image),
    description = VALUES(description),
    status = VALUES(status),
    is_deleted = VALUES(is_deleted),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO setmeal_dishes (
    id, setmeal_id, dish_id, copies, sort
) VALUES
    (900001, 900001, 900001, 2, 1),
    (900002, 900001, 900005, 2, 2),
    (900003, 900002, 900003, 1, 1),
    (900004, 900002, 900006, 1, 2),
    (900005, 900003, 900009, 1, 1),
    (900006, 900003, 900011, 1, 2),
    (900007, 900003, 900012, 2, 3),
    (900008, 900004, 900017, 1, 1),
    (900009, 900004, 900016, 1, 2),
    (900010, 900004, 900019, 2, 3),
    (900011, 900005, 900020, 1, 1),
    (900012, 900006, 900014, 2, 1),
    (900013, 900006, 900015, 1, 2)
ON DUPLICATE KEY UPDATE
    setmeal_id = VALUES(setmeal_id),
    dish_id = VALUES(dish_id),
    copies = VALUES(copies),
    sort = VALUES(sort),
    updated_at = CURRENT_TIMESTAMP;

-- 演示顾客的购物车：跨两家店，轻食店里含一个套餐
INSERT INTO shopping_cart_items (
    id, user_id, shop_id, dish_id, setmeal_id, item_type, dish_flavor, quantity
) VALUES
    (900001, 900001, 900001, 900001, NULL,   1, '微辣', 2),
    (900002, 900001, 900001, 900005, NULL,   1, '少冰', 1),
    (900003, 900001, 900001, NULL,   900002, 2, NULL,   1),
    (900004, 900001, 900004, 900016, NULL,   1, '中辣', 1),
    (900005, 900001, 900004, 900019, NULL,   1, NULL,   2)
ON DUPLICATE KEY UPDATE
    user_id = VALUES(user_id),
    shop_id = VALUES(shop_id),
    dish_id = VALUES(dish_id),
    setmeal_id = VALUES(setmeal_id),
    item_type = VALUES(item_type),
    dish_flavor = VALUES(dish_flavor),
    quantity = VALUES(quantity),
    updated_at = CURRENT_TIMESTAMP;

-- 历史订单：状态 2 待派送 / 3 派送中 / 4 已完成 / 5 已取消，金额 = 商品 - 红包 + 配送费
INSERT INTO orders (
    id, order_no, user_id, shop_id, address_book_id, status,
    amount, coupon_code, discount_amount, delivery_fee, payable_amount,
    payment_method, paid_at, dispatched_at, completed_at, cancelled_at, cancel_reason, remark,
    consignee, phone, region, address_detail, created_at
) VALUES
    (900001, 'SEED202609100001', 900001, 900001, 900001, 4,
     36.00, NULL, 0.00, 3.00, 39.00,
     NULL, NULL, DATE_SUB(NOW(), INTERVAL 5 DAY), DATE_SUB(NOW(), INTERVAL 5 DAY), NULL, NULL, '少放辣',
     '演示顾客', '13900000001', '演示市演示区', '幸福路100号1单元101室', DATE_SUB(NOW(), INTERVAL 5 DAY)),
    (900002, 'SEED202609120001', 900001, 900004, 900002, 4,
     68.00, 'SEEDCPN0001', 12.00, 0.00, 56.00,
     NULL, NULL, DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_SUB(NOW(), INTERVAL 3 DAY), NULL, NULL, NULL,
     '演示顾客', '13900000001', '演示市新城区', '人民路20号3栋502', DATE_SUB(NOW(), INTERVAL 3 DAY)),
    (900003, 'SEED202609140001', 900001, 900002, 900001, 3,
     49.00, NULL, 0.00, 5.00, 54.00,
     NULL, NULL, DATE_SUB(NOW(), INTERVAL 1 DAY), NULL, NULL, NULL, '多加孜然',
     '演示顾客', '13900000001', '演示市演示区', '幸福路100号1单元101室', DATE_SUB(NOW(), INTERVAL 1 DAY)),
    (900004, 'SEED202609150001', 900001, 900001, 900001, 2,
     22.00, NULL, 0.00, 3.00, 25.00,
     NULL, NULL, NULL, NULL, NULL, NULL, NULL,
     '演示顾客', '13900000001', '演示市演示区', '幸福路100号1单元101室', DATE_SUB(NOW(), INTERVAL 1 HOUR)),
    (900005, 'SEED202609110001', 900001, 900001, 900001, 5,
     18.00, NULL, 0.00, 3.00, 21.00,
     NULL, NULL, NULL, NULL, DATE_SUB(NOW(), INTERVAL 4 DAY), '顾客取消', NULL,
     '演示顾客', '13900000001', '演示市演示区', '幸福路100号1单元101室', DATE_SUB(NOW(), INTERVAL 4 DAY)),
    (900006, 'SEED202609090001', 900001, 900003, 900001, 4,
     10.00, NULL, 0.00, 2.00, 12.00,
     NULL, NULL, DATE_SUB(NOW(), INTERVAL 6 DAY), DATE_SUB(NOW(), INTERVAL 6 DAY), NULL, NULL, '早点送',
     '演示顾客', '13900000001', '演示市演示区', '幸福路100号1单元101室', DATE_SUB(NOW(), INTERVAL 6 DAY)),
    (900007, 'SEED202609130001', 900002, 900002, 900003, 4,
     42.00, NULL, 0.00, 5.00, 47.00,
     NULL, NULL, DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY), NULL, NULL, NULL,
     '新顾客', '13900000003', '演示市演示区', '幸福路200号', DATE_SUB(NOW(), INTERVAL 2 DAY)),
    (900008, 'SEED202609150002', 900002, 900004, 900003, 2,
     34.00, NULL, 0.00, 0.00, 34.00,
     NULL, NULL, NULL, NULL, NULL, NULL, '不要香菜',
     '新顾客', '13900000003', '演示市演示区', '幸福路200号', DATE_SUB(NOW(), INTERVAL 30 MINUTE))
ON DUPLICATE KEY UPDATE
    user_id = VALUES(user_id),
    shop_id = VALUES(shop_id),
    address_book_id = VALUES(address_book_id),
    status = VALUES(status),
    amount = VALUES(amount),
    coupon_code = VALUES(coupon_code),
    discount_amount = VALUES(discount_amount),
    delivery_fee = VALUES(delivery_fee),
    payable_amount = VALUES(payable_amount),
    dispatched_at = VALUES(dispatched_at),
    completed_at = VALUES(completed_at),
    cancelled_at = VALUES(cancelled_at),
    cancel_reason = VALUES(cancel_reason),
    remark = VALUES(remark),
    consignee = VALUES(consignee),
    phone = VALUES(phone),
    region = VALUES(region),
    address_detail = VALUES(address_detail),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO order_details (
    id, order_id, dish_id, setmeal_id, item_type, item_name, item_image, dish_flavor, unit_price, quantity, amount
) VALUES
    (900001, 900001, 900001, NULL,   1, '招牌牛肉饭',   NULL, '微辣', 18.00, 2, 36.00),
    (900002, 900002, NULL,   900004, 2, '川味双人餐',   NULL, NULL,   68.00, 1, 68.00),
    (900003, 900003, NULL,   900003, 2, '深夜撸串套餐', NULL, NULL,   49.00, 1, 49.00),
    (900004, 900004, 900002, NULL,   1, '香煎鸡腿饭',   NULL, NULL,   22.00, 1, 22.00),
    (900005, 900005, 900001, NULL,   1, '招牌牛肉饭',   NULL, '不辣', 18.00, 1, 18.00),
    (900006, 900006, 900014, NULL,   1, '鲜肉包',       NULL, NULL,   3.00,  2, 6.00),
    (900007, 900006, 900015, NULL,   1, '小米粥',       NULL, NULL,   4.00,  1, 4.00),
    (900008, 900007, 900009, NULL,   1, '羊肉串（10串）', NULL, '中辣', 30.00, 1, 30.00),
    (900009, 900007, 900012, NULL,   1, '冰镇啤酒',     NULL, NULL,   6.00,  2, 12.00),
    (900010, 900008, 900016, NULL,   1, '麻婆豆腐',     NULL, '微辣', 18.00, 1, 18.00),
    (900011, 900008, 900020, NULL,   1, '担担面',       NULL, NULL,   16.00, 1, 16.00)
ON DUPLICATE KEY UPDATE
    order_id = VALUES(order_id),
    dish_id = VALUES(dish_id),
    setmeal_id = VALUES(setmeal_id),
    item_type = VALUES(item_type),
    item_name = VALUES(item_name),
    dish_flavor = VALUES(dish_flavor),
    unit_price = VALUES(unit_price),
    quantity = VALUES(quantity),
    amount = VALUES(amount);

-- 红包模板（金额单位：分）。900002 是新人礼包，注册即发；900004 是商家店铺券
INSERT INTO coupon_templates (
    id, name, type, face_value, threshold, discount_rate, max_discount, category_id, shop_id,
    valid_mode, valid_from, valid_to, valid_hours, total_stock, remaining_stock, per_user_limit, status,
    inflatable, inflate_max, inflate_min_step, inflate_max_step, inflate_times, inflate_valid_hours, inflate_mode, inflate_task_rules
) VALUES
    (900001, '平台满 30 减 12',     2, 1200, 3000, NULL, NULL, NULL, NULL,
     2, NULL, NULL, 72, 1000, 998, 1, 1,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL),
    (900002, '新人无门槛 5 元',      1, 500, 0, NULL, NULL, NULL, NULL,
     2, NULL, NULL, 168, 10000, 9999, 1, 1,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL),
    (900003, '免配送费券',           5, 0, 2000, NULL, NULL, NULL, NULL,
     2, NULL, NULL, 48, 500, 500, 2, 1,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL),
    (900004, '川香小馆专属满 50 减 8', 2, 800, 5000, NULL, NULL, NULL, 900004,
     2, NULL, NULL, 72, 200, 200, 1, 1,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL),
    (900005, '可膨胀红包 3 元起',     1, 300, 0, NULL, NULL, NULL, NULL,
     2, NULL, NULL, 72, 300, 300, 1, 1,
     1, 1500, 100, 300, 3, 24, 1, NULL),
    (900006, '草稿：八折券封顶 10 元', 3, 0, 2000, 80, 1000, NULL, NULL,
     2, NULL, NULL, 72, 100, 100, 1, 0,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL),
    (900007, '轻食店专属满 20 减 3',   2, 300, 2000, NULL, NULL, NULL, 900001,
     2, NULL, NULL, 72, 300, 300, 1, 1,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL),
    (900008, '烧烤夜宵专属满 60 减 10', 2, 1000, 6000, NULL, NULL, NULL, 900002,
     2, NULL, NULL, 48, 200, 200, 1, 1,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL),
    (900009, '早餐铺无门槛 1 元',       1, 100, 0, NULL, NULL, NULL, 900003,
     2, NULL, NULL, 24, 500, 500, 2, 1,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL),
    (900010, '川香二店开业满 30 减 5（草稿）', 2, 500, 3000, NULL, NULL, NULL, 900005,
     2, NULL, NULL, 72, 100, 100, 1, 0,
     0, NULL, NULL, NULL, NULL, NULL, 1, NULL)
ON DUPLICATE KEY UPDATE
    name = VALUES(name),
    type = VALUES(type),
    face_value = VALUES(face_value),
    threshold = VALUES(threshold),
    discount_rate = VALUES(discount_rate),
    max_discount = VALUES(max_discount),
    category_id = VALUES(category_id),
    shop_id = VALUES(shop_id),
    valid_mode = VALUES(valid_mode),
    valid_hours = VALUES(valid_hours),
    total_stock = VALUES(total_stock),
    remaining_stock = VALUES(remaining_stock),
    per_user_limit = VALUES(per_user_limit),
    status = VALUES(status),
    inflatable = VALUES(inflatable),
    inflate_max = VALUES(inflate_max),
    inflate_min_step = VALUES(inflate_min_step),
    inflate_max_step = VALUES(inflate_max_step),
    inflate_times = VALUES(inflate_times),
    inflate_valid_hours = VALUES(inflate_valid_hours),
    inflate_mode = VALUES(inflate_mode),
    inflate_task_rules = VALUES(inflate_task_rules),
    updated_at = CURRENT_TIMESTAMP;

-- 演示顾客已领的红包：一张已用在订单 900002 上，一张未使用，一张新人券
INSERT INTO coupons (
    id, code, template_id, user_id, request_id, face_value, status, valid_from, valid_to, inflate_count, order_id, version
) VALUES
    (900001, 'SEEDCPN0001', 900001, 900001, 'SEED:900001:900001', 1200, 2, DATE_SUB(NOW(), INTERVAL 4 DAY), DATE_ADD(NOW(), INTERVAL 30 DAY), 0, 900002, 1),
    (900002, 'SEEDCPN0002', 900001, 900001, 'SEED:900001:900001:2', 1200, 1, DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_ADD(NOW(), INTERVAL 30 DAY), 0, NULL, 0),
    (900003, 'SEEDCPN0003', 900002, 900001, 'REGISTER:900001:900002', 500, 1, DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_ADD(NOW(), INTERVAL 30 DAY), 0, NULL, 0)
ON DUPLICATE KEY UPDATE
    template_id = VALUES(template_id),
    user_id = VALUES(user_id),
    face_value = VALUES(face_value),
    status = VALUES(status),
    valid_from = VALUES(valid_from),
    valid_to = VALUES(valid_to),
    inflate_count = VALUES(inflate_count),
    order_id = VALUES(order_id),
    version = VALUES(version),
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO coupon_logs (
    id, coupon_id, coupon_code, user_id, action, amount_before, amount_after, platform_share, merchant_share, source, task_type
) VALUES
    (900001, 900001, 'SEEDCPN0001', 900001, 'GRANT', 0, 1200, 0, 0, 'SEED', NULL),
    (900002, 900001, 'SEEDCPN0001', 900001, 'USE', 1200, 0, 700, 500, 'ORDER:900002', NULL),
    (900003, 900002, 'SEEDCPN0002', 900001, 'GRANT', 0, 1200, 0, 0, 'SEED', NULL),
    (900004, 900003, 'SEEDCPN0003', 900001, 'GRANT', 0, 500, 0, 0, 'REGISTER:900001:900002', NULL)
ON DUPLICATE KEY UPDATE
    coupon_id = VALUES(coupon_id),
    action = VALUES(action),
    amount_before = VALUES(amount_before),
    amount_after = VALUES(amount_after),
    platform_share = VALUES(platform_share),
    merchant_share = VALUES(merchant_share),
    source = VALUES(source);

COMMIT;
