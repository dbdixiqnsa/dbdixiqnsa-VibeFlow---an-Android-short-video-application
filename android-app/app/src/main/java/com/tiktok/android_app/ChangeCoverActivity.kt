package com.tiktok.android_app

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.widget.*
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.widget.CircleImageView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MultipartBody
import java.io.ByteArrayOutputStream
import android.widget.ImageView
import androidx.core.content.ContextCompat
import android.view.Gravity
import android.view.LayoutInflater
import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.graphics.Color
import android.view.WindowManager
import android.view.View
import androidx.core.content.FileProvider
import androidx.core.app.ActivityCompat
import android.Manifest
import android.content.pm.PackageManager
import com.yalantis.ucrop.UCrop
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.io.File
import android.os.Environment
import java.io.FileOutputStream
import android.util.Log
import com.tiktok.android_app.utils.ImageLoader
import android.widget.TextView

/**
 * 更换封面页面
 */
class ChangeCoverActivity : AppCompatActivity() {

    private val PREFS_NAME = "user_prefs"
    private val PREF_KEY_BACKGROUND_COVER = "background_cover_url"

    private lateinit var ivCurrentCover: ImageView
    private lateinit var btnBack: LinearLayout
    private lateinit var btnChangeCover: Button
    private lateinit var btnRestoreDefault: Button
    private lateinit var progressOverlay: FrameLayout
    private lateinit var progressUploading: ProgressBar
    private var currentCoverUrl: String? = null
    private var isLoading: Boolean = false // 加载状态标志

    private val REQUEST_CODE_PICK_IMAGE = 1001
    private val REQUEST_CODE_CROP = 1002
    private val REQUEST_CODE_PICK_PERMISSION = 5001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_change_cover)

        // 设置状态栏为深色背景并使用白色图标
        try {
            window.statusBarColor = ContextCompat.getColor(this, android.R.color.black)
            WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = false
        } catch (t: Throwable) {
            Log.w("ChangeCoverActivity", "无法设置状态栏样式", t)
        }

        // 初始化视图
        ivCurrentCover = findViewById(R.id.ivCurrentCover)
        btnBack = findViewById(R.id.btnBackChangeCover)
        btnChangeCover = findViewById(R.id.btnChangeCover)
        btnRestoreDefault = findViewById(R.id.btnRestoreDefault)
        progressOverlay = findViewById(R.id.progressOverlay)
        progressUploading = findViewById(R.id.progressUploading)

        // 设置默认背景（使用项目中的背景图片 background.jpg）
        ivCurrentCover.setImageResource(R.drawable.background)

        // 加载当前封面
        loadCurrentCover()

        // 设置点击事件
        btnBack.setOnClickListener { finish() }

        btnChangeCover.setOnClickListener {
            // 请求权限并打开相册选择图片
            checkPermissionAndPick()
        }

        btnRestoreDefault.setOnClickListener {
            // 显示确认对话框
            showRestoreConfirmDialog()
        }
    }

    /**
     * 加载当前封面
     */
    private fun loadCurrentCover() {
        if (isLoading) return
        isLoading = true

        lifecycleScope.launch {
            try {
                val api = ApiClient.createService(UserApiService::class.java)
                val response = withContext(Dispatchers.IO) { api.getUserProfile() }
                if (response.isSuccessful && response.body()?.code == 200) {
                    val data = response.body()?.data
                    val newCoverUrl = data?.backgroundCover ?: ""

                    // 获取本地缓存的背景封面URL
                    val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    val storedCoverUrl = prefs.getString(PREF_KEY_BACKGROUND_COVER, null)

                    currentCoverUrl = newCoverUrl

                    if (newCoverUrl.isBlank()) {
                        // 数据库中为空，使用默认背景
                        ivCurrentCover.setImageResource(R.drawable.background)
                    } else if (newCoverUrl == storedCoverUrl) {
                        // URL 未变化，优先从缓存加载，缓存未命中再回退到网络加载
                        ImageLoader.loadImageFromCacheFirst(this@ChangeCoverActivity, newCoverUrl, ivCurrentCover)
                    } else {
                        // URL 变化，网络加载最新背景封面并更新本地记录
                        ImageLoader.loadImageFitCenter(this@ChangeCoverActivity, newCoverUrl, ivCurrentCover)
                        prefs.edit().putString(PREF_KEY_BACKGROUND_COVER, newCoverUrl).apply()
                    }
                }
            } catch (e: Exception) {
                UnifiedToast.showCenter(this@ChangeCoverActivity, "加载封面失败，请稍后重试", ColorTheme.DARK_TRANSPARENT)
            } finally {
                isLoading = false
            }
        }
    }

    /**
     * 显示恢复默认确认对话框
     */
    private fun showRestoreConfirmDialog() {
        val dialog = Dialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_confirm_restore, null)
        dialog.setContentView(view)

        val tvTitle = view.findViewById<TextView>(R.id.tvRestoreTitle)
        val tvMessage = view.findViewById<TextView>(R.id.tvRestoreMessage)
        val btnCancel = view.findViewById<TextView>(R.id.btnRestoreCancel)
        val btnConfirm = view.findViewById<TextView>(R.id.btnRestoreConfirm)

        tvTitle.text = "恢复默认封面"
        tvMessage.text = "确定要恢复默认封面吗？\n当前封面将被删除。"

        btnCancel.setOnClickListener { dialog.dismiss() }
        btnConfirm.setOnClickListener {
            dialog.dismiss()
            restoreDefaultCover()
        }

        // 配置dialog样式
        dialog.show()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val lp = dialog.window?.attributes
        lp?.width = WindowManager.LayoutParams.MATCH_PARENT
        lp?.height = WindowManager.LayoutParams.WRAP_CONTENT
        lp?.gravity = Gravity.BOTTOM
        dialog.window?.attributes = lp
    }

    /**
     * 恢复默认封面
     */
    private fun restoreDefaultCover() {
        // 检查是否有当前封面需要删除
        if (currentCoverUrl.isNullOrBlank()) {
            // 已经是默认状态，无需删除
            UnifiedToast.showCenter(this@ChangeCoverActivity, "已经是默认封面", ColorTheme.DARK_TRANSPARENT)
            return
        }

        // 显示加载中
        showUploadingDialog()

        lifecycleScope.launch {
            try {
                val api = ApiClient.createService(UserApiService::class.java)
                val response = withContext(Dispatchers.IO) { api.deleteBackgroundCover() }

                if (response.isSuccessful && response.body()?.code == 200) {
                    // 隐藏加载中
                    hideUploadingDialog()

                    // 清除本地缓存
                    val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    prefs.edit().remove(PREF_KEY_BACKGROUND_COVER).apply()

                    // 清除Glide缓存以确保图片更新
                    ImageLoader.invalidateImageCache(this@ChangeCoverActivity)

                    // 更新UI 使用默认背景资源 background.jpg
                    ivCurrentCover.setImageResource(R.drawable.background)
                    currentCoverUrl = null

                    // 显示成功提示
                    showSuccessToast("封面已恢复默认")

                    // 延迟返回，让用户看到提示
                    delay(1500)
                    val resultIntent = Intent().apply { putExtra("cover_cleared", true) }
                    setResult(RESULT_OK, resultIntent)
                    finish()
                } else {
                    hideUploadingDialog()
                    val errorMsg = response.body()?.message ?: "恢复默认失败"
                    UnifiedToast.showCenter(this@ChangeCoverActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                }
            } catch (e: Exception) {
                hideUploadingDialog()
                UnifiedToast.showCenter(this@ChangeCoverActivity, "网络错误：${e.message}", ColorTheme.DARK_TRANSPARENT)
            }
        }
    }

    /**
     * 显示成功提示
     */
    private fun showSuccessToast(message: String) {
        try {
            val toastView = layoutInflater.inflate(R.layout.toast_center, null)
            val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
            tv.text = message
            val toast = Toast(this)
            toast.view = toastView
            toast.duration = Toast.LENGTH_SHORT
            toast.setGravity(Gravity.CENTER, 0, 0)
            toast.show()
        } catch (e: Exception) {
            UnifiedToast.showCenter(this, message, ColorTheme.DARK_TRANSPARENT)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        when (requestCode) {
            REQUEST_CODE_PICK_IMAGE -> {
                if (resultCode == RESULT_OK && data?.data != null) {
                    val imageUri = data.data
                    if (imageUri != null) {
                        // 开始裁剪
                        startCrop(imageUri)
                    }
                }
            }
            REQUEST_CODE_CROP -> {
                if (resultCode == RESULT_OK && data?.data != null) {
                    val croppedUri = data.data
                    if (croppedUri != null) {
                        // 上传裁剪后的图片
                        uploadCroppedImage(croppedUri)
                    }
                }
            }
        }
    }

    /**
     * 开始裁剪图片
     */
    private fun startCrop(sourceUri: Uri) {
        try {
            // 创建输出文件
            val destinationFile = File(cacheDir, "cropped_cover_${System.currentTimeMillis()}.jpg")
            // 使用 file:// Uri 作为裁剪输出
            val destinationUri = Uri.fromFile(destinationFile)

            // 启动自定义裁剪 Activity
            val intent = Intent(this, CustomCropActivity::class.java).apply {
                putExtra(CustomCropActivity.EXTRA_SOURCE_URI, sourceUri)
                putExtra(CustomCropActivity.EXTRA_DESTINATION_URI, destinationUri)
            }
            startActivityForResult(intent, REQUEST_CODE_CROP)

        } catch (e: Exception) {
            // 记录完整错误以便排查
            Log.e("ChangeCoverActivity", "启动裁剪失败", e)
            UnifiedToast.showCenter(this, "图片处理失败，请稍后重试", ColorTheme.DARK_TRANSPARENT)
            try {
                // 弹出重试对话框（用户可重试裁剪）
                androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("裁剪失败")
                    .setMessage("裁剪启动失败：${e.message}\n是否重试？")
                    .setPositiveButton("重试") { _, _ ->
                        startCrop(sourceUri)
                    }
                    .setNegativeButton("取消", null)
                    .show()
            } catch (uploadEx: Exception) {
                Log.e("ChangeCoverActivity", "回退上传原图失败", uploadEx)
            }
        }
    }


    /**
     * 检查读取图片权限并打开系统相册
     */
    private fun checkPermissionAndPick() {
        val needPermission = if (android.os.Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

        if (ActivityCompat.checkSelfPermission(this, needPermission) == PackageManager.PERMISSION_GRANTED) {
            // 已有权限，打开相册
            val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            intent.type = "image/*"
            startActivityForResult(intent, REQUEST_CODE_PICK_IMAGE)
        } else {
            // 请求权限
            ActivityCompat.requestPermissions(this, arrayOf(needPermission), REQUEST_CODE_PICK_PERMISSION)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CODE_PICK_PERMISSION) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // 权限已经授予，打开相册
                val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                intent.type = "image/*"
                startActivityForResult(intent, REQUEST_CODE_PICK_IMAGE)
            } else {
                UnifiedToast.showCenter(this, "需要读取相册权限以更换封面", ColorTheme.DARK_TRANSPARENT)
            }
        }
    }

    /**
     * 上传裁剪后的图片
     */
    private fun uploadCroppedImage(imageUri: Uri) {
        lifecycleScope.launch {
            try {
                // 显示加载状态
                showUploadingDialog()

                val inputStream = contentResolver.openInputStream(imageUri)
                if (inputStream == null) {
                    hideUploadingDialog()
                    UnifiedToast.showCenter(this@ChangeCoverActivity, "无法读取图片", ColorTheme.DARK_TRANSPARENT)
                    return@launch
                }

                // 读取为字节数组
                val output = ByteArrayOutputStream()
                inputStream.use { input -> input.copyTo(output) }
                val bytes = output.toByteArray()

                val mediaType = "image/*".toMediaTypeOrNull()
                val requestBody = bytes.toRequestBody(mediaType)
                val part = MultipartBody.Part.createFormData("backgroundCover", "cover_${System.currentTimeMillis()}.jpg", requestBody)

                val api = ApiClient.createService(UserApiService::class.java)
                val response = withContext(Dispatchers.IO) { api.uploadBackgroundCover(part) }

                hideUploadingDialog()

                if (response.isSuccessful && response.body()?.code == 200) {
                    val data = response.body()?.data
                    if (data != null) {
                        // 更新本地缓存
                        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        currentCoverUrl = data.backgroundCover
                        if (!currentCoverUrl.isNullOrBlank()) {
                            prefs.edit().putString(PREF_KEY_BACKGROUND_COVER, currentCoverUrl).apply()
                            // 更新UI显示，使用fitCenter以保持比例
                            ImageLoader.loadImageFitCenter(this@ChangeCoverActivity, currentCoverUrl!!, ivCurrentCover)
                        }

                        // 返回上一页（成功提示统一在EditProfileActivity中处理）
                        val resultIntent = Intent().apply { putExtra("cover_updated", true) }
                        setResult(RESULT_OK, resultIntent)
                        finish()
                    }
                } else {
                    UnifiedToast.showCenter(this@ChangeCoverActivity, "封面设置失败，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                }
            } catch (e: Exception) {
                hideUploadingDialog()
                UnifiedToast.showCenter(this@ChangeCoverActivity, "封面设置失败，请稍后重试", ColorTheme.DARK_TRANSPARENT)
            }
        }
    }

    /**
     * 显示上传中进度覆盖层
     */
    private fun showUploadingDialog() {
        if (progressOverlay.visibility == View.VISIBLE) return

        progressOverlay.visibility = View.VISIBLE
        progressUploading.visibility = View.VISIBLE
    }

    /**
     * 隐藏上传中进度覆盖层
     */
    private fun hideUploadingDialog() {
        progressOverlay.visibility = View.GONE
        progressUploading.visibility = View.GONE
    }
}
