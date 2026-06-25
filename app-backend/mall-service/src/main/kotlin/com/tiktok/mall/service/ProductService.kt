package com.tiktok.mall.service

import com.tiktok.common.exception.ResourceNotFoundException
import com.tiktok.mall.entity.Product
import com.tiktok.mall.entity.ProductImage
import com.tiktok.mall.entity.ProductSku as ProductSkuEntity
import com.tiktok.mall.model.Store
import com.tiktok.mall.repository.ProductImageRepository
import com.tiktok.mall.repository.ProductRepository
import com.tiktok.mall.repository.ProductSkuRepository
import com.tiktok.mall.repository.StoreRepository
import com.tiktok.mall.repository.ProductReviewRepository
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import com.fasterxml.jackson.databind.ObjectMapper
import java.util.*

/**
 * 商品服务：封装商品查询的业务逻辑
 */
@Service
open class ProductService(
    private val productRepository: ProductRepository,
    private val productImageRepository: ProductImageRepository,
    private val productSkuRepository: ProductSkuRepository,
    private val storeRepository: StoreRepository,
    private val categoryService: CategoryService,
    private val productReviewRepository: ProductReviewRepository
) {

    data class ProductSku(
        val id: Long,
        val skuCode: String?,
        val attrs: String?,
        val price: String,
        val marketPrice: String?
    )

    data class ProductDetailDto(
        val id: Long,
        val title: String,
        val subtitle: String?,
        val description: String?,
        val brand: String?,
        // structured category info: id/type/name
        val categoryId: Long?,
        val categoryType: String?,
        val categoryName: String?,
        val basePrice: String,
        val images: List<ProductImage>,
        val skus: List<ProductSku>,
        val storeId: Long?,
        val storeName: String?,
        val storeLogoUrl: String?,
        val storeDescription: String?,
        val reviewCount: Long? = 0,
        val sales: Long? = 0
    )

    // 商品列表DTO
    data class ProductListDto(
        val id: Long,
        val storeId: Long,
        val title: String,
        val subtitle: String?,
        val description: String?,
        val brand: String?,
        val categoryId: Long?,
        val categoryType: String?,
        val basePrice: String,
        val isActive: Boolean,
        val isDeleted: Boolean,
        val createdAt: String?,
        val updatedAt: String?,
        val storeName: String?,
        val storeLogoUrl: String?,
        val images: List<String>?,
        val coverImage: String?,
        val skus: List<ProductSku>?
        ,
        val reviewCount: Long? = 0
        ,
        val sales: Long? = 0
    )

    // 分页响应DTO
    data class ProductPageResponse(
        val products: List<ProductListDto>,
        val totalCount: Long,
        val currentPage: Int,
        val pageSize: Int,
        val hasNextPage: Boolean
    )

    /**
     * 获取商品详情，包含图片与 SKU 列表
     */
    fun getProductDetail(id: Long): ProductDetailDto {
        val product: Product = productRepository.findByIdAndIsActiveTrueAndIsDeletedFalse(id)
            ?: throw ResourceNotFoundException("商品未找到: $id")

        val images: List<ProductImage> = productImageRepository.findByProductIdOrderBySortOrderAsc(id)
        val skus: List<ProductSkuEntity> = productSkuRepository.findByProductId(id)

        val skuDtos = skus.map { sku ->
            ProductSku(
                id = sku.id,
                skuCode = sku.skuCode,
                attrs = sku.attrs?.let { raw ->
                    try {
                        var s = raw.trim()
                        // strip surrounding quotes
                        if ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'"))) {
                            if (s.length >= 2) s = s.substring(1, s.length - 1)
                        }
                        // if stored as JSON object string, try to parse and format as "k:v k:v"
                        if (s.startsWith("{") && s.endsWith("}")) {
                            try {
                                val jo = ObjectMapper().readTree(s)
                                val fieldNames = jo.fieldNames()
                                val parts = mutableListOf<String>()
                                while (fieldNames.hasNext()) {
                                    val k = fieldNames.next()
                                    val v = jo.get(k)?.asText() ?: ""
                                    parts.add("$k:$v")
                                }
                                parts.joinToString(" ")
                            } catch (e: Exception) {
                                s
                            }
                        } else s
                    } catch (e: Exception) {
                        null
                    }
                },
                price = sku.price.toString(),
                marketPrice = sku.marketPrice?.toString()
            )
        }

        // try to resolve category name
        var resolvedCategoryName: String? = null
        val cid = product.categoryId
        val ctype = product.categoryType
        try {
            if (cid != null) {
                if ("store" == ctype) {
                    val cat = categoryService.getCategoryById(cid)
                    if (cat != null) resolvedCategoryName = cat.name
                } else {
                    val sys = categoryService.getAllSystemCategories()
                    val match = sys.firstOrNull { m -> (m["id"] as? Number)?.toLong() == cid }
                    if (match != null) resolvedCategoryName = match["name"]?.toString()
                }
            }
        } catch (e: Exception) {
            // ignore resolution errors
        }

        return ProductDetailDto(
            id = product.id,
            title = product.title,
            subtitle = product.subtitle,
            description = product.description,
            brand = product.brand,
            categoryId = product.categoryId,
            categoryType = product.categoryType,
            categoryName = resolvedCategoryName,
            basePrice = product.basePrice.toPlainString(),
            images = images,
            skus = skuDtos,
            storeId = product.storeId,
            storeName = storeRepository.findById(product.storeId).orElse(null)?.name,
            storeLogoUrl = storeRepository.findById(product.storeId).orElse(null)?.logoUrl,
            storeDescription = storeRepository.findById(product.storeId).orElse(null)?.description,
            reviewCount = try { productReviewRepository.countByProductId(product.id) } catch (_: Exception) { 0L },
            sales = try { product.sales } catch (_: Exception) { 0L }
        )
    }

    /**
     * 检查商品是否存在（HEAD 请求用）
     * 如果商品不存在会抛出 ResourceNotFoundException，由全局异常处理器返回 404
     */
    fun checkProductExists(id: Long) {
        productRepository.findByIdAndIsActiveTrueAndIsDeletedFalse(id)
            ?: throw ResourceNotFoundException("商品未找到: $id")
    }

    /**
     * 检查商品是否可用（显式布尔值返回）
     * 返回 true 表示商品存在且可用，返回 false 表示商品不存在或不可用
     */
    fun isProductAvailable(id: Long): Boolean {
        return productRepository.findByIdAndIsActiveTrueAndIsDeletedFalse(id) != null
    }

    /**
     * 批量检查商品可用性
     * @param ids 商品ID列表
     * @return Map，key为商品ID，value为是否可用
     */
    fun batchCheckAvailability(ids: List<Long>): Map<Long, Boolean> {
        if (ids.isEmpty()) return emptyMap()
        val activeIds = productRepository.findAllById(ids)
            .filter { it.isActive && !it.isDeleted }
            .map { it.id }
            .toSet()
        return ids.associateWith { it in activeIds }
    }

    /**
     * 获取活跃店铺ID列表（状态为ACTIVE的店铺）
     */
    private fun getActiveStoreIds(): List<Long> {
        return storeRepository.findAll()
            .filter { it.status == "ACTIVE" }
            .map { it.id }
    }

    /**
     * 获取商品分页列表
     */
    fun getProducts(
        page: Int = 1,
        pageSize: Int = 20,
        sort: String = "comprehensive", // "comprehensive" | "sales" | "new"
        order: String = "desc", // "asc" | "desc"
        categoryId: Long? = null,
        categoryType: String? = null,
        storeId: Long? = null,
        excludeStoreId: Long? = null,
        excludeProductId: Long? = null,
        storeActiveOnly: Boolean = true
    ): ProductPageResponse {
        val pageable = PageRequest.of(page - 1, pageSize) // Spring Data JPA页码从0开始
        val activeStoreIds = if (storeActiveOnly) getActiveStoreIds() else null
        val productPage: Page<Product> = when {
            // 指定店铺ID
            storeId != null -> {
                // when sorting by sales, use native query that aggregates order_items
                if (sort == "sales") {
                    // ignore category filters when sales sort is requested for simplicity
                    productRepository.findByStoreIdsOrderBySalesDesc(listOf(storeId), pageable)
                } else {
                    when {
                        categoryId != null -> {
                            // 根据 categoryType 精确匹配（区分系统分类和店铺自定义分类）
                            if (categoryType != null) {
                                productRepository.findByStoreIdsAndCategoryIdAndTypeAndActiveAndNotDeleted(listOf(storeId), categoryId, categoryType, pageable)
                            } else {
                                productRepository.findByStoreIdsAndCategoryIdAndActiveAndNotDeleted(listOf(storeId), categoryId, pageable)
                            }
                        }
                        else -> productRepository.findByStoreIdsAndActiveAndNotDeleted(listOf(storeId), pageable)
                    }
                }
            }
            // 根据分类查询
            categoryId != null -> {
                // If caller provided excludeStoreId, prefer returning products from other stores first and then fill with same-store items.
                if (excludeStoreId != null) {
                    // Prioritized single-page merge: fetch upto pageSize items from other stores first, then fill from excluded store.
                    val otherStoreIds = activeStoreIds?.filter { it != excludeStoreId } ?: emptyList()
                    val otherTotal = if (otherStoreIds.isNotEmpty()) {
                        if (categoryType != null) productRepository.countByStoreIdsAndCategoryIdAndTypeAndActiveAndNotDeleted(otherStoreIds, categoryId, categoryType)
                        else productRepository.countByStoreIdsAndCategoryIdAndActiveAndNotDeleted(otherStoreIds, categoryId)
                    } else 0L

                    val otherFetched: MutableList<Product> = mutableListOf()
                    if (otherStoreIds.isNotEmpty() && otherTotal > 0) {
                        val otherPage = if (categoryType != null) {
                            productRepository.findByStoreIdsAndCategoryIdAndTypeAndActiveAndNotDeleted(otherStoreIds, categoryId, categoryType, PageRequest.of(page - 1, pageSize))
                        } else {
                            productRepository.findByStoreIdsAndCategoryIdAndActiveAndNotDeleted(otherStoreIds, categoryId, PageRequest.of(page - 1, pageSize))
                        }
                        otherFetched.addAll(otherPage.content)
                        // exclude a specific product id if provided (prevent returning current product)
                        if (excludeProductId != null) {
                            otherFetched.removeIf { it.id == excludeProductId }
                        }
                    }

                    if (otherFetched.size >= pageSize) {
                        // enough from other stores to satisfy page
                        val dtoList = otherFetched.map { convertToProductListDto(it) }.distinctBy { it.id }.take(pageSize)
                        val sameTotal = if (categoryType != null) productRepository.countByStoreIdAndCategoryIdAndTypeAndActiveAndNotDeleted(excludeStoreId, categoryId, categoryType)
                                        else productRepository.countByStoreIdAndCategoryIdAndActiveAndNotDeleted(excludeStoreId, categoryId)
                        val totalAvailable = otherTotal + sameTotal
                        return ProductPageResponse(
                            products = dtoList,
                            totalCount = totalAvailable,
                            currentPage = page,
                            pageSize = pageSize,
                            hasNextPage = totalAvailable > dtoList.size
                        )
                    } else {
                        // If there are no OTHER stores (otherStoreIds empty), we must paginate the excluded store
                        // by the requested page to avoid returning the same first-page items for every page.
                        if (otherStoreIds.isEmpty() && excludeStoreId != null) {
                            val samePage = if (categoryType != null) {
                                productRepository.findByStoreIdsAndCategoryIdAndTypeAndActiveAndNotDeleted(listOf(excludeStoreId), categoryId, categoryType, PageRequest.of(page - 1, pageSize))
                            } else {
                                productRepository.findByStoreIdsAndCategoryIdAndActiveAndNotDeleted(listOf(excludeStoreId), categoryId, PageRequest.of(page - 1, pageSize))
                            }
                            val filtered = if (excludeProductId != null) samePage.content.filter { it.id != excludeProductId } else samePage.content
                            val dtoList = filtered.map { convertToProductListDto(it) }.distinctBy { it.id }.take(pageSize)
                            val sameTotal = if (categoryType != null) productRepository.countByStoreIdAndCategoryIdAndTypeAndActiveAndNotDeleted(excludeStoreId, categoryId, categoryType)
                                            else productRepository.countByStoreIdAndCategoryIdAndActiveAndNotDeleted(excludeStoreId, categoryId)
                            val totalAvailable = otherTotal + sameTotal - (if (excludeProductId != null) 1 else 0)
                            return ProductPageResponse(
                                products = dtoList,
                                totalCount = if (totalAvailable >= 0) totalAvailable else 0,
                                currentPage = page,
                                pageSize = pageSize,
                                hasNextPage = totalAvailable > dtoList.size
                            )
                        }
                        // need to fetch same-store items to fill up to pageSize
                        val need = pageSize - otherFetched.size
                        // when filling from the excluded store to top up this page, always fetch from the first page
                        val samePage = if (categoryType != null) {
                            productRepository.findByStoreIdsAndCategoryIdAndTypeAndActiveAndNotDeleted(listOf(excludeStoreId), categoryId, categoryType, PageRequest.of(0, need))
                        } else {
                            productRepository.findByStoreIdsAndCategoryIdAndActiveAndNotDeleted(listOf(excludeStoreId), categoryId, PageRequest.of(0, need))
                        }
                        if (excludeProductId != null) {
                            // filter out excluded product from samePage if present
                            val filtered = samePage.content.filter { it.id != excludeProductId }
                            // replace samePage content by creating a new PageImpl if necessary - but for our immediate purpose we'll just use filtered list
                            // assign to combined directly below
                            val combined = mutableListOf<Product>()
                            combined.addAll(otherFetched)
                            combined.addAll(filtered)
                            val dtoList = combined.map { convertToProductListDto(it) }.distinctBy { it.id }.take(pageSize)

                            val sameTotal = if (categoryType != null) productRepository.countByStoreIdAndCategoryIdAndTypeAndActiveAndNotDeleted(excludeStoreId, categoryId, categoryType)
                                            else productRepository.countByStoreIdAndCategoryIdAndActiveAndNotDeleted(excludeStoreId, categoryId)
                            val totalAvailable = otherTotal + sameTotal - 1 // exclude the product itself
                            return ProductPageResponse(
                                products = dtoList,
                                totalCount = if (totalAvailable >= 0) totalAvailable else 0,
                                currentPage = page,
                                pageSize = pageSize,
                                hasNextPage = totalAvailable > dtoList.size
                            )
                        }
                        val combined = mutableListOf<Product>()
                        combined.addAll(otherFetched)
                        combined.addAll(samePage.content)
                        val dtoList = combined.map { convertToProductListDto(it) }.distinctBy { it.id }.take(pageSize)

                        val sameTotal = if (categoryType != null) productRepository.countByStoreIdAndCategoryIdAndTypeAndActiveAndNotDeleted(excludeStoreId, categoryId, categoryType)
                                        else productRepository.countByStoreIdAndCategoryIdAndActiveAndNotDeleted(excludeStoreId, categoryId)
                        val totalAvailable = otherTotal + sameTotal
                        return ProductPageResponse(
                            products = dtoList,
                            totalCount = totalAvailable,
                            currentPage = page,
                            pageSize = pageSize,
                            hasNextPage = totalAvailable > dtoList.size
                        )
                    }
                } else if (categoryType != null) {
                    // 有分类类型时，按类型查询 (original behavior)
                    if (activeStoreIds != null && activeStoreIds.isNotEmpty()) {
                        productRepository.findByStoreIdsAndCategoryIdAndTypeAndActiveAndNotDeleted(activeStoreIds, categoryId, categoryType, pageable)
                    } else {
                        productRepository.findByCategoryIdAndTypeAndActiveAndNotDeleted(categoryId, categoryType, pageable)
                    }
                } else {
                    // 无分类类型时，使用旧的查询逻辑（兼容性）
                    if (activeStoreIds != null && activeStoreIds.isNotEmpty()) {
                        productRepository.findByStoreIdsAndCategoryIdAndActiveAndNotDeleted(activeStoreIds, categoryId, pageable)
                    } else {
                        productRepository.findByCategoryIdAndActiveAndNotDeleted(categoryId, pageable)
                    }
                }
            }
            // 所有商品
            else -> {
                if (activeStoreIds != null && activeStoreIds.isNotEmpty()) {
                    productRepository.findByStoreIdsAndActiveAndNotDeleted(activeStoreIds, pageable)
                } else {
                    productRepository.findByIsActiveTrueAndIsDeletedFalseOrderByCreatedAtDesc(pageable)
                }
            }
        }

        // convert and dedupe products by id to avoid duplicates across query branches/pages
        val products = productPage.content.map { convertToProductListDto(it) }.distinctBy { it.id }
        val hasNextPage = productPage.hasNext()
        // filter out any invalid products with non-positive id (defensive)
        val validProducts = products.filter { it.id > 0 }

        // Debug logging for category fields
        validProducts.forEach { product ->
            println("DEBUG ProductService: Product id=${product.id}, categoryId=${product.categoryId}, categoryType=${product.categoryType}")
        }

        // optionally could log filtered count; removed verbose printing in production
        return ProductPageResponse(
            products = validProducts,
            totalCount = validProducts.size.toLong(),
            currentPage = page,
            pageSize = pageSize,
            hasNextPage = hasNextPage
        )
    }

    /**
     * 获取推荐商品（随机商品）
     */
    fun getRecommendProducts(page: Int = 1, pageSize: Int = 20): ProductPageResponse {
        val pageable = PageRequest.of(page - 1, pageSize)
        val activeStoreIds = getActiveStoreIds()

        val productPage = if (activeStoreIds.isNotEmpty()) {
            productRepository.findRandomProductsByStoreIdsNotDeleted(activeStoreIds, pageable)
        } else {
            productRepository.findRandomProductsNotDeleted(pageable)
        }

        val products = productPage.content.map { convertToProductListDto(it) }

        return ProductPageResponse(
            products = products,
            totalCount = productPage.totalElements,
            currentPage = page,
            pageSize = pageSize,
            hasNextPage = productPage.hasNext()
        )
    }

    /**
     * 获取推荐商品（不按分类，显示所有商品）
     * 优先返回来自其他商家的商品，不足时补当前商家的商品，支持分页（用于详情页"你可能还会喜欢"）
     */
    fun getRelatedProducts(productId: Long, page: Int = 1, pageSize: Int = 10): ProductPageResponse {
        // find current product to get current storeId
        val currentProduct = try { productRepository.findByIdAndIsActiveTrueAndIsDeletedFalse(productId) } catch (e: Exception) { null }
        val currentStoreId = currentProduct?.storeId

        val pageable = PageRequest.of(page - 1, pageSize)
        val activeStoreIds = getActiveStoreIds()
        val otherStoreIds = if (currentStoreId != null) activeStoreIds.filter { it != currentStoreId } else activeStoreIds

        val fetchedProducts: MutableList<Product> = mutableListOf()
        var otherStoreTotal: Long = 0L

        // Step 1: fetch from other stores first (所有商品，不按分类)
        if (otherStoreIds.isNotEmpty()) {
            val otherPage = productRepository.findByStoreIdsAndActiveAndNotDeleted(otherStoreIds, pageable)
            fetchedProducts.addAll(otherPage.content)
            otherStoreTotal = productRepository.countByStoreIdsAndActiveAndNotDeleted(otherStoreIds)
        }

        // Step 2: if not enough results from other stores, top up from current store (所有商品，不按分类)
        if (fetchedProducts.size < pageSize && currentStoreId != null) {
            val currentStorePageable = PageRequest.of(page - 1, pageSize)
            val samePage = productRepository.findByStoreIdsAndActiveAndNotDeleted(listOf(currentStoreId), currentStorePageable)
            fetchedProducts.addAll(samePage.content)
        }

        // Step 3: get total count from current store (所有商品，不按分类)
        val currentStoreTotal = if (currentStoreId != null) {
            productRepository.countByStoreIdAndActiveAndNotDeleted(currentStoreId)
        } else 0L

        // Step 4: convert to DTOs, exclude current product, dedupe by id
        val dtoList = fetchedProducts
            .filter { it.id != productId }
            .map { convertToProductListDto(it) }
            .distinctBy { it.id }
            .take(pageSize)

        // Step 5: calculate total count (excluding current product)
        // total = 其他店铺商品数 + 当前店铺商品数 - 1（当前商品）
        val adjustedTotal = (otherStoreTotal + currentStoreTotal - 1).coerceAtLeast(0L)
        // hasNextPage: 还有更多商品可以展示
        val hasNext = adjustedTotal > dtoList.size

        return ProductPageResponse(
            products = dtoList,
            totalCount = adjustedTotal,
            currentPage = page,
            pageSize = pageSize,
            hasNextPage = hasNext
        )
    }

    /**
     * 根据分类获取商品
     */
    fun getProductsByCategory(categoryId: Long, categoryType: String, page: Int = 1, pageSize: Int = 20): ProductPageResponse {
        return getProducts(
            page = page,
            pageSize = pageSize,
            categoryId = categoryId,
            categoryType = categoryType,
            storeActiveOnly = true
        )
    }

    /**
     * 搜索商品（模糊搜索标题）
     * @param keyword 搜索关键词
     * @param categoryId 可选，限制搜索的分类ID
     * @param categoryType 可选，分类类型（store 或 admin）
     * @param page 页码
     * @param pageSize 每页数量
     * @param storeActiveOnly 是否只获取正常营业店铺的商品
     */
    fun searchProducts(
        keyword: String,
        categoryId: Long? = null,
        categoryType: String? = null,
        page: Int = 1,
        pageSize: Int = 20,
        storeActiveOnly: Boolean = true
    ): ProductPageResponse {
        val pageable = PageRequest.of(page - 1, pageSize)
        val activeStoreIds = if (storeActiveOnly) getActiveStoreIds() else null

        val productPage: Page<Product> = when {
            // 指定了分类
            categoryId != null && categoryType != null -> {
                if (activeStoreIds != null) {
                    // 有店铺筛选和分类
                    productRepository.findByStoreIdsAndCategoryIdAndTypeAndKeywordAndActiveAndNotDeleted(
                        activeStoreIds, categoryId, categoryType, keyword, pageable
                    )
                } else {
                    // 仅有分类
                    productRepository.findByCategoryIdAndTypeAndKeywordAndActiveAndNotDeleted(
                        categoryId, categoryType, keyword, pageable
                    )
                }
            }
            // 没有指定分类
            else -> {
                if (activeStoreIds != null) {
                    // 有店铺筛选
                    productRepository.findByStoreIdsAndTitleContainingIgnoreCaseAndActiveAndNotDeleted(
                        activeStoreIds, keyword, pageable
                    )
                } else {
                    // 无店铺筛选
                    productRepository.findByTitleContainingIgnoreCaseAndActiveAndNotDeleted(
                        keyword, pageable
                    )
                }
            }
        }

        val dtoList = productPage.content.map { convertToProductListDto(it) }

        return ProductPageResponse(
            products = dtoList,
            totalCount = productPage.totalElements,
            currentPage = page,
            pageSize = pageSize,
            hasNextPage = productPage.hasNext()
        )
    }

    /**
     * 将Product实体转换为ProductListDto
     */
    private fun convertToProductListDto(product: Product): ProductListDto {
        val images = productImageRepository.findByProductIdOrderBySortOrderAsc(product.id)
        val skus: List<ProductSkuEntity> = productSkuRepository.findByProductId(product.id)

        val skuDtos = skus.map { sku ->
            ProductSku(
                id = sku.id,
                skuCode = sku.skuCode,
                attrs = sku.attrs?.let { raw ->
                    try {
                        var s = raw.trim()
                        if ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'"))) {
                            if (s.length >= 2) s = s.substring(1, s.length - 1)
                        }
                        if (s.startsWith("{") && s.endsWith("}")) {
                            try {
                                val jo = ObjectMapper().readTree(s)
                                val fieldNames = jo.fieldNames()
                                val parts = mutableListOf<String>()
                                while (fieldNames.hasNext()) {
                                    val k = fieldNames.next()
                                    val v = jo.get(k)?.asText() ?: ""
                                    parts.add("$k:$v")
                                }
                                parts.joinToString(" ")
                            } catch (e: Exception) {
                                s
                            }
                        } else s
                    } catch (e: Exception) {
                        null
                    }
                },
                price = sku.price.toString(),
                marketPrice = sku.marketPrice?.toString()
            )
        }

        // 获取店铺信息
        val store = storeRepository.findById(product.storeId).orElse(null)

        // 获取图片URL列表
        val imageUrls = images.map { it.url }

        // 获取封面图片（第一张图片）
        val coverImage = images.firstOrNull()?.url

        // fetch review count for this product (may be 0)
        var reviewCount: Long = 0
        try {
            reviewCount = productReviewRepository.countByProductId(product.id)
        } catch (_: Exception) {}
        // read sales from product entity (safe access)
        val salesCount: Long = try { product.sales } catch (_: Exception) { 0L }

        return ProductListDto(
            id = product.id,
            storeId = product.storeId,
            title = product.title,
            subtitle = product.subtitle,
            description = product.description,
            brand = product.brand,
            categoryId = product.categoryId,
            categoryType = product.categoryType,
            basePrice = product.basePrice.toPlainString(),
            isActive = product.isActive,
            isDeleted = product.isDeleted,
            createdAt = product.createdAt.toString(),
            updatedAt = product.updatedAt.toString(),
            storeName = store?.name,
            storeLogoUrl = store?.logoUrl,
            images = imageUrls,
            coverImage = coverImage,
            skus = skuDtos
            ,
            reviewCount = reviewCount
            ,
            sales = salesCount
        )
    }
}

