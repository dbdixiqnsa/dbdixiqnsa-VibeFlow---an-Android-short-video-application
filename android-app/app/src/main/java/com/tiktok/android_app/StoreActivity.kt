package com.tiktok.android_app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.WindowCompat
import android.graphics.Color
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.network.MallApi
import com.tiktok.android_app.network.ApiClient
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ViewGroup
import com.tiktok.android_app.utils.ImageLoader
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.load.resource.bitmap.RoundedCorners
import android.util.TypedValue
import android.widget.ScrollView
import android.util.Log
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.tiktok.android_app.network.WebSocketProvider

class StoreActivity : AppCompatActivity() {

    // Fragment management
    private lateinit var fragmentManager: androidx.fragment.app.FragmentManager
    private lateinit var currentFragment: androidx.fragment.app.Fragment
    private lateinit var homeFragment: HomeFragment
    private lateinit var allProductsFragment: AllProductsFragment
    private lateinit var categoryFragment: CategoryFragment
    private lateinit var contactFragment: ContactFragment
    private val api by lazy { ApiClient.createService(MallApi::class.java) }
    internal var storeId: Long = 0L
    private lateinit var storeName: String
    private var storeSearchBar: LinearLayout? = null
    private var storeTitle: TextView? = null
    private var searchHistoryPopupWindow: android.widget.PopupWindow? = null
    private var lastPopupDismissTimeMs: Long = 0L
    // RecyclerView moved to fragments
    private lateinit var navHome: LinearLayout
    private lateinit var navAll: LinearLayout
    private lateinit var navCategory: LinearLayout
    private lateinit var navContact: LinearLayout
    private var navContactBadge: TextView? = null
    private enum class CurrentPage { HOME, ALL_PRODUCTS, CATEGORIES, CONTACT }
    private var currentPage: CurrentPage = CurrentPage.ALL_PRODUCTS
    // UI components moved to fragments

    // Data management moved to fragments
    // handler and pending runnable for delayed infinite scroll loading (gives "停顿感")
    private val mainHandler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    private var pendingLoadRunnable: Runnable? = null
    // Search input monitoring (when focused, poll text to show/hide history popup)
    private var searchInputMonitorRunnable: Runnable? = null
    private var isMonitoringSearchInput: Boolean = false
    private var storeSearchInput: android.widget.EditText? = null
    private var wasKeyboardVisible: Boolean = false

    data class ProductItem(val id: Long, val title: String, val price: String, val imageUrl: String?, val sales: Long? = null, val createdAt: String? = null)
    data class CategoryItem(val id: Long, val name: String, val type: String = "store", val productCount: Int = 0)
    private var currentSort: String = "comprehensive" // "comprehensive", "sales", "new"
    private var serverPage: Int = 1

    // 计算商品显示价格：优先显示SKU价格，否则显示基础价格
    private fun calculateDisplayPrice(product: com.tiktok.android_app.model.MallProduct): String {
        return try {
            if (!product.skus.isNullOrEmpty()) {
                // 如果存在SKU，优先显示第一个SKU的价格
                "¥${product.skus[0].price}"
            } else {
                // 否则显示基础价格
                "¥${product.basePrice}"
            }
        } catch (e: Exception) {
            // 出错时回退到基础价格
            "¥${product.basePrice}"
        }
    }

    // #region agent log helper
    private fun writeDebugLog(hypothesisId: String, location: String, message: String, data: Map<String, Any?>) {
        try {
            val logFile = java.io.File("c:\\\\Users\\\\16528\\\\Desktop\\\\tiktok-20251022-V1\\\\.cursor\\\\debug.log")
            val obj = org.json.JSONObject()
            obj.put("sessionId", "debug-session")
            obj.put("runId", "run1")
            obj.put("hypothesisId", hypothesisId)
            obj.put("location", location)
            obj.put("message", message)
            obj.put("data", org.json.JSONObject(data))
            obj.put("timestamp", System.currentTimeMillis())
            logFile.appendText(obj.toString() + "\n")
        } catch (_: Exception) {}
    }
    // #endregion

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_store)

        // Initialize FragmentManager and Fragments
        fragmentManager = supportFragmentManager
        homeFragment = HomeFragment()
        allProductsFragment = AllProductsFragment()
        categoryFragment = CategoryFragment()
        contactFragment = ContactFragment()

        storeId = intent.getLongExtra("storeId", 0L)
        storeName = intent.getStringExtra("storeName") ?: ""
        val openContact = intent.getBooleanExtra("openContact", false)
        val openCategory = intent.getBooleanExtra("openCategory", false)
        val openHome = intent.getBooleanExtra("openHome", false)
        val initialCategoryId = intent.getLongExtra("categoryId", 0L)
        val initialCategoryType = intent.getStringExtra("categoryType")

        // make status bar transparent and let content draw behind it; we'll extend the top bar background into the status bar
        try {
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
            window.statusBarColor = Color.TRANSPARENT
            WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = true
        } catch (_: Exception) {}

        // share button binding (top-right)
        try {
            val shareBtn = findViewById<ImageView>(R.id.storeShareBtn)
            shareBtn?.setOnClickListener {
                try {
                    val shareIntent = Intent(Intent.ACTION_SEND)
                    shareIntent.type = "text/plain"
                    val shareText = if (storeName.isNotBlank()) "给你推荐店铺：$storeName" else "给你推荐一个好店"
                    shareIntent.putExtra(Intent.EXTRA_TEXT, shareText)
                    startActivity(Intent.createChooser(shareIntent, "分享店铺"))
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}

        // Header components moved to fragments

        // adjust top bar padding so its background extends into the transparent status bar
        try {
            val topBar = findViewById<LinearLayout>(R.id.topBarContainer)
            val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
            val statusBarHeight = if (resId > 0) resources.getDimensionPixelSize(resId) else 0
            // Only add the status bar inset: keep the internal content (search box) vertically centered
            topBar.setPadding(topBar.paddingLeft, statusBarHeight, topBar.paddingRight, topBar.paddingBottom)
            // Ensure topBar is tall enough to include the status bar + its normal content height (48dp)
            topBar.minimumHeight = statusBarHeight + dpToPx(48)
            // If topBar had an explicit layout_marginTop in XML, remove it to avoid extra offset (handled in layout)
            try {
                val lp = topBar.layoutParams as? LinearLayout.LayoutParams
                lp?.topMargin = 0
                topBar.layoutParams = lp
            } catch (_: Exception) {}
        } catch (_: Exception) {}
        // Header text setting moved to fragments

        // Header logo/desc setting moved to fragments

        // UI components moved to fragments
        // top bar controls
        try {
            storeSearchBar = findViewById(R.id.storeSearchBar)
            storeTitle = findViewById(R.id.storeTitle)
        } catch (_: Exception) {}
        try {
            // make search interactive: open a dialog to input query and show results in AllProductsFragment
            val searchInput = findViewById<android.widget.EditText>(R.id.storeSearchInput)
            val searchBarView = findViewById<View>(R.id.storeSearchBar)
            val searchLabel = findViewById<TextView>(R.id.storeSearchLabel)
            searchInput?.setOnClickListener {
                try {
                    // show keyboard
                    searchInput.requestFocus()
                    val imm = getSystemService(INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                    imm?.showSoftInput(searchInput, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
                    // If popup already showing, keep it. Otherwise delay show slightly to avoid dismissal race.
                    if (searchHistoryPopupWindow?.isShowing == true) {
                        // do nothing - keep it visible
                    } else {
                        // delay slightly to let keyboard/layout stabilize before showing popup
                        searchInput.postDelayed({ try { showSearchHistoryPopup(searchInput) } catch (_: Exception) {} }, 200)
                    }
                } catch (_: Exception) {}
            }
            // Start/stop monitoring input while it's focused so we can show/hide history dynamically.
            searchInput?.setOnFocusChangeListener { v, hasFocus ->
                try {
                    if (hasFocus) {
                        startSearchInputMonitoring(searchInput)
                    } else {
                        stopSearchInputMonitoring()
                    }
                } catch (_: Exception) {}
            }
            // keep a strong reference for keyboard-visibility detection
            storeSearchInput = searchInput
            // detect keyboard show/hide using global layout; when keyboard is hidden, clear focus
            try {
                val rootView = window.decorView.rootView
                rootView.viewTreeObserver.addOnGlobalLayoutListener(object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
                    override fun onGlobalLayout() {
                        try {
                            val r = android.graphics.Rect()
                            rootView.getWindowVisibleDisplayFrame(r)
                            val screenHeight = rootView.height
                            val keypadHeight = screenHeight - r.bottom
                            val isKeyboardNowVisible = keypadHeight > screenHeight * 0.15
                            if (!isKeyboardNowVisible && wasKeyboardVisible) {
                                try {
                                    storeSearchInput?.clearFocus()
                                    stopSearchInputMonitoring()
                                } catch (_: Exception) {}
                            }
                            wasKeyboardVisible = isKeyboardNowVisible
                        } catch (_: Exception) {}
                    }
                })
            } catch (_: Exception) {}
            // handle IME actionSearch
            searchInput?.setOnEditorActionListener { v, actionId, _ ->
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                    try {
                        val q = v.text?.toString() ?: ""
                        if (q.isNotBlank()) {
                            saveSearchHistory(q)
                            setNavSelected(navAll)
                            switchToFragment(allProductsFragment)
                            (allProductsFragment as? AllProductsFragment)?.performSearch(q)
                        }
                    } catch (_: Exception) {}
                    true
                } else false
            }
            // if input cleared, reset product list
            try {
                searchInput.addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: android.text.Editable?) {
                        try {
                            val txt = s?.toString() ?: ""
                            if (txt.isBlank()) {
                                // restore default product list
                                setNavSelected(navAll)
                                switchToFragment(allProductsFragment)
                                (allProductsFragment as? AllProductsFragment)?.resetToDefault()
                            }
                        } catch (_: Exception) {}
                    }
                })
            } catch (_: Exception) {}
            // also support clicking the right-side search label
            try {
                searchLabel?.setOnClickListener {
                    try {
                        val q = searchInput?.text?.toString() ?: ""
                        if (q.isNotBlank()) {
                            saveSearchHistory(q)
                            setNavSelected(navAll)
                            switchToFragment(allProductsFragment)
                            (allProductsFragment as? AllProductsFragment)?.performSearch(q)
                        } else {
                            // if empty, focus input and show keyboard
                            searchInput?.requestFocus()
                            val imm = getSystemService(INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                            imm?.showSoftInput(searchInput, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
                            showSearchHistoryPopup(searchInput!!)
                        }
                    } catch (_: Exception) {}
                }
            } catch (_: Exception) {}
        } catch (_: Exception) {}

        // bottom nav
        navHome = findViewById(R.id.nav_home)
        navAll = findViewById(R.id.nav_all)
        navCategory = findViewById(R.id.nav_category)
        navContact = findViewById(R.id.nav_contact)
        navContactBadge = findViewById(R.id.nav_contact_badge)

        // Register local broadcast to update contact badge when messages read/update
        try {
            val filter = android.content.IntentFilter().apply { 
                addAction("com.tiktok.MESSAGES_READ_UPDATE")
                addAction("com.tiktok.NEW_MESSAGE_ARRIVED")
            }
            LocalBroadcastManager.getInstance(this).registerReceiver(contactBadgeReceiver, filter)
        } catch (_: Exception) {}
        // populate initial badge
        try { refreshContactNavBadge() } catch (_: Exception) {}


        // default select All products and show the fragment
        // If openContact flag is set, directly switch to contact page
        if (openContact) {
            setNavSelected(navContact)
            currentPage = CurrentPage.CONTACT
            switchToFragment(contactFragment)
        } else if (openCategory) {
            // If openCategory flag is set, directly switch to category page
            setNavSelected(navCategory)
            currentPage = CurrentPage.CATEGORIES
            switchToFragment(categoryFragment)
            // Set initial category if provided
            if (initialCategoryId != null && initialCategoryId > 0) {
                categoryFragment.setInitialCategory(initialCategoryId, initialCategoryType)
            }
        } else if (openHome) {
            // If openHome flag is set, directly switch to home page
            setNavSelected(navHome)
            currentPage = CurrentPage.HOME
            switchToFragment(homeFragment)
        } else {
            setNavSelected(navAll)
            currentPage = CurrentPage.ALL_PRODUCTS
            switchToFragment(allProductsFragment)
        }

        navHome.setOnClickListener {
            setNavSelected(navHome)
            switchToFragment(homeFragment)
        }
        navAll.setOnClickListener {
            setNavSelected(navAll)
            switchToFragment(allProductsFragment)
        }
        navCategory.setOnClickListener {
            setNavSelected(navCategory)
            switchToFragment(categoryFragment)
        }
        navContact.setOnClickListener {
            setNavSelected(navContact)
            switchToFragment(contactFragment)
        }

        // Infinite scroll moved to fragments

        // Sorting tabs moved to fragments
    }

        private val contactBadgeReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            try {
                val action = intent?.action
                if (action == "com.tiktok.MESSAGES_READ_UPDATE") {
                    Log.d("StoreActivity", "contactBadgeReceiver: received MESSAGES_READ_UPDATE intent=${intent.extras}")
                    try { refreshContactNavBadge() } catch (_: Exception) {}
                    return
                }
                if (action == "com.tiktok.NEW_MESSAGE_ARRIVED") {
                    Log.d("StoreActivity", "contactBadgeReceiver: received NEW_MESSAGE_ARRIVED intent=${intent.extras}")
                    // New message arrived - refresh badge (lightweight)
                    try { refreshContactNavBadge() } catch (_: Exception) {}
                    return
                }
                if (action == "com.tiktok.MESSAGE_PAGE_UPDATE") {
                    Log.d("StoreActivity", "contactBadgeReceiver: received MESSAGE_PAGE_UPDATE intent=${intent.extras}")
                    // If payload includes unread counts and identity, use it directly to update badge
                    try {
                        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                        val token = prefs.getString("user_token", "") ?: ""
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
                            runOnUiThread {
                                try {
                                    if (badgeValue > 0) {
                                        navContactBadge?.visibility = View.VISIBLE
                                        navContactBadge?.text = if (badgeValue > 99) "99+" else badgeValue.toString()
                                    } else {
                                        navContactBadge?.visibility = View.GONE
                                    }
                                } catch (_: Exception) {}
                            }
                        } else {
                            // fallback to full refresh
                            try { refreshContactNavBadge() } catch (_: Exception) {}
                        }
                        // Also update feedback badge store (persist count and broadcast) so MallFragment can pick it up
                        try {
                            val storeIdLocal = this@StoreActivity.storeId
                            val feedbackCount = when {
                                currentUserId > 0 && merchantUserId == currentUserId && unreadMerchant >= 0 -> unreadMerchant
                                currentUserId > 0 && userId == currentUserId && unreadUser >= 0 -> unreadUser
                                else -> -1
                            }
                            if (storeIdLocal > 0 && feedbackCount >= 0) {
                                val sp = getSharedPreferences("app_prefs", MODE_PRIVATE)
                                sp.edit().putInt("feedback_unread_$storeIdLocal", feedbackCount).apply()
                                val fbIntent = Intent("com.tiktok.FEEDBACK_UNREAD_UPDATE")
                                fbIntent.putExtra("storeId", storeIdLocal)
                                fbIntent.putExtra("feedbackCount", feedbackCount)
                                androidx.localbroadcastmanager.content.LocalBroadcastManager.getInstance(this@StoreActivity).sendBroadcast(fbIntent)
                            }
                        } catch (_: Exception) {}
                    } catch (_: Exception) {
                        try { refreshContactNavBadge() } catch (_: Exception) {}
                    }
                    return
                }
            } catch (_: Exception) {}
        }
    }

    fun refreshContactNavBadge() {
        val sid = storeId
        if (sid <= 0) return
        lifecycleScope.launch {
            try {
                val api = ApiClient.createService(com.tiktok.android_app.network.ChatApiService::class.java)
                val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                val token = prefs.getString("user_token", "") ?: ""
                val currentUserId = if (token.isNotBlank()) com.tiktok.android_app.utils.JwtUtils.getUserIdFromToken(token) ?: 0L else 0L
                if (currentUserId <= 0) return@launch
                Log.d("StoreActivity", "refreshContactNavBadge: currentUserId=$currentUserId storeId=$sid")
                val ownerResp = api.getStoreOwner(sid)
                if (ownerResp.isSuccessful && ownerResp.body()?.data != null) {
                    val owner = ownerResp.body()!!.data!!["ownerUserId"] as? Number
                    val ownerId = owner?.toLong() ?: 0L
                    Log.d("StoreActivity", "refreshContactNavBadge: ownerId=$ownerId")
                    if (ownerId > 0) {
                        val unreadResp = api.getMerchantUnreadCount(currentUserId, ownerId)
                        Log.d("StoreActivity", "refreshContactNavBadge: getMerchantUnreadCount success=${unreadResp.isSuccessful}")
                        if (unreadResp.isSuccessful && unreadResp.body()?.data != null) {
                            val count = unreadResp.body()!!.data!!
                            Log.d("StoreActivity", "refreshContactNavBadge: merchant unread count=$count")
                            runOnUiThread {
                                try {
                                    if (count > 0) {
                                        navContactBadge?.visibility = View.VISIBLE
                                        navContactBadge?.text = if (count > 99) "99+" else count.toString()
                                    } else {
                                        navContactBadge?.visibility = View.GONE
                                    }
                                } catch (_: Exception) {}
                            }
                        } else {
                            Log.w("StoreActivity", "refreshContactNavBadge: unreadResp unsuccessful or empty")
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp.toFloat(), resources.displayMetrics).toInt()
    }
    
    // --- Search history helpers and popup ---
    private fun saveSearchHistoryLocal(key: String, q: String) {
        try {
            val prefs = getSharedPreferences("user_search_history", MODE_PRIVATE)
            val raw = prefs.getString(key, "") ?: ""
            val history = if (raw.isBlank()) mutableListOf<String>() else raw.split("||").toMutableList()
            history.remove(q)
            history.add(0, q)
            val limited = history.take(10)
            prefs.edit().putString(key, limited.joinToString("||")).apply()
        } catch (_: Exception) {}
    }

    private fun loadSearchHistoryLocal(key: String): MutableList<String> {
        return try {
            val prefs = getSharedPreferences("user_search_history", MODE_PRIVATE)
            val raw = prefs.getString(key, "") ?: ""
            if (raw.isBlank()) mutableListOf() else raw.split("||").toMutableList()
        } catch (_: Exception) { mutableListOf() }
    }

    private fun saveSearchHistory(q: String) {
        try {
            val sid = storeId
            val key = "store_history_$sid"
            saveSearchHistoryLocal(key, q)
        } catch (_: Exception) {}
    }

    private fun showSearchHistoryPopup(anchor: android.widget.EditText) {
        try {
            // Do not reopen immediately after recent dismiss
            if (System.currentTimeMillis() - lastPopupDismissTimeMs < 300) return
            // If popup already showing, keep it (do not recreate)
            if (searchHistoryPopupWindow?.isShowing == true) return
            // If anchor or topBar not laid out yet, defer until layout complete
            val topBar = findViewById<View>(R.id.topBarContainer)
            if (anchor.width <= 0 || topBar == null || topBar.height <= 0) {
                anchor.post { try { showSearchHistoryPopup(anchor) } catch (_: Exception) {} }
                return
            }
            val sid = storeId
            val key = "store_history_$sid"
            val history = loadSearchHistoryLocal(key)
            val popupView = layoutInflater.inflate(R.layout.popup_search_history_grid, null)
            val grid = popupView.findViewById<android.widget.GridView>(R.id.searchHistoryGrid)
            val clearBtn = popupView.findViewById<android.widget.ImageView>(R.id.clearHistoryBtn)

            val adapter = android.widget.ArrayAdapter<String>(this, R.layout.item_search_tag, history)
            grid.adapter = adapter
            val emptyView = popupView.findViewById<android.widget.TextView>(R.id.emptyHistoryText)
            if (history.isEmpty()) {
                emptyView.visibility = View.VISIBLE
                grid.visibility = View.GONE
            } else {
                emptyView.visibility = View.GONE
                grid.visibility = View.VISIBLE
            }

            // item click fills input (keep popup open)
            grid.setOnItemClickListener { _, _, pos, _ ->
                try {
                    val v = adapter.getItem(pos) ?: ""
                    anchor.setText(v)
                    anchor.setSelection(v.length)
                } catch (_: Exception) {}
            }

            // clear history
            clearBtn.setOnClickListener {
                try {
                    val prefs = getSharedPreferences("user_search_history", MODE_PRIVATE)
                    prefs.edit().putString(key, "").apply()
                    adapter.clear()
                    adapter.notifyDataSetChanged()
                    // show empty view and hide grid after clearing
                    try {
                        emptyView.visibility = View.VISIBLE
                        grid.visibility = View.GONE
                    } catch (_: Exception) {}
                } catch (_: Exception) {}
            }

            // Show popup as a simple dropdown directly under the search input (no animation)
            // compute desired popup width (wider than anchor, but not exceeding screen minus margin)
            val screenWidth = resources.displayMetrics.widthPixels
            val extra = dpToPx(80)
            val desiredWidth = kotlin.math.min(anchor.width + extra, screenWidth - dpToPx(16))
            val popup = android.widget.PopupWindow(popupView, desiredWidth, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, false)
            popup.isOutsideTouchable = true
            popup.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            // keep reference to prevent immediate recreation and record dismiss time
            searchHistoryPopupWindow = popup
            popup.setOnDismissListener {
                searchHistoryPopupWindow = null
                lastPopupDismissTimeMs = System.currentTimeMillis()
            }
            try {
                // compute topBar bottom and show popup aligned so its top touches the topBar bottom
                val anchorLoc = IntArray(2)
                anchor.getLocationOnScreen(anchorLoc)
                val anchorX = anchorLoc[0]
                val topBar = findViewById<View>(R.id.topBarContainer)
                val topLoc = IntArray(2)
                topBar.getLocationOnScreen(topLoc)
                val topBarBottomY = topLoc[1] + topBar.height
                val rootView = window.decorView.rootView
                // center the popup relative to anchor and show at absolute position (x, y)
                val xOffset = anchorX - (desiredWidth - anchor.width) / 2
                val xPos = xOffset.coerceAtLeast(dpToPx(8))
                popup.showAtLocation(rootView, android.view.Gravity.NO_GRAVITY, xPos, topBarBottomY)
            } catch (_: Exception) {
                try { popup.showAsDropDown(anchor, 0, 0) } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }

    // Start polling the search input while focused. If input is empty -> show history popup.
    private fun startSearchInputMonitoring(searchInput: android.widget.EditText?) {
        try {
            if (isMonitoringSearchInput) return
            isMonitoringSearchInput = true
            searchInputMonitorRunnable = object : Runnable {
                override fun run() {
                    try {
                        val txt = searchInput?.text?.toString() ?: ""
                        if (txt.isBlank()) {
                            try {
                                searchInput?.let { si ->
                                    if (searchHistoryPopupWindow?.isShowing != true) showSearchHistoryPopup(si)
                                }
                            } catch (_: Exception) {}
                        } else {
                            try { searchHistoryPopupWindow?.dismiss() } catch (_: Exception) {}
                        }
                    } catch (_: Exception) {}
                    if (isMonitoringSearchInput) {
                        mainHandler.postDelayed(this, 200)
                    }
                }
            }
            mainHandler.post(searchInputMonitorRunnable!!)
        } catch (_: Exception) {}
    }

    private fun stopSearchInputMonitoring() {
        try {
            isMonitoringSearchInput = false
            searchInputMonitorRunnable?.let { mainHandler.removeCallbacks(it) }
            searchInputMonitorRunnable = null
        } catch (_: Exception) {}
    }

    private fun setNavSelected(selected: LinearLayout) {
        val all = listOf(navHome, navAll, navCategory, navContact)
        for (v in all) {
            val txt = v.findViewById<TextView>(R.id.nav_text)
            txt.setTextColor(resources.getColor(com.tiktok.android_app.R.color.gray_light))
        }
        val selTxt = selected.findViewById<TextView>(R.id.nav_text)
        selTxt.setTextColor(resources.getColor(com.tiktok.android_app.R.color.red))

        // Update current page
        currentPage = when (selected) {
            navHome -> CurrentPage.HOME
            navAll -> CurrentPage.ALL_PRODUCTS
            navCategory -> CurrentPage.CATEGORIES
            else -> CurrentPage.CONTACT
        }
        // Ensure WebSocket is connected while user navigates these store pages
        try { ensureWebSocketConnected() } catch (_: Exception) {}
        // update top bar visibility/title
        try {
            when (currentPage) {
                CurrentPage.HOME -> {
                    storeSearchBar?.visibility = View.GONE
                    storeTitle?.visibility = View.VISIBLE
                    storeTitle?.text = "首页"
                }
                CurrentPage.ALL_PRODUCTS -> {
                    // keep search bar visible on All Products page
                    storeSearchBar?.visibility = View.VISIBLE
                    storeTitle?.visibility = View.GONE
                }
                CurrentPage.CATEGORIES -> {
                    storeSearchBar?.visibility = View.GONE
                    storeTitle?.visibility = View.VISIBLE
                    storeTitle?.text = "分类"
                }
                CurrentPage.CONTACT -> {
                    storeSearchBar?.visibility = View.GONE
                    storeTitle?.visibility = View.VISIBLE
                    storeTitle?.text = "联系客服"
                }
            }
        } catch (_: Exception) {}
    }

    private fun ensureWebSocketConnected() {
        try {
            val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
            val token = prefs.getString("user_token", "") ?: ""
            val currentUserId = if (!token.isNullOrBlank()) com.tiktok.android_app.utils.JwtUtils.getUserIdFromToken(token) ?: 0L else 0L
            if (currentUserId > 0 && !WebSocketProvider.isConnected()) {
                try { WebSocketProvider.connect(currentUserId, token) } catch (_: Exception) { Log.w("StoreActivity", "WebSocket connect failed") }
            }
        } catch (_: Exception) {}
    }

    private fun switchToFragment(fragment: androidx.fragment.app.Fragment) {
        val transaction = fragmentManager.beginTransaction()

        // Hide current fragment if it exists
        if (::currentFragment.isInitialized) {
            transaction.hide(currentFragment)
        }

        // Check if fragment is already added
        val fragmentTag = fragment::class.java.simpleName
        val existingFragment = fragmentManager.findFragmentByTag(fragmentTag)

        if (existingFragment != null) {
            // Fragment already exists, just show it
            transaction.show(existingFragment)
        } else {
            // Fragment doesn't exist, add it
            transaction.add(R.id.fragmentContainer, fragment, fragmentTag)
        }

        transaction.commit()
        currentFragment = fragment
    }


    private fun loadNextPage() {
        // Product loading moved to fragments
        serverPage += 1
    }

    private fun loadAllProductsForStore() {
        // Product loading moved to AllProductsFragment
        serverPage = 1
    }

    private fun applySortAndReset() {
        // Sorting functionality moved to fragments
        serverPage = 1
    }

    // --- Ranking view support ---
    private fun loadRankingLists() {
        // Ranking lists moved to HomeFragment
    }
}