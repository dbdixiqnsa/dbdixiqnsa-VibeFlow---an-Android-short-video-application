<template>
  <div class="chats-page">
    <el-card>
      <el-input v-model="search" placeholder="搜索用户名" clearable @clear="onSearchClear" @keyup.enter="onSearch"></el-input>
      <div class="sessions-list" style="margin-top:12px;">
        <div class="session-item" v-for="s in sessions" :key="s.id" @click="openSession(s)">
          <div class="session-card" role="button" tabindex="0">
            <div class="session-left">
              <template v-if="getAvatar(s)">
                <el-avatar :src="getAvatar(s)" size="44"></el-avatar>
              </template>
              <div v-else class="avatar-fallback">{{ getInitials(s) }}</div>
            </div>

            <div class="session-center">
              <div class="title">{{ getDisplayName(s) }}</div>
              <div class="subtitle">{{ s.lastMessageContent || s.last_message_content || '暂无消息' }}</div>
            </div>

            <div class="session-right">
              <div class="time">{{ formatTime(s.lastMessageTime || s.last_message_time) }}</div>
              <el-badge v-if="getUnreadCount(s) > 0" :value="badgeText(getUnreadCount(s))" class="badge"></el-badge>
            </div>
          </div>
        </div>
      </div>
      <div style="text-align:center;margin-top:12px;" v-if="hasMore">
        <el-button @click="loadMore">加载更多</el-button>
      </div>
      <!-- 列表页不显示输入区 -->
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, watch, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { chatApi } from '@/api/chat'

const router = useRouter()
const sessions = ref<any[]>([])
const page = ref(0)
const size = 20
const hasMore = ref(false)
const search = ref('')

const loadSessions = async () => {
  try {
    const storeRaw = localStorage.getItem('merchant_store')
    const store = storeRaw ? JSON.parse(storeRaw) : null
    const storeId = store?.id
    if (!storeId) return
    const res = await chatApi.getSessions(storeId, page.value, size)
    // debug: log raw response shape to help map fields if needed
    console.debug('[chat] getSessions res:', res)
    if (Array.isArray(res)) {
      // Filter by username only (case-insensitive)
      const q = String(search.value || '').trim().toLowerCase()
      const filtered = q ? res.filter((s: any) => {
        const name = (s.displayName || s.name || (`用户 ${getCounterpartyId(s)}`))
        return String(name).toLowerCase().includes(q)
      }) : res
      // Normalize fields so template can reliably read displayName and avatarUrl
      const normalized = filtered.map((s: any) => {
        const displayName = s.displayName
          || s.name
          || s.userName
          || s.user_name
          || s.merchantName
          || s.merchant_name
          || (s.counterparty && (s.counterparty.displayName || s.counterparty.name))
          || (s.partner && (s.partner.displayName || s.partner.name))
          || `用户 ${getCounterpartyId(s)}`
        const avatar = s.avatarUrl
          || s.avatar_url
          || s.userAvatar
          || s.user_avatar
          || s.merchantAvatar
          || s.merchant_avatar
          || (s.counterparty && (s.counterparty.avatarUrl || s.counterparty.avatar))
          || null
        return { ...s, displayName, avatarUrl: avatar }
      })
      // log normalized payload to help trace mapping issues
      console.debug('[chat] normalized sessions:', normalized)
      normalized.forEach((ns: any) => {
        console.debug(`[chat] normalized session ${ns.id || ns.sessionId || 'unknown'}: displayName="${ns.displayName}", avatarUrl="${ns.avatarUrl}"`, ns)
      })
      if (page.value === 0) {
        sessions.value = normalized
      } else {
        sessions.value = sessions.value.concat(normalized)
      }
      hasMore.value = res.length === size
    } else {
      hasMore.value = false
    }
  } catch (e) {
    console.error('加载会话失败', e)
  }
}

const loadMore = () => {
  page.value += 1
  loadSessions()
}

const onSearch = () => {
  // search by username only
  page.value = 0
  sessions.value = []
  loadSessions()
}

const onSearchClear = () => {
  search.value = ''
  page.value = 0
  sessions.value = []
  loadSessions()
}

const getCounterpartyId = (s: any) => {
  const storeRaw = localStorage.getItem('merchant_store')
  const store = storeRaw ? JSON.parse(storeRaw) : null
  const owner = store?.userId || store?.user_id || null
  // backend returns camelCase fields: userId, merchantUserId
  const userId = s.userId || s.user_id
  const merchantId = s.merchantUserId || s.merchant_user_id
  if (!owner) {
    return userId || merchantId || ''
  }
  // if merchantId equals owner then counterparty is userId, otherwise merchantId
  return String(merchantId) === String(owner) ? userId : merchantId
}

const getOwnerInfo = () => {
  const storeRaw = localStorage.getItem('merchant_store')
  const store = storeRaw ? JSON.parse(storeRaw) : null
  return {
    ownerId: store?.userId || store?.user_id || store?.ownerUserId || null,
    storeId: store?.id || store?.storeId || store?.store_id || null
  }
}

const getUnreadCount = (s: any) => {
  // backend fields: unreadCountUser, unreadCountMerchant
  const unreadUser = Number(s.unreadCountUser || s.unread_count_user || 0)
  const unreadMerchant = Number(s.unreadCountMerchant || s.unread_count_merchant || 0)

  const merchantId = s.merchantUserId || s.merchant_user_id
  const { ownerId, storeId } = getOwnerInfo()

  // If this session belongs to the current merchant (owner or store), show merchant unread count,
  // otherwise show the consumer/user unread count. Fallback to max when unsure.
  if (merchantId && (String(merchantId) === String(ownerId) || String(merchantId) === String(storeId))) {
    return unreadMerchant
  }
  if (merchantId) {
    return unreadUser
  }
  return Math.max(unreadUser, unreadMerchant)
}

// UX helpers for modern list
const getInitials = (s: any) => {
  const name = getDisplayName(s) || getCounterpartyId(s) || ''
  const parts = String(name).trim().split(/\s+/)
  if (parts.length === 0) return '?'
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase()
  return (parts[0][0] + parts[1][0]).toUpperCase()
}

const getDisplayName = (s: any) => {
  // handle various possible backend fields; prioritize explicit merchant/user display names
  const name = s.displayName
    || s.name
    || s.nickname
    || s.userName
    || s.user_name
    || (s.user && (s.user.nickname || s.user.displayName || s.user.name))
    || s.merchantName
    || s.merchant_name
    || (s.counterparty && (s.counterparty.displayName || s.counterparty.name))
    || (s.partner && (s.partner.displayName || s.partner.name))
    || `用户 ${getCounterpartyId(s)}`
  if (!name) {
    console.debug('[chat] getDisplayName: no display name for session', { id: s.id || s.sessionId, raw: s })
  }
  return name
}

const getAvatar = (s: any) => {
  const avatar = s.avatarUrl
    || s.avatar_url
    || s.avatar
    || s.userAvatar
    || s.user_avatar
    || (s.user && (s.user.avatar || s.user.avatarUrl || s.user.userAvatar))
    || s.merchantAvatar
    || s.merchant_avatar
    || (s.counterparty && (s.counterparty.avatarUrl || s.counterparty.avatar))
    || null
  if (!avatar) {
    console.debug('[chat] getAvatar: no avatar for session', { id: s.id || s.sessionId, raw: s })
  }
  return avatar
}

const formatTime = (t: any) => {
  if (!t) return ''
  try {
    const d = new Date(t)
    // show relative time for today, otherwise date
    const now = new Date()
    if (d.toDateString() === now.toDateString()) {
      return d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
    }
    return d.toLocaleDateString()
  } catch (e) {
    return String(t).slice(0, 16)
  }
}

const badgeText = (count: number) => {
  if (count <= 0) return ''
  if (count > 99) return '99+'
  return String(count)
}

const openSession = (s: any) => {
  try {
    // mark that this navigation came from clicking the sessions list so ChatDetail can mark messages as read
    sessionStorage.setItem('chat:mark_on_open', String(s.id))
  } catch (_) {}
  router.push(`/chats/${s.id}`)
}

// 列表页不包含发送逻辑，输入框已移除

onMounted(() => {
  // 立即加载会话列表（用户最关心）
  loadSessions()

  // 延迟预加载聊天详情（如果有需要的话）
  if ('requestIdleCallback' in window) {
    requestIdleCallback(() => {
      // 可以在这里预加载其他数据
    }, { timeout: 1000 })
  }

  const onMerchantUnread = (e: any) => {
    try {
      const d = e.detail || {}
      const userId = d.userId || d.user_id
      const merchantUserId = d.merchantUserId || d.merchant_user_id
      console.debug('[chat] onMerchantUnread payload:', d)
      const unreadCountUser = d.unreadCountUser ?? d.unread_count_user
      const unreadCountMerchant = d.unreadCountMerchant ?? d.unread_count_merchant
      let updated = false
      sessions.value = sessions.value.map((s: any) => {
        const sUser = s.userId || s.user_id
        const sMerchant = s.merchantUserId || s.merchant_user_id
        if (String(sUser) === String(userId) && String(sMerchant) === String(merchantUserId)) {
          updated = true
          return { ...s, unreadCountUser: unreadCountUser ?? s.unreadCountUser, unreadCountMerchant: unreadCountMerchant ?? s.unreadCountMerchant, lastMessageContent: d.lastMessageContent || s.lastMessageContent, lastMessageTime: d.lastMessageTime || s.lastMessageTime }
        }
        return s
      })
      // If payload only contains merchantUserId (no specific user), try a best-effort update:
      if (!updated && merchantUserId && !userId) {
        const { ownerId } = getOwnerInfo()
        let anyUpdated = false
        sessions.value = sessions.value.map((s: any) => {
          const sMerchant = s.merchantUserId || s.merchant_user_id
          if (String(sMerchant) === String(merchantUserId)) {
            anyUpdated = true
            // If merchantUserId equals current owner, increment merchant unread; otherwise increment user unread
            const isViewerMerchant = ownerId && String(ownerId) === String(sMerchant)
            const newSession = { ...s }
            if (isViewerMerchant) {
              newSession.unreadCountMerchant = (Number(newSession.unreadCountMerchant || newSession.unread_count_merchant || 0) + 1)
            } else {
              newSession.unreadCountUser = (Number(newSession.unreadCountUser || newSession.unread_count_user || 0) + 1)
            }
            return newSession
          }
          return s
        })
        updated = anyUpdated
      }
      if (!updated) {
        // If not found, reload sessions to pick up new conversation
        page.value = 0
        sessions.value = []
        loadSessions()
      }
    } catch (err) {
      console.error('handleMerchantUnread error', err)
    }
  }

  const onMessagesRead = (e: any) => {
    try {
      // Simpler approach: reload sessions to ensure counts match DB after read
      page.value = 0
      sessions.value = []
      loadSessions()
    } catch (err) {
      console.error('handleMessagesRead error', err)
    }
  }

  const onNewMessage = (e: any) => {
    try {
      const p = e.detail || {}
      const userId = p.userId || p.receiverId || p.user_id
      const merchantUserId = p.merchantUserId || p.merchant_user_id
      const senderIsMerchant = !!p.senderIsMerchant || p.sender_is_merchant
      const content = p.content || p.message || ''
      const createdAt = p.createdAt || p.created_at || new Date().toISOString()

      let matched = false
      sessions.value = sessions.value.map((s: any) => {
        const sUser = s.userId || s.user_id
        const sMerchant = s.merchantUserId || s.merchant_user_id
        if (String(sUser) === String(userId) && String(sMerchant) === String(merchantUserId)) {
          matched = true
          const newSession = { ...s, lastMessageContent: content, lastMessageTime: createdAt }
          // increment appropriate unread counter depending on viewer identity:
          // if current app user is the merchant owner for this session, messages from consumer should increment merchant's unread count.
          const { ownerId } = getOwnerInfo()
          const isViewerMerchant = ownerId && String(ownerId) === String(sMerchant)
          if (senderIsMerchant) {
            // message sent by merchant -> unread for user
            newSession.unreadCountUser = (Number(newSession.unreadCountUser || newSession.unread_count_user || 0) + 1)
          } else {
            // message sent by user -> unread for merchant
            if (isViewerMerchant) {
              newSession.unreadCountMerchant = (Number(newSession.unreadCountMerchant || newSession.unread_count_merchant || 0) + 1)
            } else {
              newSession.unreadCountUser = (Number(newSession.unreadCountUser || newSession.unread_count_user || 0) + 1)
            }
          }
          return newSession
        }
        return s
      })
      if (!matched) {
        // new conversation, reload
        page.value = 0
        sessions.value = []
        loadSessions()
      }
    } catch (err) {
      console.error('handleNewMessage error', err)
    }
  }

  window.addEventListener('chat:merchant_unread_update', onMerchantUnread as EventListener)
  window.addEventListener('chat:messages_read', onMessagesRead as EventListener)
  window.addEventListener('chat:message', onNewMessage as EventListener)

  onUnmounted(() => {
    window.removeEventListener('chat:merchant_unread_update', onMerchantUnread as EventListener)
    window.removeEventListener('chat:messages_read', onMessagesRead as EventListener)
    window.removeEventListener('chat:message', onNewMessage as EventListener)
  })
})

// watch sessions changes for debugging when list renders
watch(sessions, (val) => {
  console.debug('[chat] sessions changed, count=', Array.isArray(val) ? val.length : 0, val && val.slice ? val.slice(0,5) : val)
  try {
    // compute merchant unread total across currently loaded sessions and broadcast a lightweight event
    let total = 0
    if (Array.isArray(val)) {
      for (const s of val) {
        total += Number(s.unreadCountMerchant || s.unread_count_merchant || 0)
      }
    }
    window.dispatchEvent(new CustomEvent('chat:unread_total_updated', { detail: { total } }))
  } catch (e) {
    console.debug('[chat] compute unread total failed', e)
  }
})
</script>

<style scoped>
.session-card {
  display: flex;
  align-items: center;
  padding: 12px;
  border-bottom: 1px solid #f2f2f5;
  cursor: pointer;
  transition: background .12s ease;
}
.session-card:hover { background: #fbfbfc; }

.session-left { width: 56px; display:flex; align-items:center; justify-content:center; }
.avatar-fallback {
  width:44px; height:44px; border-radius:50%;
  background: #e9e9ee; color:#5a5a66; display:flex; align-items:center; justify-content:center;
  font-weight:600; font-size:14px;
}

.session-center { flex:1; margin-left:12px; overflow:hidden; }
.session-center .title { font-weight:600; color:#1f2937; white-space:nowrap; text-overflow:ellipsis; overflow:hidden; font-size:15px; }
.session-center .subtitle { color:#8b8f94; font-size:13px; margin-top:6px; white-space:nowrap; text-overflow:ellipsis; overflow:hidden; }

.session-right { display:flex; flex-direction:column; align-items:flex-end; min-width:80px; gap:6px; }
.session-right .time { color:#9aa0a6; font-size:12px; }

.badge .el-badge__content {
  background: #ff3b30; color: #fff; min-width:20px; height:20px; padding:0 6px;
  border-radius: 10px; font-size:12px; line-height:20px; box-shadow: none;
}

/* 列表页不显示输入区 */
</style>

