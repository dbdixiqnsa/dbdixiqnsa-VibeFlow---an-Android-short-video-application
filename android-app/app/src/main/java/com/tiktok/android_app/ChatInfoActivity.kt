package com.tiktok.android_app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.switchmaterial.SwitchMaterial
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.ChatApiService
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.utils.ImageLoader
import com.tiktok.android_app.utils.JwtUtils
import com.tiktok.android_app.utils.UnifiedToast
import kotlinx.coroutines.launch

/**
 * 好友设置页面
 * 显示对方的头像、昵称，以及拉黑入口
 */
class ChatInfoActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_OTHER_USER_ID = "otherUserId"
        const val EXTRA_OTHER_USER_NAME = "otherUserName"
        const val EXTRA_OTHER_USER_AVATAR = "otherUserAvatar"
        const val EXTRA_CHAT_STATUS = "chatStatus"
        const val EXTRA_IS_BLOCK_INITIATOR = "isBlockInitiator"

        const val RESULT_CHAT_STATUS = "chatStatus"
    }

    private var otherUserId: Long = 0L
    private var otherUserName: String = ""
    private var otherUserAvatar: String = ""
    private var chatStatus: String = "CONFIRMED"
    private var isBlockInitiator: Boolean = false

    private lateinit var ivOtherAvatar: ImageView
    private lateinit var tvOtherNickname: TextView
    private lateinit var rowUserInfo: LinearLayout
    private lateinit var switchBlock: SwitchMaterial

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat_info)

        // 设置状态栏透明
        window.apply {
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            statusBarColor = Color.TRANSPARENT
            decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        }

        // 获取传递的参数
        otherUserId = intent.getLongExtra(EXTRA_OTHER_USER_ID, 0L)
        otherUserName = intent.getStringExtra(EXTRA_OTHER_USER_NAME) ?: ""
        otherUserAvatar = intent.getStringExtra(EXTRA_OTHER_USER_AVATAR) ?: ""
        chatStatus = intent.getStringExtra(EXTRA_CHAT_STATUS) ?: "CONFIRMED"
        isBlockInitiator = intent.getBooleanExtra(EXTRA_IS_BLOCK_INITIATOR, false)

        // 初始化视图
        initViews()

        // 显示对方信息
        displayOtherUserInfo()

        // 设置点击事件
        setupClickListeners()
    }

    private fun initViews() {
        ivOtherAvatar = findViewById(R.id.ivOtherAvatar)
        tvOtherNickname = findViewById(R.id.tvOtherNickname)
        rowUserInfo = findViewById(R.id.rowUserInfo)
        switchBlock = findViewById(R.id.switchBlock)

        // 初始状态：已拉黑对方时开关为开启
        switchBlock.isChecked = (chatStatus == "BLOCKED" && isBlockInitiator)

        // 返回按钮
        findViewById<ImageView>(R.id.btnBack).setOnClickListener {
            finish()
        }
    }

    private fun displayOtherUserInfo() {
        // 设置昵称
        tvOtherNickname.text = otherUserName

        // 加载头像
        if (!otherUserAvatar.isNullOrBlank()) {
            ImageLoader.loadCircleImageOptimized(this, otherUserAvatar, ivOtherAvatar)
        }
    }

    private fun setupClickListeners() {
        // 点击用户信息行，跳转到用户主页（可选功能）
        rowUserInfo.setOnClickListener {
            navigateToUserProfile(otherUserId)
        }

        // 拉黑滑动开关：开启时执行拉黑，关闭时执行解除拉黑
        switchBlock.setOnCheckedChangeListener { _, isChecked ->
            if (!isChecked) {
                // 用户关闭开关：执行解除拉黑
                if (chatStatus == "BLOCKED" && isBlockInitiator) {
                    unblockUser()
                } else {
                    // 本来就没拉黑，无需操作
                }
                return@setOnCheckedChangeListener
            }
            // 用户开启开关
            if (chatStatus == "BLOCKED" && isBlockInitiator) {
                showToast("已拉黑对方")
                return@setOnCheckedChangeListener
            }
            if (chatStatus == "BLOCKED" && !isBlockInitiator) {
                showToast("您已被对方拉黑")
                switchBlock.isChecked = false
                return@setOnCheckedChangeListener
            }
            blockUser()
        }
    }

    private fun navigateToUserProfile(userId: Long) {
        if (userId <= 0) return

        // 跳转到用户主页
        lifecycleScope.launch {
            try {
                val userApi = ApiClient.createService(com.tiktok.android_app.network.UserApiService::class.java)
                val response = userApi.getUserById(userId)
                if (response.isSuccessful && response.body()?.data != null) {
                    val userProfile = response.body()!!.data!!
                    val intent = Intent(this@ChatInfoActivity, UserProfileActivity::class.java).apply {
                        putExtra("userId", userId)
                        putExtra("username", userProfile.username)
                        putExtra("nickname", userProfile.nickname ?: "")
                        putExtra("avatar", userProfile.avatar ?: "")
                        putExtra("backgroundCover", userProfile.backgroundCover ?: "")
                        putExtra("signature", userProfile.signature ?: "")
                        putExtra("followerCount", userProfile.followerCount)
                        putExtra("followCount", userProfile.followCount)
                        putExtra("likeCount", userProfile.likeCount)
                        putExtra("videoCount", userProfile.videoCount)
                        putExtra("isFollowed", userProfile.isFollowed)
                        putExtra("location", userProfile.location ?: "")
                        putExtra("gender", userProfile.gender.toString())
                    }
                    startActivity(intent)
                }
            } catch (e: Exception) {
                android.util.Log.e("ChatInfoActivity", "跳转用户主页失败", e)
            }
        }
    }

    private fun getCurrentUserId(): Long? {
        return try {
            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            val token = prefs.getString("user_token", "") ?: ""
            if (token.isNotEmpty()) JwtUtils.getUserIdFromToken(token) else null
        } catch (e: Exception) {
            android.util.Log.e("ChatInfoActivity", "获取当前用户ID失败", e)
            null
        }
    }

    private fun blockUser() {
        val currentUserId = getCurrentUserId()
        if (currentUserId == null) {
            showToast("用户未登录")
            return
        }

        lifecycleScope.launch {
            try {
                val apiService = ApiClient.createService(ChatApiService::class.java)
                val response = apiService.blockUser(currentUserId, otherUserId)

                if (response.isSuccessful && response.body()?.code == 200) {
                    // 更新本地状态，开关保持开启
                    chatStatus = "BLOCKED"
                    isBlockInitiator = true
                    runOnUiThread { switchBlock.isChecked = true }

                    // 显示“已拉黑”提示，不关闭页面
                    try {
                        val toastView = layoutInflater.inflate(R.layout.toast_block, null)
                        val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                        tv.text = "已拉黑"
                        val toast = Toast(this@ChatInfoActivity)
                        toast.view = toastView
                        toast.duration = Toast.LENGTH_SHORT
                        toast.setGravity(android.view.Gravity.CENTER, 0, 0)
                        runOnUiThread { toast.show() }
                    } catch (e: Exception) {
                        runOnUiThread { showToast("已拉黑") }
                    }

                    // 通知聊天页（用户按返回时刷新）
                    val resultIntent = Intent().apply {
                        putExtra(RESULT_CHAT_STATUS, "BLOCKED")
                    }
                    setResult(RESULT_OK, resultIntent)
                    // 不调用 finish()，留在当前好友设置页
                } else {
                    runOnUiThread {
                        switchBlock.isChecked = false
                        showToast("拉黑用户失败")
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    switchBlock.isChecked = false
                    showToast("拉黑用户失败: ${e.message}")
                }
            }
        }
    }

    private fun unblockUser() {
        if (otherUserId <= 0) {
            showToast("无效的用户ID")
            return
        }

        lifecycleScope.launch {
            try {
                val userApi = ApiClient.createService(UserApiService::class.java)
                val response = userApi.removeFromBlacklist(otherUserId)

                if (response.isSuccessful) {
                    // 更新本地状态，开关保持关闭
                    chatStatus = "CONFIRMED"
                    isBlockInitiator = false
                    runOnUiThread {
                        switchBlock.isChecked = false
                        UnifiedToast.showCenter(this@ChatInfoActivity, "已解除拉黑", ColorTheme.DARK_TRANSPARENT)
                    }

                    // 通知聊天页刷新状态
                    val resultIntent = Intent().apply {
                        putExtra(RESULT_CHAT_STATUS, "CONFIRMED")
                    }
                    setResult(RESULT_OK, resultIntent)
                } else {
                    // 解除拉黑失败，恢复开关状态
                    runOnUiThread {
                        switchBlock.isChecked = true
                        UnifiedToast.showCenter(this@ChatInfoActivity, "解除拉黑失败: ${response.code()}", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    switchBlock.isChecked = true
                    UnifiedToast.showCenter(this@ChatInfoActivity, "解除拉黑失败: ${e.message}", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    private fun showToast(message: String) {
        UnifiedToast.showCenter(this, message, ColorTheme.DARK_TRANSPARENT)
    }
}
