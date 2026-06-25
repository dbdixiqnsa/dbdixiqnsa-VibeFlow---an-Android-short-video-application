package com.tiktok.android_app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.gson.Gson
import com.google.gson.JsonArray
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
import android.content.Context
import android.widget.SectionIndexer
import android.widget.BaseAdapter
import android.view.ViewGroup
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import android.util.Log
import com.tiktok.android_app.config.MapConfig

/**
 * 浅色主题 - 地区选择页面
 *
 * 说明：
 * - 使用腾讯位置服务的行政区划 Web API 获取省市区数据
 * - 顶部显示当前已选择的地区路径
 * - 选择省份后直接在当前页面切换显示城市列表
 * - 选择城市后显示区县列表
 * - 选择区县后自动返回结果
 */
class LightRegionSelectActivity : AppCompatActivity() {

    // 列表视图
    private lateinit var listView: ListView
    private lateinit var tvCurrentLocation: TextView
    private lateinit var tvCurrentLabel: TextView
    private lateinit var locationDot: View
    private lateinit var locationContainer: View
    private lateinit var tvBack: TextView
    private lateinit var tvTitle: TextView

    private val client = OkHttpClient()
    private val gson = Gson()

    // 腾讯地图 API Key
    private val TENCENT_KEY: String
        get() = MapConfig.getCurrentTencentMapKey()

    // 已选择的地区信息
    private var selectedProvince: Pair<String, String> = Pair("", "")
    private var selectedCity: Pair<String, String> = Pair("", "")
    private var selectedDistrict: Pair<String, String> = Pair("", "")

    // 当前级别：0=省份列表，1=城市列表，2=区县列表
    private var currentLevel: Int = 0

    // 当前定位结果
    private var currentProvince: String = ""
    private var currentCity: String = ""
    private var currentDistrict: String = ""

    // SharedPreferences用于缓存行政区数据
    private lateinit var regionCachePrefs: android.content.SharedPreferences

    // 当前显示的列表数据（包含header）
    private var displayItems: List<Pair<Boolean, String>> = emptyList()
    // 从displayList位置到currentList位置的映射
    private var displayToDataIndexMap: IntArray = intArrayOf()

    // 当前显示的列表数据（name,id）
    private var currentList: MutableList<Pair<String, String>> = mutableListOf()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_light_region_select)
        Log.d("LightRegion", "LightRegionSelectActivity onCreate")

        listView = findViewById(R.id.rs_list)
        tvCurrentLocation = findViewById(R.id.rs_current_location)
        tvCurrentLabel = findViewById(R.id.rs_current_label)
        locationDot = findViewById(R.id.rs_location_dot)
        locationContainer = findViewById(R.id.rs_location_container)
        tvBack = findViewById(R.id.rs_back)
        tvTitle = findViewById(R.id.rs_title)

        tvBack.setOnClickListener {
            if (!goBack()) {
                onBackPressed()
            }
        }

        // 初始化SharedPreferences
        regionCachePrefs = getSharedPreferences("region_cache", Context.MODE_PRIVATE)

        // 点击定位容器返回当前定位的地区
        locationContainer.setOnClickListener {
            if (tvCurrentLabel.text == "当前定位" && currentProvince.isNotBlank()) {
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

                val data = Intent().apply {
                    putExtra("location", locationText)
                    putExtra("province", currentProvince)
                    putExtra("city", currentCity)
                    putExtra("district", currentDistrict)
                }
                setResult(Activity.RESULT_OK, data)
                finish()
            }
        }

        // 点击列表项，根据当前级别处理选择
        listView.onItemClickListener = AdapterView.OnItemClickListener { _: AdapterView<*>, _: View, position: Int, _: Long ->
            val (name, id) = getDataItemAtDisplayPosition(position)

            if (currentLevel == 0) {
                // 选择省份，保存并切换到城市列表
                selectedProvince = Pair(name, id)
                updateSelectedText()
                fetchCities(id)
            } else if (currentLevel == 1) {
                // 选择城市
                if (name == "完成选择") {
                    // 用户选择完成，返回省市结果
                    val location = "${selectedProvince.first} ${selectedCity.first}".trim()
                    tvCurrentLocation.text = location
                    returnResult(location, selectedProvince.first, selectedCity.first, "")
                } else {
                    // 选择城市，保存并切换到区县列表
                    selectedCity = Pair(name, id)
                    updateSelectedText()
                    fetchDistricts(selectedProvince.second, id)
                }
            } else if (currentLevel == 2) {
                // 选择区县
                if (name == "完成选择") {
                    // 用户选择完成，返回省市结果
                    val location = "${selectedProvince.first} ${selectedCity.first}".trim()
                    tvCurrentLocation.text = location
                    returnResult(location, selectedProvince.first, selectedCity.first, "")
                } else {
                    // 选择区县，返回完整省市区结果
                    selectedDistrict = Pair(name, id)
                    updateSelectedText()
                    val location = "${selectedProvince.first} ${selectedCity.first} ${selectedDistrict.first}".trim()
                    tvCurrentLocation.text = location
                    returnResult(location, selectedProvince.first, selectedCity.first, selectedDistrict.first)
                }
            }
        }

        // 获取省份列表
        fetchProvinces()
    }

    // 返回上一级
    private fun goBack(): Boolean {
        return when (currentLevel) {
            1 -> {
                // 从城市列表返回省份列表
                selectedProvince = Pair("", "")
                selectedCity = Pair("", "")
                fetchProvinces()
                true
            }
            2 -> {
                // 从区县列表返回城市列表
                selectedCity = Pair("", "")
                selectedDistrict = Pair("", "")
                fetchCities(selectedProvince.second)
                true
            }
            else -> false
        }
    }

    // 返回结果并关闭页面
    private fun returnResult(location: String, province: String, city: String, district: String) {
        val data = Intent().apply {
            putExtra("location", location)
            putExtra("province", province)
            putExtra("city", city)
            putExtra("district", district)
        }
        setResult(Activity.RESULT_OK, data)
        finish()
    }

    // 更新已选地区文本
    private fun updateSelectedText() {
        val sb = StringBuilder()
        if (selectedProvince.first.isNotEmpty()) {
            sb.append(selectedProvince.first)
        }
        if (selectedCity.first.isNotEmpty()) {
            sb.append(" > ")
            sb.append(selectedCity.first)
        }
        if (selectedDistrict.first.isNotEmpty()) {
            sb.append(" > ")
            sb.append(selectedDistrict.first)
        }
        tvCurrentLocation.text = sb.toString()
    }

    // 更新标题栏
    private fun updateTitleBar() {
        when (currentLevel) {
            0 -> {
                tvTitle?.text = "选择省份"
                tvBack?.visibility = View.GONE
            }
            1 -> {
                tvTitle?.text = "选择城市"
                tvBack?.visibility = View.VISIBLE
            }
            2 -> {
                tvTitle?.text = "选择区县"
                tvBack?.visibility = View.VISIBLE
            }
        }
    }

    override fun onBackPressed() {
        if (!goBack()) {
            super.onBackPressed()
        }
    }

    // 获取省份列表
    private fun fetchProvinces() {
        currentLevel = 0
        selectedProvince = Pair("", "")
        selectedCity = Pair("", "")
        selectedDistrict = Pair("", "")
        updateTitleBar()

        // 蓝色圆点，"当前定位"标签
        locationDot.backgroundTintList = getColorStateList(R.color.follow_blue)
        tvCurrentLabel.text = "当前定位"

        // 先尝试从缓存加载
        val cacheKey = "provinces"
        val cachedData = loadRegionFromCache(cacheKey)
        if (cachedData != null) {
            try {
                val parsed = JsonParser.parseString(cachedData).asJsonObject
                val result = parsed.getAsJsonArray("result")
                val list = parseProvinceOrChildren(result)
                updateList(list)
                Log.d("LightRegion", "Loaded provinces from cache")
                return
            } catch (e: Exception) {
                Log.e("LightRegion", "Failed to parse cached provinces data", e)
            }
        }

        // 从网络获取
        CoroutineScope(Dispatchers.Main).launch {
            Log.d("LightRegion", "enter fetchProvinces coroutine")
            try {
                val url = "https://apis.map.qq.com/ws/district/v1/list?key=${URLEncoder.encode(TENCENT_KEY, "utf-8")}&struct_type=1&output=json"
                val req = Request.Builder().url(url).get().build()
                val (code, body) = withContext(Dispatchers.IO) {
                    val r = client.newCall(req).execute()
                    val b = try { r.body?.string() ?: "" } catch (e: Exception) { "" }
                    Pair(r.code, b)
                }
                Log.d("LightRegion", "fetchProvinces raw response code=$code body=$body")
                val parsed = JsonParser.parseString(body).asJsonObject
                val status = parsed.get("status")?.asInt ?: -1
                if (status != 0) {
                    UnifiedToast.showCenter(this@LightRegionSelectActivity, "地区信息加载失败，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                    updateList(mutableListOf())
                    return@launch
                }
                val result = parsed.getAsJsonArray("result")
                val list = parseProvinceOrChildren(result)

                // 保存到缓存
                val gson = Gson()
                val sortedDataJson = gson.toJson(list)
                saveRegionToCache(cacheKey, sortedDataJson)

                updateList(list)
            } catch (e: Exception) {
                Log.e("LightRegion", "fetchProvinces error", e)
                updateList(mutableListOf())
            }
        }
    }

    // 获取城市列表
    private fun fetchCities(provinceId: String) {
        currentLevel = 1
        updateTitleBar()

        val cacheKey = "children_$provinceId"
        val cachedData = loadRegionFromCache(cacheKey)

        if (cachedData != null) {
            try {
                val cachedList = try {
                    val type = object : TypeToken<List<Pair<String, String>>>() {}.type
                    gson.fromJson<List<Pair<String, String>>>(cachedData, type)
                } catch (e: Exception) {
                    val parsed = JsonParser.parseString(cachedData).asJsonObject
                    val result = parsed.getAsJsonArray("result")
                    parseProvinceOrChildren(result)
                }

                val finalList = cachedList.toMutableList()
                // 始终添加"完成选择"选项
                finalList.add(Pair("完成选择", ""))

                updateList(finalList)
                return
            } catch (e: Exception) {
                Log.e("LightRegion", "Failed to parse cached cities", e)
            }
        }

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val encodedId = URLEncoder.encode(provinceId, "utf-8")
                val url = "https://apis.map.qq.com/ws/district/v1/getchildren?id=$encodedId&key=${URLEncoder.encode(TENCENT_KEY, "utf-8")}&output=json"
                val req = Request.Builder().url(url).get().build()

                val (code, body) = withContext(Dispatchers.IO) {
                    val r = client.newCall(req).execute()
                    val b = try { r.body?.string() ?: "" } catch (e: Exception) { "" }
                    Pair(r.code, b)
                }

                val parsed = JsonParser.parseString(body).asJsonObject
                val status = parsed.get("status")?.asInt ?: -1

                if (status != 0) {
                    UnifiedToast.showCenter(this@LightRegionSelectActivity, "地区信息加载失败", ColorTheme.DARK_TRANSPARENT)
                    updateList(mutableListOf())
                    return@launch
                }

                val result = parsed.getAsJsonArray("result")
                val list = parseProvinceOrChildren(result)

                val finalList = list.toMutableList()
                // 始终添加"完成选择"选项
                finalList.add(Pair("完成选择", ""))

                val sortedDataJson = gson.toJson(finalList)
                saveRegionToCache(cacheKey, sortedDataJson)

                updateList(finalList)
            } catch (e: Exception) {
                Log.e("LightRegion", "fetchCities error", e)
                updateList(mutableListOf())
            }
        }
    }

    // 获取区县列表
    private fun fetchDistricts(provinceId: String, cityId: String) {
        currentLevel = 2
        updateTitleBar()

        val cacheKey = "children_$cityId"
        val cachedData = loadRegionFromCache(cacheKey)

        if (cachedData != null) {
            try {
                val cachedList = try {
                    val type = object : TypeToken<List<Pair<String, String>>>() {}.type
                    gson.fromJson<List<Pair<String, String>>>(cachedData, type)
                } catch (e: Exception) {
                    val parsed = JsonParser.parseString(cachedData).asJsonObject
                    val result = parsed.getAsJsonArray("result")
                    parseProvinceOrChildren(result)
                }

                val finalList = cachedList.toMutableList()
                // 始终添加"完成选择"选项
                finalList.add(Pair("完成选择", ""))

                updateList(finalList)
                return
            } catch (e: Exception) {
                Log.e("LightRegion", "Failed to parse cached districts", e)
            }
        }

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val encodedId = URLEncoder.encode(cityId, "utf-8")
                val url = "https://apis.map.qq.com/ws/district/v1/getchildren?id=$encodedId&key=${URLEncoder.encode(TENCENT_KEY, "utf-8")}&output=json"
                val req = Request.Builder().url(url).get().build()

                val (code, body) = withContext(Dispatchers.IO) {
                    val r = client.newCall(req).execute()
                    val b = try { r.body?.string() ?: "" } catch (e: Exception) { "" }
                    Pair(r.code, b)
                }

                val parsed = JsonParser.parseString(body).asJsonObject
                val status = parsed.get("status")?.asInt ?: -1

                if (status != 0) {
                    UnifiedToast.showCenter(this@LightRegionSelectActivity, "地区信息加载失败", ColorTheme.DARK_TRANSPARENT)
                    updateList(mutableListOf())
                    return@launch
                }

                val result = parsed.getAsJsonArray("result")
                val list = parseProvinceOrChildren(result)

                val finalList = list.toMutableList()
                // 始终添加"完成选择"选项
                finalList.add(Pair("完成选择", ""))

                val sortedDataJson = gson.toJson(finalList)
                saveRegionToCache(cacheKey, sortedDataJson)

                updateList(finalList)
            } catch (e: Exception) {
                Log.e("LightRegion", "fetchDistricts error", e)
                updateList(mutableListOf())
            }
        }
    }

    // 解析省份或下级数据
    private fun parseProvinceOrChildren(resultArray: JsonArray?): MutableList<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        if (resultArray == null || resultArray.size() == 0) return list

        try {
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
                        val name = obj.get("name")?.asString ?: obj.get("fullname")?.asString ?: ""
                        val id = obj.get("id")?.asString ?: obj.get("adcode")?.asString ?: name
                        list.add(Pair(name, id))
                    } else if (elem.isJsonPrimitive) {
                        val name = elem.asString
                        list.add(Pair(name, name))
                    }
                }
            } else {
                for (elem in resultArray) {
                    if (elem.isJsonPrimitive) {
                        val name = elem.asString
                        list.add(Pair(name, name))
                    } else if (elem.isJsonObject) {
                        val obj = elem.asJsonObject
                        val name = obj.get("name")?.asString ?: obj.get("fullname")?.asString ?: obj.toString()
                        val id = obj.get("id")?.asString ?: obj.get("adcode")?.asString ?: name
                        list.add(Pair(name, id))
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("LightRegion", "parseProvinceOrChildren error", e)
        }

        return list
    }

    // 获取拼音首字母
    private fun getPinyinInitial(name: String): Char {
        if (name.isEmpty()) return '#'
        try {
            val pinyin = nameToPinyin(name)
            val firstLetter = pinyin.trim().firstOrNull() ?: name.trim().firstOrNull()
            if (firstLetter != null) {
                val up = firstLetter.uppercaseChar()
                return if (up in 'A'..'Z') up else '#'
            }
        } catch (e: Exception) {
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

    // 名字转拼音
    private fun nameToPinyin(name: String): String {
        val sb = StringBuilder()
        for (ch in name) {
            if (ch.code in 0..127) {
                sb.append(ch)
            } else {
                try {
                    val arr = PinyinHelper.toHanyuPinyinStringArray(ch)
                    if (arr != null && arr.isNotEmpty()) {
                        val p = arr[0].replace("[^a-zA-Z]".toRegex(), "")
                        sb.append(p)
                    }
                } catch (_: Exception) {}
            }
        }
        return sb.toString().uppercase()
    }

    // 构建分组显示列表
    private fun buildSectionedDisplay(items: List<Pair<String, String>>): SectionedDisplayResult {
        val groups = sortedMapOf<Char, MutableList<Pair<Pair<String, String>, Int>>>()
        for (i in items.indices) {
            val pair = items[i]
            val (name, id) = pair
            val key = getPinyinInitial(name)
            groups.getOrPut(key) { mutableListOf() }.add(Pair(pair, i))
        }

        for ((k, v) in groups) {
            v.sortWith(compareBy { (pair, _) ->
                try {
                    nameToPinyin(pair.first)
                } catch (_: Exception) {
                    pair.first
                }
            })
        }

        val displayList = mutableListOf<Pair<Boolean, String>>()
        val dataIndexMap = mutableListOf<Int>()
        val sections = mutableListOf<String>()
        val positions = mutableListOf<Int>()
        var pos = 0
        for ((k, v) in groups) {
            val sectionTitle = if (k == '#') "#" else k.toString()
            sections.add(sectionTitle)
            positions.add(pos)
            displayList.add(Pair(true, sectionTitle))
            dataIndexMap.add(-1)
            pos++
            for ((pair, originalIndex) in v) {
                val (name, id) = pair
                displayList.add(Pair(false, name))
                dataIndexMap.add(originalIndex)
                pos++
            }
        }
        return SectionedDisplayResult(displayList, dataIndexMap.toIntArray(), sections.toTypedArray(), positions.toIntArray())
    }

    // 自定义 Adapter
    private inner class LightRegionAdapter(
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
                val hv = layoutInflater.inflate(R.layout.item_light_region_header, parent, false)
                val tv = hv.findViewById<TextView>(R.id.tv_region_header)
                tv.text = text
                hv
            } else {
                val hv = layoutInflater.inflate(R.layout.item_light_region, parent, false)
                val tv = hv.findViewById<TextView>(R.id.tv_region_name)
                tv.text = text
                hv
            }
        }

        override fun getSections(): Array<Any> = sectionsArr.map { it as Any }.toTypedArray()
        override fun getPositionForSection(sectionIndex: Int): Int {
            if (sectionIndex < 0) return 0
            if (sectionIndex >= sectionPositions.size) return displayItems.size - 1
            return sectionPositions[sectionIndex]
        }
        override fun getSectionForPosition(position: Int): Int {
            var si = 0
            for (i in sectionPositions.indices) {
                if (position >= sectionPositions[i]) si = i
                else break
            }
            return si
        }
    }

    // 连接侧边索引视图
    private fun attachSideIndex(sideIndexView: SideIndexView?, sections: Array<String>, positions: IntArray) {
        if (sideIndexView == null) return
        sideIndexView.setSections(sections, positions)
        sideIndexView.setOnSectionTouchListener { index, _ ->
            try {
                if (index >= 0 && index < positions.size) {
                    listView.setSelection(positions[index])
                }
            } catch (_: Exception) {}
        }
    }

    // 更新 ListView 数据
    private fun updateList(items: MutableList<Pair<String, String>>) {
        currentList.clear()
        currentList.addAll(items)
        if (items.isEmpty()) {
            listView.adapter = null
            return
        }

        val result = buildSectionedDisplay(items)
        displayItems = result.displayList
        displayToDataIndexMap = result.dataIndexMap
        val adapter = LightRegionAdapter(this, result.displayList, result.sections, result.positions)
        listView.adapter = adapter
        listView.isFastScrollEnabled = true
        listView.isFastScrollAlwaysVisible = false
        val sideIndex = findViewById<SideIndexView>(R.id.rs_side_index)
        attachSideIndex(sideIndex, result.sections, result.positions)
        sideIndex.visibility = if (result.sections.isNotEmpty()) View.VISIBLE else View.GONE
    }

    private fun getDataItemAtDisplayPosition(displayPosition: Int): Pair<String, String> {
        if (displayPosition < 0 || displayPosition >= displayToDataIndexMap.size) {
            return Pair("", "")
        }

        val dataIndex = displayToDataIndexMap[displayPosition]
        if (dataIndex == -1) {
            return Pair("", "")
        }

        if (dataIndex >= 0 && dataIndex < currentList.size) {
            return currentList[dataIndex]
        }

        return Pair("", "")
    }

    private fun loadRegionFromCache(key: String): String? {
        val cachedData = regionCachePrefs.getString(key, null)
        val cacheTime = regionCachePrefs.getLong("${key}_time", 0)
        val currentTime = System.currentTimeMillis()
        val cacheExpiry = 7 * 24 * 60 * 60 * 1000L
        if (cachedData != null && currentTime - cacheTime < cacheExpiry) {
            return cachedData
        }
        return null
    }

    private fun saveRegionToCache(key: String, data: String) {
        regionCachePrefs.edit()
            .putString(key, data)
            .putLong("${key}_time", System.currentTimeMillis())
            .apply()
    }
}
