<template>
  <div class="chat-detail">
    <el-card>
      <div class="chat-panel">
        <div class="chat-header" role="banner">
          <button class="back-btn" @click="goBack" aria-label="返回">&lt;</button>
          <div class="chat-title">{{ getChatTitle() }}</div>
        </div>

        <div class="messages" ref="messagesWrap">
          <div v-for="(m, idx) in messages" :key="m.id" class="message-block">
            <div v-if="shouldShowMessageTime(idx)" class="msg-time-sep">{{ formatMessageTimestamp(m) }}</div>
            <div :class="['msg-row', messageRowClass(m)]">
              <div class="avatar">
                <template v-if="getAvatar(m)">
                  <el-avatar :src="getAvatar(m)" size="32"></el-avatar>
                </template>
                <div v-else class="avatar-fallback-small">{{ getInitialsFromMessage(m) }}</div>
              </div>
              <div class="bubble">
                <div class="bubble-content">{{ m.content }}</div>
              </div>
            </div>
          </div>
        </div>

        <div class="input-area">
          <el-input v-model="text" placeholder="输入消息..." @keyup.enter="send"></el-input>
          <el-button type="primary" @click="send">发送</el-button>
        </div>
      </div>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted, watch, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { chatApi } from '@/api/chat'

const route = useRoute()
const sessionId = Number(route.params.id)
const router = useRouter()
const messages = ref<any[]>([])
const text = ref('')
const ws = ref<WebSocket | null>(null)
const isActive = ref(false)
const getCurrentUserIdFromToken = () => {
  try {
    const token = localStorage.getItem('merchant_token') || ''
    if (!token) return 0
    const parts = token.split('.')
    if (parts.length < 2) return 0
    const payload = JSON.parse(atob(parts[1]))
    return Number(payload.userId || payload.user_id || payload.sub || 0)
  } catch (_) {
    return 0
  }
}

// Determine current merchant user id from multiple sources
const currentUserId = (() => {
  const byKey = Number(localStorage.getItem('merchant_user_id') || 0)
  if (byKey && byKey > 0) return byKey
  // try merchant_store.owner or store.userId
  try {
    const storeRaw = localStorage.getItem('merchant_store')
    if (storeRaw) {
      const store = JSON.parse(storeRaw)
      const id = Number(store.userId || store.user_id || store.ownerUserId || 0)
      if (id && id > 0) return id
    }
  } catch (_) {}
  // fallback to token
  return getCurrentUserIdFromToken()
})()

const otherUserId = ref<number | null>(null)
const loadHistory = async () => {
  try {
    const res = await chatApi.getSessionMessages(sessionId, 50, 0)
    if (Array.isArray(res)) {
      // returned ordered DESC by backend; reverse to show oldest first
      // Expect backend to return standardized fields:
      // { id, senderId, receiverId, senderIsMerchant (boolean), merchantUserId (number), senderAvatar (string|null), content, createdAt, ... }
      messages.value = res.reverse()
      // 标记当前会话中所有未读消息为已读（当商家正在查看该会话时应视为已读）
      try {
        const unreadIds = messages.value
          .filter((m: any) => !m.isRead && Number(m.id) > 0 && Number(getSenderId(m)) !== Number(currentUserId))
          .map((m: any) => Number(m.id))
        if (unreadIds.length > 0) {
          // mark without blocking UI
          chatApi.markMessagesAsRead(Number(currentUserId), unreadIds)
            .then(() => {
              messages.value = messages.value.map((m: any) => unreadIds.includes(Number(m.id)) ? { ...m, isRead: true } : m)
              window.dispatchEvent(new CustomEvent('chat:messages_read', { detail: { readerId: Number(currentUserId), messageIds: unreadIds } }))
            })
            .catch((e: any) => {
              console.error('标记消息为已读失败', e)
            })
        }
      } catch (e) {
        console.error('处理未读消息标记时发生错误', e)
      }
      if (messages.value.length > 0) {
        const sample = messages.value[0]
        const uId = Number(sample.userId || 0)
        const mId = Number(sample.merchantUserId || 0)
        if (currentUserId === mId) {
          otherUserId.value = uId
        } else {
          otherUserId.value = mId
        }
      }
    }
  } catch (e) { console.error(e) }
}

const connectWS = () => {
  const token = localStorage.getItem('merchant_token') || ''
  ws.value = chatApi.openWebSocket(token || undefined)
  if (!ws.value) return
  ws.value.onmessage = (ev) => {
    try {
      const d = JSON.parse(ev.data)
      // Accept both legacy "chat" frames (mobile) and "message" frames (web)
      if (d.type === 'message' || d.type === 'chat') {
        // prefer payload, fallback to data (older clients) or whole object
        const payload = d.payload || d.data || d
        if (payload && payload.clientMessageId) {
          const idx = messages.value.findIndex((mm: any) => mm.clientMessageId === payload.clientMessageId)
          if (idx >= 0) {
            // Merge payload over existing temp message but ensure senderAvatar is normalized.
            const existing = messages.value[idx] || {}
            const merged = { ...existing, ...payload }
            // normalize senderAvatar: prefer explicit payload, otherwise prefer merchant store logo when senderIsMerchant,
            // then fall back to other common avatar fields.
            const resolveAvatar = (p: any) => {
              if (!p) return null
              if (p.senderAvatar) return p.senderAvatar
              if (p.senderIsMerchant) {
                try {
                  const storeRaw = localStorage.getItem('merchant_store')
                  if (storeRaw) {
                    const store = JSON.parse(storeRaw)
                    const ma = store.logo_url || store.logoUrl || store.avatar || null
                    if (ma) return ma
                  }
                } catch (_) {}
              }
              return p.avatarUrl || p.avatar || p.userAvatar || p.user_avatar || null
            }
            merged.senderAvatar = resolveAvatar(payload) ?? existing.senderAvatar ?? null
            messages.value.splice(idx, 1, merged)
          } else {
            // ensure payload has normalized senderAvatar before pushing
            try {
              payload.senderAvatar = payload.senderAvatar || (payload.senderIsMerchant ? (() => {
                try {
                  const storeRaw = localStorage.getItem('merchant_store')
                  if (storeRaw) {
                    const store = JSON.parse(storeRaw)
                    return store.logo_url || store.logoUrl || store.avatar || null
                  }
                } catch (_) {}
                return null
              })() : (payload.avatarUrl || payload.avatar || payload.userAvatar || null))
            } catch (_) { payload.senderAvatar = payload.senderAvatar || null }
            messages.value.push(payload)
          }
        } else {
          // normalize incoming payload without clientMessageId as well
          try {
            payload.senderAvatar = payload.senderAvatar || (payload.senderIsMerchant ? (() => {
              try {
                const storeRaw = localStorage.getItem('merchant_store')
                if (storeRaw) {
                  const store = JSON.parse(storeRaw)
                  return store.logo_url || store.logoUrl || store.avatar || null
                }
              } catch (_) {}
              return null
            })() : (payload.avatarUrl || payload.avatar || payload.userAvatar || null))
          } catch (_) { payload.senderAvatar = payload.senderAvatar || null }
          messages.value.push(payload)
        }
        // If this message is incoming from the other user while merchant is viewing this chat,
        // mark it as read immediately on the server and update local state.
        try {
          const incoming = payload
          const senderIsMerchant = !!(incoming.senderIsMerchant || incoming.sender_is_merchant)
          const msgId = Number(incoming.id || incoming.messageId || incoming.msgId || 0)
          const payloadUserId = Number(incoming.userId || incoming.user_id || 0)
          const payloadMerchantId = Number(incoming.merchantUserId || incoming.merchant_user_id || 0)
          // Determine if this message belongs to the currently opened conversation
          const belongsToThisConversation = (() => {
            if (!otherUserId.value) return false
            // if current viewer is merchant (currentUserId === merchantId), the otherUserId should equal payload.userId
            if (Number(currentUserId) === payloadMerchantId) {
              return Number(otherUserId.value) === payloadUserId
            }
            // fallback: if otherUserId matches merchantId (merchant viewing as user), handle accordingly
            return Number(otherUserId.value) === payloadMerchantId || Number(otherUserId.value) === payloadUserId
          })()
          // Only mark as read if the sender is the other party (i.e., not sent by currentUser) and we have a numeric message id.
          if (!senderIsMerchant && belongsToThisConversation && msgId > 0 && Number(currentUserId) > 0) {
            // mark on server (no await since ws.onmessage is not async)
            chatApi.markMessagesAsRead(Number(currentUserId), [msgId])
              .then(() => {
                // update local message flag(s)
                messages.value = messages.value.map((m: any) => {
                  const mid = Number(m.id || m.messageId || m.msgId || 0)
                  if (mid === msgId) return { ...m, isRead: true }
                  return m
                })
                // notify other parts of app
                window.dispatchEvent(new CustomEvent('chat:messages_read', { detail: { readerId: Number(currentUserId), messageIds: [msgId] } }))
              })
              .catch((e: any) => {
                console.error('auto mark message read failed', e)
              })
          }
        } catch (e) {
          console.error('auto mark-read logic error', e)
        }
        // auto-scroll to show newest
        nextTick().then(() => {
          const wrap = messagesWrap.value || (document.querySelector('.messages') as HTMLElement | null)
          if (wrap) wrap.scrollTop = wrap.scrollHeight
        })

        // If user is currently viewing this chat (component active and page visible), mark all unread messages in this conversation as read immediately.
        try {
          const unreadIds = messages.value
            .filter((m: any) => !m.isRead && Number(m.id) > 0 && Number(getSenderId(m)) !== Number(currentUserId))
            .map((m: any) => Number(m.id))
          // ensure component is active (not unmounted) and page is visible to user
          if (isActive.value && document.visibilityState === 'visible' && unreadIds.length > 0 && Number(currentUserId) > 0) {
            // Fire-and-forget: update server then update local state and broadcast read event
            chatApi.markMessagesAsRead(Number(currentUserId), unreadIds)
              .then(() => {
                messages.value = messages.value.map((m: any) => unreadIds.includes(Number(m.id)) ? { ...m, isRead: true } : m)
                window.dispatchEvent(new CustomEvent('chat:messages_read', { detail: { readerId: Number(currentUserId), messageIds: unreadIds } }))
              })
              .catch((e: any) => {
                console.error('auto mark all unread as read failed', e)
              })
          }
        } catch (e) {
          console.error('auto mark-all-read logic error', e)
        }
      }
    } catch (e) { console.error(e) }
  }
}

// helper to get sender id from standardized message object
const getSenderId = (m: any) => {
  // Expect backend to provide: senderIsMerchant (boolean), merchantUserId (number), userId (number)
  const userId = Number(m.userId || 0)
  const merchantId = Number(m.merchantUserId || 0)
  return m.senderIsMerchant ? merchantId : userId
}

// Determine message side: messages sent by current user (including merchant) should be 'sent' (right).
const messageRowClass = (m: any) => {
  // Strict: rely on standardized senderId and senderIsMerchant
  const senderId = Number(m.senderId || 0)
  return senderId === currentUserId ? 'sent' : 'recv'
}

const getCreatedAt = (m: any) => {
  return m.createdAt || m.created_at || ''
}

const getAvatar = (m: any) => {
  // Strict: use senderAvatar provided by backend
  return m.senderAvatar || null
}

const getInitialsFromMessage = (m: any) => {
  const name = m.displayName || m.name || m.userName || m.user_name || String(getSenderId(m))
  const parts = String(name).trim().split(/\s+/)
  if (parts.length === 0) return '?'
  if (parts.length === 1) return parts[0].slice(0,2).toUpperCase()
  return (parts[0][0] + parts[1][0]).toUpperCase()
}

// App-like timestamp separator logic:
// Show timestamp when index==0 or gap between this and previous message > threshold (5 minutes)
const shouldShowMessageTime = (idx: number) => {
  if (!messages.value || messages.value.length === 0) return false
  if (idx === 0) return true
  const cur = new Date(getCreatedAt(messages.value[idx])).getTime()
  const prev = new Date(getCreatedAt(messages.value[idx - 1])).getTime()
  if (!cur || !prev) return true
  const diffMin = Math.abs(cur - prev) / 1000 / 60
  return diffMin > 5
}

const formatMessageTimestamp = (m: any) => {
  const raw = getCreatedAt(m)
  if (!raw) return ''
  try {
    const d = new Date(raw)
    const now = new Date()
    const diffMs = now.getTime() - d.getTime()
    const diffMin = Math.floor(diffMs / 60000)
    if (diffMin < 1) return '刚刚'
    if (diffMin < 60) return `${diffMin} 分钟前`
    const isToday = d.toDateString() === now.toDateString()
    const yesterday = new Date(now.getFullYear(), now.getMonth(), now.getDate() - 1)
    const isYesterday = d.toDateString() === yesterday.toDateString()
    if (isToday) {
      return d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
    }
    if (isYesterday) {
      return `昨天 ${d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}`
    }
    if (d.getFullYear() === now.getFullYear()) {
      // e.g. Jan 25 16:44
      return d.toLocaleString([], { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' })
    }
    return d.toLocaleString()
  } catch (e) {
    return String(raw)
  }
}

const getChatTitle = () => {
  // prefer an explicit display name from messages, otherwise fallback to otherUserId
  if (messages.value && messages.value.length > 0) {
    const sample = messages.value[0]
    const name = sample.displayName || sample.name || sample.userName || sample.user_name || null
    if (name) {
      return String(name)
    }
  }
  if (otherUserId.value) return `用户 ${otherUserId.value}`
  return '聊天'
}

// (current user's display name used in layout; chat detail shows only the other user's name)

const send = async () => {
  if (!text.value || !otherUserId.value) return
  const clientMessageId = crypto.randomUUID ? crypto.randomUUID() : Math.random().toString(36).slice(2)
  try {
    // 使用 merchant-backend 的 REST 接口发送（再由 merchant-backend 转发到 chat-service）
    const contentToSend = text.value
    // 本地回显 - 先 push 临时消息，后续用服务端返回的数据补全（包括 avatar）
    const tempMessage = {
      id: 0,
      senderId: currentUserId,
      userId: otherUserId.value,
      merchantUserId: currentUserId,
      senderIsMerchant: true,
      content: text.value,
      createdAt: new Date().toISOString(),
      clientMessageId,
      // seed senderAvatar from local store's logo_url if available (store-level canonical)
      senderAvatar: null,
      userName: ''
    }
    try {
      const storeRaw = localStorage.getItem('merchant_store')
      if (storeRaw) {
        const store = JSON.parse(storeRaw)
        // use store.logo_url (canonical merchant avatar) if present
        const merchantAvatar = store.logo_url || store.logoUrl || store.avatar || null
        tempMessage.senderAvatar = merchantAvatar
      }
    } catch (_) {}

    messages.value.push(tempMessage)
    text.value = ''
    await nextTick()
    const wrap = messagesWrap.value || (document.querySelector('.messages') as HTMLElement | null)
    if (wrap) wrap.scrollTop = wrap.scrollHeight

    // Send to server but DO NOT use HTTP response to replace temp message.
    // Replacement must come from WebSocket broadcast containing the same clientMessageId.
    try {
      await chatApi.sendMerchantMessage(currentUserId, otherUserId.value, contentToSend, clientMessageId)
    } catch (e) {
      console.error("Failed to send merchant message", e)
      // mark temp message as failed so UI can reflect it if desired
      const idx = messages.value.findIndex((mm: any) => mm.clientMessageId === clientMessageId)
      if (idx >= 0) {
        messages.value[idx].failed = true
      }
    }
  } catch (e) {
    console.error("Failed to send merchant message", e)
  }
}

onMounted(() => {
  isActive.value = true
  loadHistory()
  connectWS()
})

onUnmounted(() => {
  try {
    isActive.value = false
    if (ws.value) {
      try { ws.value.close() } catch (_) {}
      ws.value = null
    }
  } catch (_) {}
})

const goBack = () => {
  // prefer router.back(), fallback to chats list
  try {
    router.back()
  } catch (e) {
    router.push('/chats')
  }
}

// auto-scroll to bottom when messages change
const messagesWrap = ref<HTMLElement | null>(null)
watch(messages, async () => {
  await nextTick()
  const wrap = messagesWrap.value || (document.querySelector('.messages') as HTMLElement | null)
  if (wrap) {
    wrap.scrollTop = wrap.scrollHeight
  }
})
</script>

<style scoped>
.chat-detail {
  position: fixed;
  /* reserve top area for app header (use CSS var if defined, fallback 56px) */
  top: var(--topbar-height, 56px);
  right: 0;
  bottom: 0;
  /* leave space for the app's left sidebar (adjust if your sidebar width differs) */
  left: 240px;
  overflow: hidden;
  z-index: 1000;
}

/* On small screens use full width so chat behaves like a mobile view */
@media (max-width: 768px) {
  .chat-detail {
    left: 0;
  }
}
.back-btn {
  width:36px;
  height:36px;
  border-radius:18px;
  background:#ffffff;
  border:1px solid #eee;
  display:flex;
  align-items:center;
  justify-content:center;
  box-shadow: 0 1px 4px rgba(0,0,0,0.08);
  cursor:pointer;
  font-size:18px;
  color:#111827;
  margin-right:12px;
}
.back-btn:active { transform: scale(0.98); }

.chat-detail .el-card {
  /* make card fill the viewport area inside the fixed container; keep small margin */
  height: calc(100% - 24px);
  box-sizing: border-box;
  margin: 12px;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  padding: 0;
}

.chat-panel {
  display:flex;
  flex-direction:column;
  height:100%;
}

.messages {
  flex: 1 1 auto;
  overflow: auto;
  padding: 12px;
  background: transparent;
}
.chat-header {
  display:flex;
  align-items:center;
  gap:8px;
  padding: 12px 16px;
  box-sizing: border-box;
  border-bottom: 1px solid rgba(0,0,0,0.04);
  background: #fff;
}
.chat-header .chat-title {
  font-size:16px;
  font-weight:600;
  color:#111827;
  white-space:nowrap;
  overflow:hidden;
  text-overflow:ellipsis;
}
.msg-row { margin-bottom:18px; display:flex; align-items:flex-end; gap:12px; }
.msg-row.recv { flex-direction:row; }
.msg-row.sent { flex-direction:row-reverse; }
.avatar { width:40px; display:flex; align-items:center; justify-content:center; margin:4px 8px; }
.avatar-fallback-small {
  width:36px; height:36px; border-radius:50%; background:#f1f2f5; color:#5a5a66;
  display:flex; align-items:center; justify-content:center; font-weight:600; font-size:13px;
}
.bubble { max-width:72%; display:flex; flex-direction:column; }
.bubble-content { display:inline-block; padding:12px 16px; border-radius:16px; background:#f7f8fa; color:#111827; word-break:break-word; box-shadow: 0 1px 2px rgba(16,24,40,0.03); }
.msg-row.sent .bubble-content { background:#1890ff; color:#fff; box-shadow: 0 3px 8px rgba(24,144,255,0.12); }
.msg-row.recv .bubble-content { border-bottom-left-radius:6px; }
.msg-row.sent .bubble-content { border-bottom-right-radius:6px; }
.bubble-time { font-size:12px; color:#9aa0a6; margin-top:6px; text-align:right; }
/* input area is panel-bottom inside this view */

.input-area {
  display:flex;
  gap:8px;
  padding:8px 12px;
  align-items:center;
  height:56px;
  flex: 0 0 auto;
  box-sizing: border-box;
  background: #ffffff;
  border-top: 1px solid rgba(0,0,0,0.06);
  box-shadow: 0 -2px 8px rgba(16,24,40,0.03);
}

.msg-time-sep {
  display:flex;
  justify-content:center;
  margin: 10px 0;
  color:#6b7280;
  font-size:12px;
  background: rgba(0,0,0,0.03);
  padding:4px 10px;
  border-radius:12px;
  width:max-content;
  margin-left:auto;
  margin-right:auto;
}
.message-block { display:block; }
</style>

