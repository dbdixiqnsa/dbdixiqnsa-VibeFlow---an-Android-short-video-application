package com.tiktok.android_app.alipay;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * 支付宝订单串本地签名逻辑
 * 
 * 来自支付宝官方Demo
 * 
 * 重要说明：
 * 注意：本 Demo 仅作为展示用途，实际项目中不能将 RSA_PRIVATE 和签名逻辑放在客户端进行！
 * 这里为了演示方便放在客户端
 */
public class OrderInfoUtil2_0 {

    /**
     * 构造授权参数列表
     *
     * @param pid       商户签约拿到的pid
     * @param app_id    商户签约拿到的app_id
     * @param target_id 商户唯一标识
     * @param rsa2      是否使用RSA2签名
     * @return 授权参数Map
     */
    public static Map<String, String> buildAuthInfoMap(String pid, String app_id, String target_id, boolean rsa2) {
        Map<String, String> keyValues = new HashMap<String, String>();

        // 商户签约拿到的app_id，如：2013081700024223
        keyValues.put("app_id", app_id);

        // 商户签约拿到的pid，如：2088102123816631
        keyValues.put("pid", pid);

        // 服务接口名称， 固定值
        keyValues.put("apiname", "com.alipay.account.auth");

        // 服务接口名称， 固定值
        keyValues.put("methodname", "alipay.open.auth.sdk.code.get");

        // 商户类型标识， 固定值
        keyValues.put("app_name", "mc");

        // 业务类型， 固定值
        keyValues.put("biz_type", "openservice");

        // 产品码， 固定值
        keyValues.put("product_id", "APP_FAST_LOGIN");

        // 授权范围， 固定值
        keyValues.put("scope", "kuaijie");

        // 商户唯一标识，如：kkkkk091125
        keyValues.put("target_id", target_id);

        // 授权类型， 固定值
        keyValues.put("auth_type", "AUTHACCOUNT");

        // 签名类型
        keyValues.put("sign_type", rsa2 ? "RSA2" : "RSA");

        return keyValues;
    }

    /**
     * 构造支付订单参数列表（与csdn-alipay-sandbox demo一致）
     *
     * @param app_id     支付宝应用ID
     * @param total_amount 支付金额
     * @param subject    商品标题
     * @param body       商品描述
     * @param out_trade_no 商户订单号
     * @param timeout_express 订单过期时间（分钟）
     * @param rsa2       是否使用RSA2签名
     * @return 订单参数Map
     */
    public static Map<String, String> buildOrderParamMap(
            String app_id,
            String total_amount,
            String subject,
            String body,
            String out_trade_no,
            String timeout_express,
            boolean rsa2) {

        Map<String, String> keyValues = new HashMap<String, String>();

        keyValues.put("app_id", app_id);

        // 构建biz_content，按照csdn-alipay-sandbox demo的格式
        StringBuilder bizContent = new StringBuilder();
        bizContent.append("{");
        bizContent.append("\"timeout_express\":\"").append(timeout_express).append("\",");
        bizContent.append("\"product_code\":\"QUICK_MSECURITY_PAY\",");
        bizContent.append("\"total_amount\":\"").append(total_amount).append("\",");
        bizContent.append("\"subject\":\"").append(subject).append("\",");
        bizContent.append("\"body\":\"").append(body).append("\",");
        bizContent.append("\"out_trade_no\":\"").append(out_trade_no).append("\"");
        bizContent.append("}");

        keyValues.put("biz_content", bizContent.toString());
        keyValues.put("charset", "utf-8");
        keyValues.put("method", "alipay.trade.app.pay");
        keyValues.put("sign_type", rsa2 ? "RSA2" : "RSA");

        // 使用标准格式 yyyy-MM-dd HH:mm:ss
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        keyValues.put("timestamp", sdf.format(new Date()));

        keyValues.put("version", "1.0");

        return keyValues;
    }

    /**
     * 构造支付订单参数信息（重载版本，简化调用，与csdn-alipay-sandbox demo一致）
     *
     * @param app_id    支付宝应用ID
     * @param total_amount 支付金额
     * @param subject   商品标题
     * @param body      商品描述
     * @param out_trade_no 商户订单号
     * @param rsa2      是否使用RSA2签名
     * @return 订单参数Map
     */
    public static Map<String, String> buildOrderParamMap(
            String app_id,
            String total_amount,
            String subject,
            String body,
            String out_trade_no,
            boolean rsa2) {
        return buildOrderParamMap(
                app_id,
                total_amount,
                subject,
                body,
                out_trade_no,
                "30m",
                rsa2);
    }

    /**
     * 构造支付订单参数信息
     *
     * @param map 支付订单参数
     * @return 编码后的参数字符串
     */
    public static String buildOrderParam(Map<String, String> map) {
        List<String> keys = new ArrayList<String>(map.keySet());

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < keys.size() - 1; i++) {
            String key = keys.get(i);
            String value = map.get(key);
            sb.append(buildKeyValue(key, value, true));
            sb.append("&");
        }

        String tailKey = keys.get(keys.size() - 1);
        String tailValue = map.get(tailKey);
        sb.append(buildKeyValue(tailKey, tailValue, true));

        return sb.toString();
    }

    /**
     * 拼接键值对
     *
     * @param key     键
     * @param value   值
     * @param isEncode 是否进行URL编码
     * @return 拼接后的字符串
     */
    private static String buildKeyValue(String key, String value, boolean isEncode) {
        StringBuilder sb = new StringBuilder();
        sb.append(key);
        sb.append("=");
        if (isEncode) {
            try {
                sb.append(URLEncoder.encode(value, "UTF-8"));
            } catch (UnsupportedEncodingException e) {
                sb.append(value);
            }
        } else {
            sb.append(value);
        }
        return sb.toString();
    }

    /**
     * 对支付参数信息进行签名
     *
     * @param map     待签名授权信息
     * @param rsaKey  RSA私钥
     * @param rsa2    是否使用RSA2
     * @return 签名结果字符串
     */
    public static String getSign(Map<String, String> map, String rsaKey, boolean rsa2) {
        List<String> keys = new ArrayList<String>(map.keySet());
        // key排序
        Collections.sort(keys);

        StringBuilder authInfo = new StringBuilder();
        for (int i = 0; i < keys.size() - 1; i++) {
            String key = keys.get(i);
            String value = map.get(key);
            authInfo.append(buildKeyValue(key, value, false));
            authInfo.append("&");
        }

        String tailKey = keys.get(keys.size() - 1);
        String tailValue = map.get(tailKey);
        authInfo.append(buildKeyValue(tailKey, tailValue, false));

        String oriSign = SignUtils.sign(authInfo.toString(), rsaKey, rsa2);
        String encodedSign = "";

        try {
            encodedSign = URLEncoder.encode(oriSign, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            e.printStackTrace();
        }
        return "sign=" + encodedSign;
    }

    /**
     * 要求外部订单号必须唯一。
     *
     * @return 生成的订单号
     */
    private static String getOutTradeNo() {
        SimpleDateFormat format = new SimpleDateFormat("MMddHHmmss", Locale.getDefault());
        Date date = new Date();
        String key = format.format(date);

        Random r = new Random();
        key = key + r.nextInt();
        key = key.substring(0, 15);
        return key;
    }
}
