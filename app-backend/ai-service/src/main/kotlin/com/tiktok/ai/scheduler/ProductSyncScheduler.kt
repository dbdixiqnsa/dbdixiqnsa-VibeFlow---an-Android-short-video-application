package com.tiktok.ai.scheduler

import com.tiktok.ai.service.ProductSyncService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

@Component
class ProductSyncScheduler(
    private val productSyncService: ProductSyncService,
    @Value("\${elasticsearch.enabled:true}") private val esEnabled: Boolean
) {
    private val logger = LoggerFactory.getLogger(ProductSyncScheduler::class.java)
    private val scope = CoroutineScope(Dispatchers.IO)

    @EventListener(ApplicationReadyEvent::class)
    fun onApplicationReady() {
        if (!esEnabled) {
            logger.info("Elasticsearch sync is disabled")
            return
        }
        // 应用启动后执行一次全量同步
        scope.launch {
            logger.info("Application started, running initial full sync...")
            productSyncService.fullSync()
        }
    }

    /**
     * 定时全量同步 - 每小时执行一次
     */
    @Scheduled(cron = "0 0 * * * *")
    fun scheduledFullSync() {
        if (!esEnabled) return
        scope.launch {
            try {
                val result = productSyncService.fullSync()
                logger.info("Scheduled full sync completed: ${result.message}")
            } catch (e: Exception) {
                logger.error("Scheduled full sync failed", e)
            }
        }
    }

    /**
     * 定时增量同步 - 每5分钟执行一次
     */
    @Scheduled(cron = "0 */5 * * * *")
    fun scheduledIncrementalSync() {
        if (!esEnabled) return
        scope.launch {
            try {
                val result = productSyncService.incrementalSync()
                logger.info("Scheduled incremental sync completed: ${result.message}")
            } catch (e: Exception) {
                logger.error("Scheduled incremental sync failed", e)
            }
        }
    }
}
