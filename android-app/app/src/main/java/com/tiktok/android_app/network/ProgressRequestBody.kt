package com.tiktok.android_app.network

import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okio.Buffer
import okio.BufferedSink
import okio.ForwardingSink
import okio.Sink
import okio.buffer
import java.io.File
import java.io.FileInputStream

/**
 * 带上传进度的 RequestBody
 */
class ProgressRequestBody(
    private val file: File,
    private val contentType: MediaType?,
    private val progressListener: (Long, Long) -> Unit
) : RequestBody() {

    override fun contentType(): MediaType? = contentType

    override fun contentLength(): Long = file.length()

    override fun writeTo(sink: BufferedSink) {
        val totalBytes = file.length()
        var uploadedBytes: Long = 0

        FileInputStream(file).use { inputStream ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var read: Int

            while (inputStream.read(buffer).also { read = it } != -1) {
                sink.write(buffer, 0, read)
                uploadedBytes += read
                progressListener(uploadedBytes, totalBytes)
            }
        }
    }
}

/**
 * 带进度监听的 MultipartBody.Part
 */
fun File.asProgressMultipartBody(
    partName: String,
    progressListener: (Long, Long) -> Unit
): MultipartBody.Part {
    val requestBody = ProgressRequestBody(this, "video/mp4".toMediaTypeOrNull(), progressListener)
    return MultipartBody.Part.createFormData(partName, this.name, requestBody)
}
