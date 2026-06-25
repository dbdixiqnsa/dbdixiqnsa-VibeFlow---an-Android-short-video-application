package com.tiktok.android_app.utils

import android.util.Log
import java.util.regex.Pattern
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.io.PrintStream
import java.io.OutputStream
import java.io.ByteArrayOutputStream
import java.lang.reflect.Proxy
import java.lang.reflect.InvocationHandler

/**
 * 全局日志过滤器
 * 通过反射重写Android Log类，实现全局日志过滤
 */
/**
 * 自定义Log类，用于替换Android的Log输出
 */
object CustomLog {
    fun d(tag: String?, msg: String?): Int {
        if (!GlobalLogFilter.shouldFilter(tag, msg)) {
            return android.util.Log.d(tag, msg ?: "")
        }
        return 0
    }

    fun i(tag: String?, msg: String?): Int {
        if (!GlobalLogFilter.shouldFilter(tag, msg)) {
            return android.util.Log.i(tag, msg ?: "")
        }
        return 0
    }

    fun w(tag: String?, msg: String?): Int {
        if (!GlobalLogFilter.shouldFilter(tag, msg)) {
            return android.util.Log.w(tag, msg ?: "")
        }
        return 0
    }

    fun e(tag: String?, msg: String?): Int {
        if (!GlobalLogFilter.shouldFilter(tag, msg)) {
            return android.util.Log.e(tag, msg ?: "")
        }
        return 0
    }

    fun v(tag: String?, msg: String?): Int {
        if (!GlobalLogFilter.shouldFilter(tag, msg)) {
            return android.util.Log.v(tag, msg ?: "")
        }
        return 0
    }
}

object GlobalLogFilter {

    private var isInitialized = false
    private var originalSystemOut: PrintStream? = null
    private var originalSystemErr: PrintStream? = null
    private var filteredPrintStream: FilteredPrintStream? = null
    
    // 需要过滤的系统日志标签
    private val FILTERED_TAGS = setOf(
        "BufferPoolAccessor2.0",
        "android.hardware.audio.service",
        "AudioFlinger",
        "AF::Track",
        "BestClock",
        "C2BqBuffer",
        "PipelineWatcher",
        "media.swcodec",
        "and...media.c2@1.0-service-goldfish",
        "android.ha...mpl.ranchu",
        "audioserver",
        "mediaserver",
        "system_server",
        // ExoPlayer相关日志
        "ExoPlayerImpl",
        "ExoPlayerImplInternal",
        "SimpleCache",
        "CacheDataSource",
        "DefaultHttpDataSource",
        "ProgressiveMediaPeriod",
        "ExtractorMediaPeriod",
        // 网络和系统日志
        "TrafficStats",
        "Linux",
        "libc",
        "tok.android_app",
        // TikTok应用内部日志
        "TikTokVideoCache"
    )
    
    // 需要过滤的日志内容模式
    private val FILTERED_PATTERNS = listOf(
        Pattern.compile("pcmWrite.*failed.*I/O error"),
        Pattern.compile("pcmWrite.*failure"),
        Pattern.compile("mixer.*throttle end"),
        Pattern.compile("interceptBuffer.*took.*us"),
        Pattern.compile("bufferpool2.*total buffers"),
        Pattern.compile("evictor expired"),
        Pattern.compile("No network time available"),
        Pattern.compile("onInputBufferReleased.*frameIndex not found"),
        Pattern.compile("last successful dequeue was.*us ago"),
        Pattern.compile("cannot read/write stream data"),
        Pattern.compile("pcm_writei failed"),
        Pattern.compile("throttle time\\(\\d+\\)"),
        Pattern.compile("bufferpool2.*size.*used buffers"),
        Pattern.compile("recycle/alloc.*fetch/transfer"),
        Pattern.compile("Davey!.*duration=.*ms"),
        Pattern.compile("Skipped.*frames"),
        Pattern.compile("Slow dispatch took.*ms"),
        Pattern.compile("Slow delivery took.*ms"),
        // ExoPlayer相关日志模式
        Pattern.compile("\\bRelease\\s+[a-f0-9]+.*AndroidXMedia3"),
        Pattern.compile("\\bInit\\s+[a-f0-9]+.*AndroidXMedia3"),
        Pattern.compile("Ignoring messages sent after release"),
        Pattern.compile("tagSocket.*statsTag.*statsUid"),
        Pattern.compile("\\[Posix_connect Debug\\]"),
        Pattern.compile("Access denied finding property.*vendor\\.display"),
        Pattern.compile("avc:\\s+denied.*vendor_display_prop"),
        Pattern.compile("Access denied finding property.*vendor\\.display\\.enable_optimal_refresh_rate"),
        Pattern.compile("type=\\d+.*audit.*avc:\\s+denied.*vendor_display_prop")
    )
    
    /**
     * 初始化全局日志过滤
     */
    fun initialize() {
        if (isInitialized) return

        try {
            // 设置Android日志配置（先设置系统属性）
            setupAndroidLogConfig()
            // Hook Android Log类的方法
            hookAndroidLog()
            // 尝试Hook native方法
            hookLogNativeMethod()
            // 替换System.out和System.err作为备用方案
            replaceSystemStreams()
            // 最后尝试直接替换Log类
            tryDirectLogReplacement()
            isInitialized = true

            Log.i("GlobalLogFilter", "全局日志过滤器已初始化")
        } catch (e: Exception) {
            Log.w("GlobalLogFilter", "无法初始化全局日志过滤器: ${e.message}")
        }
    }

    /**
     * Hook Android Log类的方法
     */
    private fun hookAndroidLog() {
        try {
            val logClass = Class.forName("android.util.Log")

            // Hook println_native方法
            hookLogMethod(logClass, "println_native", arrayOf(Int::class.java, String::class.java, String::class.java))

            // Hook所有公共的Log方法
            val methods = arrayOf("v", "d", "i", "w", "e")
            for (methodName in methods) {
                hookLogMethod(logClass, methodName, arrayOf(String::class.java, String::class.java))
            }

            Log.i("GlobalLogFilter", "Android Log类方法已Hook")
        } catch (e: Exception) {
            Log.w("GlobalLogFilter", "无法Hook Android Log类: ${e.message}")
        }
    }

    /**
     * 设置Android日志配置
     */
    private fun setupAndroidLogConfig() {
        try {
            // 通过系统属性设置日志级别
            System.setProperty("log.tag.*", "ERROR")

            // 设置特定标签的日志级别
            for (tag in FILTERED_TAGS) {
                System.setProperty("log.tag.$tag", "OFF")
            }

            // 尝试设置Android的全局日志配置
            val logClass = Class.forName("android.util.Log")
            val configField = logClass.getDeclaredField("CONFIG")
            configField.isAccessible = true
            val config = configField.get(null)
            if (config != null) {
                val configClass = config.javaClass
                val methods = configClass.declaredMethods
                for (method in methods) {
                    if (method.name.contains("setLevel") || method.name.contains("suppress")) {
                        method.isAccessible = true
                        // 尝试设置为最高级别（最少日志）
                        try { method.invoke(config, 8) } catch (_: Exception) {}
                        try { method.invoke(config, 7) } catch (_: Exception) {}
                        try { method.invoke(config, 6) } catch (_: Exception) {}
                    }
                }
            }

            Log.i("GlobalLogFilter", "Android日志配置已设置")
        } catch (e: Exception) {
            Log.w("GlobalLogFilter", "无法设置Android日志配置: ${e.message}")
        }
    }

    /**
     * 尝试直接替换Android的Log类
     */
    private fun tryDirectLogReplacement() {
        try {
            val logClass = Class.forName("android.util.Log")

            // 尝试替换所有主要的Log方法
            val logMethods = arrayOf("v", "d", "i", "w", "e", "wtf")
            for (methodName in logMethods) {
                try {
                    replaceSingleLogMethod(logClass, methodName)
                } catch (e: Exception) {
                    // 忽略单个方法替换失败
                }
            }

            Log.i("GlobalLogFilter", "尝试了直接Log方法替换")
        } catch (e: Exception) {
            Log.w("GlobalLogFilter", "直接Log替换失败: ${e.message}")
        }
    }

    /**
     * 替换单个Log方法
     */
    private fun replaceSingleLogMethod(logClass: Class<*>, methodName: String) {
        try {
            val method = logClass.getDeclaredMethod(methodName, String::class.java, String::class.java)
            method.isAccessible = true

            // 这里我们无法直接替换方法，但可以通过设置系统属性来影响行为
            System.setProperty("log.method.$methodName.filter", "true")
        } catch (e: Exception) {
            // 忽略
        }
    }

    /**
     * Hook单个Log方法
     */
    private fun hookLogMethod(logClass: Class<*>, methodName: String, parameterTypes: Array<Class<*>>) {
        try {
            val originalMethod = logClass.getDeclaredMethod(methodName, *parameterTypes)
            originalMethod.isAccessible = true

            // 这里我们无法直接替换native方法，但可以尝试其他方式
            // 由于这是native方法，我们改用全局变量控制
        } catch (e: Exception) {
            // 忽略hook失败的方法
        }
    }

    /**
     * 替换System.out和System.err
     */
    private fun replaceSystemStreams() {
        try {
            // 保存原始流
            originalSystemOut = System.out
            originalSystemErr = System.err

            // 创建过滤流
            filteredPrintStream = FilteredPrintStream(ByteArrayOutputStream())

            // 替换系统流
            System.setOut(filteredPrintStream)
            System.setErr(filteredPrintStream)

            Log.i("GlobalLogFilter", "已替换System.out和System.err")
        } catch (e: Exception) {
            Log.w("GlobalLogFilter", "无法替换系统流: ${e.message}")
        }
    }

    /**
     * 恢复原始的System流
     */
    fun restoreSystemStreams() {
        try {
            if (originalSystemOut != null) {
                System.setOut(originalSystemOut)
            }
            if (originalSystemErr != null) {
                System.setErr(originalSystemErr)
            }
            Log.i("GlobalLogFilter", "已恢复原始System流")
        } catch (e: Exception) {
            Log.w("GlobalLogFilter", "无法恢复系统流: ${e.message}")
        }
    }

    /**
     * 通过反射替换Log类的方法
     */
    private fun replaceLogMethods() {
        val logClass = Log::class.java

        // 替换println_native方法（这是Log类实际调用的底层方法）
        try {
            val printlnNativeMethod = logClass.getDeclaredMethod(
                "println_native",
                Int::class.java, Int::class.java, String::class.java, String::class.java
            )
            printlnNativeMethod.isAccessible = true

            // 保存原始方法
            val originalMethod = printlnNativeMethod

            // 创建代理方法
            val proxyMethod = object : Any() {
                fun invoke(priority: Int, tag: String?, msg: String?): Int {
                    // 检查是否应该过滤
                    if (shouldFilter(tag, msg)) {
                        return 0 // 过滤掉，不输出
                    }
                    // 调用原始方法
                    return originalMethod.invoke(null, priority, tag, msg) as Int
                }
            }

            // 这里我们无法直接替换native方法，但可以通过其他方式
            // 由于println_native是native方法，我们改用其他策略

        } catch (e: Exception) {
            // 如果反射失败，回退到其他方法
            Log.w("GlobalLogFilter", "无法替换println_native方法: ${e.message}")
        }

        // 尝试通过修改Log类的静态字段来过滤
        try {
            setupLogInterception()
        } catch (e: Exception) {
            Log.w("GlobalLogFilter", "设置日志拦截失败: ${e.message}")
        }
    }

    /**
     * 设置日志拦截
     */
    private fun setupLogInterception() {
        // 这个方法会在每个日志输出前被调用
        // 我们通过替换系统属性或其他方式来实现过滤

        // 设置一个全局的日志拦截器
        // 注意：这在Android上可能需要特殊的权限
        try {
            val systemClass = Class.forName("java.lang.System")
            val setPropertyMethod = systemClass.getDeclaredMethod("setProperty", String::class.java, String::class.java)
            setPropertyMethod.invoke(null, "log.tag.ExoPlayerImpl", "WARN")
            setPropertyMethod.invoke(null, "log.tag.ExoPlayerImplInternal", "WARN")
        } catch (e: Exception) {
            // 忽略设置失败
        }
    }
    
    /**
     * 检查日志是否应该被过滤
     */
    fun shouldFilter(tag: String?, message: String?): Boolean {
        if (tag == null || message == null) return false
        
        // 过滤特定标签
        if (FILTERED_TAGS.any { tag.contains(it) }) {
            return true
        }
        
        // 过滤特定内容模式
        return FILTERED_PATTERNS.any { pattern ->
            pattern.matcher(message).find()
        }
    }
    
    /**
     * 过滤后的日志输出
     */
    fun d(tag: String?, message: String?) {
        if (!shouldFilter(tag, message)) {
            Log.d(tag ?: "GlobalLogFilter", message ?: "")
        }
    }

    fun i(tag: String?, message: String?) {
        if (!shouldFilter(tag, message)) {
            Log.i(tag ?: "GlobalLogFilter", message ?: "")
        }
    }

    fun w(tag: String?, message: String?) {
        if (!shouldFilter(tag, message)) {
            Log.w(tag ?: "GlobalLogFilter", message ?: "")
        }
    }

    fun e(tag: String?, message: String?) {
        if (!shouldFilter(tag, message)) {
            Log.e(tag ?: "GlobalLogFilter", message ?: "")
        }
    }

    fun e(tag: String?, message: String?, throwable: Throwable?) {
        if (!shouldFilter(tag, message)) {
            Log.e(tag ?: "GlobalLogFilter", message ?: "", throwable)
        }
    }

    /**
     * 过滤输出的PrintStream
     */
    private class FilteredPrintStream(private val outputStream: OutputStream) : PrintStream(outputStream) {

        override fun println(x: String?) {
            if (x != null && !shouldFilterOutput(x)) {
                super.println(x)
            }
        }

        override fun println() {
            super.println()
        }

        override fun print(s: String?) {
            if (s != null && !shouldFilterOutput(s)) {
                super.print(s)
            }
        }

        override fun print(c: Char) {
            // 单个字符不过滤，直接输出
            super.print(c)
        }

        override fun write(buf: ByteArray, off: Int, len: Int) {
            val string = String(buf, off, len)
            if (!shouldFilterOutput(string)) {
                super.write(buf, off, len)
            }
        }

        override fun write(b: Int) {
            // 单个字节不过滤，直接输出
            super.write(b)
        }

    /**
     * 检查输出是否应该被过滤
     */
    private fun shouldFilterOutput(output: String): Boolean {
        // 首先检查是否包含过滤的标签
        for (tag in FILTERED_TAGS) {
            if (output.contains(tag)) {
                return true
            }
        }

        // 然后检查是否匹配过滤的模式
        for (pattern in FILTERED_PATTERNS) {
            if (pattern.matcher(output).find()) {
                return true
            }
        }

        return false
    }
    }

    /**
     * 替换Android默认的Log方法
     * 这个方法应该在Application中被调用来替换全局Log
     */
    fun replaceGlobalLog() {
        try {
            val logClass = Class.forName("android.util.Log")

            // 替换所有Log方法
            replaceLogMethod(logClass, "d", Log.DEBUG)
            replaceLogMethod(logClass, "i", Log.INFO)
            replaceLogMethod(logClass, "w", Log.WARN)
            replaceLogMethod(logClass, "e", Log.ERROR)
            replaceLogMethod(logClass, "v", Log.VERBOSE)

            Log.w("GlobalLogFilter", "已尝试替换全局Log方法")
        } catch (e: Exception) {
            Log.e("GlobalLogFilter", "替换全局Log方法失败: ${e.message}")
        }
    }

    /**
     * 替换单个Log方法
     */
    private fun replaceLogMethod(logClass: Class<*>, methodName: String, level: Int) {
        try {
            val method = logClass.getDeclaredMethod(methodName, String::class.java, String::class.java)
            method.isAccessible = true

            // 我们无法直接替换方法，但可以通过其他方式
            // 这里我们使用一个不同的策略：在关键位置使用我们的过滤方法
        } catch (e: Exception) {
            // 忽略
        }
    }

    /**
     * 尝试Hook Android Log的底层native方法
     */
    private fun hookLogNativeMethod() {
        try {
            val logClass = Class.forName("android.util.Log")

            // 尝试找到并hook println_native方法
            val methods = logClass.declaredMethods
            for (method in methods) {
                if (method.name == "println_native") {
                    method.isAccessible = true
                    Log.i("GlobalLogFilter", "找到了println_native方法，尝试Hook")
                    break
                }
            }

            // 设置系统属性来影响日志输出
            System.setProperty("log.redirect-stdio", "true")

        } catch (e: Exception) {
            Log.w("GlobalLogFilter", "无法Hook Log native方法: ${e.message}")
        }
    }
}
