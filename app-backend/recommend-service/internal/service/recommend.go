package service

import (
	"database/sql"
	"encoding/json"
	"fmt"
	"math"
	"math/rand"
	"strings"
	"time"

	"github.com/tiktok/recommend-service/internal/config"
	"github.com/tiktok/recommend-service/internal/model"
	"github.com/tiktok/recommend-service/internal/repository"

	_ "github.com/go-sql-driver/mysql"
	"github.com/redis/go-redis/v9"
	"go.uber.org/zap"
)

type RecommendService struct {
	repo     *repository.RecommendRepository
	esRepo   *repository.ElasticsearchRepository
	logger   *zap.Logger
	towerSvc *TowerService
}

// GetRepo 获取repository实例
func (s *RecommendService) GetRepo() *repository.RecommendRepository {
	return s.repo
}

// GetESRepo 获取ES repository实例
func (s *RecommendService) GetESRepo() *repository.ElasticsearchRepository {
	return s.esRepo
}

func NewRecommendService(cfg *config.Config, logger *zap.Logger) (*RecommendService, error) {
	// 初始化MySQL连接
	dsn := fmt.Sprintf("%s:%s@tcp(%s:%d)/%s?charset=utf8mb4&parseTime=True&loc=Local",
		cfg.Database.User,
		cfg.Database.Password,
		cfg.Database.Host,
		cfg.Database.Port,
		cfg.Database.Database,
	)
	db, err := sql.Open("mysql", dsn)
	if err != nil {
		return nil, fmt.Errorf("无法连接MySQL: %v", err)
	}

	// 测试MySQL连接
	if err := db.Ping(); err != nil {
		return nil, fmt.Errorf("无法ping MySQL: %v", err)
	}

	// 初始化Redis客户端
	redisClient := redis.NewClient(&redis.Options{
		Addr:     fmt.Sprintf("%s:%d", cfg.Redis.Host, cfg.Redis.Port),
		Password: cfg.Redis.Password,
		DB:       cfg.Redis.Database,
	})

	// 创建Repository
	repo := repository.NewRecommendRepository(db, redisClient, logger)

	// 初始化ES Repository
	esRepo, err := repository.NewElasticsearchRepository(logger)
	if err != nil {
		logger.Warn("无法连接Elasticsearch，搜索功能将降级到MySQL", zap.Error(err))
		esRepo = nil
	} else {
		// 检查ES连接
		if err := esRepo.Ping(); err != nil {
			logger.Warn("Elasticsearch连接失败，搜索功能将降级到MySQL", zap.Error(err))
			esRepo = nil
		} else {
			logger.Info("Elasticsearch连接成功")
			// 创建索引（如果不存在）
			if err := esRepo.CreateIndex(); err != nil {
				logger.Warn("无法创建ES索引", zap.Error(err))
			}
		}
	}

	// 创建双塔服务
	towerSvc := NewTowerService(repo, redisClient, logger)

	return &RecommendService{
		repo:     repo,
		esRepo:   esRepo,
		logger:   logger,
		towerSvc: towerSvc,
	}, nil
}

// GetRecommendVideos 获取推荐视频列表
func (s *RecommendService) GetRecommendVideos(req *model.RecommendRequest) (*model.RecommendResponse, error) {
	page := req.Page
	if page < 1 {
		page = 1
	}
	pageSize := req.PageSize
	if pageSize < 1 || pageSize > 50 {
		pageSize = 10
	}

	var videos []model.Video
	var total int64
	var err error

	// 判断是否为冷启动用户
	if req.UserID > 0 {
		profile, err := s.repo.GetUserProfile(req.UserID)
		if err != nil {
			s.logger.Error("获取用户画像失败", zap.Error(err))
		}

		if profile == nil || profile.InitialRecommendDone == 0 {
			// 冷启动用户
			videos, total, err = s.GetColdStartVideos(req.UserID, page, pageSize)
		} else {
			// 个性化推荐
			videos, total, err = s.GetPersonalizedVideos(req.UserID, page, pageSize)
		}
	} else {
		// 未登录用户，获取热门视频
		videos, total, err = s.repo.GetHotVideos(page, pageSize)
	}

	if err != nil {
		return nil, err
	}

	// 转换为推荐响应
	responses := s.convertToRecommendVideos(req.UserID, videos)

	hasMore := int64(page*pageSize) < total

	return &model.RecommendResponse{
		Code:    200,
		Message: "success",
		Data: model.RecommendResponseData{
			Videos:  responses,
			Total:   total,
			Page:    page,
			HasMore: hasMore,
		},
	}, nil
}

// GetColdStartVideos 获取冷启动推荐视频
func (s *RecommendService) GetColdStartVideos(userID int64, page, pageSize int) ([]model.Video, int64, error) {
	// 首先检查是否有缓存
	cached, err := s.repo.GetRecommendCache(userID, model.RecommendTypeColdStart)
	if err == nil && len(cached) > 0 {
		// 从缓存获取视频
		s.logger.Info("从冷启动缓存获取推荐", zap.Int64("userID", userID))
		// 这里简化处理，直接返回热门视频
		return s.repo.GetHotVideos(page, pageSize)
	}

	// 获取用户画像推断类型
	profile, _ := s.repo.GetUserProfile(userID)
	var userType string
	if profile != nil {
		userType = profile.UserType
	} else {
		// 默认随机分配类型
		userType = s.inferUserType(userID)
		// 创建用户画像并设置冷启动来源
		if err := s.repo.CreateUserProfile(userID, userType, "cold_start"); err != nil {
			s.logger.Warn("创建冷启动用户画像失败", zap.Int64("userID", userID), zap.Error(err))
		}
	}

	// 根据用户类型获取对应标签的热门视频
	tags := model.UserTypeTagMapping[userType]
	if len(tags) == 0 {
		tags = []string{"生活", "搞笑", "音乐"}
	}

	videos, total, err := s.repo.GetVideosByTags(tags, page, pageSize)
	if err != nil {
		return nil, 0, err
	}

	// 如果视频数量不足，用热门视频填充
	if len(videos) < pageSize {
		hotVideos, _, _ := s.repo.GetHotVideos(page, pageSize)
		videoMap := make(map[int64]model.Video)
		for _, v := range videos {
			videoMap[v.ID] = v
		}
		for _, v := range hotVideos {
			if _, ok := videoMap[v.ID]; !ok {
				videos = append(videos, v)
				if len(videos) >= pageSize {
					break
				}
			}
		}
	}

	// 随机打乱冷启动推荐结果，增加多样性
	videos = s.shuffleColdStartVideos(videos, pageSize)

	// 缓存冷启动推荐结果
	videoIDs := make([]int64, len(videos))
	for i, v := range videos {
		videoIDs[i] = v.ID
	}
	s.repo.SetRecommendCache(userID, model.RecommendTypeColdStart, videoIDs, 30*time.Minute)

	// 标记冷启动完成
	if profile != nil {
		profile.InitialRecommendDone = 1
		profile.ColdStartSource = "register"
		s.repo.UpdateUserProfile(userID, profile)
	}

	return videos, total, err
}

// GetPersonalizedVideos 获取个性化推荐视频
func (s *RecommendService) GetPersonalizedVideos(userID int64, page, pageSize int) ([]model.Video, int64, error) {
	// 使用双塔召回算法
	videos, total, err := s.towerSvc.RecallByTwoTower(userID, page, pageSize, pageSize*3)
	if err != nil {
		s.logger.Error("双塔召回失败，降级到热门推荐", zap.Error(err))
		return s.repo.GetHotVideos(page, pageSize)
	}

	// 如果召回结果为空，降级到热门推荐
	if len(videos) == 0 {
		return s.repo.GetHotVideos(page, pageSize)
	}

	// 获取用户最近观看的视频ID，用于去重
	watchedVideoIDs := s.getUserWatchedVideoIDs(userID)

	// 随机打乱推荐结果，增加多样性
	videos = s.shuffleVideos(videos, watchedVideoIDs, pageSize)

	return videos, total, nil
}

// getUserWatchedVideoIDs 获取用户最近观看的视频ID列表
func (s *RecommendService) getUserWatchedVideoIDs(userID int64) map[int64]bool {
	watchedMap := make(map[int64]bool)

	// 从观看历史表获取用户看过的视频
	history, _, err := s.repo.GetUserWatchHistory(userID, 1, 100)
	if err == nil {
		for _, item := range history {
			watchedMap[item.VideoID] = true
		}
	}

	return watchedMap
}

// shuffleVideos 随机打乱视频列表，增加推荐多样性
// watchedMap: 用户已观看的视频ID集合，用于排除重复
// pageSize: 最终返回的视频数量
func (s *RecommendService) shuffleVideos(videos []model.Video, watchedMap map[int64]bool, pageSize int) []model.Video {
	if len(videos) == 0 {
		return videos
	}

	// 分离已观看和未观看的视频
	var unwatchedVideos []model.Video
	var watchedVideos []model.Video

	for _, v := range videos {
		if watchedMap[v.ID] {
			watchedVideos = append(watchedVideos, v)
		} else {
			unwatchedVideos = append(unwatchedVideos, v)
		}
	}

	// 对未观看的视频进行随机打乱
	// 使用时间戳+用户ID作为随机种子，保证同一用户每次请求有随机性，但不同用户有差异
	rand.Seed(time.Now().UnixNano() + rand.Int63())
	rand.Shuffle(len(unwatchedVideos), func(i, j int) {
		unwatchedVideos[i], unwatchedVideos[j] = unwatchedVideos[j], unwatchedVideos[i]
	})

	// 混合策略：80% 未观看视频 + 20% 已观看视频（用于重复推荐提醒）
	// 但优先保证推荐的是新内容
	result := unwatchedVideos

	// 如果未观看视频不足，从已观看视频中补充一小部分（最多20%），增加多样性
	if len(result) < pageSize && len(watchedVideos) > 0 {
		// 打乱已观看的视频
		rand.Shuffle(len(watchedVideos), func(i, j int) {
			watchedVideos[i], watchedVideos[j] = watchedVideos[j], watchedVideos[i]
		})

		// 最多补充到 pageSize 的 20%
		maxAdded := pageSize / 5
		if maxAdded < 1 {
			maxAdded = 1
		}
		remaining := pageSize - len(result)
		if remaining > maxAdded {
			remaining = maxAdded
		}

		if remaining > len(watchedVideos) {
			remaining = len(watchedVideos)
		}

		result = append(result, watchedVideos[:remaining]...)
	}

	// 限制返回数量
	if len(result) > pageSize {
		result = result[:pageSize]
	}

	// 如果仍然不足，用未打乱的热门视频填充
	if len(result) < pageSize {
		// 从原始视频列表中补充未包含的
		for _, v := range videos {
			if len(result) >= pageSize {
				break
			}
			// 检查是否已包含
			exists := false
			for _, rv := range result {
				if rv.ID == v.ID {
					exists = true
					break
				}
			}
			if !exists {
				result = append(result, v)
			}
		}
	}

	return result
}

// shuffleColdStartVideos 随机打乱冷启动视频列表
func (s *RecommendService) shuffleColdStartVideos(videos []model.Video, pageSize int) []model.Video {
	if len(videos) == 0 {
		return videos
	}

	// 随机打乱
	rand.Seed(time.Now().UnixNano() + rand.Int63())
	rand.Shuffle(len(videos), func(i, j int) {
		videos[i], videos[j] = videos[j], videos[i]
	})

	// 限制返回数量
	if len(videos) > pageSize {
		videos = videos[:pageSize]
	}

	return videos
}

// inferUserType 根据用户信息推断用户类型
func (s *RecommendService) inferUserType(userID int64) string {
	// 随机分配一个用户类型
	types := []string{"fashion", "tech", "foodie", "sports", "parenting", "general"}
	rand.Seed(time.Now().UnixNano() + userID)
	return types[rand.Intn(len(types))]
}

// ossFirstFrameCover 当视频封面为空时，用 OSS 视频处理接口截取第一帧作为封面
func ossFirstFrameCover(videoURL string) string {
	if videoURL == "" {
		return ""
	}
	return videoURL + "?x-oss-process=video/snapshot,t_0,f_jpg,w_0,h_0,m_fast"
}

// convertToRecommendVideos 转换为推荐视频响应
func (s *RecommendService) convertToRecommendVideos(userID int64, videos []model.Video) []model.RecommendVideoResponse {
	responses := make([]model.RecommendVideoResponse, len(videos))

	for i, v := range videos {
		// 封面为空时使用 OSS 首帧截图
		cover := v.Cover
		if cover == "" {
			cover = ossFirstFrameCover(v.VideoURL)
		}

		// 获取作者信息
		author := model.Author{
			UserID: v.UserID,
		}

		user, err := s.repo.GetUserByID(v.UserID)
		if err == nil && user != nil {
			author.Username = user.Username
			author.Nickname = user.Nickname
			author.Avatar = user.Avatar
		}

		// 检查是否关注了这个作者
		if userID > 0 {
			isFollowed, err := s.repo.CheckUserFollowedVideoAuthor(userID, v.UserID)
			if err != nil {
				s.logger.Error("检查关注状态失败", zap.Int64("userID", userID), zap.Int64("authorID", v.UserID), zap.Error(err))
			}
			author.IsFollowed = isFollowed
		}

		// 检查是否点赞、收藏
		if userID > 0 {
			isLiked, _ := s.repo.CheckUserLikedVideo(userID, v.ID)
			isCollected, _ := s.repo.CheckUserCollectedVideo(userID, v.ID)
			_ = isLiked
			_ = isCollected

			responses[i] = model.RecommendVideoResponse{
				VideoID:        v.ID,
				Title:          v.Title,
				Description:    v.Description,
				Cover:          cover,
				VideoURL:       v.VideoURL,
				Duration:       v.Duration,
				ViewCount:      v.ViewCount,
				LikeCount:      v.LikeCount,
				CommentCount:   v.CommentCount,
				ShareCount:     v.ShareCount,
				FavoriteCount:  v.FavoriteCount,
				IsLiked:        isLiked,
				IsCollected:    isCollected,
				RecommendScore: v.RecommendScore,
				Tags:           v.Tags,
				Format:         v.Format,
				Author:         author,
			}
		} else {
			responses[i] = model.RecommendVideoResponse{
				VideoID:        v.ID,
				Title:          v.Title,
				Description:    v.Description,
				Cover:          cover,
				VideoURL:       v.VideoURL,
				Duration:       v.Duration,
				ViewCount:      v.ViewCount,
				LikeCount:      v.LikeCount,
				CommentCount:   v.CommentCount,
				ShareCount:     v.ShareCount,
				FavoriteCount:  v.FavoriteCount,
				IsLiked:        false,
				IsCollected:    false,
				RecommendScore: v.RecommendScore,
				Tags:           v.Tags,
				Format:         v.Format,
				Author:         author,
			}
		}
	}

	return responses
}

// RecordBehavior 记录用户行为
func (s *RecommendService) RecordBehavior(req *model.BehaviorRequest) error {
	// 1. 记录行为到 video_behaviors 表（所有行为类型）
	behavior := &model.VideoBehavior{
		UserID:        req.UserID,
		VideoID:       req.VideoID,
		BehaviorType:  req.BehaviorType,
		WatchDuration: req.WatchDuration,
		WatchProgress: req.WatchProgress,
		IsCompleted:   0,
		SessionID:     req.SessionID,
		Source:        req.Source,
		CreatedAt:     time.Now(),
	}

	if req.IsCompleted == 1 {
		behavior.IsCompleted = 1
	}

	err := s.repo.RecordVideoBehavior(behavior)
	if err != nil {
		s.logger.Error("记录视频行为失败", zap.Error(err))
		return err
	}

	// 2. 更新视频统计和 likes 表
	switch req.BehaviorType {
	case model.BehaviorWatch:
		// 只有观看完成时才增加观看次数
		if req.IsCompleted == 1 {
			s.repo.IncrementVideoViewCount(req.VideoID)
		}
		// 同时记录到video_watches表
		s.repo.AddVideoViewRecord(req.UserID, req.VideoID, req.WatchDuration, req.IsCompleted == 1)
	case model.BehaviorLike:
		// 获取视频信息（需要作者ID来更新其获赞数）
		video, err := s.repo.GetVideoByID(req.VideoID)
		if err != nil {
			s.logger.Error("获取视频信息失败", zap.Error(err))
			return err
		}

		// 检查是否已点赞
		liked, err := s.repo.CheckUserLikedVideo(req.UserID, req.VideoID)
		if err != nil {
			s.logger.Error("检查点赞状态失败", zap.Error(err))
			return err
		}

		if liked {
			// 取消点赞
			query := `DELETE FROM likes WHERE user_id = ? AND video_id = ?`
			_, err = s.repo.GetDB().Exec(query, req.UserID, req.VideoID)
			if err != nil {
				s.logger.Error("取消点赞失败", zap.Error(err))
				return err
			}
			// 减少视频点赞数
			s.repo.IncrementVideoLikeCount(req.VideoID, -1)
			// 减少视频作者的获赞数
			if video.UserID > 0 {
				s.repo.UpdateUserLikeCount(video.UserID, -1)
			}
		} else {
			// 添加点赞
			query := `INSERT INTO likes (user_id, video_id) VALUES (?, ?)`
			_, err = s.repo.GetDB().Exec(query, req.UserID, req.VideoID)
			if err != nil {
				s.logger.Error("添加点赞失败", zap.Error(err))
				return err
			}
			// 增加视频点赞数
			s.repo.IncrementVideoLikeCount(req.VideoID, 1)
			// 增加视频作者的获赞数
			if video.UserID > 0 {
				s.repo.UpdateUserLikeCount(video.UserID, 1)
			}
		}
	case model.BehaviorCollect:
		// 获取视频信息（需要作者ID来更新其收藏数）
		video, err := s.repo.GetVideoByID(req.VideoID)
		if err != nil {
			s.logger.Error("获取视频信息失败", zap.Error(err))
			return err
		}

		// 检查是否已收藏
		collected, err := s.repo.CheckUserCollectedVideo(req.UserID, req.VideoID)
		if err != nil {
			s.logger.Error("检查收藏状态失败", zap.Error(err))
			return err
		}

		if collected {
			// 取消收藏
			err = s.repo.UnfavoriteVideo(req.UserID, req.VideoID)
			if err != nil {
				s.logger.Error("取消收藏失败", zap.Error(err))
				return err
			}
			// 减少视频收藏数
			s.repo.IncrementVideoFavoriteCount(req.VideoID, -1)
			// 减少视频作者的收藏数
			if video.UserID > 0 {
				s.repo.UpdateUserFavoriteCount(video.UserID, -1)
			}
		} else {
			// 添加收藏
			err = s.repo.FavoriteVideo(req.UserID, req.VideoID)
			if err != nil {
				s.logger.Error("添加收藏失败", zap.Error(err))
				return err
			}
			// 增加视频收藏数
			s.repo.IncrementVideoFavoriteCount(req.VideoID, 1)
			// 增加视频作者的收藏数
			if video.UserID > 0 {
				s.repo.UpdateUserFavoriteCount(video.UserID, 1)
			}
		}
	case model.BehaviorComment:
		// 注意：评论数已在 AddComment API 中处理，这里只记录行为数据用于推荐系统
	case model.BehaviorShare:
		s.repo.IncrementVideoShareCount(req.VideoID)
	}

	// 3. 更新用户画像
	go s.updateUserProfile(req.UserID, req.VideoID, req.BehaviorType, req.DeviceInfo, req.LocationInfo)

	// 4. 增量更新用户向量（双塔）
	go s.towerSvc.UpdateUserVector(req.UserID, req.BehaviorType, req.VideoID)

	return nil
}

// updateUserProfile 更新用户画像
func (s *RecommendService) updateUserProfile(userID, videoID int64, behaviorType int, deviceInfo, locationInfo string) {
	profile, err := s.repo.GetUserProfile(userID)
	if err != nil {
		return
	}
	// 若用户尚无画像则先创建，确保行为能写入 user_profiles
	if profile == nil {
		if err := s.repo.CreateUserProfile(userID, "general", "behavior"); err != nil {
			s.logger.Warn("创建用户画像失败", zap.Int64("userID", userID), zap.Error(err))
			return
		}
		profile, err = s.repo.GetUserProfile(userID)
		if err != nil || profile == nil {
			return
		}
	}

	// 更新设备信息（只更新非空值）
	if deviceInfo != "" {
		profile.DeviceInfo = deviceInfo
	}

	// 更新位置信息（只更新非空值）
	if locationInfo != "" {
		profile.LocationInfo = locationInfo
	}

	// 更新观看历史
	var watchHistory []map[string]interface{}
	if profile.WatchHistory != "" {
		json.Unmarshal([]byte(profile.WatchHistory), &watchHistory)
	}
	// 添加新的观看记录
	watchRecord := map[string]interface{}{
		"video_id":   videoID,
		"watched_at": time.Now().Unix(),
		"behavior":   behaviorType,
	}
	watchHistory = append(watchHistory, watchRecord)
	// 保留最近100条观看记录
	if len(watchHistory) > 100 {
		watchHistory = watchHistory[len(watchHistory)-100:]
	}
	watchHistoryJSON, _ := json.Marshal(watchHistory)
	profile.WatchHistory = string(watchHistoryJSON)

	// 获取视频标签
	tags, _ := s.repo.GetVideoTags(videoID)

	// 总是更新用户画像（保存观看历史和设备信息）
	s.repo.UpdateUserProfile(userID, profile)

	// 更新行为标签和兴趣标签（当视频有标签时）
	if len(tags) > 0 {
		// 更新行为标签
		var behaviorTags []string
		if profile.BehaviorTags != "" {
			json.Unmarshal([]byte(profile.BehaviorTags), &behaviorTags)
		}

		// 根据行为类型加权
		weight := 1.0
		switch behaviorType {
		case model.BehaviorLike:
			weight = 2.0
		case model.BehaviorCollect:
			weight = 3.0
		case model.BehaviorShare:
			weight = 2.5
		case model.BehaviorComment:
			weight = 2.0
		}

		// 合并标签
		tagMap := make(map[string]float64)
		for _, t := range behaviorTags {
			tagMap[t] = weight
		}
		for _, t := range tags {
			tagMap[t] += weight
		}

		// 排序并取Top20
		behaviorTags = make([]string, 0, len(tagMap))
		for tag, _ := range tagMap {
			behaviorTags = append(behaviorTags, tag)
		}
		if len(behaviorTags) > 20 {
			behaviorTags = behaviorTags[:20]
		}

		// 更新画像
		behaviorTagsJSON, _ := json.Marshal(behaviorTags)
		profile.BehaviorTags = string(behaviorTagsJSON)

		// 点赞、收藏、分享、评论作为兴趣标签
		if behaviorType >= 2 {
			var interests []string
			if profile.Interests != "" {
				json.Unmarshal([]byte(profile.Interests), &interests)
			}
			interestMap := make(map[string]float64)
			for _, t := range interests {
				interestMap[t] = 1.0
			}
			for _, t := range tags {
				interestMap[t] += weight * 2.0
			}
			// 排序并取Top10
			interests = make([]string, 0, len(interestMap))
			for tag, _ := range interestMap {
				interests = append(interests, tag)
			}
			if len(interests) > 10 {
				interests = interests[:10]
			}
			interestsJSON, _ := json.Marshal(interests)
			profile.Interests = string(interestsJSON)
		}

		s.repo.UpdateUserProfile(userID, profile)
	}
}

// CalculateVideoScore 计算视频推荐分数
func (s *RecommendService) CalculateVideoScore(videoID int64) (float64, error) {
	video, err := s.repo.GetVideoByID(videoID)
	if err != nil {
		return 0, err
	}

	// 获取用户限流等级
	rateLimit, err := s.repo.GetUserRateLimit(video.UserID)
	if err != nil {
		rateLimit = 1.0
	}

	// 计算综合分数
	// 基础分数 = (观看数 * 0.3 + 点赞数 * 0.3 + 评论数 * 0.2 + 分享数 * 0.2) * 限流等级
	baseScore := float64(video.ViewCount)*0.3 + float64(video.LikeCount)*0.3 +
		float64(video.CommentCount)*0.2 + float64(video.ShareCount)*0.2

	// 新鲜度分数 - 发布时间越近分数越高
	daysSinceCreated := time.Since(video.CreatedAt).Hours() / 24
	freshnessScore := math.Max(0, 1.0-daysSinceCreated/30.0)

	// 质量分数 - 完播率等（简化处理）
	qualityScore := 0.5 // 默认值

	// 最终分数
	finalScore := (baseScore*0.5 + freshnessScore*0.3 + qualityScore*0.2) * rateLimit

	// 更新分数
	err = s.repo.UpdateVideoScore(videoID, finalScore)
	if err != nil {
		return 0, err
	}

	return finalScore, nil
}

// GetHotVideos 获取热门视频
func (s *RecommendService) GetHotVideos(page, pageSize int) (*model.RecommendResponse, error) {
	videos, total, err := s.repo.GetHotVideos(page, pageSize)
	if err != nil {
		return nil, err
	}

	responses := s.convertToRecommendVideos(0, videos)
	hasMore := int64(page*pageSize) < total

	return &model.RecommendResponse{
		Code:    200,
		Message: "success",
		Data: model.RecommendResponseData{
			Videos:  responses,
			Total:   total,
			Page:    page,
			HasMore: hasMore,
		},
	}, nil
}

// GetFollowingVideos 获取关注用户的视频
func (s *RecommendService) GetFollowingVideos(userID int64, page, pageSize int) (*model.RecommendResponse, error) {
	// 首先检查用户是否有关注
	followingCount, err := s.repo.GetFollowingCount(userID)
	if err != nil {
		return nil, err
	}

	// 如果没有关注任何人，返回特定的错误码
	if followingCount == 0 {
		return &model.RecommendResponse{
			Code:    201,
			Message: "no_following",
			Data:    model.RecommendResponseData{},
		}, nil
	}

	videos, total, err := s.repo.GetFollowingVideos(userID, page, pageSize)
	if err != nil {
		return nil, err
	}

	// 如果关注用户没有视频，返回特定的错误码
	if len(videos) == 0 {
		return &model.RecommendResponse{
			Code:    202,
			Message: "no_videos",
			Data:    model.RecommendResponseData{},
		}, nil
	}

	responses := s.convertToRecommendVideos(userID, videos)
	hasMore := int64(page*pageSize) < total

	return &model.RecommendResponse{
		Code:    200,
		Message: "success",
		Data: model.RecommendResponseData{
			Videos:  responses,
			Total:   total,
			Page:    page,
			HasMore: hasMore,
		},
	}, nil
}

// GetAllTags 获取所有系统标签
func (s *RecommendService) GetAllTags() (*model.TagsResponse, error) {
	tags, err := s.repo.GetAllTags()
	if err != nil {
		return nil, err
	}

	return &model.TagsResponse{
		Code:    200,
		Message: "success",
		Data: model.TagsData{
			Tags: tags,
		},
	}, nil
}

// GetVideosByTags 根据标签获取视频
func (s *RecommendService) GetVideosByTags(tags []string, userID int64, page, pageSize int) (*model.RecommendResponse, error) {
	videos, total, err := s.repo.GetVideosByTags(tags, page, pageSize)
	if err != nil {
		return nil, err
	}

	responses := s.convertToRecommendVideos(userID, videos)
	hasMore := int64(page*pageSize) < total

	return &model.RecommendResponse{
		Code:    200,
		Message: "success",
		Data: model.RecommendResponseData{
			Videos:  responses,
			Total:   total,
			Page:    page,
			HasMore: hasMore,
		},
	}, nil
}

// RecommendByColdStart 冷启动推荐
func (s *RecommendService) RecommendByColdStart(req *model.ColdStartRequest) (*model.RecommendResponse, error) {
	// 1. 根据用户类型确定标签
	userType := req.UserType
	if userType == "" {
		// 根据性别和年龄推断
		userType = s.inferUserTypeFromProfile(req.Gender, req.Age, req.Location)
	}

	tags := model.UserTypeTagMapping[userType]
	if len(tags) == 0 {
		tags = []string{"生活", "搞笑", "音乐"}
	}

	// 2. 获取对应标签的视频
	videos, total, err := s.repo.GetVideosByTags(tags, 1, 10)
	if err != nil {
		return nil, err
	}

	// 3. 如果视频不足，用热门填充
	if len(videos) < 10 {
		hotVideos, _, _ := s.repo.GetHotVideos(1, 10)
		videoMap := make(map[int64]model.Video)
		for _, v := range videos {
			videoMap[v.ID] = v
		}
		for _, v := range hotVideos {
			if _, ok := videoMap[v.ID]; !ok {
				videos = append(videos, v)
				if len(videos) >= 10 {
					break
				}
			}
		}
	}

	// 4. 保存用户画像
	profile := &model.UserProfile{
		UserID:               req.UserID,
		UserType:             userType,
		ColdStartTags:        "[]",
		InitialRecommendDone: 1,
		ColdStartSource:      "register",
	}

	tagsJSON, _ := json.Marshal(tags)
	profile.ColdStartTags = string(tagsJSON)

	// 创建或更新画像
	existingProfile, _ := s.repo.GetUserProfile(req.UserID)
	if existingProfile == nil {
		s.repo.CreateUserProfile(req.UserID, userType, "register")
	} else {
		// 更新冷启动来源
		existingProfile.ColdStartSource = "register"
		tagsJSON, _ := json.Marshal(tags)
		existingProfile.ColdStartTags = string(tagsJSON)
		existingProfile.InitialRecommendDone = 1
		existingProfile.UserType = userType
		s.repo.UpdateUserProfile(req.UserID, existingProfile)
	}

	// 5. 返回推荐结果
	responses := s.convertToRecommendVideos(req.UserID, videos)

	return &model.RecommendResponse{
		Code:    200,
		Message: "success",
		Data: model.RecommendResponseData{
			Videos:  responses,
			Total:   total,
			Page:    1,
			HasMore: total > 10,
		},
	}, nil
}

// inferUserTypeFromProfile 根据用户资料推断类型
func (s *RecommendService) inferUserTypeFromProfile(gender int, age int, location string) string {
	// 根据性别和年龄推断用户类型
	if gender == 2 { // 女性
		if age < 25 {
			return "fashion"
		} else if age < 35 {
			return "parenting"
		}
		return "foodie"
	} else if gender == 1 { // 男性
		if age < 30 {
			return "tech"
		}
		return "sports"
	}
	return "general"
}

// LikeVideo 点赞/取消点赞视频
func (s *RecommendService) LikeVideo(userID, videoID int64) (*model.LikeResponse, error) {
	// 获取视频信息（需要作者ID来更新其获赞数）
	video, err := s.repo.GetVideoByID(videoID)
	if err != nil {
		s.logger.Error("获取视频信息失败", zap.Error(err))
		return &model.LikeResponse{
			Code:    500,
			Message: "获取视频信息失败",
		}, err
	}

	// 检查是否已点赞
	liked, err := s.repo.CheckUserLikedVideo(userID, videoID)
	if err != nil {
		s.logger.Error("检查点赞状态失败", zap.Error(err))
		return &model.LikeResponse{
			Code:    500,
			Message: "服务器错误",
		}, err
	}

	if liked {
		// 取消点赞
		query := `DELETE FROM likes WHERE user_id = ? AND video_id = ?`
		_, err = s.repo.GetDB().Exec(query, userID, videoID)
		if err != nil {
			s.logger.Error("取消点赞失败", zap.Error(err))
			return &model.LikeResponse{
				Code:    500,
				Message: "取消点赞失败",
			}, err
		}
		// 减少视频点赞数
		s.repo.IncrementVideoLikeCount(videoID, -1)
		// 减少视频作者的获赞数
		if video.UserID > 0 {
			s.repo.UpdateUserLikeCount(video.UserID, -1)
		}
	} else {
		// 添加点赞
		query := `INSERT INTO likes (user_id, video_id) VALUES (?, ?)`
		_, err = s.repo.GetDB().Exec(query, userID, videoID)
		if err != nil {
			s.logger.Error("添加点赞失败", zap.Error(err))
			return &model.LikeResponse{
				Code:    500,
				Message: "点赞失败",
			}, err
		}
		// 增加视频点赞数
		s.repo.IncrementVideoLikeCount(videoID, 1)
		// 增加视频作者的获赞数
		if video.UserID > 0 {
			s.repo.UpdateUserLikeCount(video.UserID, 1)
		}
	}

	// 获取更新后的视频点赞数
	video, err = s.repo.GetVideoByID(videoID)
	if err != nil {
		s.logger.Error("获取更新后的视频信息失败", zap.Error(err))
		return &model.LikeResponse{
			Code:      500,
			Message:   "获取视频信息失败",
			IsLiked:   !liked,
			LikeCount: 0,
		}, err
	}

	return &model.LikeResponse{
		Code:      200,
		Message:   "success",
		IsLiked:   !liked,
		LikeCount: video.LikeCount,
	}, nil
}

// CollectVideo 收藏/取消收藏视频
func (s *RecommendService) CollectVideo(userID, videoID int64) (*model.CollectResponse, error) {
	// 检查是否已收藏
	collected, err := s.repo.CheckUserCollectedVideo(userID, videoID)
	if err != nil {
		s.logger.Error("检查收藏状态失败", zap.Error(err))
		return &model.CollectResponse{
			Code:    500,
			Message: "服务器错误",
		}, err
	}

	if collected {
		// 取消收藏
		err = s.repo.UnfavoriteVideo(userID, videoID)
		if err != nil {
			s.logger.Error("取消收藏失败", zap.Error(err))
			return &model.CollectResponse{
				Code:    500,
				Message: "取消收藏失败",
			}, err
		}
		// 减少视频收藏数
		s.repo.IncrementVideoFavoriteCount(videoID, -1)
	} else {
		// 添加收藏
		err = s.repo.FavoriteVideo(userID, videoID)
		if err != nil {
			s.logger.Error("添加收藏失败", zap.Error(err))
			return &model.CollectResponse{
				Code:    500,
				Message: "收藏失败",
			}, err
		}
		// 增加视频收藏数
		s.repo.IncrementVideoFavoriteCount(videoID, 1)
	}

	// 获取最新收藏数
	favoriteCount, _ := s.repo.GetVideoFavoriteCount(videoID)

	return &model.CollectResponse{
		Code:         200,
		Message:      "success",
		IsCollected:  !collected,
		CollectCount: favoriteCount,
	}, nil
}

// ShareVideo 分享视频
func (s *RecommendService) ShareVideo(userID, videoID int64) (*model.ShareResponse, error) {
	// 增加视频分享数
	err := s.repo.IncrementVideoShareCount(videoID)
	if err != nil {
		s.logger.Error("增加分享数失败", zap.Error(err))
		return &model.ShareResponse{
			Code:    500,
			Message: "分享失败",
		}, err
	}

	// 获取最新分享数
	shareCount, err := s.repo.GetVideoShareCount(videoID)
	if err != nil {
		s.logger.Warn("获取分享数失败", zap.Error(err))
		shareCount = 0
	}

	return &model.ShareResponse{
		Code:       200,
		Message:    "success",
		ShareCount: shareCount,
	}, nil
}

// SaveShare 保存分享记录
func (s *RecommendService) SaveShare(req *model.SaveShareRequest) (*model.ShareResponse, error) {
	// 保存分享记录
	_, err := s.repo.SaveShare(
		req.UserID,
		req.VideoID,
		req.ShareType,
		req.FriendUserID,
		req.Message,
		req.Platform,
	)
	if err != nil {
		s.logger.Error("保存分享记录失败", zap.Error(err))
		return &model.ShareResponse{
			Code:    500,
			Message: "保存分享记录失败",
		}, err
	}

	// 增加视频分享数
	err = s.repo.IncrementVideoShareCount(req.VideoID)
	if err != nil {
		s.logger.Warn("增加分享数失败", zap.Error(err))
	}

	// 获取最新分享数
	shareCount, _ := s.repo.GetVideoShareCount(req.VideoID)

	return &model.ShareResponse{
		Code:       200,
		Message:    "success",
		ShareCount: shareCount,
		// 添加share_id方便客户端使用
	}, nil
}

// GetShareByCode 通过分享码获取分享记录和视频信息
func (s *RecommendService) GetShareByCode(shareCode string) (*model.ShareRecord, error) {
	// 获取分享记录
	share, err := s.repo.GetShareByCode(shareCode)
	if err != nil {
		s.logger.Error("获取分享记录失败", zap.Error(err))
		return nil, err
	}

	return share, nil
}

// AddComment 添加评论
func (s *RecommendService) AddComment(videoID, userID int64, content string, parentID, replyToUserID int64) (*model.CommentResponse, error) {
	commentID, _, replyCount, err := s.repo.AddComment(videoID, userID, content, parentID, replyToUserID)
	if err != nil {
		s.logger.Error("添加评论失败", zap.Error(err))
		// 如果是parentID无效的错误，返回400给客户端
		if strings.Contains(err.Error(), "无效的parentID") {
			return &model.CommentResponse{
				Code:    400,
				Message: err.Error(),
			}, err
		}
		return &model.CommentResponse{
			Code:    500,
			Message: "评论失败",
		}, err
	}

	// 获取最新评论数
	commentCount, err := s.repo.GetVideoCommentCount(videoID)
	if err != nil {
		s.logger.Warn("获取评论数失败", zap.Error(err))
		commentCount = 0
	}

	return &model.CommentResponse{
		Code:         200,
		Message:      "success",
		CommentID:    commentID,
		LikeCount:    0,
		ReplyCount:   replyCount,
		CommentCount: commentCount,
	}, nil
}

// GetCommentList 获取评论列表
func (s *RecommendService) GetCommentList(videoID int64, page, pageSize int, userID int64) (*model.CommentListResponse, error) {
	comments, total, err := s.repo.GetCommentList(videoID, page, pageSize)
	if err != nil {
		s.logger.Error("获取评论列表失败", zap.Error(err))
		return &model.CommentListResponse{
			Code:    500,
			Message: "获取评论失败",
		}, err
	}

	// 检查用户是否点赞了每条评论
	for i := range comments {
		// 这里可以添加评论点赞检查
		comments[i].IsLiked = false
	}

	hasMore := (page * pageSize) < int(total)

	return &model.CommentListResponse{
		Code:    200,
		Message: "success",
		Data: model.CommentListData{
			Comments: comments,
			Total:    total,
			Page:     page,
			PageSize: pageSize,
			HasMore:  hasMore,
		},
	}, nil
}

// GetWatchHistory 获取用户观看历史
func (s *RecommendService) GetWatchHistory(userID int64, page, pageSize int) (*model.WatchHistoryResponse, error) {
	// 获取观看历史记录
	history, total, err := s.repo.GetUserWatchHistory(userID, page, pageSize)
	if err != nil {
		s.logger.Error("获取观看历史失败", zap.Error(err))
		return &model.WatchHistoryResponse{
			Code:    500,
			Message: "获取观看历史失败",
		}, err
	}

	if len(history) == 0 {
		return &model.WatchHistoryResponse{
			Code:    200,
			Message: "success",
			Data: model.WatchHistoryData{
				Videos:  []model.RecommendVideoResponse{},
				Total:   0,
				Page:    page,
				HasMore: false,
			},
		}, nil
	}

	// 提取视频ID列表
	videoIDs := make([]int64, len(history))
	for i, item := range history {
		videoIDs[i] = item.VideoID
	}

	// 获取视频信息
	videos, err := s.repo.GetVideosByIDs(videoIDs)
	if err != nil {
		s.logger.Error("获取视频信息失败", zap.Error(err))
		return &model.WatchHistoryResponse{
			Code:    500,
			Message: "获取视频信息失败",
		}, err
	}

	// 转换为推荐视频格式
	videoResponses := s.convertToRecommendVideos(userID, videos)

	hasMore := (page * pageSize) < int(total)

	return &model.WatchHistoryResponse{
		Code:    200,
		Message: "success",
		Data: model.WatchHistoryData{
			Videos:  videoResponses,
			Total:   total,
			Page:    page,
			HasMore: hasMore,
		},
	}, nil
}

// SearchVideos 搜索视频
func (s *RecommendService) SearchVideos(keyword string, page, pageSize int, userID int64) (*model.SearchResponse, error) {
	// 记录搜索行为，增加搜索计数
	if keyword != "" {
		go s.repo.IncrementSearchCount(keyword)
	}

	var videos []model.Video
	var total int64
	var err error

	// 优先使用 Elasticsearch 搜索
	if s.esRepo != nil {
		esVideos, esTotal, esErr := s.esRepo.SearchVideos(keyword, page, pageSize)
		if esErr != nil {
			s.logger.Warn("ES搜索失败，降级到MySQL", zap.Error(esErr))
		} else {
			// 将ES文档转换为Video模型
			videos = make([]model.Video, len(esVideos))
			for i, doc := range esVideos {
				createdAt, _ := time.Parse("2006-01-02T15:04:05", doc.CreatedAt)
				videos[i] = model.Video{
					ID:           doc.ID,
					UserID:       doc.UserID,
					Title:        doc.Title,
					Description:  doc.Description,
					Cover:        doc.Cover,
					VideoURL:     doc.VideoURL,
					Duration:     doc.Duration,
					ViewCount:   doc.ViewCount,
					LikeCount:    doc.LikeCount,
					CommentCount: doc.CommentCount,
					ShareCount:   doc.ShareCount,
					Tags:         doc.Tags,
					HotScore:     doc.HotScore,
					CreatedAt:    createdAt,
				}
			}
			total = esTotal
			s.logger.Info("使用Elasticsearch搜索", zap.String("keyword", keyword), zap.Int64("total", total))
		}
	}

	// 如果ES不可用或失败，降级到MySQL搜索
	if s.esRepo == nil || err != nil || len(videos) == 0 {
		videos, total, err = s.repo.SearchVideos(keyword, page, pageSize)
		if err != nil {
			s.logger.Error("搜索视频失败", zap.Error(err))
			return &model.SearchResponse{
				Code:    500,
				Message: "搜索视频失败",
			}, err
		}
		s.logger.Info("使用MySQL搜索（降级）", zap.String("keyword", keyword), zap.Int64("total", total))
	}

	// 转换为搜索结果格式
	videoResponses := s.convertToSearchVideos(userID, videos)

	hasMore := (page * pageSize) < int(total)

	return &model.SearchResponse{
		Code:    200,
		Message: "success",
		Data: model.SearchData{
			List:     videoResponses,
			Total:    total,
			Page:     page,
			PageSize: pageSize,
			HasMore:  hasMore,
		},
	}, nil
}

// GetHotSearches 获取热门搜索关键词
func (s *RecommendService) GetHotSearches() (*model.HotSearchResponse, error) {
	// 先尝试从Redis获取
	keywords, err := s.repo.GetHotSearches(10)
	if err != nil {
		s.logger.Error("获取热门搜索失败", zap.Error(err))
		// 如果Redis失败，从数据库获取
		keywords, err = s.repo.GetHotSearchesFromDB(10)
		if err != nil {
			s.logger.Error("从数据库获取热门搜索失败", zap.Error(err))
			// 返回默认热门搜索
			keywords = []string{"美食", "搞笑", "音乐", "舞蹈", "健身", "游戏", "科技", "时尚", "旅行", "宠物"}
		}
	}

	return &model.HotSearchResponse{
		Code:    200,
		Message: "success",
		Data: model.HotSearchData{
			Keywords: keywords,
		},
	}, nil
}

// convertToSearchVideos 转换为搜索结果格式
func (s *RecommendService) convertToSearchVideos(userID int64, videos []model.Video) []model.SearchVideoResponse {
	if videos == nil {
		return []model.SearchVideoResponse{}
	}

	result := make([]model.SearchVideoResponse, len(videos))
	for i, video := range videos {
		// 封面为空时使用 OSS 首帧截图
		cover := video.Cover
		if cover == "" {
			cover = ossFirstFrameCover(video.VideoURL)
		}

		// 获取用户信息
		nickname, _, avatar := "", "", ""
		if user, err := s.repo.GetUserByID(video.UserID); err == nil {
			nickname = user.Nickname
			avatar = user.Avatar
		}

		// 解析标签
		var tags []string
		if video.Tags != "" {
			json.Unmarshal([]byte(video.Tags), &tags)
		}

		result[i] = model.SearchVideoResponse{
			ID:          video.ID,
			Title:       video.Title,
			Description: video.Description,
			Cover:       cover,
			VideoURL:    video.VideoURL,
			UserID:      video.UserID,
			UserName:    nickname,
			UserAvatar:  avatar,
			ViewCount:   video.ViewCount,
			LikeCount:   video.LikeCount,
			CommentCount: video.CommentCount,
			ShareCount:  video.ShareCount,
			Duration:    video.Duration,
			Tags:        tags,
			CreatedAt:   video.CreatedAt,
		}
	}

	return result
}
