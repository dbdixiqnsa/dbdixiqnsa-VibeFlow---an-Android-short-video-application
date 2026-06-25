package com.tiktok.android_app

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.ImageView

/**
 * 自定义复选框实现，完全控制选中状态和样式显示
 */
class CustomCheckBox @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : ImageView(context, attrs, defStyleAttr) {

    // 选中状态
    var isChecked: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                updateDisplayState()
            }
        }


    init {
        // 设置初始状态为未选中
        updateDisplayState()

        // 设置点击监听
        setOnClickListener {
            toggle()
        }

        // 设置为可点击
        isClickable = true
        isFocusable = true
    }

    /**
     * 切换选中状态
     */
    fun toggle() {
        isChecked = !isChecked
    }


    /**
     * 更新显示状态
     */
    private fun updateDisplayState() {
        setImageResource(
            if (isChecked) {
                R.drawable.checkbox_circle_checked
            } else {
                R.drawable.checkbox_circle_unchecked
            }
        )
    }

}
