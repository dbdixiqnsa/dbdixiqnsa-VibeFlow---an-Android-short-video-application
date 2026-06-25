package handler

import (
	"net/http"
	"strconv"
	"strings"
	"time"

	"github.com/tiktok/recommend-service/internal/model"
	"github.com/tiktok/recommend-service/internal/service"

	"github.com/gin-gonic/gin"
	"go.uber.org/zap"
)

type RecommendHandler struct {
	service *service.RecommendService
	logger  *zap.Logger
}

func NewRecommendHandler(svc *service.RecommendService, logger *zap.Logger) *RecommendHandler {
	return &RecommendHandler{
		service: svc,
		logger:  logger,
	}
}

// GetRecommendVideos 获取推荐视频列表
// @Summary 获取推荐视频列表
// @Description 根据用户ID和分页参数获取个性化推荐视频列表
// @Tags 推荐
// @Accept json
// @Produce json
// @Param user_id query int64 false "用户ID"
// @Param page query int false "页码，默认1"
// @Param page_size query int false "每页数量，默认10"
// @Param refresh query bool false "是否刷新推荐"
// @Success 200 {object} model.RecommendResponse
// @Router /api/v1/recommend/feed [get]
func (h *RecommendHandler) GetRecommendVideos(c *gin.Context) {
	var req model.RecommendRequest
	if err := c.ShouldBindQuery(&req); err != nil {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "参数错误",
		})
		return
	}

	resp, err := h.service.GetRecommendVideos(&req)
	if err != nil {
		h.logger.Error("获取推荐视频失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "获取推荐视频失败",
		})
		return
	}

	c.JSON(http.StatusOK, resp)
}

// RecordWatchBehavior 记录观看行为
// @Summary 记录观看行为
// @Description 记录用户观看视频的行为，用于推荐算法
// @Tags 行为
// @Accept json
// @Produce json
// @Param request body model.BehaviorRequest true "行为记录请求"
// @Success 200 {object} model.BehaviorResponse
// @Router /api/v1/behavior/watch [post]
func (h *RecommendHandler) RecordWatchBehavior(c *gin.Context) {
	var req model.BehaviorRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "参数错误",
		})
		return
	}

	req.BehaviorType = model.BehaviorWatch
	// 只有当请求头或Context中有source时才覆盖，保持客户端传递的source值
	if ctxSource := c.GetString("source"); ctxSource != "" {
		req.Source = ctxSource
	}

	err := h.service.RecordBehavior(&req)
	if err != nil {
		h.logger.Error("记录观看行为失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "记录失败",
		})
		return
	}

	c.JSON(http.StatusOK, model.BehaviorResponse{
		Code:    200,
		Message: "success",
	})
}

// RecordLikeBehavior 记录点赞行为
// @Summary 记录点赞行为
// @Description 记录用户点赞视频的行为
// @Tags 行为
// @Accept json
// @Produce json
// @Param request body model.BehaviorRequest true "行为记录请求"
// @Success 200 {object} model.BehaviorResponse
// @Router /api/v1/behavior/like [post]
func (h *RecommendHandler) RecordLikeBehavior(c *gin.Context) {
	var req model.BehaviorRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "参数错误",
		})
		return
	}

	req.BehaviorType = model.BehaviorLike

	err := h.service.RecordBehavior(&req)
	if err != nil {
		h.logger.Error("记录点赞行为失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "记录失败",
		})
		return
	}

	c.JSON(http.StatusOK, model.BehaviorResponse{
		Code:    200,
		Message: "success",
	})
}

// RecordCollectBehavior 记录收藏行为
// @Summary 记录收藏行为
// @Description 记录用户收藏视频的行为
// @Tags 行为
// @Accept json
// @Produce json
// @Param request body model.BehaviorRequest true "行为记录请求"
// @Success 200 {object} model.BehaviorResponse
// @Router /api/v1/behavior/collect [post]
func (h *RecommendHandler) RecordCollectBehavior(c *gin.Context) {
	var req model.BehaviorRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "参数错误",
		})
		return
	}

	req.BehaviorType = model.BehaviorCollect

	err := h.service.RecordBehavior(&req)
	if err != nil {
		h.logger.Error("记录收藏行为失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "记录失败",
		})
		return
	}

	c.JSON(http.StatusOK, model.BehaviorResponse{
		Code:    200,
		Message: "success",
	})
}

// RecordShareBehavior 记录分享行为
// @Summary 记录分享行为
// @Description 记录用户分享视频的行为
// @Tags 行为
// @Accept json
// @Produce json
// @Param request body model.BehaviorRequest true "行为记录请求"
// @Success 200 {object} model.BehaviorResponse
// @Router /api/v1/behavior/share [post]
func (h *RecommendHandler) RecordShareBehavior(c *gin.Context) {
	var req model.BehaviorRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "参数错误",
		})
		return
	}

	req.BehaviorType = model.BehaviorShare

	err := h.service.RecordBehavior(&req)
	if err != nil {
		h.logger.Error("记录分享行为失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "记录失败",
		})
		return
	}

	c.JSON(http.StatusOK, model.BehaviorResponse{
		Code:    200,
		Message: "success",
	})
}

// RecordCommentBehavior 记录评论行为
// @Summary 记录评论行为
// @Description 记录用户评论视频的行为
// @Tags 行为
// @Accept json
// @Produce json
// @Param request body model.BehaviorRequest true "行为记录请求"
// @Success 200 {object} model.BehaviorResponse
// @Router /api/v1/behavior/comment [post]
func (h *RecommendHandler) RecordCommentBehavior(c *gin.Context) {
	var req model.BehaviorRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "参数错误",
		})
		return
	}

	req.BehaviorType = model.BehaviorComment

	err := h.service.RecordBehavior(&req)
	if err != nil {
		h.logger.Error("记录评论行为失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "记录失败",
		})
		return
	}

	c.JSON(http.StatusOK, model.BehaviorResponse{
		Code:    200,
		Message: "success",
	})
}

// GetHotVideos 获取热门视频
// @Summary 获取热门视频
// @Description 获取平台热门视频列表
// @Tags 推荐
// @Accept json
// @Produce json
// @Param page query int false "页码"
// @Param page_size query int false "每页数量"
// @Success 200 {object} model.RecommendResponse
// @Router /api/v1/recommend/hot [get]
func (h *RecommendHandler) GetHotVideos(c *gin.Context) {
	page := c.DefaultQuery("page", "1")
	pageSize := c.DefaultQuery("page_size", "10")

	var pageNum, _ = strconv.Atoi(page)
	var pageSizeNum, _ = strconv.Atoi(pageSize)

	if pageNum < 1 {
		pageNum = 1
	}
	if pageSizeNum < 1 || pageSizeNum > 50 {
		pageSizeNum = 10
	}

	resp, err := h.service.GetHotVideos(pageNum, pageSizeNum)
	if err != nil {
		h.logger.Error("获取热门视频失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "获取热门视频失败",
		})
		return
	}

	c.JSON(http.StatusOK, resp)
}

// GetFollowingVideos 获取关注用户的视频
// @Summary 获取关注用户的视频
// @Description 获取当前用户关注用户发布的视频列表
// @Tags 推荐
// @Accept json
// @Produce json
// @Param user_id query int64 true "用户ID"
// @Param page query int false "页码"
// @Param page_size query int false "每页数量"
// @Success 200 {object} model.RecommendResponse
// @Router /api/v1/recommend/following [get]
func (h *RecommendHandler) GetFollowingVideos(c *gin.Context) {
	userIDStr := c.Query("user_id")
	userID, err := strconv.ParseInt(userIDStr, 10, 64)
	if err != nil || userID == 0 {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "无效的用户ID",
		})
		return
	}

	page := c.DefaultQuery("page", "1")
	pageSize := c.DefaultQuery("page_size", "10")

	var pageNum, _ = strconv.Atoi(page)
	var pageSizeNum, _ = strconv.Atoi(pageSize)

	if pageNum < 1 {
		pageNum = 1
	}
	if pageSizeNum < 1 || pageSizeNum > 50 {
		pageSizeNum = 10
	}

	resp, err := h.service.GetFollowingVideos(userID, pageNum, pageSizeNum)
	if err != nil {
		h.logger.Error("获取关注用户视频失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "获取关注用户视频失败",
		})
		return
	}

	// 处理特定的业务逻辑错误码
	if resp.Code == 201 {
		c.JSON(http.StatusOK, gin.H{
			"code":    201,
			"message": "暂无关注",
		})
		return
	}
	if resp.Code == 202 {
		c.JSON(http.StatusOK, gin.H{
			"code":    202,
			"message": "暂无关注用户的视频",
		})
		return
	}

	c.JSON(http.StatusOK, resp)
}

// GetVideosByTags 根据标签获取视频
// @Summary 根据标签获取视频
// @Description 根据指定标签获取相关视频
// @Tags 推荐
// @Accept json
// @Produce json
// @Param tags query string true "标签，逗号分隔"
// @Param user_id query int64 false "用户ID"
// @Param page query int false "页码"
// @Param page_size query int false "每页数量"
// @Success 200 {object} model.RecommendResponse
// @Router /api/v1/recommend/tags [get]
func (h *RecommendHandler) GetVideosByTags(c *gin.Context) {
	tagsStr := c.Query("tags")
	if tagsStr == "" {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "标签不能为空",
		})
		return
	}

	var userID int64
	c.ShouldBindQuery(&userID)

	page := c.DefaultQuery("page", "1")
	pageSize := c.DefaultQuery("page_size", "10")

	var pageNum, _ = strconv.Atoi(page)
	var pageSizeNum, _ = strconv.Atoi(pageSize)

	if pageNum < 1 {
		pageNum = 1
	}
	if pageSizeNum < 1 || pageSizeNum > 50 {
		pageSizeNum = 10
	}

	tags := strings.Split(tagsStr, ",")

	resp, err := h.service.GetVideosByTags(tags, userID, pageNum, pageSizeNum)
	if err != nil {
		h.logger.Error("获取标签视频失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "获取视频失败",
		})
		return
	}

	c.JSON(http.StatusOK, resp)
}

// GetAllTags 获取所有系统标签
// @Summary 获取所有标签
// @Description 获取系统中所有可用的视频标签
// @Tags 标签
// @Accept json
// @Produce json
// @Success 200 {object} model.TagsResponse
// @Router /api/v1/tags [get]
func (h *RecommendHandler) GetAllTags(c *gin.Context) {
	resp, err := h.service.GetAllTags()
	if err != nil {
		h.logger.Error("获取标签列表失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "获取标签列表失败",
		})
		return
	}

	c.JSON(http.StatusOK, resp)
}

// ColdStartInit 冷启动初始化推荐
// @Summary 冷启动初始化推荐
// @Description 新用户注册时的初始推荐
// @Tags 推荐
// @Accept json
// @Produce json
// @Param request body model.ColdStartRequest true "冷启动请求"
// @Success 200 {object} model.RecommendResponse
// @Router /api/v1/coldstart/init [post]
func (h *RecommendHandler) ColdStartInit(c *gin.Context) {
	var req model.ColdStartRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "参数错误",
		})
		return
	}

	resp, err := h.service.RecommendByColdStart(&req)
	if err != nil {
		h.logger.Error("冷启动推荐失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "冷启动推荐失败",
		})
		return
	}

	c.JSON(http.StatusOK, resp)
}

// Health 健康检查
func (h *RecommendHandler) Health(c *gin.Context) {
	c.JSON(http.StatusOK, gin.H{
		"status":    "ok",
		"service":   "recommend-service",
		"timestamp": time.Now().Unix(),
	})
}

// LikeVideo 点赞/取消点赞视频
// @Summary 点赞/取消点赞视频
// @Description 用户点赞或取消点赞视频
// @Tags 视频
// @Accept json
// @Produce json
// @Param videoId path int64 true "视频ID"
// @Param user_id query int64 false "用户ID"
// @Success 200 {object} model.LikeResponse
// @Router /api/v1/videos/{videoId}/like [post]
func (h *RecommendHandler) LikeVideo(c *gin.Context) {
	videoIDStr := c.Param("videoId")
	videoID, err := strconv.ParseInt(videoIDStr, 10, 64)
	if err != nil {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "无效的视频ID",
		})
		return
	}

	userIDStr := c.Query("user_id")
	userID, err := strconv.ParseInt(userIDStr, 10, 64)
	if err != nil {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "无效的用户ID",
		})
		return
	}

	resp, err := h.service.LikeVideo(userID, videoID)
	if err != nil {
		h.logger.Error("点赞操作失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "点赞失败",
		})
		return
	}

	c.JSON(http.StatusOK, resp)
}

// CollectVideo 收藏/取消收藏视频
// @Summary 收藏/取消收藏视频
// @Description 用户收藏或取消收藏视频
// @Tags 视频
// @Accept json
// @Produce json
// @Param videoId path int64 true "视频ID"
// @Param user_id query int64 false "用户ID"
// @Success 200 {object} model.CollectResponse
// @Router /api/v1/videos/{videoId}/collect [post]
func (h *RecommendHandler) CollectVideo(c *gin.Context) {
	videoIDStr := c.Param("videoId")
	videoID, err := strconv.ParseInt(videoIDStr, 10, 64)
	if err != nil {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "无效的视频ID",
		})
		return
	}

	userIDStr := c.Query("user_id")
	userID, err := strconv.ParseInt(userIDStr, 10, 64)
	if err != nil {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "无效的用户ID",
		})
		return
	}

	resp, err := h.service.CollectVideo(userID, videoID)
	if err != nil {
		h.logger.Error("收藏操作失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "收藏失败",
		})
		return
	}

	c.JSON(http.StatusOK, resp)
}

// ShareVideo 分享视频
// @Summary 分享视频
// @Description 增加视频分享次数
// @Tags 视频
// @Accept json
// @Produce json
// @Param videoId path int64 true "视频ID"
// @Param user_id query int64 false "用户ID"
// @Success 200 {object} model.ShareResponse
// @Router /api/v1/videos/{videoId}/share [post]
func (h *RecommendHandler) ShareVideo(c *gin.Context) {
	videoIDStr := c.Param("videoId")
	videoID, err := strconv.ParseInt(videoIDStr, 10, 64)
	if err != nil {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "无效的视频ID",
		})
		return
	}

	userIDStr := c.Query("user_id")
	userID, err := strconv.ParseInt(userIDStr, 10, 64)
	if err != nil {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "无效的用户ID",
		})
		return
	}

	resp, err := h.service.ShareVideo(userID, videoID)
	if err != nil {
		h.logger.Error("分享操作失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "分享失败",
		})
		return
	}

	c.JSON(http.StatusOK, resp)
}

// SaveShare 保存分享记录
// @Summary 保存分享记录
// @Description 保存分享记录到数据库
// @Tags 分享
// @Accept json
// @Produce json
// @Param request body model.SaveShareRequest true "分享请求"
// @Success 200 {object} model.ShareResponse
// @Router /api/v1/shares [post]
func (h *RecommendHandler) SaveShare(c *gin.Context) {
	var req model.SaveShareRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "无效的请求参数: " + err.Error(),
		})
		return
	}

	resp, err := h.service.SaveShare(&req)
	if err != nil {
		h.logger.Error("保存分享记录失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "保存分享记录失败",
		})
		return
	}

	c.JSON(http.StatusOK, resp)
}

// GetShareByCode 通过分享码获取分享记录
// @Summary 通过分享码获取分享记录
// @Description 通过分享码获取分享记录和视频信息
// @Tags 分享
// @Accept json
// @Produce json
// @Param shareCode path string true "分享码"
// @Success 200 {object} model.ShareRecordResponse
// @Router /api/v1/shares/video/{shareCode} [get]
func (h *RecommendHandler) GetShareByCode(c *gin.Context) {
	shareCode := c.Param("shareCode")
	if shareCode == "" {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "分享码不能为空",
		})
		return
	}

	share, err := h.service.GetShareByCode(shareCode)
	if err != nil {
		h.logger.Error("获取分享记录失败", zap.Error(err))
		c.JSON(http.StatusNotFound, gin.H{
			"code":    404,
			"message": "分享记录不存在",
		})
		return
	}

	c.JSON(http.StatusOK, model.ShareRecordResponse{
		Code:    200,
		Message: "success",
		Data:    *share,
	})
}

// GetComments 获取视频评论列表
// @Summary 获取视频评论列表
// @Description 获取指定视频的评论列表
// @Tags 评论
// @Accept json
// @Produce json
// @Param videoId path int64 true "视频ID"
// @Param page query int false "页码，默认1"
// @Param page_size query int false "每页数量，默认10"
// @Param user_id query int64 false "用户ID"
// @Success 200 {object} model.CommentListResponse
// @Router /api/v1/videos/{videoId}/comments [get]
func (h *RecommendHandler) GetComments(c *gin.Context) {
	videoIDStr := c.Param("videoId")
	videoID, err := strconv.ParseInt(videoIDStr, 10, 64)
	if err != nil {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "无效的视频ID",
		})
		return
	}

	page, _ := strconv.Atoi(c.DefaultQuery("page", "1"))
	pageSize, _ := strconv.Atoi(c.DefaultQuery("page_size", "10"))
	if page < 1 {
		page = 1
	}
	if pageSize < 1 || pageSize > 50 {
		pageSize = 10
	}

	userIDStr := c.Query("user_id")
	userID, _ := strconv.ParseInt(userIDStr, 10, 64)

	resp, err := h.service.GetCommentList(videoID, page, pageSize, userID)
	if err != nil {
		h.logger.Error("获取评论列表失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "获取评论失败",
		})
		return
	}

	c.JSON(http.StatusOK, resp)
}

// AddComment 添加评论
// @Summary 添加评论
// @Description 用户对视频添加评论或回复
// @Tags 评论
// @Accept json
// @Produce json
// @Param videoId path int64 true "视频ID"
// @Param request body model.CommentRequest true "评论请求"
// @Success 200 {object} model.CommentResponse
// @Router /api/v1/videos/{videoId}/comments [post]
func (h *RecommendHandler) AddComment(c *gin.Context) {
	videoIDStr := c.Param("videoId")
	videoID, err := strconv.ParseInt(videoIDStr, 10, 64)
	if err != nil {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "无效的视频ID",
		})
		return
	}

	var req model.CommentRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		h.logger.Info("评论请求参数绑定失败", zap.Error(err), zap.String("videoID", videoIDStr))
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "参数错误",
		})
		return
	}

	h.logger.Info("收到评论请求", zap.Int64("videoID", videoID), zap.Int64("userID", req.UserID), zap.String("content", req.Content), zap.Int64("parentID", req.ParentID))

	if req.Content == "" {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "评论内容不能为空",
		})
		return
	}

	// 如果没有提供user_id，尝试从查询参数获取
	userID := req.UserID
	if userID == 0 {
		userIDStr := c.Query("user_id")
		if userIDStr != "" {
			userID, _ = strconv.ParseInt(userIDStr, 10, 64)
		}
	}

	// 如果仍然没有用户ID，返回错误
	if userID == 0 {
		h.logger.Warn("评论请求缺少userID", zap.Int64("videoID", videoID))
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "用户ID不能为空",
		})
		return
	}

	resp, err := h.service.AddComment(videoID, userID, req.Content, req.ParentID, req.ReplyToUserID)
	if err != nil {
		h.logger.Error("添加评论失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "评论失败",
		})
		return
	}

	h.logger.Info("评论添加成功", zap.Int64("commentID", resp.CommentID))
	c.JSON(http.StatusOK, resp)
}

// GetWatchHistory 获取用户观看历史
// @Summary 获取用户观看历史
// @Description 获取当前用户的观看历史记录
// @Tags 观看历史
// @Accept json
// @Produce json
// @Param user_id query int64 true "用户ID"
// @Param page query int false "页码，默认1"
// @Param page_size query int false "每页数量，默认15"
// @Success 200 {object} model.WatchHistoryResponse
// @Router /api/v1/watch/history [get]
func (h *RecommendHandler) GetWatchHistory(c *gin.Context) {
	userIDStr := c.Query("user_id")
	userID, err := strconv.ParseInt(userIDStr, 10, 64)
	if err != nil || userID == 0 {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "无效的用户ID",
		})
		return
	}

	page, _ := strconv.Atoi(c.DefaultQuery("page", "1"))
	pageSize, _ := strconv.Atoi(c.DefaultQuery("page_size", "15"))
	if page < 1 {
		page = 1
	}
	if pageSize < 1 || pageSize > 30 {
		pageSize = 15
	}

	resp, err := h.service.GetWatchHistory(userID, page, pageSize)
	if err != nil {
		h.logger.Error("获取观看历史失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "获取观看历史失败",
		})
		return
	}

	c.JSON(http.StatusOK, resp)
}

// SearchVideos 搜索视频
// @Summary 搜索视频
// @Description 根据关键词搜索视频，模糊匹配标题、描述、标签
// @Tags search
// @Accept json
// @Produce json
// @Param keyword query string true "搜索关键词"
// @Param page query int false "页码"
// @Param page_size query int false "每页数量"
// @Success 200 {object} model.SearchResponse
// @Router /api/v1/search [get]
func (h *RecommendHandler) SearchVideos(c *gin.Context) {
	keyword := c.Query("keyword")
	if keyword == "" {
		c.JSON(http.StatusBadRequest, gin.H{
			"code":    400,
			"message": "搜索关键词不能为空",
		})
		return
	}

	page, _ := strconv.Atoi(c.DefaultQuery("page", "1"))
	pageSize, _ := strconv.Atoi(c.DefaultQuery("page_size", "20"))
	if page < 1 {
		page = 1
	}
	if pageSize < 1 || pageSize > 30 {
		pageSize = 20
	}

	// 获取用户ID（可选，用于检查点赞状态）
	var userID int64
	userIDStr := c.Query("user_id")
	if userIDStr != "" {
		userID, _ = strconv.ParseInt(userIDStr, 10, 64)
	}

	resp, err := h.service.SearchVideos(keyword, page, pageSize, userID)
	if err != nil {
		h.logger.Error("搜索视频失败", zap.Error(err), zap.String("keyword", keyword))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "搜索视频失败",
		})
		return
	}

	c.JSON(http.StatusOK, resp)
}

// GetHotSearches 获取热门搜索
// @Summary 获取热门搜索
// @Description 获取搜索量最高的关键词列表
// @Tags 搜索
// @Accept json
// @Produce json
// @Success 200 {object} model.HotSearchResponse
// @Router /api/v1/search/hot [get]
func (h *RecommendHandler) GetHotSearches(c *gin.Context) {
	resp, err := h.service.GetHotSearches()
	if err != nil {
		h.logger.Error("获取热门搜索失败", zap.Error(err))
		c.JSON(http.StatusInternalServerError, gin.H{
			"code":    500,
			"message": "获取热门搜索失败",
		})
		return
	}

	c.JSON(http.StatusOK, resp)
}
