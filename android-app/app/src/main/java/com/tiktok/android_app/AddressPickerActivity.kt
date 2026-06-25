package com.tiktok.android_app

import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.content.Intent
import android.app.Activity
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.fragment.app.Fragment
import com.google.android.material.tabs.TabLayout
import com.tiktok.android_app.fragments.MapSelectFragment
import com.tiktok.android_app.fragments.LightRegionSelectFragment

/**
 * AddressPickerActivity hosts two tabs: 地图选址 and 地区选址.
 * It returns selected address via setResult to the caller.
 * 使用点击切换，不再支持滑动切换。
 */
class AddressPickerActivity : AppCompatActivity() {

    private lateinit var locationHelper: LocationHelper
    private var currentCity: String = ""

    private lateinit var cityContainer: FrameLayout
    private lateinit var tvCurrentCity: TextView
    private lateinit var progressCity: ProgressBar
    private lateinit var fragmentContainer: FrameLayout
    private lateinit var tabLayout: TabLayout

    private var currentTabPosition = 0 // 0 = 地图选址, 1 = 地区选址
    private var mapSelectFragment: MapSelectFragment? = null
    private var regionSelectFragment: LightRegionSelectFragment? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_address_picker)

        // 设置状态栏图标为黑色（浅色模式）
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)

        // 兼容方式设置状态栏图标为黑色
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.setSystemBarsAppearance(
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }

        // 初始化定位帮助类
        locationHelper = LocationHelper(this)

        // 初始化视图
        cityContainer = findViewById(R.id.city_container)
        tvCurrentCity = findViewById(R.id.tv_current_city)
        progressCity = findViewById(R.id.progress_city)
        fragmentContainer = findViewById(R.id.fragment_container)
        tabLayout = findViewById(R.id.address_tabs)

        // Back button
        try {
            val back = findViewById<View>(R.id.address_back)
            back.setOnClickListener { finish() }
        } catch (_: Exception) {}

        // 设置 TabLayout 点击切换
        setupTabLayout()

        // 初始化 Fragment
        initFragments()

        // Optional: wire search box (no-op placeholder)
        try {
            val search = findViewById<android.widget.EditText>(R.id.address_search)
            search.isFocusable = true
        } catch (_: Exception) {}

        // 获取当前城市（使用IP定位，无需权限）
        fetchCurrentCity()
    }

    override fun onBackPressed() {
        // 如果当前是地区选址Tab，尝试让Fragment处理返回
        if (currentTabPosition == 1) {
            val fragment = supportFragmentManager.findFragmentById(R.id.fragment_container)
            if (fragment is LightRegionSelectFragment) {
                if (fragment.goBack()) {
                    // Fragment处理了返回（返回上一级）
                    return
                }
            }
        }
        super.onBackPressed()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        // 处理从地区选择返回的结果
        if (requestCode == 2001 && resultCode == android.app.Activity.RESULT_OK) {
            val location = data?.getStringExtra("location") ?: ""
            val province = data?.getStringExtra("province") ?: ""
            val city = data?.getStringExtra("city") ?: ""
            val district = data?.getStringExtra("district") ?: ""

            if (location.isNotEmpty()) {
                // 返回结果给调用方
                val resultIntent = Intent().apply {
                    putExtra("address_text", location)
                    putExtra("address_detail", "")
                    putExtra("province", province)
                    putExtra("city", city)
                    putExtra("district", district)
                }
                setResult(android.app.Activity.RESULT_OK, resultIntent)
                finish()
            }
        }
    }

    /**
     * 设置 TabLayout 点击切换
     */
    private fun setupTabLayout() {
        // 添加 Tab 并设置文字
        tabLayout.addTab(tabLayout.newTab().setText("地图选址"))
        tabLayout.addTab(tabLayout.newTab().setText("地区选址"))

        // 设置点击切换
        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                val position = tab?.position ?: 0
                if (position != currentTabPosition) {
                    switchTab(position)
                }
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        // 默认选中第一个 Tab
        tabLayout.getTabAt(0)?.select()
    }

    /**
     * 切换 Tab
     */
    private fun switchTab(position: Int) {
        currentTabPosition = position
        updateTabSelection()

        // 根据tab显示或隐藏搜索框
        val searchLayout = findViewById<View>(R.id.search_layout)
        if (searchLayout != null) {
            searchLayout.visibility = if (position == 0) View.VISIBLE else View.GONE
        }

        // 调整fragment_container的topMargin
        val params = fragmentContainer.layoutParams as androidx.coordinatorlayout.widget.CoordinatorLayout.LayoutParams
        // 地图选址时显示搜索框(112dp)，地区选址时隐藏搜索框(约70dp = 48dp header + status bar + extra spacing)
        params.topMargin = if (position == 0) dpToPx(112) else dpToPx(70)
        fragmentContainer.layoutParams = params

        val fragment = getFragmentForPosition(position)
        showFragment(fragment)
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    /**
     * 更新 Tab 选中状态
     */
    private fun updateTabSelection() {
        for (i in 0 until tabLayout.tabCount) {
            val tab = tabLayout.getTabAt(i)
            tab?.view?.isSelected = (i == currentTabPosition)
        }
    }

    /**
     * 初始化 Fragment
     */
    private fun initFragments() {
        mapSelectFragment = MapSelectFragment()
        regionSelectFragment = LightRegionSelectFragment()

        // 显示第一个 fragment
        showFragment(mapSelectFragment)
    }

    /**
     * 显示指定 Fragment
     */
    private fun showFragment(fragment: Fragment?) {
        if (fragment == null) return

        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
    }

    /**
     * 根据位置获取 Fragment
     */
    private fun getFragmentForPosition(position: Int): Fragment? {
        return when (position) {
            0 -> mapSelectFragment
            1 -> regionSelectFragment
            else -> null
        }
    }

    /**
     * 显示加载状态
     */
    private fun showLoading() {
        tvCurrentCity.text = ""
        tvCurrentCity.isClickable = false
        progressCity.visibility = View.VISIBLE
    }

    /**
     * 显示城市名称
     */
    private fun showCity(city: String) {
        currentCity = city
        tvCurrentCity.text = city
        tvCurrentCity.isClickable = false
        progressCity.visibility = View.GONE
    }

    /**
     * 显示加载失败（可点击重试）
     */
    private fun showLoadFailed(message: String = "加载失败") {
        tvCurrentCity.text = message
        tvCurrentCity.isClickable = true
        progressCity.visibility = View.GONE

        // 设置点击事件重新加载
        tvCurrentCity.setOnClickListener {
            fetchCurrentCity()
        }
    }

    /**
     * 获取当前城市并显示（优先使用GPS缓存）
     */
    private fun fetchCurrentCity() {
        showLoading()

        // 优先使用GPS缓存获取城市
        locationHelper.getCurrentCityByGPSCache(object : LocationHelper.LocationCallback {
            override fun onLocationSuccess(city: String) {
                runOnUiThread {
                    showCity(city)
                }
            }

            override fun onLocationFailed(error: String) {
                runOnUiThread {
                    showLoadFailed(error)
                }
            }
        })
    }
}
