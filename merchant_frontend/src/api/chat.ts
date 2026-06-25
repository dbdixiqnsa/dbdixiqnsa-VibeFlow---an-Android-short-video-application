import api from './auth'

// Default to the FRP-mapped public address so remote clients can connect.
// Note: Docker maps host port 8086 -> container 8084, so external port is 8086.
const CHAT_WS_DEFAULT = ((import.meta as any).env.VITE_CHAT_WS_URL as string) || 'ws://YOUR_SERVER_IP:8086/ws/chat'

let persistentWs: WebSocket | null = null
let reconnectTimer: any = null
const RECONNECT_DELAY = 3000

export const chatApi = {
  // 通过 merchant-backend 获取会话列表（merchant-backend 提供的 /api/chat/sessions）
  getSessions: async (storeId: number, page = 0, size = 20) => {
    const res = await api.get('/api/chat/sessions', { params: { storeId, page, size } })
    return res.data
  },
 
  // 获取商家未读消息总数（只返回总和，避免拉取所有会话）
  getUnreadTotal: async (storeId: number) => {
    const res = await api.get('/api/chat/unread/total', { params: { storeId } })
    return res.data
  },

  // 获取会话历史
  getSessionMessages: async (sessionId: number, limit = 50, offset = 0) => {
    const res = await api.get(`/api/chat/sessions/${sessionId}/messages`, { params: { limit, offset } })
    return res.data
  },

  // 标记消息已读
  markMessagesAsRead: async (readerId: number, messageIds: number[]) => {
    const res = await api.post('/api/chat/messages/mark-read', { readerId, messageIds })
    return res.data
  },

  // 商家界面通过 merchant-backend 转发发送商家消息（merchant_backend 会转发到 chat-service）
  sendMerchantMessage: async (senderId: number, receiverId: number, content: string, clientMessageId?: string) => {
    const res = await api.post('/api/chat/merchant/send', { senderId, receiverId, content, clientMessageId, senderIsMerchant: true })
    return res.data
  },

  // 打开原生 WebSocket 到 chat-service（用于实时收发消息）
  openWebSocket: (token?: string) => {
    try {
      // 优先使用传入 token，否则从 localStorage 读取
      let realToken = token || localStorage.getItem('merchant_token') || ''
      // 移除可能存在的 "Bearer " 前缀
      if (realToken.startsWith('Bearer ')) realToken = realToken.slice(7)

      // 尝试从 localStorage 的 merchant_store 中获取当前 userId / owner
      let userId: string | null = null
      try {
        const storeRaw = localStorage.getItem('merchant_store')
        const store = storeRaw ? JSON.parse(storeRaw) : null
        userId = (store && (store.userId || store.user_id)) ? String(store.userId || store.user_id) : null
      } catch (_e) {
        userId = null
      }

      // 如果 localStorage 中没有 userId，尝试解析 JWT payload 中的 userId 字段
      if (!userId && realToken) {
        try {
          const parts = realToken.split('.')
          if (parts.length >= 2) {
            const payload = JSON.parse(atob(parts[1]))
            if (payload) {
              userId = payload.userId || payload.user_id || payload.sub || payload.storeId || payload.store_id ? String(payload.userId || payload.user_id || payload.sub || payload.storeId || payload.store_id) : null
            }
          }
        } catch (_e) {
          // ignore
        }
      }

      const qs = []
      if (realToken) qs.push(`token=${encodeURIComponent(realToken)}`)
      if (userId) qs.push(`userId=${encodeURIComponent(userId)}`)
      const url = CHAT_WS_DEFAULT + (qs.length ? `?${qs.join('&')}` : '')
      // mask token for logs
      const maskedToken = realToken ? (realToken.length > 10 ? `${realToken.slice(0,6)}...${realToken.slice(-4)}` : '<<token>>') : ''
      console.debug('[chat] openWebSocket url:', url.replace(maskedToken, '<<masked>>'))
      const ws = new WebSocket(url)
      return ws
    } catch (e) {
      console.error('[chat] openWebSocket error', e)
      throw e
    }
  },

  // Start a persistent websocket that will automatically reconnect and dispatch browser events
  startPersistentSocket: (token?: string) => {
    if (persistentWs && persistentWs.readyState === WebSocket.OPEN) return persistentWs
    try {
      const ws = chatApi.openWebSocket(token)
      persistentWs = ws
      ws.onopen = () => {
        console.debug('[chat] persistent WS opened')
      }
      ws.onmessage = (ev) => {
        try {
          const d = JSON.parse(ev.data)
          const payload = d.payload || d.data || d
          const type = d.type || (payload && payload.type) || 'message'
          // Dispatch high-level DOM events so UI can listen (chats list, header badge, etc.)
          if (type === 'read' || type === 'read_ack' || type === 'read_receipt') {
            window.dispatchEvent(new CustomEvent('chat:read', { detail: payload }))
          } else if (type === 'chat' || type === 'message') {
            window.dispatchEvent(new CustomEvent('chat:message', { detail: payload }))
          } else if (type === 'merchant_unread_update' || type === 'merchant_unread' || type === 'message_page_update') {
            // message_page_update is emitted by chat-service to signal UI to refresh message page / unread counts
            window.dispatchEvent(new CustomEvent('chat:merchant_unread_update', { detail: payload }))
          } else {
            // fallback: emit generic event (also include typed wrapper for backward compatibility)
            window.dispatchEvent(new CustomEvent('chat:event', { detail: { type, payload } }))
            // if payload contains updateType for merchant_unread info, map it too
            try {
              const ut = payload && (payload.updateType || payload.update_type)
              if (ut === 'merchant_message' || ut === 'new_message' || ut === 'merchant_unread') {
                window.dispatchEvent(new CustomEvent('chat:merchant_unread_update', { detail: payload }))
              }
            } catch (_) {}
          }
        } catch (e) {
          console.error('[chat] persistent WS onmessage parse error', e)
        }
      }
      ws.onclose = () => {
        console.debug('[chat] persistent WS closed, scheduling reconnect')
        persistentWs = null
        if (reconnectTimer) clearTimeout(reconnectTimer)
        reconnectTimer = setTimeout(() => {
          try { chatApi.startPersistentSocket(token) } catch (_) {}
        }, RECONNECT_DELAY)
      }
      ws.onerror = (e) => {
        console.error('[chat] persistent WS error', e)
      }
      return ws
    } catch (e) {
      console.error('[chat] startPersistentSocket failed', e)
      return null
    }
  },

  stopPersistentSocket: () => {
    try {
      if (reconnectTimer) {
        clearTimeout(reconnectTimer)
        reconnectTimer = null
      }
      if (persistentWs) {
        try { persistentWs.close() } catch (_) {}
        persistentWs = null
      }
    } catch (e) {
      console.error('[chat] stopPersistentSocket error', e)
    }
  }
}

export default chatApi

