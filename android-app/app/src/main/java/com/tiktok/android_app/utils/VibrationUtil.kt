package com.tiktok.android_app.utils

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log

/**
 * 文件名: VibrationUtil.kt
 * 描述: 封装手机震动功能，支持不同Android版本的震动方法
 * 仿照教程实现：Android实现手机震动方法项目详细介绍
 */
object VibrationUtil {

    private const val TAG = "VibrationUtil"

    /**
     * 执行一次性震动，震动时长为milliseconds毫秒，幅度使用默认幅度
     *
     * @param context      应用上下文
     * @param milliseconds 震动时长，单位毫秒
     */
    fun vibrateOnce(context: Context, milliseconds: Long) {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        if (vibrator == null) {
            Log.e(TAG, "设备不支持震动")
            return
        }

        // 判断系统版本，选择合适的震动方法
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // 使用VibrationEffect创建单次震动效果（默认震动力度）
            val effect = VibrationEffect.createOneShot(milliseconds, VibrationEffect.DEFAULT_AMPLITUDE)
            vibrator.vibrate(effect)
            Log.d(TAG, "执行一次性震动: ${milliseconds}ms (API 26+)")
        } else {
            // 旧版使用直接传入震动时长
            @Suppress("DEPRECATION")
            vibrator.vibrate(milliseconds)
            Log.d(TAG, "执行一次性震动: ${milliseconds}ms (旧版API)")
        }
    }

    /**
     * 执行自定义震动模式
     * 该方法通过参数定义震动与休息的时长数组，以及重复索引
     *
     * @param context   应用上下文
     * @param pattern   长度数组，单位毫秒。例如：longArrayOf(0, 200, 100, 300) 表示延时0毫秒开始震动200毫秒，休息100毫秒后震动300毫秒
     * @param repeat    重复模式的索引，-1表示不重复；如果大于或等于0则从该索引开始重复
     */
    fun vibratePattern(context: Context, pattern: LongArray, repeat: Int) {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        if (vibrator == null) {
            Log.e(TAG, "设备不支持震动")
            return
        }

        Log.d(TAG, "设备支持震动: hasVibrator=${vibrator.hasVibrator()}")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // 使用VibrationEffect创建自定义震动模式，amplitudes为null表示均用默认震动力度
            val effect = VibrationEffect.createWaveform(pattern, repeat)
            Log.d(TAG, "调用系统vibrate方法 (API 26+): effect=$effect")
            vibrator.vibrate(effect)
            Log.d(TAG, "执行自定义震动模式: ${pattern.contentToString()}, repeat: $repeat (API 26+)")
        } else {
            @Suppress("DEPRECATION")
            Log.d(TAG, "调用系统vibrate方法 (旧版API): pattern=${pattern.contentToString()}, repeat=$repeat")
            vibrator.vibrate(pattern, repeat)
            Log.d(TAG, "执行自定义震动模式: ${pattern.contentToString()}, repeat: $repeat (旧版API)")
        }
    }

    /**
     * 停止震动
     *
     * @param context 应用上下文
     */
    fun cancelVibration(context: Context) {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        vibrator?.cancel()
        Log.d(TAG, "停止震动")
    }

    /**
     * 扫码成功专用震动反馈
     * 提供双重震动反馈，确保用户能明显感受到
     *
     * @param context 应用上下文
     */
    fun vibrateForScanSuccess(context: Context) {
        Log.d(TAG, "vibrateForScanSuccess called")
        try {
            // 检查设备是否支持震动
            if (!isVibrationSupported(context)) {
                Log.w(TAG, "设备不支持震动功能")
                return
            }

            // 使用更强的自定义模式：长震动-短间隔-长震动
            val pattern = longArrayOf(0, 300, 50, 300) // 立即开始震动300ms，间隔50ms，再震动300ms
            Log.d(TAG, "Calling vibratePattern with pattern: ${pattern.contentToString()}")
            vibratePattern(context, pattern, -1) // -1表示不重复
            Log.d(TAG, "扫码成功震动反馈已触发")
        } catch (e: Exception) {
            Log.e(TAG, "扫码成功震动反馈失败", e)
            // 备选方案：使用简单的一次性强震动
            try {
                vibrateOnce(context, 500)
                Log.d(TAG, "使用备选的一次性强震动")
            } catch (e2: Exception) {
                Log.e(TAG, "备选震动方案也失败", e2)
            }
        }
    }

    /**
     * 检查设备是否支持震动
     *
     * @param context 应用上下文
     * @return true表示支持震动，false表示不支持
     */
    fun isVibrationSupported(context: Context): Boolean {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        return vibrator?.hasVibrator() == true
    }
}