-- MySQL初始化脚本
-- 创建业务数据库和Nacos数据库

-- 创建TikTok业务数据库
CREATE DATABASE IF NOT EXISTS tiktok_db
CHARACTER SET utf8mb4
COLLATE utf8mb4_unicode_ci;

-- 创建Nacos注册中心数据库
CREATE DATABASE IF NOT EXISTS nacos
CHARACTER SET utf8mb4
COLLATE utf8mb4_unicode_ci;

-- 创建用户并授予权限
CREATE USER IF NOT EXISTS 'Lgy'@'%' IDENTIFIED BY 'Lgy123456';
GRANT ALL PRIVILEGES ON tiktok_db.* TO 'Lgy'@'%';
GRANT ALL PRIVILEGES ON nacos.* TO 'Lgy'@'%';
FLUSH PRIVILEGES;
