package com.tiktok.android_app.alipay;

/**
 * 支付宝沙箱配置
 * 
 * 重要说明：
 * 以下配置信息来自支付宝开放平台沙箱环境
 * 真实商户请使用正式环境配置
 */
public final class AlipayConfig {
    /**
     * 支付宝沙箱应用ID
     * 注意：请使用你在支付宝开放平台沙箱环境中创建的应用APPID
     * 根据错误信息，APPID应该是有效的沙箱应用ID
     * 推荐使用：9021000153600904（sandbox 默认应用）
     */
    public static final String APP_ID = "9021000153600904";

    /**
     * 支付宝沙箱商户PID（合作伙伴ID）
     */
    public static final String PID = "2088721079199238";

    /**
     * 沙箱买家账号UID
     * 重要：沙箱环境测试必须指定买家账号
     * 请在支付宝沙箱账号管理页面获取沙箱买家的支付宝账号UID
     * 示例：2088722079169775
     */
    public static final String SANDBOX_BUYER_ID = "2088722079169775";

    /**
     * RSA2 私钥（pkcs8格式，应用私钥）
     * 注意：在真实项目中，私钥应该存储在服务端，不能放在客户端
     * 这里为了演示方便放在客户端
     */
    public static final String RSA2_PRIVATE = "MIIEvAIBADANBgkqhkiG9w0BAQEFAASCBKYwggSiAgEAAoIBAQCKWEPO5/rTSjJ0FCu+wJUKoUzYjBmz+7+rWXntusoLm5PJWHixnxSOvNprJ+gYY54AK7LwmlBZSJOTNyeY96HpoJSusImHmsQiH3IXM2zdso1rlhxvf1pZ014BWJoMFgyTk9Spro/k9KuPUm6KHcj3Z6ScqCVwWgrjAVnAkApKpgSDrh4oeu85mqyn9AmjOaseij0sc+mLUvArEzXqmFtOmyUw4Ra62LusEFffz90+om5MkI5mN3ICxuaJvWveeUbw1vbjFNAFz+1hfjwfO38DV87yZHaHln7HU55sNrEExQRP83dwp4o3s/4yZLHSk3z8pni0To42FaJE/aJN/fsXAgMBAAECggEAYBEcvR/f0DsUwACFxActN918ZF8dNhtaJJ2Uip2L0fWt8UIrRYRnHRtNPN3QUKdUP2AY+PTfWLCKMc86AwHqgDZPKONUDUNOcTeO3UeLkIN9qrjpdA9maTvaamrhRgVFpHEiWtXp/B5ex76BHg3C0PI6n8IvhU4xgyMb9RjQ3LZQ5K8ABQpSB8rDh7A9KabNgDWkgc1NTv40/GACSKmzLCmm+iX93eY57o1r0js9wmrZvI3gY6dryq3imKfzxffpPwIcwzUlychzyxx9xkp0gyuIV6IOVU8AZn+EG4lYQmBoxiDVXfOGtyLUgUCJvhQBkzyjMaxcW2mXLemFuRxaQQKBgQDwhVFTcoR+Tyhh+TrGifM5rG4vaOny/UtieYMFQJCa+71ccASVirjjryvW8rxx6E+619Na8WhZQk3lqAN/8JOSkgTXhrfyWHHt68bmMQ3nYYYOGPfY1jaZfLFX1j793Nkn3hrfq8GNk4rIMcOdM/Qsaew2Ei4AvLx7j5c/KlyH9wKBgQCTP43hKTYKNYt61nv8qltBeTPFflxL7vBIKvCE2/uRYERGka61lRBEr5882HKauH9O9s2K7oYYXPav5b7Hh1bccfkIogg4/4LybbW16loEH3zH5weQYabJbrQaubDppj/rJWgXKPYMgxNkgBpfWQW67bh5gvip6qcNV2ouRPid4QKBgQCMYoQxXKoQv0smxD2WHHamtwopCedjOIyDkcDzk9fTXhQMnCVQ04NPAbNo5o0vPxUqTUbD0hvB3X1yCjrgth6sciX5VlyPSyhUYkXZndAruTRxjgk7uuxrcehhCGAD9J+bMXwmCS4T4IYki0dNvkFKmxiQBtRrAb5RsGHrMGKJyQJ/XueXiogFTI82VvXm8/LY3lpABAptcoOOWvVSEE+41Po3B0TeViq9UYfgGldnhlFjvIFV+TXDN/CzDqwFSpTwZyUOXYIRyqrku1v6wkVJv16MDkvZlDVcSngPnSoR3IZKrERv0n2UGHxjA2ONm+bEyrZtL+Q6YUncYbz1stzBYQKBgQCHCZEhb7T+439G/4TJp7wg5Zi/bNFB6mmtQ6vv8Tsy29fPAtaVeVaobhcn2uK7OKrEOsCxM+h8VuGCLhyNPDsf1KI8iCoyrnRyBuML8PVl4A2QEi3h4obktlJ55RF4eOz1P4IPRwyPiDNXqt4jE+6Rl1kv7DtzhNaPNG9gQH64ww==";

    /**
     * RSA 私钥（pkcs8格式）- 如果RSA2不可用时使用
     */
    public static final String RSA_PRIVATE = "";

    /**
     * 是否使用RSA2签名（推荐使用RSA2，更安全）
     */
    public static final boolean USE_RSA2 = true;

    /**
     * 订单过期时间（分钟）
     */
    public static final int ORDER_EXPIRE_MINUTES = 30;

    private AlipayConfig() {
        // 私有构造函数，防止实例化
    }
}
