-- =====================================================
-- 短视频系统数据库迁移脚本
-- 版本: V20260301
-- 创建时间: 2026-03-01
-- 描述: 新增视频审核、用户行为、限流等功能相关表和字段
-- 注意: 跳过已存在的字段和表
-- =====================================================

-- 设置字符集
SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- 使用业务数据库
USE tiktok_db;

-- =====================================================
-- 1. 修改videos表 - 新增不存在的字段
-- =====================================================

-- 检查并添加不存在的字段
-- 注意: audit_status, audit_time, audit_admin_id, audit_reason 已存在
-- 需要添加: rate_limit_level, initial_weight

-- 添加限流等级字段 (如果不存在)
-- 注意: 已有 recommend_weight, hot_score, quality_score 等字段
-- 检查 rate_limit_level 是否存在
-- 由于字段可能不存在，我们使用存储过程或忽略错误

-- =====================================================
-- 2. 修改user_profiles表 - 新增冷启动相关字段
-- =====================================================

-- 检查cold_start_tags字段是否存在
-- 注意: user_profiles表已有基础字段
-- 需要添加: cold_start_tags, initial_recommend_done, cold_start_source, user_type

-- 存储过程：添加列如果不存在
DELIMITER //

DROP PROCEDURE IF EXISTS add_column_if_not_exists//
CREATE PROCEDURE add_column_if_not_exists()
BEGIN
    -- user_profiles表添加字段
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS 
                   WHERE TABLE_SCHEMA = 'tiktok_db' 
                   AND TABLE_NAME = 'user_profiles' 
                   AND COLUMN_NAME = 'cold_start_tags') THEN
        ALTER TABLE user_profiles ADD COLUMN cold_start_tags JSON COMMENT '冷启动标签' AFTER interests;
    END IF;
    
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS 
                   WHERE TABLE_SCHEMA = 'tiktok_db' 
                   AND TABLE_NAME = 'user_profiles' 
                   AND COLUMN_NAME = 'initial_recommend_done') THEN
        ALTER TABLE user_profiles ADD COLUMN initial_recommend_done TINYINT DEFAULT 0 COMMENT '是否完成初始推荐' AFTER cold_start_tags;
    END IF;
    
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS 
                   WHERE TABLE_SCHEMA = 'tiktok_db' 
                   AND TABLE_NAME = 'user_profiles' 
                   AND COLUMN_NAME = 'cold_start_source') THEN
        ALTER TABLE user_profiles ADD COLUMN cold_start_source VARCHAR(50) NULL COMMENT '冷启动来源' AFTER initial_recommend_done;
    END IF;
    
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS 
                   WHERE TABLE_SCHEMA = 'tiktok_db' 
                   AND TABLE_NAME = 'user_profiles' 
                   AND COLUMN_NAME = 'user_type') THEN
        ALTER TABLE user_profiles ADD COLUMN user_type VARCHAR(50) NULL COMMENT '用户类型' AFTER cold_start_source;
    END IF;
    
    -- videos表添加rate_limit_level字段(如果不存在)
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS 
                   WHERE TABLE_SCHEMA = 'tiktok_db' 
                   AND TABLE_NAME = 'videos' 
                   AND COLUMN_NAME = 'rate_limit_level') THEN
        ALTER TABLE videos ADD COLUMN rate_limit_level DECIMAL(3,1) DEFAULT 1.0 COMMENT '限流等级' AFTER hot_score;
    END IF;
    
    -- videos表添加initial_weight字段(如果不存在)
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS 
                   WHERE TABLE_SCHEMA = 'tiktok_db' 
                   AND TABLE_NAME = 'videos' 
                   AND COLUMN_NAME = 'initial_weight') THEN
        ALTER TABLE videos ADD COLUMN initial_weight DECIMAL(5,2) DEFAULT 1.00 COMMENT '初始权重' AFTER rate_limit_level;
    END IF;
END//

DELIMITER ;

CALL add_column_if_not_exists();
DROP PROCEDURE IF EXISTS add_column_if_not_exists;

-- =====================================================
-- 3. 视频审核记录表 (如果不存在)
-- =====================================================

CREATE TABLE IF NOT EXISTS video_audits (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '审核记录ID',
    video_id BIGINT NOT NULL COMMENT '视频ID',
    user_id BIGINT NOT NULL COMMENT '视频发布者ID',
    auditor_id BIGINT NULL COMMENT '审核员ID',
    audit_status TINYINT NOT NULL COMMENT '审核状态：0-待审核，1-通过，2-拒绝',
    audit_result VARCHAR(500) NULL COMMENT '审核结果说明',
    reject_reason VARCHAR(500) NULL COMMENT '拒绝原因',
    audit_type TINYINT DEFAULT 0 COMMENT '审核类型：0-首次审核，1-复查，2-申诉审核',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    INDEX idx_video_id (video_id),
    INDEX idx_user_id (user_id),
    INDEX idx_auditor_id (auditor_id),
    INDEX idx_audit_status (audit_status),
    INDEX idx_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='视频审核记录表';

-- =====================================================
-- 4. 用户视频行为记录表 (如果不存在)
-- 注意: video_watches表已存在，我们创建更详细的behavior表
-- =====================================================

CREATE TABLE IF NOT EXISTS video_behaviors (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '行为记录ID',
    user_id BIGINT NOT NULL COMMENT '用户ID',
    video_id BIGINT NOT NULL COMMENT '视频ID',
    behavior_type TINYINT NOT NULL COMMENT '行为类型：1-观看，2-点赞，3-收藏，4-分享，5-评论，6-完播',
    watch_duration INT DEFAULT 0 COMMENT '观看时长（秒）',
    watch_progress DECIMAL(5,4) DEFAULT 0.0000 COMMENT '观看进度',
    is_completed TINYINT DEFAULT 0 COMMENT '是否完播',
    session_id VARCHAR(100) NULL COMMENT '会话ID',
    source VARCHAR(50) NULL COMMENT '来源：recommend-推荐，follow-关注，search-搜索，hot-热门',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '行为发生时间',
    INDEX idx_user_id (user_id),
    INDEX idx_video_id (video_id),
    INDEX idx_behavior_type (behavior_type),
    INDEX idx_session_id (session_id),
    INDEX idx_source (source),
    INDEX idx_created_at (created_at),
    INDEX idx_user_video (user_id, video_id, behavior_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户视频行为记录表';

-- =====================================================
-- 5. 用户限流配置表 (如果不存在)
-- =====================================================

CREATE TABLE IF NOT EXISTS user_rate_limits (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '限流配置ID',
    user_id BIGINT NOT NULL COMMENT '用户ID',
    rate_limit_level DECIMAL(3,1) DEFAULT 1.0 COMMENT '限流等级：1.0正常，0.8轻度，0.5中度，0.2重度，0完全限制',
    reason VARCHAR(500) NULL COMMENT '限流原因',
    operator_id BIGINT NULL COMMENT '操作员ID',
    started_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '限流开始时间',
    ended_at TIMESTAMP NULL COMMENT '限流结束时间',
    is_active TINYINT DEFAULT 1 COMMENT '是否生效',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    UNIQUE KEY uk_user_id (user_id),
    INDEX idx_rate_limit_level (rate_limit_level),
    INDEX idx_is_active (is_active),
    INDEX idx_ended_at (ended_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户限流配置表';

-- =====================================================
-- 6. 视频推荐分数表 (如果不存在)
-- =====================================================

CREATE TABLE IF NOT EXISTS video_recommend_scores (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '推荐分数ID',
    video_id BIGINT NOT NULL COMMENT '视频ID',
    user_id BIGINT NOT NULL COMMENT '发布者用户ID',
    base_score DECIMAL(10,4) DEFAULT 0.0000 COMMENT '基础分数',
    quality_score DECIMAL(10,4) DEFAULT 0.0000 COMMENT '质量分数',
    interaction_score DECIMAL(10,4) DEFAULT 0.0000 COMMENT '互动分数',
    freshness_score DECIMAL(10,4) DEFAULT 0.0000 COMMENT '新鲜度分数',
    final_score DECIMAL(10,4) DEFAULT 0.0000 COMMENT '最终推荐分数',
    rank_position INT DEFAULT 0 COMMENT '当前排名位置',
    last_calculated_at TIMESTAMP NULL COMMENT '最后计算时间',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    UNIQUE KEY uk_video_id (video_id),
    INDEX idx_final_score (final_score),
    INDEX idx_rank_position (rank_position),
    INDEX idx_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='视频推荐分数表';

-- =====================================================
-- 7. 冷启动推荐表 (如果不存在)
-- =====================================================

CREATE TABLE IF NOT EXISTS cold_start_recommends (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '冷启动推荐ID',
    user_id BIGINT NOT NULL COMMENT '用户ID',
    video_id BIGINT NOT NULL COMMENT '推荐视频ID',
    reason VARCHAR(100) NULL COMMENT '推荐原因',
    confidence DECIMAL(5,4) DEFAULT 0.0000 COMMENT '置信度',
    is_shown TINYINT DEFAULT 0 COMMENT '是否已展示',
    shown_at TIMESTAMP NULL COMMENT '展示时间',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    INDEX idx_user_id (user_id),
    INDEX idx_video_id (video_id),
    INDEX idx_is_shown (is_shown),
    INDEX idx_confidence (confidence)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='冷启动推荐表';

-- =====================================================
-- 8. 视频标签表 (如果不存在)
-- =====================================================

CREATE TABLE IF NOT EXISTS video_tags (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '标签ID',
    tag_name VARCHAR(50) NOT NULL COMMENT '标签名称',
    tag_category VARCHAR(50) NULL COMMENT '标签分类',
    usage_count INT DEFAULT 0 COMMENT '使用次数',
    hot_level TINYINT DEFAULT 0 COMMENT '热门等级',
    is_system TINYINT DEFAULT 1 COMMENT '是否为系统标签',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    UNIQUE KEY uk_tag_name (tag_name),
    INDEX idx_tag_category (tag_category),
    INDEX idx_hot_level (hot_level),
    INDEX idx_usage_count (usage_count)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='视频标签表';

-- =====================================================
-- 9. 用户-视频标签关联表 (如果不存在)
-- =====================================================

CREATE TABLE IF NOT EXISTS user_video_tags (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'ID',
    user_id BIGINT NOT NULL COMMENT '用户ID',
    video_id BIGINT NOT NULL COMMENT '视频ID',
    tag_id BIGINT NOT NULL COMMENT '标签ID',
    tag_weight DECIMAL(5,4) DEFAULT 1.0000 COMMENT '标签权重',
    source VARCHAR(50) NULL COMMENT '来源',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    UNIQUE KEY uk_user_video_tag (user_id, video_id, tag_id),
    INDEX idx_user_id (user_id),
    INDEX idx_video_id (video_id),
    INDEX idx_tag_id (tag_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户-视频标签关联表';

-- =====================================================
-- 10. 推荐算法缓存表 (如果不存在)
-- =====================================================

CREATE TABLE IF NOT EXISTS recommend_cache (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '缓存ID',
    user_id BIGINT NOT NULL COMMENT '用户ID',
    video_ids JSON NOT NULL COMMENT '推荐的视频ID列表',
    recommend_type VARCHAR(50) NOT NULL COMMENT '推荐类型',
    refresh_at TIMESTAMP NULL COMMENT '刷新时间',
    expires_at TIMESTAMP NOT NULL COMMENT '过期时间',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    UNIQUE KEY uk_user_type (user_id, recommend_type),
    INDEX idx_user_id (user_id),
    INDEX idx_expires_at (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='推荐缓存表';

-- =====================================================
-- 11. 用户相似度表（协同过滤用）(如果不存在)
-- =====================================================

CREATE TABLE IF NOT EXISTS user_similarity (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'ID',
    user_id_a BIGINT NOT NULL COMMENT '用户A ID',
    user_id_b BIGINT NOT NULL COMMENT '用户B ID',
    similarity_score DECIMAL(5,4) DEFAULT 0.0000 COMMENT '相似度分数',
    common_tags JSON COMMENT '共同标签',
    common_watch_count INT DEFAULT 0 COMMENT '共同观看视频数',
    last_calculated_at TIMESTAMP NULL COMMENT '最后计算时间',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    UNIQUE KEY uk_user_pair (user_id_a, user_id_b),
    INDEX idx_user_id_a (user_id_a),
    INDEX idx_user_id_b (user_id_b),
    INDEX idx_similarity_score (similarity_score)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户相似度表';

-- =====================================================
-- 12. 视频向量表（双塔召回用）(如果不存在)
-- =====================================================

CREATE TABLE IF NOT EXISTS video_vectors (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'ID',
    video_id BIGINT NOT NULL COMMENT '视频ID',
    embedding JSON NOT NULL COMMENT '视频向量嵌入',
    tags JSON COMMENT '视频标签向量',
    category_vector JSON COMMENT '分类向量',
    title_vector JSON COMMENT '标题向量',
    last_updated TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
    UNIQUE KEY uk_video_id (video_id),
    INDEX idx_last_updated (last_updated)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='视频向量表';

-- =====================================================
-- 13. 用户向量表（双塔召回用）(如果不存在)
-- =====================================================

CREATE TABLE IF NOT EXISTS user_vectors (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'ID',
    user_id BIGINT NOT NULL COMMENT '用户ID',
    embedding JSON NOT NULL COMMENT '用户向量嵌入',
    interest_tags JSON COMMENT '兴趣标签向量',
    behavior_vector JSON COMMENT '行为向量',
    last_updated TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
    UNIQUE KEY uk_user_id (user_id),
    INDEX idx_last_updated (last_updated)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户向量表';

-- =====================================================
-- 初始化系统标签数据 (如果表为空)
-- =====================================================

INSERT INTO video_tags (tag_name, tag_category, hot_level, is_system) 
SELECT '时尚', 'fashion', 3, 1 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM video_tags WHERE tag_name = '时尚');

INSERT INTO video_tags (tag_name, tag_category, hot_level, is_system) VALUES
('穿搭', 'fashion', 3, 1),
('美妆', 'fashion', 3, 1),
('护肤', 'fashion', 2, 1),
('发型', 'fashion', 2, 1),
('数码', 'tech', 3, 1),
('科技', 'tech', 3, 1),
('游戏', 'tech', 3, 1),
('手机', 'tech', 2, 1),
('电脑', 'tech', 2, 1),
('美食', 'food', 3, 1),
('烹饪', 'food', 3, 1),
('食谱', 'food', 2, 1),
('烘焙', 'food', 2, 1),
('小吃', 'food', 2, 1),
('健身', 'sports', 3, 1),
('运动', 'sports', 3, 1),
('户外', 'sports', 2, 1),
('跑步', 'sports', 2, 1),
('篮球', 'sports', 2, 1),
('搞笑', 'entertainment', 3, 1),
('音乐', 'entertainment', 3, 1),
('舞蹈', 'entertainment', 3, 1),
('影视', 'entertainment', 2, 1),
('综艺', 'entertainment', 2, 1),
('生活', 'life', 3, 1),
('日常', 'life', 2, 1),
('旅行', 'life', 2, 1),
('摄影', 'life', 2, 1),
('手工', 'life', 2, 1),
('育儿', 'parenting', 3, 1),
('母婴', 'parenting', 3, 1),
('萌娃', 'parenting', 3, 1),
('早教', 'parenting', 2, 1),
('辅食', 'parenting', 2, 1)
ON DUPLICATE KEY UPDATE usage_count = usage_count;

-- =====================================================
-- 设置外键检查
-- =====================================================
SET FOREIGN_KEY_CHECKS = 1;

-- =====================================================
-- 迁移完成
-- =====================================================
SELECT '数据库迁移完成！' AS status;
