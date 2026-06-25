package com.tiktok.ai.service

import com.tiktok.ai.entity.Product
import com.tiktok.ai.entity.ProductDocument
import com.tiktok.ai.repository.ProductElasticsearchRepository
import com.tiktok.ai.repository.ProductRepository
import org.slf4j.LoggerFactory
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import java.time.format.DateTimeFormatter

@Service
class ProductSyncService(
    private val productRepository: ProductRepository,
    private val productEsRepository: ProductElasticsearchRepository,
    private val mallDataService: MallDataService
) {
    private val logger = LoggerFactory.getLogger(ProductSyncService::class.java)
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

    /**
     * 全量同步：将所有上架商品同步到 Elasticsearch
     */
    fun fullSync(): SyncResult {
        logger.info("Starting full product sync to Elasticsearch...")
        val startTime = System.currentTimeMillis()

        // 分页获取所有上架商品
        var pageNum = 0
        val pageSize = 500
        var totalSynced = 0
        var hasMore = true

        while (hasMore) {
            val products = productRepository.findAllActive(PageRequest.of(pageNum, pageSize)).content
            if (products.isEmpty()) {
                hasMore = false
                break
            }

            val docs = products.mapNotNull { product ->
                try {
                    toDocument(product)
                } catch (e: Exception) {
                    logger.warn("Failed to convert product ${product.id} to document", e)
                    null
                }
            }

            if (docs.isNotEmpty()) {
                val synced = productEsRepository.bulkIndex(docs)
                totalSynced += synced
            }

            pageNum++
            hasMore = products.size == pageSize
        }

        val elapsed = System.currentTimeMillis() - startTime
        val result = SyncResult(
            success = true,
            totalSynced = totalSynced,
            elapsedMs = elapsed,
            message = "全量同步完成，共同步 $totalSynced 个商品，耗时 ${elapsed}ms"
        )
        logger.info(result.message)
        return result
    }

    /**
     * 增量同步：同步所有上架商品
     */
    fun incrementalSync(): SyncResult {
        logger.info("Starting incremental product sync...")
        val startTime = System.currentTimeMillis()

        return try {
            val products = productRepository.findAllActive(PageRequest.of(0, 1000)).content

            val docs = products.mapNotNull { product ->
                try {
                    toDocument(product)
                } catch (e: Exception) {
                    null
                }
            }

            val synced = if (docs.isNotEmpty()) productEsRepository.bulkIndex(docs) else 0
            val elapsed = System.currentTimeMillis() - startTime

            SyncResult(
                success = true,
                totalSynced = synced,
                elapsedMs = elapsed,
                message = "增量同步完成，同步 $synced 个商品，耗时 ${elapsed}ms"
            )
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - startTime
            logger.error("Incremental sync failed", e)
            SyncResult(success = false, totalSynced = 0, elapsedMs = elapsed, message = "增量同步失败: ${e.message}")
        }
    }

    /**
     * 索引单个商品
     */
    fun syncProduct(productId: Long): Boolean {
        val product = productRepository.findById(productId).orElse(null) ?: return false
        return try {
            if (product.isActive && !product.isDeleted) {
                productEsRepository.indexProduct(toDocument(product))
            } else {
                productEsRepository.deleteProduct(productId)
            }
        } catch (e: Exception) {
            logger.error("Failed to sync product $productId", e)
            false
        }
    }

    /**
     * 删除商品索引
     */
    fun removeProduct(productId: Long): Boolean {
        return productEsRepository.deleteProduct(productId)
    }

    private fun toDocument(product: Product): ProductDocument {
        val storeName = try {
            mallDataService.getStoreName(product.storeId)
        } catch (e: Exception) {
            null
        }

        return ProductDocument(
            id = product.id,
            title = product.title,
            subtitle = product.subtitle,
            description = product.description,
            brand = product.brand,
            categoryId = product.categoryId,
            storeId = product.storeId,
            storeName = storeName,
            basePrice = product.basePrice.toString(),
            sales = product.sales,
            isActive = product.isActive && !product.isDeleted,
            createdAt = product.createdAt.format(dateFormatter),
            updatedAt = product.updatedAt.format(dateFormatter)
        )
    }
}

data class SyncResult(
    val success: Boolean,
    val totalSynced: Int,
    val elapsedMs: Long,
    val message: String
)
