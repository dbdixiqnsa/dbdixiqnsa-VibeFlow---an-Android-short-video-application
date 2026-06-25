package com.tiktok.android_app

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.network.UserUpdateRequest
import com.tiktok.android_app.widget.CircleImageView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.Intent
import android.provider.MediaStore
import android.net.Uri
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MultipartBody
import java.io.ByteArrayOutputStream
import java.io.InputStream
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.content.ContextCompat
import android.view.Gravity
import android.view.LayoutInflater
import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.graphics.Color
import android.view.View
import android.view.WindowManager
import android.widget.Switch
import android.widget.DatePicker
import android.widget.ProgressBar
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.Calendar

/**
 * 个人信息编辑页面
 */
class EditProfileActivity : AppCompatActivity() {

    private val PREFS_NAME = "user_prefs"
    private val PREF_KEY_AVATAR = "avatar_url"
    private val PREF_KEY_BACKGROUND_COVER = "background_cover_url"

    private lateinit var tvUsername: TextView
    private lateinit var tvSignatureValue: TextView
    private lateinit var btnBack: LinearLayout
    private lateinit var btnChangeCover: LinearLayout
    private lateinit var avatarView: CircleImageView
    private lateinit var ivProfileCover: ImageView
    private lateinit var tvGender: TextView
    private lateinit var tvBirthday: TextView
    private lateinit var tvLocation: TextView
    private lateinit var tvAccount: TextView
    private lateinit var rowName: android.widget.LinearLayout
    private lateinit var progressOverlay: FrameLayout
    private lateinit var progressUploading: ProgressBar
    private val REQUEST_CODE_EDIT_NAME = 1001
    private val REQUEST_CODE_EDIT_SIGNATURE = 1002
    private val REQUEST_CODE_EDIT_ACCOUNT = 1003
    private val REQUEST_CODE_REGION = 2001
    private val REQUEST_CODE_PICK_AVATAR = 3001
    private val REQUEST_CODE_CHANGE_COVER = 4001
    private var currentShowBirthday: Boolean = true // 存储当前是否展示生日状态
    private var currentSignature: String = "" // 存储当前简介
    private var isLoading: Boolean = false // 加载状态标志

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_edit_profile)

        btnBack = findViewById<LinearLayout>(R.id.btnBackEdit)
        btnChangeCover = findViewById<LinearLayout>(R.id.btnChangeCover)
        avatarView = findViewById(R.id.editProfileAvatar)
        ivProfileCover = findViewById(R.id.ivProfileCover)
        tvUsername = findViewById(R.id.tvEditUsername)
        tvSignatureValue = findViewById(R.id.tvSignatureValue)
        tvGender = findViewById(R.id.tvGender)
        tvBirthday = findViewById(R.id.tvBirthday)
        tvLocation = findViewById(R.id.tvLocation)
        tvAccount = findViewById(R.id.tvAccount)
        progressOverlay = findViewById(R.id.progressOverlay)
        progressUploading = findViewById(R.id.progressUploading)
        // overlay 和内部控件 - 点击任意处也打开相册
        val avatarOverlay = findViewById<FrameLayout>(R.id.avatarOverlay)
        val tvChangeAvatar = findViewById<TextView>(R.id.tvChangeAvatar)
        val icCameraOverlay = findViewById<ImageView>(R.id.icCameraOverlay)
        avatarOverlay?.setOnClickListener { avatarView.performClick() }
        tvChangeAvatar?.setOnClickListener { avatarView.performClick() }
        icCameraOverlay?.setOnClickListener { avatarView.performClick() }

        // 初始化可点击的名字行并加载用户信息
        rowName = findViewById(R.id.rowName)
        loadUserProfile()

        // 点击名字行进入修改名称页面
        rowName.setOnClickListener {
            val intent = Intent(this, ModifyNameActivity::class.java).apply {
                putExtra("nickname", tvUsername.text.toString())
            }
            startActivityForResult(intent, REQUEST_CODE_EDIT_NAME)
        }

        // 返回按钮
        btnBack.setOnClickListener { finish() }

        // 更换封面 - 跳转到更换封面页面
        btnChangeCover.setOnClickListener {
            val intent = Intent(this, ChangeCoverActivity::class.java)
            startActivityForResult(intent, REQUEST_CODE_CHANGE_COVER)
        }
        avatarView.setOnClickListener {
            // 打开系统相册选择图片
            val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            intent.type = "image/*"
            startActivityForResult(intent, REQUEST_CODE_PICK_AVATAR)
        }
        // 点击简介跳转到修改简介页面（与修改名字样式一致）
        tvSignatureValue.setOnClickListener {
            val intent = Intent(this, ModifySignatureActivity::class.java).apply {
                putExtra("signature", currentSignature)
            }
            startActivityForResult(intent, REQUEST_CODE_EDIT_SIGNATURE)
        }

        // 点击账号跳转到修改账号页面（与修改名字样式一致）
        tvAccount.setOnClickListener {
            val intent = Intent(this, ModifyAccountActivity::class.java).apply {
                putExtra("username", tvAccount.text.toString())
            }
            startActivityForResult(intent, REQUEST_CODE_EDIT_ACCOUNT)
        }

        // 点击性别弹出自定义底部弹窗（确保圆角与铺满宽度）
        tvGender.setOnClickListener {
            val dialog = Dialog(this)
            val view = layoutInflater.inflate(R.layout.dialog_gender_custom, null)
            dialog.setContentView(view)

            val optionMale = view.findViewById<TextView>(R.id.dg_option_male)
            val optionFemale = view.findViewById<TextView>(R.id.dg_option_female)
            val optionNone = view.findViewById<TextView>(R.id.dg_option_none)
            val optionCancel = view.findViewById<TextView>(R.id.dg_option_cancel)

            val selectAndSave: (Int, String) -> Unit = { genderValue, displayText ->
                dialog.dismiss()
                lifecycleScope.launch {
                    try {
                        val api = ApiClient.createService(UserApiService::class.java)
                        val request = UserUpdateRequest(gender = genderValue)
                        val response = withContext(Dispatchers.IO) { api.updateProfile(request) }
                        if (response.isSuccessful && response.body()?.code == 200) {
                            tvGender.text = displayText
                            try {
                                val toastView = layoutInflater.inflate(R.layout.toast_center, null)
                                val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                                tv.text = "设置成功"
                                val toast = Toast(this@EditProfileActivity)
                                toast.view = toastView
                                toast.duration = Toast.LENGTH_SHORT
                                toast.setGravity(Gravity.CENTER, 0, 0)
                                toast.show()
                            } catch (e: Exception) {
                                UnifiedToast.showCenter(this@EditProfileActivity, "设置成功", ColorTheme.DARK_TRANSPARENT)
                            }
                            setResult(RESULT_OK)
                        } else {
                            UnifiedToast.showCenter(this@EditProfileActivity, "保存失败", ColorTheme.DARK_TRANSPARENT)
                        }
                    } catch (e: Exception) {
                        UnifiedToast.showCenter(this@EditProfileActivity, "网络或服务器错误：${e.message}", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            }

            optionMale.setOnClickListener { selectAndSave(1, "男") }
            optionFemale.setOnClickListener { selectAndSave(2, "女") }
            optionNone.setOnClickListener { selectAndSave(0, "不展示") }
            optionCancel.setOnClickListener { dialog.dismiss() }

            // 配置 window 使其从底部弹起并铺满宽度，背景透明以显示自定义圆角
            dialog.show()
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val lp = dialog.window?.attributes
            lp?.width = WindowManager.LayoutParams.MATCH_PARENT
            lp?.height = WindowManager.LayoutParams.WRAP_CONTENT
            lp?.gravity = Gravity.BOTTOM
            dialog.window?.attributes = lp
        }

        // 点击生日弹出自定义日期选择器（底部弹窗，支持“不展示”）
        tvBirthday.setOnClickListener {
            val dialog = Dialog(this)
            val view = layoutInflater.inflate(R.layout.dialog_birthday_custom, null)
            dialog.setContentView(view)

            val switchHide = view.findViewById<Switch>(R.id.db_switch_hide)
            val confirm = view.findViewById<TextView>(R.id.db_confirm)
            val datePicker = view.findViewById<DatePicker>(R.id.db_date_picker)

            // 根据当前状态设置开关的初始状态
            switchHide.isChecked = !currentShowBirthday // 如果不展示，则开关为true

            // 初始化 datePicker 使用当前日期或已有显示的日期（若不是"不展示"）
            try {
                val currentText = tvBirthday.text.toString()
                if (currentText.isNotBlank() && currentText != "不展示") {
                    // 期望格式 yyyy-MM-dd 或类似，尝试解析
                    val parts = currentText.split("-")
                    if (parts.size >= 3) {
                        val year = parts[0].toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
                        val month = (parts[1].toIntOrNull() ?: 1) - 1
                        val day = parts[2].toIntOrNull() ?: 1
                        datePicker.updateDate(year, month, day)
                    }
                }
            } catch (_: Exception) {}

            confirm.setOnClickListener {
                // 如果勾选不展示，则清空 birthday 字段
                val hide = switchHide.isChecked
                dialog.dismiss()
                lifecycleScope.launch {
                    try {
                        val api = ApiClient.createService(UserApiService::class.java)
                        val birthdayValue = if (hide) null else {
                            val year = datePicker.year
                            val month = datePicker.month + 1
                            val day = datePicker.dayOfMonth
                            String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
                        }
                        val request = UserUpdateRequest(birthday = birthdayValue, showBirthday = if (hide) false else true)
                        val response = withContext(Dispatchers.IO) { api.updateProfile(request) }
                        if (response.isSuccessful && response.body()?.code == 200) {
                            // 更新显示
                            tvBirthday.text = if (hide) "不展示" else birthdayValue
                            try {
                                val toastView = layoutInflater.inflate(R.layout.toast_center, null)
                                val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                                tv.text = "设置成功"
                                val toast = Toast(this@EditProfileActivity)
                                toast.view = toastView
                                toast.duration = Toast.LENGTH_SHORT
                                toast.setGravity(Gravity.CENTER, 0, 0)
                                toast.show()
                            } catch (e: Exception) {
                                UnifiedToast.showCenter(this@EditProfileActivity, "设置成功", ColorTheme.DARK_TRANSPARENT)
                            }
                            // 只更新本地显示，不整表刷新，避免页面被完整覆盖
                            setResult(RESULT_OK)
                        } else {
                            UnifiedToast.showCenter(this@EditProfileActivity, "保存失败", ColorTheme.DARK_TRANSPARENT)
                        }
                    } catch (e: Exception) {
                        UnifiedToast.showCenter(this@EditProfileActivity, "网络或服务器错误：${e.message}", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            }

            // show dialog from bottom
            dialog.show()
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val lp = dialog.window?.attributes
            lp?.width = WindowManager.LayoutParams.MATCH_PARENT
            lp?.height = WindowManager.LayoutParams.WRAP_CONTENT
            lp?.gravity = Gravity.BOTTOM
            dialog.window?.attributes = lp
        }

        // 点击所在地跳转到地区选择页面
        tvLocation.setOnClickListener {
            val intent = Intent(this, RegionSelectActivity::class.java)
            intent.putExtra("need_relocate", true) // 从编辑资料页面进入，需要重新定位
            startActivityForResult(intent, REQUEST_CODE_REGION)
        }

        // 已移除页面底部保存按钮，保存操作可在需要时放到标题栏或其他位置
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if ((requestCode == REQUEST_CODE_EDIT_NAME || requestCode == REQUEST_CODE_EDIT_SIGNATURE) && resultCode == RESULT_OK) {
            // 名称或简介修改成功，重新加载用户信息
            loadUserProfile()
            // 显示自定义居中提示（设置成功）
            try {
                val toastView = layoutInflater.inflate(R.layout.toast_center, null)
                val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                tv.text = "设置成功"
                val toast = Toast(this)
                toast.view = toastView
                toast.duration = Toast.LENGTH_SHORT
                toast.setGravity(Gravity.CENTER, 0, 0)
                toast.show()
            } catch (e: Exception) {
                // 回退到普通 Toast
                UnifiedToast.showCenter(this, "设置成功", ColorTheme.DARK_TRANSPARENT)
            }
            // 通知上一级页面（MainActivity）发生了更改，需要重新加载数据
            setResult(RESULT_OK)
        } else if (requestCode == REQUEST_CODE_EDIT_ACCOUNT && resultCode == RESULT_OK) {
            // 账号修改成功，重新加载用户信息以确保数据同步
            loadUserProfile()
            // 显示自定义居中提示（设置成功）
            try {
                val toastView = layoutInflater.inflate(R.layout.toast_center, null)
                val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                tv.text = "设置成功"
                val toast = Toast(this)
                toast.view = toastView
                toast.duration = Toast.LENGTH_SHORT
                toast.setGravity(Gravity.CENTER, 0, 0)
                toast.show()
            } catch (e: Exception) {
                // 回退到普通 Toast
                UnifiedToast.showCenter(this, "设置成功", ColorTheme.DARK_TRANSPARENT)
            }
            // 通知上一级页面（MainActivity）发生了更改，需要重新加载数据
            setResult(RESULT_OK)
        }

        // 处理选择头像返回
        if (requestCode == REQUEST_CODE_PICK_AVATAR && resultCode == RESULT_OK) {
            val imageUri: Uri? = data?.data
            if (imageUri == null) {
                UnifiedToast.showCenter(this, "未选择图片", ColorTheme.DARK_TRANSPARENT)
                return
            }

            // 预览选择的图片
            try {
                com.tiktok.android_app.utils.ImageLoader.loadCircleImageOptimized(this, imageUri.toString(), avatarView)
            } catch (e: Exception) {}

            // 显示上传进度
            progressOverlay.visibility = View.VISIBLE
            progressUploading.visibility = View.VISIBLE

            // 上传图片到服务器
            lifecycleScope.launch {
                try {
                    val inputStream: InputStream? = contentResolver.openInputStream(imageUri)
                    if (inputStream == null) {
                        hideUploadingProgress()
                        UnifiedToast.showCenter(this@EditProfileActivity, "无法读取图片", ColorTheme.DARK_TRANSPARENT)
                        return@launch
                    }

                    // 读取为字节数组
                    val output = ByteArrayOutputStream()
                    inputStream.use { input -> input.copyTo(output) }
                    val bytes = output.toByteArray()

                    val mediaType = "image/*".toMediaTypeOrNull()
                    val requestBody = bytes.toRequestBody(mediaType)
                    val part = MultipartBody.Part.createFormData("avatar", "avatar_${System.currentTimeMillis()}.jpg", requestBody)

                    val api = ApiClient.createService(UserApiService::class.java)
                    val response = withContext(Dispatchers.IO) { api.uploadAvatar(part) }
                    if (response.isSuccessful && response.body()?.code == 200) {
                        // 上传成功，更新页面显示
                        val data = response.body()?.data
                        if (data != null) {
                            // 上传成功后更新本地缓存的 avatar_url，确保下一次直接使用缓存
                            val prefs = this@EditProfileActivity.getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                            val avatarUrl = data.avatar ?: ""
                            if (avatarUrl.isNotBlank()) {
                                prefs.edit().putString(PREF_KEY_AVATAR, avatarUrl).apply()
                            }
                            com.tiktok.android_app.utils.ImageLoader.loadCircleImageOptimized(this@EditProfileActivity, avatarUrl, avatarView)
                        }
                        // 通知上一级页面有更新（设置 result），并在本页面显示与修改名字时一致的居中“设置成功”提示，随后停留在编辑页面
                        val resultIntent = Intent().apply {
                            putExtra("avatar_updated", true)
                            putExtra("avatar_message", "头像设置成功")
                        }
                        setResult(RESULT_OK, resultIntent)
                        try {
                            val toastView = layoutInflater.inflate(R.layout.toast_center, null)
                            val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                            tv.text = "设置成功"
                            val toast = Toast(this@EditProfileActivity)
                            toast.view = toastView
                            toast.duration = Toast.LENGTH_SHORT
                            toast.setGravity(Gravity.CENTER, 0, 0)
                            toast.show()
                        } catch (e: Exception) {
                            // 回退到普通 Toast
                            UnifiedToast.showCenter(this@EditProfileActivity, "头像上传成功", ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        UnifiedToast.showCenter(this@EditProfileActivity, "头像设置失败，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                    }
                } catch (e: Exception) {
                    UnifiedToast.showCenter(this@EditProfileActivity, "头像设置失败，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                } finally {
                    hideUploadingProgress()
                }
            }
        }
        // 处理更换封面返回
        if (requestCode == REQUEST_CODE_CHANGE_COVER && resultCode == RESULT_OK) {
            // 封面更换成功，重新加载用户信息以确保数据同步
            loadUserProfile()
            // 根据返回的数据决定向上一级传递的变更类型，并决定是否显示提示
            val resultIntent = Intent()
            val coverCleared = data?.getBooleanExtra("cover_cleared", false) ?: false
            val coverUpdated = data?.getBooleanExtra("cover_updated", false) ?: false
            if (!coverCleared) {
                // 显示自定义居中提示（修改成功）
                try {
                    val toastView = layoutInflater.inflate(R.layout.toast_center, null)
                    val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                    tv.text = "修改成功"
                    val toast = Toast(this)
                    toast.view = toastView
                    toast.duration = Toast.LENGTH_SHORT
                    toast.setGravity(Gravity.CENTER, 0, 0)
                    toast.show()
                } catch (e: Exception) {
                    UnifiedToast.showCenter(this, "修改成功", ColorTheme.DARK_TRANSPARENT)
                }
            }
            if (coverCleared) {
                // 立即显示默认封面并清理缓存
                ivProfileCover.setImageResource(com.tiktok.android_app.R.drawable.background)
                com.tiktok.android_app.utils.ImageLoader.invalidateImageCache(this@EditProfileActivity)
                // 清除本地记录
                val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                prefs.edit().remove(PREF_KEY_BACKGROUND_COVER).apply()
                resultIntent.putExtra("cover_cleared", true)
            } else if (coverUpdated) {
                resultIntent.putExtra("cover_updated", true)
            }
            setResult(RESULT_OK, resultIntent)
        }
        // 处理地区选择返回
        if (requestCode == REQUEST_CODE_REGION && resultCode == RESULT_OK) {
            val locationResult = data?.getStringExtra("location")
            // 如果为空字符串表示用户选择了“暂不设置”，清空后端字段
            lifecycleScope.launch {
                try {
                    val api = ApiClient.createService(UserApiService::class.java)
                    // 发送空字符串表示显式清空 location 字段（后端会将其保存为空）
                    val request = UserUpdateRequest(location = if (locationResult.isNullOrBlank()) "" else locationResult)
                    val response = withContext(Dispatchers.IO) { api.updateProfile(request) }
                    if (response.isSuccessful && response.body()?.code == 200) {
                        if (locationResult.isNullOrBlank()) {
                            tvLocation.text = "未设置"
                            // 显示自定义居中提示（暂不设置）
                            try {
                                val toastView = this@EditProfileActivity.layoutInflater.inflate(R.layout.toast_center, null)
                                val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                                tv.text = "暂不设置"
                                val toast = Toast(this@EditProfileActivity)
                                toast.view = toastView
                                toast.duration = Toast.LENGTH_SHORT
                                toast.setGravity(Gravity.CENTER, 0, 0)
                                toast.show()
                            } catch (e: Exception) {
                                UnifiedToast.showCenter(this@EditProfileActivity, "暂不设置", ColorTheme.DARK_TRANSPARENT)
                            }
                        } else {
                            tvLocation.text = locationResult
                            // 显示自定义居中提示（设置成功）
                            try {
                                val toastView = this@EditProfileActivity.layoutInflater.inflate(R.layout.toast_center, null)
                                val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                                tv.text = "设置成功"
                                val toast = Toast(this@EditProfileActivity)
                                toast.view = toastView
                                toast.duration = Toast.LENGTH_SHORT
                                toast.setGravity(Gravity.CENTER, 0, 0)
                                toast.show()
                            } catch (e: Exception) {
                                UnifiedToast.showCenter(this@EditProfileActivity, "设置成功", ColorTheme.DARK_TRANSPARENT)
                            }
                        }
                        setResult(RESULT_OK)
                    } else {
                        UnifiedToast.showCenter(this@EditProfileActivity, "保存失败", ColorTheme.DARK_TRANSPARENT)
                    }
                } catch (e: Exception) {
                    UnifiedToast.showCenter(this@EditProfileActivity, "网络或服务器错误：${e.message}", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    /**
     * 从服务器拉取最新用户信息并展示
     */
    /**
     * 显示加载状态 - 显示占位符文本和亮色样式
     */
    private fun showLoadingState() {
        // 简介
        tvSignatureValue.text = "加载中..."
        tvSignatureValue.setTextColor(ContextCompat.getColor(this, R.color.white))

        // 性别
        tvGender.text = "加载中..."
        tvGender.setTextColor(ContextCompat.getColor(this, R.color.white))

        // 生日
        tvBirthday.text = "加载中..."
        tvBirthday.setTextColor(ContextCompat.getColor(this, R.color.white))

        // 所在地
        tvLocation.text = "加载中..."
        tvLocation.setTextColor(ContextCompat.getColor(this, R.color.white))

        // 账号
        tvAccount.text = "加载中..."
        tvAccount.setTextColor(ContextCompat.getColor(this, R.color.white))
    }

    /**
     * 隐藏加载状态 - 数据加载完成后调用
     */
    private fun hideLoadingState() {
        // 加载完成后不需要特别处理，因为数据已经设置好了
    }

    private fun loadUserProfile() {
        if (isLoading) return // 防止重复加载
        isLoading = true

        // 显示加载状态
        showLoadingState()

        lifecycleScope.launch {
            try {
                val api = ApiClient.createService(UserApiService::class.java)
                val response = withContext(Dispatchers.IO) { api.getUserProfile() }
                if (response.isSuccessful && response.body()?.code == 200) {
                    val data = response.body()?.data
                    if (data != null) {
                        // 名称显示 nickname（若未设置则回退到 username）
                        tvUsername.text = if (!data.nickname.isNullOrBlank()) data.nickname else data.username

                        // 存储实际的简介值
                        currentSignature = data.signature ?: ""
                        // 简介显示或占位
                        if (data.signature.isNullOrBlank()) {
                            tvSignatureValue.text = "介绍喜好、个性等。"
                            tvSignatureValue.setTextColor(ContextCompat.getColor(this@EditProfileActivity, R.color.gray_light))
                        } else {
                            tvSignatureValue.text = data.signature
                            tvSignatureValue.setTextColor(ContextCompat.getColor(this@EditProfileActivity, R.color.white))
                        }

                        // 所在地显示或未设置占位
                        if (data.location.isNullOrBlank()) {
                            tvLocation.text = "未设置"
                            tvLocation.setTextColor(ContextCompat.getColor(this@EditProfileActivity, R.color.white))
                        } else {
                            tvLocation.text = data.location
                            tvLocation.setTextColor(ContextCompat.getColor(this@EditProfileActivity, R.color.white))
                        }

                        // 性别显示
                        tvGender.text = when (data.gender) {
                            0 -> "不展示"
                            1 -> "男"
                            2 -> "女"
                            else -> "未知"
                        }

                        // 生日显示
                        currentShowBirthday = data.showBirthday // 保存当前状态
                        if (!data.showBirthday) {
                            tvBirthday.text = "不展示"
                            tvBirthday.setTextColor(ContextCompat.getColor(this@EditProfileActivity, R.color.white))
                        } else if (data.birthday.isNullOrBlank()) {
                            tvBirthday.text = "未设置"
                            tvBirthday.setTextColor(ContextCompat.getColor(this@EditProfileActivity, R.color.white))
                        } else {
                            tvBirthday.text = data.birthday
                            tvBirthday.setTextColor(ContextCompat.getColor(this@EditProfileActivity, R.color.white))
                        }

                        // 显示 username（账号）
                        tvAccount.text = data.username

                        // 加载头像
                        // 优先使用本地缓存避免每次都网络拉取；只有当 avatar URL 发生变化时才重新加载并更新缓存
                        val prefs = this@EditProfileActivity.getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        val storedAvatar = prefs.getString(PREF_KEY_AVATAR, null)
                        val avatarUrl = data.avatar ?: ""
                        if (avatarUrl.isBlank()) {
                            avatarView.setImageResource(com.tiktok.android_app.R.drawable.default_user_photo)
                        } else if (avatarUrl == storedAvatar) {
                            // URL 未变化，优先只从缓存加载，缓存未命中再回退到网络加载
                            com.tiktok.android_app.utils.ImageLoader.loadCircleImageFromCacheFirst(this@EditProfileActivity, avatarUrl, avatarView)
                        } else {
                            // URL 变化，网络加载最新头像并更新本地记录
                            com.tiktok.android_app.utils.ImageLoader.loadCircleImageOptimized(this@EditProfileActivity, avatarUrl, avatarView)
                            prefs.edit().putString(PREF_KEY_AVATAR, avatarUrl).apply()
                        }

                        // 加载封面背景
                        // 优先使用本地缓存避免每次都网络拉取；只有当 backgroundCover URL 发生变化时才重新加载并更新缓存
                        val storedCover = prefs.getString(PREF_KEY_BACKGROUND_COVER, null)
                        val coverUrl = data.backgroundCover ?: ""
                        if (coverUrl.isBlank()) {
                            // 数据库为空，显示默认封面
                            ivProfileCover.setImageResource(com.tiktok.android_app.R.drawable.background)
                            // 如果之前有缓存的URL，清空缓存
                            if (!storedCover.isNullOrBlank()) {
                                com.tiktok.android_app.utils.ImageLoader.invalidateImageCache(this@EditProfileActivity)
                                prefs.edit().remove(PREF_KEY_BACKGROUND_COVER).apply()
                            }
                        } else if (coverUrl == storedCover) {
                            // URL 未变化，优先只从缓存加载，缓存未命中再回退到网络加载
                            com.tiktok.android_app.utils.ImageLoader.loadImageFromCacheFirst(this@EditProfileActivity, coverUrl, ivProfileCover)
                        } else {
                            // URL 变化，清除旧缓存，网络加载最新封面并更新本地记录
                            com.tiktok.android_app.utils.ImageLoader.invalidateImageCache(this@EditProfileActivity)
                            com.tiktok.android_app.utils.ImageLoader.loadImageFitCenter(this@EditProfileActivity, coverUrl, ivProfileCover)
                            prefs.edit().putString(PREF_KEY_BACKGROUND_COVER, coverUrl).apply()
                        }

                        // 隐藏加载状态
                        hideLoadingState()
                    } else {
                        hideLoadingState()
                        UnifiedToast.showCenter(this@EditProfileActivity, "未获取到用户数据", ColorTheme.DARK_TRANSPARENT)
                    }
                } else {
                    hideLoadingState()
                    val msg = response.body()?.message ?: "获取用户信息失败 (${response.code()})"
                    UnifiedToast.showCenter(this@EditProfileActivity, msg, ColorTheme.DARK_TRANSPARENT)
                }
            } catch (e: Exception) {
                hideLoadingState()
                UnifiedToast.showCenter(this@EditProfileActivity, "网络或服务器错误：${e.message}", ColorTheme.DARK_TRANSPARENT)
            } finally {
                isLoading = false
            }
        }
    }

    private fun showEditDialog(title: String, initial: String, multiline: Boolean = false, onResult: (String) -> Unit) {
        val edit = EditText(this)
        edit.setText(initial)
        edit.setSelection(initial.length)
        if (multiline) {
            edit.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            edit.maxLines = 4
        } else {
            edit.inputType = android.text.InputType.TYPE_CLASS_TEXT
            edit.maxLines = 1
        }
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(title)
            .setView(edit)
            .setPositiveButton("保存") { _, _ ->
                onResult(edit.text.toString())
            }
            .setNegativeButton("取消", null)
            .show()
    }

    /**
     * 隐藏上传进度覆盖层
     */
    private fun hideUploadingProgress() {
        progressOverlay.visibility = View.GONE
        progressUploading.visibility = View.GONE
    }
}


