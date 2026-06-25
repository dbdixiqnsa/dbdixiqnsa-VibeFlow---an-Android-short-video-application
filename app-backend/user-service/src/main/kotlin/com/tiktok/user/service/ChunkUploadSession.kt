package com.tiktok.user.service

/**
 * 分片上传会话 - 独立数据类，用于Redis序列化
 */
data class ChunkUploadSession(
    val uploadId: String,
    val userId: Long,
    val fileName: String,
    val fileHash: String,
    val fileSize: Long,
    val chunkSize: Int,
    val totalChunks: Int,
    val uploadedChunks: MutableSet<Int> = mutableSetOf(),
    val title: String?,
    val description: String?,
    val tags: String?,
    val privacy: Int,
    val duration: Long,
    val width: Int,
    val height: Int,
    val fps: Int,
    val bitrate: Long,
    val format: String,
    val videoPath: String? = null,
    val coverPath: String? = null
)
