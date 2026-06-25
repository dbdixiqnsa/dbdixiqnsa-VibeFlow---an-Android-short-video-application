package com.tiktok.android_app.fragments

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.AdapterView
import android.widget.ListView
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import com.tiktok.android_app.R
import com.tiktok.android_app.SectionedDisplayResult
import com.tiktok.android_app.config.MapConfig
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import android.util.Log
import android.widget.BaseAdapter
import android.widget.SectionIndexer
import android.view.ViewGroup
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import net.sourceforge.pinyin4j.PinyinHelper

/**
 * 浅色主题地区选择Fragment，直接嵌入在地址选择页面中
 */
class LightRegionSelectFragment : Fragment() {

    private var listView: ListView? = null
    private var tvSelected: TextView? = null
    private var tvBack: TextView? = null

    private val client = OkHttpClient()
    private val gson = Gson()

    private var displayItems: List<Pair<Boolean, String>> = emptyList()
    private var displayToDataIndexMap: IntArray = intArrayOf()
    private var currentList: MutableList<Pair<String, String>> = mutableListOf()

    private lateinit var regionCachePrefs: android.content.SharedPreferences

    // 当前选择的级别：0=省份列表，1=城市列表，2=区县列表
    private var currentLevel: Int = 0

    // 已选择的地区信息
    private var selectedProvince: Pair<String, String> = Pair("", "")
    private var selectedCity: Pair<String, String> = Pair("", "")
    private var selectedDistrict: Pair<String, String> = Pair("", "")

    // 回调接口
    interface OnRegionSelectedListener {
        fun onRegionSelected(location: String, province: String, city: String, district: String)
    }

    private var listener: OnRegionSelectedListener? = null

    fun setOnRegionSelectedListener(listener: OnRegionSelectedListener) {
        this.listener = listener
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.fragment_light_region_list, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        listView = view.findViewById(R.id.region_list)
        tvSelected = view.findViewById(R.id.region_selected_text)
        tvBack = view.findViewById(R.id.region_back)

        // 返回按钮点击事件
        tvBack?.setOnClickListener {
            if (!goBack()) {
                // 如果已经在第一级，通知父Activity处理返回
                requireActivity().onBackPressed()
            }
        }

        regionCachePrefs = requireContext().getSharedPreferences("region_cache", Context.MODE_PRIVATE)

        // 点击列表项，选择省份后切换到城市列表
        listView?.onItemClickListener = AdapterView.OnItemClickListener { _: AdapterView<*>, _: View, position: Int, _: Long ->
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
                    tvSelected?.text = location
                    listener?.onRegionSelected(location, selectedProvince.first, selectedCity.first, "")
                    requireActivity().setResult(Activity.RESULT_OK, Intent().apply {
                        putExtra("location", location)
                        putExtra("province", selectedProvince.first)
                        putExtra("city", selectedCity.first)
                        putExtra("district", "")
                    })
                    requireActivity().finish()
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
                    tvSelected?.text = location
                    listener?.onRegionSelected(location, selectedProvince.first, selectedCity.first, "")
                    requireActivity().setResult(Activity.RESULT_OK, Intent().apply {
                        putExtra("location", location)
                        putExtra("province", selectedProvince.first)
                        putExtra("city", selectedCity.first)
                        putExtra("district", "")
                    })
                    requireActivity().finish()
                } else {
                    // 选择区县
                    selectedDistrict = Pair(name, id)
                    updateSelectedText()
                    val location = "${selectedProvince.first} ${selectedCity.first} ${selectedDistrict.first}".trim()
                    tvSelected?.text = location
                    listener?.onRegionSelected(location, selectedProvince.first, selectedCity.first, selectedDistrict.first)
                    requireActivity().setResult(Activity.RESULT_OK, Intent().apply {
                        putExtra("location", location)
                        putExtra("province", selectedProvince.first)
                        putExtra("city", selectedCity.first)
                        putExtra("district", selectedDistrict.first)
                    })
                    requireActivity().finish()
                }
            }
        }

        // 加载省份列表
        fetchProvinces()
    }

    // 获取省份列表
    private fun fetchProvinces() {
        currentLevel = 0
        selectedProvince = Pair("", "")
        selectedCity = Pair("", "")
        selectedDistrict = Pair("", "")
        updateSelectedText()

        val cacheKey = "provinces"
        val cachedData = loadRegionFromCache(cacheKey)
        
        if (cachedData != null) {
            try {
                val parsed = JsonParser.parseString(cachedData).asJsonObject
                val result = parsed.getAsJsonArray("result")
                val list = parseProvinceOrChildren(result)
                updateTitleBar()
                updateList(list)
                return
            } catch (e: Exception) {
                Log.e("LightRegionFrag", "Failed to parse cached provinces", e)
            }
        }

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val tencentKey = MapConfig.getCurrentTencentMapKey()
                val url = "https://apis.map.qq.com/ws/district/v1/list?key=${URLEncoder.encode(tencentKey, "utf-8")}&struct_type=1&output=json"
                val req = Request.Builder().url(url).get().build()
                
                val (code, body) = withContext(Dispatchers.IO) {
                    val r = client.newCall(req).execute()
                    val b = try { r.body?.string() ?: "" } catch (e: Exception) { "" }
                    Pair(r.code, b)
                }
                
                val parsed = JsonParser.parseString(body).asJsonObject
                val status = parsed.get("status")?.asInt ?: -1
                
                if (status != 0) {
                    UnifiedToast.showCenter(requireContext(), "地区信息加载失败", ColorTheme.DARK_TRANSPARENT)
                    return@launch
                }
                
                val result = parsed.getAsJsonArray("result")
                val list = parseProvinceOrChildren(result)
                
                val gson = Gson()
                val sortedDataJson = gson.toJson(list)
                saveRegionToCache(cacheKey, sortedDataJson)
                
                updateList(list)
            } catch (e: Exception) {
                Log.e("LightRegionFrag", "fetchProvinces error", e)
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
                Log.e("LightRegionFrag", "Failed to parse cached cities", e)
            }
        }

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val encodedId = URLEncoder.encode(provinceId, "utf-8")
                val url = "https://apis.map.qq.com/ws/district/v1/getchildren?id=$encodedId&key=${URLEncoder.encode(MapConfig.getCurrentTencentMapKey(), "utf-8")}&output=json"
                val req = Request.Builder().url(url).get().build()

                val (code, body) = withContext(Dispatchers.IO) {
                    val r = client.newCall(req).execute()
                    val b = try { r.body?.string() ?: "" } catch (e: Exception) { "" }
                    Pair(r.code, b)
                }

                val parsed = JsonParser.parseString(body).asJsonObject
                val status = parsed.get("status")?.asInt ?: -1

                if (status != 0) {
                    UnifiedToast.showCenter(requireContext(), "地区信息加载失败", ColorTheme.DARK_TRANSPARENT)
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
                Log.e("LightRegionFrag", "fetchCities error", e)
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
                Log.e("LightRegionFrag", "Failed to parse cached districts", e)
            }
        }

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val encodedId = URLEncoder.encode(cityId, "utf-8")
                val url = "https://apis.map.qq.com/ws/district/v1/getchildren?id=$encodedId&key=${URLEncoder.encode(MapConfig.getCurrentTencentMapKey(), "utf-8")}&output=json"
                val req = Request.Builder().url(url).get().build()

                val (code, body) = withContext(Dispatchers.IO) {
                    val r = client.newCall(req).execute()
                    val b = try { r.body?.string() ?: "" } catch (e: Exception) { "" }
                    Pair(r.code, b)
                }

                val parsed = JsonParser.parseString(body).asJsonObject
                val status = parsed.get("status")?.asInt ?: -1

                if (status != 0) {
                    UnifiedToast.showCenter(requireContext(), "地区信息加载失败", ColorTheme.DARK_TRANSPARENT)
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
                Log.e("LightRegionFrag", "fetchDistricts error", e)
                updateList(mutableListOf())
            }
        }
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
        tvSelected?.text = sb.toString()
    }

    // 返回上一级
    fun goBack(): Boolean {
        return when (currentLevel) {
            1 -> {
                // 从城市列表返回省份列表
                selectedProvince = Pair("", "")
                selectedCity = Pair("", "")
                fetchProvinces()
                updateSelectedText()
                true
            }
            2 -> {
                // 从区县列表返回城市列表
                selectedCity = Pair("", "")
                selectedDistrict = Pair("", "")
                fetchCities(selectedProvince.second)
                updateSelectedText()
                true
            }
            else -> false
        }
    }

    // 更新标题栏显示
    private fun updateTitleBar() {
        when (currentLevel) {
            0 -> {
                tvBack?.visibility = View.GONE
            }
            1 -> {
                tvBack?.visibility = View.VISIBLE
            }
            2 -> {
                tvBack?.visibility = View.VISIBLE
            }
        }
    }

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
            Log.e("LightRegionFrag", "parseProvinceOrChildren error", e)
        }

        return list
    }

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

    private fun updateList(items: MutableList<Pair<String, String>>) {
        currentList.clear()
        currentList.addAll(items)
        if (items.isEmpty()) return

        val result = buildSectionedDisplay(items)
        displayItems = result.displayList
        displayToDataIndexMap = result.dataIndexMap
        
        val adapter = LightRegionAdapter(requireContext(), result.displayList, result.sections, result.positions)
        listView?.adapter = adapter
        listView?.isFastScrollEnabled = true
        
        // 不再使用侧边索引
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
