package com.tiktok.android_app

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.Gson
import com.tiktok.android_app.adapter.AiChatAdapter
import com.tiktok.android_app.adapter.AiHistoryAdapter
import com.tiktok.android_app.model.AiChatMessageDto
import com.tiktok.android_app.model.AiChatSessionDto
import com.tiktok.android_app.model.*
import com.tiktok.android_app.network.AddCartRequest
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.AiApiService
import com.tiktok.android_app.network.BatchAvailabilityRequest
import com.tiktok.android_app.network.MallApi
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.utils.JwtUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * AI聊天页面
 * 使用专属的 AiChatAdapter，不再复用好友聊天的 MessageAdapter
 */
class AiChatActivity : AppCompatActivity() {

    private lateinit var rvMessages: RecyclerView
    private lateinit var etMessage: EditText
    private lateinit var btnSend: ImageView
    private lateinit var tvTitle: TextView
    private lateinit var btnHistory: ImageView
    private lateinit var btnHistoryContainer: View
    private lateinit var historyPanel: View
    private lateinit var historyOverlay: View
    private lateinit var historyContent: View
    private lateinit var btnCloseHistory: ImageView
    private lateinit var rvHistory: RecyclerView
    private lateinit var tvEmptyHistory: TextView

    private lateinit var historyLayoutManager: LinearLayoutManager
    private lateinit var aiHistoryAdapter: AiHistoryAdapter

    // 存储会话列表
    private val sessions = mutableListOf<AiChatSessionDto>()

    private lateinit var linearLayoutManager: LinearLayoutManager
    private lateinit var aiChatAdapter: AiChatAdapter

    private var userId: Long = 0L
    private var sessionId: Long? = null
    private var isHistoryPanelShown = false
    private var currentCall: okhttp3.Call? = null
    private var historyPanelWidth = 0

    // 使用新的 AI 聊天数据模型
    private val aiChatItems = mutableListOf<AiChatItem>()
    private val okHttpClient = OkHttpClient.Builder()
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val gson = Gson()

    // AI购物车API服务
    private val aiApiService by lazy { ApiClient.createAiService(AiApiService::class.java) }
    // 商品 API 服务（用于检查商品可用性）
    private val mallApi by lazy { ApiClient.createService(MallApi::class.java) }

    private lateinit var btnNewChat: ImageView

    companion object {
        private const val TAG = "AiChatActivity"
        // 历史记录面板宽度 (dp转px会除以density，这里直接用px值)
        private const val HISTORY_PANEL_WIDTH_DP = 280
    }

    private var currentUserAvatar: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ai_chat)

        userId = JwtUtils.getUserId(this)
        if (userId == 0L) {
            UnifiedToast.showCenter(this, "请先登录", ColorTheme.DARK_TRANSPARENT)
            finish()
            return
        }

        initViews()
        fetchCurrentUserAvatar()
        loadSessions()
    }

    /**
     * 从 API 获取当前用户的最新头像（与好友聊天页面 ChatActivity 保持一致）
     * 避免本地缓存中存的是商家头像导致显示错误
     */
    private fun fetchCurrentUserAvatar() {
        lifecycleScope.launch {
            try {
                val userApi = ApiClient.createService(com.tiktok.android_app.network.UserApiService::class.java)
                val userResp = userApi.getUserById(userId)
                if (userResp.isSuccessful && userResp.body()?.data != null) {
                    val userProfile = userResp.body()!!.data!!
                    val fetchedAvatar = userProfile.avatar ?: ""

                    // 如果 API 返回的头像与缓存不同，更新缓存
                    if (fetchedAvatar.isNotBlank()) {
                        val avatarPrefs = getSharedPreferences("avatar_cache", MODE_PRIVATE)
                        val cachedAvatar = avatarPrefs.getString(userId.toString(), null)
                        if (fetchedAvatar != cachedAvatar) {
                            avatarPrefs.edit().putString(userId.toString(), fetchedAvatar).apply()
                        }
                        currentUserAvatar = fetchedAvatar
                    } else {
                        // API 没有返回头像，降级到本地缓存
                        val avatarPrefs = getSharedPreferences("avatar_cache", MODE_PRIVATE)
                        currentUserAvatar = avatarPrefs.getString(userId.toString(), null)
                    }
                } else {
                    // API 调用失败，降级到本地缓存
                    val avatarPrefs = getSharedPreferences("avatar_cache", MODE_PRIVATE)
                    currentUserAvatar = avatarPrefs.getString(userId.toString(), null)
                }
            } catch (e: Exception) {
                // 异常情况下降级到本地缓存
                val avatarPrefs = getSharedPreferences("avatar_cache", MODE_PRIVATE)
                currentUserAvatar = avatarPrefs.getString(userId.toString(), null)
                android.util.Log.e(TAG, "获取当前用户头像失败，使用缓存", e)
            }

            // 头像获取后，刷新适配器以显示正确头像
            if (::aiChatAdapter.isInitialized) {
                aiChatAdapter.notifyDataSetChanged()
            }
        }
    }

    private fun initViews() {
        rvMessages = findViewById(R.id.rv_messages)
        etMessage = findViewById(R.id.et_message)
        btnSend = findViewById(R.id.btn_send)
        tvTitle = findViewById(R.id.tv_title)
        btnHistory = findViewById(R.id.btn_history)
        btnHistoryContainer = findViewById(R.id.btn_history_container)
        historyPanel = findViewById(R.id.history_panel)
        historyOverlay = findViewById(R.id.history_overlay)
        historyContent = findViewById(R.id.history_content)
        btnCloseHistory = findViewById(R.id.btn_close_history)
        rvHistory = findViewById(R.id.rv_history)
        tvEmptyHistory = findViewById(R.id.tv_empty_history)
        btnNewChat = findViewById(R.id.btn_new_chat)

        linearLayoutManager = LinearLayoutManager(this)
        linearLayoutManager.stackFromEnd = true
        rvMessages.layoutManager = linearLayoutManager

        // 使用从 API 获取的最新头像（fetchCurrentUserAvatar 已异步获取）
        // 如果 API 尚未返回，使用本地缓存作为降级方案
        val avatarPrefs = getSharedPreferences("avatar_cache", MODE_PRIVATE)
        val cachedAvatar = avatarPrefs.getString(userId.toString(), null)
        val effectiveAvatar = currentUserAvatar ?: cachedAvatar

        // 使用专属的 AiChatAdapter
        aiChatAdapter = AiChatAdapter(
            items = aiChatItems,
            currentUserId = userId,
            avatarProvider = { senderId ->
                // senderId == 0L 表示 AI 消息，返回 null 让 Adapter 加载 GIF
                // 其他情况返回当前用户头像
                if (senderId == 0L) null else effectiveAvatar
            },
            onAddToCart = { product ->
                // 从AI助手卡片加购时，调用AI服务的购物车API
                addToCart(product)
            },
            onAddToCartComplete = { product, success ->
                // 动画结束后可以做一些操作，目前由 addToCart 中的 Toast 处理
            }
        )
        rvMessages.adapter = aiChatAdapter

        // 初始化历史记录列表
        historyLayoutManager = LinearLayoutManager(this)
        rvHistory.layoutManager = historyLayoutManager

        // 创建历史记录适配器
        aiHistoryAdapter = AiHistoryAdapter(
            onSessionClick = { session ->
                // 点击会话，加载该会话的消息
                switchToSession(session)
            },
            onSessionLongClick = { session, view ->
                // 长按会话，显示删除按钮（由适配器处理）
            },
            onDeleteClick = { session ->
                // 删除会话
                deleteSession(session)
            }
        )
        rvHistory.adapter = aiHistoryAdapter

        // 发送按钮点击事件
        btnSend.setOnClickListener {
            val message = etMessage.text.toString().trim()
            if (message.isNotEmpty()) {
                sendMessage(message)
            }
        }

        // 输入框文本变化监听
        etMessage.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                btnSend.isEnabled = !s.isNullOrEmpty()
            }
        })

        // 历史记录按钮点击事件 - 展开/收起侧边栏
        btnHistoryContainer.setOnClickListener {
            if (isHistoryPanelShown) {
                hideHistoryPanel()
            } else {
                showHistoryPanel()
            }
        }

        // 遮罩层点击事件 - 关闭侧边栏
        historyOverlay.setOnClickListener {
            hideHistoryPanel()
        }

        // 关闭历史记录按钮点击事件
        btnCloseHistory.setOnClickListener {
            hideHistoryPanel()
        }

        // 新建对话按钮点击事件
        btnNewChat.setOnClickListener {
            createNewChat()
        }

        // 初始化历史记录按钮位置
        // 面板宽度280dp转换为px
        val density = resources.displayMetrics.density
        val panelWidthPx = (HISTORY_PANEL_WIDTH_DP * density).toInt()
        // 按钮宽度24dp转换为px
        val btnWidthPx = (24 * density).toInt()

        // 记录面板宽度
        historyPanelWidth = panelWidthPx

        // 初始化箭头按钮位置（完全显示在屏幕内）和图标（指向右边）
        btnHistoryContainer.translationX = 0f
        btnHistory.rotation = 0f
    }

    private fun showHistoryPanel() {
        isHistoryPanelShown = true

        // 先显示面板（设置为完全透明）
        historyPanel.visibility = View.VISIBLE
        historyOverlay.visibility = View.VISIBLE
        historyOverlay.alpha = 0f

        // 将面板放置在屏幕外左侧
        val panelWidth = historyPanelWidth.toFloat()
        historyPanel.translationX = -panelWidth

        // 加载会话数据
        loadSessions(showFirstSessionMessage = false)

        // 动画将面板滑入到屏幕内
        historyPanel.animate()
            .translationX(0f)
            .setDuration(300)
            .start()

        // 遮罩层渐入
        historyOverlay.animate()
            .alpha(1f)
            .setDuration(300)
            .start()

        // 计算按钮应该移动到的位置（按钮左侧贴着面板右侧）
        // translationX 等于面板宽度时，按钮左边缘正好在面板右边缘位置
        val targetX = historyPanelWidth.toFloat()

        // 将箭头按钮移动到面板右侧
        btnHistoryContainer.animate()
            .translationX(targetX)
            .setDuration(300)
            .start()

        // 更新按钮图标为收起箭头（指向左边）
        btnHistory.rotation = 180f
    }

    private fun hideHistoryPanel() {
        isHistoryPanelShown = false

        // 将面板动画滑出屏幕外
        val panelWidth = historyPanelWidth.toFloat()
        historyPanel.animate()
            .translationX(-panelWidth)
            .setDuration(300)
            .withEndAction {
                historyPanel.visibility = View.GONE
            }
            .start()

        // 遮罩层渐出
        historyOverlay.animate()
            .alpha(0f)
            .setDuration(300)
            .withEndAction {
                historyOverlay.visibility = View.GONE
            }
            .start()

        // 将箭头按钮平滑动画移回屏幕内
        btnHistoryContainer.animate()
            .translationX(0f)
            .setDuration(300)
            .start()

        // 更新按钮图标为展开箭头（指向右边）
        btnHistory.rotation = 0f

        // 清除长按状态（隐藏删除按钮）
        aiHistoryAdapter.clearLongPressState()
    }

    /**
     * 创建新对话
     */
    private fun createNewChat() {
        // 检查当前是否有会话
        if (sessions.isEmpty()) {
            // 没有会话历史，直接创建新会话
            lifecycleScope.launch {
                try {
                    val response = ApiClient.getAiApiService().createSession(userId)
                    if (response.isSuccessful) {
                        response.body()?.let { apiResponse: ApiResponse<AiChatSessionDto> ->
                            val newSession = apiResponse.data
                            if (newSession != null) {
                                sessions.add(0, newSession)
                                aiHistoryAdapter.submitList(sessions.toList())
                                switchToSession(newSession)
                                tvEmptyHistory.visibility = View.GONE
                                rvHistory.visibility = View.VISIBLE
                                UnifiedToast.showCenter(this@AiChatActivity, "新对话已创建", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "创建会话异常", e)
                    e.printStackTrace()
                    UnifiedToast.showErrorCenter(this@AiChatActivity, "创建对话失败", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                }
            }
            return
        }

        // 当前会话有聊天记录，可以创建新会话
        if (aiChatItems.isNotEmpty()) {
            lifecycleScope.launch {
                try {
                    val response = ApiClient.getAiApiService().createSession(userId)
                    if (response.isSuccessful) {
                        response.body()?.let { apiResponse: ApiResponse<AiChatSessionDto> ->
                            val newSession = apiResponse.data
                            if (newSession != null) {
                                sessions.add(0, newSession)
                                aiHistoryAdapter.submitList(sessions.toList())
                                switchToSession(newSession)
                                tvEmptyHistory.visibility = View.GONE
                                rvHistory.visibility = View.VISIBLE
                                UnifiedToast.showCenter(this@AiChatActivity, "新对话已创建", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "创建会话异常", e)
                    e.printStackTrace()
                    UnifiedToast.showErrorCenter(this@AiChatActivity, "创建对话失败", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                }
            }
            return
        }

        // 当前会话没有聊天记录，提示用户
        UnifiedToast.showCenter(this@AiChatActivity, "当前会话为空", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
    }

    override fun onBackPressed() {
        if (isHistoryPanelShown) {
            hideHistoryPanel()
        } else {
            super.onBackPressed()
        }
    }

    private fun loadSessions(showFirstSessionMessage: Boolean = true) {
        lifecycleScope.launch {
            try {
                val response = ApiClient.getAiApiService().getSessions(userId)
                if (response.isSuccessful) {
                    response.body()?.let { apiResponse: ApiResponse<List<AiChatSessionDto>> ->
                        val sessionList = apiResponse.data
                        sessions.clear()
                        sessions.addAll(sessionList ?: emptyList())

                        // 更新历史记录列表
                        aiHistoryAdapter.submitList(sessions.toList())

                        // 显示/隐藏空状态
                        if (sessions.isEmpty()) {
                            tvEmptyHistory.visibility = View.VISIBLE
                            rvHistory.visibility = View.GONE
                            // 如果没有会话历史，直接创建一个新会话，并切换到该会话
                            createNewSession { newSessionId ->
                                sessionId = newSessionId
                                sessionId?.let { loadMessages(it) }
                            }
                        } else {
                            tvEmptyHistory.visibility = View.GONE
                            rvHistory.visibility = View.VISIBLE
                        }

                        // 仅在需要时加载第一个会话的消息（首次进入页面时）
                        if (showFirstSessionMessage && sessions.isNotEmpty() && sessionId == null) {
                            sessionId = sessions.firstOrNull()?.id
                            sessionId?.let { loadMessages(it) }
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * 创建新会话（仅创建，不切换）
     * 返回创建的会话ID，如果失败返回null
     */
    private fun createNewSession(onSuccess: ((Long) -> Unit)? = null): Long? {
        var createdSessionId: Long? = null
        lifecycleScope.launch {
            try {
                val response = ApiClient.getAiApiService().createSession(userId)
                if (response.isSuccessful) {
                    response.body()?.let { apiResponse: ApiResponse<AiChatSessionDto> ->
                        val newSession = apiResponse.data
                        if (newSession != null) {
                            // 将新会话添加到列表顶部
                            sessions.add(0, newSession)
                            aiHistoryAdapter.submitList(sessions.toList())

                            // 设置sessionId
                            createdSessionId = newSession.id

                            // 显示空状态隐藏
                            tvEmptyHistory.visibility = View.GONE
                            rvHistory.visibility = View.VISIBLE

                            // 回调成功
                            onSuccess?.invoke(newSession.id)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "创建会话异常", e)
                e.printStackTrace()
            }
        }
        return createdSessionId
    }

    /**
     * 切换到指定会话
     */
    private fun switchToSession(session: AiChatSessionDto) {
        // 清除长按状态（隐藏删除按钮）
        aiHistoryAdapter.clearLongPressState()

        // 更新当前会话ID
        sessionId = session.id

        // 清空当前聊天记录
        aiChatItems.clear()
        aiChatAdapter.notifyDataSetChanged()

        // 加载该会话的消息
        loadMessages(session.id)

        // 关闭历史面板
        hideHistoryPanel()

        // 更新标题
        tvTitle.text = session.title.ifEmpty { "新对话" }
    }

    /**
     * 删除会话
     */
    private fun deleteSession(session: AiChatSessionDto) {
        // 显示确认删除对话框
        AlertDialog.Builder(this)
            .setTitle("删除会话")
            .setMessage("确定要删除会话 \"${session.title.ifEmpty { "新对话" }}\" 吗？")
            .setPositiveButton("删除") { _, _ ->
                performDeleteSession(session)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun performDeleteSession(session: AiChatSessionDto) {
        lifecycleScope.launch {
            try {
                val response = ApiClient.getAiApiService().deleteSession(session.id, userId)
                if (response.isSuccessful) {
                    // 从列表中移除
                    sessions.removeAll { it.id == session.id }
                    aiHistoryAdapter.submitList(sessions.toList())
                    aiHistoryAdapter.clearLongPressState()

                    // 显示/隐藏空状态
                    if (sessions.isEmpty()) {
                        tvEmptyHistory.visibility = View.VISIBLE
                        rvHistory.visibility = View.GONE
                    }

                    // 如果删除的是当前会话，重新选择第一个会话
                    if (sessionId == session.id) {
                        if (sessions.isNotEmpty()) {
                            sessionId = sessions.firstOrNull()?.id
                            sessionId?.let { loadMessages(it) }
                        } else {
                            sessionId = null
                            aiChatItems.clear()
                            aiChatAdapter.notifyDataSetChanged()
                        }
                    }

                    Toast.makeText(this@AiChatActivity, "会话已删除", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(this@AiChatActivity, "删除失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun loadMessages(sessionId: Long) {
        lifecycleScope.launch {
            try {
                val response = ApiClient.getAiApiService().getMessages(sessionId, userId)
                if (response.isSuccessful) {
                    response.body()?.let { apiResponse: ApiResponse<List<AiChatMessageDto>> ->
                        val chatMessages = apiResponse.data
                        chatMessages?.forEach { msg ->
                            val isUser = msg.role == "USER"
                            // 将 Message 转换为 AiChatItem
                            val aiChatItem = if (isUser) {
                                UserChatItem(
                                    id = msg.id,
                                    timestamp = msg.createdAt,
                                    content = msg.content
                                )
                            } else {
                                // 从数据库加载历史消息中的商品和商家卡片数据
                                val productCards = msg.products?.map { product ->
                                    ProductCard(
                                        id = product.id,
                                        title = product.title,
                                        subtitle = product.subtitle,
                                        price = product.price,
                                        sales = product.sales,
                                        rating = product.rating,
                                        storeName = product.storeName,
                                        storeId = product.storeId,
                                        imageUrl = product.imageUrl
                                    )
                                } ?: emptyList()

                                val storeCards = msg.stores?.map { store ->
                                    StoreCard(
                                        id = store.id,
                                        name = store.name,
                                        description = store.description,
                                        logoUrl = store.logoUrl
                                    )
                                } ?: emptyList()

                                AssistantChatItem(
                                    id = msg.id,
                                    timestamp = msg.createdAt,
                                    content = msg.content,
                                    products = productCards,
                                    stores = storeCards
                                )
                            }
                            if (!aiChatItems.any { it.id == aiChatItem.id }) {
                                aiChatItems.add(aiChatItem)
                            }
                        }
                        aiChatAdapter.notifyDataSetChanged()
                        scrollToBottom()

                        // 加载完历史消息后，检查所有商品的可用性
                        checkAllProductsAvailability()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * 检查所有已加载商品的可用性（用于历史记录加载后）
     */
    private fun checkAllProductsAvailability() {
        // 收集所有商品ID
        val allProductIds = aiChatItems
            .filterIsInstance<AssistantChatItem>()
            .flatMap { it.products }
            .map { it.id }
            .distinct()

        if (allProductIds.isEmpty()) return

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val response = mallApi.batchCheckAvailability(BatchAvailabilityRequest(allProductIds)).execute()
                if (response.isSuccessful) {
                    val body = response.body()
                    val availabilityMap = body?.data ?: emptyMap()
                    // 所有状态变更合并到主线程一次更新
                    withContext(Dispatchers.Main) {
                        availabilityMap.forEach { (productId, isAvailable) ->
                            if (!isAvailable) {
                                updateProductAvailability(productId, false)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "批量检查商品可用性失败: ${e.message}")
            }
        }
    }

    private fun sendMessage(content: String) {
        val currentTime = System.currentTimeMillis().toString()

        // 确保有有效的会话ID，如果为空则创建新会话
        if (sessionId == null) {
            Log.w(TAG, "sessionId is null, creating new session before sending message")
            lifecycleScope.launch {
                try {
                    val response = ApiClient.getAiApiService().createSession(userId)
                    if (response.isSuccessful) {
                        response.body()?.let { apiResponse: ApiResponse<AiChatSessionDto> ->
                            val newSession = apiResponse.data
                            if (newSession != null) {
                                sessionId = newSession.id
                                sessions.add(0, newSession)
                                aiHistoryAdapter.submitList(sessions.toList())
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Create session failed before sending message", e)
                    return@launch
                }
                // 创建会话后再发送消息
                doSendMessage(content, currentTime)
            }
        } else {
            doSendMessage(content, currentTime)
        }
    }

    /**
     * 执行发送消息的实际逻辑
     */
    private fun doSendMessage(content: String, currentTime: String) {

        // 添加用户消息
        val userChatItem = UserChatItem(
            id = currentTime.toLong(),
            timestamp = currentTime,
            content = content
        )
        aiChatItems.add(userChatItem)
        aiChatAdapter.notifyItemInserted(aiChatItems.size - 1)
        scrollToBottom()

        // 如果会话标题是默认的，立即更新为用户发送的消息内容
        sessionId?.let { sid ->
            val currentSession = sessions.find { it.id == sid }
            if (currentSession != null && (currentSession.title == "New Chat" || currentSession.title == "新对话")) {
                val title = if (content.length > 30) {
                    content.take(30) + "..."
                } else {
                    content
                }
                updateSessionTitle(sid, title)
            }
        }

        etMessage.setText("")

        // 添加 AI 消息（初始为空，表示思考中）
        val assistantChatItem = AssistantChatItem(
            id = (currentTime.toLong() + 1),
            timestamp = currentTime,
            content = "",
            products = emptyList(),
            stores = emptyList()
        )
        aiChatItems.add(assistantChatItem)
        aiChatAdapter.notifyItemInserted(aiChatItems.size - 1)
        scrollToBottom()

        // 发送请求到后端
        val requestBody = JSONObject().apply {
            put("message", content)
            put("userId", userId)
            sessionId?.let { put("sessionId", it) }
        }.toString().toRequestBody("application/json; charset=UTF-8".toMediaType())

        val request = Request.Builder()
            .url("${ApiClient.getAiBaseUrl()}api/v1/ai/chat")
            .post(requestBody)
            .build()

        currentCall = okHttpClient.newCall(request)

        // 使用协程在后台线程处理非流式响应
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val response = currentCall?.execute()
                if (response?.isSuccessful == true) {
                    val body = response.body
                    if (body != null) {
                        val reader = BufferedReader(InputStreamReader(body.byteStream()))
                        val responseText = reader.readText()
                        reader.close()

                        Log.i(TAG, "Raw API response: $responseText")

                        // 解析外层 ApiResponse
                        val json = JSONObject(responseText)
                        val apiCode = json.optInt("code", -1)

                        if (apiCode == 200) {
                            // 获取内层 data 对象
                            val dataObj = json.optJSONObject("data")
                            if (dataObj != null) {
                                val data = dataObj.optString("data", "")

                                // 解析商品卡片列表
                                val productsList = mutableListOf<ProductCard>()
                                val productsJsonArray = dataObj.optJSONArray("products")
                                if (productsJsonArray != null) {
                                    for (i in 0 until productsJsonArray.length()) {
                                        val productJson = productsJsonArray.getJSONObject(i)
                                        productsList.add(
                                            ProductCard(
                                                id = productJson.optLong("id", 0),
                                                title = productJson.optString("title", "未知商品"),
                                                subtitle = productJson.optString("subtitle", null),
                                                price = productJson.optString("price", "¥0.00"),
                                                sales = productJson.optString("sales", "0"),
                                                rating = productJson.optString("rating", "0.0"),
                                                storeName = productJson.optString("storeName", "店铺"),
                                                storeId = productJson.optLong("storeId", 0),
                                                imageUrl = productJson.optString("imageUrl", null)
                                            )
                                        )
                                    }
                                }

                                // 解析商家卡片列表
                                val storesList = mutableListOf<StoreCard>()
                                val storesJsonArray = dataObj.optJSONArray("stores")
                                if (storesJsonArray != null) {
                                    for (i in 0 until storesJsonArray.length()) {
                                        val storeJson = storesJsonArray.getJSONObject(i)
                                        storesList.add(
                                            StoreCard(
                                                id = storeJson.optLong("id", 0),
                                                name = storeJson.optString("name", "未知店铺"),
                                                description = storeJson.optString("description", null),
                                                logoUrl = storeJson.optString("logoUrl", null)
                                            )
                                        )
                                    }
                                }

                                // 更新 sessionId（如果是新会话）
                                val returnedSessionId = dataObj.optLong("sessionId", -1)
                                if (returnedSessionId != -1L && sessionId == null) {
                                    sessionId = returnedSessionId
                                }

                                withContext(Dispatchers.Main) {
                                    updateAiMessage(assistantChatItem, data, productsList, storesList)
                                    // 异步检查商品可用性
                                    checkProductsAvailability(assistantChatItem, productsList)
                                }
                            } else {
                                withContext(Dispatchers.Main) {
                                    updateAiMessage(assistantChatItem, "响应数据解析失败")
                                }
                            }
                        } else {
                            val errorMsg = json.optString("message", "请求失败")
                            withContext(Dispatchers.Main) {
                                updateAiMessage(assistantChatItem, errorMsg)
                            }
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        updateAiMessage(assistantChatItem, "\n\n抱歉，发生了错误: ${response?.code}")
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    updateAiMessage(assistantChatItem, "\n\n抱歉，发生了错误: ${e.message}")
                }
            }
        }
    }

    private fun updateAiMessage(
        assistantChatItem: AssistantChatItem,
        newContent: String,
        products: List<ProductCard> = emptyList(),
        stores: List<StoreCard> = emptyList()
    ) {
        val index = aiChatItems.indexOfFirst { it.id == assistantChatItem.id }
        if (index != -1) {
            // 更新消息内容
            val currentItem = aiChatItems[index]
            if (currentItem is AssistantChatItem) {
                val updatedItem = currentItem.copy(
                    content = currentItem.content + newContent,
                    products = products.ifEmpty { currentItem.products },
                    stores = stores.ifEmpty { currentItem.stores }
                )
                aiChatItems[index] = updatedItem
                aiChatAdapter.notifyItemChanged(index)
                scrollToBottom()

                // AI 回复完成后，如果会话标题是默认的，则更新为AI的回复内容
                sessionId?.let { sid ->
                    val currentSession = sessions.find { it.id == sid }
                    if (currentSession != null && (currentSession.title == "New Chat" || currentSession.title == "新对话")) {
                        // 获取AI的回复内容作为标题
                        val aiContent = newContent.trim()
                        if (aiContent.isNotEmpty()) {
                            val title = if (aiContent.length > 30) {
                                aiContent.take(30) + "..."
                            } else {
                                aiContent
                            }
                            updateSessionTitle(sid, title)
                        }
                    }
                }
            }
        }
    }

    /**
     * 更新会话标题
     */
    private fun updateSessionTitle(sid: Long, title: String) {
        lifecycleScope.launch {
            try {
                val request = UpdateSessionTitleRequest(title)
                val response = ApiClient.getAiApiService().updateSessionTitle(sid, userId, request)
                if (response.isSuccessful) {
                    // 更新本地会话列表
                    val index = sessions.indexOfFirst { it.id == sid }
                    if (index != -1) {
                        val updatedSession = response.body()?.data
                        if (updatedSession != null) {
                            sessions[index] = updatedSession
                            aiHistoryAdapter.submitList(sessions.toList())

                            // 如果是当前会话，更新标题显示
                            if (sid == sessionId) {
                                tvTitle.text = title
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun scrollToBottom() {
        if (aiChatItems.isNotEmpty()) {
            rvMessages.smoothScrollToPosition(aiChatItems.size - 1)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        currentCall?.cancel()
    }

    /**
     * 添加商品到购物车（通过 AI 服务）
     */
    private fun addToCart(product: ProductCard) {
        lifecycleScope.launch {
            try {
                val req = AddCartRequest(
                    userId = userId,
                    skuId = 0, // 使用 productId 方式添加
                    quantity = 1,
                    productId = product.id
                )

                val response = aiApiService.addToCart(req)

                if (response.isSuccessful) {
                    val body = response.body()
                    if (body?.code == 200) {
                        UnifiedToast.showCenter(this@AiChatActivity, "已添加到购物车", ColorTheme.DARK_TRANSPARENT)
                    } else {
                        val message = body?.message ?: "添加失败"
                        UnifiedToast.showCenter(this@AiChatActivity, message, ColorTheme.DARK_TRANSPARENT)
                    }
                } else {
                    UnifiedToast.showCenter(this@AiChatActivity, "添加失败: ${response.code()}", ColorTheme.DARK_TRANSPARENT)
                }
            } catch (e: Exception) {
                Log.e(TAG, "添加购物车失败", e)
                UnifiedToast.showCenter(this@AiChatActivity, "添加失败: ${e.message}", ColorTheme.DARK_TRANSPARENT)
            }
        }
    }

    /**
     * 异步检查商品列表的可用性（批量请求，并发更新UI）
     * 合并所有商品ID为一次API调用，避免N次串行网络请求
     */
    private fun checkProductsAvailability(assistantChatItem: AssistantChatItem, products: List<ProductCard>) {
        if (products.isEmpty()) return
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val ids = products.map { it.id }
                val response = mallApi.batchCheckAvailability(BatchAvailabilityRequest(ids)).execute()
                if (response.isSuccessful) {
                    val body = response.body()
                    val availabilityMap = body?.data ?: emptyMap()
                    // 所有状态变更合并到主线程一次更新
                    withContext(Dispatchers.Main) {
                        availabilityMap.forEach { (productId, isAvailable) ->
                            if (!isAvailable) {
                                updateProductAvailability(productId, false)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "批量检查商品可用性失败: ${e.message}")
                // 网络错误不标记为不可用，避免误伤
            }
        }
    }

    /**
     * 更新指定商品的可用性状态（更新所有包含该商品的消息）
     */
    private fun updateProductAvailability(productId: Long, isAvailable: Boolean) {
        // 遍历查找所有包含该商品的 AssistantChatItem 并更新
        aiChatItems.forEachIndexed { index, item ->
            if (item is AssistantChatItem && item.products.any { it.id == productId }) {
                val updatedProducts = item.products.map { p ->
                    if (p.id == productId) {
                        // 使用 copy 创建新的 ProductCard，带上 isAvailable 字段
                        ProductCard(
                            id = p.id,
                            title = p.title,
                            subtitle = p.subtitle,
                            price = p.price,
                            sales = p.sales,
                            rating = p.rating,
                            storeName = p.storeName,
                            storeId = p.storeId,
                            imageUrl = p.imageUrl,
                            isAvailable = isAvailable
                        )
                    } else {
                        p
                    }
                }
                aiChatItems[index] = item.copy(products = updatedProducts)
                aiChatAdapter.notifyItemChanged(index)
            }
        }
    }
}
