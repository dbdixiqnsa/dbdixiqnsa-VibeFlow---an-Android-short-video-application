package com.tiktok.mall.controller

import com.tiktok.common.model.ApiResponse
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.bind.annotation.RequestParam
import com.tiktok.mall.service.OssService

@RestController
@RequestMapping("/api/v1/mall")
class UploadController(
    private val ossService: OssService
) {

    @PostMapping("/applications/upload")
    fun uploadApplicationFile(@RequestParam("file") file: MultipartFile): ResponseEntity<ApiResponse<Map<String, String>>> {
        if (file.isEmpty) {
            return ResponseEntity.badRequest().body(ApiResponse.error<Map<String, String>>(400, "empty file"))
        }
        try {
            // 上传到阿里云 OSS，并返回外部可访问 URL
            val url = ossService.uploadApplicationFile(file, "shop_applications")
            return ResponseEntity.ok(ApiResponse.success(mapOf("url" to url)))
        } catch (e: Exception) {
            return ResponseEntity.status(500).body(ApiResponse.error<Map<String, String>>(500, "upload failed: ${e.message}"))
        }
    }
}

