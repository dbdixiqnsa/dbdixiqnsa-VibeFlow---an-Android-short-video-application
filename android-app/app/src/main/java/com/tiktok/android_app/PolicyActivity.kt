package com.tiktok.android_app

import android.os.Bundle
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat

class PolicyActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_policy)

        // light status bar icons for light background
        try {
            WindowCompat.setDecorFitsSystemWindows(window, true)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.isAppearanceLightStatusBars = true
        } catch (e: Exception) {}

        // set status bar color to match page background (light)
        try {
            window.statusBarColor = ContextCompat.getColor(this, R.color.light_gray)
        } catch (_: Exception) {}

        val btnBack = findViewById<ImageView>(R.id.btnPolicyBack)
        val tvTitle = findViewById<TextView>(R.id.tvPolicyTitle)
        val tvContent = findViewById<TextView>(R.id.tvPolicyContent)

        val title = intent.getStringExtra("title") ?: ""
        val content = intent.getStringExtra("content") ?: ""

        tvTitle.text = title
        tvContent.text = content

        btnBack.setOnClickListener { finish() }
    }
}


