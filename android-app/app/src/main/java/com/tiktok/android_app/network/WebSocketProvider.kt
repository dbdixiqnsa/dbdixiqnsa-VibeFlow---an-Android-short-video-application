package com.tiktok.android_app.network

import android.util.Log

/**
 * 全局单例 WebSocket 提供者，保证应用内仅维护一个 WebSocketClientManager 实例和一条连接
 * 支持多个监听器，方便 MainActivity 和 ChatActivity 同时监听消息
 */
object WebSocketProvider {
    private val TAG = "WebSocketProvider"
    private val manager = WebSocketClientManager()
    @Volatile
    private var connectedUserId: Long? = null

    // 存储多个消息接收监听器
    private val messageReceivers = mutableListOf<(com.tiktok.android_app.model.Message) -> Unit>()
    private val connectionStatusReceivers = mutableListOf<(Boolean) -> Unit>()
    private val errorReceivers = mutableListOf<(String) -> Unit>()
    private val messagePageUpdateReceivers = mutableListOf<(String) -> Unit>()
    private val chatStatusUpdateReceivers = mutableListOf<(Long, String, Boolean) -> Unit>()
    private val typingStatusReceivers = mutableListOf<(Long, Boolean) -> Unit>()
    private val readReceiptReceivers = mutableListOf<(Long, List<Long>) -> Unit>()
    private val userRelationReceivers = mutableListOf<(Long, String) -> Unit>()
    private val newChatReceivers = mutableListOf<(Long, String) -> Unit>()
    private val chatRequestReceivers = mutableListOf<(Long) -> Unit>()
    
    // 用于在 WebSocketClientManager 初始化时设置委托
    private var initialized = false

    // 添加消息接收监听器
    fun addOnMessageReceivedListener(handler: (com.tiktok.android_app.model.Message) -> Unit) {
        synchronized(messageReceivers) {
            messageReceivers.add(handler)
        }
        // 如果是第一个监听器，设置到 manager
        synchronized(messageReceivers) {
            if (messageReceivers.size == 1) {
                manager.onMessageReceived = { message ->
                    synchronized(messageReceivers) {
                        messageReceivers.toList() // 创建副本避免并发问题
                    }.forEach { it.invoke(message) }
                }
            }
        }
    }

    // 移除消息接收监听器
    fun removeOnMessageReceivedListener(handler: (com.tiktok.android_app.model.Message) -> Unit) {
        synchronized(messageReceivers) {
            messageReceivers.remove(handler)
            if (messageReceivers.isEmpty()) {
                manager.onMessageReceived = null
            } else if (messageReceivers.size == 1) {
                // 重新设置委托
                val firstHandler = messageReceivers[0]
                manager.onMessageReceived = { message ->
                    synchronized(messageReceivers) {
                        messageReceivers.toList()
                    }.forEach { it.invoke(message) }
                }
            }
        }
    }

    // 添加连接状态监听器
    fun addOnConnectionStatusChangedListener(handler: (Boolean) -> Unit) {
        synchronized(connectionStatusReceivers) {
            connectionStatusReceivers.add(handler)
            if (connectionStatusReceivers.size == 1) {
                manager.onConnectionStatusChanged = { connected ->
                    synchronized(connectionStatusReceivers) {
                        connectionStatusReceivers.toList()
                    }.forEach { it.invoke(connected) }
                }
            }
        }
    }

    // 移除连接状态监听器
    fun removeOnConnectionStatusChangedListener(handler: (Boolean) -> Unit) {
        synchronized(connectionStatusReceivers) {
            connectionStatusReceivers.remove(handler)
            if (connectionStatusReceivers.isEmpty()) {
                manager.onConnectionStatusChanged = null
            }
        }
    }

    // 添加错误监听器
    fun addOnErrorListener(handler: (String) -> Unit) {
        synchronized(errorReceivers) {
            errorReceivers.add(handler)
            if (errorReceivers.size == 1) {
                manager.onError = { error ->
                    synchronized(errorReceivers) {
                        errorReceivers.toList()
                    }.forEach { it.invoke(error) }
                }
            }
        }
    }

    // 移除错误监听器
    fun removeOnErrorListener(handler: (String) -> Unit) {
        synchronized(errorReceivers) {
            errorReceivers.remove(handler)
            if (errorReceivers.isEmpty()) {
                manager.onError = null
            }
        }
    }

    // 添加消息页面更新监听器
    fun addOnMessagePageUpdateListener(handler: (String) -> Unit) {
        synchronized(messagePageUpdateReceivers) {
            messagePageUpdateReceivers.add(handler)
            if (messagePageUpdateReceivers.size == 1) {
                manager.onMessagePageUpdate = { updateType ->
                    synchronized(messagePageUpdateReceivers) {
                        messagePageUpdateReceivers.toList()
                    }.forEach { it.invoke(updateType) }
                }
            }
        }
    }

    // 移除消息页面更新监听器
    fun removeOnMessagePageUpdateListener(handler: (String) -> Unit) {
        synchronized(messagePageUpdateReceivers) {
            messagePageUpdateReceivers.remove(handler)
            if (messagePageUpdateReceivers.isEmpty()) {
                manager.onMessagePageUpdate = null
            }
        }
    }

    // 添加聊天状态更新监听器
    fun addOnChatStatusUpdateListener(handler: (Long, String, Boolean) -> Unit) {
        synchronized(chatStatusUpdateReceivers) {
            chatStatusUpdateReceivers.add(handler)
            if (chatStatusUpdateReceivers.size == 1) {
                manager.onChatStatusUpdate = { otherUserId, newStatus, isOperator ->
                    synchronized(chatStatusUpdateReceivers) {
                        chatStatusUpdateReceivers.toList()
                    }.forEach { it.invoke(otherUserId, newStatus, isOperator) }
                }
            }
        }
    }

    // 移除聊天状态更新监听器
    fun removeOnChatStatusUpdateListener(handler: (Long, String, Boolean) -> Unit) {
        synchronized(chatStatusUpdateReceivers) {
            chatStatusUpdateReceivers.remove(handler)
            if (chatStatusUpdateReceivers.isEmpty()) {
                manager.onChatStatusUpdate = null
            }
        }
    }

    // 添加正在输入状态监听器
    fun addOnTypingStatusChangedListener(handler: (Long, Boolean) -> Unit) {
        synchronized(typingStatusReceivers) {
            typingStatusReceivers.add(handler)
            if (typingStatusReceivers.size == 1) {
                manager.onTypingStatusChanged = { senderId, isTyping ->
                    synchronized(typingStatusReceivers) {
                        typingStatusReceivers.toList()
                    }.forEach { it.invoke(senderId, isTyping) }
                }
            }
        }
    }

    // 移除正在输入状态监听器
    fun removeOnTypingStatusChangedListener(handler: (Long, Boolean) -> Unit) {
        synchronized(typingStatusReceivers) {
            typingStatusReceivers.remove(handler)
            if (typingStatusReceivers.isEmpty()) {
                manager.onTypingStatusChanged = null
            }
        }
    }

    // 添加已读回执监听器
    fun addOnReadReceiptListener(handler: (Long, List<Long>) -> Unit) {
        synchronized(readReceiptReceivers) {
            readReceiptReceivers.add(handler)
            if (readReceiptReceivers.size == 1) {
                manager.onReadReceipt = { readerId, messageIds ->
                    synchronized(readReceiptReceivers) {
                        readReceiptReceivers.toList()
                    }.forEach { it.invoke(readerId, messageIds) }
                }
            }
        }
    }

    // 移除已读回执监听器
    fun removeOnReadReceiptListener(handler: (Long, List<Long>) -> Unit) {
        synchronized(readReceiptReceivers) {
            readReceiptReceivers.remove(handler)
            if (readReceiptReceivers.isEmpty()) {
                manager.onReadReceipt = null
            }
        }
    }

    // 添加用户关系变化监听器
    fun addOnUserRelationChangedListener(handler: (Long, String) -> Unit) {
        synchronized(userRelationReceivers) {
            userRelationReceivers.add(handler)
            if (userRelationReceivers.size == 1) {
                manager.onUserRelationChanged = { affectedUserId, relationType ->
                    synchronized(userRelationReceivers) {
                        userRelationReceivers.toList()
                    }.forEach { it.invoke(affectedUserId, relationType) }
                }
            }
        }
    }

    // 移除用户关系变化监听器
    fun removeOnUserRelationChangedListener(handler: (Long, String) -> Unit) {
        synchronized(userRelationReceivers) {
            userRelationReceivers.remove(handler)
            if (userRelationReceivers.isEmpty()) {
                manager.onUserRelationChanged = null
            }
        }
    }

    // 添加新聊天可用监听器
    fun addOnNewChatAvailableListener(handler: (Long, String) -> Unit) {
        synchronized(newChatReceivers) {
            newChatReceivers.add(handler)
            if (newChatReceivers.size == 1) {
                manager.onNewChatAvailable = { senderId, messageContent ->
                    synchronized(newChatReceivers) {
                        newChatReceivers.toList()
                    }.forEach { it.invoke(senderId, messageContent) }
                }
            }
        }
    }

    // 移除新聊天可用监听器
    fun removeOnNewChatAvailableListener(handler: (Long, String) -> Unit) {
        synchronized(newChatReceivers) {
            newChatReceivers.remove(handler)
            if (newChatReceivers.isEmpty()) {
                manager.onNewChatAvailable = null
            }
        }
    }

    // 添加聊天请求监听器
    fun addOnChatRequestReceivedListener(handler: (Long) -> Unit) {
        synchronized(chatRequestReceivers) {
            chatRequestReceivers.add(handler)
            if (chatRequestReceivers.size == 1) {
                manager.onChatRequestReceived = { requesterId ->
                    synchronized(chatRequestReceivers) {
                        chatRequestReceivers.toList()
                    }.forEach { it.invoke(requesterId) }
                }
            }
        }
    }

    // 移除聊天请求监听器
    fun removeOnChatRequestReceivedListener(handler: (Long) -> Unit) {
        synchronized(chatRequestReceivers) {
            chatRequestReceivers.remove(handler)
            if (chatRequestReceivers.isEmpty()) {
                manager.onChatRequestReceived = null
            }
        }
    }

    // 兼容旧 API - 添加单个监听器（会被添加到列表中）
    fun setOnMessageReceived(handler: ((com.tiktok.android_app.model.Message) -> Unit)?) {
        if (handler == null) {
            // 清除所有消息监听器
            synchronized(messageReceivers) {
                messageReceivers.clear()
                manager.onMessageReceived = null
            }
        } else {
            addOnMessageReceivedListener(handler)
        }
    }

    fun setOnConnectionStatusChanged(handler: ((Boolean) -> Unit)?) {
        if (handler == null) {
            synchronized(connectionStatusReceivers) {
                connectionStatusReceivers.clear()
                manager.onConnectionStatusChanged = null
            }
        } else {
            addOnConnectionStatusChangedListener(handler)
        }
    }

    fun setOnError(handler: ((String) -> Unit)?) {
        if (handler == null) {
            synchronized(errorReceivers) {
                errorReceivers.clear()
                manager.onError = null
            }
        } else {
            addOnErrorListener(handler)
        }
    }

    fun setOnMessagePageUpdate(handler: ((String) -> Unit)?) {
        if (handler == null) {
            synchronized(messagePageUpdateReceivers) {
                messagePageUpdateReceivers.clear()
                manager.onMessagePageUpdate = null
            }
        } else {
            addOnMessagePageUpdateListener(handler)
        }
    }

    fun setOnChatStatusUpdate(handler: ((Long, String, Boolean) -> Unit)?) {
        if (handler == null) {
            synchronized(chatStatusUpdateReceivers) {
                chatStatusUpdateReceivers.clear()
                manager.onChatStatusUpdate = null
            }
        } else {
            addOnChatStatusUpdateListener(handler)
        }
    }

    fun setOnTypingStatusChanged(handler: ((Long, Boolean) -> Unit)?) {
        if (handler == null) {
            synchronized(typingStatusReceivers) {
                typingStatusReceivers.clear()
                manager.onTypingStatusChanged = null
            }
        } else {
            addOnTypingStatusChangedListener(handler)
        }
    }

    fun setOnReadReceipt(handler: ((Long, List<Long>) -> Unit)?) {
        if (handler == null) {
            synchronized(readReceiptReceivers) {
                readReceiptReceivers.clear()
                manager.onReadReceipt = null
            }
        } else {
            addOnReadReceiptListener(handler)
        }
    }

    fun setOnUserRelationChanged(handler: ((Long, String) -> Unit)?) {
        if (handler == null) {
            synchronized(userRelationReceivers) {
                userRelationReceivers.clear()
                manager.onUserRelationChanged = null
            }
        } else {
            addOnUserRelationChangedListener(handler)
        }
    }

    fun setOnNewChatAvailable(handler: ((Long, String) -> Unit)?) {
        if (handler == null) {
            synchronized(newChatReceivers) {
                newChatReceivers.clear()
                manager.onNewChatAvailable = null
            }
        } else {
            addOnNewChatAvailableListener(handler)
        }
    }

    fun setOnChatRequestReceived(handler: ((Long) -> Unit)?) {
        if (handler == null) {
            synchronized(chatRequestReceivers) {
                chatRequestReceivers.clear()
                manager.onChatRequestReceived = null
            }
        } else {
            addOnChatRequestReceivedListener(handler)
        }
    }

    @Synchronized
    fun connect(userId: Long, token: String?) {
        if (connectedUserId == userId && manager.isConnected()) {
            Log.d(TAG, "Already connected for user $userId")
            return
        }
        try {
            disconnect()
        } catch (e: Exception) {
            Log.w(TAG, "Disconnect failed: ${e.message}")
        }
        connectedUserId = userId
        manager.connect(userId, token)
        Log.d(TAG, "Connecting WebSocket for user $userId")
    }

    @Synchronized
    fun disconnect() {
        try {
            manager.disconnect()
        } finally {
            connectedUserId = null
        }
    }

    fun sendMessage(receiverId: Long, content: String, messageType: Int = 1, clientMessageId: String? = null, isMerchant: Boolean = false, senderIsMerchant: Boolean? = null) {
        manager.sendMessage(receiverId, content, messageType, clientMessageId, isMerchant, senderIsMerchant)
    }

    fun markClientMessageSeen(clientMessageId: String) {
        manager.markClientMessageSeen(clientMessageId)
    }

    fun sendReadReceipt(senderId: Long, messageIds: List<Long>) {
        manager.sendReadReceipt(senderId, messageIds)
    }

    fun sendTypingStatus(receiverId: Long, isTyping: Boolean) {
        manager.sendTypingStatus(receiverId, isTyping)
    }

    fun isConnected(): Boolean = manager.isConnected()
}
