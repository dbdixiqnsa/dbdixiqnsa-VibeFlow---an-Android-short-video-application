package com.tiktok.user.service

import com.aliyun.oss.OSS
import com.aliyun.oss.OSSClientBuilder
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 简单的阿里云 OSS 上传服务，用于上传用户头像并返回可访问的 URL
 * 配置通过 application.yml 或 Nacos 注入
 */
@Service
class OssService(
    @Value("\${oss.endpoint}") private val ossEndpoint: String,
    @Value("\${oss.bucket-name}") private val bucketName: String,
    @Value("\${oss.access-key-id}") private val accessKeyId: String,
    @Value("\${oss.access-key-secret}") private val accessKeySecret: String
) {
    private val logger = LoggerFactory.getLogger(OssService::class.java)

    /**
     * 上传头像并返回外网访问 URL
     */
    fun uploadAvatar(file: MultipartFile, userId: Long, oldAvatarUrl: String? = null): String {
        // 基本校验，防止未配置凭证导致 SDK 抛出难以理解的异常
        if (accessKeyId.isBlank() || accessKeySecret.isBlank()) {
            throw IllegalStateException("OSS credentials not configured")
        }

        val client: OSS = OSSClientBuilder().build(ossEndpoint, accessKeyId, accessKeySecret)
        try {
            val today = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"))
            val original = file.originalFilename ?: "avatar"
            val ext = original.substringAfterLast('.', "jpg")
            val key = "images/avatars/$today/${userId}_avatar_${System.currentTimeMillis()}.$ext"

            file.inputStream.use { input ->
                client.putObject(bucketName, key, input)
            }

            // 构造外网访问地址：尝试去除协议并使用 bucket.host
            val host = ossEndpoint.removePrefix("https://").removePrefix("http://")
            val url = "https://$bucketName.$host/$key"
            logger.info("Uploaded avatar to OSS: userId=$userId, key=$key, url=$url")

            // 上传成功后尝试删除旧头像（如果传入并能解析出 key）
            try {
                if (!oldAvatarUrl.isNullOrBlank()) {
                    val oldKey = extractKeyFromUrl(oldAvatarUrl)
                    if (!oldKey.isNullOrBlank()) {
                        try {
                            client.deleteObject(bucketName, oldKey)
                            logger.info("Deleted old avatar from OSS: userId=$userId, oldKey=$oldKey")
                        } catch (e: Exception) {
                            logger.warn("Failed to delete old avatar object from OSS for userId=$userId, key=$oldKey", e)
                        }
                    }
                }
            } catch (e: Exception) {
                logger.warn("Failed to parse or delete old avatar for userId=$userId, url=$oldAvatarUrl", e)
            }

            return url
        } finally {
            client.shutdown()
        }
    }

    /**
     * 上传背景封面并返回外网访问 URL
     */
    fun uploadBackgroundCover(file: MultipartFile, userId: Long, oldCoverUrl: String? = null): String {
        // 基本校验，防止未配置凭证导致 SDK 抛出难以理解的异常
        if (accessKeyId.isBlank() || accessKeySecret.isBlank()) {
            throw IllegalStateException("OSS credentials not configured")
        }

        val client: OSS = OSSClientBuilder().build(ossEndpoint, accessKeyId, accessKeySecret)
        try {
            val today = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"))
            val original = file.originalFilename ?: "cover"
            val ext = original.substringAfterLast('.', "jpg")
            val key = "images/covers/$today/${userId}_cover_${System.currentTimeMillis()}.$ext"

            file.inputStream.use { input ->
                client.putObject(bucketName, key, input)
            }

            // 构造外网访问地址：尝试去除协议并使用 bucket.host
            val host = ossEndpoint.removePrefix("https://").removePrefix("http://")
            val url = "https://$bucketName.$host/$key"
            logger.info("Uploaded background cover to OSS: userId=$userId, key=$key, url=$url")

            // 上传成功后尝试删除旧封面（如果传入并能解析出 key）
            try {
                if (!oldCoverUrl.isNullOrBlank()) {
                    val oldKey = extractKeyFromUrl(oldCoverUrl)
                    if (!oldKey.isNullOrBlank()) {
                        try {
                            client.deleteObject(bucketName, oldKey)
                            logger.info("Deleted old background cover from OSS: userId=$userId, oldKey=$oldKey")
                        } catch (e: Exception) {
                            logger.warn("Failed to delete old background cover object from OSS for userId=$userId, key=$oldKey", e)
                        }
                    }
                }
            } catch (e: Exception) {
                logger.warn("Failed to parse or delete old background cover for userId=$userId, url=$oldCoverUrl", e)
            }

            return url
        } finally {
            client.shutdown()
        }
    }

    /**
     * 删除背景封面
     */
    fun deleteBackgroundCover(coverUrl: String) {
        if (accessKeyId.isBlank() || accessKeySecret.isBlank()) {
            throw IllegalStateException("OSS credentials not configured")
        }

        val client: OSS = OSSClientBuilder().build(ossEndpoint, accessKeyId, accessKeySecret)
        try {
            val key = extractKeyFromUrl(coverUrl)
            if (!key.isNullOrBlank()) {
                try {
                    client.deleteObject(bucketName, key)
                    logger.info("Deleted background cover from OSS: key=$key")
                } catch (e: Exception) {
                    logger.warn("Failed to delete background cover object from OSS: key=$key", e)
                }
            }
        } finally {
            client.shutdown()
        }
    }

    /**
     * 上传视频文件并返回外网访问 URL
     */
    fun uploadVideo(file: MultipartFile, userId: Long): String {
        if (accessKeyId.isBlank() || accessKeySecret.isBlank()) {
            throw IllegalStateException("OSS credentials not configured")
        }

        val client: OSS = OSSClientBuilder().build(ossEndpoint, accessKeyId, accessKeySecret)
        try {
            val today = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"))
            val original = file.originalFilename ?: "video"
            val ext = original.substringAfterLast('.', "mp4")
            val key = "videos/$today/${userId}_${System.currentTimeMillis()}.$ext"

            file.inputStream.use { input ->
                client.putObject(bucketName, key, input)
            }

            val host = ossEndpoint.removePrefix("https://").removePrefix("http://")
            val url = "https://$bucketName.$host/$key"
            logger.info("Uploaded video to OSS: userId=$userId, key=$key, url=$url")

            return url
        } finally {
            client.shutdown()
        }
    }

    /**
     * 上传视频封面图片并返回外网访问 URL
     */
    fun uploadVideoCover(file: MultipartFile, userId: Long): String {
        if (accessKeyId.isBlank() || accessKeySecret.isBlank()) {
            throw IllegalStateException("OSS credentials not configured")
        }

        val client: OSS = OSSClientBuilder().build(ossEndpoint, accessKeyId, accessKeySecret)
        try {
            val today = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"))
            val original = file.originalFilename ?: "cover"
            val ext = original.substringAfterLast('.', "jpg")
            val key = "images/covers/$today/${userId}_cover_${System.currentTimeMillis()}.$ext"

            file.inputStream.use { input ->
                client.putObject(bucketName, key, input)
            }

            val host = ossEndpoint.removePrefix("https://").removePrefix("http://")
            val url = "https://$bucketName.$host/$key"
            logger.info("Uploaded video cover to OSS: userId=$userId, key=$key, url=$url")

            return url
        } finally {
            client.shutdown()
        }
    }

    /**
     * 上传视频文件（File类型）
     */
    fun uploadVideoFile(file: java.io.File, userId: Long): String {
        if (accessKeyId.isBlank() || accessKeySecret.isBlank()) {
            throw IllegalStateException("OSS credentials not configured")
        }

        val client: OSS = OSSClientBuilder().build(ossEndpoint, accessKeyId, accessKeySecret)
        try {
            val today = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"))
            val original = file.name
            val ext = original.substringAfterLast('.', "mp4")
            val key = "videos/$today/${userId}_${System.currentTimeMillis()}.$ext"

            client.putObject(bucketName, key, file)

            val host = ossEndpoint.removePrefix("https://").removePrefix("http://")
            val url = "https://$bucketName.$host/$key"
            logger.info("Uploaded video file to OSS: userId=$userId, key=$key, url=$url")

            return url
        } finally {
            client.shutdown()
        }
    }

    /**
     * 删除视频文件
     */
    fun deleteVideo(videoUrl: String) {
        if (accessKeyId.isBlank() || accessKeySecret.isBlank()) {
            throw IllegalStateException("OSS credentials not configured")
        }

        val client: OSS = OSSClientBuilder().build(ossEndpoint, accessKeyId, accessKeySecret)
        try {
            val key = extractKeyFromUrl(videoUrl)
            if (!key.isNullOrBlank()) {
                try {
                    client.deleteObject(bucketName, key)
                    logger.info("Deleted video from OSS: key=$key")
                } catch (e: Exception) {
                    logger.warn("Failed to delete video object from OSS: key=$key", e)
                }
            }
        } finally {
            client.shutdown()
        }
    }

    /**
     * 从 OSS 外链 URL 中解析出对象 key（去掉前面的主机部分）
     * 例如：https://bucket.oss-cn-guangzhou.aliyuncs.com/images/avatars/.... -> images/avatars/...
     */
    private fun extractKeyFromUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return try {
            val uri = java.net.URI(url)
            var path = uri.path ?: return null
            if (path.startsWith("/")) path = path.substring(1)
            path
        } catch (e: Exception) {
            logger.warn("Failed to extract key from url: $url", e)
            null
        }
    }
}


