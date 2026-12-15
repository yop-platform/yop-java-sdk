/*
 * Copyright: Copyright (c)2014
 * Company: 易宝支付(YeePay)
 */
package com.yeepay.yop.sdk.compat;

import com.yeepay.yop.sdk.YopConstants;
import com.yeepay.yop.sdk.auth.credentials.YopSymmetricCredentials;
import com.yeepay.yop.sdk.base.security.encrypt.YopEncryptorFactory;
import com.yeepay.yop.sdk.gm.base.utils.SmUtils;
import com.yeepay.yop.sdk.gm.utils.Sm2Utils;
import com.yeepay.yop.sdk.gm.utils.Sm4Utils;
import com.yeepay.yop.sdk.inter.utils.RSA;
import com.yeepay.yop.sdk.security.DigestAlgEnum;
import com.yeepay.yop.sdk.security.encrypt.EncryptOptions;
import com.yeepay.yop.sdk.security.encrypt.YopEncryptor;
import com.yeepay.yop.sdk.utils.Encodes;
import com.yeepay.yop.sdk.utils.support.CashierSupport;
import org.apache.commons.lang3.StringUtils;
import org.bouncycastle.jcajce.provider.asymmetric.ec.BCECPrivateKey;
import org.bouncycastle.jcajce.provider.asymmetric.ec.BCECPublicKey;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;

/**
 * title: C1-1 收银台签名、C2-1 SM4 ECB 与 SM2 userId<br>
 * description: 旧方法行为不变，新方法可用<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class CashierAndGmTest {

    @BeforeClass
    public static void init() {
        SmUtils.init();
    }

    private static String sign(String url) {
        return StringUtils.substringBetween(url, "?sign=", "&");
    }

    private static String plainText(String url) {
        return StringUtils.substringAfter(StringUtils.substringAfter(url, "?sign="), "&");
    }

    @Test
    public void cashierRsa() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair keyPair = generator.generateKeyPair();

        String url = CashierSupport.getPayUrl(keyPair.getPrivate(), "app", "10000000000", "token");
        Assert.assertFalse("getPayUrl 不拼接摘要算法", sign(url).contains("$"));
        Assert.assertTrue(url.startsWith("https://cash.yeepay.com/cashier/std?sign="));
        Assert.assertTrue(RSA.verifySign(plainText(url), sign(url), keyPair.getPublic(), DigestAlgEnum.SHA256));

        String newUrl = CashierSupport.getPayUrlWithDigestAlg(keyPair.getPrivate(), "app", "10000000000", "token");
        Assert.assertTrue(sign(newUrl).endsWith("$SHA256"));
        Assert.assertTrue(RSA.verifySign(plainText(newUrl), StringUtils.substringBefore(sign(newUrl), "$"),
                keyPair.getPublic(), DigestAlgEnum.SHA256));
        Assert.assertTrue(CashierSupport.getPayUrlWithDigestAlg(keyPair.getPrivate(), "app", "1", "t", "https://x/cashier")
                .startsWith("https://x/cashier?sign="));
    }

    @Test
    public void cashierSm2() {
        KeyPair keyPair = Sm2Utils.generateKeyPair();
        String url = CashierSupport.getPayUrl(keyPair.getPrivate(), "app", "10000000000", "token");
        Assert.assertFalse(sign(url).contains("$"));
        Assert.assertTrue(Sm2Utils.verifySign(plainText(url), sign(url), (BCECPublicKey) keyPair.getPublic()));

        String newUrl = CashierSupport.getPayUrlWithDigestAlg(keyPair.getPrivate(), "app", "10000000000", "token");
        Assert.assertTrue(sign(newUrl).endsWith("$SM3"));
        Assert.assertTrue(Sm2Utils.verifySign(plainText(newUrl), StringUtils.substringBefore(sign(newUrl), "$"),
                (BCECPublicKey) keyPair.getPublic()));
    }

    @Test
    public void sm4Ecb() throws Exception {
        byte[] key = Sm4Utils.generateKey();
        byte[] plain = "SM4 ECB 明文".getBytes(StandardCharsets.UTF_8);
        EncryptOptions options = new EncryptOptions();
        options.setCredentials(new YopSymmetricCredentials(Encodes.encodeUrlSafeBase64(key)));
        options.setAlg(YopConstants.SM4_ECB_PKCS5PADDING);
        // 默认初始化的 options 带 iv，ECB 须忽略
        options.setIv(Encodes.encodeUrlSafeBase64(new byte[16]));
        YopEncryptor encryptor = YopEncryptorFactory.getEncryptor(YopConstants.SM4_ECB_PKCS5PADDING);
        byte[] cipher = encryptor.encrypt(plain, options);

        Cipher reference = Cipher.getInstance("SM4/ECB/PKCS5Padding", "BC");
        reference.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "SM4"));
        Assert.assertArrayEquals(reference.doFinal(plain), cipher);
        Assert.assertArrayEquals(plain, encryptor.decrypt(cipher, options));
    }

    @Test
    public void sm2WithUserId() {
        KeyPair keyPair = Sm2Utils.generateKeyPair();
        BCECPrivateKey privateKey = (BCECPrivateKey) keyPair.getPrivate();
        BCECPublicKey publicKey = (BCECPublicKey) keyPair.getPublic();
        byte[] userId = "merchant-user-id".getBytes(StandardCharsets.UTF_8);

        String sign = Sm2Utils.signWithId("data", privateKey, userId);
        Assert.assertTrue(Sm2Utils.verifySignWithId("data", sign, publicKey, userId));
        Assert.assertFalse("userId 不同验签失败", Sm2Utils.verifySign("data", sign, publicKey));

        // 默认 userId 的旧方法行为不变，null 等同默认
        String defaultSign = Sm2Utils.sign("data", privateKey);
        Assert.assertTrue(Sm2Utils.verifySign("data", defaultSign, publicKey));
        Assert.assertTrue(Sm2Utils.verifySignWithId("data", defaultSign, publicKey, null));
        Assert.assertTrue(Sm2Utils.verifySignWithId("data", defaultSign, publicKey,
                "1234567812345678".getBytes(StandardCharsets.UTF_8)));
    }
}
