-- Migration: Add order expiration and alipay trade number fields
-- Date: 2026-02-03

-- 添加订单过期时间字段
ALTER TABLE orders
ADD COLUMN expire_at DATETIME DEFAULT NULL COMMENT '订单过期时间（用于支付宝订单等场景）' AFTER updated_at;

-- 添加支付宝交易号字段
ALTER TABLE orders
ADD COLUMN alipay_trade_no VARCHAR(64) DEFAULT NULL COMMENT '支付宝交易号（用于支付宝支付场景）' AFTER expire_at;

-- 更新现有订单的过期时间（设置为创建时间+30分钟）
UPDATE orders
SET expire_at = DATE_ADD(created_at, INTERVAL 30 MINUTE)
WHERE expire_at IS NULL AND status = 'PENDING';
