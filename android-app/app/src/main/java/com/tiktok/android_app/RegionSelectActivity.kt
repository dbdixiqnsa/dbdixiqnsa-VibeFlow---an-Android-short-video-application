package com.tiktok.android_app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import net.sourceforge.pinyin4j.PinyinHelper
import java.text.Normalizer
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.widget.SectionIndexer
import android.widget.BaseAdapter
import android.view.ViewGroup
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import android.util.Log
import android.widget.ImageView
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.tiktok.android_app.config.MapConfig

// IP定位响应数据类

// 分组显示结果数据类
data class SectionedDisplayResult(
    val displayList: List<Pair<Boolean, String>>,
    val dataIndexMap: IntArray,
    val sections: Array<String>,
    val positions: IntArray
)
data class IPLocationResponse(
    val status: Int,
    val message: String,
    val result: IPLocationResult?
)

data class IPLocationResult(
    val ip: String,
    val location: IPLocationCoordinate,
    val ad_info: IPLocationAdInfo
)

data class IPLocationCoordinate(
    val lat: Double,
    val lng: Double
)

data class IPLocationAdInfo(
    val nation: String,
    val nation_code: Int,
    val province: String,
    val city: String?,
    val district: String?,
    val adcode: Int
)

// 逆地址解析响应数据类
data class ReverseGeocodeResponse(
    val status: Int,
    val message: String,
    val result: ReverseGeocodeResult?
)

data class ReverseGeocodeResult(
    val address: String,
    val formatted_addresses: FormattedAddresses?,
    val address_component: AddressComponent,
    val ad_info: AdInfo,
    val address_reference: AddressReference?
)

data class FormattedAddresses(
    val recommend: String?,
    val rough: String?,
    val standard_address: String?
)

data class AddressComponent(
    val nation: String,
    val province: String,
    val city: String?,
    val district: String?,
    val street: String?,
    val street_number: String?
)

data class AdInfo(
    val nation_code: String,
    val adcode: String,
    val city_code: String,
    val phone_area_code: String?,
    val name: String,
    val location: Coordinate,
    val nation: String,
    val province: String,
    val city: String?,
    val district: String?
)

data class Coordinate(
    val lat: Double,
    val lng: Double
)

data class AddressReference(
    val famous_area: ReferenceItem?,
    val business_area: ReferenceItem?,
    val town: ReferenceItem?,
    val landmark_l1: ReferenceItem?,
    val landmark_l2: ReferenceItem?,
    val street: ReferenceItem?,
    val street_number: ReferenceItem?,
    val crossroad: ReferenceItem?,
    val water: ReferenceItem?
)

data class ReferenceItem(
    val id: String,
    val title: String?,
    val location: Coordinate?,
    val _distance: Double?,
    val _dir_desc: String?
)

/**
 * 省份选择页面
 *
 * 说明：
 * - 使用腾讯位置服务的行政区划 Web API 获取省份数据
 * - 顶部有"暂不设置"选项，返回时会将 location 置空
 * - 选择省份后跳转到城市选择页面
 */
class RegionSelectActivity : AppCompatActivity() {

    // 列表视图
    private lateinit var listView: ListView
    private lateinit var tvSkip: TextView
    private lateinit var tvCurrentLocation: TextView
    private lateinit var tvCurrentLabel: TextView
    private lateinit var locationDot: View
    private lateinit var locationContainer: View
    private lateinit var tvBack: TextView

    private val client = OkHttpClient()
    private val gson = Gson()

    // 腾讯定位相关
    // 腾讯地图API Key（集中管理，使用动态获取支持切换）
    private val TENCENT_MAP_KEY: String
        get() = MapConfig.getCurrentTencentMapKey()

    companion object {
        private const val REQUEST_LOCATION_PERMISSION = 1002
    }

    // 腾讯地图 Web API key（已配置android-app应用，使用动态获取支持切换）
    private val TENCENT_KEY: String
        get() = MapConfig.getCurrentTencentMapKey()

    // 用于记录已选择的省份信息（传递给下一个Activity）
    private var selectedProvinceId: String? = null
    private var selectedProvinceName: String? = null

    // 当前定位结果
    private var currentProvince: String = ""
    private var currentCity: String = ""
    private var currentDistrict: String = ""

    // SharedPreferences用于保存定位信息
    private lateinit var locationPrefs: android.content.SharedPreferences
    // SharedPreferences用于缓存行政区数据
    private lateinit var regionCachePrefs: android.content.SharedPreferences

    // 当前显示的列表数据（包含header）
    private var displayItems: List<Pair<Boolean, String>> = emptyList()
    // 从displayList位置到currentList位置的映射
    private var displayToDataIndexMap: IntArray = intArrayOf()

    // GPS定位管理器
    private lateinit var gpsLocationManager: android.location.LocationManager
    private var gpsLocationListener: android.location.LocationListener? = null

    // 当前显示的列表数据（name,id）
    private var currentList: MutableList<Pair<String, String>> = mutableListOf()

    // 是否需要重新定位
    private var needRelocate = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_region_select)
        Log.d("RegionAPI", "RegionSelectActivity onCreate")

        listView = findViewById(R.id.rs_list)
        tvSkip = findViewById(R.id.rs_skip)
        tvCurrentLocation = findViewById(R.id.rs_current_location)
        tvCurrentLabel = findViewById(R.id.rs_current_label)
        locationDot = findViewById(R.id.rs_location_dot)
        locationContainer = findViewById(R.id.rs_location_container)
        tvBack = findViewById(R.id.rs_back)
        locationContainer = findViewById(R.id.rs_location_container)

        tvBack.setOnClickListener { onBackPressed() }

        // 暂不设置：停止定位、清空数据库地区信息，返回空字符串
        tvSkip.setOnClickListener {
            // 停止任何正在进行的定位操作
            stopGPSLocation()
            // 清空数据库地区信息
            clearLocationInfo()
            val data = Intent()
            data.putExtra("location", "")
            setResult(Activity.RESULT_OK, data)
            finish()
        }

        // 当前定位容器点击事件：只有在"当前定位"状态时才能点击
        locationContainer.setOnClickListener {
            if (tvCurrentLabel.text == "当前定位" && tvCurrentLocation.text.isNotBlank()) {
                // 返回当前定位的地区
                val data = Intent()
                data.putExtra("location", tvCurrentLocation.text.toString())
                setResult(Activity.RESULT_OK, data)
                finish()
            }
            // 如果是"当前选择"状态，不响应点击
        }

        // 点击列表项，选择省份后跳转到城市选择页面
        listView.onItemClickListener = AdapterView.OnItemClickListener { _: AdapterView<*>, _: View, position: Int, _: Long ->
            // 从displayList位置找到对应的currentList数据
            val (name, id) = getDataItemAtDisplayPosition(position)

            // 选择省份，跳转到城市选择页面
            selectedProvinceId = id
            selectedProvinceName = name

            val intent = Intent(this, CitySelectActivity::class.java).apply {
                putExtra("province_id", id)
                putExtra("province_name", name)
            }
            startActivityForResult(intent, 1001) // 请求码1001用于城市选择
        }

        // 初始化SharedPreferences
        locationPrefs = getSharedPreferences("location_prefs", Context.MODE_PRIVATE)
        regionCachePrefs = getSharedPreferences("region_cache", Context.MODE_PRIVATE)

        // 检查是否从编辑资料页面进入（需要重新定位）
        needRelocate = intent.getBooleanExtra("need_relocate", false)

        // 总是先显示保存的地址（如果有的话）
        loadSavedLocation()

        if (needRelocate) {
            // 从编辑资料页面进入，需要重新定位更新地址
            Log.d("Location", "从编辑资料页面进入，需要重新定位")
        } else {
            // 从其他途径进入，只显示保存的地址，不重新定位
            Log.d("Location", "从其他途径进入，显示保存地址")
        }

        // 设置定位容器点击事件
        setupLocationContainerClick()

        // 初始获取省列表
        Log.d("RegionAPI", "calling fetchProvinces()")
        fetchProvinces()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 1001 && resultCode == Activity.RESULT_OK) {
            // 从城市选择页面返回，获取最终选择的地区
            val location = data?.getStringExtra("location")
            val province = data?.getStringExtra("province") ?: ""
            val city = data?.getStringExtra("city") ?: ""
            val district = data?.getStringExtra("district") ?: ""

            if (location != null) {
                val resultIntent = Intent().apply {
                    putExtra("location", location)
                    putExtra("province", province)
                    putExtra("city", city)
                    putExtra("district", district)
                }
                setResult(Activity.RESULT_OK, resultIntent)
                finish()
            }
        }
    }

    /**
     * 设置定位容器点击事件
     * 只有在当前定位状态时才能点击，选择当前定位的位置
     */
    private fun setupLocationContainerClick() {
        locationContainer.setOnClickListener {
            // 只有在当前定位状态时（蓝色圆点，"当前定位"标签）才能点击
            if (tvCurrentLabel.text == "当前定位" && currentProvince.isNotBlank()) {
                // 构建完整的定位地址
                val locationText = buildString {
                    append(currentProvince)
                    if (currentCity.isNotBlank()) {
                        append("·")
                        append(currentCity)
                    }
                    if (currentDistrict.isNotBlank()) {
                        append("·")
                        append(currentDistrict)
                    }
                }

                // 返回结果
                val data = Intent().apply {
                    putExtra("location", locationText)
                    putExtra("province", currentProvince)
                    putExtra("city", currentCity)
                    putExtra("district", currentDistrict)
                }
                setResult(Activity.RESULT_OK, data)

                // 保存地址信息到SharedPreferences
                saveLocationInfo(currentProvince, currentCity, currentDistrict)

                Log.d("RegionSelect", "选择当前定位: $locationText")
                finish()
            }
            // 如果是当前选择状态，点击无效
        }

        // 初始化腾讯定位（只有从编辑资料页面进入时才重新定位）
        if (needRelocate) {
            initLocation()
        }
    }

    override fun onBackPressed() {
        // 直接退出省份选择页面
        super.onBackPressed()
    }

    // 获取省份列表（接口：/ws/district/v1/list?key=KEY）
    private fun fetchProvinces() {
        // 总是重置为初始状态：蓝色圆点，"当前定位"标签，可点击
        locationDot.backgroundTintList = getColorStateList(R.color.follow_blue)
        tvCurrentLabel.text = "当前定位"
        locationContainer.isClickable = true
        // 显示存储的位置信息
        val locationText = buildString {
            if (currentProvince.isNotBlank()) append(currentProvince)
            if (currentCity.isNotBlank()) {
                if (isNotEmpty()) append("·")
                append(currentCity)
            }
            if (currentDistrict.isNotBlank()) {
                if (isNotEmpty()) append("·")
                append(currentDistrict)
            }
        }
        tvCurrentLocation.text = if (locationText.isNotBlank()) locationText else ""

        // 先尝试从缓存加载
        val cacheKey = "provinces"
        val cachedData = loadRegionFromCache(cacheKey)
        if (cachedData != null) {
            try {
                val parsed = JsonParser.parseString(cachedData).asJsonObject
                val result = parsed.getAsJsonArray("result")
                val list = parseProvinceOrChildren(result)
                updateList(list)
                Log.d("RegionAPI", "Loaded provinces from cache")
                return
            } catch (e: Exception) {
                Log.e("RegionAPI", "Failed to parse cached provinces data", e)
                // 缓存数据损坏，继续从网络获取
            }
        }

        // 从网络获取
        CoroutineScope(Dispatchers.Main).launch {
            Log.d("RegionAPI", "enter fetchProvinces coroutine")
            try {
                // 使用新版结构返回（struct_type=1）以获得按归属嵌套的对象列表，output=json 确保JSON格式
                val url = "https://apis.map.qq.com/ws/district/v1/list?key=${URLEncoder.encode(TENCENT_KEY, "utf-8")}&struct_type=1&output=json"
                val req = Request.Builder().url(url).get().build()
                // 在 IO 线程执行网络请求并读取 body，避免 NetworkOnMainThreadException
                val (code, body) = withContext(Dispatchers.IO) {
                    val r = client.newCall(req).execute()
                    val b = try { r.body?.string() ?: "" } catch (e: Exception) { "" }
                    Pair(r.code, b)
                }
                Log.d("RegionAPI", "fetchProvinces raw response code=$code body=${body}")
                val parsed = JsonParser.parseString(body).asJsonObject
                val status = parsed.get("status")?.asInt ?: -1
                val message = parsed.get("message")?.asString ?: ""
                if (status != 0) {
                    UnifiedToast.showCenter(this@RegionSelectActivity, "地区信息加载失败，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                    updateList(mutableListOf())
                    return@launch
                }
                val result = parsed.getAsJsonArray("result")
                val list = parseProvinceOrChildren(result)

                // 保存排序后的数据到缓存（新的缓存格式）
                val gson = Gson()
                val sortedDataJson = gson.toJson(list)
                saveRegionToCache(cacheKey, sortedDataJson)

                updateList(list)
            } catch (e: Exception) {
                Log.e("RegionAPI", "fetchProvinces error", e)
                // 出错时显示空列表
                updateList(mutableListOf())
            }
        }
    }

    // 获取指定行政区的下级列表（城市或区）
    private fun fetchChildren(id: String) {
        Log.d("RegionSelect", "fetchChildren called with id: $id")
        // 默认使用缓存，如果缓存没有则从网络获取
        val shouldUseCache = true
        val cacheKey = "children_$id"

        if (shouldUseCache) {
            // 先尝试从缓存加载
            val cachedData = loadRegionFromCache(cacheKey)
            if (cachedData != null) {
                try {
                    // 尝试解析为排序后的数据格式
                    val gson = Gson()
                    val cachedList = try {
                        // 新的缓存格式：直接是排序后的List<Pair<String, String>>
                        val type = object : TypeToken<List<Pair<String, String>>>() {}.type
                        gson.fromJson<List<Pair<String, String>>>(cachedData, type)
                    } catch (e: Exception) {
                        // 旧的缓存格式：原始API响应，需要重新解析和排序
                        Log.d("RegionCache", "Using old cache format, parsing and sorting...")
                        val parsed = JsonParser.parseString(cachedData).asJsonObject
                        val result = parsed.getAsJsonArray("result")
                        parseProvinceOrChildren(result)
                    }

                    // 直接使用缓存的数据
                    val finalList = cachedList.toMutableList()

                    // 更新UI显示（如果有选择信息的话）
                    tvCurrentLocation.text = selectedProvinceName ?: ""
                    updateList(finalList)
                    Log.d("RegionAPI", "Loaded children from cache for id: $id")
                    return
                } catch (e: Exception) {
                    Log.e("RegionAPI", "Failed to parse cached children data for id: $id", e)
                    // 缓存数据损坏，继续从网络获取
                }
            }
        }

        // 从网络获取（包括城市选择的情况）
        CoroutineScope(Dispatchers.Main).launch {
            Log.d("RegionAPI", "enter fetchChildren coroutine id=$id")
            try {
                val encodedId = URLEncoder.encode(id, "utf-8")
                // 使用 output=json 保证解析一致；getchildren 支持返回对象化结构
                val url = "https://apis.map.qq.com/ws/district/v1/getchildren?id=$encodedId&key=${URLEncoder.encode(TENCENT_KEY, "utf-8")}&output=json"
                val req = Request.Builder().url(url).get().build()
                // 在 IO 线程执行网络请求并读取 body，避免 NetworkOnMainThreadException
                val (code, body) = withContext(Dispatchers.IO) {
                    val r = client.newCall(req).execute()
                    val b = try { r.body?.string() ?: "" } catch (e: Exception) { "" }
                    Pair(r.code, b)
                }
                Log.d("RegionAPI", "fetchChildren raw response code=$code body=${body}")
                val parsed = JsonParser.parseString(body).asJsonObject
                val status = parsed.get("status")?.asInt ?: -1
                val message = parsed.get("message")?.asString ?: ""
                if (status != 0) {
                    UnifiedToast.showCenter(this@RegionSelectActivity, "地区信息加载失败，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                    updateList(mutableListOf())
                    return@launch
                }

                val result = parsed.getAsJsonArray("result")
                val list = parseProvinceOrChildren(result)

                // 直接使用获取到的数据
                val finalList = list

                // 保存排序后的数据到缓存（新的缓存格式）
                val gson = Gson()
                val sortedDataJson = gson.toJson(finalList)
                saveRegionToCache(cacheKey, sortedDataJson)

                // 更新UI显示（如果有选择信息的话）
                tvCurrentLocation.text = selectedProvinceName ?: ""
                updateList(finalList)
            } catch (e: Exception) {
                Log.e("RegionAPI", "fetchChildren error", e)
                updateList(mutableListOf())
            }
        }
    }

    // 将 result JsonArray 解析成 List<Pair<name,id>>
    private fun parseProvinceOrChildren(resultArray: JsonArray?): MutableList<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        if (resultArray == null || resultArray.size() == 0) return list

        // resultArray 的结构在不同接口略有差异，尝试通用解析
        try {
            // 常见结构1： result[0] 为数组或二维数组，里面每项可能是数组或对象
            val first = resultArray[0]
            if (first.isJsonArray) {
                val arr0 = first.asJsonArray
                for (elem in arr0) {
                    if (elem.isJsonArray) {
                        val itemArr = elem.asJsonArray
                        val name = if (itemArr.size() > 0) itemArr[0].asString else ""
                        val id = if (itemArr.size() > 1) itemArr[1].asString else name
                        list.add(Pair(name, id))
                    } else if (elem.isJsonObject) {
                        val obj = elem.asJsonObject
                        // 优先使用name而不是fullname，因为fullname可能包含上级地区信息
                        val name = obj.get("name")?.asString ?: obj.get("fullname")?.asString ?: ""
                        val id = obj.get("id")?.asString ?: obj.get("adcode")?.asString ?: name
                        list.add(Pair(name, id))
                    } else if (elem.isJsonPrimitive) {
                        val name = elem.asString
                        list.add(Pair(name, name))
                    }
                }
            } else {
                // 备用结构：直接把 result 的元素作为名字或对象
                for (elem in resultArray) {
                    if (elem.isJsonPrimitive) {
                        val name = elem.asString
                        list.add(Pair(name, name))
                    } else if (elem.isJsonObject) {
                        val obj = elem.asJsonObject
                        // 优先使用name而不是fullname
                        val name = obj.get("name")?.asString ?: obj.get("fullname")?.asString ?: obj.toString()
                        val id = obj.get("id")?.asString ?: obj.get("adcode")?.asString ?: name
                        list.add(Pair(name, id))
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("RegionAPI", "parseProvinceOrChildren error", e)
        }

        return list
    }

    // 获取字符串的拼音首字母（大写 A-Z），非字母返回 '#'
    // 注：优先使用 Android ICU Transliterator（API 24+），不可用时回退到直接取首字符字母化
    private fun getPinyinInitial(name: String): Char {
        if (name.isEmpty()) return '#'
        try {
            // 使用 pinyin4j 将字符串转换为拼音后取首字母
            val pinyin = nameToPinyin(name)
            val firstLetter = pinyin.trim().firstOrNull() ?: name.trim().firstOrNull()
            if (firstLetter != null) {
                val up = firstLetter.uppercaseChar()
                return if (up in 'A'..'Z') up else '#'
            }
        } catch (e: Exception) {
            // 出错则回退到简单规则
            try {
                val ch = name.trim().firstOrNull() ?: return '#'
                if (ch.isLetter()) {
                    val up = ch.uppercaseChar()
                    return if (up in 'A'..'Z') up else '#'
                }
            } catch (_: Exception) {}
        }
        return '#'
    }

    // 将 items 分组并生成带头部的展示列表，同时生成 sections 与对应位置用于 SectionIndexer
    private fun buildSectionedDisplay(items: List<Pair<String, String>>): SectionedDisplayResult {
        // 分组 map: letter -> list of (pair, originalIndex) 对
        val groups = sortedMapOf<Char, MutableList<Pair<Pair<String, String>, Int>>>()
        for (i in items.indices) {
            val pair = items[i]
            val (name, id) = pair
            val key = getPinyinInitial(name)
            groups.getOrPut(key) { mutableListOf() }.add(Pair(pair, i))
        }

        // 对每组内部按拼音或名称排序（使用 transliterator 近似）
        // 排序时保持pair和originalIndex的对应关系
        for ((k, v) in groups) {
            v.sortWith(compareBy { (pair, _) ->
                // 使用 pinyin4j 将名称转换为拼音以便按拼音排序，回退到原始名字
                try {
                    nameToPinyin(pair.first)
                } catch (_: Exception) {
                    pair.first
                }
            })
        }

        val displayList = mutableListOf<Pair<Boolean, String>>() // Pair<isHeader, text>
        val dataIndexMap = mutableListOf<Int>() // 记录每个displayItem对应的currentList索引
        val sections = mutableListOf<String>()
        val positions = mutableListOf<Int>()
        var pos = 0
        for ((k, v) in groups) {
            val sectionTitle = if (k == '#') "#" else k.toString()
            sections.add(sectionTitle)
            positions.add(pos)
            displayList.add(Pair(true, sectionTitle))
            dataIndexMap.add(-1) // header对应-1
            pos++
            for ((pair, originalIndex) in v) {
                val (name, id) = pair
                displayList.add(Pair(false, name))
                dataIndexMap.add(originalIndex) // 记录对应的原始数据索引
                pos++
            }
        }
        // 若无数据，则返回空结构
        return SectionedDisplayResult(displayList, dataIndexMap.toIntArray(), sections.toTypedArray(), positions.toIntArray())
    }

    // 将名字转换为不带声调的拼音字符串（大写）
    private fun nameToPinyin(name: String): String {
        val sb = StringBuilder()
        for (ch in name) {
            if (ch.code in 0..127) {
                sb.append(ch)
            } else {
                try {
                    val arr = PinyinHelper.toHanyuPinyinStringArray(ch)
                    if (arr != null && arr.isNotEmpty()) {
                        // 取第一个拼音，去掉数字与非字母，追加
                        val p = arr[0].replace("[^a-zA-Z]".toRegex(), "")
                        sb.append(p)
                    } else {
                        // 若无法转换，略过或保留原字符
                    }
                } catch (_: Exception) {
                }
            }
        }
        return sb.toString().uppercase()
    }

    // 自定义 Adapter，支持 SectionIndexer 并显示分组头
    private inner class RegionSectionAdapter(
        private val context: Context,
        private val displayItems: List<Pair<Boolean, String>>,
        private val sectionsArr: Array<String>,
        private val sectionPositions: IntArray
    ) : BaseAdapter(), SectionIndexer {
        override fun getCount(): Int = displayItems.size
        override fun getItem(position: Int): Any = displayItems[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val (isHeader, text) = displayItems[position]
            return if (isHeader) {
                // 使用自定义 header 布局以匹配设计：较小字体、灰色
                val hv = layoutInflater.inflate(R.layout.item_region_header, parent, false)
                val tv = hv.findViewById<TextView>(R.id.tv_region_header)
                tv.text = text
                hv
            } else {
                // 使用自定义普通项布局：大字号、左对齐（右侧无箭头）
                val hv = layoutInflater.inflate(R.layout.item_region, parent, false)
                val tv = hv.findViewById<TextView>(R.id.tv_region_name)
                tv.text = text
                // 右侧箭头已移除，保持名称左对齐
                hv
            }
        }

        // SectionIndexer 接口实现
        override fun getSections(): Array<Any> = sectionsArr.map { it as Any }.toTypedArray()
        override fun getPositionForSection(sectionIndex: Int): Int {
            if (sectionIndex < 0) return 0
            if (sectionIndex >= sectionPositions.size) return displayItems.size - 1
            return sectionPositions[sectionIndex]
        }
        override fun getSectionForPosition(position: Int): Int {
            // 找到最大的 sectionPositions[i] <= position
            var si = 0
            for (i in sectionPositions.indices) {
                if (position >= sectionPositions[i]) si = i
                else break
            }
            return si
        }
    }

    // 连接侧边索引视图（在 updateList 中会调用）
    private fun attachSideIndex(sideIndexView: SideIndexView?, sections: Array<String>, positions: IntArray) {
        if (sideIndexView == null) return
        sideIndexView.setSections(sections, positions)
        sideIndexView.setOnSectionTouchListener { index, _ ->
            try {
                // 直接滚动到列表中对应的位置
                if (index >= 0 && index < positions.size) {
                    listView.setSelection(positions[index])
                }
            } catch (_: Exception) {}
        }
    }

    // 更新 ListView 数据
    private fun updateList(items: MutableList<Pair<String, String>>) {
        // 构建分组显示数据（包含头部）
        currentList.clear()
        currentList.addAll(items)
        if (items.isEmpty()) {
            listView.adapter = null
            UnifiedToast.showCenter(this, "未获取到地区数据，请检查网络或稍后重试", ColorTheme.DARK_TRANSPARENT)
            return
        }

        val result = buildSectionedDisplay(items)
        displayItems = result.displayList // 保存displayItems用于点击事件处理
        displayToDataIndexMap = result.dataIndexMap // 保存映射表
        val adapter = RegionSectionAdapter(this, result.displayList, result.sections, result.positions)
        listView.adapter = adapter
        // 开启快速滚动（系统），同时绑定自定义侧边索引
        listView.isFastScrollEnabled = true
        listView.isFastScrollAlwaysVisible = false
        val sideIndex = findViewById<SideIndexView>(R.id.rs_side_index)
        attachSideIndex(sideIndex, result.sections, result.positions)
        // 根据是否存在分组决定侧边索引可见性（样式参考 APP 右侧竖排字母）
        sideIndex.visibility = if (result.sections.isNotEmpty()) View.VISIBLE else View.GONE
    }

    /**
     * 从displayList位置找到对应的currentList数据项
     */
    private fun getDataItemAtDisplayPosition(displayPosition: Int): Pair<String, String> {
        if (displayPosition < 0 || displayPosition >= displayToDataIndexMap.size) {
            Log.e("RegionSelect", "Invalid display position: $displayPosition")
            return Pair("", "")
        }

        val dataIndex = displayToDataIndexMap[displayPosition]

        // 如果是header（dataIndex == -1），返回空值
        if (dataIndex == -1) {
            Log.w("RegionSelect", "Clicked on header at position: $displayPosition")
            return Pair("", "")
        }

        // 确保不越界
        if (dataIndex >= 0 && dataIndex < currentList.size) {
            return currentList[dataIndex]
        }

        // 如果计算出错，返回空值
        Log.e("RegionSelect", "Invalid data index mapping: display=$displayPosition, data=$dataIndex")
        return Pair("", "")
    }

    /**
     * 加载保存的地址信息
     */
    private fun loadSavedLocation() {
        currentProvince = locationPrefs.getString("province", "") ?: ""
        currentCity = locationPrefs.getString("city", "") ?: ""
        currentDistrict = locationPrefs.getString("district", "") ?: ""

        // 如果有保存的地址，显示出来并设置为选择状态
        if (currentProvince.isNotBlank() || currentCity.isNotBlank() || currentDistrict.isNotBlank()) {
            val locationText = buildString {
                if (currentProvince.isNotBlank()) append(currentProvince)
                if (currentCity.isNotBlank()) {
                    if (isNotEmpty()) append("·")
                    append(currentCity)
                }
                if (currentDistrict.isNotBlank()) {
                    if (isNotEmpty()) append("·")
                    append(currentDistrict)
                }
            }
            // 设置为选择状态：绿色圆点，"当前选择"标签，不可点击
            locationDot.backgroundTintList = getColorStateList(R.color.green)
            tvCurrentLabel.text = "当前选择"
            tvCurrentLocation.text = locationText
            locationContainer.isClickable = false
            Log.d("Location", "加载保存的地址: $locationText")
        } else {
            // 无保存地址时，设置为定位状态，可点击
            locationDot.backgroundTintList = getColorStateList(R.color.follow_blue)
            tvCurrentLabel.text = "当前定位"
            locationContainer.isClickable = true
        }
    }

    /**
     * 保存地址信息
     */
    private fun saveLocationInfo(province: String, city: String, district: String) {
        locationPrefs.edit()
            .putString("province", province)
            .putString("city", city)
            .putString("district", district)
            .apply()

        Log.d("Location", "保存地址信息: $province·$city·$district")
    }

    /**
     * 清空地址信息
     */
    private fun clearLocationInfo() {
        locationPrefs.edit()
            .remove("province")
            .remove("city")
            .remove("district")
            .apply()

        Log.d("Location", "清空地址信息")
    }

    /**
     * 初始化定位功能（IP定位 + 逆地址解析）
     */
    private fun initLocation() {
        Log.d("Location", "开始初始化IP定位功能")

        // 每次进入页面都重新定位获取最新地址
        // 立即显示定位中提示
        runOnUiThread {
            tvCurrentLocation.text = "获取定位中···"
        }

        // 优先使用IP定位获取经纬度，然后逆地址解析
        startIPLocation()
    }

    /**
     * 处理IP定位结果
     */
    private fun handleIPLocationResult(result: IPLocationResult?) {
        Log.d("Location", "收到IP定位结果")

        if (result != null) {
            // 定位成功，获取省市区信息
            val province = result.ad_info.province
            val city = result.ad_info.city ?: ""
            val district = result.ad_info.district ?: ""

            Log.d("Location", "IP定位成功 - 省: $province, 市: $city, 区: $district")

            // 格式化为"省·市·区"的格式
            val locationText = buildString {
                if (province.isNotBlank()) append(province)
                if (city.isNotBlank()) {
                    if (isNotEmpty()) append("·")
                    append(city)
                }
                if (district.isNotBlank()) {
                    if (isNotEmpty()) append("·")
                    append(district)
                }
            }

            // 更新UI
            runOnUiThread {
                tvCurrentLocation.text = if (locationText.isNotBlank()) locationText else "定位失败"

                // 存储当前位置信息，用于后续使用
                currentProvince = province
                currentCity = city
                currentDistrict = district
            }
        } else {
            Log.e("Location", "IP定位失败")
            runOnUiThread {
                tvCurrentLocation.text = "定位失败"
            }
        }
    }

    /**
     * 检查GPS权限并尝试GPS定位
     */
    private fun checkGPSAndLocate() {
        // 初始化GPS定位管理器
        gpsLocationManager = getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager

        // 检查GPS权限
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED) {

            Log.d("Location", "GPS权限已授予，开始GPS定位")

            // 尝试GPS定位
            if (startGPSLocation()) {
                // GPS定位已启动，等待结果
                return
            } else {
                // GPS不可用
                runOnUiThread {
                    tvCurrentLocation.text = "GPS不可用"
                }
            }
        } else {
            Log.d("Location", "没有GPS权限，请求权限")
            // 请求GPS权限
            requestPermissions(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ),
                REQUEST_LOCATION_PERMISSION
            )
        }
    }

    /**
     * 开始GPS定位
     */
    private fun startGPSLocation(): Boolean {
        try {
            // 显示GPS定位中提示
            runOnUiThread {
                tvCurrentLocation.text = "获取定位中···"
            }

            // 检查GPS是否可用
            if (!gpsLocationManager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) &&
                !gpsLocationManager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)) {
                Log.d("Location", "GPS和网络定位都不可用")
                return false
            }

            // 创建GPS定位监听器
            gpsLocationListener = object : android.location.LocationListener {
                override fun onLocationChanged(location: android.location.Location) {
                    Log.d("Location", "GPS定位成功: ${location.latitude}, ${location.longitude}")

                    // 停止GPS定位监听
                    stopGPSLocation()

                    // 使用逆地址解析获取详细地址
                    reverseGeocode(location.latitude, location.longitude)
                }

                override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {
                    Log.d("Location", "GPS状态变化: $provider, $status")
                }

                override fun onProviderEnabled(provider: String) {
                    Log.d("Location", "GPS提供者启用: $provider")
                }

                override fun onProviderDisabled(provider: String) {
                    Log.d("Location", "GPS提供者禁用: $provider")
                }
            }

            // 设置GPS超时
            val timeoutHandler = android.os.Handler(android.os.Looper.getMainLooper())
            val timeoutRunnable = Runnable {
                Log.d("Location", "GPS定位超时，停止GPS定位")
                stopGPSLocation()

                // GPS定位失败
                Log.d("Location", "GPS定位超时")
                runOnUiThread {
                    tvCurrentLocation.text = "定位超时"
                }
            }

            // 优先使用GPS，否则使用网络定位
            val provider = if (gpsLocationManager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)) {
                android.location.LocationManager.GPS_PROVIDER
            } else {
                android.location.LocationManager.NETWORK_PROVIDER
            }

            Log.d("Location", "使用定位提供者: $provider")

            // 请求单次定位更新
            gpsLocationManager.requestSingleUpdate(provider, gpsLocationListener!!, null)

            // 设置30秒超时
            timeoutHandler.postDelayed(timeoutRunnable, 30000)

            return true

        } catch (e: Exception) {
            Log.e("Location", "GPS定位启动失败", e)
            return false
        }
    }

    /**
     * 停止GPS定位
     */
    private fun stopGPSLocation() {
        try {
            gpsLocationListener?.let {
                gpsLocationManager.removeUpdates(it)
                Log.d("Location", "停止GPS定位监听")
            }
        } catch (e: Exception) {
            Log.e("Location", "停止GPS定位监听失败", e)
        }
    }

    /**
     * 逆地址解析（带 key 切换）
     */
    private fun reverseGeocode(lat: Double, lng: Double) {
        Log.d("Location", "开始逆地址解析: $lat, $lng")

        // 显示解析中提示
        runOnUiThread {
            tvCurrentLocation.text = "地址解析中..."
        }

        CoroutineScope(Dispatchers.IO).launch {
            var currentRetry = 0
            val maxRetries = MapConfig.TENCENT_MAP_KEYS.size
            var lastError: String? = null

            while (currentRetry < maxRetries) {
                val currentKey = MapConfig.getCurrentTencentMapKey()
                val url = "https://apis.map.qq.com/ws/geocoder/v1/?location=$lat,$lng&key=$currentKey&output=json"

                try {
                    Log.d("Location", "逆地址解析请求 (尝试 ${currentRetry + 1}/$maxRetries)")

                    val request = Request.Builder()
                        .url(url)
                        .build()

                    val response = client.newCall(request).execute()
                    val responseBody = response.body?.string()

                    Log.d("Location", "逆地址解析响应: $responseBody")

                    if (response.isSuccessful && responseBody != null) {
                        val type = object : com.google.gson.reflect.TypeToken<ReverseGeocodeResponse>() {}.type
                        val geocodeResponse = gson.fromJson<ReverseGeocodeResponse>(responseBody, type)

                        // 检查是否达到每日调用上限
                        if (MapConfig.isQuotaExceeded(geocodeResponse.status)) {
                            Log.w("Location", "Key[$currentKey] 达到每日调用上限，切换到备用 key")
                            MapConfig.switchToNextKey()
                            currentRetry++
                            lastError = "QUOTA_EXCEEDED"
                            continue
                        }

                        if (geocodeResponse.status == 0 && geocodeResponse.result != null) {
                            Log.d("Location", "逆地址解析成功")
                            handleReverseGeocodeResult(geocodeResponse.result)
                            return@launch
                        } else {
                            Log.e("Location", "逆地址解析失败: ${geocodeResponse.message}")
                            lastError = geocodeResponse.message
                        }
                    } else {
                        Log.e("Location", "逆地址解析请求失败: ${response.code}")
                        lastError = "HTTP_${response.code}"
                    }
                } catch (e: Exception) {
                    Log.e("Location", "逆地址解析异常", e)
                    lastError = e.message
                }

                // 切换 key 重试
                MapConfig.switchToNextKey()
                currentRetry++
            }

            // 所有 key 都尝试过了
            Log.e("Location", "所有 key 都尝试过了，逆地址解析失败: $lastError")
            runOnUiThread {
                tvCurrentLocation.text = "定位服务暂时不可用"
            }
        }
    }

    /**
     * 处理逆地址解析结果
     */
    private fun handleReverseGeocodeResult(result: ReverseGeocodeResult) {
        Log.d("Location", "收到逆地址解析结果")

        // 获取省市区信息
        val province = result.address_component.province
        val city = result.address_component.city ?: result.ad_info.city ?: ""
        val district = result.address_component.district ?: result.ad_info.district ?: ""

        Log.d("Location", "GPS逆地址解析成功 - 省: $province, 市: $city, 区: $district")

        // 更新UI
        runOnUiThread {
            tvCurrentLocation.text = if (province.isNotBlank() || city.isNotBlank() || district.isNotBlank()) {
                buildString {
                    if (province.isNotBlank()) append(province)
                    if (city.isNotBlank()) {
                        if (isNotEmpty()) append("·")
                        append(city)
                    }
                    if (district.isNotBlank()) {
                        if (isNotEmpty()) append("·")
                        append(district)
                    }
                }
            } else {
                "定位失败"
            }

            // 存储当前位置信息，用于后续使用
            currentProvince = province
            currentCity = city
            currentDistrict = district

            // 保存地址信息到SharedPreferences
            saveLocationInfo(province, city, district)
        }
    }

    /**
     * 开始IP定位（带 key 切换）
     */
    private fun startIPLocation() {
        Log.d("Location", "开始IP定位")

        // 显示IP定位中提示
        runOnUiThread {
            tvCurrentLocation.text = "获取定位中..."
        }

        CoroutineScope(Dispatchers.IO).launch {
            var currentRetry = 0
            val maxRetries = MapConfig.TENCENT_MAP_KEYS.size
            var lastError: String? = null

            while (currentRetry < maxRetries) {
                val currentKey = MapConfig.getCurrentTencentMapKey()
                val url = "https://apis.map.qq.com/ws/location/v1/ip?key=$currentKey&output=json"

                try {
                    Log.d("Location", "IP定位请求 (尝试 ${currentRetry + 1}/$maxRetries)")

                    val request = Request.Builder()
                        .url(url)
                        .build()

                    val response = client.newCall(request).execute()
                    val responseBody = response.body?.string()

                    Log.d("Location", "IP定位响应: $responseBody")

                    if (response.isSuccessful && responseBody != null) {
                        val type = object : com.google.gson.reflect.TypeToken<IPLocationResponse>() {}.type
                        val ipResponse = gson.fromJson<IPLocationResponse>(responseBody, type)

                        // 检查是否达到每日调用上限
                        if (MapConfig.isQuotaExceeded(ipResponse.status)) {
                            Log.w("Location", "Key[$currentKey] 达到每日调用上限，切换到备用 key")
                            MapConfig.switchToNextKey()
                            currentRetry++
                            lastError = "QUOTA_EXCEEDED"
                            continue
                        }

                        if (ipResponse.status == 0 && ipResponse.result != null) {
                            Log.d("Location", "IP定位成功，获取到经纬度: ${ipResponse.result.location.lat}, ${ipResponse.result.location.lng}")

                            // IP定位成功，获取到经纬度，现在进行逆地址解析
                            reverseGeocode(ipResponse.result.location.lat, ipResponse.result.location.lng)
                            return@launch
                        } else {
                            Log.e("Location", "IP定位失败: ${ipResponse.message}")
                            lastError = ipResponse.message

                            // IP定位失败，尝试GPS定位作为备用
                            runOnUiThread {
                                tvCurrentLocation.text = "IP定位失败，尝试GPS定位"
                                checkGPSAndLocate()
                            }
                            return@launch
                        }
                    } else {
                        Log.e("Location", "IP定位请求失败: ${response.code}")
                        lastError = "HTTP_${response.code}"
                    }
                } catch (e: Exception) {
                    Log.e("Location", "IP定位异常", e)
                    lastError = e.message
                }

                // 切换 key 重试
                MapConfig.switchToNextKey()
                currentRetry++
            }

            // 所有 key 都尝试过了
            Log.e("Location", "所有 key 都尝试过了，IP定位失败: $lastError")
            runOnUiThread {
                tvCurrentLocation.text = "定位服务暂时不可用，尝试GPS定位"
                checkGPSAndLocate()
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_LOCATION_PERMISSION) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // 权限被授予，开始GPS定位
                Log.d("Location", "GPS权限已授予，开始GPS定位")
                checkGPSAndLocate()
            } else {
                // 权限被拒绝
                Log.d("Location", "GPS权限被拒绝")
                tvCurrentLocation.text = "需要定位权限"
                UnifiedToast.showCenter(this, "需要定位权限才能显示当前位置", ColorTheme.DARK_TRANSPARENT)
            }
        }
    }

    /**
     * 从缓存加载行政区数据
     */
    private fun loadRegionFromCache(key: String): String? {
        val cachedData = regionCachePrefs.getString(key, null)
        val cacheTime = regionCachePrefs.getLong("${key}_time", 0)
        val currentTime = System.currentTimeMillis()

        // 检查缓存是否过期（7天）
        val cacheExpiry = 7 * 24 * 60 * 60 * 1000L // 7天
        if (cachedData != null && currentTime - cacheTime < cacheExpiry) {
            Log.d("RegionCache", "Loading region data from cache: $key")
            return cachedData
        }

        Log.d("RegionCache", "Cache expired or not found for key: $key")
        return null
    }

    /**
     * 保存行政区数据到缓存
     */
    private fun saveRegionToCache(key: String, data: String) {
        regionCachePrefs.edit()
            .putString(key, data)
            .putLong("${key}_time", System.currentTimeMillis())
            .apply()
        Log.d("RegionCache", "Saved region data to cache: $key")
    }

    /**
     * 清除所有缓存数据（可选，用于调试或重置）
     */
    private fun clearRegionCache() {
        regionCachePrefs.edit().clear().apply()
        Log.d("RegionCache", "Cleared all region cache")
    }

    override fun onDestroy() {
        super.onDestroy()
        // 停止GPS定位监听
        stopGPSLocation()
    }
}


