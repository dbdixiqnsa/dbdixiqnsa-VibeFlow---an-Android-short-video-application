package com.tiktok.android_app

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.tiktok.android_app.network.WebSocketProvider
import android.util.Log
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.ChatApiService
import android.content.Context
import com.tiktok.android_app.network.MarkMessagesAsReadRequest
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import android.widget.TextView
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme

class ContactFragment : Fragment() {

    private var cachedOwnerId: Long = 0L

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_contact, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupContactOptions(view)
        Log.d("ContactFragment", "onViewCreated: setupContactOptions completed, registering local broadcast receiver for message updates")
        // Register local broadcast receiver to update unread badge using the same update mechanism as the bottom nav
        try {
            val filter = IntentFilter().apply {
                addAction("com.tiktok.MESSAGE_PAGE_UPDATE")
                addAction("com.tiktok.NEW_MESSAGE_ARRIVED")
                addAction("com.tiktok.MESSAGES_READ_UPDATE")
                addAction("com.tiktok.FEEDBACK_UNREAD_UPDATE")
            }
            androidx.localbroadcastmanager.content.LocalBroadcastManager.getInstance(requireContext())
                .registerReceiver(messageUpdateReceiver, filter)
        } catch (_: Exception) {}
    }

    override fun onDestroyView() {
        try { androidx.localbroadcastmanager.content.LocalBroadcastManager.getInstance(requireContext()).unregisterReceiver(messageUpdateReceiver) } catch (_: Exception) {}
        super.onDestroyView()
    }

    override fun onResume() {
        super.onResume()
        // Ensure WebSocket is connected while user is on the Contact screen so real-time updates arrive.
        try {
            val prefs = activity?.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            val token = prefs?.getString("user_token", "") ?: ""
            val currentUserId = if (!token.isNullOrBlank()) com.tiktok.android_app.utils.JwtUtils.getUserIdFromToken(token) ?: 0L else 0L
            if (currentUserId > 0 && !com.tiktok.android_app.network.WebSocketProvider.isConnected()) {
                try { com.tiktok.android_app.network.WebSocketProvider.connect(currentUserId, token) } catch (_: Exception) {}
            }
        } catch (_: Exception) {}

        // refresh merchant unread badge when coming back to this fragment
        try {
            view?.let { v -> refreshMerchantUnreadBadge(v) }
        } catch (_: Exception) {}
    }

    private val messageUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) {
            try {
                val action = intent?.action
                // FEEDBACK_UNREAD_UPDATE: payload contains storeId and feedbackCount (sent by StoreActivity)
                if (action == "com.tiktok.FEEDBACK_UNREAD_UPDATE") {
                    try {
                        val storeIdLocal = (activity as? StoreActivity)?.storeId ?: 0L
                        val incomingStoreId = intent.getLongExtra("storeId", 0L)
                        val feedbackCount = intent.getIntExtra("feedbackCount", -1)
                        if (storeIdLocal > 0 && storeIdLocal == incomingStoreId && feedbackCount >= 0) {
                            view?.let { v ->
                                try {
                                    val badge = v.findViewById<TextView?>(R.id.contactChat_unread_badge)
                                    if (feedbackCount > 0) {
                                        badge?.visibility = View.VISIBLE
                                        badge?.text = if (feedbackCount > 99) "99+" else feedbackCount.toString()
                                    } else {
                                        badge?.visibility = View.GONE
                                    }
                                } catch (_: Exception) {}
                                try { (activity as? StoreActivity)?.refreshContactNavBadge() } catch (_: Exception) {}
                            }
                        }
                    } catch (_: Exception) {}
                    return
                }

                if (action == "com.tiktok.MESSAGE_PAGE_UPDATE") {
                    // If payload includes unread counts and identity, use it directly to update badge
                    try {
                        val prefs = activity?.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                        val token = prefs?.getString("user_token", "") ?: ""
                        val currentUserId = if (!token.isNullOrBlank()) com.tiktok.android_app.utils.JwtUtils.getUserIdFromToken(token) ?: 0L else 0L
                        val merchantUserId = intent.getLongExtra("merchantUserId", 0L)
                        val userId = intent.getLongExtra("userId", 0L)
                        val unreadMerchant = intent.getIntExtra("unreadCountMerchant", -1)
                        val unreadUser = intent.getIntExtra("unreadCountUser", -1)
                        var badgeValue: Int? = null
                        if (currentUserId > 0) {
                            if (merchantUserId > 0 && merchantUserId == currentUserId && unreadMerchant >= 0) {
                                badgeValue = unreadMerchant
                            } else if (userId > 0 && userId == currentUserId && unreadUser >= 0) {
                                badgeValue = unreadUser
                            }
                        }
                        if (badgeValue != null) {
                            view?.let { v ->
                                try {
                                    val badge = v.findViewById<TextView?>(R.id.contactChat_unread_badge)
                                    if (badgeValue > 0) {
                                        badge?.visibility = View.VISIBLE
                                        badge?.text = if (badgeValue > 99) "99+" else badgeValue.toString()
                                    } else {
                                        badge?.visibility = View.GONE
                                    }
                                } catch (_: Exception) {}
                                try { (activity as? StoreActivity)?.refreshContactNavBadge() } catch (_: Exception) {}
                            }
                        } else {
                            // fallback: refresh via API
                            try { view?.let { v -> refreshMerchantUnreadBadge(v) } } catch (_: Exception) {}
                        }
                    } catch (_: Exception) {
                        try { view?.let { v -> refreshMerchantUnreadBadge(v) } } catch (_: Exception) {}
                    }
                    return
                }

                if (action == "com.tiktok.NEW_MESSAGE_ARRIVED" || action == "com.tiktok.MESSAGES_READ_UPDATE") {
                    try { view?.let { v -> refreshMerchantUnreadBadge(v) } } catch (_: Exception) {}
                }
            } catch (_: Exception) {}
        }
    }

    private fun refreshMerchantUnreadBadge(view: View) {
        val storeId = (activity as? StoreActivity)?.storeId ?: 0L
        if (storeId <= 0) return
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val api = ApiClient.createService(ChatApiService::class.java)
                val prefs = activity?.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                val token = prefs?.getString("user_token", "") ?: ""
                val currentUserId = if (!token.isNullOrBlank()) com.tiktok.android_app.utils.JwtUtils.getUserIdFromToken(token) ?: 0L else 0L
                if (currentUserId <= 0) return@launch
                val ownerResp = api.getStoreOwner(storeId)
                if (ownerResp.isSuccessful && ownerResp.body()?.data != null) {
                    val owner = ownerResp.body()!!.data!!["ownerUserId"] as? Number
                    val ownerId = owner?.toLong() ?: 0L
                    if (ownerId > 0) {
                        val unreadResp = api.getMerchantUnreadCount(currentUserId, ownerId)
                        if (unreadResp.isSuccessful && unreadResp.body()?.data != null) {
                            val count = unreadResp.body()!!.data!!
                            withContext(Dispatchers.Main) {
                                try {
                                    val contactChatBadge = view.findViewById<TextView?>(R.id.contactChat_unread_badge)
                                    if (count > 0) {
                                        contactChatBadge?.visibility = View.VISIBLE
                                        contactChatBadge?.text = if (count > 99) "99+" else count.toString()
                                    } else {
                                        contactChatBadge?.visibility = View.GONE
                                    }
                                } catch (_: Exception) {}
                                try { (activity as? StoreActivity)?.refreshContactNavBadge() } catch (_: Exception) {}
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    private fun setupContactOptions(view: View) {
        // Setup contact options - phone, email, etc.
        val phoneLayout = view.findViewById<LinearLayout>(R.id.contactPhone)
        val emailLayout = view.findViewById<LinearLayout>(R.id.contactEmail)
        val chatLayout = view.findViewById<LinearLayout>(R.id.contactChat)
        val contactChatBadge = view.findViewById<TextView?>(R.id.contactChat_unread_badge)
        val tvPhone = view.findViewById<TextView>(R.id.tvContactPhone)
        val tvEmail = view.findViewById<TextView>(R.id.tvContactEmail)

        // Load current store's contact info and populate fields
        val storeId = (activity as? StoreActivity)?.storeId ?: 0L
        if (storeId > 0) {
            lifecycleScope.launch(Dispatchers.IO) {
                try {
                    val api = ApiClient.createService(ChatApiService::class.java)
                    Log.d("ContactFragment", "setupContactOptions: fetching store details for storeId=$storeId")
                    val resp = api.getStoreDetails(storeId)
                    Log.d("ContactFragment", "setupContactOptions: getStoreDetails success=${resp.isSuccessful}")
                    if (resp.isSuccessful && resp.body()?.data != null) {
                        val data = resp.body()!!.data!!
                        val phone = (data["contactPhone"] as? String)?.takeIf { it.isNotBlank() } ?: (data["phone"] as? String)
                            ?: (data["contact_phone"] as? String) ?: (data["contactPhone"] as? String)
                        val email = (data["contactEmail"] as? String)?.takeIf { it.isNotBlank() } ?: (data["email"] as? String)
                            ?: (data["contact_email"] as? String) ?: (data["contactEmail"] as? String)

                        withContext(Dispatchers.Main) {
                            tvPhone?.text = phone?.takeIf { it.isNotBlank() } ?: "-"
                            tvEmail?.text = email?.takeIf { it.isNotBlank() } ?: "-"
                            Log.d("ContactFragment", "setupContactOptions: resolving currentUserId and fetching owner/unread")
                            // Fetch unread count between current user and merchant owner and show badge
                            try {
                                // resolve current user id from shared prefs token
                                val prefs = activity?.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                                val token = prefs?.getString("user_token", "") ?: ""
                                val currentUserId = if (!token.isNullOrBlank()) com.tiktok.android_app.utils.JwtUtils.getUserIdFromToken(token) ?: 0L else 0L
                                Log.d("ContactFragment", "setupContactOptions: currentUserId=$currentUserId")

                                // Get owner userId and unread count
                                lifecycleScope.launch(Dispatchers.IO) {
                                    try {
                                        val ownerResp = api.getStoreOwner(storeId)
                                        Log.d("ContactFragment", "setupContactOptions: getStoreOwner success=${ownerResp.isSuccessful}")
                                        if (ownerResp.isSuccessful && ownerResp.body()?.data != null) {
                                            val owner = ownerResp.body()!!.data!!["ownerUserId"] as? Number
                                            val ownerId = owner?.toLong() ?: 0L
                                            cachedOwnerId = ownerId
                                            Log.d("ContactFragment", "setupContactOptions: ownerId=$ownerId")
                                            if (ownerId > 0 && currentUserId > 0) {
                                                val unreadResp = api.getMerchantUnreadCount(currentUserId, ownerId)
                                                Log.d("ContactFragment", "setupContactOptions: getMerchantUnreadCount success=${unreadResp.isSuccessful}")
                                                if (unreadResp.isSuccessful && unreadResp.body()?.data != null) {
                                                    val count = unreadResp.body()!!.data!!
                                                    Log.d("ContactFragment", "setupContactOptions: merchant unread count=$count")
                                                    withContext(Dispatchers.Main) {
                                                        if (count > 0) {
                                                            contactChatBadge?.visibility = View.VISIBLE
                                                            contactChatBadge?.text = if (count > 99) "99+" else count.toString()
                                                        } else {
                                                            contactChatBadge?.visibility = View.GONE
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } catch (_: Exception) {}
                                }
                            } catch (_: Exception) {}
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            tvPhone?.text = "-"
                            tvEmail?.text = "-"
                        }
                    }
                } catch (_: Exception) {
                    withContext(Dispatchers.Main) {
                        tvPhone?.text = "-"
                        tvEmail?.text = "-"
                    }
                }
            }
        } else {
            tvPhone?.text = "-"
            tvEmail?.text = "-"
        }

        phoneLayout?.setOnClickListener {
            val number = tvPhone?.text?.toString()?.takeIf { it.isNotBlank() && it != "-" } ?: return@setOnClickListener
            val intent = Intent(Intent.ACTION_DIAL).apply {
                data = Uri.parse("tel:$number")
            }
            startActivity(intent)
        }

        emailLayout?.setOnClickListener {
            val email = tvEmail?.text?.toString()?.takeIf { it.isNotBlank() && it != "-" } ?: return@setOnClickListener
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:$email")
            }
            startActivity(intent)
        }

        chatLayout?.setOnClickListener {
            // 检查登录状态
            val prefs = requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            val token = prefs.getString("user_token", null)
            val userId = token?.let {
                try {
                    com.tiktok.android_app.utils.JwtUtils.getUserIdFromToken(it)
                } catch (e: Exception) {
                    0L
                }
            } ?: 0L

            if (userId <= 0) {
                // 未登录，提示用户
                UnifiedToast.showCenter(requireContext(), "请先登录", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }

            // 检查是否是自己创建的店铺
            if (cachedOwnerId > 0 && userId == cachedOwnerId) {
                UnifiedToast.showCenter(requireContext(), "无法与自己创建的店铺沟通", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }

            // 已登录，打开专用的商家聊天页面（MerchantChatActivity），该页面允许直接发送消息，无需状态限制
            val storeId = (activity as? StoreActivity)?.storeId ?: 0L
            val intent = Intent(requireContext(), MerchantChatActivity::class.java).apply {
                putExtra("storeId", storeId)
            }
            startActivity(intent)
        }
    }
}