package com.tiktok.android_app

import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.os.Handler
import android.os.Looper
import android.graphics.Rect
import android.view.ViewTreeObserver
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.adapter.EmojiPickerAdapter
import com.tiktok.android_app.adapter.MessageAdapter
import com.tiktok.android_app.model.Message
import com.tiktok.android_app.model.UserInfo
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.ChatApiService
import com.tiktok.android_app.network.MessagePageApiService
import com.tiktok.android_app.network.VideoApiService
import com.tiktok.android_app.network.VideoBatchRequest
import com.tiktok.android_app.network.WebSocketClientManager
import com.tiktok.android_app.utils.JwtUtils
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.util.Log
import android.view.Gravity
import android.widget.Toast
import com.tiktok.android_app.network.MarkMessagesAsReadRequest
import com.tiktok.android_app.utils.ImageLoader
import kotlinx.coroutines.launch

/**
 * 聊天页面 - 使用WebSocket实现实时通信
 * 实现要求：
 *  - 点击消息列表进入聊天页面
 *  - 使用WebSocket全双工通信
 *  - 退出页面时结束WebSocket连接
 */
class ChatActivity : AppCompatActivity() {

    companion object {
        private const val REQUEST_CODE_CHAT_INFO = 1001
    }

    private var otherUserId: Long = 0L
    private var otherUserName: String = ""
    private var otherUserAvatar: String = "" // 从 Intent 传递的头像
    private var chatStatus: String = "CONFIRMED"
    private var isRejectInitiator: Boolean = false
    private var isBlockInitiator: Boolean = false

    private lateinit var rvMessages: RecyclerView
    private lateinit var etMessage: EditText
    private lateinit var btnSend: ImageView
    private lateinit var bannerContainer: View
    private lateinit var bannerText: TextView
    private lateinit var inputFloatingContainer: View
    private lateinit var actionButtons: View
    private lateinit var linearLayoutManager: androidx.recyclerview.widget.LinearLayoutManager
    private var isKeyboardVisible: Boolean = false
    private var isEmojiPickerManuallyShown: Boolean = false  // 用户主动显示emoji面板的标志
    private lateinit var ivTopAvatar: ImageView

    private var keyboardLayoutListener: ViewTreeObserver.OnGlobalLayoutListener? = null
    private val uiHandler = Handler(Looper.getMainLooper())
    private var showActionRunnable: Runnable? = null

    private lateinit var messageAdapter: MessageAdapter
    private lateinit var chatStatusUpdateReceiver: BroadcastReceiver
    private val messages = mutableListOf<Message>()
    // 聊天相关的用户信息映射（userId -> UserInfo），用于渲染头像
    private var userInfoMap: Map<Long, UserInfo> = emptyMap()

    // Emoji 选择器（与评论区相同数据源）
    private lateinit var chatEmojiPickerContainer: View
    private lateinit var chatEmojiRecyclerView: RecyclerView
    private lateinit var emojiPickerAdapter: EmojiPickerAdapter
    private val chatEmojiPalette = listOf(
        "😀","😁","😂","🤣","😊","😇","🙂","🙃","😉","😍","🥰","😘","😗","😚","😋","😜",
        "🤪","😎","🤩","🥳","🤗","🤔","🤨","😐","😑","😶","🙄","😏","😣","😥","😮","🤐",
        "😯","😪","😴","😌","😛","😝","🤤","😓","😔","😕","🙁","☹️","😖","😫","😩","🥺",
        "😢","😭","😤","😠","😡","🤬","🤯","😳","🥵","🥶","😱","😨","😰","😓","🤢","🤮",
        "🤧","😇","🤠","🥸","😺","😸","😹","😻","😼","😾","🙈","🙉","🙊","💀","☠️","👻",
        "👽","🤖","💩","❤️","🧡","💛","💚","💙","💜","🖤","🤍","🤎","💔","❣️","💕","💞",
        "💓","💗","💖","💘","💝","💟","💌","👍","👏","🙏","💪","🌹","🌸","🌼","🌻","🌺","🌷",
        "🍀","🍃","🔥","✨","⭐","🌟","💫","⚡","☄️","🌈","❄️","☀️","🌙","⭐","🎉","🎊",
        "🎈","🎁","💡","📌","📎","✏️","📚","🎵","🎧","🎮","⚽","🏀","🏈","⚾","🎾","🥎","🏐"
    )

    // WebSocket客户端管理器
    // WebSocket 使用单例提供者，移除局部实例

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        // 设置状态栏透明
        window.apply {
            // 设置状态栏透明
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            statusBarColor = Color.TRANSPARENT

            // 设置状态栏文字为深色（适配浅色背景）
            decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        }

        otherUserId = intent.getLongExtra("otherUserId", 0L)
        otherUserName = intent.getStringExtra("otherUserName") ?: ""
        otherUserAvatar = intent.getStringExtra("otherUserAvatar") ?: "" // 从Intent获取头像
        val backendStatus = intent.getStringExtra("chatStatus") ?: "CONFIRMED"
        chatStatus = mapBackendStatusToUIStatus(backendStatus)
        isRejectInitiator = intent.getBooleanExtra("isRejectInitiator", false)
        isBlockInitiator = intent.getBooleanExtra("isBlockInitiator", false)

        // 获取初始视频分享消息（从分享好友功能进入）
        val initialVideoShareMessage = intent.getStringExtra("initialVideoShareMessage")
        val initialVideoShareMessageType = intent.getIntExtra("initialVideoShareMessageType", 1)

        // 注册聊天状态更新广播接收器
        chatStatusUpdateReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == "com.tiktok.CHAT_STATUS_UPDATE") {
                    val receivedOtherUserId = intent.getLongExtra("otherUserId", 0L)
                    val newStatus = intent.getStringExtra("newStatus") ?: ""
                    android.util.Log.d("ChatActivity", "Received chat status update broadcast: otherUserId=$receivedOtherUserId, newStatus=$newStatus, currentOtherUserId=$otherUserId")
                    if (receivedOtherUserId == otherUserId && newStatus.isNotEmpty() && newStatus != chatStatus) {
                        android.util.Log.d("ChatActivity", "Updating chat status from broadcast: $chatStatus -> $newStatus")
                        updateChatStatus(newStatus)
                    }
                }
            }
        }
        LocalBroadcastManager.getInstance(this).registerReceiver(
            chatStatusUpdateReceiver,
            IntentFilter("com.tiktok.CHAT_STATUS_UPDATE")
        )

        findViewById<ImageView>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<TextView>(R.id.tvChatTitle).text = otherUserName
        ivTopAvatar = findViewById(R.id.ivAvatar)

        // 更多按钮点击事件 - 打开好友设置页面
        findViewById<ImageView>(R.id.btnMore).setOnClickListener {
            val intent = Intent(this, ChatInfoActivity::class.java).apply {
                putExtra(ChatInfoActivity.EXTRA_OTHER_USER_ID, otherUserId)
                putExtra(ChatInfoActivity.EXTRA_OTHER_USER_NAME, otherUserName)
                putExtra(ChatInfoActivity.EXTRA_OTHER_USER_AVATAR, otherUserAvatar)
                putExtra(ChatInfoActivity.EXTRA_CHAT_STATUS, chatStatus)
                putExtra(ChatInfoActivity.EXTRA_IS_BLOCK_INITIATOR, isBlockInitiator)
            }
            startActivityForResult(intent, REQUEST_CODE_CHAT_INFO)
        }

        bannerContainer = findViewById(R.id.bannerContainer)
        bannerText = findViewById(R.id.bannerText)

        rvMessages = findViewById(R.id.rvMessages)
        // 使用 LinearLayoutManager，固定为顶部对齐，避免频繁切换导致的滚动问题
        linearLayoutManager = LinearLayoutManager(this).apply {
            stackFromEnd = false  // 始终使用顶部对齐，让用户可以自由滚动查看历史消息
        }
        rvMessages.layoutManager = linearLayoutManager

        // 获取当前用户的头像（从本地缓存）
        val currentUserId = getCurrentUserId() ?: 0L
        val avatarPrefs = getSharedPreferences("avatar_cache", Context.MODE_PRIVATE)
        val cachedAvatar = avatarPrefs.getString(currentUserId.toString(), "")

        // 始终从 API 获取当前用户的最新头像，确保显示正确的用户头像而非缓存中的商家头像
        lifecycleScope.launch {
            try {
                val userApi = ApiClient.createService(com.tiktok.android_app.network.UserApiService::class.java)
                // 使用完整用户信息API，获取用户头像
                val userResp = userApi.getUserById(currentUserId)
                if (userResp.isSuccessful && userResp.body()?.data != null) {
                    val userProfile = userResp.body()!!.data!!
                    val fetchedAvatar = userProfile.avatar ?: ""
                    android.util.Log.d("ChatActivity", "Fetched current user avatar from API: $fetchedAvatar")

                    // 如果 API 返回的头像与缓存不同，更新缓存和 userInfoMap
                    if (fetchedAvatar.isNotBlank() && fetchedAvatar != cachedAvatar) {
                        avatarPrefs.edit().putString(currentUserId.toString(), fetchedAvatar).apply()
                        android.util.Log.d("ChatActivity", "Updated avatar cache: cached=$cachedAvatar, new=$fetchedAvatar")
                    }

                    // 同步更新 userInfoMap 中的当前用户头像
                    if (fetchedAvatar.isNotBlank()) {
                        userInfoMap = userInfoMap + mapOf(currentUserId to UserInfo(
                            userId = currentUserId,
                            username = userProfile.username ?: "",
                            nickname = userProfile.nickname ?: "",
                            avatar = fetchedAvatar
                        ))
                    }

                    // 刷新所有消息以显示最新头像
                    runOnUiThread {
                        messageAdapter.notifyDataSetChanged()
                    }
                } else {
                    android.util.Log.w("ChatActivity", "Failed to fetch current user profile: ${userResp.code()}")
                }
            } catch (e: Exception) {
                android.util.Log.e("ChatActivity", "Failed to load current user avatar", e)
            }
        }

        messageAdapter = MessageAdapter(messages, currentUserId,
            avatarProvider = { userId ->
                when {
                    // 对于当前用户，始终返回 API 获取的最新头像（通过 userInfoMap）
                    userId == currentUserId -> {
                        userInfoMap[currentUserId]?.avatar ?: cachedAvatar
                    }
                    // 对于其他用户，从userInfoMap获取
                    else -> userInfoMap[userId]?.avatar ?: ""
                }
            },
            onAvatarClick = { userId ->
                // 点击头像跳转到用户主页
                navigateToUserProfile(userId)
            },
            senderNameProvider = { userId ->
                // 提供发送者名称
                when (userId) {
                    currentUserId -> "我"
                    else -> userInfoMap[userId]?.nickname ?: userInfoMap[userId]?.username ?: "好友"
                }
            },
            onVideoInfoRefresh = { videoId, callback ->
                // 通过API获取视频信息（视频原始状态）
                lifecycleScope.launch {
                    try {
                        val videoApi = ApiClient.createService(VideoApiService::class.java)
                        // 使用不带user_id的方法，获取视频的原始状态
                        android.util.Log.d("ChatActivity", "getVideoDetailSimple: videoId=$videoId, calling API...")
                        val response = videoApi.getVideoDetailSimple(videoId)
                        android.util.Log.d("ChatActivity", "getVideoDetailSimple response: isSuccessful=${response.isSuccessful}, code=${response.code()}")
                        if (response.isSuccessful && response.body()?.data != null) {
                            val video = response.body()!!.data!!
                            val info = MessageAdapter.VideoRefreshInfo(
                                likeCount = video.likeCount.toInt(),
                                status = video.status ?: 2
                            )
                            android.util.Log.d("ChatActivity", "Video $videoId original status=${video.status}, isPlayable=${info.isPlayable()}")
                            callback(info)
                        } else if (response.code() == 404) {
                            // 视频不存在或已被删除，标记为不可播放
                            android.util.Log.w("ChatActivity", "Video $videoId not found (404), marking as unavailable")
                            val info = MessageAdapter.VideoRefreshInfo(
                                likeCount = 0,
                                status = 4 // 视为已删除状态
                            )
                            callback(info)
                        } else {
                            android.util.Log.w("ChatActivity", "Video detail API failed for videoId: $videoId, code=${response.code()}")
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("ChatActivity", "Failed to refresh video info: ${e.message}", e)
                    }
                }
            }
        )
        rvMessages.adapter = messageAdapter

        etMessage = findViewById(R.id.etMessage)
        // 点击输入框时，如果emoji面板显示则收起
        etMessage.setOnClickListener {
            if (chatEmojiPickerContainer.visibility == View.VISIBLE) {
                hideChatEmojiPicker()
            }
        }
        btnSend = findViewById(R.id.btnSend)
        inputFloatingContainer = findViewById(R.id.inputFloatingContainer)
        actionButtons = findViewById(R.id.actionButtons)
        // 确保输入容器位于最上层，避免被其他视图覆盖
        inputFloatingContainer.bringToFront()

        // 初始化聊天确认相关视图
        val chatConfirmContainer = findViewById<View>(R.id.chatConfirmContainer)
        val btnConfirmChat = findViewById<View>(R.id.btnConfirmChat)
        val btnRejectChat = findViewById<View>(R.id.btnRejectChat)
        val btnBlockChat = findViewById<View>(R.id.btnBlockUser)

        // 按钮默认隐藏，稍后根据API响应决定是否显示
                chatConfirmContainer.visibility = View.GONE
                actionButtons.visibility = View.GONE
                inputFloatingContainer.visibility = View.VISIBLE

        // 初始化时不显示banner，等待API响应后再决定是否显示
        bannerContainer.visibility = View.GONE

        // 设置按钮点击事件
        btnConfirmChat.setOnClickListener { confirmChat() }
        btnRejectChat.setOnClickListener { rejectChat() }
        btnBlockChat.setOnClickListener { blockChat() }

        // 初始化WebSocket管理器
        initializeWebSocket()

        // 加载对方用户的头像到顶部
        loadTopAvatar()

        // 根据聊天状态决定是否显示初始提示
        updateInputState()

        // 输入框获取焦点时滚动到底部
        etMessage.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                if (!isKeyboardVisible) {
                    rvMessages.postDelayed({ scrollToBottom() }, 200)
                }
            }
        }

        // 设置窗口软键盘调整模式为 adjustResize（双保险：Manifest 中也会设置）
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        // 注册键盘高度监听器，动态调整列表底部内边距并把输入框抬到键盘上方
        registerKeyboardListener()

        // 文本变化监听：根据输入内容切换图标与按钮显示
        etMessage.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val hasText = !s.isNullOrBlank()
                toggleInputIcons(hasText)
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        btnSend.setOnClickListener {
            val content = etMessage.text.toString().trim()
            if (content.isEmpty()) return@setOnClickListener
            sendMessage(content)
        }

        // Emoji 选择器：与评论区相同的 emoji 列表与交互
        chatEmojiPickerContainer = findViewById(R.id.chatEmojiPickerContainer)
        chatEmojiRecyclerView = findViewById(R.id.chatEmojiRecyclerView)
        setupChatEmojiPicker()
        findViewById<ImageView>(R.id.ivEmoji).setOnClickListener { toggleChatEmojiPicker() }

        // 加载历史消息
        loadConversationHistory()

        // 如果有初始视频分享消息（从分享好友功能进入），显示视频分享卡片
        if (!initialVideoShareMessage.isNullOrBlank() && initialVideoShareMessageType == 3) {
            rvMessages.postDelayed({
                addVideoShareMessage(initialVideoShareMessage)
            }, 300) // 延迟一下确保消息列表已加载
        }

        // 确保页面加载完成后自动滚动到底部显示最新消息
        rvMessages.postDelayed({
            scrollToBottom()
        }, 100)
    }

    /**
     * 添加视频分享消息到聊天界面
     */
    private fun addVideoShareMessage(messageContent: String) {
        try {
            val currentUserId = getCurrentUserId() ?: return
            val nowStr = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").format(java.util.Date())
            val videoMessage = Message(
                id = 0L,
                senderId = currentUserId,
                receiverId = otherUserId,
                content = messageContent,
                messageType = 3, // 视频分享消息
                isRead = false,
                readAt = null,
                createdAt = nowStr,
                updatedAt = nowStr,
                clientMessageId = java.util.UUID.randomUUID().toString()
            )
            messageAdapter.addMessage(videoMessage)
            scrollToBottom()
            Log.d("ChatActivity", "Added video share message to chat")
        } catch (e: Exception) {
            Log.e("ChatActivity", "Error adding video share message", e)
        }
    }

    override fun onDestroy() {
        // 移除键盘全局布局监听器，避免内存泄漏
        try {
            keyboardLayoutListener?.let { listener ->
                val root = findViewById<View>(android.R.id.content)
                root.viewTreeObserver.removeOnGlobalLayoutListener(listener)
            }
        } catch (_: Exception) {}
        
        // 移除 WebSocket 监听器（重要：只移除当前 Activity 的监听器，不影响 MainActivity）
        try {
            val provider = com.tiktok.android_app.network.WebSocketProvider
            messageReceivedHandler?.let { provider.removeOnMessageReceivedListener(it) }
            typingStatusHandler?.let { provider.removeOnTypingStatusChangedListener(it) }
            readReceiptHandler?.let { provider.removeOnReadReceiptListener(it) }
            connectionStatusHandler?.let { provider.removeOnConnectionStatusChangedListener(it) }
            errorHandler?.let { provider.removeOnErrorListener(it) }
            chatStatusHandler?.let { provider.removeOnChatStatusUpdateListener(it) }
        } catch (_: Exception) {}
        
        // 移除任何延迟显示的 runnable
        try {
            showActionRunnable?.let { uiHandler.removeCallbacks(it) }
        } catch (_: Exception) {}

        // 注销广播接收器
        try {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(chatStatusUpdateReceiver)
        } catch (_: Exception) {}

        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        // mark all visible messages as read when entering the chat page
        markAllVisibleMessagesRead()
        // 刷新视频分享信息（点赞数、状态）
        startVideoInfoRefresh()
    }

    override fun onPause() {
        super.onPause()
        // 暂停视频信息刷新
        stopVideoInfoRefresh()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CODE_CHAT_INFO && resultCode == RESULT_OK) {
            val newChatStatus = data?.getStringExtra(ChatInfoActivity.RESULT_CHAT_STATUS)
            if (newChatStatus == "BLOCKED") {
                updateChatStatus("BLOCKED")
            }
        }
    }

    private var videoRefreshRunnable: Runnable? = null
    private val videoRefreshInterval = 30000L // 30秒刷新一次

    /**
     * 开始定时刷新视频分享信息
     */
    private fun startVideoInfoRefresh() {
        stopVideoInfoRefresh()
        videoRefreshRunnable = object : Runnable {
            override fun run() {
                messageAdapter?.refreshAllVideoShares()
                uiHandler.postDelayed(this, videoRefreshInterval)
            }
        }
        videoRefreshRunnable?.let { uiHandler.postDelayed(it, videoRefreshInterval) }
    }

    /**
     * 停止定时刷新
     */
    private fun stopVideoInfoRefresh() {
        videoRefreshRunnable?.let { uiHandler.removeCallbacks(it) }
        videoRefreshRunnable = null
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
                // send websocket read receipts per sender
                unreadIdsBySender.forEach { (senderId, ids) ->
                    try { com.tiktok.android_app.network.WebSocketProvider.sendReadReceipt(senderId, ids) } catch (_: Exception) {}
                }
            } catch (_: Exception) {}

            // call REST to mark as read and update UI
            markMessagesAsRead(allIds)
        }
    }

    /**
     * 将后端状态映射为前端UI状态
     */
    private fun mapBackendStatusToUIStatus(backendStatus: String): String {
        return when (backendStatus) {
            "PENDING" -> "WAITING" // 暂时映射为WAITING，后续可以根据用户角色改进
            "CONFIRMED" -> "CONFIRMED"
            "REJECTED" -> "REJECTED"
            "BLOCKED" -> "BLOCKED"
            "MUTUAL" -> "MUTUAL"
            else -> "CONFIRMED"
        }
    }

    /**
     * 注册键盘高度变化监听，通过计算可视区域高度来判断键盘高度，
     * 并动态设置 RecyclerView 的底部 padding 以及输入框的 Y 偏移。
     */
    private fun registerKeyboardListener() {
        val rootView = findViewById<View>(R.id.chatRoot)
        val inputContainer = inputFloatingContainer

        keyboardLayoutListener = ViewTreeObserver.OnGlobalLayoutListener {
            val r = Rect()
            rootView.getWindowVisibleDisplayFrame(r)
            val screenHeight = rootView.rootView.height
            val keypadHeight = screenHeight - r.bottom

            // 如果键盘高度超过屏幕高度的 15%，认为键盘已弹起
            if (keypadHeight > screenHeight * 0.15) {
                // 取消任何计划的显示操作
                showActionRunnable?.let { uiHandler.removeCallbacks(it) }
                // 键盘弹起时不需要调整RecyclerView的padding，保持固定的顶部对齐
                // 确保输入容器可见并在最上层
                inputContainer.visibility = View.VISIBLE
                inputContainer.bringToFront()
                // 隐藏底部三个操作按钮，避免与输入区冲突
                if (actionButtons.visibility != View.GONE) actionButtons.visibility = View.GONE
                // 标记键盘可见
                val wasKeyboardVisible = isKeyboardVisible
                isKeyboardVisible = true

                // 键盘弹起时，如果是用户主动显示的emoji面板则保持显示，否则隐藏
                if (chatEmojiPickerContainer.visibility == View.VISIBLE && !isEmojiPickerManuallyShown) {
                    chatEmojiPickerContainer.visibility = View.GONE
                    findViewById<ImageView>(R.id.ivEmoji).setImageResource(R.drawable.ic_emoji)
                } else if (chatEmojiPickerContainer.visibility == View.VISIBLE && isEmojiPickerManuallyShown) {
                    // 用户主动显示了emoji面板，保持显示
                }

                // 键盘弹起时，延迟滚动到底部，确保键盘完全弹起后再滚动
                if (!wasKeyboardVisible) {
                    rvMessages.postDelayed({
                        scrollToBottom()
                    }, 100) // 延迟100ms，确保键盘完全弹起
                }
            } else {
                // 键盘收起时，恢复输入容器的正常显示
                inputContainer.visibility = View.VISIBLE
                // 标记键盘不可见
                isKeyboardVisible = false
                // 键盘收起时不需要重新滚动到底部，让用户保持当前的滚动位置
                // 延迟显示底部三个操作按钮，确保输入区完全下降结束后再显示（避免闪烁）
                // 只有在PENDING状态（需要显示按钮）时才重新显示按钮
                showActionRunnable?.let { uiHandler.removeCallbacks(it) }
                showActionRunnable = Runnable {
                    try {
                        if (chatStatus == "PENDING" && actionButtons.visibility != View.VISIBLE) {
                            actionButtons.visibility = View.VISIBLE
                        }
                    } catch (_: Exception) {}
                }
                uiHandler.postDelayed(showActionRunnable!!, 200)
            }
        }

        rootView.viewTreeObserver.addOnGlobalLayoutListener(keyboardLayoutListener)
    }
    

    /**
     * 初始化WebSocket连接
     */
    private fun initializeWebSocket() {
        // 使用全局单例 WebSocketProvider，添加监听器而不是覆盖
        // 这样 MainActivity 和 ChatActivity 都可以收到消息
        val provider = com.tiktok.android_app.network.WebSocketProvider

        // 保存监听器引用，以便在 onDestroy 时移除
        messageReceivedHandler = { message ->
            runOnUiThread {
                handleIncomingMessage(message)
            }
        }

        typingStatusHandler = { senderId, isTyping ->
            runOnUiThread { handleTypingStatus(senderId, isTyping) }
        }

        readReceiptHandler = { readerId, messageIds ->
            runOnUiThread { handleReadReceipt(readerId, messageIds) }
        }

        connectionStatusHandler = { connected ->
            runOnUiThread { handleConnectionStatusChanged(connected) }
        }

        errorHandler = { error ->
            runOnUiThread { handleWebSocketError(error) }
        }

        chatStatusHandler = { otherUserId, newStatus, isOperator ->
            runOnUiThread {
                android.util.Log.d("ChatActivity", "Chat status update received: otherUserId=$otherUserId, newStatus=$newStatus, isOperator=$isOperator")
                handleChatStatusUpdate(otherUserId, newStatus, isOperator)
            }
        }

        // 添加监听器到列表（而不是覆盖）
        provider.addOnMessageReceivedListener(messageReceivedHandler!!)
        provider.addOnTypingStatusChangedListener(typingStatusHandler!!)
        provider.addOnReadReceiptListener(readReceiptHandler!!)
        provider.addOnConnectionStatusChangedListener(connectionStatusHandler!!)
        provider.addOnErrorListener(errorHandler!!)
        provider.addOnChatStatusUpdateListener(chatStatusHandler!!)

        // 建立连接
        getCurrentUserId()?.let { userId ->
            val token = getCurrentUserToken()
            android.util.Log.d("ChatActivity", "Connecting WebSocket with userId: $userId, token: ${token?.take(20)}...")
            provider.connect(userId, token)
        } ?: run {
            android.util.Log.e("ChatActivity", "Cannot connect WebSocket: userId is null")
        }
    }

    // WebSocket 监听器引用
    private var messageReceivedHandler: ((com.tiktok.android_app.model.Message) -> Unit)? = null
    private var typingStatusHandler: ((Long, Boolean) -> Unit)? = null
    private var readReceiptHandler: ((Long, List<Long>) -> Unit)? = null
    private var connectionStatusHandler: ((Boolean) -> Unit)? = null
    private var errorHandler: ((String) -> Unit)? = null
    private var chatStatusHandler: ((Long, String, Boolean) -> Unit)? = null

    /**
     * 处理接收到的消息
     */
    private fun handleIncomingMessage(message: Message) {
        val currentUserId = getCurrentUserId() ?: return

        android.util.Log.d("ChatActivity", "Received message: senderId=${message.senderId}, receiverId=${message.receiverId}, currentUserId=$currentUserId, otherUserId=$otherUserId")

        // 1) 他人发来的消息（接收方）
        if (message.senderId == otherUserId && message.receiverId == currentUserId) {
            android.util.Log.d("ChatActivity", "Adding received message to chat")
            messageAdapter.addMessage(message)
            scrollToBottom()

            // 确保对方头像已加载（带重试机制）
            ensureOtherUserAvatarLoaded()

            // 如果是非互关状态，收到对方消息后解除发送限制（顶部横幅常显，不隐藏）
            if (chatStatus != "MUTUAL") {
                etMessage.isEnabled = true
                btnSend.isEnabled = true
            }

            // 发送已读回执
            com.tiktok.android_app.network.WebSocketProvider.sendReadReceipt(message.senderId, listOf(message.id))
            return
        }

        // 2) 服务端回显给发送者（替换本地临时消息）
        if (message.senderId == currentUserId && message.receiverId == otherUserId) {
            val clientId = message.clientMessageId
            if (!clientId.isNullOrBlank()) {
                val idx = messages.indexOfFirst { it.clientMessageId == clientId }
                if (idx >= 0) {
                    // 替换临时消息并刷新对应位置
                    messages[idx] = message
                    // 确保头像已加载：若 userInfoMap 中缺少该 sender，则尝试从缓存或接口加载
                    if (!userInfoMap.containsKey(currentUserId)) {
                        // 先从本地 prefs 读取
                        val prefs = getSharedPreferences("avatar_cache", Context.MODE_PRIVATE)
                        val cached = prefs.getString(currentUserId.toString(), null)
                        if (!cached.isNullOrBlank()) {
                            userInfoMap = userInfoMap + mapOf(currentUserId to UserInfo(userId = currentUserId, username = "", nickname = "", avatar = cached))
                        } else {
                            // 异步请求最新头像并缓存
                            lifecycleScope.launch {
                                try {
                                    val userApi = ApiClient.createService(com.tiktok.android_app.network.UserApiService::class.java)
                                    val usrResp = userApi.getUserById(currentUserId)
                                    if (usrResp.isSuccessful && usrResp.body()?.data != null) {
                                        val profile = usrResp.body()!!.data!!
                                        val avatarValue = profile.avatar ?: ""
                                        if (!avatarValue.isBlank()) {
                                            prefs.edit().putString(currentUserId.toString(), avatarValue).apply()
                                        }
                                        // Only add mapping when we have a non-blank avatar (avoid overwriting with empty)
                                        userInfoMap = userInfoMap + mapOf(currentUserId to UserInfo(userId = currentUserId, username = profile.username, nickname = profile.nickname ?: "", avatar = if (avatarValue.isBlank()) null else avatarValue))
                                        // 刷新该位置的头像显示
                                        messageAdapter.notifyItemChanged(idx)
                                    }
                                } catch (_: Exception) {}
                            }
                        }
                    }
                    messageAdapter.notifyItemChanged(idx)
                    scrollToBottom()
                    return
                } else {
                    // 未找到匹配的临时消息
                }
            }
            // 未找到临时消息，直接追加（可能是其它设备发送的）
            messageAdapter.addMessage(message)
            scrollToBottom()
            return
        }
    }

    /**
     * 处理正在输入状态
     */
    private fun handleTypingStatus(senderId: Long, isTyping: Boolean) {
        if (senderId == otherUserId) {
            // 只在非CONFIRMED状态下显示正在输入提示
            if (chatStatus != "CONFIRMED") {
                bannerText.text = if (isTyping) "对方正在输入..." else "在对方确认聊天或回复消息时只能发送一条消息"
                bannerContainer.visibility = View.VISIBLE
            }
        }
    }

    /**
     * 处理已读回执
     */
    private fun handleReadReceipt(readerId: Long, messageIds: List<Long>) {
        if (readerId == otherUserId) {
            // 对方已读某些消息，更新UI显示
            messageIds.forEach { messageId ->
                // 这里可以更新消息的已读状态显示
                android.util.Log.d("ChatActivity", "Message $messageId read by $readerId")
            }
        }
    }

    /**
     * 处理连接状态变化
     */
    private fun handleConnectionStatusChanged(connected: Boolean) {
        if (connected) {
            android.util.Log.d("ChatActivity", "WebSocket connected successfully")
            // 不显示技术提示，根据聊天状态显示相应提示
            updateUIForChatStatus()
        } else {
            android.util.Log.w("ChatActivity", "WebSocket disconnected")
            // 不显示重连提示
            updateUIForChatStatus()
        }
    }

    /**
     * 处理WebSocket错误
     */
    private fun handleWebSocketError(error: String) {
        android.util.Log.e("ChatActivity", "WebSocket error: $error")
        // 不显示技术错误提示，只记录日志
        updateUIForChatStatus()
    }

    /**
     * 获取当前用户ID
     */
    private fun getCurrentUserId(): Long? {
        return try {
            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            val token = prefs.getString("user_token", "") ?: ""
            if (token.isNotEmpty()) JwtUtils.getUserIdFromToken(token) else null
        } catch (e: Exception) {
            android.util.Log.e("ChatActivity", "获取当前用户ID失败", e)
            null
        }
    }

    /**
     * 获取当前用户token
     */
    private fun getCurrentUserToken(): String? {
        return try {
            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            val token = prefs.getString("user_token", "") ?: ""
            if (token.isNotEmpty()) token else null
        } catch (e: Exception) {
            android.util.Log.e("ChatActivity", "获取当前用户token失败", e)
            null
        }
    }

    /**
     * 更新输入框和横幅显示状态
     */
    private fun updateInputState() {
        // 顶部提示横幅始终显示；输入控件根据状态启用/禁用
        bannerContainer.visibility = View.VISIBLE
        etMessage.isEnabled = true
        btnSend.isEnabled = true
    }

    /**
     * 发送消息
     */
    private fun sendMessage(content: String) {
        android.util.Log.d("ChatActivity", "sendMessage called with content: $content, current chatStatus: $chatStatus, isRejectInitiator: $isRejectInitiator")

        // 检查聊天状态，某些状态下不允许发送消息
        when (chatStatus) {
            "REJECTED" -> {
                if (!isRejectInitiator) {
                    // 只有被拒绝者才无法发送消息
                    showToast("对方已拒绝聊天，无法发送消息")
                    return
                }
                // 拒绝发起者可以发送消息来恢复聊天
            }
            "BLOCKED" -> {
                if (isBlockInitiator) {
                    showToast("对方已被您拉黑，无法发送消息")
                } else {
                    showToast("您已被拉黑，无法发送消息")
                }
                return
            }
        }

        if (!com.tiktok.android_app.network.WebSocketProvider.isConnected()) {
            android.util.Log.w("ChatActivity", "WebSocket not connected, cannot send message")
            return
        }

        // 生成客户端 localId 并把它放在发送与本地回显里，便于收到服务端广播时替换临时消息
        val clientMessageId = java.util.UUID.randomUUID().toString()

        // 通过WebSocket发送消息（传入 clientMessageId）
        com.tiktok.android_app.network.WebSocketProvider.sendMessage(otherUserId, content, 1, clientMessageId)

        // 本地回显一条临时消息，提升用户体验（id=0 表示临时）
        try {
            val currentUserId = getCurrentUserId() ?: 0L
            val nowStr = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").format(java.util.Date())
            val localMessage = Message(
                id = 0L,
                senderId = currentUserId,
                receiverId = otherUserId,
                content = content,
                messageType = 1,
                isRead = false,
                readAt = null,
                createdAt = nowStr,
                updatedAt = nowStr,
                clientMessageId = clientMessageId
            )
            messageAdapter.addMessage(localMessage)
            scrollToBottom()
        } catch (_: Exception) {}

        // 清空输入框
        etMessage.setText("")

        // 发送消息后，更新状态为等待对方确认
        if (chatStatus == "INITIAL") {
            // 从初始状态发送消息，进入等待确认状态
            chatStatus = "WAITING"
            updateUIForChatStatus()
        }
    }

    /**
     * 加载对话历史
     */
    private fun loadConversationHistory() {
        val currentUserId = getCurrentUserId() ?: return
        val chatApi = ApiClient.createService(ChatApiService::class.java)

        lifecycleScope.launch {
            try {
                val response = chatApi.getConversation(currentUserId, otherUserId, page = 0, size = 50)
                if (response.isSuccessful && response.body()?.data != null) {
                    val conversation = response.body()!!.data!!
                    // 当前后端接口返回的 MessagesResponse 不包含 userInfos，
                    // 先使用空映射以避免编译错误；如需头像信息可单独请求用户信息接口并填充该映射
                    // 先从本地缓存加载已知的 avatar URL（避免网络请求）
                    val prefs = getSharedPreferences("avatar_cache", Context.MODE_PRIVATE)
                    val cachedMap = mutableMapOf<Long, UserInfo>()

                    // 如果 Intent 传递了对方头像，优先使用（来自消息列表页面的缓存数据）
                    if (!otherUserAvatar.isNullOrBlank()) {
                        cachedMap[otherUserId] = UserInfo(
                            userId = otherUserId,
                            username = otherUserName,
                            nickname = otherUserName,
                            avatar = otherUserAvatar
                        )
                        // 同时缓存到本地，供后续使用
                        prefs.edit().putString(otherUserId.toString(), otherUserAvatar).apply()
                        android.util.Log.d("ChatActivity", "Using avatar from Intent for conversation: $otherUserAvatar")
                    }

                    conversation.messages.forEach { msg ->
                        val uid = if (msg.senderId == currentUserId) msg.receiverId else msg.senderId
                        val cached = prefs.getString(uid.toString(), null)
                        if (!cached.isNullOrBlank()) {
                            cachedMap[uid] = UserInfo(userId = uid, username = "", nickname = "", avatar = cached)
                        }
                    }
                    userInfoMap = cachedMap
                    messages.clear()
                    // 确保消息按时间升序排列（最老的在前面）
                    val sortedMessages = conversation.messages.sortedBy { it.createdAt }
                    messages.addAll(sortedMessages)
                    messageAdapter.notifyDataSetChanged()
                    // 每次进入聊天页面都自动滚动到底部，显示最新消息
                    rvMessages.post {
                        scrollToBottom()
                    }

                    // 标记来自对方的未读消息为已读
                    val unreadMessageIds = conversation.messages
                        .filter { !it.isRead && it.receiverId == currentUserId }
                        .map { it.id }
                    if (unreadMessageIds.isNotEmpty()) {
                        markMessagesAsRead(unreadMessageIds)
                    }

                    // 异步请求缺失的 userInfo 并更新缓存与 UI（只在头像真正变化时才刷新）
                    val userApi = ApiClient.createService(com.tiktok.android_app.network.UserApiService::class.java)
                    val missingUserIds = conversation.messages.map { it.senderId }.toSet().plus(conversation.messages.map { it.receiverId }.toSet()).filter { !userInfoMap.containsKey(it) && it != currentUserId }
                    missingUserIds.forEach { uid ->
                        lifecycleScope.launch {
                            try {
                                // 使用轻量级API接口获取头像路径
                                val avatarResp = userApi.getUserAvatar(uid)
                                if (avatarResp.isSuccessful && avatarResp.body()?.data != null) {
                                    val avatarUrl = avatarResp.body()!!.data!!["avatar"] ?: ""
                                    if (!avatarUrl.isNullOrBlank()) {
                                        // 只有当头像URL真正变化时才保存和刷新
                                        val existingAvatar = userInfoMap[uid]?.avatar
                                        if (existingAvatar != avatarUrl) {
                                            // 保存到本地缓存（非空才写入）
                                            prefs.edit().putString(uid.toString(), avatarUrl).apply()
                                            // 更新内存映射（只包含头像信息）
                                            userInfoMap = userInfoMap + mapOf(uid to UserInfo(userId = uid, username = "", nickname = "", avatar = avatarUrl))
                                            android.util.Log.d("ChatActivity", "Loaded avatar for user $uid: $avatarUrl")
                                            messageAdapter.notifyDataSetChanged()
                                        }
                                    } else {
                                        android.util.Log.d("ChatActivity", "No avatar returned for user $uid; skipping cache write")
                                    }
                                }
                            } catch (e: Exception) {
                                android.util.Log.w("ChatActivity", "Failed to fetch user info for $uid: ${e.message}")
                            }
                        }
                    }

                    android.util.Log.d("ChatActivity", "Loaded ${messages.size} historical messages")

                    // 立即检查并确保对方头像已加载（可能被拒绝方场景）
                    ensureOtherUserAvatarLoaded()

                    // 收集所有视频分享消息的videoId并批量查询状态
                    val videoIds = messages
                        .filter { it.messageType == 3 }  // MESSAGE_TYPE_VIDEO_SHARE = 3
                        .mapNotNull { msg ->
                            try {
                                val jsonContent = com.google.gson.Gson().fromJson(msg.content, com.google.gson.JsonObject::class.java)
                                jsonContent.get("videoId")?.asLong
                            } catch (e: Exception) {
                                null
                            }
                        }
                        .distinct()

                    if (videoIds.isNotEmpty()) {
                        android.util.Log.d("ChatActivity", "Batch loading video status for: $videoIds")
                        lifecycleScope.launch {
                            try {
                                val videoApi = ApiClient.createService(VideoApiService::class.java)
                                val request = VideoBatchRequest(videoIds)
                                val response = videoApi.getVideoBatchSimple(request)
                                if (response.isSuccessful && response.body()?.data != null) {
                                    val videoList = response.body()!!.data!!
                                    android.util.Log.d("ChatActivity", "Batch video status loaded: ${videoList.size} videos")
                                    // 更新到adapter
                                    videoList.forEach { video ->
                                        val info = MessageAdapter.VideoRefreshInfo(
                                            likeCount = video.likeCount.toInt(),
                                            status = video.status ?: 2
                                        )
                                        messageAdapter?.updateVideoRefreshInfo(video.videoId, info)
                                    }
                                } else {
                                    android.util.Log.w("ChatActivity", "Batch video status failed: ${response.code()}")
                                }
                            } catch (e: Exception) {
                                android.util.Log.e("ChatActivity", "Batch video status error: ${e.message}", e)
                            }
                        }
                    }

                    // 获取聊天状态并更新UI
                    loadChatStatusAndUpdateUI()
                } else {
                    android.util.Log.w("ChatActivity", "Failed to load conversation history: ${response.errorBody()?.string()}")
                }
            } catch (e: Exception) {
                android.util.Log.e("ChatActivity", "Error loading conversation history", e)
            }
        }
    }

    /**
     * 标记消息为已读
     */
    private fun markMessagesAsRead(messageIds: List<Long>) {
        val currentUserId = getCurrentUserId() ?: return
        val chatApi = ApiClient.createService(ChatApiService::class.java)
        val request = MarkMessagesAsReadRequest(userId = currentUserId, messageIds = messageIds)

        lifecycleScope.launch {
            try {
                val response = chatApi.markMessagesAsRead(request)
                if (response.isSuccessful && response.body()?.data != null) {
                    val updatedCount = response.body()!!.data!!["updatedCount"] as? Int ?: 0
                    android.util.Log.d("ChatActivity", "Marked $updatedCount messages as read")

                    // 立即更新本地消息列表的状态
                    var hasUpdates = false
                    messages.forEachIndexed { index, message ->
                        if (messageIds.contains(message.id) && !message.isRead && message.receiverId == currentUserId) {
                            // 创建新的Message对象，设置isRead为true
                            messages[index] = message.copy(isRead = true)
                            hasUpdates = true
                        }
                    }

                    // 如果有更新，刷新UI
                    if (hasUpdates) {
                        runOnUiThread {
                            messageAdapter.notifyDataSetChanged()
                        }
                    }

                    // 发送广播通知MainActivity刷新消息数据和底部导航栏红点
                    if (updatedCount > 0) {
                        val intent = Intent("com.tiktok.MESSAGES_READ_UPDATE")
                        intent.putExtra("userId", currentUserId)
                        intent.putExtra("otherUserId", otherUserId)
                        intent.putExtra("updatedCount", updatedCount)
                        intent.putExtra("messageIds", messageIds.toLongArray())
                        LocalBroadcastManager.getInstance(this@ChatActivity).sendBroadcast(intent)
                    }
                } else {
                    android.util.Log.w("ChatActivity", "Failed to mark messages as read: ${response.errorBody()?.string()}")
                }
            } catch (e: Exception) {
                android.util.Log.e("ChatActivity", "Error marking messages as read", e)
            }
        }
    }

    /**
     * 获取聊天状态并更新UI
     */
    private fun loadChatStatusAndUpdateUI() {
        val currentUserId = getCurrentUserId() ?: return
        val chatApi = ApiClient.createService(ChatApiService::class.java)

        lifecycleScope.launch {
            try {
                val response = chatApi.getChatStatusesBatch(currentUserId, listOf(otherUserId))
                if (response.isSuccessful && response.body()?.data != null) {
                    val statusData = response.body()!!.data!![otherUserId]
                    if (statusData != null) {
                        val status = statusData["status"] as? String ?: "CONFIRMED"
                        val showButtons = statusData["showButtons"] as? Boolean ?: false
                        val isMutualFollow = statusData["isMutualFollow"] as? Boolean ?: false

                        android.util.Log.d("ChatActivity", "Chat status: $status, showButtons: $showButtons, isMutualFollow: $isMutualFollow")

                        // 更新聊天状态
                        chatStatus = status

                        // 根据互关关系和聊天状态决定UI
                        if (isMutualFollow) {
                            // 互关关系：直接可以聊天，隐藏按钮，不显示提示
                            actionButtons.visibility = View.GONE
                            chatStatus = "CONFIRMED"
                        } else if (showButtons && status == "PENDING") {
                            // 当前用户是接收者，显示确认/拒绝/拉黑按钮
                            actionButtons.visibility = View.VISIBLE
                            chatStatus = status
                        } else {
                            // 单向关注的情况：显示提示但可以发送消息，隐藏按钮
                            actionButtons.visibility = View.GONE
                            chatStatus = status  // 使用后端返回的状态（应该是INITIAL）
                        }

                        // 更新UI状态
                        updateUIForChatStatus()
                    } else {
                        // 没有状态数据，说明还没聊天过
                        android.util.Log.d("ChatActivity", "No chat status data found, checking mutual follow")

                        // 这里可以添加检查互关关系的逻辑，如果没有API支持，我们假设不是互关
                        // 显示默认提示：可以发送消息
                        chatStatus = "CONFIRMED"  // 允许发送消息
                        actionButtons.visibility = View.GONE
                        updateUIForChatStatus()
                    }
                } else {
                    android.util.Log.w("ChatActivity", "Failed to load chat status: ${response.message()}")
                    // API调用失败时，默认允许发送消息
                    chatStatus = "CONFIRMED"
                    actionButtons.visibility = View.GONE
                    updateUIForChatStatus()
                }
            } catch (e: Exception) {
                android.util.Log.e("ChatActivity", "Error loading chat status", e)
                // 异常情况下，默认允许发送消息
                chatStatus = "CONFIRMED"
                actionButtons.visibility = View.GONE
                updateUIForChatStatus()
            }
        }
    }

    /**
     * 将消息列表滚动到底部（最新消息）
     */
    private fun scrollToBottom() {
        val count = messageAdapter.itemCount
        if (count > 0) {
            rvMessages.scrollToPosition(count - 1)
        }
    }

    /**
     * 根据输入框是否有文本，切换左侧图标、隐藏/展示语音与加号、显示发送按钮
     */
    private fun toggleInputIcons(hasText: Boolean) {
        try {
            val ivMore = findViewById<ImageView>(R.id.ivMore)

            if (hasText) {
                // 输入有内容时，仅显示发送按钮，隐藏更多按钮
                ivMore.visibility = View.GONE
                // 显示发送按钮
                btnSend.visibility = View.VISIBLE
            } else {
                // 没有输入内容时，显示更多按钮，隐藏发送按钮
                ivMore.visibility = View.VISIBLE
                // 隐藏发送按钮
                btnSend.visibility = View.GONE
            }
        } catch (_: Exception) {}
    }

    /**
     * 初始化聊天页 emoji 选择器（与评论区相同风格）
     */
    private fun setupChatEmojiPicker() {
        emojiPickerAdapter = EmojiPickerAdapter { emoji -> handleChatEmojiSelected(emoji) }
        chatEmojiRecyclerView.apply {
            layoutManager = GridLayoutManager(this@ChatActivity, 6)
            adapter = emojiPickerAdapter
            setHasFixedSize(true)
            ViewCompat.setNestedScrollingEnabled(this, true)
        }
        emojiPickerAdapter.submitList(chatEmojiPalette)
    }

    /**
     * 切换 emoji 选择器显示/隐藏
     */
    private fun toggleChatEmojiPicker() {
        if (chatEmojiPickerContainer.visibility == View.VISIBLE) {
            hideChatEmojiPicker()
        } else {
            showChatEmojiPicker()
        }
    }

    private fun showChatEmojiPicker() {
        // 设置用户主动显示emoji面板的标志
        isEmojiPickerManuallyShown = true
        // 不收起软键盘，保持键盘打开状态，同时显示 emoji 面板
        chatEmojiPickerContainer.visibility = View.VISIBLE
        // 切换图标为键盘图标
        findViewById<ImageView>(R.id.ivEmoji).setImageResource(R.drawable.ic_keyboard_new)
        // 延迟滚动消息列表到底部
        rvMessages.postDelayed({ scrollToBottom() }, 100)
    }

    private fun hideChatEmojiPicker() {
        // 清除用户主动显示emoji面板的标志
        isEmojiPickerManuallyShown = false
        // 隐藏 emoji 面板
        chatEmojiPickerContainer.visibility = View.GONE
        // 切换图标为表情图标
        findViewById<ImageView>(R.id.ivEmoji).setImageResource(R.drawable.ic_emoji)
        // 保持软键盘打开状态，不需要额外处理
    }

    private fun handleChatEmojiSelected(emoji: String) {
        appendEmojiToChatInput(emoji)
    }

    private fun appendEmojiToChatInput(emoji: String) {
        val text = etMessage.text ?: return
        val start = etMessage.selectionStart.coerceAtLeast(0)
        val end = etMessage.selectionEnd.coerceAtLeast(0)
        val min = kotlin.math.min(start, end)
        val max = kotlin.math.max(start, end)
        text.replace(min, max, emoji)
        val cursor = min + emoji.length
        etMessage.setSelection(cursor.coerceAtMost(text.length))
    }

    private fun showKeyboardForChat() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val wasShown = imm?.showSoftInput(etMessage, InputMethodManager.SHOW_IMPLICIT) ?: false
        if (!wasShown) {
            imm?.toggleSoftInput(InputMethodManager.SHOW_FORCED, InputMethodManager.HIDE_IMPLICIT_ONLY)
        }
    }

    private fun hideKeyboardForChat() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        window?.decorView?.windowToken?.let { token ->
            imm?.hideSoftInputFromWindow(token, 0)
        }
    }

    /**
     * 确认聊天
     */
    private fun confirmChat() {
        val currentUserId = getCurrentUserId()
        if (currentUserId == null) {
            showToast("用户未登录")
            return
        }

        lifecycleScope.launch {
            try {
                val apiService = ApiClient.createService(ChatApiService::class.java)
                val response = apiService.confirmChat(currentUserId, otherUserId)

                if (response.isSuccessful && response.body()?.code == 200) {
                    // showToast("聊天已确认") // 移除确认聊天的系统提示
                    // 更新聊天状态为已确认
                    updateChatStatus("CONFIRMED")
                    // 显示操作者视角的系统消息
                    showSystemStatusMessage("您已同意聊天")
                    // 注意：不再需要发送广播，WebSocket会自动广播状态更新
                } else {
                    showToast("确认聊天失败")
                }
            } catch (e: Exception) {
                showToast("确认聊天失败: ${e.message}")
            }
        }
    }

    /**
     * 拒绝聊天
     */
    private fun rejectChat() {
        val currentUserId = getCurrentUserId()
        if (currentUserId == null) {
            showToast("用户未登录")
            return
        }

        lifecycleScope.launch {
            try {
                val apiService = ApiClient.createService(ChatApiService::class.java)
                val response = apiService.rejectChat(currentUserId, otherUserId)

                if (response.isSuccessful && response.body()?.code == 200) {
                    // 更新聊天状态为已拒绝
                    updateChatStatus("REJECTED")

                    // 显示居中的"已拒绝"提示，使用专门的样式
                    try {
                        val toastView = layoutInflater.inflate(R.layout.toast_reject, null)
                        val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                        tv.text = "已拒绝"
                        val toast = Toast(this@ChatActivity)
                        toast.view = toastView
                        toast.duration = Toast.LENGTH_SHORT
                        toast.setGravity(Gravity.CENTER, 0, 0)
                        toast.show()
                    } catch (e: Exception) {
                        // 回退到普通 Toast
                        showToast("已拒绝")
                    }

                    // 注意：不再需要发送广播，WebSocket会自动广播状态更新
                } else {
                    showToast("拒绝聊天失败")
                }
            } catch (e: Exception) {
                showToast("拒绝聊天失败: ${e.message}")
            }
        }
    }

    /**
     * 拉黑用户
     */
    private fun blockChat() {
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
                    // 更新聊天状态为已拉黑
                    updateChatStatus("BLOCKED")

                    // 显示居中的"已拉黑"提示，使用专门的样式
                    try {
                        val toastView = layoutInflater.inflate(R.layout.toast_block, null)
                        val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
                        tv.text = "已拉黑"
                        val toast = Toast(this@ChatActivity)
                        toast.view = toastView
                        toast.duration = Toast.LENGTH_SHORT
                        toast.setGravity(Gravity.CENTER, 0, 0)
                        toast.show()
                    } catch (e: Exception) {
                        // 回退到普通 Toast
                        showToast("已拉黑")
                    }

                    // 注意：不再需要发送广播，WebSocket会自动广播状态更新
                } else {
                    showToast("拉黑用户失败")
                }
            } catch (e: Exception) {
                showToast("拉黑用户失败: ${e.message}")
            }
        }
    }

    /**
     * 更新聊天状态
     */
    fun updateChatStatus(newStatus: String) {
        if (chatStatus != newStatus) {
            chatStatus = newStatus
            updateUIForChatStatus()
            android.util.Log.d("ChatActivity", "Chat status updated to: $newStatus")
        }
    }

    /**
     * 根据聊天状态更新UI
     */
    private fun updateUIForChatStatus() {
        when (chatStatus) {
            "INITIAL" -> {
                // 初始状态（单向关注）：显示顶部提示，可以发送一条消息，不显示按钮
                bannerText.text = "在对方确认聊天或回复消息前只能发送一条消息"
                bannerContainer.visibility = View.VISIBLE
                inputFloatingContainer.visibility = View.VISIBLE
                actionButtons.visibility = View.GONE
                etMessage.isEnabled = true
                btnSend.isEnabled = true
                etMessage.setText("")
                etMessage.hint = "发送消息..."
            }
            "PENDING" -> {
                // 接收者视角：显示确认/拒绝/拉黑按钮
                bannerContainer.visibility = View.GONE
                inputFloatingContainer.visibility = View.GONE
                actionButtons.visibility = View.VISIBLE
                etMessage.isEnabled = false
                btnSend.isEnabled = false
                etMessage.setText("")
                etMessage.hint = ""
            }
            "WAITING" -> {
                // 发送者视角：等待对方确认，显示提示但不能发送
                bannerText.text = "等待对方确认聊天"
                bannerContainer.visibility = View.VISIBLE
                inputFloatingContainer.visibility = View.VISIBLE
                actionButtons.visibility = View.GONE
                etMessage.isEnabled = false
                btnSend.isEnabled = false
                etMessage.setText("等待对方回复")
                etMessage.hint = ""
            }
            "CONFIRMED" -> {
                // 已确认状态：正常聊天
                bannerContainer.visibility = View.GONE
                inputFloatingContainer.visibility = View.VISIBLE
                actionButtons.visibility = View.GONE
                etMessage.isEnabled = true
                btnSend.isEnabled = true
                etMessage.setText("")
                etMessage.hint = "发送消息..."
            }
            "REJECTED" -> {
                // 被拒绝状态：根据是否是发起者决定是否允许发送消息
                if (isRejectInitiator) {
                    // 当前用户是拒绝发起者
                    bannerText.text = "您已拒绝聊天，发送消息即可恢复"
                    etMessage.isEnabled = true
                    btnSend.isEnabled = true
                    etMessage.setText("")
                    etMessage.hint = "发送消息恢复聊天..."
                } else {
                    // 当前用户是被拒绝者
                    bannerText.text = "对方已拒绝您的聊天请求"
                    etMessage.isEnabled = false
                    btnSend.isEnabled = false
                    etMessage.setText("")
                    etMessage.hint = ""
                }
                bannerContainer.visibility = View.VISIBLE
                inputFloatingContainer.visibility = View.VISIBLE
                actionButtons.visibility = View.GONE
            }
            "BLOCKED" -> {
                // 被拉黑状态：根据是否是发起者显示不同文本
                if (isBlockInitiator) {
                    // 当前用户是拉黑发起者
                    bannerText.text = "已拉黑对方"
                } else {
                    // 当前用户是被拉黑者
                    bannerText.text = "您已被拉黑"
                }
                bannerContainer.visibility = View.VISIBLE
                inputFloatingContainer.visibility = View.VISIBLE
                actionButtons.visibility = View.GONE
                etMessage.isEnabled = false
                btnSend.isEnabled = false
                etMessage.setText("")
                etMessage.hint = ""
            }
            else -> {
                // 默认状态
                bannerContainer.visibility = View.GONE
                inputFloatingContainer.visibility = View.VISIBLE
                actionButtons.visibility = View.GONE
                etMessage.isEnabled = true
                btnSend.isEnabled = true
                etMessage.setText("")
                etMessage.hint = "发送消息..."
            }
        }
    }

    /**
     * 处理聊天状态更新通知
     */
    private fun handleChatStatusUpdate(receivedOtherUserId: Long, newStatus: String, isOperator: Boolean) {
        // 只处理与当前聊天相关的状态更新
        if (receivedOtherUserId == otherUserId) {
            android.util.Log.d("ChatActivity", "handleChatStatusUpdate: received status=$newStatus for user $receivedOtherUserId, current chatStatus=$chatStatus, isOperator=$isOperator")
            android.util.Log.d("ChatActivity", "Updating chat status from WebSocket: $chatStatus -> $newStatus, isOperator=$isOperator, current isRejectInitiator=$isRejectInitiator")

            // 显示系统消息（根据状态变化显示不同消息）
            if (!isOperator) {
                // 非操作者视角的消息
                val statusMessage = when (newStatus) {
                    "CONFIRMED" -> "对方已同意聊天"
                    "REJECTED" -> "对方已拒绝聊天"
                    "BLOCKED" -> if (isOperator) "对方已被您拉黑" else "您已被拉黑"
                    else -> ""
                }

                if (statusMessage.isNotEmpty()) {
                    showSystemStatusMessage(statusMessage)
                }
            } else if (newStatus == "CONFIRMED" && chatStatus == "REJECTED") {
                // 操作者恢复聊天的特殊情况
                showSystemStatusMessage("您已恢复聊天")
            }

            // 对于REJECTED状态，需要根据isOperator来更新isRejectInitiator
            if (newStatus == "REJECTED") {
                // 如果我是操作者（我拒绝了对方），isRejectInitiator应该是true
                // 如果我不是操作者（对方拒绝了我），isRejectInitiator应该是false
                isRejectInitiator = isOperator
                android.util.Log.d("ChatActivity", "Updated isRejectInitiator to $isRejectInitiator based on isOperator=$isOperator")
            } else if (newStatus == "BLOCKED") {
                // 对于BLOCKED状态，操作者就是拉黑发起者
                isBlockInitiator = isOperator
                android.util.Log.d("ChatActivity", "Updated isBlockInitiator to $isBlockInitiator based on isOperator=$isOperator")
            } else if (newStatus == "CONFIRMED") {
                // 当状态变为CONFIRMED时，重置isRejectInitiator和isBlockInitiator
                isRejectInitiator = false
                isBlockInitiator = false
            }

            updateChatStatus(newStatus)
        }
    }

    /**
     * 显示系统状态消息（在消息列表顶部）
     */
    private fun showSystemStatusMessage(statusMessage: String) {
        // 使用同步块保护消息列表的修改
        synchronized(messages) {
            // 移除现有的系统消息
            val removedCount = messages.removeAll { it.messageType == 99 }

            // 添加新的系统消息
            val systemMessage = Message(
                id = -1L, // 系统消息使用负数ID
                senderId = 0L, // 系统消息
                receiverId = getCurrentUserId() ?: 0L,
                content = statusMessage,
                messageType = 99, // 自定义系统消息类型
                isRead = true,
                readAt = null,
                createdAt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").format(java.util.Date()),
                updatedAt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").format(java.util.Date())
            )

            // 将系统消息插入到列表顶部
            messages.add(0, systemMessage)
        }
        // 使用notifyDataSetChanged()避免RecyclerView数据不一致
        messageAdapter.notifyDataSetChanged()
        scrollToBottom()
    }


    /**
     * 加载顶部对方用户头像
     */
    private fun loadTopAvatar() {
        if (otherUserId <= 0) return

        // 设置头像点击事件，跳转到用户主页
        ivTopAvatar.setOnClickListener {
            navigateToUserProfile(otherUserId)
        }

        // 优先使用从 Intent 传递的头像（来自消息列表页面的缓存数据）
        if (!otherUserAvatar.isNullOrBlank()) {
            ImageLoader.loadCircleImageOptimized(this, otherUserAvatar, ivTopAvatar)
            android.util.Log.d("ChatActivity", "Using avatar from Intent for top bar: $otherUserAvatar")
            
            // 同时保存到本地缓存
            val avatarPrefs = getSharedPreferences("avatar_cache", Context.MODE_PRIVATE)
            avatarPrefs.edit().putString(otherUserId.toString(), otherUserAvatar).apply()
            return
        }

        // 如果 Intent 没有传递头像，检查本地缓存
        val avatarPrefs = getSharedPreferences("avatar_cache", Context.MODE_PRIVATE)
        var cachedAvatar = avatarPrefs.getString(otherUserId.toString(), "")

        if (!cachedAvatar.isNullOrBlank()) {
            // 如果有缓存，直接设置头像
            ImageLoader.loadCircleImageOptimized(this, cachedAvatar, ivTopAvatar)
            android.util.Log.d("ChatActivity", "Loaded cached avatar for top bar: $cachedAvatar")
        } else {
            // 如果没有缓存，异步加载对方用户的头像
            lifecycleScope.launch {
                try {
                    val userApi = ApiClient.createService(com.tiktok.android_app.network.UserApiService::class.java)
                    val avatarResp = userApi.getUserAvatar(otherUserId)
                    if (avatarResp.isSuccessful && avatarResp.body()?.data != null) {
                        cachedAvatar = avatarResp.body()!!.data!!["avatar"] ?: ""
                        if (!cachedAvatar.isNullOrBlank()) {
                            // 保存到缓存
                            avatarPrefs.edit().putString(otherUserId.toString(), cachedAvatar).apply()
                            // 设置到顶部头像（在闭包中捕获变量值，避免Smart cast问题）
                            val avatarUrl = cachedAvatar!!
                            runOnUiThread {
                                ImageLoader.loadCircleImageOptimized(this@ChatActivity, avatarUrl, ivTopAvatar)
                            }
                            android.util.Log.d("ChatActivity", "Loaded and cached avatar for top bar: $avatarUrl")
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("ChatActivity", "Failed to load top avatar for user $otherUserId", e)
                }
            }
        }
    }

    /**
     * 确保对方头像已加载（带重试机制）
     * 用于被拒绝方恢复聊天后头像不显示的问题
     */
    private fun ensureOtherUserAvatarLoaded() {
        if (otherUserId <= 0) return

        android.util.Log.d("ChatActivity", "ensureOtherUserAvatarLoaded: checking avatar for user $otherUserId")

        // 检查 userInfoMap 中是否已有有效头像
        val currentAvatar = userInfoMap[otherUserId]?.avatar

        if (!currentAvatar.isNullOrBlank()) {
            android.util.Log.d("ChatActivity", "Avatar already loaded in userInfoMap: $currentAvatar, skipping UI refresh")
            // 头像已经存在，不需要刷新 UI，避免闪烁
            return
        }

        // 以下情况需要加载头像并刷新 UI

        // 检查 Intent 传递的头像
        if (!otherUserAvatar.isNullOrBlank()) {
            android.util.Log.d("ChatActivity", "Using avatar from Intent: $otherUserAvatar")
            userInfoMap = userInfoMap + mapOf(otherUserId to UserInfo(
                userId = otherUserId,
                username = otherUserName,
                nickname = otherUserName,
                avatar = otherUserAvatar
            ))
            // 保存到缓存
            val prefs = getSharedPreferences("avatar_cache", Context.MODE_PRIVATE)
            prefs.edit().putString(otherUserId.toString(), otherUserAvatar).apply()
            // 只有在这里才刷新 UI
            messageAdapter.notifyDataSetChanged()
            return
        }

        // 检查本地缓存
        val prefs = getSharedPreferences("avatar_cache", Context.MODE_PRIVATE)
        val cachedAvatar = prefs.getString(otherUserId.toString(), null)

        if (!cachedAvatar.isNullOrBlank()) {
            android.util.Log.d("ChatActivity", "Using avatar from cache: $cachedAvatar")
            userInfoMap = userInfoMap + mapOf(otherUserId to UserInfo(
                userId = otherUserId,
                username = otherUserName,
                nickname = otherUserName,
                avatar = cachedAvatar
            ))
            // 只有在这里才刷新 UI
            messageAdapter.notifyDataSetChanged()
            return
        }

        // 缓存也没有，从网络加载并设置重试机制
        android.util.Log.d("ChatActivity", "No avatar found, loading from network with retry...")
        loadAvatarWithRetry(otherUserId, maxRetries = 5, retryDelayMs = 2000)
    }

    /**
     * 带重试机制的头像加载
     */
    private fun loadAvatarWithRetry(userId: Long, maxRetries: Int, retryDelayMs: Long) {
        if (userId <= 0) return

        val prefs = getSharedPreferences("avatar_cache", Context.MODE_PRIVATE)

        // 检查是否已经有头像，避免重复加载
        if (userInfoMap[userId]?.avatar?.isNotBlank() == true) {
            android.util.Log.d("ChatActivity", "Avatar already exists in userInfoMap, skipping retry load")
            return
        }

        fun attemptLoad(attempt: Int) {
            if (attempt > maxRetries) {
                android.util.Log.w("ChatActivity", "Max retries reached for avatar loading, userId: $userId")
                return
            }

            lifecycleScope.launch {
                try {
                    val userApi = ApiClient.createService(com.tiktok.android_app.network.UserApiService::class.java)
                    val avatarResp = userApi.getUserAvatar(userId)

                    if (avatarResp.isSuccessful && avatarResp.body()?.data != null) {
                        val avatarUrl = avatarResp.body()!!.data!!["avatar"] ?: ""
                        if (!avatarUrl.isNullOrBlank()) {
                            // 检查头像是否已经存在，避免重复刷新
                            val existingAvatar = userInfoMap[userId]?.avatar
                            if (existingAvatar == avatarUrl) {
                                android.util.Log.d("ChatActivity", "Avatar unchanged for user $userId: $avatarUrl")
                                return@launch
                            }

                            // 保存到缓存
                            prefs.edit().putString(userId.toString(), avatarUrl).apply()
                            // 更新 userInfoMap
                            val displayName = if (userId == otherUserId) otherUserName else ""
                            userInfoMap = userInfoMap + mapOf(userId to UserInfo(
                                userId = userId,
                                username = displayName,
                                nickname = displayName,
                                avatar = avatarUrl
                            ))
                            // 刷新 UI（只在头像真正变化时）
                            runOnUiThread {
                                messageAdapter.notifyDataSetChanged()
                            }
                            android.util.Log.d("ChatActivity", "Loaded avatar for user $userId: $avatarUrl (attempt $attempt)")
                            return@launch
                        }
                    }

                    // 加载失败，安排重试
                    android.util.Log.d("ChatActivity", "Avatar load failed, scheduling retry $attempt/$maxRetries for user $userId")
                    Handler(Looper.getMainLooper()).postDelayed({
                        attemptLoad(attempt + 1)
                    }, retryDelayMs)

                } catch (e: Exception) {
                    android.util.Log.e("ChatActivity", "Error loading avatar for user $userId (attempt $attempt)", e)
                    // 发生异常，安排重试
                    Handler(Looper.getMainLooper()).postDelayed({
                        attemptLoad(attempt + 1)
                    }, retryDelayMs)
                }
            }
        }

        // 开始第一次加载尝试
        attemptLoad(1)
    }

    /**
     * 跳转到用户主页
     */
    private fun navigateToUserProfile(userId: Long) {
        // 如果点击的是当前用户，不跳转
        val currentUserId = getCurrentUserId()
        if (userId == currentUserId) return

        lifecycleScope.launch {
            try {
                val userApi = ApiClient.createService(com.tiktok.android_app.network.UserApiService::class.java)
                val response = userApi.getUserById(userId)
                if (response.isSuccessful && response.body()?.data != null) {
                    val userProfile = response.body()!!.data!!
                    val intent = Intent(this@ChatActivity, UserProfileActivity::class.java).apply {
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
                        putExtra("gender", userProfile.gender ?: "")
                    }
                    startActivity(intent)
                } else {
                    showToast("获取用户信息失败")
                }
            } catch (e: Exception) {
                android.util.Log.e("ChatActivity", "Failed to navigate to user profile", e)
                showToast("跳转失败")
            }
        }
    }

    /**
     * 显示Toast消息
     */
    private fun showToast(message: String) {
        UnifiedToast.showCenter(this, message, ColorTheme.DARK_TRANSPARENT)
    }
}

