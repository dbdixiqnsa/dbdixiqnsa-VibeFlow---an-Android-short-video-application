package com.tiktok.android_app

import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONObject
import java.util.UUID

/**
 * 设备信息页面
 * 显示当前手机信息，并生成唯一的设备信息二维码
 */
class DeviceInfoActivity : AppCompatActivity() {

    private lateinit var btnBack: ImageView
    private lateinit var tvDeviceModel: TextView
    private lateinit var tvAndroidVersion: TextView
    private lateinit var tvSdkVersion: TextView
    private lateinit var tvScreenResolution: TextView
    private lateinit var tvDeviceManufacturer: TextView
    private lateinit var tvDeviceId: TextView
    private lateinit var ivQrCode: ImageView
    private lateinit var tvQrCodeInfo: TextView

    private var uniqueDeviceId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_device_info)

        initViews()
        setupStatusBar()
        setupListeners()
        displayDeviceInfo()
    }

    private fun initViews() {
        btnBack = findViewById(R.id.btnDeviceInfoBack)
        tvDeviceModel = findViewById(R.id.tvDeviceModel)
        tvAndroidVersion = findViewById(R.id.tvAndroidVersion)
        tvSdkVersion = findViewById(R.id.tvSdkVersion)
        tvScreenResolution = findViewById(R.id.tvScreenResolution)
        tvDeviceManufacturer = findViewById(R.id.tvDeviceManufacturer)
        tvDeviceId = findViewById(R.id.tvDeviceId)
        ivQrCode = findViewById(R.id.ivQrCode)
        tvQrCodeInfo = findViewById(R.id.tvQrCodeInfo)
    }

    private fun setupStatusBar() {
        try {
            WindowCompat.setDecorFitsSystemWindows(window, true)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.isAppearanceLightStatusBars = true
        } catch (e: Exception) {
            // ignore
        }
        try {
            window.statusBarColor = ContextCompat.getColor(this, R.color.light_gray)
        } catch (_: Exception) {}
    }

    private fun setupListeners() {
        btnBack.setOnClickListener {
            finish()
        }
    }

    private fun displayDeviceInfo() {
        // 设备型号
        tvDeviceModel.text = Build.MODEL

        // Android版本
        tvAndroidVersion.text = "Android ${Build.VERSION.RELEASE}"

        // SDK版本
        tvSdkVersion.text = "API ${Build.VERSION.SDK_INT}"

        // 屏幕分辨率
        val windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val displayMetrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getMetrics(displayMetrics)
        val screenWidth = displayMetrics.widthPixels
        val screenHeight = displayMetrics.heightPixels
        tvScreenResolution.text = "${screenWidth} x $screenHeight"

        // 设备厂商
        tvDeviceManufacturer.text = Build.MANUFACTURER

        // 生成唯一的设备标识符
        uniqueDeviceId = generateUniqueDeviceId()

        // 提取简洁的设备ID用于显示
        val simpleDeviceId = try {
            val json = JSONObject(uniqueDeviceId)
            json.optString("device_id", "未知")
        } catch (e: Exception) {
            uniqueDeviceId
        }
        tvDeviceId.text = simpleDeviceId

        // 生成二维码
        generateQrCode()
    }

    @Suppress("DEPRECATION")
    private fun generateUniqueDeviceId(): String {
        // 尝试获取Android ID
        var androidId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID)

        // 如果无法获取Android ID，生成一个随机的UUID
        if (androidId.isNullOrEmpty()) {
            androidId = UUID.randomUUID().toString()
        }

        // 获取屏幕分辨率
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        wm.defaultDisplay.getMetrics(metrics)
        val width: Int = metrics.widthPixels
        val height: Int = metrics.heightPixels

        // 构建设备信息JSON
        val deviceInfo = JSONObject().apply {
            put("device_id", androidId)
            put("model", Build.MODEL)
            put("manufacturer", Build.MANUFACTURER)
            put("android_version", Build.VERSION.RELEASE)
            put("sdk_version", Build.VERSION.SDK_INT)
            put("screen_width", width)
            put("screen_height", height)
            put("timestamp", System.currentTimeMillis())
        }

        return deviceInfo.toString()
    }

    private fun generateQrCode() {
        try {
            val qrCodeWriter = QRCodeWriter()
            val hints = hashMapOf<EncodeHintType, Any>().apply {
                put(EncodeHintType.CHARACTER_SET, "UTF-8")
                put(EncodeHintType.MARGIN, 1)
            }

            val bitMatrix = qrCodeWriter.encode(uniqueDeviceId, BarcodeFormat.QR_CODE, 512, 512, hints)
            val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.RGB_565)

            for (x in 0 until 512) {
                for (y in 0 until 512) {
                    bitmap.setPixel(x, y, if (bitMatrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                }
            }

            ivQrCode.setImageBitmap(bitmap)
            tvQrCodeInfo.text = "二维码已生成"
        } catch (e: Exception) {
            tvQrCodeInfo.text = "二维码生成失败"
        }
    }
}
