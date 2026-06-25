package com.tiktok.android_app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.EditText
import android.widget.TextView
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.network.UserUpdateRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 修改简介页面（样式与修改名字页面一致）
 */
class ModifySignatureActivity : AppCompatActivity() {

    private lateinit var btnBack: TextView
    private lateinit var btnSave: TextView
    private lateinit var etSignature: EditText
    private lateinit var tvCount: TextView
    private lateinit var progressOverlay: View
    private lateinit var progressSaving: View
    private lateinit var btnClearSignature: TextView
    private lateinit var tvWarning: TextView

    // 敏感词列表
    private var sensitiveWords: List<String> = emptyList()
    private var isSensitiveWordsLoaded = false
    // 当前输入中的敏感词
    private var currentSensitiveWords: MutableList<String> = mutableListOf()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_modify_signature)

        btnBack = findViewById(R.id.btnBackModifySignature)
        btnSave = findViewById(R.id.btnSaveModifySignature)
        etSignature = findViewById(R.id.etSignatureModify)
        tvCount = findViewById(R.id.tvSignatureCount)
        progressOverlay = findViewById(R.id.progressOverlaySignature)
        progressSaving = findViewById(R.id.progressSavingSignature)
        btnClearSignature = findViewById(R.id.btnClearSignature)
        tvWarning = findViewById(R.id.tvWarningSignature)

        val initial = intent.getStringExtra("signature") ?: ""
        // 预填当前简介文本
        etSignature.setText(initial)
        etSignature.setSelection(initial.length)
        val initialLen = initial.length
        tvCount.text = "$initialLen/150"
        btnClearSignature.visibility = if (initialLen > 0) View.VISIBLE else View.GONE

        // 加载敏感词列表
        loadSensitiveWords()

        btnBack.setOnClickListener { finish() }

        etSignature.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val len = s?.length ?: 0
                tvCount.text = "$len/150"
                btnClearSignature.visibility = if (len > 0) View.VISIBLE else View.GONE
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        btnClearSignature.setOnClickListener { 
            etSignature.setText("") 
            currentSensitiveWords.clear()
            tvWarning.visibility = View.GONE
        }

        btnSave.setOnClickListener {
            val newSignature = etSignature.text.toString().trim()

            // 先用本地敏感词列表检查（如果已加载）
            if (isSensitiveWordsLoaded && sensitiveWords.isNotEmpty()) {
                val foundWords = mutableListOf<String>()
                for (word in sensitiveWords) {
                    if (word.isNotBlank() && newSignature.contains(word)) {
                        foundWords.add(word)
                    }
                }
                if (foundWords.isNotEmpty()) {
                    currentSensitiveWords.clear()
                    currentSensitiveWords.addAll(foundWords)
                    highlightSensitiveWords(newSignature, foundWords)
                    // 输入框已标红，不再弹窗提示
                    return@setOnClickListener
                }
            }

            // 本地检测通过，发送到后端验证
            // 显示加载动画并禁用交互
            progressOverlay.visibility = View.VISIBLE
            btnSave.isEnabled = false
            etSignature.isEnabled = false

            lifecycleScope.launch {
                try {
                    val api = ApiClient.createService(UserApiService::class.java)
                    val request = UserUpdateRequest(signature = newSignature)
                    val response = withContext(Dispatchers.IO) { api.updateProfile(request) }

                    // 检查HTTP响应是否成功
                    if (response.isSuccessful) {
                        val body = response.body()
                        if (body?.code == 200) {
                            setResult(Activity.RESULT_OK, Intent().apply { putExtra("signature", newSignature) })
                            finish()
                            return@launch
                        }
                        // 有body但code不是200，显示错误消息
                        val errorMsg = body?.message ?: "保存失败"
                        UnifiedToast.showCenter(this@ModifySignatureActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                    } else {
                        // HTTP状态码不是2xx，尝试从errorBody获取错误消息
                        var errorMsg = "保存失败"
                        var sensitiveWords: List<String> = emptyList()
                        try {
                            val errorBody = response.errorBody()
                            if (errorBody != null) {
                                val errorText = errorBody.string()
                                // 尝试解析JSON中的message字段
                                val regex = "\"message\"\\s*:\\s*\"([^\"]*)\"".toRegex()
                                val match = regex.find(errorText)
                                if (match != null) {
                                    errorMsg = match.groupValues[1]
                                    // 提取敏感词：格式为 "个人简介包含敏感词: 诈骗, 毒品"
                                    val sensitiveRegex = "包含敏感词[:：]\\s*(.+)".toRegex()
                                    val sensitiveMatch = sensitiveRegex.find(errorMsg)
                                    if (sensitiveMatch != null) {
                                        // 支持多个敏感词用逗号分隔
                                        sensitiveWords = sensitiveMatch.groupValues[1]
                                            .split(",")
                                            .map { it.trim() }
                                            .filter { it.isNotEmpty() }
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            // 解析失败，使用默认消息
                        }
                        // 如果后端返回了敏感词，在输入框中高亮显示
                        if (sensitiveWords.isNotEmpty()) {
                            currentSensitiveWords.clear()
                            currentSensitiveWords.addAll(sensitiveWords)
                            // 传入后端返回的所有敏感词进行高亮
                            highlightSensitiveWords(etSignature.text.toString(), sensitiveWords)
                            // 输入框已标红，不再弹窗提示
                        } else {
                            UnifiedToast.showCenter(this@ModifySignatureActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                        }
                    }
                } catch (e: Exception) {
                    UnifiedToast.showCenter(this@ModifySignatureActivity, "网络或服务器错误：${e.message}", ColorTheme.DARK_TRANSPARENT)
                } finally {
                    progressOverlay.visibility = View.GONE
                    btnSave.isEnabled = true
                    etSignature.isEnabled = true
                }
            }
        }
    }

    /**
     * 加载敏感词列表
     */
    private fun loadSensitiveWords() {
        lifecycleScope.launch {
            try {
                val api = ApiClient.createService(UserApiService::class.java)
                val response = withContext(Dispatchers.IO) { api.getSensitiveWords() }
                if (response.isSuccessful && response.body()?.code == 200) {
                    sensitiveWords = response.body()?.data ?: emptyList()
                    isSensitiveWordsLoaded = true

                    // 如果已经有输入内容，立即检测
                    val currentText = etSignature.text?.toString() ?: ""
                    if (currentText.isNotEmpty()) {
                        highlightSensitiveWords(currentText)
                    }
                }
            } catch (e: Exception) {
                // 静默失败，使用空列表
                isSensitiveWordsLoaded = true
            }
        }
    }

    /**
     * 高亮敏感词（使用本地敏感词列表）
     */
    private fun highlightSensitiveWords(text: String) {
        highlightSensitiveWords(text, sensitiveWords)
    }

    /**
     * 高亮敏感词（使用指定的敏感词列表）
     */
    private fun highlightSensitiveWords(text: String, wordsToHighlight: List<String>) {
        currentSensitiveWords.clear()

        if (text.isEmpty()) {
            tvWarning.visibility = View.GONE
            return
        }

        // 获取 EditText 的 Editable 文本
        val editable = etSignature.text
        if (editable == null || editable.isEmpty()) {
            return
        }

        // 清除之前的所有高亮
        val colorSpans = editable.getSpans(0, editable.length, ForegroundColorSpan::class.java)
        for (span in colorSpans) {
            editable.removeSpan(span)
        }

        val redColor = Color.parseColor("#FF4D4D") // 红色
        val textStr = text.ifEmpty { editable.toString() }

        // 检测并高亮敏感词 - 收集所有需要高亮的位置
        val wordList = if (wordsToHighlight.isNotEmpty()) wordsToHighlight else sensitiveWords

        // 收集所有需要高亮的位置范围
        val highlightRanges = mutableListOf<Pair<Int, Int>>()

        for (word in wordList) {
            if (word.isNotBlank()) {
                var startIndex = 0
                while (startIndex < textStr.length) {
                    val index = textStr.indexOf(word, startIndex)
                    if (index == -1) break
                    highlightRanges.add(Pair(index, index + word.length))

                    if (!currentSensitiveWords.contains(word)) {
                        currentSensitiveWords.add(word)
                    }
                    startIndex = index + word.length
                }
            }
        }

        // 按起始位置排序
        highlightRanges.sortBy { it.first }

        // 应用高亮 - 使用 Spannable.SPAN_PARAGRAPH 避免覆盖
        for (range in highlightRanges) {
            editable.setSpan(
                ForegroundColorSpan(redColor),
                range.first,
                range.second,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }

        // 保持光标位置在文本末尾
        if (editable.isNotEmpty()) {
            etSignature.setSelection(editable.length)
        }

        // 显示警告
        if (currentSensitiveWords.isNotEmpty()) {
            tvWarning.visibility = View.VISIBLE
            tvWarning.text = "内容存在敏感词，请更换红色文本"
        } else {
            tvWarning.visibility = View.GONE
        }
    }
}