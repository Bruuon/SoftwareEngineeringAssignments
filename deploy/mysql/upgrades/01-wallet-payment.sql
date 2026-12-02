-- 已有订单库沿用原数据，只扩大支付方式约束。
SET @payment_rule = (
    SELECT cc.CHECK_CLAUSE
      FROM information_schema.CHECK_CONSTRAINTS cc
     WHERE cc.CONSTRAINT_SCHEMA = 'elm_trade'
       AND cc.CONSTRAINT_NAME = 'chk_orders_payment_method'
);
SET @upgrade = IF(
    @payment_rule IS NOT NULL AND @payment_rule NOT LIKE '%2%',
    'ALTER TABLE elm_trade.orders DROP CHECK chk_orders_payment_method, ADD CONSTRAINT chk_orders_payment_method CHECK (payment_method IS NULL OR payment_method IN (1, 2))',
    'SELECT 1'
);
PREPARE wallet_upgrade FROM @upgrade;
EXECUTE wallet_upgrade;
DEALLOCATE PREPARE wallet_upgrade;
