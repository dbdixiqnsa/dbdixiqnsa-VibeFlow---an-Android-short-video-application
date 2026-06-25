package com.tiktok.admin.service;

import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.model.GeneratePresignedUrlRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.UUID;

/**
 * 阿里云OSS服务
 * 用于生成私有bucket文件的签名URL和删除文件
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

    /**
     * 删除OSS上的文件
     * @param ossUrl 完整的OSS URL
     * @return 是否删除成功
     */
    public boolean deleteFile(String ossUrl) {
        if (ossUrl == null || ossUrl.isEmpty()) {
            return false;
        }

        // 如果不是OSS URL，跳过删除
        if (!ossUrl.contains(".oss-") && !ossUrl.contains(".aliyuncs.com")) {
            log.debug("非OSS URL，跳过删除: {}", ossUrl);
            return false;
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
                // 直接使用deleteObject方法删除文件
                ossClient.deleteObject(bucketName, objectKey);
                log.info("成功删除OSS文件: {}", objectKey);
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
     * 判断URL是否为OSS文件
     * @param url 文件URL
     * @return 是否为OSS文件
     */
    public boolean isOssFile(String url) {
        if (url == null || url.isEmpty()) {
            return false;
        }
        // 匹配OSS域名格式
        return url.contains(".oss-") || url.contains(".aliyuncs.com");
    }

    /**
     * 上传文件到OSS
     * @param file 上传的文件
     * @param folder OSS存储路径文件夹，如 "avatars", "covers"
     * @return 上传后的OSS URL
     */
    public String uploadFile(MultipartFile file, String folder) {
        if (file == null || file.isEmpty()) {
            log.warn("上传文件为空");
            return null;
        }

        // 生成唯一文件名
        String originalFilename = file.getOriginalFilename();
        String extension = "";
        if (originalFilename != null && originalFilename.contains(".")) {
            extension = originalFilename.substring(originalFilename.lastIndexOf("."));
        }
        String fileName = UUID.randomUUID().toString().replace("-", "") + extension;

        // 生成日期路径
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy/MM/dd");
        String datePath = LocalDateTime.now().format(formatter);
        String objectKey = folder + "/" + datePath + "/" + fileName;

        OSS ossClient = null;
        try {
            ossClient = new OSSClientBuilder().build(ossEndpoint, accessKeyId, accessKeySecret);

            // 上传文件
            InputStream inputStream = file.getInputStream();
            ossClient.putObject(bucketName, objectKey, inputStream);

            // 生成访问URL
            String endpointDomain = ossEndpoint.replace("https://", "").replace("http://", "");
            String ossUrl = "https://" + bucketName + "." + endpointDomain + "/" + objectKey;
            log.info("文件上传成功: {}, URL: {}", objectKey, ossUrl);
            return ossUrl;

        } catch (IOException e) {
            log.error("读取上传文件失败", e);
            return null;
        } catch (Exception e) {
            log.error("上传文件到OSS失败", e);
            return null;
        } finally {
            if (ossClient != null) {
                ossClient.shutdown();
            }
        }
    }
}