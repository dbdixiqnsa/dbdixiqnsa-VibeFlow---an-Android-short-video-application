package com.tiktok.android_app

import android.app.Activity
import android.app.ProgressDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ArrayAdapter
import android.widget.PopupMenu
import android.widget.Spinner
import android.widget.AdapterView
import android.widget.ImageButton
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.ShopApiService
import com.tiktok.android_app.network.SubmitApplicationRequest
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.utils.UnifiedToast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import android.text.Editable
import android.text.TextWatcher
import android.widget.TextView
import androidx.core.view.WindowInsetsControllerCompat
import com.bumptech.glide.Glide
import com.google.gson.Gson
import java.io.File
import java.io.FileOutputStream

/**
 * 店铺提交表单页面
 * 说明：
 * - 表单字段与数据库 `shop_applications` + `shop_application_documents` 对应。
 * - 图片上传通过后台上传接口（后端负责将图片保存到阿里云 OSS 并返回 URL）。
 * - 支持编辑模式（从被拒绝状态进入），可回显已有数据和图片。
 */
class ShopSubmissionActivity : AppCompatActivity() {

    private val PICK_IMAGE_REQUEST = 6001
    private var currentImageTarget: Int = 0
    private var selectedImageUris = mutableMapOf<Int, Uri>()
    // 编辑模式相关变量
    private var isEditMode: Boolean = false  // 是否为修改申请资料模式
    private var editingApplicationId: Long = 0  // 正在编辑的申请ID
    // 已有文档的 OSS URL（用于回显图片，修改后会上传到新 URL 替换）
    private var existingDocUrls = mutableMapOf<Int, String>()  // imageIndex -> OSS URL
    private var existingDocTypes = mutableMapOf<Int, String>()  // imageIndex -> docType
    // 用户新选择的图片 Uri（仅新选择的图片才会上传到 OSS）
    private var newlySelectedUris = mutableMapOf<Int, Uri>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_shop_submission)

        // 设置软键盘调整模式，使用PAN模式确保输入框可见
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN)

        // 将状态栏设置为黑色图标（深色图标），适配白色/亮色背景
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.isAppearanceLightStatusBars = true
        } catch (_: Exception) {}

        // 自定义头部返回按钮绑定
        val btnBack = findViewById<ImageButton>(R.id.btn_back_submission)
        btnBack.setOnClickListener { finish() }

        // 绑定视图
        val etStoreName = findViewById<EditText>(R.id.et_store_name)
        val etContactName = findViewById<EditText>(R.id.et_contact_name)
        val etContactPhone = findViewById<EditText>(R.id.et_contact_phone)
        val etBusinessLicenseNo = findViewById<EditText>(R.id.et_business_license_no)
        val etLegalPersonId = findViewById<EditText>(R.id.et_legal_person_id)
        val etContactEmail = findViewById<EditText>(R.id.et_contact_email)

        // 获取滚动视图引用，用于处理键盘遮挡
        val scrollView = findViewById<androidx.core.widget.NestedScrollView>(R.id.nested_scroll_view)

        // 为所有输入框添加焦点监听器，确保键盘弹出时输入框可见
        val editTexts = listOf(etStoreName, etContactName, etContactPhone, etBusinessLicenseNo, etLegalPersonId, etContactEmail)
        editTexts.forEach { editText ->
            editText.setOnFocusChangeListener { view, hasFocus ->
                if (hasFocus) {
                    view.postDelayed({
                        try {
                            scrollView.smoothScrollTo(0, view.top - 100)
                        } catch (e: Exception) {}
                    }, 200)
                }
            }
        }
        val ivDoc1 = findViewById<ImageView>(R.id.iv_doc_1)
        val ivDoc2 = findViewById<ImageView>(R.id.iv_doc_2)
        val ivDoc3 = findViewById<ImageView>(R.id.iv_doc_3)
        val btnSubmit = findViewById<Button>(R.id.btn_submit_application)

        // ========== 判断是否为编辑模式 ==========
        editingApplicationId = intent.getLongExtra("applicationId", 0L)
        isEditMode = editingApplicationId > 0

        // 根据模式修改页面标题和按钮文案
        if (isEditMode) {
            btnSubmit.text = "确认修改并重新申请"
            // 更新页面标题
            try {
                val tvTitle = findViewById<TextView>(R.id.tv_submission_title)
                tvTitle.text = "修改申请资料"
            } catch (_: Exception) {}

            // 解析传入的已有数据并填充表单
            loadExistingApplicationData(etStoreName, etContactName, etContactPhone, etBusinessLicenseNo, etLegalPersonId, etContactEmail, ivDoc1, ivDoc2, ivDoc3)
        }

        // 处理商家类型选择
        var selectedMerchantType: String? = intent.getStringExtra("merchantType")

        // 使用 Spinner 展示下拉并显示当前选择
        val spinner = findViewById<Spinner>(R.id.spinner_merchant_type)
        val options = listOf("企业/公司", "个体工商户", "个人身份")
        val keys = listOf("COMPANY", "SOLE_PROPRIETOR", "INDIVIDUAL")
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, options)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter
        val initialIndex = selectedMerchantType?.let { keys.indexOf(it) } ?: 0
        spinner.setSelection(if (initialIndex >= 0) initialIndex else 0)
        selectedMerchantType = keys.getOrNull(spinner.selectedItemPosition) ?: keys[0]

        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: android.view.View?, position: Int, id: Long) {
                selectedMerchantType = keys[position]
            }
            override fun onNothingSelected(parent: AdapterView<*>) {}
        }

        // 选择图片（每个 ImageView 可点击选择一张图片）
        ivDoc1.setOnClickListener {
            currentImageTarget = 1
            pickImage()
        }
        ivDoc2.setOnClickListener {
            currentImageTarget = 2
            pickImage()
        }
        ivDoc3.setOnClickListener {
            currentImageTarget = 3
            pickImage()
        }

        // 删除按钮：编辑模式下清除新选择的图片 Uri，回退到显示已有图片
        val btnRemove1 = findViewById<ImageButton>(R.id.btn_remove_1)
        val btnRemove2 = findViewById<ImageButton>(R.id.btn_remove_2)
        btnRemove1?.setOnClickListener {
            newlySelectedUris.remove(1)
            selectedImageUris.remove(1)
            val existingUrl = existingDocUrls[1]
            if (existingUrl != null) {
                Glide.with(this).load(existingUrl).centerCrop().into(ivDoc1)
                findViewById<ImageView>(R.id.iv_add_1).visibility = View.GONE
                btnRemove1.visibility = View.VISIBLE
            } else {
                ivDoc1.setImageResource(0)
                findViewById<ImageView>(R.id.iv_add_1).visibility = View.VISIBLE
                btnRemove1.visibility = View.GONE
            }
        }
        btnRemove2?.setOnClickListener {
            newlySelectedUris.remove(2)
            selectedImageUris.remove(2)
            val existingUrl = existingDocUrls[2]
            if (existingUrl != null) {
                Glide.with(this).load(existingUrl).centerCrop().into(ivDoc2)
                findViewById<ImageView>(R.id.iv_add_2).visibility = View.GONE
                btnRemove2.visibility = View.VISIBLE
            } else {
                ivDoc2.setImageResource(0)
                findViewById<ImageView>(R.id.iv_add_2).visibility = View.VISIBLE
                btnRemove2.visibility = View.GONE
            }
        }

        // 提交表单
        btnSubmit.setOnClickListener {
            val userId = intent.getLongExtra("userId", 0L)
            if (userId <= 0) {
                UnifiedToast.showErrorCenter(this, "用户信息缺失，请重新登录", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }

            val storeName = etStoreName.text.toString().trim()
            val contactName = etContactName.text.toString().trim()
            val contactPhone = etContactPhone.text.toString().trim()
            val contactEmail = etContactEmail.text.toString().trim()
            val licenseNo = etBusinessLicenseNo.text.toString().trim()
            val legalPersonIdVal = etLegalPersonId.text.toString().trim()

            // 验证必填项
            val missingFields = mutableListOf<String>()
            if (storeName.isEmpty()) missingFields.add("店铺名称")
            if (contactName.isEmpty()) missingFields.add("联系人")
            if (contactPhone.isEmpty()) missingFields.add("联系电话")
            if (licenseNo.isEmpty()) missingFields.add("营业执照编号")
            if (legalPersonIdVal.isEmpty()) missingFields.add("法定代表人身份证号")

            // 验证必填图片：身份证人像面和国徽面
            // 编辑模式下：只要有（新选择的或已有的）图片即算通过
            // 新申请模式下：检查 selectedImageUris（普通模式选图）或 newlySelectedUris（编辑模式选图）
            val hasDoc1 = newlySelectedUris.containsKey(1) || existingDocUrls.containsKey(1) || selectedImageUris.containsKey(1)
            val hasDoc2 = newlySelectedUris.containsKey(2) || existingDocUrls.containsKey(2) || selectedImageUris.containsKey(2)
            if (!hasDoc1) missingFields.add("身份证人像面")
            if (!hasDoc2) missingFields.add("身份证国徽面")

            if (missingFields.isNotEmpty()) {
                val fieldNames = missingFields.joinToString("、")
                UnifiedToast.showErrorCenter(this, "请填写必填项：$fieldNames", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }

            // 验证格式
            val formatErrors = mutableListOf<String>()
            if (!isValidPhoneNumber(contactPhone)) {
                formatErrors.add("联系电话格式不正确")
            }
            if (contactEmail.isNotEmpty() && !isValidEmail(contactEmail)) {
                formatErrors.add("联系人邮箱格式不正确")
            }
            if (!isValidIdCard(legalPersonIdVal)) {
                formatErrors.add("法定代表人身份证号格式不正确")
            }

            if (formatErrors.isNotEmpty()) {
                val errorMessages = formatErrors.joinToString("\n")
                UnifiedToast.showErrorCenter(this, errorMessages, com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }

            // 显示进度对话框
            val progressDialog = ProgressDialog(this).apply {
                setMessage(if (isEditMode) "正在保存修改..." else "正在提交申请...")
                setCancelable(false)
                setProgressStyle(ProgressDialog.STYLE_SPINNER)
                show()
            }

            // 异步上传图片并提交/更新申请
            lifecycleScope.launch {
                val documents = mutableListOf<Map<String, Any>>()

                withContext(Dispatchers.Main) {
                    progressDialog.setMessage(if (isEditMode) "正在上传新图片..." else "正在上传图片...")
                }

                if (isEditMode) {
                    // 编辑模式：先上传用户新选择的图片
                    for ((index, uri) in newlySelectedUris) {
                        val docInfo = uploadImageToServerWithInfo(uri, index)
                        if (docInfo != null) {
                            documents.add(docInfo)
                        }
                    }
                    // 未重新选择的已有图片，保留原 OSS URL
                    for ((index, url) in existingDocUrls) {
                        if (!newlySelectedUris.containsKey(index)) {
                            val docType = existingDocTypes[index] ?: getDocTypeByIndex(index)
                            documents.add(mapOf(
                                "url" to url,
                                "docType" to docType,
                                "filename" to ""
                            ))
                        }
                    }
                } else {
                    // 新申请模式：上传所有选中的图片
                    for ((index, uri) in selectedImageUris) {
                        val docInfo = uploadImageToServerWithInfo(uri, index)
                        if (docInfo != null) {
                            documents.add(docInfo)
                        }
                    }
                }

                withContext(Dispatchers.Main) {
                    progressDialog.setMessage(if (isEditMode) "正在保存修改..." else "正在提交申请...")
                }

                withContext(Dispatchers.IO) {
                    try {
                        val api = ApiClient.createService(ShopApiService::class.java)
                        val payload = SubmitApplicationRequest(
                            userId = userId,
                            merchantType = selectedMerchantType ?: "",
                            storeName = storeName,
                            contactName = contactName,
                            contactPhone = contactPhone,
                            contactEmail = contactEmail.ifBlank { null },
                            businessLicenseNo = licenseNo.ifBlank { null },
                            legalPersonId = legalPersonIdVal.ifBlank { null },
                            documents = documents
                        )

                        val resp = if (isEditMode) {
                            // 编辑模式：调用更新接口
                            api.updateApplication(editingApplicationId, payload)
                        } else {
                            // 新申请模式：调用提交接口
                            api.submitApplication(payload)
                        }

                        if (resp.isSuccessful && resp.body() != null && resp.body()!!.code == 200) {
                            withContext(Dispatchers.Main) {
                                progressDialog.dismiss()
                                val msg = if (isEditMode) "重新申请已提交" else "申请提交成功"
                                UnifiedToast.showCenter(this@ShopSubmissionActivity, msg, ColorTheme.DARK_TRANSPARENT)
                                setResult(Activity.RESULT_OK)
                                finish()
                            }
                        } else {
                            val code = resp.code()
                            val apiMessage = resp.body()?.message ?: ""
                            withContext(Dispatchers.Main) {
                                progressDialog.dismiss()
                                val msg = if (isEditMode) "修改失败" else "提交失败"
                                UnifiedToast.showErrorCenter(this@ShopSubmissionActivity, "$msg：HTTP $code $apiMessage", ColorTheme.DARK_TRANSPARENT)
                            }
                        }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            progressDialog.dismiss()
                            val msg = if (isEditMode) "修改异常" else "提交异常"
                            UnifiedToast.showErrorCenter(this@ShopSubmissionActivity, "$msg：${e.message}", ColorTheme.DARK_TRANSPARENT)
                        }
                    }
                }
            }
        }
    }

    /**
     * 解析并加载已有申请数据到表单（编辑模式）
     */
    private fun loadExistingApplicationData(
        etStoreName: EditText,
        etContactName: EditText,
        etContactPhone: EditText,
        etBusinessLicenseNo: EditText,
        etLegalPersonId: EditText,
        etContactEmail: EditText,
        ivDoc1: ImageView,
        ivDoc2: ImageView,
        ivDoc3: ImageView
    ) {
        // 填充表单字段
        val storeName = intent.getStringExtra("storeName") ?: ""
        val contactName = intent.getStringExtra("contactName") ?: ""
        val contactPhone = intent.getStringExtra("contactPhone") ?: ""
        val businessLicenseNo = intent.getStringExtra("businessLicenseNo") ?: ""
        val legalPersonId = intent.getStringExtra("legalPersonId") ?: ""
        val contactEmail = intent.getStringExtra("contactEmail") ?: ""

        etStoreName.setText(storeName)
        etContactName.setText(contactName)
        etContactPhone.setText(contactPhone)
        etBusinessLicenseNo.setText(businessLicenseNo)
        etLegalPersonId.setText(legalPersonId)
        etContactEmail.setText(contactEmail)

        // 解析并加载文档图片
        val documentsJson = intent.getStringExtra("documentsJson") ?: ""
        if (documentsJson.isNotEmpty()) {
            try {
                val gson = Gson()
                val type = object : com.google.gson.reflect.TypeToken<List<Map<String, String>>>() {}.type
                val docs: List<Map<String, String>> = gson.fromJson(documentsJson, type)

                for (doc in docs) {
                    val url = doc["url"] ?: continue
                    val docType = doc["docType"] ?: ""

                    // 根据 docType 确定对应的图片索引
                    // docType: id_card_front(国徽面/正面) -> 2, id_card_back(人像面/反面) -> 1, business_license -> 3
                    val imageIndex = when (docType) {
                        "id_card_front" -> 2   // 国徽面
                        "id_card_back" -> 1    // 人像面
                        "business_license" -> 3 // 营业执照
                        else -> {
                            if (!existingDocUrls.containsKey(1)) 1
                            else if (!existingDocUrls.containsKey(2)) 2
                            else if (!existingDocUrls.containsKey(3)) 3
                            else 1
                        }
                    }

                    existingDocUrls[imageIndex] = url
                    existingDocTypes[imageIndex] = docType

                    // 使用 Glide 加载已有图片到 ImageView
                    val iv = when (imageIndex) {
                        1 -> ivDoc1
                        2 -> ivDoc2
                        3 -> ivDoc3
                        else -> null
                    }

                    if (iv != null) {
                        Glide.with(this)
                            .load(url)
                            .centerCrop()
                            .into(iv)

                        // 隐藏加号，显示删除按钮
                        when (imageIndex) {
                            1 -> {
                                findViewById<ImageView>(R.id.iv_add_1).visibility = View.GONE
                                findViewById<ImageButton>(R.id.btn_remove_1).visibility = View.VISIBLE
                            }
                            2 -> {
                                findViewById<ImageView>(R.id.iv_add_2).visibility = View.GONE
                                findViewById<ImageButton>(R.id.btn_remove_2).visibility = View.VISIBLE
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("ShopSubmission", "解析已有文档数据失败: ${e.message}")
            }
        }
    }

    /**
     * 根据图片索引获取 docType
     */
    private fun getDocTypeByIndex(index: Int): String {
        return when (index) {
            1 -> "id_card_back"     // 人像面
            2 -> "id_card_front"    // 国徽面
            3 -> "business_license" // 营业执照
            else -> "other"
        }
    }

    // 打开系统相册选择图片
    private fun pickImage() {
        val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        intent.type = "image/*"
        startActivityForResult(intent, PICK_IMAGE_REQUEST)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK_IMAGE_REQUEST && resultCode == Activity.RESULT_OK) {
            val uri = data?.data ?: return

            // 编辑模式下：新选择的图片记录到 newlySelectedUris
            if (isEditMode) {
                newlySelectedUris[currentImageTarget] = uri
            }
            selectedImageUris[currentImageTarget] = uri

            // 显示选择的图片到对应 ImageView
            val iv = when (currentImageTarget) {
                1 -> findViewById<ImageView>(R.id.iv_doc_1)
                2 -> findViewById<ImageView>(R.id.iv_doc_2)
                3 -> findViewById<ImageView>(R.id.iv_doc_3)
                else -> null
            }
            iv?.setImageURI(uri)

            // 隐藏中间加号，显示删除按钮
            when (currentImageTarget) {
                1 -> {
                    findViewById<ImageView>(R.id.iv_add_1).visibility = View.GONE
                    findViewById<ImageButton>(R.id.btn_remove_1).visibility = View.VISIBLE
                }
                2 -> {
                    findViewById<ImageView>(R.id.iv_add_2).visibility = View.GONE
                    findViewById<ImageButton>(R.id.btn_remove_2).visibility = View.VISIBLE
                }
            }
        }
    }

    // 将选中的图片上传到后端（返回完整的文档信息）
    private suspend fun uploadImageToServerWithInfo(uri: Uri, imageIndex: Int): Map<String, Any>? {
        return withContext(Dispatchers.IO) {
            try {
                val file = createTempFileFromUri(uri)
                val requestBody = file.asRequestBody("image/*".toMediaTypeOrNull())
                val part = MultipartBody.Part.createFormData("file", file.name, requestBody)
                val api = ApiClient.createService(ShopApiService::class.java)
                val resp = api.uploadApplicationFile(part)
                if (resp.isSuccessful && resp.body() != null && resp.body()!!.code == 200) {
                    val dataMap = resp.body()!!.data
                    val url = dataMap?.get("url") ?: dataMap?.values?.firstOrNull()
                    if (url != null) {
                        val docType = when (imageIndex) {
                            1 -> "id_card_back"     // 人像面（反面）
                            2 -> "id_card_front"    // 国徽面（正面）
                            3 -> "business_license" // 营业执照
                            else -> "other"
                        }

                        android.util.Log.d("ShopSubmission", "图片索引 $imageIndex -> docType: $docType")

                        return@withContext mapOf(
                            "url" to url,
                            "docType" to docType,
                            "filename" to file.name
                        )
                    }
                }
                return@withContext null
            } catch (e: Exception) {
                return@withContext null
            }
        }
    }

    // 将 Uri 写入临时文件用于 Multipart 上传
    private fun createTempFileFromUri(uri: Uri): File {
        val inputStream = contentResolver.openInputStream(uri)!!
        val tempFile = File.createTempFile("upload_", ".jpg", cacheDir)
        val output = FileOutputStream(tempFile)
        inputStream.copyTo(output)
        output.close()
        inputStream.close()
        return tempFile
    }

    // 验证手机号格式
    private fun isValidPhoneNumber(phone: String): Boolean {
        val phoneRegex = Regex("^1[3-9]\\d{9}$")
        return phoneRegex.matches(phone)
    }

    // 验证邮箱格式
    private fun isValidEmail(email: String): Boolean {
        val emailRegex = Regex("^[\\w.-]+@[\\w.-]+\\.[a-zA-Z]{2,}$")
        return emailRegex.matches(email)
    }

    // 验证身份证号格式
    private fun isValidIdCard(idCard: String): Boolean {
        val idCardRegex = Regex("^\\d{15}(\\d{2}[0-9X])?$")
        if (!idCardRegex.matches(idCard)) return false
        if (idCard.length == 18) {
            return isValidIdCardChecksum(idCard)
        }
        return true
    }

    // 验证18位身份证校验码
    private fun isValidIdCardChecksum(idCard: String): Boolean {
        if (idCard.length != 18) return false
        val weights = intArrayOf(7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2)
        val checkCodes = charArrayOf('1', '0', 'X', '9', '8', '7', '6', '5', '4', '3', '2')

        try {
            var sum = 0
            for (i in 0..16) {
                sum += (idCard[i] - '0') * weights[i]
            }
            val checkCode = checkCodes[sum % 11]
            return idCard[17].toUpperCase() == checkCode
        } catch (e: Exception) {
            return false
        }
    }
}
