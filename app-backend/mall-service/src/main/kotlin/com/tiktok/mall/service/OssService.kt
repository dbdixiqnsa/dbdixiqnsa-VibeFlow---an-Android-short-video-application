package com.tiktok.mall.service

import com.aliyun.oss.OSS
import com.aliyun.oss.OSSClientBuilder
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 阿里云 OSS 上传服务（与 user-service 中的实现保持一致）
 */
@Service
class OssService(
    @Value("\${oss.endpoint}") private val ossEndpoint: String,
    @Value("\${oss.bucket-name}") private val bucketName: String,
    @Value("\${oss.access-key-id}") private val accessKeyId: String,
    @Value("\${oss.access-key-secret}") private val accessKeySecret: String
) {
    private val logger = LoggerFactory.getLogger(OssService::class.java)

    fun uploadApplicationFile(file: MultipartFile, prefix: String = "applications"): String {
        if (accessKeyId.isBlank() || accessKeySecret.isBlank()) {
            throw IllegalStateException("OSS credentials not configured")
        }
        val client: OSS = OSSClientBuilder().build(ossEndpoint, accessKeyId, accessKeySecret)
        try {
            val today = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"))
            val original = file.originalFilename ?: "file"
            val ext = original.substringAfterLast('.', "jpg")
            val key = "uploads/$prefix/$today/${System.currentTimeMillis()}.$ext"

            file.inputStream.use { input ->
                client.putObject(bucketName, key, input)
            }

            val host = ossEndpoint.removePrefix("https://").removePrefix("http://")
            val url = "https://$bucketName.$host/$key"
            logger.info("Uploaded file to OSS: key=$key, url=$url")
            return url
        } finally {
            client.shutdown()
        }
    }
}

