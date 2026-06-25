package com.tiktok.mall.service

import com.tiktok.mall.entity.Category
import com.tiktok.mall.repository.CategoryRepository
import org.springframework.stereotype.Service
import org.springframework.jdbc.core.JdbcTemplate

/**
 * 商品分类服务
 */
@Service
class CategoryService(
    private val categoryRepository: CategoryRepository,
    private val jdbcTemplate: JdbcTemplate
) {

    /**
     * 获取所有活跃的分类，按排序顺序排列
     */
    fun getAllActiveCategories(): List<Category> {
        return categoryRepository.findByIsActiveOrderBySortOrder(true)
    }

    /**
     * 根据店铺ID获取活跃的分类
     */
    fun getActiveCategoriesByStoreId(storeId: Long): List<Category> {
        return categoryRepository.findByStoreIdAndIsActiveOrderBySortOrder(storeId, true)
    }

    /**
     * 随机获取指定数量的活跃分类
     */
    fun getRandomActiveCategories(limit: Int = 12): List<Category> {
        val allActiveCategories = categoryRepository.findAllByIsActive(true)
        if (allActiveCategories.size <= limit) {
            return allActiveCategories
        }
        return allActiveCategories.shuffled().take(limit)
    }

    /**
     * 获取分类详情
     */
    fun getCategoryById(id: Long): Category? {
        return categoryRepository.findById(id).orElse(null)
    }

    /**
     * 创建新分类
     */
    fun createCategory(category: Category): Category {
        return categoryRepository.save(category)
    }

    /**
     * 更新分类
     */
    fun updateCategory(category: Category): Category {
        return categoryRepository.save(category)
    }

    /**
     * 删除分类
     */
    fun deleteCategory(id: Long) {
        categoryRepository.deleteById(id)
    }

    /**
     * 获取所有系统分类（从bk_product_categories表）
     */
    fun getAllSystemCategories(): List<Map<String, Any>> {
        val sql = """
            SELECT c.id, c.name, c.description, c.parent_id, c.level, c.sort_order, c.icon_url,
                   c.created_at, c.updated_at, c.created_by, c.updated_by, u.display_name as createdByUserName
            FROM bk_product_categories c
            LEFT JOIN bk_admin_users u ON c.created_by = u.id
            WHERE c.is_active = 1
            ORDER BY c.level, c.sort_order, c.name
        """.trimIndent()

        return jdbcTemplate.query(sql) { rs, _ ->
            mapOf(
                "id" to rs.getLong("id"),
                "name" to rs.getString("name"),
                "description" to rs.getString("description"),
                "parent_id" to rs.getLong("parent_id"),
                "level" to rs.getInt("level"),
                "sort_order" to rs.getInt("sort_order"),
                "icon_url" to (rs.getString("icon_url") ?: ""),
                "created_at" to (rs.getString("created_at") ?: ""),
                "updated_at" to (rs.getString("updated_at") ?: ""),
                "created_by" to rs.getLong("created_by"),
                "updated_by" to rs.getLong("updated_by"),
                "createdByUserName" to (rs.getString("createdByUserName") ?: "")
            )
        }
    }

    /**
     * 获取某店铺实际使用的系统分类（通过 products 表中的 category_id/category_type='admin' 识别）
     * 只返回 category_type='admin' 的商品所属系统分类
     */
    fun getAssignedSystemCategoriesByStoreId(storeId: Long): List<Map<String, Any>> {
        return try {
            val sql = "SELECT DISTINCT category_id FROM products WHERE store_id = ? AND category_type = 'admin' AND category_id IS NOT NULL AND is_active = 1 AND is_deleted = 0"
            val ids: List<Long> = jdbcTemplate.queryForList(sql, Long::class.java, storeId)
            if (ids.isEmpty()) return emptyList()

            val allSys = getAllSystemCategories()
            allSys.filter { m ->
                val idNum = (m["id"] as? Number)?.toLong() ?: 0L
                ids.contains(idNum)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * 获取某店铺实际使用的自定义分类（通过 products 表中的 category_id/category_type='store' 识别）
     * 只返回 category_type='store' 的商品所属自定义分类
     */
    fun getAssignedStoreCategoriesByStoreId(storeId: Long): List<Map<String, Any>> {
        return try {
            val sql = "SELECT DISTINCT category_id FROM products WHERE store_id = ? AND category_type = 'store' AND category_id IS NOT NULL AND is_active = 1 AND is_deleted = 0"
            val ids: List<Long> = jdbcTemplate.queryForList(sql, Long::class.java, storeId)
            if (ids.isEmpty()) return emptyList()

            val placeholders = ids.joinToString(",") { "?" }
            val categorySql = "SELECT id, store_id, name, description, sort_order FROM categories WHERE id IN ($placeholders) AND is_active = 1"
            jdbcTemplate.query(categorySql, { rs, _ ->
                mapOf(
                    "id" to rs.getLong("id"),
                    "store_id" to rs.getLong("store_id"),
                    "name" to rs.getString("name"),
                    "description" to (rs.getString("description") ?: ""),
                    "sort_order" to rs.getInt("sort_order")
                )
            }, *ids.toTypedArray())
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * 返回店铺中每个分类的商品数量统计
     * Map结构：key格式为 "categoryType:categoryId" 如 "admin:2" 或 "store:5"
     * categoryType 为 "admin" 表示系统分类，为 "store" 表示自定义分类
     */
    fun getProductCountsByStoreId(storeId: Long): Map<String, Int> {
        return try {
            val sql = "SELECT category_id, category_type, COUNT(*) as cnt FROM products WHERE store_id = ? AND category_id IS NOT NULL AND is_active = 1 AND is_deleted = 0 GROUP BY category_id, category_type"
            val rows: List<Map<String, Any>> = jdbcTemplate.queryForList(sql, storeId)
            val result = mutableMapOf<String, Int>()
            for (row in rows) {
                val idVal = row["category_id"]
                val typeVal = (row["category_type"] ?: "store").toString()
                val cntVal = row["cnt"]
                val id: Long = when (idVal) {
                    is Number -> idVal.toLong()
                    is String -> idVal.toLongOrNull() ?: 0L
                    else -> 0L
                }
                val cnt: Int = when (cntVal) {
                    is Number -> cntVal.toInt()
                    is String -> cntVal.toIntOrNull() ?: 0
                    else -> 0
                }
                if (id > 0) result["$typeVal:$id"] = cnt
            }
            result
        } catch (e: Exception) {
            emptyMap()
        }
    }
}
