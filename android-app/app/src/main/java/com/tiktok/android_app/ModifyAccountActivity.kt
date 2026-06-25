package com.tiktok.android_app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.TextView
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.network.UserUpdateRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.view.View
import android.view.Gravity
import android.widget.Toast

/**
 * 修改账号页面
 */
class ModifyAccountActivity : AppCompatActivity() {

    private lateinit var btnBack: TextView
    private lateinit var btnSave: TextView
    private lateinit var etAccount: EditText
    private lateinit var tvCount: TextView
    private lateinit var progressOverlay: View
    private lateinit var progressSaving: View
    private lateinit var btnClearAccount: TextView
    private lateinit var tvTitle: TextView


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_modify_account) // 使用独立的账号修改布局

        btnBack = findViewById(R.id.btnBackModify)
        btnSave = findViewById(R.id.btnSaveModify)
        etAccount = findViewById(R.id.etAccountModify)
        tvCount = findViewById(R.id.tvAccountCount)
        progressOverlay = findViewById(R.id.progressOverlay)
        progressSaving = findViewById(R.id.progressSaving)
        btnClearAccount = findViewById(R.id.btnClearAccount)
        tvTitle = findViewById(R.id.tvModifyTitle)

        tvTitle.text = "修改账号"

        val initial = intent.getStringExtra("username") ?: ""
        etAccount.setText(initial)
        etAccount.setSelection(initial.length)
        tvCount.text = "${initial.length}/12"
        // 初始清除按钮显示
        btnClearAccount.visibility = if (initial.isNotEmpty()) View.VISIBLE else View.GONE
        // 初始计数显示已在 tvCount 设置

        btnBack.setOnClickListener { finish() }

        etAccount.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val len = s?.length ?: 0
                tvCount.text = "$len/12"
                btnClearAccount.visibility = if (len > 0) View.VISIBLE else View.GONE
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        btnClearAccount.setOnClickListener {
            etAccount.setText("")
        }

        btnSave.setOnClickListener {
            val newAccount = etAccount.text.toString().trim()
            if (newAccount.isEmpty()) {
                // 使用与个人信息修改页面相同的自定义居中提示样式
                try {
                    val toastView = layoutInflater.inflate(R.layout.toast_center, null)
                    val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                    tv.text = "账号不能为空"
                    val toast = Toast(this)
                    toast.view = toastView
                    toast.duration = Toast.LENGTH_SHORT
                    toast.setGravity(Gravity.CENTER, 0, 0)
                    toast.show()
                } catch (e: Exception) {
                    // 回退到普通 Toast
                    UnifiedToast.showCenter(this, "账号不能为空", ColorTheme.DARK_TRANSPARENT)
                }
                return@setOnClickListener
            }
            if (newAccount.length < 3 || newAccount.length > 12) {
                // 使用与个人信息修改页面相同的自定义居中提示样式
                try {
                    val toastView = layoutInflater.inflate(R.layout.toast_center, null)
                    val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                    tv.text = "账号长度应为3-12个字符"
                    val toast = Toast(this)
                    toast.view = toastView
                    toast.duration = Toast.LENGTH_SHORT
                    toast.setGravity(Gravity.CENTER, 0, 0)
                    toast.show()
                } catch (e: Exception) {
                    // 回退到普通 Toast
                    UnifiedToast.showCenter(this, "账号长度应为3-12个字符", ColorTheme.DARK_TRANSPARENT)
                }
                return@setOnClickListener
            }
            // 显示加载动画并禁用交互
            progressOverlay.visibility = View.VISIBLE
            btnSave.isEnabled = false
            etAccount.isEnabled = false

            // 调用后端更新账号
            lifecycleScope.launch {
                try {
                    val api = ApiClient.createService(UserApiService::class.java)
                    val request = UserUpdateRequest(username = newAccount)
                    val response = withContext(Dispatchers.IO) { api.updateProfile(request) }

                    if (response.isSuccessful && response.body()?.code == 200) {
                        // 隐藏加载并返回（不在此显示系统 Toast，交由上级页面显示自定义提示）
                        setResult(Activity.RESULT_OK, Intent().apply { putExtra("username", newAccount) })
                        finish()
                    } else {
                        // 处理各种错误情况
                        var errorMessage = "保存失败"

                        // 优先从响应体获取错误信息
                        if (response.body()?.message != null) {
                            errorMessage = response.body()!!.message!!
                        }
                        // 如果响应体没有消息，尝试从错误体获取
                        else if (response.errorBody() != null) {
                            try {
                                val errorBody = response.errorBody()!!.string()
                                // 尝试解析JSON格式的错误信息
                                if (errorBody.contains("message")) {
                                    // 这里可以添加JSON解析逻辑，如果需要的话
                                    errorMessage = errorBody
                                } else {
                                    errorMessage = errorBody
                                }
                            } catch (e: Exception) {
                                errorMessage = "网络错误"
                            }
                        }

                        // 检查是否是账号重复错误
                        if (errorMessage.contains("已被使用") ||
                            errorMessage.contains("UsernameExistsException") ||
                            errorMessage.contains("用户名") && errorMessage.contains("已存在")) {

                            // 使用自定义居中提示样式显示账号重复错误
                            try {
                                val toastView = layoutInflater.inflate(R.layout.toast_center, null)
                                val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                                tv.text = "该账号已被使用"
                                val toast = Toast(this@ModifyAccountActivity)
                                toast.view = toastView
                                toast.duration = Toast.LENGTH_SHORT
                                toast.setGravity(Gravity.CENTER, 0, 0)
                                toast.show()
                            } catch (e: Exception) {
                                UnifiedToast.showCenter(this@ModifyAccountActivity, "该账号已被使用", ColorTheme.DARK_TRANSPARENT)
                            }
                        } else {
                            // 显示具体的错误信息
                            UnifiedToast.showCenter(this@ModifyAccountActivity, errorMessage, ColorTheme.DARK_TRANSPARENT)
                        }
                    }
                } catch (e: Exception) {
                    UnifiedToast.showCenter(this@ModifyAccountActivity, "网络或服务器错误：${e.message}", ColorTheme.DARK_TRANSPARENT)
                } finally {
                    // 恢复交互（如果未 finish()）
                    progressOverlay.visibility = View.GONE
                    btnSave.isEnabled = true
                    etAccount.isEnabled = true
                }
            }
        }
    }
}
