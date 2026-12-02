/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.example;

import com.yeepay.yop.sdk.exception.YopClientException;
import com.yeepay.yop.sdk.inter.utils.RSAKeyUtils;
import com.yeepay.yop.sdk.utils.DigitalEnvelopeUtils;

import java.security.PrivateKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * title: 密钥替换窗口内，用新旧 RSA 私钥轮询解密商户通知<br>
 * description: 依赖 yop-java-sdk。RSA 通知是数字信封(通知参数 response，形如 {加密的随机密钥}${加密的数据}$AES$SHA256)，
 * 与 SDK 的 YopRsaCallbackProtocol 一致，不走 x-yop-encrypt。每把私钥按 SDK 的 DigitalEnvelopeUtils 完整解一次：
 * 解出随机密钥、解出数据并用平台公钥验签都通过才算这把私钥成功；失败就试下一把。
 * 对外签名仍只配置新私钥，旧私钥只用于解通知；过渡期结束后列表里只留新私钥。不改 SDK 默认解密实现。
 * <pre>
 * RsaNotifyKeyRotationDecryptor decryptor = RsaNotifyKeyRotationDecryptor.fromBase64(
 *         "&lt;新RSA私钥PKCS8 Base64&gt;",
 *         "&lt;旧RSA私钥PKCS8 Base64&gt;");
 * String plain = decryptor.decrypt(appKey, request.getParameter("response"));
 * </pre>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class RsaNotifyKeyRotationDecryptor {

    /**
     * 新私钥在前，旧私钥在后
     */
    private final List<PrivateKey> privateKeys;

    public RsaNotifyKeyRotationDecryptor(List<PrivateKey> privateKeys) {
        if (null == privateKeys || privateKeys.isEmpty()) {
            throw new IllegalArgumentException("privateKeys is empty");
        }
        this.privateKeys = Collections.unmodifiableList(new ArrayList<>(privateKeys));
    }

    /**
     * @param pkcs8Base64Keys PKCS8 Base64 私钥，新私钥在前、旧私钥在后
     * @return 解密器
     */
    public static RsaNotifyKeyRotationDecryptor fromBase64(String... pkcs8Base64Keys) {
        List<PrivateKey> keys = new ArrayList<>();
        for (String key : pkcs8Base64Keys) {
            keys.add(RSAKeyUtils.string2PrivateKey(key));
        }
        return new RsaNotifyKeyRotationDecryptor(keys);
    }

    /**
     * @param appKey   通知参数 customerIdentification
     * @param response 通知参数 response
     * @return 通知明文
     */
    public String decrypt(String appKey, String response) {
        RuntimeException last = null;
        for (PrivateKey privateKey : privateKeys) {
            try {
                return DigitalEnvelopeUtils.decrypt(response, appKey, privateKey);
            } catch (RuntimeException ex) {
                last = ex;
            }
        }
        throw new YopClientException("新旧RSA私钥均无法解密通知, appKey:" + appKey, last);
    }
}
