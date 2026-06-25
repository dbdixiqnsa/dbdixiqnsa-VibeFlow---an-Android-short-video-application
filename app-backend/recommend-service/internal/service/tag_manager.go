package service

import (
	"encoding/json"
	"sort"
	"time"

	"github.com/tiktok/recommend-service/internal/repository"

	"go.uber.org/zap"
)

// TagManagerService 视频标签动态管理服务
type TagManagerService struct {
	repo   *repository.RecommendRepository
	logger *zap.Logger
}

// TagWeight 标签权重
type TagWeight struct {
	Tag    string  `json:"tag"`
	Weight float64 `json:"weight"`
	Count  int     `json:"count"`
}

// NewTagManagerService 创建标签管理服务
func NewTagManagerService(repo *repository.RecommendRepository, logger *zap.Logger) *TagManagerService {
	return &TagManagerService{
		repo:   repo,
		logger: logger,
	}
}

// InferVideoTags 根据用户行为反推视频标签
func (s *TagManagerService) InferVideoTags(videoID int64) ([]string, error) {
	// 1. 获取视频现有标签
	existingTags, err := s.repo.GetVideoTags(videoID)
	if err != nil {
		return existingTags, err
	}

	// 2. 获取观看过该视频的用户
	watchers, err := s.getVideoWatchers(videoID)
	if err != nil {
		return existingTags, err
	}

	// 3. 收集这些用户的兴趣标签
	tagWeights := s.collectUserTags(watchers)

	// 4. 合并现有标签和新推断标签
	return s.mergeTags(existingTags, tagWeights), nil
}

// getVideoWatchers 获取观看过视频的用户ID列表
func (s *TagManagerService) getVideoWatchers(videoID int64) ([]int64, error) {
	query := `SELECT DISTINCT user_id FROM video_behaviors 
			  WHERE video_id = ? AND behavior_type = 1 
			  ORDER BY created_at DESC LIMIT 100`

	rows, err := s.repo.GetDB().Query(query, videoID)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var userIDs []int64
	for rows.Next() {
		var userID int64
		if err := rows.Scan(&userID); err == nil {
			userIDs = append(userIDs, userID)
		}
	}
	return userIDs, nil
}

// collectUserTags 收集用户的兴趣标签
func (s *TagManagerService) collectUserTags(userIDs []int64) map[string]float64 {
	tagWeights := make(map[string]float64)

	for _, userID := range userIDs {
		// 获取用户画像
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

		// 统计标签权重（兴趣标签权重更高）
		for _, tag := range interests {
			tagWeights[tag] += 2.0
		}
		for _, tag := range behaviors {
			tagWeights[tag] += 1.0
		}
	}

	return tagWeights
}

// mergeTags 合并现有标签和推断标签
func (s *TagManagerService) mergeTags(existingTags []string, inferredWeights map[string]float64) []string {
	tagSet := make(map[string]bool)

	// 添加现有标签
	for _, tag := range existingTags {
		tagSet[tag] = true
	}

	// 添加推断标签（取Top 5）
	type sortedTag struct {
		tag    string
		weight float64
	}

	var sortedTags []sortedTag
	for tag, weight := range inferredWeights {
		sortedTags = append(sortedTags, sortedTag{tag: tag, weight: weight})
	}

	// 按权重排序
	sort.Slice(sortedTags, func(i, j int) bool {
		return sortedTags[i].weight > sortedTags[j].weight
	})

	// 取Top 5推断标签
	count := 0
	for _, st := range sortedTags {
		if count >= 5 {
			break
		}
		if !tagSet[st.tag] {
			tagSet[st.tag] = true
			count++
		}
	}

	// 转换为切片
	result := make([]string, 0, len(tagSet))
	for tag := range tagSet {
		result = append(result, tag)
	}

	return result
}

// UpdateVideoTags 更新视频标签
func (s *TagManagerService) UpdateVideoTags(videoID int64, tags []string) error {
	tagsJSON, err := json.Marshal(tags)
	if err != nil {
		return err
	}

	query := `UPDATE videos SET tags = ? WHERE id = ?`
	_, err = s.repo.GetDB().Exec(query, string(tagsJSON), videoID)
	return err
}

// GetPopularTags 获取热门标签
func (s *TagManagerService) GetPopularTags(limit int) ([]TagWeight, error) {
	query := `SELECT tag_name, usage_count FROM video_tags 
			  ORDER BY hot_level DESC, usage_count DESC LIMIT ?`

	rows, err := s.repo.GetDB().Query(query, limit)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var tags []TagWeight
	for rows.Next() {
		var tw TagWeight
		if err := rows.Scan(&tw.Tag, &tw.Count); err == nil {
			tw.Weight = float64(tw.Count)
			tags = append(tags, tw)
		}
	}

	return tags, nil
}

// RecommendTagsForVideo 为视频推荐标签
func (s *TagManagerService) RecommendTagsForVideo(videoID int64, title, description string) ([]string, error) {
	recommendedTags := make(map[string]float64)

	// 1. 从标题中提取关键词
	titleTags := s.extractTagsFromText(title)
	for _, tag := range titleTags {
		recommendedTags[tag] += 1.5
	}

	// 2. 从描述中提取关键词
	descTags := s.extractTagsFromText(description)
	for _, tag := range descTags {
		recommendedTags[tag] += 1.0
	}

	// 3. 获取相似视频的标签
	similarTags := s.getSimilarVideoTags(videoID)
	for _, tag := range similarTags {
		recommendedTags[tag] += 2.0
	}

	// 4. 获取热门标签
	popularTags, _ := s.GetPopularTags(20)
	for _, pt := range popularTags {
		if _, ok := recommendedTags[pt.Tag]; !ok {
			recommendedTags[pt.Tag] = 0.5
		}
	}

	// 5. 排序并返回Top 10
	type sortedTag struct {
		tag    string
		weight float64
	}

	var sortedTags []sortedTag
	for tag, weight := range recommendedTags {
		sortedTags = append(sortedTags, sortedTag{tag: tag, weight: weight})
	}

	sort.Slice(sortedTags, func(i, j int) bool {
		return sortedTags[i].weight > sortedTags[j].weight
	})

	result := make([]string, 0, 10)
	for i, st := range sortedTags {
		if i >= 10 {
			break
		}
		result = append(result, st.tag)
	}

	return result, nil
}

// extractTagsFromText 从文本中提取标签
func (s *TagManagerService) extractTagsFromText(text string) []string {
	// 简单实现：按空格分词并过滤
	// 实际应该使用分词库
	keywords := []string{}

	// 常见标签词
	keywordMap := map[string]float64{
		"美食": 1.0, "烹饪": 1.0, "烘焙": 1.0, "小吃": 1.0, "食谱": 1.0,
		"健身": 1.0, "运动": 1.0, "跑步": 1.0, "瑜伽": 1.0, "篮球": 1.0,
		"时尚": 1.0, "穿搭": 1.0, "美妆": 1.0, "护肤": 1.0, "发型": 1.0,
		"科技": 1.0, "数码": 1.0, "手机": 1.0, "电脑": 1.0, "游戏": 1.0,
		"音乐": 1.0, "舞蹈": 1.0, "搞笑": 1.0, "生活": 1.0, "日常": 1.0,
		"旅行": 1.0, "摄影": 1.0, "宠物": 1.0, "萌娃": 1.0, "育儿": 1.0,
		"影视": 1.0, "综艺": 1.0, "动漫": 1.0, "小说": 1.0, "教育": 1.0,
	}

	for keyword := range keywordMap {
		if len(text) >= len(keyword) {
			for i := 0; i <= len(text)-len(keyword); i++ {
				if text[i:i+len(keyword)] == keyword {
					keywords = append(keywords, keyword)
					break
				}
			}
		}
	}

	return keywords
}

// getSimilarVideoTags 获取相似视频的标签
func (s *TagManagerService) getSimilarVideoTags(videoID int64) []string {
	// 获取观看过该视频的用户
	watchers, err := s.getVideoWatchers(videoID)
	if err != nil || len(watchers) == 0 {
		return []string{}
	}

	// 获取这些用户还观看过哪些视频
	query := `SELECT DISTINCT vb2.video_id 
			  FROM video_behaviors vb1 
			  JOIN video_behaviors vb2 ON vb1.user_id = vb2.user_id 
			  WHERE vb1.video_id = ? AND vb2.video_id != ?
			  ORDER BY vb2.created_at DESC LIMIT 50`

	rows, err := s.repo.GetDB().Query(query, videoID, videoID)
	if err != nil {
		return []string{}
	}
	defer rows.Close()

	// 统计相似视频ID
	videoCount := make(map[int64]int)
	for rows.Next() {
		var similarVideoID int64
		if err := rows.Scan(&similarVideoID); err == nil {
			videoCount[similarVideoID]++
		}
	}

	// 获取最相似的视频
	type videoScore struct {
		id    int64
		score int
	}
	var videoScores []videoScore
	for vid, score := range videoCount {
		videoScores = append(videoScores, videoScore{id: vid, score: score})
	}
	sort.Slice(videoScores, func(i, j int) bool {
		return videoScores[i].score > videoScores[j].score
	})

	// 获取Top 10相似视频的标签
	tagWeights := make(map[string]float64)
	for i, vs := range videoScores {
		if i >= 10 {
			break
		}
		tags, _ := s.repo.GetVideoTags(vs.id)
		for _, tag := range tags {
			tagWeights[tag] += float64(vs.score)
		}
	}

	// 返回权重最高的标签
	result := make([]string, 0, 5)
	type sortedTag struct {
		tag    string
		weight float64
	}
	var sortedTags []sortedTag
	for tag, weight := range tagWeights {
		sortedTags = append(sortedTags, sortedTag{tag: tag, weight: weight})
	}
	sort.Slice(sortedTags, func(i, j int) bool {
		return sortedTags[i].weight > sortedTags[j].weight
	})
	for i, st := range sortedTags {
		if i >= 5 {
			break
		}
		result = append(result, st.tag)
	}

	return result
}

// AnalyzeTagTrends 分析标签趋势
func (s *TagManagerService) AnalyzeTagTrends(tag string, days int) (map[string]int, error) {
	startTime := time.Now().AddDate(0, 0, -days)

	query := `SELECT DATE(created_at) as date, COUNT(*) as count 
			  FROM video_behaviors vb
			  JOIN videos v ON vb.video_id = v.id
			  WHERE v.tags LIKE ? AND vb.created_at >= ?
			  GROUP BY DATE(vb.created_at)
			  ORDER BY date`

	rows, err := s.repo.GetDB().Query(query, "%"+tag+"%", startTime)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	trends := make(map[string]int)
	for rows.Next() {
		var date time.Time
		var count int
		if err := rows.Scan(&date, &count); err == nil {
			trends[date.Format("2006-01-02")] = count
		}
	}

	return trends, nil
}

// GetTagRecommendationsForUser 为用户推荐标签
func (s *TagManagerService) GetTagRecommendationsForUser(userID int64, limit int) ([]string, error) {
	profile, err := s.repo.GetUserProfile(userID)
	if err != nil || profile == nil {
		return s.getDefaultTags(limit), nil
	}

	// 获取用户已有标签
	existingTags := make(map[string]bool)
	if profile.Interests != "" {
		var interests []string
		json.Unmarshal([]byte(profile.Interests), &interests)
		for _, tag := range interests {
			existingTags[tag] = true
		}
	}
	if profile.BehaviorTags != "" {
		var behaviors []string
		json.Unmarshal([]byte(profile.BehaviorTags), &behaviors)
		for _, tag := range behaviors {
			existingTags[tag] = true
		}
	}

	// 获取相似用户的标签
	similarUsers, _ := s.repo.GetSimilarUsers(userID, 20)
	tagScores := make(map[string]float64)

	for _, suid := range similarUsers {
		suProfile, _ := s.repo.GetUserProfile(suid)
		if suProfile == nil {
			continue
		}

		if suProfile.Interests != "" {
			var interests []string
			json.Unmarshal([]byte(suProfile.Interests), &interests)
			for _, tag := range interests {
				if !existingTags[tag] {
					tagScores[tag] += 2.0
				}
			}
		}
	}

	// 排序返回
	type sortedTag struct {
		tag    string
		weight float64
	}
	var sortedTags []sortedTag
	for tag, weight := range tagScores {
		sortedTags = append(sortedTags, sortedTag{tag: tag, weight: weight})
	}
	sort.Slice(sortedTags, func(i, j int) bool {
		return sortedTags[i].weight > sortedTags[j].weight
	})

	result := make([]string, 0, limit)
	for i, st := range sortedTags {
		if i >= limit {
			break
		}
		result = append(result, st.tag)
	}

	// 如果不足，用热门标签填充
	if len(result) < limit {
		popularTags, _ := s.GetPopularTags(limit)
		for _, pt := range popularTags {
			if len(result) >= limit {
				break
			}
			if !existingTags[pt.Tag] {
				result = append(result, pt.Tag)
			}
		}
	}

	return result, nil
}

// getDefaultTags 获取默认标签 - 从数据库获取真实热门标签
func (s *TagManagerService) getDefaultTags(limit int) []string {
	// 从数据库获取热门标签
	tags, err := s.GetPopularTags(limit)
	if err != nil || len(tags) == 0 {
		// 如果数据库中没有标签，返回空切片而不是硬编码数据
		return []string{}
	}

	result := make([]string, 0, limit)
	for i, tag := range tags {
		if i >= limit {
			break
		}
		result = append(result, tag.Tag)
	}

	return result
}

// Add convenience method for tag manager to access repo
func (s *TagManagerService) getRepo() *repository.RecommendRepository {
	return s.repo
}
