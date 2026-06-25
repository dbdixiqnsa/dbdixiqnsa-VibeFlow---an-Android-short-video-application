package main

import (
	"context"
	"fmt"
	"log"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"time"

	"github.com/gin-gonic/gin"
	"github.com/nacos-group/nacos-sdk-go/clients"
	"github.com/nacos-group/nacos-sdk-go/clients/naming_client"
	"github.com/nacos-group/nacos-sdk-go/common/constant"
	"github.com/nacos-group/nacos-sdk-go/vo"
	"github.com/prometheus/client_golang/prometheus/promhttp"
	"github.com/tiktok/recommend-service/internal/config"
	"github.com/tiktok/recommend-service/internal/handler"
	"github.com/tiktok/recommend-service/internal/service"
	"go.uber.org/zap"
)

const serviceVersion = "v1.1.3"

// @title TikTok推荐服务API
// @version 1.0
// @description 基于XDeepFM算法的个性化推荐服务
// @contact.name TikTok团队
// @contact.email dev@tiktok.com
// @host localhost:8085
// @BasePath /api/v1
func main() {
	// 初始化日志
	logger, err := zap.NewProduction()
	if err != nil {
		log.Fatal("无法初始化日志", err)
	}
	defer logger.Sync()

	// 初始化配置
	cfg, err := config.Load()
	if err != nil {
		logger.Fatal("无法加载配置", zap.Error(err))
	}

	// 初始化Nacos客户端
	namingClient, err := initNacosClient(cfg)
	if err != nil {
		logger.Fatal("无法初始化Nacos客户端", zap.Error(err))
	}

	// 初始化服务
	recommendService, err := service.NewRecommendService(cfg, logger)
	if err != nil {
		logger.Fatal("无法初始化推荐服务", zap.Error(err))
	}

	// 初始化路由
	r := setupRouter(recommendService, logger)

	// 启动HTTP服务器
	srv := &http.Server{
		Addr:         fmt.Sprintf(":%d", cfg.Server.Port),
		Handler:      r,
		ReadTimeout:  time.Duration(cfg.Server.ReadTimeout) * time.Second,
		WriteTimeout: time.Duration(cfg.Server.WriteTimeout) * time.Second,
	}

	// 在goroutine中启动服务器
	go func() {
		logger.Info("启动推荐服务",
			zap.String("version", serviceVersion),
			zap.Int("port", cfg.Server.Port),
			zap.String("env", cfg.Server.Env))

		if err := srv.ListenAndServe(); err != nil && err != http.ErrServerClosed {
			logger.Fatal("启动服务器失败", zap.Error(err))
		}
	}()

	// 注册服务到Nacos
	err = registerServiceToNacos(namingClient, cfg)
	if err != nil {
		logger.Fatal("无法注册服务到Nacos", zap.Error(err))
	}
	logger.Info("服务已注册到Nacos")

	// 启动定时任务
	go startScheduledTasks(recommendService, logger)

	// 等待中断信号优雅关闭服务器
	quit := make(chan os.Signal, 1)
	signal.Notify(quit, syscall.SIGINT, syscall.SIGTERM)
	<-quit

	logger.Info("正在关闭服务器...")

	// 从Nacos注销服务
	err = deregisterServiceFromNacos(namingClient, cfg)
	if err != nil {
		logger.Error("无法从Nacos注销服务", zap.Error(err))
	} else {
		logger.Info("服务已从Nacos注销")
	}

	// 上下文用于通知服务器它有5秒的时间完成当前正在处理的请求
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	if err := srv.Shutdown(ctx); err != nil {
		logger.Fatal("服务器强制关闭", zap.Error(err))
	}

	logger.Info("服务器已关闭")
}

// setupRouter 设置路由
func setupRouter(recommendService *service.RecommendService, logger *zap.Logger) *gin.Engine {
	if os.Getenv("GIN_MODE") != "release" {
		gin.SetMode(gin.DebugMode)
	} else {
		gin.SetMode(gin.ReleaseMode)
	}

	r := gin.New()

	// 中间件
	r.Use(gin.Logger())
	r.Use(gin.Recovery())
	r.Use(corsMiddleware())

	// 健康检查 - 同时支持 GET 和 HEAD
	r.GET("/health", func(c *gin.Context) {
		c.JSON(200, gin.H{
			"status":    "ok",
			"service":   "recommend-service",
			"version":   serviceVersion,
			"timestamp": time.Now().Unix(),
		})
	})
	r.HEAD("/health", func(c *gin.Context) {
		c.Status(http.StatusOK)
	})

	// 调试接口 - 查看 ES 实际数据
	r.GET("/debug/es", func(c *gin.Context) {
		if recommendService == nil || recommendService.GetESRepo() == nil {
			c.JSON(200, gin.H{"error": "ES not available"})
			return
		}
		esRepo := recommendService.GetESRepo()

		// 获取文档总数
		count, err := esRepo.GetDocumentCount()
		if err != nil {
			c.JSON(200, gin.H{"count_error": err.Error()})
			return
		}

		// 获取所有文档（不设过滤条件）
		allDocs, _, err := esRepo.GetAllDocuments()
		if err != nil {
			c.JSON(200, gin.H{"count": count, "all_docs_error": err.Error()})
			return
		}

		c.JSON(200, gin.H{
			"count": count,
			"docs":  allDocs,
		})
	})

	// 指标监控
	r.GET("/metrics", gin.WrapH(promhttp.Handler()))

	// API路由
	api := r.Group("/api/v1")

	// 创建Handler
	recommendHandler := handler.NewRecommendHandler(recommendService, logger)

	// 推荐相关路由
	recommend := api.Group("/recommend")
	{
		recommend.GET("/feed", recommendHandler.GetRecommendVideos)
		recommend.GET("/hot", recommendHandler.GetHotVideos)
		recommend.GET("/following", recommendHandler.GetFollowingVideos)
		recommend.GET("/tags", recommendHandler.GetVideosByTags)
	}

	// 标签相关路由
	tags := api.Group("/tags")
	{
		tags.GET("", recommendHandler.GetAllTags)
	}

	// 行为记录相关路由
	behavior := api.Group("/behavior")
	{
		behavior.POST("/watch", recommendHandler.RecordWatchBehavior)
		behavior.POST("/like", recommendHandler.RecordLikeBehavior)
		behavior.POST("/collect", recommendHandler.RecordCollectBehavior)
		behavior.POST("/share", recommendHandler.RecordShareBehavior)
		behavior.POST("/comment", recommendHandler.RecordCommentBehavior)
	}

	// 视频相关路由（点赞、收藏）
	videos := api.Group("/videos")
	{
		videos.POST("/:videoId/like", recommendHandler.LikeVideo)
		videos.POST("/:videoId/collect", recommendHandler.CollectVideo)
		videos.POST("/:videoId/share", recommendHandler.ShareVideo)
		videos.GET("/:videoId/comments", recommendHandler.GetComments)
		videos.POST("/:videoId/comments", recommendHandler.AddComment)
	}

	// 分享相关路由
	shares := api.Group("/shares")
	{
		shares.POST("", recommendHandler.SaveShare)
		shares.GET("/video/:shareCode", recommendHandler.GetShareByCode)
	}

	// 冷启动相关路由
	coldstart := api.Group("/coldstart")
	{
		coldstart.POST("/init", recommendHandler.ColdStartInit)
	}

	// 观看历史相关路由
	watch := api.Group("/watch")
	{
		watch.GET("/history", recommendHandler.GetWatchHistory)
	}

	// 搜索相关路由
	search := api.Group("/search")
	{
		search.GET("", recommendHandler.SearchVideos)
		search.GET("/hot", recommendHandler.GetHotSearches)
	}

	return r
}

// corsMiddleware 跨域中间件
func corsMiddleware() gin.HandlerFunc {
	return func(c *gin.Context) {
		c.Header("Access-Control-Allow-Origin", "*")
		c.Header("Access-Control-Allow-Credentials", "true")
		c.Header("Access-Control-Allow-Headers", "Content-Type, Content-Length, Accept-Encoding, X-CSRF-Token, Authorization, accept, origin, Cache-Control, X-Requested-With")
		c.Header("Access-Control-Allow-Methods", "POST, OPTIONS, GET, PUT, DELETE")

		if c.Request.Method == "OPTIONS" {
			c.AbortWithStatus(204)
			return
		}

		c.Next()
	}
}

// startScheduledTasks 启动定时任务
func startScheduledTasks(recommendService *service.RecommendService, logger *zap.Logger) {
	// 创建定时任务服务并启动
	scheduledTaskSvc := service.NewScheduledTaskService(recommendService.GetRepo(), logger)
	scheduledTaskSvc.StartAllTasks()

	logger.Info("定时任务已启动")
}

// initNacosClient 初始化Nacos客户端
func initNacosClient(cfg *config.Config) (naming_client.INamingClient, error) {
	// 创建server配置，至少一个ServerConfig
	// 使用 ServerHost 而非 ServerAddr，避免端口重复
	serverConfigs := []constant.ServerConfig{
		{
			IpAddr: cfg.Nacos.ServerHost,
			Port:   8848,
		},
	}

	// 创建client配置
	clientConfig := constant.ClientConfig{
		NamespaceId:         cfg.Nacos.Namespace,
		TimeoutMs:           5000,
		NotLoadCacheAtStart: true,
		LogDir:              "/tmp/nacos/log",
		CacheDir:            "/tmp/nacos/cache",
		LogLevel:            "info",
	}

	// 创建服务发现客户端
	namingClient, err := clients.CreateNamingClient(map[string]interface{}{
		"serverConfigs": serverConfigs,
		"clientConfig":  clientConfig,
	})

	return namingClient, err
}

// registerServiceToNacos 注册服务到Nacos
func registerServiceToNacos(client naming_client.INamingClient, cfg *config.Config) error {
	// 获取本机IP地址
	ip := cfg.Nacos.IP
	if ip == "" {
		ip = "127.0.0.1" // 默认本地地址，在Docker环境中会被容器IP覆盖
	}

	// 注册服务实例
	_, err := client.RegisterInstance(vo.RegisterInstanceParam{
		Ip:          ip,
		Port:        uint64(cfg.Server.Port),
		ServiceName: cfg.Nacos.ServiceName,
		Weight:      cfg.Nacos.Weight,
		Enable:      true,
		Healthy:     true,
		Ephemeral:   true,
		ClusterName: cfg.Nacos.Cluster,
		GroupName:   cfg.Nacos.Group,
	})

	return err
}

// deregisterServiceFromNacos 从Nacos注销服务
func deregisterServiceFromNacos(client naming_client.INamingClient, cfg *config.Config) error {
	ip := cfg.Nacos.IP
	if ip == "" {
		ip = "127.0.0.1"
	}

	// 注销服务实例
	_, err := client.DeregisterInstance(vo.DeregisterInstanceParam{
		Ip:          ip,
		Port:        uint64(cfg.Server.Port),
		ServiceName: cfg.Nacos.ServiceName,
		Cluster:     cfg.Nacos.Cluster,
		GroupName:   cfg.Nacos.Group,
	})

	return err
}
