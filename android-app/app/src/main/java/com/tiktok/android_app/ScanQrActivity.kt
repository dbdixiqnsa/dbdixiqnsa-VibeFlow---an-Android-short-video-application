package com.tiktok.android_app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.TextView
import android.widget.ProgressBar
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.journeyapps.barcodescanner.BarcodeCallback
import com.journeyapps.barcodescanner.BarcodeResult
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.tiktok.android_app.utils.VibrationUtil
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.ViewGroup
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.ImageView
import android.os.Vibrator
import android.os.VibrationEffect
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.widget.Toast
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.UserApiService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType

/**
 * 扫码页面：使用 ZXing 的 DecoratedBarcodeView 进行扫码，
 * 扫描到结果后以 Intent 返回字符串 extra "scanResult"。
 */
class ScanQrActivity : AppCompatActivity() {

    companion object {
        private const val REQ_CAMERA_PERMISSION = 0x2001
    }

    private var barcodeView: DecoratedBarcodeView? = null
    private var hasResult = false
    private var scanAnimator: ObjectAnimator? = null
    private var torchOn: Boolean = false
    private var ivTorch: ImageView? = null
    private var ivFocus: ImageView? = null
    private var scanLine: View? = null
    private var progressLoading: ProgressBar? = null
    private val userApi by lazy { ApiClient.createService(UserApiService::class.java) }
    private val merchantApi by lazy { ApiClient.createMerchantService(UserApiService::class.java) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_scan_qr)

        barcodeView = findViewById(R.id.dbv_scanner)
        val btnClose = findViewById<TextView>(R.id.btnCloseScan)
        btnClose.setOnClickListener {
            setResult(Activity.RESULT_CANCELED)
            finish()
        }

        // 检查相机权限，若已授权则启动扫码；否则请求权限
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startScanner()
        } else {
            requestCameraPermission()
        }

        ivTorch = findViewById(R.id.ivTorch)
        ivFocus = findViewById(R.id.ivFocus)
        scanLine = findViewById(R.id.scanLine)
        progressLoading = findViewById(R.id.progressLoading)
        val gridOverlay = findViewById<android.view.View>(R.id.gridOverlay)

        // 初始化闪光灯按钮状态
        updateTorchButtonState()

        ivTorch?.setOnClickListener {
            toggleTorch()
        }

        // 点击扫描区域触发自动对焦
        gridOverlay?.setOnTouchListener { view, event ->
            if (event.action == android.view.MotionEvent.ACTION_DOWN) {
                val x = event.x
                val y = event.y
                showFocusIndicator(x, y)
                triggerAutoFocus()
                true
            } else {
                false
            }
        }
        // 准备扫描线动画：在布局完成后计算范围
        val root = findViewById<View>(android.R.id.content)
        root.post {
            startScanLineAnimationIfNeeded()
        }
    }

    private fun startScanner() {
        barcodeView?.barcodeView?.decoderFactory = com.journeyapps.barcodescanner.DefaultDecoderFactory(null)
        barcodeView?.initializeFromIntent(intent)
        // 设置底部提示文本
        barcodeView?.setStatusText("请将二维码至于取景框内扫描")
        // 尝试隐藏库自带的取景框激光/红线：遍历子 view，找到可能的 Viewfinder 并隐藏
        try {
            hideLibraryViewfinder(barcodeView)
        } catch (_: Exception) {}
        barcodeView?.decodeContinuous(callback)
    }

    /**
     * 递归遍历 view 层级，隐藏可能的 viewfinder（类名或 id 含有 finder/viewfinder/laser）
     */
    private fun hideLibraryViewfinder(root: View?) {
        if (root == null) return
        if (root !is ViewGroup) {
            val name = root.javaClass.simpleName.lowercase()
            if (name.contains("finder") || name.contains("viewfinder") || name.contains("laser")) {
                root.visibility = View.GONE
            }
            return
        }
        // 如果是 ViewGroup，自身也可能是 viewfinder
        val ownName = root.javaClass.simpleName.lowercase()
        if (ownName.contains("finder") || ownName.contains("viewfinder") || ownName.contains("laser")) {
            root.visibility = View.GONE
            return
        }
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i)
            try {
                hideLibraryViewfinder(child)
            } catch (_: Exception) {}
        }
    }

    private fun startScanLineAnimationIfNeeded() {
        val line = scanLine ?: return
        // 设定扫描区域高度（以屏幕中心为基准，使用 320dp 高度，增大扫描范围）
        val density = resources.displayMetrics.density
        val halfH = (320 * density / 2).toFloat()
        val centerY = (line.rootView.height / 2).toFloat()
        val startY = centerY - halfH
        val endY = centerY + halfH

        // fadeRange 控制顶端浮现与底部消失的距离（dp）
        val fadeRange = 48f * density

        line.translationY = startY
        scanAnimator?.cancel()
        // 使用 ValueAnimator 手动更新 translationY 并根据位置更新 alpha（实现顶部浮现/底部消失）
        val valueAnimator = ValueAnimator.ofFloat(startY, endY).apply {
            // 增加时长以减慢移动速度
            duration = 2600
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            addUpdateListener { anim ->
                val y = anim.animatedValue as Float
                // 将 scanLine 的底部对齐到 y，使拖尾显示在扫描线的上方
                val lineHeight = (line.height).toFloat()
                line.translationY = y - lineHeight
                // 计算 alpha：接近 startY 时从 0->1；接近 endY 时从 1->0；中间为 1
                val alpha = when {
                    y <= startY + fadeRange -> {
                        ((y - startY) / fadeRange).coerceIn(0f, 1f)
                    }
                    y >= endY - fadeRange -> {
                        ((endY - y) / fadeRange).coerceIn(0f, 1f)
                    }
                    else -> 1f
                }
                line.alpha = alpha
            }
        }
        scanAnimator = ObjectAnimator() // placeholder to hold reference
        valueAnimator.start()
        // store the running animator in scanAnimator by wrapping to cancel later
        scanAnimator = ObjectAnimator.ofFloat(line, "alpha", 1f, 1f).apply { duration = 0 }
    }

    private fun stopScanLineAnimation() {
        scanAnimator?.cancel()
        scanAnimator = null
    }

    private fun toggleTorch() {
        try {
            torchOn = !torchOn

            // 使用ZXing的DecoratedBarcodeView提供的手电筒方法
            if (torchOn) {
                barcodeView?.setTorchOn()
            } else {
                barcodeView?.setTorchOff()
            }

            updateTorchButtonState()
            android.util.Log.d("ScanQrActivity", "Torch mode set to: $torchOn")

        } catch (e: Exception) {
            android.util.Log.e("ScanQrActivity", "toggle torch failed", e)
            torchOn = !torchOn // 回滚状态
        }
    }

    /**
     * 处理Vivo设备的闪光灯切换
     * Vivo设备对相机控制有特殊限制，尝试多种方法
     */

    /**
     * 显示对焦指示器
     */
    private fun showFocusIndicator(x: Float, y: Float) {
        ivFocus?.let { focusView ->
            // 将相对坐标转换为FrameLayout内的坐标
            val parent = focusView.parent as? android.view.ViewGroup
            val offsetX = parent?.x ?: 0f
            val offsetY = parent?.y ?: 0f

            // 设置位置（居中显示）
            focusView.x = offsetX + x - focusView.width / 2
            focusView.y = offsetY + y - focusView.height / 2

            // 显示图标
            focusView.visibility = View.VISIBLE
            focusView.alpha = 1.0f

            // 动画效果：显示后逐渐淡出
            focusView.animate()
                .alpha(0.0f)
                .setDuration(1000)
                .setStartDelay(300)
                .withEndAction {
                    focusView.visibility = View.GONE
                }
                .start()
        }
    }

    /**
     * 触发自动对焦
     */
    private fun triggerAutoFocus() {
        try {
            // 方法1：尝试通过BarcodeView的触摸事件触发对焦
            val barcodeView = this.barcodeView?.barcodeView
            if (barcodeView != null) {
                try {
                    // 模拟触摸事件来触发ZXing的对焦
                    val centerX = barcodeView.width / 2f
                    val centerY = barcodeView.height / 2f

                    // 创建触摸事件
                    val downTime = android.os.SystemClock.uptimeMillis()
                    val eventTime = android.os.SystemClock.uptimeMillis()
                    val motionEvent = android.view.MotionEvent.obtain(
                        downTime, eventTime, android.view.MotionEvent.ACTION_DOWN,
                        centerX, centerY, 0
                    )

                    // 发送触摸事件到BarcodeView
                    barcodeView.dispatchTouchEvent(motionEvent)
                    motionEvent.recycle()

                    android.util.Log.d("ScanQrActivity", "Touch event sent to barcode view for focus")
                    return
                } catch (e: Exception) {
                    android.util.Log.w("ScanQrActivity", "Touch event focus failed", e)
                }
            }

            // 方法2：使用反射访问相机实例
            tryCameraReflectionFocus()

        } catch (e: Exception) {
            android.util.Log.e("ScanQrActivity", "Failed to trigger auto focus", e)
        }
    }

    /**
     * 使用反射尝试访问相机实例进行对焦
     */
    private fun tryCameraReflectionFocus() {
        try {
            val barcodeView = this.barcodeView?.barcodeView ?: return
            val cameraInstance = barcodeView.cameraInstance ?: return

            // 尝试反射获取相机
            val cameraField = cameraInstance.javaClass.getDeclaredField("camera")
            cameraField.isAccessible = true
            val camera = cameraField.get(cameraInstance)

            if (camera != null && camera is android.hardware.Camera) {
                // 使用ZXing的标准自动对焦方法
                camera.autoFocus(null)
                android.util.Log.d("ScanQrActivity", "ZXing camera auto focus triggered")
            } else {
                // 最后备选方案
                fallbackFocus()
            }
        } catch (e: Exception) {
            android.util.Log.w("ScanQrActivity", "Reflection focus failed", e)
            fallbackFocus()
        }
    }

    /**
     * 备选的对焦方法：通过重新开始预览触发对焦
     */
    private fun fallbackFocus() {
        try {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                barcodeView?.pause()
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    try {
                        barcodeView?.resume()
                        android.util.Log.d("ScanQrActivity", "Fallback auto focus triggered")
                    } catch (e: Exception) {
                        android.util.Log.e("ScanQrActivity", "Failed to resume camera after focus", e)
                    }
                }, 150)
            }
        } catch (e: Exception) {
            android.util.Log.e("ScanQrActivity", "Fallback focus failed", e)
        }
    }

    /**
     * 更新闪光灯按钮的视觉状态
     */
    private fun updateTorchButtonState() {
        val iconRes = if (torchOn) R.drawable.ic_flashlight_on else R.drawable.ic_flashlight_off
        ivTorch?.setImageResource(iconRes)
    }

    private fun requestCameraPermission() {
        if (ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.CAMERA)) {
            AlertDialog.Builder(this)
                .setTitle("需要相机权限")
                .setMessage("扫码功能需要相机权限以扫描二维码，请允许相机权限。")
                .setPositiveButton("确定") { _, _ ->
                    ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), REQ_CAMERA_PERMISSION)
                }
                .setNegativeButton("取消") { _, _ ->
                    setResult(Activity.RESULT_CANCELED)
                    finish()
                }
                .setCancelable(false)
                .show()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), REQ_CAMERA_PERMISSION)
        }
    }

    private val callback: BarcodeCallback = object : BarcodeCallback {
        override fun barcodeResult(result: BarcodeResult?) {
            android.util.Log.d("ScanQrActivity", "Barcode result received: ${result?.text}")
            android.util.Log.d("ScanQrActivity", "result == null: ${result == null}, hasResult: $hasResult")

            if (result == null || hasResult) {
                android.util.Log.d("ScanQrActivity", "Barcode result ignored: result is null or already processed")
                return
            }
            hasResult = true

            android.util.Log.d("ScanQrActivity", "Processing barcode result: ${result.text}")

            // 扫描成功：震动反馈和声音提示
            android.util.Log.d("ScanQrActivity", "About to trigger vibration and beep")
            vibrateDevice()
            playBeepSound()

            val text = result.text ?: ""

            // 检查是否是商家登录二维码
            if (text.startsWith("merchant_login:")) {
                val sessionId = text.substringAfter("merchant_login:")
                if (sessionId.isNotEmpty()) {
                    // 检查用户是否已登录
                    val userToken = getCurrentUserToken()
                    if (userToken.isEmpty()) {
                        UnifiedToast.showCenter(this@ScanQrActivity, "请先登录后再使用扫码登录功能", ColorTheme.DARK_TRANSPARENT)
                        hasResult = false
                        return
                    }
                    scanQrCode(sessionId, userToken)
                } else {
                    showInvalidQrToast()
                    hasResult = false
                }
            } else {
                // 原有的用户扫描逻辑
                val parsedUserId = parseUserIdFromScan(text)

                if (parsedUserId != null) {
                    // 显示加载动画并验证用户
                    showLoading()
                    validateUserAndNavigate(parsedUserId)
                } else {
                    // 无法解析出用户ID，显示无效二维码提示
                    showInvalidQrToast()
                    // 重置扫描状态，允许继续扫描
                    hasResult = false
                }
            }
        }

        override fun possibleResultPoints(resultPoints: MutableList<com.google.zxing.ResultPoint>?) {
            // no-op
        }
    }

    override fun onResume() {
        super.onResume()
        hasResult = false
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            barcodeView?.resume()
        }
    }

    override fun onPause() {
        super.onPause()
        barcodeView?.pause()
    }


    /**
     * 设备震动反馈（仿照首页双击点赞的震动实现方式）
     */
    private fun vibrateDevice() {
        try {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            vibrator?.let {
                android.util.Log.d("ScanQrActivity", "Vibrator object: $vibrator, hasVibrator: ${it.hasVibrator()}")
                if (it.hasVibrator()) {  // 检查设备是否支持震动
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        // 使用和首页点赞相同的震动效果：50ms时长，默认强度
                        val effect = VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE)
                        it.vibrate(effect)
                        android.util.Log.d("ScanQrActivity", "Vibration triggered: 50ms (API 26+)")
                    } else {
                        @Suppress("DEPRECATION")
                        it.vibrate(50)
                        android.util.Log.d("ScanQrActivity", "Vibration triggered: 50ms (legacy API)")
                    }
                } else {
                    android.util.Log.d("ScanQrActivity", "Device does not support vibration")
                }
            } ?: android.util.Log.w("ScanQrActivity", "Vibrator service not available")
        } catch (e: SecurityException) {
            android.util.Log.w("ScanQrActivity", "Vibrate permission not granted, skipping vibration")
        } catch (e: Exception) {
            android.util.Log.e("ScanQrActivity", "Failed to vibrate device", e)
        }
    }

    /**
     * 播放蜂鸣器提示音
     */
    private fun playBeepSound() {
        try {
            val notification = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            android.util.Log.d("ScanQrActivity", "Notification URI: $notification")

            if (notification != null) {
                val mediaPlayer = MediaPlayer.create(this, notification)
                android.util.Log.d("ScanQrActivity", "MediaPlayer created: ${mediaPlayer != null}")

                mediaPlayer?.let { player ->
                    // 设置音量为最大
                    player.setVolume(1.0f, 1.0f)
                    player.setOnCompletionListener { mp ->
                        mp.release()
                        android.util.Log.d("ScanQrActivity", "Beep sound completed and released")
                    }
                    player.start()
                    android.util.Log.d("ScanQrActivity", "Beep sound started with full volume")
                } ?: run {
                    android.util.Log.w("ScanQrActivity", "Failed to create MediaPlayer")
                    // 备选方案：使用系统提示音
                    playSystemBeep()
                }
            } else {
                android.util.Log.w("ScanQrActivity", "No default notification URI found")
                playSystemBeep()
            }
        } catch (e: Exception) {
            android.util.Log.e("ScanQrActivity", "Failed to play beep sound", e)
            playSystemBeep()
        }
    }

    /**
     * 备选的系统蜂鸣器方案
     */
    private fun playSystemBeep() {
        try {
            // 尝试使用系统铃声
            val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val mediaPlayer = MediaPlayer.create(this, ringtoneUri)

            mediaPlayer?.let { player ->
                // 设置音量为最大，只播放0.5秒
                player.setVolume(1.0f, 1.0f)
                player.setOnCompletionListener { mp ->
                    mp.release()
                }
                player.start()

                // 0.5秒后停止
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    try {
                        if (player.isPlaying) {
                            player.stop()
                            player.release()
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("ScanQrActivity", "Error stopping system beep", e)
                    }
                }, 500)

                android.util.Log.d("ScanQrActivity", "System beep started")
            } ?: android.util.Log.w("ScanQrActivity", "Failed to create system beep MediaPlayer")
        } catch (e: Exception) {
            android.util.Log.e("ScanQrActivity", "Failed to play system beep", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CAMERA_PERMISSION) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startScanner()
            } else {
                AlertDialog.Builder(this)
                    .setTitle("相机权限被拒绝")
                    .setMessage("您已拒绝相机权限，无法使用扫码功能。可以在应用设置中授予权限。")
                    .setPositiveButton("去设置") { _, _ ->
                        try {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            val uri = Uri.fromParts("package", packageName, null)
                            intent.data = uri
                            startActivity(intent)
                        } catch (e: Exception) {
                            // ignore
                        }
                        setResult(Activity.RESULT_CANCELED)
                        finish()
                    }
                    .setNegativeButton("取消") { _, _ ->
                        setResult(Activity.RESULT_CANCELED)
                        finish()
                    }
                    .setCancelable(false)
                    .show()
            }
        }
    }

    /**
     * 从扫描文本中尝试解析出 userId（支持多种格式）
     * 支持示例：
     *  - app://user/12345
     *  - https://.../user/12345
     *  - 纯数字字符串 "12345"
     */
    private fun parseUserIdFromScan(text: String): Long? {
        try {
            // 直接纯数字
            val onlyDigits = text.trim().filter { it.isDigit() }
            if (onlyDigits.isNotEmpty() && onlyDigits.length <= 18) {
                return onlyDigits.toLongOrNull()
            }
            // 尝试按 '/' 分段，取最后一段数字
            val parts = text.trim().split("/", "?", "#")
            for (i in parts.size - 1 downTo 0) {
                val p = parts[i]
                val digits = p.filter { it.isDigit() }
                if (digits.isNotEmpty()) return digits.toLongOrNull()
            }
        } catch (_: Exception) {}
        return null
    }

    /**
     * 验证用户是否存在并跳转
     */
    private fun validateUserAndNavigate(userId: Long) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = userApi.getUserById(userId)
                withContext(Dispatchers.Main) {
                    hideLoading()
                    if (response.isSuccessful && response.body()?.data != null) {
                        // 用户存在，跳转到用户主页
                        try {
                            val intent = Intent(this@ScanQrActivity, UserProfileActivity::class.java).apply {
                                putExtra("userId", userId)
                            }
                            startActivity(intent)
                            finish() // 关闭扫码页面
                        } catch (e: Exception) {
                            android.util.Log.e("ScanQrActivity", "open profile failed", e)
                            showInvalidQrToast()
                        }
                    } else {
                        // 用户不存在，显示无效二维码提示
                        showInvalidQrToast()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    hideLoading()
                    android.util.Log.e("ScanQrActivity", "validate user failed", e)
                    showInvalidQrToast()
                }
            }
        }
    }

    /**
     * 显示加载动画
     */
    private fun showLoading() {
        progressLoading?.visibility = View.VISIBLE
        // 暂停扫描，避免重复扫描
        barcodeView?.pause()
    }

    /**
     * 隐藏加载动画
     */
    private fun hideLoading() {
        progressLoading?.visibility = View.GONE
        // 恢复扫描
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            barcodeView?.resume()
        }
        // 重置扫描状态，允许继续扫描
        hasResult = false
    }

    /**
     * 显示无效二维码提示（使用扫描页面专用样式）
     */
    private fun showInvalidQrToast() {
        try {
            val toastView = layoutInflater.inflate(R.layout.toast_scan_invalid, null)
            val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
            tv.text = "无效二维码"
            val toast = Toast(this)
            toast.view = toastView
            toast.duration = Toast.LENGTH_SHORT
            toast.setGravity(Gravity.CENTER, 0, 0)
            toast.show()
        } catch (e: Exception) {
            // 回退到普通 Toast
            UnifiedToast.showCenter(this, "无效二维码", ColorTheme.DARK_TRANSPARENT)
        }
    }

    /**
     * 扫码二维码
     */
    private fun scanQrCode(sessionId: String, token: String) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // 创建HTTP请求体
                val jsonObject = org.json.JSONObject().apply {
                    put("sessionId", sessionId)
                    put("token", token)
                }
                val mediaType = "application/json; charset=utf-8".toMediaType()
                val requestBody = okhttp3.RequestBody.create(mediaType, jsonObject.toString())

                // 创建请求
                val request = okhttp3.Request.Builder()
                    .url("http://YOUR_SERVER_IP:8087/api/auth/scan-qr")
                    .post(requestBody)
                    .addHeader("Content-Type", "application/json")
                    .build()

                // 发送请求
                val client = okhttp3.OkHttpClient()
                val response = client.newCall(request).execute()

                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        // 扫码成功，显示确认对话框
                        showMerchantLoginDialog(sessionId, token)
                    } else {
                        // 扫码失败
                        val errorMsg = try {
                            val errorBody = response.body?.string()
                            if (errorBody?.contains("error") == true) {
                                val errorJson = org.json.JSONObject(errorBody)
                                errorJson.optString("error", "扫码失败")
                            } else {
                                errorBody ?: "扫码失败"
                            }
                        } catch (e: Exception) {
                            "扫码失败"
                        }

                        // 根据错误类型显示不同提示
                        if (errorMsg.contains("无效的登录会话") || errorMsg.contains("登录会话已过期")) {
                            // 显示自定义居中提示（二维码已过期）
                            try {
                                val toastView = layoutInflater.inflate(R.layout.toast_center, null)
                                val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                                tv.text = "二维码已过期"
                                val toast = Toast(this@ScanQrActivity)
                                toast.view = toastView
                                toast.duration = Toast.LENGTH_SHORT
                                toast.setGravity(Gravity.CENTER, 0, 0)
                                toast.show()
                            } catch (e: Exception) {
                                UnifiedToast.showCenter(this@ScanQrActivity, "二维码已过期", ColorTheme.DARK_TRANSPARENT)
                            }
                        } else {
                            UnifiedToast.showCenter(this@ScanQrActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                        }
                        hasResult = false
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    android.util.Log.e("ScanQrActivity", "Scan QR failed", e)
                    UnifiedToast.showCenter(this@ScanQrActivity, "网络错误，请重试", ColorTheme.DARK_TRANSPARENT)
                    hasResult = false
                }
            }
        }
    }

    /**
     * 显示商家登录确认对话框
     */
    private fun showMerchantLoginDialog(sessionId: String, token: String) {

        val dialogView = layoutInflater.inflate(R.layout.dialog_merchant_login, null)

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(true)
            .create()

        // 设置对话框背景
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val btnConfirm = dialogView.findViewById<TextView>(R.id.btnConfirm)
        val btnCancel = dialogView.findViewById<TextView>(R.id.btnCancel)
        val progressLoading = dialogView.findViewById<ProgressBar>(R.id.progressLoading)

        btnConfirm.setOnClickListener {
            // 显示加载状态
            progressLoading.visibility = View.VISIBLE
            btnConfirm.isEnabled = false
            btnCancel.isEnabled = false

            // 调用登录确认API
            confirmMerchantLogin(sessionId, token, dialog)
        }

        btnCancel.setOnClickListener {
            dialog.dismiss()
            // 重置扫描状态
            hasResult = false
            // 停止轮询（虽然实际上轮询在前端，但这里重置后端状态）
            // 发送取消扫码的请求到后端
            cancelQrScan(sessionId)
        }

        dialog.setOnDismissListener {
            // 重置扫描状态
            hasResult = false
        }

        dialog.show()
    }

    /**
     * 取消扫码
     */
    private fun cancelQrScan(sessionId: String) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // 创建HTTP请求体
                val jsonObject = org.json.JSONObject().apply {
                    put("sessionId", sessionId)
                }
                val mediaType = "application/json; charset=utf-8".toMediaType()
                val requestBody = okhttp3.RequestBody.create(mediaType, jsonObject.toString())

                // 创建请求
                val request = okhttp3.Request.Builder()
                    .url("http://YOUR_SERVER_IP:8087/api/auth/cancel-qr-scan")
                    .post(requestBody)
                    .addHeader("Content-Type", "application/json")
                    .build()

                // 发送请求
                val client = okhttp3.OkHttpClient()
                client.newCall(request).execute()
                // 这里不需要处理响应，因为无论如何都要重置状态

            } catch (e: Exception) {
                // 忽略错误，因为这只是清理操作
                android.util.Log.e("ScanQrActivity", "Cancel QR scan failed", e)
            }
        }
    }

    /**
     * 确认商家登录
     */
    private fun confirmMerchantLogin(sessionId: String, token: String, dialog: AlertDialog) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // 创建HTTP请求体
                val jsonObject = org.json.JSONObject().apply {
                    put("sessionId", sessionId)
                    put("token", token)
                }
                val mediaType = "application/json; charset=utf-8".toMediaType()
                val requestBody = okhttp3.RequestBody.create(mediaType, jsonObject.toString())

                // 创建请求，添加Authorization头
                val request = okhttp3.Request.Builder()
                    .url("http://YOUR_SERVER_IP:8087/api/auth/confirm-qr-login")
                    .post(requestBody)
                    .addHeader("Authorization", "Bearer $token")
                    .addHeader("Content-Type", "application/json")
                    .build()

                // 发送请求
                val client = okhttp3.OkHttpClient()
                val response = client.newCall(request).execute()

                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        dialog.dismiss()

                        // 先显示自定义居中提示（登录成功）
                        try {
                            val toastView = layoutInflater.inflate(R.layout.toast_center, null)
                            val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                            tv.text = "登录成功"
                            val toast = Toast(this@ScanQrActivity)
                            toast.view = toastView
                            toast.duration = Toast.LENGTH_SHORT
                            toast.setGravity(Gravity.CENTER, 0, 0)
                            toast.show()
                        } catch (e: Exception) {
                            UnifiedToast.showCenter(this@ScanQrActivity, "登录成功", ColorTheme.DARK_TRANSPARENT)
                        }

                        // 延迟关闭页面，给Toast显示的时间
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                            finish() // 关闭扫码页面
                        }, 1500)
                    } else {
                        // 隐藏加载状态
                        dialog.findViewById<ProgressBar>(R.id.progressLoading)?.visibility = View.GONE
                        dialog.findViewById<TextView>(R.id.btnConfirm)?.isEnabled = true
                        dialog.findViewById<TextView>(R.id.btnCancel)?.isEnabled = true

                        // 解析错误信息
                        val errorMsg = try {
                            val errorBody = response.body?.string()
                            if (errorBody?.contains("error") == true) {
                                // 尝试解析JSON错误
                                val errorJson = org.json.JSONObject(errorBody)
                                errorJson.optString("error", "登录失败")
                            } else {
                                errorBody ?: "登录失败"
                            }
                        } catch (e: Exception) {
                            "登录失败"
                        }

                        // 根据错误类型显示不同提示
                        if (errorMsg.contains("无效的登录会话") || errorMsg.contains("登录会话已过期")) {
                            // 显示自定义居中提示（二维码已过期）
                            try {
                                val toastView = layoutInflater.inflate(R.layout.toast_center, null)
                                val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                                tv.text = "二维码已过期"
                                val toast = Toast(this@ScanQrActivity)
                                toast.view = toastView
                                toast.duration = Toast.LENGTH_SHORT
                                toast.setGravity(Gravity.CENTER, 0, 0)
                                toast.show()
                            } catch (e: Exception) {
                                UnifiedToast.showCenter(this@ScanQrActivity, "二维码已过期", ColorTheme.DARK_TRANSPARENT)
                            }
                        } else {
                            UnifiedToast.showCenter(this@ScanQrActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    // 隐藏加载状态
                    dialog.findViewById<ProgressBar>(R.id.progressLoading)?.visibility = View.GONE
                    dialog.findViewById<TextView>(R.id.btnConfirm)?.isEnabled = true
                    dialog.findViewById<TextView>(R.id.btnCancel)?.isEnabled = true

                    android.util.Log.e("ScanQrActivity", "Merchant login failed", e)
                    UnifiedToast.showCenter(this@ScanQrActivity, "网络错误，请重试", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    /**
     * 获取当前用户的token
     */
    private fun getCurrentUserToken(): String {
        return try {
            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            prefs.getString("user_token", "") ?: ""
        } catch (e: Exception) {
            android.util.Log.e("ScanQrActivity", "Error getting user token", e)
            ""
        }
    }
}

