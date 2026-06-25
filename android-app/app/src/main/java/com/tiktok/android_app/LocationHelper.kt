package com.tiktok.android_app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.util.Log
import com.tiktok.android_app.config.MapConfig
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 位置信息帮助类
 * 使用GPS+腾讯地图逆地理编码获取精确城市
 */
class LocationHelper(private val context: Context) {

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    /**
     * 定位结果回调接口
     */
    interface LocationCallback {
        fun onLocationSuccess(city: String)
        fun onLocationFailed(error: String)
    }

    companion object {
        private const val TAG = "LocationHelper"
        private const val TIMEOUT_MS = 10000L // 超时时间 10秒
        private const val MIN_TIME_MS = 1000L // 最小时间间隔 1秒
        private const val MIN_DISTANCE_M = 0f // 最小距离 0米
    }

    /**
     * 优先使用GPS缓存获取当前城市（无实时定位）
     * @param callback 定位结果回调
     */
    fun getCurrentCityByGPSCache(callback: LocationCallback) {
        Log.d(TAG, "getCurrentCityByGPSCache: 优先使用GPS缓存获取城市")

        // 检查GPS权限
        if (!hasLocationPermission()) {
            Log.w(TAG, "getCurrentCityByGPSCache: 缺少定位权限")
            callback.onLocationFailed("缺少定位权限")
            return
        }

        // 检查GPS是否开启
        if (!isGPSEnabled()) {
            Log.w(TAG, "getCurrentCityByGPSCache: GPS未开启")
            callback.onLocationFailed("请开启GPS定位")
            return
        }

        try {
            // 获取GPS系统缓存位置
            val gpsLocation = getGPSCacheLocation()
            if (gpsLocation != null) {
                Log.d(TAG, "getCurrentCityByGPSCache: 使用GPS缓存 lat=${gpsLocation.latitude}, lng=${gpsLocation.longitude}")
                reverseGeocode(gpsLocation.latitude, gpsLocation.longitude, callback)
            } else {
                Log.w(TAG, "getCurrentCityByGPSCache: 无GPS缓存")
                callback.onLocationFailed("无GPS缓存位置")
            }
        } catch (e: Exception) {
            Log.e(TAG, "getCurrentCityByGPSCache: 异常", e)
            callback.onLocationFailed("定位异常: ${e.message}")
        }
    }

    /**
     * 通过GPS定位+逆地理编码获取当前城市
     * @param callback 定位结果回调
     */
    fun getCurrentCityByGPS(callback: LocationCallback) {
        Log.d(TAG, "getCurrentCityByGPS: 开始GPS定位")

        // 检查GPS权限
        if (!hasLocationPermission()) {
            Log.w(TAG, "getCurrentCityByGPS: 缺少定位权限")
            callback.onLocationFailed("缺少定位权限")
            return
        }

        // 检查GPS是否开启
        if (!isGPSEnabled()) {
            Log.w(TAG, "getCurrentCityByGPS: GPS未开启")
            callback.onLocationFailed("请开启GPS定位")
            return
        }

        try {
            // 尝试使用缓存的最近位置
            val lastKnownLocation = getLastKnownLocation()
            if (lastKnownLocation != null && isLocationFresh(lastKnownLocation)) {
                Log.d(TAG, "getCurrentCityByGPS: 使用缓存位置")
                reverseGeocode(lastKnownLocation.latitude, lastKnownLocation.longitude, callback)
                return
            }

            // 请求GPS定位更新
            requestLocationUpdates(callback)
        } catch (e: Exception) {
            Log.e(TAG, "getCurrentCityByGPS: 异常", e)
            callback.onLocationFailed("定位异常: ${e.message}")
        }
    }

    /**
     * 检查定位权限
     */
    private fun hasLocationPermission(): Boolean {
        val fineLocation = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarseLocation = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fineLocation || coarseLocation
    }

    /**
     * 检查GPS是否开启
     */
    private fun isGPSEnabled(): Boolean {
        return locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
               locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    /**
     * 获取GPS系统缓存位置（只获取GPS_PROVIDER的缓存）
     */
    private fun getGPSCacheLocation(): Location? {
        try {
            if (locationManager.hasProvider(LocationManager.GPS_PROVIDER)) {
                @Suppress("MissingPermission")
                val location = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                if (location != null) {
                    Log.d(TAG, "getGPSCacheLocation: lat=${location.latitude}, lng=${location.longitude}")
                    return location
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "getGPSCacheLocation: 获取失败", e)
        }
        return null
    }

    /**
     * 获取最后已知位置（优先GPS，其次NETWORK）
     */
    private fun getLastKnownLocation(): Location? {
        try {
            // 优先使用GPS，其次NETWORK
            val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            for (provider in providers) {
                if (locationManager.hasProvider(provider)) {
                    @Suppress("MissingPermission")
                    val location = locationManager.getLastKnownLocation(provider)
                    if (location != null) {
                        Log.d(TAG, "getLastKnownLocation: provider=$provider, lat=${location.latitude}, lng=${location.longitude}")
                        return location
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "getLastKnownLocation: 获取失败", e)
        }
        return null
    }

    /**
     * 检查位置是否足够新（10分钟内）
     */
    private fun isLocationFresh(location: Location): Boolean {
        val age = System.currentTimeMillis() - location.time
        return age < 10 * 60 * 1000 // 10分钟
    }

    /**
     * 使用requestLocationUpdates请求GPS定位
     */
    private fun requestLocationUpdates(callback: LocationCallback) {
        Log.d(TAG, "requestLocationUpdates: 开始请求GPS定位更新")

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                Log.d(TAG, "onLocationChanged: lat=${location.latitude}, lng=${location.longitude}, provider=${location.provider}")
                // 停止定位监听
                locationManager.removeUpdates(this)
                // 逆地理编码获取城市
                reverseGeocode(location.latitude, location.longitude, callback)
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
                Log.d(TAG, "onStatusChanged: provider=$provider, status=$status")
            }

            override fun onProviderEnabled(provider: String) {
                Log.d(TAG, "onProviderEnabled: $provider")
            }

            override fun onProviderDisabled(provider: String) {
                Log.d(TAG, "onProviderDisabled: $provider")
            }
        }

        try {
            @Suppress("MissingPermission")
            // 优先使用GPS_PROVIDER
            if (locationManager.hasProvider(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    MIN_TIME_MS,
                    MIN_DISTANCE_M,
                    listener,
                    Looper.getMainLooper()
                )
                Log.d(TAG, "requestLocationUpdates: 已注册GPS_PROVIDER监听")
            } else if (locationManager.hasProvider(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    MIN_TIME_MS,
                    MIN_DISTANCE_M,
                    listener,
                    Looper.getMainLooper()
                )
                Log.d(TAG, "requestLocationUpdates: 已注册NETWORK_PROVIDER监听")
            }

            // 设置超时
            CoroutineScope(Dispatchers.Main).launch {
                delay(TIMEOUT_MS)
                locationManager.removeUpdates(listener)
                // 如果还有缓存位置，用缓存
                val lastLocation = getLastKnownLocation()
                if (lastLocation != null) {
                    Log.d(TAG, "超时，使用缓存位置")
                    reverseGeocode(lastLocation.latitude, lastLocation.longitude, callback)
                } else {
                    callback.onLocationFailed("定位超时，请检查GPS信号")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "requestLocationUpdates: 异常", e)
            callback.onLocationFailed("定位请求异常: ${e.message}")
        }
    }

    /**
     * 逆地理编码：根据经纬度获取城市
     */
    private fun reverseGeocode(latitude: Double, longitude: Double, callback: LocationCallback) {
        Log.d(TAG, "reverseGeocode: lat=$latitude, lng=$longitude")

        val url = "https://apis.map.qq.com/ws/geocoder/v1/?location=$latitude,$longitude&key=${MapConfig.getCurrentTencentMapKey()}&output=json"

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 10000
                connection.readTimeout = 10000

                val responseCode = connection.responseCode
                if (responseCode == HttpURLConnection.HTTP_OK) {
                    val response = connection.inputStream.bufferedReader().use { it.readText() }
                    Log.d(TAG, "reverseGeocode: response=$response")

                    withContext(Dispatchers.Main) {
                        parseReverseGeocodeResponse(response, callback)
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        callback.onLocationFailed("逆地理编码请求失败，错误码: $responseCode")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "reverseGeocode: 异常", e)
                withContext(Dispatchers.Main) {
                    callback.onLocationFailed("网络请求异常: ${e.message}")
                }
            }
        }
    }

    /**
     * 解析逆地理编码响应
     */
    private fun parseReverseGeocodeResponse(response: String, callback: LocationCallback) {
        try {
            val json = JSONObject(response)
            val status = json.optInt("status", -1)
            val message = json.optString("message", "")

            Log.d(TAG, "parseReverseGeocodeResponse: status=$status, message=$message")

            if (status == 0) {
                val result = json.optJSONObject("result")
                if (result != null) {
                    val adInfo = result.optJSONObject("ad_info")
                    if (adInfo != null) {
                        val city = adInfo.optString("city", "")
                        val district = adInfo.optString("district", "")

                        Log.d(TAG, "parseReverseGeocodeResponse: city=$city, district=$district")

                        if (city.isNotEmpty()) {
                            callback.onLocationSuccess(city)
                        } else if (district.isNotEmpty()) {
                            callback.onLocationSuccess(district)
                        } else {
                            callback.onLocationFailed("无法获取城市信息")
                        }
                        return
                    }
                }
                callback.onLocationFailed("解析定位结果失败")
            } else {
                callback.onLocationFailed(message.ifEmpty { "逆地理编码失败，状态码: $status" })
            }
        } catch (e: Exception) {
            Log.e(TAG, "parseReverseGeocodeResponse: 解析异常", e)
            callback.onLocationFailed("解析响应异常: ${e.message}")
        }
    }

    /**
     * 通过IP定位获取当前城市（备用方案）
     */
    fun getCurrentCityByIP(callback: LocationCallback) {
        Log.d(TAG, "getCurrentCityByIP: 开始IP定位请求")

        val url = "https://apis.map.qq.com/ws/location/v1/ip?key=${MapConfig.getCurrentTencentMapKey()}&output=json"

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 10000
                connection.readTimeout = 10000

                val responseCode = connection.responseCode
                if (responseCode == HttpURLConnection.HTTP_OK) {
                    val response = connection.inputStream.bufferedReader().use { it.readText() }
                    Log.d(TAG, "getCurrentCityByIP: response=$response")

                    withContext(Dispatchers.Main) {
                        parseIpLocationResponse(response, callback)
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        callback.onLocationFailed("网络请求失败，错误码: $responseCode")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "getCurrentCityByIP: 异常", e)
                withContext(Dispatchers.Main) {
                    callback.onLocationFailed("网络请求异常: ${e.message}")
                }
            }
        }
    }

    /**
     * 解析IP定位响应
     */
    private fun parseIpLocationResponse(response: String, callback: LocationCallback) {
        try {
            val json = JSONObject(response)
            val status = json.optInt("status", -1)
            val message = json.optString("message", "")

            if (status == 0) {
                val result = json.optJSONObject("result")
                if (result != null) {
                    val adInfo = result.optJSONObject("ad_info")
                    if (adInfo != null) {
                        val city = adInfo.optString("city", "")
                        val district = adInfo.optString("district", "")

                        if (city.isNotEmpty()) {
                            callback.onLocationSuccess(city)
                        } else if (district.isNotEmpty()) {
                            callback.onLocationSuccess(district)
                        } else {
                            callback.onLocationFailed("无法获取城市信息")
                        }
                        return
                    }
                }
                callback.onLocationFailed("解析定位结果失败")
            } else {
                callback.onLocationFailed(message.ifEmpty { "定位失败，状态码: $status" })
            }
        } catch (e: Exception) {
            callback.onLocationFailed("解析响应异常: ${e.message}")
        }
    }
}
