package com.tiktok.android_app.utils

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.Animation
import android.view.animation.ScaleAnimation
import android.view.animation.TranslateAnimation
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.tiktok.android_app.R

/**
 * 提示类型枚举
 */
enum class ToastType {
    SUCCESS,    // 成功
    ERROR,      // 错误
    WARNING,    // 警告
    INFO,       // 信息
    CUSTOM      // 自定义
}

/**
 * 颜色主题枚举
 */
enum class ColorTheme {
    DEFAULT,    // 默认主题（抖音红）
    BLUE,       // 蓝色主题
    GREEN,      // 绿色主题
    PURPLE,     // 紫色主题
    DARK,       // 深色主题
    LIGHT,      // 浅色主题
    DARK_TRANSPARENT  // 深色透明背景（适合深色页面）
}

/**
 * 统一的提示窗组件
 * 支持多种样式和颜色主题，根据不同页面调整颜色
 */
class UnifiedToast private constructor() {

    companion object {
        // 为兼容不同调用方式，提供嵌套 ColorTheme 枚举（名称与顶层枚举一致）
        enum class ColorTheme {
            DEFAULT,
            BLUE,
            GREEN,
            PURPLE,
            DARK,
            LIGHT,
            DARK_TRANSPARENT
        }

        // 辅助函数：将嵌套 ColorTheme 转为顶层 ColorTheme
        private fun toTopLevelColorTheme(theme: ColorTheme): com.tiktok.android_app.utils.ColorTheme {
            return com.tiktok.android_app.utils.ColorTheme.valueOf(theme.name)
        }

        // 默认显示时长
        private const val DEFAULT_DURATION = 2500L
        private const val SHORT_DURATION = 1500L
        private const val LONG_DURATION = 3500L

        /**
         * 显示成功提示
         */
        fun showSuccess(context: Context, message: String, theme: com.tiktok.android_app.utils.ColorTheme = com.tiktok.android_app.utils.ColorTheme.DEFAULT) {
            show(context, message, ToastType.SUCCESS, theme, DEFAULT_DURATION)
        }

        /**
         * 显示错误提示
         */
        fun showError(context: Context, message: String, theme: com.tiktok.android_app.utils.ColorTheme = com.tiktok.android_app.utils.ColorTheme.DEFAULT) {
            show(context, message, ToastType.ERROR, theme, DEFAULT_DURATION)
        }

        /**
         * 显示警告提示
         */
        fun showWarning(context: Context, message: String, theme: com.tiktok.android_app.utils.ColorTheme = com.tiktok.android_app.utils.ColorTheme.DEFAULT) {
            show(context, message, ToastType.WARNING, theme, DEFAULT_DURATION)
        }

        /**
         * 显示信息提示
         */
        fun showInfo(context: Context, message: String, theme: com.tiktok.android_app.utils.ColorTheme = com.tiktok.android_app.utils.ColorTheme.DEFAULT) {
            show(context, message, ToastType.INFO, theme, DEFAULT_DURATION)
        }

        /**
         * 显示自定义提示
         */
        fun showCustom(context: Context, message: String, theme: com.tiktok.android_app.utils.ColorTheme = com.tiktok.android_app.utils.ColorTheme.DEFAULT, duration: Long = DEFAULT_DURATION) {
            show(context, message, ToastType.CUSTOM, theme, duration)
        }

        // 兼容调用：接收嵌套 ColorTheme 的重载方法（会被项目内部分代码使用）
        fun showSuccess(context: Context, message: String, theme: ColorTheme) {
            showSuccess(context, message, toTopLevelColorTheme(theme))
        }

        fun showError(context: Context, message: String, theme: ColorTheme) {
            showError(context, message, toTopLevelColorTheme(theme))
        }

        fun showWarning(context: Context, message: String, theme: ColorTheme) {
            showWarning(context, message, toTopLevelColorTheme(theme))
        }

        fun showInfo(context: Context, message: String, theme: ColorTheme) {
            showInfo(context, message, toTopLevelColorTheme(theme))
        }

        fun showCustom(context: Context, message: String, theme: ColorTheme, duration: Long = DEFAULT_DURATION) {
            showCustom(context, message, toTopLevelColorTheme(theme), duration)
        }

        /**
         * 兼容调用：居中成功提示（接收嵌套 ColorTheme）
         */
        fun showSuccessCenter(context: Context, message: String, theme: ColorTheme) {
            showSuccessCenter(context, message, toTopLevelColorTheme(theme))
        }

        /**
         * 兼容调用：居中错误提示（接收嵌套 ColorTheme）
         */
        fun showErrorCenter(context: Context, message: String, theme: ColorTheme) {
            showErrorCenter(context, message, toTopLevelColorTheme(theme))
        }

        /**
         * 兼容调用：居中提示（接收嵌套 ColorTheme）
         */
        fun showCenter(context: Context, message: String, theme: ColorTheme) {
            showCenter(context, message, toTopLevelColorTheme(theme))
        }

        /**
         * 核心显示方法
         */
        private fun show(context: Context, message: String, type: ToastType, theme: com.tiktok.android_app.utils.ColorTheme, duration: Long) {
            android.util.Log.d("UnifiedToast", "Showing toast: $message, type: $type, theme: $theme")

            if (context !is Activity || context.isFinishing || context.isDestroyed) {
                // 如果不是Activity上下文，使用系统Toast作为fallback
                android.util.Log.d("UnifiedToast", "Using fallback Toast")
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                return
            }

            // 创建自定义Toast视图
            val toastView = createToastView(context, message, type, theme)
            android.util.Log.d("UnifiedToast", "Created custom toast view")

            // 创建Toast并设置自定义视图
            val toast = Toast(context)
            toast.view = toastView
            toast.setGravity(Gravity.CENTER_HORIZONTAL or Gravity.TOP, 0, 300)
            toast.duration = Toast.LENGTH_SHORT

            // 显示Toast
            android.util.Log.d("UnifiedToast", "Showing custom toast")
            toast.show()

            // 自动隐藏（如果需要自定义时长）
            if (duration != 2500L) { // 如果不是默认时长
                Handler(Looper.getMainLooper()).postDelayed({
                    toast.cancel()
                }, duration)
            }
        }

        /**
         * 居中显示成功提示（使用白色背景布局）
         */
        fun showSuccessCenter(context: Context, message: String, theme: com.tiktok.android_app.utils.ColorTheme = com.tiktok.android_app.utils.ColorTheme.DEFAULT) {
            showCenter(context, message, ToastType.SUCCESS, theme, DEFAULT_DURATION)
        }

        /**
         * 居中显示错误提示（使用白色背景布局）
         */
        fun showErrorCenter(context: Context, message: String, theme: com.tiktok.android_app.utils.ColorTheme = com.tiktok.android_app.utils.ColorTheme.DEFAULT) {
            showCenter(context, message, ToastType.ERROR, theme, DEFAULT_DURATION)
        }

        /**
         * 居中显示提示（使用白色背景布局，默认无图标）
         */
        fun showCenter(context: Context, message: String, theme: com.tiktok.android_app.utils.ColorTheme = com.tiktok.android_app.utils.ColorTheme.DEFAULT) {
            showCenter(context, message, ToastType.INFO, theme, DEFAULT_DURATION)
        }

        /**
         * 居中显示核心方法（使用 toast_center_white.xml 布局）
         */
        private fun showCenter(context: Context, message: String, type: ToastType, theme: com.tiktok.android_app.utils.ColorTheme, duration: Long) {
            if (context !is Activity || context.isFinishing || context.isDestroyed) {
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                return
            }

            // 使用 toast_center_white.xml 布局
            val inflater = LayoutInflater.from(context)
            val toastView = inflater.inflate(R.layout.toast_center_white, null)
            val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
            tv.text = message

            // 根据类型设置背景颜色
            val themeColors = getThemeColors(context, theme)
            // DARK_TRANSPARENT 主题忽略类型，统一使用深色透明背景
            val backgroundColor = if (theme == com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT) {
                themeColors.infoBg
            } else {
                when (type) {
                    ToastType.SUCCESS -> themeColors.successBg
                    ToastType.ERROR -> themeColors.errorBg
                    ToastType.WARNING -> themeColors.warningBg
                    ToastType.INFO -> themeColors.infoBg
                    ToastType.CUSTOM -> themeColors.customBg
                }
            }

            // 设置背景Drawable
            val background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = context.resources.getDimension(R.dimen.toast_corner_radius)
                setColor(backgroundColor)
            }
            tv.background = background

            val toast = Toast(context)
            toast.view = toastView
            toast.duration = Toast.LENGTH_SHORT
            toast.setGravity(Gravity.CENTER, 0, 0)
            toast.show()

            // 自动隐藏
            if (duration != 2500L) {
                Handler(Looper.getMainLooper()).postDelayed({
                    toast.cancel()
                }, duration)
            }
        }

        /**
         * 创建Toast视图
         */
        private fun createToastView(context: Context, message: String, type: ToastType, theme: com.tiktok.android_app.utils.ColorTheme): View {
            val inflater = LayoutInflater.from(context)
            val view = inflater.inflate(R.layout.layout_unified_toast, null)

            // 获取视图组件
            val container = view.findViewById<LinearLayout>(R.id.toast_container)
            val iconView = view.findViewById<ImageView>(R.id.toast_icon)
            val messageView = view.findViewById<TextView>(R.id.toast_message)

            // 设置消息文本
            messageView.text = message

            // 根据类型设置图标和颜色
            val (backgroundColor, iconRes, textColor) = getTypeConfig(context, type, theme)

            // 设置背景
            val background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = context.resources.getDimension(R.dimen.toast_corner_radius)
                setColor(backgroundColor)
                // 添加边框
                setStroke(2, adjustAlpha(backgroundColor, 0.3f))
            }
            container.background = background

            // 设置图标
            if (iconRes != 0) {
                iconView.setImageResource(iconRes)
                iconView.visibility = View.VISIBLE
            } else {
                iconView.visibility = View.GONE
            }

            // 设置文本颜色
            messageView.setTextColor(textColor)

            // 应用动画效果
            applyEnterAnimation(view)

            return view
        }

        /**
         * 获取类型配置（背景色、图标、文本色）
         *
         * 使用 PNG 图标：ic_fail.png / ic_happy.png / ic_neutral.png / ic_ordinary.png / ic_success.png
         */
        private fun getTypeConfig(context: Context, type: ToastType, theme: com.tiktok.android_app.utils.ColorTheme): Triple<Int, Int, Int> {
            val themeColors = getThemeColors(context, theme)

            return when (type) {
                ToastType.SUCCESS -> Triple(
                    themeColors.successBg,
                    // 成功 - 开心图标（PNG）
                    R.drawable.ic_happy,
                    themeColors.textColor
                )
                ToastType.ERROR -> Triple(
                    themeColors.errorBg,
                    // 错误 - 哭泣/失败图标（PNG）
                    R.drawable.ic_fail,
                    themeColors.textColor
                )
                ToastType.WARNING -> Triple(
                    themeColors.warningBg,
                    // 警告 - 激动图标（PNG）
                    R.drawable.ic_ordinary,
                    themeColors.textColor
                )
                ToastType.INFO -> Triple(
                    themeColors.infoBg,
                    // 信息 - 平淡图标（PNG）
                    R.drawable.ic_neutral,
                    themeColors.textColor
                )
                ToastType.CUSTOM -> Triple(
                    themeColors.customBg,
                    // 自定义 - 成功/派对图标（PNG）
                    R.drawable.ic_success,
                    themeColors.textColor
                )
            }
        }

        /**
         * 获取主题颜色配置
         */
        private fun getThemeColors(context: Context, theme: com.tiktok.android_app.utils.ColorTheme): ThemeColors {
            return when (theme) {
                com.tiktok.android_app.utils.ColorTheme.DEFAULT -> ThemeColors(
                    successBg = ContextCompat.getColor(context, R.color.green),
                    errorBg = ContextCompat.getColor(context, R.color.red),
                    warningBg = ContextCompat.getColor(context, R.color.tiktok_pink),
                    infoBg = ContextCompat.getColor(context, R.color.blue),
                    customBg = ContextCompat.getColor(context, R.color.gray),
                    textColor = Color.WHITE
                )
                com.tiktok.android_app.utils.ColorTheme.BLUE -> ThemeColors(
                    successBg = Color.parseColor("#4CAF50"),
                    errorBg = Color.parseColor("#F44336"),
                    warningBg = Color.parseColor("#FF9800"),
                    infoBg = Color.parseColor("#2196F3"),
                    customBg = Color.parseColor("#9E9E9E"),
                    textColor = Color.WHITE
                )
                com.tiktok.android_app.utils.ColorTheme.GREEN -> ThemeColors(
                    successBg = Color.parseColor("#4CAF50"),
                    errorBg = Color.parseColor("#F44336"),
                    warningBg = Color.parseColor("#FF9800"),
                    infoBg = Color.parseColor("#2196F3"),
                    customBg = Color.parseColor("#9E9E9E"),
                    textColor = Color.WHITE
                )
                com.tiktok.android_app.utils.ColorTheme.PURPLE -> ThemeColors(
                    successBg = Color.parseColor("#9C27B0"),
                    errorBg = Color.parseColor("#F44336"),
                    warningBg = Color.parseColor("#FF9800"),
                    infoBg = Color.parseColor("#2196F3"),
                    customBg = Color.parseColor("#9E9E9E"),
                    textColor = Color.WHITE
                )
                com.tiktok.android_app.utils.ColorTheme.DARK -> ThemeColors(
                    successBg = Color.parseColor("#1B5E20"),
                    errorBg = Color.parseColor("#B71C1C"),
                    warningBg = Color.parseColor("#E65100"),
                    infoBg = Color.parseColor("#0D47A1"),
                    customBg = Color.parseColor("#424242"),
                    textColor = Color.WHITE
                )
                com.tiktok.android_app.utils.ColorTheme.LIGHT -> ThemeColors(
                    successBg = Color.parseColor("#E8F5E8"),
                    errorBg = Color.parseColor("#FFEBEE"),
                    warningBg = Color.parseColor("#FFF8E1"),
                    infoBg = Color.parseColor("#E3F2FD"),
                    customBg = Color.parseColor("#F5F5F5"),
                    textColor = Color.BLACK
                )
                com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT -> ThemeColors(
                    successBg = ContextCompat.getColor(context, R.color.white_toast_bg),
                    errorBg = ContextCompat.getColor(context, R.color.white_toast_bg),
                    warningBg = ContextCompat.getColor(context, R.color.white_toast_bg),
                    infoBg = ContextCompat.getColor(context, R.color.white_toast_bg),
                    customBg = ContextCompat.getColor(context, R.color.white_toast_bg),
                    textColor = Color.WHITE
                )
                // 保底
                else -> ThemeColors(
                    successBg = ContextCompat.getColor(context, R.color.green),
                    errorBg = ContextCompat.getColor(context, R.color.red),
                    warningBg = ContextCompat.getColor(context, R.color.tiktok_pink),
                    infoBg = ContextCompat.getColor(context, R.color.blue),
                    customBg = ContextCompat.getColor(context, R.color.gray),
                    textColor = Color.WHITE
                )
            }
        }

        /**
         * 主题颜色数据类
         */
        private data class ThemeColors(
            val successBg: Int,
            val errorBg: Int,
            val warningBg: Int,
            val infoBg: Int,
            val customBg: Int,
            val textColor: Int
        )

        /**
         * 调整颜色透明度
         */
        private fun adjustAlpha(color: Int, factor: Float): Int {
            val alpha = (Color.alpha(color) * factor).toInt()
            val red = Color.red(color)
            val green = Color.green(color)
            val blue = Color.blue(color)
            return Color.argb(alpha, red, green, blue)
        }

        /**
         * 应用进入动画
         */
        private fun applyEnterAnimation(view: View) {
            // 缩放动画
            val scaleAnimation = ScaleAnimation(
                0.8f, 1.0f, 0.8f, 1.0f,
                Animation.RELATIVE_TO_SELF, 0.5f,
                Animation.RELATIVE_TO_SELF, 0.5f
            ).apply {
                duration = 300
                interpolator = AccelerateDecelerateInterpolator()
            }

            // 下滑动画
            val translateAnimation = TranslateAnimation(
                Animation.RELATIVE_TO_PARENT, 0f,
                Animation.RELATIVE_TO_PARENT, 0f,
                Animation.RELATIVE_TO_PARENT, -1f,
                Animation.RELATIVE_TO_PARENT, 0f
            ).apply {
                duration = 400
                interpolator = AccelerateDecelerateInterpolator()
            }

            // 组合动画
            view.startAnimation(scaleAnimation)
            Handler(Looper.getMainLooper()).postDelayed({
                view.startAnimation(translateAnimation)
            }, 150)
        }
    }
}
