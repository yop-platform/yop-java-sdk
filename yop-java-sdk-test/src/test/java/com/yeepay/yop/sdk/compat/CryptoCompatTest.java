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
import com.yeepay.yop.sdk.inter.utils.RSA;
import com.yeepay.yop.sdk.security.DigestAlgEnum;
import com.yeepay.yop.sdk.security.encrypt.EncryptOptions;
import com.yeepay.yop.sdk.utils.Encodes;
import org.bouncycastle.jcajce.provider.asymmetric.ec.BCECPrivateKey;
import org.bouncycastle.jcajce.provider.asymmetric.ec.BCECPublicKey;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Properties;

/**
 * title: R2-1 BouncyCastle 升级前后国密与 RSA 结果一致<br>
 * description: 样本由 BC 1.67 生成(crypto-bc-1.67.properties)。确定性结果逐字比较；
 * 带随机数的 SM2 签名/加密、RSA 加密用当前版本验签或解密旧结果，并用当前版本重新加密后再解密<br>
 * Copyright: Copyright (c)2014<br>
 * Company: 易宝支付(YeePay)<br>
 *
 * @author wdc
 * @version 1.0.0
 * @since 2026/12/2
 */
public class CryptoCompatTest {

    private static final Properties FIXTURE = new Properties();

    private static String plain;

    @BeforeClass
    public static void load() throws Exception {
        SmUtils.init();
        try (InputStream in = CryptoCompatTest.class.getClassLoader().getResourceAsStream("compat/crypto-bc-1.67.properties")) {
            FIXTURE.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        plain = FIXTURE.getProperty("plain");
    }

    private static String get(String key) {
        return FIXTURE.getProperty(key);
    }

    @Test
    public void rsa() throws Exception {
        KeyFactory factory = KeyFactory.getInstance("RSA");
        PrivateKey privateKey = factory.generatePrivate(new PKCS8EncodedKeySpec(Encodes.decodeBase64(get("rsa.private"))));
        PublicKey publicKey = factory.generatePublic(new X509EncodedKeySpec(Encodes.decodeBase64(get("rsa.public"))));
        // PKCS#1 v1.5 签名是确定性的
        Assert.assertEquals(get("rsa.sign.sha256"), RSA.sign(plain, privateKey, DigestAlgEnum.SHA256));
        Assert.assertTrue(RSA.verifySign(plain, get("rsa.sign.sha256"), publicKey, DigestAlgEnum.SHA256));
        Assert.assertEquals(plain, RSA.decryptFromBase64(get("rsa.encrypt"), privateKey));
    }

    @Test
    public void sm2() throws Exception {
        BCECPrivateKey privateKey = (BCECPrivateKey) Sm2Utils.string2PrivateKey(get("sm2.private"));
        BCECPublicKey publicKey = (BCECPublicKey) Sm2Utils.string2PublicKey(get("sm2.public"));
        Assert.assertTrue("1.67 的 SM2 签名须能被当前版本验过",
                Sm2Utils.verifySign(plain, get("sm2.sign"), publicKey));
        Assert.assertEquals("1.67 的 C1C3C2 密文须能被当前版本解开", plain,
                new String(Sm2Utils.decrypt(privateKey, Encodes.decodeBase64(get("sm2.encrypt"))), StandardCharsets.UTF_8));
        Assert.assertTrue(Sm2Utils.verifySign(plain, Sm2Utils.sign(plain, privateKey), publicKey));
        byte[] cipher = Sm2Utils.encrypt(publicKey, plain.getBytes(StandardCharsets.UTF_8));
        Assert.assertEquals(plain, new String(Sm2Utils.decrypt(privateKey, cipher), StandardCharsets.UTF_8));
    }

    @Test
    public void sm4CbcAndSm3() throws Exception {
        EncryptOptions options = new EncryptOptions();
        options.setCredentials(new YopSymmetricCredentials(get("sm4.key")));
        options.setAlg(YopConstants.SM4_CBC_PKCS5PADDING);
        options.setIv(get("sm4.iv"));
        Assert.assertEquals(get("sm4.cbc"), Encodes.encodeBase64(YopEncryptorFactory.getEncryptor(YopConstants.SM4_CBC_PKCS5PADDING)
                .encrypt(plain.getBytes(StandardCharsets.UTF_8), options)));
        Assert.assertEquals(get("sm3"), Encodes.encodeBase64(MessageDigest.getInstance("SM3", "BC")
                .digest(plain.getBytes(StandardCharsets.UTF_8))));
    }
}
