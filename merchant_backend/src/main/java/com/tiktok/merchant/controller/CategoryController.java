package com.tiktok.merchant.controller;

import com.tiktok.merchant.config.JwtUtil;
import com.tiktok.merchant.entity.*;
import com.tiktok.merchant.repository.ActivityLogRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.bind.annotation.*;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/categories")
public class CategoryController {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private JwtUtil jwtUtil;

    @GetMapping
    public ResponseEntity<?> getCategories(@RequestHeader("Authorization") String authHeader) {
        try {
            String token = authHeader.substring(7);
            Long storeId = jwtUtil.getStoreIdFromToken(token);

            // 查询当前店铺的所有分类及其商品数量
            // 注意：只统计 category_type = 'store' 的商品（即使用店铺分类的商品）
            String sql = "SELECT c.id, c.name, c.description, c.sort_order, c.is_active, c.created_at, " +
                        "COALESCE(p_count.product_count, 0) as product_count " +
                        "FROM categories c " +
                        "LEFT JOIN (SELECT category_id, COUNT(*) as product_count FROM products WHERE category_type = 'store' AND is_active = 1 AND is_deleted = 0 GROUP BY category_id) p_count " +
                        "ON c.id = p_count.category_id " +
                        "WHERE c.store_id = ? AND c.is_active = 1 " +
                        "ORDER BY c.sort_order, c.name";
            List<Map<String, Object>> categories = jdbcTemplate.queryForList(sql, storeId);

            return ResponseEntity.ok(Map.of("categories", categories));
        } catch (Exception e) {
            return ResponseEntity.status(401).body(Map.of("error", "Token无效"));
        }
    }

    @PostMapping
    public ResponseEntity<?> addCategory(@RequestHeader("Authorization") String authHeader,
                                         @RequestBody Map<String, String> body) {
        try {
            String token = authHeader.substring(7);
            Long storeId = jwtUtil.getStoreIdFromToken(token);

            String categoryName = body.get("name");
            if (categoryName == null || categoryName.trim().isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "分类名称不能为空"));
            }

            categoryName = categoryName.trim();

            // 检查当前店铺的分类数量是否超过限制
            String countCategoriesSql = "SELECT COUNT(*) FROM categories WHERE store_id = ? AND is_active = 1";
            Integer categoryCount = jdbcTemplate.queryForObject(countCategoriesSql, Integer.class, storeId);
            if (categoryCount >= 20) {
                return ResponseEntity.badRequest().body(Map.of("error", "每个商家最多只能创建20个分类"));
            }

            // 检查分类是否已存在（在当前店铺内）
            String checkSql = "SELECT COUNT(*) FROM categories WHERE store_id = ? AND name = ?";
            Integer count = jdbcTemplate.queryForObject(checkSql, Integer.class, storeId, categoryName);
            if (count > 0) {
                return ResponseEntity.badRequest().body(Map.of("error", "该分类已存在"));
            }

            // 插入新的分类记录
            String insertSql = "INSERT INTO categories (store_id, name, description, sort_order, is_active) VALUES (?, ?, '', 0, 1)";
            jdbcTemplate.update(insertSql, storeId, categoryName);

            // 获取新插入的分类ID
            String getIdSql = "SELECT id FROM categories WHERE store_id = ? AND name = ?";
            Long categoryId = jdbcTemplate.queryForObject(getIdSql, Long.class, storeId, categoryName);

            // 记录活动日志
            Long userId = jwtUtil.getUserIdFromToken(token);
            ActivityLog activityLog = new ActivityLog(
                userId,
                storeId,
                "CREATE_CATEGORY",
                "创建分类：" + categoryName
            );
            activityLog.setRelatedId(categoryId);
            activityLog.setRelatedType("category");
            activityLogRepository.save(activityLog);

            return ResponseEntity.ok(Map.of("message", "分类创建成功", "name", categoryName, "id", categoryId));
        } catch (Exception e) {
            return ResponseEntity.status(401).body(Map.of("error", "Token无效"));
        }
    }

    @DeleteMapping("/{name}")
    public ResponseEntity<?> deleteCategory(@RequestHeader("Authorization") String authHeader,
                                           @PathVariable String name) {
        try {
            String token = authHeader.substring(7);
            Long storeId = jwtUtil.getStoreIdFromToken(token);

            // 获取分类ID
            String getCategoryIdSql = "SELECT id FROM categories WHERE store_id = ? AND name = ?";
            Long categoryId = jdbcTemplate.queryForObject(getCategoryIdSql, Long.class, storeId, name);
            if (categoryId == null) {
                return ResponseEntity.badRequest().body(Map.of("error", "分类不存在"));
            }

            // 检查该分类下是否有商品（只统计未删除的商品）
            String checkSql = "SELECT COUNT(*) FROM products WHERE category_id = ? AND is_active = 1 AND is_deleted = 0";
            Integer count = jdbcTemplate.queryForObject(checkSql, Integer.class, categoryId);
            if (count > 0) {
                return ResponseEntity.badRequest().body(Map.of("error", "该分类下还有商品，无法删除"));
            }

            // 删除该分类（级联删除会自动处理products表中的category_id设为NULL）
            String deleteSql = "DELETE FROM categories WHERE id = ? AND store_id = ?";
            jdbcTemplate.update(deleteSql, categoryId, storeId);

            // 记录活动日志
            Long userId = jwtUtil.getUserIdFromToken(token);
            ActivityLog activityLog = new ActivityLog(
                userId,
                storeId,
                "DELETE_CATEGORY",
                "删除分类：" + name
            );
            activityLog.setRelatedId(categoryId);
            activityLog.setRelatedType("category");
            activityLogRepository.save(activityLog);

            return ResponseEntity.ok(Map.of("message", "分类删除成功"));
        } catch (Exception e) {
            return ResponseEntity.status(401).body(Map.of("error", "Token无效"));
        }
    }

    // 获取管理员分类
    @GetMapping("/admin-categories")
    public ResponseEntity<?> getAdminCategories(@RequestHeader("Authorization") String authHeader) {
        System.out.println("getAdminCategories called");
        try {
            // 验证token（只需要验证用户已登录，不需要storeId）
            String token = authHeader.substring(7);
            System.out.println("Token: " + token.substring(0, Math.min(20, token.length())) + "...");
            Long userId = jwtUtil.getUserIdFromToken(token);
            System.out.println("UserId from token: " + userId);
            if (userId == null) {
                return ResponseEntity.status(401).body(Map.of("error", "Token无效"));
            }

            // 查询所有启用的管理员分类
            String sql = "SELECT id, name, description, parent_id, level, sort_order, icon_url, " +
                        "is_active, created_by, updated_by, created_at, updated_at " +
                        "FROM bk_product_categories " +
                        "WHERE is_active = 1 " +
                        "ORDER BY level, sort_order, name";

            List<AdminCategory> categories = jdbcTemplate.query(sql, new RowMapper<AdminCategory>() {
                @Override
                public AdminCategory mapRow(ResultSet rs, int rowNum) throws SQLException {
                    AdminCategory category = new AdminCategory();
                    category.setId(rs.getLong("id"));
                    category.setName(rs.getString("name"));
                    category.setDescription(rs.getString("description"));
                    category.setParentId(rs.getLong("parent_id"));
                    if (rs.wasNull()) category.setParentId(null);
                    category.setLevel(rs.getInt("level"));
                    category.setSortOrder(rs.getInt("sort_order"));
                    category.setIconUrl(rs.getString("icon_url"));
                    category.setIsActive(rs.getInt("is_active"));
                    category.setCreatedBy(rs.getLong("created_by"));
                    category.setUpdatedBy(rs.getLong("updated_by"));
                    if (rs.wasNull()) category.setUpdatedBy(null);
                    category.setCreatedAt(rs.getTimestamp("created_at").toLocalDateTime());
                    category.setUpdatedAt(rs.getTimestamp("updated_at").toLocalDateTime());
                    return category;
                }
            });

            System.out.println("Admin categories found: " + categories.size());
            return ResponseEntity.ok(Map.of("categories", categories));
        } catch (Exception e) {
            e.printStackTrace();
            System.out.println("Error in getAdminCategories: " + e.getMessage());
            return ResponseEntity.status(500).body(Map.of("error", "获取管理员分类失败"));
        }
    }

    // 获取店铺选择的管理员分类映射
    @GetMapping("/store/admin-category-mappings")
    public ResponseEntity<?> getStoreAdminCategoryMappings(@RequestHeader("Authorization") String authHeader) {
        System.out.println("getStoreAdminCategoryMappings called");
        try {
            String token = authHeader.substring(7);
            System.out.println("Token: " + token.substring(0, Math.min(20, token.length())) + "...");
            Long storeId = jwtUtil.getStoreIdFromToken(token);
            System.out.println("StoreId from token: " + storeId);
            if (storeId == null) {
                return ResponseEntity.status(403).body(Map.of("error", "Token中没有有效的店铺信息"));
            }

            // 查询店铺选择的管理员分类映射，并关联管理员分类信息
            String sql = "SELECT m.id, m.store_id, m.bk_category_id, m.custom_name, m.sort_order, " +
                        "m.is_active, m.created_at, m.updated_at, " +
                        "c.name, c.description, c.parent_id, c.level, c.sort_order as c_sort_order, " +
                        "c.icon_url, c.is_active as c_is_active, c.created_by, c.updated_by, " +
                        "c.created_at as c_created_at, c.updated_at as c_updated_at " +
                        "FROM store_bk_category_mapping m " +
                        "LEFT JOIN bk_product_categories c ON m.bk_category_id = c.id " +
                        "WHERE m.store_id = ? AND m.is_active = 1 " +
                        "ORDER BY m.sort_order, c.name";

            List<StoreAdminCategoryMapping> mappings = jdbcTemplate.query(sql, new RowMapper<StoreAdminCategoryMapping>() {
                @Override
                public StoreAdminCategoryMapping mapRow(ResultSet rs, int rowNum) throws SQLException {
                    StoreAdminCategoryMapping mapping = new StoreAdminCategoryMapping();
                    mapping.setId(rs.getLong("id"));
                    mapping.setStoreId(rs.getLong("store_id"));
                    mapping.setBkCategoryId(rs.getLong("bk_category_id"));
                    mapping.setCustomName(rs.getString("custom_name"));
                    mapping.setSortOrder(rs.getInt("sort_order"));
                    mapping.setIsActive(rs.getInt("is_active"));
                    mapping.setCreatedAt(rs.getTimestamp("created_at").toLocalDateTime());
                    mapping.setUpdatedAt(rs.getTimestamp("updated_at").toLocalDateTime());

                    // 设置关联的管理员分类信息
                    AdminCategory adminCategory = new AdminCategory();
                    adminCategory.setId(rs.getLong("bk_category_id"));
                    adminCategory.setName(rs.getString("name"));
                    adminCategory.setDescription(rs.getString("description"));
                    adminCategory.setParentId(rs.getLong("parent_id"));
                    if (rs.wasNull()) adminCategory.setParentId(null);
                    adminCategory.setLevel(rs.getInt("level"));
                    adminCategory.setSortOrder(rs.getInt("c_sort_order"));
                    adminCategory.setIconUrl(rs.getString("icon_url"));
                    adminCategory.setIsActive(rs.getInt("c_is_active"));
                    adminCategory.setCreatedBy(rs.getLong("created_by"));
                    adminCategory.setUpdatedBy(rs.getLong("updated_by"));
                    if (rs.wasNull()) adminCategory.setUpdatedBy(null);
                    adminCategory.setCreatedAt(rs.getTimestamp("c_created_at").toLocalDateTime());
                    adminCategory.setUpdatedAt(rs.getTimestamp("c_updated_at").toLocalDateTime());

                    mapping.setAdminCategory(adminCategory);

                    return mapping;
                }
            }, storeId);

            return ResponseEntity.ok(Map.of("mappings", mappings));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "获取映射失败"));
        }
    }

    // 选择管理员分类
    @PostMapping("/store/admin-category-mappings")
    public ResponseEntity<?> selectAdminCategory(@RequestHeader("Authorization") String authHeader,
                                                @RequestBody Map<String, Object> body) {
        try {
            String token = authHeader.substring(7);
            Long storeId = jwtUtil.getStoreIdFromToken(token);
            if (storeId == null) {
                return ResponseEntity.status(403).body(Map.of("error", "Token中没有有效的店铺信息"));
            }

            Long bkCategoryId = Long.valueOf(body.get("bk_category_id").toString());
            String customName = body.get("custom_name") != null ? body.get("custom_name").toString() : null;

            // 检查是否已经选择过该分类
            String checkSql = "SELECT COUNT(*) FROM store_bk_category_mapping WHERE store_id = ? AND bk_category_id = ?";
            Integer count = jdbcTemplate.queryForObject(checkSql, Integer.class, storeId, bkCategoryId);

            if (count > 0) {
                return ResponseEntity.badRequest().body(Map.of("error", "该分类已选择"));
            }

            // 获取当前店铺的映射数量作为排序值
            String countMappingSql = "SELECT COUNT(*) FROM store_bk_category_mapping WHERE store_id = ?";
            Integer sortOrder = jdbcTemplate.queryForObject(countMappingSql, Integer.class, storeId);

            // 插入映射记录
            String insertSql = "INSERT INTO store_bk_category_mapping (store_id, bk_category_id, custom_name, sort_order, is_active) " +
                              "VALUES (?, ?, ?, ?, 1)";
            jdbcTemplate.update(insertSql, storeId, bkCategoryId, customName, sortOrder);

            // 记录活动日志
            Long userId = jwtUtil.getUserIdFromToken(token);
            ActivityLog activityLog = new ActivityLog(
                userId,
                storeId,
                "SELECT_ADMIN_CATEGORY",
                "选择管理员分类：" + bkCategoryId
            );
            activityLogRepository.save(activityLog);

            return ResponseEntity.ok(Map.of("message", "选择成功"));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "选择失败"));
        }
    }

    // 取消选择管理员分类
    @DeleteMapping("/store/admin-category-mappings/{mappingId}")
    public ResponseEntity<?> unselectAdminCategory(@RequestHeader("Authorization") String authHeader,
                                                  @PathVariable Long mappingId) {
        try {
            String token = authHeader.substring(7);
            Long storeId = jwtUtil.getStoreIdFromToken(token);
            if (storeId == null) {
                return ResponseEntity.status(403).body(Map.of("error", "Token中没有有效的店铺信息"));
            }

            // 验证映射属于当前店铺
            String checkSql = "SELECT COUNT(*) FROM store_bk_category_mapping WHERE id = ? AND store_id = ?";
            Integer count = jdbcTemplate.queryForObject(checkSql, Integer.class, mappingId, storeId);

            if (count == 0) {
                return ResponseEntity.status(403).body(Map.of("error", "无权限操作"));
            }

            // 删除映射
            String deleteSql = "DELETE FROM store_bk_category_mapping WHERE id = ? AND store_id = ?";
            jdbcTemplate.update(deleteSql, mappingId, storeId);

            // 记录活动日志
            Long userId = jwtUtil.getUserIdFromToken(token);
            ActivityLog activityLog = new ActivityLog(
                userId,
                storeId,
                "UNSELECT_ADMIN_CATEGORY",
                "取消选择管理员分类映射：" + mappingId
            );
            activityLogRepository.save(activityLog);

            return ResponseEntity.ok(Map.of("message", "取消选择成功"));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "取消选择失败"));
        }
    }

    // 更新管理员分类映射
    @PutMapping("/store/admin-category-mappings/{mappingId}")
    public ResponseEntity<?> updateAdminCategoryMapping(@RequestHeader("Authorization") String authHeader,
                                                       @PathVariable Long mappingId,
                                                       @RequestBody Map<String, Object> body) {
        try {
            String token = authHeader.substring(7);
            Long storeId = jwtUtil.getStoreIdFromToken(token);
            if (storeId == null) {
                return ResponseEntity.status(403).body(Map.of("error", "Token中没有有效的店铺信息"));
            }

            // 验证映射属于当前店铺
            String checkSql = "SELECT COUNT(*) FROM store_bk_category_mapping WHERE id = ? AND store_id = ?";
            Integer count = jdbcTemplate.queryForObject(checkSql, Integer.class, mappingId, storeId);

            if (count == 0) {
                return ResponseEntity.status(403).body(Map.of("error", "无权限操作"));
            }

            // 构建更新SQL
            StringBuilder updateSql = new StringBuilder("UPDATE store_bk_category_mapping SET ");
            List<Object> params = new ArrayList<>();

            if (body.containsKey("custom_name")) {
                updateSql.append("custom_name = ?, ");
                params.add(body.get("custom_name"));
            }

            if (body.containsKey("sort_order")) {
                updateSql.append("sort_order = ?, ");
                params.add(Integer.valueOf(body.get("sort_order").toString()));
            }

            if (body.containsKey("is_active")) {
                updateSql.append("is_active = ?, ");
                params.add(Integer.valueOf(body.get("is_active").toString()));
            }

            // 移除最后一个逗号和空格
            updateSql.setLength(updateSql.length() - 2);

            updateSql.append(" WHERE id = ? AND store_id = ?");
            params.add(mappingId);
            params.add(storeId);

            jdbcTemplate.update(updateSql.toString(), params.toArray());

            // 记录活动日志
            Long userId = jwtUtil.getUserIdFromToken(token);
            ActivityLog activityLog = new ActivityLog(
                userId,
                storeId,
                "UPDATE_ADMIN_CATEGORY_MAPPING",
                "更新管理员分类映射：" + mappingId
            );
            activityLogRepository.save(activityLog);

            return ResponseEntity.ok(Map.of("message", "更新成功"));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "更新失败"));
        }
    }

    // 获取统一的分类选项（店铺分类 + 已选择的管理员分类）
    @GetMapping("/unified-options")
    public ResponseEntity<?> getUnifiedCategoryOptions(@RequestHeader("Authorization") String authHeader) {
        try {
            String token = authHeader.substring(7);
            Long storeId = jwtUtil.getStoreIdFromToken(token);
            if (storeId == null) {
                return ResponseEntity.status(403).body(Map.of("error", "Token中没有有效的店铺信息"));
            }

            List<CategoryOption> options = new ArrayList<>();

            // 1. 获取店铺分类
            String storeCategorySql = "SELECT c.id, c.name, c.description, c.is_active, c.created_at " +
                                    "FROM categories c " +
                                    "WHERE c.store_id = ? AND c.is_active = 1 " +
                                    "ORDER BY c.sort_order, c.name";

            List<Map<String, Object>> storeCategories = jdbcTemplate.queryForList(storeCategorySql, storeId);

            for (Map<String, Object> row : storeCategories) {
                CategoryOption option = new CategoryOption();
                option.setId(Long.valueOf(row.get("id").toString()));
                option.setName(row.get("name").toString());
                option.setType("store");
                option.setDescription(row.get("description") != null ? row.get("description").toString() : null);
                option.setIsActive(Integer.valueOf(row.get("is_active").toString()));
                options.add(option);
            }

            // 2. 获取已选择的管理员分类
            String adminCategorySql = "SELECT m.id as mapping_id, m.bk_category_id, " +
                                    "COALESCE(m.custom_name, c.name) as display_name, " +
                                    "c.description, c.is_active as c_is_active, m.is_active as m_is_active, " +
                                    "c.id, c.name, c.parent_id, c.level, c.sort_order, c.icon_url, " +
                                    "c.created_by, c.updated_by, c.created_at, c.updated_at " +
                                    "FROM store_bk_category_mapping m " +
                                    "LEFT JOIN bk_product_categories c ON m.bk_category_id = c.id " +
                                    "WHERE m.store_id = ? AND m.is_active = 1 AND c.is_active = 1 " +
                                    "ORDER BY m.sort_order, c.name";

            List<Map<String, Object>> adminCategories = jdbcTemplate.queryForList(adminCategorySql, storeId);

            for (Map<String, Object> row : adminCategories) {
                CategoryOption option = new CategoryOption();
                option.setId(Long.valueOf(row.get("bk_category_id").toString()));
                option.setName(row.get("display_name").toString());
                option.setType("admin");
                option.setDescription(row.get("description") != null ? row.get("description").toString() : null);
                option.setIsActive(Integer.valueOf(row.get("m_is_active").toString()));

                // 设置管理员分类详细信息
                AdminCategory adminCategory = new AdminCategory();
                adminCategory.setId(Long.valueOf(row.get("id").toString()));
                adminCategory.setName(row.get("name").toString());
                adminCategory.setDescription(row.get("description") != null ? row.get("description").toString() : null);
                adminCategory.setParentId(row.get("parent_id") != null ? Long.valueOf(row.get("parent_id").toString()) : null);
                adminCategory.setLevel(Integer.valueOf(row.get("level").toString()));
                adminCategory.setSortOrder(Integer.valueOf(row.get("sort_order").toString()));
                adminCategory.setIconUrl(row.get("icon_url") != null ? row.get("icon_url").toString() : null);
                adminCategory.setIsActive(Integer.valueOf(row.get("c_is_active").toString()));
                adminCategory.setCreatedBy(Long.valueOf(row.get("created_by").toString()));
                adminCategory.setUpdatedBy(row.get("updated_by") != null ? Long.valueOf(row.get("updated_by").toString()) : null);
                // 时间字段需要特殊处理，这里暂时跳过

                option.setAdminCategory(adminCategory);

                // 设置映射信息
                StoreAdminCategoryMapping mapping = new StoreAdminCategoryMapping();
                mapping.setId(Long.valueOf(row.get("mapping_id").toString()));
                mapping.setBkCategoryId(Long.valueOf(row.get("bk_category_id").toString()));
                mapping.setCustomName(row.get("custom_name") != null ? row.get("custom_name").toString() : null);
                option.setMapping(mapping);

                options.add(option);
            }

            return ResponseEntity.ok(Map.of("options", options));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "获取分类选项失败"));
        }
    }
}