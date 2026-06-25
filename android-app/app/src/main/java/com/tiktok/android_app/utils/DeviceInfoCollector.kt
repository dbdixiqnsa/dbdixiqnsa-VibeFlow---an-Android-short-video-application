package com.tiktok.android_app.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import org.json.JSONObject

/**
 * 设备信息收集工具
 * 用于收集设备信息并生成 JSON 格式数据上报给后端
 */
object DeviceInfoCollector {

    /**
     * 收集设备信息
     * @param context 应用上下文
     * @return 设备信息 JSON 字符串
     */
    fun collectDeviceInfo(context: Context): String {
        val deviceInfo = JSONObject()

        try {
            // 设备品牌
            deviceInfo.put("brand", Build.BRAND)

            // 设备型号
            deviceInfo.put("model", Build.MODEL)

            // 设备制造商
            deviceInfo.put("manufacturer", Build.MANUFACTURER)

            // Android 版本
            deviceInfo.put("android_version", Build.VERSION.RELEASE)

            // SDK 版本
            deviceInfo.put("sdk_version", Build.VERSION.SDK_INT)

            // 设备名称
            deviceInfo.put("device_name", Build.DEVICE)

            // 产品名称
            deviceInfo.put("product_name", Build.PRODUCT)

            // 硬件名称
            deviceInfo.put("hardware_name", Build.HARDWARE)

            // 屏幕宽度
            val displayMetrics = context.resources.displayMetrics
            deviceInfo.put("screen_width", displayMetrics.widthPixels)
            deviceInfo.put("screen_height", displayMetrics.heightPixels)
            deviceInfo.put("screen_density", displayMetrics.density)
            deviceInfo.put("screen_density_dpi", displayMetrics.densityDpi)

            // 设备唯一标识（Android ID）
            val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            deviceInfo.put("android_id", androidId)

            // 应用版本
            try {
                val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                deviceInfo.put("app_version", packageInfo.versionName)
                deviceInfo.put("app_version_code", packageInfo.versionCode)
            } catch (e: Exception) {
                deviceInfo.put("app_version", "unknown")
                deviceInfo.put("app_version_code", 0)
            }

            // 是否为模拟器
            deviceInfo.put("is_emulator", isEmulator())

        } catch (e: Exception) {
            e.printStackTrace()
        }

        return deviceInfo.toString()
    }

    /**
     * 收集位置信息
     * @param context 应用上下文
     * @return 位置信息 JSON 字符串
     */
    fun collectLocationInfo(context: Context): String {
        val locationInfo = JSONObject()

        try {
            // 检查定位权限
            val hasLocationPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

            locationInfo.put("has_location_permission", hasLocationPermission)

            if (hasLocationPermission) {
                // 获取位置管理器
                val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

                // 检查GPS是否启用
                val isGpsEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                val isNetworkEnabled = locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)

                locationInfo.put("gps_enabled", isGpsEnabled)
                locationInfo.put("network_location_enabled", isNetworkEnabled)

                // 获取最近一次已知位置
                try {
                    val gpsLocation = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    val networkLocation = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)

                    if (gpsLocation != null) {
                        locationInfo.put("gps_latitude", gpsLocation.latitude)
                        locationInfo.put("gps_longitude", gpsLocation.longitude)
                        locationInfo.put("gps_accuracy", gpsLocation.accuracy)
                        locationInfo.put("gps_timestamp", gpsLocation.time)
                    }

                    if (networkLocation != null) {
                        locationInfo.put("network_latitude", networkLocation.latitude)
                        locationInfo.put("network_longitude", networkLocation.longitude)
                        locationInfo.put("network_accuracy", networkLocation.accuracy)
                        locationInfo.put("network_timestamp", networkLocation.time)
                    }
                } catch (e: SecurityException) {
                    // 权限被拒绝
                    locationInfo.put("location_error", "permission_denied")
                }
            } else {
                locationInfo.put("location_error", "no_permission")
            }

            // 检查定位服务是否启用
            val locationMode = try {
                Settings.Secure.getInt(context.contentResolver, Settings.Secure.LOCATION_MODE)
            } catch (e: Settings.SettingNotFoundException) {
                -1
            }
            locationInfo.put("location_mode", locationMode)

        } catch (e: Exception) {
            e.printStackTrace()
            locationInfo.put("error", e.message)
        }

        return locationInfo.toString()
    }

    /**
     * 判断是否为模拟器
     */
    private fun isEmulator(): Boolean {
        return (Build.FINGERPRINT.startsWith("generic") ||
                Build.FINGERPRINT.startsWith("unknown") ||
                Build.MODEL.contains("google_sdk") ||
                Build.MODEL.contains("Emulator") ||
                Build.MODEL.contains("Android SDK built for x86") ||
                Build.HARDWARE.contains("goldfish") ||
                Build.HARDWARE.contains("ranchu") ||
                Build.MANUFACTURER.contains("Genymotion") ||
                Build.BRAND.contains("generic") ||
                Build.DEVICE.contains("generic") ||
                Build.PRODUCT.contains("sdk") ||
                Build.PRODUCT.contains("sdk_x86") ||
                Build.BOARD.contains("generic") ||
                Build.HARDWARE.contains("模拟器"))
    }
}
