package com.tiktok.ai.function

import com.tiktok.ai.entity.Category
import com.tiktok.ai.entity.Product
import com.tiktok.ai.entity.Store
import com.tiktok.ai.service.CartService
import com.tiktok.ai.service.MallDataService
import org.springframework.ai.tool.annotation.Tool
import org.springframework.ai.tool.annotation.ToolParam

/**
 * 商品相关的工具类
 * 直接从本地数据库查询数据，提供商品推荐、搜索、分类搜索等功能
 */
class MallFunctionCaller(
    private val mallDataService: MallDataService,
    private val cartService: CartService
) {
    private val logger = org.slf4j.LoggerFactory.getLogger(MallFunctionCaller::class.java)

    /**
     * 向用户推荐商品
     * 当用户想要推荐、热销、热门商品，或没有明确搜索目标时使用
     */
    @Tool(name = "recommendProducts", description = "当用户想要推荐、热销、热门商品，或没有明确搜索目标时使用。例如：'有什么推荐吗'、'想买些东西'、'推荐一些衣服'")
    fun recommendProducts(@ToolParam(description = "推荐参数") request: RecommendProductsRequest): String {
        val keyword = request.keyword
        val limit = request.limit ?: 10
        logger.info("=== Tool Call: recommendProducts === keyword=$keyword, limit=$limit")

        return try {
            val products: List<Product> = if (keyword.isNullOrBlank()) {
                mallDataService.getRecommendProducts(limit)
            } else {
                mallDataService.searchProducts(keyword, limit)
            }

            if (products.isEmpty()) {
                "暂无推荐商品"
            } else {
                formatProductList(products, if (keyword.isNullOrBlank()) "推荐商品" else "搜索结果: $keyword")
            }
        } catch (e: Exception) {
            logger.error("recommendProducts error: ${e.message}", e)
            "推荐商品获取失败: ${e.message}"
        }
    }

    /**
     * 按关键词搜索商品
     * 当用户有明确的搜索目标，想要找特定商品时使用
     * 使用 Elasticsearch 全文搜索（支持中文分词）
     */
    @Tool(name = "searchProducts", description = "当用户有明确的搜索目标，想要找特定商品时使用。例如：'我想买一部iPhone'、'搜索蓝牙耳机'、'有没有白色的连衣裙'。使用 Elasticsearch 全文搜索支持中文分词。")
    fun searchProducts(@ToolParam(description = "搜索参数") request: SearchProductsRequest): String {
        val keyword = request.keyword
        val limit = request.limit ?: 10
        logger.info("=== Tool Call: searchProducts === keyword=$keyword, limit=$limit")

        return try {
            val products = mallDataService.searchProducts(keyword, limit)
            if (products.isEmpty()) {
                "未找到相关商品"
            } else {
                formatProductList(products, "搜索结果: $keyword")
            }
        } catch (e: Exception) {
            logger.error("searchProducts error: ${e.message}", e)
            "商品搜索失败: ${e.message}"
        }
    }

    /**
     * 按分类关键词搜索
     * 当用户想要浏览分类或查找特定分类时使用
     */
    @Tool(name = "searchCategories", description = "当用户想要浏览分类或查找特定分类时使用。例如：'有哪些分类'、'数码产品有哪些'")
    fun searchCategories(@ToolParam(description = "搜索分类参数") request: SearchCategoriesRequest): String {
        val keyword = request.keyword
        logger.info("=== Tool Call: searchCategories === keyword=$keyword")

        return try {
            val categories: List<Category> = if (keyword.isNullOrBlank()) {
                mallDataService.getAllCategories(20)
            } else {
                mallDataService.searchCategories(keyword, 20)
            }

            if (categories.isEmpty()) {
                "暂无分类"
            } else {
                formatCategoryList(categories)
            }
        } catch (e: Exception) {
            logger.error("searchCategories error: ${e.message}", e)
            "分类搜索失败: ${e.message}"
        }
    }

    /**
     * 根据商品ID精确搜索商品
     * 当用户明确指定了商品ID，或需要验证历史对话中的商品ID是否正确时使用
     */
    @Tool(name = "getProductById", description = "根据商品ID精确获取商品信息。当用户明确说这个商品、刚才那个、ID为X的商品时使用，或需要验证确认历史对话中提到的商品ID对应的商品详情时使用。商品ID是唯一的，比商品名称更准确。返回结果包含完整的JSON格式，包含图片URL等信息。")
    fun getProductById(@ToolParam(description = "商品ID") request: GetProductByIdRequest): String {
        val productId = request.productId
        logger.info("=== Tool Call: getProductById === productId=$productId")

        return try {
            val product = mallDataService.getProductById(productId)
            if (product == null) {
                "未找到该商品，商品ID可能不正确"
            } else {
                formatProductDetailJson(product)
            }
        } catch (e: Exception) {
            logger.error("getProductById error: ${e.message}", e)
            "商品查询失败: ${e.message}"
        }
    }

    /**
     * 根据商品ID获取商品详情
     * 当用户想要了解之前推荐的某个商品的详细信息时使用
     */
    @Tool(name = "getProductDetail", description = "根据商品ID获取商品详情。当用户想要了解之前推荐的商品的详细信息（如规格、型号、SKU、价格、描述等）时使用。**重要：返回结果会包含每个SKU的ID，用于添加到购物车。**")
    fun getProductDetail(@ToolParam(description = "商品ID") request: GetProductDetailRequest): String {
        val productId = request.productId
        logger.info("=== Tool Call: getProductDetail === productId=$productId")

        return try {
            val product = mallDataService.getProductById(productId)
            if (product == null) {
                "未找到该商品"
            } else {
                formatProductDetailJson(product)
            }
        } catch (e: Exception) {
            logger.error("getProductDetail error: ${e.message}", e)
            "商品详情获取失败: ${e.message}"
        }
    }

    /**
     * 将商品添加到购物车
     * 当用户明确表示想要购买某个商品，将其加入购物车时使用
     */
    @Tool(name = "addToCart", description = "将商品添加到购物车。当用户明确表示想要购买某个商品（如'加入购物车'、'我要买这个'、'买2件'）时使用。")
    fun addToCart(@ToolParam(description = "添加购物车参数") request: AddToCartRequest): String {
        val productId = request.productId
        val skuId = request.skuId
        val quantity = request.quantity ?: 1
        logger.info("=== Tool Call: addToCart === productId=$productId, skuId=$skuId, quantity=$quantity")

        return try {
            // 使用固定的用户ID 1（实际应用中应从会话中获取）
            val userId = 1L

            val result = if (skuId != null && skuId > 0) {
                cartService.addItemToCart(userId, skuId, quantity, productId)
            } else if (productId != null) {
                cartService.addItemToCart(userId, 0, quantity, productId)
            } else {
                return "添加购物车失败：缺少商品ID"
            }

            val itemCount = result.items.size
            val lastItem = result.items.lastOrNull()
            val itemInfo = if (lastItem != null) {
                "商品：${lastItem.productTitle ?: "商品"} x $quantity"
            } else {
                ""
            }

            """{"success": true, "message": "已将商品添加到购物车", "cartItemCount": $itemCount}"""
        } catch (e: Exception) {
            logger.error("addToCart error: ${e.message}", e)
            """{"success": false, "message": "添加购物车失败: ${e.message}"}"""
        }
    }

    /**
     * 获取平台所有商品的摘要信息（ID、标题、描述）
     * 用于AI了解全量商品数据，以便进行推荐
     */
    @Tool(name = "listAllProducts", description = "获取平台所有商品的标题、描述和ID。当用户想要浏览全量商品列表，或AI需要了解有哪些商品可供推荐时使用。")
    fun listAllProducts(@ToolParam(description = "获取所有商品参数") request: ListAllProductsRequest): String {
        val limit = request.limit ?: 500
        logger.info("=== Tool Call: listAllProducts === limit=$limit")

        return try {
            val products = mallDataService.getAllProducts(limit)
            if (products.isEmpty()) {
                """{"products": [], "total": 0}"""
            } else {
                formatProductSummary(products)
            }
        } catch (e: Exception) {
            logger.error("listAllProducts error: ${e.message}", e)
            "商品列表获取失败: ${e.message}"
        }
    }

    private fun formatProductDetail(product: Product): String {
        // 获取商品图片
        val images = mallDataService.getProductCoverImage(product.id)
        // 获取商品SKU信息
        val skus = mallDataService.getProductSkus(product.id)
        // 获取店铺名称
        val storeName = mallDataService.getStoreName(product.storeId)

        val skuInfo = if (skus.isNotEmpty()) {
            val skuList = skus.map { sku ->
                "- SKU ID: ${sku.id}, 规格: ${sku.attrs ?: "默认"}: ¥${sku.price}"
            }.joinToString("\n")
            "SKU列表:\n$skuList"
        } else {
            "价格: ¥${product.basePrice}"
        }

        return """
        |商品详情:
        |- 商品ID: ${product.id}
        |- 商品名称: ${product.title}
        |- 商品描述: ${product.description ?: "暂无描述"}
        |- 品牌: ${product.brand ?: "未知"}
        |- 店铺: $storeName
        |- $skuInfo
        |- 销量: ${product.sales}
        """.trimMargin()
    }

    /**
     * 返回包含完整JSON格式的商品详情（包含图片URL等）
     */
    private fun formatProductDetailJson(product: Product): String {
        // 获取商品封面图片
        val imageUrl = mallDataService.getProductCoverImage(product.id) ?: ""
        // 获取商品SKU信息
        val skus = mallDataService.getProductSkus(product.id)
        // 获取店铺名称
        val storeName = mallDataService.getStoreName(product.storeId)
        // 获取商品价格
        val price = mallDataService.getProductPrice(product)

        // 构建SKU JSON
        val skuJsonArray = if (skus.isNotEmpty()) {
            skus.joinToString(",", "[", "]") { sku ->
                """{"id":${sku.id},"attrs":"${escapeJson(sku.attrs ?: "")}","price":"${sku.price}"}"""
            }
        } else {
            "[]"
        }

        // 构建完整JSON响应，包含商品卡片所需的所有字段
        return """
        |{
        |  "id": ${product.id},
        |  "title": "${escapeJson(product.title)}",
        |  "subtitle": "${escapeJson(product.subtitle ?: "")}",
        |  "price": "$price",
        |  "sales": "${product.sales}",
        |  "rating": "0.0",
        |  "storeName": "${escapeJson(storeName)}",
        |  "storeId": ${product.storeId},
        |  "imageUrl": "${escapeJson(imageUrl)}",
        |  "description": "${escapeJson(product.description ?: "")}",
        |  "brand": "${escapeJson(product.brand ?: "")}",
        |  "skus": $skuJsonArray
        |}
        """.trimMargin()
    }

    private fun formatProductList(products: List<Product>, title: String): String {
        if (products.isEmpty()) return """{"products": [], "title": "$title"}"""

        val productJsonList = products.map { product ->
            // 获取商品封面图片
            val imageUrl = mallDataService.getProductCoverImage(product.id) ?: ""
            // 获取商品价格（优先SKU价格）
            val price = mallDataService.getProductPrice(product)
            // 获取店铺名称
            val storeName = mallDataService.getStoreName(product.storeId)

            """
            |{
            |  "id": ${product.id},
            |  "title": "${escapeJson(product.title)}",
            |  "subtitle": "${escapeJson(product.subtitle ?: "")}",
            |  "price": "$price",
            |  "sales": "${product.sales}",
            |  "rating": "0.0",
            |  "storeName": "${escapeJson(storeName)}",
            |  "storeId": ${product.storeId},
            |  "imageUrl": "${escapeJson(imageUrl)}"
            |}
            """.trimMargin()
        }.joinToString(",\n")

        return """{"products": [$productJsonList], "title": "$title"}"""
    }

    private fun formatStoreList(stores: List<Store>): String {
        if (stores.isEmpty()) return """{"stores": []}"""

        val storeJsonList = stores.map { store ->
            """
            |{
            |  "id": ${store.id},
            |  "name": "${escapeJson(store.name)}",
            |  "description": "${escapeJson(store.description ?: "")}",
            |  "logoUrl": "${escapeJson(store.logoUrl ?: "")}"
            |}
            """.trimMargin()
        }.joinToString(",\n")

        return """{"stores": [$storeJsonList]}"""
    }

    private fun escapeJson(str: String): String {
        return str
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
    }

    private fun formatCategoryList(categories: List<Category>): String {
        if (categories.isEmpty()) return "未找到分类"

        val sb = StringBuilder("商品分类:\n\n")
        categories.forEachIndexed { index, category ->
            sb.append("${index + 1}. ${category.name}")
            if (!category.description.isNullOrBlank()) {
                sb.append(" - ${category.description}")
            }
            sb.append("\n")
        }
        return sb.toString()
    }

    /**
     * 格式化商品摘要信息（ID、标题、描述）
     * 用于 listAllProducts 工具
     */
    private fun formatProductSummary(products: List<Product>): String {
        if (products.isEmpty()) return """{"products": [], "total": 0}"""

        val productJsonList = products.map { product ->
            """
            |{
            |  "id": ${product.id},
            |  "title": "${escapeJson(product.title)}",
            |  "description": "${escapeJson(product.description ?: "")}"
            |}
            """.trimMargin()
        }.joinToString(",\n")

        return """{"products": [$productJsonList], "total": ${products.size}}"""
    }
}

/**
 * 推荐商品请求参数
 */
data class RecommendProductsRequest(
    val keyword: String? = null,
    val limit: Int? = null
)

/**
 * 搜索商品请求参数
 */
data class SearchProductsRequest(
    val keyword: String,
    val limit: Int? = null
)

/**
 * 搜索分类请求参数
 */
data class SearchCategoriesRequest(
    val keyword: String? = null
)

/**
 * 获取商品详情请求参数
 */
data class GetProductDetailRequest(
    val productId: Long
)

/**
 * 根据ID获取商品请求参数
 */
data class GetProductByIdRequest(
    val productId: Long
)

/**
 * 添加购物车请求参数
 */
data class AddToCartRequest(
    val productId: Long,
    val skuId: Long? = null,
    val quantity: Int? = null
)

/**
 * 获取所有商品请求参数
 */
data class ListAllProductsRequest(
    val limit: Int? = null
)
