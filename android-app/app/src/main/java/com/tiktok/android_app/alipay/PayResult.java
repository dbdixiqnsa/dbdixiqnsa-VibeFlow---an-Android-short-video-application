package com.tiktok.android_app.alipay;

import android.text.TextUtils;
import android.util.Log;

import java.util.Map;

/**
 * 支付宝支付结果处理类
 * 
 * 来自支付宝官方Demo
 */
public class PayResult {
    /** 支付状态码 */
    private String resultStatus;
    /** 支付结果详细信息 */
    private String result;
    /** 备注信息 */
    private String memo;

    public PayResult(Map<String, String> rawResult) {
        if (rawResult == null) {
            return;
        }

        for (String key : rawResult.keySet()) {
            if (TextUtils.equals(key, "resultStatus")) {
                resultStatus = rawResult.get(key);
            } else if (TextUtils.equals(key, "result")) {
                result = rawResult.get(key);
            } else if (TextUtils.equals(key, "memo")) {
                memo = rawResult.get(key);
            }
        }
    }

    /**
     * 获取支付状态码
     *
     * @return 支付状态码
     */
    public String getResultStatus() {
        return resultStatus;
    }

    /**
     * 获取支付结果详细信息
     *
     * @return 支付结果详细信息
     */
    public String getResult() {
        return result;
    }

    /**
     * 获取备注信息
     *
     * @return 备注信息
     */
    public String getMemo() {
        return memo;
    }

    /**
     * 获取支付宝交易号
     * 当 result 中包含 alipay_trade_app_pay_response 时，尝试解析 trade_no
     *
     * @return 支付宝交易号，如果没有则返回 null
     */
    public String getTradeNo() {
        if (result == null || result.isEmpty()) {
            return null;
        }

        try {
            // 尝试解析 result JSON
            // 格式: {"alipay_trade_app_pay_response":{"code":"10000","trade_no":"20260205...","total_amount":"9242.00",...},"sign":"..."}
            int startIndex = result.indexOf("{\"alipay_trade_app_pay_response\"");
            if (startIndex == -1) {
                // 尝试直接解析 result
                startIndex = result.indexOf("\"trade_no\"");
                if (startIndex == -1) {
                    return null;
                }
            }

            // 查找 trade_no
            int tradeNoKeyIndex = result.indexOf("\"trade_no\"", startIndex);
            if (tradeNoKeyIndex != -1) {
                int colonIndex = result.indexOf(":", tradeNoKeyIndex);
                if (colonIndex != -1) {
                    int startQuote = result.indexOf("\"", colonIndex + 1);
                    if (startQuote != -1) {
                        int endQuote = result.indexOf("\"", startQuote + 1);
                        if (endQuote != -1) {
                            return result.substring(startQuote + 1, endQuote);
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.e("PayResult", "解析 trade_no 失败", e);
        }

        return null;
    }

    /**
     * 获取支付宝响应中的子状态码 (sub_code)
     * 当 result 中包含 alipay_trade_app_pay_response 时，尝试解析 sub_code
     *
     * @return sub_code，如果没有则返回 null
     */
    public String getSubCode() {
        if (result == null || result.isEmpty()) {
            return null;
        }

        try {
            // 查找 sub_code
            int subCodeKeyIndex = result.indexOf("\"sub_code\"");
            if (subCodeKeyIndex != -1) {
                int colonIndex = result.indexOf(":", subCodeKeyIndex);
                if (colonIndex != -1) {
                    int startQuote = result.indexOf("\"", colonIndex + 1);
                    if (startQuote != -1) {
                        int endQuote = result.indexOf("\"", startQuote + 1);
                        if (endQuote != -1) {
                            return result.substring(startQuote + 1, endQuote);
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.e("PayResult", "解析 sub_code 失败", e);
        }

        return null;
    }

    /**
     * 获取支付宝响应中的子状态描述 (sub_msg)
     * 当 result 中包含 alipay_trade_app_pay_response 时，尝试解析 sub_msg
     *
     * @return sub_msg，如果没有则返回 null
     */
    public String getSubMsg() {
        if (result == null || result.isEmpty()) {
            return null;
        }

        try {
            // 查找 sub_msg
            int subMsgKeyIndex = result.indexOf("\"sub_msg\"");
            if (subMsgKeyIndex != -1) {
                int colonIndex = result.indexOf(":", subMsgKeyIndex);
                if (colonIndex != -1) {
                    int startQuote = result.indexOf("\"", colonIndex + 1);
                    if (startQuote != -1) {
                        int endQuote = result.indexOf("\"", startQuote + 1);
                        if (endQuote != -1) {
                            return result.substring(startQuote + 1, endQuote);
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.e("PayResult", "解析 sub_msg 失败", e);
        }

        return null;
    }

    /**
     * 获取支付宝响应中的业务状态码 (code)
     * 当 result 中包含 alipay_trade_app_pay_response 时，尝试解析 code
     *
     * @return code，如果没有则返回 null
     */
    public String getCode() {
        if (result == null || result.isEmpty()) {
            return null;
        }

        try {
            // 查找 code
            int codeKeyIndex = result.indexOf("\"code\"");
            if (codeKeyIndex != -1) {
                int colonIndex = result.indexOf(":", codeKeyIndex);
                if (colonIndex != -1) {
                    int startQuote = result.indexOf("\"", colonIndex + 1);
                    if (startQuote != -1) {
                        int endQuote = result.indexOf("\"", startQuote + 1);
                        if (endQuote != -1) {
                            return result.substring(startQuote + 1, endQuote);
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.e("PayResult", "解析 code 失败", e);
        }

        return null;
    }

    /**
     * 判断业务响应是否成功（code=10000）
     * 解决 resultStatus=4000 但业务已成功的情况
     *
     * @return true 表示业务响应成功
     */
    public boolean isBusinessSuccess() {
        String code = getCode();
        return "10000".equals(code);
    }

    /**
     * 判断交易是否已经成功（即使 resultStatus 不是 9000）
     * 特殊情况：用户支付成功后立即按返回键，可能返回 resultStatus=6001
     * 但 sub_code=ACQ.TRADE_HAS_SUCCESS 表示交易已经成功
     * 或者 resultStatus=4000 但 code=10000（沙箱环境常见）
     *
     * @return true 表示交易已成功
     */
    public boolean isTradeAlreadySuccess() {
        // 检查 sub_code 是否表示交易已成功
        String subCode = getSubCode();
        if (subCode != null && subCode.equals("ACQ.TRADE_HAS_SUCCESS")) {
            return true;
        }
        // 检查业务响应码是否成功（解决 resultStatus=4000 但业务成功的问题）
        if (isBusinessSuccess()) {
            return true;
        }
        return false;
    }

    /**
     * 判断支付是否成功
     *
     * @return true表示支付成功
     */
    public boolean isPaySuccess() {
        // 9000 表示支付成功
        return TextUtils.equals(resultStatus, "9000");
    }

    /**
     * 判断 resultStatus 是否为 4000（订单已存在）
     *
     * @return true 表示订单已存在（可能是重复支付）
     */
    public boolean isOrderAlreadyExists() {
        return TextUtils.equals(resultStatus, "4000");
    }

    /**
     * 获取支付状态描述
     *
     * @return 支付状态描述
     */
    public String getPayStatusDesc() {
        if (TextUtils.equals(resultStatus, "9000")) {
            return "支付成功";
        } else if (TextUtils.equals(resultStatus, "8000")) {
            return "支付结果确认中";
        } else if (TextUtils.equals(resultStatus, "6001")) {
            return "用户取消支付";
        } else if (TextUtils.equals(resultStatus, "6002")) {
            return "网络连接异常";
        } else if (TextUtils.equals(resultStatus, "5000")) {
            return "重复请求";
        } else {
            return "支付失败";
        }
    }

    @Override
    public String toString() {
        return "PayResult{" +
                "resultStatus='" + resultStatus + '\'' +
                ", result='" + result + '\'' +
                ", memo='" + memo + '\'' +
                '}';
    }
}
