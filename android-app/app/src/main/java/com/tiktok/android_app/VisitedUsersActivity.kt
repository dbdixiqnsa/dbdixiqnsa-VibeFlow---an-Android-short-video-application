package com.tiktok.android_app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.adapter.VisitedUserAdapter
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.VideoApiService
import com.tiktok.android_app.network.VisitedUser
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.utils.UnifiedToast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 常访的人页面
 * 显示用户观看历史中访问过的创作者列表，按访问次数从高到低排序
 */
class VisitedUsersActivity : AppCompatActivity() {

    private lateinit var rvVisitedUsers: RecyclerView
    private lateinit var progressBar: ProgressBar
    private lateinit var emptyView: LinearLayout
    private lateinit var btnBack: View

    private lateinit var adapter: VisitedUserAdapter

    private lateinit var apiService: VideoApiService

    companion object {
        fun newIntent(context: android.content.Context): Intent {
            return Intent(context, VisitedUsersActivity::class.java)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_visited_users)

        // 初始化API服务
        apiService = ApiClient.createService(VideoApiService::class.java)

        // 初始化视图
        initViews()

        // 设置RecyclerView
        setupRecyclerView()

        // 设置点击事件
        setupClickListeners()

        // 加载数据
        loadVisitedUsers()
    }

    private fun initViews() {
        btnBack = findViewById(R.id.btnBack)
        rvVisitedUsers = findViewById(R.id.rvVisitedUsers)
        progressBar = findViewById(R.id.progressBar)
        emptyView = findViewById(R.id.emptyView)
    }

    private fun setupRecyclerView() {
        adapter = VisitedUserAdapter(mutableListOf()) { visitedUser ->
            // 点击用户，跳转到用户主页
            val intent = Intent(this, UserProfileActivity::class.java).apply {
                putExtra("userId", visitedUser.userId)
            }
            startActivity(intent)
        }

        rvVisitedUsers.apply {
            layoutManager = LinearLayoutManager(this@VisitedUsersActivity)
            adapter = this@VisitedUsersActivity.adapter
        }
    }

    private fun setupClickListeners() {
        btnBack.setOnClickListener {
            finish()
        }
    }

    private fun loadVisitedUsers() {
        progressBar.visibility = View.VISIBLE
        emptyView.visibility = View.GONE
        rvVisitedUsers.visibility = View.GONE

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    apiService.getVisitedUsers()
                }

                if (response.code == 200 && response.data != null) {
                    val users = response.data.users

                    if (users.isEmpty()) {
                        emptyView.visibility = View.VISIBLE
                        rvVisitedUsers.visibility = View.GONE
                    } else {
                        emptyView.visibility = View.GONE
                        rvVisitedUsers.visibility = View.VISIBLE
                        adapter.setUsers(users)
                    }
                } else {
                    UnifiedToast.showCenter(
                        this@VisitedUsersActivity,
                        response.message ?: "获取常访的人失败",
                        ColorTheme.DARK_TRANSPARENT
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
                UnifiedToast.showCenter(
                    this@VisitedUsersActivity,
                    "加载失败: ${e.message}",
                    ColorTheme.DARK_TRANSPARENT
                )
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }
}
