package com.tiktok.merchant.controller;

import com.tiktok.merchant.config.JwtUtil;
import com.tiktok.merchant.entity.ActivityLog;
import com.tiktok.merchant.entity.Categories;
import com.tiktok.merchant.entity.ProductImages;
import com.tiktok.merchant.entity.ProductSkus;
import com.tiktok.merchant.entity.Products;
import com.tiktok.merchant.repository.ActivityLogRepository;
import com.tiktok.merchant.repository.CategoryRepository;
import com.tiktok.merchant.repository.ProductImagesRepository;
import com.tiktok.merchant.repository.ProductRepository;
import com.tiktok.merchant.repository.ProductSkusRepository;
import com.tiktok.merchant.service.OssService;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductSkusRepository productSkusRepository;

    @Autowired
    private ProductImagesRepository productImagesRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private OssService ossService;

    @Value("${oss.endpoint}")
    private String ossEndpoint;

    @Value("${oss.bucket-name}")
    private String bucketName;

    @Value("${oss.access-key-id}")
    private String accessKeyId;

    @Value("${oss.access-key-secret}")
    private String accessKeySecret;

    @GetMapping
    public ResponseEntity<?> getProducts(@RequestHeader("Authorization") String authHeader,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "10") int size,
                                         @RequestParam(required = false) Long category_id,
                                         @RequestParam(required = false) String category_type,
                                         @RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) Integer is_active,
                                         @RequestParam(required = false) String sort_field,
                                         @RequestParam(required = false) String sort_order) {
        try {
            String token = authHeader.substring(7);
            jwtUtil.validateToken(token);
            
            // 从token获取当前商家的storeId
            Long currentStoreId = jwtUtil.getStoreIdFromToken(token);
            if (currentStoreId == null) {
                return ResponseEntity.status(403).body(Map.of("error", "无权访问"));
            }

            Pageable pageable = PageRequest.of(page, size);

            List<Products> products;
            if (keyword != null && !keyword.trim().isEmpty()) {
                if (is_active != null) {
                    products = productRepository.findByStoreIdAndTitleContainingAndIsActiveAndIsDeleted(currentStoreId, keyword.trim(), is_active, 0);
                } else {
                    products = productRepository.findByStoreIdAndTitleContainingAndIsDeleted(currentStoreId, keyword.trim(), 0);
                }
            } else if (category_id != null) {
                // 根据 category_type 区分查询用户自定义分类和系统分类
                if (category_type != null && "admin".equals(category_type)) {
                    // 系统分类：通过映射表查找该店铺关联的映射ID，然后查询商品
                    if (is_active != null) {
                        products = productRepository.findByStoreIdAndCategoryIdAndCategoryTypeAndIsActiveAndNotDeleted(currentStoreId, category_id, category_type, is_active);
                    } else {
                        products = productRepository.findByStoreIdAndCategoryIdAndCategoryTypeAndIsDeleted(currentStoreId, category_id, category_type, 0);
                    }
                } else {
                    // 用户自定义分类（默认）或 category_type 为 store
                    if (is_active != null) {
                        products = productRepository.findByStoreIdAndCategoryIdAndCategoryTypeAndIsActiveAndNotDeleted(currentStoreId, category_id, "store", is_active);
                    } else {
                        products = productRepository.findByStoreIdAndCategoryIdAndCategoryTypeAndIsDeleted(currentStoreId, category_id, "store", 0);
                    }
                }
            } else {
                if (is_active != null) {
                    products = productRepository.findByStoreIdAndIsActiveAndIsDeletedOrderByCreatedAtDesc(currentStoreId, is_active, 0);
                } else {
                    products = productRepository.findByStoreIdAndIsDeletedOrderByCreatedAtDesc(currentStoreId, 0);
                }
            }

            // 根据排序参数对商品列表进行排序
            if (sort_field != null && !sort_field.isEmpty() && sort_order != null && !sort_order.isEmpty()) {
                if ("price".equals(sort_field)) {
                    products.sort((p1, p2) -> {
                        List<ProductSkus> skus1 = productSkusRepository.findByProductId(p1.getId());
                        List<ProductSkus> skus2 = productSkusRepository.findByProductId(p2.getId());

                        BigDecimal minPrice1 = skus1.stream()
                            .map(ProductSkus::getPrice)
                            .min(BigDecimal::compareTo)
                            .orElse(p1.getBasePrice());

                        BigDecimal minPrice2 = skus2.stream()
                            .map(ProductSkus::getPrice)
                            .min(BigDecimal::compareTo)
                            .orElse(p2.getBasePrice());

                        int comparison = minPrice1.compareTo(minPrice2);
                        return "desc".equals(sort_order) ? -comparison : comparison;
                    });
                } else if ("created_at".equals(sort_field)) {
                    products.sort((p1, p2) -> {
                        int comparison = p1.getCreatedAt().compareTo(p2.getCreatedAt());
                        return "desc".equals(sort_order) ? -comparison : comparison;
                    });
                }
            }

            // 手动分页
            int start = (int) pageable.getOffset();
            int end = Math.min(start + pageable.getPageSize(), products.size());
            List<Products> pageContent = products.subList(start, end);

            List<Map<String, Object>> productList = pageContent.stream().map(product -> {
                List<ProductSkus> skus = productSkusRepository.findByProductId(product.getId());
                List<ProductImages> images = productImagesRepository.findByProductIdOrderBySortOrder(product.getId());

                BigDecimal minPrice = skus.stream()
                    .map(ProductSkus::getPrice)
                    .min(BigDecimal::compareTo)
                    .orElse(product.getBasePrice());

                // 获取分类名称
                String categoryName = null;
                if (product.getCategoryId() != null) {
                    if ("store".equals(product.getCategoryType())) {
                        // 店铺分类：从categories表获取
                        Categories category = categoryRepository.findById(product.getCategoryId()).orElse(null);
                        if (category != null) {
                            categoryName = category.getName();
                        }
                    } else if ("admin".equals(product.getCategoryType())) {
                        // 系统分类：直接从bk_product_categories表获取
                        String sql = "SELECT name FROM bk_product_categories WHERE id = ?";
                        try {
                            categoryName = jdbcTemplate.queryForObject(sql, String.class, product.getCategoryId());
                        } catch (Exception e) {
                            categoryName = null;
                        }
                    }
                }

                return Map.of(
                    "id", product.getId(),
                    "title", product.getTitle(),
                    "subtitle", product.getSubtitle(),
                    "category_id", product.getCategoryId(),
                    "category_name", categoryName,
                    "minPrice", minPrice,
                    "images", images.stream().map(img -> Map.of(
                        "url", img.getUrl(),
                        "sortOrder", img.getSortOrder()
                    )).collect(Collectors.toList()),
                    "skuCount", skus.size(),
                    "isActive", product.getIsActive(),
                    "createdAt", product.getCreatedAt()
                );
            }).collect(Collectors.toList());

            return ResponseEntity.ok(Map.of(
                "products", productList,
                "total", products.size(),
                "page", page,
                "size", size
            ));
        } catch (Exception e) {
            return ResponseEntity.status(401).body(Map.of("error", "Token无效"));
        }
    }

    @PostMapping
    public ResponseEntity<?> createProduct(@RequestHeader("Authorization") String authHeader,
                                           @RequestBody Map<String, Object> body) {
        try {
            String token = authHeader.substring(7);
            Long storeId = jwtUtil.getStoreIdFromToken(token);

            LocalDateTime now = LocalDateTime.now();
            Products product = new Products();
            product.setStoreId(storeId);
            product.setTitle((String) body.get("title"));
            product.setSubtitle((String) body.get("subtitle"));
            product.setDescription((String) body.get("description"));
            if (body.get("category_id") != null) {
                product.setCategoryId(Long.valueOf(body.get("category_id").toString()));

                // 必须提供category_type参数
                if (body.containsKey("category_type") && body.get("category_type") != null) {
                    String categoryType = body.get("category_type").toString();
                    if ("store".equals(categoryType) || "admin".equals(categoryType)) {
                        product.setCategoryType(categoryType);
                    } else {
                        product.setCategoryType("store"); // 默认值
                    }
                } else {
                    return ResponseEntity.status(400).body(Map.of("error", "创建商品时必须提供category_type参数"));
                }
            } else {
                product.setCategoryType(null); // 不设置分类时为null
            }
            product.setBrand((String) body.get("brand"));
            product.setBasePrice(new BigDecimal(body.get("basePrice").toString()));
            product.setIsActive(1);
            product.setCreatedAt(now);
            product.setUpdatedAt(now);

            Products savedProduct = productRepository.save(product);

            // 记录活动日志
            Long userId = jwtUtil.getUserIdFromToken(token);
            ActivityLog activityLog = new ActivityLog(
                userId,
                storeId,
                "CREATE_PRODUCT",
                "创建商品：" + savedProduct.getTitle()
            );
            activityLog.setRelatedId(savedProduct.getId());
            activityLog.setRelatedType("product");
            activityLogRepository.save(activityLog);

            return ResponseEntity.ok(Map.of(
                "id", savedProduct.getId(),
                "message", "商品创建成功"
            ));
        } catch (Exception e) {
            return ResponseEntity.status(400).body(Map.of("error", "创建商品失败"));
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getProduct(@RequestHeader("Authorization") String authHeader,
                                        @PathVariable Long id) {
        try {
            String token = authHeader.substring(7);
            jwtUtil.validateToken(token);
            
            // 从token获取当前商家的storeId
            Long currentStoreId = jwtUtil.getStoreIdFromToken(token);
            if (currentStoreId == null) {
                return ResponseEntity.status(403).body(Map.of("error", "无权访问"));
            }

            Products product = productRepository.findById(id).orElse(null);
            // 允许查看已下架的商品（isActive may be 0），但不允许查看已逻辑删除的商品
            if (product == null || product.getIsDeleted() != 0) {
                return ResponseEntity.status(404).body(Map.of("error", "商品不存在"));
            }
            
            // 验证商品是否属于当前商家
            if (!product.getStoreId().equals(currentStoreId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权查看此商品"));
            }

            List<ProductSkus> skus = productSkusRepository.findByProductId(id);
            List<ProductImages> images = productImagesRepository.findByProductIdOrderBySortOrder(id);

            // 获取分类名称
            String categoryName = null;
            if (product.getCategoryId() != null) {
                if ("store".equals(product.getCategoryType())) {
                    // 店铺分类：从categories表获取
                    Categories category = categoryRepository.findById(product.getCategoryId()).orElse(null);
                    if (category != null) {
                        categoryName = category.getName();
                    }
                } else if ("admin".equals(product.getCategoryType())) {
                    // 系统分类：直接从bk_product_categories表获取
                    String sql = "SELECT name FROM bk_product_categories WHERE id = ?";
                    try {
                        categoryName = jdbcTemplate.queryForObject(sql, String.class, product.getCategoryId());
                    } catch (Exception e) {
                        categoryName = null;
                    }
                }
            }

            return ResponseEntity.ok(Map.ofEntries(
                Map.entry("id", (Object)product.getId()),
                Map.entry("title", (Object)product.getTitle()),
                Map.entry("subtitle", (Object)product.getSubtitle()),
                Map.entry("description", (Object)product.getDescription()),
                Map.entry("category_id", (Object)product.getCategoryId()),
                Map.entry("category_type", (Object)product.getCategoryType()),
                Map.entry("category_name", (Object)categoryName),
                Map.entry("brand", (Object)product.getBrand()),
                Map.entry("basePrice", (Object)product.getBasePrice()),
                Map.entry("skuCount", (Object)skus.size()),
                Map.entry("createdAt", (Object)product.getCreatedAt()),
                Map.entry("skus", (Object)skus.stream().map(sku -> Map.of(
                    "id", sku.getId(),
                    "skuCode", sku.getSkuCode(),
                    "attrs", sku.getAttrs(),
                    "price", sku.getPrice(),
                    "marketPrice", sku.getMarketPrice()
                )).collect(Collectors.toList())),
                Map.entry("images", (Object)images.stream().map(img -> Map.of(
                    "id", img.getId(),
                    "url", img.getUrl(),
                    "sortOrder", img.getSortOrder()
                )).collect(Collectors.toList()))
            ));
        } catch (Exception e) {
            return ResponseEntity.status(401).body(Map.of("error", "Token无效"));
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updateProduct(@RequestHeader("Authorization") String authHeader,
                                           @PathVariable Long id,
                                           @RequestBody Map<String, Object> body) {
        try {
            String token = authHeader.substring(7);
            jwtUtil.validateToken(token);
            
            // 从token获取当前商家的storeId
            Long currentStoreId = jwtUtil.getStoreIdFromToken(token);
            if (currentStoreId == null) {
                return ResponseEntity.status(403).body(Map.of("error", "无权访问"));
            }

            Products product = productRepository.findById(id).orElse(null);
            if (product == null || product.getIsDeleted() != 0) {
                return ResponseEntity.status(404).body(Map.of("error", "商品不存在"));
            }
            
            // 验证商品是否属于当前商家
            if (!product.getStoreId().equals(currentStoreId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权操作此商品"));
            }

            if (body.containsKey("title")) product.setTitle((String) body.get("title"));
            if (body.containsKey("subtitle")) product.setSubtitle((String) body.get("subtitle"));
            if (body.containsKey("description")) product.setDescription((String) body.get("description"));
            if (body.containsKey("category_id")) {
                if (body.get("category_id") != null) {
                    product.setCategoryId(Long.valueOf(body.get("category_id").toString()));

                    // 必须提供category_type参数
                    if (body.containsKey("category_type") && body.get("category_type") != null) {
                        String categoryType = body.get("category_type").toString();
                        if ("store".equals(categoryType) || "admin".equals(categoryType)) {
                            product.setCategoryType(categoryType);
                        } else {
                            product.setCategoryType("store"); // 默认值
                        }
                    } else {
                        return ResponseEntity.status(400).body(Map.of("error", "更新分类时必须提供category_type参数"));
                    }
                } else {
                    product.setCategoryId(null);
                    product.setCategoryType(null); // 清空分类时也清空类型
                }
            }
            if (body.containsKey("brand")) product.setBrand((String) body.get("brand"));
            if (body.containsKey("basePrice")) {
                product.setBasePrice(new BigDecimal(body.get("basePrice").toString()));
            }

            // 更新修改时间
            product.setUpdatedAt(LocalDateTime.now());

            productRepository.save(product);

            // 记录活动日志
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeIdFromToken = jwtUtil.getStoreIdFromToken(token);
            ActivityLog activityLog = new ActivityLog(
                userId,
                storeIdFromToken,
                "UPDATE_PRODUCT",
                "更新商品：" + product.getTitle()
            );
            activityLog.setRelatedId(product.getId());
            activityLog.setRelatedType("product");
            activityLogRepository.save(activityLog);

            return ResponseEntity.ok(Map.of("message", "商品更新成功"));
        } catch (Exception e) {
            return ResponseEntity.status(400).body(Map.of("error", "更新商品失败"));
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteProduct(@RequestHeader("Authorization") String authHeader,
                                           @PathVariable Long id) {
        try {
            String token = authHeader.substring(7);
            jwtUtil.validateToken(token);
            
            // 从token获取当前商家的storeId
            Long currentStoreId = jwtUtil.getStoreIdFromToken(token);
            if (currentStoreId == null) {
                return ResponseEntity.status(403).body(Map.of("error", "无权访问"));
            }

            Products product = productRepository.findById(id).orElse(null);
            // 如果商品不存在或已逻辑删除，记录状态并返回 404（帮助排查）
            if (product == null || product.getIsDeleted() != 0) {
                // 记录调试信息
                if (product != null) {
                    System.out.println("getProduct: id=" + product.getId() + ", isActive=" + product.getIsActive() + ", isDeleted=" + product.getIsDeleted());
                } else {
                    System.out.println("getProduct: product null for id=" + id);
                }
                return ResponseEntity.status(404).body(Map.of("error", "商品不存在"));
            }
            
            // 验证商品是否属于当前商家
            if (!product.getStoreId().equals(currentStoreId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权操作此商品"));
            }

            // 下架商品而不是物理删除
            product.setIsActive(0);
            productRepository.save(product);

            // 记录活动日志
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeIdFromToken = jwtUtil.getStoreIdFromToken(token);
            ActivityLog activityLog = new ActivityLog(
                userId,
                storeIdFromToken,
                "DELETE_PRODUCT",
                "下架商品：" + product.getTitle()
            );
            activityLog.setRelatedId(product.getId());
            activityLog.setRelatedType("product");
            activityLogRepository.save(activityLog);

            return ResponseEntity.ok(Map.of("message", "商品下架成功"));
        } catch (Exception e) {
            return ResponseEntity.status(400).body(Map.of("error", "下架商品失败"));
        }
    }

    /**
     * 逻辑删除商品（永久删除视图上不显示），与下架不同：删除后商品不可恢复
     */
    @DeleteMapping("/{id}/delete")
    public ResponseEntity<?> deleteProductPermanently(@RequestHeader("Authorization") String authHeader,
                                                      @PathVariable Long id) {
        try {
            String token = authHeader.substring(7);
            jwtUtil.validateToken(token);

            Products product = productRepository.findById(id).orElse(null);
            if (product == null) {
                return ResponseEntity.status(404).body(Map.of("error", "商品不存在"));
            }

            Long storeIdFromToken = jwtUtil.getStoreIdFromToken(token);
            if (storeIdFromToken == null || !product.getStoreId().equals(storeIdFromToken)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权操作此商品"));
            }

            product.setIsDeleted(1);
            productRepository.save(product);

            // 记录活动日志
            Long userId = jwtUtil.getUserIdFromToken(token);
            ActivityLog activityLog = new ActivityLog(
                userId,
                storeIdFromToken,
                "DELETE_PRODUCT",
                "删除商品：" + product.getTitle()
            );
            activityLog.setRelatedId(product.getId());
            activityLog.setRelatedType("product");
            activityLogRepository.save(activityLog);

            return ResponseEntity.ok(Map.of("message", "商品删除成功"));
        } catch (Exception e) {
            return ResponseEntity.status(400).body(Map.of("error", "删除商品失败"));
        }
    }

    /**
     * 上架商品（将 isActive 设为 1）
     */
    @PostMapping("/{id}/publish")
    public ResponseEntity<?> publishProduct(@RequestHeader("Authorization") String authHeader,
                                            @PathVariable Long id) {
        try {
            String token = authHeader.substring(7);
            jwtUtil.validateToken(token);

            Products product = productRepository.findById(id).orElse(null);
            if (product == null || product.getIsDeleted() == 1) {
                return ResponseEntity.status(404).body(Map.of("error", "商品不存在"));
            }

            Long storeIdFromToken = jwtUtil.getStoreIdFromToken(token);
            if (storeIdFromToken == null || !product.getStoreId().equals(storeIdFromToken)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权操作此商品"));
            }

            product.setIsActive(1);
            productRepository.save(product);

            // 记录活动日志
            Long userId = jwtUtil.getUserIdFromToken(token);
            ActivityLog activityLog = new ActivityLog(
                userId,
                storeIdFromToken,
                "PUBLISH_PRODUCT",
                "上架商品：" + product.getTitle()
            );
            activityLog.setRelatedId(product.getId());
            activityLog.setRelatedType("product");
            activityLogRepository.save(activityLog);

            return ResponseEntity.ok(Map.of("message", "商品上架成功"));
        } catch (Exception e) {
            return ResponseEntity.status(400).body(Map.of("error", "上架商品失败"));
        }
    }

    // SKU 管理 API
    @GetMapping("/{productId}/skus")
    public ResponseEntity<?> getProductSkus(@RequestHeader("Authorization") String authHeader,
                                           @PathVariable Long productId) {
        try {
            String token = authHeader.substring(7);
            jwtUtil.validateToken(token);

            // 从token获取当前商家的storeId
            Long currentStoreId = jwtUtil.getStoreIdFromToken(token);
            if (currentStoreId == null) {
                return ResponseEntity.status(403).body(Map.of("error", "无权访问"));
            }

            // 验证商品归属权
            Products product = productRepository.findById(productId).orElse(null);
            // 允许对下架商品进行 SKU 操作，但不允许对已逻辑删除的商品操作
            if (product == null || product.getIsDeleted() != 0) {
                return ResponseEntity.status(404).body(Map.of("error", "商品不存在"));
            }
            
            // 验证商品是否属于当前商家
            if (!product.getStoreId().equals(currentStoreId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权操作此商品"));
            }

            List<ProductSkus> skus = productSkusRepository.findByProductId(productId);
            List<Map<String, Object>> skuList = skus.stream().map(sku -> Map.<String, Object>of(
                "id", sku.getId(),
                "skuCode", sku.getSkuCode(),
                "attrs", sku.getAttrs(),
                "price", sku.getPrice(),
                "marketPrice", sku.getMarketPrice(),
                "createdAt", sku.getCreatedAt()
            )).collect(Collectors.toList());

            return ResponseEntity.ok(Map.of("skus", skuList));
        } catch (Exception e) {
            return ResponseEntity.status(401).body(Map.of("error", "Token无效"));
        }
    }

    @PostMapping("/{productId}/skus")
    public ResponseEntity<?> addProductSku(@RequestHeader("Authorization") String authHeader,
                                          @PathVariable Long productId,
                                          @RequestBody Map<String, Object> body) {
        try {
            String token = authHeader.substring(7);
            jwtUtil.validateToken(token);

            // 从token获取当前商家的storeId
            Long currentStoreId = jwtUtil.getStoreIdFromToken(token);
            if (currentStoreId == null) {
                return ResponseEntity.status(403).body(Map.of("error", "无权访问"));
            }

            // 验证商品归属权
            Products product = productRepository.findById(productId).orElse(null);
            // 允许为下架商品添加 SKU，但不允许针对已逻辑删除商品操作
            if (product == null || product.getIsDeleted() != 0) {
                return ResponseEntity.status(404).body(Map.of("error", "商品不存在"));
            }
            
            // 验证商品是否属于当前商家
            if (!product.getStoreId().equals(currentStoreId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权操作此商品"));
            }

            // 自动生成SKU编码
            List<ProductSkus> existingSkus = productSkusRepository.findByProductId(productId);
            String skuCode = String.format("SKU%06d%03d", productId, existingSkus.size() + 1);

            ProductSkus sku = new ProductSkus();
            sku.setProductId(productId);
            sku.setSkuCode(skuCode);
            // normalize attrs as plain string (trim and enforce length <= 100)
            sku.setAttrs(body.get("attrs") != null ? normalizeAttrs(body.get("attrs")) : null);
            sku.setPrice(new BigDecimal(body.get("price").toString()));
            if (body.get("marketPrice") != null) {
                sku.setMarketPrice(new BigDecimal(body.get("marketPrice").toString()));
            }
            sku.setCreatedAt(LocalDateTime.now());
            sku.setUpdatedAt(LocalDateTime.now());

            ProductSkus savedSku = productSkusRepository.save(sku);

            // 记录活动日志
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeIdFromToken = jwtUtil.getStoreIdFromToken(token);
            ActivityLog activityLog = new ActivityLog(
                userId,
                storeIdFromToken,
                "ADD_PRODUCT_SKU",
                "为商品添加SKU：" + product.getTitle()
            );
            activityLog.setRelatedId(savedSku.getId());
            activityLog.setRelatedType("sku");
            activityLogRepository.save(activityLog);

            return ResponseEntity.ok(Map.of(
                "id", savedSku.getId(),
                "message", "SKU添加成功"
            ));
        } catch (Exception e) {
            return ResponseEntity.status(400).body(Map.of("error", "添加SKU失败"));
        }
    }

    @PutMapping("/{productId}/skus/{skuId}")
    public ResponseEntity<?> updateProductSku(@RequestHeader("Authorization") String authHeader,
                                             @PathVariable Long productId,
                                             @PathVariable Long skuId,
                                             @RequestBody Map<String, Object> body) {
        try {
            String token = authHeader.substring(7);
            jwtUtil.validateToken(token);
            
            // 从token获取当前商家的storeId
            Long currentStoreId = jwtUtil.getStoreIdFromToken(token);
            if (currentStoreId == null) {
                return ResponseEntity.status(403).body(Map.of("error", "无权访问"));
            }

            // 验证商品和SKU归属权
            Products product = productRepository.findById(productId).orElse(null);
            // 允许更新下架商品的 SKU，但不允许对已逻辑删除商品操作
            if (product == null || product.getIsDeleted() != 0) {
                return ResponseEntity.status(404).body(Map.of("error", "商品不存在"));
            }
            
            // 验证商品是否属于当前商家
            if (!product.getStoreId().equals(currentStoreId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权操作此商品"));
            }

            ProductSkus sku = productSkusRepository.findById(skuId).orElse(null);
            if (sku == null || !sku.getProductId().equals(productId)) {
                return ResponseEntity.status(404).body(Map.of("error", "SKU不存在"));
            }

            // SKU编码自动生成，不允许修改
            if (body.containsKey("attrs")) sku.setAttrs(body.get("attrs") != null ? normalizeAttrs(body.get("attrs")) : null);
            if (body.containsKey("price")) sku.setPrice(new BigDecimal(body.get("price").toString()));
            if (body.containsKey("marketPrice")) {
                if (body.get("marketPrice") != null) {
                    sku.setMarketPrice(new BigDecimal(body.get("marketPrice").toString()));
                } else {
                    sku.setMarketPrice(null);
                }
            }
            sku.setUpdatedAt(LocalDateTime.now());

            productSkusRepository.save(sku);

            // 记录活动日志
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeIdFromToken = jwtUtil.getStoreIdFromToken(token);
            ActivityLog activityLog = new ActivityLog(
                userId,
                storeIdFromToken,
                "UPDATE_PRODUCT_SKU",
                "更新商品SKU：" + product.getTitle()
            );
            activityLog.setRelatedId(sku.getId());
            activityLog.setRelatedType("sku");
            activityLogRepository.save(activityLog);

            return ResponseEntity.ok(Map.of("message", "SKU更新成功"));
        } catch (Exception e) {
            return ResponseEntity.status(400).body(Map.of("error", "更新SKU失败"));
        }
    }

    /**
     * Normalize attrs input into a trimmed string with max length 100.
     */
    private String normalizeAttrs(Object raw) {
        if (raw == null) return null;
        String s = raw.toString().trim();
        if (s.length() > 100) {
            return s.substring(0, 100);
        }
        return s;
    }

    @DeleteMapping("/{productId}/skus/{skuId}")
    public ResponseEntity<?> deleteProductSku(@RequestHeader("Authorization") String authHeader,
                                             @PathVariable Long productId,
                                             @PathVariable Long skuId) {
        try {
            String token = authHeader.substring(7);
            jwtUtil.validateToken(token);
            
            // 从token获取当前商家的storeId
            Long currentStoreId = jwtUtil.getStoreIdFromToken(token);
            if (currentStoreId == null) {
                return ResponseEntity.status(403).body(Map.of("error", "无权访问"));
            }

            // 验证商品和SKU归属权
            Products product = productRepository.findById(productId).orElse(null);
            // 允许删除下架商品的 SKU，但不允许对已逻辑删除商品操作
            if (product == null || product.getIsDeleted() != 0) {
                return ResponseEntity.status(404).body(Map.of("error", "商品不存在"));
            }
            
            // 验证商品是否属于当前商家
            if (!product.getStoreId().equals(currentStoreId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权操作此商品"));
            }

            ProductSkus sku = productSkusRepository.findById(skuId).orElse(null);
            if (sku == null || !sku.getProductId().equals(productId)) {
                return ResponseEntity.status(404).body(Map.of("error", "SKU不存在"));
            }

            productSkusRepository.deleteById(skuId);

            // 记录活动日志
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeIdFromToken = jwtUtil.getStoreIdFromToken(token);
            ActivityLog activityLog = new ActivityLog(
                userId,
                storeIdFromToken,
                "DELETE_PRODUCT_SKU",
                "删除商品SKU：" + product.getTitle()
            );
            activityLog.setRelatedId(skuId);
            activityLog.setRelatedType("sku");
            activityLogRepository.save(activityLog);

            return ResponseEntity.ok(Map.of("message", "SKU删除成功"));
        } catch (Exception e) {
            return ResponseEntity.status(400).body(Map.of("error", "删除SKU失败"));
        }
    }

    /**
     * 上传商品图片
     */
    @PostMapping("/{productId}/upload-image")
    public ResponseEntity<?> uploadProductImage(@RequestHeader("Authorization") String authHeader,
                                               @PathVariable Long productId,
                                               @RequestParam("image") MultipartFile file,
                                               @RequestParam(value = "sortOrder", defaultValue = "0") Integer sortOrder) {
        try {
            String token = authHeader.substring(7);
            jwtUtil.validateToken(token);
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeIdFromToken = jwtUtil.getStoreIdFromToken(token);

            // 验证商品归属权
            Products product = productRepository.findById(productId).orElse(null);
            // 允许对下架商品进行图片上传，但禁止已逻辑删除商品操作
            if (product == null || product.getIsDeleted() != 0) {
                return ResponseEntity.status(404).body(Map.of("error", "商品不存在"));
            }

            // 检查商品是否属于当前用户的店铺
            if (storeIdFromToken == null || !product.getStoreId().equals(storeIdFromToken)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权操作此商品"));
            }

            // 验证文件
            if (file.isEmpty()) {
                return ResponseEntity.status(400).body(Map.of("error", "请选择要上传的文件"));
            }

            // 检查文件类型
            String contentType = file.getContentType();
            if (contentType == null || !contentType.startsWith("image/")) {
                return ResponseEntity.status(400).body(Map.of("error", "只允许上传图片文件"));
            }

            // 检查文件大小（限制为5MB）
            if (file.getSize() > 5 * 1024 * 1024) {
                return ResponseEntity.status(400).body(Map.of("error", "图片大小不能超过5MB"));
            }

            // 检查已有图片数量，限制每个商品最多5张图片
            List<ProductImages> existingImages = productImagesRepository.findByProductIdOrderBySortOrder(productId);
            if (existingImages != null && existingImages.size() >= 5) {
                return ResponseEntity.status(400).body(Map.of("error", "每个商品最多上传5张图片"));
            }

            // 生成文件名
            String originalFilename = file.getOriginalFilename();
            String extension = "";
            if (originalFilename != null && originalFilename.contains(".")) {
                extension = originalFilename.substring(originalFilename.lastIndexOf("."));
            }
            String fileName = "products/" + storeIdFromToken + "/" + productId + "/" +
                            System.currentTimeMillis() + "_" + java.util.UUID.randomUUID().toString().substring(0, 8) + extension;

            // 上传到OSS
            String imageUrl = uploadFileToOSS(file, fileName);

            // 确定保存到数据库的排序值（从1开始，如果未传或<=0，放到末尾）
            int finalSortOrder = (sortOrder == null || sortOrder <= 0) ? (existingImages == null ? 0 : existingImages.size() + 1) : sortOrder;

            // 如果插入位置不是末尾，需要把后续图片 sortOrder 加 1（确保不冲突）
            if (existingImages != null && finalSortOrder <= existingImages.size()) {
                for (ProductImages img : existingImages) {
                    if (img.getSortOrder() >= finalSortOrder) {
                        img.setSortOrder(img.getSortOrder() + 1);
                        productImagesRepository.save(img);
                    }
                }
            }

            ProductImages productImage = new ProductImages();
            productImage.setProductId(productId);
            productImage.setUrl(imageUrl);
            productImage.setSortOrder(finalSortOrder);
            productImage.setCreatedAt(LocalDateTime.now());
            productImagesRepository.save(productImage);

            // 记录活动日志
            ActivityLog activityLog = new ActivityLog(
                userId,
                storeIdFromToken,
                "UPLOAD_PRODUCT_IMAGE",
                "上传商品图片：" + product.getTitle()
            );
            activityLog.setRelatedId(productImage.getId());
            activityLog.setRelatedType("product_image");
            activityLogRepository.save(activityLog);

            return ResponseEntity.ok(Map.of(
                "message", "图片上传成功",
                "image", Map.of(
                    "id", productImage.getId(),
                    "url", productImage.getUrl(),
                    "sortOrder", productImage.getSortOrder()
                )
            ));
        } catch (Exception e) {
            return ResponseEntity.status(400).body(Map.of("error", "图片上传失败"));
        }
    }

    /**
     * 删除商品图片
     */
    @DeleteMapping("/{productId}/images/{imageId}")
    public ResponseEntity<?> deleteProductImage(@RequestHeader("Authorization") String authHeader,
                                               @PathVariable Long productId,
                                               @PathVariable Long imageId) {
        try {
            String token = authHeader.substring(7);
            jwtUtil.validateToken(token);
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeIdFromToken = jwtUtil.getStoreIdFromToken(token);

            // 验证商品归属权
            Products product = productRepository.findById(productId).orElse(null);
            // 允许对下架商品进行图片删除与排序操作，但禁止已逻辑删除商品操作
            if (product == null || product.getIsDeleted() != 0) {
                return ResponseEntity.status(404).body(Map.of("error", "商品不存在"));
            }

            // 检查商品是否属于当前用户的店铺
            if (storeIdFromToken == null || !product.getStoreId().equals(storeIdFromToken)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权操作此商品"));
            }

            // 获取图片信息
            ProductImages image = productImagesRepository.findById(imageId).orElse(null);
            if (image == null || !image.getProductId().equals(productId)) {
                return ResponseEntity.status(404).body(Map.of("error", "图片不存在"));
            }

            // 从OSS删除文件
            ossService.deleteObject(image.getUrl());

            // 从数据库删除记录
            int deletedOrder = image.getSortOrder();
            productImagesRepository.deleteById(imageId);

            // 删除后将后续图片的 sortOrder 减 1，保持连续性
            List<ProductImages> remaining = productImagesRepository.findByProductIdOrderBySortOrder(productId);
            for (ProductImages img : remaining) {
                if (img.getSortOrder() > deletedOrder) {
                    img.setSortOrder(img.getSortOrder() - 1);
                    productImagesRepository.save(img);
                }
            }

            // 记录活动日志
            ActivityLog activityLog = new ActivityLog(
                userId,
                storeIdFromToken,
                "DELETE_PRODUCT_IMAGE",
                "删除商品图片：" + product.getTitle()
            );
            activityLog.setRelatedId(imageId);
            activityLog.setRelatedType("product_image");
            activityLogRepository.save(activityLog);

            return ResponseEntity.ok(Map.of("message", "图片删除成功"));
        } catch (Exception e) {
            return ResponseEntity.status(400).body(Map.of("error", "图片删除失败"));
        }
    }

    /**
     * 更新商品图片排序
     */
    @PutMapping("/{productId}/images/{imageId}/sort")
    public ResponseEntity<?> updateImageSort(@RequestHeader("Authorization") String authHeader,
                                            @PathVariable Long productId,
                                            @PathVariable Long imageId,
                                            @RequestBody Map<String, Integer> body) {
        try {
            String token = authHeader.substring(7);
            jwtUtil.validateToken(token);
            Long storeIdFromToken = jwtUtil.getStoreIdFromToken(token);

            // 验证商品归属权
            Products product = productRepository.findById(productId).orElse(null);
            if (product == null || product.getIsActive() != 1) {
                return ResponseEntity.status(404).body(Map.of("error", "商品不存在"));
            }

            // 检查商品是否属于当前用户的店铺
            if (storeIdFromToken == null || !product.getStoreId().equals(storeIdFromToken)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权操作此商品"));
            }

            // 获取图片信息
            ProductImages image = productImagesRepository.findById(imageId).orElse(null);
            if (image == null || !image.getProductId().equals(productId)) {
                return ResponseEntity.status(404).body(Map.of("error", "图片不存在"));
            }

            Integer sortOrder = body.get("sortOrder");
            if (sortOrder == null) {
                return ResponseEntity.status(400).body(Map.of("error", "排序值不能为空"));
            }

            // 更新排序
            image.setSortOrder(sortOrder);
            productImagesRepository.save(image);

            return ResponseEntity.ok(Map.of("message", "图片排序更新成功"));
        } catch (Exception e) {
            return ResponseEntity.status(400).body(Map.of("error", "更新图片排序失败"));
        }
    }

    /**
     * 上传文件到OSS
     */
    private String uploadFileToOSS(MultipartFile file, String fileName) throws Exception {
        OSS ossClient = new OSSClientBuilder().build(ossEndpoint, accessKeyId, accessKeySecret);

        try {
            ossClient.putObject(bucketName, fileName, file.getInputStream());
            // 使用配置的endpoint生成正确的URL
            return String.format("https://%s.%s/%s", bucketName, ossEndpoint.replace("https://", ""), fileName);
        } finally {
            ossClient.shutdown();
        }
    }
}