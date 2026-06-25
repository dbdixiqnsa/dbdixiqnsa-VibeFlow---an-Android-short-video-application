package com.tiktok.user.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.KotlinModule
import com.tiktok.common.exception.ResourceNotFoundException
import com.tiktok.user.document.VideoDocument
import com.tiktok.user.dto.*
import com.tiktok.user.entity.Comment
import com.tiktok.user.entity.Video
import com.tiktok.user.entity.VideoAudit
import com.tiktok.user.entity.VideoWatch
import com.tiktok.user.repository.CommentRepository
import com.tiktok.user.repository.VideoAuditRepository
import com.tiktok.user.repository.VideoRepository
import com.tiktok.user.repository.VideoWatchRepository
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Sort
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import java.util.UUID

/**
 * 视频服务实现类
 */
@Service
open class VideoServiceImpl : IVideoService {

    private val logger = LoggerFactory.getLogger(VideoServiceImpl::class.java)

    @Autowired
    private lateinit var videoRepository: VideoRepository

    @Autowired
    private lateinit var videoAuditRepository: VideoAuditRepository

    @Autowired
    private lateinit var userRepository: com.tiktok.user.repository.UserRepository

    @Autowired
    private lateinit var likeRepository: com.tiktok.user.repository.LikeRepository

    @Autowired
    private lateinit var favoriteRepository: com.tiktok.user.repository.FavoriteRepository

    @Autowired
    private lateinit var videoBehaviorRepository: com.tiktok.user.repository.VideoBehaviorRepository

    @Autowired
    private lateinit var ossService: OssService

    @Autowired
    private lateinit var userService: IUserService

    @Autowired
    private lateinit var videoTagRepository: com.tiktok.user.repository.VideoTagRepository

    @Autowired
    private lateinit var redisTemplate: StringRedisTemplate

    @Autowired
    private lateinit var videoWatchRepository: com.tiktok.user.repository.VideoWatchRepository

    @Autowired
    private lateinit var commentRepository: CommentRepository

    @Autowired
    private lateinit var commentLikeRepository: com.tiktok.user.repository.LikeRepository

    @Autowired(required = false)
    private var elasticsearchService: ElasticsearchService? = null

    private val objectMapper = ObjectMapper().registerModule(KotlinModule())
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

    // Redis key 前缀
    companion object {
        private const val UPLOAD_SESSION_PREFIX = "video:upload:session:"
        private const val UPLOAD_HASH_PREFIX = "video:upload:hash:"
        private const val UPLOAD_SESSION_EXPIRE = 86400 * 1L // 1天过期
    }

    /**
     * 保存上传会话到Redis
     */
    private fun saveSessionToRedis(session: ChunkUploadSession) {
        try {
            val key = UPLOAD_SESSION_PREFIX + session.uploadId
            val json = objectMapper.writeValueAsString(session)
            redisTemplate.opsForValue().set(key, json, UPLOAD_SESSION_EXPIRE, TimeUnit.SECONDS)
            logger.debug("Saved session to Redis: ${session.uploadId}")
        } catch (e: Exception) {
            logger.error("Failed to save session to Redis", e)
        }
    }

    /**
     * 从Redis获取上传会话
     */
    private fun getSessionFromRedis(uploadId: String): ChunkUploadSession? {
        try {
            val key = UPLOAD_SESSION_PREFIX + uploadId
            val json = redisTemplate.opsForValue().get(key) ?: return null
            return objectMapper.readValue(json, ChunkUploadSession::class.java)
        } catch (e: Exception) {
            logger.error("Failed to get session from Redis", e)
            return null
        }
    }

    /**
     * 更新上传会话到Redis
     */
    private fun updateSessionInRedis(session: ChunkUploadSession) {
        saveSessionToRedis(session)
    }

    /**
     * 从Redis删除上传会话
     */
    private fun deleteSessionFromRedis(uploadId: String, fileHash: String?) {
        try {
            val key = UPLOAD_SESSION_PREFIX + uploadId
            redisTemplate.delete(key)
            
            // 删除哈希映射
            if (fileHash != null) {
                val hashKey = UPLOAD_HASH_PREFIX + fileHash
                redisTemplate.delete(hashKey)
            }
            logger.debug("Deleted session from Redis: $uploadId")
        } catch (e: Exception) {
            logger.error("Failed to delete session from Redis", e)
        }
    }

    /**
     * 保存哈希到会话的映射
     */
    private fun saveHashMapping(fileHash: String, uploadId: String) {
        try {
            val key = UPLOAD_HASH_PREFIX + fileHash
            redisTemplate.opsForValue().set(key, uploadId, UPLOAD_SESSION_EXPIRE, TimeUnit.SECONDS)
        } catch (e: Exception) {
            logger.error("Failed to save hash mapping", e)
        }
    }

    /**
     * 通过哈希获取上传ID
     */
    private fun getUploadIdByHash(fileHash: String): String? {
        try {
            val key = UPLOAD_HASH_PREFIX + fileHash
            return redisTemplate.opsForValue().get(key)
        } catch (e: Exception) {
            logger.error("Failed to get uploadId by hash", e)
            return null
        }
    }

    override fun uploadVideo(
        userId: Long,
        title: String?,
        description: String?,
        tags: List<String>?,
        privacy: Int,
        duration: Long,
        width: Int,
        height: Int,
        fps: Int,
        bitrate: Long,
        format: String,
        video: MultipartFile,
        cover: MultipartFile?
    ): VideoUploadResult {
        logger.info("Uploading video: userId=$userId, title=$title, duration=$duration")

        // 上传视频文件到 OSS
        val videoUrl = ossService.uploadVideo(video, userId)
        logger.info("Video uploaded to OSS: userId=$userId, videoUrl=$videoUrl")

        // 上传封面图片（如果有）
        var coverUrl: String? = null
        if (cover != null && !cover.isEmpty) {
            coverUrl = ossService.uploadVideoCover(cover, userId)
            logger.info("Cover uploaded to OSS: userId=$userId, coverUrl=$coverUrl")
        }

        // 将标签列表转换为JSON格式
        val tagsJson = if (tags != null && tags.isNotEmpty()) {
            tags.joinToString(",", "[", "]") { "\"$it\"" }
        } else null

        // 保存视频信息到数据库
        val videoEntity = Video(
            userId = userId,
            title = title ?: "",
            description = description,
            videoUrl = videoUrl,
            cover = coverUrl,
            duration = duration,
            width = width,
            height = height,
            fps = fps,
            bitrate = bitrate,
            format = format,
            size = video.size,
            tags = tagsJson,
            privacy = privacy,
            status = 1, // 处理中
            auditStatus = 0 // 待审核
        )

        val savedVideo = videoRepository.save(videoEntity)
        logger.info("Video saved to database: videoId=${savedVideo.id}, userId=$userId")

        // 创建视频审核记录
        val videoAudit = VideoAudit(
            videoId = savedVideo.id,
            userId = userId,
            auditStatus = 0, // 待审核
            auditType = 0 // 自动创建
        )
        videoAuditRepository.save(videoAudit)
        logger.info("Video audit record created: videoId=${savedVideo.id}, auditStatus=0")

        return VideoUploadResult(
            videoId = savedVideo.id,
            videoUrl = savedVideo.videoUrl,
            coverUrl = savedVideo.cover,
            status = savedVideo.status
        )
    }

    override fun getVideoDetail(videoId: Long, currentUserId: Long?): VideoDetailDto {
        val video = videoRepository.findById(videoId)
            .orElseThrow { ResourceNotFoundException("视频不存在: $videoId") }

        // 检查视频状态
        if (video.status == 4) {
            throw ResourceNotFoundException("视频已被删除")
        }
        if (video.status == 5) {
            throw ResourceNotFoundException("视频已下架")
        }

        // 获取作者信息
        val authorInfo = try {
            val userInfo = userService.getUserInfoById(video.userId, currentUserId)
            VideoAuthorDto(
                userId = userInfo.userId,
                username = userInfo.username,
                nickname = userInfo.nickname,
                avatar = userInfo.avatar,
                isFollowed = userInfo.isFollowed
            )
        } catch (e: Exception) {
            null
        }

        // 解析JSON标签
        val tagsList = video.tags?.let {
            try {
                it.removeSurrounding("[", "]")
                    .split(",")
                    .map { tag -> tag.trim().removeSurrounding("\"") }
                    .filter { tag -> tag.isNotBlank() }
            } catch (e: Exception) {
                null
            }
        }

        // 检查用户是否点赞和收藏（从likes和favorites表获取）
        logger.info("getVideoDetail: videoId=$videoId, currentUserId=$currentUserId")
        val isLiked = if (currentUserId != null && currentUserId > 0) {
            val exists = likeRepository.existsByUserIdAndVideoId(currentUserId, videoId)
            logger.info("getVideoDetail: isLiked=$exists, userId=$currentUserId, videoId=$videoId")
            exists
        } else {
            logger.info("getVideoDetail: currentUserId is null or 0, returning isLiked=false")
            false
        }

        val isCollected = if (currentUserId != null && currentUserId > 0) {
            val exists = favoriteRepository.existsByUserIdAndVideoId(currentUserId, videoId)
            logger.info("getVideoDetail: isCollected=$exists, userId=$currentUserId, videoId=$videoId")
            exists
        } else {
            logger.info("getVideoDetail: currentUserId is null or 0, returning isCollected=false")
            false
        }

        return VideoDetailDto(
            videoId = video.id,
            title = video.title,
            description = video.description,
            cover = video.cover,
            videoUrl = video.videoUrl,
            duration = video.duration,
            width = video.width,
            height = video.height,
            fps = video.fps,
            bitrate = video.bitrate,
            format = video.format,
            size = video.size,
            tags = tagsList,
            privacy = video.privacy,
            status = video.status,
            auditStatus = video.auditStatus,
            viewCount = video.viewCount,
            likeCount = video.likeCount,
            commentCount = video.commentCount,
            shareCount = video.shareCount,
            favoriteCount = video.favoriteCount,
            author = authorInfo,
            isLiked = isLiked,
            isCollected = isCollected,
            createdAt = video.createdAt.format(dateFormatter)
        )
    }

    /**
     * 获取视频详情（简单版，不查询用户相关的点赞、收藏、关注状态，用于快速判断视频是否可用）
     */
    override fun getVideoDetailSimple(videoId: Long): VideoDetailDto {
        val video = videoRepository.findById(videoId)
            .orElseThrow { ResourceNotFoundException("视频不存在: $videoId") }

        // 检查视频状态
        if (video.status == 4) {
            throw ResourceNotFoundException("视频已被删除")
        }
        if (video.status == 5) {
            throw ResourceNotFoundException("视频已下架")
        }

        // 解析JSON标签
        val tagsList = video.tags?.let {
            try {
                it.removeSurrounding("[", "]")
                    .split(",")
                    .map { tag -> tag.trim().removeSurrounding("\"") }
                    .filter { tag -> tag.isNotBlank() }
            } catch (e: Exception) {
                null
            }
        }

        // 简单返回基本信息，不查询点赞、收藏、关注状态
        return VideoDetailDto(
            videoId = video.id,
            title = video.title,
            description = video.description,
            cover = video.cover,
            videoUrl = video.videoUrl,
            duration = video.duration,
            width = video.width,
            height = video.height,
            fps = video.fps,
            bitrate = video.bitrate,
            format = video.format,
            size = video.size,
            tags = tagsList,
            privacy = video.privacy,
            status = video.status,
            auditStatus = video.auditStatus,
            viewCount = video.viewCount,
            likeCount = video.likeCount,
            commentCount = video.commentCount,
            shareCount = video.shareCount,
            favoriteCount = video.favoriteCount,
            author = null, // 简单版不返回作者信息
            isLiked = false,
            isCollected = false,
            createdAt = video.createdAt.format(dateFormatter)
        )
    }

    /**
     * 批量获取视频简单信息
     */
    override fun getVideoBatchSimple(videoIds: List<Long>): List<VideoSimpleDto> {
        if (videoIds.isEmpty()) {
            return emptyList()
        }

        val videos = videoRepository.findAllById(videoIds)

        return videoIds.mapNotNull { videoId ->
            val video = videos.find { it.id == videoId }
            if (video != null && video.status != 4) {
                VideoSimpleDto(
                    videoId = video.id,
                    status = video.status,
                    likeCount = video.likeCount,
                    cover = video.cover,
                    title = video.title,
                    videoUrl = video.videoUrl,
                    duration = video.duration
                )
            } else {
                // 视频不存在或已删除
                VideoSimpleDto(
                    videoId = videoId,
                    status = 4, // 标记为已删除
                    likeCount = 0,
                    cover = null,
                    title = null,
                    videoUrl = null,
                    duration = 0
                )
            }
        }
    }

    override fun getVideoList(page: Int, pageSize: Int, currentUserId: Long?): VideoListResult {
        val pageable: Pageable = PageRequest.of(page - 1, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"))
        val videoPage: Page<Video> = videoRepository.findPublicVideos(pageable)

        val videos = videoPage.content.map { video ->
            val authorInfo = getVideoAuthor(video.userId, currentUserId)
            VideoDto(
                videoId = video.id,
                title = video.title,
                cover = video.cover,
                videoUrl = video.videoUrl,
                duration = video.duration,
                viewCount = video.viewCount,
                likeCount = video.likeCount,
                commentCount = video.commentCount,
                author = authorInfo,
                createdAt = video.createdAt.format(dateFormatter)
            )
        }

        return VideoListResult(
            videos = videos,
            total = videoPage.totalElements,
            page = page,
            pageSize = pageSize,
            hasMore = videoPage.hasNext()
        )
    }

    override fun getUserVideos(userId: Long, page: Int, pageSize: Int, currentUserId: Long?): VideoListResult {
        val pageable: Pageable = PageRequest.of(page - 1, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"))
        // 查询审核通过的视频（status != 4 且 auditStatus = 2）
        val videoPage: Page<Video> = videoRepository.findApprovedVideosByUserId(userId, pageable)

        val videos = videoPage.content.map { video ->
            val authorInfo = getVideoAuthor(video.userId, currentUserId)
            VideoDto(
                videoId = video.id,
                title = video.title,
                cover = video.cover,
                videoUrl = video.videoUrl,
                duration = video.duration,
                viewCount = video.viewCount,
                likeCount = video.likeCount,
                commentCount = video.commentCount,
                author = authorInfo,
                createdAt = video.createdAt.format(dateFormatter),
                auditStatus = video.auditStatus,
                rateLimitLevel = video.rateLimitLevel?.toDouble(),
                privacy = video.privacy
            )
        }

        return VideoListResult(
            videos = videos,
            total = videoPage.totalElements,
            page = page,
            pageSize = pageSize,
            hasMore = videoPage.hasNext()
        )
    }

    override fun getMyVideos(userId: Long, page: Int, pageSize: Int): VideoListResult {
        val pageable: Pageable = PageRequest.of(page - 1, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"))
        val videoPage: Page<Video> = videoRepository.findByUserId(userId, pageable)

        val videos = videoPage.content.map { video ->
            VideoDto(
                videoId = video.id,
                title = video.title,
                cover = video.cover,
                videoUrl = video.videoUrl,
                duration = video.duration,
                viewCount = video.viewCount,
                likeCount = video.likeCount,
                commentCount = video.commentCount,
                author = null, // 自己查看自己的视频不需要作者信息
                createdAt = video.createdAt.format(dateFormatter),
                auditStatus = video.auditStatus,
                rateLimitLevel = video.rateLimitLevel?.toDouble(),
                privacy = video.privacy
            )
        }

        return VideoListResult(
            videos = videos,
            total = videoPage.totalElements,
            page = page,
            pageSize = pageSize,
            hasMore = videoPage.hasNext()
        )
    }

    @Transactional
    override fun deleteVideo(userId: Long, videoId: Long) {
        val video = videoRepository.findByIdAndUserId(videoId, userId)
            ?: throw ResourceNotFoundException("视频不存在或无权删除")

        // 判断是否为已通过审批的视频（status=2已完成 且 auditStatus=2通过）
        val isApprovedVideo = video.status == 2 && video.auditStatus == 2
        val videoLikesCount = video.likeCount

        // 删除 OSS 中的视频文件
        try {
            video.videoUrl?.let { videoUrl ->
                if (videoUrl.isNotBlank()) {
                    ossService.deleteVideo(videoUrl)
                }
            }
        } catch (e: Exception) {
            logger.warn("Failed to delete video from OSS: videoId=$videoId, error=${e.message}")
        }

        // 删除 OSS 中的封面图片
        try {
            video.cover?.let { coverUrl ->
                if (coverUrl.isNotBlank()) {
                    ossService.deleteVideo(coverUrl)
                }
            }
        } catch (e: Exception) {
            logger.warn("Failed to delete cover from OSS: videoId=$videoId, error=${e.message}")
        }

        // 软删除
        video.status = 4
        videoRepository.save(video)

        // 从 Elasticsearch 删除视频索引
        deleteVideoFromElasticsearch(videoId)

        // 删除视频审核记录
        videoAuditRepository.deleteByVideoId(videoId)
        logger.info("Video audit records deleted: videoId=$videoId")

        // 如果是已通过审批的视频，则更新用户统计
        if (isApprovedVideo) {
            userService.decrementVideoCount(userId)
            if (videoLikesCount > 0) {
                userService.decrementLikeCountBy(userId, videoLikesCount)
            }

            // 减少视频标签的使用次数
            try {
                val tagsJson = video.tags
                if (!tagsJson.isNullOrBlank()) {
                    val objectMapper = ObjectMapper()
                    val tagList: List<String> = objectMapper.readValue(tagsJson, object : com.fasterxml.jackson.core.type.TypeReference<List<String>>() {})
                    for (tagName in tagList) {
                        videoTagRepository.findByTagName(tagName).ifPresent { tag ->
                            if (tag.usageCount > 0) {
                                tag.usageCount = tag.usageCount - 1
                                videoTagRepository.save(tag)
                                logger.info("Decreased tag usage count: tagName=$tagName, usageCount=${tag.usageCount}")
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                logger.error("Failed to decrease tag usage count: videoId=$videoId", e)
            }

            logger.info("Updated user stats after video deletion: userId=$userId, videoCount decremented, likeCount decremented by $videoLikesCount")
        }

        logger.info("Video deleted: videoId=$videoId, userId=$userId, wasApproved=$isApprovedVideo")
    }

    override fun searchVideos(keyword: String, page: Int, pageSize: Int): VideoListResult {
        val pageable: Pageable = PageRequest.of(page - 1, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"))
        val videoPage: Page<Video> = videoRepository.searchVideos(keyword, pageable)

        val videos = videoPage.content.map { video ->
            val authorInfo = getVideoAuthor(video.userId, null)
            VideoDto(
                videoId = video.id,
                title = video.title,
                cover = video.cover,
                videoUrl = video.videoUrl,
                duration = video.duration,
                viewCount = video.viewCount,
                likeCount = video.likeCount,
                commentCount = video.commentCount,
                author = authorInfo,
                createdAt = video.createdAt.format(dateFormatter)
            )
        }

        return VideoListResult(
            videos = videos,
            total = videoPage.totalElements,
            page = page,
            pageSize = pageSize,
            hasMore = videoPage.hasNext()
        )
    }

    override fun getVideosByTag(tag: String, page: Int, pageSize: Int): VideoListResult {
        val pageable: Pageable = PageRequest.of(page - 1, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"))
        val videoPage: Page<Video> = videoRepository.findByTag(tag, pageable)

        val videos = videoPage.content.map { video ->
            val authorInfo = getVideoAuthor(video.userId, null)
            VideoDto(
                videoId = video.id,
                title = video.title,
                cover = video.cover,
                videoUrl = video.videoUrl,
                duration = video.duration,
                viewCount = video.viewCount,
                likeCount = video.likeCount,
                commentCount = video.commentCount,
                author = authorInfo,
                createdAt = video.createdAt.format(dateFormatter)
            )
        }

        return VideoListResult(
            videos = videos,
            total = videoPage.totalElements,
            page = page,
            pageSize = pageSize,
            hasMore = videoPage.hasNext()
        )
    }

    override fun getVideosByIds(videoIds: List<Long>): List<VideoDto> {
        val videos = videoRepository.findByIdIn(videoIds)

        // 过滤：已完成(status=2) 且 审核通过(auditStatus=2) 且 公开(privacy=0)
        return videos.filter { it.status == 2 && it.auditStatus == 2 && it.privacy == 0 }.map { video ->
            val authorInfo = getVideoAuthor(video.userId, null)
            VideoDto(
                videoId = video.id,
                title = video.title,
                cover = video.cover,
                videoUrl = video.videoUrl,
                duration = video.duration,
                viewCount = video.viewCount,
                likeCount = video.likeCount,
                commentCount = video.commentCount,
                author = authorInfo,
                createdAt = video.createdAt.format(dateFormatter)
            )
        }
    }

    @Transactional
    override fun incrementViewCount(videoId: Long) {
        val video = videoRepository.findById(videoId).orElse(null)
        // 只有已完成且审核通过的视频才能增加计数
        if (video != null && video.status == 2 && video.auditStatus == 2) {
            video.viewCount += 1
            videoRepository.save(video)
        }
    }

    /**
     * 保存观看记录
     * 如果用户已观看过该视频，则更新记录；否则新增记录
     */
    @Transactional
    override fun saveWatchRecord(userId: Long, videoId: Long, watchDuration: Int, isCompleted: Boolean) {
        logger.info("Save watch record: userId=$userId, videoId=$videoId, watchDuration=$watchDuration, isCompleted=$isCompleted")

        val existingRecord = videoWatchRepository.findByUserIdAndVideoId(userId, videoId)

        if (existingRecord != null) {
            // 更新已有记录
            existingRecord.watchDuration = watchDuration
            existingRecord.isCompleted = if (isCompleted) 1 else 0
            existingRecord.lastWatchTime = java.time.LocalDateTime.now()
            videoWatchRepository.save(existingRecord)
            logger.debug("Updated watch record: id=${existingRecord.id}")
        } else {
            // 新增记录
            val watchRecord = VideoWatch().apply {
                this.userId = userId
                this.videoId = videoId
                this.watchDuration = watchDuration
                this.isCompleted = if (isCompleted) 1 else 0
                this.lastWatchTime = java.time.LocalDateTime.now()
            }
            videoWatchRepository.save(watchRecord)
            logger.debug("Created new watch record for userId=$userId, videoId=$videoId")
        }
    }

    @Transactional
    override fun incrementLikeCount(videoId: Long) {
        val video = videoRepository.findById(videoId).orElse(null)
        if (video != null && video.status == 2 && video.auditStatus == 2) {
            video.likeCount += 1
            videoRepository.save(video)
        }
    }

    @Transactional
    override fun decrementLikeCount(videoId: Long) {
        val video = videoRepository.findById(videoId).orElse(null)
        if (video != null && video.status == 2 && video.auditStatus == 2 && video.likeCount > 0) {
            video.likeCount -= 1
            videoRepository.save(video)
        }
    }

    @Transactional
    override fun incrementCommentCount(videoId: Long) {
        val video = videoRepository.findById(videoId).orElse(null)
        if (video != null && video.status == 2 && video.auditStatus == 2) {
            video.commentCount += 1
            videoRepository.save(video)
        }
    }

    @Transactional
    override fun decrementCommentCount(videoId: Long) {
        val video = videoRepository.findById(videoId).orElse(null)
        if (video != null && video.status == 2 && video.auditStatus == 2 && video.commentCount > 0) {
            video.commentCount -= 1
            videoRepository.save(video)
        }
    }

    @Transactional
    override fun updateVideoInfo(userId: Long, videoId: Long, title: String, description: String): VideoDetailDto {
        logger.info("Update video info: userId=$userId, videoId=$videoId, title=$title")

        // 查询视频，确保是当前用户的视频
        val video = videoRepository.findByIdAndUserId(videoId, userId)
            ?: throw ResourceNotFoundException("视频不存在")

        // 更新视频信息
        video.title = title
        video.description = description
        videoRepository.save(video)

        logger.info("Video info updated successfully: videoId=$videoId")

        // 返回更新后的视频详情
        return getVideoDetail(videoId, userId)
    }

    @Transactional
    override fun updateVideoPrivacy(userId: Long, videoId: Long, privacy: Int): VideoDetailDto {
        logger.info("Update video privacy: userId=$userId, videoId=$videoId, privacy=$privacy")

        // 查询视频，确保是当前用户的视频
        val video = videoRepository.findByIdAndUserId(videoId, userId)
            ?: throw ResourceNotFoundException("视频不存在")

        // 验证隐私设置值
        if (privacy < 0 || privacy > 2) {
            throw IllegalArgumentException("无效的隐私设置")
        }

        // 更新隐私设置
        video.privacy = privacy
        videoRepository.save(video)

        logger.info("Video privacy updated successfully: videoId=$videoId, privacy=$privacy")

        // 返回更新后的视频详情
        return getVideoDetail(videoId, userId)
    }

    override fun initChunkUpload(
        userId: Long,
        request: ChunkUploadInitRequest
    ): ChunkUploadInitResponse {
        logger.info("Initializing chunk upload: userId=$userId, fileName=${request.fileName}, fileSize=${request.fileSize}, fileHash=${request.fileHash}")

        val uploadId = UUID.randomUUID().toString()
        val totalChunks = ((request.fileSize + request.chunkSize - 1) / request.chunkSize).toInt()

        val session = ChunkUploadSession(
            uploadId = uploadId,
            userId = userId,
            fileName = request.fileName,
            fileHash = request.fileHash ?: "",
            fileSize = request.fileSize,
            chunkSize = request.chunkSize,
            totalChunks = totalChunks,
            title = request.title,
            description = request.description,
            tags = request.tags,
            privacy = request.privacy,
            duration = request.duration,
            width = request.width,
            height = request.height,
            fps = request.fps,
            bitrate = request.bitrate,
            format = request.format
        )

        // 保存到Redis
        saveSessionToRedis(session)
        
        // 建立哈希值到会话的映射
        // 先删除旧的映射（如果有的话），确保干净的状态
        if (request.fileHash != null && request.fileHash.isNotEmpty()) {
            val oldUploadId = getUploadIdByHash(request.fileHash)
            if (oldUploadId != null) {
                logger.info("Found old upload session for hash, cleaning up: oldUploadId=$oldUploadId")
                deleteSessionFromRedis(oldUploadId, request.fileHash)
            }
            saveHashMapping(request.fileHash, uploadId)
        }
        
        logger.info("Chunk upload session created: uploadId=$uploadId, totalChunks=$totalChunks")

        return ChunkUploadInitResponse(
            uploadId = uploadId,
            chunkSize = request.chunkSize
        )
    }

    override fun uploadChunk(
        uploadId: String,
        chunkIndex: Int,
        chunk: MultipartFile
    ): ChunkUploadResponse {
        logger.info("Uploading chunk: uploadId=$uploadId, chunkIndex=$chunkIndex, chunkSize=${chunk.size}")

        // 从Redis获取会话
        val session = getSessionFromRedis(uploadId)
            ?: throw ResourceNotFoundException("上传会话不存在: $uploadId")

        // 将分片保存到临时文件
        val tempDir = System.getProperty("java.io.tmpdir")
        val chunkFile = java.io.File(tempDir, "${uploadId}_chunk_${chunkIndex}")
        chunk.transferTo(chunkFile)

        // 更新会话并保存到Redis
        session.uploadedChunks.add(chunkIndex)
        updateSessionInRedis(session)
        
        logger.info("Chunk uploaded: uploadId=$uploadId, chunkIndex=$chunkIndex, totalUploaded=${session.uploadedChunks.size}")

        return ChunkUploadResponse(
            chunkIndex = chunkIndex,
            uploaded = true
        )
    }

    override fun completeChunkUpload(
        userId: Long,
        uploadId: String
    ): ChunkUploadCompleteResponse {
        logger.info("Completing chunk upload: uploadId=$uploadId")

        // 从Redis获取会话
        val session = getSessionFromRedis(uploadId)
            ?: throw ResourceNotFoundException("上传会话不存在: $uploadId")

        // 验证所有分片都已上传
        val expectedChunks = session.totalChunks
        val uploadedCount = session.uploadedChunks.size

        if (uploadedCount != expectedChunks) {
            // 计算缺少的分片
            val uploadedSet = session.uploadedChunks.toSet()
            val missingChunks = (0 until expectedChunks).filter { it !in uploadedSet }
            logger.warn("Chunk upload incomplete: uploaded $uploadedCount/$expectedChunks, missing: $missingChunks")
            
            // 返回缺少的分片列表，让客户端继续上传
            return ChunkUploadCompleteResponse(
                videoId = null,
                videoUrl = null,
                coverUrl = null,
                status = null,
                missingChunks = missingChunks
            )
        }

        // 合并分片
        val tempDir = System.getProperty("java.io.tmpdir")
        val mergedFile = java.io.File(tempDir, "${uploadId}_merged_${session.fileName}")

        try {
            mergedFile.outputStream().use { output ->
                for (i in 0 until expectedChunks) {
                    val chunkFile = java.io.File(tempDir, "${uploadId}_chunk_$i")
                    if (chunkFile.exists()) {
                        chunkFile.inputStream().use { input ->
                            input.copyTo(output)
                        }
                        chunkFile.delete()
                    }
                }
            }

            // 将合并后的文件上传到OSS
            val videoUrl = ossService.uploadVideoFile(mergedFile, session.userId)
            logger.info("Video uploaded to OSS: uploadId=$uploadId, videoUrl=$videoUrl")

            // 解析标签
            val tagsList = session.tags?.split(",")?.filter { it.isNotBlank() }

            // 保存视频信息到数据库
            val videoEntity = Video(
                userId = userId,
                title = session.title ?: "",
                description = session.description,
                videoUrl = videoUrl,
                cover = session.coverPath,
                duration = session.duration,
                width = session.width,
                height = session.height,
                fps = session.fps,
                bitrate = session.bitrate,
                format = session.format,
                size = session.fileSize,
                tags = session.tags?.let { "[${tagsList?.joinToString(",") { "\"$it\"" } ?: ""}]" },
                privacy = session.privacy,
                status = 1, // 处理中
                auditStatus = 0 // 待审核
            )

            val savedVideo = videoRepository.save(videoEntity)
            logger.info("Video saved to database: videoId=${savedVideo.id}, uploadId=$uploadId")

            // 创建视频审核记录
            val videoAudit = VideoAudit(
                videoId = savedVideo.id,
                userId = userId,
                auditStatus = 0, // 待审核
                auditType = 0 // 自动创建
            )
            videoAuditRepository.save(videoAudit)
            logger.info("Video audit record created: videoId=${savedVideo.id}, auditStatus=0")

            // 从Redis清理会话
            deleteSessionFromRedis(uploadId, session.fileHash)
            mergedFile.delete()

            return ChunkUploadCompleteResponse(
                videoId = savedVideo.id,
                videoUrl = savedVideo.videoUrl,
                coverUrl = savedVideo.cover,
                status = savedVideo.status
            )
        } catch (e: Exception) {
            logger.error("Failed to complete chunk upload: uploadId=$uploadId", e)
            throw e
        }
    }

    override fun getUploadedChunks(uploadId: String): UploadedChunksResponse {
        // 从Redis获取会话
        val session = getSessionFromRedis(uploadId)
            ?: throw ResourceNotFoundException("上传会话不存在: $uploadId")

        return UploadedChunksResponse(
            uploadId = uploadId,
            uploadedChunks = session.uploadedChunks.toList()
        )
    }

    override fun checkResumeByHash(fileHash: String, fileSize: Long?): CheckResumeResponse {
        logger.info("Checking resume by hash: fileHash=$fileHash, fileSize=$fileSize")
        
        // 通过Redis哈希映射查找上传会话ID
        val uploadId = getUploadIdByHash(fileHash)
        
        if (uploadId != null) {
            // 从Redis获取会话
            val session = getSessionFromRedis(uploadId)
            if (session != null) {
                // 如果客户端提供了fileSize，验证是否匹配
                // 如果不匹配，说明是不同文件（hash碰撞），不能使用该session
                if (fileSize != null && session.fileSize != fileSize) {
                    logger.warn("File size mismatch: requested=$fileSize, session=${session.fileSize}, likely hash collision")
                    // 返回null表示不能使用该session，需要创建新的
                    return CheckResumeResponse(
                        uploadId = null,
                        uploadedChunks = null,
                        fileSize = session.fileSize,
                        totalChunks = session.totalChunks
                    )
                }
                
                logger.info("Found resume session: uploadId=$uploadId, uploadedChunks=${session.uploadedChunks.size}, totalChunks=${session.totalChunks}")
                return CheckResumeResponse(
                    uploadId = uploadId,
                    uploadedChunks = session.uploadedChunks.toList(),
                    fileSize = session.fileSize,
                    totalChunks = session.totalChunks
                )
            }
        }
        
        logger.info("No resume session found for hash: $fileHash")
        return CheckResumeResponse(
            uploadId = null,
            uploadedChunks = null,
            fileSize = fileSize,
            totalChunks = null
        )
    }

    /**
     * 获取用户已审核通过的视频列表（作品Tab）
     * status = 2 (已完成) AND audit_status = 2 (通过) AND status != 4 (未删除)
     */
    override fun getApprovedVideos(userId: Long, page: Int, pageSize: Int): VideoListResult {
        val pageable: Pageable = PageRequest.of(page - 1, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"))
        val videoPage: Page<Video> = videoRepository.findApprovedVideosByUserId(userId, pageable)

        val videos = videoPage.content.map { video ->
            val authorInfo = getVideoAuthor(video.userId, userId)
            VideoDto(
                videoId = video.id,
                title = video.title,
                cover = video.cover,
                videoUrl = video.videoUrl,
                duration = video.duration,
                viewCount = video.viewCount,
                likeCount = video.likeCount,
                commentCount = video.commentCount,
                author = authorInfo,
                createdAt = video.createdAt.format(dateFormatter)
            )
        }

        return VideoListResult(
            videos = videos,
            total = videoPage.totalElements,
            page = page,
            pageSize = pageSize,
            hasMore = videoPage.hasNext()
        )
    }

    /**
     * 获取待审核或审核被拒绝的视频列表（审核Tab）
     * audit_status = 0 (待审核) OR audit_status = 3 (拒绝)
     */
    override fun getPendingOrRejectedVideos(page: Int, pageSize: Int): VideoListResult {
        val pageable: Pageable = PageRequest.of(page - 1, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"))
        val videoPage: Page<Video> = videoRepository.findPendingOrRejectedVideos(pageable)

        val videos = videoPage.content.map { video ->
            val authorInfo = getVideoAuthor(video.userId, null)
            VideoDto(
                videoId = video.id,
                title = video.title,
                cover = video.cover,
                videoUrl = video.videoUrl,
                duration = video.duration,
                viewCount = video.viewCount,
                likeCount = video.likeCount,
                commentCount = video.commentCount,
                author = authorInfo,
                createdAt = video.createdAt.format(dateFormatter),
                auditStatus = video.auditStatus
            )
        }

        return VideoListResult(
            videos = videos,
            total = videoPage.totalElements,
            page = page,
            pageSize = pageSize,
            hasMore = videoPage.hasNext()
        )
    }

    /**
     * 获取用户点赞的视频列表（喜欢Tab）
     */
    override fun getLikedVideos(userId: Long, page: Int, pageSize: Int): VideoListResult {
        val pageable: Pageable = PageRequest.of(page - 1, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"))
        val likePage: Page<com.tiktok.user.entity.Like> = likeRepository.findByUserId(userId, pageable)

        // 获取点赞的视频ID列表
        val likedVideoIds = likePage.content.map { it.videoId }

        // 查询这些视频的详细信息（只返回已审核通过的）
        val videos = videoRepository.findApprovedVideosByIdIn(likedVideoIds)

        // 按照点赞时间排序
        val videoMap = videos.associateBy { it.id }
        val sortedVideos = likedVideoIds.mapNotNull { videoMap[it] }

        val videoDtos = sortedVideos.map { video ->
            val authorInfo = getVideoAuthor(video.userId, userId)
            VideoDto(
                videoId = video.id,
                title = video.title,
                cover = video.cover,
                videoUrl = video.videoUrl,
                duration = video.duration,
                viewCount = video.viewCount,
                likeCount = video.likeCount,
                commentCount = video.commentCount,
                author = authorInfo,
                createdAt = video.createdAt.format(dateFormatter),
                isLiked = true
            )
        }

        return VideoListResult(
            videos = videoDtos,
            total = likePage.totalElements,
            page = page,
            pageSize = pageSize,
            hasMore = likePage.hasNext()
        )
    }

    /**
     * 获取用户收藏的视频列表（收藏Tab）
     * 使用 favorites 表
     */
    override fun getCollectedVideos(userId: Long, page: Int, pageSize: Int): VideoListResult {
        val pageable: Pageable = PageRequest.of(page - 1, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"))
        val favoritePage: Page<com.tiktok.user.entity.Favorite> = favoriteRepository.findByUserId(userId, pageable)

        // 获取收藏的视频ID列表
        val collectedVideoIds = favoritePage.content.map { it.videoId }

        // 查询这些视频的详细信息（只返回已审核通过的）
        val videos = videoRepository.findApprovedVideosByIdIn(collectedVideoIds)

        // 按照收藏时间排序
        val videoMap = videos.associateBy { it.id }
        val sortedVideos = collectedVideoIds.mapNotNull { videoMap[it] }

        val videoDtos = sortedVideos.map { video ->
            val authorInfo = getVideoAuthor(video.userId, userId)
            VideoDto(
                videoId = video.id,
                title = video.title,
                cover = video.cover,
                videoUrl = video.videoUrl,
                duration = video.duration,
                viewCount = video.viewCount,
                likeCount = video.likeCount,
                commentCount = video.commentCount,
                author = authorInfo,
                createdAt = video.createdAt.format(dateFormatter),
                isCollected = true
            )
        }

        return VideoListResult(
            videos = videoDtos,
            total = favoritePage.totalElements,
            page = page,
            pageSize = pageSize,
            hasMore = favoritePage.hasNext()
        )
    }

    /**
     * 重新提交视频审核（视频被拒绝后）
     * 将视频状态改为待审核，审核类型改为复查
     */
    @Transactional
    override fun resubmitForReview(userId: Long, videoId: Long): VideoDetailDto {
        logger.info("Resubmit video for review: userId=$userId, videoId=$videoId")

        // 查询视频，确保是当前用户的视频
        val video = videoRepository.findByIdAndUserId(videoId, userId)
            ?: throw ResourceNotFoundException("视频不存在")

        // 检查视频状态，只有被拒绝的视频才能重新提交
        if (video.auditStatus != 3) {
            throw IllegalStateException("只有被拒绝的视频才能重新提交审核")
        }

        // 更新视频审核状态为待审核
        video.auditStatus = 0
        video.status = 1 // 处理中
        videoRepository.save(video)

        // 更新审核记录，将审核类型改为复查
        val videoAudit = videoAuditRepository.findByVideoId(videoId)
        if (videoAudit != null) {
            videoAudit.auditStatus = 0 // 待审核
            videoAudit.auditType = 1 // 复查
            videoAuditRepository.save(videoAudit)
            logger.info("Video audit updated to review: videoId=$videoId, auditType=1")
        } else {
            // 如果没有审核记录，创建一条新的
            val newVideoAudit = VideoAudit(
                videoId = videoId,
                userId = userId,
                auditStatus = 0,
                auditType = 1
            )
            videoAuditRepository.save(newVideoAudit)
            logger.info("Video audit created for review: videoId=$videoId, auditType=1")
        }

        logger.info("Video resubmitted for review successfully: videoId=$videoId")

        // 返回视频详情
        return getVideoDetail(videoId, userId)
    }

    /**
     * 获取视频作者信息
     */
    private fun getVideoAuthor(userId: Long, currentUserId: Long?): VideoAuthorDto? {
        return try {
            val userInfo = userService.getUserInfoById(userId, currentUserId)
            VideoAuthorDto(
                userId = userInfo.userId,
                username = userInfo.username,
                nickname = userInfo.nickname,
                avatar = userInfo.avatar,
                isFollowed = userInfo.isFollowed
            )
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 获取用户观看历史
     * 按最后观看时间倒序，每个视频只返回一条最新的观看记录
     */
    override fun getWatchHistory(userId: Long, page: Int, pageSize: Int): WatchHistoryResponse {
        logger.info("Get watch history: userId=$userId, page=$page, pageSize=$pageSize")

        try {
            val pageable = PageRequest.of(page - 1, pageSize, Sort.by(Sort.Direction.DESC, "lastWatchTime"))
            val watchPage = videoWatchRepository.findWatchHistoryByUserId(userId, pageable)

            if (watchPage.isEmpty) {
                return WatchHistoryResponse(
                    code = 200,
                    message = "success",
                    data = WatchHistoryData(
                        videos = emptyList(),
                        total = watchPage.totalElements,
                        page = page,
                        hasMore = watchPage.hasNext()
                    )
                )
            }

            // 提取视频ID列表
            val videoIds = watchPage.content.map { it.videoId }

            // 获取视频详细信息
            val videos = videoRepository.findByIdIn(videoIds)
            val videoMap = videos.associateBy { it.id }

            // 按观看历史的顺序返回视频信息
            val videoDtos = watchPage.content.mapNotNull { watchRecord ->
                val video = videoMap[watchRecord.videoId]
                if (video != null && video.status == 2 && video.auditStatus == 2) {
                    val authorInfo = getVideoAuthor(video.userId, userId)
                    VideoDto(
                        videoId = video.id,
                        title = video.title,
                        cover = video.cover,
                        videoUrl = video.videoUrl,
                        duration = video.duration,
                        viewCount = video.viewCount,
                        likeCount = video.likeCount,
                        commentCount = video.commentCount,
                        author = authorInfo,
                        createdAt = video.createdAt.format(dateFormatter)
                    )
                } else {
                    null
                }
            }

            return WatchHistoryResponse(
                code = 200,
                message = "success",
                data = WatchHistoryData(
                    videos = videoDtos,
                    total = watchPage.totalElements,
                    page = page,
                    hasMore = watchPage.hasNext()
                )
            )
        } catch (e: Exception) {
            logger.error("获取观看历史失败: userId=$userId", e)
            return WatchHistoryResponse(
                code = 500,
                message = "获取观看历史失败: ${e.message}",
                data = null
            )
        }
    }

    /**
     * 获取常访的人列表
     * 从观看历史中获取用户访问过的创作者，按访问次数从高到低排序
     * 排除当前用户自己的视频
     */
    override fun getVisitedUsers(userId: Long): VisitedUsersResponse {
        logger.info("Get visited users: userId=$userId")

        try {
            // 查询用户观看过的所有视频记录
            val watchRecords = videoWatchRepository.findByUserId(userId)

            if (watchRecords.isEmpty()) {
                return VisitedUsersResponse(
                    code = 200,
                    message = "success",
                    data = VisitedUsersData(
                        users = emptyList(),
                        total = 0
                    )
                )
            }

            // 获取视频信息，统计每个创作者的访问次数
            val videoIds = watchRecords.map { it.videoId }.distinct()
            val videos = videoRepository.findByIdIn(videoIds)
            val videoMap = videos.associateBy { it.id }

            // 按视频作者分组统计访问次数
            val userVisitStats = mutableMapOf<Long, Pair<Long, java.time.LocalDateTime>>()

            for (watchRecord in watchRecords) {
                val video = videoMap[watchRecord.videoId]
                if (video != null && video.userId != userId) {
                    // 排除自己的视频
                    val currentStats = userVisitStats[video.userId]
                    if (currentStats != null) {
                        // 累加访问次数，更新最后访问时间
                        val newCount = currentStats.first + 1
                        val newLastTime = if (watchRecord.lastWatchTime.isAfter(currentStats.second)) {
                            watchRecord.lastWatchTime
                        } else {
                            currentStats.second
                        }
                        userVisitStats[video.userId] = Pair(newCount, newLastTime)
                    } else {
                        userVisitStats[video.userId] = Pair(1, watchRecord.lastWatchTime)
                    }
                }
            }

            if (userVisitStats.isEmpty()) {
                return VisitedUsersResponse(
                    code = 200,
                    message = "success",
                    data = VisitedUsersData(
                        users = emptyList(),
                        total = 0
                    )
                )
            }

            // 获取用户信息
            val visitedUserDtos = userVisitStats.map { (authorId, stats) ->
                try {
                    val userInfo = userService.getUserInfoById(authorId, userId)
                    VisitedUserDto(
                        userId = authorId,
                        username = userInfo.username,
                        nickname = userInfo.nickname,
                        avatar = userInfo.avatar,
                        visitCount = stats.first,
                        lastVisitTime = stats.second.format(dateFormatter)
                    )
                } catch (e: Exception) {
                    null
                }
            }.filterNotNull()
                .sortedByDescending { it.visitCount }  // 按访问次数从高到低排序

            return VisitedUsersResponse(
                code = 200,
                message = "success",
                data = VisitedUsersData(
                    users = visitedUserDtos,
                    total = visitedUserDtos.size
                )
            )
        } catch (e: Exception) {
            logger.error("获取常访的人失败: userId=$userId", e)
            return VisitedUsersResponse(
                code = 500,
                message = "获取常访的人失败: ${e.message}",
                data = null
            )
        }
    }

    // ============ 评论相关方法实现 ============

    /**
     * 获取视频的评论列表
     */
    override fun getComments(videoId: Long, page: Int, pageSize: Int, currentUserId: Long?): CommentListData {
        logger.info("Get comments: videoId=$videoId, page=$page, pageSize=$pageSize, currentUserId=$currentUserId")

        // 验证视频是否存在
        val video = videoRepository.findById(videoId).orElse(null)
        if (video == null) {
            throw ResourceNotFoundException("视频不存在: $videoId")
        }

        // 查询顶级评论（分页）
        val pageable = PageRequest.of(page - 1, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"))
        val topLevelPage = commentRepository.findTopLevelCommentsByVideoId(videoId, pageable)

        // 获取顶级评论的ID列表
        val topLevelIds = topLevelPage.content.map { it.id }

        // 批量查询所有顶级评论的回复
        val repliesByParentId: Map<Long, List<Comment>> = if (topLevelIds.isNotEmpty()) {
            // 查询所有顶级评论的直接回复
            val result = mutableMapOf<Long, List<Comment>>()
            for (topLevelId in topLevelIds) {
                val replies = commentRepository.findRepliesByParentId(topLevelId)
                if (replies.isNotEmpty()) {
                    result[topLevelId] = replies
                }
            }
            result
        } else {
            emptyMap()
        }

        // 获取所有涉及的用户ID
        val allUserIds = mutableSetOf<Long>()
        topLevelPage.content.forEach { comment ->
            allUserIds.add(comment.userId)
            comment.replyToUserId?.let { allUserIds.add(it) }
        }
        repliesByParentId.values.flatten().forEach { reply ->
            allUserIds.add(reply.userId)
            reply.replyToUserId?.let { allUserIds.add(it) }
        }

        // 批量获取用户信息
        val userInfoMap = mutableMapOf<Long, Pair<String, String>?>()  // userId -> (username, nickname)
        for (userId in allUserIds) {
            try {
                val userInfo = userService.getUserInfoById(userId, currentUserId ?: 0)
                userInfoMap[userId] = Pair(userInfo.username, userInfo.nickname ?: userInfo.username)
            } catch (e: Exception) {
                logger.warn("Failed to get user info: userId=$userId", e)
                userInfoMap[userId] = null
            }
        }

        // 转换为DTO
        val commentDtos = topLevelPage.content.map { comment ->
            val userInfo = userInfoMap[comment.userId]
            val replies = repliesByParentId[comment.id]?.map { reply ->
                val replyUserInfo = userInfoMap[reply.userId]
                CommentDto(
                    commentId = reply.id,
                    videoId = reply.videoId,
                    userId = reply.userId,
                    content = reply.content,
                    parentId = reply.parentId,
                    replyToUserId = reply.replyToUserId,
                    likeCount = reply.likeCount,
                    replyCount = reply.replyCount,
                    status = reply.status,
                    createdAt = reply.createdAt.format(dateFormatter),
                    updatedAt = reply.updatedAt.format(dateFormatter),
                    username = replyUserInfo?.first,
                    nickname = replyUserInfo?.second,
                    avatar = null,
                    isLiked = false,
                    replies = null
                )
            }

            CommentDto(
                commentId = comment.id,
                videoId = comment.videoId,
                userId = comment.userId,
                content = comment.content,
                parentId = comment.parentId,
                replyToUserId = comment.replyToUserId,
                likeCount = comment.likeCount,
                replyCount = comment.replyCount,
                status = comment.status,
                createdAt = comment.createdAt.format(dateFormatter),
                updatedAt = comment.updatedAt.format(dateFormatter),
                username = userInfo?.first,
                nickname = userInfo?.second,
                avatar = null,
                isLiked = false,
                replies = replies?.take(3)  // 只返回前3条回复
            )
        }

        val totalCount = commentRepository.countTopLevelCommentsByVideoId(videoId)

        return CommentListData(
            comments = commentDtos,
            total = totalCount,
            page = page,
            pageSize = pageSize,
            hasMore = topLevelPage.hasNext()
        )
    }

    /**
     * 添加评论
     */
    @Transactional
    override fun addComment(videoId: Long, userId: Long, content: String, parentId: Long, replyToUserId: Long): CommentAddResult {
        logger.info("Add comment: videoId=$videoId, userId=$userId, content=$content, parentId=$parentId, replyToUserId=$replyToUserId")

        // 验证视频是否存在
        val video = videoRepository.findById(videoId).orElse(null)
        if (video == null) {
            throw ResourceNotFoundException("视频不存在: $videoId")
        }

        // 如果是回复评论，验证父评论是否存在
        if (parentId > 0) {
            val parentComment = commentRepository.findById(parentId).orElse(null)
            if (parentComment == null) {
                throw IllegalArgumentException("父评论不存在: $parentId")
            }
            if (parentComment.videoId != videoId) {
                throw IllegalArgumentException("父评论不属于该视频")
            }
            if (parentComment.status != 1) {
                throw IllegalArgumentException("父评论已被删除或隐藏")
            }
        }

        // 创建评论
        val comment = Comment(
            videoId = videoId,
            userId = userId,
            content = content,
            parentId = parentId,
            replyToUserId = if (parentId > 0) replyToUserId else null,
            likeCount = 0,
            replyCount = 0,
            status = 1
        )

        val savedComment = commentRepository.save(comment)
        logger.info("Comment saved: id=${savedComment.id}")

        // 更新视频评论数
        incrementCommentCount(videoId)

        // 如果是回复评论，更新父评论的回复数
        if (parentId > 0) {
            commentRepository.incrementReplyCount(parentId)
        }

        // 获取更新后的视频评论数
        val updatedVideo = videoRepository.findById(videoId).orElse(video)

        return CommentAddResult(
            commentId = savedComment.id,
            likeCount = savedComment.likeCount,
            replyCount = savedComment.replyCount,
            commentCount = updatedVideo.commentCount
        )
    }

    /**
     * 删除评论（软删除）
     */
    @Transactional
    override fun deleteComment(commentId: Long, userId: Long): Boolean {
        logger.info("Delete comment: commentId=$commentId, userId=$userId")

        val comment = commentRepository.findById(commentId).orElse(null)
            ?: throw ResourceNotFoundException("评论不存在: $commentId")

        // 验证权限（只能删除自己的评论）
        if (comment.userId != userId) {
            throw IllegalArgumentException("无权删除他人的评论")
        }

        // 软删除
        commentRepository.softDeleteById(commentId)

        // 更新视频评论数
        decrementCommentCount(comment.videoId)

        // 如果是回复评论，更新父评论的回复数
        if (comment.parentId > 0) {
            commentRepository.decrementReplyCount(comment.parentId)
        }

        return true
    }

    /**
     * 点赞评论
     */
    @Transactional
    override fun likeComment(commentId: Long, userId: Long): Boolean {
        logger.info("Like comment: commentId=$commentId, userId=$userId")

        val comment = commentRepository.findById(commentId).orElse(null)
            ?: throw ResourceNotFoundException("评论不存在: $commentId")

        if (comment.status != 1) {
            throw IllegalArgumentException("评论已被删除或隐藏")
        }

        commentRepository.incrementLikeCount(commentId)
        return true
    }

    /**
     * 取消点赞评论
     */
    @Transactional
    override fun unlikeComment(commentId: Long, userId: Long): Boolean {
        logger.info("Unlike comment: commentId=$commentId, userId=$userId")

        val comment = commentRepository.findById(commentId).orElse(null)
            ?: throw ResourceNotFoundException("评论不存在: $commentId")

        if (comment.status != 1) {
            throw IllegalArgumentException("评论已被删除或隐藏")
        }

        commentRepository.decrementLikeCount(commentId)
        return true
    }

    /**
     * 同步视频到 Elasticsearch
     * 当视频审核通过时调用此方法
     */
    private fun syncVideoToElasticsearch(video: Video) {
        try {
            if (elasticsearchService == null) {
                logger.debug("ElasticsearchService not available, skipping sync")
                return
            }

            // 检查视频是否已发布且审核通过
            if (video.status == 2 && video.auditStatus == 2) {
                val nickname = getNicknameForVideo(video.userId)
                val document = VideoDocument.fromVideo(video, nickname)
                val success = elasticsearchService!!.indexVideo(document)
                if (success) {
                    logger.info("Video synced to Elasticsearch: videoId=${video.id}")
                } else {
                    logger.warn("Failed to sync video to Elasticsearch: videoId=${video.id}")
                }
            }
        } catch (e: Exception) {
            logger.error("Error syncing video to Elasticsearch: videoId=${video.id}", e)
        }
    }

    /**
     * 从 Elasticsearch 删除视频
     */
    private fun deleteVideoFromElasticsearch(videoId: Long) {
        try {
            if (elasticsearchService == null) {
                return
            }
            elasticsearchService!!.deleteVideo(videoId)
            logger.info("Video deleted from Elasticsearch: videoId=$videoId")
        } catch (e: Exception) {
            logger.error("Error deleting video from Elasticsearch: videoId=$videoId", e)
        }
    }

    /**
     * 获取用户昵称
     */
    private fun getNicknameForVideo(userId: Long): String {
        return try {
            userRepository.findById(userId).orElse(null)?.nickname ?: "未知用户"
        } catch (e: Exception) {
            logger.warn("Failed to get nickname for userId=$userId", e)
            "未知用户"
        }
    }
}
