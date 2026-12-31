ALTER TABLE drinks ADD COLUMN image VARCHAR(80);
ALTER TABLE orders ADD COLUMN stage VARCHAR(16) NOT NULL DEFAULT 'PENDING';
CREATE INDEX idx_stage_time ON orders(stage,created_at);
ALTER TABLE order_items ADD COLUMN drink_id BIGINT;
ALTER TABLE order_items ADD COLUMN category VARCHAR(30);
ALTER TABLE order_items ADD COLUMN image VARCHAR(80);
UPDATE order_items i JOIN drinks d ON i.drink_name=d.name SET i.drink_id=d.id,i.category=d.category;
