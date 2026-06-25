package com.tiktok.mall.controller

import com.tiktok.mall.service.CategoryService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import java.sql.ResultSet
import java.sql.SQLException

/**
 * 商品分类控制器：对外提供分类查询接口
 */
@RestController
@RequestMapping("/api/v1/mall/categories")
class CategoryController(
    private val categoryService: CategoryService
) {

    /**
     * 获取随机分类列表（用于商城首页展示）
     * @param limit 返回的分类数量，默认12个
     */
    @GetMapping("/random")
    fun getRandomCategories(@RequestParam(defaultValue = "12") limit: Int): Map<String, Any> {
        val categories = categoryService.getRandomActiveCategories(limit)
        return mapOf(
            "code" to 200,
            "message" to "success",
            "data" to categories.map { category ->
                mapOf(
                    "id" to category.id,
                    "categoryId" to category.id,
                    "storeId" to category.storeId,
                    "name" to category.name,
                    "description" to category.description,
                    "sortOrder" to category.sortOrder
                )
            }
        )
    }

    /**
     * 获取所有活跃的分类
     */
    @GetMapping
    fun getAllActiveCategories(): Map<String, Any> {
        val categories = categoryService.getAllActiveCategories()
        return mapOf(
            "code" to 200,
            "message" to "success",
            "data" to categories.map { category ->
                mapOf(
                    "id" to category.id,
                    "categoryId" to category.id,
                    "storeId" to category.storeId,
                    "name" to category.name,
                    "description" to category.description,
                    "sortOrder" to category.sortOrder
                )
            }
        )
    }

    /**
     * 根据店铺ID获取分类
     * 返回该店铺有商品的分类，分为系统分类(admin)和自定义分类(store)
     */
    @GetMapping("/store/{storeId}")
    fun getCategoriesByStoreId(@PathVariable storeId: Long): Map<String, Any> {
        try {
            // 获取店铺有商品的系统分类
            val assignedSystem = categoryService.getAssignedSystemCategoriesByStoreId(storeId)
            // 获取店铺有商品的自定义分类
            val assignedStore = categoryService.getAssignedStoreCategoriesByStoreId(storeId)
            // 获取商品数量统计（按 categoryType 和 categoryId 分组）
            val productCounts = categoryService.getProductCountsByStoreId(storeId)

            println("DEBUG CategoryController: getCategoriesByStoreId storeId=$storeId, assignedSystem=${assignedSystem.size}, assignedStore=${assignedStore.size}")

            // 构建系统分类响应（type="admin"）
            val assignedSystemMapped: List<Map<String, Any>> = assignedSystem.map { sys ->
                val sysId = ((sys["id"] as? Number)?.toLong() ?: 0L)
                // 系统分类的key格式是 "admin:categoryId"
                val count = productCounts["admin:$sysId"] ?: 0
                mapOf<String, Any>(
                    "id" to sysId,
                    "categoryId" to sysId,
                    "storeId" to storeId,
                    "name" to ((sys["name"] ?: "")).toString(),
                    "description" to ((sys["description"] ?: "")).toString(),
                    "sortOrder" to ((sys["sort_order"] as? Number)?.toInt() ?: 0),
                    "productCount" to count,
                    "type" to "admin"
                )
            }

            // 构建自定义分类响应（type="store"）
            val storeMapped: List<Map<String, Any>> = assignedStore.map { store ->
                val cid = ((store["id"] as? Number)?.toLong() ?: 0L)
                // 自定义分类的key格式是 "store:categoryId"
                val count = productCounts["store:$cid"] ?: 0
                mapOf<String, Any>(
                    "id" to cid,
                    "categoryId" to cid,
                    "storeId" to ((store["store_id"] as? Number)?.toLong() ?: storeId),
                    "name" to ((store["name"] ?: "")).toString(),
                    "description" to ((store["description"] ?: "")).toString(),
                    "sortOrder" to ((store["sort_order"] as? Number)?.toInt() ?: 0),
                    "productCount" to count,
                    "type" to "store"
                )
            }

            // 组合返回：系统分类在前，自定义分类在后
            val combined: MutableList<Map<String, Any>> = mutableListOf()
            combined.addAll(assignedSystemMapped)
            combined.addAll(storeMapped)

            return mapOf(
                "code" to 200,
                "message" to "success",
                "data" to combined
            )
        } catch (e: Exception) {
            println("ERROR CategoryController: getCategoriesByStoreId failed for storeId=$storeId: ${e.message}")
            e.printStackTrace()
            throw e
        }
    }

    /**
     * 获取所有系统分类（无需登录）
     */
    @GetMapping("/system")
    fun getSystemCategories(): Map<String, Any> {
        val categories = categoryService.getAllSystemCategories()
        // Ensure each system category map includes a canonical 'categoryId' field
        val normalized = categories.map { m ->
            val idNum = (m["id"] as? Number)?.toLong() ?: 0L
            mapOf(
                "id" to idNum,
                "categoryId" to idNum,
                "name" to (m["name"] ?: "").toString(),
                "description" to (m["description"] ?: "").toString(),
                "parent_id" to (m["parent_id"] ?: 0),
                "level" to (m["level"] ?: 0),
                "sort_order" to (m["sort_order"] ?: 0),
                "icon_url" to (m["icon_url"] ?: ""),
                "created_at" to (m["created_at"] ?: ""),
                "updated_at" to (m["updated_at"] ?: ""),
                "created_by" to (m["created_by"] ?: 0),
                "updated_by" to (m["updated_by"] ?: 0),
                "createdByUserName" to (m["createdByUserName"] ?: "")
            )
        }
        return mapOf(
            "code" to 200,
            "message" to "success",
            "data" to normalized
        )
    }
}