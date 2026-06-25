package com.tiktok.user.scheduler

import com.tiktok.user.document.VideoDocument
import com.tiktok.user.entity.Video
import com.tiktok.user.repository.UserRepository
import com.tiktok.user.repository.VideoRepository
import com.tiktok.user.service.ElasticsearchService
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import javax.annotation.PostConstruct
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Elasticsearch 视频数据同步调度器
 * 负责将 MySQL 中的视频数据同步到 Elasticsearch
 */
@Component
@EnableScheduling
open class ElasticsearchSyncScheduler {

    private val logger = LoggerFactory.getLogger(ElasticsearchSyncScheduler::class.java)

    @Autowired
    private lateinit var videoRepository: VideoRepository

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var elasticsearchService: ElasticsearchService

    @Value("\${elasticsearch.sync.batch-size:500}")
    private var batchSize: Int = 500

    @Value("\${elasticsearch.sync.incremental-interval:600000}")
    private var incrementalInterval: Long = 600000

    private var lastSyncTime: LocalDateTime = LocalDateTime.now().minusDays(1)
    private val isSyncing = AtomicBoolean(false)

    companion object {
        private const val PAGE_SIZE = 500
    }

    /**
     * 应用启动时执行一次全量同步
     */
    @PostConstruct
    fun onApplicationStart() {
        logger.info("Scheduling initial full sync on application startup")
        // 延迟执行，等待服务完全启动
        Thread {
            try {
                Thread.sleep(30000) // 等待30秒
                fullSync()
            } catch (e: InterruptedException) {
                logger.warn("Initial sync was interrupted")
                Thread.currentThread().interrupt()
            }
        }.start()
    }

    /**
     * 增量同步 - 每10分钟执行一次
     * 同步最近更新过的视频
     */
    @Scheduled(fixedRateString = "\${elasticsearch.sync.incremental-interval:600000}")
    fun incrementalSync() {
        if (isSyncing.get()) {
            logger.info("Sync is already in progress, skipping this run")
            return
        }

        if (!elasticsearchService.getDocumentCount().let { it > 0 }) {
            logger.info("Index is empty, performing full sync instead")
            fullSync()
            return
        }

        isSyncing.set(true)
        val startTime = System.currentTimeMillis()
        val syncTime = lastSyncTime

        try {
            logger.info("Starting incremental sync for videos updated after: $syncTime")

            var totalSynced = 0
            var pageNum = 0
            var hasMore = true

            while (hasMore) {
                val pageable = PageRequest.of(pageNum, PAGE_SIZE)
                val videoPage: Page<Video> = videoRepository.findByUpdatedAtAfter(syncTime, pageable)

                if (videoPage.content.isEmpty()) {
                    hasMore = false
                    break
                }

                val documents = videoPage.content.mapNotNull { video ->
                    try {
                        val nickname = getNickname(video.userId)
                        VideoDocument.fromVideo(video, nickname)
                    } catch (e: Exception) {
                        logger.warn("Failed to get nickname for user ${video.userId}", e)
                        null
                    }
                }

                if (documents.isNotEmpty()) {
                    val indexed = elasticsearchService.bulkIndexVideos(documents)
                    totalSynced += indexed
                }

                hasMore = videoPage.hasNext()
                pageNum++
            }

            lastSyncTime = LocalDateTime.now()
            val duration = System.currentTimeMillis() - startTime
            logger.info("Incremental sync completed: synced=$totalSynced videos, duration=${duration}ms")
        } catch (e: Exception) {
            logger.error("Incremental sync failed", e)
        } finally {
            isSyncing.set(false)
        }
    }

    /**
     * 全量同步 - 每天凌晨2点执行
     */
    @Scheduled(cron = "0 0 2 * * ?")
    fun scheduledFullSync() {
        logger.info("Starting scheduled full sync")
        fullSync()
    }

    /**
     * 执行全量同步
     */
    fun fullSync(): Int {
        if (isSyncing.get()) {
            logger.info("Sync is already in progress")
            return 0
        }

        isSyncing.set(true)
        val startTime = System.currentTimeMillis()

        try {
            logger.info("Starting full sync of all approved videos to Elasticsearch")

            var totalSynced = 0
            var pageNum = 0
            var hasMore = true

            while (hasMore) {
                val pageable = PageRequest.of(pageNum, PAGE_SIZE)
                val videoPage: Page<Video> = videoRepository.findApprovedPublicVideosForSync(pageable)

                if (videoPage.content.isEmpty()) {
                    hasMore = false
                    break
                }

                val documents = videoPage.content.mapNotNull { video ->
                    try {
                        val nickname = getNickname(video.userId)
                        VideoDocument.fromVideo(video, nickname)
                    } catch (e: Exception) {
                        logger.warn("Failed to get nickname for user ${video.userId}", e)
                        null
                    }
                }

                if (documents.isNotEmpty()) {
                    val indexed = elasticsearchService.bulkIndexVideos(documents)
                    totalSynced += indexed
                    logger.debug("Synced page $pageNum: ${documents.size} videos")
                }

                hasMore = videoPage.hasNext()
                pageNum++
            }

            lastSyncTime = LocalDateTime.now()
            val duration = System.currentTimeMillis() - startTime
            logger.info("Full sync completed: synced=$totalSynced videos, duration=${duration}ms, pages=$pageNum")

            return totalSynced
        } catch (e: Exception) {
            logger.error("Full sync failed", e)
            return 0
        } finally {
            isSyncing.set(false)
        }
    }

    /**
     * 手动触发同步（用于测试或管理接口）
     */
    fun triggerSync(): Map<String, Any> {
        logger.info("Manual sync triggered")
        val startTime = System.currentTimeMillis()
        val beforeCount = elasticsearchService.getDocumentCount()
        val synced = fullSync()
        val afterCount = elasticsearchService.getDocumentCount()

        return mapOf(
            "synced" to synced,
            "beforeCount" to beforeCount,
            "afterCount" to afterCount,
            "duration" to (System.currentTimeMillis() - startTime)
        )
    }

    /**
     * 获取用户昵称
     */
    private fun getNickname(userId: Long): String {
        return try {
            userRepository.findById(userId).orElse(null)?.nickname ?: "未知用户"
        } catch (e: Exception) {
            logger.warn("Failed to get user nickname for userId=$userId", e)
            "未知用户"
        }
    }
}
