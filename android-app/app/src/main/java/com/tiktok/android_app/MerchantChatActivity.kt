package com.tiktok.android_app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.adapter.MessageAdapter
import com.tiktok.android_app.model.Message
import com.tiktok.android_app.model.UserInfo
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.WebSocketClientManager
import com.tiktok.android_app.utils.JwtUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import android.view.ViewTreeObserver
import android.graphics.Rect
import com.tiktok.android_app.utils.ImageLoader
import androidx.lifecycle.lifecycleScope
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.tiktok.android_app.network.MarkMessagesAsReadRequest

/**
 * 专用于用户与商家的即时聊天页面（不复用原有 ChatActivity 的限制逻辑）
 * - 发送消息没有状态限制，始终允许发送
 * - 使用同样的 WebSocketClientManager，receiverId 使用传入的 storeId（服务端需支持）
 */
class MerchantChatActivity : AppCompatActivity() {

    private var storeId: Long = 0L
    private lateinit var rvMessages: RecyclerView
    private lateinit var etMessage: EditText
    private lateinit var btnSend: ImageView
    private lateinit var btnBack: ImageView
    private lateinit var tvChatTitle: TextView
    private lateinit var messageAdapter: MessageAdapter
    private val messages = mutableListOf<Message>()
    // 使用全局 WebSocketProvider，不直接持有 client 实例
    private var resolvedMerchantUserId: Long? = null
    private var keyboardLayoutListener: ViewTreeObserver.OnGlobalLayoutListener? = null
    private var isKeyboardVisible: Boolean = false
    private var inputFloatingContainer: View? = null
    private var actionButtons: View? = null
    private var ivTopAvatar: ImageView? = null
    private val userAvatarMap: MutableMap<Long, String> = mutableMapOf()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_merchant_chat)
        // 确保窗口在软键盘弹起时调整布局（使输入框随键盘上移）
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        // 设置状态栏透明并使用深色图标（黑色）以匹配聊天页面样式
        try {
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        } catch (_: Exception) {}

        storeId = intent.getLongExtra("storeId", 0L)
        tvChatTitle = findViewById(R.id.tvChatTitle)
        tvChatTitle.text = "与店铺聊天"
        // 尝试绑定标题头像（如果布局中有 ivAvatar）
        ivTopAvatar = try { findViewById(R.id.ivAvatar) } catch (_: Exception) { null }

        btnBack = findViewById(R.id.btnBack)
        btnBack.setOnClickListener { finish() }

        rvMessages = findViewById(R.id.rvMessages)
        rvMessages.layoutManager = LinearLayoutManager(this)
        val currentUserIdVal = getCurrentUserId() ?: 0L
        messageAdapter = MessageAdapter(messages, currentUserIdVal, avatarProvider = { userId ->
            userAvatarMap[userId] ?: ""
        }, onAvatarClick = { uid ->
            try { navigateToUserProfile(uid) } catch (_: Exception) {}
        })
        rvMessages.adapter = messageAdapter

        etMessage = findViewById(R.id.etMessage)
        btnSend = findViewById(R.id.btnSend)

        // 初始禁止发送，直到解析到 merchantUserId
        etMessage.isEnabled = false
        btnSend.isEnabled = false

        // 在连接WebSocket前通过 REST 查询 storeId -> merchantUserId（若可用），以便把消息发送到 merchantUserId
        resolveMerchantOwnerAndConnect()

        btnSend.setOnClickListener {
            val content = etMessage.text.toString().trim()
            if (content.isEmpty()) return@setOnClickListener
            sendMessage(content)
            etMessage.setText("")
        }
        // 尝试获取输入容器与操作按钮（若布局包含这些 ID）
        try {
            inputFloatingContainer = findViewById(R.id.inputFloatingContainer)
        } catch (_: Exception) { inputFloatingContainer = null }
        try {
            actionButtons = findViewById(R.id.actionButtons)
        } catch (_: Exception) { actionButtons = null }
        // 注册键盘监听，确保输入框位于软键盘上方（仿照好友页面逻辑）
        registerKeyboardListener()
    }

    private fun initializeWebSocket() {
        // 使用全局单例 WebSocketProvider 管理连接与监听
        val provider = com.tiktok.android_app.network.WebSocketProvider
        provider.setOnMessageReceived { message ->
            runOnUiThread {
                try {
                    // 如果服务端返回了 clientMessageId（用于替换本地临时消息），优先替换
                    val clientId = message.clientMessageId
                    if (!clientId.isNullOrBlank()) {
                        val idx = messages.indexOfFirst { it.clientMessageId == clientId && it.id == 0L }
                        if (idx >= 0) {
                            // 替换本地临时消息为服务端消息（保留本地 avatar 映射）
                            messages[idx] = message
                            messageAdapter.notifyItemChanged(idx)
                            rvMessages.scrollToPosition(idx)
                            return@runOnUiThread
                        }
                    }

                    // 若服务端带有真实 id，避免重复添加
                    if (message.id > 0 && messages.any { it.id == message.id }) {
                        return@runOnUiThread
                    }

                    messages.add(message)
                    messageAdapter.notifyItemInserted(messages.size - 1)
                    rvMessages.scrollToPosition(messages.size - 1)

                    // If this is an incoming message from the merchant to current user, send read receipt
                    val currentUserId = getCurrentUserId() ?: 0L
                    val merchantIdForMsg = resolvedMerchantUserId ?: storeId
                    if (message.senderId == merchantIdForMsg && message.receiverId == currentUserId) {
                        try {
                            // send websocket read receipt
                            com.tiktok.android_app.network.WebSocketProvider.sendReadReceipt(message.senderId, listOf(message.id))
                        } catch (_: Exception) {}
                        // mark messages as read via REST to update server-side counters and notify other devices
                        try { markMessagesAsRead(listOf(message.id)) } catch (_: Exception) {}
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
        provider.setOnConnectionStatusChanged { connected -> }

        val currentUserId = getCurrentUserId()
        val token = getCurrentUserToken()
        if (currentUserId != null) {
            com.tiktok.android_app.network.WebSocketProvider.connect(currentUserId, token)
        }
    }

    private fun registerKeyboardListener() {
        val rootView = findViewById<View>(android.R.id.content)
        val originalPaddingBottom = rvMessages.paddingBottom

        keyboardLayoutListener = ViewTreeObserver.OnGlobalLayoutListener {
            val r = Rect()
            rootView.getWindowVisibleDisplayFrame(r)
            val screenHeight = rootView.rootView.height
            val keypadHeight = screenHeight - r.bottom

            // 如果键盘高度超过屏幕高度的 15%，认为键盘已弹起
            if (keypadHeight > screenHeight * 0.15) {
                // 取消任何计划的显示操作
                if (!isKeyboardVisible) {
                    isKeyboardVisible = true
                    // 如果存在输入容器，确保其可见并抬到最上层（和好友页面一致）
                    inputFloatingContainer?.let { ic ->
                        ic.visibility = View.VISIBLE
                        ic.bringToFront()
                    }
                    // 隐藏可能的操作按钮，避免遮挡输入（如果存在）
                    actionButtons?.let { ab ->
                        if (ab.visibility != View.GONE) ab.visibility = View.GONE
                    }

                    // 设置 RecyclerView 底部 padding，让输入框显示在键盘之上（与好友页面保持一致的距离）
                    val padding = keypadHeight + (16 * resources.displayMetrics.density).toInt() // 额外 16dp 安全区
                    rvMessages.setPadding(rvMessages.paddingLeft, rvMessages.paddingTop, rvMessages.paddingRight, padding)
                    // 额外：尝试直接把输入容器上移，作为兼容性 fallback（某些设备 adjustResize 无效）
                    val inputContainerView: View? = inputFloatingContainer ?: (etMessage.parent as? View)
                    inputContainerView?.translationY = (-keypadHeight).toFloat()
                    // 延迟滚动到底部，确保布局完成
                    rvMessages.postDelayed({ rvMessages.scrollToPosition(messageAdapter.itemCount - 1) }, 120L)
                }
            } else {
                if (isKeyboardVisible) {
                    isKeyboardVisible = false
                    // 恢复原始 padding
                    rvMessages.setPadding(rvMessages.paddingLeft, rvMessages.paddingTop, rvMessages.paddingRight, originalPaddingBottom)
                    // 延迟显示操作按钮（如果需要）
                    actionButtons?.let { ab ->
                        ab.postDelayed({
                            try { if (ab.visibility != View.VISIBLE) ab.visibility = View.VISIBLE } catch (_: Exception) {}
                        }, 200L)
                    }
                    // 恢复输入容器位置
                    val inputContainerView: View? = inputFloatingContainer ?: (etMessage.parent as? View)
                    inputContainerView?.translationY = 0f
                }
            }
        }

        rootView.viewTreeObserver.addOnGlobalLayoutListener(keyboardLayoutListener)
    }

    /**
     * 加载历史消息（从 merchant backend），并去重合并到本地列表
     */
    private fun loadHistoryFromBackend() {
        val currentUserId = getCurrentUserId() ?: return
        val merchantId = resolvedMerchantUserId ?: return

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val chatApi = ApiClient.createService(com.tiktok.android_app.network.ChatApiService::class.java)
                val resp = chatApi.getMerchantMessages(currentUserId, merchantId, 100, 0)
                if (resp.isSuccessful && resp.body() != null && resp.body()!!.data != null) {
                    val list = resp.body()!!.data!!
                    // 转换并去重：根据 id 或 clientMessageId
                    val loaded = mutableListOf<com.tiktok.android_app.model.Message>()
                    for (m in list.reversed()) { // 服务端按 desc 返回，反转为升序
                        val id = (m["id"] as? Number)?.toLong() ?: 0L
                        val senderIsMerchant = (m["senderIsMerchant"] as? Number)?.toInt() ?: 0
                        val senderId = if (senderIsMerchant == 1) (m["merchantUserId"] as Number).toLong() else (m["userId"] as Number).toLong()
                        val receiverId = if (senderIsMerchant == 1) (m["userId"] as Number).toLong() else (m["merchantUserId"] as Number).toLong()
                        val content = m["content"] as? String ?: ""
                        val messageType = (m["messageType"] as? Number)?.toInt() ?: 1
                        val clientMessageId = m["clientMessageId"] as? String
                        val createdAt = m["createdAt"] as? String ?: ""
                        val msg = com.tiktok.android_app.model.Message(
                            id = id,
                            senderId = senderId,
                            receiverId = receiverId,
                            content = content,
                            messageType = messageType,
                            isRead = ((m["is_read"] as? Number)?.toInt() ?: 0) == 1,
                            readAt = null,
                            createdAt = createdAt,
                            updatedAt = createdAt,
                            clientMessageId = clientMessageId
                        )
                        loaded.add(msg)
                    }

                    // 合并到 UI（去重）——先清空本地临时消息，然后合并服务端历史
                    // 合并到 UI（去重）——先清空本地临时消息，然后合并服务端历史
                    runOnUiThread {
                        messages.clear()

                        val existingIds = mutableSetOf<Long>()
                        val existingClientIds = mutableSetOf<String>()
                        for (lm in loaded) {
                            if (lm.id > 0 && existingIds.contains(lm.id)) continue
                            if (!lm.clientMessageId.isNullOrBlank() && existingClientIds.contains(lm.clientMessageId)) continue
                            messages.add(lm)
                            if (lm.id > 0) existingIds.add(lm.id)
                            lm.clientMessageId?.let { existingClientIds.add(it) }
                        }

                        // 先从本地缓存加载头像映射
                        val prefs = getSharedPreferences("avatar_cache", Context.MODE_PRIVATE)
                        for (msg in messages) {
                            val uidSender = msg.senderId
                            val uidReceiver = msg.receiverId
                            prefs.getString(uidSender.toString(), null)?.let { userAvatarMap[uidSender] = it }
                            prefs.getString(uidReceiver.toString(), null)?.let { userAvatarMap[uidReceiver] = it }
                        }

                        messageAdapter.notifyDataSetChanged()
                        if (messages.isNotEmpty()) rvMessages.scrollToPosition(messages.size - 1)

                        // 标记来自商家的未读消息为已读（通知服务端并更新本地UI）
                        val unreadMessageIds = loaded
                            .filter { !it.isRead && it.receiverId == currentUserId }
                            .map { it.id }
                        if (unreadMessageIds.isNotEmpty()) {
                            markMessagesAsRead(unreadMessageIds)
                        }

                        // 异步拉取缺失头像并更新
                        val currentUserForMissing = getCurrentUserId() ?: 0L
                        val missing = messages.flatMap { listOf(it.senderId, it.receiverId) }.toSet().filter { !userAvatarMap.containsKey(it) && it != currentUserForMissing }
                        if (missing.isNotEmpty()) {
                            lifecycleScope.launch {
                                val userApi = ApiClient.createService(com.tiktok.android_app.network.UserApiService::class.java)
                                missing.forEach { uid ->
                                    try {
                                        val resp = userApi.getUserAvatar(uid)
                                        if (resp.isSuccessful && resp.body()?.data != null) {
                                            val avatarUrl = resp.body()!!.data!!["avatar"] ?: ""
                                            if (avatarUrl.isNotBlank()) {
                                                userAvatarMap[uid] = avatarUrl
                                                prefs.edit().putString(uid.toString(), avatarUrl).apply()
                                                runOnUiThread { messageAdapter.notifyDataSetChanged() }
                                            }
                                        }
                                    } catch (_: Exception) {}
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { showToast("加载历史消息失败: ${e.message}") }
            }
        }
    }

    /**
     * 先调用后端获取店铺 owner 的 userId（merchant user id），然后建立 WebSocket 连接
     */
    private fun resolveMerchantOwnerAndConnect() {
        val sid = storeId
        if (sid <= 0) {
            // 未提供有效 storeId，不能继续（不使用回退）
            runOnUiThread { showToast("无效的店铺ID，无法建立聊天") }
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                // 使用 chat-service 提供的 store -> owner 接口（移动端应调用 app-backend）
                val chatApi = ApiClient.createService(com.tiktok.android_app.network.ChatApiService::class.java)
                val resp = chatApi.getStoreOwner(sid)
                if (resp.isSuccessful && resp.body() != null && resp.body()!!.data != null) {
                    val data = resp.body()!!.data!!
                    val ownerAny = data["ownerUserId"]
                    if (ownerAny != null) {
                        try {
                            val ownerLong = when (ownerAny) {
                                is Number -> ownerAny.toLong()
                                is String -> ownerAny.toLongOrNull()
                                else -> null
                            }
                            if (ownerLong != null) resolvedMerchantUserId = ownerLong
                        } catch (_: Exception) {}
                    }
                }
            } catch (e: Exception) {
                // 忽略查询失败，仍然连接WebSocket（发送时会使用 storeId 作为备选）
            } finally {
                runOnUiThread {
                    initializeWebSocket()
                    // 如果解析到了 ownerUserId，启用输入框与发送
                    // Always attempt to load merchant/store info (name + logo) first so we can
                    // prefer store logo when resolving avatars. This prevents user-avatar fetches
                    // from overwriting the store logo due to race conditions.
                    loadMerchantInfo()
                    if (resolvedMerchantUserId != null) {
                        etMessage.isEnabled = true
                        btnSend.isEnabled = true
                        // 加载历史消息（在 logo 已加载或正在加载后执行）
                        loadHistoryFromBackend()
                    } else {
                        // 如果未解析到 ownerUserId，告知用户并保持禁用发送按钮
                        showToast("无法获取店铺所属商家，暂时无法发送消息")
                    }
                }
            }
        }
    }

    private fun loadMerchantInfo() {
        val sid = storeId
        if (sid <= 0) return
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val chatApi = ApiClient.createService(com.tiktok.android_app.network.ChatApiService::class.java)
                val resp = chatApi.getStoreDetails(sid)
                if (resp.isSuccessful && resp.body()?.data != null) {
                    val data = resp.body()!!.data!!
                    val storeName = data["name"] as? String ?: "店铺"
                    val logoUrl = data["logoUrl"] as? String ?: ""
                    runOnUiThread {
                        try { tvChatTitle.text = storeName } catch (_: Exception) {}
                        try {
                            ivTopAvatar?.let { iv ->
                                if (logoUrl.isNotBlank()) {
                                    ImageLoader.loadCircleImageOptimized(this@MerchantChatActivity, logoUrl, iv)
                                    iv.visibility = View.VISIBLE
                                // Map both resolved merchant user id and store id to the store logo.
                                // Some messages may use storeId or merchantUserId as senderId depending on path.
                                try {
                                    // persist mapping to in-memory map used by adapter
                                    resolvedMerchantUserId?.let { mid -> userAvatarMap[mid] = logoUrl }
                                    userAvatarMap[storeId] = logoUrl
                                    // also persist to shared prefs so subsequent loads prefer logo
                                    val prefs = getSharedPreferences("avatar_cache", Context.MODE_PRIVATE)
                                    resolvedMerchantUserId?.let { mid -> prefs.edit().putString(mid.toString(), logoUrl).apply() }
                                    prefs.edit().putString(storeId.toString(), logoUrl).apply()
                                } catch (_: Exception) {}
                                    messageAdapter.notifyDataSetChanged()
                                } else {
                                    iv.visibility = View.GONE
                                }
                            }
                        } catch (_: Exception) {}
                    }
                }
            } catch (_: Exception) {}
        }
    }

    private fun sendMessage(content: String) {
        // 仅使用解析到的 merchantUserId；若未解析到则阻止发送
        val receiverId = resolvedMerchantUserId ?: run {
            runOnUiThread { showToast("正在获取商家账号，请稍候") }
            return
        }
        val clientId = java.util.UUID.randomUUID().toString()
        // 发送时明确告知服务端：这是用户端在与商家会话中发送的消息（senderIsMerchant = false）
        com.tiktok.android_app.network.WebSocketProvider.sendMessage(receiverId, content, 1, clientId, isMerchant = true, senderIsMerchant = false)

        // 本地回显
        // Use ISO-8601 UTC instant string to match chat adapter parsing (avoid local 'Z' mismatch)
        val now = java.time.Instant.now().toString()
        val localMessage = Message(
            id = 0L,
            senderId = getCurrentUserId() ?: 0L,
            receiverId = receiverId,
            content = content,
            messageType = 1,
            isRead = false,
            readAt = null,
            createdAt = now,
            updatedAt = now,
            clientMessageId = clientId
        )
        messages.add(localMessage)
        messageAdapter.notifyItemInserted(messages.size - 1)
        rvMessages.scrollToPosition(messages.size - 1)
        // 标记本地 clientMessageId 为已见，避免收到服务端广播时重复显示
        try {
            com.tiktok.android_app.network.WebSocketProvider.markClientMessageSeen(clientId)
        } catch (_: Exception) {}
    }

    /**
     * 标记消息为已读（调用 chat 服务的 REST 接口），并在本地更新状态与发送广播以刷新未读红点
     */
    private fun markMessagesAsRead(messageIds: List<Long>) {
        val currentUserId = getCurrentUserId() ?: return
        val chatApi = ApiClient.createService(com.tiktok.android_app.network.ChatApiService::class.java)
        val request = MarkMessagesAsReadRequest(userId = currentUserId, messageIds = messageIds)

        lifecycleScope.launch {
            try {
                var updatedCount = 0
                var updatedMerchantCount = 0
                // If we have a resolved merchant owner id, prefer calling the merchant-specific mark-read endpoint
                if (resolvedMerchantUserId != null) {
                    try {
                        val merchantResp = chatApi.markMerchantMessagesAsRead(request)
                        if (merchantResp.isSuccessful && merchantResp.body()?.data != null) {
                            updatedMerchantCount = (merchantResp.body()!!.data!!["updatedMerchantMessages"] as? Int)
                                ?: (merchantResp.body()!!.data!!["updatedCount"] as? Int ?: 0)
                        }
                    } catch (_: Exception) {}
                } else {
                    try {
                        val response = chatApi.markMessagesAsRead(request)
                        if (response.isSuccessful && response.body()?.data != null) {
                            updatedCount = response.body()!!.data!!["updatedCount"] as? Int ?: 0
                        }
                    } catch (_: Exception) {}
                }

                val totalUpdated = updatedCount + updatedMerchantCount
                android.util.Log.d("MerchantChatActivity", "Marked $totalUpdated messages as read (user:$updatedCount merchant:$updatedMerchantCount)")

                    // 更新本地消息列表
                    var hasUpdates = false
                    messages.forEachIndexed { index, message ->
                        if (messageIds.contains(message.id) && !message.isRead && message.receiverId == currentUserId) {
                            messages[index] = message.copy(isRead = true)
                            hasUpdates = true
                        }
                    }
                    if (hasUpdates) {
                        runOnUiThread { messageAdapter.notifyDataSetChanged() }
                    }

                    // 广播通知主页面更新未读计数（otherUserId 使用 merchant user id if available）
                    if (totalUpdated > 0) {
                        val ownerId = resolvedMerchantUserId
                        val intent = Intent("com.tiktok.MESSAGES_READ_UPDATE")
                        intent.putExtra("userId", currentUserId)
                        intent.putExtra("updatedCount", totalUpdated)
                        intent.putExtra("messageIds", messageIds.toLongArray())
                        if (ownerId != null && ownerId > 0) {
                            intent.putExtra("otherUserId", ownerId)
                        } else {
                            // fallback: include storeId so listeners can resolve owner if needed
                            intent.putExtra("storeId", storeId)
                        }
                        LocalBroadcastManager.getInstance(this@MerchantChatActivity).sendBroadcast(intent)
                    }
            } catch (e: Exception) {
                android.util.Log.e("MerchantChatActivity", "Error marking messages as read", e)
            }
        }
    }

    private fun getCurrentUserId(): Long? {
        return try {
            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            val token = prefs.getString("user_token", "") ?: ""
            if (token.isNotEmpty()) JwtUtils.getUserIdFromToken(token) else null
        } catch (e: Exception) {
            null
        }
    }

    private fun getCurrentUserToken(): String? {
        return try {
            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            val token = prefs.getString("user_token", "") ?: ""
            if (token.isNotEmpty()) token else null
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 跳转到用户主页（与 ChatActivity 相同逻辑）
     */
    private fun navigateToUserProfile(userId: Long) {
        val currentUser = getCurrentUserId()
        if (userId == currentUser) return

        lifecycleScope.launch {
            try {
                val userApi = ApiClient.createService(com.tiktok.android_app.network.UserApiService::class.java)
                val response = userApi.getUserById(userId)
                if (response.isSuccessful && response.body()?.data != null) {
                    val userProfile = response.body()!!.data!!
                    val intent = android.content.Intent(this@MerchantChatActivity, UserProfileActivity::class.java).apply {
                        putExtra("userId", userId)
                        putExtra("username", userProfile.username ?: "")
                        putExtra("nickname", userProfile.nickname ?: "")
                        putExtra("avatar", userProfile.avatar ?: "")
                        putExtra("signature", userProfile.signature ?: "")
                        putExtra("followerCount", userProfile.followerCount ?: 0L)
                        putExtra("followCount", userProfile.followCount ?: 0L)
                        putExtra("likeCount", userProfile.likeCount ?: 0L)
                        putExtra("backgroundCover", userProfile.backgroundCover ?: "")
                        putExtra("location", userProfile.location ?: "")
                        putExtra("gender", userProfile.gender ?: 0)
                    }
                    startActivity(intent)
                } else {
                    runOnUiThread { showToast("获取用户信息失败") }
                }
            } catch (e: Exception) {
                runOnUiThread { showToast("跳转失败: ${e.message}") }
            }
        }
    }

    /**
     * 简单的短时 Toast 提示封装
     */
    private fun showToast(message: String) {
        try {
            UnifiedToast.showCenter(this, message, ColorTheme.DARK_TRANSPARENT)
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        // 注意：不再清理 WebSocket 回调，因为 MainActivity 需要保留这些回调来更新消息页面列表和底部导航栏红点
        // WebSocket 连接由 WebSocketProvider 单例管理，不需要在这里处理
        
        // 移除键盘全局布局监听器
        try {
            keyboardLayoutListener?.let { listener ->
                val root = findViewById<View>(android.R.id.content)
                root.viewTreeObserver.removeOnGlobalLayoutListener(listener)
            }
        } catch (_: Exception) {}
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        // mark all visible messages as read when entering the merchant chat page
        markAllVisibleMessagesRead()
    }

    private fun markAllVisibleMessagesRead() {
        val currentUserId = getCurrentUserId() ?: return
        val unreadIdsBySender = messages
            .filter { !it.isRead && it.receiverId == currentUserId }
            .groupBy { it.senderId }
            .mapValues { entry -> entry.value.map { it.id } }

        val allIds = unreadIdsBySender.values.flatten().filter { it > 0L }
        if (allIds.isNotEmpty()) {
            try {
                unreadIdsBySender.forEach { (senderId, ids) ->
                    try { com.tiktok.android_app.network.WebSocketProvider.sendReadReceipt(senderId, ids) } catch (_: Exception) {}
                }
            } catch (_: Exception) {}
            markMessagesAsRead(allIds)
        }
    }
}

