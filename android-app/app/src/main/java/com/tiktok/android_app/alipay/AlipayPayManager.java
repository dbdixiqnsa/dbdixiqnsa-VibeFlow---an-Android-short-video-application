package com.tiktok.android_app.alipay;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.Log;

import com.alipay.sdk.app.AuthTask;
import com.alipay.sdk.app.PayTask;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 支付宝支付管理器
 * 
 * 封装支付宝支付的核心逻辑
 * 完全按照支付宝官方Demo的方式实现
 */
public class AlipayPayManager {

    private static final String TAG = "AlipayPayManager";
    private static final int SDK_PAY_FLAG = 1;
    private static final int SDK_AUTH_FLAG = 2;

    /**
     * 支付回调接口
     */
    public interface PayCallback {
        void onPaySuccess(PayResult result);
        void onPayFailure(PayResult result);
        void onPayCancel();
        /**
         * 订单已存在回调（resultStatus=4000 且 result 中包含 trade_no）
         * 表示订单已经在支付宝创建，但支付未完成
         */
        default void onPayOrderExists(PayResult result) {
            // 默认实现：当作失败处理
            onPayFailure(result);
        }
    }

    /**
     * 授权回调接口
     */
    public interface AuthCallback {
        void onAuthSuccess(Map<String, String> result);
        void onAuthFailure(Map<String, String> result);
    }

    // 使用ConcurrentHashMap存储回调，避免内存泄漏问题
    private static final ConcurrentHashMap<Integer, WeakReference<PayCallback>> payCallbacks = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, WeakReference<AuthCallback>> authCallbacks = new ConcurrentHashMap<>();
    private static int callbackCounter = 0;

    @SuppressLint("HandlerLeak")
    private static final Handler mHandler = new Handler(Looper.getMainLooper()) {
        @Override
        public void handleMessage(Message msg) {
            switch (msg.what) {
                case SDK_PAY_FLAG: {
                    @SuppressWarnings("unchecked")
                    Map<String, String> resultMap = (Map<String, String>) msg.obj;
                    int callbackId = msg.arg1;
                    PayResult payResult = new PayResult(resultMap);

                    WeakReference<PayCallback> callbackRef = payCallbacks.get(callbackId);
                    PayCallback callback = callbackRef != null ? callbackRef.get() : null;

                    // 清理已回收的回调
                    payCallbacks.remove(callbackId);

                    if (callback == null) {
                        return;
                    }

                    String resultStatus = payResult.getResultStatus();
                    if ("9000".equals(resultStatus)) {
                        callback.onPaySuccess(payResult);
                    } else if ("6001".equals(resultStatus)) {
                        // 特殊情况：用户按返回键取消，但交易可能已经成功
                        // 检查 sub_code 是否表示交易已成功
                        if (payResult.isTradeAlreadySuccess()) {
                            Log.w(TAG, "检测到交易已成功（resultStatus=6001 但 sub_code=ACQ.TRADE_HAS_SUCCESS），按成功处理");
                            callback.onPaySuccess(payResult);
                        } else {
                            callback.onPayCancel();
                        }
                    } else if ("4000".equals(resultStatus)) {
                        // resultStatus=4000 表示"订单结果未知"
                        // 检查业务响应是否成功（解决沙箱环境 resultStatus=4000 但 code=10000 的问题）
                        if (payResult.isTradeAlreadySuccess()) {
                            Log.w(TAG, "检测到交易已成功（resultStatus=4000 但业务响应成功），按成功处理");
                            callback.onPaySuccess(payResult);
                        } else if (payResult.getTradeNo() != null) {
                            // 有 trade_no 说明订单已创建，但支付可能未完成
                            callback.onPayOrderExists(payResult);
                        } else {
                            callback.onPayFailure(payResult);
                        }
                    } else {
                        callback.onPayFailure(payResult);
                    }
                    break;
                }
                case SDK_AUTH_FLAG: {
                    @SuppressWarnings("unchecked")
                    Map<String, String> result = (Map<String, String>) msg.obj;
                    int callbackId = msg.arg1;
                    WeakReference<AuthCallback> callbackRef = authCallbacks.get(callbackId);
                    AuthCallback callback = callbackRef != null ? callbackRef.get() : null;

                    // 清理已回收的回调
                    authCallbacks.remove(callbackId);

                    if (callback == null) {
                        return;
                    }

                    String resultStatus = result.get("resultStatus");
                    if ("9000".equals(resultStatus) && "200".equals(result.get("resultCode"))) {
                        callback.onAuthSuccess(result);
                    } else {
                        callback.onAuthFailure(result);
                    }
                    break;
                }
            }
        }
    };

    /**
     * 调用支付宝支付
     *
     * @param activity Activity上下文
     * @param orderInfo 订单信息字符串
     * @param callback 支付回调
     */
    public static void pay(Activity activity, String orderInfo, PayCallback callback) {
        Log.d(TAG, "开始支付宝支付");
        Log.d(TAG, "OrderInfo: " + orderInfo);
        Log.d(TAG, "OrderInfo length: " + orderInfo.length());

        if (callback == null) {
            Log.e(TAG, "PayCallback不能为null");
            return;
        }

        final int id = ++callbackCounter;
        payCallbacks.put(id, new WeakReference<>(callback));

        Runnable payRunnable = new Runnable() {
            @Override
            public void run() {
                try {
                    PayTask alipay = new PayTask(activity);
                    Map<String, String> result = alipay.payV2(orderInfo, true);
                    Log.i(TAG, "支付结果: " + result);

                    Message msg = Message.obtain();
                    msg.what = SDK_PAY_FLAG;
                    msg.obj = result;
                    msg.arg1 = id;
                    mHandler.sendMessage(msg);
                } catch (Exception e) {
                    Log.e(TAG, "支付宝支付异常", e);
                    // 发送失败消息
                    Message failMsg = Message.obtain();
                    failMsg.what = SDK_PAY_FLAG;
                    failMsg.obj = new java.util.HashMap<String, String>() {{
                        put("resultStatus", "4000");
                        put("result", "");
                        put("memo", "支付异常：" + e.getMessage());
                    }};
                    failMsg.arg1 = id;
                    mHandler.sendMessage(failMsg);
                }
            }
        };

        Thread payThread = new Thread(payRunnable);
        payThread.start();
    }

    /**
     * 生成支付宝支付订单信息（与csdn-alipay-sandbox demo一致）
     * 按照支付宝官方 Demo 方式：
     * 1. 使用原始参数构建编码后的 orderParam
     * 2. 使用原始参数进行签名（不编码）
     * 3. 将签名附加到 orderParam 后面
     *
     * @param outTradeNo 商户订单号
     * @param totalAmount 支付金额
     * @param subject 商品标题
     * @param body 商品描述
     * @return 订单信息字符串
     */
    public static String generateOrderInfo(
            String outTradeNo,
            String totalAmount,
            String subject,
            String body) {

        boolean rsa2 = AlipayConfig.USE_RSA2;

        // 构建订单参数Map（与demo一致，不使用buyer_id）
        Map<String, String> params = OrderInfoUtil2_0.buildOrderParamMap(
                AlipayConfig.APP_ID,
                totalAmount,
                subject,
                body,
                outTradeNo,
                rsa2
        );

        // 构建编码后的订单参数（所有参数值会被 URL 编码）
        String orderParam = OrderInfoUtil2_0.buildOrderParam(params);

        // 使用原始参数进行签名（签名函数内部不编码参数值）
        String privateKey = rsa2 ? AlipayConfig.RSA2_PRIVATE : AlipayConfig.RSA_PRIVATE;
        String sign = OrderInfoUtil2_0.getSign(params, privateKey, rsa2);

        String orderInfo = orderParam + "&" + sign;

        // 打印完整的订单信息用于调试
        Log.d(TAG, "=== ORDER INFO DEBUG START ===");
        Log.d(TAG, "OrderInfo (full): " + orderInfo);
        Log.d(TAG, "OrderInfo length: " + orderInfo.length());
        Log.d(TAG, "=== ORDER INFO DEBUG END ===");

        return orderInfo;
    }

    /**
     * 生成支付宝支付订单信息（沙箱环境版本，自动使用沙箱买家ID，与csdn-alipay-sandbox demo一致）
     *
     * @param outTradeNo 商户订单号
     * @param totalAmount 支付金额
     * @param subject 商品标题
     * @param body 商品描述
     * @return 订单信息字符串
     */
    public static String generateOrderInfoForSandbox(
            String outTradeNo,
            String totalAmount,
            String subject,
            String body) {
        return generateOrderInfo(outTradeNo, totalAmount, subject, body);
    }

    /**
     * 调用支付宝授权
     *
     * @param activity Activity上下文
     * @param targetId 商户唯一标识
     * @param callback 授权回调
     */
    public static void auth(Activity activity, String targetId, AuthCallback callback) {
        if (AlipayConfig.PID.isEmpty() || AlipayConfig.APP_ID.isEmpty() ||
            (AlipayConfig.RSA2_PRIVATE.isEmpty() && AlipayConfig.RSA_PRIVATE.isEmpty())) {
            Log.e(TAG, "授权参数不完整");
            return;
        }

        if (callback == null) {
            Log.e(TAG, "AuthCallback不能为null");
            return;
        }

        final int id = ++callbackCounter;
        authCallbacks.put(id, new WeakReference<>(callback));

        boolean rsa2 = AlipayConfig.USE_RSA2;
        Map<String, String> authInfoMap = OrderInfoUtil2_0.buildAuthInfoMap(
                AlipayConfig.PID,
                AlipayConfig.APP_ID,
                targetId,
                rsa2
        );

        String info = OrderInfoUtil2_0.buildOrderParam(authInfoMap);
        String privateKey = rsa2 ? AlipayConfig.RSA2_PRIVATE : AlipayConfig.RSA_PRIVATE;
        String sign = OrderInfoUtil2_0.getSign(authInfoMap, privateKey, rsa2);
        final String authInfo = info + "&" + sign;

        Runnable authRunnable = new Runnable() {
            @Override
            public void run() {
                AuthTask authTask = new AuthTask(activity);
                Map<String, String> result = authTask.authV2(authInfo, true);

                Message msg = Message.obtain();
                msg.what = SDK_AUTH_FLAG;
                msg.obj = result;
                msg.arg1 = id;
                mHandler.sendMessage(msg);
            }
        };

        Thread authThread = new Thread(authRunnable);
        authThread.start();
    }

    /**
     * 获取支付宝SDK版本号
     *
     * @param activity Activity上下文
     * @return SDK版本号
     */
    public static String getSdkVersion(Activity activity) {
        PayTask payTask = new PayTask(activity);
        return payTask.getVersion();
    }
}
