package com.tiktok.ai.service

import com.tiktok.ai.entity.Category
import com.tiktok.ai.entity.Product
import com.tiktok.ai.entity.ProductDocument
import com.tiktok.ai.entity.ProductImage
import com.tiktok.ai.entity.ProductSku
import com.tiktok.ai.entity.Store
import com.tiktok.ai.repository.CategoryRepository
import com.tiktok.ai.repository.ProductElasticsearchRepository
import com.tiktok.ai.repository.ProductImageRepository
import com.tiktok.ai.repository.ProductRepository
import com.tiktok.ai.repository.ProductSkuRepository
import com.tiktok.ai.repository.StoreRepository
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service

/**
 * 直接查询数据库的服务，用于AI函数调用
 */
@Service
class MallDataService(
    private val productRepository: ProductRepository,
    private val storeRepository: StoreRepository,
    private val categoryRepository: CategoryRepository,
    private val productImageRepository: ProductImageRepository,
    private val productSkuRepository: ProductSkuRepository,
    private val productEsRepository: ProductElasticsearchRepository?
) {
    /**
     * 获取推荐商品（随机推荐）
     */
    fun getRecommendProducts(limit: Int = 10): List<Product> {
        // 先获取足够的商品，然后随机打乱
        val allProducts = productRepository.findAllActive(PageRequest.of(0, 1000)).content
        return allProducts.shuffled().take(limit)
    }

    /**
     * 搜索商品 - 优先使用 Elasticsearch 全文搜索，fallback 到数据库 LIKE 查询
     */
    fun searchProducts(keyword: String, limit: Int = 10): List<Product> {
        // 优先尝试 ES 搜索（支持中文分词）
        productEsRepository?.let { esRepo ->
            try {
                val esResults = esRepo.search(keyword, limit)
                if (esResults.isNotEmpty()) {
                    // ES 搜索成功，将 ES 结果转换回 Product
                    val ids = esResults.map { it.id }
                    return productRepository.findAllById(ids).filter { it.isActive && !it.isDeleted }
                }
            } catch (e: Exception) {
                // ES 搜索失败，降级到数据库
            }
        }
        // Fallback：使用数据库 LIKE 查询
        val page = productRepository.searchByKeyword(keyword, PageRequest.of(0, limit))
        return page.content
    }

    /**
     * 使用 Elasticsearch 搜索商品（返回 ProductDocument）
     */
    fun esSearchProducts(keyword: String, limit: Int = 10): List<ProductDocument> {
        return productEsRepository?.search(keyword, limit) ?: emptyList()
    }

    /**
     * 获取推荐商家
     */
    fun getRecommendStores(limit: Int = 10): List<Store> {
        val page = storeRepository.findActiveStores(PageRequest.of(0, limit))
        return page.content
    }

    /**
     * 搜索商家
     */
    fun searchStores(keyword: String, limit: Int = 10): List<Store> {
        val page = storeRepository.searchByKeyword(keyword, PageRequest.of(0, limit))
        return page.content
    }

    /**
     * 获取所有分类
     */
    fun getAllCategories(limit: Int = 20): List<Category> {
        val page = categoryRepository.findAllActiveCategories(PageRequest.of(0, limit))
        return page.content
    }

    /**
     * 搜索分类
     */
    fun searchCategories(keyword: String, limit: Int = 20): List<Category> {
        val page = categoryRepository.searchByKeyword(keyword, PageRequest.of(0, limit))
        return page.content
    }

    /**
     * 获取商品的封面图片URL
     */
    fun getProductCoverImage(productId: Long): String? {
        val images = productImageRepository.findByProductIdOrderBySortOrderAsc(productId)
        return images.firstOrNull()?.url
    }

    /**
     * 获取商品的SKU列表
     */
    fun getProductSkus(productId: Long): List<ProductSku> {
        return productSkuRepository.findByProductId(productId)
    }

    /**
     * 获取商品的最低价格（优先使用SKU价格，如果没有SKU则使用商品默认价格）
     */
    fun getProductPrice(product: Product): String {
        val skus = productSkuRepository.findByProductId(product.id)
        return if (skus.isNotEmpty()) {
            // 使用最低的SKU价格
            skus.minOfOrNull { it.price.toString() } ?: product.basePrice.toString()
        } else {
            product.basePrice.toString()
        }
    }

    /**
     * 根据店铺ID获取店铺信息
     */
    fun getStoreById(storeId: Long): Store? {
        return storeRepository.findById(storeId).orElse(null)
    }

    /**
     * 根据店铺ID获取店铺名称
     */
    fun getStoreName(storeId: Long): String {
        val store = getStoreById(storeId)
        return store?.name ?: "店铺"
    }

    /**
     * 根据商品ID获取商品详情
     */
    fun getProductById(productId: Long): Product? {
        return productRepository.findById(productId).orElse(null)
    }

    /**
     * 获取所有商品（标题、描述、ID）
     * 用于AI工具 listAllProducts
     */
    fun getAllProducts(limit: Int = 500): List<Product> {
        val page = productRepository.findAllActive(PageRequest.of(0, limit))
        return page.content
    }
}
