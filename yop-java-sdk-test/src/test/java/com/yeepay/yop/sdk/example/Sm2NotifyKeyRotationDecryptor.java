/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.example;

import com.yeepay.yop.sdk.auth.credentials.PKICredentialsItem;
import com.yeepay.yop.sdk.auth.credentials.YopPKICredentials;
import com.yeepay.yop.sdk.auth.credentials.YopSymmetricCredentials;
import com.yeepay.yop.sdk.base.security.encrypt.YopEncryptorFactory;
import com.yeepay.yop.sdk.exception.YopClientException;
import com.yeepay.yop.sdk.gm.utils.Sm2Utils;
import com.yeepay.yop.sdk.security.CertTypeEnum;
import com.yeepay.yop.sdk.security.encrypt.EncryptOptions;
import com.yeepay.yop.sdk.security.encrypt.YopEncryptor;
import com.yeepay.yop.sdk.utils.Encodes;
import org.apache.commons.lang3.StringUtils;

import java.security.PrivateKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * title: 密钥替换窗口内，用新旧 SM2 私钥轮询解密商户通知<br>
 * description: 依赖 yop-java-sdk。对外签名仍只配置新私钥，这里的旧私钥只用于解通知；过渡期结束后列表里只留新私钥。
 * 通知头 x-yop-encrypt 形如 yop-encrypt-v1/SM2/SM4_CBC_PKCS5Padding/{加密的会话密钥}/{iv};{aad}/...，
 * 先用私钥解出 16 字节会话密钥，再用会话密钥解通知原文。不改 SDK 默认解密实现。
 * <pre>
 * Sm2NotifyKeyRotationDecryptor decryptor = Sm2NotifyKeyRotationDecryptor.fromBase64(
 *         "&lt;新SM2私钥PKCS8 Base64&gt;",
 *         "&lt;旧SM2私钥PKCS8 Base64&gt;");
 * String plain = decryptor.decrypt(appKey, request.getHeader("x-yop-encrypt"), body);
 * </pre>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class Sm2NotifyKeyRotationDecryptor {

    private static final int SESSION_KEY_LENGTH = 16;

    /**
     * 新私钥在前，旧私钥在后
     */
    private final List<PrivateKey> privateKeys;

    public Sm2NotifyKeyRotationDecryptor(List<PrivateKey> privateKeys) {
        if (null == privateKeys || privateKeys.isEmpty()) {
            throw new IllegalArgumentException("privateKeys is empty");
        }
        this.privateKeys = Collections.unmodifiableList(new ArrayList<>(privateKeys));
    }

    /**
     * @param pkcs8Base64Keys PKCS8 Base64 私钥，新私钥在前、旧私钥在后
     * @return 解密器
     */
    public static Sm2NotifyKeyRotationDecryptor fromBase64(String... pkcs8Base64Keys) {
        List<PrivateKey> keys = new ArrayList<>();
        for (String key : pkcs8Base64Keys) {
            keys.add(Sm2Utils.string2PrivateKey(key));
        }
        return new Sm2NotifyKeyRotationDecryptor(keys);
    }

    /**
     * @param appKey     回调头 x-yop-appkey，或 Authorization 里的 appKey
     * @param yopEncrypt 回调头 x-yop-encrypt
     * @param cipherBody 回调原文（JSON 字符串两侧的引号可保留，Base64 解码会忽略）
     * @return 通知明文
     */
    public String decrypt(String appKey, String yopEncrypt, String cipherBody) {
        String[] items = StringUtils.splitPreserveAllTokens(yopEncrypt, "/");
        if (null == items || items.length < 5) {
            throw new YopClientException("ReqParam Illegal, x-yop-encrypt, appKey:" + appKey);
        }
        String alg = StringUtils.replace(items[2], "_", "/");
        String encryptedSessionKey = items[3];
        String iv = null;
        if (StringUtils.isNotBlank(items[4])) {
            iv = StringUtils.splitPreserveAllTokens(items[4], ";")[0];
        }
        byte[] sessionKey = decryptSessionKey(appKey, Encodes.decodeBase64(encryptedSessionKey));
        EncryptOptions options = new EncryptOptions();
        options.setAlg(alg);
        options.setIv(iv);
        options.setCredentials(new YopSymmetricCredentials(appKey, Encodes.encodeUrlSafeBase64(sessionKey)));
        return YopEncryptorFactory.getEncryptor(alg).decryptFromBase64(cipherBody, options);
    }

    private byte[] decryptSessionKey(String appKey, byte[] encryptedSessionKey) {
        YopEncryptor sm2 = YopEncryptorFactory.getEncryptor(CertTypeEnum.SM2.getValue());
        YopClientException last = null;
        for (PrivateKey privateKey : privateKeys) {
            try {
                byte[] sessionKey = sm2.decrypt(encryptedSessionKey, new EncryptOptions(
                        new YopPKICredentials(appKey, new PKICredentialsItem(privateKey, CertTypeEnum.SM2))));
                // SM2 密文自带 C3 摘要校验，错误私钥会抛异常；长度不对同样视为失败
                if (sessionKey != null && sessionKey.length == SESSION_KEY_LENGTH) {
                    return sessionKey;
                }
            } catch (YopClientException ex) {
                last = ex;
            }
        }
        throw new YopClientException("新旧SM2私钥均无法解密通知会话密钥, appKey:" + appKey, last);
    }
}
