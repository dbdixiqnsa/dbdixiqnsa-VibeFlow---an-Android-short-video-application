package model

import (
	"time"
)

// 用户基本信息
type User struct {
	ID            int64     `json:"user_id"`
	Username      string    `json:"username"`
	Nickname      string    `json:"nickname"`
	Avatar        string    `json:"avatar"`
	Gender        int       `json:"gender"`
	Birthday      time.Time `json:"birthday"`
	Signature     string    `json:"signature"`
	FollowCount   int64     `json:"follow_count"`
	FollowerCount int64     `json:"follower_count"`
	VideoCount    int64     `json:"video_count"`
	LikeCount     int64     `json:"like_count"`
	Status        int       `json:"status"`
}

// 视频信息
type Video struct {
	ID             int64     `json:"video_id"`
	UserID         int64     `json:"user_id"`
	Title          string    `json:"title"`
	Description    string    `json:"description"`
	Cover          string    `json:"cover"`
	VideoURL       string    `json:"video_url"`
	Duration       int64     `json:"duration"`
	Size           int64     `json:"size"`
	Width          int       `json:"width"`
	Height         int       `json:"height"`
	FPS            int       `json:"fps"`
	Bitrate        int64     `json:"bitrate"`
	Format         string    `json:"format"`
	Tags           string    `json:"tags"`
	Privacy        int       `json:"privacy"`
	Status         int       `json:"status"`
	AuditStatus    int       `json:"audit_status"`
	RecommendScore float64   `json:"recommend_score"`
	HotScore       float64   `json:"hot_score"`
	QualityScore   float64   `json:"quality_score"`
	ViewCount      int64     `json:"view_count"`
	LikeCount      int64     `json:"like_count"`
	CommentCount   int64     `json:"comment_count"`
	ShareCount     int64     `json:"share_count"`
	FavoriteCount  int64     `json:"favorite_count"`
	CreatedAt      time.Time `json:"created_at"`
	UpdatedAt      time.Time `json:"updated_at"`
}

// 用户画像
type UserProfile struct {
	ID                   int64     `json:"id"`
	UserID               int64     `json:"user_id"`
	Interests            string    `json:"interests"`
	BehaviorTags         string    `json:"behavior_tags"`
	ColdStartTags        string    `json:"cold_start_tags"`
	InitialRecommendDone int       `json:"initial_recommend_done"`
	ColdStartSource      string    `json:"cold_start_source"`
	UserType             string    `json:"user_type"`
	WatchHistory         string    `json:"watch_history"`
	DeviceInfo           string    `json:"device_info"`
	LocationInfo         string    `json:"location_info"`
	CreatedAt            time.Time `json:"created_at"`
	UpdatedAt            time.Time `json:"updated_at"`
}

// 视频行为记录
type VideoBehavior struct {
	ID            int64     `json:"id"`
	UserID        int64     `json:"user_id"`
	VideoID       int64     `json:"video_id"`
	BehaviorType  int       `json:"behavior_type"`
	WatchDuration int       `json:"watch_duration"`
	WatchProgress float64   `json:"watch_progress"`
	IsCompleted   int       `json:"is_completed"`
	SessionID     string    `json:"session_id"`
	Source        string    `json:"source"`
	CreatedAt     time.Time `json:"created_at"`
}

// 用户限流配置
type UserRateLimit struct {
	ID             int64      `json:"id"`
	UserID         int64      `json:"user_id"`
	RateLimitLevel float64    `json:"rate_limit_level"`
	Reason         string     `json:"reason"`
	OperatorID     int64      `json:"operator_id"`
	StartedAt      time.Time  `json:"started_at"`
	EndedAt        *time.Time `json:"ended_at"`
	IsActive       int        `json:"is_active"`
	CreatedAt      time.Time  `json:"created_at"`
	UpdatedAt      time.Time  `json:"updated_at"`
}

// 视频标签
type VideoTag struct {
	ID          int64     `json:"id"`
	TagName     string    `json:"tag_name"`
	TagCategory string    `json:"tag_category"`
	UsageCount  int       `json:"usage_count"`
	HotLevel    int       `json:"hot_level"`
	IsSystem    int       `json:"is_system"`
	CreatedAt   time.Time `json:"created_at"`
	UpdatedAt   time.Time `json:"updated_at"`
}

// 视频推荐分数
type VideoRecommendScore struct {
	ID               int64      `json:"id"`
	VideoID          int64      `json:"video_id"`
	UserID           int64      `json:"user_id"`
	BaseScore        float64    `json:"base_score"`
	QualityScore     float64    `json:"quality_score"`
	InteractionScore float64    `json:"interaction_score"`
	FreshnessScore   float64    `json:"freshness_score"`
	FinalScore       float64    `json:"final_score"`
	RankPosition     int        `json:"rank_position"`
	LastCalculatedAt *time.Time `json:"last_calculated_at"`
	CreatedAt        time.Time  `json:"created_at"`
	UpdatedAt        time.Time  `json:"updated_at"`
}

// 冷启动推荐
type ColdStartRecommend struct {
	ID         int64      `json:"id"`
	UserID     int64      `json:"user_id"`
	VideoID    int64      `json:"video_id"`
	Reason     string     `json:"reason"`
	Confidence float64    `json:"confidence"`
	IsShown    int        `json:"is_shown"`
	ShownAt    *time.Time `json:"shown_at"`
	CreatedAt  time.Time  `json:"created_at"`
}

// 用户相似度
type UserSimilarity struct {
	ID               int64      `json:"id"`
	UserIDA          int64      `json:"user_id_a"`
	UserIDB          int64      `json:"user_id_b"`
	SimilarityScore  float64    `json:"similarity_score"`
	CommonTags       string     `json:"common_tags"`
	CommonWatchCount int        `json:"common_watch_count"`
	LastCalculatedAt *time.Time `json:"last_calculated_at"`
	CreatedAt        time.Time  `json:"created_at"`
}

// 推荐视频响应
type RecommendVideoResponse struct {
	VideoID        int64   `json:"video_id"`
	Title          string  `json:"title"`
	Description    string  `json:"description"`
	Cover          string  `json:"cover"`
	VideoURL       string  `json:"video_url"`
	Duration       int64   `json:"duration"`
	ViewCount      int64   `json:"view_count"`
	LikeCount      int64   `json:"like_count"`
	CommentCount   int64   `json:"comment_count"`
	ShareCount     int64   `json:"share_count"`
	FavoriteCount  int64   `json:"favorite_count"`
	IsLiked        bool    `json:"is_liked"`
	IsCollected    bool    `json:"is_collected"`
	RecommendScore float64 `json:"recommend_score"`
	Tags           string  `json:"tags"`
	Format         string  `json:"format"`
	Author         Author  `json:"author"`
}

// 作者信息
type Author struct {
	UserID     int64  `json:"user_id"`
	Username   string `json:"username"`
	Nickname   string `json:"nickname"`
	Avatar     string `json:"avatar"`
	IsFollowed bool   `json:"is_followed"`
}

// 推荐请求
type RecommendRequest struct {
	UserID   int64  `json:"user_id" form:"user_id"`
	Page     int    `json:"page" form:"page"`
	PageSize int    `json:"page_size" form:"page_size"`
	Refresh  bool   `json:"refresh" form:"refresh"`
	Source   string `json:"source" form:"source"`
}

// 标签列表响应
type TagsResponse struct {
	Code    int      `json:"code"`
	Message string   `json:"message"`
	Data    TagsData `json:"data"`
}

type TagsData struct {
	Tags []string `json:"tags"`
}

// 推荐响应
type RecommendResponse struct {
	Code    int                   `json:"code"`
	Message string                `json:"message"`
	Data    RecommendResponseData `json:"data"`
}

type RecommendResponseData struct {
	Videos  []RecommendVideoResponse `json:"videos"`
	Total   int64                    `json:"total"`
	Page    int                      `json:"page"`
	HasMore bool                     `json:"has_more"`
}

// 行为记录请求
type BehaviorRequest struct {
	UserID        int64   `json:"user_id"`
	VideoID       int64   `json:"video_id"`
	BehaviorType  int     `json:"behavior_type"`
	WatchDuration int     `json:"watch_duration"`
	WatchProgress float64 `json:"watch_progress"`
	IsCompleted   int     `json:"is_completed"` // 0-未看完，1-已看完
	SessionID     string  `json:"session_id"`
	Source        string  `json:"source"`
	DeviceInfo    string  `json:"device_info"`
	LocationInfo  string  `json:"location_info"`
}

// 行为记录响应
type BehaviorResponse struct {
	Code    int    `json:"code"`
	Message string `json:"message"`
}

// 冷启动请求
type ColdStartRequest struct {
	UserID   int64  `json:"user_id"`
	UserType string `json:"user_type"`
	Gender   int    `json:"gender"`
	Age      int    `json:"age"`
	Location string `json:"location"`
}

// 视频上传请求
type VideoUploadRequest struct {
	UserID      int64    `json:"user_id"`
	Title       string   `json:"title"`
	Description string   `json:"description"`
	Tags        []string `json:"tags"`
	Privacy     int      `json:"privacy"`
	Cover       string   `json:"cover"`
	VideoURL    string   `json:"video_url"`
	Duration    int64    `json:"duration"`
	Size        int64    `json:"size"`
	Width       int      `json:"width"`
	Height      int      `json:"height"`
	FPS         int      `json:"fps"`
	Bitrate     int64    `json:"bitrate"`
	Format      string   `json:"format"`
}

// 视频上传响应
type VideoUploadResponse struct {
	Code        int    `json:"code"`
	Message     string `json:"message"`
	VideoID     int64  `json:"video_id"`
	AuditStatus int    `json:"audit_status"`
}

// 用户类型与标签映射
var UserTypeTagMapping = map[string][]string{
	"fashion":   {"时尚", "穿搭", "美妆", "护肤", "发型"},
	"tech":      {"数码", "科技", "游戏", "手机", "电脑"},
	"foodie":    {"美食", "烹饪", "食谱", "烘焙", "小吃"},
	"sports":    {"健身", "运动", "户外", "跑步", "篮球"},
	"parenting": {"育儿", "母婴", "萌娃", "早教", "辅食"},
	"general":   {"生活", "日常", "搞笑", "音乐", "舞蹈"},
}

// 行为类型常量
const (
	BehaviorWatch    = 1
	BehaviorLike     = 2
	BehaviorCollect  = 3
	BehaviorShare    = 4
	BehaviorComment  = 5
	BehaviorComplete = 6
)

// 点赞操作响应
type LikeResponse struct {
	Code      int    `json:"code"`
	Message   string `json:"message"`
	IsLiked   bool   `json:"is_liked"`
	LikeCount int64  `json:"like_count"`
}

// 收藏操作响应
type CollectResponse struct {
	Code         int    `json:"code"`
	Message      string `json:"message"`
	IsCollected  bool   `json:"is_collected"`
	CollectCount int64  `json:"collect_count"`
}

// 分享操作响应
type ShareResponse struct {
	Code      int    `json:"code"`
	Message   string `json:"message"`
	ShareCount int64 `json:"share_count"`
}

// 分享请求（保存分享记录）
type SaveShareRequest struct {
	UserID       int64  `json:"user_id" binding:"required"`
	VideoID      int64  `json:"video_id" binding:"required"`
	ShareType    int    `json:"share_type" binding:"required"` // 1-分享给好友，2-生成分享链接，3-分享到其他平台
	FriendUserID int64  `json:"friend_user_id"`
	Message      string `json:"message"`
	Platform     string `json:"platform"`
}

// 分享记录响应
type ShareRecordResponse struct {
	Code      int    `json:"code"`
	Message   string `json:"message"`
	Data      ShareRecord `json:"data"`
}

// 分享记录
type ShareRecord struct {
	ID           int64  `json:"id"`
	UserID       int64  `json:"user_id"`
	VideoID      int64  `json:"video_id"`
	ShareType    int    `json:"share_type"`
	FriendUserID int64  `json:"friend_user_id"`
	Message      string `json:"message"`
	Platform     string `json:"platform"`
	ShareURL     string `json:"share_url"`
	ShareCode    string `json:"share_code"`
	CreatedAt    string `json:"created_at"`
}

// 分享链接响应
type ShareLinkResponse struct {
	Code       int    `json:"code"`
	Message    string `json:"message"`
	ShareURL   string `json:"share_url"`
	ShareCode  string `json:"share_code"`
}

// 评论请求
type CommentRequest struct {
	UserID        int64  `json:"user_id"`
	Content       string `json:"content"`
	ParentID      int64  `json:"parent_id"`
	ReplyToUserID int64  `json:"reply_to_user_id"`
}

// 评论响应
type CommentResponse struct {
	Code         int    `json:"code"`
	Message      string `json:"message"`
	CommentID    int64  `json:"comment_id"`
	LikeCount    int64  `json:"like_count"`
	ReplyCount   int64  `json:"reply_count"`
	CommentCount int64  `json:"comment_count"`
}

// 评论列表响应
type CommentListResponse struct {
	Code    int                  `json:"code"`
	Message string                `json:"message"`
	Data    CommentListData       `json:"data"`
}

// 评论列表数据
type CommentListData struct {
	Comments []CommentDTO        `json:"comments"`
	Total    int64               `json:"total"`
	Page     int                 `json:"page"`
	PageSize int                 `json:"page_size"`
	HasMore  bool                `json:"has_more"`
}

// 评论DTO
type CommentDTO struct {
	CommentID     int64         `json:"comment_id"`
	VideoID       int64         `json:"video_id"`
	UserID        int64         `json:"user_id"`
	Content       string        `json:"content"`
	ParentID      int64         `json:"parent_id"`
	ReplyToUserID *int64        `json:"reply_to_user_id"`
	LikeCount     int64         `json:"like_count"`
	ReplyCount    int64         `json:"reply_count"`
	Status        int           `json:"status"`
	CreatedAt     string        `json:"created_at"`
	UpdatedAt     string        `json:"updated_at"`
	Username      string        `json:"username"`
	Nickname      string        `json:"nickname"`
	Avatar        string   `json:"avatar"`
	Location      *string  `json:"location"`
	IsLiked       bool     `json:"is_liked"`
	Replies       []CommentDTO `json:"replies"`
}

// 审核状态常量
const (
	AuditStatusPending  = 0 // 待审核
	AuditStatusInReview = 1 // 审核中
	AuditStatusApproved = 2 // 通过
	AuditStatusRejected = 3 // 拒绝
)

// 限流等级常量
const (
	RateLimitNormal  = 1.0
	RateLimitLight   = 0.8
	RateLimitMedium  = 0.5
	RateLimitHeavy   = 0.2
	RateLimitBlocked = 0.0
)

// 推荐类型常量
const (
	RecommendTypeColdStart   = "cold_start"
	RecommendTypePersonalize = "personalize"
	RecommendTypeHot         = "hot"
	RecommendTypeFollow      = "follow"
)

// 来源类型常量
const (
	SourceRecommend = "recommend"
	SourceFollow    = "follow"
	SourceSearch    = "search"
	SourceHot       = "hot"
	SourceLocal     = "local"
)

// 观看历史请求
type WatchHistoryRequest struct {
	UserID   int64 `json:"user_id" form:"user_id"`
	Page     int   `json:"page" form:"page"`
	PageSize int   `json:"page_size" form:"page_size"`
}

// 观看历史响应
type WatchHistoryResponse struct {
	Code    int                  `json:"code"`
	Message string                `json:"message"`
	Data    WatchHistoryData      `json:"data"`
}

// 观看历史数据
type WatchHistoryData struct {
	Videos  []RecommendVideoResponse `json:"videos"`
	Total   int64                    `json:"total"`
	Page    int                      `json:"page"`
	HasMore bool                     `json:"has_more"`
}

// 观看历史记录项
type WatchHistoryItem struct {
	VideoID       int64     `json:"video_id"`
	LastWatchTime time.Time `json:"last_watch_time"`
	WatchDuration int       `json:"watch_duration"`
	IsCompleted   int       `json:"is_completed"`
}

// 搜索请求
type SearchRequest struct {
	Keyword  string `json:"keyword" form:"keyword"`
	Page     int    `json:"page" form:"page"`
	PageSize int    `json:"page_size" form:"page_size"`
}

// 搜索响应
type SearchResponse struct {
	Code    int         `json:"code"`
	Message string      `json:"message"`
	Data    SearchData  `json:"data"`
}

// 搜索数据
type SearchData struct {
	List     []SearchVideoResponse `json:"list"`
	Total    int64                 `json:"total"`
	Page     int                   `json:"page"`
	PageSize int                   `json:"page_size"`
	HasMore  bool                  `json:"has_more"`
}

// 搜索视频项
type SearchVideoResponse struct {
	ID           int64     `json:"id"`
	Title        string    `json:"title"`
	Description  string    `json:"description"`
	Cover        string    `json:"cover"`
	VideoURL     string    `json:"video_url"`
	UserID       int64     `json:"user_id"`
	UserName     string    `json:"user_name"`
	UserAvatar   string    `json:"user_avatar"`
	ViewCount    int64     `json:"view_count"`
	LikeCount    int64     `json:"like_count"`
	CommentCount int64     `json:"comment_count"`
	ShareCount   int64     `json:"share_count"`
	Duration     int64     `json:"duration"`
	Tags         []string  `json:"tags"`
	CreatedAt    time.Time `json:"created_at"`
}

// 热门搜索响应
type HotSearchResponse struct {
	Code    int          `json:"code"`
	Message string       `json:"message"`
	Data    HotSearchData `json:"data"`
}

// 热门搜索数据
type HotSearchData struct {
	Keywords []string `json:"keywords"`
}

// 搜索历史请求（用于记录搜索行为）
type SearchHistoryRequest struct {
	UserID   int64  `json:"user_id" form:"user_id"`
	Keyword  string `json:"keyword" form:"keyword"`
}
