package com.tiktok.android_app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Bundle
import android.widget.SeekBar
import android.widget.TextView
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentTransaction
import com.yalantis.ucrop.UCrop
import com.yalantis.ucrop.UCropFragment
import com.yalantis.ucrop.UCropFragmentCallback

/**
 * 自定义裁剪 Activity
 * 内嵌 UCropFragment，实现完全可控的顶部栏
 */
class CustomCropActivity : AppCompatActivity(), UCropFragmentCallback {

    private lateinit var btnClose: TextView
    private lateinit var tvTitle: TextView
    private lateinit var btnConfirm: TextView
    private lateinit var tickSlider: TickSliderView
    private lateinit var optionRotate: TextView
    private lateinit var optionScale: TextView
    private var currentModeIsRotate = true
    private var currentRotation = 0f
    private var currentScale = 1f

    private var sourceUri: Uri? = null
    private var destinationUri: Uri? = null

    companion object {
        const val EXTRA_SOURCE_URI = "source_uri"
        const val EXTRA_DESTINATION_URI = "destination_uri"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_custom_crop)

        // 设置状态栏为深色背景并使用白色图标
        try {
            window.statusBarColor = ContextCompat.getColor(this, android.R.color.black)
            WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = false
        } catch (t: Throwable) {
            // 忽略设置失败
        }

        // 初始化视图
        initViews()

        // 获取传入的 Uri
        sourceUri = intent.getParcelableExtra(EXTRA_SOURCE_URI)
        destinationUri = intent.getParcelableExtra(EXTRA_DESTINATION_URI)

        if (sourceUri == null || destinationUri == null) {
            finish()
            return
        }

        // 设置点击事件
        setupClickListeners()

        // 初始化裁剪 Fragment
        initCropFragment()
    }

    /**
     * 初始化视图
     */
    private fun initViews() {
        btnClose = findViewById(R.id.btnClose)
        tvTitle = findViewById(R.id.tvTitle)
        btnConfirm = findViewById(R.id.btnConfirm)
        tickSlider = findViewById(R.id.tickSlider)
        optionRotate = findViewById(R.id.optionRotate)
        optionScale = findViewById(R.id.optionScale)
    }

    /**
     * 设置点击事件
     */
    private fun setupClickListeners() {
        btnClose.setOnClickListener {
            setResult(Activity.RESULT_CANCELED)
            finish()
        }

        btnConfirm.setOnClickListener {
            // 完成裁剪
            val fragment = supportFragmentManager.findFragmentById(R.id.fragmentContainer) as? UCropFragment
            fragment?.cropAndSaveImage()
        }

        // 设置SeekBar监听器
        setupTickSlider()
    }

    /**
     * 设置SeekBar监听器
     */
    private fun setupTickSlider() {
        // 初始化刻度范围：旋转 -180..180 步长 1；缩放 10..200 步长 1
        setModeRotate(true)

        optionRotate.setOnClickListener {
            setModeRotate(true)
        }
        optionScale.setOnClickListener {
            setModeRotate(false)
        }

        tickSlider.setOnValueChanged { value ->
            if (currentModeIsRotate) {
                val angle = value - 180f
                currentRotation = angle
                applyRotationToUCrop(angle)
            } else {
                val percent = value
                currentScale = percent / 100f
                applyScaleToUCrop(percent / 100f)
            }
        }
        // 增大视觉间距为 10 倍，减少刻度密度以增加容错
        tickSlider.setVisualDensity(10.0f)
    }

    private fun setModeRotate(isRotate: Boolean) {
        currentModeIsRotate = isRotate
        if (isRotate) {
            optionRotate.setTextColor(ContextCompat.getColor(this, android.R.color.white))
            optionScale.setTextColor(ContextCompat.getColor(this, android.R.color.darker_gray))
            // tick range 0..360 mapped to -180..180
            tickSlider.setRange(0f, 360f, 1f)
            tickSlider.setValue(180f)
            tickSlider.setDisplayMode(com.tiktok.android_app.TickSliderView.DisplayMode.ANGLE, -180f)
        } else {
            optionRotate.setTextColor(ContextCompat.getColor(this, android.R.color.darker_gray))
            optionScale.setTextColor(ContextCompat.getColor(this, android.R.color.white))
            // tick range 10..200 for percentage
            tickSlider.setRange(10f, 200f, 1f)
            tickSlider.setValue(100f)
            tickSlider.setDisplayMode(com.tiktok.android_app.TickSliderView.DisplayMode.PERCENT)
        }
    }

    /**
     * 应用旋转到UCrop视图
     */
    private fun applyRotationToUCrop(angle: Float) {
        try {
            val fragment = supportFragmentManager.findFragmentById(R.id.fragmentContainer) as? UCropFragment
            if (fragment != null && fragment.view != null) {
                // 尝试通过反射找到裁剪视图并应用旋转
                applyTransformToCropView(fragment.view!!, angle, null)
            }
        } catch (e: Exception) {
            // 忽略应用变换失败的情况
        }
    }

    /**
     * 应用缩放到UCrop视图
     */
    private fun applyScaleToUCrop(scale: Float) {
        try {
            val fragment = supportFragmentManager.findFragmentById(R.id.fragmentContainer) as? UCropFragment
            if (fragment != null && fragment.view != null) {
                // 尝试通过反射找到裁剪视图并应用缩放
                applyTransformToCropView(fragment.view!!, null, scale)
            }
        } catch (e: Exception) {
            // 忽略应用变换失败的情况
        }
    }

    /**
     * 对裁剪后的图片应用变换
     */
    private fun applyTransformToCroppedImage(croppedUri: Uri): Uri? {
        return try {
            // 如果没有旋转或缩放，直接返回原图
            if (currentRotation == 0f && currentScale == 1f) {
                return croppedUri
            }

            // 读取裁剪后的图片
            val originalBitmap = contentResolver.openInputStream(croppedUri)?.use {
                BitmapFactory.decodeStream(it)
            } ?: return croppedUri

            // 创建变换后的Bitmap
            val matrix = Matrix()

            // 应用旋转
            if (currentRotation != 0f) {
                matrix.postRotate(currentRotation)
            }

            // 应用缩放
            if (currentScale != 1f) {
                matrix.postScale(currentScale, currentScale)
            }

            // 创建新的Bitmap
            val transformedBitmap = Bitmap.createBitmap(
                originalBitmap,
                0, 0,
                originalBitmap.width, originalBitmap.height,
                matrix, true
            )

            // 释放原图
            originalBitmap.recycle()

            // 保存变换后的图片
            val outputStream = contentResolver.openOutputStream(croppedUri)
            outputStream?.use {
                transformedBitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)
            }
            transformedBitmap.recycle()

            croppedUri
        } catch (e: Exception) {
            // 处理失败时返回原图
            croppedUri
        }
    }

    /**
     * 应用变换到裁剪视图
     */
    private fun applyTransformToCropView(rootView: android.view.View, rotation: Float?, scale: Float?) {
        try {
            // 递归查找裁剪视图
            fun findAndApplyTransform(view: android.view.View) {
                if (view.javaClass.name.contains("CropImageView") ||
                    view.javaClass.name.contains("GestureCropImageView")) {
                    // 找到了裁剪视图，应用变换
                    if (rotation != null) {
                        view.rotation = rotation
                    }
                    if (scale != null) {
                        view.scaleX = scale
                        view.scaleY = scale
                    }
                    return
                }

                if (view is android.view.ViewGroup) {
                    for (i in 0 until view.childCount) {
                        findAndApplyTransform(view.getChildAt(i))
                    }
                }
            }

            findAndApplyTransform(rootView)
        } catch (e: Exception) {
            // 忽略变换应用失败
        }
    }


    /**
     * 初始化裁剪 Fragment
     */
    private fun initCropFragment() {
        try {
            // 尝试读取项目默认背景图片的像素尺寸，确保裁剪区域与 background.jpg 大小一致
            val bgBitmap = try {
                BitmapFactory.decodeResource(resources, R.drawable.background)
            } catch (t: Throwable) {
                null
            }
            val bgWidth = bgBitmap?.width ?: 1920
            val bgHeight = bgBitmap?.height ?: 1080
            // 释放临时Bitmap
            bgBitmap?.recycle()

            // 配置UCrop选项
            val options = UCrop.Options().apply {
                setCompressionFormat(Bitmap.CompressFormat.JPEG)
                setCompressionQuality(90)
                setMaxBitmapSize(2048) // 限制最大尺寸，避免OOM
                // 隐藏网格线，显示裁剪框
                setShowCropGrid(false)
                setShowCropFrame(true)
                // 隐藏UCrop原生底部控件（我们使用自定义控件）
                setHideBottomControls(true)

                // 尝试启用底部控件数值显示
                try {
                    // 设置底部控件显示模式 - 可能的方法
                    val method = UCrop.Options::class.java.getDeclaredMethod("setShowBottomControlsInfo", Boolean::class.java)
                    method.invoke(this, true)
                } catch (e: Exception) {
                    try {
                        val method = UCrop.Options::class.java.getDeclaredMethod("setShowZoomScale", Boolean::class.java)
                        method.invoke(this, true)
                    } catch (e: Exception) {
                        try {
                            val method = UCrop.Options::class.java.getDeclaredMethod("setShowScaleInfo", Boolean::class.java)
                            method.invoke(this, true)
                        } catch (e: Exception) {
                            // 继续尝试其他可能的方法名
                            try {
                                val method = UCrop.Options::class.java.getDeclaredMethod("setShowZoomInfo", Boolean::class.java)
                                method.invoke(this, true)
                            } catch (e: Exception) {
                                // 如果都没有找到，使用Bundle直接设置
                                optionBundle.putBoolean("show_bottom_controls_info", true)
                                optionBundle.putBoolean("show_zoom_scale", true)
                                optionBundle.putBoolean("show_scale_info", true)
                            }
                        }
                    }
                }
            }

            // 创建 UCropFragment - 使用正确的参数
            val bundle = Bundle().apply {
                putParcelable(UCrop.EXTRA_INPUT_URI, sourceUri)
                putParcelable(UCrop.EXTRA_OUTPUT_URI, destinationUri)
                putAll(options.optionBundle)
                putFloat(UCrop.EXTRA_ASPECT_RATIO_X, bgWidth.toFloat())
                putFloat(UCrop.EXTRA_ASPECT_RATIO_Y, bgHeight.toFloat())
                putInt(UCrop.EXTRA_MAX_SIZE_X, bgWidth)
                putInt(UCrop.EXTRA_MAX_SIZE_Y, bgHeight)
            }

            val uCropFragment = UCropFragment()
            uCropFragment.arguments = bundle
            uCropFragment.setCallback(this) // 设置回调

            // 添加 Fragment
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, uCropFragment)
                .commit()


        } catch (e: Exception) {
            // 处理初始化失败
            setResult(Activity.RESULT_CANCELED)
            finish()
        }
    }


    // UCropFragmentCallback 实现

    override fun loadingProgress(showLoader: Boolean) {
        // 可以在这里显示/隐藏加载状态
    }

    override fun onCropFinish(result: UCropFragment.UCropResult) {
        when (result.mResultCode) {
            RESULT_OK -> {
                val data = result.mResultData
                if (data is Intent) {
                    val croppedUri = UCrop.getOutput(data)
                    if (croppedUri != null) {
                        // 对裁剪结果应用旋转和缩放
                        val processedUri = applyTransformToCroppedImage(croppedUri)
                        // 返回处理后的结果
                        val intent = Intent().apply {
                            this.data = processedUri ?: croppedUri
                        }
                        setResult(RESULT_OK, intent)
                        finish()
                    } else {
                        setResult(Activity.RESULT_CANCELED)
                        finish()
                    }
                } else {
                    setResult(Activity.RESULT_CANCELED)
                    finish()
                }
            }
            UCrop.RESULT_ERROR -> {
                // 处理裁剪错误
                setResult(Activity.RESULT_CANCELED)
                finish()
            }
        }
    }
}
