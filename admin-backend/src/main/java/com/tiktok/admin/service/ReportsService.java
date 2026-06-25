package com.tiktok.admin.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;

/**
 * 举报管理服务接口
 */
public interface ReportsService {

    /**
     * 分页获取举报列表
     * @param pageable 分页参数
     * @param type 举报类型（可选）
     * @param status 处理状态（可选）
     * @param reason 举报原因（可选）
     * @param keyword 关键词搜索（可选）
     * @return 举报分页数据
     */
    Page<Map<String, Object>> getReportsPage(Pageable pageable, Integer type, Integer status, Integer reason, String keyword);

    /**
     * 获取举报详情
     * @param id 举报ID
     * @return 举报详情
     */
    Map<String, Object> getReportDetail(Long id);

    /**
     * 处理举报
     * @param id 举报ID
     * @param status 处理状态（1-通过，2-驳回）
     * @param handleResult 处理结果说明
     * @param penalty 处罚措施（1-警告，2-限制，3-封禁）
     * @param operatorId 操作人ID
     * @return 处理后的举报信息
     */
    Map<String, Object> handleReport(Long id, Integer status, String handleResult, Integer penalty, Long operatorId);

    /**
     * 视频下架
     * @param videoId 视频ID
     * @param operatorId 操作人ID
     * @return 操作结果
     */
    Map<String, Object> offlineVideo(Long videoId, Long operatorId);

    /**
     * 视频删除
     * @param videoId 视频ID
     * @param operatorId 操作人ID
     * @return 操作结果
     */
    Map<String, Object> deleteVideo(Long videoId, Long operatorId);

    /**
     * 编辑视频信息
     * @param videoId 视频ID
     * @param title 新标题
     * @param description 新描述
     * @param operatorId 操作人ID
     * @return 更新后的视频信息
     */
    Map<String, Object> updateVideo(Long videoId, String title, String description, Long operatorId);

    /**
     * 封禁用户
     * @param userId 用户ID
     * @param operatorId 操作人ID
     * @return 操作结果
     */
    Map<String, Object> banUser(Long userId, Long operatorId);

    /**
     * 恢复用户
     * @param userId 用户ID
     * @param operatorId 操作人ID
     * @return 操作结果
     */
    Map<String, Object> unbanUser(Long userId, Long operatorId);

    /**
     * 恢复视频上架
     * @param videoId 视频ID
     * @param operatorId 操作人ID
     * @return 操作结果
     */
    Map<String, Object> restoreVideo(Long videoId, Long operatorId);

    /**
     * 获取视频详情
     * @param videoId 视频ID
     * @return 视频详情
     */
    Map<String, Object> getVideoDetail(Long videoId);
}
