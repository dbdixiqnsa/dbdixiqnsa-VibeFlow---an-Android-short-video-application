package com.tiktok.android_app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.alipay.sdk.app.EnvUtils
import com.tiktok.android_app.alipay.AlipayPayManager
import com.tiktok.android_app.alipay.PayResult
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.MallApi
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

/**
 * 统一支付管理器
 * 
 * 提供统一的支付宝支付和订单状态更新逻辑
 * 确保所有页面的支付体验一致，避免代码重复
 * 支持重试机制和状态同步，解决网络波动问题
 */
object PaymentManager {

    private const val TAG = "PaymentManager"

    // 广播 Action
    const val ACTION_ORDER_REFRESH = "com.tiktok.android_app.ORDER_REFRESH"
    const val ACTION_CART_REFRESH = "com.tiktok.android_app.CART_REFRESH"
    const val EXTRA_REFRESH_REASON = "refresh_reason"
    const val REASON_ORDER_PAID = "order_paid"

    // 重试配置
    private const val MAX_RETRY_COUNT = 3          // 最大重试次数
    private const val RETRY_DELAY_MS = 1000L       // 重试间隔（毫秒）
    private const val SYNC_MAX_ATTEMPTS = 5         // 状态同步最大尝试次数
    private const val SYNC_INTERVAL_MS = 1500L      // 状态同步间隔（毫秒）

    // 正在处理的订单（防止重复调用）
    private val pendingOrders = mutableSetOf<Long>()
    private val handler = Handler(Looper.getMainLooper())

    /**
     * 支付回调接口
     */
    interface PaymentCallback {
        fun onPaymentSuccess(orderId: Long, orderNo: String)
        fun onPaymentPending(orderId: Long, orderNo: String) // 用户取消支付
        fun onPaymentFailed(orderId: Long, orderNo: String, errorMessage: String)
        fun onPaymentError(orderId: Long, error: String)
        /**
         * 订单已存在于支付宝（resultStatus=4000 且有 trade_no）
         * 需要检查后端确认实际支付状态
         */
        fun onPaymentOrderExists(orderId: Long, orderNo: String, tradeNo: String)
    }

    /**
     * 设置支付宝沙箱环境
     * 必须在支付前调用
     */
    fun setupAlipaySandbox(context: Context) {
        EnvUtils.setEnv(EnvUtils.EnvEnum.SANDBOX)
        Log.i(TAG, "已设置支付宝沙箱环境")
    }

    /**
     * 发起支付宝支付（统一方法）
     * 
     * @param activity Activity上下文
     * @param orderId 订单ID
     * @param orderNo 订单号
     * @param totalAmount 支付金额
     * @param callback 支付回调
     */
    fun payWithAlipay(
        activity: Activity,
        orderId: Long,
        orderNo: String,
        totalAmount: Double,
        callback: PaymentCallback? = null
    ) {
        // 检查是否正在处理该订单
        if (pendingOrders.contains(orderId)) {
            Log.w(TAG, "订单 $orderId 正在处理中，忽略重复请求")
            return
        }
        pendingOrders.add(orderId)

        try {
            // 设置沙箱环境
            setupAlipaySandbox(activity)

            // 生成支付宝订单信息
            val subject = orderNo.ifEmpty { "商城订单" }
            val bodyDesc = "TikTok商城订单"
            val amountStr = String.format("%.2f", totalAmount)

            val orderInfo = AlipayPayManager.generateOrderInfo(
                orderNo,
                amountStr,
                subject,
                bodyDesc
            )

            Log.d(TAG, "发起支付宝支付: orderId=$orderId, orderNo=$orderNo, amount=$amountStr")

            // 调用支付宝支付
            AlipayPayManager.pay(activity, orderInfo, object : AlipayPayManager.PayCallback {
                override fun onPaySuccess(result: PayResult) {
                    Log.d(TAG, "支付宝SDK支付成功，准备调用后端API更新订单状态...")

                    // 从支付结果中获取支付宝交易号
                    val alipayTradeNo = result.tradeNo
                    Log.d(TAG, "支付宝交易号: $alipayTradeNo")

                    // 调用后端确认支付（带重试机制），传递支付宝交易号
                    confirmPaymentWithRetry(activity, orderId, orderNo, alipayTradeNo, MAX_RETRY_COUNT, callback)
                }

                override fun onPayFailure(result: PayResult) {
                    Log.e(TAG, "支付宝支付失败: ${result.result}")
                    pendingOrders.remove(orderId)
                    val errorMsg = result.memo ?: "支付失败"
                    callback?.onPaymentFailed(orderId, orderNo, errorMsg)
                }

                override fun onPayCancel() {
                    Log.d(TAG, "用户取消支付宝支付")
                    pendingOrders.remove(orderId)
                    callback?.onPaymentPending(orderId, orderNo)
                }

                override fun onPayOrderExists(result: PayResult) {
                    // 订单已存在于支付宝，检查是否已支付
                    Log.w(TAG, "订单已存在于支付宝，检查支付状态...")

                    val tradeNo = result.tradeNo
                    if (tradeNo != null) {
                        Log.d(TAG, "订单已存在，tradeNo=$tradeNo，检查后端支付状态")
                        callback?.onPaymentOrderExists(orderId, orderNo, tradeNo)
                    } else {
                        Log.e(TAG, "订单已存在但未找到 trade_no")
                        pendingOrders.remove(orderId)
                        callback?.onPaymentFailed(orderId, orderNo, "订单状态异常，请联系客服")
                    }
                }
            })

        } catch (e: Exception) {
            Log.e(TAG, "支付宝支付异常", e)
            pendingOrders.remove(orderId)
            callback?.onPaymentError(orderId, "支付异常：${e.message}")
        }
    }

    /**
     * 发起支付宝支付（从已有订单对象）
     * 
     * @param activity Activity上下文
     * @param order 订单对象
     * @param callback 支付回调
     */
    fun payWithAlipay(
        activity: Activity,
        order: com.tiktok.android_app.model.Order,
        callback: PaymentCallback? = null
    ) {
        // 计算总金额（包含运费）
        val totalAmount = try {
            val total = order.totalAmount.toDoubleOrNull() ?: 0.0
            val shipping = order.shippingFee.toDoubleOrNull() ?: 0.0
            total + shipping
        } catch (_: Exception) {
            0.0
        }

        Log.d(TAG, "payWithAlipay(订单对象): orderId=${order.id}, orderNo=${order.orderNo}, totalAmount=$totalAmount")

        payWithAlipay(activity, order.id, order.orderNo, totalAmount, object : PaymentCallback {
            override fun onPaymentSuccess(orderId: Long, orderNo: String) {
                Log.d(TAG, "支付宝支付成功，发送广播刷新...")
                // 发送广播通知订单列表刷新
                sendOrderRefreshBroadcast(activity)
                // 发送广播通知购物车刷新
                sendCartRefreshBroadcast(activity, REASON_ORDER_PAID)
                callback?.onPaymentSuccess(orderId, orderNo)
            }

            override fun onPaymentPending(orderId: Long, orderNo: String) {
                UnifiedToast.showCenter(activity, "已取消支付，订单仍可支付", ColorTheme.DARK_TRANSPARENT)
                callback?.onPaymentPending(orderId, orderNo)
            }

            override fun onPaymentFailed(orderId: Long, orderNo: String, errorMessage: String) {
                UnifiedToast.showErrorCenter(activity, "支付失败：$errorMessage", ColorTheme.DARK_TRANSPARENT)
                callback?.onPaymentFailed(orderId, orderNo, errorMessage)
            }

            override fun onPaymentError(orderId: Long, error: String) {
                UnifiedToast.showErrorCenter(activity, error, ColorTheme.DARK_TRANSPARENT)
                callback?.onPaymentError(orderId, error)
            }

            override fun onPaymentOrderExists(orderId: Long, orderNo: String, tradeNo: String) {
                // 订单已存在于支付宝，检查实际支付状态
                Log.d(TAG, "订单已存在于支付宝，tradeNo=$tradeNo，检查支付状态")
                checkExistingOrderPaymentStatus(activity, orderId, orderNo, tradeNo, callback)
            }
        })
    }

    /**
     * 确认支付（带重试机制）
     *
     * @param context Context
     * @param orderId 订单ID
     * @param orderNo 订单号
     * @param alipayTradeNo 支付宝交易号（可选）
     * @param retryCount 剩余重试次数
     * @param callback 支付回调
     */
    private fun confirmPaymentWithRetry(
        context: Context,
        orderId: Long,
        orderNo: String,
        alipayTradeNo: String? = null,
        retryCount: Int,
        callback: PaymentCallback?
    ) {
        val api = ApiClient.createService(MallApi::class.java)

        api.mockPay(orderId, alipayTradeNo).enqueue(object : Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                Log.d(TAG, "后端确认支付响应: code=${response.code()}, body=$response.body(), alipayTradeNo=$alipayTradeNo")

                if (response.isSuccessful) {
                    // 支付确认成功
                    Log.d(TAG, "后端确认支付成功")
                    pendingOrders.remove(orderId)
                    onPaymentConfirmedSuccess(context, orderId, orderNo, callback)
                } else if (response.code() == 409) {
                    // 重复支付操作，订单已经是PENDING_SHIPPED状态
                    Log.d(TAG, "后端确认支付: 订单已是待发货状态（重复支付）")
                    pendingOrders.remove(orderId)
                    onPaymentConfirmedSuccess(context, orderId, orderNo, callback)
                } else {
                    // 支付确认失败
                    val errorMsg = response.body()?.get("message")?.toString() ?: "支付确认失败"
                    Log.e(TAG, "后端确认支付失败: $errorMsg, 剩余重试次数=$retryCount")

                    if (retryCount > 0) {
                        // 重试
                        Log.d(TAG, "${retryCount}秒后进行重试...")
                        handler.postDelayed({
                            confirmPaymentWithRetry(context, orderId, orderNo, alipayTradeNo, retryCount - 1, callback)
                        }, RETRY_DELAY_MS)
                    } else {
                        // 重试次数用尽，使用状态同步机制
                        Log.e(TAG, "重试次数用尽，开始状态同步机制")
                        pendingOrders.remove(orderId)
                        syncOrderStatus(context, orderId, orderNo, SYNC_MAX_ATTEMPTS, callback)
                    }
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                // 网络请求失败
                Log.e(TAG, "后端确认支付网络请求失败: ${t.message}, 剩余重试次数=$retryCount")

                if (retryCount > 0) {
                    // 重试
                    Log.d(TAG, "${retryCount}秒后进行重试...")
                    handler.postDelayed({
                        confirmPaymentWithRetry(context, orderId, orderNo, alipayTradeNo, retryCount - 1, callback)
                    }, RETRY_DELAY_MS)
                } else {
                    // 重试次数用尽，使用状态同步机制
                    Log.e(TAG, "重试次数用尽，开始状态同步机制")
                    pendingOrders.remove(orderId)
                    syncOrderStatus(context, orderId, orderNo, SYNC_MAX_ATTEMPTS, callback)
                }
            }
        })
    }

    /**
     * 订单状态同步（轮询检查订单状态）
     * 当确认支付失败时使用，确保最终一致性
     */
    private fun syncOrderStatus(
        context: Context,
        orderId: Long,
        orderNo: String,
        remainingAttempts: Int,
        callback: PaymentCallback?
    ) {
        val api = ApiClient.createService(MallApi::class.java)

        Log.d(TAG, "开始状态同步检查: orderId=$orderId, 剩余尝试次数=$remainingAttempts")

        api.getOrderDetail(orderId).enqueue(object : Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                if (response.isSuccessful) {
                    try {
                        val body = response.body()
                        val status = body?.get("status")?.toString() ?: ""
                        
                        Log.d(TAG, "订单状态检查: orderId=$orderId, status=$status")
                        
                        if (status == "PENDING_SHIPPING" || status == "PENDING_SHIPPED") {
                            // 订单已经是待发货状态，确认支付成功
                            Log.d(TAG, "状态同步成功: 订单已是待发货状态")
                            UnifiedToast.showSuccessCenter(context, "支付成功！", ColorTheme.DARK_TRANSPARENT)
                            onPaymentConfirmedSuccess(context, orderId, orderNo, callback)
                        } else if (remainingAttempts > 0) {
                            // 继续轮询
                            Log.d(TAG, "${SYNC_INTERVAL_MS / 1000}秒后再次检查状态...")
                            handler.postDelayed({
                                syncOrderStatus(context, orderId, orderNo, remainingAttempts - 1, callback)
                            }, SYNC_INTERVAL_MS)
                        } else {
                            // 轮询用尽，仍然不是待发货状态
                            Log.e(TAG, "状态同步失败: 订单状态仍为 $status")
                            UnifiedToast.showCenter(context, "支付处理中，请稍后查看订单状态", ColorTheme.DARK_TRANSPARENT)
                            // 仍然发送刷新广播，让用户手动刷新
                            sendOrderRefreshBroadcast(context)
                            sendCartRefreshBroadcast(context, REASON_ORDER_PAID)
                            callback?.onPaymentFailed(orderId, orderNo, "状态同步失败")
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "解析订单状态失败", e)
                        handleSyncFailure(context, orderId, orderNo, remainingAttempts, callback)
                    }
                } else {
                    Log.e(TAG, "获取订单详情失败: code=${response.code()}")
                    handleSyncFailure(context, orderId, orderNo, remainingAttempts, callback)
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                Log.e(TAG, "获取订单详情网络请求失败: ${t.message}")
                handleSyncFailure(context, orderId, orderNo, remainingAttempts, callback)
            }
        })
    }

    /**
     * 处理状态同步失败
     */
    private fun handleSyncFailure(
        context: Context,
        orderId: Long,
        orderNo: String,
        remainingAttempts: Int,
        callback: PaymentCallback?
    ) {
        if (remainingAttempts > 0) {
            Log.d(TAG, "${SYNC_INTERVAL_MS / 1000}秒后再次尝试同步...")
            handler.postDelayed({
                syncOrderStatus(context, orderId, orderNo, remainingAttempts - 1, callback)
            }, SYNC_INTERVAL_MS)
        } else {
            Log.e(TAG, "所有状态同步尝试均失败")
            pendingOrders.remove(orderId)
            UnifiedToast.showCenter(context, "网络不稳定，支付可能已成功，请稍后刷新查看", ColorTheme.DARK_TRANSPARENT)
            // 仍然发送刷新广播
            sendOrderRefreshBroadcast(context)
            callback?.onPaymentError(orderId, "状态同步失败")
        }
    }

    /**
     * 支付确认成功后处理
     */
    private fun onPaymentConfirmedSuccess(
        context: Context,
        orderId: Long,
        orderNo: String,
        callback: PaymentCallback?
    ) {
        // 发送广播通知订单列表刷新
        sendOrderRefreshBroadcast(context)
        // 发送广播通知购物车刷新
        sendCartRefreshBroadcast(context, REASON_ORDER_PAID)
        
        UnifiedToast.showSuccessCenter(context, "支付成功！", ColorTheme.DARK_TRANSPARENT)
        callback?.onPaymentSuccess(orderId, orderNo)
    }

    /**
     * 模拟支付（无需支付宝，直接调用后端）
     */
    fun mockPay(
        activity: Activity,
        orderId: Long,
        orderNo: String,
        callback: PaymentCallback? = null
    ) {
        // 检查是否正在处理该订单
        if (pendingOrders.contains(orderId)) {
            Log.w(TAG, "订单 $orderId 正在处理中，忽略重复请求")
            return
        }
        pendingOrders.add(orderId)

        val api = ApiClient.createService(MallApi::class.java)

        Log.d(TAG, "发起模拟支付: orderId=$orderId, orderNo=$orderNo")

        api.mockPay(orderId).enqueue(object : Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                pendingOrders.remove(orderId)
                
                if (response.isSuccessful) {
                    Log.d(TAG, "模拟支付成功")
                    onPaymentConfirmedSuccess(activity, orderId, orderNo, callback)
                } else if (response.code() == 409) {
                    // 重复支付操作
                    Log.d(TAG, "模拟支付: 重复支付")
                    onPaymentConfirmedSuccess(activity, orderId, orderNo, callback)
                } else {
                    val errorMsg = response.body()?.get("message")?.toString() ?: "支付失败"
                    Log.e(TAG, "模拟支付失败: $errorMsg")
                    UnifiedToast.showErrorCenter(activity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                    callback?.onPaymentFailed(orderId, orderNo, errorMsg)
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                pendingOrders.remove(orderId)
                Log.e(TAG, "模拟支付网络请求失败", t)
                UnifiedToast.showErrorCenter(activity, "支付请求失败：${t.message}", ColorTheme.DARK_TRANSPARENT)
                callback?.onPaymentError(orderId, "支付请求失败：${t.message}")
            }
        })
    }

    /**
     * 发送订单列表刷新广播
     */
    fun sendOrderRefreshBroadcast(context: Context) {
        try {
            val intent = Intent(ACTION_ORDER_REFRESH).apply {
                setPackage(context.packageName)
            }
            LocalBroadcastManager.getInstance(context).sendBroadcast(intent)
            Log.d(TAG, "已发送订单列表刷新广播")
        } catch (e: Exception) {
            Log.e(TAG, "发送订单列表刷新广播失败", e)
        }
    }

    /**
     * 发送购物车刷新广播
     */
    fun sendCartRefreshBroadcast(context: Context, reason: String = "") {
        try {
            val intent = Intent(ACTION_CART_REFRESH).apply {
                putExtra(EXTRA_REFRESH_REASON, reason)
                setPackage(context.packageName)
            }
            LocalBroadcastManager.getInstance(context).sendBroadcast(intent)
            Log.d(TAG, "已发送购物车刷新广播: reason=$reason")
        } catch (e: Exception) {
            Log.e(TAG, "发送购物车刷新广播失败", e)
        }
    }

    /**
     * 显示统一的支付取消提示
     * 当用户在支付过程中取消时调用
     *
     * @param context Context
     * @param orderNo 订单号（可选，用于显示更详细的信息）
     */
    fun showPaymentCancelledToast(context: Context, orderNo: String? = null) {
        val message = if (orderNo.isNullOrBlank()) {
            "支付已取消，订单已保存"
        } else {
            "支付已取消，订单 ${orderNo.take(8)}... 已保存"
        }
        UnifiedToast.showCenter(context, message, ColorTheme.DARK_TRANSPARENT)
    }

    /**
     * 根据支付方式自动选择支付类型并发起支付
     *
     * @param activity Activity上下文
     * @param orderId 订单ID
     * @param orderNo 订单号
     * @param totalAmount 支付金额
     * @param paymentMethod 支付方式 (ALIPAY, MOCK, WECHAT等)
     * @param callback 支付回调
     */
    fun pay(
        activity: Activity,
        orderId: Long,
        orderNo: String,
        totalAmount: Double,
        paymentMethod: String?,
        callback: PaymentCallback? = null
    ) {
        val methodUpper = paymentMethod?.uppercase() ?: ""

        Log.d(TAG, "PaymentManager.pay() 入口: orderId=$orderId, paymentMethod=$paymentMethod (upper=$methodUpper)")

        // 如果订单正在处理中，先检查是否已支付
        if (pendingOrders.contains(orderId)) {
            Log.w(TAG, "订单 $orderId 正在处理中，先检查订单状态...")
            checkAndClearPaidOrder(activity, orderId) { isPaid ->
                if (isPaid) {
                    // 订单已支付，清理状态后提示用户
                    Log.d(TAG, "订单 $orderId 已支付，提示用户")
                    UnifiedToast.showCenter(activity, "订单已支付，请刷新查看", ColorTheme.DARK_TRANSPARENT)
                    callback?.onPaymentSuccess(orderId, orderNo)
                } else {
                    // 订单仍未支付，可能是之前的支付流程中断，重试支付
                    Log.d(TAG, "订单 $orderId 仍可支付，继续支付流程")
                    pendingOrders.remove(orderId)
                    proceedWithPayment(activity, orderId, orderNo, totalAmount, methodUpper, callback)
                }
            }
        } else {
            proceedWithPayment(activity, orderId, orderNo, totalAmount, methodUpper, callback)
        }
    }

    /**
     * 执行支付流程（内部方法）
     */
    private fun proceedWithPayment(
        activity: Activity,
        orderId: Long,
        orderNo: String,
        totalAmount: Double,
        methodUpper: String,
        callback: PaymentCallback?
    ) {
        when {
            methodUpper == "ALIPAY" -> {
                Log.d(TAG, "选择支付宝支付")
                payWithAlipay(activity, orderId, orderNo, totalAmount, callback)
            }
            methodUpper.isEmpty() || methodUpper == "MOCK" -> {
                Log.d(TAG, "选择模拟支付")
                mockPay(activity, orderId, orderNo, callback)
            }
            else -> {
                Log.w(TAG, "不支持的支付方式: $methodUpper")
                UnifiedToast.showCenter(activity, "暂不支持该支付方式：$methodUpper", ColorTheme.DARK_TRANSPARENT)
                callback?.onPaymentFailed(orderId, orderNo, "不支持的支付方式")
            }
        }
    }

    /**
     * 根据支付方式自动选择支付类型并发起支付（从订单对象）
     */
    fun pay(
        activity: Activity,
        order: com.tiktok.android_app.model.Order,
        callback: PaymentCallback? = null
    ) {
        // 计算总金额（包含运费）
        val totalAmount = try {
            val total = order.totalAmount.toDoubleOrNull() ?: 0.0
            val shipping = order.shippingFee.toDoubleOrNull() ?: 0.0
            total + shipping
        } catch (_: Exception) {
            0.0
        }

        Log.d(TAG, "PaymentManager.pay() 开始支付: orderId=${order.id}, orderNo=${order.orderNo}, paymentMethod=${order.paymentMethod}, totalAmount=$totalAmount")

        pay(activity, order.id, order.orderNo, totalAmount, order.paymentMethod, callback)
    }

    /**
     * 清理订单处理状态（用于页面销毁时或应用重启后）
     */
    fun clearPendingOrder(orderId: Long) {
        pendingOrders.remove(orderId)
        Log.d(TAG, "清理订单处理状态: orderId=$orderId")
    }

    /**
     * 检查并清理已支付订单的处理状态
     * 当订单已经是PENDING_SHIPPED状态时，清理可能残留的处理状态
     */
    fun checkAndClearPaidOrder(context: Context, orderId: Long, callback: ((Boolean) -> Unit)? = null) {
        if (!pendingOrders.contains(orderId)) {
            callback?.invoke(false)
            return
        }

        val api = ApiClient.createService(MallApi::class.java)
        api.getOrderDetail(orderId).enqueue(object : Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                if (response.isSuccessful) {
                    val status = response.body()?.get("status")?.toString() ?: ""
                    if (status == "PENDING_SHIPPING" || status == "PENDING_SHIPPED") {
                        // 订单已支付（待发货），清理处理状态
                        pendingOrders.remove(orderId)
                        Log.d(TAG, "已清理订单 $orderId 的处理状态（订单待发货）")
                        callback?.invoke(true)
                    } else {
                        callback?.invoke(false)
                    }
                } else {
                    callback?.invoke(false)
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                callback?.invoke(false)
            }
        })
    }

    /**
     * 检查已存在于支付宝的订单的实际支付状态
     * 当 resultStatus=4000 且有 trade_no 时调用此方法
     * 增加了轮询重试机制，解决异步通知延迟问题
     */
    private fun checkExistingOrderPaymentStatus(
        context: Context,
        orderId: Long,
        orderNo: String,
        tradeNo: String,
        callback: PaymentCallback?
    ) {
        val api = ApiClient.createService(MallApi::class.java)

        Log.d(TAG, "检查已存在订单的支付状态: orderId=$orderId, tradeNo=$tradeNo")

        // 开始轮询检查
        pollOrderPaymentStatus(context, orderId, orderNo, tradeNo, MAX_RETRY_COUNT, callback)
    }

    /**
     * 轮询检查订单支付状态
     * 解决支付宝异步通知延迟导致的状态不一致问题
     */
    private fun pollOrderPaymentStatus(
        context: Context,
        orderId: Long,
        orderNo: String,
        tradeNo: String,
        remainingAttempts: Int,
        callback: PaymentCallback?
    ) {
        val api = ApiClient.createService(MallApi::class.java)

        Log.d(TAG, "轮询检查订单支付状态: orderId=$orderId, 剩余尝试次数=$remainingAttempts")

        api.getOrderDetail(orderId).enqueue(object : Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                if (response.isSuccessful) {
                    try {
                        val body = response.body()
                        val status = body?.get("status")?.toString() ?: ""
                        val alipayTradeNo = body?.get("alipayTradeNo")?.toString()

                        Log.d(TAG, "订单状态检查: orderId=$orderId, status=$status, alipayTradeNo=$alipayTradeNo")

                        when (status) {
                            "PENDING_SHIPPING", "PENDING_SHIPPED" -> {
                                // 订单已支付（待发货），清理状态并通知成功
                                Log.d(TAG, "轮询检查：订单已支付成功（待发货）")
                                pendingOrders.remove(orderId)
                                UnifiedToast.showSuccessCenter(context, "支付成功！", ColorTheme.DARK_TRANSPARENT)
                                sendOrderRefreshBroadcast(context)
                                sendCartRefreshBroadcast(context, REASON_ORDER_PAID)
                                callback?.onPaymentSuccess(orderId, orderNo)
                            }
                            else -> {
                                // 订单未支付，继续轮询或提示用户
                                if (remainingAttempts > 0) {
                                    // 继续轮询
                                    Log.d(TAG, "订单仍未支付，${RETRY_DELAY_MS / 1000}秒后再次检查...")
                                    handler.postDelayed({
                                        pollOrderPaymentStatus(context, orderId, orderNo, tradeNo, remainingAttempts - 1, callback)
                                    }, RETRY_DELAY_MS)
                                } else {
                                    // 轮询用尽，仍然未支付
                                    // 不能再次发起支付，需要提示用户
                                    pendingOrders.remove(orderId)
                                    Log.w(TAG, "轮询用尽，订单仍未支付但已存在于支付宝")
                                    UnifiedToast.showCenter(context,
                                        "订单支付处理中，请稍后刷新查看。如长时间未成功，请联系客服处理。",
                                        ColorTheme.DARK_TRANSPARENT)
                                    callback?.onPaymentFailed(orderId, orderNo, "订单支付处理中，请稍后查看")
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "解析订单详情失败", e)
                        handleExistingOrderCheckFailure(context, orderId, orderNo, callback)
                    }
                } else {
                    Log.e(TAG, "获取订单详情失败: code=${response.code()}")
                    handleExistingOrderCheckFailure(context, orderId, orderNo, callback)
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                Log.e(TAG, "检查订单状态网络请求失败: ${t.message}")
                handleExistingOrderCheckFailure(context, orderId, orderNo, callback)
            }
        })
    }

    /**
     * 处理检查已存在订单状态失败的逻辑
     */
    private fun handleExistingOrderCheckFailure(
        context: Context,
        orderId: Long,
        orderNo: String,
        callback: PaymentCallback?
    ) {
        pendingOrders.remove(orderId)
        UnifiedToast.showCenter(context,
            "网络不稳定，请稍后刷新查看订单状态",
            ColorTheme.DARK_TRANSPARENT)
        callback?.onPaymentError(orderId, "检查订单状态失败")
    }

    /**
     * 检查订单是否正在处理中
     */
    fun isOrderPending(orderId: Long): Boolean {
        return pendingOrders.contains(orderId)
    }
}
