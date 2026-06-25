package repository

import (
	"context"
	"database/sql"
	"encoding/json"
	"fmt"
	"math/rand"
	"strings"
	"time"

	"github.com/tiktok/recommend-service/internal/model"

	_ "github.com/go-sql-driver/mysql"
	"github.com/redis/go-redis/v9"
	"go.uber.org/zap"
)

type RecommendRepository struct {
	db     *sql.DB
	redis  *redis.Client
	logger *zap.Logger
}

func NewRecommendRepository(db *sql.DB, redisClient *redis.Client, logger *zap.Logger) *RecommendRepository {
	return &RecommendRepository{
		db:     db,
		redis:  redisClient,
		logger: logger,
	}
}

// GetUserByID 根据用户ID获取用户信息
func (r *RecommendRepository) GetUserByID(userID int64) (*model.User, error) {
	query := `SELECT id, username, nickname, COALESCE(avatar, '') as avatar, gender, birthday, COALESCE(signature, '') as signature, 
			  follow_count, follower_count, video_count, like_count, status 
			  FROM users WHERE id = ?`

	var user model.User
	var birthday []byte
	err := r.db.QueryRow(query, userID).Scan(
		&user.ID, &user.Username, &user.Nickname, &user.Avatar,
		&user.Gender, &birthday, &user.Signature,
		&user.FollowCount, &user.FollowerCount, &user.VideoCount,
		&user.LikeCount, &user.Status,
	)
	if err != nil {
		return nil, err
	}
	if len(birthday) > 0 {
		user.Birthday, _ = time.Parse("2006-01-02", string(birthday))
	}
	return &user, nil
}

// GetUserProfile 获取用户画像
func (r *RecommendRepository) GetUserProfile(userID int64) (*model.UserProfile, error) {
	query := `SELECT id, user_id, COALESCE(interests, '') as interests, COALESCE(behavior_tags, '') as behavior_tags,
			  COALESCE(cold_start_tags, '[]') as cold_start_tags,
			  COALESCE(initial_recommend_done, 0) as initial_recommend_done, COALESCE(cold_start_source, '') as cold_start_source,
			  COALESCE(user_type, '') as user_type, COALESCE(watch_history, '[]') as watch_history,
			  COALESCE(device_info, '') as device_info, COALESCE(location_info, '') as location_info
			  FROM user_profiles WHERE user_id = ?`

	var profile model.UserProfile
	err := r.db.QueryRow(query, userID).Scan(
		&profile.ID, &profile.UserID, &profile.Interests, &profile.BehaviorTags,
		&profile.ColdStartTags, &profile.InitialRecommendDone, &profile.ColdStartSource,
		&profile.UserType, &profile.WatchHistory, &profile.DeviceInfo, &profile.LocationInfo,
	)
	if err == sql.ErrNoRows {
		return nil, nil
	}
	if err != nil {
		return nil, err
	}
	return &profile, nil
}

// CreateUserProfile 创建用户画像
func (r *RecommendRepository) CreateUserProfile(userID int64, userType string, coldStartSource string) error {
	query := `INSERT INTO user_profiles (user_id, user_type, cold_start_tags, cold_start_source, initial_recommend_done, device_info, location_info) VALUES (?, ?, ?, ?, 0, '{}', '{}')`
	_, err := r.db.Exec(query, userID, userType, "[]", coldStartSource)
	return err
}

// UpdateUserProfile 更新用户画像
func (r *RecommendRepository) UpdateUserProfile(userID int64, profile *model.UserProfile) error {
	query := `UPDATE user_profiles SET interests = ?, behavior_tags = ?, cold_start_tags = ?,
			  initial_recommend_done = ?, user_type = ?, watch_history = ?, device_info = ?, location_info = ? WHERE user_id = ?`
	_, err := r.db.Exec(query, profile.Interests, profile.BehaviorTags, profile.ColdStartTags,
		profile.InitialRecommendDone, profile.UserType, profile.WatchHistory, profile.DeviceInfo, profile.LocationInfo, userID)
	return err
}

// GetVideosByAuditStatus 根据审核状态获取视频列表
func (r *RecommendRepository) GetVideosByAuditStatus(auditStatus int, page, pageSize int) ([]model.Video, int64, error) {
	query := `	SELECT id, user_id, title, COALESCE(description, '') as description,
			  COALESCE(cover, '') as cover, video_url, duration, size,
			  width, height, fps, bitrate, COALESCE(format, '') as format,
			  COALESCE(tags, '[]') as tags, privacy, status, audit_status,
			  recommend_weight, hot_score, quality_score, view_count, like_count,
			  comment_count, share_count, favorite_count, created_at, updated_at
			  FROM videos WHERE audit_status = ? AND status = 2 AND privacy = 0
			  ORDER BY created_at DESC LIMIT ? OFFSET ?`

	countQuery := `SELECT COUNT(*) FROM videos WHERE audit_status = ? AND status = 2 AND privacy = 0`

	var total int64
	r.db.QueryRow(countQuery, auditStatus).Scan(&total)

	offset := (page - 1) * pageSize
	rows, err := r.db.Query(query, auditStatus, pageSize, offset)
	if err != nil {
		return nil, 0, err
	}
	defer rows.Close()

	var videos []model.Video
	for rows.Next() {
		var v model.Video
		err := rows.Scan(
			&v.ID, &v.UserID, &v.Title, &v.Description, &v.Cover, &v.VideoURL,
			&v.Duration, &v.Size, &v.Width, &v.Height, &v.FPS, &v.Bitrate,
			&v.Format, &v.Tags, &v.Privacy, &v.Status, &v.AuditStatus,
			&v.RecommendScore, &v.HotScore, &v.QualityScore, &v.ViewCount, &v.LikeCount,
			&v.CommentCount, &v.ShareCount, &v.FavoriteCount, &v.CreatedAt, &v.UpdatedAt,
		)
		if err != nil {
			r.logger.Error("scan video error", zap.Error(err))
			continue
		}
		videos = append(videos, v)
	}
	return videos, total, nil
}

// GetVideosByUserID 根据用户ID获取视频列表
func (r *RecommendRepository) GetVideosByUserID(userID int64, page, pageSize int) ([]model.Video, int64, error) {
	query := `SELECT id, user_id, title, COALESCE(description, '') as description,
			  COALESCE(cover, '') as cover, video_url, duration, size,
			  width, height, fps, bitrate, COALESCE(format, '') as format,
			  COALESCE(tags, '[]') as tags, privacy, status, audit_status,
			  view_count, like_count, comment_count, share_count, favorite_count, created_at, updated_at
			  FROM videos WHERE user_id = ? AND status = 2 AND audit_status = 2
			  ORDER BY created_at DESC LIMIT ? OFFSET ?`

	countQuery := `SELECT COUNT(*) FROM videos WHERE user_id = ? AND status = 2 AND audit_status = 2`

	var total int64
	r.db.QueryRow(countQuery, userID).Scan(&total)

	offset := (page - 1) * pageSize
	rows, err := r.db.Query(query, userID, pageSize, offset)
	if err != nil {
		return nil, 0, err
	}
	defer rows.Close()

	var videos []model.Video
	for rows.Next() {
		var v model.Video
		err := rows.Scan(
			&v.ID, &v.UserID, &v.Title, &v.Description, &v.Cover, &v.VideoURL,
			&v.Duration, &v.Size, &v.Width, &v.Height, &v.FPS, &v.Bitrate,
			&v.Format, &v.Tags, &v.Privacy, &v.Status, &v.AuditStatus,
			&v.ViewCount, &v.LikeCount, &v.CommentCount, &v.ShareCount,
			&v.CreatedAt, &v.UpdatedAt,
		)
		if err != nil {
			r.logger.Error("scan video error", zap.Error(err))
			continue
		}
		videos = append(videos, v)
	}
	return videos, total, nil
}

// GetVideoByID 根据视频ID获取视频信息
func (r *RecommendRepository) GetVideoByID(videoID int64) (*model.Video, error) {
	query := `	SELECT id, user_id, title, COALESCE(description, '') as description,
			  COALESCE(cover, '') as cover, video_url, duration, size,
			  width, height, fps, bitrate, COALESCE(format, '') as format,
			  COALESCE(tags, '[]') as tags, privacy, status, audit_status,
			  recommend_weight, hot_score, quality_score, view_count, like_count,
			  comment_count, share_count, favorite_count, created_at, updated_at
			  FROM videos WHERE id = ?`

	var v model.Video
	err := r.db.QueryRow(query, videoID).Scan(
		&v.ID, &v.UserID, &v.Title, &v.Description, &v.Cover, &v.VideoURL,
		&v.Duration, &v.Size, &v.Width, &v.Height, &v.FPS, &v.Bitrate,
		&v.Format, &v.Tags, &v.Privacy, &v.Status, &v.AuditStatus,
		&v.RecommendScore, &v.HotScore, &v.QualityScore, &v.ViewCount, &v.LikeCount,
		&v.CommentCount, &v.ShareCount, &v.FavoriteCount, &v.CreatedAt, &v.UpdatedAt,
	)
	if err != nil {
		return nil, err
	}
	return &v, nil
}

// GetHotVideos 获取热门视频
func (r *RecommendRepository) GetHotVideos(page, pageSize int) ([]model.Video, int64, error) {
	query := `SELECT id, user_id, title, COALESCE(description, '') as description,
			  COALESCE(cover, '') as cover, video_url, duration, size,
			  width, height, fps, bitrate, COALESCE(format, '') as format,
			  COALESCE(tags, '[]') as tags, privacy, status, audit_status,
			  recommend_weight, hot_score, quality_score, view_count, like_count,
			  comment_count, share_count, favorite_count, created_at, updated_at
			  FROM videos WHERE status = 2 AND audit_status = 2 AND privacy = 0
			  ORDER BY (view_count * 0.3 + like_count * 0.3 + share_count * 0.2 + comment_count * 0.2) DESC
			  LIMIT ? OFFSET ?`

	countQuery := `SELECT COUNT(*) FROM videos WHERE status = 2 AND audit_status = 2 AND privacy = 0`

	var total int64
	r.db.QueryRow(countQuery).Scan(&total)

	offset := (page - 1) * pageSize
	rows, err := r.db.Query(query, pageSize, offset)
	if err != nil {
		return nil, 0, err
	}
	defer rows.Close()

	var videos []model.Video
	for rows.Next() {
		var v model.Video
		err := rows.Scan(
			&v.ID, &v.UserID, &v.Title, &v.Description, &v.Cover, &v.VideoURL,
			&v.Duration, &v.Size, &v.Width, &v.Height, &v.FPS, &v.Bitrate,
			&v.Format, &v.Tags, &v.Privacy, &v.Status, &v.AuditStatus,
			&v.RecommendScore, &v.HotScore, &v.QualityScore, &v.ViewCount, &v.LikeCount,
			&v.CommentCount, &v.ShareCount, &v.FavoriteCount, &v.CreatedAt, &v.UpdatedAt,
		)
		if err != nil {
			r.logger.Error("scan video error", zap.Error(err))
			continue
		}
		videos = append(videos, v)
	}
	return videos, total, nil
}

// GetAllTags 获取所有系统标签
func (r *RecommendRepository) GetAllTags() ([]string, error) {
	query := "SELECT tag_name FROM video_tags WHERE is_system = 1 ORDER BY hot_level DESC"

	rows, err := r.db.Query(query)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var tags []string
	for rows.Next() {
		var tagName string
		if err := rows.Scan(&tagName); err != nil {
			continue
		}
		tags = append(tags, tagName)
	}

	return tags, nil
}

// GetVideosByTags 根据标签获取视频
func (r *RecommendRepository) GetVideosByTags(tags []string, page, pageSize int) ([]model.Video, int64, error) {
	if len(tags) == 0 {
		return r.GetHotVideos(page, pageSize)
	}

	query := `SELECT id, user_id, title, COALESCE(description, '') as description,
			  COALESCE(cover, '') as cover, video_url, duration, size,
			  width, height, fps, bitrate, COALESCE(format, '') as format,
			  COALESCE(tags, '[]') as tags, privacy, status, audit_status,
			  recommend_weight, hot_score, quality_score, view_count, like_count,
			  comment_count, share_count, favorite_count, created_at, updated_at
			  FROM videos WHERE status = 2 AND audit_status = 2 AND privacy = 0
			  AND (`

	args := []interface{}{}
	for i, tag := range tags {
		if i > 0 {
			query += " OR "
		}
		query += "tags LIKE ?"
		args = append(args, "%"+tag+"%")
	}
	query += ") ORDER BY created_at DESC LIMIT ? OFFSET ?"

	countQuery := `SELECT COUNT(*) FROM videos WHERE status = 2 AND audit_status = 2 AND privacy = 0 AND (`
	for i, _ := range tags {
		if i > 0 {
			countQuery += " OR "
		}
		countQuery += "tags LIKE ?"
	}
	countQuery += ")"

	var total int64
	countArgs := make([]interface{}, len(tags))
	for i, tag := range tags {
		countArgs[i] = "%" + tag + "%"
	}
	r.db.QueryRow(countQuery, countArgs...).Scan(&total)

	offset := (page - 1) * pageSize
	args = append(args, pageSize, offset)
	rows, err := r.db.Query(query, args...)
	if err != nil {
		return nil, 0, err
	}
	defer rows.Close()

	var videos []model.Video
	for rows.Next() {
		var v model.Video
		err := rows.Scan(
			&v.ID, &v.UserID, &v.Title, &v.Description, &v.Cover, &v.VideoURL,
			&v.Duration, &v.Size, &v.Width, &v.Height, &v.FPS, &v.Bitrate,
			&v.Format, &v.Tags, &v.Privacy, &v.Status, &v.AuditStatus,
			&v.RecommendScore, &v.HotScore, &v.QualityScore, &v.ViewCount, &v.LikeCount,
			&v.CommentCount, &v.ShareCount, &v.FavoriteCount, &v.CreatedAt, &v.UpdatedAt,
		)
		if err != nil {
			r.logger.Error("scan video error", zap.Error(err))
			continue
		}
		videos = append(videos, v)
	}
	return videos, total, nil
}

// RecordVideoBehavior 记录视频行为
// 添加去重逻辑：基于 (user_id, video_id, session_id, behavior_type) 进行去重
// 对于相同 session 中相同上报类型的行为，只更新而不是重复插入
func (r *RecommendRepository) RecordVideoBehavior(behavior *model.VideoBehavior) error {
	// 对于所有行为，检查是否存在相同记录（相同用户、视频、会话、上报类型）
	// 这样可以确保同一个会话中的观看进度更新而不是重复创建记录
	var existingID int64
	var query string

	if behavior.BehaviorType == 1 { // 观看行为
		// 观看行为：基于 session_id 进行更新（同一会话的进度更新而不是新增）
		query = `SELECT id FROM video_behaviors
			WHERE user_id = ? AND video_id = ? AND session_id = ? AND behavior_type = ?`
		err := r.db.QueryRow(query, behavior.UserID, behavior.VideoID, behavior.SessionID, behavior.BehaviorType).Scan(&existingID)
		if err != nil && err != sql.ErrNoRows {
			return err
		}
	} else {
		// 非观看行为：检查用户+视频+行为类型是否已存在
		query = `SELECT id FROM video_behaviors
			WHERE user_id = ? AND video_id = ? AND behavior_type = ?`
		err := r.db.QueryRow(query, behavior.UserID, behavior.VideoID, behavior.BehaviorType).Scan(&existingID)
		if err != nil && err != sql.ErrNoRows {
			return err
		}
	}

	if existingID > 0 {
		// 存在相同记录，只更新 watch_duration、watch_progress 和 is_completed（保留更大的值）
		updateQuery := `UPDATE video_behaviors
			SET watch_duration = GREATEST(watch_duration, ?),
				watch_progress = GREATEST(watch_progress, ?),
				is_completed = CASE WHEN is_completed = 0 AND ? = 1 THEN 1 ELSE is_completed END
			WHERE id = ?`
		_, err := r.db.Exec(updateQuery, behavior.WatchDuration, behavior.WatchProgress, behavior.IsCompleted, existingID)
		return err
	}

	// 不存在相同记录，执行插入
	insertQuery := `INSERT INTO video_behaviors (user_id, video_id, behavior_type, watch_duration,
		watch_progress, is_completed, session_id, source) VALUES (?, ?, ?, ?, ?, ?, ?, ?)`
	_, err := r.db.Exec(insertQuery, behavior.UserID, behavior.VideoID, behavior.BehaviorType,
		behavior.WatchDuration, behavior.WatchProgress, behavior.IsCompleted,
		behavior.SessionID, behavior.Source)
	return err
}

// GetUserVideoBehaviors 获取用户视频行为
func (r *RecommendRepository) GetUserVideoBehaviors(userID, videoID int64) ([]model.VideoBehavior, error) {
	query := `SELECT id, user_id, video_id, behavior_type, watch_duration, watch_progress, 
			  is_completed, session_id, source, created_at 
			  FROM video_behaviors WHERE user_id = ? AND video_id = ? ORDER BY created_at DESC`

	rows, err := r.db.Query(query, userID, videoID)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var behaviors []model.VideoBehavior
	for rows.Next() {
		var b model.VideoBehavior
		err := rows.Scan(&b.ID, &b.UserID, &b.VideoID, &b.BehaviorType,
			&b.WatchDuration, &b.WatchProgress, &b.IsCompleted,
			&b.SessionID, &b.Source, &b.CreatedAt)
		if err != nil {
			continue
		}
		behaviors = append(behaviors, b)
	}
	return behaviors, nil
}

// CheckUserLikedVideo 检查用户是否点赞视频
func (r *RecommendRepository) CheckUserLikedVideo(userID, videoID int64) (bool, error) {
	query := `SELECT COUNT(*) FROM likes WHERE user_id = ? AND video_id = ?`
	var count int
	err := r.db.QueryRow(query, userID, videoID).Scan(&count)
	if err != nil {
		return false, err
	}
	return count > 0, nil
}

// CheckUserCollectedVideo 检查用户是否收藏视频
func (r *RecommendRepository) CheckUserCollectedVideo(userID, videoID int64) (bool, error) {
	query := `SELECT COUNT(*) FROM favorites WHERE user_id = ? AND video_id = ?`
	var count int
	err := r.db.QueryRow(query, userID, videoID).Scan(&count)
	if err != nil {
		return false, err
	}
	return count > 0, nil
}

// FavoriteVideo 收藏视频
func (r *RecommendRepository) FavoriteVideo(userID, videoID int64) error {
	query := `INSERT INTO favorites (user_id, video_id) VALUES (?, ?)`
	_, err := r.db.Exec(query, userID, videoID)
	return err
}

// UnfavoriteVideo 取消收藏视频
func (r *RecommendRepository) UnfavoriteVideo(userID, videoID int64) error {
	query := `DELETE FROM favorites WHERE user_id = ? AND video_id = ?`
	_, err := r.db.Exec(query, userID, videoID)
	return err
}

// GetVideoFavoriteCount 获取视频收藏数（从统计字段）
func (r *RecommendRepository) GetVideoFavoriteCount(videoID int64) (int64, error) {
	query := `SELECT COALESCE(favorite_count, 0) FROM videos WHERE id = ?`
	var count int64
	err := r.db.QueryRow(query, videoID).Scan(&count)
	return count, err
}

// GetVideoCommentCount 获取视频评论数
func (r *RecommendRepository) GetVideoCommentCount(videoID int64) (int64, error) {
	query := `SELECT COALESCE(comment_count, 0) FROM videos WHERE id = ?`
	var count int64
	err := r.db.QueryRow(query, videoID).Scan(&count)
	return count, err
}

// GetVideoShareCount 获取视频分享数
func (r *RecommendRepository) GetVideoShareCount(videoID int64) (int64, error) {
	query := `SELECT COALESCE(share_count, 0) FROM videos WHERE id = ?`
	var count int64
	err := r.db.QueryRow(query, videoID).Scan(&count)
	return count, err
}

// AddComment 添加评论
func (r *RecommendRepository) AddComment(videoID, userID int64, content string, parentID, replyToUserID int64) (int64, int64, int64, error) {
	r.logger.Info("Repository: 开始插入评论",
		zap.Int64("videoID", videoID),
		zap.Int64("userID", userID),
		zap.String("content", content),
		zap.Int64("parentID", parentID),
		zap.Int64("replyToUserID", replyToUserID))

	// 验证 parentID 是否有效：如果 parentID > 0，必须是同一视频下存在的评论ID
	if parentID > 0 {
		var count int
		err := r.db.QueryRow(
			`SELECT COUNT(*) FROM comments WHERE id = ? AND video_id = ? AND status = 1`,
			parentID, videoID,
		).Scan(&count)
		if err != nil {
			r.logger.Error("验证parentID失败", zap.Error(err), zap.Int64("parentID", parentID))
			return 0, 0, 0, fmt.Errorf("验证parentID失败: %w", err)
		}
		if count == 0 {
			r.logger.Warn("无效的parentID，该评论不存在或不属于该视频", zap.Int64("parentID", parentID), zap.Int64("videoID", videoID))
			return 0, 0, 0, fmt.Errorf("无效的parentID: 评论%d不存在或不属于视频%d", parentID, videoID)
		}
	}

	// 当replyToUserID为0时，使用NULL以满足外键约束
	var replyToUserIDPtr *int64
	if replyToUserID > 0 {
		replyToUserIDPtr = &replyToUserID
	}

	query := `INSERT INTO comments (video_id, user_id, content, parent_id, reply_to_user_id, status) VALUES (?, ?, ?, ?, ?, 1)`
	result, err := r.db.Exec(query, videoID, userID, content, parentID, replyToUserIDPtr)
	if err != nil {
		r.logger.Error("Repository: 插入评论失败", zap.Error(err))
		return 0, 0, 0, err
	}

	commentID, err := result.LastInsertId()
	if err != nil {
		r.logger.Error("Repository: 获取评论ID失败", zap.Error(err))
		return 0, 0, 0, err
	}

	r.logger.Info("Repository: 评论插入成功", zap.Int64("commentID", commentID))

	// 更新视频评论数
	_, err = r.db.Exec(`UPDATE videos SET comment_count = comment_count + 1 WHERE id = ?`, videoID)
	if err != nil {
		r.logger.Warn("更新视频评论数失败", zap.Error(err))
	}

	var replyCount int64 = 0
	// 如果是回复，更新父评论的回复数
	if parentID > 0 {
		_, err = r.db.Exec(`UPDATE comments SET reply_count = reply_count + 1 WHERE id = ?`, parentID)
		if err != nil {
			r.logger.Warn("更新父评论回复数失败", zap.Error(err))
		}
		// 获取父评论的回复数
		r.db.QueryRow(`SELECT reply_count FROM comments WHERE id = ?`, parentID).Scan(&replyCount)
	}

	return commentID, 0, replyCount, nil
}

// GetCommentList 获取评论列表
func (r *RecommendRepository) GetCommentList(videoID int64, page, pageSize int) ([]model.CommentDTO, int64, error) {
	// 获取总数
	var total int64
	countQuery := `SELECT COUNT(*) FROM comments WHERE video_id = ? AND status = 1 AND parent_id = 0`
	err := r.db.QueryRow(countQuery, videoID).Scan(&total)
	if err != nil {
		return nil, 0, err
	}

	// 获取顶级评论
	query := `SELECT c.id, c.video_id, c.user_id, c.content, c.parent_id, c.reply_to_user_id,
			  c.like_count, c.reply_count, c.status, c.created_at, c.updated_at,
			  u.username, u.nickname, u.avatar, u.location
			  FROM comments c
			  LEFT JOIN users u ON c.user_id = u.id
			  WHERE c.video_id = ? AND c.status = 1 AND c.parent_id = 0
			  ORDER BY c.created_at DESC
			  LIMIT ? OFFSET ?`

	offset := (page - 1) * pageSize
	rows, err := r.db.Query(query, videoID, pageSize, offset)
	if err != nil {
		r.logger.Error("Query error", zap.Error(err))
		return nil, 0, err
	}
	defer rows.Close()

	var comments []model.CommentDTO
	for rows.Next() {
		var c model.CommentDTO
		var createdAt, updatedAt []byte
		var replyToUserID sql.NullInt64
		var location sql.NullString
		err := rows.Scan(&c.CommentID, &c.VideoID, &c.UserID, &c.Content, &c.ParentID,
			&replyToUserID, &c.LikeCount, &c.ReplyCount, &c.Status,
			&createdAt, &updatedAt, &c.Username, &c.Nickname, &c.Avatar, &location)
		if err != nil {
			continue
		}
		if replyToUserID.Valid {
			c.ReplyToUserID = &replyToUserID.Int64
		}
		if location.Valid {
			c.Location = &location.String
		}
		c.CreatedAt = string(createdAt)
		c.UpdatedAt = string(updatedAt)

		// 获取子评论
		replies, err := r.GetRepliesByParentID(c.CommentID)
		if err == nil {
			c.Replies = replies
		}

		comments = append(comments, c)
	}

	// 确保 comments 不为 nil，如果是空 slice 则初始化为空切片
	if comments == nil {
		comments = []model.CommentDTO{}
	}

	return comments, total, nil
}

// GetRepliesByParentID 获取回复列表
func (r *RecommendRepository) GetRepliesByParentID(parentID int64) ([]model.CommentDTO, error) {
	query := `SELECT c.id, c.video_id, c.user_id, c.content, c.parent_id, c.reply_to_user_id,
			  c.like_count, c.reply_count, c.status, c.created_at, c.updated_at,
			  u.username, u.nickname, u.avatar, u.location
			  FROM comments c
			  LEFT JOIN users u ON c.user_id = u.id
			  WHERE c.parent_id = ? AND c.status = 1
			  ORDER BY c.created_at ASC
			  LIMIT 20`

	rows, err := r.db.Query(query, parentID)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var replies []model.CommentDTO
	for rows.Next() {
		var c model.CommentDTO
		var createdAt, updatedAt []byte
		var replyToUserID sql.NullInt64
		var location sql.NullString
		err := rows.Scan(&c.CommentID, &c.VideoID, &c.UserID, &c.Content, &c.ParentID,
			&replyToUserID, &c.LikeCount, &c.ReplyCount, &c.Status,
			&createdAt, &updatedAt, &c.Username, &c.Nickname, &c.Avatar, &location)
		if err != nil {
			continue
		}
		if replyToUserID.Valid {
			c.ReplyToUserID = &replyToUserID.Int64
		}
		if location.Valid {
			c.Location = &location.String
		}
		c.CreatedAt = string(createdAt)
		c.UpdatedAt = string(updatedAt)
		replies = append(replies, c)
	}

	return replies, nil
}

// GetUserBasicInfo 辅助方法，获取用户基本信息
func (r *RecommendRepository) GetUserBasicInfo(userID int64) (string, string, string, error) {
	query := `SELECT username, nickname, avatar FROM users WHERE id = ?`
	var username, nickname, avatar string
	err := r.db.QueryRow(query, userID).Scan(&username, &nickname, &avatar)
	return username, nickname, avatar, err
}

// CheckUserFollowedVideoAuthor 检查用户是否关注视频作者
func (r *RecommendRepository) CheckUserFollowedVideoAuthor(userID, authorID int64) (bool, error) {
	query := `SELECT COUNT(*) FROM follows WHERE user_id = ? AND follow_user_id = ?`
	var count int
	err := r.db.QueryRow(query, userID, authorID).Scan(&count)
	if err != nil {
		return false, err
	}
	return count > 0, nil
}

// GetVideoTags 获取视频标签
func (r *RecommendRepository) GetVideoTags(videoID int64) ([]string, error) {
	query := `SELECT tags FROM videos WHERE id = ?`
	var tagsJSON sql.NullString
	err := r.db.QueryRow(query, videoID).Scan(&tagsJSON)
	if err != nil {
		return nil, err
	}
	if !tagsJSON.Valid || tagsJSON.String == "" {
		return []string{}, nil
	}
	var tags []string
	json.Unmarshal([]byte(tagsJSON.String), &tags)
	return tags, nil
}

// GetHotTags 获取热门标签
func (r *RecommendRepository) GetHotTags(limit int) ([]model.VideoTag, error) {
	query := `SELECT id, tag_name, tag_category, usage_count, hot_level, is_system 
			  FROM video_tags ORDER BY hot_level DESC, usage_count DESC LIMIT ?`
	rows, err := r.db.Query(query, limit)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var tags []model.VideoTag
	for rows.Next() {
		var t model.VideoTag
		err := rows.Scan(&t.ID, &t.TagName, &t.TagCategory, &t.UsageCount, &t.HotLevel, &t.IsSystem)
		if err != nil {
			continue
		}
		tags = append(tags, t)
	}
	return tags, nil
}

// GetSimilarUsers 获取相似用户（协同过滤）
func (r *RecommendRepository) GetSimilarUsers(userID int64, limit int) ([]int64, error) {
	// 基于共同观看视频计算用户相似度
	query := `SELECT vb2.user_id, COUNT(*) as common_watches 
			  FROM video_behaviors vb1 
			  JOIN video_behaviors vb2 ON vb1.video_id = vb2.video_id AND vb1.user_id = ?
			  WHERE vb2.user_id != ? 
			  GROUP BY vb2.user_id 
			  ORDER BY common_watches DESC 
			  LIMIT ?`
	rows, err := r.db.Query(query, userID, userID, limit)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var userIDs []int64
	for rows.Next() {
		var uid int64
		var count int
		err := rows.Scan(&uid, &count)
		if err != nil {
			continue
		}
		if count >= 3 { // 至少共同观看3个视频
			userIDs = append(userIDs, uid)
		}
	}
	return userIDs, nil
}

// GetVideosByUserIDs 根据多个用户ID获取视频
func (r *RecommendRepository) GetVideosByUserIDs(userIDs []int64, page, pageSize int) ([]model.Video, error) {
	if len(userIDs) == 0 {
		return []model.Video{}, nil
	}

	query := `SELECT id, user_id, title, COALESCE(description, '') as description,
			  COALESCE(cover, '') as cover, video_url, duration, size,
			  width, height, fps, bitrate, COALESCE(format, '') as format,
			  COALESCE(tags, '[]') as tags, privacy, status, audit_status,
			  recommend_weight, hot_score, quality_score, view_count, like_count,
			  comment_count, share_count, favorite_count, created_at, updated_at
			  FROM videos WHERE user_id IN (`
	args := make([]interface{}, len(userIDs))
	for i, uid := range userIDs {
		if i > 0 {
			query += ","
		}
		query += "?"
		args[i] = uid
	}
	query += fmt.Sprintf(") AND status = 2 AND audit_status = 2 AND privacy = 0 ORDER BY created_at DESC LIMIT ? OFFSET ?")

	offset := (page - 1) * pageSize
	args = append(args, pageSize, offset)

	rows, err := r.db.Query(query, args...)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var videos []model.Video
	for rows.Next() {
		var v model.Video
		err := rows.Scan(
			&v.ID, &v.UserID, &v.Title, &v.Description, &v.Cover, &v.VideoURL,
			&v.Duration, &v.Size, &v.Width, &v.Height, &v.FPS, &v.Bitrate,
			&v.Format, &v.Tags, &v.Privacy, &v.Status, &v.AuditStatus,
			&v.RecommendScore, &v.HotScore, &v.QualityScore, &v.ViewCount, &v.LikeCount,
			&v.CommentCount, &v.ShareCount, &v.FavoriteCount, &v.CreatedAt, &v.UpdatedAt,
		)
		if err != nil {
			r.logger.Error("scan video error", zap.Error(err))
			continue
		}
		videos = append(videos, v)
	}
	return videos, nil
}

// UpdateVideoScore 更新视频推荐分数
func (r *RecommendRepository) UpdateVideoScore(videoID int64, score float64) error {
	query := `UPDATE videos SET recommend_weight = ? WHERE id = ?`
	_, err := r.db.Exec(query, score, videoID)
	return err
}

// IncrementVideoViewCount 增加视频观看次数
func (r *RecommendRepository) IncrementVideoViewCount(videoID int64) error {
	query := `UPDATE videos SET view_count = view_count + 1 WHERE id = ?`
	_, err := r.db.Exec(query, videoID)
	return err
}

// IncrementVideoLikeCount 增加视频点赞次数
func (r *RecommendRepository) IncrementVideoLikeCount(videoID int64, increment int) error {
	query := `UPDATE videos SET like_count = like_count + ? WHERE id = ?`
	_, err := r.db.Exec(query, increment, videoID)
	return err
}

// UpdateUserLikeCount 更新用户获赞总数
func (r *RecommendRepository) UpdateUserLikeCount(userID int64, increment int) error {
	query := `UPDATE users SET like_count = like_count + ? WHERE id = ?`
	_, err := r.db.Exec(query, increment, userID)
	return err
}

// UpdateUserFavoriteCount 更新用户收藏数
func (r *RecommendRepository) UpdateUserFavoriteCount(userID int64, increment int) error {
	query := `UPDATE users SET favorite_count = COALESCE(favorite_count, 0) + ? WHERE id = ?`
	_, err := r.db.Exec(query, increment, userID)
	return err
}

// IncrementVideoFavoriteCount 增加视频收藏次数
func (r *RecommendRepository) IncrementVideoFavoriteCount(videoID int64, increment int) error {
	query := `UPDATE videos SET favorite_count = COALESCE(favorite_count, 0) + ? WHERE id = ?`
	_, err := r.db.Exec(query, increment, videoID)
	return err
}

// IncrementVideoCommentCount 增加视频评论次数
func (r *RecommendRepository) IncrementVideoCommentCount(videoID int64) error {
	query := `UPDATE videos SET comment_count = comment_count + 1 WHERE id = ?`
	_, err := r.db.Exec(query, videoID)
	return err
}

// IncrementVideoShareCount 增加视频分享次数
func (r *RecommendRepository) IncrementVideoShareCount(videoID int64) error {
	query := `UPDATE videos SET share_count = share_count + 1 WHERE id = ?`
	_, err := r.db.Exec(query, videoID)
	return err
}

// SaveShare 保存分享记录
func (r *RecommendRepository) SaveShare(userID, videoID int64, shareType int, friendUserID int64, message, platform string) (int64, error) {
	// 生成分享码
	shareCode := generateShareCode()

	// 生成分享URL
	shareURL := fmt.Sprintf("https://tiktok.com/video/%d?share=%s", videoID, shareCode)

	query := `INSERT INTO shares (user_id, video_id, share_type, friend_user_id, message, platform, share_url, share_code, status, created_at) 
			  VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1, NOW())`

	result, err := r.db.Exec(query, userID, videoID, shareType, friendUserID, message, platform, shareURL, shareCode)
	if err != nil {
		return 0, err
	}

	return result.LastInsertId()
}

// GetShareByCode 通过分享码获取分享记录
func (r *RecommendRepository) GetShareByCode(shareCode string) (*model.ShareRecord, error) {
	query := `SELECT id, user_id, video_id, share_type, friend_user_id, message, platform, share_url, share_code, created_at 
			  FROM shares WHERE share_code = ? AND status = 1 LIMIT 1`

	var share model.ShareRecord
	var createdAt []byte
	err := r.db.QueryRow(query, shareCode).Scan(
		&share.ID, &share.UserID, &share.VideoID, &share.ShareType,
		&share.FriendUserID, &share.Message, &share.Platform,
		&share.ShareURL, &share.ShareCode, &createdAt,
	)
	if err != nil {
		return nil, err
	}
	share.CreatedAt = string(createdAt)

	return &share, nil
}

// generateShareCode 生成分享码
func generateShareCode() string {
	return fmt.Sprintf("%d%x", time.Now().UnixNano(), rand.Int63())
}

// GetRecommendCache 获取推荐缓存
func (r *RecommendRepository) GetRecommendCache(userID int64, recommendType string) ([]int64, error) {
	key := fmt.Sprintf("recommend:%d:%s", userID, recommendType)
	data, err := r.redis.Get(context.Background(), key).Result()
	if err != nil {
		return nil, err
	}
	var videoIDs []int64
	json.Unmarshal([]byte(data), &videoIDs)
	return videoIDs, nil
}

// SetRecommendCache 设置推荐缓存
func (r *RecommendRepository) SetRecommendCache(userID int64, recommendType string, videoIDs []int64, expireTime time.Duration) error {
	key := fmt.Sprintf("recommend:%d:%s", userID, recommendType)
	data, _ := json.Marshal(videoIDs)
	return r.redis.Set(context.Background(), key, data, expireTime).Err()
}

// GetUserRateLimit 获取用户限流配置
func (r *RecommendRepository) GetUserRateLimit(userID int64) (float64, error) {
	query := `SELECT rate_limit_level FROM user_rate_limits WHERE user_id = ? AND is_active = 1`
	var level float64
	err := r.db.QueryRow(query, userID).Scan(&level)
	if err == sql.ErrNoRows {
		return 1.0, nil // 默认不限流
	}
	if err != nil {
		return 1.0, err
	}
	return level, nil
}

// AddVideoViewRecord 添加或更新视频观看记录
// 修改为只更新更优的值：is_completed 只从0→1，watch_duration 只增不减
func (r *RecommendRepository) AddVideoViewRecord(userID, videoID int64, duration int, isCompleted bool) error {
	// 只更新更优的值：is_completed 只从0变为1，watch_duration 只增不减
	_, err := r.db.Exec(`
		UPDATE video_watches
		SET watch_duration = GREATEST(watch_duration, ?),
			is_completed = CASE WHEN is_completed = 0 AND ? = 1 THEN 1 ELSE is_completed END,
			updated_at = NOW()
		WHERE user_id = ? AND video_id = ?`,
		duration, isCompleted, userID, videoID)
	if err != nil {
		return err
	}

	// 如果没有更新任何行，则插入新记录
	result, err := r.db.Exec(`INSERT INTO video_watches (user_id, video_id, watch_duration, is_completed)
		SELECT ?, ?, ?, ? FROM DUAL WHERE NOT EXISTS (
			SELECT 1 FROM video_watches WHERE user_id = ? AND video_id = ?
		)`,
		userID, videoID, duration, isCompleted, userID, videoID)
	if err != nil {
		return err
	}
	affected, _ := result.RowsAffected()
	if affected == 0 {
		// 记录已存在但未被更新（上面的 UPDATE 可能因为没有记录而返回 0 affected）
		// 再次尝试插入
		_, err = r.db.Exec(`INSERT IGNORE INTO video_watches (user_id, video_id, watch_duration, is_completed)
			VALUES (?, ?, ?, ?)`, userID, videoID, duration, isCompleted)
	}
	return err
}

// GetRecentBehaviors 获取用户最近的行为记录
func (r *RecommendRepository) GetRecentBehaviors(userID int64, limit int) ([]model.VideoBehavior, error) {
	query := `SELECT id, user_id, video_id, behavior_type, watch_duration, watch_progress, 
			  is_completed, session_id, source, created_at 
			  FROM video_behaviors WHERE user_id = ? 
			  ORDER BY created_at DESC LIMIT ?`

	rows, err := r.db.Query(query, userID, limit)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var behaviors []model.VideoBehavior
	for rows.Next() {
		var b model.VideoBehavior
		err := rows.Scan(&b.ID, &b.UserID, &b.VideoID, &b.BehaviorType,
			&b.WatchDuration, &b.WatchProgress, &b.IsCompleted,
			&b.SessionID, &b.Source, &b.CreatedAt)
		if err != nil {
			continue
		}
		behaviors = append(behaviors, b)
	}
	return behaviors, nil
}

// GetWatchedVideos 获取用户观看的视频
func (r *RecommendRepository) GetWatchedVideos(userID int64, limit int) ([]model.Video, error) {
	query := `SELECT DISTINCT v.id, v.user_id, v.title, v.description, v.cover, v.video_url, v.duration, v.size, 
			  v.width, v.height, v.fps, v.bitrate, v.format, v.tags, v.privacy, v.status, v.audit_status,
			  v.recommend_weight, v.hot_score, v.quality_score, v.view_count, v.like_count, 
			  v.comment_count, v.share_count, v.created_at, v.updated_at 
			  FROM videos v 
			  INNER JOIN video_behaviors vb ON v.id = vb.video_id 
			  WHERE vb.user_id = ? AND v.status = 2 AND v.audit_status = 2
			  ORDER BY vb.created_at DESC LIMIT ?`

	rows, err := r.db.Query(query, userID, limit)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var videos []model.Video
	for rows.Next() {
		var v model.Video
		err := rows.Scan(
			&v.ID, &v.UserID, &v.Title, &v.Description, &v.Cover, &v.VideoURL,
			&v.Duration, &v.Size, &v.Width, &v.Height, &v.FPS, &v.Bitrate,
			&v.Format, &v.Tags, &v.Privacy, &v.Status, &v.AuditStatus,
			&v.RecommendScore, &v.HotScore, &v.QualityScore, &v.ViewCount, &v.LikeCount,
			&v.CommentCount, &v.ShareCount, &v.FavoriteCount, &v.CreatedAt, &v.UpdatedAt,
		)
		if err != nil {
			r.logger.Error("scan video error", zap.Error(err))
			continue
		}
		videos = append(videos, v)
	}
	return videos, nil
}

// GetVideosLikedByUsers 获取指定用户点赞的视频
func (r *RecommendRepository) GetVideosLikedByUsers(userIDs []int64, limit int) ([]model.Video, error) {
	if len(userIDs) == 0 {
		return []model.Video{}, nil
	}

	query := `SELECT DISTINCT v.id, v.user_id, v.title, v.description, v.cover, v.video_url, v.duration, v.size, 
			  v.width, v.height, v.fps, v.bitrate, v.format, v.tags, v.privacy, v.status, v.audit_status,
			  v.recommend_weight, v.hot_score, v.quality_score, v.view_count, v.like_count, 
			  v.comment_count, v.share_count, v.created_at, v.updated_at 
			  FROM videos v 
			  INNER JOIN likes l ON v.id = l.video_id 
			  WHERE l.user_id IN (`

	args := make([]interface{}, 0, len(userIDs)+1)
	for i, uid := range userIDs {
		if i > 0 {
			query += ","
		}
		query += "?"
		args = append(args, uid)
	}
	query += fmt.Sprintf(") AND v.status = 2 AND v.audit_status = 2 ORDER BY v.view_count DESC LIMIT ?")
	args = append(args, limit)

	rows, err := r.db.Query(query, args...)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var videos []model.Video
	for rows.Next() {
		var v model.Video
		err := rows.Scan(
			&v.ID, &v.UserID, &v.Title, &v.Description, &v.Cover, &v.VideoURL,
			&v.Duration, &v.Size, &v.Width, &v.Height, &v.FPS, &v.Bitrate,
			&v.Format, &v.Tags, &v.Privacy, &v.Status, &v.AuditStatus,
			&v.RecommendScore, &v.HotScore, &v.QualityScore, &v.ViewCount, &v.LikeCount,
			&v.CommentCount, &v.ShareCount, &v.FavoriteCount, &v.CreatedAt, &v.UpdatedAt,
		)
		if err != nil {
			r.logger.Error("scan video error", zap.Error(err))
			continue
		}
		videos = append(videos, v)
	}
	return videos, nil
}

// GetDB 获取数据库连接
func (r *RecommendRepository) GetDB() *sql.DB {
	return r.db
}

// GetActiveUserIDs 获取最近有行为记录的用户ID列表
func (r *RecommendRepository) GetActiveUserIDs() ([]int64, error) {
	// 先按 created_at 排序取最新的 user_id，再去重
	query := `SELECT DISTINCT user_id FROM (
				  SELECT user_id, created_at FROM video_behaviors
				  WHERE created_at > DATE_SUB(NOW(), INTERVAL 7 DAY)
				  ORDER BY created_at DESC LIMIT 1000
			  ) AS t`

	rows, err := r.db.Query(query)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var userIDs []int64
	for rows.Next() {
		var userID int64
		if err := rows.Scan(&userID); err != nil {
			continue
		}
		userIDs = append(userIDs, userID)
	}
	return userIDs, nil
}

// GetUserRecentBehaviors 获取用户最近的行为记录（按时间范围）
func (r *RecommendRepository) GetUserRecentBehaviors(userID int64, duration time.Duration) ([]model.VideoBehavior, error) {
	query := `SELECT id, user_id, video_id, behavior_type, watch_duration, watch_progress,
			  is_completed, session_id, source, created_at
			  FROM video_behaviors
			  WHERE user_id = ? AND created_at > ?
			  ORDER BY created_at DESC`

	cutoffTime := time.Now().Add(-duration)
	rows, err := r.db.Query(query, userID, cutoffTime)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var behaviors []model.VideoBehavior
	for rows.Next() {
		var b model.VideoBehavior
		err := rows.Scan(&b.ID, &b.UserID, &b.VideoID, &b.BehaviorType,
			&b.WatchDuration, &b.WatchProgress, &b.IsCompleted,
			&b.SessionID, &b.Source, &b.CreatedAt)
		if err != nil {
			continue
		}
		behaviors = append(behaviors, b)
	}
	return behaviors, nil
}

// GetActiveVideoIDs 获取最近有观看行为的视频ID列表
func (r *RecommendRepository) GetActiveVideoIDs() ([]int64, error) {
	// 先按 created_at 排序取最新的 video_id，再去重
	query := `SELECT DISTINCT video_id FROM (
				  SELECT video_id, created_at FROM video_behaviors
				  WHERE behavior_type = 1 AND created_at > DATE_SUB(NOW(), INTERVAL 7 DAY)
				  ORDER BY created_at DESC LIMIT 1000
			  ) AS t`

	rows, err := r.db.Query(query)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var videoIDs []int64
	for rows.Next() {
		var videoID int64
		if err := rows.Scan(&videoID); err != nil {
			continue
		}
		videoIDs = append(videoIDs, videoID)
	}
	return videoIDs, nil
}

// GetVideoWatchers 获取观看过该视频的用户ID列表
func (r *RecommendRepository) GetVideoWatchers(videoID int64) ([]int64, error) {
	query := `SELECT DISTINCT user_id FROM video_behaviors
			  WHERE video_id = ? AND behavior_type = 1
			  AND created_at > DATE_SUB(NOW(), INTERVAL 30 DAY)
			  LIMIT 500`

	rows, err := r.db.Query(query, videoID)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var userIDs []int64
	for rows.Next() {
		var userID int64
		if err := rows.Scan(&userID); err != nil {
			continue
		}
		userIDs = append(userIDs, userID)
	}
	return userIDs, nil
}

// UpdateVideoUserTags 更新 user_video_tags 表：按标签名解析 tag_id 后写入
func (r *RecommendRepository) UpdateVideoUserTags(videoID int64, watchers []int64, tags []string) error {
	if len(tags) == 0 {
		return nil
	}
	// 解析标签名为 tag_id 列表
	placeholders := make([]string, len(tags))
	args := make([]interface{}, 0, len(tags))
	for i := range tags {
		placeholders[i] = "?"
		args = append(args, tags[i])
	}
	query := fmt.Sprintf("SELECT id FROM video_tags WHERE tag_name IN (%s)", strings.Join(placeholders, ","))
	rows, err := r.db.Query(query, args...)
	if err != nil {
		return err
	}
	defer rows.Close()
	var tagIDs []int64
	for rows.Next() {
		var id int64
		if err := rows.Scan(&id); err != nil {
			continue
		}
		tagIDs = append(tagIDs, id)
	}
	if len(tagIDs) == 0 {
		return nil
	}
	// 为每个观看用户写入 user_video_tags（每个 tag_id 一条）
	for _, userID := range watchers {
		for _, tagID := range tagIDs {
			_, err = r.db.Exec(`INSERT INTO user_video_tags (user_id, video_id, tag_id, tag_weight, source)
				VALUES (?, ?, ?, 1.0, 'inferred')
				ON DUPLICATE KEY UPDATE tag_weight = tag_weight + 0.1`,
				userID, videoID, tagID)
			if err != nil {
				// 无唯一键时仅插入，忽略重复
				_, _ = r.db.Exec(`INSERT IGNORE INTO user_video_tags (user_id, video_id, tag_id, tag_weight, source)
					VALUES (?, ?, ?, 1.0, 'inferred')`, userID, videoID, tagID)
			}
		}
	}
	return nil
}

// UpdateTagUsageCounts 更新标签的使用次数
func (r *RecommendRepository) UpdateTagUsageCounts() error {
	// 先统计每个标签的使用次数（通过子查询获取 tag_name 关联）
	query := `UPDATE video_tags vt
			  SET usage_count = (
				  SELECT COALESCE(SUM(CAST(tag_weight AS DECIMAL(10,2))), 0)
				  FROM (
					  SELECT uvt.tag_id, vt2.tag_name, uvt.tag_weight
					  FROM user_video_tags uvt
					  JOIN video_tags vt2 ON uvt.tag_id = vt2.id
				  ) AS sub
				  WHERE sub.tag_name = vt.tag_name
			  )
			  WHERE vt.is_system = 1`

	_, err := r.db.Exec(query)
	return err
}

// SaveUserVector 保存或更新用户向量到数据库
func (r *RecommendRepository) SaveUserVector(userID int64, embedding []float64) error {
	embeddingJSON, err := json.Marshal(embedding)
	if err != nil {
		return err
	}

	// 使用 ON DUPLICATE KEY UPDATE 来实现 upsert
	query := `INSERT INTO user_vectors (user_id, embedding, last_updated)
			  VALUES (?, ?, NOW())
			  ON DUPLICATE KEY UPDATE embedding = VALUES(embedding), last_updated = NOW()`

	_, err = r.db.Exec(query, userID, embeddingJSON)
	return err
}

// GetUserVector 获取用户向量
func (r *RecommendRepository) GetUserVector(userID int64) ([]float64, error) {
	query := `SELECT embedding FROM user_vectors WHERE user_id = ?`
	var embeddingJSON []byte
	err := r.db.QueryRow(query, userID).Scan(&embeddingJSON)
	if err == sql.ErrNoRows {
		return nil, nil
	}
	if err != nil {
		return nil, err
	}

	var embedding []float64
	if err := json.Unmarshal(embeddingJSON, &embedding); err != nil {
		return nil, err
	}
	return embedding, nil
}

// SaveVideoVector 保存或更新视频向量到数据库
func (r *RecommendRepository) SaveVideoVector(videoID int64, embedding []float64) error {
	embeddingJSON, err := json.Marshal(embedding)
	if err != nil {
		return err
	}

	// 使用 ON DUPLICATE KEY UPDATE 来实现 upsert
	query := `INSERT INTO video_vectors (video_id, embedding, last_updated)
			  VALUES (?, ?, NOW())
			  ON DUPLICATE KEY UPDATE embedding = VALUES(embedding), last_updated = NOW()`

	_, err = r.db.Exec(query, videoID, embeddingJSON)
	return err
}

// GetVideoVector 获取视频向量
func (r *RecommendRepository) GetVideoVector(videoID int64) ([]float64, error) {
	query := `SELECT embedding FROM video_vectors WHERE video_id = ?`
	var embeddingJSON []byte
	err := r.db.QueryRow(query, videoID).Scan(&embeddingJSON)
	if err == sql.ErrNoRows {
		return nil, nil
	}
	if err != nil {
		return nil, err
	}

	var embedding []float64
	if err := json.Unmarshal(embeddingJSON, &embedding); err != nil {
		return nil, err
	}
	return embedding, nil
}

// GetUserWatchHistory 获取用户观看历史（分页）
func (r *RecommendRepository) GetUserWatchHistory(userID int64, page, pageSize int) ([]model.WatchHistoryItem, int64, error) {
	// 查询总数
	var total int64
	countQuery := `SELECT COUNT(DISTINCT video_id) FROM video_watches WHERE user_id = ?`
	err := r.db.QueryRow(countQuery, userID).Scan(&total)
	if err != nil {
		return nil, 0, err
	}

	// 查询观看历史（按最后观看时间倒序）
	query := `SELECT video_id, MAX(last_watch_time) as last_watch_time, MAX(watch_duration) as watch_duration, MAX(is_completed) as is_completed
			  FROM video_watches
			  WHERE user_id = ?
			  GROUP BY video_id
			  ORDER BY last_watch_time DESC
			  LIMIT ? OFFSET ?`

	offset := (page - 1) * pageSize
	rows, err := r.db.Query(query, userID, pageSize, offset)
	if err != nil {
		return nil, 0, err
	}
	defer rows.Close()

	var history []model.WatchHistoryItem
	for rows.Next() {
		var item model.WatchHistoryItem
		err := rows.Scan(&item.VideoID, &item.LastWatchTime, &item.WatchDuration, &item.IsCompleted)
		if err != nil {
			continue
		}
		history = append(history, item)
	}

	if history == nil {
		history = []model.WatchHistoryItem{}
	}

	return history, total, nil
}

// GetVideosByIDs 根据多个视频ID获取视频信息
func (r *RecommendRepository) GetVideosByIDs(videoIDs []int64) ([]model.Video, error) {
	if len(videoIDs) == 0 {
		return []model.Video{}, nil
	}

	query := `SELECT id, user_id, title, COALESCE(description, '') as description,
			  COALESCE(cover, '') as cover, video_url, duration, size,
			  width, height, fps, bitrate, COALESCE(format, '') as format,
			  COALESCE(tags, '[]') as tags, privacy, status, audit_status,
			  recommend_weight, hot_score, quality_score, view_count, like_count,
			  comment_count, share_count, favorite_count, created_at, updated_at
			  FROM videos WHERE id IN (`

	args := make([]interface{}, len(videoIDs))
	for i, vid := range videoIDs {
		if i > 0 {
			query += ","
		}
		query += "?"
		args[i] = vid
	}
	query += ") AND status = 2 AND audit_status = 2"

	rows, err := r.db.Query(query, args...)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var videos []model.Video
	videoMap := make(map[int64]model.Video)
	for rows.Next() {
		var v model.Video
		err := rows.Scan(
			&v.ID, &v.UserID, &v.Title, &v.Description, &v.Cover, &v.VideoURL,
			&v.Duration, &v.Size, &v.Width, &v.Height, &v.FPS, &v.Bitrate,
			&v.Format, &v.Tags, &v.Privacy, &v.Status, &v.AuditStatus,
			&v.RecommendScore, &v.HotScore, &v.QualityScore, &v.ViewCount, &v.LikeCount,
			&v.CommentCount, &v.ShareCount, &v.FavoriteCount, &v.CreatedAt, &v.UpdatedAt,
		)
		if err != nil {
			continue
		}
		videoMap[v.ID] = v
	}

	// 按照原始顺序返回视频
	for _, vid := range videoIDs {
		if v, ok := videoMap[vid]; ok {
			videos = append(videos, v)
		}
	}

	return videos, nil
}

// GetFollowingVideos 获取关注用户的视频
func (r *RecommendRepository) GetFollowingVideos(userID int64, page, pageSize int) ([]model.Video, int64, error) {
	// 首先获取用户关注的所有用户ID
	followQuery := `SELECT follow_user_id FROM follows WHERE user_id = ?`
	rows, err := r.db.Query(followQuery, userID)
	if err != nil {
		return nil, 0, err
	}
	defer rows.Close()

	var followingUserIDs []int64
	for rows.Next() {
		var followUserID int64
		if err := rows.Scan(&followUserID); err != nil {
			continue
		}
		followingUserIDs = append(followingUserIDs, followUserID)
	}

	// 如果没有关注任何人，返回空
	if len(followingUserIDs) == 0 {
		return nil, 0, nil
	}

	// 构建查询条件
	placeholders := make([]string, len(followingUserIDs))
	args := make([]interface{}, 0, len(followingUserIDs))  // 使用容量初始化，避免 append 追加问题
	for i, id := range followingUserIDs {
		placeholders[i] = "?"
		args = append(args, id)
	}

	// 查询这些用户发布的视频
	query := fmt.Sprintf(`SELECT id, user_id, title, COALESCE(description, '') as description,
			  COALESCE(cover, '') as cover, video_url, duration, size,
			  width, height, fps, bitrate, COALESCE(format, '') as format,
			  COALESCE(tags, '[]') as tags, privacy, status, audit_status,
			  recommend_weight, hot_score, quality_score, view_count, like_count,
			  comment_count, share_count, favorite_count, created_at, updated_at
			  FROM videos WHERE user_id IN (%s) AND status = 2 AND audit_status = 2 AND privacy = 0
			  ORDER BY created_at DESC LIMIT ? OFFSET ?`, strings.Join(placeholders, ","))

	// COUNT查询需要传递user IDs作为参数
	countQuery := fmt.Sprintf(`SELECT COUNT(*) FROM videos WHERE user_id IN (%s) AND status = 2 AND audit_status = 2 AND privacy = 0`, strings.Join(placeholders, ","))

	var total int64
	r.db.QueryRow(countQuery, args...).Scan(&total)

	offset := (page - 1) * pageSize
	queryArgs := append(args, pageSize, offset)
	rows, err = r.db.Query(query, queryArgs...)
	if err != nil {
		return nil, 0, err
	}
	defer rows.Close()

	var videos []model.Video
	for rows.Next() {
		var v model.Video
		err := rows.Scan(
			&v.ID, &v.UserID, &v.Title, &v.Description, &v.Cover, &v.VideoURL,
			&v.Duration, &v.Size, &v.Width, &v.Height, &v.FPS, &v.Bitrate,
			&v.Format, &v.Tags, &v.Privacy, &v.Status, &v.AuditStatus,
			&v.RecommendScore, &v.HotScore, &v.QualityScore, &v.ViewCount, &v.LikeCount,
			&v.CommentCount, &v.ShareCount, &v.FavoriteCount, &v.CreatedAt, &v.UpdatedAt,
		)
		if err != nil {
			r.logger.Error("scan video error", zap.Error(err))
			continue
		}
		videos = append(videos, v)
	}

	return videos, total, nil
}

// GetFollowingCount 获取用户关注的人数
func (r *RecommendRepository) GetFollowingCount(userID int64) (int64, error) {
	query := `SELECT COUNT(*) FROM follows WHERE user_id = ?`
	var count int64
	err := r.db.QueryRow(query, userID).Scan(&count)
	return count, err
}

// SearchVideos 搜索视频 - 模糊匹配标题、描述、标签
func (r *RecommendRepository) SearchVideos(keyword string, page, pageSize int) ([]model.Video, int64, error) {
	if keyword == "" {
		return []model.Video{}, 0, nil
	}

	// 使用模糊匹配搜索标题、描述、标签
	searchPattern := "%" + keyword + "%"

	// 查询总数
	countQuery := `SELECT COUNT(*) FROM videos
				  WHERE status = 2 AND audit_status = 2 AND privacy = 0
				  AND (title LIKE ? OR description LIKE ? OR tags LIKE ?)`
	var total int64
	err := r.db.QueryRow(countQuery, searchPattern, searchPattern, searchPattern).Scan(&total)
	if err != nil {
		return nil, 0, err
	}

	// 查询视频列表，按相关度排序（标题匹配 > 标签匹配 > 描述匹配）
	query := `SELECT id, user_id, title, COALESCE(description, '') as description,
			  COALESCE(cover, '') as cover, video_url, duration, size,
			  width, height, fps, bitrate, COALESCE(format, '') as format,
			  COALESCE(tags, '[]') as tags, privacy, status, audit_status,
			  recommend_weight, hot_score, quality_score, view_count, like_count,
			  comment_count, share_count, favorite_count, created_at, updated_at
			  FROM videos
			  WHERE status = 2 AND audit_status = 2 AND privacy = 0
			  AND (title LIKE ? OR description LIKE ? OR tags LIKE ?)
			  ORDER BY
			  	CASE
			  		WHEN title LIKE ? THEN 3
			  		WHEN tags LIKE ? THEN 2
			  		WHEN description LIKE ? THEN 1
			  		ELSE 0
			  	END DESC,
			  	hot_score DESC, view_count DESC
			  LIMIT ? OFFSET ?`

	offset := (page - 1) * pageSize
	rows, err := r.db.Query(query, searchPattern, searchPattern, searchPattern,
		searchPattern, searchPattern, searchPattern, pageSize, offset)
	if err != nil {
		return nil, 0, err
	}
	defer rows.Close()

	var videos []model.Video
	for rows.Next() {
		var v model.Video
		err := rows.Scan(
			&v.ID, &v.UserID, &v.Title, &v.Description, &v.Cover, &v.VideoURL,
			&v.Duration, &v.Size, &v.Width, &v.Height, &v.FPS, &v.Bitrate,
			&v.Format, &v.Tags, &v.Privacy, &v.Status, &v.AuditStatus,
			&v.RecommendScore, &v.HotScore, &v.QualityScore, &v.ViewCount, &v.LikeCount,
			&v.CommentCount, &v.ShareCount, &v.FavoriteCount, &v.CreatedAt, &v.UpdatedAt,
		)
		if err != nil {
			r.logger.Error("scan video error", zap.Error(err))
			continue
		}
		videos = append(videos, v)
	}

	if videos == nil {
		videos = []model.Video{}
	}

	return videos, total, nil
}

// Redis key常量
const (
	HotSearchKey = "hot_search:keywords"
)

// IncrementSearchCount 增加搜索计数
func (r *RecommendRepository) IncrementSearchCount(keyword string) error {
	if keyword == "" {
		return nil
	}
	// 规范化关键词（转小写，去除空格）
	keyword = strings.ToLower(strings.TrimSpace(keyword))
	if keyword == "" {
		return nil
	}
	// 使用ZINCRBY增加搜索次数
	ctx := context.Background()
	err := r.redis.ZIncrBy(ctx, HotSearchKey, 1, keyword).Err()
	if err != nil {
		r.logger.Error("增加搜索计数失败", zap.Error(err), zap.String("keyword", keyword))
		return err
	}
	return nil
}

// GetHotSearches 获取热门搜索关键词
func (r *RecommendRepository) GetHotSearches(limit int) ([]string, error) {
	ctx := context.Background()
	// 获取按得分降序排列的前N个关键词
	results, err := r.redis.ZRevRangeWithScores(ctx, HotSearchKey, 0, int64(limit-1)).Result()
	if err != nil {
		r.logger.Error("获取热门搜索失败", zap.Error(err))
		return nil, err
	}

	keywords := make([]string, 0, len(results))
	for _, z := range results {
		keywords = append(keywords, z.Member.(string))
	}

	// 如果Redis中没有数据，返回默认热门搜索
	if len(keywords) == 0 {
		keywords = []string{"美食", "搞笑", "音乐", "舞蹈", "健身", "游戏", "科技", "时尚", "旅行", "宠物"}
	}

	return keywords, nil
}

// SaveHotSearchesToDB 保存热门搜索到MySQL
func (r *RecommendRepository) SaveHotSearchesToDB(keywords []string) error {
	if len(keywords) == 0 {
		return nil
	}

	ctx := context.Background()
	// 获取每个关键词的搜索次数
	for _, keyword := range keywords {
		score, err := r.redis.ZScore(ctx, HotSearchKey, keyword).Result()
		if err != nil {
			continue
		}

		// 插入或更新数据库
		query := `INSERT INTO hot_searches (keyword, search_count, updated_at) 
				  VALUES (?, ?, NOW()) 
				  ON DUPLICATE KEY UPDATE search_count = VALUES(search_count), updated_at = NOW()`
		_, err = r.db.Exec(query, keyword, int64(score))
		if err != nil {
			r.logger.Error("保存热门搜索到数据库失败", zap.Error(err), zap.String("keyword", keyword))
		}
	}
	return nil
}

// GetHotSearchesFromDB 从MySQL获取热门搜索
func (r *RecommendRepository) GetHotSearchesFromDB(limit int) ([]string, error) {
	query := `SELECT keyword FROM hot_searches ORDER BY search_count DESC LIMIT ?`
	rows, err := r.db.Query(query, limit)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var keywords []string
	for rows.Next() {
		var keyword string
		if err := rows.Scan(&keyword); err != nil {
			continue
		}
		keywords = append(keywords, keyword)
	}

	if keywords == nil {
		keywords = []string{"美食", "搞笑", "音乐", "舞蹈", "健身", "游戏", "科技", "时尚", "旅行", "宠物"}
	}

	return keywords, nil
}
