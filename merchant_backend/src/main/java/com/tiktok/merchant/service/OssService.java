package com.tiktok.merchant.service;

import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.model.GeneratePresignedUrlRequest;
import com.aliyun.oss.model.DeleteObjectsRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URL;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

/**
 * 阿里云OSS服务
 * 用于生成私有bucket文件的签名URL
 */
@Slf4j
@Service
public class OssService {

    @Value("${oss.endpoint}")
    private String ossEndpoint;

    @Value("${oss.bucket-name}")
    private String bucketName;

    @Value("${oss.access-key-id}")
    private String accessKeyId;

    @Value("${oss.access-key-secret}")
    private String accessKeySecret;

    /**
     * 生成OSS文件的签名URL
     * @param ossUrl 完整的OSS URL，如 https://bucket-name.oss-cn-hangzhou.aliyuncs.com/path/to/file.jpg
     * @param expirationMinutes 签名URL过期时间（分钟），默认30分钟
     * @return 签名后的URL
     */
    public String generatePresignedUrl(String ossUrl, int expirationMinutes) {
        if (ossUrl == null || ossUrl.isEmpty()) {
            return ossUrl;
        }

        // 如果不是OSS URL，直接返回原URL
        if (!ossUrl.contains(".oss-")) {
            return ossUrl;
        }

        try {
            // 从OSS URL中提取object key
            String objectKey = extractObjectKeyFromUrl(ossUrl);
            if (objectKey == null) {
                log.warn("无法从OSS URL中提取object key: {}", ossUrl);
                return ossUrl;
            }

            // 创建OSS客户端
            OSS ossClient = new OSSClientBuilder().build(ossEndpoint, accessKeyId, accessKeySecret);

            try {
                // 生成签名URL请求
                GeneratePresignedUrlRequest request = new GeneratePresignedUrlRequest(bucketName, objectKey);

                // 设置过期时间
                LocalDateTime expiration = LocalDateTime.now().plusMinutes(expirationMinutes);
                Date expirationDate = Date.from(expiration.atZone(ZoneId.systemDefault()).toInstant());
                request.setExpiration(expirationDate);

                // 生成签名URL
                URL signedUrl = ossClient.generatePresignedUrl(request);

                log.debug("Generated presigned URL for object: {}, expires at: {}", objectKey, expiration);
                return signedUrl.toString();

            } finally {
                ossClient.shutdown();
            }

        } catch (Exception e) {
            log.error("生成OSS签名URL失败: {}", ossUrl, e);
            // 如果生成签名URL失败，返回原URL
            return ossUrl;
        }
    }

    /**
     * 生成OSS文件的签名URL，默认30分钟过期
     * @param ossUrl 完整的OSS URL
     * @return 签名后的URL
     */
    public String generatePresignedUrl(String ossUrl) {
        return generatePresignedUrl(ossUrl, 30);
    }

    /**
     * 删除OSS文件
     * @param ossUrl 完整的OSS URL
     * @return 是否删除成功
     */
    public boolean deleteObject(String ossUrl) {
        if (ossUrl == null || ossUrl.isEmpty()) {
            return true; // 空URL视为删除成功
        }

        // 如果不是OSS URL，直接返回成功（可能存储在其他地方）
        if (!ossUrl.contains(".oss-")) {
            log.warn("非OSS URL，跳过删除: {}", ossUrl);
            return true;
        }

        try {
            // 从OSS URL中提取object key
            String objectKey = extractObjectKeyFromUrl(ossUrl);
            if (objectKey == null) {
                log.warn("无法从OSS URL中提取object key: {}", ossUrl);
                return false;
            }

            // 创建OSS客户端
            OSS ossClient = new OSSClientBuilder().build(ossEndpoint, accessKeyId, accessKeySecret);

            try {
                // 删除对象
                ossClient.deleteObject(bucketName, objectKey);
                log.info("Successfully deleted OSS object: {}", objectKey);
                return true;

            } finally {
                ossClient.shutdown();
            }

        } catch (Exception e) {
            log.error("删除OSS文件失败: {}", ossUrl, e);
            return false;
        }
    }

    /**
     * 从OSS URL中提取object key
     * 例如：https://bucket-name.oss-cn-hangzhou.aliyuncs.com/uploads/applications/2025/01/18/1640995200000.jpg
     * 返回：uploads/applications/2025/01/18/1640995200000.jpg
     */
    private String extractObjectKeyFromUrl(String ossUrl) {
        try {
            java.net.URI uri = new java.net.URI(ossUrl);
            String path = uri.getPath();
            if (path != null && path.startsWith("/")) {
                return path.substring(1);
            }
            return path;
        } catch (Exception e) {
            log.warn("解析OSS URL失败: {}", ossUrl, e);
            return null;
        }
    }
}