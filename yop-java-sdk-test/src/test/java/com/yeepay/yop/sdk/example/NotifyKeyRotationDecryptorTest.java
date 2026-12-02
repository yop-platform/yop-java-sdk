/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.example;

import com.yeepay.yop.sdk.YopConstants;
import com.yeepay.yop.sdk.auth.credentials.PKICredentialsItem;
import com.yeepay.yop.sdk.auth.credentials.YopPlatformCredentials;
import com.yeepay.yop.sdk.auth.credentials.YopPlatformCredentialsHolder;
import com.yeepay.yop.sdk.auth.credentials.YopSymmetricCredentials;
import com.yeepay.yop.sdk.auth.credentials.provider.YopPlatformCredentialsProvider;
import com.yeepay.yop.sdk.auth.credentials.provider.YopPlatformCredentialsProviderRegistry;
import com.yeepay.yop.sdk.base.auth.signer.process.YopSignProcessorFactory;
import com.yeepay.yop.sdk.base.security.encrypt.YopEncryptorFactory;
import com.yeepay.yop.sdk.exception.YopClientException;
import com.yeepay.yop.sdk.gm.base.utils.SmUtils;
import com.yeepay.yop.sdk.gm.utils.Sm2Utils;
import com.yeepay.yop.sdk.security.CertTypeEnum;
import com.yeepay.yop.sdk.security.encrypt.EncryptOptions;
import com.yeepay.yop.sdk.utils.Encodes;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.cert.X509Certificate;
import java.util.Arrays;

/**
 * title: P3 密钥替换窗口的通知解密示例<br>
 * description: 本地模拟平台按新私钥或旧私钥对应的公钥加密通知，验证轮询结果<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class NotifyKeyRotationDecryptorTest {

    private static final String APP_KEY = "app_rotation_test";

    private static final String PLAIN = "{\"orderId\":\"rotation-001\",\"status\":\"SUCCESS\",\"remark\":\"中文\"}";

    private static KeyPair platformRsa;

    @BeforeClass
    public static void init() throws Exception {
        SmUtils.init();
        platformRsa = rsaKeyPair();
        YopPlatformCredentialsProviderRegistry.registerProvider(new YopPlatformCredentialsProvider() {
            @Override
            public YopPlatformCredentials getCredentials(String appKey, String serialNo) {
                return platformCredentials();
            }

            @Override
            public YopPlatformCredentials getLatestCredentials(String appKey, String credentialType) {
                return platformCredentials();
            }

            @Override
            public YopPlatformCredentials storeCredentials(String appKey, String credentialType, X509Certificate certificate) {
                return platformCredentials();
            }

            @Override
            public YopPlatformCredentials storeCredentials(String provider, String env, String appKey, String credentialType,
                                                           X509Certificate certificate) {
                return platformCredentials();
            }
        });
    }

    private static YopPlatformCredentials platformCredentials() {
        return new YopPlatformCredentialsHolder().withAppKey(APP_KEY).withSerialNo("test")
                .withCredentials(new PKICredentialsItem(platformRsa.getPublic(), CertTypeEnum.RSA2048));
    }

    private static KeyPair rsaKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    /**
     * 模拟平台：SM4 会话密钥用商户 SM2 公钥加密，放进 x-yop-encrypt；通知原文用会话密钥 SM4/CBC 加密
     */
    private static String[] sm2Notify(PublicKey merchantPublicKey) {
        byte[] sessionKey = new byte[16], iv = new byte[16];
        new java.security.SecureRandom().nextBytes(sessionKey);
        new java.security.SecureRandom().nextBytes(iv);
        byte[] encryptedSessionKey = YopEncryptorFactory.getEncryptor(YopConstants.SM2).encrypt(sessionKey,
                new EncryptOptions(new YopPlatformCredentialsHolder().withAppKey(APP_KEY)
                        .withCredentials(new PKICredentialsItem(merchantPublicKey, CertTypeEnum.SM2))));
        EncryptOptions options = new EncryptOptions();
        options.setCredentials(new YopSymmetricCredentials(Encodes.encodeUrlSafeBase64(sessionKey)));
        options.setAlg(YopConstants.SM4_CBC_PKCS5PADDING);
        options.setIv(Encodes.encodeUrlSafeBase64(iv));
        String body = Encodes.encodeUrlSafeBase64(YopEncryptorFactory.getEncryptor(YopConstants.SM4_CBC_PKCS5PADDING)
                .encrypt(PLAIN.getBytes(StandardCharsets.UTF_8), options));
        String yopEncrypt = "yop-encrypt-v1/SM2/SM4_CBC_PKCS5Padding/" + Encodes.encodeUrlSafeBase64(encryptedSessionKey)
                + "/" + Encodes.encodeUrlSafeBase64(iv) + ";/stream//";
        return new String[]{yopEncrypt, "\"" + body + "\""};
    }

    /**
     * 模拟平台：数字信封 {RSA 加密的随机密钥}${AES 加密的 原文$平台签名}$AES$SHA256
     */
    private static String rsaNotify(PublicKey merchantPublicKey) {
        byte[] randomKey = new byte[16];
        new java.security.SecureRandom().nextBytes(randomKey);
        String sign = YopSignProcessorFactory.getSignProcessor(CertTypeEnum.RSA2048.name())
                .sign(PLAIN, new PKICredentialsItem(platformRsa.getPrivate(), CertTypeEnum.RSA2048));
        byte[] data = YopEncryptorFactory.getEncryptor(YopConstants.AES).encrypt((PLAIN + "$" + sign).getBytes(StandardCharsets.UTF_8),
                new EncryptOptions(new YopSymmetricCredentials(Encodes.encodeBase64(randomKey)), YopConstants.AES));
        byte[] encryptedKey = YopEncryptorFactory.getEncryptor(YopConstants.RSA).encrypt(randomKey,
                new EncryptOptions(new YopPlatformCredentialsHolder().withAppKey(APP_KEY)
                        .withCredentials(new PKICredentialsItem(merchantPublicKey, CertTypeEnum.RSA2048))));
        return Encodes.encodeBase64(encryptedKey) + "$" + Encodes.encodeBase64(data) + "$AES$SHA256";
    }

    @Test
    public void sm2NewKey() {
        KeyPair newKey = Sm2Utils.generateKeyPair(), oldKey = Sm2Utils.generateKeyPair();
        String[] notify = sm2Notify(newKey.getPublic());
        Sm2NotifyKeyRotationDecryptor decryptor = Sm2NotifyKeyRotationDecryptor.fromBase64(
                Sm2Utils.key2String(newKey.getPrivate()), Sm2Utils.key2String(oldKey.getPrivate()));
        Assert.assertEquals(PLAIN, decryptor.decrypt(APP_KEY, notify[0], notify[1]));
    }

    @Test
    public void sm2OldKey() {
        KeyPair newKey = Sm2Utils.generateKeyPair(), oldKey = Sm2Utils.generateKeyPair();
        String[] notify = sm2Notify(oldKey.getPublic());
        Sm2NotifyKeyRotationDecryptor decryptor = new Sm2NotifyKeyRotationDecryptor(
                Arrays.asList(newKey.getPrivate(), oldKey.getPrivate()));
        Assert.assertEquals(PLAIN, decryptor.decrypt(APP_KEY, notify[0], notify[1]));
    }

    @Test
    public void sm2NoneMatch() {
        KeyPair newKey = Sm2Utils.generateKeyPair(), oldKey = Sm2Utils.generateKeyPair();
        String[] notify = sm2Notify(Sm2Utils.generateKeyPair().getPublic());
        Sm2NotifyKeyRotationDecryptor decryptor = new Sm2NotifyKeyRotationDecryptor(
                Arrays.asList(newKey.getPrivate(), oldKey.getPrivate()));
        try {
            decryptor.decrypt(APP_KEY, notify[0], notify[1]);
            Assert.fail();
        } catch (YopClientException e) {
            Assert.assertTrue(e.getMessage().startsWith("新旧SM2私钥均无法解密通知会话密钥"));
            Assert.assertNotNull("带上最后一次异常", e.getCause());
        }
    }

    @Test
    public void rsaNewOldAndNone() throws Exception {
        KeyPair newKey = rsaKeyPair(), oldKey = rsaKeyPair();
        PrivateKey[] keys = {newKey.getPrivate(), oldKey.getPrivate()};
        RsaNotifyKeyRotationDecryptor decryptor = RsaNotifyKeyRotationDecryptor.fromBase64(
                Encodes.encodeBase64(keys[0].getEncoded()), Encodes.encodeBase64(keys[1].getEncoded()));

        Assert.assertEquals(PLAIN, decryptor.decrypt(APP_KEY, rsaNotify(newKey.getPublic())));
        Assert.assertEquals(PLAIN, decryptor.decrypt(APP_KEY, rsaNotify(oldKey.getPublic())));
        try {
            decryptor.decrypt(APP_KEY, rsaNotify(rsaKeyPair().getPublic()));
            Assert.fail();
        } catch (YopClientException e) {
            Assert.assertTrue(e.getMessage().startsWith("新旧RSA私钥均无法解密通知"));
            Assert.assertNotNull(e.getCause());
        }
    }
}
