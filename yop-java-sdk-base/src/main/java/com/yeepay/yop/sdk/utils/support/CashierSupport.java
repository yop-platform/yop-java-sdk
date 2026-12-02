/*
 * Copyright: Copyright (c)2011
 * Company: 易宝支付(YeePay)
 */

package com.yeepay.yop.sdk.utils.support;

import com.google.common.collect.Maps;
import com.yeepay.yop.sdk.auth.credentials.PKICredentialsItem;
import com.yeepay.yop.sdk.auth.signer.process.YopSignProcessor;
import com.yeepay.yop.sdk.base.auth.signer.process.YopSignProcessorFactory;
import com.yeepay.yop.sdk.security.CertTypeEnum;

import java.security.PrivateKey;
import java.util.Map;

/**
 * title: <br>
 * description: 描述<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author dreambt
 * @version 1.0.0
 * @since 2020/11/5 15:57
 */
public final class CashierSupport {

    private static final String CASHIER_URL = "https://cash.yeepay.com/cashier/std";

    /**
     * 生成标准收银台支付链接，sign 只含签名值，不带摘要算法后缀。
     * 已接入的商户继续使用本方法，链接格式与之前版本一致
     *
     * @param privateKey 商户私钥，RSA 或 SM2
     * @param appKey     应用标识
     * @param merchantNo 系统商商编
     * @param token      下单接口返回的 token
     * @return 支付链接
     */
    public static String getPayUrl(PrivateKey privateKey, String appKey, String merchantNo, String token) {
        return getPayUrl(privateKey, appKey, merchantNo, token, CASHIER_URL);
    }

    /**
     * 同 {@link #getPayUrl(PrivateKey, String, String, String)}，可指定收银台地址
     */
    public static String getPayUrl(PrivateKey privateKey, String appKey, String merchantNo, String token, String cashierUrl) {
        return buildPayUrl(privateKey, appKey, merchantNo, token, cashierUrl, false);
    }

    /**
     * 生成标准收银台支付链接，sign 在签名值后拼接摘要算法：RSA 为 $SHA256，SM2 为 $SM3。
     * 只在收银台验签要求带算法后缀时使用；已接入商户不要从 getPayUrl 切过来
     *
     * @param privateKey 商户私钥，RSA 或 SM2
     * @param appKey     应用标识
     * @param merchantNo 系统商商编
     * @param token      下单接口返回的 token
     * @return 支付链接
     */
    public static String getPayUrlWithDigestAlg(PrivateKey privateKey, String appKey, String merchantNo, String token) {
        return getPayUrlWithDigestAlg(privateKey, appKey, merchantNo, token, CASHIER_URL);
    }

    /**
     * 同 {@link #getPayUrlWithDigestAlg(PrivateKey, String, String, String)}，可指定收银台地址
     */
    public static String getPayUrlWithDigestAlg(PrivateKey privateKey, String appKey, String merchantNo, String token,
                                                String cashierUrl) {
        return buildPayUrl(privateKey, appKey, merchantNo, token, cashierUrl, true);
    }

    private static String buildPayUrl(PrivateKey privateKey, String appKey, String merchantNo, String token,
                                      String cashierUrl, boolean withDigestAlg) {
        Map<String, String> params = Maps.newHashMap();
        params.put("appKey", appKey);
        //系统商商编
        params.put("merchantNo", merchantNo);
        //token 调创建订单接口获取
        params.put("token", token);
        //时间戳
        params.put("timestamp", String.valueOf(System.currentTimeMillis()));
        //直联编码
        params.put("directPayType", "");
        //卡类型只适用于银行卡快捷支付
        params.put("cardType", "");
        //用户标识银行卡快捷支付用于记录绑卡
        params.put("userNo", "2372373273278238");
        //用户标识类型
        params.put("userType", "USER_ID");

        //构建请求收银台签名串，注意如果传参ext，也需参与签名

        //需要生成sign签名的参数
        String[] CASHIER = {"appKey", "merchantNo", "token", "timestamp", "directPayType", "cardType", "userNo", "userType"};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < CASHIER.length; i++) {
            String name = CASHIER[i];
            String value = params.get(name);
            if (i != 0) {
                sb.append("&");
            }
            sb.append(name).append("=").append(value);
        }

        String sign = withDigestAlg ? signatureWithDigestAlg(sb.toString(), privateKey) : signature(sb.toString(), privateKey);
        return cashierUrl + "?sign=" + sign + "&" + sb;

    }

    /**
     * 收银台 sign，只含签名值。供 getPayUrl 使用，保持已接入商户的链接不变
     */
    private static String signature(String plainText, PrivateKey privateKey) {
        CertTypeEnum certType = resolveCertType(privateKey);
        return YopSignProcessorFactory.getSignProcessor(certType.name()).sign(plainText, new PKICredentialsItem(privateKey, certType));
    }

    /**
     * 收银台 sign，签名值后拼接 $摘要算法(RSA 为 SHA256，SM2 为 SM3)。供 getPayUrlWithDigestAlg 使用
     */
    private static String signatureWithDigestAlg(String plainText, PrivateKey privateKey) {
        CertTypeEnum certType = resolveCertType(privateKey);
        YopSignProcessor signProcessor = YopSignProcessorFactory.getSignProcessor(certType.name());
        return signProcessor.sign(plainText, new PKICredentialsItem(privateKey, certType)) + "$" + signProcessor.getDigestAlg();
    }

    private static CertTypeEnum resolveCertType(PrivateKey privateKey) {
        switch (privateKey.getAlgorithm()) {
            case "RSA":
                return CertTypeEnum.RSA2048;
            case "EC":
                return CertTypeEnum.SM2;
            default:
                throw new RuntimeException("sign algorithm(" + privateKey.getAlgorithm() + ") not supported");
        }
    }

}
