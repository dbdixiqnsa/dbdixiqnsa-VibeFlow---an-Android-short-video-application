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
 * 修改名字页面
 */
class ModifyNameActivity : AppCompatActivity() {

    private lateinit var btnBack: TextView
    private lateinit var btnSave: TextView
    private lateinit var etName: EditText
    private lateinit var tvCount: TextView
    private lateinit var progressOverlay: View
    private lateinit var progressSaving: View
    private lateinit var btnClearName: TextView
    

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_modify_name)

        btnBack = findViewById(R.id.btnBackModify)
        btnSave = findViewById(R.id.btnSaveModify)
        etName = findViewById(R.id.etNameModify)
        tvCount = findViewById(R.id.tvNameCount)
        progressOverlay = findViewById(R.id.progressOverlay)
        progressSaving = findViewById(R.id.progressSaving)
        btnClearName = findViewById(R.id.btnClearName)

        val initial = intent.getStringExtra("nickname") ?: ""
        etName.setText(initial)
        etName.setSelection(initial.length)
        tvCount.text = "${initial.length}/20"
        // 初始清除按钮显示
        btnClearName.visibility = if (initial.isNotEmpty()) View.VISIBLE else View.GONE
        // 初始计数显示已在 tvCount 设置

        btnBack.setOnClickListener { finish() }

        etName.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val len = s?.length ?: 0
                tvCount.text = "$len/20"
                btnClearName.visibility = if (len > 0) View.VISIBLE else View.GONE
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        btnClearName.setOnClickListener {
            etName.setText("")
        }

        btnSave.setOnClickListener {
            val newName = etName.text.toString().trim()
            if (newName.isEmpty()) {
                // 使用与个人信息修改页面相同的自定义居中提示样式
                try {
                    val toastView = layoutInflater.inflate(R.layout.toast_center, null)
                    val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                    tv.text = "名称不能为空"
                    val toast = Toast(this)
                    toast.view = toastView
                    toast.duration = Toast.LENGTH_SHORT
                    toast.setGravity(Gravity.CENTER, 0, 0)
                    toast.show()
                } catch (e: Exception) {
                    // 回退到普通 Toast
                    UnifiedToast.showCenter(this, "名称不能为空", ColorTheme.DARK_TRANSPARENT)
                }
                return@setOnClickListener
            }
            // 显示加载动画并禁用交互
            progressOverlay.visibility = View.VISIBLE
            btnSave.isEnabled = false
            etName.isEnabled = false

            // 调用后端更新昵称
            lifecycleScope.launch {
                try {
                    val api = ApiClient.createService(UserApiService::class.java)
                    val request = UserUpdateRequest(nickname = newName)
                    val response = withContext(Dispatchers.IO) { api.updateProfile(request) }
                    if (response.isSuccessful && response.body()?.code == 200) {
                        // 隐藏加载并返回（不在此显示系统 Toast，交由上级页面显示自定义提示）
                        setResult(Activity.RESULT_OK, Intent().apply { putExtra("nickname", newName) })
                        finish()
                    } else {
                        UnifiedToast.showCenter(this@ModifyNameActivity, "保存失败", ColorTheme.DARK_TRANSPARENT)
                    }
                } catch (e: Exception) {
                    UnifiedToast.showCenter(this@ModifyNameActivity, "网络或服务器错误：${e.message}", ColorTheme.DARK_TRANSPARENT)
                } finally {
                    // 恢复交互（如果未 finish()）
                    progressOverlay.visibility = View.GONE
                    btnSave.isEnabled = true
                    etName.isEnabled = true
                }
            }
        }
    }
}


