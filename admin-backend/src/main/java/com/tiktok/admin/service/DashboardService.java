package com.tiktok.admin.service;

import com.tiktok.admin.entity.Stores;
import com.tiktok.admin.repository.*;
import com.sun.management.OperatingSystemMXBean;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

import oshi.SystemInfo;
import oshi.hardware.NetworkIF;

/**
 * 仪表板服务 - 增强版
 * 包含用户、视频、商家、订单、直播、商品等全面统计数据
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashboardService {

    private final UsersRepository usersRepository;
    private final VideosRepository videosRepository;
    private final ShopApplicationsRepository shopApplicationsRepository;
    private final ReportsRepository reportsRepository;
    private final ProductsRepository productsRepository;
    private final BkAdminUsersRepository adminUsersRepository;
    private final StoresRepository storesRepository;
    private final CommentsRepository commentsRepository;
    private final LikesRepository likesRepository;
    private final OrdersRepository ordersRepository;
    private final LiveRoomsRepository liveRoomsRepository;
    private final VideoAuditsRepository videoAuditsRepository;
    private final CategoriesRepository categoriesRepository;
    private final DataSource dataSource;

    /**
     * 获取仪表板核心统计数据
     */
    public Map<String, Object> getDashboardStats() {
        Map<String, Object> stats = new HashMap<>();

        // 用户统计
        stats.put("totalUsers", usersRepository.count());
        stats.put("todayRegisteredUsers", getTodayRegisteredUsers());
        stats.put("activeUsers", getActiveUsersCount());
        stats.put("userGrowthRate", calculateUserGrowthRate());

        // 视频统计
        // Videos.audit_status: 0-待审核, 1-审核中, 2-通过, 3-拒绝
        stats.put("totalVideos", videosRepository.count());
        stats.put("todayUploadedVideos", getTodayUploadedVideos());
        stats.put("pendingVideos", videosRepository.countByAuditStatus(0)); // 待审核
        stats.put("approvedVideos", videosRepository.countByAuditStatus(2)); // 已通过 (audit_status=2)
        stats.put("rejectedVideos", videosRepository.countByAuditStatus(3)); // 已拒绝 (audit_status=3)

        // 商家/店铺统计
        stats.put("totalStores", storesRepository.count());
        stats.put("activeStores", storesRepository.countByStatus(Stores.Status.ACTIVE));
        stats.put("pendingApplications", shopApplicationsRepository.countByStatus("SUBMITTED"));
        stats.put("approvedApplications", shopApplicationsRepository.countByStatus("APPROVED"));
        stats.put("rejectedApplications", shopApplicationsRepository.countByStatus("REJECTED"));

        // 商品统计
        stats.put("totalProducts", productsRepository.count());
        stats.put("activeProducts", productsRepository.countByIsActive(1));
        stats.put("todayProducts", getTodayProducts());

        // 订单统计
        stats.put("totalOrders", ordersRepository.count());
        stats.put("todayOrders", getTodayOrders());
        stats.put("pendingOrders", ordersRepository.countByStatus("PENDING"));
        stats.put("completedOrders", ordersRepository.countByStatus("DELIVERED"));

        // 直播统计
        stats.put("totalLiveRooms", liveRoomsRepository.count());
        stats.put("activeLiveRooms", liveRoomsRepository.countByStatus(1));
        stats.put("totalViewers", getTotalLiveViewers());

        // 举报统计
        stats.put("pendingReports", reportsRepository.countByStatus(0));
        stats.put("todayReports", getTodayReports());
        stats.put("handledReports", reportsRepository.countByStatus(1));

        // 互动统计
        stats.put("todayLikes", getTodayLikes());
        stats.put("todayComments", getTodayComments());
        stats.put("totalComments", commentsRepository.count());

        // 分类统计
        stats.put("totalCategories", categoriesRepository.count());

        // 管理员统计
        stats.put("totalAdminUsers", adminUsersRepository.count());
        stats.put("activeAdminUsers", adminUsersRepository.countByIsActive(1));

        return stats;
    }

    /**
     * 获取用户统计数据（用于图表）
     */
    public Map<String, Object> getUserStats() {
        Map<String, Object> userStats = new HashMap<>();

        // 最近30天的用户注册趋势
        List<Map<String, Object>> userTrend = new ArrayList<>();
        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(29);

        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            long count = usersRepository.countByCreatedAtBetween(
                date.atStartOfDay(),
                date.atTime(23, 59, 59)
            );
            userTrend.add(Map.of(
                "date", date.format(DateTimeFormatter.ISO_LOCAL_DATE),
                "count", count
            ));
        }
        userStats.put("userTrend", userTrend);

        // 用户性别分布
        List<Object[]> genderStats = usersRepository.countByGender();
        userStats.put("genderDistribution", genderStats.stream()
            .map(row -> Map.of(
                "gender", row[0] != null ? (row[0].equals(0) ? "未知" : (row[0].equals(1) ? "男" : "女")) : "未知",
                "count", row[1]
            ))
            .collect(Collectors.toList()));

        // 用户活跃度分布（按月份统计最近6个月）
        List<Map<String, Object>> monthlyStats = new ArrayList<>();
        for (int i = 5; i >= 0; i--) {
            LocalDate monthStart = LocalDate.now().minusMonths(i).withDayOfMonth(1);
            LocalDate monthEnd = monthStart.plusMonths(1).minusDays(1);
            long count = usersRepository.countByCreatedAtBetween(
                monthStart.atStartOfDay(),
                monthEnd.atTime(23, 59, 59)
            );
            monthlyStats.add(Map.of(
                "month", monthStart.format(DateTimeFormatter.ofPattern("yyyy-MM")),
                "count", count
            ));
        }
        userStats.put("monthlyRegistration", monthlyStats);

        return userStats;
    }

    /**
     * 获取视频统计数据（用于图表）
     */
    public Map<String, Object> getVideoStats() {
        Map<String, Object> videoStats = new HashMap<>();

        // 最近30天的视频上传趋势
        List<Map<String, Object>> videoTrend = new ArrayList<>();
        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(29);

        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            long count = videosRepository.countByCreatedAtBetween(
                date.atStartOfDay(),
                date.atTime(23, 59, 59)
            );
            videoTrend.add(Map.of(
                "date", date.format(DateTimeFormatter.ISO_LOCAL_DATE),
                "count", count
            ));
        }
        videoStats.put("videoTrend", videoTrend);

        // 视频审核状态分布
        // Videos.audit_status: 0-待审核, 1-审核中, 2-通过, 3-拒绝
        List<Map<String, Object>> auditStatus = new ArrayList<>();
        auditStatus.add(Map.of("status", "待审核", "count", videosRepository.countByAuditStatus(0)));
        auditStatus.add(Map.of("status", "审核中", "count", videosRepository.countByAuditStatus(1)));
        auditStatus.add(Map.of("status", "已通过", "count", videosRepository.countByAuditStatus(2)));
        auditStatus.add(Map.of("status", "已拒绝", "count", videosRepository.countByAuditStatus(3)));
        videoStats.put("auditDistribution", auditStatus);

        // 视频热度分布（按观看量分组）
        List<Map<String, Object>> popularity = new ArrayList<>();
        popularity.add(Map.of("range", "0-100", "count", videosRepository.countByViewCountLessThan(100L)));
        popularity.add(Map.of("range", "100-1000", "count", videosRepository.countByViewCountBetween(100L, 1000L)));
        popularity.add(Map.of("range", "1000-10000", "count", videosRepository.countByViewCountBetween(1000L, 10000L)));
        popularity.add(Map.of("range", "10000+", "count", videosRepository.countByViewCountGreaterThan(10000L)));
        videoStats.put("popularityDistribution", popularity);

        // 视频状态分布（根据Videos实体的status字段）
        List<Map<String, Object>> statusDistribution = new ArrayList<>();
        statusDistribution.add(Map.of("status", "上传中", "count", videosRepository.countByStatus(0)));
        statusDistribution.add(Map.of("status", "处理中", "count", videosRepository.countByStatus(1)));
        statusDistribution.add(Map.of("status", "已完成", "count", videosRepository.countByStatus(2)));
        statusDistribution.add(Map.of("status", "处理失败", "count", videosRepository.countByStatus(3)));
        statusDistribution.add(Map.of("status", "已删除", "count", videosRepository.countByStatus(4)));
        videoStats.put("statusDistribution", statusDistribution);

        return videoStats;
    }

    /**
     * 获取互动统计数据（用于图表）
     */
    public Map<String, Object> getInteractionStats() {
        Map<String, Object> interactionStats = new HashMap<>();

        // 最近30天的互动趋势
        List<Map<String, Object>> interactionTrend = new ArrayList<>();
        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(29);

        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            long likes = getLikesByDate(date);
            long comments = getCommentsByDate(date);
            long shares = getSharesByDate(date);

            interactionTrend.add(Map.of(
                "date", date.format(DateTimeFormatter.ISO_LOCAL_DATE),
                "likes", likes,
                "comments", comments,
                "shares", shares
            ));
        }
        interactionStats.put("interactionTrend", interactionTrend);

        // 互动类型占比
        long totalLikes = likesRepository.count();
        long totalComments = commentsRepository.count();
        List<Map<String, Object>> interactionType = new ArrayList<>();
        interactionType.add(Map.of("type", "点赞", "count", totalLikes));
        interactionType.add(Map.of("type", "评论", "count", totalComments));
        interactionStats.put("interactionTypeDistribution", interactionType);

        return interactionStats;
    }

    /**
     * 获取订单统计数据（用于图表）
     */
    public Map<String, Object> getOrderStats() {
        Map<String, Object> orderStats = new HashMap<>();

        // 最近30天的订单趋势
        List<Map<String, Object>> orderTrend = new ArrayList<>();
        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(29);

        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            long count = ordersRepository.countByCreatedAtBetween(
                date.atStartOfDay(),
                date.atTime(23, 59, 59)
            );
            orderTrend.add(Map.of(
                "date", date.format(DateTimeFormatter.ISO_LOCAL_DATE),
                "count", count
            ));
        }
        orderStats.put("orderTrend", orderTrend);

        // 订单状态分布
        List<Map<String, Object>> statusDistribution = new ArrayList<>();
        statusDistribution.add(Map.of("status", "待支付", "count", ordersRepository.countByStatus("PENDING")));
        statusDistribution.add(Map.of("status", "待发货", "count", ordersRepository.countByStatus("PENDING_SHIPPED")));
        statusDistribution.add(Map.of("status", "已发货", "count", ordersRepository.countByStatus("SHIPPED")));
        statusDistribution.add(Map.of("status", "已完成", "count", ordersRepository.countByStatus("DELIVERED")));
        statusDistribution.add(Map.of("status", "已取消", "count", ordersRepository.countByStatus("CANCELLED")));
        orderStats.put("statusDistribution", statusDistribution);

        return orderStats;
    }

    /**
     * 获取商家/店铺统计数据（用于图表）
     */
    public Map<String, Object> getStoreStats() {
        Map<String, Object> storeStats = new HashMap<>();

        // 最近30天的店铺增长趋势
        List<Map<String, Object>> storeTrend = new ArrayList<>();
        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(29);

        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            long count = storesRepository.countByCreatedAtBetween(
                date.atStartOfDay(),
                date.atTime(23, 59, 59)
            );
            storeTrend.add(Map.of(
                "date", date.format(DateTimeFormatter.ISO_LOCAL_DATE),
                "count", count
            ));
        }
        storeStats.put("storeTrend", storeTrend);

        // 店铺状态分布
        List<Map<String, Object>> statusDistribution = new ArrayList<>();
        statusDistribution.add(Map.of("status", "营业中", "count", storesRepository.countByStatus(Stores.Status.ACTIVE)));
        statusDistribution.add(Map.of("status", "已停用", "count", storesRepository.countByStatus(Stores.Status.SUSPENDED)));
        storeStats.put("statusDistribution", statusDistribution);

        // 商家申请状态分布
        List<Map<String, Object>> applicationStatus = new ArrayList<>();
        applicationStatus.add(Map.of("status", "待审核", "count", shopApplicationsRepository.countByStatus("SUBMITTED")));
        applicationStatus.add(Map.of("status", "审核中", "count", shopApplicationsRepository.countByStatus("PLATFORM_REVIEW")));
        applicationStatus.add(Map.of("status", "已通过", "count", shopApplicationsRepository.countByStatus("APPROVED")));
        applicationStatus.add(Map.of("status", "已拒绝", "count", shopApplicationsRepository.countByStatus("REJECTED")));
        storeStats.put("applicationStatusDistribution", applicationStatus);

        return storeStats;
    }

    /**
     * 获取系统状态信息（真实指标：数据库连通、CPU、物理内存、磁盘、JVM 堆）
     */
    public Map<String, Object> getSystemStatus() {
        Map<String, Object> m = new HashMap<>();
        // 使用更易读的本地时间格式：yyyy-MM-dd HH:mm:ss
        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        m.put("lastHealthCheck", now);
        m.put("serverTime", System.currentTimeMillis());

        // 数据库：真实连通性检测（超时时间适当缩短，避免长时间阻塞健康检查）
        try (Connection conn = dataSource.getConnection()) {
            if (conn.isValid(2)) {
                m.put("databaseStatus", "CONNECTED");
            } else {
                m.put("databaseStatus", "UNHEALTHY");
            }
        } catch (Exception e) {
            log.warn("数据库健康检查失败: {}", e.getMessage());
            m.put("databaseStatus", "DISCONNECTED");
            m.put("databaseMessage", truncate(e.getMessage(), 200));
        }

        // 未集成 Redis：如实返回，前端展示「未配置」
        m.put("cacheStatus", "NOT_CONFIGURED");
        m.put("cacheHitRate", null);
        m.put("cacheMessage", "当前后台未集成 Redis");

        // CPU：系统 CPU 占用（0~1），部分 JVM 首次调用返回 -1，短暂等待后重试
        java.lang.management.OperatingSystemMXBean osBean = ManagementFactory.getOperatingSystemMXBean();
        double cpu = -1;
        if (osBean instanceof OperatingSystemMXBean sunOs) {
            cpu = sunOs.getCpuLoad();
            if (cpu < 0) {
                try {
                    Thread.sleep(200);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                }
                cpu = sunOs.getCpuLoad();
            }
            if (cpu < 0) {
                cpu = sunOs.getProcessCpuLoad();
            }
        }
        double normalizedCpu = cpu >= 0 && cpu <= 1 ? cpu : 0.0;
        m.put("cpuUsage", normalizedCpu);

        // 网络：真实网卡收发速率（两次 API 调用之间差分），与 cpuUsage 完全独立
        fillNetworkThroughput(m);

        // 物理内存使用率
        double memUsage = 0;
        if (osBean instanceof OperatingSystemMXBean sunOs) {
            long total = sunOs.getTotalMemorySize();
            long free = sunOs.getFreeMemorySize();
            if (total > 0) {
                memUsage = (double) (total - free) / total;
            }
        }
        m.put("memoryUsage", clamp01(memUsage));

        // JVM 堆内存使用率（相对 max，若 max 未定义则用 committed）
        MemoryMXBean memoryMXBean = ManagementFactory.getMemoryMXBean();
        MemoryUsage heap = memoryMXBean.getHeapMemoryUsage();
        long heapMax = heap.getMax();
        long heapUsed = heap.getUsed();
        double jvmHeap;
        if (heapMax > 0) {
            jvmHeap = (double) heapUsed / heapMax;
        } else {
            long committed = heap.getCommitted();
            jvmHeap = committed > 0 ? (double) heapUsed / committed : 0;
        }
        m.put("jvmHeapUsage", clamp01(jvmHeap));
        m.put("jvmHeapUsedMb", heapUsed / (1024 * 1024));
        m.put("jvmHeapMaxMb", heapMax > 0 ? heapMax / (1024 * 1024) : null);

        // 磁盘：应用工作目录所在盘符/根分区
        m.put("diskUsage", computeDiskUsageRatio());
        m.put("diskPath", describeDiskPath());

        return m;
    }

    /**
     * 单次请求内两次采样非回环网卡累计字节，得到真实 B/s（与 CPU、与其他请求无关）。
     */
    private void fillNetworkThroughput(Map<String, Object> m) {
        m.put("networkRecvBps", 0.0);
        m.put("networkSentBps", 0.0);
        m.put("networkTotalBps", 0.0);
        m.put("networkReady", false);
        try {
            long[] first = sumNonLoopbackBytes();
            long t1 = System.nanoTime();
            Thread.sleep(280);
            long[] second = sumNonLoopbackBytes();
            long t2 = System.nanoTime();
            double secs = (t2 - t1) / 1_000_000_000.0;
            if (secs < 0.12) {
                return;
            }
            long drx = second[0] - first[0];
            long dtx = second[1] - first[1];
            if (drx < 0) {
                drx = 0;
            }
            if (dtx < 0) {
                dtx = 0;
            }
            m.put("networkRecvBps", drx / secs);
            m.put("networkSentBps", dtx / secs);
            m.put("networkTotalBps", (drx + dtx) / secs);
            m.put("networkReady", true);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.debug("网络吞吐量统计失败: {}", e.getMessage());
        }
    }

    private static long[] sumNonLoopbackBytes() {
        long rxSum = 0;
        long txSum = 0;
        for (NetworkIF nif : new SystemInfo().getHardware().getNetworkIFs()) {
            String name = nif.getName();
            if (name == null) {
                continue;
            }
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.startsWith("lo")
                    || lower.contains("loopback")
                    || "lo".equals(lower)) {
                continue;
            }
            nif.updateAttributes();
            rxSum += Math.max(0L, nif.getBytesRecv());
            txSum += Math.max(0L, nif.getBytesSent());
        }
        return new long[]{rxSum, txSum};
    }

    private static double clamp01(double v) {
        if (v < 0) return 0;
        if (v > 1) return 1;
        return v;
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }

    private static double computeDiskUsageRatio() {
        try {
            Path cwd = Path.of(".").toAbsolutePath().normalize();
            Path root = cwd.getRoot();
            if (root != null && Files.exists(root)) {
                FileStore store = Files.getFileStore(root);
                long total = store.getTotalSpace();
                long usable = store.getUsableSpace();
                if (total > 0) {
                    return clamp01((double) (total - usable) / total);
                }
            }
        } catch (Exception e) {
            log.debug("FileStore 磁盘统计失败: {}", e.getMessage());
        }
        File f = new File(System.getProperty("user.dir", "."));
        long total = f.getTotalSpace();
        long free = f.getFreeSpace();
        if (total > 0) {
            return clamp01((double) (total - free) / total);
        }
        return 0;
    }

    private static String describeDiskPath() {
        try {
            Path root = Path.of(".").toAbsolutePath().normalize().getRoot();
            return root != null ? root.toString() : System.getProperty("user.dir", ".");
        } catch (Exception e) {
            return ".";
        }
    }

    // 辅助方法
    private long getTodayRegisteredUsers() {
        LocalDate today = LocalDate.now();
        return usersRepository.countByCreatedAtBetween(
            today.atStartOfDay(),
            today.atTime(23, 59, 59)
        );
    }

    private long getActiveUsersCount() {
        LocalDate weekAgo = LocalDate.now().minusDays(7);
        return usersRepository.countByCreatedAtAfter(weekAgo.atStartOfDay());
    }

    private double calculateUserGrowthRate() {
        LocalDate today = LocalDate.now();
        LocalDate yesterday = today.minusDays(1);
        LocalDate lastWeekSameDay = today.minusDays(7);

        long todayCount = usersRepository.countByCreatedAtBetween(
            today.atStartOfDay(),
            today.atTime(23, 59, 59)
        );

        long lastWeekCount = usersRepository.countByCreatedAtBetween(
            lastWeekSameDay.atStartOfDay(),
            lastWeekSameDay.atTime(23, 59, 59)
        );

        if (lastWeekCount == 0) return todayCount > 0 ? 100.0 : 0.0;
        return ((double)(todayCount - lastWeekCount) / lastWeekCount) * 100;
    }

    private long getTodayUploadedVideos() {
        LocalDate today = LocalDate.now();
        return videosRepository.countByCreatedAtBetween(
            today.atStartOfDay(),
            today.atTime(23, 59, 59)
        );
    }

    private long getTodayProducts() {
        LocalDate today = LocalDate.now();
        return productsRepository.countByCreatedAtBetween(
            today.atStartOfDay(),
            today.atTime(23, 59, 59)
        );
    }

    private long getTodayOrders() {
        LocalDate today = LocalDate.now();
        return ordersRepository.countByCreatedAtBetween(
            today.atStartOfDay(),
            today.atTime(23, 59, 59)
        );
    }

    private long getTodayReports() {
        LocalDate today = LocalDate.now();
        return reportsRepository.countByCreatedAtBetween(
            today.atStartOfDay(),
            today.atTime(23, 59, 59)
        );
    }

    private long getTodayLikes() {
        LocalDate today = LocalDate.now();
        return likesRepository.countByCreatedAtBetween(
            today.atStartOfDay(),
            today.atTime(23, 59, 59)
        );
    }

    private long getTodayComments() {
        LocalDate today = LocalDate.now();
        return commentsRepository.countByCreatedAtBetween(
            today.atStartOfDay(),
            today.atTime(23, 59, 59)
        );
    }

    private long getLikesByDate(LocalDate date) {
        return likesRepository.countByCreatedAtBetween(
            date.atStartOfDay(),
            date.atTime(23, 59, 59)
        );
    }

    private long getCommentsByDate(LocalDate date) {
        return commentsRepository.countByCreatedAtBetween(
            date.atStartOfDay(),
            date.atTime(23, 59, 59)
        );
    }

    private long getSharesByDate(LocalDate date) {
        // 假设有shares表，如果没有返回0
        return 0;
    }

    private long getTotalLiveViewers() {
        return liveRoomsRepository.sumViewerCountByStatus(1);
    }
}