package service

import (
	"context"
	"encoding/json"
	"fmt"
	"math"
	"math/rand"
	"sort"
	"strconv"
	"strings"
	"time"

	"github.com/tiktok/recommend-service/internal/model"
	"github.com/tiktok/recommend-service/internal/repository"

	"github.com/redis/go-redis/v9"
	"go.uber.org/zap"
)

// TowerService 双塔召回服务
type TowerService struct {
	repo   *repository.RecommendRepository
	logger *zap.Logger
	redis  *redis.Client
}

// EmbeddingConfig 向量配置
type EmbeddingConfig struct {
	VectorDim      int    // 向量维度
	UserVectorKey  string // 用户向量Redis key前缀
	VideoVectorKey string // 视频向量Redis key前缀
	TopK           int    // 召回TopK
}

// 默认配置
var defaultEmbeddingConfig = EmbeddingConfig{
	VectorDim:      128,
	UserVectorKey:  "user:embedding:",
	VideoVectorKey: "video:embedding:",
	TopK:           50,
}

// NewTowerService 创建双塔服务
func NewTowerService(repo *repository.RecommendRepository, redisClient *redis.Client, logger *zap.Logger) *TowerService {
	return &TowerService{
		repo:   repo,
		logger: logger,
		redis:  redisClient,
	}
}

// UserEmbedding 用户向量
type UserEmbedding struct {
	UserID      int64     `json:"user_id"`
	Interests   []string  `json:"interests"`    // 兴趣标签
	BehaviorVec []float64 `json:"behavior_vec"` // 行为向量
	CreatedAt   time.Time `json:"created_at"`
	UpdatedAt   time.Time `json:"updated_at"`
}

// VideoEmbedding 视频向量
type VideoEmbedding struct {
	VideoID     int64     `json:"video_id"`
	Tags        []string  `json:"tags"`         // 标签
	CategoryVec []float64 `json:"category_vec"` // 类别向量
	TitleVec    []float64 `json:"title_vec"`    // 标题向量
	CreatedAt   time.Time `json:"created_at"`
	UpdatedAt   time.Time `json:"updated_at"`
}

// GenerateUserEmbedding 生成用户向量
func (s *TowerService) GenerateUserEmbedding(userID int64) ([]float64, error) {
	ctx := context.Background()

	// 1. 获取用户画像
	profile, err := s.repo.GetUserProfile(userID)
	if err != nil {
		s.logger.Error("获取用户画像失败", zap.Error(err), zap.Int64("userID", userID))
		return s.generateDefaultUserVector(userID), nil
	}

	// 2. 提取兴趣标签
	var interestTags []string
	var behaviorTags []string

	if profile.Interests != "" {
		json.Unmarshal([]byte(profile.Interests), &interestTags)
	}
	if profile.BehaviorTags != "" {
		json.Unmarshal([]byte(profile.BehaviorTags), &behaviorTags)
	}

	// 3. 合并标签
	allTags := append(interestTags, behaviorTags...)
	if len(allTags) == 0 {
		return s.generateDefaultUserVector(userID), nil
	}

	// 4. 获取标签向量
	tagVectors := s.getTagVectors(allTags)

	// 5. 生成用户行为特征向量
	behaviorVec := s.generateBehaviorVector(userID)

	// 6. 融合得到最终向量
	userVector := s.fuseVectors(tagVectors, behaviorVec, 0.7, 0.3)

	// 7. 缓存用户向量
	s.cacheUserVector(ctx, userID, userVector)

	return userVector, nil
}

// generateDefaultUserVector 生成默认用户向量
func (s *TowerService) generateDefaultUserVector(userID int64) []float64 {
	rand.Seed(time.Now().UnixNano() + userID)
	vector := make([]float64, defaultEmbeddingConfig.VectorDim)
	for i := 0; i < defaultEmbeddingConfig.VectorDim; i++ {
		vector[i] = rand.Float64()
	}
	// 归一化
	s.normalizeVector(vector)
	return vector
}

// getTagVectors 获取标签对应的向量
func (s *TowerService) getTagVectors(tags []string) []float64 {
	vector := make([]float64, defaultEmbeddingConfig.VectorDim)

	// 为每个标签生成向量贡献
	tagWeightMap := make(map[string]float64)
	for _, tag := range tags {
		tagWeightMap[tag] += 1.0
	}

	// 使用标签名称生成向量
	for tag, weight := range tagWeightMap {
		tagHash := s.hashString(tag)
		idx := tagHash % defaultEmbeddingConfig.VectorDim
		vector[idx] += weight * 0.5
	}

	s.normalizeVector(vector)
	return vector
}

// generateBehaviorVector 生成行为向量
func (s *TowerService) generateBehaviorVector(userID int64) []float64 {
	ctx := context.Background()
	vector := make([]float64, defaultEmbeddingConfig.VectorDim)

	// 从Redis获取用户观看历史
	watchHistoryKey := fmt.Sprintf("user:watch:history:%d", userID)
	watchHistory, err := s.redis.LRange(ctx, watchHistoryKey, 0, 99).Result()
	if err != nil {
		return vector
	}

	// 基于观看历史生成向量
	for _, videoIDStr := range watchHistory {
		videoID, _ := strconv.ParseInt(videoIDStr, 10, 64)
		videoHash := s.hashString(fmt.Sprintf("%d", videoID))
		idx := videoHash % defaultEmbeddingConfig.VectorDim
		vector[idx] += 1.0
	}

	// 从数据库获取最近行为
	behaviors, err := s.repo.GetRecentBehaviors(userID, 50)
	if err == nil && len(behaviors) > 0 {
		for _, b := range behaviors {
			bhHash := s.hashString(fmt.Sprintf("%d:%d", b.VideoID, b.BehaviorType))
			idx := bhHash % defaultEmbeddingConfig.VectorDim
			weight := 1.0
			if b.BehaviorType == model.BehaviorLike || b.BehaviorType == model.BehaviorCollect {
				weight = 2.0
			}
			vector[idx] += weight
		}
	}

	s.normalizeVector(vector)
	return vector
}

// fuseVectors 融合多个向量
func (s *TowerService) fuseVectors(vec1, vec2 []float64, weight1, weight2 float64) []float64 {
	result := make([]float64, defaultEmbeddingConfig.VectorDim)

	for i := 0; i < defaultEmbeddingConfig.VectorDim; i++ {
		v1 := 0.0
		v2 := 0.0
		if i < len(vec1) {
			v1 = vec1[i]
		}
		if i < len(vec2) {
			v2 = vec2[i]
		}
		result[i] = v1*weight1 + v2*weight2
	}

	s.normalizeVector(result)
	return result
}

// normalizeVector 向量归一化
func (s *TowerService) normalizeVector(vec []float64) {
	var norm float64
	for _, v := range vec {
		norm += v * v
	}
	norm = math.Sqrt(norm)
	if norm > 0 {
		for i := range vec {
			vec[i] /= norm
		}
	}
}

// hashString 字符串哈希
func (s *TowerService) hashString(str string) int {
	hash := 0
	for i, c := range str {
		hash = hash*31 + int(c)*(i+1)
	}
	if hash < 0 {
		hash = -hash
	}
	return hash
}

// cacheUserVector 缓存用户向量并持久化到数据库
func (s *TowerService) cacheUserVector(ctx context.Context, userID int64, vector []float64) {
	// 1. 缓存到Redis
	key := fmt.Sprintf("%s%d", defaultEmbeddingConfig.UserVectorKey, userID)
	vectorJSON, _ := json.Marshal(vector)
	s.redis.Set(ctx, key, vectorJSON, 24*time.Hour)

	// 2. 持久化到MySQL
	if err := s.repo.SaveUserVector(userID, vector); err != nil {
		s.logger.Error("保存用户向量到数据库失败", zap.Error(err), zap.Int64("userID", userID))
	} else {
		s.logger.Info("用户向量已持久化", zap.Int64("userID", userID))
	}
}

// GenerateVideoEmbedding 生成视频向量
func (s *TowerService) GenerateVideoEmbedding(videoID int64) ([]float64, error) {
	ctx := context.Background()

	// 1. 检查缓存
	cachedKey := fmt.Sprintf("%s%d", defaultEmbeddingConfig.VideoVectorKey, videoID)
	cached, err := s.redis.Get(ctx, cachedKey).Result()
	if err == nil {
		var vector []float64
		if json.Unmarshal([]byte(cached), &vector) == nil {
			return vector, nil
		}
	}

	// 2. 获取视频信息
	video, err := s.repo.GetVideoByID(videoID)
	if err != nil {
		s.logger.Error("获取视频信息失败", zap.Error(err), zap.Int64("videoID", videoID))
		return s.generateDefaultVideoVector(videoID), nil
	}

	// 3. 提取视频标签
	var tags []string
	if video.Tags != "" {
		json.Unmarshal([]byte(video.Tags), &tags)
	}

	// 4. 生成标题向量（使用标题作为主要特征）
	titleVec := s.generateTitleVector(video.Title)

	// 5. 生成标签向量
	tagVec := s.getTagVectors(tags)

	// 6. 融合向量（简化版本，不依赖category_id）
	videoVector := s.fuseVectors(titleVec, tagVec, 0.4, 0.6)

	// 7. 缓存到Redis
	vectorJSON, _ := json.Marshal(videoVector)
	s.redis.Set(ctx, cachedKey, vectorJSON, 7*24*time.Hour)

	// 8. 持久化到MySQL
	if err := s.repo.SaveVideoVector(videoID, videoVector); err != nil {
		s.logger.Error("保存视频向量到数据库失败", zap.Error(err), zap.Int64("videoID", videoID))
	} else {
		s.logger.Info("视频向量已持久化", zap.Int64("videoID", videoID))
	}

	return videoVector, nil
}

// generateDefaultVideoVector 生成默认视频向量
func (s *TowerService) generateDefaultVideoVector(videoID int64) []float64 {
	rand.Seed(time.Now().UnixNano() + videoID)
	vector := make([]float64, defaultEmbeddingConfig.VectorDim)
	for i := 0; i < defaultEmbeddingConfig.VectorDim; i++ {
		vector[i] = rand.Float64()
	}
	s.normalizeVector(vector)
	return vector
}

// generateCategoryVector 生成类别向量
func (s *TowerService) generateCategoryVector(categoryID int64) []float64 {
	vector := make([]float64, defaultEmbeddingConfig.VectorDim)
	if categoryID > 0 {
		hash := s.hashString(fmt.Sprintf("category:%d", categoryID))
		idx := hash % defaultEmbeddingConfig.VectorDim
		vector[idx] = 1.0
	}
	s.normalizeVector(vector)
	return vector
}

// generateTitleVector 生成标题向量
func (s *TowerService) generateTitleVector(title string) []float64 {
	vector := make([]float64, defaultEmbeddingConfig.VectorDim)

	// 分词（简单按空格分）
	words := strings.Fields(title)
	for _, word := range words {
		wordHash := s.hashString(word)
		idx := wordHash % defaultEmbeddingConfig.VectorDim
		vector[idx] += 1.0
	}

	s.normalizeVector(vector)
	return vector
}

// fuseVectors3 融合三个向量
func (s *TowerService) fuseVectors3(vec1, vec2, vec3 []float64, w1, w2, w3 float64) []float64 {
	result := make([]float64, defaultEmbeddingConfig.VectorDim)

	for i := 0; i < defaultEmbeddingConfig.VectorDim; i++ {
		v1, v2, v3 := 0.0, 0.0, 0.0
		if i < len(vec1) {
			v1 = vec1[i]
		}
		if i < len(vec2) {
			v2 = vec2[i]
		}
		if i < len(vec3) {
			v3 = vec3[i]
		}
		result[i] = v1*w1 + v2*w2 + v3*w3
	}

	s.normalizeVector(result)
	return result
}

// RecallByTwoTower 双塔召回
func (s *TowerService) RecallByTwoTower(userID int64, page, pageSize int, recallCount int) ([]model.Video, int64, error) {
	// 1. 获取用户向量
	userVector, err := s.GenerateUserEmbedding(userID)
	if err != nil {
		s.logger.Error("生成用户向量失败", zap.Error(err))
		return s.repo.GetHotVideos(page, pageSize)
	}

	// 2. 获取候选视频集
	candidateVideos, err := s.getCandidateVideos(userID, recallCount*3)
	if err != nil {
		s.logger.Error("获取候选视频失败", zap.Error(err))
		return s.repo.GetHotVideos(page, pageSize)
	}

	// 3. 计算相似度并排序
	type scoredVideo struct {
		video model.Video
		score float64
	}

	scoredVideos := make([]scoredVideo, 0, len(candidateVideos))

	for _, video := range candidateVideos {
		videoVector, err := s.GenerateVideoEmbedding(video.ID)
		if err != nil {
			continue
		}

		// 计算余弦相似度
		similarity := s.cosineSimilarity(userVector, videoVector)

		// 加入新鲜度因子
		freshness := s.calculateFreshnessScore(video.CreatedAt)

		// 加入质量分数
		quality := video.RecommendScore

		// 综合分数
		finalScore := similarity*0.5 + freshness*0.2 + quality*0.3

		scoredVideos = append(scoredVideos, scoredVideo{
			video: video,
			score: finalScore,
		})
	}

	// 4. 排序
	sort.Slice(scoredVideos, func(i, j int) bool {
		return scoredVideos[i].score > scoredVideos[j].score
	})

	// 5. 分页
	start := (page - 1) * pageSize
	if start >= len(scoredVideos) {
		return []model.Video{}, int64(len(scoredVideos)), nil
	}

	end := start + pageSize
	if end > len(scoredVideos) {
		end = len(scoredVideos)
	}

	result := make([]model.Video, 0, end-start)
	for i := start; i < end; i++ {
		result = append(result, scoredVideos[i].video)
	}

	return result, int64(len(scoredVideos)), nil
}

// cosineSimilarity 余弦相似度
func (s *TowerService) cosineSimilarity(vec1, vec2 []float64) float64 {
	if len(vec1) != len(vec2) {
		return 0
	}

	var dotProduct, norm1, norm2 float64
	for i := 0; i < len(vec1); i++ {
		dotProduct += vec1[i] * vec2[i]
		norm1 += vec1[i] * vec1[i]
		norm2 += vec2[i] * vec2[i]
	}

	norm1 = math.Sqrt(norm1)
	norm2 = math.Sqrt(norm2)

	if norm1 == 0 || norm2 == 0 {
		return 0
	}

	return dotProduct / (norm1 * norm2)
}

// calculateFreshnessScore 计算新鲜度分数
func (s *TowerService) calculateFreshnessScore(createdAt time.Time) float64 {
	daysSinceCreated := time.Since(createdAt).Hours() / 24
	return math.Max(0, 1.0-daysSinceCreated/30.0)
}

// getCandidateVideos 获取候选视频集
func (s *TowerService) getCandidateVideos(userID int64, count int) ([]model.Video, error) {
	// 1. 获取用户最近观看的视频类型
	watchedVideos, _ := s.repo.GetWatchedVideos(userID, 20)

	// 2. 获取相似用户喜欢的视频
	similarUserVideos, _ := s.getSimilarUserLikedVideos(userID, count/2)

	// 3. 获取热门视频
	hotVideos, _, _ := s.repo.GetHotVideos(1, count)

	// 4. 合并去重
	videoMap := make(map[int64]model.Video)

	for _, v := range watchedVideos {
		videoMap[v.ID] = v
	}
	for _, v := range similarUserVideos {
		if _, ok := videoMap[v.ID]; !ok {
			videoMap[v.ID] = v
		}
	}
	for _, v := range hotVideos {
		if _, ok := videoMap[v.ID]; !ok {
			videoMap[v.ID] = v
		}
		if len(videoMap) >= count {
			break
		}
	}

	result := make([]model.Video, 0, len(videoMap))
	for _, v := range videoMap {
		result = append(result, v)
	}

	return result, nil
}

// getSimilarUserLikedVideos 获取相似用户喜欢的视频
func (s *TowerService) getSimilarUserLikedVideos(userID int64, count int) ([]model.Video, error) {
	// 1. 获取相似用户
	similarUsers, err := s.repo.GetSimilarUsers(userID, 20)
	if err != nil || len(similarUsers) == 0 {
		return []model.Video{}, nil
	}

	// 2. 获取这些用户点赞的视频
	videos, err := s.repo.GetVideosByUserIDs(similarUsers, 1, count)
	if err != nil {
		return []model.Video{}, err
	}

	return videos, nil
}

// UpdateUserVector 增量更新用户向量
func (s *TowerService) UpdateUserVector(userID int64, behaviorType int, videoID int64) {
	ctx := context.Background()

	// 更新Redis中的观看历史
	watchHistoryKey := fmt.Sprintf("user:watch:history:%d", userID)
	s.redis.LPush(ctx, watchHistoryKey, fmt.Sprintf("%d", videoID))
	s.redis.LTrim(ctx, watchHistoryKey, 0, 99)
	s.redis.Expire(ctx, watchHistoryKey, 7*24*time.Hour)

	// 清除用户向量缓存，强制重新生成
	key := fmt.Sprintf("%s%d", defaultEmbeddingConfig.UserVectorKey, userID)
	s.redis.Del(ctx, key)
}

// UpdateVideoVector 更新视频向量
func (s *TowerService) UpdateVideoVector(videoID int64) {
	ctx := context.Background()

	// 清除视频向量缓存
	key := fmt.Sprintf("%s%d", defaultEmbeddingConfig.VideoVectorKey, videoID)
	s.redis.Del(ctx, key)
}

// BatchGenerateVideoVectors 批量生成视频向量
func (s *TowerService) BatchGenerateVideoVectors(videoIDs []int64) error {
	for _, videoID := range videoIDs {
		_, err := s.GenerateVideoEmbedding(videoID)
		if err != nil {
			s.logger.Error("批量生成视频向量失败", zap.Error(err), zap.Int64("videoID", videoID))
		}
	}
	return nil
}
