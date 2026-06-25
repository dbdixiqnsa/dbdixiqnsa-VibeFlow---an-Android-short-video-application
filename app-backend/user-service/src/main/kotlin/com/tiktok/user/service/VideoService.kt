package com.tiktok.user.service

import com.tiktok.user.dto.*
import org.springframework.web.multipart.MultipartFile

/**
 * 视频服务接口
 */
interface IVideoService {

    /**
     * 上传视频
     */
    fun uploadVideo(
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
    ): VideoUploadResult

    /**
     * 获取视频详情
     */
    fun getVideoDetail(videoId: Long, currentUserId: Long?): VideoDetailDto

    /**
     * 获取视频详情（简单版，不查询用户相关的点赞、收藏、关注状态，用于快速判断视频是否可用）
     */
    fun getVideoDetailSimple(videoId: Long): VideoDetailDto

    /**
     * 批量获取视频简单信息
     */
    fun getVideoBatchSimple(videoIds: List<Long>): List<VideoSimpleDto>

    /**
     * 获取视频列表（推荐）
     */
    fun getVideoList(page: Int = 1, pageSize: Int = 10, currentUserId: Long? = null): VideoListResult

    /**
     * 获取用户的视频列表
     */
    fun getUserVideos(userId: Long, page: Int = 1, pageSize: Int = 10, currentUserId: Long? = null): VideoListResult

    /**
     * 获取当前用户的视频列表
     */
    fun getMyVideos(userId: Long, page: Int = 1, pageSize: Int = 10): VideoListResult

    /**
     * 删除视频
     */
    fun deleteVideo(userId: Long, videoId: Long)

    /**
     * 搜索视频
     */
    fun searchVideos(keyword: String, page: Int = 1, pageSize: Int = 10): VideoListResult

    /**
     * 根据标签获取视频
     */
    fun getVideosByTag(tag: String, page: Int = 1, pageSize: Int = 10): VideoListResult

    /**
     * 批量获取视频信息
     */
    fun getVideosByIds(videoIds: List<Long>): List<VideoDto>

    /**
     * 递增观看次数
     */
    fun incrementViewCount(videoId: Long)

    /**
     * 保存观看记录
     * @param userId 用户ID
     * @param videoId 视频ID
     * @param watchDuration 观看时长（秒）
     * @param isCompleted 是否看完
     */
    fun saveWatchRecord(userId: Long, videoId: Long, watchDuration: Int, isCompleted: Boolean)

    /**
     * 递增点赞次数
     */
    fun incrementLikeCount(videoId: Long)

    /**
     * 递减点赞次数
     */
    fun decrementLikeCount(videoId: Long)

    /**
     * 递增评论次数
     */
    fun incrementCommentCount(videoId: Long)

    /**
     * 递减评论次数
     */
    fun decrementCommentCount(videoId: Long)

    /**
     * 更新视频信息
     */
    fun updateVideoInfo(userId: Long, videoId: Long, title: String, description: String): VideoDetailDto

    /**
     * 更新视频隐私设置
     */
    fun updateVideoPrivacy(userId: Long, videoId: Long, privacy: Int): VideoDetailDto

    /**
     * 分片上传 - 初始化
     */
    fun initChunkUpload(
        userId: Long,
        request: ChunkUploadInitRequest
    ): ChunkUploadInitResponse

    /**
     * 分片上传 - 上传分片
     */
    fun uploadChunk(
        uploadId: String,
        chunkIndex: Int,
        chunk: MultipartFile
    ): ChunkUploadResponse

    /**
     * 分片上传 - 完成上传
     */
    fun completeChunkUpload(
        userId: Long,
        uploadId: String
    ): ChunkUploadCompleteResponse

    /**
     * 分片上传 - 获取已上传的分片列表
     */
    fun getUploadedChunks(uploadId: String): UploadedChunksResponse

    /**
     * 通过哈希值检查是否可以恢复上传
     */
    fun checkResumeByHash(fileHash: String, fileSize: Long? = null): CheckResumeResponse

    /**
     * 获取用户已审核通过的视频列表（作品Tab）
     * status = 2 (已完成) AND audit_status = 2 (通过) AND status != 4 (未删除)
     */
    fun getApprovedVideos(userId: Long, page: Int = 1, pageSize: Int = 10): VideoListResult

    /**
     * 获取待审核或审核被拒绝的视频列表（审核Tab）
     * audit_status = 0 (待审核) OR audit_status = 3 (拒绝)
     */
    fun getPendingOrRejectedVideos(page: Int = 1, pageSize: Int = 10): VideoListResult

    /**
     * 获取用户点赞的视频列表（喜欢Tab）
     */
    fun getLikedVideos(userId: Long, page: Int = 1, pageSize: Int = 10): VideoListResult

    /**
     * 获取用户收藏的视频列表（收藏Tab）
     */
    fun getCollectedVideos(userId: Long, page: Int = 1, pageSize: Int = 10): VideoListResult

    /**
     * 重新提交视频审核（视频被拒绝后）
     * 将视频状态改为待审核，审核类型改为复查
     */
    fun resubmitForReview(userId: Long, videoId: Long): VideoDetailDto

    /**
     * 获取用户观看历史
     * @param userId 用户ID
     * @param page 页码
     * @param pageSize 每页数量
     * @return 观看历史列表
     */
    fun getWatchHistory(userId: Long, page: Int = 1, pageSize: Int = 15): WatchHistoryResponse

    /**
     * 获取常访的人列表
     * 从观看历史中获取用户访问过的创作者，按访问次数从高到低排序
     * @param userId 当前用户ID
     * @return 常访的用户列表
     */
    fun getVisitedUsers(userId: Long): VisitedUsersResponse

    // ============ 评论相关方法 ============

    /**
     * 获取视频的评论列表
     * @param videoId 视频ID
     * @param page 页码（从1开始）
     * @param pageSize 每页数量
     * @param currentUserId 当前用户ID（用于查询点赞状态，可为null）
     * @return 评论列表数据
     */
    fun getComments(videoId: Long, page: Int, pageSize: Int, currentUserId: Long?): CommentListData

    /**
     * 添加评论
     * @param videoId 视频ID
     * @param userId 评论用户ID
     * @param content 评论内容
     * @param parentId 父评论ID（0表示顶级评论）
     * @param replyToUserId 回复目标用户ID（0表示不是回复）
     * @return 评论添加结果
     */
    fun addComment(videoId: Long, userId: Long, content: String, parentId: Long, replyToUserId: Long): CommentAddResult

    /**
     * 删除评论（软删除）
     * @param commentId 评论ID
     * @param userId 操作用户ID（用于验证权限）
     * @return 是否删除成功
     */
    fun deleteComment(commentId: Long, userId: Long): Boolean

    /**
     * 点赞评论
     * @param commentId 评论ID
     * @param userId 用户ID
     * @return 是否点赞成功
     */
    fun likeComment(commentId: Long, userId: Long): Boolean

    /**
     * 取消点赞评论
     * @param commentId 评论ID
     * @param userId 用户ID
     * @return 是否取消成功
     */
    fun unlikeComment(commentId: Long, userId: Long): Boolean
}
