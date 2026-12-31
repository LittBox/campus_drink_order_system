-- 修复 promotions 表字段与 Promotion 实体的映射问题
-- 保留原有优惠业务规则及数据完整性约束
-- 兼容已经手动修改过字段名称的数据库
-- 适用于 MySQL 8.0.16+

-- 1. 删除原有 CHECK 约束（如果存在）
SET @sql = IF(
    EXISTS (
        SELECT 1
        FROM information_schema.TABLE_CONSTRAINTS
        WHERE CONSTRAINT_SCHEMA = DATABASE()
          AND TABLE_NAME = 'promotions'
          AND CONSTRAINT_NAME = 'chk_promotions_params'
          AND CONSTRAINT_TYPE = 'CHECK'
    ),
    'ALTER TABLE promotions DROP CHECK chk_promotions_params',
    'SELECT 1'
);

PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;


-- 2. 重命名满减门槛字段
SET @sql = IF(
    EXISTS (
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'promotions'
          AND COLUMN_NAME = 'threshold_amount'
    ),
    'ALTER TABLE promotions RENAME COLUMN threshold_amount TO threshold',
    'SELECT 1'
);

PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;


-- 3. 重命名满减金额字段
SET @sql = IF(
    EXISTS (
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'promotions'
          AND COLUMN_NAME = 'reduction_amount'
    ),
    'ALTER TABLE promotions RENAME COLUMN reduction_amount TO reduction',
    'SELECT 1'
);

PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;


-- 4. 统一折扣率字段名称
SET @sql = IF(
    EXISTS (
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'promotions'
          AND COLUMN_NAME = 'discountRate'
    ),
    'ALTER TABLE promotions RENAME COLUMN discountRate TO discount_rate',
    'SELECT 1'
);

PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;


-- 5. 恢复原有 CHECK 约束
-- 仅替换字段名称，不改变原有业务校验逻辑
ALTER TABLE promotions
ADD CONSTRAINT chk_promotions_params
CHECK (
    (
        `type` = 1
        AND discount_rate IS NOT NULL
        AND discount_rate > 0
        AND discount_rate <= 1
        AND threshold IS NULL
        AND reduction IS NULL
    )
    OR
    (
        `type` = 2
        AND discount_rate IS NULL
        AND threshold IS NOT NULL
        AND reduction IS NOT NULL
        AND threshold > 0
        AND reduction > 0
        AND reduction <= threshold
    )
);