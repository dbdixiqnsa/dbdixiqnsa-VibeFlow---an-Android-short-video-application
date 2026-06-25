package com.tiktok.android_app.fragments

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.EditText
import android.widget.TextView
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import androidx.core.app.ActivityCompat
import androidx.fragment.app.Fragment
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.tencent.map.geolocation.TencentLocation
import com.tencent.map.geolocation.TencentLocationListener
import com.tencent.map.geolocation.TencentLocationManager
import com.tencent.map.geolocation.TencentLocationRequest
import com.tiktok.android_app.R
import com.tiktok.android_app.TikTokApplication
import com.tiktok.android_app.config.MapConfig
import com.tiktok.android_app.network.AddressRequest
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.ui.NearbyPoiView
import com.tiktok.android_app.utils.JwtUtils
import okhttp3.OkHttpClient
import okhttp3.Request
import com.google.gson.Gson
import kotlinx.coroutines.*
import kotlin.math.*

/**
 * MapSelectFragment - Tianditu + OpenLayers version
 * - 使用天地图API + OpenLayers显示地图（通过WebView加载）
 * - 定位使用腾讯地图定位SDK（可以正确获取经纬度）
 * - 在地图下方显示附近POI列表（1000米内）
 * - 选择POI后返回结果给父Activity
 *
 * 坐标系说明：
 * - 腾讯地图定位返回的是 GCJ-02 坐标系（火星坐标系）
 * - 天地图使用的是 WGS-84 坐标系（标准全球坐标系）
 * - 需要进行坐标转换才能正确显示位置
 */
class MapSelectFragment : Fragment() {

    private val client = OkHttpClient()
    private val gson = Gson()
    private var locationManager: LocationManager? = null

    private var nearbyPoiView: NearbyPoiView? = null
    private var poiAdapter: PoiAdapter? = null  // POI列表适配器，用于管理选中状态
    private var webView: WebView? = null
    private var currentLat: Double = 0.0
    private var currentLng: Double = 0.0
    private var isMapReady: Boolean = false

    // 腾讯定位 SDK
    private var tencentLocationManager: TencentLocationManager? = null

    // 搜索标题栏
    private var searchTitleBar: LinearLayout? = null
    private var btnBackSearch: ImageView? = null
    private var tvCurrentRegion: TextView? = null
    private var currentSearchKeyword: String = ""  // 保存搜索关键词，用于返回时重新搜索
    private var isInRegionSearch: Boolean = false  // 是否在进行地区二级搜索
    private var searchPath: MutableList<String> = mutableListOf()  // 搜索路径：省>市>POI

    // 当前选中的POI信息（用于保存到收货地址）
    private var selectedPoiTitle: String = ""
    private var selectedPoiAddress: String = ""
    private var selectedPoiLat: Double = 0.0
    private var selectedPoiLng: Double = 0.0
    private var selectedPoiPosition: Int = -1  // 当前选中的POI在列表中的位置

    // 当前用户信息缓存
    private var currentUserId: Long = 0L
    private var currentUserNickname: String = ""
    private var currentUserPhone: String = ""

    companion object {
        private const val TAG = "MapSelectFragment"
        private const val LOCATION_PERMISSION_REQUEST_CODE = 1001

        // GCJ-02 转换常量
        private const val PI = Math.PI
        private const val a = 6378245.0  // 椭球长半径
        private const val ee = 0.00669342162296594723  // 第一偏心率的平方

        /**
         * 计算纬度偏移量
         */
        private fun transformLat(x: Double, y: Double): Double {
            var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
            ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
            ret += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
            ret += (160.0 * sin(y / 12.0 * PI) + 320.0 * sin(y * PI / 30.0)) * 2.0 / 3.0
            return ret
        }

        /**
         * 计算经度偏移量
         */
        private fun transformLon(x: Double, y: Double): Double {
            var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
            ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
            ret += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
            ret += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0
            return ret
        }

        /**
         * 判断是否在中国境外
         */
        private fun outOfChina(lat: Double, lng: Double): Boolean {
            if (lng < 72.004 || lng > 137.8347) {
                return true
            }
            if (lat < 0.8293 || lat > 55.8271) {
                return true
            }
            return false
        }

        /**
         * GCJ-02 坐标系转换为 WGS-84 坐标系
         * 腾讯地图定位返回的是 GCJ-02 坐标
         * 天地图使用的是 WGS-84 坐标
         * 使用多次迭代提高转换精度
         * @param gcjLat GCJ-02 纬度
         * @param gcjLng GCJ-02 经度
         * @return Pair<纬度, 经度> WGS-84 坐标
         */
        private fun gcj02ToWgs84(gcjLat: Double, gcjLng: Double): Pair<Double, Double> {
            if (gcjLat == 0.0 || gcjLng == 0.0) {
                return Pair(gcjLat, gcjLng)
            }

            if (outOfChina(gcjLat, gcjLng)) {
                return Pair(gcjLat, gcjLng)
            }

            // 使用多次迭代提高转换精度
            var wgsLat = gcjLat
            var wgsLng = gcjLng

            for (i in 0 until 3) {
                val dLat = transformLat(wgsLng - 105.0, wgsLat - 35.0)
                val dLon = transformLon(wgsLng - 105.0, wgsLat - 35.0)

                val radLat = wgsLat / 180.0 * PI
                var magic = kotlin.math.sin(radLat)
                magic = 1 - ee * magic * magic
                val sqrtMagic = kotlin.math.sqrt(magic)

                val deltaLat = (dLat * 180.0) / ((a * (1 - ee)) / (magic * sqrtMagic) * PI)
                val deltaLng = (dLon * 180.0) / (a / sqrtMagic * kotlin.math.cos(radLat) * PI)

                wgsLat = gcjLat - deltaLat
                wgsLng = gcjLng - deltaLng
            }

            return Pair(wgsLat, wgsLng)
        }

        private fun abs(d: Double): Double = if (d < 0) -d else d
        private fun sqrt(d: Double): Double = kotlin.math.sqrt(d)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.fragment_map_select, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        nearbyPoiView = view.findViewById(R.id.nearby_poi_view)
        locationManager = requireContext().getSystemService(android.content.Context.LOCATION_SERVICE) as LocationManager

        // 初始化搜索标题栏
        searchTitleBar = view.findViewById(R.id.search_title_bar)
        btnBackSearch = view.findViewById(R.id.btn_back_search)
        tvCurrentRegion = view.findViewById(R.id.tv_current_region)

        // 返回按钮点击事件
        btnBackSearch?.setOnClickListener {
            backToPreviousSearch()
        }

        // 设置搜索框事件监听
        setupSearchListener()

        // 设置搜索和重置按钮事件
        setupSearchButtons()

        // 初始化WebView加载天地图+OpenLayers
        initWebView(view)

        // 初始化腾讯定位 SDK（仅用于 POI 搜索等功能，不启动定位监听）
        // 注意：腾讯地图定位返回的是 GCJ-02 坐标，天地图使用 WGS-84 坐标
        // 主定位使用系统 GPS 缓存（WGS-84 坐标，无需转换）
        initTencentLocationManager()

        // 加载当前用户信息
        loadCurrentUserInfo()

        // 优先使用系统 GPS 缓存位置定位
        loadNearbyPoisWithGPS()
    }

    /**
     * 设置搜索和重置按钮事件
     */
    private fun setupSearchButtons() {
        try {
            // 搜索按钮
            val btnSearch = requireActivity().findViewById<TextView>(R.id.btn_search)
            btnSearch?.setOnClickListener {
                val searchEditText = requireActivity().findViewById<EditText>(R.id.address_search)
                val keyword = searchEditText?.text?.toString()?.trim() ?: ""
                if (keyword.isNotBlank()) {
                    geocodeAddress(keyword)
                }
            }

            // 重置按钮
            val btnReset = requireActivity().findViewById<TextView>(R.id.btn_reset)
            btnReset?.setOnClickListener {
                resetSearch()
            }
        } catch (e: Exception) {
            Log.e(TAG, "设置搜索/重置按钮失败", e)
        }
    }

    /**
     * 重置搜索状态，显示用户当前位置
     */
    private fun resetSearch() {
        try {
            // 清空搜索框
            val searchEditText = requireActivity().findViewById<EditText>(R.id.address_search)
            searchEditText?.setText("")

            // 隐藏重置按钮
            val btnReset = requireActivity().findViewById<TextView>(R.id.btn_reset)
            btnReset?.visibility = View.GONE

            // 清空搜索路径
            searchPath.clear()

            // 隐藏搜索标题栏
            hideSearchTitleBar()
            isInRegionSearch = false

            // 重新加载当前位置的POI
            loadNearbyPoisWithGPS()
        } catch (e: Exception) {
            Log.e(TAG, "重置搜索失败", e)
        }
    }

    /**
     * 返回上一步搜索
     * 层级结构：
     * - 1层：省份列表（如辽宁省、广东省）- 调用 geocodeAddress
     * - 2层：城市列表（如大连市、广州市）- 调用 geocodeRegion(province) 并使用全国搜索
     * - 3层：POI列表（如大连海事大学航海学院）
     */
    private fun backToPreviousSearch() {
        Log.d(TAG, "backToPreviousSearch: 当前路径=$searchPath")

        if (searchPath.isEmpty()) {
            return
        }

        // 移除当前级别
        searchPath.removeLast()

        if (searchPath.isEmpty()) {
            // 没有层级了，隐藏标题栏，重新搜索显示省份列表
            searchTitleBar?.visibility = View.GONE
            isInRegionSearch = false

            if (currentSearchKeyword.isNotBlank()) {
                geocodeAddress(currentSearchKeyword)
            }
        } else {
            // 还有层级，隐藏标题栏，返回上一级搜索
            // 这样可以重新获取省份列表或城市列表
            searchTitleBar?.visibility = View.GONE
            isInRegionSearch = false

            if (currentSearchKeyword.isNotBlank()) {
                geocodeAddress(currentSearchKeyword)
            }
        }
    }

    /**
     * 显示搜索标题栏
     */
    private fun showSearchTitleBar(regionName: String) {
        Log.d(TAG, "showSearchTitleBar: 添加 regionName=$regionName, 当前路径=$searchPath")

        // 将当前选择的地区添加到路径中
        if (!searchPath.contains(regionName)) {
            searchPath.add(regionName)
        }
        // 显示完整路径
        val pathText = searchPath.joinToString(" > ")
        Log.d(TAG, "showSearchTitleBar: 更新后路径=$pathText")

        // 确保在主线程中更新UI
        requireActivity().runOnUiThread {
            tvCurrentRegion?.text = pathText
            searchTitleBar?.visibility = View.VISIBLE
            Log.d(TAG, "showSearchTitleBar: UI已更新，文本=$pathText")
        }
        Log.d(TAG, "搜索路径: $pathText")
    }

    /**
     * 更新标题栏显示
     */
    private fun updateSearchTitleBar() {
        val pathText = searchPath.joinToString(" > ")
        Log.d(TAG, "updateSearchTitleBar: 当前路径=$pathText")

        requireActivity().runOnUiThread {
            if (searchPath.isNotEmpty()) {
                tvCurrentRegion?.text = pathText
                searchTitleBar?.visibility = View.VISIBLE
                Log.d(TAG, "updateSearchTitleBar: UI已更新，文本=$pathText")
            } else {
                searchTitleBar?.visibility = View.GONE
            }
        }
    }

    /**
     * 隐藏搜索标题栏
     */
    private fun hideSearchTitleBar() {
        searchTitleBar?.visibility = View.GONE
    }

    /**
     * 设置搜索框事件监听
     */
    private fun setupSearchListener() {
        try {
            val searchEditText = requireActivity().findViewById<EditText>(R.id.address_search)
            val btnReset = requireActivity().findViewById<TextView>(R.id.btn_reset)

            searchEditText?.setOnEditorActionListener { v, actionId, _ ->
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                    val keyword = v.text?.toString()?.trim() ?: ""
                    if (keyword.isNotBlank()) {
                        geocodeAddress(keyword)
                    }
                    true
                } else {
                    false
                }
            }

            // 监听输入框内容变化，显示/隐藏重置按钮
            searchEditText?.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) {
                    val text = s?.toString()?.trim() ?: ""
                    btnReset?.visibility = if (text.isNotEmpty()) View.VISIBLE else View.GONE
                }
            })
        } catch (e: Exception) {
            Log.e(TAG, "设置搜索框监听失败", e)
        }
    }

    /**
     * 通用腾讯地图 API 请求方法（带自动 key 切换和重试）
     * 当 API 返回错误状态码时，自动切换到下一个 key 并重试
     * @param urlTemplate URL 模板，其中 {key} 会被替换为当前 key
     * @param maxRetries 最大重试次数（每次重试都会切换 key）
     * @param callback 请求成功后的回调（status=0 时调用）
     */
    private fun requestWithKeySwitch(
        urlTemplate: String,
        maxRetries: Int = MapConfig.TENCENT_MAP_KEYS.size,
        callback: (String) -> Unit
    ) {
        CoroutineScope(Dispatchers.IO).launch {
            var currentRetry = 0
            var lastError: String? = null

            while (currentRetry < maxRetries) {
                val currentKey = MapConfig.getCurrentTencentMapKey()
                val url = urlTemplate.replace("{key}", currentKey)

                try {
                    Log.d(TAG, "API 请求 (尝试 ${currentRetry + 1}/$maxRetries): ${url.substring(0, minOf(100, url.length))}...")

                    val req = Request.Builder().url(url).get().build()
                    val resp = client.newCall(req).execute()
                    val body = resp.body?.string() ?: ""

                    // 解析响应状态
                    Log.d(TAG, "API 响应原始内容: ${body.take(200)}")
                    val parsed = gson.fromJson(body, Map::class.java)
                    val status = parsed["status"] as? Number
                    val statusCode = status?.toInt() ?: -1
                    val message = parsed["message"] as? String ?: ""
                    val count = parsed["count"] as? Number ?: 0
                    val cluster = parsed["cluster"] as? List<*>

                    Log.d(TAG, "API 解析结果: status=$statusCode, message=$message, count=$count, cluster.size=${cluster?.size ?: 0}")

                    // 检查 API 状态
                    when {
                        statusCode == 0 -> {
                            // API 调用成功，调用回调处理结果（回调会检查 data 和 cluster）
                            callback(body)
                            return@launch
                        }
                        statusCode == 121 -> {
                            // 每日调用上限，切换 key
                            Log.w(TAG, "Key[$currentKey] 达到每日调用上限，切换到备用 key")
                            MapConfig.switchToNextKey()
                            currentRetry++
                            lastError = "QUOTA_EXCEEDED"
                            continue
                        }
                        statusCode == 190 -> {
                            // 无效的 key，切换 key
                            Log.w(TAG, "Key[$currentKey] 无效 (status=$statusCode: $message)，切换到备用 key")
                            MapConfig.switchToNextKey()
                            currentRetry++
                            lastError = "INVALID_KEY"
                            continue
                        }
                        statusCode == 301 -> {
                            // key 参数错误
                            Log.e(TAG, "Key[$currentKey] 参数错误 (status=301: $message)，切换到备用 key")
                            MapConfig.switchToNextKey()
                            currentRetry++
                            lastError = "INVALID_KEY_FORMAT"
                            continue
                        }
                        else -> {
                            // 其他错误，也尝试切换 key
                            Log.w(TAG, "Key[$currentKey] 返回错误 (status=$statusCode: $message)，切换到备用 key")
                            MapConfig.switchToNextKey()
                            currentRetry++
                            lastError = "API_ERROR_$statusCode"
                            continue
                        }
                    }

                } catch (e: Exception) {
                    Log.e(TAG, "API 请求失败 (尝试 ${currentRetry + 1}): ${e.message}")
                    lastError = e.message

                    // 如果是网络错误，也尝试切换 key
                    MapConfig.switchToNextKey()
                    currentRetry++
                }
            }

            // 所有 key 都尝试过了，仍然失败
            Log.e(TAG, "所有 key 都尝试过了，请求失败: $lastError")
            // 不显示错误提示，由调用方自行处理
        }
    }

    /**
     * 地理编码：将地址转换为经纬度（使用POI搜索API）
     */
    private fun geocodeAddress(keyword: String) {
        Log.d(TAG, "地理编码: keyword=$keyword")

        // 显示重置按钮
        requireActivity().runOnUiThread {
            try {
                val btnReset = requireActivity().findViewById<TextView>(R.id.btn_reset)
                btnReset?.visibility = View.VISIBLE
            } catch (e: Exception) {
                Log.e(TAG, "显示重置按钮失败", e)
            }
        }

        // 开始新搜索时清空路径并隐藏标题栏
        searchPath.clear()
        hideSearchTitleBar()
        isInRegionSearch = false
        currentSearchKeyword = keyword

        // 使用带 key 切换的请求方法
        val urlTemplate = "https://apis.map.qq.com/ws/place/v1/search?keyword={keyword}&page_size=20&boundary=region(全国)&key={key}"
        val urlWithKeyword = urlTemplate.replace("{keyword}", java.net.URLEncoder.encode(keyword, "UTF-8"))
        requestWithKeySwitch(
            urlTemplate = urlWithKeyword,
            maxRetries = MapConfig.TENCENT_MAP_KEYS.size
        ) { body ->
            Log.d(TAG, "POI搜索 response: ${body.take(300)}...")

            val parsed = gson.fromJson(body, Map::class.java)
            val status = parsed["status"] as? Number
            val data = parsed["data"] as? List<*>
            val count = parsed["count"] as? Number
            val cluster = parsed["cluster"] as? List<*>

            // 检查是否有具体的POI结果
            if (status?.toInt() == 0 && !data.isNullOrEmpty() && (count?.toInt() ?: 0) > 0) {
                Log.d(TAG, "搜索到 ${data.size} 个具体POI")
                val items = mutableListOf<Pair<String, String>>()

                for (poi in data) {
                    val m = poi as? Map<*, *> ?: continue
                    val title = m["title"] as? String ?: continue
                    val address = m["address"] as? String ?: ""
                    items.add(Pair(title, address))
                }

                // 更新底部POI列表
                requireActivity().runOnUiThread {
                    // 有具体POI结果时隐藏标题栏
                    hideSearchTitleBar()
                    isInRegionSearch = false

                    // 创建适配器并保存引用
                    poiAdapter = PoiAdapter(items, onClick = { title, address ->
                        // 点击POI项，处理选中逻辑
                        val poiData = data.find { (it as? Map<*, *>)?.get("title") == title }
                        if (poiData != null) {
                            val location = (poiData as? Map<*, *>)?.get("location") as? Map<*, *>
                            if (location != null) {
                                val lat = (location["lat"] as? Number)?.toDouble()
                                val lng = (location["lng"] as? Number)?.toDouble()
                                if (lat != null && lng != null) {
                                    // 计算点击位置
                                    val position = items.indexOfFirst { it.first == title }
                                    handlePoiClick(position, title, address, lat, lng, data)
                                }
                            }
                        }
                    })
                    nearbyPoiView?.setAdapter(poiAdapter)
                }
            }
            // 如果没有具体POI，但有cluster（地区列表），显示地区列表
            else if (!cluster.isNullOrEmpty()) {
                Log.d(TAG, "显示 ${cluster.size} 个可能的地区")
                val items = mutableListOf<Pair<String, String>>()

                for (item in cluster) {
                    val m = item as? Map<*, *> ?: continue
                    val title = m["title"] as? String ?: continue
                    val c = m["count"] as? Number ?: 0
                    items.add(Pair(title, "约${c.toInt()}个结果"))
                }

                // 更新底部POI列表
                requireActivity().runOnUiThread {
                    // cluster 列表是地区列表，不需要选中样式
                    nearbyPoiView?.setItems(items, { title, _ ->
                        // 保存搜索关键词
                        currentSearchKeyword = keyword
                        isInRegionSearch = true

                        // 显示标题栏
                        showSearchTitleBar(title)

                        // 点击地区列表项，进行二次搜索获取该地区的具体POI
                        geocodeRegion(keyword, title)
                    }, selectable = false)
                }
            } else {
                // 没有POI也没有cluster，显示未找到
                Log.w(TAG, "搜索未找到结果")
                requireActivity().runOnUiThread {
                    nearbyPoiView?.setItems(listOf(Pair("未找到该位置", "")), { _, _ -> })
                }
                handleSearchResult(null, null, null)
            }
        }
    }

    /**
     * 对地区名称进行二次搜索，获取该地区的具体POI
     */
    private fun geocodeRegion(keyword: String, regionName: String) {
        Log.d(TAG, "二次搜索: keyword=$keyword, region=$regionName, 当前路径=$searchPath")

        // 路径已在 geocodeAddress 的 showSearchTitleBar 中设置好
        // 这里只更新UI显示，确保标题栏正确
        val pathText = searchPath.joinToString(" > ")
        Log.d(TAG, "geocodeRegion: 路径=$pathText")
        requireActivity().runOnUiThread {
            tvCurrentRegion?.text = pathText
            searchTitleBar?.visibility = View.VISIBLE
        }

        // 使用带 key 切换的请求方法
        val urlTemplate = "https://apis.map.qq.com/ws/place/v1/search?keyword={keyword}&page_size=20&boundary=region($regionName)&key={key}"
        val urlWithKeyword = urlTemplate.replace("{keyword}", java.net.URLEncoder.encode(keyword, "UTF-8"))
        requestWithKeySwitch(
            urlTemplate = urlWithKeyword,
            maxRetries = MapConfig.TENCENT_MAP_KEYS.size
        ) { body ->
            Log.d(TAG, "地区POI搜索 response: ${body.take(200)}...")

            val parsed = gson.fromJson(body, Map::class.java)
            val status = parsed["status"] as? Number
            val data = parsed["data"] as? List<*>
            val count = parsed["count"] as? Number
            val cluster = parsed["cluster"] as? List<*>

            if (status?.toInt() == 0 && !data.isNullOrEmpty() && (count?.toInt() ?: 0) > 0) {
                Log.d(TAG, "在 $regionName 搜索到 ${data.size} 个POI")
                val items = mutableListOf<Pair<String, String>>()

                for (poi in data) {
                    val m = poi as? Map<*, *> ?: continue
                    val title = m["title"] as? String ?: continue
                    val address = m["address"] as? String ?: ""
                    items.add(Pair(title, address))
                }

                Log.d(TAG, "geocodeRegion: 准备更新POI列表，items数量=${items.size}")
                // 更新底部POI列表
                requireActivity().runOnUiThread {
                    Log.d(TAG, "geocodeRegion: 更新POI列表，items数量=${items.size}")
                    // 更新标题栏显示当前地区
                    updateSearchTitleBar()

                    // data 列表是最终POI列表，需要启用选中样式
                    poiAdapter = nearbyPoiView?.setItems(items, { title, address ->
                        Log.d(TAG, "点击POI: $title")
                        // 点击POI项，处理路径
                        // 如果当前路径最后一项是 POI（在同一列表中），则替换
                        // 如果当前路径最后一项是地区（不在当前 POI 列表中），则添加
                        if (searchPath.isNotEmpty()) {
                            val lastItem = searchPath.last()
                            // 检查最后一项是否在当前 POI 列表中
                            val isLastItemInCurrentList = items.any { it.first == lastItem }
                            if (isLastItemInCurrentList) {
                                // 当前级别已经是 POI，替换它
                                searchPath[searchPath.lastIndex] = title
                            } else {
                                // 当前级别是地区，添加新的 POI
                                searchPath.add(title)
                            }
                        } else {
                            searchPath.add(title)
                        }
                        updateSearchTitleBar()

                        // 飞到该位置
                        val poiData = data.find { (it as? Map<*, *>)?.get("title") == title }
                        if (poiData != null) {
                            val location = (poiData as? Map<*, *>)?.get("location") as? Map<*, *>
                            if (location != null) {
                                val lat = (location["lat"] as? Number)?.toDouble()
                                val lng = (location["lng"] as? Number)?.toDouble()
                                if (lat != null && lng != null) {
                                    // 计算点击位置
                                    val position = items.indexOfFirst { it.first == title }
                                    handlePoiClick(position, title, address, lat, lng, data)
                                }
                            }
                        }
                    }, selectable = true)
                    Log.d(TAG, "geocodeRegion: POI列表已更新")
                }
            }
            // 如果没有具体POI，但有cluster（地区列表），显示地区列表
            else if (!cluster.isNullOrEmpty()) {
                Log.d(TAG, "在 $regionName 未找到具体POI，显示 ${cluster.size} 个下级地区")
                val items = mutableListOf<Pair<String, String>>()

                for (item in cluster) {
                    val m = item as? Map<*, *> ?: continue
                    val title = m["title"] as? String ?: continue
                    val c = m["count"] as? Number ?: 0
                    items.add(Pair(title, "约${c.toInt()}个结果"))
                }

                // 更新底部POI列表
                requireActivity().runOnUiThread {
                    // cluster 列表是地区列表，不需要选中样式
                    nearbyPoiView?.setItems(items, { title, _ ->
                        // 点击下级地区，更新路径并继续搜索
                        if (searchPath.isEmpty() || searchPath.last() != title) {
                            searchPath.add(title)
                        }
                        updateSearchTitleBar()
                        geocodeRegion(keyword, title)
                    }, selectable = false)
                }
            } else {
                // 如果在指定地区没有找到，使用第一个POI的中心点
                if (!data.isNullOrEmpty()) {
                    val firstPoi = data[0] as? Map<*, *>
                    if (firstPoi != null) {
                        val location = firstPoi["location"] as? Map<*, *>
                        if (location != null) {
                            val lat = (location["lat"] as? Number)?.toDouble()
                            val lng = (location["lng"] as? Number)?.toDouble()
                            if (lat != null && lng != null) {
                                handleSearchResult(lat, lng, regionName)
                            }
                        }
                    }
                } else {
                    handleSearchResult(null, null, null)
                }
            }
        }
    }

    /**
     * 在地图上搜索位置（由WebView调用）
     */
    private fun searchLocationOnMap(keyword: String) {
        webView?.let { wv ->
            wv.post {
                val jsCode = "if (typeof searchFromAndroid === 'function') { searchFromAndroid('$keyword'); }"
                wv.evaluateJavascript(jsCode, null)
                Log.d(TAG, "JavaScript: 搜索位置 keyword=$keyword")
            }
        }
    }

    /**
     * 初始化WebView加载天地图+OpenLayers
     */
    @SuppressLint("SetJavaScriptEnabled")
    private fun initWebView(view: View) {
        webView = view.findViewById(R.id.map_webview)

        webView?.let { wv ->
            // 设置WebView客户端
            wv.webViewClient = WebViewClient()
            wv.webChromeClient = WebChromeClient()

            // 启用JavaScript
            val webSettings: WebSettings = wv.settings
            webSettings.javaScriptEnabled = true
            webSettings.domStorageEnabled = true
            webSettings.loadsImagesAutomatically = true
            webSettings.cacheMode = WebSettings.LOAD_NO_CACHE
            webSettings.allowFileAccess = true
            webSettings.allowContentAccess = true
            
            // 允许混合内容（加载HTTPS页面中的HTTP资源）
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
                webSettings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            }

            // 添加JavaScript接口，用于地图准备好后通知和POI选择
            wv.addJavascriptInterface(object : Any() {
                @android.webkit.JavascriptInterface
                fun onMapReady() {
                    Log.d(TAG, "JavaScript: 地图已准备好")
                    isMapReady = true
                    // 如果已有定位信息，更新地图（自动居中）
                    if (currentLat != 0.0 && currentLng != 0.0) {
                        updateMapLocation(currentLat, currentLng, true)
                    }
                }

                @android.webkit.JavascriptInterface
                fun onPoiSelected(name: String, address: String, lat: Double, lng: Double) {
                    Log.d(TAG, "JavaScript: 选择POI name=$name, lat=$lat, lng=$lng")
                    // 返回结果给父Activity
                    val data = Intent().apply {
                        putExtra("address_text", name)
                        putExtra("address_detail", address)
                        putExtra("latitude", lat)
                        putExtra("longitude", lng)
                    }
                    requireActivity().setResult(Activity.RESULT_OK, data)
                    requireActivity().finish()
                }

                @android.webkit.JavascriptInterface
                fun onSearchCompleted(lat: Double?, lng: Double?) {
                    Log.d(TAG, "JavaScript: 搜索完成 lat=$lat, lng=$lng")
                    if (lat != null && lng != null) {
                        // 搜索成功，获取附近POI
                        currentLat = lat
                        currentLng = lng
                        fetchPoiNearby(lat, lng)
                    } else {
                        // 搜索失败
                        Log.w(TAG, "搜索地址未找到")
                    }
                }

                @android.webkit.JavascriptInterface
                fun isSearchBoxEmpty(): Boolean {
                    return try {
                        val searchEditText = requireActivity().findViewById<android.widget.EditText>(R.id.address_search)
                        val text = searchEditText?.text?.toString()?.trim() ?: ""
                        text.isEmpty()
                    } catch (e: Exception) {
                        true
                    }
                }
            }, "AndroidMapReady")

            // 添加POI选择的JS接口
            wv.addJavascriptInterface(object : Any() {
                @android.webkit.JavascriptInterface
                fun onPoiSelected(name: String, address: String, lat: Double, lng: Double) {
                    Log.d(TAG, "JavaScript: 选择POI name=$name, lat=$lat, lng=$lng")
                    // 返回结果给父Activity
                    val data = Intent().apply {
                        putExtra("address_text", name)
                        putExtra("address_detail", address)
                        putExtra("latitude", lat)
                        putExtra("longitude", lng)
                    }
                    requireActivity().setResult(Activity.RESULT_OK, data)
                    requireActivity().finish()
                }
            }, "OnPoiSelected")

            // 加载本地HTML（天地图+OpenLayers）
            wv.loadUrl("file:///android_asset/map.html")

            Log.d(TAG, "WebView开始加载天地图+OpenLayers")
        }
    }

    /**
     * 通过JavaScript更新地图上的位置
     * @param lat 纬度
     * @param lng 经度
     * @param autoCenter 是否自动跳转到该位置（初始化定位时传true，用户滑动后更新传false）
     */
    private fun updateMapLocation(lat: Double, lng: Double, autoCenter: Boolean = false) {
        webView?.let { wv ->
            wv.post {
                // 调用JavaScript函数更新位置
                val jsCode = "if (typeof updateLocation === 'function') { updateLocation($lat, $lng, $autoCenter); }"
                wv.evaluateJavascript(jsCode, null)
                Log.d(TAG, "JavaScript: 更新位置 lat=$lat, lng=$lng, autoCenter=$autoCenter")
            }
        }
    }

    /**
     * 初始化腾讯定位 SDK（仅用于 POI 搜索等功能，不启动定位监听）
     * 注意：腾讯地图定位返回的是 GCJ-02 坐标，天地图使用 WGS-84 坐标
     * 主定位使用系统 GPS 缓存（WGS-84 坐标，无需转换）
     */
    private fun initTencentLocationManager() {
        try {
            tencentLocationManager = TencentLocationManager(requireContext())
            // 设置用户同意隐私政策（v7.4.6+ 必须调用）
            TencentLocationManager.setUserAgreePrivacy(true)
            Log.d(TAG, "腾讯定位 SDK 已初始化（仅用于 POI 搜索等）")
        } catch (e: Exception) {
            Log.e(TAG, "初始化腾讯定位 SDK 失败", e)
        }
    }

    /**
     * 初始化腾讯定位 SDK（已废弃，请使用系统 GPS 缓存）
     * @deprecated 使用系统 GPS 缓存可获得更准确的 WGS-84 坐标
     */
    @Deprecated("使用系统 GPS 缓存替代", ReplaceWith("loadNearbyPoisWithGPS()"))
    @SuppressLint("MissingPermission")
    private fun initTencentLocation() {
        try {
            tencentLocationManager = TencentLocationManager(requireContext())

            // 设置用户同意隐私政策（v7.4.6+ 必须调用）
            TencentLocationManager.setUserAgreePrivacy(true)

            // 创建定位请求
            val request = TencentLocationRequest.create()
            request.setInterval(5000)  // 5秒更新一次

            // 开始定位
            tencentLocationManager?.requestLocationUpdates(request, object : TencentLocationListener {
                override fun onLocationChanged(location: TencentLocation?, error: Int, reason: String?) {
                    if (error == 0 && location != null) {
                        Log.d(TAG, "============== 定位对比 ==============")
                        Log.d(TAG, "【腾讯定位】GCJ-02: lat=${location.latitude}, lng=${location.longitude}, accuracy=${location.accuracy}m")

                        // 获取系统GPS缓存位置用于对比
                        val gpsLocation = getLastKnownLocationForCompare()
                        if (gpsLocation != null) {
                            Log.d(TAG, "【系统GPS】WGS-84: lat=${gpsLocation.latitude}, lng=${gpsLocation.longitude}, accuracy=${gpsLocation.accuracy}m, time=${formatLocationTime(gpsLocation.time)}")

                            // 计算两个位置之间的距离
                            val distance = calculateDistance(location.latitude, location.longitude, gpsLocation.latitude, gpsLocation.longitude)
                            Log.d(TAG, "【距离差】腾讯定位与GPS缓存位置相差: ${distance.toInt()}米")
                        }

                        // 腾讯定位返回的是 GCJ-02 坐标，需要转换为 WGS-84 坐标供天地图使用
                        val (wgsLat, wgsLng) = gcj02ToWgs84(location.latitude, location.longitude)
                        Log.d(TAG, "【转换结果】GCJ-02 -> WGS-84: lat=$wgsLat, lng=$wgsLng")
                        Log.d(TAG, "=======================================")

                        currentLat = wgsLat
                        currentLng = wgsLng

                        // 只更新标记，不自动居中（第一次进入时已在 onMapReady 中自动居中）
                        if (isMapReady) {
                            updateMapLocation(wgsLat, wgsLng, false)
                        }
                    } else {
                        Log.w(TAG, "腾讯定位失败: error=$error, reason=$reason")
                    }
                }

                override fun onStatusUpdate(p0: String?, p1: Int, p2: String?) {
                    // 状态更新
                }
            }, Looper.myLooper())

            Log.d(TAG, "腾讯定位 SDK 已启动")
        } catch (e: Exception) {
            Log.e(TAG, "初始化腾讯定位 SDK 失败", e)
        }
    }

    /**
     * 使用系统GPS缓存位置定位（优先使用）
     * 系统 GPS 缓存返回的是 WGS-84 坐标，与天地图瓦片坐标系一致，无需转换
     */
    private fun loadNearbyPoisWithGPS() {
        Log.d(TAG, "loadNearbyPoisWithGPS: 开始获取系统GPS缓存位置")

        if (!hasLocationPermission()) {
            Log.w(TAG, "loadNearbyPoisWithGPS: 缺少定位权限，申请权限")
            requestLocationPermission()
            return
        }

        val cachedLocation = getLastKnownLocation()
        if (cachedLocation != null) {
            Log.d(TAG, "============== 系统GPS定位 ==============")
            Log.d(TAG, "【系统GPS】WGS-84: lat=${cachedLocation.latitude}, lng=${cachedLocation.longitude}, accuracy=${cachedLocation.accuracy}m, time=${formatLocationTime(cachedLocation.time)}")
            Log.d(TAG, "=======================================")

            // 系统GPS缓存返回的是WGS-84坐标，天地图也使用WGS-84，无需转换
            currentLat = cachedLocation.latitude
            currentLng = cachedLocation.longitude

            // 自动居中到当前位置
            if (isMapReady) {
                updateMapLocation(cachedLocation.latitude, cachedLocation.longitude, true)
            }

            // 获取附近POI（使用腾讯地图POI搜索，需要传入GCJ-02坐标）
            fetchPoiNearby(cachedLocation.latitude, cachedLocation.longitude)
        } else {
            Log.w(TAG, "loadNearbyPoisWithGPS: 无GPS缓存位置")
            showEmptyState("无法获取位置信息，请开启GPS定位")
        }
    }

    private fun requestLocationPermission() {
        requestPermissions(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ),
            LOCATION_PERMISSION_REQUEST_CODE
        )
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == LOCATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "onRequestPermissionsResult: 权限已获取")
                UnifiedToast.showCenter(requireContext(), "权限已获取", ColorTheme.DARK_TRANSPARENT)
                loadNearbyPoisWithGPS()
            } else {
                Log.w(TAG, "onRequestPermissionsResult: 权限被拒绝")
                UnifiedToast.showCenter(requireContext(), "定位权限被拒绝", ColorTheme.DARK_TRANSPARENT)
                showEmptyState("定位权限被拒绝")
            }
        }
    }

    private fun hasLocationPermission(): Boolean {
        return ActivityCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
        ActivityCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun isGPSEnabled(): Boolean {
        return locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true ||
               locationManager?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true
    }

    private fun getLastKnownLocation(): Location? {
        try {
            if (locationManager?.hasProvider(LocationManager.GPS_PROVIDER) == true) {
                @Suppress("MissingPermission")
                val gpsLocation = locationManager?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                if (gpsLocation != null) {
                    Log.d(TAG, "getLastKnownLocation: 使用GPS缓存 lat=${gpsLocation.latitude}, lng=${gpsLocation.longitude}")
                    return gpsLocation
                }
            }

            if (locationManager?.hasProvider(LocationManager.NETWORK_PROVIDER) == true) {
                @Suppress("MissingPermission")
                val networkLocation = locationManager?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                if (networkLocation != null) {
                    Log.d(TAG, "getLastKnownLocation: 使用网络缓存 lat=${networkLocation.latitude}, lng=${networkLocation.longitude}")
                    return networkLocation
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "getLastKnownLocation: 获取失败", e)
        }
        return null
    }

    /**
     * 获取GPS缓存位置用于对比（不直接返回，仅用于日志输出）
     */
    private fun getLastKnownLocationForCompare(): Location? {
        try {
            if (locationManager?.hasProvider(LocationManager.GPS_PROVIDER) == true) {
                @Suppress("MissingPermission")
                val gpsLocation = locationManager?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                if (gpsLocation != null) {
                    return gpsLocation
                }
            }

            if (locationManager?.hasProvider(LocationManager.NETWORK_PROVIDER) == true) {
                @Suppress("MissingPermission")
                val networkLocation = locationManager?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                if (networkLocation != null) {
                    return networkLocation
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "getLastKnownLocationForCompare: 获取失败", e)
        }
        return null
    }

    /**
     * 格式化位置时间
     */
    private fun formatLocationTime(time: Long): String {
        val sdf = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
        return sdf.format(java.util.Date(time))
    }

    /**
     * 计算两个经纬度坐标之间的距离（米）
     */
    private fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lon1, lat2, lon2, results)
        return results[0]
    }

    private fun showEmptyState(message: String) {
        CoroutineScope(Dispatchers.Main).launch {
            nearbyPoiView?.setItems(emptyList(), { _, _ -> })
        }
        UnifiedToast.showCenter(requireContext(), message, ColorTheme.DARK_TRANSPARENT)
    }

    /**
     * 获取附近POI列表（使用腾讯地图POI搜索API）
     */
    private fun fetchPoiNearby(lat: Double, lng: Double) {
        Log.d(TAG, "fetchPoiNearby: lat=$lat, lng=$lng")

        // 使用带 key 切换的请求方法
        requestWithKeySwitch(
            urlTemplate = "https://apis.map.qq.com/ws/place/v1/search?boundary=nearby($lat,$lng,2000)&key={key}&page_size=20",
            maxRetries = MapConfig.TENCENT_MAP_KEYS.size
        ) { body ->
            Log.d(TAG, "fetchPoiNearby API response: ${body.take(200)}...")
            val parsed = gson.fromJson(body, Map::class.java)

            val items = mutableListOf<Pair<String, String>>()

            // 腾讯地图POI搜索API返回的数据在 "data" 字段，不在 "pois" 字段
            val data = parsed["data"] as? List<*>
            if (data != null && data.isNotEmpty()) {
                for (it in data) {
                    val m = it as? Map<*, *> ?: continue
                    val title = m["title"] as? String ?: ""
                    val address = m["address"] as? String ?: ""
                    if (title.isNotBlank()) {
                        items.add(Pair(title, address))
                    }
                }
                Log.d(TAG, "POI搜索获取到 ${items.size} 个结果")

                // 更新底部POI列表
                requireActivity().runOnUiThread {
                    // 创建适配器并保存引用
                    poiAdapter = PoiAdapter(items, onClick = { title, address ->
                        // 保存当前POI信息
                        selectedPoiTitle = title
                        selectedPoiAddress = address
                        selectedPoiLat = lat
                        selectedPoiLng = lng

                        // 在地图上添加POI标记
                        addPoiMarkerToMap(lat, lng, title)

                        // 计算点击位置并处理选中逻辑
                        val position = items.indexOfFirst { it.first == title }
                        handlePoiClick(position, title, address, lat, lng, data)
                    })
                    nearbyPoiView?.setAdapter(poiAdapter)
                }
            } else {
                Log.d(TAG, "POI搜索无结果，使用逆地理编码获取地标信息")
                // 如果POI搜索没有结果，使用逆地理编码获取地标信息
                // 在协程中调用 suspend 函数
                CoroutineScope(Dispatchers.IO).launch {
                    val landmarkItems = fetchLandmarksFromReverseGeocode(lat, lng)
                    items.addAll(landmarkItems)

                    Log.d(TAG, "fetchPoiNearby: 获取到 ${items.size} 个POI")

                    requireActivity().runOnUiThread {
                        // 创建适配器并保存引用
                        poiAdapter = PoiAdapter(items, onClick = { title, address ->
                            // 保存当前POI信息
                            selectedPoiTitle = title
                            selectedPoiAddress = address
                            selectedPoiLat = lat
                            selectedPoiLng = lng

                            // 在地图上添加POI标记
                            addPoiMarkerToMap(lat, lng, title)

                            // 计算点击位置并处理选中逻辑
                            val position = items.indexOfFirst { it.first == title }
                            handlePoiClick(position, title, address, lat, lng, data)
                        })
                        nearbyPoiView?.setAdapter(poiAdapter)
                    }
                }
                return@requestWithKeySwitch  // 提前返回，让协程处理后续逻辑
            }
        }
    }

    /**
     * 使用逆地理编码获取附近地标信息（带 key 切换）
     */
    private suspend fun fetchLandmarksFromReverseGeocode(lat: Double, lng: Double): List<Pair<String, String>> {
        val items = mutableListOf<Pair<String, String>>()

        // 使用带 key 切换的请求
        val body = requestWithKeySwitchSuspend(
            urlTemplate = "https://apis.map.qq.com/ws/geocoder/v1/?location=$lat,$lng&key={key}&output=json"
        ) ?: return items

        try {
            Log.d(TAG, "逆地理编码 response: $body")

            val parsed = gson.fromJson(body, Map::class.java)
            val result = parsed["result"] as? Map<*, *>
            val addressRef = result?.get("address_reference") as? Map<*, *>

            // 获取 landmark_l2（重要地标）
            val landmarkL2 = addressRef?.get("landmark_l2") as? Map<*, *>
            if (landmarkL2 != null) {
                val title = landmarkL2["title"] as? String ?: ""
                val location = landmarkL2["location"] as? Map<*, *>
                if (title.isNotBlank() && location != null) {
                    val poiLat = (location["lat"] as? Number)?.toDouble() ?: lat
                    val poiLng = (location["lng"] as? Number)?.toDouble() ?: lng
                    items.add(Pair(title, "$poiLat,$poiLng"))
                }
            }

            // 获取 landmark_l1（大地标）
            val landmarkL1 = addressRef?.get("landmark_l1") as? Map<*, *>
            if (landmarkL1 != null) {
                val title = landmarkL1["title"] as? String ?: ""
                if (title.isNotBlank()) {
                    val existingTitle = items.find { it.first == title }
                    if (existingTitle == null) {
                        items.add(Pair(title, "$lat,$lng"))
                    }
                }
            }

            // 获取 town（镇/街道）
            val town = addressRef?.get("town") as? Map<*, *>
            if (town != null) {
                val title = town["title"] as? String ?: ""
                if (title.isNotBlank()) {
                    val existingTitle = items.find { it.first == title }
                    if (existingTitle == null) {
                        items.add(Pair(title, "$lat,$lng"))
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "fetchLandmarksFromReverseGeocode failed", e)
        }
        return items
    }

    /**
     * 同步版本的 key 切换请求（供 suspend 函数使用）
     */
    private suspend fun requestWithKeySwitchSuspend(
        urlTemplate: String,
        maxRetries: Int = MapConfig.TENCENT_MAP_KEYS.size
    ): String? {
        var currentRetry = 0

        while (currentRetry < maxRetries) {
            val currentKey = MapConfig.getCurrentTencentMapKey()
            val url = urlTemplate.replace("{key}", currentKey)

            try {
                Log.d(TAG, "逆地理编码请求 (尝试 ${currentRetry + 1}/$maxRetries)")

                val req = Request.Builder().url(url).get().build()
                val resp = client.newCall(req).execute()
                val body = resp.body?.string() ?: ""

                // 检查是否达到每日调用上限
                val parsed = gson.fromJson(body, Map::class.java)
                val status = parsed["status"] as? Number

                if (MapConfig.isQuotaExceeded(status?.toInt() ?: -1)) {
                    Log.w(TAG, "Key[$currentKey] 达到每日调用上限，切换到备用 key")
                    MapConfig.switchToNextKey()
                    currentRetry++
                    continue
                }

                return body

            } catch (e: Exception) {
                Log.e(TAG, "逆地理编码请求失败 (尝试 ${currentRetry + 1}): ${e.message}")
                MapConfig.switchToNextKey()
                currentRetry++
            }
        }

        Log.e(TAG, "所有 key 都尝试过了，逆地理编码失败")
        return null
    }

    /**
     * 在地图上添加POI标记
     */
    private fun addPoiMarkerToMap(lat: Double, lng: Double, title: String) {
        webView?.let { wv ->
            wv.post {
                val jsCode = "if (typeof addPoiMarker === 'function') { addPoiMarker($lat, $lng, '$title'); }"
                wv.evaluateJavascript(jsCode, null)
                Log.d(TAG, "JavaScript: 添加POI标记 $title")
            }
        }
    }

    /**
     * 处理搜索结果，更新地图
     */
    private fun handleSearchResult(lat: Double?, lng: Double?, title: String?) {
        if (lat == null || lng == null) {
            webView?.let { wv ->
                wv.post {
                    val jsCode = "if (typeof onSearchResult === 'function') { onSearchResult(null, null, '${title ?: ""}'); }"
                    wv.evaluateJavascript(jsCode, null)
                    Log.d(TAG, "JavaScript: 处理搜索结果 lat=null, lng=null, title=$title")
                }
            }
            return
        }

        Log.d(TAG, "=== handleSearchResult ===")
        Log.d(TAG, "原始坐标（腾讯API返回，GCJ-02）: lat=$lat, lng=$lng")

        // 腾讯地图POI搜索返回的是GCJ-02坐标，需要转换为WGS-84供天地图使用
        val (wgsLat, wgsLng) = gcj02ToWgs84(lat, lng)
        Log.d(TAG, "转换后坐标（WGS-84，供天地图使用）: lat=$wgsLat, lng=$wgsLng")

        val latDiff = lat - wgsLat
        val lngDiff = lng - wgsLng
        val distanceDiff = calculateDistance(lat, lng, wgsLat, wgsLng)
        Log.d(TAG, "坐标偏移量: latDiff=${"%.6f".format(latDiff)}, lngDiff=${"%.6f".format(lngDiff)}, 距离差=${distanceDiff.toInt()}米")

        webView?.let { wv ->
            wv.post {
                val jsCode = "if (typeof onSearchResult === 'function') { onSearchResult($wgsLat, $wgsLng, '${title ?: ""}'); }"
                wv.evaluateJavascript(jsCode, null)
                Log.d(TAG, "JavaScript: 调用onSearchResult lat=$wgsLat, lng=$wgsLng")
            }
        }
    }

    /**
     * 处理POI列表项点击
     * 第一次点击：标记选中并定位到该位置
     * 再次点击已选中的POI：返回地址信息
     * @param position POI在列表中的位置
     * @param title POI名称
     * @param address POI地址
     * @param lat 纬度
     * @param lng 经度
     * @param data POI原始数据（用于获取详细信息）
     */
    private fun handlePoiClick(position: Int, title: String, address: String, lat: Double, lng: Double, data: List<*>?) {
        // 保存当前POI信息
        selectedPoiTitle = title
        selectedPoiAddress = address
        selectedPoiLat = lat
        selectedPoiLng = lng

        // 如果点击的是已选中的POI，返回地址信息
        if (position == selectedPoiPosition) {
            Log.d(TAG, "再次点击已选中的POI，返回地址信息: $title, $address")
            returnSelectedAddress(title, address, lat, lng)
            return
        }

        // 否则，标记为选中并定位到该位置
        selectedPoiPosition = position
        poiAdapter?.setSelectedPosition(position)

        // 飞到该位置并添加标记
        handleSearchResult(lat, lng, "$title($address)")
        Log.d(TAG, "点击POI（选中状态）: position=$position, title=$title")
    }

    /**
     * 返回选中的地址信息给父Activity
     */
    private fun returnSelectedAddress(title: String, address: String, lat: Double, lng: Double) {
        val data = Intent().apply {
            putExtra("address_text", title)
            putExtra("address_detail", address)
            putExtra("latitude", lat)
            putExtra("longitude", lng)
        }
        requireActivity().setResult(Activity.RESULT_OK, data)
        requireActivity().finish()
    }

    /**
     * 使用腾讯地图官方API进行坐标转换（异步）
     * @param lat 纬度
     * @param lng 经度
     * @param inputType 输入坐标类型：1=GPS(WGS-84), 2=sogou, 3=baidu, 4=mapbar
     * @param callback 转换完成后的回调
     */
    private fun convertCoordWithTencentAPI(lat: Double, lng: Double, inputType: Int, callback: (Double?, Double?) -> Unit) {
        // 使用带 key 切换的请求方法
        requestWithKeySwitch(
            urlTemplate = "https://apis.map.qq.com/ws/coord/v1/translate?locations=$lat,$lng&type=$inputType&key={key}",
            maxRetries = MapConfig.TENCENT_MAP_KEYS.size
        ) { body ->
            Log.d(TAG, "坐标转换API response: $body")

            val parsed = gson.fromJson(body, Map::class.java)
            val status = parsed["status"] as? Number
            val locations = parsed["locations"] as? List<*>

            if (status?.toInt() == 0 && !locations.isNullOrEmpty()) {
                val location = locations[0] as? Map<*, *>
                val resultLat = (location?.get("lat") as? Number)?.toDouble()
                val resultLng = (location?.get("lng") as? Number)?.toDouble()
                callback(resultLat, resultLng)
            } else {
                callback(null, null)
            }
        }
    }

    /**
     * 使用逆地理编码获取POI的精确坐标
     */
    private fun fetchPoiDetailWithGeocoder(title: String, address: String, defaultLat: Double, defaultLng: Double) {
        // 使用带 key 切换的请求方法
        val urlTemplate = "https://apis.map.qq.com/ws/place/v1/search?keyword={keyword}&boundary=region(北京)&key={key}&page_size=1"
        val urlWithKeyword = urlTemplate.replace("{keyword}", java.net.URLEncoder.encode(title, "UTF-8"))
        requestWithKeySwitch(
            urlTemplate = urlWithKeyword,
            maxRetries = MapConfig.TENCENT_MAP_KEYS.size
        ) { body ->
            val parsed = gson.fromJson(body, Map::class.java)
            val pois = parsed["pois"] as? List<*>

            var lat = defaultLat
            var lng = defaultLng

            if (pois != null && pois.isNotEmpty()) {
                val first = pois[0] as? Map<*, *> ?: return@requestWithKeySwitch
                val location = first["location"] as? Map<*, *>
                if (location != null) {
                    lat = (location["lat"] as? Number)?.toDouble() ?: defaultLat
                    lng = (location["lng"] as? Number)?.toDouble() ?: defaultLng
                }
            }

            val data = Intent().apply {
                putExtra("address_text", title)
                putExtra("address_detail", address)
                putExtra("latitude", lat)
                putExtra("longitude", lng)
            }
            requireActivity().setResult(Activity.RESULT_OK, data)
            requireActivity().finish()
        }
    }

    /**
     * 加载当前用户信息
     */
    private fun loadCurrentUserInfo() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                val token = prefs.getString("user_token", "") ?: ""
                if (token.isNotEmpty()) {
                    currentUserId = JwtUtils.getUserIdFromToken(token) ?: 0L
                    Log.d(TAG, "loadCurrentUserInfo: userId=$currentUserId")

                    if (currentUserId > 0) {
                        val api = ApiClient.createService(UserApiService::class.java)
                        val response = api.getUserProfile()
                        if (response.isSuccessful && response.body()?.code == 200) {
                            val userProfile = response.body()?.data
                            currentUserNickname = userProfile?.nickname ?: userProfile?.username ?: ""
                            Log.d(TAG, "loadCurrentUserInfo: nickname=$currentUserNickname")
                        }
                    }
                }

                // 如果用户已登录，也获取手机号（从SharedPreferences获取）
                if (currentUserId > 0) {
                    val phone = prefs.getString("user_phone", "") ?: ""
                    if (phone.isNotEmpty()) {
                        currentUserPhone = phone
                        Log.d(TAG, "loadCurrentUserInfo: phone=$currentUserPhone")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "loadCurrentUserInfo failed", e)
            }
        }
    }

    /**
     * 解析地址字符串，拆分出省、市、区和详细地址
     * @param fullAddress 完整的地址字符串
     * @return Triple<省, 市, 详细地址>
     */
    private fun parseAddress(fullAddress: String): Triple<String?, String?, String> {
        if (fullAddress.isBlank()) {
            return Triple(null, null, fullAddress)
        }

        try {
            // 中国省市区的常见后缀
            val provinceSuffixes = listOf("省", "自治区", "市")
            val citySuffixes = listOf("市", "地区", "盟", "州")
            val districtSuffixes = listOf("区", "县", "旗")

            var remaining = fullAddress
            var province: String? = null
            var city: String? = null
            var district: String? = null

            // 尝试提取省份
            for (suffix in provinceSuffixes) {
                val idx = remaining.indexOf(suffix)
                if (idx > 0) {
                    province = remaining.substring(0, idx + suffix.length)
                    remaining = remaining.substring(idx + suffix.length)
                    break
                }
            }

            // 如果没有找到省份，尝试直接匹配直辖市
            if (province == null) {
                val directCities = listOf("北京市", "天津市", "上海市", "重庆市")
                for (dc in directCities) {
                    if (remaining.startsWith(dc)) {
                        province = dc
                        remaining = remaining.substring(dc.length)
                        break
                    }
                }
            }

            // 尝试提取城市
            for (suffix in citySuffixes) {
                val idx = remaining.indexOf(suffix)
                if (idx > 0) {
                    city = remaining.substring(0, idx + suffix.length)
                    remaining = remaining.substring(idx + suffix.length)
                    break
                }
            }

            // 如果没有找到城市，尝试直接匹配特别行政区
            if (city == null) {
                val sarList = listOf("香港特别行政区", "澳门特别行政区")
                for (sar in sarList) {
                    if (remaining.startsWith(sar)) {
                        city = sar
                        if (province == null) province = city
                        remaining = remaining.substring(sar.length)
                        break
                    }
                }
            }

            // 尝试提取区县
            for (suffix in districtSuffixes) {
                val idx = remaining.indexOf(suffix)
                if (idx > 0) {
                    district = remaining.substring(0, idx + suffix.length)
                    remaining = remaining.substring(idx + suffix.length)
                    break
                }
            }

            // 清理remaining作为详细地址
            val detailAddress = remaining.trim()

            // 如果解析失败，返回原始地址
            if (province == null && city == null && detailAddress.isEmpty()) {
                return Triple(null, null, fullAddress)
            }

            return Triple(province, city, detailAddress)
        } catch (e: Exception) {
            Log.e(TAG, "parseAddress failed", e)
            return Triple(null, null, fullAddress)
        }
    }

    /**
     * 弹出保存收货地址确认对话框（带输入框）
     * 已禁用，改用新建地址页面 AddAddressActivity
     */
    /*
    private fun showSaveAddressDialog(title: String, address: String) {
        if (currentUserId == 0L) {
            UnifiedToast.showCenter(requireContext(), "请先登录后再保存收货地址", ColorTheme.DARK_TRANSPARENT)
            return
        }

        val parsedAddress = parseAddress(address)
        val province = parsedAddress.first
        val city = parsedAddress.second
        val district = parsedAddress.third

        // 预填的值
        val prefillRecipient = ""  // 收货人姓名留空，由用户自己填写
        val prefillPhone = currentUserPhone
        val prefillAddress = buildString {
            province?.let { append(it) }
            city?.let { append(it) }
            if (district.isNotEmpty()) {
                append(district)
            }
        }

        // 保存选中的POI信息
        selectedPoiTitle = title
        selectedPoiAddress = prefillAddress
        selectedPoiLat = currentLat
        selectedPoiLng = currentLng

        // 使用自定义布局
        val dialogView = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_save_address, null)

        val recipientInput = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.dialog_recipient)
        val phoneInput = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.dialog_phone)
        val addressInput = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.dialog_address)
        val regionText = dialogView.findViewById<TextView>(R.id.dialog_region)

        // 预填数据
        recipientInput.setText(prefillRecipient)
        phoneInput.setText(prefillPhone)
        addressInput.setText(prefillAddress)

        // 显示省市区信息
        val regionInfo = buildString {
            province?.let { append(it) }
            city?.let { append(it) }
        }.ifEmpty { "未能识别省市区信息" }
        regionText.text = "省市区：$regionInfo"

        // 显示地标信息
        val poiTitleText = dialogView.findViewById<TextView>(R.id.dialog_poi_title)
        if (title.isNotEmpty()) {
            poiTitleText.text = "地标：$title"
            poiTitleText.visibility = View.VISIBLE
        } else {
            poiTitleText.visibility = View.GONE
        }

        // 使用 BottomSheetDialog 实现圆角底部弹窗
        val bottomSheetDialog = BottomSheetDialog(requireContext())
        bottomSheetDialog.setContentView(dialogView)

        // 设置保存按钮
        dialogView.findViewById<View>(R.id.btn_save)?.let { saveBtn ->
            val defaultCheckbox = dialogView.findViewById<android.widget.CheckBox>(R.id.cb_default)

            saveBtn.setOnClickListener {
                val recipient = recipientInput.text?.toString()?.trim() ?: ""
                val phone = phoneInput.text?.toString()?.trim() ?: ""
                val addressDetail = addressInput.text?.toString()?.trim() ?: ""
                val isDefault = defaultCheckbox.isChecked

                // 验证输入
                if (recipient.isEmpty()) {
                    showSuccessToast("请输入收货人姓名")
                    return@setOnClickListener
                }
                if (phone.isEmpty()) {
                    showSuccessToast("请输入联系电话")
                    return@setOnClickListener
                }
                if (addressDetail.isEmpty()) {
                    showSuccessToast("请输入详细地址")
                    return@setOnClickListener
                }

                bottomSheetDialog.dismiss()
                saveAddressToDatabase(
                    recipient = recipient,
                    phone = phone,
                    province = province,
                    city = city,
                    district = null,
                    address = addressDetail,
                    isDefault = isDefault
                )
            }
        }

        // 设置取消按钮
        dialogView.findViewById<View>(R.id.btn_cancel)?.let { cancelBtn ->
            cancelBtn.setOnClickListener {
                bottomSheetDialog.dismiss()
            }
        }

        bottomSheetDialog.show()
    }
    */

    /**
     * 保存地址到数据库（已禁用，改用新建地址页面 AddAddressActivity）
     */
    /*
    private fun saveAddressToDatabase(
        recipient: String,
        phone: String,
        province: String?,
        city: String?,
        district: String?,
        address: String,
        isDefault: Boolean
    ) {
        if (currentUserId == 0L) {
            UnifiedToast.showCenter(requireContext(), "请先登录", ColorTheme.DARK_TRANSPARENT)
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val request = AddressRequest(
                    recipient = recipient,
                    phone = phone,
                    province = province,
                    city = city,
                    district = district,
                    address = address,
                    postalCode = null,
                    isDefault = isDefault
                )

                val api = ApiClient.createService(UserApiService::class.java)
                val response = api.addAddress(request)

                withContext(Dispatchers.Main) {
                    if (response.isSuccessful && response.body()?.code == 200) {
                        Log.d(TAG, "saveAddressToDatabase: 成功")
                    } else {
                        val errorMsg = response.body()?.message ?: "保存失败"
                        UnifiedToast.showCenter(requireContext(), errorMsg, ColorTheme.DARK_TRANSPARENT)
                        Log.e(TAG, "saveAddressToDatabase: $errorMsg")
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    UnifiedToast.showCenter(requireContext(), "保存失败: ${e.message}", ColorTheme.DARK_TRANSPARENT)
                    Log.e(TAG, "saveAddressToDatabase failed", e)
                }
            }
        }
    }
    */

    /**
     * 显示成功提示（居中显示）
     */
    private fun showSuccessToast(message: String = "设置成功") {
        UnifiedToast.showCenter(requireContext(), message, ColorTheme.DARK_TRANSPARENT)
    }

    override fun onResume() {
        super.onResume()
        webView?.onResume()
    }

    override fun onPause() {
        super.onPause()
        webView?.onPause()
    }

    override fun onDestroyView() {
        // 停止腾讯定位
        tencentLocationManager?.removeUpdates(null)

        // 销毁WebView
        webView?.let { wv ->
            wv.removeAllViews()
            wv.destroy()
        }
        webView = null

        super.onDestroyView()
        try {
            locationManager?.removeUpdates(object : LocationListener {
                override fun onLocationChanged(location: Location) {}
                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            })
        } catch (e: Exception) {}
    }
}
