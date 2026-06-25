package com.tiktok.android_app.network

import android.util.Log
import com.fasterxml.jackson.databind.ObjectMapper
import com.tiktok.android_app.model.Message
import okhttp3.*
import okio.ByteString
import java.util.concurrent.TimeUnit

/**
 * WebSocket客户端管理器
 * 处理与聊天服务的WebSocket连接
 */
class WebSocketClientManager(
    private val baseUrl: String = "ws://YOUR_SERVER_IP:8086/ws/chat", // 连接远程服务器
    private val objectMapper: ObjectMapper = ObjectMapper()
) {

    private val TAG = "WebSocketClientManager"
    private var webSocket: WebSocket? = null
    private val client = OkHttpClient.Builder()
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .connectTimeout(30, TimeUnit.SECONDS)
        .build()

    private val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")

    /**
     * 格式化时间戳为ISO格式
     */
    private fun formatTimestamp(): String {
        return dateFormat.format(java.util.Date())
    }

    // 消息监听器
    var onMessageReceived: ((Message) -> Unit)? = null
    var onTypingStatusChanged: ((Long, Boolean) -> Unit)? = null
    var onReadReceipt: ((Long, List<Long>) -> Unit)? = null
    var onConnectionStatusChanged: ((Boolean) -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    // 消息页面相关监听器
    var onUserRelationChanged: ((Long, String) -> Unit)? = null // (affectedUserId, relationType)
    var onNewChatAvailable: ((Long, String) -> Unit)? = null // (senderId, messageContent)
    var onChatRequestReceived: ((Long) -> Unit)? = null // (requesterId)
    var onMessagePageUpdate: ((String) -> Unit)? = null // (updateType)
    var onChatStatusUpdate: ((Long, String, Boolean) -> Unit)? = null // (otherUserId, newStatus, isOperator)

    private var currentUserId: Long? = null
    private var isConnected = false
    // 已处理的消息键（id+sender+receiver）和 clientMessageId（用于去重，避免不同表自增ID冲突）
    private val seenMessageKeys = mutableSetOf<String>()
    private val seenClientMessageIds = mutableSetOf<String>()

    /**
     * 将某个 clientMessageId 标记为已见（用于本地回显后避免服务端重复广播导致重复显示）
     */
    @Synchronized
    fun markClientMessageSeen(clientMessageId: String) {
        if (clientMessageId.isNotBlank()) seenClientMessageIds.add(clientMessageId)
    }

    /**
     * 连接WebSocket
     */
    fun connect(userId: Long, token: String? = null) {
        if (isConnected) {
            Log.w(TAG, "WebSocket already connected")
            return
        }

        currentUserId = userId
        val urlBuilder = StringBuilder("$baseUrl?userId=$userId")
        if (!token.isNullOrEmpty()) {
            urlBuilder.append("&token=$token")
        }
        val requestUrl = urlBuilder.toString()

        val request = Request.Builder()
            .url(requestUrl)
            .build()

        webSocket = client.newWebSocket(request, createWebSocketListener())
        Log.d(TAG, "Connecting to WebSocket: $requestUrl")
    }

    /**
     * 断开WebSocket连接
     */
    fun disconnect() {
        webSocket?.close(1000, "Client disconnect")
        webSocket = null
        isConnected = false
        onConnectionStatusChanged?.invoke(false)
        Log.d(TAG, "WebSocket disconnected")
    }

    /**
     * 发送聊天消息
     */
    fun sendMessage(receiverId: Long, content: String, messageType: Int = 1, clientMessageId: String? = null, isMerchant: Boolean = false, senderIsMerchant: Boolean? = null) {
        val currentUserId = currentUserId ?: return
        val usedClientMessageId = clientMessageId ?: java.util.UUID.randomUUID().toString()

        val chatMessage = mapOf(
            "type" to "chat",
            "messageId" to 0, // 服务端会生成ID
            "senderId" to currentUserId,
            "receiverId" to receiverId,
            "content" to content,
            "messageType" to messageType,
            "clientMessageId" to usedClientMessageId,
            "isMerchant" to isMerchant,
            // 可选字段：明确通知服务端发送者是否是商家
            "senderIsMerchant" to senderIsMerchant,
            "timestamp" to formatTimestamp()
        )

        sendMessage(chatMessage)
    }

    /**
     * 发送正在输入状态
     */
    fun sendTypingStatus(receiverId: Long, isTyping: Boolean) {
        val currentUserId = currentUserId ?: return

        val typingMessage = mapOf(
            "type" to "typing",
            "senderId" to currentUserId,
            "receiverId" to receiverId,
            "isTyping" to isTyping,
            "timestamp" to formatTimestamp()
        )

        sendMessage(typingMessage)
    }

    /**
     * 发送已读回执
     */
    fun sendReadReceipt(senderId: Long, messageIds: List<Long>) {
        val currentUserId = currentUserId ?: return

        val readMessage = mapOf(
            "type" to "read",
            "readerId" to currentUserId,
            "senderId" to senderId,
            "messageIds" to messageIds,
            "timestamp" to formatTimestamp()
        )

        sendMessage(readMessage)
    }

    /**
     * 发送心跳
     */
    fun sendHeartbeat() {
        val currentUserId = currentUserId ?: return

        val heartbeatMessage = mapOf(
            "type" to "heartbeat",
            "userId" to currentUserId,
            "timestamp" to formatTimestamp()
        )

        sendMessage(heartbeatMessage)
    }

    /**
     * 发送消息到WebSocket
     */
    private fun sendMessage(message: Map<String, Any?>) {
        if (!isConnected) {
            Log.w(TAG, "WebSocket not connected, cannot send message")
            return
        }

        try {
            val jsonMessage = objectMapper.writeValueAsString(message)
            webSocket?.send(jsonMessage)
            Log.d(TAG, "Sent WebSocket message: $jsonMessage")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send WebSocket message", e)
            onError?.invoke("Failed to send message: ${e.message}")
        }
    }

    /**
     * 创建WebSocket监听器
     */
    private fun createWebSocketListener() = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            isConnected = true
            onConnectionStatusChanged?.invoke(true)
            Log.d(TAG, "WebSocket opened")

            // 开始心跳
            startHeartbeat()
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            try {
                Log.d(TAG, "=== RECEIVED WEBSOCKET MESSAGE ===")
                Log.d(TAG, "Raw message: $text")
                Log.d(TAG, "Current user ID: $currentUserId")
                handleMessage(text)
                Log.d(TAG, "=== END RECEIVED WEBSOCKET MESSAGE ===")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to handle WebSocket message", e)
                onError?.invoke("Failed to handle message: ${e.message}")
            }
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            Log.d(TAG, "Received binary message (not supported)")
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            Log.d(TAG, "WebSocket closing: $code, $reason")
            isConnected = false
            onConnectionStatusChanged?.invoke(false)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            Log.d(TAG, "WebSocket closed: $code, $reason")
            isConnected = false
            onConnectionStatusChanged?.invoke(false)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            Log.e(TAG, "WebSocket failure", t)
            isConnected = false
            onConnectionStatusChanged?.invoke(false)
            onError?.invoke("WebSocket connection failed: ${t.message}")
        }
    }

    /**
     * 处理接收到的消息
     */
    private fun handleMessage(text: String) {
        try {
            val message = objectMapper.readTree(text)
            val type = message["type"]?.asText() ?: return
            val data = message["data"]

            when (type) {
                "success" -> {
                    Log.d(TAG, "Received success response")
                }
                "error" -> {
                    val errorMessage = data?.get("errorMessage")?.asText() ?: "Unknown error"
                    Log.w(TAG, "Received error: $errorMessage")
                    onError?.invoke(errorMessage)
                }
                "chat", "message" -> {
                    // 收到聊天消息（兼容 "chat" 和 "message" 两种类型）
                    val chatMessage = objectMapper.treeToValue(data, com.tiktok.android_app.model.Message::class.java)
                    // 去重：优先根据 server id（结合 sender/receiver 组成键以避免不同表自增ID冲突）；若没有则使用 clientMessageId
                    val msgId = chatMessage.id
                    val clientId = chatMessage.clientMessageId
                    val senderId = chatMessage.senderId
                    val receiverId = chatMessage.receiverId
                    val messageKey = "${msgId}_${senderId}_${receiverId}"
                    var alreadySeen = false
                    synchronized(this) {
                        if (msgId > 0 && seenMessageKeys.contains(messageKey)) {
                            alreadySeen = true
                        } else if (!clientId.isNullOrBlank() && seenClientMessageIds.contains(clientId)) {
                            alreadySeen = true
                        } else {
                            if (msgId > 0) seenMessageKeys.add(messageKey)
                            if (!clientId.isNullOrBlank()) seenClientMessageIds.add(clientId)
                        }
                    }
                    if (!alreadySeen) {
                        onMessageReceived?.invoke(chatMessage)
                        // notify other parts of the app via local broadcast so UI outside chat pages can react (e.g., update nav badge)
                        try {
                            val appCtx = com.tiktok.android_app.TikTokApplication.instance
                            if (appCtx != null) {
                                val intent = android.content.Intent("com.tiktok.NEW_MESSAGE_ARRIVED")
                                intent.putExtra("senderId", chatMessage.senderId)
                                intent.putExtra("receiverId", chatMessage.receiverId)
                                intent.putExtra("merchantUserId", chatMessage.merchantUserId)
                                androidx.localbroadcastmanager.content.LocalBroadcastManager.getInstance(appCtx).sendBroadcast(intent)
                            }
                        } catch (_: Exception) {}
                    } else {
                        Log.d(TAG, "Duplicate chat message ignored: id=$msgId clientId=$clientId")
                    }
                }
                "typing" -> {
                    // 收到正在输入状态
                    val senderId = data?.get("senderId")?.asLong() ?: return
                    val isTyping = data.get("isTyping")?.asBoolean() ?: return
                    onTypingStatusChanged?.invoke(senderId, isTyping)
                }
                "read" -> {
                    // 收到已读回执
                    val readerId = data?.get("readerId")?.asLong() ?: return
                    val messageIds = data.get("messageIds")?.map { it.asLong() } ?: emptyList()
                    onReadReceipt?.invoke(readerId, messageIds)
                }
                "heartbeat" -> {
                    Log.d(TAG, "Received heartbeat response")
                }
                "online_status" -> {
                    // 处理在线状态变化
                    Log.d(TAG, "Received online status update")
                }
                "user_relation_changed" -> {
                    // 处理用户关系变化通知
                    val targetUserId = data?.get("targetUserId")?.asLong() ?: return
                    val relationType = data.get("relationType")?.asText() ?: return
                    Log.d(TAG, "Received user relation change: user $targetUserId, type: $relationType")
                    onUserRelationChanged?.invoke(targetUserId, relationType)
                }
                "new_chat_available" -> {
                    // 处理新聊天可用通知
                    val senderId = data?.get("senderId")?.asLong() ?: return
                    val messageContent = data.get("messageContent")?.asText() ?: ""
                    Log.d(TAG, "Received new chat available from user: $senderId")
                    onNewChatAvailable?.invoke(senderId, messageContent)
                }
                "chat_request_received" -> {
                    // 处理聊天请求通知
                    val requesterId = data?.get("requesterId")?.asLong() ?: return
                    Log.d(TAG, "Received chat request from user: $requesterId")
                    onChatRequestReceived?.invoke(requesterId)
                }
                "message_page_update" -> {
                    // 处理消息页面更新通知
                    val updateType = data?.get("updateType")?.asText() ?: "general"
                    Log.d(TAG, "=== RECEIVED MESSAGE PAGE UPDATE ===")
                    Log.d(TAG, "Received message page update notification: $updateType")
                    Log.d(TAG, "Full message data: $data")
                    Log.d(TAG, "=== END RECEIVED MESSAGE PAGE UPDATE ===")
                    // invoke callback with updateType
                    onMessagePageUpdate?.invoke(updateType)
                    // Also broadcast payload locally so activities/fragments can update badges immediately without an extra HTTP fetch
                    try {
                        val appCtx = com.tiktok.android_app.TikTokApplication.instance
                        if (appCtx != null) {
                            val intent = android.content.Intent("com.tiktok.MESSAGE_PAGE_UPDATE")
                            // copy relevant fields if present
                            try { intent.putExtra("updateType", data.get("updateType")?.asText() ?: "") } catch (_: Exception) {}
                            try { intent.putExtra("merchantUserId", data.get("merchantUserId")?.asLong() ?: 0L) } catch (_: Exception) {}
                            try { intent.putExtra("userId", data.get("userId")?.asLong() ?: 0L) } catch (_: Exception) {}
                            try { intent.putExtra("unreadCountMerchant", data.get("unreadCountMerchant")?.asInt() ?: 0) } catch (_: Exception) {}
                            try { intent.putExtra("unreadCountUser", data.get("unreadCountUser")?.asInt() ?: 0) } catch (_: Exception) {}
                            androidx.localbroadcastmanager.content.LocalBroadcastManager.getInstance(appCtx).sendBroadcast(intent)
                        }
                    } catch (_: Exception) {}
                }
                "chat_status_update" -> {
                    // 处理聊天状态更新通知
                    val otherUserId = data?.get("otherUserId")?.asLong() ?: return
                    val newStatus = data.get("newStatus")?.asText() ?: return
                    val isOperator = data.get("isOperator")?.asBoolean() ?: false
                    Log.d(TAG, "=== RECEIVED CHAT STATUS UPDATE ===")
                    Log.d(TAG, "Chat status update: otherUserId=$otherUserId, newStatus=$newStatus, isOperator=$isOperator")
                    Log.d(TAG, "Full message data: $data")
                    Log.d(TAG, "=== END RECEIVED CHAT STATUS UPDATE ===")
                    onChatStatusUpdate?.invoke(otherUserId, newStatus, isOperator)
                }
                else -> {
                    Log.w(TAG, "Unknown message type: $type")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse WebSocket message", e)
        }
    }

    /**
     * 开始心跳
     */
    private fun startHeartbeat() {
        Thread {
            while (isConnected) {
                try {
                    sendHeartbeat()
                    Thread.sleep(30000) // 30秒心跳
                } catch (e: InterruptedException) {
                    break
                }
            }
        }.start()
    }

    /**
     * 检查连接状态
     */
    fun isConnected(): Boolean = isConnected
}