package com.tiktok.android_app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager
import android.util.Log
import android.widget.TextView
import android.widget.Toast
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText
import com.tiktok.android_app.network.AddressRequest
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.utils.JwtUtils
import kotlinx.coroutines.*

/**
 * 新建/编辑收货地址页面
 * 包含收货人姓名、手机号、地区选择、详细地址、设为默认地址
 */
class AddAddressActivity : AppCompatActivity() {

    private lateinit var etRecipient: TextInputEditText
    private lateinit var etPhone: TextInputEditText
    private lateinit var tvRegion: android.widget.TextView
    private lateinit var etDetailAddress: TextInputEditText
    private lateinit var switchDefault: SwitchMaterial
    private lateinit var btnSave: android.widget.TextView
    private lateinit var regionContainer: View
    private lateinit var tvTitle: android.widget.TextView

    // 地址信息（从地图选址/地区选择返回）
    private var selectedProvince: String = ""
    private var selectedCity: String = ""
    private var selectedDistrict: String = ""
    private var selectedDetailAddress: String = ""

    // 从地图选址返回的完整地址
    private var fullAddressFromMap: String = ""
    private var latitude: Double = 0.0
    private var longitude: Double = 0.0

    // 编辑模式
    private var isEditMode: Boolean = false
    private var editAddressId: Long = 0
    private var originalAddress: com.tiktok.android_app.network.AddressResponse? = null

    companion object {
        private const val TAG = "AddAddressActivity"
        const val REQUEST_ADDRESS_PICKER = 1001

        // 传入参数
        const val EXTRA_ADDRESS_ID = "address_id"
        const val EXTRA_IS_EDIT = "is_edit"

        // 返回结果
        const val RESULT_RECIPIENT = "result_recipient"
        const val RESULT_PHONE = "result_phone"
        const val RESULT_PROVINCE = "result_province"
        const val RESULT_CITY = "result_city"
        const val RESULT_DISTRICT = "result_district"
        const val RESULT_DETAIL_ADDRESS = "result_detail_address"
        const val RESULT_FULL_ADDRESS = "result_full_address"
        const val RESULT_LATITUDE = "result_latitude"
        const val RESULT_LONGITUDE = "result_longitude"
        const val RESULT_IS_DELETE = "result_is_delete"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_address)

        // 设置状态栏图标为黑色（浅色模式）
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.setSystemBarsAppearance(
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }

        initViews()
        setupListeners()
        preloadUserPhone()
    }

    private fun initViews() {
        etRecipient = findViewById(R.id.et_recipient)
        etPhone = findViewById(R.id.et_phone)
        tvRegion = findViewById(R.id.tv_region)
        etDetailAddress = findViewById(R.id.et_detail_address)
        switchDefault = findViewById(R.id.switch_default)
        btnSave = findViewById(R.id.btn_save)
        regionContainer = findViewById(R.id.region_container)
        tvTitle = findViewById(R.id.tv_title)

        // 返回按钮
        try {
            findViewById<View>(R.id.add_address_back).setOnClickListener { finish() }
        } catch (_: Exception) {}

        // 检查是否是编辑模式
        isEditMode = intent.getBooleanExtra(EXTRA_IS_EDIT, false)
        editAddressId = intent.getLongExtra(EXTRA_ADDRESS_ID, 0)
        if (isEditMode && editAddressId > 0) {
            tvTitle.text = "修改地址"
            btnSave.text = "保存修改"
            loadAddressData()
        } else {
            // 修复：如果声称是编辑模式但地址ID无效，强制降级为新建模式
            if (isEditMode && editAddressId <= 0) {
                Log.e(TAG, "initViews: 编辑模式但地址ID无效，强制降级为新建模式")
            }
            isEditMode = false
            editAddressId = 0
            tvTitle.text = "新建地址"
            btnSave.text = "保存"
        }
    }

    private fun setupListeners() {
        // 地区选择点击事件
        regionContainer.setOnClickListener {
            // 跳转到地图选址页面
            val intent = Intent(this, AddressPickerActivity::class.java)
            startActivityForResult(intent, REQUEST_ADDRESS_PICKER)
        }

        // 保存按钮点击事件
        btnSave.setOnClickListener {
            saveAddress()
        }
    }

    /**
     * 预填用户手机号
     */
    private fun preloadUserPhone() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                val phone = prefs.getString("user_phone", "") ?: ""
                if (phone.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        etPhone.setText(phone)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "preloadUserPhone failed", e)
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_ADDRESS_PICKER && resultCode == Activity.RESULT_OK) {
            // 从地图选址页面返回
            val fullAddress = data?.getStringExtra("address_text") ?: ""
            val addressDetail = data?.getStringExtra("address_detail") ?: ""

            // 尝试获取地区选择返回的详细信息
            val province = data?.getStringExtra("province") ?: ""
            val city = data?.getStringExtra("city") ?: ""
            val district = data?.getStringExtra("district") ?: ""

            latitude = data?.getDoubleExtra("latitude", 0.0) ?: 0.0
            longitude = data?.getDoubleExtra("longitude", 0.0) ?: 0.0

            Log.d(TAG, "onActivityResult: address_text=$fullAddress, address_detail=$addressDetail")
            Log.d(TAG, "onActivityResult: province=$province, city=$city, district=$district")

            if (province.isNotEmpty() || city.isNotEmpty() || district.isNotEmpty()) {
                // 地区选择返回的详细信息
                selectedProvince = province
                selectedCity = city
                selectedDistrict = district
                selectedDetailAddress = addressDetail

                // 显示地区信息
                val regionText = buildString {
                    selectedProvince.takeIf { it.isNotEmpty() }?.let { append(it) }
                    selectedCity.takeIf { it.isNotEmpty() }?.let {
                        if (isNotEmpty()) append(" ")
                        append(it)
                    }
                    selectedDistrict.takeIf { it.isNotEmpty() }?.let {
                        if (isNotEmpty()) append(" ")
                        append(it)
                    }
                }

                runOnUiThread {
                    if (regionText.isNotEmpty()) {
                        tvRegion.text = regionText
                        tvRegion.setTextColor(getColor(R.color.black))
                    } else {
                        tvRegion.text = "请选择省市区"
                        tvRegion.setTextColor(getColor(R.color.red))
                    }
                    // 设置详细地址
                    etDetailAddress.setText(selectedDetailAddress)
                }
            } else if (addressDetail.isNotBlank()) {
                // 地图选址返回的地址，需要解析
                // 先用完整地址（addressDetail）解析省市区，然后将POI名称（fullAddress）追加到详细地址后面
                fullAddressFromMap = fullAddress
                parseAndSetAddress(addressDetail, fullAddress)
            } else if (fullAddress.isNotBlank()) {
                fullAddressFromMap = fullAddress
                parseAndSetAddress(fullAddress, addressDetail)
            }
        }
    }

    /**
     * 解析地址字符串，拆分出省、市、区和详细地址
     */
    private fun parseAndSetAddress(fullAddress: String, detailAddress: String) {
        if (fullAddress.isBlank()) {
            return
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
            val parsedDetailAddress = remaining.trim()

            // 更新UI
            selectedProvince = province ?: ""
            selectedCity = city ?: ""
            selectedDistrict = district ?: ""
            // 详细地址 = 解析出的地址 + POI名称
            selectedDetailAddress = if (parsedDetailAddress.isNotEmpty()) {
                parsedDetailAddress + detailAddress
            } else {
                detailAddress
            }

            // 显示地区信息
            val regionText = buildString {
                selectedProvince.takeIf { it.isNotEmpty() }?.let { append(it) }
                selectedCity.takeIf { it.isNotEmpty() }?.let {
                    if (isNotEmpty()) append(" ")
                    append(it)
                }
                selectedDistrict.takeIf { it.isNotEmpty() }?.let {
                    if (isNotEmpty()) append(" ")
                    append(it)
                }
            }

            runOnUiThread {
                if (regionText.isNotEmpty()) {
                    tvRegion.text = regionText
                    tvRegion.setTextColor(getColor(R.color.black))
                } else {
                    tvRegion.text = "未能识别省市区信息"
                    tvRegion.setTextColor(getColor(R.color.red))
                }

                // 设置详细地址
                etDetailAddress.setText(selectedDetailAddress)
            }

            Log.d(TAG, "parseAddress: province=$selectedProvince, city=$selectedCity, district=$selectedDistrict, detail=$selectedDetailAddress")

        } catch (e: Exception) {
            Log.e(TAG, "parseAndSetAddress failed", e)
            // 如果解析失败，将完整地址 + POI名称设置为详细地址
            selectedDetailAddress = if (fullAddress.isNotEmpty() && detailAddress.isNotEmpty()) {
                fullAddress + detailAddress
            } else {
                fullAddressFromMap
            }
            runOnUiThread {
                tvRegion.text = "请手动选择省市区"
                tvRegion.setTextColor(getColor(R.color.red))
                etDetailAddress.setText(selectedDetailAddress)
            }
        }
    }

    /**
     * 加载现有地址数据（编辑模式）
     */
    private fun loadAddressData() {
        if (editAddressId == 0L) {
            Log.e(TAG, "loadAddressData: 无效的地址ID")
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val api = ApiClient.createService(UserApiService::class.java)
                val response = api.getAddress(editAddressId)

                withContext(Dispatchers.Main) {
                    if (response.isSuccessful && response.body()?.code == 200) {
                        val addressData = response.body()?.data as? com.tiktok.android_app.network.AddressResponse
                        if (addressData != null) {
                            originalAddress = addressData
                            // 填充表单数据
                            etRecipient.setText(addressData.recipient ?: "")
                            etPhone.setText(addressData.phone ?: "")

                            // 设置地区信息
                            selectedProvince = addressData.province ?: ""
                            selectedCity = addressData.city ?: ""
                            selectedDistrict = addressData.district ?: ""

                            val regionText = buildString {
                                selectedProvince.takeIf { it.isNotEmpty() }?.let { append(it) }
                                selectedCity.takeIf { it.isNotEmpty() }?.let {
                                    if (isNotEmpty()) append(" ")
                                    append(it)
                                }
                                selectedDistrict.takeIf { it.isNotEmpty() }?.let {
                                    if (isNotEmpty()) append(" ")
                                    append(it)
                                }
                            }

                            if (regionText.isNotEmpty()) {
                                tvRegion.text = regionText
                                tvRegion.setTextColor(getColor(R.color.black))
                            } else {
                                tvRegion.text = "请选择省市区"
                                tvRegion.setTextColor(getColor(R.color.red))
                            }

                            // 设置详细地址（使用单独的详细地址字段，避免与省市区重复）
                            etDetailAddress.setText(addressData.address ?: addressData.fullAddress ?: "")
                            switchDefault.isChecked = addressData.isDefault ?: false

                            Log.d(TAG, "loadAddressData: 成功加载地址数据")
                        } else {
                            Log.e(TAG, "loadAddressData: 地址数据为空")
                        }
                    } else {
                        Log.e(TAG, "loadAddressData: 获取地址失败")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "loadAddressData failed", e)
            }
        }
    }

    /**
     * 保存地址到数据库
     */
    private fun saveAddress() {
        val recipient = etRecipient.text?.toString()?.trim() ?: ""
        val phone = etPhone.text?.toString()?.trim() ?: ""
        val detailAddress = etDetailAddress.text?.toString()?.trim() ?: ""
        val isDefault = switchDefault.isChecked

        // 验证输入
        if (recipient.isEmpty()) {
            showSuccessToast("请输入收货人姓名")
            etRecipient.requestFocus()
            return
        }

        if (phone.isEmpty()) {
            showSuccessToast("请输入手机号")
            etPhone.requestFocus()
            return
        }

        // 验证手机号格式
        if (!isValidPhone(phone)) {
            showSuccessToast("请输入正确的手机号")
            etPhone.requestFocus()
            return
        }

        if (selectedProvince.isEmpty() && selectedCity.isEmpty() && selectedDistrict.isEmpty()) {
            showSuccessToast("请选择地区")
            return
        }

        if (detailAddress.isEmpty()) {
            showSuccessToast("请输入详细地址")
            etDetailAddress.requestFocus()
            return
        }

        // 检查登录状态
        val userId = getCurrentUserId()
        if (userId == 0L) {
            showSuccessToast("请先登录")
            return
        }

        // 显示加载状态
        btnSave.isEnabled = false
        btnSave.text = if (isEditMode) "保存中..." else "保存中..."

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val request = AddressRequest(
                    recipient = recipient,
                    phone = phone,
                    province = selectedProvince.takeIf { it.isNotEmpty() },
                    city = selectedCity.takeIf { it.isNotEmpty() },
                    district = selectedDistrict.takeIf { it.isNotEmpty() },
                    address = detailAddress,
                    postalCode = null,
                    isDefault = isDefault
                )
                Log.d(TAG, "saveAddress: 发送数据 - recipient=$recipient, phone=$phone, province=${selectedProvince}, city=${selectedCity}, district=${selectedDistrict}, address=$detailAddress")

                val api = ApiClient.createService(UserApiService::class.java)
                val response: retrofit2.Response<*>

                if (isEditMode) {
                    // 编辑模式：更新地址
                    response = api.updateAddress(editAddressId, request)
                } else {
                    // 新建模式：添加地址
                    response = api.addAddress(request)
                }

                Log.d(TAG, "saveAddress: 响应 - code=${response.code()}, body=${response.body()}")

                withContext(Dispatchers.Main) {
                    if (response.isSuccessful && response.body()?.code == 200) {
                        Log.d(TAG, "saveAddress: 成功")
                        showSuccessToast(if (isEditMode) "修改成功" else "收货地址保存成功")

                        // 返回结果给调用方
                        val resultIntent = Intent().apply {
                            putExtra(RESULT_RECIPIENT, recipient)
                            putExtra(RESULT_PHONE, phone)
                            putExtra(RESULT_PROVINCE, selectedProvince)
                            putExtra(RESULT_CITY, selectedCity)
                            putExtra(RESULT_DISTRICT, selectedDistrict)
                            putExtra(RESULT_DETAIL_ADDRESS, detailAddress)
                            putExtra(RESULT_FULL_ADDRESS, fullAddressFromMap)
                            putExtra(RESULT_LATITUDE, latitude)
                            putExtra(RESULT_LONGITUDE, longitude)
                            putExtra(RESULT_IS_DELETE, false)
                        }
                        setResult(RESULT_OK, resultIntent)
                        finish()
                    } else {
                        val errorMsg = response.body()?.message ?: "保存失败"
                        UnifiedToast.showCenter(this@AddAddressActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                        Log.e(TAG, "saveAddress: $errorMsg")
                        btnSave.isEnabled = true
                        btnSave.text = if (isEditMode) "保存修改" else "保存"
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    UnifiedToast.showCenter(this@AddAddressActivity, "保存失败: ${e.message}", ColorTheme.DARK_TRANSPARENT)
                    Log.e(TAG, "saveAddress failed", e)
                    btnSave.isEnabled = true
                    btnSave.text = if (isEditMode) "保存修改" else "保存"
                }
            }
        }
    }

    /**
     * 验证手机号格式
     */
    private fun isValidPhone(phone: String): Boolean {
        // 中国手机号：11位，以1开头
        val phonePattern = "^1[3-9]\\d{9}$".toRegex()
        return phonePattern.matches(phone)
    }

    /**
     * 获取当前用户ID
     */
    private fun getCurrentUserId(): Long {
        return try {
            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            val token = prefs.getString("user_token", "") ?: ""
            if (token.isNotEmpty()) {
                JwtUtils.getUserIdFromToken(token) ?: 0L
            } else {
                0L
            }
        } catch (e: Exception) {
            0L
        }
    }

    /**
     * 显示成功提示（居中显示）
     */
    private fun showSuccessToast(message: String = "设置成功") {
        val toastView = layoutInflater.inflate(R.layout.toast_center_white, null)
        val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
        tv.text = message
        val toast = Toast(this)
        toast.view = toastView
        toast.duration = Toast.LENGTH_SHORT
        toast.setGravity(android.view.Gravity.CENTER, 0, 0)
        toast.show()
    }
}
