
-- V1__create_basic_tables.sql
-- 数据库：MySQL 8.4
-- 功能：初始化奶茶点单系统的五张基础实体表


-- ==================================================
-- 1. 饮品表 drinks
-- ==================================================
CREATE TABLE drinks (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '饮品ID',
    name VARCHAR(50) NOT NULL COMMENT '饮品名称',
    category VARCHAR(30) NOT NULL COMMENT '饮品分类',
    base_price DECIMAL(10, 2) NOT NULL COMMENT '基础单价',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0禁用，1启用',

    PRIMARY KEY (id),

    CONSTRAINT chk_drinks_price CHECK (base_price >= 0),
    CONSTRAINT chk_drinks_status CHECK (status IN (0, 1))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COMMENT = '基础饮品目录';


-- ==================================================
-- 2. 配料表 toppings
-- ==================================================
CREATE TABLE toppings (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '配料ID',
    name VARCHAR(50) NOT NULL COMMENT '配料名称',
    price DECIMAL(10, 2) NOT NULL COMMENT '配料单价',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0禁用，1启用',

    PRIMARY KEY (id),

    CONSTRAINT chk_toppings_price CHECK (price >= 0),
    CONSTRAINT chk_toppings_status CHECK (status IN (0, 1))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COMMENT = '可选配料目录';


-- ==================================================
-- 3. 优惠规则表 promotions
-- ==================================================
CREATE TABLE promotions (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '优惠规则ID',
    name VARCHAR(60) NOT NULL COMMENT '优惠名称',
    type TINYINT NOT NULL COMMENT '类型：1折扣，2满减',

    discount_rate DECIMAL(5, 4) DEFAULT NULL
        COMMENT '折扣比例，例如0.9000表示九折',

    threshold_amount DECIMAL(10, 2) DEFAULT NULL
        COMMENT '满减门槛金额',

    reduction_amount DECIMAL(10, 2) DEFAULT NULL
        COMMENT '满减优惠金额',

    status TINYINT NOT NULL DEFAULT 1
        COMMENT '状态：0禁用，1启用',

    PRIMARY KEY (id),

    CONSTRAINT chk_promotions_type CHECK (type IN (1, 2)),
    CONSTRAINT chk_promotions_status CHECK (status IN (0, 1)),

    CONSTRAINT chk_promotions_params CHECK (
        (
            type = 1
            AND discount_rate IS NOT NULL
            AND discount_rate > 0
            AND discount_rate <= 1
            AND threshold_amount IS NULL
            AND reduction_amount IS NULL
        )
        OR
        (
            type = 2
            AND discount_rate IS NULL
            AND threshold_amount IS NOT NULL
            AND reduction_amount IS NOT NULL
            AND threshold_amount > 0
            AND reduction_amount > 0
            AND reduction_amount <= threshold_amount
        )
    )
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COMMENT = '整单优惠规则';


-- ==================================================
-- 4. 订单主表 orders
-- ==================================================
CREATE TABLE orders (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '订单内部ID',

    order_no VARCHAR(64) NOT NULL COMMENT '业务订单编号',

    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        COMMENT '确认下单时间',

    promotion_type TINYINT NOT NULL DEFAULT 0
        COMMENT '优惠类型快照：0无优惠，1折扣，2满减',

    promotion_name VARCHAR(60) NOT NULL DEFAULT '无优惠'
        COMMENT '优惠名称快照',

    original_paid DECIMAL(10, 2) NOT NULL
        COMMENT '原价合计',

    discount DECIMAL(10, 2) NOT NULL DEFAULT 0.00
        COMMENT '优惠金额',

    actual_paid DECIMAL(10, 2) NOT NULL
        COMMENT '最终应付金额',

    PRIMARY KEY (id),

    UNIQUE KEY uk_orders_order_no (order_no),

    KEY idx_orders_created_at (created_at),

    CONSTRAINT chk_orders_promotion_type
        CHECK (promotion_type IN (0, 1, 2)),

    CONSTRAINT chk_orders_amount CHECK (
        original_paid >= 0
        AND discount >= 0
        AND discount <= original_paid
        AND actual_paid >= 0
        AND actual_paid = original_paid - discount
    )
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COMMENT = '订单主信息及结算快照';


-- ==================================================
-- 5. 逐杯订单明细表 order_items
-- ==================================================
CREATE TABLE order_items (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '订单明细ID',

    order_id BIGINT NOT NULL COMMENT '所属订单ID',

    line_no INT NOT NULL COMMENT '订单内杯项序号',

    drink_name VARCHAR(50) NOT NULL COMMENT '饮品名称快照',

    unit_price DECIMAL(10, 2) NOT NULL
        COMMENT '单杯含配料价格',

    topping_list JSON NOT NULL
        COMMENT '配料名称及价格JSON快照',

    PRIMARY KEY (id),

    UNIQUE KEY uk_order_items_line_no (order_id, line_no),

    KEY idx_order_items_drink_name (drink_name),

    CONSTRAINT fk_order_items_order
        FOREIGN KEY (order_id)
        REFERENCES orders (id)
        ON DELETE RESTRICT
        ON UPDATE RESTRICT,

    CONSTRAINT chk_order_items_line_no CHECK (line_no > 0),

    CONSTRAINT chk_order_items_price CHECK (unit_price >= 0),

    CONSTRAINT chk_order_items_toppings
        CHECK (JSON_TYPE(topping_list) = 'ARRAY')
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COMMENT = '逐杯订单历史明细';
