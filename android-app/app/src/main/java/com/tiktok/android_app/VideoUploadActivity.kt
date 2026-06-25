package com.tiktok.android_app

import android.app.Activity
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Bundle
import android.text.Editable
import android.util.Log
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.chip.Chip
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.VideoUploadApiService
import com.tiktok.android_app.network.ChunkUploadManager
import com.tiktok.android_app.network.asProgressMultipartBody
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream

/**
 * 视频上传页面
 * 功能：
 * 1. 选择相册视频
 * 2. 视频预览
 * 3. 编辑视频信息（标题、描述、标签）
 * 4. 上传到OSS
 * 5. 发布视频
 */
class VideoUploadActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "VideoUploadActivity"
        
        // 视频最大大小 300MB（支持最大300MB视频上传）
        private const val MAX_VIDEO_SIZE_BYTES = 300 * 1024 * 1024L
        
        // 分片大小 2MB（更大的分片可以减少请求次数，提高上传效率）
        const val CHUNK_SIZE = 2 * 1024 * 1024
    }

    private lateinit var videoUploadApi: VideoUploadApiService
    
    // 分片上传管理器（用于取消上传）
    private var chunkUploadManager: ChunkUploadManager? = null

    // UI组件
    private lateinit var backButton: ImageView
    private lateinit var titleText: TextView
    private lateinit var publishButton: TextView
    
    private lateinit var videoPreviewContainer: FrameLayout
    private lateinit var videoView: VideoView
    private lateinit var videoContainer: FrameLayout
    private lateinit var videoThumbnail: ImageView
    private lateinit var videoDurationText: TextView
    private lateinit var emptyVideoHint: TextView
    private lateinit var videoSeekBar: SeekBar
    private lateinit var videoTimeText: TextView
    private lateinit var btnDeleteVideo: ImageButton
    
    private lateinit var titleEdit: EditText
    private lateinit var descriptionEdit: EditText
    private lateinit var titleCountText: TextView
    private lateinit var descriptionCountText: TextView
    private lateinit var tagContainer: com.google.android.material.chip.ChipGroup
    private lateinit var selectedTagsText: TextView
    private lateinit var tagSearchEdit: EditText
    
    private lateinit var privacySpinner: Spinner
    private lateinit var loadingProgress: ProgressBar
    private lateinit var loadingText: TextView
    private lateinit var uploadProgress: ProgressBar
    private lateinit var loadingContainer: View
    private lateinit var contentScrollView: ScrollView
    
    // 选择的视频
    private var selectedVideoUri: Uri? = null
    private var selectedVideoFile: File? = null
    private var videoDurationMs: Long = 0
    private var videoWidth: Int = 0
    private var videoHeight: Int = 0
    private var videoBitrate: Long = 0
    private var videoFps: Int = 30
    
    // 选中的标签
    private val selectedTags = mutableSetOf<String>()
    
    // 标签搜索防抖
    private val tagSearchHandler = Handler(Looper.getMainLooper())
    private var tagSearchRunnable: Runnable? = null
    private val TAG_SEARCH_DEBOUNCE_MS = 300L  // 300ms防抖
    private var allTags: List<String> = emptyList()  // 缓存所有标签

    // 视频播放相关
    private val handler = Handler(Looper.getMainLooper())
    private var isVideoPlaying = false
    private var isSeekBarTracking = false
    private var keyboardHeight = 0

    // 相册选择器
    private val pickVideoLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                handleSelectedVideo(uri)
            }
        }
    }

    // 监听键盘弹出，调整底部占位
    private fun setupKeyboardListener() {
        contentScrollView.viewTreeObserver.addOnGlobalLayoutListener {
            val rect = android.graphics.Rect()
            contentScrollView.getWindowVisibleDisplayFrame(rect)
            val screenHeight = window.decorView.height
            val newKeyboardHeight = screenHeight - rect.bottom

            if (newKeyboardHeight > screenHeight * 0.15) {
                keyboardHeight = newKeyboardHeight
            } else {
                keyboardHeight = 0
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_video_upload)
        
        initViews()
        initApi()
        setupKeyboardListener()
        setupListeners()
        loadRecommendedTags()
    }

    private fun initViews() {
        backButton = findViewById(R.id.backButton)
        titleText = findViewById(R.id.titleText)
        publishButton = findViewById(R.id.publishButton)
        // 默认启用发布按钮
        publishButton.isEnabled = true
        
        videoPreviewContainer = findViewById(R.id.videoPreviewContainer)
        videoContainer = findViewById(R.id.videoContainer)
        videoView = findViewById(R.id.videoView)
        videoThumbnail = findViewById(R.id.videoThumbnail)
        videoDurationText = findViewById(R.id.videoDuration)
        emptyVideoHint = findViewById(R.id.emptyVideoHint)
        videoSeekBar = findViewById(R.id.videoSeekBar)
        videoTimeText = findViewById(R.id.videoTime)
        btnDeleteVideo = findViewById(R.id.btnDeleteVideo)
        
        titleEdit = findViewById(R.id.titleEdit)
        descriptionEdit = findViewById(R.id.descriptionEdit)
        titleCountText = findViewById(R.id.titleCountText)
        descriptionCountText = findViewById(R.id.descriptionCountText)
        tagContainer = findViewById(R.id.tagContainer)
        selectedTagsText = findViewById(R.id.selectedTagsText)
        tagSearchEdit = findViewById(R.id.tagSearchEdit)
        
        privacySpinner = findViewById(R.id.privacySpinner)
        loadingContainer = findViewById(R.id.loadingContainer)
        loadingProgress = findViewById(R.id.loadingProgress)
        loadingText = findViewById(R.id.loadingText)
        uploadProgress = findViewById(R.id.uploadProgress)
        contentScrollView = findViewById(R.id.contentScrollView)
        
        // 隐私设置Spinner - 使用自定义样式和适配器
        val privacyOptions = arrayOf("公开", "仅好友可见", "私密")
        val adapter = PrivacySpinnerAdapter(this, R.layout.spinner_selected_item, R.layout.spinner_dropdown_item, privacyOptions)
        privacySpinner.adapter = adapter
    }

    private fun initApi() {
        videoUploadApi = ApiClient.createService(VideoUploadApiService::class.java)
    }

    private fun setupListeners() {
        // 返回按钮
        backButton.setOnClickListener {
            finish()
        }
        
        publishButton.setOnClickListener {
            publishVideo()
        }

        // 隐私设置Spinner选择监听
        privacySpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                (privacySpinner.adapter as? PrivacySpinnerAdapter)?.setSelectedPosition(position)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // 标题输入框字数统计
        titleEdit.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val length = s?.length ?: 0
                titleCountText.text = "$length/30"
                // 接近上限时变为红色警告
                titleCountText.setTextColor(
                    if (length >= 27) ContextCompat.getColor(this@VideoUploadActivity, R.color.red)
                    else ContextCompat.getColor(this@VideoUploadActivity, R.color.gray)
                )
            }
        })

        // 描述输入框字数统计
        descriptionEdit.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val length = s?.length ?: 0
                descriptionCountText.text = "$length/120"
                // 接近上限时变为红色警告
                descriptionCountText.setTextColor(
                    if (length >= 108) ContextCompat.getColor(this@VideoUploadActivity, R.color.red)
                    else ContextCompat.getColor(this@VideoUploadActivity, R.color.gray)
                )
            }
        })
        
        // 标签搜索框 - 带防抖
        tagSearchEdit.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                // 取消之前的搜索任务
                tagSearchRunnable?.let { tagSearchHandler.removeCallbacks(it) }
                
                // 创建新的搜索任务
                tagSearchRunnable = Runnable {
                    val keyword = s?.toString()?.trim() ?: ""
                    searchTags(keyword)
                }
                
                // 延迟执行搜索
                tagSearchHandler.postDelayed(tagSearchRunnable!!, TAG_SEARCH_DEBOUNCE_MS)
            }
        })

         // 标题输入框 - 点击时滚动到键盘上方
        titleEdit.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                contentScrollView.postDelayed({
                    val editText = titleEdit
                    val rect = android.graphics.Rect()
                    contentScrollView.getWindowVisibleDisplayFrame(rect)
                    val keyboardHeight = rect.bottom
                    if (keyboardHeight > 0) {
                        val scrollY = editText.bottom - contentScrollView.height + keyboardHeight + 50
                        if (scrollY > 0) {
                            contentScrollView.smoothScrollTo(0, scrollY)
                        }
                    }
                }, 300)
            }
        }

        // 描述输入框 - 点击时滚动到键盘上方
        descriptionEdit.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                contentScrollView.postDelayed({
                    val editText = descriptionEdit
                    val rect = android.graphics.Rect()
                    contentScrollView.getWindowVisibleDisplayFrame(rect)
                    val keyboardHeight = rect.bottom
                    if (keyboardHeight > 0) {
                        val scrollY = editText.bottom - contentScrollView.height + keyboardHeight + 50
                        if (scrollY > 0) {
                            contentScrollView.smoothScrollTo(0, scrollY)
                        }
                    }
                }, 300)
            }
        }
        
        // 点击预览区域选择视频或播放/暂停视频
        videoPreviewContainer.setOnClickListener {
            if (selectedVideoUri == null) {
                openVideoPicker()
            } else {
                // 切换播放/暂停
                toggleVideoPlayback()
            }
        }
        
        // VideoView 点击也触发播放/暂停
        videoView.setOnClickListener {
            toggleVideoPlayback()
        }

        // 删除按钮点击事件
        btnDeleteVideo.setOnClickListener {
            clearSelectedVideo()
        }
        
        // SeekBar 开始拖动
        videoSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser && isVideoPlaying) {
                    // 拖动时更新视频时间显示
                    val currentMs = (progress * videoDurationMs) / 100
                    videoTimeText.text = "${formatTime(currentMs)} / ${formatTime(videoDurationMs)}"
                }
            }
            
            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isSeekBarTracking = true
            }
            
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                isSeekBarTracking = false
                seekBar?.let {
                    // 拖动结束后跳转到指定位置
                    val progress = it.progress
                    val seekPosition = (progress * videoView.duration) / 100
                    videoView.seekTo(seekPosition)
                }
            }
        })
    }
    
    /**
     * 切换视频播放/暂停
     */
    private fun toggleVideoPlayback() {
        if (isVideoPlaying) {
            videoView.pause()
            isVideoPlaying = false
        } else {
            videoView.start()
            isVideoPlaying = true
            startProgressUpdate()
        }
    }
    
    /**
     * 启动进度条更新
     */
    private fun startProgressUpdate() {
        handler.post(object : Runnable {
            override fun run() {
                if (isVideoPlaying && !isSeekBarTracking) {
                    val currentPosition = videoView.currentPosition
                    val duration = videoView.duration
                    if (duration > 0) {
                        val progress = (currentPosition * 100) / duration
                        videoSeekBar.progress = progress
                        videoTimeText.text = "${formatTime(currentPosition.toLong())} / ${formatTime(duration.toLong())}"
                    }
                }
                handler.postDelayed(this, 500)
            }
        })
    }
    
    /**
     * 格式化时间
     */
    private fun formatTime(timeMs: Long): String {
        val seconds = (timeMs / 1000).toInt()
        val minutes = seconds / 60
        val secs = seconds % 60
        return String.format("%d:%02d", minutes, secs)
    }

    /**
     * 打开视频选择器（只显示视频）
     */
    private fun openVideoPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "video/*"
        }
        pickVideoLauncher.launch(intent)
    }

    /**
     * 处理选择的视频
     */
    private fun handleSelectedVideo(uri: Uri) {
        selectedVideoUri = uri
        
        try {
            // 检查文件大小
            val fileSize = getFileSize(uri)
            if (fileSize > MAX_VIDEO_SIZE_BYTES) {
                UnifiedToast.showError(this, "视频大小不能超过300MB")
                return
            }
            if (fileSize <= 0) {
                UnifiedToast.showError(this, "无法读取视频文件")
                return
            }
            
            // 复制视频到临时文件
            selectedVideoFile = copyVideoToTemp(uri)
            
            if (selectedVideoFile == null) {
                UnifiedToast.showError(this, "视频处理失败，请重试")
                return
            }
            
            // 获取视频信息
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(this, uri)
            
            // 获取时长
            val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            videoDurationMs = durationStr?.toLongOrNull() ?: 0
            
            // 获取分辨率
            val widthStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val heightStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            videoWidth = widthStr?.toIntOrNull() ?: 0
            videoHeight = heightStr?.toIntOrNull() ?: 0

            // 获取码率
            val bitrateStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
            videoBitrate = bitrateStr?.toLongOrNull() ?: 0

            // 获取帧率
            val fpsStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
            videoFps = fpsStr?.toIntOrNull() ?: 30

            retriever.release()
            
            // 更新UI
            updateVideoPreview()
            
        } catch (e: Exception) {
            Log.e(TAG, "处理视频失败", e)
            UnifiedToast.showError(this, "视频处理失败，请重试")
        }
    }

    /**
     * 清空选中的视频
     */
    private fun clearSelectedVideo() {
        // 停止视频播放
        videoView.stopPlayback()

        // 清空选中的视频
        selectedVideoUri = null
        selectedVideoFile = null

        // 重置视频信息
        videoDurationMs = 0
        videoWidth = 0
        videoHeight = 0
        videoBitrate = 0
        videoFps = 30

        // 重置UI状态
        videoView.visibility = View.GONE
        videoThumbnail.visibility = View.VISIBLE
        videoThumbnail.setImageDrawable(null)
        videoDurationText.visibility = View.VISIBLE
        videoSeekBar.visibility = View.GONE
        videoTimeText.visibility = View.GONE
        emptyVideoHint.visibility = View.VISIBLE
        btnDeleteVideo.visibility = View.GONE

        // 重置进度条
        videoSeekBar.progress = 0

        // 重置播放状态
        isVideoPlaying = false
    }
    
    /**
     * 获取文件大小
     */
    private fun getFileSize(uri: Uri): Long {
        return try {
            contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                pfd.statSize
            } ?: 0
        } catch (e: Exception) {
            Log.e(TAG, "获取文件大小失败", e)
            0
        }
    }

    /**
     * 复制视频到临时文件
     */
    private fun copyVideoToTemp(uri: Uri): File? {
        return try {
            val inputStream = contentResolver.openInputStream(uri)
            val tempFile = File(cacheDir, "temp_video_${System.currentTimeMillis()}.mp4")
            val outputStream = FileOutputStream(tempFile)
            
            inputStream?.use { input ->
                outputStream.use { output ->
                    input.copyTo(output)
                }
            }
            
            tempFile
        } catch (e: Exception) {
            Log.e(TAG, "复制视频失败", e)
            null
        }
    }

    /**
     * 更新视频预览
     */
    private fun updateVideoPreview() {
        selectedVideoUri?.let { uri ->
            // 设置 VideoView
            videoView.setVideoURI(uri)
            
            // 视频准备好后开始播放
            videoView.setOnPreparedListener { mp ->
                mp.isLooping = true  // 循环播放
                
                // 计算 VideoView 的大小，实现 centerCrop 效果
                val containerWidth = videoContainer.width
                val containerHeight = videoContainer.height
                
                // 获取视频实际尺寸
                val videoW = mp.videoWidth
                val videoH = mp.videoHeight
                
                if (containerWidth > 0 && containerHeight > 0 && videoW > 0 && videoH > 0) {
                    val containerRatio = containerWidth.toFloat() / containerHeight.toFloat()
                    val videoRatio = videoW.toFloat() / videoH.toFloat()
                    
                    val finalWidth: Int
                    val finalHeight: Int
                    
                    if (videoRatio > containerRatio) {
                        // 视频更宽，以高度为基准填满，宽度超出部分被裁剪
                        finalHeight = containerHeight
                        finalWidth = (containerHeight * videoRatio).toInt()
                    } else {
                        // 视频更高，以宽度为基准填满，高度超出部分被裁剪
                        finalWidth = containerWidth
                        finalHeight = (containerWidth / videoRatio).toInt()
                    }
                    
                    // 设置 VideoView 的大小并居中
                    val layoutParams = videoView.layoutParams
                    layoutParams.width = finalWidth
                    layoutParams.height = finalHeight
                    videoView.layoutParams = layoutParams
                }
                
                // 开始播放
                videoView.start()
                isVideoPlaying = true
                
                // 初始化进度条
                videoSeekBar.max = 100
                videoSeekBar.progress = 0
                
                // 显示时间
                val duration = videoView.duration
                videoTimeText.text = "0:00 / ${formatTime(duration.toLong())}"
                
                // 开始更新进度
                startProgressUpdate()
            }
            
            // 视频播放完成时循环播放
            videoView.setOnCompletionListener {
                videoView.start()
            }
            
            // 显示视频控件，隐藏缩略图（因为开始播放视频了）
            videoView.visibility = View.VISIBLE
            videoThumbnail.visibility = View.GONE
            videoDurationText.visibility = View.GONE
            videoSeekBar.visibility = View.VISIBLE
            videoTimeText.visibility = View.VISIBLE
            emptyVideoHint.visibility = View.GONE
            // 显示删除按钮
            btnDeleteVideo.visibility = View.VISIBLE
        }
    }

    /**
     * 加载推荐的标签
     */
    private fun loadRecommendedTags() {
        // 先显示空标签，等待API加载
        displayTags(emptyList())
        
        // 从后端加载标签
        lifecycleScope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    videoUploadApi.getTags().execute()
                }
                if (response.isSuccessful && response.body()?.code == 200) {
                    response.body()?.data?.tags?.let { tags ->
                        if (tags.isNotEmpty()) {
                            allTags = tags  // 缓存所有标签
                            displayTags(tags)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "加载标签失败", e)
            }
        }
    }
    
    /**
     * 搜索标签（前端过滤 + 后端搜索）
     */
    private fun searchTags(keyword: String) {
        if (keyword.isEmpty()) {
            // 关键词为空时显示所有标签
            displayTags(allTags)
            return
        }
        
        // 先尝试前端过滤
        val filteredTags = allTags.filter { it.contains(keyword, ignoreCase = true) }
        
        if (filteredTags.isNotEmpty()) {
            // 前端有结果直接显示
            displayTags(filteredTags)
        } else {
            // 前端没有结果，尝试后端搜索
            lifecycleScope.launch {
                try {
                    val response = withContext(Dispatchers.IO) {
                        videoUploadApi.searchTags(keyword).execute()
                    }
                    if (response.isSuccessful && response.body()?.code == 200) {
                        response.body()?.data?.tags?.let { tags ->
                            displayTags(tags)
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "搜索标签失败", e)
                    // 搜索失败时显示空结果
                    displayTags(emptyList())
                }
            }
        }
    }
    
    /**
     * 显示标签列表
     */
    private fun displayTags(tags: List<String>) {
        // 清空现有标签
        tagContainer.removeAllViews()
        
        // 添加标签（宽度根据内容自动调整）
        tags.forEach { tag ->
            val chip = Chip(this).apply {
                text = tag
                isCheckable = true
                isChecked = selectedTags.contains(tag)
                
                // 设置chip高度，支持更长文字
                layoutParams = com.google.android.material.chip.ChipGroup.LayoutParams(
                    com.google.android.material.chip.ChipGroup.LayoutParams.WRAP_CONTENT,
                    dpToPx(40)
                )
                
                // 设置最小宽度，确保标签不会太窄
                minWidth = dpToPx(60)
                
                // 设置chip样式
                chipCornerRadius = 20f
                setEnsureMinTouchTargetSize(false)
                
                // 文本水平居中
                textAlignment = View.TEXT_ALIGNMENT_CENTER
                gravity = android.view.Gravity.CENTER
                
                // 去掉选中时的圆形打勾图标
                isCheckedIconEnabled = false
                
                // 设置背景颜色（使用选择器实现选中/未选中状态）
                chipBackgroundColor = ContextCompat.getColorStateList(this@VideoUploadActivity, com.tiktok.android_app.R.color.tag_background_color)
                
                // 设置边框（选中时深红色，未选中时灰色）
                chipStrokeWidth = 2f
                setChipStrokeColorResource(if (isChecked) com.tiktok.android_app.R.color.tag_stroke_color_selected else com.tiktok.android_app.R.color.tag_stroke_color)
                
                // 设置文字颜色（深黑色未选中，白色选中）
                setTextColor(resources.getColor(if (isChecked) android.R.color.white else android.R.color.black, theme))
                
                // 设置选中状态变化监听
                setOnCheckedChangeListener { _, checked ->
                    if (checked) {
                        if (selectedTags.size < 5) {
                            selectedTags.add(tag)
                            setChipStrokeColorResource(com.tiktok.android_app.R.color.tag_stroke_color_selected)
                            setTextColor(resources.getColor(android.R.color.white, theme))
                        } else {
                            this.isChecked = false
                            UnifiedToast.showCenter(this@VideoUploadActivity, "最多选择5个标签", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        selectedTags.remove(tag)
                        setChipStrokeColorResource(com.tiktok.android_app.R.color.tag_stroke_color)
                        setTextColor(resources.getColor(android.R.color.black, theme))
                    }
                    // 更新选中标签显示
                    updateSelectedTagsDisplay()
                }
            }
            tagContainer.addView(chip)
        }
    }

    /**
     * 更新选中标签的显示
     */
    private fun updateSelectedTagsDisplay() {
        if (selectedTags.isEmpty()) {
            selectedTagsText.text = ""
        } else {
            val tagsWithHash = selectedTags.joinToString(" ") { "#$it" }
            selectedTagsText.text = tagsWithHash
        }
    }

    /**
     * 发布视频
     */
    private fun publishVideo() {
        // 按顺序验证：视频 -> 标题 -> 描述 -> 标签
        
        // 1. 检查视频
        if (selectedVideoFile == null) {
            UnifiedToast.showCenter(this, "请先选择视频", ColorTheme.DARK_TRANSPARENT)
            return
        }
        
        // 2. 检查标题
        val title = titleEdit.text.toString().trim()
        if (title.isEmpty()) {
            titleEdit.requestFocus()
            UnifiedToast.showCenter(this, "请输入视频标题", ColorTheme.DARK_TRANSPARENT)
            return
        }
        
        // 3. 检查描述
        val description = descriptionEdit.text.toString().trim()
        if (description.isEmpty()) {
            descriptionEdit.requestFocus()
            UnifiedToast.showCenter(this, "请输入视频描述", ColorTheme.DARK_TRANSPARENT)
            return
        }
        
        // 4. 检查标签（至少选择1个）
        if (selectedTags.isEmpty()) {
            UnifiedToast.showCenter(this, "请至少选择1个标签", ColorTheme.DARK_TRANSPARENT)
            return
        }
        
        // 显示加载状态，显示进度条
        showLoading(true, "正在上传: 0%", 0)
        
        // 使用进度监听上传
        uploadVideoWithProgress(title)
    }

    /**
     * 使用分片上传视频（支持断点续传）
     */
    private fun uploadVideoWithProgress(title: String) {
        val description = descriptionEdit.text.toString().trim()
        val privacy = privacySpinner.selectedItemPosition
        val videoFile = selectedVideoFile!!
        
        // 创建分片上传管理器
        chunkUploadManager = ChunkUploadManager(
            context = this,
            apiService = videoUploadApi,
            videoFile = videoFile,
            chunkSize = CHUNK_SIZE
        )
        
        // 设置进度监听
        chunkUploadManager?.setProgressListener(object : ChunkUploadManager.UploadProgressListener {
            override fun onProgress(currentChunk: Int, totalChunks: Int, progress: Int) {
                runOnUiThread {
                    showLoading(true, "正在上传: $progress% ($currentChunk/$totalChunks)", progress)
                }
            }
            
            override fun onProcessing() {
                // 分片上传完成，正在后台处理（合并分片、上传到OSS等）
                runOnUiThread {
                    showLoading(true, "正在处理视频...", -1)  // -1 表示显示转圈加载
                }
            }
            
            override fun onSuccess(videoId: Long) {
                runOnUiThread {
                    showLoading(false)
                    // 发布成功，显示深色透明居中提示，并返回上一页
                    UnifiedToast.showSuccessCenter(
                        this@VideoUploadActivity, 
                        "发布成功，等待审核",
                        com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT
                    )
                    // 返回上一页，并通知刷新当前tab
                    val resultIntent = Intent().apply {
                        putExtra("publish_success", true)
                    }
                    setResult(Activity.RESULT_OK, resultIntent)
                    finish()
                }
            }
            
            override fun onError(error: String) {
                runOnUiThread {
                    showLoading(false)
                    UnifiedToast.showError(this@VideoUploadActivity, error)
                }
            }
        })
        
        // 开始分片上传
        val manager = chunkUploadManager ?: return
        lifecycleScope.launch {
            val success = manager.startUpload(
                title = title,
                description = description,
                tags = selectedTags.joinToString(","),
                privacy = privacy,
                duration = (videoDurationMs / 1000).toInt(),
                width = videoWidth,
                height = videoHeight,
                fps = videoFps,
                bitrate = videoBitrate,
                format = "mp4"
            )
            
            if (!success) {
                // 分片上传失败，显示错误提示
                Log.e(TAG, "分片上传失败")
            }
        }
    }

    /**
     * 显示/隐藏加载状态
     * @param show 是否显示
     * @param message 提示消息
     * @param progress 进度值（0-100），-1表示不确定进度（显示转圈）
     */
    private fun showLoading(show: Boolean, message: String = "", progress: Int = -1) {
        if (show) {
            loadingContainer.visibility = View.VISIBLE
            loadingText.text = message
            publishButton.isEnabled = false
            
            if (progress >= 0) {
                // 显示百分比进度
                loadingProgress.visibility = View.GONE
                uploadProgress.visibility = View.VISIBLE
                uploadProgress.progress = progress
            } else {
                // 显示转圈
                loadingProgress.visibility = View.VISIBLE
                uploadProgress.visibility = View.GONE
            }
        } else {
            loadingContainer.visibility = View.GONE
            publishButton.isEnabled = true
            uploadProgress.progress = 0
        }
    }

    /**
     * dp转像素
     */
    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    override fun onDestroy() {
        super.onDestroy()
        // 停止视频播放
        videoView?.stopPlayback()
        // 移除 handler 回调
        handler.removeCallbacksAndMessages(null)
        // 清理临时文件
        selectedVideoFile?.delete()
    }
    
    /**
     * 处理返回按钮 - 取消上传
     */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // 如果正在上传，取消上传
        chunkUploadManager?.let { manager ->
            // 取消上传并清理分片
            manager.cancelUpload()
            // 使用深色透明居中弹窗提示用户
            UnifiedToast.showCenter(this, "上传已取消", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
        }
        
        super.onBackPressed()
    }
}

/**
 * 自定义Spinner适配器，支持选中图标显示
 */
class PrivacySpinnerAdapter(
    private val context: android.content.Context,
    private val layoutResId: Int,
    private val dropDownLayoutResId: Int,
    private val items: Array<String>
) : BaseAdapter() {

    private var selectedPosition = 0

    override fun getView(position: Int, convertView: android.view.View?, parent: android.view.ViewGroup): android.view.View {
        val view = convertView ?: android.view.LayoutInflater.from(context).inflate(layoutResId, parent, false)
        val textView = view.findViewById<TextView>(R.id.spinnerSelectedItem)
        textView.text = getItem(position)
        return view
    }

    override fun getDropDownView(position: Int, convertView: android.view.View?, parent: android.view.ViewGroup): android.view.View {
        val view = convertView ?: android.view.LayoutInflater.from(context).inflate(dropDownLayoutResId, parent, false)
        val textView = view.findViewById<TextView>(R.id.spinnerItem)
        val checkIcon = view.findViewById<ImageView>(R.id.checkIcon)
        textView.text = getItem(position)
        // 显示或隐藏选中图标
        checkIcon.visibility = if (position == selectedPosition) android.view.View.VISIBLE else android.view.View.GONE
        return view
    }

    override fun getItem(position: Int): String = items[position]

    override fun getItemId(position: Int): Long = position.toLong()

    override fun getCount(): Int = items.size

    fun setSelectedPosition(position: Int) {
        selectedPosition = position
        notifyDataSetChanged()
    }
}
