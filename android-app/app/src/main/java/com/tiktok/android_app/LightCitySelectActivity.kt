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
 * 浅色主题 - 城市选择页面
 *
 * 说明：
 * - 根据传入的省份ID获取该省份的所有城市
 * - 如果没有城市数据，提供"完成选择"选项
 * - 选择城市后跳转到区县选择页面
 */
class LightCitySelectActivity : AppCompatActivity() {

    // 列表视图
    private lateinit var listView: ListView
    private lateinit var tvCurrentLocation: TextView
    private lateinit var tvCurrentLabel: TextView
    private lateinit var locationDot: View
    private lateinit var tvBack: TextView

    private val client = OkHttpClient()
    private val gson = Gson()

    // 省份信息
    private lateinit var provinceId: String
    private lateinit var provinceName: String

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
        Log.d("LightCity", "LightCitySelectActivity onCreate")

        // 获取省份信息
        provinceId = intent.getStringExtra("province_id") ?: ""
        provinceName = intent.getStringExtra("province_name") ?: ""

        if (provinceId.isEmpty() || provinceName.isEmpty()) {
            UnifiedToast.showCenter(this, "省份信息不完整", ColorTheme.DARK_TRANSPARENT)
            finish()
            return
        }

        listView = findViewById(R.id.rs_list)
        tvCurrentLocation = findViewById(R.id.rs_current_location)
        tvCurrentLabel = findViewById(R.id.rs_current_label)
        locationDot = findViewById(R.id.rs_location_dot)
        tvBack = findViewById(R.id.rs_back)

        tvBack.setOnClickListener { onBackPressed() }

        // 设置为选择状态：绿色圆点，"选择地区"标签
        locationDot.backgroundTintList = getColorStateList(R.color.green)
        tvCurrentLabel.text = "选择地区"
        tvCurrentLocation.text = provinceName

        // 初始化SharedPreferences
        regionCachePrefs = getSharedPreferences("region_cache", Context.MODE_PRIVATE)

        // 点击列表项
        listView.onItemClickListener = AdapterView.OnItemClickListener { _: AdapterView<*>, _: View, position: Int, _: Long ->
            val (name, id) = getDataItemAtDisplayPosition(position)

            if (name == "完成选择" && id.isEmpty()) {
                // 用户选择"完成选择"，返回省一级结果
                val data = Intent().apply {
                    putExtra("location", provinceName)
                    putExtra("province", provinceName)
                    putExtra("city", "")
                    putExtra("district", "")
                }
                setResult(Activity.RESULT_OK, data)
                finish()
            } else {
                // 选择城市，跳转到区县选择页面
                val intent = Intent(this, LightDistrictSelectActivity::class.java).apply {
                    putExtra("province_name", provinceName)
                    putExtra("city_id", id)
                    putExtra("city_name", name)
                }
                startActivityForResult(intent, 1002)
            }
        }

        // 获取城市列表
        Log.d("LightCity", "calling fetchCities() for province: $provinceName ($provinceId)")
        fetchCities(provinceId)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 1002 && resultCode == Activity.RESULT_OK) {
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

    // 获取指定省份的城市列表
    private fun fetchCities(provinceId: String) {
        Log.d("LightCity", "fetchCities called with provinceId: $provinceId")

        // 先尝试从缓存加载
        val cacheKey = "children_$provinceId"
        val cachedData = loadRegionFromCache(cacheKey)
        if (cachedData != null) {
            try {
                val gson = Gson()
                val cachedList = try {
                    val type = object : TypeToken<List<Pair<String, String>>>() {}.type
                    gson.fromJson<List<Pair<String, String>>>(cachedData, type)
                } catch (e: Exception) {
                    Log.d("LightCity", "Using old cache format, parsing and sorting...")
                    val parsed = JsonParser.parseString(cachedData).asJsonObject
                    val result = parsed.getAsJsonArray("result")
                    parseProvinceOrChildren(result)
                }

                // 对于城市选择，如果缓存数据为空，添加"完成选择"选项
                val finalList = if (cachedList.isEmpty()) {
                    mutableListOf(Pair("完成选择", ""))
                } else {
                    cachedList.toMutableList()
                }

                updateList(finalList)
                Log.d("LightCity", "Loaded cities from cache for provinceId: $provinceId")
                return
            } catch (e: Exception) {
                Log.e("LightCity", "Failed to parse cached cities data for provinceId: $provinceId", e)
            }
        }

        // 从网络获取
        CoroutineScope(Dispatchers.Main).launch {
            Log.d("LightCity", "enter fetchCities coroutine provinceId=$provinceId")
            try {
                val encodedId = URLEncoder.encode(provinceId, "utf-8")
                val url = "https://apis.map.qq.com/ws/district/v1/getchildren?id=$encodedId&key=${URLEncoder.encode(MapConfig.getCurrentTencentMapKey(), "utf-8")}&output=json"
                val req = Request.Builder().url(url).get().build()

                val (code, body) = withContext(Dispatchers.IO) {
                    val r = client.newCall(req).execute()
                    val b = try { r.body?.string() ?: "" } catch (e: Exception) { "" }
                    Pair(r.code, b)
                }
                Log.d("LightCity", "fetchCities raw response code=$code body=$body")
                val parsed = JsonParser.parseString(body).asJsonObject
                val status = parsed.get("status")?.asInt ?: -1

                if (status != 0) {
                    UnifiedToast.showCenter(this@LightCitySelectActivity, "地区信息加载失败，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                    updateList(mutableListOf())
                    return@launch
                }

                val result = parsed.getAsJsonArray("result")
                val list = parseProvinceOrChildren(result)

                // 对于城市选择，如果没有城市数据，添加"完成选择"选项
                val finalList = if (list.isEmpty()) {
                    mutableListOf(Pair("完成选择", ""))
                } else {
                    list
                }

                // 保存数据到缓存
                val gson = Gson()
                val sortedDataJson = gson.toJson(finalList)
                saveRegionToCache(cacheKey, sortedDataJson)

                updateList(finalList)
            } catch (e: Exception) {
                Log.e("LightCity", "fetchCities error", e)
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
            Log.e("LightCity", "parseProvinceOrChildren error", e)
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
