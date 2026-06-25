package com.tiktok.android_app.network

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 分片上传管理器
 * 支持断点续传，使用视频哈希值识别视频
 */
class ChunkUploadManager(
    private val context: Context,
    private val apiService: VideoUploadApiService,
    private val videoFile: File,
    private val chunkSize: Int = 2 * 1024 * 1024 // 默认2MB，更大的分片减少请求次数
) {
    companion object {
        private const val TAG = "ChunkUploadManager"
        
        // 用于存储上传状态的 SharedPreferences
        private const val PREFS_NAME = "chunk_upload_prefs"
        private const val KEY_UPLOAD_ID = "upload_id"
        private const val KEY_FILE_NAME = "file_name"
        private const val KEY_FILE_HASH = "file_hash"
        private const val KEY_TOTAL_CHUNKS = "total_chunks"
        
        // 存储已上传分片的key前缀
        private const val KEY_CHUNKS_PREFIX = "chunks_"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private var uploadId: String? = null
    private var fileHash: String? = null
    
    // 取消标志
    private val isCancelled = AtomicBoolean(false)
    
    // 回调接口
    interface UploadProgressListener {
        fun onProgress(currentChunk: Int, totalChunks: Int, progress: Int)  // 0-100
        fun onProcessing()  // 分片上传完成，正在后台处理（合并、上传OSS等）
        fun onSuccess(videoId: Long)
        fun onError(error: String)
    }
    
    private var listener: UploadProgressListener? = null
    
    fun setProgressListener(listener: UploadProgressListener) {
        this.listener = listener
    }

    /**
     * 获取视频总大小
     */
    fun getFileSize(): Long = videoFile.length()

    /**
     * 计算总分片数
     */
    fun getTotalChunks(): Int {
        val fileSize = getFileSize()
        return ((fileSize + chunkSize - 1) / chunkSize).toInt()
    }

    /**
     * 计算文件的MD5哈希值（只计算文件大小+前16KB+后16KB，兼顾速度和准确性）
     */
    fun calculateFileHash(): String {
        try {
            val digest = MessageDigest.getInstance("MD5")
            val fileSize = getFileSize()
            
            // 添加文件大小
            digest.update(fileSize.toString().toByteArray())
            
            RandomAccessFile(videoFile, "r").use { raf ->
                // 读取前16KB
                val headerBuffer = ByteArray(16384)
                val headerBytesRead = raf.read(headerBuffer)
                if (headerBytesRead > 0) {
                    digest.update(headerBuffer, 0, headerBytesRead)
                }
                
                // 读取后16KB（如果文件足够大）
                if (fileSize > 32768) {
                    raf.seek(fileSize - 16384)
                    val footerBuffer = ByteArray(16384)
                    val footerBytesRead = raf.read(footerBuffer)
                    if (footerBytesRead > 0) {
                        digest.update(footerBuffer, 0, footerBytesRead)
                    }
                } else {
                    // 文件太小，读取整个文件
                    raf.seek(0)
                    val fullBuffer = ByteArray(fileSize.toInt())
                    raf.read(fullBuffer)
                    digest.update(fullBuffer)
                }
            }
            
            val hashBytes = digest.digest()
            return hashBytes.joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            Log.e(TAG, "计算文件哈希失败", e)
            // 降级为简单方案：只用文件名+大小
            return "${videoFile.name}_${getFileSize()}"
        }
    }

    /**
     * 检查服务器上是否有该视频未完成的上传任务
     */
    private suspend fun checkServerForResume(): Pair<String?, List<Int>>? = withContext(Dispatchers.IO) {
        try {
            val hash = fileHash ?: calculateFileHash()
            val fileSizeValue = getFileSize()
            val response = apiService.checkResume(hash, fileSizeValue).execute()
            
            if (response.isSuccessful && response.body()?.code == 200) {
                val data = response.body()?.data
                if (data != null && data.upload_id != null) {
                    // 验证fileSize是否匹配（防止hash碰撞导致使用了错误的session）
                    val serverFileSize = data.file_size
                    if (serverFileSize != null && serverFileSize != fileSizeValue) {
                        Log.w(TAG, "服务器上的文件大小不匹配: 本地=$fileSizeValue, 服务器=$serverFileSize, 可能是hash碰撞，忽略服务器上的session")
                        return@withContext null
                    }
                    
                    Log.d(TAG, "服务器上存在未完成的上传: ${data.upload_id}, 已上传: ${data.uploaded_chunks}")
                    return@withContext Pair(data.upload_id, data.uploaded_chunks ?: emptyList())
                }
            }
            return@withContext null
        } catch (e: Exception) {
            Log.e(TAG, "检查服务器断点失败", e)
            return@withContext null
        }
    }

    /**
     * 开始分片上传
     * 如果有未完成的上传，则尝试断点续传
     */
    suspend fun startUpload(
        title: String,
        description: String,
        tags: String,
        privacy: Int,
        duration: Int,
        width: Int,
        height: Int,
        fps: Int,
        bitrate: Long,
        format: String
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            // 重置取消标志
            isCancelled.set(false)
            
            // 计算文件哈希值
            fileHash = calculateFileHash()
            Log.d(TAG, "视频哈希值: $fileHash, 文件大小: ${getFileSize()}")
            
            // 1. 首先检查本地是否有未完成的上传
            val savedUploadId = prefs.getString(KEY_UPLOAD_ID, null)
            val savedFileHash = prefs.getString(KEY_FILE_HASH, null)
            val savedFileName = prefs.getString(KEY_FILE_NAME, null)
            
            if (savedUploadId != null && savedFileHash == fileHash && savedFileName == videoFile.name) {
                // 本地有记录，尝试断点续传
                Log.d(TAG, "本地发现未完成的上传，尝试断点续传: $savedUploadId")
                uploadId = savedUploadId
                val result = resumeUpload()
                if (result) return@withContext result
            }
            
            // 2. 检查服务器上是否有未完成的上传
            val serverResume = checkServerForResume()
            if (serverResume != null) {
                val (serverUploadId, uploadedChunks) = serverResume
                uploadId = serverUploadId
                
                // 保存本地状态
                saveUploadState()
                
                // 继续上传未完成的分片
                Log.d(TAG, "服务器发现未完成上传，继续: uploadId=$uploadId, 已上传分片: $uploadedChunks")
                return@withContext uploadChunks(uploadedChunks.toSet())
            }
            
            // 3. 开始新的上传 - 初始化
            return@withContext startNewUpload(
                title, description, tags, privacy, 
                duration, width, height, fps, bitrate, format
            )
        } catch (e: Exception) {
            Log.e(TAG, "分片上传失败", e)
            listener?.onError(e.message ?: "上传失败")
            false
        }
    }

    /**
     * 开始新的分片上传
     */
    private suspend fun startNewUpload(
        title: String,
        description: String,
        tags: String,
        privacy: Int,
        duration: Int,
        width: Int,
        height: Int,
        fps: Int,
        bitrate: Long,
        format: String
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            // 准备请求参数
            val fileNameBody = videoFile.name.toRequestBody("multipart/form-data".toMediaTypeOrNull())
            val fileHashBody = fileHash?.toRequestBody("multipart/form-data".toMediaTypeOrNull())
            val fileSizeBody = getFileSize().toString().toRequestBody("multipart/form-data".toMediaTypeOrNull())
            val chunkSizeBody = chunkSize.toString().toRequestBody("multipart/form-data".toMediaTypeOrNull())
            val titleBody = title.toRequestBody("multipart/form-data".toMediaTypeOrNull())
            val descBody = description.toRequestBody("multipart/form-data".toMediaTypeOrNull())
            val tagsBody = tags.toRequestBody("multipart/form-data".toMediaTypeOrNull())
            val privacyBody = privacy.toString().toRequestBody("multipart/form-data".toMediaTypeOrNull())
            val durationBody = duration.toString().toRequestBody("multipart/form-data".toMediaTypeOrNull())
            val widthBody = width.toString().toRequestBody("multipart/form-data".toMediaTypeOrNull())
            val heightBody = height.toString().toRequestBody("multipart/form-data".toMediaTypeOrNull())
            val fpsBody = fps.toString().toRequestBody("multipart/form-data".toMediaTypeOrNull())
            val bitrateBody = bitrate.toString().toRequestBody("multipart/form-data".toMediaTypeOrNull())
            val formatBody = format.toRequestBody("multipart/form-data".toMediaTypeOrNull())

            val response = apiService.initUpload(
                fileName = fileNameBody,
                fileHash = fileHashBody,
                fileSize = fileSizeBody,
                chunkSize = chunkSizeBody,
                title = titleBody,
                description = descBody,
                tags = tagsBody,
                privacy = privacyBody,
                duration = durationBody,
                width = widthBody,
                height = heightBody,
                fps = fpsBody,
                bitrate = bitrateBody,
                format = formatBody
            ).execute()

            if (response.isSuccessful && response.body()?.code == 200) {
                val data = response.body()?.data
                if (data != null) {
                    uploadId = data.upload_id
                    
                    // 保存上传状态
                    saveUploadState()
                    
                    // 开始上传分片
                    return@withContext uploadChunks()
                }
            }
            
            Log.e(TAG, "初始化上传失败: ${response.body()?.message}")
            listener?.onError(response.body()?.message ?: "初始化上传失败")
            false
        } catch (e: Exception) {
            Log.e(TAG, "初始化上传失败", e)
            listener?.onError(e.message ?: "初始化上传失败")
            false
        }
    }

    /**
     * 断点续传
     */
    private suspend fun resumeUpload(): Boolean = withContext(Dispatchers.IO) {
        try {
            val currentUploadId = uploadId ?: return@withContext false
            
            // 获取已上传的分片列表
            val response = apiService.getUploadedChunks(currentUploadId).execute()
            
            if (response.isSuccessful && response.body()?.code == 200) {
                val uploadedChunks = response.body()?.data?.uploaded_chunks?.toSet() ?: emptySet()
                
                Log.d(TAG, "已上传的分片: $uploadedChunks")
                
                // 更新保存的分片状态
                saveChunksState(uploadedChunks)
                
                // 继续上传未完成的分片
                return@withContext uploadChunks(uploadedChunks)
            }
            
            // 如果获取失败，重新开始
            Log.w(TAG, "获取已上传分片失败，重新开始")
            clearUploadState()
            false
        } catch (e: Exception) {
            Log.e(TAG, "断点续传失败", e)
            clearUploadState()
            false
        }
    }

    /**
     * 上传所有分片
     */
    private suspend fun uploadChunks(skipChunks: Set<Int> = emptySet()): Boolean = withContext(Dispatchers.IO) {
        val currentUploadId = uploadId ?: return@withContext false
        val totalChunks = getTotalChunks()
        
        try {
            RandomAccessFile(videoFile, "r").use { raf ->
                val buffer = ByteArray(chunkSize)
                
                for (chunkIndex in 0 until totalChunks) {
                    // 检查是否已取消
                    if (checkCancelled()) {
                        Log.d(TAG, "上传已取消")
                        return@withContext false
                    }
                    
                    // 跳过已上传的分片
                    if (skipChunks.contains(chunkIndex)) {
                        val progress = ((chunkIndex + 1) * 100) / totalChunks
                        listener?.onProgress(chunkIndex + 1, totalChunks, progress)
                        continue
                    }
                    
                    // 读取分片数据
                    raf.seek(chunkIndex.toLong() * chunkSize)
                    val bytesRead = raf.read(buffer)
                    
                    if (bytesRead <= 0) continue
                    
                    // 创建分片文件
                    val chunkData = if (bytesRead == chunkSize) {
                        buffer.copyOf()
                    } else {
                        buffer.copyOf(bytesRead)
                    }
                    
                    // 上传分片
                    val chunkFile = File(context.cacheDir, "chunk_${chunkIndex}.tmp")
                    chunkFile.writeBytes(chunkData)
                    
                    val uploaded = uploadSingleChunk(currentUploadId, chunkIndex, chunkFile)
                    
                    // 删除临时分片文件
                    chunkFile.delete()
                    
                    if (!uploaded) {
                        Log.e(TAG, "上传分片 $chunkIndex 失败")
                        listener?.onError("上传分片失败")
                        return@withContext false
                    }
                    
                    // 保存分片状态
                    saveSingleChunkState(chunkIndex)
                    
                    // 更新进度
                    val progress = ((chunkIndex + 1) * 100) / totalChunks
                    listener?.onProgress(chunkIndex + 1, totalChunks, progress)
                }
            }
            
            // 所有分片上传完成，正在后台处理（合并分片、上传到OSS等）
            listener?.onProcessing()
            
            // 完成上传（可能需要处理缺少的分片）
            return@withContext completeUpload()
            
        } catch (e: Exception) {
            Log.e(TAG, "上传分片失败", e)
            listener?.onError(e.message ?: "上传分片失败")
            false
        }
    }

    /**
     * 上传单个分片
     */
    private fun uploadSingleChunk(uploadId: String, chunkIndex: Int, chunkFile: File): Boolean {
        try {
            val uploadIdBody = uploadId.toRequestBody("multipart/form-data".toMediaTypeOrNull())
            val chunkIndexBody = chunkIndex.toString().toRequestBody("multipart/form-data".toMediaTypeOrNull())
            val chunkBody = chunkFile.asRequestBody("application/octet-stream".toMediaTypeOrNull())
            val chunkPart = MultipartBody.Part.createFormData("chunk", chunkFile.name, chunkBody)

            val response = apiService.uploadChunk(
                uploadId = uploadIdBody,
                chunkIndex = chunkIndexBody,
                chunk = chunkPart
            ).execute()

            return response.isSuccessful && response.body()?.code == 200
        } catch (e: Exception) {
            Log.e(TAG, "上传分片 $chunkIndex 失败", e)
            return false
        }
    }

    /**
     * 完成上传（suspend函数，支持处理缺少分片的情况）
     */
    private suspend fun completeUpload(): Boolean {
        val currentUploadId = uploadId ?: return false
        
        return withContext(Dispatchers.IO) {
            try {
                val uploadIdBody = currentUploadId.toRequestBody("multipart/form-data".toMediaTypeOrNull())
                
                val response = apiService.completeUpload(uploadIdBody).execute()
                
                if (response.isSuccessful && response.body()?.code == 200) {
                    val data = response.body()?.data
                    
                    // 检查是否有缺少的分片
                    val missingChunks = data?.missing_chunks
                    if (!missingChunks.isNullOrEmpty()) {
                        // 有缺少的分片，需要继续上传
                        Log.w(TAG, "分片上传不完整，缺少分片: $missingChunks，继续上传...")
                        
                        // 上传缺少的分片
                        val uploadResult = uploadChunks(missingChunks.toSet())
                        if (!uploadResult) {
                            listener?.onError("上传缺少的分片失败")
                            return@withContext false
                        }
                        
                        // 再次尝试完成上传（递归调用）
                        return@withContext completeUpload()
                    }
                    
                    // 所有分片都已上传完成
                    val videoId = data?.video_id ?: 0
                    
                    // 清理上传状态
                    clearUploadState()
                    
                    listener?.onSuccess(videoId)
                    return@withContext true
                }
                
                val errorMsg = response.body()?.message ?: "完成上传失败"
                Log.e(TAG, errorMsg)
                listener?.onError(errorMsg)
                return@withContext false
            } catch (e: Exception) {
                Log.e(TAG, "完成上传失败", e)
                listener?.onError(e.message ?: "完成上传失败")
                return@withContext false
            }
        }
    }

    /**
     * 保存上传状态
     */
    private fun saveUploadState() {
        prefs.edit().apply {
            putString(KEY_UPLOAD_ID, uploadId)
            putString(KEY_FILE_NAME, videoFile.name)
            putString(KEY_FILE_HASH, fileHash)
            putInt(KEY_TOTAL_CHUNKS, getTotalChunks())
            apply()
        }
    }

    /**
     * 保存已上传的分片状态
     */
    private fun saveSingleChunkState(chunkIndex: Int) {
        val key = KEY_CHUNKS_PREFIX + uploadId
        val chunks = prefs.getStringSet(key, mutableSetOf())?.toMutableSet() ?: mutableSetOf()
        chunks.add(chunkIndex.toString())
        prefs.edit().putStringSet(key, chunks).apply()
    }

    /**
     * 保存已上传的分片集合
     */
    private fun saveChunksState(uploadedChunks: Set<Int>) {
        val key = KEY_CHUNKS_PREFIX + uploadId
        val chunks = uploadedChunks.map { it.toString() }.toSet()
        prefs.edit().putStringSet(key, chunks).apply()
    }

    /**
     * 清理上传状态
     */
    fun clearUploadState() {
        val key = KEY_CHUNKS_PREFIX + uploadId
        prefs.edit()
            .remove(KEY_UPLOAD_ID)
            .remove(KEY_FILE_NAME)
            .remove(KEY_FILE_HASH)
            .remove(KEY_TOTAL_CHUNKS)
            .remove(key)
            .apply()
        uploadId = null
        fileHash = null
    }

    /**
     * 取消上传
     */
    fun cancelUpload() {
        isCancelled.set(true)
        clearUploadState()
    }
    
    /**
     * 检查是否已取消
     */
    private fun checkCancelled(): Boolean {
        return isCancelled.get()
    }

    /**
     * 检查是否有未完成的上传（基于哈希值）
     */
    fun hasUnfinishedUpload(): Boolean {
        val savedFileHash = prefs.getString(KEY_FILE_HASH, null)
        val currentHash = calculateFileHash()
        return savedFileHash == currentHash && prefs.getString(KEY_UPLOAD_ID, null) != null
    }
}
