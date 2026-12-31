-- R3 缺陷修复
-- 统一使用订单主键 id 作为业务订单号
-- 删除冗余的 order_no 字段及其唯一索引

ALTER TABLE `orders`
    DROP INDEX `uk_orders_order_no`,
    DROP COLUMN `order_no`,
    MODIFY COLUMN `id` BIGINT NOT NULL AUTO_INCREMENT
        COMMENT '订单ID，同时作为业务订单号';