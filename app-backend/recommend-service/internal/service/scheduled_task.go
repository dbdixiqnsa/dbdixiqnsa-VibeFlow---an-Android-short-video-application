package service

import (
	"encoding/json"
	"sort"
	"time"

	"github.com/tiktok/recommend-service/internal/model"
	"github.com/tiktok/recommend-service/internal/repository"

	"go.uber.org/zap"
)

// ScheduledTaskService 定时任务服务
type ScheduledTaskService struct {
	repo   *repository.RecommendRepository
	logger *zap.Logger
}

// NewScheduledTaskService 创建定时任务服务
func NewScheduledTaskService(repo *repository.RecommendRepository, logger *zap.Logger) *ScheduledTaskService {
	return &ScheduledTaskService{
		repo:   repo,
		logger: logger,
	}
}

// StartAllTasks 启动所有定时任务
func (s *ScheduledTaskService) StartAllTasks() {
	// 用户画像更新任务 - 每5分钟执行一次
	go s.runUserProfileUpdateTask(5 * time.Minute)

	// 视频标签反推任务 - 每10分钟执行一次
	go s.runVideoTagInferenceTask(10 * time.Minute)

	// 热门标签更新任务 - 每小时执行一次
	go s.runPopularTagsUpdateTask(1 * time.Hour)

	// 热门搜索同步任务 - 每30分钟执行一次
	go s.runHotSearchSyncTask(30 * time.Minute)

	s.logger.Info("所有定时任务已启动")
}

// runUserProfileUpdateTask 用户画像更新任务
func (s *ScheduledTaskService) runUserProfileUpdateTask(interval time.Duration) {
	ticker := time.NewTicker(interval)
	defer ticker.Stop()

	// 立即执行一次
	s.updateUserProfiles()

	for {
		select {
		case <-ticker.C:
			s.updateUserProfiles()
		}
	}
}

// updateUserProfiles 更新所有用户画像
func (s *ScheduledTaskService) updateUserProfiles() {
	s.logger.Info("开始更新用户画像")

	// 获取最近有行为记录的用户
	userIDs, err := s.repo.GetActiveUserIDs()
	if err != nil {
		s.logger.Error("获取活跃用户失败", zap.Error(err))
		return
	}

	s.logger.Info("开始更新用户画像", zap.Int("用户数", len(userIDs)))

	for _, userID := range userIDs {
		if err := s.updateSingleUserProfile(userID); err != nil {
			s.logger.Error("更新用户画像失败",
				zap.Int64("userID", userID),
				zap.Error(err))
		}
	}

	s.logger.Info("用户画像更新完成")
}

// updateSingleUserProfile 更新单个用户画像
func (s *ScheduledTaskService) updateSingleUserProfile(userID int64) error {
	// 获取用户最近的行为记录（最近7天）
	behaviors, err := s.repo.GetUserRecentBehaviors(userID, 7*24*time.Hour)
	if err != nil {
		return err
	}

	if len(behaviors) == 0 {
		return nil
	}

	// 统计标签权重
	tagWeights := make(map[string]float64)
	interestTags := make(map[string]float64)

	for _, b := range behaviors {
		// 获取视频标签
		videoTags, err := s.repo.GetVideoTags(b.VideoID)
		if err != nil {
			continue
		}

		// 根据行为类型计算权重
		weight := s.getBehaviorWeight(b.BehaviorType)
		completionBonus := 1.0
		if b.IsCompleted == 1 {
			completionBonus = 1.5
		}

		for _, tag := range videoTags {
			tagWeights[tag] += weight * completionBonus
			// 点赞、收藏、分享、评论作为兴趣标签
			if b.BehaviorType >= 2 { // Like, Collect, Share, Comment
				interestTags[tag] += weight * 2.0
			}
		}
	}

	// 获取用户现有画像
	profile, err := s.repo.GetUserProfile(userID)
	if err != nil {
		return err
	}

	if profile == nil {
		profile = &model.UserProfile{
			UserID: userID,
		}
	}

	// 更新行为标签（取Top 20）
	profile.BehaviorTags = s.mapToJSON(sortMapByValue(tagWeights, 20))

	// 更新兴趣标签（取Top 10）
	profile.Interests = s.mapToJSON(sortMapByValue(interestTags, 10))

	return s.repo.UpdateUserProfile(userID, profile)
}

// getBehaviorWeight 获取行为权重
func (s *ScheduledTaskService) getBehaviorWeight(behaviorType int) float64 {
	switch behaviorType {
	case 1: // Watch
		return 1.0
	case 2: // Like
		return 3.0
	case 3: // Collect
		return 4.0
	case 4: // Share
		return 3.5
	case 5: // Comment
		return 2.5
	default:
		return 1.0
	}
}

// runVideoTagInferenceTask 视频标签反推任务
func (s *ScheduledTaskService) runVideoTagInferenceTask(interval time.Duration) {
	ticker := time.NewTicker(interval)
	defer ticker.Stop()

	// 立即执行一次
	s.inferVideoTags()

	for {
		select {
		case <-ticker.C:
			s.inferVideoTags()
		}
	}
}

// inferVideoTags 反推视频标签
func (s *ScheduledTaskService) inferVideoTags() {
	s.logger.Info("开始反推视频标签")

	// 获取最近有观看行为的视频
	videoIDs, err := s.repo.GetActiveVideoIDs()
	if err != nil {
		s.logger.Error("获取活跃视频失败", zap.Error(err))
		return
	}

	s.logger.Info("开始反推视频标签", zap.Int("视频数", len(videoIDs)))

	for _, videoID := range videoIDs {
		if err := s.inferSingleVideoTags(videoID); err != nil {
			s.logger.Error("反推视频标签失败",
				zap.Int64("videoID", videoID),
				zap.Error(err))
		}
	}

	s.logger.Info("视频标签反推完成")
}

// inferSingleVideoTags 反推单个视频的标签
func (s *ScheduledTaskService) inferSingleVideoTags(videoID int64) error {
	// 获取观看过该视频的用户
	watchers, err := s.repo.GetVideoWatchers(videoID)
	if err != nil {
		return err
	}

	if len(watchers) < 3 {
		// 观看用户太少，跳过
		return nil
	}

	// 收集这些用户的兴趣标签
	tagWeights := make(map[string]float64)

	for _, userID := range watchers {
		profile, err := s.repo.GetUserProfile(userID)
		if err != nil || profile == nil {
			continue
		}

		// 提取兴趣标签
		var interests []string
		if profile.Interests != "" {
			json.Unmarshal([]byte(profile.Interests), &interests)
		}

		// 提取行为标签
		var behaviors []string
		if profile.BehaviorTags != "" {
			json.Unmarshal([]byte(profile.BehaviorTags), &behaviors)
		}

		// 统计标签权重
		for _, tag := range interests {
			tagWeights[tag] += 2.0
		}
		for _, tag := range behaviors {
			tagWeights[tag] += 1.0
		}
	}

	// 获取视频现有标签
	existingTags, err := s.repo.GetVideoTags(videoID)
	if err != nil {
		return err
	}

	// 合并标签
	inferredTags := sortMapByValue(tagWeights, 10)
	allTags := mergeTagLists(existingTags, inferredTags)

	// 更新 user_video_tags 表
	return s.repo.UpdateVideoUserTags(videoID, watchers, allTags)
}

// runPopularTagsUpdateTask 热门标签更新任务
func (s *ScheduledTaskService) runPopularTagsUpdateTask(interval time.Duration) {
	ticker := time.NewTicker(interval)
	defer ticker.Stop()

	// 立即执行一次
	s.updatePopularTags()

	for {
		select {
		case <-ticker.C:
			s.updatePopularTags()
		}
	}
}

// updatePopularTags 更新热门标签
func (s *ScheduledTaskService) updatePopularTags() {
	s.logger.Info("开始更新热门标签")

	// 更新标签的使用次数
	if err := s.repo.UpdateTagUsageCounts(); err != nil {
		s.logger.Error("更新标签使用次数失败", zap.Error(err))
	}

	s.logger.Info("热门标签更新完成")
}

// runHotSearchSyncTask 热门搜索同步任务
func (s *ScheduledTaskService) runHotSearchSyncTask(interval time.Duration) {
	ticker := time.NewTicker(interval)
	defer ticker.Stop()

	// 立即执行一次
	s.syncHotSearches()

	for {
		select {
		case <-ticker.C:
			s.syncHotSearches()
		}
	}
}

// syncHotSearches 同步热门搜索到数据库
func (s *ScheduledTaskService) syncHotSearches() {
	s.logger.Info("开始同步热门搜索")

	// 获取Redis中的热门搜索
	keywords, err := s.repo.GetHotSearches(10)
	if err != nil {
		s.logger.Error("获取热门搜索失败", zap.Error(err))
		return
	}

	// 保存到数据库
	if err := s.repo.SaveHotSearchesToDB(keywords); err != nil {
		s.logger.Error("保存热门搜索到数据库失败", zap.Error(err))
		return
	}

	s.logger.Info("热门搜索同步完成", zap.Any("keywords", keywords))
}

// mapToJSON 将map转换为JSON
func (s *ScheduledTaskService) mapToJSON(tags []string) string {
	data, _ := json.Marshal(tags)
	return string(data)
}

// sortMapByValue 按值排序并返回Top N
func sortMapByValue(m map[string]float64, topN int) []string {
	type kv struct {
		key   string
		value float64
	}

	var sorted []kv
	for k, v := range m {
		sorted = append(sorted, kv{k, v})
	}

	sort.Slice(sorted, func(i, j int) bool {
		return sorted[i].value > sorted[j].value
	})

	result := make([]string, 0, topN)
	for i := 0; i < len(sorted) && i < topN; i++ {
		result = append(result, sorted[i].key)
	}

	return result
}

// mergeTagLists 合并两个标签列表
func mergeTagLists(existing, inferred []string) []string {
	tagSet := make(map[string]bool)

	for _, tag := range existing {
		tagSet[tag] = true
	}

	for _, tag := range inferred {
		tagSet[tag] = true
	}

	result := make([]string, 0, len(tagSet))
	for tag := range tagSet {
		result = append(result, tag)
	}

	return result
}
