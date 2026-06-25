package com.tiktok.admin.controller;

import com.tiktok.admin.entity.BkShopApplicationStatusHistory;
import com.tiktok.admin.entity.BkAdminUsers;
import com.tiktok.admin.entity.ShopApplicationDocuments;
import com.tiktok.admin.entity.ShopApplications;
import com.tiktok.admin.entity.Stores;
import com.tiktok.admin.repository.BkAdminUsersRepository;
import java.time.LocalDateTime;
import java.util.Date;
import com.tiktok.admin.repository.BkShopApplicationStatusHistoryRepository;
import com.tiktok.admin.repository.ShopApplicationDocumentsRepository;
import com.tiktok.admin.repository.ShopApplicationsRepository;
import com.tiktok.admin.repository.StoresRepository;
import com.tiktok.admin.service.OssService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import jakarta.persistence.criteria.Predicate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Map;
import java.util.Optional;

/**
 * 商家申请管理控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/shop-applications")
@RequiredArgsConstructor
public class ShopApplicationController {

    private final ShopApplicationsRepository shopApplicationsRepository;
    private final ShopApplicationDocumentsRepository shopApplicationDocumentsRepository;
    private final BkShopApplicationStatusHistoryRepository bkShopApplicationStatusHistoryRepository;
    private final BkAdminUsersRepository bkAdminUsersRepository;
    private final StoresRepository storesRepository;
    private final OssService ossService;

    /**
     * 获取商家申请列表
     */
    @GetMapping
    public ResponseEntity<?> getShopApplications(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String merchantType,
            @RequestParam(required = false) String keyword) {

        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());

        Specification<ShopApplications> spec = (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (status != null && !status.isEmpty()) {
                predicates.add(criteriaBuilder.equal(root.get("status"), status));
            }

            if (merchantType != null && !merchantType.isEmpty()) {
                predicates.add(criteriaBuilder.equal(root.get("merchantType"), merchantType));
            }

            if (keyword != null && !keyword.trim().isEmpty()) {
                String searchKeyword = "%" + keyword.trim() + "%";
                Predicate keywordPredicate = criteriaBuilder.or(
                    criteriaBuilder.like(root.get("storeName"), searchKeyword),
                    criteriaBuilder.like(root.get("contactName"), searchKeyword),
                    criteriaBuilder.like(root.get("contactPhone"), searchKeyword),
                    criteriaBuilder.like(root.get("contactEmail"), searchKeyword)
                );
                predicates.add(keywordPredicate);
            }

            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };

        Page<ShopApplications> applications = shopApplicationsRepository.findAll(spec, pageable);

        Map<String, Object> response = Map.of(
            "content", applications.getContent(),
            "totalElements", applications.getTotalElements(),
            "totalPages", applications.getTotalPages(),
            "currentPage", page,
            "size", size
        );

        return ResponseEntity.ok(response);
    }

    /**
     * 获取商家申请详情
     */
    @GetMapping("/{id}")
    public ResponseEntity<?> getShopApplication(@PathVariable Long id) {
        Optional<ShopApplications> application = shopApplicationsRepository.findById(id);
        if (application.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(application.get());
    }

    /**
     * 获取商家申请材料列表
     */
    @GetMapping("/{id}/documents")
    public ResponseEntity<?> getShopApplicationDocuments(@PathVariable Long id) {
        try {
            log.info("开始查询申请ID {} 的文档", id);

            // 验证申请是否存在
            Optional<ShopApplications> application = shopApplicationsRepository.findById(id);
            if (application.isEmpty()) {
                log.warn("申请ID {} 不存在", id);
                return ResponseEntity.notFound().build();
            }

            log.info("找到申请ID {}，开始查询文档", id);
            List<ShopApplicationDocuments> documents = shopApplicationDocumentsRepository
                .findByApplicationId(id);

            log.info("查询到 {} 个文档", documents.size());

            return ResponseEntity.ok(documents);
        } catch (Exception e) {
            log.error("获取申请材料失败: applicationId={}, error={}", id, e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of("error", "获取申请材料失败: " + e.getMessage()));
        }
    }

    /**
     * 获取商家申请审批历史（支持分页）
     */
    @GetMapping("/{id}/history")
    public ResponseEntity<?> getShopApplicationHistory(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "5") int size) {
        // 验证申请是否存在
        Optional<ShopApplications> application = shopApplicationsRepository.findById(id);
        if (application.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        // 分页查询历史记录
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<BkShopApplicationStatusHistory> historyPage = bkShopApplicationStatusHistoryRepository
            .findByApplicationId(id, pageable);

        // 为历史记录添加操作人名称
        List<Map<String, Object>> historyWithNames = historyPage.getContent().stream().map(record -> {
            Map<String, Object> recordMap = new HashMap<>();
            recordMap.put("id", record.getId());
            recordMap.put("applicationId", record.getApplicationId());
            recordMap.put("fromStatus", record.getFromStatus());
            recordMap.put("toStatus", record.getToStatus());
            recordMap.put("reason", record.getReason());
            recordMap.put("note", record.getNote());
            recordMap.put("createdAt", record.getCreatedAt());
            recordMap.put("operatorName", getOperatorName(record.getOperatorAdminId()));
            return recordMap;
        }).toList();

        // 返回分页结果
        Map<String, Object> result = new HashMap<>();
        result.put("content", historyWithNames);
        result.put("totalElements", historyPage.getTotalElements());
        result.put("totalPages", historyPage.getTotalPages());
        result.put("currentPage", page);
        result.put("size", size);
        result.put("hasNext", historyPage.hasNext());

        System.out.println("History pagination: page=" + page + ", size=" + size +
                          ", contentSize=" + historyWithNames.size() +
                          ", totalElements=" + historyPage.getTotalElements() +
                          ", hasNext=" + historyPage.hasNext());

        return ResponseEntity.ok(result);
    }

    /**
     * 批准商家申请
     */
    @PostMapping("/{id}/approve")
    public ResponseEntity<?> approveApplication(@PathVariable Long id, @RequestBody Map<String, String> request) {
        Optional<ShopApplications> applicationOpt = shopApplicationsRepository.findById(id);
        if (applicationOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        ShopApplications application = applicationOpt.get();

        // 超级管理员可以对任何状态的申请进行操作（审核历史会记录状态变更）

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String currentUser = auth.getName();
        Long adminId = getCurrentAdminId();

        String oldStatus = application.getStatus();

        // 更新申请状态
        application.setStatus("APPROVED");
        application.setReviewedAt(LocalDateTime.now());
        application.setAssignedReviewerId(adminId);
        application.setUpdatedAt(LocalDateTime.now());

        shopApplicationsRepository.save(application);

        // 创建店铺记录
        try {
            createStoreForApprovedApplication(application);
            log.info("为商家申请 {} 创建店铺记录成功", id);
        } catch (Exception e) {
            log.error("为商家申请 {} 创建店铺记录失败: {}", id, e.getMessage(), e);
            // 店铺创建失败不影响申请批准，这里只记录错误
        }

        // 记录审批历史
        saveStatusHistory(id, adminId, oldStatus, "APPROVED", null, "管理员批准申请");

        log.info("商家申请 {} 被管理员 {} 批准", id, currentUser);

        return ResponseEntity.ok(Map.of("message", "申请已批准"));
    }

    /**
     * 拒绝商家申请
     */
    @PostMapping("/{id}/reject")
    public ResponseEntity<?> rejectApplication(@PathVariable Long id, @RequestBody RejectRequest request) {
        Optional<ShopApplications> applicationOpt = shopApplicationsRepository.findById(id);
        if (applicationOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        ShopApplications application = applicationOpt.get();

        // 超级管理员可以对任何状态的申请进行操作（审核历史会记录状态变更）

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String currentUser = auth.getName();
        Long adminId = getCurrentAdminId();

        String oldStatus = application.getStatus();

        // 更新申请状态
        application.setStatus("REJECTED");
        application.setRejectionReason(request.getReason());
        application.setReviewedAt(LocalDateTime.now());
        application.setAssignedReviewerId(adminId);
        application.setUpdatedAt(LocalDateTime.now());

        shopApplicationsRepository.save(application);

        // 记录审批历史
        saveStatusHistory(id, adminId, oldStatus, "REJECTED", request.getReason(), "管理员拒绝申请");

        log.info("商家申请 {} 被管理员 {} 拒绝，原因：{}", id, currentUser, request.getReason());

        return ResponseEntity.ok(Map.of("message", "申请已拒绝"));
    }

    /**
     * 获取当前管理员ID
     */
    private Long getCurrentAdminId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth.getName();

        Optional<BkAdminUsers> adminUser = bkAdminUsersRepository.findByUsername(username);
        return adminUser.map(BkAdminUsers::getId).orElse(1L); // 默认返回1L
    }

    /**
     * 获取操作人名称
     */
    private String getOperatorName(Long adminId) {
        if (adminId == null) return "系统";

        Optional<BkAdminUsers> adminUser = bkAdminUsersRepository.findById(adminId);
        return adminUser.map(user -> user.getDisplayName() != null ? user.getDisplayName() : user.getUsername())
                       .orElse("未知管理员");
    }

    /**
     * 保存状态变更历史
     */
    private void saveStatusHistory(Long applicationId, Long operatorAdminId, String fromStatus,
                                 String toStatus, String reason, String note) {
        BkShopApplicationStatusHistory history = new BkShopApplicationStatusHistory();
        history.setApplicationId(applicationId);
        history.setOperatorAdminId(operatorAdminId);
        history.setFromStatus(fromStatus);
        history.setToStatus(toStatus);
        history.setReason(reason);
        history.setNote(note);

        bkShopApplicationStatusHistoryRepository.save(history);
    }

    /**
     * 为批准的申请创建店铺记录
     */
    private void createStoreForApprovedApplication(ShopApplications application) {
        // 检查是否已存在店铺记录（避免重复创建）
        Optional<Stores> existingStore = storesRepository.findByApplicationId(application.getId());
        if (existingStore.isPresent()) {
            log.warn("商家申请 {} 已存在店铺记录，跳过创建", application.getId());
            return;
        }

        // 创建新的店铺记录
        Stores store = new Stores();
        store.setApplicationId(application.getId());
        store.setUserId(application.getUserId());
        store.setName(application.getStoreName());
        store.setStatus(Stores.Status.ACTIVE);

        // 将申请中的联系方式复制到店铺记录
        store.setContactPhone(application.getContactPhone());
        store.setContactEmail(application.getContactEmail());

        // 设置时间字段
        LocalDateTime now = LocalDateTime.now();
        store.setCreatedAt(now);
        store.setUpdatedAt(now);

        storesRepository.save(store);
        log.info("为用户 {} 创建店铺 '{}' 成功", application.getUserId(), application.getStoreName());
    }

    /**
     * 拒绝请求DTO
     */
    public static class RejectRequest {
        private String reason;

        public String getReason() {
            return reason;
        }

        public void setReason(String reason) {
            this.reason = reason;
        }
    }
}