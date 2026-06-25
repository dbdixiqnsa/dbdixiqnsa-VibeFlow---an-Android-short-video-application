package com.tiktok.user.controller

import com.tiktok.common.model.ApiResponse
import com.tiktok.user.dto.*
import com.tiktok.user.service.IVideoService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import org.slf4j.LoggerFactory
import org.springframework.web.bind.annotation.*
import org.springframework.web.multipart.MultipartFile

/**
 * 视频控制器
 */
@Tag(name = "视频管理", description = "视频上传、列表、详情等接口")
@RestController
@RequestMapping("/videos")
class VideoController(
    private val videoService: IVideoService
) {

    private val logger = LoggerFactory.getLogger(VideoController::class.java)

    /**
     * 上传视频
     */
    @Operation(summary = "上传视频", description = "上传视频文件及相关信息")
    @PostMapping("/upload")
    fun uploadVideo(
        @RequestAttribute("userId") userId: Long,
        @RequestParam("title") title: String?,
        @RequestParam("description") description: String?,
        @RequestParam("tags") tags: String?,
        @RequestParam("privacy") privacy: Int = 0,
        @RequestParam("duration") duration: Long = 0,
        @RequestParam("width") width: Int = 0,
        @RequestParam("height") height: Int = 0,
        @RequestParam("fps") fps: Int = 0,
        @RequestParam("bitrate") bitrate: Long = 0,
        @RequestParam("format") format: String = "mp4",
        @RequestParam("video") video: MultipartFile,
        @RequestParam("cover", required = false) cover: MultipartFile?
    ): ApiResponse<VideoUploadResult> {
        logger.info("Video upload request: userId=$userId, title=$title, duration=$duration")

        val tagsList = tags?.split(",")?.filter { it.isNotBlank() }
        val result = videoService.uploadVideo(
            userId = userId,
            title = title,
            description = description,
            tags = tagsList,
            privacy = privacy,
            duration = duration,
            width = width,
            height = height,
            fps = fps,
            bitrate = bitrate,
            format = format,
            video = video,
            cover = cover
        )

        return ApiResponse.success(result, "视频上传成功")
    }

    /**
     * 获取视频列表（推荐）
     */
    @Operation(summary = "获取视频列表", description = "获取推荐视频列表")
    @GetMapping
    fun getVideoList(
        @RequestParam("type") type: String = "recommend",
        @RequestParam("page") page: Int = 1,
        @RequestParam("page_size") pageSize: Int = 10,
        @RequestAttribute("userId", required = false) currentUserId: Long?
    ): ApiResponse<VideoListResult> {
        logger.info("Get video list: type=$type, page=$page, pageSize=$pageSize")

        val result = videoService.getVideoList(page, pageSize, currentUserId)
        return ApiResponse.success(result)
    }

    /**
     * 获取视频详情
     */
    @Operation(summary = "获取视频详情", description = "获取指定视频的详细信息")
    @GetMapping("/{videoId}")
    fun getVideoDetail(
        @Parameter(description = "视频ID") @PathVariable("videoId") videoId: Long,
        @RequestParam("user_id", required = false) queryUserId: Long?,
        @RequestAttribute("userId", required = false) currentUserId: Long?
    ): ApiResponse<VideoDetailDto> {
        logger.info("Get video detail: videoId=$videoId, queryUserId=$queryUserId, currentUserId=$currentUserId")

        // 优先使用URL参数传递的user_id，其次使用JWT中的用户ID
        val effectiveUserId = queryUserId ?: currentUserId

        // 如果没有有效的user_id（既没有传user_id参数，JWT中也没有用户ID），则快速查询返回基本信息
        // 不需要查询点赞、收藏、关注状态
        if (effectiveUserId == null || effectiveUserId == 0L) {
            val result = videoService.getVideoDetailSimple(videoId)
            return ApiResponse.success(result)
        }

        val result = videoService.getVideoDetail(videoId, effectiveUserId)
        return ApiResponse.success(result)
    }

    /**
     * 批量获取视频基本信息（不含用户相关状态，用于快速判断视频是否可用）
     */
    @Operation(summary = "批量获取视频基本信息", description = "批量获取多个视频的基本信息（不含点赞、收藏、关注状态）")
    @PostMapping("/batch/simple")
    fun getVideoBatchSimple(
        @RequestBody request: VideoBatchRequest
    ): ApiResponse<List<VideoSimpleDto>> {
        logger.info("Get video batch simple: videoIds=${request.videoIds}")
        val results = videoService.getVideoBatchSimple(request.videoIds)
        return ApiResponse.success(results)
    }

    /**
     * 删除视频
     */
    @Operation(summary = "删除视频", description = "删除当前用户的视频")
    @DeleteMapping("/{videoId}")
    fun deleteVideo(
        @RequestAttribute("userId") userId: Long,
        @Parameter(description = "视频ID") @PathVariable("videoId") videoId: Long
    ): ApiResponse<Any> {
        logger.info("Delete video request: userId=$userId, videoId=$videoId")

        videoService.deleteVideo(userId, videoId)
        return ApiResponse.success(message = "视频删除成功")
    }

    /**
     * 重新提交视频审核（视频被拒绝后）
     */
    @Operation(summary = "重新提交审核", description = "将被拒绝的视频重新提交审核")
    @PostMapping("/{videoId}/resubmit")
    fun resubmitForReview(
        @RequestAttribute("userId") userId: Long,
        @Parameter(description = "视频ID") @PathVariable("videoId") videoId: Long
    ): ApiResponse<VideoDetailDto> {
        logger.info("Resubmit video for review: userId=$userId, videoId=$videoId")

        val result = videoService.resubmitForReview(userId, videoId)
        return ApiResponse.success(result, "视频已重新提交审核")
    }

    /**
     * 更新视频信息
     */
    @Operation(summary = "更新视频信息", description = "更新视频标题和描述")
    @PutMapping("/{videoId}")
    fun updateVideoInfo(
        @RequestAttribute("userId") userId: Long,
        @Parameter(description = "视频ID") @PathVariable("videoId") videoId: Long,
        @Parameter(description = "视频标题") @RequestParam("title") title: String,
        @Parameter(description = "视频描述") @RequestParam("description") description: String
    ): ApiResponse<VideoDetailDto> {
        logger.info("Update video info request: userId=$userId, videoId=$videoId, title=$title")

        val result = videoService.updateVideoInfo(userId, videoId, title, description)
        return ApiResponse.success(result, "视频信息更新成功")
    }

    /**
     * 更新视频隐私设置
     */
    @Operation(summary = "更新视频隐私设置", description = "更新视频的隐私设置")
    @PutMapping("/{videoId}/privacy")
    fun updateVideoPrivacy(
        @RequestAttribute("userId") userId: Long,
        @Parameter(description = "视频ID") @PathVariable("videoId") videoId: Long,
        @Parameter(description = "隐私设置 0-公开 1-私密") @RequestParam("privacy") privacy: Int
    ): ApiResponse<VideoDetailDto> {
        logger.info("Update video privacy request: userId=$userId, videoId=$videoId, privacy=$privacy")

        val result = videoService.updateVideoPrivacy(userId, videoId, privacy)
        return ApiResponse.success(result, "隐私设置更新成功")
    }

    /**
     * 获取用户视频列表
     */
    @Operation(summary = "获取用户视频列表", description = "获取指定用户发布的视频列表")
    @GetMapping("/users/{userId}")
    fun getUserVideos(
        @Parameter(description = "用户ID") @PathVariable("userId") userId: Long,
        @RequestParam("page") page: Int = 1,
        @RequestParam("page_size") pageSize: Int = 10,
        @RequestAttribute("userId", required = false) currentUserId: Long?
    ): ApiResponse<VideoListResult> {
        logger.info("Get user videos: userId=$userId, page=$page, pageSize=$pageSize")

        val result = videoService.getUserVideos(userId, page, pageSize, currentUserId)
        return ApiResponse.success(result)
    }

    /**
     * 获取当前用户的视频列表
     */
    @Operation(summary = "获取当前用户视频列表", description = "获取当前登录用户发布的视频列表")
    @GetMapping("/my")
    fun getMyVideos(
        @RequestAttribute("userId") userId: Long,
        @RequestParam("page") page: Int = 1,
        @RequestParam("page_size") pageSize: Int = 10
    ): ApiResponse<VideoListResult> {
        logger.info("Get my videos: userId=$userId, page=$page, pageSize=$pageSize")

        val result = videoService.getMyVideos(userId, page, pageSize)
        return ApiResponse.success(result)
    }

    /**
     * 获取用户已审核通过的视频列表（作品Tab）
     */
    @Operation(summary = "获取作品视频列表", description = "获取用户已审核通过且未删除的视频列表")
    @GetMapping("/works")
    fun getApprovedVideos(
        @RequestAttribute("userId", required = false) userId: Long?,
        @RequestParam("page") page: Int = 1,
        @RequestParam("page_size") pageSize: Int = 10
    ): ApiResponse<VideoListResult> {
        logger.info("Get approved videos: userId=$userId, page=$page, pageSize=$pageSize")

        val result = videoService.getApprovedVideos(userId ?: 0L, page, pageSize)
        return ApiResponse.success(result)
    }

    /**
     * 获取待审核或审核被拒绝的视频列表（审核Tab）
     */
    @Operation(summary = "获取审核视频列表", description = "获取待审核或审核被拒绝的视频列表")
    @GetMapping("/audit")
    fun getPendingOrRejectedVideos(
        @RequestParam("page") page: Int = 1,
        @RequestParam("page_size") pageSize: Int = 10
    ): ApiResponse<VideoListResult> {
        logger.info("Get pending/rejected videos: page=$page, pageSize=$pageSize")

        val result = videoService.getPendingOrRejectedVideos(page, pageSize)
        return ApiResponse.success(result)
    }

    /**
     * 获取用户收藏的视频列表（收藏Tab）
     */
    @Operation(summary = "获取收藏视频列表", description = "获取当前用户收藏的视频列表")
    @GetMapping("/collections")
    fun getCollectedVideos(
        @RequestAttribute("userId") userId: Long,
        @RequestParam("page") page: Int = 1,
        @RequestParam("page_size") pageSize: Int = 10
    ): ApiResponse<VideoListResult> {
        logger.info("Get collected videos: userId=$userId, page=$page, pageSize=$pageSize")

        val result = videoService.getCollectedVideos(userId, page, pageSize)
        return ApiResponse.success(result)
    }

    /**
     * 获取用户点赞的视频列表（喜欢Tab）
     */
    @Operation(summary = "获取点赞视频列表", description = "获取当前用户点赞的视频列表")
    @GetMapping("/likes")
    fun getLikedVideos(
        @RequestAttribute("userId") userId: Long,
        @RequestParam("page") page: Int = 1,
        @RequestParam("page_size") pageSize: Int = 10
    ): ApiResponse<VideoListResult> {
        logger.info("Get liked videos: userId=$userId, page=$page, pageSize=$pageSize")

        val result = videoService.getLikedVideos(userId, page, pageSize)
        return ApiResponse.success(result)
    }

    /**
     * 搜索视频
     */
    @Operation(summary = "搜索视频", description = "根据关键词搜索视频")
    @GetMapping("/search")
    fun searchVideos(
        @Parameter(description = "搜索关键词") @RequestParam("keyword") keyword: String,
        @RequestParam("page") page: Int = 1,
        @RequestParam("page_size") pageSize: Int = 10
    ): ApiResponse<VideoListResult> {
        logger.info("Search videos: keyword=$keyword, page=$page, pageSize=$pageSize")

        val result = videoService.searchVideos(keyword, page, pageSize)
        return ApiResponse.success(result)
    }

    /**
     * 根据标签获取视频
     */
    @Operation(summary = "根据标签获取视频", description = "根据标签获取相关视频")
    @GetMapping("/tags/{tag}")
    fun getVideosByTag(
        @Parameter(description = "标签") @PathVariable("tag") tag: String,
        @RequestParam("page") page: Int = 1,
        @RequestParam("page_size") pageSize: Int = 10
    ): ApiResponse<VideoListResult> {
        logger.info("Get videos by tag: tag=$tag, page=$page, pageSize=$pageSize")

        val result = videoService.getVideosByTag(tag, page, pageSize)
        return ApiResponse.success(result)
    }

    /**
     * 记录观看行为
     */
    @Operation(summary = "记录观看", description = "记录用户观看视频的行为")
    @PostMapping("/{videoId}/watch")
    fun recordWatch(
        @Parameter(description = "视频ID") @PathVariable("videoId") videoId: Long,
        @RequestBody request: WatchHistoryRequest,
        @RequestAttribute("userId", required = false) userId: Long?
    ): ApiResponse<Any> {
        logger.info("Record watch: videoId=$videoId, watchTime=${request.watchTime}, isCompleted=${request.isCompleted}")

        // 递增观看次数
        videoService.incrementViewCount(videoId)

        // 保存观看记录到数据库
        if (userId != null && userId > 0) {
            videoService.saveWatchRecord(userId, videoId, request.watchTime, request.isCompleted)
        }

        return ApiResponse.success(message = "观看记录成功")
    }

/**
 * 批量获取视频信息（内部接口）
 */
@Operation(summary = "批量获取视频", description = "根据视频ID列表批量获取视频信息")
@PostMapping("/batch")
fun getVideosByIds(
    @RequestBody request: List<Long>
): ApiResponse<List<VideoDto>> {
    logger.info("Get videos by ids: ${request.size} videos")

    val result = videoService.getVideosByIds(request)
    return ApiResponse.success(result)
}

/**
 * 分片上传 - 初始化
 */
@Operation(summary = "分片上传初始化", description = "初始化分片上传任务")
@PostMapping("/upload/init")
fun initChunkUpload(
    @RequestAttribute("userId") userId: Long,
    @RequestParam("file_name") fileName: String,
    @RequestParam("file_hash") fileHash: String?,
    @RequestParam("file_size") fileSize: Long,
    @RequestParam("chunk_size") chunkSize: Int,
    @RequestParam("title") title: String?,
    @RequestParam("description") description: String?,
    @RequestParam("tags") tags: String?,
    @RequestParam("privacy") privacy: Int = 0,
    @RequestParam("duration") duration: Long = 0,
    @RequestParam("width") width: Int = 0,
    @RequestParam("height") height: Int = 0,
    @RequestParam("fps") fps: Int = 0,
    @RequestParam("bitrate") bitrate: Long = 0,
    @RequestParam("format") format: String = "mp4"
): ApiResponse<ChunkUploadInitResponse> {
    logger.info("Init chunk upload: userId=$userId, fileName=$fileName, fileHash=$fileHash, fileSize=$fileSize, chunkSize=$chunkSize")

    val request = ChunkUploadInitRequest(
        fileName = fileName,
        fileHash = fileHash,
        fileSize = fileSize,
        chunkSize = chunkSize,
        title = title,
        description = description,
        tags = tags,
        privacy = privacy,
        duration = duration,
        width = width,
        height = height,
        fps = fps,
        bitrate = bitrate,
        format = format
    )

    val result = videoService.initChunkUpload(userId, request)
    return ApiResponse.success(result)
}

/**
 * 分片上传 - 上传分片
 */
@Operation(summary = "上传分片", description = "上传视频分片")
@PostMapping("/upload/chunk")
fun uploadChunk(
    @RequestParam("upload_id") uploadId: String,
    @RequestParam("chunk_index") chunkIndex: Int,
    @RequestParam("chunk") chunk: MultipartFile
): ApiResponse<ChunkUploadResponse> {
    logger.info("Upload chunk: uploadId=$uploadId, chunkIndex=$chunkIndex, chunkSize=${chunk.size}")

    val result = videoService.uploadChunk(uploadId, chunkIndex, chunk)
    return ApiResponse.success(result)
}

/**
 * 分片上传 - 完成上传
 */
@Operation(summary = "完成分片上传", description = "完成分片上传并创建视频")
@PostMapping("/upload/complete")
fun completeChunkUpload(
    @RequestAttribute("userId") userId: Long,
    @RequestParam("upload_id") uploadId: String
): ApiResponse<ChunkUploadCompleteResponse> {
    logger.info("Complete chunk upload: uploadId=$uploadId")

    val result = videoService.completeChunkUpload(userId, uploadId)
    val message = if (result.missingChunks != null) {
        "分片上传不完整，需要继续上传: ${result.missingChunks}"
    } else {
        "视频上传成功"
    }
    return ApiResponse.success(result, message)
}

/**
 * 分片上传 - 获取已上传的分片列表
 */
@Operation(summary = "获取已上传分片", description = "获取已上传的分片列表")
@GetMapping("/upload/chunks")
fun getUploadedChunks(
    @RequestParam("upload_id") uploadId: String
): ApiResponse<UploadedChunksResponse> {
    logger.info("Get uploaded chunks: uploadId=$uploadId")

    val result = videoService.getUploadedChunks(uploadId)
    return ApiResponse.success(result)
}

/**
 * 检查是否可以恢复上传（通过视频哈希值）
 */
@Operation(summary = "检查断点续传", description = "通过视频哈希值检查是否有未完成的上传")
@GetMapping("/upload/check")
fun checkResume(
    @RequestParam("file_hash") fileHash: String,
    @RequestParam("file_size") fileSize: Long? = null
): ApiResponse<CheckResumeResponse> {
    logger.info("Check resume: fileHash=$fileHash, fileSize=$fileSize")

    val result = videoService.checkResumeByHash(fileHash, fileSize)
    return ApiResponse.success(result)
}

/**
 * 获取用户观看历史
 */
@Operation(summary = "获取观看历史", description = "获取当前用户的观看历史记录")
@GetMapping("/history")
fun getWatchHistory(
    @RequestAttribute("userId") userId: Long,
    @RequestParam("page") page: Int = 1,
    @RequestParam("page_size") pageSize: Int = 15
): WatchHistoryResponse {
    logger.info("Get watch history: userId=$userId, page=$page, pageSize=$pageSize")

    val result = videoService.getWatchHistory(userId, page, pageSize)
    return result
}

    /**
     * 获取常访的人列表
     * 从观看历史中获取用户访问过的创作者，按访问次数从高到低排序
     */
    @Operation(summary = "获取常访的人", description = "获取观看历史中访问过的用户列表，按访问次数排序")
    @GetMapping("/visited-users")
    fun getVisitedUsers(
        @RequestAttribute("userId") userId: Long
    ): VisitedUsersResponse {
        logger.info("Get visited users: userId=$userId")

        val result = videoService.getVisitedUsers(userId)
        return result
    }

    // ============ 评论相关接口 ============

    /**
     * 获取视频评论列表
     * 返回顶级评论及其子评论（回复）
     */
    @Operation(summary = "获取视频评论列表", description = "获取指定视频的评论列表，包含回复")
    @GetMapping("/{videoId}/comments")
    fun getComments(
        @Parameter(description = "视频ID") @PathVariable("videoId") videoId: Long,
        @Parameter(description = "页码") @RequestParam("page") page: Int = 1,
        @Parameter(description = "每页数量") @RequestParam("page_size") pageSize: Int = 10,
        @RequestAttribute("userId", required = false) currentUserId: Long?
    ): ApiResponse<CommentListData> {
        logger.info("Get comments: videoId=$videoId, page=$page, pageSize=$pageSize, currentUserId=$currentUserId")

        val result = videoService.getComments(videoId, page, pageSize, currentUserId)
        return ApiResponse.success(result)
    }

    /**
     * 添加评论
     * 可以添加顶级评论或回复评论
     */
    @Operation(summary = "添加评论", description = "为视频添加评论或回复")
    @PostMapping("/{videoId}/comments")
    fun addComment(
        @RequestAttribute("userId") userId: Long,
        @Parameter(description = "视频ID") @PathVariable("videoId") videoId: Long,
        @RequestBody request: CommentAddRequest
    ): ApiResponse<CommentAddResult> {
        logger.info("Add comment: videoId=$videoId, userId=$userId, content=${request.content}, parentId=${request.parent_id}, replyToUserId=${request.reply_to_user_id}")

        val result = videoService.addComment(
            videoId = videoId,
            userId = userId,
            content = request.content,
            parentId = request.parent_id,
            replyToUserId = request.reply_to_user_id
        )
        return ApiResponse.success(result, "评论发送成功")
    }

    /**
     * 删除评论
     */
    @Operation(summary = "删除评论", description = "删除当前用户的评论")
    @DeleteMapping("/comments/{commentId}")
    fun deleteComment(
        @RequestAttribute("userId") userId: Long,
        @Parameter(description = "评论ID") @PathVariable("commentId") commentId: Long
    ): ApiResponse<Any> {
        logger.info("Delete comment: commentId=$commentId, userId=$userId")

        videoService.deleteComment(commentId, userId)
        return ApiResponse.success(message = "评论删除成功")
    }

    /**
     * 点赞评论
     */
    @Operation(summary = "点赞评论", description = "点赞指定评论")
    @PostMapping("/comments/{commentId}/like")
    fun likeComment(
        @RequestAttribute("userId") userId: Long,
        @Parameter(description = "评论ID") @PathVariable("commentId") commentId: Long
    ): ApiResponse<Any> {
        logger.info("Like comment: commentId=$commentId, userId=$userId")

        videoService.likeComment(commentId, userId)
        return ApiResponse.success(message = "点赞成功")
    }

    /**
     * 取消点赞评论
     */
    @Operation(summary = "取消点赞评论", description = "取消点赞指定评论")
    @DeleteMapping("/comments/{commentId}/like")
    fun unlikeComment(
        @RequestAttribute("userId") userId: Long,
        @Parameter(description = "评论ID") @PathVariable("commentId") commentId: Long
    ): ApiResponse<Any> {
        logger.info("Unlike comment: commentId=$commentId, userId=$userId")

        videoService.unlikeComment(commentId, userId)
        return ApiResponse.success(message = "取消点赞成功")
    }
}
